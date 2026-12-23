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
	l                                       *launcher
	th                                      *material.Theme
	photo                                   paint.ImageOp
	play                                    widget.Clickable
	cancel                                  widget.Clickable
	action                                  widget.Clickable
	update                                  widget.Clickable
	repair                                  widget.Clickable
	less, more                              widget.Clickable
	optional                                map[string]*optionWidgets
	gameDir                                 widget.Clickable
	mcDir                                   widget.Clickable
	openMC                                  widget.Clickable
	pencil, info, folder, chip, minus, plus *widget.Icon
	links                                   []*link
	whimsy                                  *whimsy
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
	th.Palette = material.Palette{Fg: ink, Bg: white, ContrastBg: coral, ContrastFg: ink}
	img, err := jpeg.Decode(bytes.NewReader(photoJPG))
	if err != nil {
		panic(err)
	}
	icon := func(data []byte) *widget.Icon {
		i, err := widget.NewIcon(data)
		if err != nil {
			panic(err)
		}
		return i
	}
	return &ui{l: l, th: th, info: icon(icons.ActionInfoOutline), pencil: icon(icons.EditorModeEdit), folder: icon(icons.FileFolder),
		chip: icon(icons.HardwareMemory), minus: icon(icons.ContentRemove), plus: icon(icons.ContentAdd), whimsy: newWhimsy(core.ReducedMotion()), photo: paint.NewImageOp(img), optional: map[string]*optionWidgets{},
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
				l.Font.Typeface, l.Color, l.LineHeightScale = "Bungee", white, 1
				return l.Layout(gtx)
			}),
			layout.Rigid(u.text(21, font.SemiBold, white, "NeoForge "+u.minecraft()+" Server")),
			gap(2),
			layout.Rigid(u.text(16, font.Normal, white, "The civilization in Minecraft")))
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
	wide        bool // no settings on screen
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
		}
		if v.note != "" {
			s.title, s.body = v.note, ""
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
	var kids []layout.FlexChild
	if s.title != "" {
		kids = append(kids, layout.Rigid(u.text(18, font.SemiBold, s.tone, s.title)))
	}
	if s.body != "" {
		kids = append(kids, gap(2), layout.Rigid(u.text(15, font.Normal, muted, s.body)))
	}
	switch {
	case v.phase == working:
		kids = append(kids, gap(14), layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.bar(gtx, v.progress) }))
	case s.second != nil:
		kids = append(kids, gap(8), layout.Rigid(u.button(s.second, s.secondLabel, line, ink, 15, 6, 14)))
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
		b.CornerRadius = 8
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
					l.Font.Typeface, l.Alignment, l.LineHeightScale = "Bungee", text.Middle, 1.1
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
			d := layout.Flex{Alignment: layout.Middle}.Layout(gtx,
				layout.Rigid(u.icon(u.folder, muted)),
				layout.Rigid(layout.Spacer{Width: 8}.Layout),
				layout.Rigid(u.text(16, font.SemiBold, ink, shortPath(u.l.core.GameDir()))),
				layout.Rigid(layout.Spacer{Width: 8}.Layout),
				layout.Rigid(u.icon(u.pencil, ink)))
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
	paint.FillShape(gtx.Ops, coral, clip.Rect{Min: image.Pt(from, 0), Max: image.Pt(to, size.Y)}.Op())
	return layout.Dimensions{Size: size}
}

// memory is one rounded control with the amount between a minus and a plus.
func (u *ui) memory(gtx layout.Context, v view) layout.Dimensions {
	if v.picking {
		gtx = gtx.Disabled()
	}
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
		layout.Rigid(u.icon(u.chip, muted)),
		layout.Rigid(layout.Spacer{Width: 8}.Layout),
		layout.Rigid(u.text(16, font.SemiBold, ink, "Memory")),
		layout.Rigid(layout.Spacer{Width: 14}.Layout),
		layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			m := op.Record(gtx.Ops)
			d := layout.UniformInset(3).Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
					layout.Rigid(u.step(&u.less, u.minus, "Less memory")),
					layout.Rigid(func(gtx layout.Context) layout.Dimensions {
						gtx.Constraints.Min.X = gtx.Dp(60)
						l := material.Label(u.th, 15, fmt.Sprintf("%d GB", u.l.core.Settings.MemoryMB/1024))
						l.Alignment, l.Font.Weight = text.Middle, font.SemiBold
						return l.Layout(gtx)
					}),
					layout.Rigid(u.step(&u.more, u.plus, "More memory")),
				)
			})
			call := m.Stop()
			paint.FillShape(gtx.Ops, line, clip.UniformRRect(image.Rectangle{Max: d.Size}, d.Size.Y/2).Op(gtx.Ops))
			call.Add(gtx.Ops)
			return d
		}),
	)
}

// step is a round white button inside the memory control.
func (u *ui) step(c *widget.Clickable, i *widget.Icon, desc string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			semantic.DescriptionOp(desc).Add(gtx.Ops)
			n := gtx.Dp(26)
			circle := clip.Ellipse{Max: image.Pt(n, n)}
			bg, fg := white, ink
			if c.Hovered() || gtx.Focused(c) {
				bg, fg = ink, white
			}
			paint.FillShape(gtx.Ops, bg, circle.Op(gtx.Ops))
			defer circle.Push(gtx.Ops).Pop()
			pointer.CursorPointer.Add(gtx.Ops)
			gtx.Constraints = layout.Exact(image.Pt(n, n))
			return layout.UniformInset(5).Layout(gtx, func(gtx layout.Context) layout.Dimensions { return i.Layout(gtx, fg) })
		})
	}
}

