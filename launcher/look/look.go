// Package look is what the Neoplex Launcher and the Neoplex Server app have in
// common on screen: the picture, the colors, the font and the controls.
package look

import (
	"bytes"
	_ "embed"
	"image"
	"image/color"
	"image/jpeg"
	"math"
	"path/filepath"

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
)

var (
	//go:embed assets/harbor.jpg
	photoJPG []byte
	//go:embed assets/Bungee-Regular.ttf
	bungee []byte
	//go:embed assets/Exo2-Medium.ttf
	exo []byte
)

func RGB(v uint32) color.NRGBA { return color.NRGBA{uint8(v >> 16), uint8(v >> 8), uint8(v), 255} }

var (
	White     = RGB(0xFFFFFF)
	Ink       = RGB(0x231C17)
	Muted     = RGB(0x6E635B)
	Line      = RGB(0xEFEDEA)
	Coral     = RGB(0xFF8559) // the main button and the progress bar
	CoralText = RGB(0xB0401A)
	Red       = RGB(0xB3261E)
)

// Mono is for commands and logs, because Bungee has no small letters.
const Mono = font.Typeface("Exo 2")

type Look struct {
	Theme *material.Theme
	photo paint.ImageOp
}

func New() *Look {
	var faces []font.FontFace
	for name, b := range map[font.Typeface][]byte{"Bungee": bungee, Mono: exo} {
		face, err := opentype.Parse(b)
		if err != nil {
			panic(err)
		}
		faces = append(faces, font.FontFace{Font: font.Font{Typeface: name}, Face: face})
	}
	th := material.NewTheme()
	th.Shaper = text.NewShaper(text.NoSystemFonts(), text.WithCollection(faces))
	th.Face = "Bungee"
	th.Palette = material.Palette{Fg: Ink, Bg: White, ContrastBg: Coral, ContrastFg: Ink}
	img, err := jpeg.Decode(bytes.NewReader(photoJPG))
	if err != nil {
		panic(err)
	}
	return &Look{Theme: th, photo: paint.NewImageOp(img)}
}

const (
	season       = "2" // raised after the title
	seasonSize   = unit.Sp(33.6)
	Margin       = unit.Dp(36)
	barHeight    = unit.Dp(172)
	mainWidth    = unit.Dp(232)
	mainHeight   = unit.Dp(120) // taller than the bar allows, so it overlaps the picture
	optionHeight = unit.Dp(26)
	mainBottom   = unit.Dp(76) // the options and the footer go below
)

// Window is everything on screen.
type Window struct {
	Picture layout.Widget
	Status  layout.Widget   // on the left of the white bar
	Main    layout.Widget   // the big button
	Note    layout.Widget   // a line below the big button, if any
	Options []layout.Widget // below the big button, instead of a note
	Rows    int             // room for this many options, at least 1
	Footer  layout.Widget
}

// Layout is the picture, a white bar below, and the main button over both.
func (w Window) Layout(gtx layout.Context) layout.Dimensions {
	paint.Fill(gtx.Ops, White)
	size := gtx.Constraints.Max
	extra := max(0, w.Rows-1) * gtx.Dp(optionHeight)
	bar := gtx.Dp(barHeight) + extra
	m := gtx.Dp(Margin)
	at := func(r image.Rectangle, w layout.Widget) {
		defer op.Offset(r.Min).Push(gtx.Ops).Pop()
		gtx := gtx
		gtx.Constraints = layout.Exact(r.Size())
		w(gtx)
	}
	at(image.Rect(0, 0, size.X, size.Y-bar), w.Picture)
	right := image.Rect(size.X-m-gtx.Dp(mainWidth), 0, size.X-m, size.Y-gtx.Dp(mainBottom)-extra)
	right.Min.Y = right.Max.Y - gtx.Dp(mainHeight)
	at(image.Rect(m, size.Y-bar+gtx.Dp(18), right.Min.X-gtx.Dp(24), size.Y), w.Status)
	at(right, w.Main)
	if w.Note != nil {
		at(image.Rect(m, right.Max.Y+gtx.Dp(10), size.X, size.Y), w.Note)
	}
	for i, o := range w.Options {
		y := right.Max.Y + gtx.Dp(7) + i*gtx.Dp(optionHeight)
		at(image.Rect(right.Min.X, y, right.Max.X, y+gtx.Dp(optionHeight)), o)
	}
	at(image.Rect(m, size.Y-gtx.Dp(38), size.X-m, size.Y), func(gtx layout.Context) layout.Dimensions {
		gtx.Constraints.Min.Y = 0
		return w.Footer(gtx)
	})
	return layout.Dimensions{Size: size}
}

