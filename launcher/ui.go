package main

import (
	"bytes"
	_ "embed"
	"fmt"
	"image"
	"image/color"
	"image/jpeg"
	"math"
	"path/filepath"
	"slices"
	"time"

	"gioui.org/f32"
	"gioui.org/font"
	"gioui.org/font/opentype"
	"gioui.org/io/pointer"
	"gioui.org/io/semantic"
	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/op/clip"
	"gioui.org/op/paint"
	"gioui.org/text"
	"gioui.org/unit"
	"gioui.org/widget"
	"gioui.org/widget/material"

	"neoplex.dev/launcher/core"
)

var (
	//go:embed assets/harbor.jpg
	photoJPG []byte
	//go:embed assets/Bungee-Regular.ttf
	bungee []byte
)

func rgb(v uint32) color.NRGBA { return color.NRGBA{uint8(v >> 16), uint8(v >> 8), uint8(v), 255} }

var (
	white     = rgb(0xFFFFFF)
	ink       = rgb(0x231C17)
	muted     = rgb(0x6E635B)
	line      = rgb(0xEFEDEA)
	coral     = rgb(0xFF8559) // the main button and the progress bar
	coralText = rgb(0xB0401A)
	red       = rgb(0xB3261E)
)

type link struct {
	click  widget.Clickable
	label  string
	target func() string
}

type ui struct {
	l          *launcher
	th         *material.Theme
	photo      paint.ImageOp
	play       widget.Clickable
	renew      widget.Clickable
	cancel     widget.Clickable
	action     widget.Clickable
	update     widget.Clickable
	repair     widget.Clickable
	less, more widget.Clickable
	optional   map[string]*optionWidgets
	gameDir    widget.Clickable
	mcDir      widget.Clickable
	openMC     widget.Clickable
	links      []*link
	whimsy     *whimsy
}

