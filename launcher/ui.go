package main

import (
	"bytes"
	_ "embed"
	"fmt"
	"image"
	"image/color"
	"image/jpeg"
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

	"golang.org/x/exp/shiny/materialdesign/icons"

	"neoplex.dev/launcher/core"
)

var (
	//go:embed assets/harbor.jpg
	photoJPG []byte
	//go:embed assets/Exo2-Medium.ttf
	exo []byte
	//go:embed assets/Exo2-SemiBold.ttf
	exoSemi []byte
	//go:embed assets/Exo2-Bold.ttf
	exoBold []byte
	//go:embed assets/Bungee-Regular.ttf
	bungee []byte
)

func rgb(v uint32) color.NRGBA { return color.NRGBA{uint8(v >> 16), uint8(v >> 8), uint8(v), 255} }

var (
	white      = rgb(0xFFFFFF)
	ink        = rgb(0x231C17)
	muted      = rgb(0x6E635B)
	line       = rgb(0xF1EBDD)
	orange     = rgb(0xE69F00) // fills only, with ink on top: white is too faint on it
	orangeText = rgb(0x8A5F00)
	red        = rgb(0xB3261E)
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
	cancel     widget.Clickable
	action     widget.Clickable
	update     widget.Clickable
	repair     widget.Clickable
	less, more widget.Clickable
	optional   map[string]*widget.Clickable
	gameDir    widget.Clickable
	mcDir      widget.Clickable
	openMC     widget.Clickable
	pencil     *widget.Icon
	links      []*link
	whimsy     *whimsy
}

func newUI(l *launcher) *ui {
	var faces []font.FontFace
	for _, f := range []struct {
		name   font.Typeface
		weight font.Weight
		data   []byte
	}{{"Exo 2", font.Normal, exo}, {"Exo 2", font.SemiBold, exoSemi}, {"Exo 2", font.Bold, exoBold}, {"Bungee", font.Normal, bungee}} {
		face, err := opentype.Parse(f.data)
		if err != nil {
			panic(err)
		}
		faces = append(faces, font.FontFace{Font: font.Font{Typeface: f.name, Weight: f.weight}, Face: face})
	}
	th := material.NewTheme()
	th.Shaper = text.NewShaper(text.NoSystemFonts(), text.WithCollection(faces))
	th.Face = "Exo 2"
	th.Palette = material.Palette{Fg: ink, Bg: white, ContrastBg: orange, ContrastFg: ink}
	img, err := jpeg.Decode(bytes.NewReader(photoJPG))
	if err != nil {
		panic(err)
	}
	pencil, err := widget.NewIcon(icons.EditorModeEdit)
	if err != nil {
		panic(err)
	}
	return &ui{l: l, th: th, whimsy: newWhimsy(core.ReducedMotion()), pencil: pencil, photo: paint.NewImageOp(img), optional: map[string]*widget.Clickable{},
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

func (u *ui) snapshot() view {
	m := &u.l.m
	m.mu.Lock()
	defer m.mu.Unlock()
	return view{m.phase, m.progress, m.err, m.note, m.installed, m.latest, m.newer, m.options, m.picking}
}

const (
	margin     = unit.Dp(36)
	barHeight  = unit.Dp(160)
	mainWidth  = unit.Dp(232)
	mainHeight = unit.Dp(132) // taller than the bar allows, so it overlaps the picture
	mainBottom = unit.Dp(56)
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
		bar += (n - 1) * gtx.Dp(44)
	}
	m := gtx.Dp(margin)
	at := func(r image.Rectangle, w layout.Widget) {
		defer op.Offset(r.Min).Push(gtx.Ops).Pop()
		gtx := gtx
		gtx.Constraints = layout.Exact(r.Size())
		w(gtx)
	}
	at(image.Rect(0, 0, size.X, size.Y-bar), u.picture)
	top := size.Y - bar + gtx.Dp(18)
	mid := image.Rect(size.X-m-gtx.Dp(mainWidth+24+252), top, size.X-m-gtx.Dp(mainWidth+24), size.Y)
	left := image.Rect(m, top, mid.Min.X-gtx.Dp(12), size.Y)
	if s.wide {
		left.Max.X = mid.Max.X
	}
	at(left, func(gtx layout.Context) layout.Dimensions { return u.status(gtx, v, s) })
	if !s.wide {
		at(mid, func(gtx layout.Context) layout.Dimensions { return u.settings(gtx, v) })
	}
	at(image.Rect(m, size.Y-gtx.Dp(38), size.X-m, size.Y), func(gtx layout.Context) layout.Dimensions {
		gtx.Constraints.Min.Y = 0
		return u.footer(gtx, v)
	})
	y := size.Y - gtx.Dp(mainBottom)
	at(image.Rect(size.X-m-gtx.Dp(mainWidth), y-gtx.Dp(mainHeight), size.X-m, y), u.mainButton(s))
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
				l.Font.Typeface, l.Color, l.LineHeightScale = "Bungee", white, 1
				return l.Layout(gtx)
			}),
			layout.Rigid(u.text(19, font.SemiBold, white, "The civilization in Minecraft")))
	})
	return layout.Dimensions{Size: size}
}

