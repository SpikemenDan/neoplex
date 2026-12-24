package main

import (
	"image"
	"image/color"
	"math"
	"math/rand/v2"
	"time"

	"gioui.org/f32"
	"gioui.org/gesture"
	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/op/clip"
	"gioui.org/op/paint"

	"neoplex.dev/launcher/look"
)

// errands pass the time while files download.
var errands = []string{
	"Polishing the coins",
	"Oiling the trains",
	"Swearing in the justices",
	"Explaining taxes to the cows",
	"Asking the Drifters to behave",
	"Counting the treasury again",
	"Inflating the airships",
	"Painting everything coral",
	"Measuring the good land",
	"Hiding the President's snacks",
	"Untangling the conveyor belts",
	"Practicing the court voice",
}

type spark struct {
	x, y, vx, vy, size float32
	col                color.NRGBA
}

type burst struct {
	at     time.Time
	sparks []spark
}

type whimsy struct {
	still bool // the player asked their system for less motion
	n     int  // where the errands start

	pic    gesture.Click
	bursts []burst
	phase  phase
}

func newWhimsy(still bool) *whimsy {
	return &whimsy{still: still, n: rand.IntN(len(errands))}
}

func (w *whimsy) errand(now time.Time) string {
	return errands[(int(now.Unix()/4)+w.n)%len(errands)] + "…"
}

// tick starts the fireworks when an install finishes.
func (w *whimsy) tick(gtx layout.Context, p phase) {
	if p == ready && w.phase == working && !w.still {
		for i, at := range []f32.Point{{X: .3, Y: .3}, {X: .72, Y: .2}, {X: .5, Y: .42}} {
			w.launch(gtx.Now.Add(time.Duration(i)*450*time.Millisecond), at)
		}
	}
	w.phase = p
}

func (w *whimsy) launch(at time.Time, pos f32.Point) {
	if len(w.bursts) > 12 {
		return
	}
	cols := []color.NRGBA{look.Coral, look.RGB(0xFFC94D), look.RGB(0xFFF6E0), look.RGB(0xFFDF8F)}
	b := burst{at: at}
	for range 46 {
		a, v := rand.Float64()*2*math.Pi, 40+rand.Float64()*130
		b.sparks = append(b.sparks, spark{
			x: pos.X, y: pos.Y,
			vx: float32(math.Cos(a) * v), vy: float32(math.Sin(a) * v),
			size: 3 + 3*rand.Float32(), col: cols[rand.IntN(len(cols))],
		})
	}
	w.bursts = append(w.bursts, b)
}

// overlay draws the fireworks on the picture. Clicking the
// picture sets off a firework.
func (w *whimsy) overlay(gtx layout.Context, size image.Point) {
	defer clip.Rect{Max: size}.Push(gtx.Ops).Pop()
	w.pic.Add(gtx.Ops)
	for {
		e, ok := w.pic.Update(gtx.Source)
		if !ok {
			break
		}
		if e.Kind == gesture.KindClick && !w.still {
			w.launch(gtx.Now, f32.Pt(float32(e.Position.X)/float32(size.X), float32(e.Position.Y)/float32(size.Y)))
		}
	}
	if w.still {
		return
	}
	dp := float32(gtx.Dp(100)) / 100
	W, H := float32(size.X), float32(size.Y)
	const lasts = 1.6
	alive := w.bursts[:0]
	for _, b := range w.bursts {
		t := float32(gtx.Now.Sub(b.at).Seconds())
		if t > lasts {
			continue
		}
		alive = append(alive, b)
		if t < 0 {
			continue
		}
		ease := (1 - float32(math.Exp(float64(-2.6*t)))) / 1.6
		for _, s := range b.sparks {
			c := s.col
			c.A = uint8(255 * (1 - t/lasts))
			square(gtx, s.x*W+s.vx*ease*dp, s.y*H+(s.vy*ease+38*t*t)*dp, s.size*dp, c)
		}
	}
	w.bursts = alive
	if len(alive) > 0 {
		gtx.Execute(op.InvalidateCmd{})
	}
}

func square(gtx layout.Context, x, y, s float32, c color.NRGBA) {
	n := max(1, int(s+.5))
	p := image.Pt(int(x), int(y))
	paint.FillShape(gtx.Ops, c, clip.Rect{Min: p, Max: p.Add(image.Pt(n, n))}.Op())
}