func newUI(l *launcher) *ui {
	face, err := opentype.Parse(bungee)
	if err != nil {
		panic(err)
	}
	th := material.NewTheme()
	th.Shaper = text.NewShaper(text.NoSystemFonts(), text.WithCollection([]font.FontFace{{Font: font.Font{Typeface: "Bungee"}, Face: face}}))
	th.Face = "Bungee"
	th.Palette = material.Palette{Fg: ink, Bg: white, ContrastBg: coral, ContrastFg: ink}
	img, err := jpeg.Decode(bytes.NewReader(photoJPG))
	if err != nil {
		panic(err)
	}
	return &ui{l: l, th: th, whimsy: newWhimsy(core.ReducedMotion()), photo: paint.NewImageOp(img), optional: map[string]*optionWidgets{},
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

const (
	season       = "2" // raised after the title
	seasonSize   = unit.Sp(33.6)
	margin       = unit.Dp(36)
	barHeight    = unit.Dp(172)
	mainWidth    = unit.Dp(232)
	mainHeight   = unit.Dp(120) // taller than the bar allows, so it overlaps the picture
	optionHeight = unit.Dp(26)
	mainBottom   = unit.Dp(76) // the optional mods and the footer go below
)

// layout is the picture with the name on it, a white bar below, and the main
// button over both.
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
	paint.Fill(gtx.Ops, white)
	s := u.screen(gtx, v)

	size := gtx.Constraints.Max
	bar := gtx.Dp(barHeight)
	if n := len(v.options); n > 1 {
		bar += (n - 1) * gtx.Dp(optionHeight)
	}
	m := gtx.Dp(margin)
	at := func(r image.Rectangle, w layout.Widget) {
		defer op.Offset(r.Min).Push(gtx.Ops).Pop()
		gtx := gtx
		gtx.Constraints = layout.Exact(r.Size())
		w(gtx)
	}
	at(image.Rect(0, 0, size.X, size.Y-bar), u.picture)
	right := image.Rect(size.X-m-gtx.Dp(mainWidth), 0, size.X-m, size.Y-gtx.Dp(mainBottom))
	if n := len(v.options); n > 1 {
		right.Max.Y -= (n - 1) * gtx.Dp(optionHeight)
	}
	right.Min.Y = right.Max.Y - gtx.Dp(mainHeight)
	at(image.Rect(m, size.Y-bar+gtx.Dp(18), right.Min.X-gtx.Dp(24), size.Y), func(gtx layout.Context) layout.Dimensions {
		return u.status(gtx, v, s)
	})
	at(right, u.mainButton(s))
	if !s.wide {
		for i, o := range v.options {
			y := right.Max.Y + gtx.Dp(7) + i*gtx.Dp(optionHeight)
			at(image.Rect(right.Min.X, y, right.Max.X, y+gtx.Dp(optionHeight)), func(gtx layout.Context) layout.Dimensions {
				return u.option(gtx, v, o)
			})
		}
	}
	at(image.Rect(m, size.Y-gtx.Dp(38), size.X-m, size.Y), func(gtx layout.Context) layout.Dimensions {
		gtx.Constraints.Min.Y = 0
		return u.footer(gtx, v)
	})
	return layout.Dimensions{Size: size}
}

// picture is a real Minecraft screenshot with the name on it.
func (u *ui) picture(gtx layout.Context) layout.Dimensions {
	size := gtx.Constraints.Max
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	img := layout.FPt(u.photo.Size())
	scale := max(float32(size.X)/img.X, float32(size.Y)/img.Y)
	off := layout.FPt(size).Sub(img.Mul(scale)).Mul(0.5)
	t := op.Affine(f32.AffineId().Scale(f32.Point{}, f32.Pt(scale, scale)).Offset(off)).Push(gtx.Ops)
	u.photo.Add(gtx.Ops)
	paint.PaintOp{}.Add(gtx.Ops)
	t.Pop()

	// Darker at the top, so the name stands out.
	shade := clip.Rect{Max: image.Pt(size.X, gtx.Dp(230))}.Push(gtx.Ops)
	paint.LinearGradientOp{
		Stop1: f32.Pt(0, 0), Color1: color.NRGBA{12, 26, 38, 215},
		Stop2: f32.Pt(0, float32(gtx.Dp(230))), Color2: color.NRGBA{12, 26, 38, 0},
	}.Add(gtx.Ops)
	paint.PaintOp{}.Add(gtx.Ops)
	shade.Pop()

	u.whimsy.overlay(gtx, size)
	gtx.Constraints.Min = image.Point{}
	layout.Inset{Left: margin, Top: 22}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
		return layout.Flex{Axis: layout.Vertical}.Layout(gtx,
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				l := material.Label(u.th, 80, "NEOPLEX")
				l.Color, l.LineHeightScale = white, 1
				// Letters have a little room before them, which grows with their
				// size. Take it back, so the N lines up with the small text.
				defer op.Offset(image.Pt(-gtx.Sp(4.5), 0)).Push(gtx.Ops).Pop()
				d := l.Layout(gtx)
				// The season, raised like an exponent: its top is level with the
				// top of the title. Capitals are 0.72 of the text size.
				n := material.Label(u.th, seasonSize, season)
				n.Color, n.LineHeightScale = white, 1
				m := op.Record(gtx.Ops)
				nd := n.Layout(gtx)
				c := m.Stop()
				top := func(d layout.Dimensions, size unit.Sp) int {
					return d.Size.Y - d.Baseline - int(math.Round(0.72*float64(gtx.Metric.PxPerSp)*float64(size)))
				}
				defer op.Offset(image.Pt(d.Size.X, top(d, 80)-top(nd, seasonSize))).Push(gtx.Ops).Pop()
				c.Add(gtx.Ops)
				return d
			}),
			layout.Rigid(u.text(18, white, "NeoForge "+u.minecraft()+" Server")))
	})
	return layout.Dimensions{Size: size}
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
		if !w.check.Clicked(gtx) || busy {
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

func (u *ui) text(size unit.Sp, c color.NRGBA, s string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		l := material.Label(u.th, size, s)
		l.Color, l.LineHeightScale = c, 1.25
		return l.Layout(gtx)
	}
}

func gap(h unit.Dp) layout.FlexChild { return layout.Rigid(layout.Spacer{Height: h}.Layout) }

// screen is what to say and what the main button does.
type screen struct {
	title, body string
	tone        color.NRGBA
	click       *widget.Clickable
	label       string
	quiet       bool // the main button is gray
	second      *widget.Clickable
	secondLabel string
	wide        bool // no settings on screen
	beside      bool // body goes next to title
}