func (u *ui) icon(i *widget.Icon, c color.NRGBA) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		gtx.Constraints = layout.Exact(image.Pt(gtx.Dp(18), gtx.Dp(18)))
		return i.Layout(gtx, c)
	}
}

type optionWidgets struct{ check, info widget.Clickable }

// option is a checkbox for an optional mod, centered under the main button.
// Its info icon explains the mod while the pointer or keyboard is on it.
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
		d := layout.Flex{Alignment: layout.Middle}.Layout(gtx,
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return focusRing(gtx, &w.check, func(gtx layout.Context) layout.Dimensions {
					return w.check.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
						semantic.CheckBox.Add(gtx.Ops)
						semantic.SelectedOp(on).Add(gtx.Ops)
						d := layout.Flex{Alignment: layout.Middle}.Layout(gtx,
							layout.Rigid(func(gtx layout.Context) layout.Dimensions { return box(gtx, on) }),
							layout.Rigid(layout.Spacer{Width: 7}.Layout),
							layout.Rigid(u.text(14, font.SemiBold, ink, "Play with "+o.Label)))
						defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
						pointer.CursorPointer.Add(gtx.Ops)
						return d
					})
				})
			}),
			layout.Rigid(layout.Spacer{Width: 6}.Layout),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return focusRing(gtx, &w.info, func(gtx layout.Context) layout.Dimensions {
					return w.info.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
						semantic.DescriptionOp(o.Detail).Add(gtx.Ops)
						gtx.Constraints = layout.Exact(image.Pt(gtx.Dp(17), gtx.Dp(17)))
						return u.info.Layout(gtx, muted)
					})
				})
			}),
		)
		row = d.Size.X
		return d
	})
	if w.info.Hovered() || gtx.Focused(&w.info) {
		m := op.Record(gtx.Ops)
		u.tip(gtx, o.Detail, (size.X+row-gtx.Dp(17))/2)
		op.Defer(gtx.Ops, m.Stop()) // over the footer
	}
	return d
}

// tip is a small dark note just below the option, pointing up at x.
func (u *ui) tip(gtx layout.Context, s string, x int) {
	m := op.Record(gtx.Ops)
	tgtx := gtx
	tgtx.Constraints = layout.Constraints{Min: image.Pt(gtx.Constraints.Max.X, 0), Max: image.Pt(gtx.Constraints.Max.X, gtx.Dp(100))}
	d := layout.Inset{Top: 4, Bottom: 5, Left: 10, Right: 10}.Layout(tgtx, func(gtx layout.Context) layout.Dimensions {
		l := material.Label(u.th, 12, s)
		l.Color, l.Alignment = white, text.Middle
		return l.Layout(gtx)
	})
	call := m.Stop()
	defer op.Offset(image.Pt(0, gtx.Constraints.Max.Y+gtx.Dp(3))).Push(gtx.Ops).Pop()
	paint.FillShape(gtx.Ops, ink, clip.UniformRRect(image.Rectangle{Max: d.Size}, gtx.Dp(5)).Op(gtx.Ops))
	mid, h := float32(x), float32(gtx.Dp(5))
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(f32.Pt(mid-h, 0))
	p.LineTo(f32.Pt(mid, -h))
	p.LineTo(f32.Pt(mid+h, 0))
	p.Close()
	paint.FillShape(gtx.Ops, ink, clip.Outline{Path: p.End()}.Op())
	call.Add(gtx.Ops)
}

func box(gtx layout.Context, on bool) layout.Dimensions {
	d := gtx.Dp(16)
	r := clip.UniformRRect(image.Rect(0, 0, d, d), gtx.Dp(3))
	if !on {
		r = clip.UniformRRect(image.Rect(1, 1, d-1, d-1), gtx.Dp(3))
		paint.FillShape(gtx.Ops, muted, clip.Stroke{Path: r.Path(gtx.Ops), Width: float32(gtx.Dp(2))}.Op())
		return layout.Dimensions{Size: image.Pt(d, d)}
	}
	paint.FillShape(gtx.Ops, ink, r.Op(gtx.Ops))
	f := float32(d)
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(f32.Pt(.24*f, .51*f))
	p.LineTo(f32.Pt(.42*f, .69*f))
	p.LineTo(f32.Pt(.76*f, .33*f))
	paint.FillShape(gtx.Ops, white, clip.Stroke{Path: p.End(), Width: .13 * f}.Op())
	return layout.Dimensions{Size: image.Pt(d, d)}
}

func (u *ui) textButton(gtx layout.Context, c *widget.Clickable, label string, col color.NRGBA) layout.Dimensions {
	return focusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
		return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			if c.Hovered() {
				col = ink
			}
			d := layout.Inset{Top: 4, Bottom: 4}.Layout(gtx, u.text(12, font.Normal, col, label))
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
		l := material.Label(u.th, 12, "Version "+show)
		l.Color, l.Alignment = muted, text.End
		gtx.Constraints.Min.X = gtx.Constraints.Max.X
		return l.Layout(gtx)
	}))
	return layout.Flex{Alignment: layout.Middle}.Layout(gtx, kids...)
}
