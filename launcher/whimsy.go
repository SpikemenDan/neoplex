package main

import (
	"image"
	"image/color"
	"math"
	"math/rand/v2"
	"time"

	"gioui.org/f32"
	"gioui.org/font"
	"gioui.org/gesture"
	"gioui.org/io/pointer"
	"gioui.org/io/semantic"
	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/op/clip"
	"gioui.org/op/paint"
	"gioui.org/widget"
	"gioui.org/widget/material"
)

// splashes sit next to the title, like the ones on Minecraft's title screen.
// Keep them short, and true to how the server works.
var splashes = []string{
	"Taxes included!",
	"See you in court!",
	"Vote for someone!",
	"Mind the Rogues!",
	"Cook your own lunch!",
	"All aboard!",
	"Coins go clink!",
	"Buy land early!",
	"Blame the economist!",
	"Pay your debts!",
	"Airships, probably!",
	"Order in the court!",
	"Claim it first!",
	"Now 100% orange!",
	"Bring a bodyguard!",
	"Cows can't vote!",
	"Read the rules!",
	"Click me again!",
}

// errands pass the time while files download.
var errands = []string{
	"Polishing the coins",
	"Oiling the trains",
	"Swearing in the justices",
	"Explaining taxes to the cows",
	"Asking the Rogues to behave",
	"Counting the treasury again",
	"Inflating the airships",
	"Painting everything orange",
	"Measuring the good land",
	"Hiding the President's snacks",
	"Untangling the conveyor belts",
	"Practicing the court voice",
}

// splashFor returns the line to show: a greeting on special days, until the
// player clicks past it.
func splashFor(day time.Time, n int, clicked bool) string {
	if !clicked {
		switch m, d := day.Month(), day.Day(); {
		case m == time.December && d >= 24 && d <= 26:
			return "Happy holidays!"
		case m == time.January && d == 1:
			return "Happy new year!"
		case m == time.October && d == 31:
			return "Spooky taxes!"
		}
	}
	return splashes[n%len(splashes)]
}

const frame = 33 * time.Millisecond

type spark struct {
	x, y, vx, vy, size float32
	col                color.NRGBA
}

type burst struct {
	at     time.Time
	sparks []spark
}

type whimsy struct {
	still   bool // the player asked their system for less motion
	focused bool // the drifting embers rest while another window is in use

	splash  widget.Clickable
	n       int
	clicked bool

	clock  time.Duration // runs only while the embers move
	last   time.Time
	pic    gesture.Click
	bursts []burst
	phase  phase
}

func newWhimsy(still bool) *whimsy {
	return &whimsy{still: still, focused: true, n: rand.IntN(len(splashes))}
}

func (w *whimsy) moving() bool { return w.focused && !w.still }

// title is the name with a tilted splash after it. Click it for another.
func (u *ui) title(gtx layout.Context) layout.Dimensions {
	w := u.whimsy
	gtx.Constraints.Min = image.Point{}
	if w.splash.Clicked(gtx) {
		w.n, w.clicked = w.n+1, true
	}
	d := u.text(38, font.Bold, ink, "Neoplex")(gtx)
	room := gtx.Constraints.Max.X - d.Size.X - gtx.Dp(10)
	if room < gtx.Dp(90) {
		return d
	}
	m := op.Record(gtx.Ops)
	sgtx := gtx
	sgtx.Constraints = layout.Constraints{Max: image.Pt(gtx.Dp(400), gtx.Dp(40))}
	s := w.splash.Layout(sgtx, func(gtx layout.Context) layout.Dimensions {
		semantic.Button.Add(gtx.Ops)
		l := material.Label(u.th, 16, splashFor(gtx.Now, w.n, w.clicked))
		l.Color, l.Font.Weight, l.MaxLines = orangeText, font.Bold, 1
		d := l.Layout(gtx)
		defer clip.Rect{Max: d.Size}.Push(gtx.Ops).Pop()
		pointer.CursorPointer.Add(gtx.Ops)
		return d
	})
	call := m.Stop()

	scale := min(1, float32(room)*.96/float32(s.Size.X))
	if w.moving() {
		scale *= 1 - .035*float32(1+math.Sin(w.clock.Seconds()*4))/2
	}
	half := layout.FPt(s.Size).Mul(.5)
	at := f32.Pt(float32(d.Size.X+gtx.Dp(10))+float32(room)/2, float32(d.Size.Y)*.5)
	t := f32.AffineId().Offset(half.Mul(-1)).Scale(f32.Point{}, f32.Pt(scale, scale)).Rotate(f32.Point{}, -.12).Offset(at)
	defer op.Affine(t).Push(gtx.Ops).Pop()
	call.Add(gtx.Ops)
	return d
}

func (w *whimsy) errand(now time.Time) string {
	return errands[(int(now.Unix()/4)+w.n)%len(errands)] + "…"
}

// tick moves the clock and starts the fireworks when an install finishes.
func (w *whimsy) tick(gtx layout.Context, p phase) {
	if w.moving() {
		w.clock += min(gtx.Now.Sub(w.last), 100*time.Millisecond)
		gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(frame)})
	}
	w.last = gtx.Now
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
	cols := []color.NRGBA{orange, rgb(0xFFB27A), rgb(0xFFF3EA), rgb(0xFFD25E)}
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

// overlay draws drifting embers and fireworks on the picture. Clicking the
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
	for i := range 26 {
		// Fixed but scattered numbers for each ember.
		f := func(k float64) float64 { _, r := math.Modf(math.Sin(float64(i+1)*k) * 43758.5453); return math.Abs(r) }
		life := 9 + 8*f(12.9)
		_, t := math.Modf(w.clock.Seconds()/life + f(78.2))
		x := float32(f(37.7))*W + float32(math.Sin(t*7+f(5.1)*6))*14*dp
		y := H * float32(1.02-t*(.45+.4*f(9.3)))
		c := rgb(0xFFC98A)
		c.A = uint8(210 * math.Sin(t*math.Pi))
		square(gtx, x, y, float32(2.5+2.5*f(3.3))*dp, c)
	}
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
