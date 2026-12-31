package main

import (
	"fmt"
	"image"
	"image/color"
	"io"
	"os"
	"runtime"
	"slices"
	"strings"
	"time"

	"gioui.org/io/clipboard"
	"gioui.org/io/key"
	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/op/clip"
	"gioui.org/op/paint"
	"gioui.org/unit"
	"gioui.org/widget"
	"gioui.org/widget/material"

	"neoplex.dev/launcher/core"
	"neoplex.dev/launcher/look"
)

// forceAfter is how long a server gets to save and stop before the host is
// offered to end it.
const forceAfter = 2 * time.Minute

type ui struct {
	*look.Look
	h *host

	install, renew, start, stop, accept, eula, cancel widget.Clickable
	force, stopClose, stay                            widget.Clickable
	action, update, repair, folder, log               widget.Clickable
	toggle                                            widget.Clickable // the console
	dir, less, more        widget.Clickable
	prevBranch, nextBranch widget.Clickable
	auto                   look.Check

	console bool
	list    widget.List
	command widget.Editor
	copy    widget.Clickable
	copied  time.Time // when the command was copied
}

func newUI(h *host) *ui {
	return &ui{Look: look.New(), h: h,
		list:    widget.List{List: layout.List{Axis: layout.Vertical, ScrollToEnd: true}},
		command: widget.Editor{SingleLine: true, Submit: true},
	}
}

// view is a copy of the model, so drawing never waits for the workers.
type view struct {
	phase                                            phase
	progress                                         core.Progress
	err                                              *core.UserError
	note, installed, latest, minecraft, newer, setup string
	branch                                           string
	branches                                         []string
	accepted, autoStart, picking, closing            bool
	server                                           core.ServerStatus
}

func (v view) on() bool   { return v.server.Phase != core.Stopped }
func (v view) busy() bool { return v.phase == working || v.picking || v.on() }

func (u *ui) snapshot() view {
	st := u.h.core.Status()
	m := &u.h.m
	m.mu.Lock()
	defer m.mu.Unlock()
	return view{m.phase, m.progress, m.err, m.note, m.installed, m.latest, m.minecraft, m.newer, m.setup,
		m.branch, m.branches, m.accepted, m.autoStart, m.picking, m.closing, st}
}

func (u *ui) layout(gtx layout.Context) layout.Dimensions {
	u.h.m.mu.Lock()
	picked := u.h.m.picked
	u.h.m.picked = ""
	u.h.m.mu.Unlock()
	if picked != "" {
		u.h.setDir(picked, false)
	}
	u.handle(gtx, u.snapshot())
	v := u.snapshot()
	s := u.screen(gtx, v)
	pc, help := "PC", "Starts the server when you sign in to this PC."
	switch runtime.GOOS {
	case "darwin":
		pc, help = "Mac", "Starts the server when you sign in to this Mac."
	case "linux":
		help = "Runs without this window, even before you sign in."
	}
	subtitle := "NeoForge " + v.minecraft + " Server Host"
	if core.IsBeta() {
		subtitle = "NeoForge " + v.minecraft + " Beta Server Host"
	}
	return look.Window{
		Picture: func(gtx layout.Context) layout.Dimensions {
			if u.console {
				return u.showConsole(gtx, v)
			}
			return u.Picture(gtx, subtitle, nil)
		},
		Status:  func(gtx layout.Context) layout.Dimensions { return u.status(gtx, v, s) },
		Main:    u.MainButton(s.click, s.label, s.quiet),
		Options: u.Checkboxes(look.Option{Check: &u.auto, On: v.autoStart, Label: "Start with the " + pc, Help: help}),
		Footer:  func(gtx layout.Context) layout.Dimensions { return u.footer(gtx, v, s) },
	}.Layout(gtx)
}

