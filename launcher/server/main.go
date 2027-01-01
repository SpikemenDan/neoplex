// Neoplex Server installs, updates and runs the Neoplex Minecraft server for
// its host. It's the sister of the Neoplex Launcher, which is for players.
package main

import (
	"context"
	"errors"
	"os"
	"path/filepath"
	"runtime"
	"slices"
	"sync"
	"time"

	"gioui.org/app"
	"gioui.org/op"

	"neoplex.dev/launcher/core"
	"neoplex.dev/launcher/look"
)

// version is set by the build (-ldflags "-X main.version=...").
var version = "dev"

type phase int

const (
	idle phase = iota // nothing is being installed; the server may be on or off
	working
	failed // err is set
)

// model is what the window shows, together with the server's own status.
type model struct {
	mu        sync.Mutex
	phase     phase
	progress  core.Progress
	err       *core.UserError
	note      string
	installed string
	latest    string // pack version online, "" while unknown
	minecraft string   // the game version
	newer     string   // newer version of this app, if any
	branch    string   // active pack branch (beta channel only)
	branches  []string // selectable pack branches (beta channel only)
	accepted  bool     // the EULA
	autoStart bool
	picking   bool // the folder window is open
	picked    string
	setup     string // a command the host still has to run
	closing   bool   // the host tried to close the window while the server is on
	quit      bool   // close once the server is off
	seen      core.ServerPhase
}

type host struct {
	core *core.Server
	win  *app.Window
	m    model
	stop context.CancelFunc // of the current install, under m.mu
}

func (h *host) update(f func(*model)) {
	h.m.mu.Lock()
	f(&h.m)
	h.m.mu.Unlock()
	h.win.Invalidate()
}

func main() {
	core.Product = "Server"
	if slices.Contains(os.Args[1:], "--probe") {
		return // on Linux, this only checks that a window is possible
	}
	if !core.SingleInstance() {
		return
	}
	c, err := core.NewServer()
	if err != nil {
		panic(err)
	}
	c.Log("%s %s", core.ServerTitle(), version)
	go core.CleanUpUpdate()
	h := &host{core: c, win: new(app.Window)}
	c.Changed = h.serverChanged
	if !c.Own(h.stopServer) {
		c.Follow()
	}
	go core.AddToMenu()
	h.m.minecraft = "1.21.1"
	if core.IsBeta() {
		h.m.branch = c.PackBranch()
		h.m.branches = []string{h.m.branch}
	}
	h.refresh(&h.m)
	if h.m.autoStart {
		if err := core.SetAutoStart(true); err != nil { // in case the app was moved
			c.Log("start with the PC: %v", err)
		}
	}
	winIcon := look.HostIcon
	if core.IsBeta() {
		look.UseBetaTheme()
		winIcon = look.BetaHostIcon
	}
	fixed := look.NewFixed(h.win, core.ServerTitle(), winIcon)
	go h.opened()
	go h.watchSetup()
	go func() {
		err := h.run(fixed)
		// The window can also go away without asking, so never leave the
		// server without one.
		if !c.Following() {
			c.Stop()
			c.Wait()
		}
		if err != nil {
			c.Log("window: %v", err)
			core.ToTerminal(err)
			os.Exit(1)
		}
		os.Exit(0)
	}()
	app.Main()
}

func (h *host) run(fixed *look.Fixed) error {
	ui := newUI(h)
	var ops op.Ops
	for {
		e := h.win.Event()
		fixed.Watch(e)
		switch e := e.(type) {
		case app.DestroyEvent:
			return e.Err
		case *app.ClosingEvent:
			if h.core.Status().Phase != core.Stopped && !h.core.Following() {
				e.Abort()
				h.update(func(m *model) { m.closing = !m.quit })
			}
		case app.FrameEvent:
			gtx := fixed.Context(&ops, e)
			fixed.Layout(gtx, ui.Look, ui.layout)
			e.Frame(gtx.Ops)
			fixed.Drawn(e)
		}
	}
}

