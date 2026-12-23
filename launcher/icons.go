package main

import (
	"image"
	"image/color"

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

// shape fills a polygon with corners given in Dp.
func shape(gtx layout.Context, c color.NRGBA, corners ...f32.Point) {
	scale := gtx.Metric.PxPerDp
	var p clip.Path
	p.Begin(gtx.Ops)
	p.MoveTo(corners[0].Mul(scale))
	for _, q := range corners[1:] {
		p.LineTo(q.Mul(scale))
	}
	p.Close()
	paint.FillShape(gtx.Ops, c, clip.Outline{Path: p.End()}.Op())
}

// pencil points to the bottom left and has a coral eraser.
func pencil(gtx layout.Context) layout.Dimensions {
	// at is a point along the pencil from its tip, and to one side of it.
	at := func(along, side float32) f32.Point {
		const d = 0.7071
		return f32.Pt(1.22+(along+side)*d, 16.78+(side-along)*d)
	}
	const half = 3
	shape(gtx, ink, at(0, 0), at(5, -half), at(14, -half), at(14, half), at(5, half))
	shape(gtx, coral, at(15.5, -half), at(19, -half), at(19, half), at(15.5, half))
	return layout.Dimensions{Size: image.Pt(gtx.Dp(18), gtx.Dp(18))}
}

// info is a white i on a dark square, the same size as the checkbox.
func info(gtx layout.Context) layout.Dimensions {
	r := func(c color.NRGBA, x0, y0, x1, y1 unit.Dp) {
		paint.FillShape(gtx.Ops, c, clip.Rect(image.Rect(gtx.Dp(x0), gtx.Dp(y0), gtx.Dp(x1), gtx.Dp(y1))).Op())
	}
	r(ink, 0, 0, 20, 20)
	r(white, 8, 4, 12, 7)
	r(white, 8, 9, 12, 16)
	return layout.Dimensions{Size: image.Pt(gtx.Dp(20), gtx.Dp(20))}
}