func (u *ui) handle(gtx layout.Context, v view) {
	h := u.h
	free := !v.busy()
	if u.install.Clicked(gtx) && free {
		h.install()
		return
	}
	if u.start.Clicked(gtx) && free {
		h.start(run)
		return
	}
	if u.renew.Clicked(gtx) && free {
		h.start(renew)
		return
	}
	if u.accept.Clicked(gtx) && free {
		h.accept()
		return
	}
	if u.repair.Clicked(gtx) && free && v.installed != "" {
		h.start(repair)
		return
	}
	if u.dir.Clicked(gtx) && free {
		h.choose()
		return
	}
	if u.stop.Clicked(gtx) {
		h.core.Stop()
	}
	if u.stopClose.Clicked(gtx) {
		h.update(func(m *model) { m.closing, m.quit = false, true })
		h.core.Stop()
		if h.core.Status().Phase == core.Stopped {
			os.Exit(0)
		}
	}
	if u.stay.Clicked(gtx) {
		h.update(func(m *model) { m.closing = false })
	}
	if u.force.Clicked(gtx) && time.Since(v.server.Since) > forceAfter {
		h.core.Kill()
	}
	if u.cancel.Clicked(gtx) && v.phase == working {
		h.cancel()
	}
	if u.eula.Clicked(gtx) {
		h.open(core.EULAURL)
	}
	if u.action.Clicked(gtx) && v.err != nil && v.err.URL != "" {
		h.open(v.err.URL)
	}
	if u.update.Clicked(gtx) {
		h.open(core.ReleasesPageURL())
	}
	if u.folder.Clicked(gtx) {
		_ = os.MkdirAll(h.core.Dir(), 0o755)
		h.open(h.core.Dir())
	}
	if u.log.Clicked(gtx) {
		h.open(h.core.LogPath())
	}
	if u.toggle.Clicked(gtx) {
		u.console = !u.console
		if u.console {
			gtx.Execute(key.FocusCmd{Tag: &u.command})
		}
	}
	if u.auto.Click.Clicked(gtx) {
		h.setAutoStart(!v.autoStart)
	}
	mem := &h.core.Settings.MemoryMB
	old := *mem
	if u.less.Clicked(gtx) && free && *mem > core.MinServerMB {
		*mem -= 1024
	}
	if u.more.Clicked(gtx) && free && *mem < core.MaxServerMB {
		*mem += 1024
	}
	if core.IsBeta() && free && len(v.branches) > 1 {
		step := 0
		if u.prevBranch.Clicked(gtx) {
			step = -1
		} else if u.nextBranch.Clicked(gtx) {
			step = 1
		}
		if step != 0 {
			i := slices.Index(v.branches, v.branch)
			if i < 0 {
				i = 0
			}
			next := (i + step + len(v.branches)) % len(v.branches)
			h.setBranch(v.branches[next])
			return
		}
	}
	if *mem != old {
		if err := h.core.SaveSettings(); err != nil {
			h.core.Log("settings: %v", err)
		}
	}
	for {
		e, ok := u.command.Update(gtx)
		if !ok {
			break
		}
		if e, ok := e.(widget.SubmitEvent); ok && v.on() {
			if err := h.core.Send(e.Text); err != nil {
				h.core.Log("command: %v", err)
			}
			u.command.SetText("")
			u.list.Position.BeforeEnd = false
		}
	}
}

// screen is what to say and what the main button does.
type screen struct {
	title, body string
	tone        color.NRGBA
	click       *widget.Clickable
	label       string
	quiet       bool // the main button is gray
	bar         bool // show progress
	second      *widget.Clickable
	copy        string // a command for the host to run
	secondLabel string
}