func (u *ui) handle(gtx layout.Context, v view) {
	busy := v.phase == working || v.picking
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
		u.l.start(true)
		busy = true
	}
	if u.cancel.Clicked(gtx) && v.phase == working && u.l.stop != nil {
		u.l.stop()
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
	for id, c := range u.optional {
		if !c.Clicked(gtx) || busy {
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

func (u *ui) text(size unit.Sp, w font.Weight, c color.NRGBA, s string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		l := material.Label(u.th, size, s)
		l.Color, l.Font.Weight, l.LineHeightScale = c, w, 1.25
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
	wide        bool // no settings, so the text gets their room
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
			s.title, s.label = "Version "+v.latest+" is out", "Update and play"
			s.body = "You have " + v.installed + "."
		case v.latest != "":
			s.title = "Version " + v.installed + ", up to date"
		default:
			s.title = "Version " + v.installed
		}
		if v.note != "" {
			s.body = v.note
		}
	case working:
		s.title, s.body, s.wide = v.progress.Step, u.whimsy.errand(gtx.Now), true
		s.click, s.label, s.quiet = &u.cancel, "Stop", true
		gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(time.Second)})
	case ready:
		s.title, s.label = "Press Play in the Minecraft Launcher", "Open Minecraft Launcher"
		s.body = "Choose the Neoplex profile if it isn't selected."
		if v.note != "" {
			s.body = v.note
		}
	case failed:
		s.title, s.wide = v.err.Msg, true
		if v.err.Err != nil {
			s.tone, s.label = red, "Try again"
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
	kids := []layout.FlexChild{layout.Rigid(u.text(18, font.SemiBold, s.tone, s.title))}
	if s.body != "" {
		kids = append(kids, gap(2), layout.Rigid(u.text(15, font.Normal, muted, s.body)))
	}
	switch {
	case v.phase == working:
		kids = append(kids, gap(14), layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.bar(gtx, v.progress) }))
	case s.second != nil:
		kids = append(kids, gap(8), layout.Rigid(u.button(s.second, s.secondLabel, line, ink, 15, 6, 14)))
	default:
		kids = append(kids, gap(8), layout.Rigid(u.path))
	}
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
}

func (u *ui) mainButton(s screen) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		b := material.ButtonLayout(u.th, s.click)
		b.CornerRadius = 8
		size := unit.Sp(44)
		if len(s.label) > 6 {
			size = 27
		}
		if s.quiet {
			b.Background, size = line, 30
		}
		return focusRing(gtx, s.click, func(gtx layout.Context) layout.Dimensions {
			return b.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				semantic.LabelOp(s.label).Add(gtx.Ops)
				return layout.UniformInset(14).Layout(gtx, func(gtx layout.Context) layout.Dimensions {
					l := material.Label(u.th, size, s.label)
					l.Font.Weight, l.Alignment, l.LineHeightScale = font.Bold, text.Middle, 1.1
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
			d := layout.Flex{Alignment: layout.Middle}.Layout(gtx,
				layout.Rigid(u.text(16, font.SemiBold, ink, shortPath(u.l.core.GameDir()))),
				layout.Rigid(layout.Spacer{Width: 8}.Layout),
				layout.Rigid(func(gtx layout.Context) layout.Dimensions {
					gtx.Constraints = layout.Exact(image.Pt(gtx.Dp(18), gtx.Dp(18)))
					return u.pencil.Layout(gtx, orangeText)
				}))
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
		b.Font.Weight, b.CornerRadius = font.Bold, 6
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
		paint.FillShape(gtx.Ops, ink, clip.Stroke{Path: clip.UniformRRect(r, gtx.Dp(8)).Path(gtx.Ops), Width: float32(gtx.Dp(2))}.Op())
	}
	return d
}

func (u *ui) bar(gtx layout.Context, p core.Progress) layout.Dimensions {
	size := image.Pt(gtx.Constraints.Max.X, gtx.Dp(8))
	defer clip.UniformRRect(image.Rectangle{Max: size}, size.Y/2).Push(gtx.Ops).Pop()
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
	paint.FillShape(gtx.Ops, orange, clip.Rect{Min: image.Pt(from, 0), Max: image.Pt(to, size.Y)}.Op())
	return layout.Dimensions{Size: size}
}

func (u *ui) settings(gtx layout.Context, v view) layout.Dimensions {
	gtx.Constraints.Min.Y = 0
	s := u.l.core.Settings
	if v.picking {
		gtx = gtx.Disabled()
	}
	var kids []layout.FlexChild
	if len(v.options) > 0 {
		for _, o := range v.options {
			kids = append(kids, layout.Rigid(u.checkbox(o, slices.Contains(s.Optional, o.ID))))
		}
		kids = append(kids, gap(8))
	}
	kids = append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
		return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
			layout.Flexed(1, u.text(16, font.SemiBold, ink, "Memory")),
			layout.Rigid(u.step(&u.less, "−", "Less memory")),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				gtx.Constraints.Min.X = gtx.Dp(68)
				l := material.Label(u.th, 16, fmt.Sprintf("%d GB", s.MemoryMB/1024))
				l.Alignment = text.Middle
				return l.Layout(gtx)
			}),
			layout.Rigid(u.step(&u.more, "+", "More memory")),
		)
	}))
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
}