func (u *ui) screen(gtx layout.Context, v view) screen {
	s := screen{tone: ink, click: &u.play, label: "Play"}
	switch v.phase {
	case idle:
		switch {
		case v.installed == "":
			s.title, s.label = "Where should Neoplex go?", "Install and play"
			s.body = "Up to 500 MB. Your own mods aren't touched."
		case v.latest != "" && v.latest != v.installed:
			s.title, s.label = "Version "+v.latest+" is out", "Update"
			s.body, s.beside = "You have "+v.installed+".", true
			s.click = &u.renew
		}
		if v.note != "" {
			s.title, s.body, s.beside = v.note, "", false
		}
	case working:
		s.title, s.body, s.wide = v.progress.Step, u.whimsy.errand(gtx.Now), true
		s.click, s.label, s.quiet = &u.cancel, "Stop", true
		gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(time.Second)})
	case ready:
		s.title, s.label = "Press Play in the Minecraft Launcher", "Open"
		s.body = "Choose the Neoplex profile if it isn't selected."
		if v.note != "" {
			s.body = v.note
		}
	case failed:
		s.title, s.wide = v.err.Msg, true
		if v.err.Err != nil {
			s.tone, s.label = red, "Try again"
			if v.installed != "" && v.latest != "" && v.latest != v.installed {
				s.click = &u.renew
			}
			s.body = short(v.err.Err.Error())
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
			s.title, s.tone = "Minecraft folder not found", ink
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

// status says what's happening, on the left of the bar.
func (u *ui) status(gtx layout.Context, v view, s screen) layout.Dimensions {
	gtx.Constraints.Min = image.Point{}
	var kids []layout.FlexChild
	if s.beside {
		kids = append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			return layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
				layout.Rigid(u.text(15, s.tone, s.title)),
				layout.Rigid(layout.Spacer{Width: 10}.Layout),
				layout.Rigid(u.text(12, muted, s.body)))
		}))
	} else if s.title != "" {
		kids = append(kids, layout.Rigid(u.text(15, s.tone, s.title)))
	}
	if s.body != "" && !s.beside {
		kids = append(kids, gap(2), layout.Rigid(u.text(12, muted, s.body)))
	}
	switch {
	case v.phase == working:
		kids = append(kids, gap(14), layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.bar(gtx, v.progress) }))
	case s.second != nil:
		kids = append(kids, gap(8), layout.Rigid(u.button(s.second, s.secondLabel, line, ink, 12, 8, 14)))
	default:
		if s.title != "" {
			kids = append(kids, gap(8))
		}
		kids = append(kids, layout.Rigid(u.path), gap(10), layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.memory(gtx, v) }))
	}
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
}

func (u *ui) mainButton(s screen) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		b := material.ButtonLayout(u.th, s.click)
		b.CornerRadius = 0
		size := unit.Sp(46)
		if len(s.label) > 6 {
			size = 23
		}
		if s.quiet {
			b.Background, size = line, 30
		}
		return focusRing(gtx, s.click, func(gtx layout.Context) layout.Dimensions {
			return b.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				semantic.LabelOp(s.label).Add(gtx.Ops)
				return layout.UniformInset(14).Layout(gtx, func(gtx layout.Context) layout.Dimensions {
					l := material.Label(u.th, size, s.label)
					l.Alignment, l.LineHeightScale = text.Middle, 1.1
					if !s.quiet {
						l.Color = white
					}
					return l.Layout(gtx)
				})
			})
		})
	}
}

// path is the folder in use. Clicking it or the pencil picks another.
func (u *ui) path(gtx layout.Context) layout.Dimensions {
	return focusRing(gtx, &u.gameDir, func(gtx layout.Context) layout.Dimensions {
		return u.gameDir.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			semantic.DescriptionOp("Change the Neoplex folder").Add(gtx.Ops)
			d := layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
				layout.Rigid(u.text(14, ink, shortPath(u.l.core.GameDir()))),
				layout.Rigid(layout.Spacer{Width: 8}.Layout),
				layout.Rigid(centered(16, 14, pencil)))
			defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
			pointer.CursorPointer.Add(gtx.Ops)
			return d
		})
	})
}

// shortPath shows the folder and the one it's in, such as ".minecraft › Neoplex".
func shortPath(p string) string {
	name, parent := filepath.Base(p), filepath.Base(filepath.Dir(p))
	if len(parent) <= 1 { // the top of a drive
		return name
	}
	return parent + " › " + name
}

func short(s string) string {
	if r := []rune(s); len(r) > 160 {
		return string(r[:160]) + "…"
	}
	return s
}

func (u *ui) button(c *widget.Clickable, label string, bg, fg color.NRGBA, size unit.Sp, padY, padX unit.Dp) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		b := material.Button(u.th, c, label)
		b.Background, b.Color, b.TextSize = bg, fg, size
		b.CornerRadius = 0
		b.Inset = layout.Inset{Top: padY, Bottom: padY, Left: padX, Right: padX}
		return focusRing(gtx, c, b.Layout)
	}
}