func (u *ui) screen(gtx layout.Context, v view) screen {
	s := screen{tone: look.Ink, click: &u.start, label: "Start"}
	console := func() {
		s.second, s.secondLabel = &u.toggle, "Open console"
		if u.console {
			s.secondLabel = "Close console"
		}
	}
	switch {
	case v.closing && v.on():
		s.title, s.body = "The server is still on", "Stopping it saves the world and sends everyone off."
		s.click, s.label = &u.stopClose, "Stop"
		s.second, s.secondLabel = &u.stay, "Keep it running"
	case v.server.Phase == core.Starting:
		s.title, s.body, s.bar = "Starting the server", "The first start takes a few minutes, because it makes the world.", true
		s.click, s.label, s.quiet = &u.stop, "Stop", true
	case v.server.Phase == core.Running:
		s.title = "The server is on"
		s.body = "Waiting for players."
		if v.server.Online > 0 {
			s.body = fmt.Sprintf("%d of %d players online.", v.server.Online, v.server.Max)
		}
		if v.latest != "" && v.latest != v.installed {
			s.body += " Version " + v.latest + " is out. Stop and start to update."
		}
		if v.setup != "" {
			s.body += " Press Stop before you turn this PC off. It can wait for the server to save if you run a command once in a terminal."
			s.copy = v.setup
		}
		s.click, s.label, s.quiet = &u.stop, "Stop", true
		console()
	case v.server.Phase == core.Stopping:
		s.title, s.body, s.bar = "Stopping the server", "It's saving the world. Leave the PC on until it's done.", true
		s.click, s.label, s.quiet = &u.force, "Wait", true
		if time.Since(v.server.Since) > forceAfter {
			s.body, s.label = "It isn't answering. Forcing it loses what wasn't saved yet.", "Force"
		}
	case v.phase == working:
		s.title, s.bar = v.progress.Step, true
		s.click, s.label, s.quiet = &u.cancel, "Cancel", true
	case v.phase == failed:
		s.title = v.err.Msg
		if v.err.Err != nil {
			s.tone, s.body = look.Red, look.Short(v.err.Err.Error())
		}
		s.label = "Retry"
		if v.installed == "" {
			s.click = &u.install
		}
		s.copy = v.err.Command
		if v.err.Label != "" {
			s.second, s.secondLabel = &u.action, v.err.Label
		}
	case v.installed == "":
		s.title, s.body = "Where should the server go?", "Everything it needs is downloaded, about 500 MB."
		s.click, s.label = &u.install, "Install"
	case !v.accepted:
		s.title, s.body = "One last thing: Minecraft's EULA", "Mojang's rules for running a server. You have to accept them to start."
		s.click, s.label = &u.accept, "Accept"
		s.second, s.secondLabel = &u.eula, "Read the EULA"
	case v.server.Crashed:
		s.title, s.body, s.tone = "The server stopped by itself", "The last lines of the console usually say why.", look.Red
		s.label = "Start"
		console()
	case v.note != "":
		s.title = v.note
	case v.latest != "" && v.latest != v.installed:
		s.click, s.label = &u.renew, "Update"
	}
	if v.on() || v.phase == working {
		gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(time.Second)})
	}
	return s
}

// status says what's happening, on the left of the bar.
func (u *ui) status(gtx layout.Context, v view, s screen) layout.Dimensions {
	gtx.Constraints.Min = image.Point{}
	var kids []layout.FlexChild
	kids = append(kids, u.Headline(s.tone, s.title, s.body)...)
	switch {
	case s.bar:
		kids = append(kids, look.Gap(14), layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			if v.on() {
				return u.Bar(gtx, 0, 0)
			}
			return u.Bar(gtx, v.progress.Done, v.progress.Total)
		}))
	case s.second != nil || s.copy != "":
		var row []layout.FlexChild
		if s.second != nil {
			row = append(row, layout.Rigid(u.Button(s.second, s.secondLabel, look.Line, look.Ink, 12, 8, 14)), layout.Rigid(layout.Spacer{Width: 8}.Layout))
		}
		if s.copy != "" {
			label := "Copy command"
			if gtx.Now.Sub(u.copied) < 3*time.Second {
				label = "Copied"
				gtx.Execute(op.InvalidateCmd{At: u.copied.Add(3 * time.Second)})
			}
			if u.copy.Clicked(gtx) {
				u.copied = gtx.Now
				gtx.Execute(clipboard.WriteCmd{Type: "application/text", Data: io.NopCloser(strings.NewReader(s.copy))})
			}
			row = append(row, layout.Rigid(u.Button(&u.copy, label, look.Line, look.Ink, 12, 8, 14)))
		}
		kids = append(kids, look.Gap(8), layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			return layout.Flex{}.Layout(gtx, row...)
		}))
	case v.phase == failed && v.err.Err != nil: // a long message needs the room
	default:
		if s.title != "" {
			kids = append(kids, look.Gap(8))
		}
		kids = append(kids, layout.Rigid(u.Path(&u.dir, u.h.core.Dir(), "Change the server folder")), look.Gap(10),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				mem := u.Stepper("Memory", fmt.Sprintf("%d GB", u.h.core.Settings.MemoryMB/1024), &u.less, &u.more)
				if !core.IsBeta() {
					return mem(gtx)
				}
				name := v.branch
				if name == "" {
					name = core.PackBranch()
				}
				if len(name) > 20 {
					name = name[:19] + "…"
				}
				return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
					layout.Rigid(mem),
					layout.Rigid(layout.Spacer{Width: 20}.Layout),
					layout.Rigid(u.Stepper("Branch", " "+name+" ", &u.prevBranch, &u.nextBranch)),
				)
			}))
	}
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
}

