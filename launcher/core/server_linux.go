package core

import (
	"archive/tar"
	"compress/gzip"
	_ "embed"
	"errors"
	"fmt"
	"io"
	"net"
	"os"
	"os/exec"
	"os/user"
	"path/filepath"
	"strings"
	"sync"
	"syscall"
	"time"

	"golang.org/x/sys/unix"
)

// ServiceArg runs the server in the background, without a window.
const ServiceArg = "--service"

const unitName = "neoplex-server.service"

// owner is the right to change and run the server. Only one copy of the app
// has it at a time.
type owner struct {
	lock   *os.File
	listen net.Listener
}

func (s *Server) runDir() string { return filepath.Join(s.app.DataDir, "run") }
func (s *Server) socket() string { return filepath.Join(s.runDir(), "server.sock") }

var ownMu sync.Mutex

// Own makes this copy the one in charge and lets others follow it. stop is
// called when a follower asks for the server to stop.
func (s *Server) Own(stop func()) bool {
	ownMu.Lock()
	defer ownMu.Unlock()
	if s.own != nil {
		return true
	}
	if err := os.MkdirAll(s.runDir(), 0o700); err != nil {
		s.Log("own: %v", err)
		return false
	}
	_ = os.Chmod(s.runDir(), 0o700)
	f, err := os.OpenFile(filepath.Join(s.runDir(), "lock"), os.O_CREATE|os.O_RDWR, 0o600)
	if err != nil {
		s.Log("own: %v", err)
		return false
	}
	if syscall.Flock(int(f.Fd()), syscall.LOCK_EX|syscall.LOCK_NB) != nil {
		f.Close()
		return false
	}
	_ = os.Remove(s.socket()) // left over from a copy that didn't close properly
	l, err := net.Listen("unix", s.socket())
	if err != nil {
		s.Log("own: %v", err)
		f.Close()
		return false
	}
	s.own = &owner{f, l}
	go func() {
		for {
			c, err := l.Accept()
			if err != nil {
				return
			}
			go s.serve(c, stop)
		}
	}()
	return true
}

// Disown lets another copy take over.
func (s *Server) Disown() {
	ownMu.Lock()
	defer ownMu.Unlock()
	if s.own != nil {
		s.own.listen.Close()
		s.own.lock.Close()
		s.own = nil
	}
}

// Follow shows and controls the server that another copy runs.
func (s *Server) Follow() bool {
	if s.Following() {
		return true
	}
	c, err := net.DialTimeout("unix", s.socket(), 2*time.Second)
	return err == nil && s.follow(c) == nil
}

// InBackground reports whether the server runs apart from this window.
func InBackground() bool { return linuxAutoStart() }

// RunInBackground hands the server to the system and follows it.
func (s *Server) RunInBackground() error {
	if err := linuxSetAutoStart(true); err != nil { // in case the app was moved
		return err
	}
	s.Disown()
	_ = systemctl("reset-failed", unitName)
	if err := systemctl("restart", unitName); err != nil {
		return &UserError{Msg: "The server couldn't be started in the background.", Err: err}
	}
	for range 40 {
		if s.Follow() {
			return nil
		}
		time.Sleep(250 * time.Millisecond)
	}
	return &UserError{Msg: "The server didn't answer after starting in the background. The log may say why.", Err: errors.New("no answer on " + s.socket())}
}

func systemctl(args ...string) error {
	cmd := exec.Command("systemctl", append([]string{"--user"}, args...)...)
	cmd.Env = os.Environ()
	if os.Getenv("XDG_RUNTIME_DIR") == "" {
		cmd.Env = append(cmd.Env, fmt.Sprintf("XDG_RUNTIME_DIR=/run/user/%d", os.Getuid()))
	}
	if out, err := cmd.CombinedOutput(); err != nil {
		return fmt.Errorf("systemctl %s: %w: %s", strings.Join(args, " "), err, strings.TrimSpace(string(out)))
	}
	return nil
}

func unitPath() string {
	cfg, _ := os.UserConfigDir()
	return filepath.Join(cfg, "systemd", "user", unitName)
}

func linuxAutoStart() bool {
	_, err := os.Lstat(filepath.Join(filepath.Dir(unitPath()), "default.target.wants", unitName))
	return err == nil
}

// linuxSetAutoStart uses a service of the host's own account, so it needs no
// administrator rights. "Lingering" is what lets that start before anyone
// signs in.
func linuxSetAutoStart(on bool) error {
	if !on {
		if !linuxAutoStart() {
			return nil
		}
		return systemctl("disable", unitName) // a running server stays on
	}
	self, err := selfPath()
	if err != nil {
		return err
	}
	unit := unitText(self)
	if old, _ := os.ReadFile(unitPath()); string(old) != unit {
		if err := os.MkdirAll(filepath.Dir(unitPath()), 0o755); err != nil {
			return err
		}
		if err := writeFileAtomic(unitPath(), []byte(unit)); err != nil {
			return err
		}
		if err := systemctl("daemon-reload"); err != nil {
			return &UserError{Msg: "This Linux can't run the server in the background, because that needs systemd.", Err: err}
		}
	}
	me, err := user.Current()
	if err != nil {
		return err
	}
	if _, err := os.Stat("/var/lib/systemd/linger/" + me.Username); err != nil {
		if out, err := exec.Command("loginctl", "--no-ask-password", "enable-linger").CombinedOutput(); err != nil {
			return &UserError{Msg: "Linux wants your permission first. Open a terminal, run this once, then try again: sudo loginctl enable-linger " + me.Username,
				Err: fmt.Errorf("%w: %s", err, strings.TrimSpace(string(out)))}
		}
	}
	return systemctl("enable", unitName)
}

