package look

import (
	"math"

	"gioui.org/app"
	"gioui.org/io/event"
	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/unit"
)

// The window's size. It can't be changed, because everything is placed for it.
const width, height = 900, 580

// Fixed keeps a window at that size, or smaller with everything in it smaller
// too if the screen has no room for it.
type Fixed struct {
	win    *app.Window
	screen screen
	perDp  float32 // of the last frame
	sized  float32 // perDp when the size was last set
}

// NewFixed sets up a window that hasn't opened yet.
func NewFixed(win *app.Window, title string) *Fixed {
	win.Option(app.Title(title))
	win.Option(sized(room())...)
	return &Fixed{win: win}
}

// sized makes the window k times its normal size.
func sized(k float32) []app.Option {
	w, h := unit.Dp(width*k), unit.Dp(height*k)
	return []app.Option{app.Size(w, h), app.MaxSize(w, h), app.MinSize(w*smallest, h*smallest)}
}

// Watch has to see every event of the window.
func (f *Fixed) Watch(e event.Event) {
	f.screen.watch(e)
	f.settle()
}

// Context is for drawing a frame in, at the scale that makes everything fit.
func (f *Fixed) Context(ops *op.Ops, e app.FrameEvent) layout.Context {
	gtx := app.NewContext(ops, e)
	k := fit(e.Size.X, e.Size.Y, e.Metric.PxPerDp)
	gtx.Metric.PxPerDp *= k
	gtx.Metric.PxPerSp *= k
	return gtx
}

// Drawn has to follow every frame.
func (f *Fixed) Drawn(e app.FrameEvent) {
	f.perDp = e.Metric.PxPerDp
	f.settle()
}

// settle sets the size again when the window has opened, or moved to a screen
// with another display size.
func (f *Fixed) settle() {
	if f.perDp == f.sized {
		return
	}
	if w, h, ok := f.screen.room(); ok {
		f.sized = f.perDp
		f.win.Option(sized(fit(w, h, f.perDp))...)
		f.win.Run(f.screen.bringIn) // only the window's own thread can move it without waiting for us
	}
}

// fit is how much smaller everything has to be for this many pixels.
func fit(w, h int, perDp float32) float32 {
	k := min(float32(w)/(width*perDp), float32(h)/(height*perDp))
	if k > 0.995 || k <= 0 || math.IsNaN(float64(k)) { // rounding isn't worth blurry text
		return 1
	}
	return k
}