// Picture is a real Minecraft screenshot with the name on it. overlay, if
// any, goes between the two.
func (l *Look) Picture(gtx layout.Context, subtitle string, overlay func(layout.Context, image.Point)) layout.Dimensions {
	size := gtx.Constraints.Max
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	img := layout.FPt(l.photo.Size())
	scale := max(float32(size.X)/img.X, float32(size.Y)/img.Y)
	off := layout.FPt(size).Sub(img.Mul(scale)).Mul(0.5)
	t := op.Affine(f32.AffineId().Scale(f32.Point{}, f32.Pt(scale, scale)).Offset(off)).Push(gtx.Ops)
	l.photo.Add(gtx.Ops)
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

	if overlay != nil {
		overlay(gtx, size)
	}
	gtx.Constraints.Min = image.Point{}
	layout.Inset{Left: Margin, Top: 22}.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
		return layout.Flex{Axis: layout.Vertical}.Layout(gtx,
			layout.Rigid(l.title),
			layout.Rigid(l.Text(18, White, subtitle)))
	})
	return layout.Dimensions{Size: size}
}

func (l *Look) title(gtx layout.Context) layout.Dimensions {
	name := material.Label(l.Theme, 80, "NEOPLEX")
	name.Color, name.LineHeightScale = White, 1
	// Letters have a little room before them, which grows with their size.
	// Take it back, so the N lines up with the small text.
	defer op.Offset(image.Pt(-gtx.Sp(4.5), 0)).Push(gtx.Ops).Pop()
	d := name.Layout(gtx)
	// The season, raised like an exponent: its top is level with the top of
	// the title. Capitals are 0.72 of the text size.
	n := material.Label(l.Theme, seasonSize, season)
	n.Color, n.LineHeightScale = White, 1
	m := op.Record(gtx.Ops)
	nd := n.Layout(gtx)
	c := m.Stop()
	top := func(d layout.Dimensions, size unit.Sp) int {
		return d.Size.Y - d.Baseline - int(math.Round(0.72*float64(gtx.Metric.PxPerSp)*float64(size)))
	}
	defer op.Offset(image.Pt(d.Size.X, top(d, 80)-top(nd, seasonSize))).Push(gtx.Ops).Pop()
	c.Add(gtx.Ops)
	return d
}

func (l *Look) Text(size unit.Sp, c color.NRGBA, s string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		t := material.Label(l.Theme, size, s)
		t.Color, t.LineHeightScale = c, 1.25
		return t.Layout(gtx)
	}
}

func Gap(h unit.Dp) layout.FlexChild { return layout.Rigid(layout.Spacer{Height: h}.Layout) }

// MainButton is the big one. A quiet one is gray.
func (l *Look) MainButton(c *widget.Clickable, label string, quiet bool) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		b := material.ButtonLayout(l.Theme, c)
		b.CornerRadius = 0
		size := unit.Sp(46)
		if len(label) > 6 {
			size = 23
		}
		if quiet {
			b.Background, size = Line, min(size, 30)
		}
		return FocusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
			return b.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				semantic.LabelOp(label).Add(gtx.Ops)
				return layout.UniformInset(14).Layout(gtx, func(gtx layout.Context) layout.Dimensions {
					t := material.Label(l.Theme, size, label)
					t.Alignment, t.LineHeightScale = text.Middle, 1.1
					if !quiet {
						t.Color = White
					}
					return t.Layout(gtx)
				})
			})
		})
	}
}

// Path is the folder in use. Clicking it or the pencil picks another.
func (l *Look) Path(c *widget.Clickable, dir, desc string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		return FocusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
			return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
				semantic.Button.Add(gtx.Ops)
				semantic.DescriptionOp(desc).Add(gtx.Ops)
				d := layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
					layout.Rigid(l.Text(14, Ink, ShortPath(dir))),
					layout.Rigid(layout.Spacer{Width: 8}.Layout),
					layout.Rigid(centered(16, 14, pencil)))
				defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
				pointer.CursorPointer.Add(gtx.Ops)
				return d
			})
		})
	}
}

