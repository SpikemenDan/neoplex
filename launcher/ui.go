package main

import (
	"bytes"
	_ "embed"
	"fmt"
	"image"
	"image/color"
	"image/png"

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
	//go:embed assets/banner.png
	bannerPNG []byte
	//go:embed assets/Silkscreen-Bold.ttf
	silkscreen []byte
	//go:embed assets/Atkinson-Regular.ttf
	atkinson []byte
	//go:embed assets/Atkinson-Bold.ttf
	atkinsonBold []byte
)

func rgb(v uint32) color.NRGBA { return color.NRGBA{uint8(v >> 16), uint8(v >> 8), uint8(v), 255} }

var (
	ink    = rgb(0x14202B)
	ground = rgb(0x0C141C) // the banner's ground, so art and header join up
	raised = rgb(0x213443)
	pale   = rgb(0xEDE6D6)
	muted  = rgb(0xA3B0B8)
	brass  = rgb(0xD9A441)
	rogue  = rgb(0xF08A74) // the brand red #C8452F, lightened to read on ink
)

type link struct {
	click  widget.Clickable
	label  string
	target string
}

type ui struct {
	l          *launcher
	th         *material.Theme
	banner     paint.ImageOp
	size       image.Point
	play       widget.Clickable
	cancel     widget.Clickable
	action     widget.Clickable
	update     widget.Clickable
	repair     widget.Clickable
	less, more widget.Clickable
	choice     map[string]*widget.Clickable
	links      []*link
}

func newUI(l *launcher) *ui {
	var faces []font.FontFace
	for _, f := range []struct {
		name   string
		weight font.Weight
		data   []byte
	}{{"title", font.Bold, silkscreen}, {"body", font.Normal, atkinson}, {"body", font.Bold, atkinsonBold}} {
		face, err := opentype.Parse(f.data)
		if err != nil {
			panic(err)
		}
		faces = append(faces, font.FontFace{Font: font.Font{Typeface: font.Typeface(f.name), Weight: f.weight}, Face: face})
	}
	th := material.NewTheme()
	th.Shaper = text.NewShaper(text.NoSystemFonts(), text.WithCollection(faces))
	th.Face = "body"
	th.Palette = material.Palette{Fg: pale, Bg: ink, ContrastBg: brass, ContrastFg: ground}
	img, err := png.Decode(bytes.NewReader(bannerPNG))
	if err != nil {
		panic(err)
	}
	u := &ui{l: l, th: th, banner: paint.NewImageOp(img), size: img.Bounds().Size(), choice: map[string]*widget.Clickable{},
		links: []*link{
			{label: "Game folder", target: l.core.GameDir()},
			{label: "Log", target: l.core.LogPath()},
		}}
	u.banner.Filter = paint.FilterNearest
	return u
}

type view struct {
	phase                              phase
	progress                           core.Progress
	err                                *core.UserError
	note, installed, latest, newerThan string
	choices                            []core.Choice
}

func (u *ui) snapshot() view {
	m := &u.l.m
	m.mu.Lock()
	defer m.mu.Unlock()
	return view{m.phase, m.progress, m.err, m.note, m.installed, m.latest, m.newer, m.choices}
}

func (u *ui) layout(gtx layout.Context) layout.Dimensions {
	v := u.snapshot()
	u.handle(gtx, v)
	v = u.snapshot()
	paint.Fill(gtx.Ops, ink)
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx,
		layout.Rigid(u.header),
		layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
			return layout.Inset{Left: 32, Right: 32, Top: 24, Bottom: 12}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				return layout.Flex{}.Layout(gtx,
					layout.Flexed(1, func(gtx layout.Context) layout.Dimensions { return u.main(gtx, v) }),
					layout.Rigid(layout.Spacer{Width: 40}.Layout),
					layout.Rigid(func(gtx layout.Context) layout.Dimensions {
						gtx.Constraints.Min.X = gtx.Dp(280)
						gtx.Constraints.Max.X = gtx.Dp(280)
						return u.settings(gtx, v)
					}),
				)
			})
		}),
		layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.footer(gtx, v) }),
	)
}

func (u *ui) handle(gtx layout.Context, v view) {
	busy := v.phase == working
	if u.play.Clicked(gtx) && !busy {
		u.l.start(false)
		busy = true
	}
	if u.repair.Clicked(gtx) && !busy {
		u.l.start(true)
		busy = true
	}
	if u.cancel.Clicked(gtx) && busy && u.l.stop != nil {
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
			u.l.open(k.target)
		}
	}
	s := &u.l.core.Settings
	old := *s
	if u.less.Clicked(gtx) && !busy && s.MemoryMB > 3072 {
		s.MemoryMB -= 1024
	}
	if u.more.Clicked(gtx) && !busy && s.MemoryMB < 16384 {
		s.MemoryMB += 1024
	}
	for id, c := range u.choice {
		if c.Clicked(gtx) && !busy {
			s.Choice = id
		}
	}
	if *s != old {
		if err := u.l.core.SaveSettings(); err != nil {
			u.l.core.Log("settings: %v", err)
		}
	}
}