// refresh reads what's on disk.
func (h *host) refresh(m *model) {
	m.installed, m.accepted, m.autoStart = h.core.InstalledVersion(), h.core.EULAAccepted(), core.AutoStart()
}

// watchSetup notices when the host has run the command that the window shows.
func (h *host) watchSetup() {
	for ; runtime.GOOS == "linux"; time.Sleep(15 * time.Second) {
		c := core.SetupCommand()
		h.update(func(m *model) { m.setup = c })
	}
}

// serverChanged runs when the server says something, starts or stops.
func (h *host) serverChanged() {
	ph := h.core.Status().Phase
	off := ph == core.Stopped
	h.m.mu.Lock()
	if ph == core.Running && h.m.seen != ph && h.core.Following() {
		h.refresh(&h.m) // the copy that runs it may have updated it
	}
	h.m.seen = ph
	if off {
		h.m.closing = false
	}
	quit := off && h.m.quit
	h.m.mu.Unlock()
	if quit {
		os.Exit(0)
	}
	h.win.Invalidate()
}

// opened updates this app if there's a new one, starts the server if that's
// what the app was opened for, and keeps looking for new versions.
func (h *host) opened() {
	if version != "dev" {
		ctx, cancel := context.WithTimeout(context.Background(), 40*time.Second)
		if v := core.NewerLauncher(ctx, version); v != "" {
			h.updateSelf(v)
		}
		cancel()
	}
	if slices.Contains(os.Args[1:], core.StartArg) && h.core.InstalledVersion() != "" {
		h.start(run)
	}
	if core.IsBeta() {
		ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
		branches := core.FetchBranches(ctx)
		cancel()
		if cur := h.core.PackBranch(); !slices.Contains(branches, cur) {
			branches = append(branches, cur)
		}
		h.update(func(m *model) { m.branches = branches })
	}
	for {
		ctx, cancel := context.WithTimeout(context.Background(), 40*time.Second)
		if p, err := h.core.FetchPack(ctx); err == nil {
			h.update(func(m *model) { m.latest, m.minecraft = p.Version, p.Minecraft })
		} else {
			h.core.Log("update check: %v", err)
		}
		cancel()
		time.Sleep(30 * time.Minute)
	}
}

func (h *host) setBranch(branch string) {
	if !core.IsBeta() {
		return
	}
	if err := h.core.SetPackBranch(branch); err != nil {
		h.core.Log("branch: %v", err)
		return
	}
	chosen := h.core.PackBranch()
	h.update(func(m *model) { m.branch, m.latest, m.note = chosen, "", "" })
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
		defer cancel()
		if p, err := h.core.FetchPack(ctx); err == nil {
			h.update(func(m *model) {
				if m.branch == chosen {
					m.latest, m.minecraft = p.Version, p.Minecraft
				}
			})
		} else {
			h.core.Log("branch check (%s): %v", chosen, err)
		}
	}()
}

// updateSelf replaces this app with version v and closes it. If that can't be
// done, the window shows a link to the download instead. The server is never
// on at this point, and it doesn't try again right after an update, so a bad
// release can't make the app restart forever.
func (h *host) updateSelf(v string) {
	if !slices.Contains(os.Args[1:], core.UpdatedArg) {
		if ctx, ok := h.begin("Updating " + core.ServerTitle()); ok {
			ctx, cancel := context.WithTimeout(ctx, 3*time.Minute)
			defer cancel()
			h.core.Log("updating from %s to %s", version, v)
			err := h.core.UpdateSelf(ctx, v)
			if err == nil {
				os.Exit(0)
			}
			h.core.Log("app update: %v", err)
			h.update(func(m *model) { m.phase = idle })
		}
	}
	h.update(func(m *model) { m.newer = v })
}

// stopServer is for another copy of the app that follows this one.
func (h *host) stopServer() {
	h.cancel()
	h.core.Stop()
}