// Stepper is one square box with a value between a minus and a plus.
func (l *Look) Stepper(label, value string, less, more *widget.Clickable) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		return layout.Flex{Alignment: layout.Middle}.Layout(gtx,
			layout.Rigid(l.Text(14, Ink, label)),
			layout.Rigid(layout.Spacer{Width: 14}.Layout),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				m := op.Record(gtx.Ops)
				d := layout.Flex{Alignment: layout.Middle}.Layout(gtx,
					layout.Rigid(l.step(less, minusIcon, "Less "+label)),
					layout.Rigid(func(gtx layout.Context) layout.Dimensions {
						gtx.Constraints.Min.X = gtx.Dp(60)
						t := material.Label(l.Theme, 14, value)
						t.Alignment = text.Middle
						return t.Layout(gtx)
					}),
					layout.Rigid(l.step(more, plusIcon, "More "+label)),
				)
				call := m.Stop()
				paint.FillShape(gtx.Ops, Line, clip.Rect{Max: d.Size}.Op())
				call.Add(gtx.Ops)
				return d
			}),
		)
	}
}

// Check is what a checkbox remembers: its own clicks and those on the
// question mark next to it.
type Check struct{ Click, help widget.Clickable }

// check is a checkbox and its question mark.
func (l *Look) check(c *Check, on bool, label, help string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		return layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return FocusRing(gtx, &c.Click, func(gtx layout.Context) layout.Dimensions {
					return c.Click.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
						semantic.CheckBox.Add(gtx.Ops)
						semantic.SelectedOp(on).Add(gtx.Ops)
						d := layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
							layout.Rigid(centered(20, 13, func(gtx layout.Context, d int) { box(gtx, d, on) })),
							layout.Rigid(layout.Spacer{Width: 7}.Layout),
							layout.Rigid(l.Text(13, Ink, label)))
						defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
						pointer.CursorPointer.Add(gtx.Ops)
						return d
					})
				})
			}),
			layout.Rigid(layout.Spacer{Width: 3}.Layout),
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				return FocusRing(gtx, &c.help, func(gtx layout.Context) layout.Dimensions {
					return c.help.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
						semantic.DescriptionOp(help).Add(gtx.Ops)
						col := CoralText
						if c.help.Hovered() {
							col = Ink
						}
						// The room around it makes it easier to point at.
						return layout.UniformInset(4).Layout(gtx, l.Text(13, col, "?"))
					})
				})
			}),
		)
	}
}

func (c *Check) asked(gtx layout.Context) bool { return c.help.Hovered() || gtx.Focused(&c.help) }

// Checkbox is centered in the space it gets. The question mark shows help
// while the pointer or keyboard is on it.
func (l *Look) Checkbox(c *Check, on bool, label, help string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		size := gtx.Constraints.Max
		var row int
		d := layout.Center.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			// A long label may be wider than the button above it.
			gtx.Constraints.Max.X = size.X + 2*gtx.Dp(Margin)
			d := l.check(c, on, label, help)(gtx)
			row = d.Size.X
			return d
		})
		if c.asked(gtx) {
			m := op.Record(gtx.Ops)
			l.tip(gtx, help, (size.X+row-gtx.Dp(18))/2, false)
			op.Defer(gtx.Ops, m.Stop()) // over the footer
		}
		return d
	}
}

// SmallCheckbox is a checkbox that takes only the room it needs, so several
// fit in a row.
func (l *Look) SmallCheckbox(c *Check, on bool, label, help string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		d := l.check(c, on, label, help)(gtx)
		if c.asked(gtx) {
			m := op.Record(gtx.Ops)
			gtx.Constraints = layout.Exact(d.Size)
			l.tip(gtx, help, d.Size.X-gtx.Dp(9), true)
			op.Defer(gtx.Ops, m.Stop())
		}
		return d
	}
}

// Under puts label in front of w, with w starting where the value of the
// Stepper called above starts.
func (l *Look) Under(above, label string, w layout.Widget) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		m := op.Record(gtx.Ops)
		width := l.Text(14, Ink, above)(gtx).Size.X
		m.Stop()
		return layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
			layout.Rigid(func(gtx layout.Context) layout.Dimensions {
				d := l.Text(14, Ink, label)(gtx)
				d.Size.X = max(d.Size.X, width)
				return d
			}),
			layout.Rigid(layout.Spacer{Width: 14}.Layout),
			layout.Rigid(w))
	}
}

