package main

import (
	"fmt"
	"image"
	"image/color"
	"slices"
	"time"

	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/widget"

	"neoplex.dev/launcher/core"
	"neoplex.dev/launcher/look"
)

type link struct {
	click  widget.Clickable
	label  string
	target func() string
}

type ui struct {
	*look.Look
	l          *launcher
	play       widget.Clickable
	renew      widget.Clickable
	cancel     widget.Clickable
	action     widget.Clickable
	update     widget.Clickable
	repair     widget.Clickable
	less, more             widget.Clickable
	prevBranch, nextBranch widget.Clickable
	optional               map[string]*look.Check
	gameDir    widget.Clickable
	mcDir      widget.Clickable
	openMC     widget.Clickable
	links      []*link
	whimsy     *whimsy
}

func newUI(l *launcher) *ui {
	return &ui{Look: look.New(), l: l, whimsy: newWhimsy(core.ReducedMotion()), optional: map[string]*look.Check{},
		links: []*link{
			{label: "Open folder", target: l.core.GameDir},
			{label: "Log", target: l.core.LogPath},
		}}
}

type view struct {
	phase                          phase
	progress                       core.Progress
	err                            *core.UserError
	note, installed, latest, newer string
	branch                         string
	branches                       []string
	options                        []core.Option
	picking                        bool
}

// minecraft is the game version, which the pack names once it's been read.
func (u *ui) minecraft() string {
	u.l.m.mu.Lock()
	defer u.l.m.mu.Unlock()
	return u.l.m.minecraft
}

func (u *ui) snapshot() view {
	m := &u.l.m
	m.mu.Lock()
	defer m.mu.Unlock()
	return view{m.phase, m.progress, m.err, m.note, m.installed, m.latest, m.newer, m.branch, m.branches, m.options, m.picking}
}

// layout reads the clicks, then draws the window.
func (u *ui) layout(gtx layout.Context) layout.Dimensions {
	u.l.m.mu.Lock()
	p := u.l.m.pick
	u.l.m.pick = nil
	u.l.m.mu.Unlock()
	if p != nil {
		u.l.apply(p)
	}
	u.handle(gtx, u.snapshot())
	v := u.snapshot()
	u.whimsy.tick(gtx, v.phase)
	s := u.screen(gtx, v)
	subtitle := "NeoForge " + u.minecraft() + " Server"
	if core.IsBeta() {
		subtitle = "NeoForge " + u.minecraft() + " Beta"
	}
	w := look.Window{
		Picture: func(gtx layout.Context) layout.Dimensions {
			return u.Picture(gtx, subtitle, u.whimsy.overlay)
		},
		Status: func(gtx layout.Context) layout.Dimensions { return u.status(gtx, v, s) },
		Main:   u.MainButton(s.click, s.label, s.quiet),
		Footer: func(gtx layout.Context) layout.Dimensions { return u.footer(gtx, v) },
	}
	if !s.wide && len(v.options) > 0 {
		w.Options = u.mods(v)
	}
	return w.Layout(gtx)
}

func (u *ui) handle(gtx layout.Context, v view) {
	busy := v.phase == working || v.picking
	if u.renew.Clicked(gtx) && !busy {
		u.l.do(renew)
		return
	}
	if u.play.Clicked(gtx) && !busy {
		u.l.do(play)
		return
	}
	if u.openMC.Clicked(gtx) && !busy {
		if core.LauncherInstalled() {
			u.l.open(core.OpenLauncherAction)
		} else {
			u.l.open(core.DownloadURL)
		}
	}
	if u.gameDir.Clicked(gtx) && !busy {
		u.l.choose(false)
		return
	}
	if u.mcDir.Clicked(gtx) && !busy {
		u.l.choose(true)
		return
	}
	if u.repair.Clicked(gtx) && !busy && v.installed != "" {
		u.l.start(repair)
		busy = true
	}
	if u.cancel.Clicked(gtx) && v.phase == working {
		u.l.cancel()
	}
	if u.action.Clicked(gtx) && v.err != nil && v.err.URL != "" {
		u.l.open(v.err.URL)
	}
	if u.update.Clicked(gtx) {
		u.l.open(core.ReleasesPageURL())
	}
	for _, k := range u.links {
		if k.click.Clicked(gtx) {
			u.l.open(k.target())
		}
	}
	s := &u.l.core.Settings
	old, changed := s.MemoryMB, false
	if u.less.Clicked(gtx) && !busy && s.MemoryMB > 3072 {
		s.MemoryMB -= 1024
	}
	if u.more.Clicked(gtx) && !busy && s.MemoryMB < 16384 {
		s.MemoryMB += 1024
	}
	if core.IsBeta() && !busy && len(v.branches) > 1 {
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
			u.l.setBranch(v.branches[next])
			return
		}
	}
	for id, w := range u.optional {
		if !w.Click.Clicked(gtx) || busy {
			continue
		}
		changed = true
		if i := slices.Index(s.Optional, id); i >= 0 {
			s.Optional = slices.Delete(s.Optional, i, i+1)
		} else {
			s.Optional = append(s.Optional, id)
		}
	}
	if changed || s.MemoryMB != old {
		if err := u.l.core.SaveSettings(); err != nil {
			u.l.core.Log("settings: %v", err)
		}
	}
}

