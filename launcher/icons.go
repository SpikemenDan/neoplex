package main

import (
	"image"
	"image/color"

	"gioui.org/layout"
	"gioui.org/op/clip"
	"gioui.org/op/paint"
	"gioui.org/unit"
)

// Blocky icons to go with the font. Each # is one square.
var (
	folderIcon = []string{
		"####.....",
		"#########",
		".........",
		"#########",
		"#########",
		"#########",
		"#########",
	}
	chipIcon = []string{
		"..#.#.#..",
		".#######.",
		"##.....##",
		".#.###.#.",
		"##.###.##",
		".#.###.#.",
		"##.....##",
		".#######.",
		"..#.#.#..",
	}
	pencilIcon = []string{
		".....##..",
		"....#.##.",
		"...###.##",
		"..######.",
		".######..",
		"#.####...",
		"#..##....",
		"####.....",
	}
	infoIcon = []string{
		"#########",
		"#.......#",
		"#...#...#",
		"#.......#",
		"#...#...#",
		"#...#...#",
		"#...#...#",
		"#.......#",
		"#########",
	}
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
	checkIcon = []string{
		"......#",
		".....##",
		"#...##.",
		"##.##..",
		".###...",
		"..#....",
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