// begin shows that work has started, unless something else is going on.
func (h *host) begin(step string) (ctx context.Context, ok bool) {
	if !h.core.Own(h.stopServer) {
		if !h.core.Follow() || h.core.Status().Phase == core.Stopped {
			h.fail(&core.UserError{Msg: core.ServerTitle() + " is already open in another window or terminal. Use that one, or close it first."})
		}
		return nil, false
	}
	ctx, cancel := context.WithCancel(context.Background())
	h.update(func(m *model) {
		if ok = m.phase != working && !m.picking && h.core.Status().Phase == core.Stopped; ok {
			h.stop = cancel
			m.phase, m.err, m.note = working, nil, ""
			m.progress = core.Progress{Step: step}
		}
	})
	if !ok {
		cancel()
	}
	return ctx, ok
}

// job is what an install or update was started for.
type job int

const (
	run    job = iota // starts the server at the end
	renew             // only updates; the button then says Start
	repair            // checks every file
)

func (h *host) start(j job) {
	ctx, ok := h.begin("Checking for updates")
	if !ok {
		return
	}
	go func() {
		defer h.cancel()
		note, err := h.core.Prepare(ctx, j == repair, func(p core.Progress) {
			h.update(func(m *model) { m.progress = p })
		})
		if err == nil && j == run && h.core.EULAAccepted() {
			h.update(func(m *model) { m.progress = core.Progress{Step: "Starting the server"} })
			if core.InBackground() {
				err = h.core.RunInBackground()
			} else {
				err = h.core.Run(ctx)
			}
		}
		h.update(func(m *model) {
			h.refresh(m)
			switch {
			case errors.Is(err, context.Canceled):
				m.phase, m.note = idle, "Stopped. Finished downloads are kept."
			case err != nil:
				m.phase, m.err = failed, asUserError(err)
			case j == repair:
				m.phase, m.note, m.latest = idle, "Everything checked. The server is ready.", m.installed
			case j == renew:
				m.phase, m.note = idle, note
				if note == "" { // it was checked just now
					m.latest = m.installed
				}
			default:
				m.phase, m.note = idle, note
			}
		})
	}()
}

// install confirms the folder on screen, then installs or updates.
func (h *host) install() {
	if h.core.Settings.Dir == "" && !h.setDir(h.core.Dir(), true) {
		return
	}
	h.start(run)
}

// accept is the host agreeing to the EULA.
func (h *host) accept() {
	if err := h.core.AcceptEULA(); err != nil {
		h.fail(err)
		return
	}
	h.update(h.refresh)
	h.start(run)
}

// cancel stops the current install.
func (h *host) cancel() {
	h.m.mu.Lock()
	defer h.m.mu.Unlock()
	if h.stop != nil {
		h.stop()
	}
}

func (h *host) choose() {
	from := filepath.Dir(h.core.Dir())
	h.update(func(m *model) { m.picking = true })
	go func() {
		dir, err := core.PickFolder("Choose or make a folder for the server", from)
		h.update(func(m *model) { m.picking, m.picked = false, dir })
		if err != nil {
			h.fail(err)
		}
	}()
}

func (h *host) setDir(dir string, exact bool) bool {
	if err := h.core.SetDir(dir, exact); err != nil {
		h.fail(err)
		return false
	}
	h.update(func(m *model) {
		m.phase, m.err, m.note = idle, nil, ""
		h.refresh(m)
	})
	return true
}

func (h *host) setAutoStart(on bool) {
	if err := core.SetAutoStart(on); err != nil {
		h.fail(err)
	}
	h.update(func(m *model) { m.autoStart = core.AutoStart() })
}

func (h *host) open(target string) {
	if err := core.OpenPath(target); err != nil {
		h.fail(err)
	}
}

func (h *host) fail(err error) {
	h.core.Log("%v", err)
	h.update(func(m *model) { m.phase, m.err = failed, asUserError(err) })
}

func asUserError(err error) *core.UserError {
	var u *core.UserError
	if errors.As(err, &u) {
		return u
	}
	return &core.UserError{Msg: "Something went wrong.", Err: err}
}
