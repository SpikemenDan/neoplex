package core

import (
	"errors"
	"fmt"
	"os"
	"os/exec"
	"os/user"
	"path/filepath"
	"regexp"
	"strconv"
	"strings"
	"time"
)

// SetupArg makes the PC wait for the server when it shuts down. It needs sudo.
const SetupArg = "--setup"

// shutdownWait is how long the PC gives the server to save, and enough is
// what the app is content with if someone else chose a limit. Ubuntu cuts off
// everything an account runs after 5 seconds, whatever our own service asks.
const (
	shutdownWait = 200 * time.Second
	enough       = 90 * time.Second
)

// SetupCommand is what the host has to run once so that turning the PC off
// can't cut off the server while it saves. It's empty if that's not needed.
func SetupCommand() string {
	if !linuxAutoStart() {
		return ""
	}
	if d, ok := shutdownLimit(os.Getuid()); !ok || d >= enough {
		return ""
	}
	return setupCommand()
}

// shutdownLimit is how long an account's programs get when the PC shuts down.
func shutdownLimit(uid int) (time.Duration, bool) {
	out, err := exec.Command("systemctl", "show", fmt.Sprintf("user@%d.service", uid), "-p", "TimeoutStopUSec", "--value").Output()
	if err != nil {
		return 0, false
	}
	return parseSpan(string(out))
}

func setupCommand() string {
	self, err := selfPath()
	if err != nil {
		return ""
	}
	home, _ := os.UserHomeDir()
	return "sudo " + shellPath(self, home) + " " + SetupArg
}

var plainPath = regexp.MustCompile(`^[A-Za-z0-9_./-]+$`)

// shellPath writes a path the way it can be typed in a terminal.
func shellPath(p, home string) string {
	if rest, ok := strings.CutPrefix(p, home+"/"); ok && home != "" && plainPath.MatchString(rest) {
		return "~/" + rest
	}
	if plainPath.MatchString(p) {
		return p
	}
	return "'" + strings.ReplaceAll(p, "'", `'\''`) + "'"
}

// parseSpan reads a time the way systemctl shows it, such as "1min 30s".
func parseSpan(s string) (time.Duration, bool) {
	s = strings.TrimSpace(s)
	if s == "infinity" {
		return 1 << 62, true
	}
	d, err := time.ParseDuration(strings.ReplaceAll(strings.ReplaceAll(s, "min", "m"), " ", ""))
	return d, err == nil
}

// SetUp is the part that needs sudo. It changes two things, both only for the
// account that called sudo: its programs get time to finish when the PC shuts
// down, and they may start before anyone signs in.
func SetUp() error {
	uid, err := strconv.Atoi(os.Getenv("SUDO_UID"))
	if os.Geteuid() != 0 || err != nil || uid <= 0 {
		return &UserError{Msg: "Run this with sudo, from the account that runs the server: " + setupCommand()}
	}
	u, err := user.LookupId(strconv.Itoa(uid))
	if err != nil {
		return err
	}
	dir := fmt.Sprintf("/etc/systemd/system/user@%d.service.d", uid)
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return err
	}
	conf := fmt.Sprintf("# Written by %s, so that the server can save when the PC shuts down.\n[Service]\nTimeoutStopSec=%d\n", ServerTitle(), int(shutdownWait.Seconds()))
	// The last name in the alphabet wins, and Ubuntu's is timeout.conf.
	if err := os.WriteFile(filepath.Join(dir, "zz-"+ServerBinName()+".conf"), []byte(conf), 0o644); err != nil {
		return err
	}
	for _, c := range [][]string{{"systemctl", "daemon-reload"}, {"loginctl", "enable-linger", u.Username}} {
		if out, err := exec.Command(c[0], c[1:]...).CombinedOutput(); err != nil {
			return &UserError{Msg: "Linux didn't accept the setting.", Err: errors.New(strings.TrimSpace(string(out)) + " (" + err.Error() + ")")}
		}
	}
	if d, ok := shutdownLimit(uid); !ok || d < enough {
		return &UserError{Msg: "The setting was saved, but this PC still doesn't wait long enough. Stop the server before you turn the PC off.", Err: fmt.Errorf("the limit is %v", d)}
	}
	return nil
}