func (u *ui) header(gtx layout.Context) layout.Dimensions {
	size := image.Pt(gtx.Constraints.Max.X, gtx.Dp(216))
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	paint.Fill(gtx.Ops, ground)
	// Whole-number scaling keeps the pixels square; the art is anchored to the ground.
	scale := max(1, (size.X+u.size.X-1)/u.size.X)
	off := image.Pt((size.X-u.size.X*scale)/2, size.Y-u.size.Y*scale)
	st := op.Affine(f32.AffineId().Scale(f32.Point{}, f32.Pt(float32(scale), float32(scale))).Offset(layout.FPt(off))).Push(gtx.Ops)
	u.banner.Add(gtx.Ops)
	area := clip.Rect{Max: u.size}.Push(gtx.Ops)
	paint.PaintOp{}.Add(gtx.Ops)
	area.Pop()
	st.Pop()
	gtx.Constraints = layout.Exact(size)
	layout.Inset{Left: 32, Top: 22}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
		l := material.Label(u.th, 48, "NEOPLEX")
		l.Font = font.Font{Typeface: "title", Weight: font.Bold}
		l.MaxLines = 1
		return l.Layout(gtx)
	})
	return layout.Dimensions{Size: size}
}

func (u *ui) text(size unit.Sp, c color.NRGBA, s string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		l := material.Label(u.th, size, s)
		l.Color = c
		l.LineHeightScale = 1.3
		return l.Layout(gtx)
	}
}

func (u *ui) bold(size unit.Sp, c color.NRGBA, s string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		l := material.Label(u.th, size, s)
		l.Color, l.Font.Weight = c, font.Bold
		return l.Layout(gtx)
	}
}

func gap(h unit.Dp) layout.FlexChild { return layout.Rigid(layout.Spacer{Height: h}.Layout) }

// main is the left side: what's happening, and the one button that matters.
func (u *ui) main(gtx layout.Context, v view) layout.Dimensions {
	title, body, tone := "", "", pale
	button, label := &u.play, "Play"
	switch v.phase {
	case idle:
		switch {
		case v.installed == "":
			title = "Ready to install"
			body = "The first Play downloads NeoForge and every mod, up to 500 MB. After that, only what changed."
		case v.latest != "" && v.latest != v.installed:
			title = "Update ready: pack " + v.latest
			body = "You have " + v.installed + ". Play updates it first."
		case v.latest != "":
			title = "Pack " + v.installed + " is up to date"
			body = "Play opens the Minecraft Launcher with the Neoplex profile."
		default:
			title = "Pack " + v.installed + " is installed"
			body = "Play checks for updates, then opens the Minecraft Launcher."
		}
		if v.note != "" {
			body = v.note
		}
	case working:
		title, body = "Getting Neoplex ready", v.progress.Step
	case ready:
		title = "Now press Play in the Minecraft Launcher"
		body = "Pick the Neoplex profile if it isn't already selected. The launcher may warn that the game is modded; that's expected."
		if v.note != "" {
			body = v.note + " " + body
		}
		label = "Play again"
	case failed:
		title, body = "One thing first", v.err.Msg
		if v.err.Err != nil {
			title, tone = "That didn't work", rogue
			body += "\n\nDetails: " + short(v.err.Err.Error())
		}
		label = "Try again"
	}

	kids := []layout.FlexChild{
		layout.Rigid(u.bold(23, tone, title)), gap(8),
		layout.Rigid(u.text(16, muted, body)), gap(20),
	}
	if v.phase == working {
		kids = append(kids,
			layout.Rigid(func(gtx layout.Context) layout.Dimensions { return u.bar(gtx, v.progress) }), gap(20),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				gtx.Constraints.Min.X = 0
				return u.button(&u.cancel, "Stop", raised, pale, 16, 10, 22)(gtx)
			}))
	} else {
		kids = append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			row := []layout.FlexChild{layout.Rigid(u.button(button, label, brass, ground, 24, 15, 48))}
			if v.phase == failed && v.err.Label != "" {
				row = append(row, layout.Rigid(layout.Spacer{Width: 12}.Layout),
					layout.Rigid(u.button(&u.action, v.err.Label, raised, pale, 16, 12, 18)))
			}
			return layout.Flex{Alignment: layout.Middle}.Layout(gtx, row...)
		}))
	}
	return layout.Flex{Axis: layout.Vertical}.Layout(gtx, kids...)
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
		b.Font.Weight, b.CornerRadius = font.Bold, 3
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
		paint.FillShape(gtx.Ops, pale, clip.Stroke{Path: clip.UniformRRect(r, gtx.Dp(5)).Path(gtx.Ops), Width: float32(gtx.Dp(2))}.Op())
	}
	return d
}

