package look

import (
	"image"
	"math"
	"time"

	"gioui.org/app"
	"gioui.org/io/event"
	"gioui.org/layout"
	"gioui.org/op"
	"gioui.org/op/clip"
	"gioui.org/unit"
)

// The window's size. It can't be changed, because everything is placed for it.
const width, height = 900, 580 + titleHeight

// Fixed keeps a window at that size, or smaller with everything in it smaller
// too if the screen has no room for it.
type Fixed struct {
	win    *app.Window
	bar    titleBar
	screen screen
	perDp  float32 // of the last frame
	sized  float32 // perDp when the size was last set
}

// NewFixed sets up a window that hasn't opened yet.
func NewFixed(win *app.Window, title string, icon []byte) *Fixed {
	win.Option(app.Title(title), app.Decorated(titleHeight == 0))
	win.Option(sized(room())...)
	return &Fixed{win: win, bar: newTitleBar(title, icon)}
}

// sized makes the window k times its normal size.
func sized(k float32) []app.Option {
	w, h := unit.Dp(width*k), unit.Dp(height*k)
	return []app.Option{app.Size(w, h), app.MaxSize(w, h), app.MinSize(w*smallest, h*smallest)}
}

// Watch has to see every event of the window.
func (f *Fixed) Watch(e event.Event) {
	f.screen.watch(e)
	if c, ok := e.(app.ConfigEvent); ok {
		f.bar.away = !c.Config.Focused
	}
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

// Layout draws content, below the title bar if the app draws that too.
func (f *Fixed) Layout(gtx layout.Context, l *Look, content func(layout.Context) layout.Dimensions) {
	h := gtx.Dp(titleHeight)
	if h > 0 {
		f.screen.caption(h, 2*gtx.Dp(titleButton))
		top := gtx
		top.Constraints = layout.Exact(image.Pt(gtx.Constraints.Max.X, h))
		lit := f.bar.small.Hovered() || f.bar.shut.Hovered()
		f.bar.out = lit && f.screen.mouseAway()
		f.bar.layout(top, l)
		trace("frame lit=%v out=%v away=%v do=%v", lit, f.bar.out, f.bar.away, f.bar.do)
		if lit && !f.bar.out { // look again soon
			gtx.Execute(op.InvalidateCmd{At: gtx.Now.Add(200 * time.Millisecond)})
		}
	}
	defer op.Offset(image.Pt(0, h)).Push(gtx.Ops).Pop()
	gtx.Constraints = layout.Exact(gtx.Constraints.Max.Sub(image.Pt(0, h)))
	defer clip.Rect{Max: gtx.Constraints.Max}.Push(gtx.Ops).Pop() // its background fills all it can
	content(gtx)
}

// Drawn has to follow every frame.
func (f *Fixed) Drawn(e app.FrameEvent) {
	if do := f.bar.do; do != 0 {
		f.bar.do = 0
		f.win.Perform(do)
	}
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
