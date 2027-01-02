// Package terminal is Neoplex Server without a window: for a PC with no
// screen, and for the background service.
package terminal

import (
	"bufio"
	"context"
	"errors"
	"fmt"
	"io"
	"os"
	"os/signal"
	"slices"
	"strings"
	"syscall"
	"time"

	"neoplex.dev/launcher/core"
)

const help = `Neoplex Server installs, updates and runs the Neoplex Minecraft server.

  neoplex-server             open the window, or this if there's no screen
  neoplex-server --terminal  stay in the terminal
  sudo neoplex-server --setup
                             make the PC wait for the server to save when it
                             shuts down, and let it start before you sign in

While the server is on, type commands such as: auth whitelist add ONLINE Steve
  stop    save the world and stop the server
  Ctrl+C  leave a server that runs in the background, or stop it if it doesn't
`

// Main does what the arguments say and returns the exit code.
func Main(version string, args []string) int {
	switch {
	case slices.Contains(args, "--version"):
		fmt.Println(core.ServerTitle(), version)
		return 0
	case slices.Contains(args, "--help"), slices.Contains(args, "-h"):
		fmt.Print(strings.ReplaceAll(strings.ReplaceAll(help, "Neoplex Server", core.ServerTitle()), "neoplex-server", core.ServerBinName()))
		return 0
	}
	if slices.Contains(args, core.SetupArg) { // before anything makes files as root
		if err := core.SetUp(); err != nil {
			fmt.Fprintln(os.Stderr, describe(err))
			return 1
		}
		fmt.Println("Done. When this PC shuts down, it now waits for the server to save.")
		return 0
	}
	s, err := core.NewServer()
	if err != nil {
		fmt.Fprintln(os.Stderr, err)
		return 1
	}
	if slices.Contains(args, core.ServiceArg) {
		s.Log("%s %s, in the background", core.ServerTitle(), version)
		err = service(s, version, args)
	} else {
		s.Log("%s %s, in a terminal", core.ServerTitle(), version)
		t := &term{Server: s, in: bufio.NewReader(os.Stdin)}
		err = t.run(version, args)
	}
	if err != nil {
		s.Log("%v", err)
		fmt.Fprintln(os.Stderr, "\n"+describe(err))
		return 1
	}
	return 0
}

func describe(err error) string {
	var u *core.UserError
	if !errors.As(err, &u) {
		return err.Error()
	}
	if u.Command != "" {
		return u.Msg + "\n" + u.Command
	}
	if u.Err != nil {
		return u.Msg + "\n(" + u.Err.Error() + ")"
	}
	return u.Msg
}

// signals ends ctx, which is what stops an install or the server.
func signals() (context.Context, context.CancelFunc) {
	return signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM, syscall.SIGHUP)
}

// updateSelf only comes back if this copy stays. It returns the version that
// it couldn't get, if any.
func updateSelf(ctx context.Context, s *core.Server, version string, args []string) string {
	if version == "dev" || slices.Contains(args, core.UpdatedArg) {
		return ""
	}
	ctx, cancel := context.WithTimeout(ctx, 3*time.Minute)
	defer cancel()
	v := core.NewerLauncher(ctx, version)
	if v != "" {
		s.Log("updating from %s to %s", version, v)
		s.Log("app update: %v", s.UpdateSelf(ctx, v))
	}
	return v
}

// service updates and runs the server until it's stopped. The system starts
// it again after an error.
func service(s *core.Server, version string, args []string) error {
	ctx, cancel := signals()
	defer cancel()
	if !s.Own(func() { cancel(); s.Stop() }) {
		return errors.New("another copy of " + core.ServerTitle() + " is open, so this one can't run the server")
	}
	s.Hold(true)
	defer time.Sleep(time.Second) // so that followers hear how it ended
	updateSelf(ctx, s, version, args)
	if s.InstalledVersion() == "" || !s.EULAAccepted() {
		s.Hold(false)
		s.Log("nothing to run: open %s and finish the setup first", core.ServerTitle())
		return nil
	}
	go func() { <-ctx.Done(); s.Stop() }()
	for {
		step := ""
		note, err := s.Prepare(ctx, false, func(p core.Progress) {
			if w, _, _ := strings.Cut(p.Step, ":"); w != step {
				step = w
				s.Say(p.Step)
			}
		})
		if err == nil {
			if note != "" {
				s.Say(note)
			}
			err = ctx.Err()
		}
		if err == nil {
			err = s.Run(ctx)
		}
		if err != nil {
			if ctx.Err() == nil {
				s.Say(describe(err))
				s.Hold(false)
				return err
			}
			s.Leave()
			return nil
		}
		s.Wait()
		st := s.Status()
		if ctx.Err() == nil && !st.Crashed && !st.StopAsked && s.ConsumeUpdateRestart() {
			s.Log("update restart requested by in-game /update")
			s.Say("Restarting to install a Neoplex update...")
			s.Hold(true)
			continue
		}
		if st.Crashed {
			return errors.New("the server stopped by itself")
		}
		return nil
	}
}

type term struct {
	*core.Server
	in    *bufio.Reader
	shown int // lines of the console already printed
}

func (t *term) ask(question string) (string, error) {
	fmt.Print(question)
	l, err := t.in.ReadString('\n')
	if err != nil && l == "" {
		if err == io.EOF {
			err = errors.New("stopped, because there was no answer")
		}
		return "", err
	}
	return strings.TrimSpace(l), nil
}