// focusRing outlines whatever the keyboard is on.
func focusRing(gtx layout.Context, c *widget.Clickable, w layout.Widget) layout.Dimensions {
	d := w(gtx)
	if gtx.Focused(c) {
		o := gtx.Dp(3)
		r := image.Rectangle{Min: image.Pt(-o, -o), Max: d.Size.Add(image.Pt(o, o))}
		paint.FillShape(gtx.Ops, ink, clip.Stroke{Path: clip.Rect(r).Path(), Width: float32(gtx.Dp(2))}.Op())
	}
	return d
}

func (u *ui) bar(gtx layout.Context, p core.Progress) layout.Dimensions {
	size := image.Pt(gtx.Constraints.Max.X, gtx.Dp(8))
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	paint.Fill(gtx.Ops, line)
	from, to := 0, 0
	if p.Total > 0 {
		to = int(int64(size.X) * p.Done / p.Total)
	} else { // unknown length: a short piece moves along
		w := size.X / 4
		from = int(gtx.Now.UnixMilli()/4)%(size.X+w) - w
		to = from + w
		gtx.Execute(op.InvalidateCmd{})
	}
	paint.FillShape(gtx.Ops, coral, clip.Rect{Min: image.Pt(from, 0), Max: image.Pt(to, size.Y)}.Op())
	return layout.Dimensions{Size: size}
}

// memory is one square box with the amount between a minus and a plus.
func (u *ui) memory(gtx layout.Context, v view) layout.Dimensions {
	if v.picking {
		gtx = gtx.Disabled()
	}
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
		layout.Rigid(u.text(14, ink, "Memory")),
		layout.Rigid(layout.Spacer{Width: 14}.Layout),
		layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			m := op.Record(gtx.Ops)
			d := func(gtx layout.Context) layout.Dimensions {
				return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
					layout.Rigid(u.step(&u.less, minusIcon, "Less memory")),
					layout.Rigid(func(gtx layout.Context) layout.Dimensions {
						gtx.Constraints.Min.X = gtx.Dp(60)
						l := material.Label(u.th, 14, fmt.Sprintf("%d GB", u.l.core.Settings.MemoryMB/1024))
						l.Alignment = text.Middle
						return l.Layout(gtx)
					}),
					layout.Rigid(u.step(&u.more, plusIcon, "More memory")),
				)
			}(gtx)
			call := m.Stop()
			paint.FillShape(gtx.Ops, line, clip.Rect{Max: d.Size}.Op())
			call.Add(gtx.Ops)
			return d
		}),
	)
}

// step is a square button at either end of the memory box.
func (u *ui) step(c *widget.Clickable, icon []string, desc string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			semantic.DescriptionOp(desc).Add(gtx.Ops)
			n := gtx.Dp(28)
			bg, fg := ink, white
			if c.Hovered() || gtx.Focused(c) {
				bg = coral
			}
			defer clip.Rect{Max: image.Pt(n, n)}.Push(gtx.Ops).Pop()
			paint.Fill(gtx.Ops, bg)
			pointer.CursorPointer.Add(gtx.Ops)
			layout.UniformInset(8).Layout(gtx, blocks(icon, 12, fg))
			return layout.Dimensions{Size: image.Pt(n, n)}
		})
	}
}

type optionWidgets struct{ check, info widget.Clickable }

// option is a checkbox for an optional mod, centered under the main button.
// Its question mark explains the mod while the pointer or keyboard is on it.
func (u *ui) option(gtx layout.Context, v view, o core.Option) layout.Dimensions {
	w := u.optional[o.ID]
	if w == nil {
		w = new(optionWidgets)
		u.optional[o.ID] = w
	}
	if v.picking {
		gtx = gtx.Disabled()
	}
	on := slices.Contains(u.l.core.Settings.Optional, o.ID)
	size := gtx.Constraints.Max
	var row int
	d := layout.Center.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
		gtx.Constraints.Max = size
		d := layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return focusRing(gtx, &w.check, func(gtx layout.Context) layout.Dimensions {
					return w.check.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
						semantic.CheckBox.Add(gtx.Ops)
						semantic.SelectedOp(on).Add(gtx.Ops)
						d := layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
							layout.Rigid(centered(20, 13, func(gtx layout.Context, d int) { box(gtx, d, on) })),
							layout.Rigid(layout.Spacer{Width: 7}.Layout),
							layout.Rigid(u.text(13, ink, "Play with "+o.Label)))
						defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
						pointer.CursorPointer.Add(gtx.Ops)
						return d
					})
				})
			}),
			layout.Rigid(layout.Spacer{Width: 3}.Layout),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return focusRing(gtx, &w.info, func(gtx layout.Context) layout.Dimensions {
					return w.info.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
						semantic.DescriptionOp(o.Detail).Add(gtx.Ops)
						// The room around it makes it easier to point at.
						col := coralText
						if w.info.Hovered() {
							col = ink
						}
						return layout.UniformInset(4).Layout(gtx, u.text(13, col, "?"))
					})
				})
			}),
		)
		row = d.Size.X
		return d
	})
	if w.info.Hovered() || gtx.Focused(&w.info) {
		m := op.Record(gtx.Ops)
		u.tip(gtx, o.Detail, (size.X+row-gtx.Dp(18))/2)
		op.Defer(gtx.Ops, m.Stop()) // over the footer
	}
	return d
}