// Note is one line below the main button and centered on it. A line too long
// for that ends where the button ends. more is a smaller line below.
func (l *Look) Note(title, body, more string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		size := gtx.Constraints.Max
		line := func(y int, w layout.Widget) {
			g := gtx
			g.Constraints = layout.Constraints{Max: image.Pt(size.X-gtx.Dp(Margin), size.Y)}
			m := op.Record(gtx.Ops)
			d := w(g)
			c := m.Stop()
			x := size.X - gtx.Dp(Margin) - d.Size.X
			if over := (d.Size.X - gtx.Dp(mainWidth)) / 2; over <= gtx.Dp(Margin)-gtx.Dp(8) {
				x += over
			}
			defer op.Offset(image.Pt(x, y)).Push(gtx.Ops).Pop()
			c.Add(gtx.Ops)
		}
		line(0, func(gtx layout.Context) layout.Dimensions {
			kids := []layout.FlexChild{layout.Rigid(l.Text(11, Ink, title))}
			if body != "" {
				kids = append(kids, layout.Rigid(layout.Spacer{Width: 8}.Layout), layout.Rigid(l.Text(10, Muted, body)))
			}
			return layout.Flex{Alignment: layout.Baseline}.Layout(gtx, kids...)
		})
		if more != "" {
			line(gtx.Dp(15), l.Text(9, Muted, more))
		}
		return layout.Dimensions{Size: size}
	}
}

// Button is a small button.
func (l *Look) Button(c *widget.Clickable, label string, bg, fg color.NRGBA, size unit.Sp, padY, padX unit.Dp) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		b := material.Button(l.Theme, c, label)
		b.Background, b.Color, b.TextSize = bg, fg, size
		b.CornerRadius = 0
		b.Inset = layout.Inset{Top: padY, Bottom: padY, Left: padX, Right: padX}
		return FocusRing(gtx, c, b.Layout)
	}
}

// FocusRing outlines whatever the keyboard is on.
func FocusRing(gtx layout.Context, c *widget.Clickable, w layout.Widget) layout.Dimensions {
	d := w(gtx)
	if gtx.Focused(c) {
		o := gtx.Dp(3)
		r := image.Rectangle{Min: image.Pt(-o, -o), Max: d.Size.Add(image.Pt(o, o))}
		paint.FillShape(gtx.Ops, Ink, clip.Stroke{Path: clip.Rect(r).Path(), Width: float32(gtx.Dp(2))}.Op())
	}
	return d
}

// Bar is a progress bar. A total of 0 means that the length is unknown.
func (l *Look) Bar(gtx layout.Context, done, total int64) layout.Dimensions {
	size := image.Pt(gtx.Constraints.Max.X, gtx.Dp(8))
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	paint.Fill(gtx.Ops, Line)
	from, to := 0, 0
	if total > 0 {
		to = int(int64(size.X) * done / total)
	} else { // unknown length: a short piece moves along
		w := size.X / 4
		from = int(gtx.Now.UnixMilli()/4)%(size.X+w) - w
		to = from + w
		gtx.Execute(op.InvalidateCmd{})
	}
	paint.FillShape(gtx.Ops, Coral, clip.Rect{Min: image.Pt(from, 0), Max: image.Pt(to, size.Y)}.Op())
	return layout.Dimensions{Size: size}
}

// step is a square button at either end of the memory box.
func (l *Look) step(c *widget.Clickable, icon []string, desc string) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			semantic.DescriptionOp(desc).Add(gtx.Ops)
			n := gtx.Dp(28)
			bg, fg := Ink, White
			if c.Hovered() || gtx.Focused(c) {
				bg = Coral
			}
			defer clip.Rect{Max: image.Pt(n, n)}.Push(gtx.Ops).Pop()
			paint.Fill(gtx.Ops, bg)
			pointer.CursorPointer.Add(gtx.Ops)
			layout.UniformInset(8).Layout(gtx, blocks(icon, 12, fg))
			return layout.Dimensions{Size: image.Pt(n, n)}
		})
	}
}

