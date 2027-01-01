package look

import (
	"bytes"
	_ "embed"
	"image"
	"image/color"
	"image/png"

	"gioui.org/f32"
	"gioui.org/font"
	"gioui.org/gesture"
	"gioui.org/io/pointer"
	"gioui.org/io/semantic"
	"gioui.org/io/system"
	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/op/clip"
	"gioui.org/op/paint"
	"gioui.org/unit"
	"gioui.org/widget/material"
)

var (
	//go:embed assets/player64.png
	PlayerIcon []byte
	//go:embed assets/host64.png
	HostIcon []byte
	//go:embed assets/player64-beta.png
	BetaPlayerIcon []byte
	//go:embed assets/host64-beta.png
	BetaHostIcon []byte
)

// titleBar is the strip on top of the window where the app draws it itself.
// Windows shows minimize and maximize together or not at all, and this window
// can't be maximized.
type titleBar struct {
	title       string
	icon        paint.ImageOp
	away        bool // another window is in front
	out         bool // the mouse has left the window
	small, shut gesture.Click
	do          system.Action // what was clicked in this frame
}

const titleButton = unit.Dp(46)

func newTitleBar(title string, icon []byte) titleBar {
	img, err := png.Decode(bytes.NewReader(icon))
	if err != nil {
		panic(err)
	}
	return titleBar{title: title, icon: paint.NewImageOp(img)}
}

func (t *titleBar) layout(gtx layout.Context, l *Look) {
	size := gtx.Constraints.Max
	paint.FillShape(gtx.Ops, White, clip.Rect{Max: size}.Op())

	side := gtx.Dp(16)
	func() {
		defer op.Offset(image.Pt(gtx.Dp(12), (size.Y-side)/2)).Push(gtx.Ops).Pop()
		defer clip.Rect{Max: image.Pt(side, side)}.Push(gtx.Ops).Pop()
		k := float32(side) / float32(t.icon.Size().X)
		defer op.Affine(f32.AffineId().Scale(f32.Point{}, f32.Pt(k, k))).Push(gtx.Ops).Pop()
		t.icon.Add(gtx.Ops)
		paint.PaintOp{}.Add(gtx.Ops)
	}()

	name := material.Label(l.Theme, 12, t.title)
	name.Font.Weight = font.Normal
	name.Color = Ink
	if t.away {
		name.Color = Muted
	}
	m := op.Record(gtx.Ops)
	in := gtx
	in.Constraints.Min = image.Point{}
	d := name.Layout(in)
	c := m.Stop()
	func() {
		defer op.Offset(image.Pt(gtx.Dp(36), (size.Y-d.Size.Y)/2)).Push(gtx.Ops).Pop()
		c.Add(gtx.Ops)
	}()

	w := gtx.Dp(titleButton)
	t.button(gtx, &t.small, "Minimize", size.X-2*w, system.ActionMinimize, RGB(0xE9E6E3), Ink)
	t.button(gtx, &t.shut, "Close", size.X-w, system.ActionClose, RGB(0xC42B1C), White)
}

// button can't be reached with Tab, like the ones Windows draws.
func (t *titleBar) button(gtx layout.Context, c *gesture.Click, label string, x int, do system.Action, bg, over color.NRGBA) {
	for {
		e, ok := c.Update(gtx.Source)
		if !ok {
			break
		}
		if e.Kind == gesture.KindClick {
			t.do = do
		}
	}
	size := image.Pt(gtx.Dp(titleButton), gtx.Constraints.Max.Y)
	defer op.Offset(image.Pt(x, 0)).Push(gtx.Ops).Pop()
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	semantic.Button.Add(gtx.Ops)
	semantic.LabelOp(label).Add(gtx.Ops)
	c.Add(gtx.Ops)
	pointer.CursorDefault.Add(gtx.Ops)
	sign := Ink
	if t.away {
		sign = Muted
	}
	if c.Hovered() && !t.out {
		paint.Fill(gtx.Ops, bg)
		sign = over
	}

	// Whole pixels, so the lines stay sharp.
	n, line := gtx.Dp(10), max(1, gtx.Dp(1))
	at := image.Pt((size.X-n)/2, (size.Y-n)/2)
	if do == system.ActionMinimize {
		y := at.Y + n/2
		paint.FillShape(gtx.Ops, sign, clip.Rect{Min: image.Pt(at.X, y), Max: image.Pt(at.X+n, y+line)}.Op())
		return
	}
	a, b := layout.FPt(at), layout.FPt(at.Add(image.Pt(n, n)))
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(a)
	p.LineTo(b)
	p.MoveTo(f32.Pt(b.X, a.Y))
	p.LineTo(f32.Pt(a.X, b.Y))
	paint.FillShape(gtx.Ops, sign, clip.Stroke{Path: p.End(), Width: float32(line) * 1.1}.Op())
}
