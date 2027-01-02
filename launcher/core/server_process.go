package core

import (
	"bufio"
	"bytes"
	"encoding/binary"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net"
	"os/exec"
	"regexp"
	"slices"
	"strings"
	"sync"
	"time"
)

type ServerPhase int

const (
	Stopped ServerPhase = iota
	Starting
	Running
	Stopping
)

// ServerStatus is what the window shows about the running server.
type ServerStatus struct {
	Phase       ServerPhase
	Online, Max int       // players
	Since       time.Time // when this phase began
	Crashed     bool      // it stopped without being asked to
	StopAsked   bool      // the host explicitly pressed Stop / closed the app
}

const keepLines = 400

// Process is the Java program that is the server.
type Process struct {
	// Changed is called, from any goroutine, when there's something new to show.
	Changed func()

	log    func(string, ...any)
	mu     sync.Mutex
	status ServerStatus
	lines  []string
	total  int     // how many lines there ever were
	held   bool    // Starting, but the program itself comes later; see hold
	remote *remote // set while another copy of the app runs the server
	cmd    *exec.Cmd
	stdin  io.WriteCloser
	done   chan struct{}
}

func (p *Process) Status() ServerStatus {
	p.mu.Lock()
	defer p.mu.Unlock()
	return p.status
}

// Lines are the last n lines of the console.
func (p *Process) Lines(n int) []string {
	p.mu.Lock()
	defer p.mu.Unlock()
	return slices.Clone(p.lines[max(0, len(p.lines)-n):])
}

// add puts a line on the console. The caller holds mu.
func (p *Process) add(l string) {
	p.total++
	if p.lines = append(p.lines, l); len(p.lines) > 2*keepLines {
		p.lines = slices.Clone(p.lines[keepLines:])
	}
}

// Say shows a line of our own on the console.
func (p *Process) Say(l string) {
	p.mu.Lock()
	p.add(l)
	p.mu.Unlock()
	p.notify()
}

// Hold shows the server as starting while it's still being updated.
func (p *Process) Hold(on bool) {
	p.mu.Lock()
	if on && p.status.Phase == Stopped {
		p.status, p.held = ServerStatus{Phase: Starting, Since: time.Now()}, true
	} else if !on && p.held {
		p.status, p.held = ServerStatus{Since: time.Now(), Crashed: true}, false
	}
	p.mu.Unlock()
	p.notify()
}

// Leave ends a Hold because the host asked for it, so nothing went wrong.
func (p *Process) Leave() {
	p.mu.Lock()
	if p.held {
		p.status, p.held = ServerStatus{Since: time.Now()}, false
	}
	p.mu.Unlock()
	p.notify()
}

// Since returns the lines after the first n, and how many there are by now.
func (p *Process) Since(n int) ([]string, int) {
	p.mu.Lock()
	defer p.mu.Unlock()
	return slices.Clone(p.lines[len(p.lines)-min(max(0, p.total-n), len(p.lines)):]), p.total
}

func (p *Process) notify() {
	if p.Changed != nil {
		p.Changed()
	}
}

func (p *Process) set(ph ServerPhase) {
	p.status.Phase, p.status.Since = ph, time.Now()
	p.log("server: %s", [...]string{"stopped", "starting", "running", "stopping"}[ph])
}

func (p *Process) start(java, dir string, port int, args ...string) error {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.status.Phase != Stopped && !p.held {
		return errors.New("the server is already running")
	}
	cmd := exec.Command(java, args...)
	cmd.Dir = dir
	hideWindow(cmd)
	ownGroup(cmd)
	in, err := cmd.StdinPipe()
	if err != nil {
		return err
	}
	out, err := cmd.StdoutPipe()
	if err != nil {
		return err
	}
	cmd.Stderr = cmd.Stdout
	if err := cmd.Start(); err != nil {
		return err
	}
	p.cmd, p.stdin, p.done, p.held = cmd, in, make(chan struct{}), false
	p.status = ServerStatus{}
	p.set(Starting)
	go keepAwake(cmd.Process.Pid, p.done)
	go p.watch(port, p.done)
	go p.read(cmd, out, p.done)
	return nil
}

var (
	ansi    = regexp.MustCompile("\x1b\\[[0-9;?]*[A-Za-z]")
	started = regexp.MustCompile(`: Done \([0-9.,]+s\)! For help`)
	broken  = regexp.MustCompile(`: Failed to start the minecraft server`)
	crash   = regexp.MustCompile(`: Encountered an unexpected exception`)
)

// hangAfter is how long a server that failed to start gets to close by
// itself. Some mods keep it open forever.
var hangAfter = 10 * time.Second