// tip is a small dark note just below the option, pointing up at x. It ends
// where the option ends, or with fromLeft starts where it starts.
func (l *Look) tip(gtx layout.Context, s string, x int, fromLeft bool) {
	m := op.Record(gtx.Ops)
	tgtx := gtx
	tgtx.Constraints = layout.Constraints{Min: image.Pt(gtx.Constraints.Max.X, 0), Max: image.Pt(gtx.Dp(400), gtx.Dp(100))}
	d := layout.Inset{Top: 4, Bottom: 5, Left: 10, Right: 10}.Layout(tgtx, func(gtx layout.Context) layout.Dimensions {
		t := material.Label(l.Theme, 10, s)
		t.Color, t.Alignment = White, text.Middle
		return t.Layout(gtx)
	})
	call := m.Stop()
	left := gtx.Constraints.Max.X - d.Size.X
	if fromLeft {
		left = 0
	}
	defer op.Offset(image.Pt(left, gtx.Constraints.Max.Y+gtx.Dp(3))).Push(gtx.Ops).Pop()
	paint.FillShape(gtx.Ops, Ink, clip.Rect{Max: d.Size}.Op())
	mid, h := float32(x-left), float32(gtx.Dp(5))
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(f32.Pt(mid-h, 0))
	p.LineTo(f32.Pt(mid, -h))
	p.LineTo(f32.Pt(mid+h, 0))
	p.Close()
	paint.FillShape(gtx.Ops, Ink, clip.Outline{Path: p.End()}.Op())
	call.Add(gtx.Ops)
}

// box is a checkbox: coral with a thick white check when it's on.
func box(gtx layout.Context, d int, on bool) {
	edge := gtx.Dp(2)
	size := image.Pt(d, d)
	if !on {
		paint.FillShape(gtx.Ops, Ink, clip.Rect{Max: size}.Op())
		paint.FillShape(gtx.Ops, White, clip.Rect{Min: image.Pt(edge, edge), Max: size.Sub(image.Pt(edge, edge))}.Op())
		return
	}
	paint.FillShape(gtx.Ops, Coral, clip.Rect{Max: size}.Op())
	u := float32(d) / 20
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(f32.Pt(3.6*u, 10*u))
	for _, q := range []f32.Point{{X: 5.7, Y: 7.9}, {X: 8.5, Y: 10.7}, {X: 14.3, Y: 4.9}, {X: 16.4, Y: 7}, {X: 8.5, Y: 14.9}} {
		p.LineTo(q.Mul(u))
	}
	p.Close()
	paint.FillShape(gtx.Ops, White, clip.Outline{Path: p.End()}.Op())
}

// TextButton is a word that can be clicked.
func (l *Look) TextButton(gtx layout.Context, c *widget.Clickable, label string, col color.NRGBA) layout.Dimensions {
	return FocusRing(gtx, c, func(gtx layout.Context) layout.Dimensions {
		return c.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
			semantic.Button.Add(gtx.Ops)
			if c.Hovered() {
				col = Ink
			}
			d := layout.Inset{Top: 4, Bottom: 4}.Layout(gtx, l.Text(10, col, label))
			defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
			pointer.CursorPointer.Add(gtx.Ops)
			return d
		})
	})
}

// ShortPath shows the folder and the one it's in, such as ".minecraft › Neoplex".
func ShortPath(p string) string {
	name, parent := filepath.Base(p), filepath.Base(filepath.Dir(p))
	if len(parent) <= 1 { // the top of a drive
		return name
	}
	return parent + " › " + name
}

// Short cuts a long message.
func Short(s string) string {
	if r := []rune(s); len(r) > 160 {
		return string(r[:160]) + "…"
	}
	return s
}

// Headline is what's going on, in one or two sentences. With beside, the
// smaller one goes next to the other.
func (l *Look) Headline(tone color.NRGBA, title, body string, beside bool) []layout.FlexChild {
	var kids []layout.FlexChild
	switch {
	case beside:
		return append(kids, layout.Rigid(func(gtx layout.Context) layout.Dimensions {
			return layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
				layout.Rigid(l.Text(15, tone, title)),
				layout.Rigid(layout.Spacer{Width: 10}.Layout),
				layout.Rigid(l.Text(12, Muted, body)))
		}))
	case title != "":
		kids = append(kids, layout.Rigid(l.Text(15, tone, title)))
	}
	if body != "" {
		kids = append(kids, Gap(2), layout.Rigid(l.Text(12, Muted, body)))
	}
	return kids
}