func (u *ui) bar(gtx layout.Context, p core.Progress) layout.Dimensions {
	size := image.Pt(gtx.Constraints.Max.X, gtx.Dp(12))
	paint.FillShape(gtx.Ops, raised, clip.Rect{Max: size}.Op())
	cell, space := gtx.Dp(12), gtx.Dp(2)
	n := size.X / cell
	lit := func(i int) bool { return p.Total > 0 && int64(i)*p.Total < p.Done*int64(n) }
	if p.Total == 0 { // unknown length: a short run of blocks moves along
		pos := int(gtx.Now.UnixMilli()/90) % (n + 6)
		lit = func(i int) bool { return i <= pos && i > pos-6 }
		gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(90e6)})
	}
	for i := 0; i < n; i++ {
		if lit(i) {
			paint.FillShape(gtx.Ops, brass, clip.Rect{Min: image.Pt(i*cell, 0), Max: image.Pt((i+1)*cell-space, size.Y)}.Op())
		}
	}
	return layout.Dimensions{Size: size}
}

func (u *ui) settings(gtx layout.Context, v view) layout.Dimensions {
	s := u.l.core.Settings
	if v.phase == working {
		gtx = gtx.Disabled()
	}
	var kids []layout.FlexChild
	if len(v.choices) > 0 {
		kids = append(kids, layout.Rigid(u.bold(16, pale, "Extra view distance")), gap(6))
		opts := append([]core.Choice{{Label: "Off", Detail: "Best for most PCs"}}, v.choices...)
		for _, o := range opts {
			detail := ""
			if o.ID == "" {
				detail = o.Detail
			}
			kids = append(kids, layout.Rigid(u.radio(o.ID, o.Label, detail, s.Choice == o.ID)))
		}
		kids = append(kids, gap(4), layout.Rigid(u.text(14, muted, "Needs a strong PC. One at most.")), gap(18))
	}
	kids = append(kids,
		layout.Rigid(u.bold(16, pale, "Memory for Minecraft")), gap(8),
		layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
				layout.Rigid(u.step(&u.less, "−", "Less memory")),
				layout.Rigid(func(gtx layout.Context) layout.Dimensions {
					gtx.Constraints.Min.X = gtx.Dp(84)
					l := material.Label(u.th, 18, fmt.Sprintf("%d GB", s.MemoryMB/1024))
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
		return u.button(c, sign, raised, pale, 18, 6, 14)(gtx)
	}
}

func (u *ui) radio(id, label, detail string, on bool) layout.Widget {
	c := u.choice[id]
	if c == nil {
		c = new(widget.Clickable)
		u.choice[id] = c
	}
	return func(gtx layout.Context) layout.Dimensions {
		return focusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
			return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				semantic.RadioButton.Add(gtx.Ops)
				semantic.SelectedOp(on).Add(gtx.Ops)
				gtx.Constraints.Min.X = gtx.Constraints.Max.X
				return layout.Inset{Top: 5, Bottom: 5}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
					return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
						layout.Rigid(func(gtx layout.Context) layout.Dimensions {
							d, in := gtx.Dp(18), gtx.Dp(5)
							edge := muted
							if on {
								edge = brass
							}
							paint.FillShape(gtx.Ops, edge, clip.Rect{Max: image.Pt(d, d)}.Op())
							b := gtx.Dp(2)
							paint.FillShape(gtx.Ops, ink, clip.Rect{Min: image.Pt(b, b), Max: image.Pt(d-b, d-b)}.Op())
							if on {
								paint.FillShape(gtx.Ops, brass, clip.Rect{Min: image.Pt(in, in), Max: image.Pt(d-in, d-in)}.Op())
							}
							return layout.Dimensions{Size: image.Pt(d, d)}
						}),
						layout.Rigid(layout.Spacer{Width: 10}.Layout),
						layout.Rigid(u.text(16, pale, label)),
						layout.Rigid(layout.Spacer{Width: 8}.Layout),
						layout.Flexed(1, u.text(14, muted, detail)),
					)
				})
			})
		})
	}
}

func (u *ui) footer(gtx layout.Context, v view) layout.Dimensions {
	return layout.Inset{Left: 32, Right: 32, Bottom: 14}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
		var kids []layout.FlexChild
		add := func(c *widget.Clickable, label string, col color.NRGBA) {
			kids = append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return focusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
					return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
						semantic.Button.Add(gtx.Ops)
						if c.Hovered() {
							col = pale
						}
						d := layout.Inset{Top: 6, Bottom: 6}.Layout(gtx, u.text(14, col, label))
						defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
						pointer.CursorPointer.Add(gtx.Ops)
						return d
					})
				})
			}), layout.Rigid(layout.Spacer{Width: 22}.Layout))
		}
		add(&u.repair, "Repair", muted)
		for _, k := range u.links {
			add(&k.click, k.label, muted)
		}
		if v.newerThan != "" {
			add(&u.update, "Get launcher "+v.newerThan, brass)
		}
		kids = append(kids, layout.Flexed(1, func(gtx layout.Context) layout.Dimensions {
			l := material.Label(u.th, 14, "Launcher "+version)
			l.Color, l.Alignment = muted, text.End
			gtx.Constraints.Min.X = gtx.Constraints.Max.X
			return l.Layout(gtx)
		}))
		return layout.Flex{Alignment: layout.Middle}.Layout(gtx, kids...)
	})
}