// read follows the console until the server is gone.
func (p *Process) read(cmd *exec.Cmd, out io.Reader, done chan struct{}) {
	r := bufio.NewReader(out)
	// Once players can chat, a line may be something they typed. So "broken",
	// which ends the program, only counts before the server first ran.
	ran, failed, ending := false, false, false
	for {
		l, err := r.ReadString('\n')
		if l = strings.TrimRight(ansi.ReplaceAllString(l, ""), "\r\n"); l != "" {
			p.mu.Lock()
			p.add(strings.ReplaceAll(l, "\t", "    "))
			if !ran && started.MatchString(l) {
				ran = true
				if p.status.Phase == Starting {
					p.set(Running)
				}
			}
			failed = failed || crash.MatchString(l)
			if !ran && (failed || broken.MatchString(l)) && !ending {
				ending = true
				p.log("server: failed to start")
				time.AfterFunc(hangAfter, func() { _ = cmd.Process.Kill() })
			}
			p.mu.Unlock()
			p.notify()
		}
		if err != nil {
			break
		}
	}
	err := cmd.Wait()
	p.mu.Lock()
	// /stop typed in the game also ends it without an error.
	stopAsked := p.status.StopAsked || p.status.Phase == Stopping
	crashed := p.status.Phase != Stopping && (err != nil || !ran || failed)
	p.log("server: exited: %v", err)
	p.set(Stopped)
	p.status.Crashed, p.status.StopAsked, p.status.Online = crashed, stopAsked, 0
	p.mu.Unlock()
	close(done)
	p.notify()
}

// watch asks the running server how many players are on.
func (p *Process) watch(port int, done chan struct{}) {
	for {
		select {
		case <-done:
			return
		case <-time.After(5 * time.Second):
		}
		if p.Status().Phase != Running {
			continue
		}
		online, most, err := pingServer(fmt.Sprintf("127.0.0.1:%d", port))
		if err != nil {
			continue // busy; the last answer stays
		}
		p.mu.Lock()
		fresh := p.status.Online != online || p.status.Max != most
		p.status.Online, p.status.Max = online, most
		p.mu.Unlock()
		if fresh {
			p.notify()
		}
	}
}

// Send types a command into the server's console.
func (p *Process) Send(command string) error {
	command = strings.TrimSpace(strings.TrimPrefix(strings.TrimSpace(command), "/"))
	if command == "" || strings.ContainsAny(command, "\r\n") {
		return nil
	}
	if command == "stop" {
		p.Stop()
		return nil
	}
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.status.Phase == Stopped || p.held {
		return errors.New("the server isn't running")
	}
	if p.remote != nil {
		return p.remote.ask(request{Command: command})
	}
	p.add("> " + command)
	_, err := io.WriteString(p.stdin, command+"\n")
	return err
}

// Stop asks the server to save the world and close.
func (p *Process) Stop() {
	p.mu.Lock()
	if p.remote != nil {
		_ = p.remote.ask(request{Stop: true})
	} else if !p.held && (p.status.Phase == Starting || p.status.Phase == Running) {
		p.status.StopAsked = true
		p.set(Stopping)
		_, _ = io.WriteString(p.stdin, "stop\n")
	}
	p.mu.Unlock()
	p.notify()
}

// Kill ends a server that doesn't answer. What it hadn't saved is lost.
func (p *Process) Kill() {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.remote != nil {
		_ = p.remote.ask(request{Kill: true})
	} else if p.status.Phase == Stopping {
		p.log("server: forced to stop")
		_ = p.cmd.Process.Kill()
	}
}

// Wait returns once the server is gone.
func (p *Process) Wait() {
	p.mu.Lock()
	done := p.done
	p.mu.Unlock()
	if done != nil {
		<-done
	}
}

// pingServer does what the multiplayer screen does to show the player count.
func pingServer(addr string) (online, most int, err error) {
	c, err := net.DialTimeout("tcp", addr, 3*time.Second)
	if err != nil {
		return 0, 0, err
	}
	defer c.Close()
	_ = c.SetDeadline(time.Now().Add(5 * time.Second))
	host := "localhost"
	hello := binary.AppendUvarint([]byte{0}, 767) // Minecraft 1.21.1
	hello = append(hello, byte(len(host)))
	hello = append(hello, host...)
	hello = append(hello, 0, 0, 1) // port, then "status, please"
	if _, err := c.Write(append(append([]byte{byte(len(hello))}, hello...), 1, 0)); err != nil {
		return 0, 0, err
	}
	r := bufio.NewReader(c)
	size, err := binary.ReadUvarint(r)
	if err != nil || size > 1<<20 {
		return 0, 0, fmt.Errorf("odd answer (%d bytes): %w", size, err)
	}
	b := make([]byte, size)
	if _, err := io.ReadFull(r, b); err != nil {
		return 0, 0, err
	}
	i := bytes.IndexByte(b, '{')
	if i < 0 {
		return 0, 0, errors.New("odd answer")
	}
	var st struct{ Players struct{ Online, Max int } }
	if err := json.Unmarshal(b[i:], &st); err != nil {
		return 0, 0, err
	}
	return st.Players.Online, st.Players.Max, nil
}
