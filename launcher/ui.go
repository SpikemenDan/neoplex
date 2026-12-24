package main

import (
	"fmt"
	"image"
	"image/color"
	"slices"
	"time"

	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/text"
	"gioui.org/widget"
	"gioui.org/widget/material"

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
	less, more widget.Clickable
	optional   map[string]*look.Check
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
	return view{m.phase, m.progress, m.err, m.note, m.installed, m.latest, m.newer, m.options, m.picking}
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
	w := look.Window{
		Picture: func(gtx layout.Context) layout.Dimensions {
			return u.Picture(gtx, "NeoForge "+u.minecraft()+" Server", u.whimsy.overlay)
		},
		Status: func(gtx layout.Context) layout.Dimensions { return u.status(gtx, v, s) },
		Main:   u.MainButton(s.click, s.label, s.quiet),
		Footer: func(gtx layout.Context) layout.Dimensions { return u.footer(gtx, v) },
	}
	if !s.wide && s.title != "" {
		w.Note = u.Note(s.title, s.body, s.more)
	}
	return w.Layout(gtx)
}

func (u *ui) handle(gtx layout.Context, v view) {
	busy := v.phase == working || v.picking
	if u.renew.Clicked(gtx) && !busy {
		u.l.start(renew)
		return
	}
	if u.play.Clicked(gtx) && !busy {
		u.l.play()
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
		u.l.open(core.ReleasesURL)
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
// While the settings are on screen, title and body share one line below the
// button, so they never move anything. Otherwise they take the place of the
// settings.
type screen struct {
	title, body string
	more        string // a second line below the button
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
			s.title, s.label = "Up to 500 MB. Your mods are safe.", "Install and play"
		case v.latest != "" && v.latest != v.installed:
			s.title, s.label = "Version "+v.latest+" is out", "Update"
			s.body = "You have " + v.installed + "."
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
		s.title, s.label = "Now select Neoplex and click Play", "Open"
		s.more = v.note
	case failed:
		s.title, s.wide = v.err.Msg, true
		if v.err.Err != nil {
			s.tone, s.label = look.Red, "Try again"
			if v.installed != "" && v.latest != "" && v.latest != v.installed {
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
		s.click, s.label = &u.mcDir, "Choose Minecraft folder"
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
			layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.folder(gtx, v) }), look.Gap(10),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.memory(gtx, v) }))
		if len(v.options) > 0 {
			kids = append(kids, look.Gap(8), layout.Rigid(u.Under("Memory", "Mods", func(gtx layout.Context) layout.Dimensions { return u.mods(gtx, v) })))
		}
		return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
	}
	kids = append(kids, u.Headline(s.tone, s.title, s.body, false)...)
	switch {
	case v.phase == working:
		kids = append(kids, look.Gap(14), layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.Bar(gtx, v.progress.Done, v.progress.Total) }))
	case s.second != nil:
		kids = append(kids, look.Gap(8), layout.Rigid(u.Button(s.second, s.secondLabel, look.Line, look.Ink, 12, 8, 14)))
	}
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
}

// folder is where Neoplex is, or will be.
func (u *ui) folder(gtx layout.Context, v view) layout.Dimensions {
	path := u.Path(&u.gameDir, u.l.core.GameDir(), "Change the Neoplex folder")
	if v.installed != "" {
		return path(gtx)
	}
	return layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
		layout.Rigid(u.Text(14, look.Muted, "Install in")),
		layout.Rigid(layout.Spacer{Width: 8}.Layout),
		layout.Rigid(path))
}

func (u *ui) memory(gtx layout.Context, v view) layout.Dimensions {
	if v.picking {
		gtx = gtx.Disabled()
	}
	return u.Stepper("Memory", fmt.Sprintf("%d GB", u.l.core.Settings.MemoryMB/1024), &u.less, &u.more)(gtx)
}

// mods is a row of checkboxes for the optional mods.
func (u *ui) mods(gtx layout.Context, v view) layout.Dimensions {
	if v.picking {
		gtx = gtx.Disabled()
	}
	var kids []layout.FlexChild
	for i, o := range v.options {
		c := u.optional[o.ID]
		if c == nil {
			c = new(look.Check)
			u.optional[o.ID] = c
		}
		if i > 0 {
			kids = append(kids, layout.Rigid(layout.Spacer{Width: 12}.Layout))
		}
		kids = append(kids, layout.Rigid(u.SmallCheckbox(c, slices.Contains(u.l.core.Settings.Optional, o.ID), o.Label, o.Detail)))
	}
	return layout.Flex{Alignment: layout.Baseline}.Layout(gtx, kids...)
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
		show := v.installed
		if show == "" {
			show = v.latest
		}
		if show == "" {
			return layout.Dimensions{Size: gtx.Constraints.Min}
		}
		l := material.Label(u.Theme, 10, "Version "+show)
		l.Color, l.Alignment = look.Muted, text.End
		gtx.Constraints.Min.X = gtx.Constraints.Max.X
		return l.Layout(gtx)
	}))
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx, kids...)
}
