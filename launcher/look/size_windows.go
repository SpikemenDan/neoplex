package look

import (
	"syscall"
	"unsafe"

	"gioui.org/app"
	"gioui.org/io/event"
)

const smallest = 1

// room is 1 because the screen is only known once the window is open.
func room() float32 { return 1 }

var (
	user32            = syscall.NewLazyDLL("user32.dll")
	monitorFromWindow = user32.NewProc("MonitorFromWindow")
	getMonitorInfo    = user32.NewProc("GetMonitorInfoW")
	getWindowRect     = user32.NewProc("GetWindowRect")
	getClientRect     = user32.NewProc("GetClientRect")
	setWindowPos      = user32.NewProc("SetWindowPos")
)

type rect struct{ left, top, right, bottom int32 }

// screen is the one that the window is on.
type screen struct{ hwnd uintptr }

func (s *screen) watch(e event.Event) {
	if v, ok := e.(app.Win32ViewEvent); ok {
		s.hwnd = v.HWND
	}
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