func (u *ui) step(c *widget.Clickable, sign, desc string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		semantic.DescriptionOp(desc).Add(gtx.Ops)
		gtx.Constraints.Min.X = 0
		return u.button(c, sign, line, ink, 17, 4, 12)(gtx)
	}
}

func (u *ui) checkbox(o core.Option, on bool) layout.Widget {
	c := u.optional[o.ID]
	if c == nil {
		c = new(widget.Clickable)
		u.optional[o.ID] = c
	}
	return func(gtx layout.Context) layout.Dimensions {
		return focusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
			return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				semantic.CheckBox.Add(gtx.Ops)
				semantic.SelectedOp(on).Add(gtx.Ops)
				gtx.Constraints.Min.X = gtx.Constraints.Max.X
				return layout.Inset{Bottom: 5}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
					return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
						layout.Rigid(func(gtx layout.Context) layout.Dimensions { return box(gtx, on) }),
						layout.Rigid(layout.Spacer{Width: 10}.Layout),
						layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
							return layout.Flex{Axis: layout.Vertical}.Layout(gtx,
								layout.Rigid(u.text(16, font.SemiBold, ink, o.Label)),
								layout.Rigid(u.text(12.5, font.Normal, muted, o.Detail)))
						}),
					)
				})
			})
		})
	}
}

func box(gtx layout.Context, on bool) layout.Dimensions {
	d := gtx.Dp(20)
	r := clip.UniformRRect(image.Rect(0, 0, d, d), gtx.Dp(4))
	if !on {
		r = clip.UniformRRect(image.Rect(1, 1, d-1, d-1), gtx.Dp(4))
		paint.FillShape(gtx.Ops, muted, clip.Stroke{Path: r.Path(gtx.Ops), Width: float32(gtx.Dp(2))}.Op())
		return layout.Dimensions{Size: image.Pt(d, d)}
	}
	paint.FillShape(gtx.Ops, orange, r.Op(gtx.Ops))
	f := float32(d)
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(f32.Pt(.24*f, .52*f))
	p.LineTo(f32.Pt(.43*f, .70*f))
	p.LineTo(f32.Pt(.77*f, .32*f))
	paint.FillShape(gtx.Ops, ink, clip.Stroke{Path: p.End(), Width: .13 * f}.Op())
	return layout.Dimensions{Size: image.Pt(d, d)}
}

func (u *ui) textButton(gtx layout.Context, c *widget.Clickable, label string, col color.NRGBA) layout.Dimensions {
	return focusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
		return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			if c.Hovered() {
				col = ink
			}
			d := layout.Inset{Top: 4, Bottom: 4}.Layout(gtx, u.text(14, font.Normal, col, label))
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
		add(&u.update, "New launcher "+v.newer, orangeText)
	} else {
		kids = append(kids, layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
			l := material.Label(u.th, 14, version)
			l.Color, l.Alignment = muted, text.End
			gtx.Constraints.Min.X = gtx.Constraints.Max.X
			return l.Layout(gtx)
		}))
	}
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx, kids...)
}
