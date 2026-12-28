package look

import (
	"fmt"
	"os"
	"sync/atomic"
	"syscall"
	"time"
	"unsafe"

	"gioui.org/app"
	"gioui.org/io/event"
)

const smallest = 1

// titleHeight is that of a normal title bar.
const titleHeight = 32

// room is 1 because the screen is only known once the window is open.
func room() float32 { return 1 }

var (
	user32            = syscall.NewLazyDLL("user32.dll")
	monitorFromWindow = user32.NewProc("MonitorFromWindow")
	getMonitorInfo    = user32.NewProc("GetMonitorInfoW")
	getWindowRect     = user32.NewProc("GetWindowRect")
	getClientRect     = user32.NewProc("GetClientRect")
	setWindowPos      = user32.NewProc("SetWindowPos")
	getCursorPos      = user32.NewProc("GetCursorPos")
	screenToClient    = user32.NewProc("ScreenToClient")
	setWindowLongPtr  = user32.NewProc("SetWindowLongPtrW")
	callWindowProc    = user32.NewProc("CallWindowProcW")
)

type rect struct{ left, top, right, bottom int32 }

// screen is the one that the window is on.
type screen struct {
	hwnd uintptr
	next uintptr // the window's own message handler
	// In pixels: the height of the title bar, and the width of its buttons.
	// Windows asks for them on its own thread.
	height, buttons atomic.Int32
	hovering        bool // the mouse is over something that we draw
}

func (s *screen) watch(e event.Event) {
	v, ok := e.(app.Win32ViewEvent)
	if !ok || v.HWND == s.hwnd {
		return
	}
	if s.hwnd = v.HWND; s.hwnd != 0 {
		const handler = ^uintptr(3) // GWLP_WNDPROC, -4
		callback := syscall.NewCallback(s.message)
		s.next, _, _ = setWindowLongPtr.Call(s.hwnd, handler, callback)
	}
}

// caption sets where the window can be dragged: a strip of this height, up to
// the buttons on its right.
func (s *screen) caption(height, buttons int) {
	s.height.Store(int32(height))
	s.buttons.Store(int32(buttons))
}

// mouseAway is whether the mouse is outside the window. Windows doesn't always
// say so when it leaves.
func (s *screen) mouseAway() bool {
	var p struct{ x, y int32 }
	var w rect
	a, _, _ := getCursorPos.Call(uintptr(unsafe.Pointer(&p)))
	b, _, _ := getWindowRect.Call(s.hwnd, uintptr(unsafe.Pointer(&w)))
	return a != 0 && b != 0 && (p.x < w.left || p.x >= w.right || p.y < w.top || p.y >= w.bottom)
}

// message sees the window's messages before Gio does. Gio would show resize
// arrows along the edges, and keep buttons lit when the mouse has left.
func (s *screen) message(hwnd, msg, wParam, lParam uintptr) uintptr {
	const (
		ncHitTest, ncMouseMove, cancelMode           = 0x84, 0xA0, 0x1F
		ncPointerUpdate, pointerUpdate, pointerLeave = 0x241, 0x245, 0x24A
		client, caption                              = 1, 2
	)
	if msg != ncHitTest {
		trace("msg %#x w=%#x", msg, wParam)
	}
	switch msg {
	case ncHitTest:
		p := struct{ x, y int32 }{int32(int16(lParam)), int32(int16(lParam >> 16))}
		var in rect
		a, _, _ := screenToClient.Call(hwnd, uintptr(unsafe.Pointer(&p)))
		b, _, _ := getClientRect.Call(hwnd, uintptr(unsafe.Pointer(&in)))
		if a != 0 && b != 0 && p.y < s.height.Load() && p.x < in.right-s.buttons.Load() {
			return caption
		}
		return client
	case pointerUpdate:
		s.hovering = true
	case ncMouseMove, ncPointerUpdate, pointerLeave:
		if s.hovering {
			s.hovering = false
			callWindowProc.Call(s.next, hwnd, cancelMode, 0, 0)
		}
	}
	r, _, _ := callWindowProc.Call(s.next, hwnd, msg, wParam, lParam)
	return r
}

// work is the screen without the taskbar, and the window with its frame.
func (s *screen) work() (work, window rect, ok bool) {
	const nearest = 2
	info := struct {
		size          uint32
		monitor, work rect
		flags         uint32
	}{}
	info.size = uint32(unsafe.Sizeof(info))
	if s.hwnd == 0 {
		return
	}
	m, _, _ := monitorFromWindow.Call(s.hwnd, nearest)
	a, _, _ := getMonitorInfo.Call(m, uintptr(unsafe.Pointer(&info)))
	b, _, _ := getWindowRect.Call(s.hwnd, uintptr(unsafe.Pointer(&window)))
	return info.work, window, a != 0 && b != 0
}

// room is how many pixels there are for what's inside the window.
func (s *screen) room() (w, h int, ok bool) {
	work, window, ok := s.work()
	var in rect
	if r, _, _ := getClientRect.Call(s.hwnd, uintptr(unsafe.Pointer(&in))); !ok || r == 0 {
		return 0, 0, false
	}
	frameW, frameH := window.right-window.left-in.right, window.bottom-window.top-in.bottom
	return int(work.right - work.left - frameW), int(work.bottom - work.top - frameH), true
}

// bringIn moves the window if part of it is off the screen.
func (s *screen) bringIn() {
	const noSize, noZOrder, noActivate = 0x1, 0x4, 0x10
	work, window, ok := s.work()
	x := max(work.left, min(window.left, work.right-(window.right-window.left)))
	y := max(work.top, min(window.top, work.bottom-(window.bottom-window.top)))
	if ok && (x != window.left || y != window.top) {
		setWindowPos.Call(s.hwnd, 0, uintptr(x), uintptr(y), 0, 0, noSize|noZOrder|noActivate)
	}
}

var traceFile, _ = os.OpenFile(os.Getenv("NEOPLEX_TRACE"), os.O_CREATE|os.O_APPEND|os.O_WRONLY, 0o644)

func trace(f string, a ...any) {
	if traceFile != nil {
		fmt.Fprintf(traceFile, time.Now().Format("05.000 ")+f+"\n", a...)
	}
}
