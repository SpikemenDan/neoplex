package main

import (
	"image"
	"image/color"
	"math"

	"gioui.org/f32"
	"gioui.org/layout"
	"gioui.org/op/clip"
	"gioui.org/op/paint"
	"gioui.org/unit"
)

// The signs on the memory buttons. Each # is one square.
var (
	minusIcon = []string{
		"......",
		"......",
		"######",
		"######",
		"......",
		"......",
	}
	plusIcon = []string{
		"..##..",
		"..##..",
		"######",
		"######",
		"..##..",
		"..##..",
	}
)

// blocks draws an icon centered in a square of the given size. Squares are
// whole pixels, so the edges stay sharp.
func blocks(icon []string, size unit.Dp, c color.NRGBA) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		full := gtx.Dp(size)
		w, h := len(icon[0]), len(icon)
		n := max(1, full/max(w, h))
		x0, y0 := (full-w*n)/2, (full-h*n)/2
		for y, row := range icon {
			for x, r := range row {
				if r == '#' {
					p := image.Pt(x0+x*n, y0+y*n)
					paint.FillShape(gtx.Ops, c, clip.Rect{Min: p, Max: p.Add(image.Pt(n, n))}.Op())
				}
			}
		}
		return layout.Dimensions{Size: image.Pt(full, full)}
	}
}

// centered makes room for an icon that is centered on the capitals of text of
// the given size, when both are in a row aligned on the baseline. draw gets
// the side of the icon in pixels, which is at most one less than asked for, so
// that the space above and below comes out even at every display scale.
func centered(size unit.Dp, text unit.Sp, draw func(gtx layout.Context, d int)) layout.Widget {
	return func(gtx layout.Context) layout.Dimensions {
		capitals := int(math.Round(0.72 * float64(gtx.Metric.PxPerSp) * float64(text)))
		d := gtx.Dp(size)
		d -= (d - capitals) & 1
		draw(gtx, d)
		return layout.Dimensions{Size: image.Pt(d, d), Baseline: (d - capitals) / 2}
	}
}

// shape fills a polygon. Its corners are for an icon that is 20 wide.
func shape(gtx layout.Context, d int, corners ...f32.Point) {
	scale := float32(d) / 20
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(corners[0].Mul(scale))
	for _, q := range corners[1:] {
		p.LineTo(q.Mul(scale))
	}
	p.Close()
	paint.FillShape(gtx.Ops, ink, clip.Outline{Path: p.End()}.Op())
}

// pencil points to the bottom left. It is all one color, because with a light
// eraser it looks lower than the text.
func pencil(gtx layout.Context, d int) {
	// at is a point along the pencil from its tip, and to one side of it.
	at := func(along, side float32) f32.Point {
		const d = 0.7071
		return f32.Pt((along+side)*d, 20+(side-along)*d)
	}
	const half, end = 4, 24.28
	shape(gtx, d, at(0, 0), at(6, -half), at(17, -half), at(17, half), at(6, half))
	shape(gtx, d, at(19, -half), at(end, -half), at(end, half), at(19, half))
}

// info is a white i on a dark square.
func info(gtx layout.Context, d int) {
	fill := func(c color.NRGBA, r image.Rectangle) { paint.FillShape(gtx.Ops, c, clip.Rect(r).Op()) }
	fill(ink, image.Rect(0, 0, d, d))
	// Whole pixels keep the i sharp, and the same space on both sides keeps
	// it in the middle.
	n := (d + 2) / 5
	if (d-n)%2 != 0 {
		n++
	}
	x, top := (d-n)/2, (d+3)/6
	fill(white, image.Rect(x, top, x+n, top+n))
	fill(white, image.Rect(x, top+n+max(1, n/2), x+n, d-top))
}