// unitText describes the service. Only the app gets the signal to stop; it
// then lets the server save.
func unitText(self string) string {
	quoted := `"` + strings.NewReplacer(`\`, `\\`, `"`, `\"`, `%`, `%%`, `$`, `$$`).Replace(self) + `"`
	return `[Unit]
Description=Neoplex Server
StartLimitIntervalSec=1800
StartLimitBurst=4

[Service]
ExecStart=` + quoted + ` ` + ServiceArg + `
KillMode=mixed
TimeoutStopSec=180
Restart=on-failure
RestartSec=20

[Install]
WantedBy=default.target
`
}

// replaceLinux unpacks the new program next to this one, swaps the two and
// becomes the new one, as the same process.
func replaceLinux(self string, fetch func(dest string) error) error {
	tmp, err := os.MkdirTemp(filepath.Dir(self), ".neoplex-update-")
	if err != nil {
		return fmt.Errorf("%w: %w", errCantUpdate, err)
	}
	defer os.RemoveAll(tmp)
	archive, fresh, old := filepath.Join(tmp, updateFile()), filepath.Join(tmp, "new"), filepath.Join(tmp, "old")
	if err := fetch(archive); err != nil {
		return err
	}
	if err := untarOne(archive, "neoplex-server", fresh); err != nil {
		return fmt.Errorf("unpacking: %w", err)
	}
	if out, err := exec.Command(fresh, "--version").CombinedOutput(); err != nil {
		return fmt.Errorf("the new app doesn't run: %w: %s", err, out)
	}
	if err := swap(self, fresh, old); err != nil {
		return err
	}
	_ = os.RemoveAll(tmp) // Exec doesn't come back
	_ = os.Unsetenv(SelfEnv)
	return syscall.Exec(self, append([]string{self}, relaunchArgs()...), os.Environ())
}

// untarOne takes a single program out of a .tar.gz.
func untarOne(archive, name, dest string) error {
	f, err := os.Open(archive)
	if err != nil {
		return err
	}
	defer f.Close()
	z, err := gzip.NewReader(f)
	if err != nil {
		return err
	}
	for t := tar.NewReader(z); ; {
		h, err := t.Next()
		if err != nil {
			return fmt.Errorf("%s: %w", name, err)
		}
		if h.Typeflag != tar.TypeReg || filepath.Base(h.Name) != name {
			continue
		}
		out, err := os.OpenFile(dest, os.O_CREATE|os.O_EXCL|os.O_WRONLY, 0o755)
		if err != nil {
			return err
		}
		_, err = io.Copy(out, t)
		return errors.Join(err, out.Close())
	}
}

// ToTerminal continues without a window after that failed. It only comes
// back if there's no terminal to continue in.
func ToTerminal(why error) {
	self := os.Getenv(SelfEnv)
	if _, err := unix.IoctlGetTermios(int(os.Stdin.Fd()), unix.TCGETS); err != nil || self == "" {
		return
	}
	fmt.Fprintln(os.Stderr, "The window can't open here, so this continues in the terminal:", why)
	_ = syscall.Exec(self, []string{self, "--terminal"}, os.Environ())
}

//go:embed neoplex-server.png
var menuIcon []byte

// AddToMenu lets the host find the app among the others next time.
func AddToMenu() {
	self := os.Getenv(SelfEnv)
	home, err := os.UserHomeDir()
	if self == "" || err != nil {
		return
	}
	data := os.Getenv("XDG_DATA_HOME")
	if !filepath.IsAbs(data) {
		data = filepath.Join(home, ".local", "share")
	}
	icon := filepath.Join(data, "icons", "neoplex-server.png")
	exec := `"` + strings.NewReplacer(`\`, `\\\\`, `"`, `\\"`, "`", "\\\\`", `$`, `\\$`, `%`, `%%`).Replace(self) + `"`
	entry := "[Desktop Entry]\nType=Application\nName=Neoplex Server\nComment=Install, update and run the Neoplex server\nExec=" +
		exec + "\nIcon=" + icon + "\nTerminal=false\nCategories=Game;\nStartupWMClass=" + menuID + "\n"
	for p, b := range map[string][]byte{icon: menuIcon, filepath.Join(data, "applications", menuID+".desktop"): []byte(entry)} {
		if old, _ := os.ReadFile(p); string(old) == string(b) || os.MkdirAll(filepath.Dir(p), 0o755) != nil {
			continue
		}
		_ = writeFileAtomic(p, b)
	}
}

// menuID is also the window's class (see build-linux.sh).
const menuID = "dev.neoplex.server"