// tip is a small dark note just below the option, pointing up at x.
func (u *ui) tip(gtx layout.Context, s string, x int) {
	m := op.Record(gtx.Ops)
	tgtx := gtx
	tgtx.Constraints = layout.Constraints{Min: image.Pt(gtx.Constraints.Max.X, 0), Max: image.Pt(gtx.Dp(400), gtx.Dp(100))}
	d := layout.Inset{Top: 4, Bottom: 5, Left: 10, Right: 10}.Layout(tgtx, func(gtx layout.Context) layout.Dimensions {
		l := material.Label(u.th, 10, s)
		l.Color, l.Alignment = white, text.Middle
		return l.Layout(gtx)
	})
	call := m.Stop()
	left := gtx.Constraints.Max.X - d.Size.X
	defer op.Offset(image.Pt(left, gtx.Constraints.Max.Y+gtx.Dp(3))).Push(gtx.Ops).Pop()
	paint.FillShape(gtx.Ops, ink, clip.Rect{Max: d.Size}.Op())
	mid, h := float32(x-left), float32(gtx.Dp(5))
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(f32.Pt(mid-h, 0))
	p.LineTo(f32.Pt(mid, -h))
	p.LineTo(f32.Pt(mid+h, 0))
	p.Close()
	paint.FillShape(gtx.Ops, ink, clip.Outline{Path: p.End()}.Op())
	call.Add(gtx.Ops)
}

// box is a checkbox: coral with a thick white check when it's on.
func box(gtx layout.Context, d int, on bool) {
	edge := gtx.Dp(2)
	size := image.Pt(d, d)
	if !on {
		paint.FillShape(gtx.Ops, ink, clip.Rect{Max: size}.Op())
		paint.FillShape(gtx.Ops, white, clip.Rect{Min: image.Pt(edge, edge), Max: size.Sub(image.Pt(edge, edge))}.Op())
		return
	}
	paint.FillShape(gtx.Ops, coral, clip.Rect{Max: size}.Op())
	u := float32(d) / 20
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(f32.Pt(3.6*u, 10*u))
	for _, q := range []f32.Point{{X: 5.7, Y: 7.9}, {X: 8.5, Y: 10.7}, {X: 14.3, Y: 4.9}, {X: 16.4, Y: 7}, {X: 8.5, Y: 14.9}} {
		p.LineTo(q.Mul(u))
	}
	p.Close()
	paint.FillShape(gtx.Ops, white, clip.Outline{Path: p.End()}.Op())
}

func (u *ui) textButton(gtx layout.Context, c *widget.Clickable, label string, col color.NRGBA) layout.Dimensions {
	return focusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
		return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			if c.Hovered() {
				col = ink
			}
			d := layout.Inset{Top: 4, Bottom: 4}.Layout(gtx, u.text(10, col, label))
			defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
			pointer.CursorPointer.Add(gtx.Ops)
			return d
		})
	})
}

func (u *ui) footer(gtx layout.Context, v view) layout.Dimensions {
	var kids []layout.FlexChild
	add := func(c *widget.Clickable, label string, col color.NRGBA) {
		kids = append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			return u.textButton(gtx, c, label, col)
		}), layout.Rigid(layout.Spacer{Width: 16}.Layout))
	}
	if v.installed != "" {
		add(&u.repair, "Repair", muted)
	}
	for _, k := range u.links {
		add(&k.click, k.label, muted)
	}
	if v.newer != "" {
		add(&u.update, "New launcher "+v.newer, coralText)
	}
	kids = append(kids, layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
		show := v.installed
		if show == "" {
			show = v.latest
		}
		if show == "" {
			return layout.Dimensions{Size: gtx.Constraints.Min}
		}
		l := material.Label(u.th, 10, "Version "+show)
		l.Color, l.Alignment = muted, text.End
		gtx.Constraints.Min.X = gtx.Constraints.Max.X
		return l.Layout(gtx)
	}))
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx, kids...)
}