func (t *term) run(version string, args []string) error {
	if !t.Own(t.Stop) {
		if t.Follow() && t.Status().Phase != core.Stopped {
			fmt.Println("The server is already running.")
			return t.console(true)
		}
		return &core.UserError{Msg: core.ServerTitle() + " is already open in another window or terminal."}
	}
	first := t.InstalledVersion() == ""
	if first && os.Geteuid() == 0 {
		fmt.Println("Careful: you're root, so the server and its mods could change anything on this PC. A normal account is safer: press Ctrl+C, sign in to one and start again.")
	}
	ready, err := t.prepare(version, args, first)
	if err != nil || !ready {
		return err
	}
	if first && !core.InBackground() {
		a, err := t.ask("\nStart the server when this PC turns on, and keep it running when you close this terminal? [Y/n] ")
		if err != nil {
			return err
		}
		if a == "" || strings.EqualFold(a[:1], "y") {
			if err := core.SetAutoStart(true); err != nil {
				fmt.Println(describe(err))
				fmt.Println("For now, the server only runs while this terminal is open.")
			}
		}
	}
	if core.InBackground() {
		if err := t.RunInBackground(); err != nil {
			return err
		}
		return t.console(true)
	}
	if err := t.Run(context.Background()); err != nil {
		return err
	}
	return t.console(false)
}

// prepare gets everything in place, asking what it has to.
func (t *term) prepare(version string, args []string, first bool) (ready bool, err error) {
	if first {
		a, err := t.ask("Install the Neoplex server in " + t.Dir() + "?\nPress Enter, or type another folder: ")
		if err != nil {
			return false, err
		}
		if a == "" {
			a = t.Dir()
		}
		if home, _ := os.UserHomeDir(); strings.HasPrefix(a, "~/") {
			a = home + a[1:]
		}
		if !strings.HasPrefix(a, "/") {
			return false, &core.UserError{Msg: "Type the whole path, starting with / or ~/."}
		}
		if err := t.SetDir(a, false); err != nil {
			return false, err
		}
		if t.Dir() != a {
			fmt.Println("The server goes in", t.Dir())
		}
	}
	ctx, cancel := signals()
	defer cancel()
	if v := updateSelf(ctx, t.Server, version, args); v != "" {
		fmt.Printf("%s %s is out, but this copy couldn't update itself: %s\n", core.ServerTitle(), v, core.ReleasesPageURL())
	}
	note, err := t.Prepare(ctx, false, progress())
	fmt.Println()
	if ctx.Err() != nil {
		fmt.Println("Stopped. Finished downloads are kept.")
		return false, nil
	}
	if err != nil {
		return false, err
	}
	if note != "" {
		fmt.Println(note)
	}
	if t.EULAAccepted() {
		return true, nil
	}
	cancel() // from here on, Ctrl+C just closes this
	a, err := t.ask("\nTo run a server you have to accept Minecraft's EULA: " + core.EULAURL + "\nType yes to accept it: ")
	if err != nil {
		return false, err
	}
	if !strings.EqualFold(a, "yes") {
		fmt.Println("Not accepted, so the server can't start.")
		return false, nil
	}
	return true, t.AcceptEULA()
}

// progress prints one line per step and keeps the last one up to date.
func progress() func(core.Progress) {
	last := ""
	var at time.Time
	return func(p core.Progress) {
		head, _, _ := strings.Cut(p.Step, ":")
		if head == last && time.Since(at) < 500*time.Millisecond {
			return
		}
		if head != last && last != "" {
			fmt.Println()
		}
		last, at = head, time.Now()
		fmt.Printf("\r\033[K%s", p.Step)
	}
}

// console prints what the server says and passes on what the host types,
// until the server stops.
func (t *term) console(background bool) error {
	if background {
		fmt.Println("Type stop to stop it. Ctrl+C closes this and leaves it running.")
		if c := core.SetupCommand(); c != "" {
			fmt.Println("This PC only gives the server a few seconds to save when it shuts down. To fix that, run this once in another terminal: " + c)
			fmt.Println("Until then, type stop before you turn the PC off.")
		}
	} else {
		fmt.Println("Type stop, or press Ctrl+C, to save the world and stop.")
	}
	ctx, cancel := signals()
	defer cancel()
	asked := ctx.Done()
	stopped := make(chan struct{})
	go func() { t.Wait(); close(stopped) }()
	go func() {
		for {
			l, err := t.in.ReadString('\n')
			if err != nil {
				return
			}
			if err := t.Send(l); err != nil {
				fmt.Println(err)
			}
		}
	}()
	tick := time.NewTicker(200 * time.Millisecond)
	defer tick.Stop()
	for {
		select {
		case <-asked:
			if background {
				fmt.Printf("\nThe server is still running. Open %s again to see it.\n", core.ServerBinName())
				return nil
			}
			asked = nil
			t.Stop()
		case <-stopped:
			t.print()
			st := t.Status()
			if !background && ctx.Err() == nil && !st.Crashed && !st.StopAsked && t.ConsumeUpdateRestart() {
				fmt.Println("Restarting to install a Neoplex update...")
				note, err := t.Prepare(ctx, false, progress())
				fmt.Println()
				if ctx.Err() != nil {
					fmt.Println("Stopped. Finished downloads are kept.")
					return nil
				}
				if err != nil {
					return err
				}
				if note != "" {
					fmt.Println(note)
				}
				if err := t.Run(ctx); err != nil {
					return err
				}
				stopped = make(chan struct{})
				go func() { t.Wait(); close(stopped) }()
				continue
			}
			if st.Crashed {
				return &core.UserError{Msg: "The server stopped by itself. The lines above usually say why."}
			}
			fmt.Println("The server is off.")
			return nil
		case <-tick.C:
			t.print()
		}
	}
}

func (t *term) print() {
	lines, total := t.Since(t.shown)
	t.shown = total
	for _, l := range lines {
		if !strings.HasPrefix(l, "> ") { // the host's own typing is on screen
			fmt.Println(l)
		}
	}
}