// showConsole is what the server says, in place of the picture, and a line to
// type commands in.
func (u *ui) showConsole(gtx layout.Context, v view) layout.Dimensions {
	size := gtx.Constraints.Max
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	paint.Fill(gtx.Ops, look.Ink)
	lines := u.h.core.Lines(400)
	pale := look.RGB(0xE9E4DF)
	mono := func(size unit.Sp, c color.NRGBA, s string) material.LabelStyle {
		l := material.Label(u.Theme, size, s)
		l.Font.Typeface, l.Color = look.Mono, c
		return l
	}
	// The main button covers the bottom right corner.
	return layout.Inset{Left: look.Margin, Right: 20, Top: 18, Bottom: 36}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
		return layout.Flex{Axis: layout.Vertical}.Layout(gtx,
			layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
				if len(lines) == 0 {
					return mono(14, pale, "The server isn't running. What it says will show up here.").Layout(gtx)
				}
				l := material.List(u.Theme, &u.list)
				l.Indicator.Color = look.Coral
				return l.Layout(gtx, len(lines), func(gtx layout.Context, i int) layout.Dimensions {
					c := pale
					if len(lines[i]) > 1 && lines[i][:2] == "> " {
						c = look.Coral
					}
					return mono(12.5, c, lines[i]).Layout(gtx)
				})
			}),
			look.Gap(10),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				if !v.on() {
					gtx = gtx.Disabled()
				}
				gtx.Constraints.Min.X = gtx.Constraints.Max.X
				m := op.Record(gtx.Ops)
				d := layout.Inset{Top: 8, Bottom: 8, Left: 12, Right: 12}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
					e := material.Editor(u.Theme, &u.command, "Type a command, such as: auth whitelist add ONLINE Steve")
					e.Font.Typeface, e.TextSize = look.Mono, 14
					e.HintColor = look.Muted
					return e.Layout(gtx)
				})
				call := m.Stop()
				paint.FillShape(gtx.Ops, look.White, clip.Rect{Max: d.Size}.Op())
				call.Add(gtx.Ops)
				return d
			}),
		)
	})
}

func (u *ui) footer(gtx layout.Context, v view, s screen) layout.Dimensions {
	var kids []layout.FlexChild
	add := func(c *widget.Clickable, label string, col color.NRGBA) {
		kids = append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			return u.TextButton(gtx, c, label, col)
		}), layout.Rigid(layout.Spacer{Width: 16}.Layout))
	}
	if v.installed != "" {
		if !v.on() {
			add(&u.repair, "Repair", look.Muted)
		}
		if s.second != &u.toggle {
			label := "Console"
			if u.console {
				label = "Close console"
			}
			add(&u.toggle, label, look.Muted)
		}
	}
	add(&u.folder, "Open folder", look.Muted)
	add(&u.log, "Log", look.Muted)
	if v.newer != "" {
		add(&u.update, "New app "+v.newer, look.CoralText)
	}
	kids = append(kids, layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
		return u.Version(gtx, v.installed, v.latest)
	}))
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx, kids...)
}
