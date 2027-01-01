// Neoplex Launcher installs and updates the Neoplex modpack, then opens the
// official Minecraft Launcher, where the player signs in and plays.
package main

import (
	"context"
	_ "embed"
	"encoding/base64"
	"errors"
	"os"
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

//go:embed assets/icon128.png
var profileIcon []byte

//go:embed assets/icon128-beta.png
var betaProfileIcon []byte

type phase int

const (
	idle phase = iota
	working
	ready  // the Minecraft Launcher was opened
	failed // err is set
)

// model is what the window shows. The worker changes it under mu.
type model struct {
	mu        sync.Mutex
	phase     phase
	progress  core.Progress
	err       *core.UserError
	note      string
	installed string
	latest    string // pack version online, "" while unknown
	options   []core.Option
	minecraft string   // the game version
	newer     string   // newer launcher version, if any
	branch    string   // active pack branch (beta channel only)
	branches  []string // selectable pack branches (beta channel only)
	pick      *picked
	picking   bool // the folder window is open
}

// picked is a folder chosen in the folder window. The screen loop applies it,
// because it owns the settings.
type picked struct {
	minecraft bool // the Minecraft folder rather than the Neoplex one
	exact     bool // use dir as it is, without making a folder inside
	dir       string
	err       error
}

type launcher struct {
	core *core.App
	win  *app.Window
	m    model
	stop context.CancelFunc // of the current work, under m.mu
}

func (l *launcher) update(f func(*model)) {
	l.m.mu.Lock()
	f(&l.m)
	l.m.mu.Unlock()
	l.win.Invalidate()
}

func main() {
	if !core.SingleInstance() {
		return
	}
	iconData := profileIcon
	winIcon := look.PlayerIcon
	if core.IsBeta() {
		look.UseBetaTheme()
		iconData = betaProfileIcon
		winIcon = look.BetaPlayerIcon
	}
	c, err := core.New("data:image/png;base64," + base64.StdEncoding.EncodeToString(iconData))
	if err != nil {
		panic(err)
	}
	c.Log("%s %s", core.PlayerTitle(), version)
	go core.CleanUpUpdate()
	c.TidyProfiles()
	l := &launcher{core: c, win: new(app.Window)}
	l.m.installed, l.m.minecraft = c.InstalledVersion(), "1.21.1"
	if core.IsBeta() {
		l.m.branch = c.PackBranch()
		l.m.branches = []string{l.m.branch}
	}
	fixed := look.NewFixed(l.win, core.PlayerTitle(), winIcon)
	go l.checkOnline()
	go func() {
		if err := l.run(fixed); err != nil {
			c.Log("window: %v", err)
			os.Exit(1)
		}
		os.Exit(0)
	}()
	app.Main()
}

func (l *launcher) run(fixed *look.Fixed) error {
	ui := newUI(l)
	var ops op.Ops
	for {
		e := l.win.Event()
		fixed.Watch(e)
		switch e := e.(type) {
		case app.DestroyEvent:
			return e.Err
		case app.FrameEvent:
			gtx := fixed.Context(&ops, e)
			fixed.Layout(gtx, ui.Look, ui.layout)
			e.Frame(gtx.Ops)
			fixed.Drawn(e)
		}
	}
}

// checkOnline updates the launcher if there's a new one, then fills in what's
// new in the pack, without holding up the window.
func (l *launcher) checkOnline() {
	ctx, cancel := context.WithTimeout(context.Background(), 40*time.Second)
	defer cancel()
	if version != "dev" {
		if v := core.NewerLauncher(ctx, version); v != "" {
			l.updateSelf(v)
			ctx, cancel = context.WithTimeout(context.Background(), 40*time.Second)
			defer cancel()
		}
	}
	if core.IsBeta() {
		branches := core.FetchBranches(ctx)
		if cur := l.core.PackBranch(); !slices.Contains(branches, cur) {
			branches = append(branches, cur)
		}
		l.update(func(m *model) { m.branches = branches })
	}
	if p, err := l.core.FetchPack(ctx); err == nil {
		l.update(func(m *model) { m.latest, m.options, m.minecraft = p.Version, p.Options, p.Minecraft })
	} else {
		l.core.Log("startup check: %v", err)
	}
}

func (l *launcher) setBranch(branch string) {
	if !core.IsBeta() {
		return
	}
	if err := l.core.SetPackBranch(branch); err != nil {
		l.core.Log("branch: %v", err)
		return
	}
	chosen := l.core.PackBranch()
	l.update(func(m *model) { m.branch, m.latest, m.note = chosen, "", "" })
	go func() {
		ctx, cancel := context.WithTimeout(context.Background(), 20*time.Second)
		defer cancel()
		if p, err := l.core.FetchPack(ctx); err == nil {
			l.update(func(m *model) {
				if m.branch == chosen {
					m.latest, m.options, m.minecraft = p.Version, p.Options, p.Minecraft
				}
			})
		} else {
			l.core.Log("branch check (%s): %v", chosen, err)
		}
	}()
}

// updateSelf replaces this app with version v and closes it. If that can't be
// done, the window shows a link to the download instead. It never interrupts
// an install, and it doesn't try again right after an update, so a bad
// release can't make the app restart forever.
func (l *launcher) updateSelf(v string) {
	if !slices.Contains(os.Args[1:], core.UpdatedArg) {
		if ctx, ok := l.begin("Updating the launcher"); ok {
			ctx, cancel := context.WithTimeout(ctx, 3*time.Minute)
			defer cancel()
			l.core.Log("updating the launcher from %s to %s", version, v)
			err := l.core.UpdateSelf(ctx, v)
			if err == nil {
				os.Exit(0)
			}
			l.core.Log("launcher update: %v", err)
			l.update(func(m *model) { m.phase = idle })
		}
	}
	l.update(func(m *model) { m.newer = v })
}

// begin shows that work has started, unless something else is going on. The
// Stop button cancels the context.
func (l *launcher) begin(step string) (ctx context.Context, ok bool) {
	ctx, cancel := context.WithCancel(context.Background())
	l.update(func(m *model) {
		if ok = m.phase != working && !m.picking; ok {
			l.stop = cancel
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
	play   job = iota // opens the Minecraft Launcher at the end
	renew             // only installs or updates; the button then says Play
	repair            // checks every file
)

func (l *launcher) start(j job) {
	ctx, ok := l.begin("Checking for updates")
	if !ok {
		return
	}
	go func() {
		defer l.cancel()
		note, err := l.core.Prepare(ctx, j == repair, func(p core.Progress) {
			l.update(func(m *model) { m.progress = p })
		})
		if err == nil && j == play {
			err = core.OpenLauncher(l.core.Settings.MinecraftDir)
		}
		l.update(func(m *model) {
			m.installed = l.core.InstalledVersion()
			switch {
			case errors.Is(err, context.Canceled):
				m.phase, m.note = idle, "Stopped. Finished downloads are kept."
			case err != nil:
				m.phase, m.err = failed, asUserError(err)
			case j == repair:
				m.phase, m.note, m.latest = idle, "Everything checked. Neoplex is ready.", m.installed
			case j == renew:
				m.phase, m.note = idle, note
				if note == "" { // it was checked just now
					m.latest = m.installed
				}
			default:
				m.phase, m.note = ready, note
			}
		})
	}()
}

// do confirms the folder on screen, then starts the job.
func (l *launcher) do(j job) {
	if l.core.Settings.GameDir != "" || l.apply(&picked{exact: true, dir: l.core.GameDir()}) {
		l.start(j)
	}
}

// cancel stops the current work.
func (l *launcher) cancel() {
	l.m.mu.Lock()
	defer l.m.mu.Unlock()
	if l.stop != nil {
		l.stop()
	}
}

func (l *launcher) choose(minecraft bool) {
	title, from := "Choose or make a folder for Neoplex", l.core.MinecraftDir
	if minecraft {
		title = "Choose your Minecraft folder"
	}
	l.update(func(m *model) { m.picking = true })
	go func() {
		dir, err := core.PickFolder(title, from)
		l.update(func(m *model) {
			m.picking = false
			if dir != "" || err != nil {
				m.pick = &picked{minecraft: minecraft, dir: dir, err: err}
			}
		})
	}()
}

// apply checks a picked folder and saves it, and reports whether it was fine.
// Nothing is moved or installed yet.
func (l *launcher) apply(p *picked) bool {
	err := p.err
	s := &l.core.Settings
	if err == nil && p.minecraft {
		var dir string
		if dir, err = core.FindMinecraftDir(p.dir); err == nil {
			s.MinecraftDir, l.core.MinecraftDir = dir, dir
		}
	} else if err == nil && p.exact {
		if err = core.CheckGameDir(p.dir); err == nil {
			s.GameDir = p.dir
		}
	} else if err == nil {
		var dir string
		if dir, err = l.core.SuggestGameDir(p.dir); err == nil {
			s.GameDir = dir
		}
	}
	if err == nil {
		err = l.core.SaveSettings()
	}
	l.update(func(m *model) {
		m.err, m.note = nil, ""
		if err != nil {
			m.phase, m.err = failed, asUserError(err)
			return
		}
		m.phase, m.installed = idle, l.core.InstalledVersion()
	})
	return err == nil
}

func (l *launcher) open(target string) {
	var err error
	switch target {
	case core.OpenLauncherAction:
		err = core.OpenLauncher(l.core.Settings.MinecraftDir)
	case l.core.GameDir():
		_ = os.MkdirAll(target, 0o755)
		fallthrough
	default:
		err = core.OpenPath(target)
	}
	if err != nil {
		l.core.Log("open %s: %v", target, err)
		l.update(func(m *model) { m.phase, m.err = failed, asUserError(err) })
	}
}

func asUserError(err error) *core.UserError {
	var u *core.UserError
	if errors.As(err, &u) {
		return u
	}
	return &core.UserError{Msg: "Something went wrong.", Err: err}
}
