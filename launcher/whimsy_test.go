package main

import (
	"testing"
	"time"
)

func TestSplashFor(t *testing.T) {
	day := func(m time.Month, d int) time.Time { return time.Date(2026, m, d, 12, 0, 0, 0, time.Local) }
	if got := splashFor(day(12, 25), 0, false); got != "Happy holidays!" {
		t.Errorf("Christmas: %q", got)
	}
	if got := splashFor(day(12, 25), 0, true); got != splashes[0] {
		t.Errorf("clicked on Christmas: %q", got)
	}
	if got := splashFor(day(6, 5), len(splashes)+1, false); got != splashes[1] {
		t.Errorf("wraps around: %q", got)
	}
}
