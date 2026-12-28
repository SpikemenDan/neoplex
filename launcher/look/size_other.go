//go:build !windows && !darwin

package look

import "gioui.org/io/event"

// smallest lets the desktop make the window smaller on a small screen, since
// there's no common way to ask how much room there is.
const smallest = 0.5

// titleHeight is 0 because the desktop draws the title bar.
const titleHeight = 0

func room() float32 { return 1 }

type screen struct{}

func (screen) watch(event.Event)      {}
func (screen) room() (int, int, bool) { return 0, 0, false }
func (screen) bringIn()               {}
func (screen) caption(int, int)       {}
func (screen) mouseAway() bool        { return false }

func trace(string, ...any) {}
