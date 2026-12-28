package look

/*
#cgo LDFLAGS: -framework CoreGraphics
#include <CoreGraphics/CoreGraphics.h>

static double screenWidth(void) { return CGDisplayBounds(CGMainDisplayID()).size.width; }
static double screenHeight(void) { return CGDisplayBounds(CGMainDisplayID()).size.height; }
*/
import "C"

import "gioui.org/io/event"

const smallest = 1

// titleHeight is 0 because the Mac draws the title bar.
const titleHeight = 0

// room leaves space for the menu bar, the title bar and the Dock.
func room() float32 {
	return fit(int(C.screenWidth()), int(C.screenHeight())-130, 1)
}

// screen isn't needed: a Mac keeps the size when the window changes screens.
type screen struct{}

func (screen) watch(event.Event)      {}
func (screen) room() (int, int, bool) { return 0, 0, false }
func (screen) bringIn()               {}
func (screen) caption(int, int)       {}
func (screen) mouseAway() bool        { return false }

func trace(string, ...any) {}