// screen is what to say and what the main button does.
//
// While the settings are on screen, title and body share one line below them,
// so they never move anything. Otherwise they take the place of the
// settings.
type screen struct {
	title, body string
	tone        color.NRGBA
	click       *widget.Clickable
	label       string
	quiet       bool // the main button is gray
	second      *widget.Clickable
	secondLabel string
	wide        bool // no settings on screen
}

func (u *ui) screen(gtx layout.Context, v view) screen {
	s := screen{tone: look.Ink, click: &u.play, label: "Play"}
	switch v.phase {
	case idle:
		switch {
		case v.installed == "":
			s.label, s.click = "Install", &u.renew
		case v.latest != "" && v.latest != v.installed:
			s.label = "Update"
			s.click = &u.renew
		}
		if v.note != "" {
			s.title, s.body = v.note, ""
		}
	case working:
		s.title, s.body, s.wide = v.progress.Step, u.whimsy.errand(gtx.Now), true
		s.click, s.label, s.quiet = &u.cancel, "Stop", true
		gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(time.Second)})
	case ready:
		s.title, s.label = v.note, "Open"
	case failed:
		s.title, s.wide = v.err.Msg, true
		if v.err.Err != nil {
			s.tone, s.label = look.Red, "Retry"
			if v.installed == "" || v.latest != "" && v.latest != v.installed {
				s.click = &u.renew
			}
			s.body = look.Short(v.err.Err.Error())
		}
		if v.err.Label != "" {
			s.second, s.secondLabel = &u.action, v.err.Label
		}
	}
	// Without the Minecraft folder nothing can be installed, so finding it
	// becomes the main button. It appears by itself once the Minecraft
	// Launcher has been opened, so keep looking.
	if v.phase != working && !u.l.core.MinecraftFound() {
		s.wide = true
		if v.phase != failed {
			s.title, s.tone = "Minecraft folder not found", look.Ink
			s.body = "Open the Minecraft Launcher once and sign in. If your Minecraft folder is somewhere else, choose it."
		}
		s.click, s.label = &u.mcDir, "Choose"
		s.second, s.secondLabel = &u.openMC, "Open Minecraft Launcher"
		if !core.LauncherInstalled() {
			s.secondLabel = "Get Minecraft Launcher"
		}
		gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(2 * time.Second)})
	}
	return s
}

// status is the settings, or what's happening while they can't be changed.
func (u *ui) status(gtx layout.Context, v view, s screen) layout.Dimensions {
	gtx.Constraints.Min = image.Point{}
	var kids []layout.FlexChild
	if !s.wide {
		kids = append(kids,
			layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.folder(gtx) }), look.Gap(10),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.memory(gtx, v) }))
		if s.title != "" {
			kids = append(kids, look.Gap(12), layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
					layout.Rigid(u.Text(13, s.tone, s.title)),
					layout.Rigid(layout.Spacer{Width: 9}.Layout),
					layout.Rigid(u.Text(11, look.Muted, s.body)))
			}))
		}
		return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
	}
	kids = append(kids, u.Headline(s.tone, s.title, s.body)...)
	switch {
	case v.phase == working:
		kids = append(kids, look.Gap(14), layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.Bar(gtx, v.progress.Done, v.progress.Total) }))
	case s.second != nil:
		kids = append(kids, look.Gap(8), layout.Rigid(u.Button(s.second, s.secondLabel, look.Line, look.Ink, 12, 8, 14)))
	case v.phase == failed && v.err.Err == nil: // often about the folder, so it can be changed here
		kids = append(kids, look.Gap(10), layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.folder(gtx) }))
	}
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
}

// folder is where Neoplex is, or will be.
func (u *ui) folder(gtx layout.Context) layout.Dimensions {
	return u.Path(&u.gameDir, u.l.core.GameDir(), "Change the Neoplex folder")(gtx)
}

func (u *ui) memory(gtx layout.Context, v view) layout.Dimensions {
	if v.picking {
		gtx = gtx.Disabled()
	}
	mem := u.Stepper("Memory", fmt.Sprintf("%d GB", u.l.core.Settings.MemoryMB/1024), &u.less, &u.more)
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
}

// mods is a row of checkboxes for the optional mods.
func (u *ui) mods(v view) layout.Widget {
	var row []look.Option
	for _, o := range v.options {
		label := o.Label
		if len(v.options) == 1 { // there's room to say what it does
			label = "Play with " + label
		}
		c := u.optional[o.ID]
		if c == nil {
			c = new(look.Check)
			u.optional[o.ID] = c
		}
		row = append(row, look.Option{Check: c, On: slices.Contains(u.l.core.Settings.Optional, o.ID), Label: label, Help: o.Detail})
	}
	return func(gtx layout.Context) layout.Dimensions {
		if v.picking {
			gtx = gtx.Disabled()
		}
		return u.Checkboxes(row...)(gtx)
	}
}

func (u *ui) footer(gtx layout.Context, v view) layout.Dimensions {
	var kids []layout.FlexChild
	add := func(c *widget.Clickable, label string, col color.NRGBA) {
		kids = append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			return u.TextButton(gtx, c, label, col)
		}), layout.Rigid(layout.Spacer{Width: 16}.Layout))
	}
	if v.installed != "" {
		add(&u.repair, "Repair", look.Muted)
	}
	for _, k := range u.links {
		add(&k.click, k.label, look.Muted)
	}
	if v.newer != "" {
		add(&u.update, "New launcher "+v.newer, look.CoralText)
	}
	kids = append(kids, layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
		return u.Version(gtx, v.installed, v.latest)
	}))
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx, kids...)
}
