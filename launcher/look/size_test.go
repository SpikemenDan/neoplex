package look

import "testing"

func TestFit(t *testing.T) {
	for _, c := range []struct {
		w, h  int
		perDp float32
		want  float32
	}{
		{1920, 1000, 1, 1},            // a normal screen
		{900, 580, 1, 1},              // just enough
		{1124, 725, 1.25, 1},          // a pixel lost to rounding
		{1366, 670, 1.25, 670. / 725}, // a small laptop at 125%
		{1920, 960, 2, 960. / 1160},   // full HD at 200%
		{800, 2000, 1, 800. / 900},    // narrow
		{0, 0, 1, 1},
	} {
		if got := fit(c.w, c.h, c.perDp); got < c.want-0.0001 || got > c.want+0.0001 {
			t.Errorf("fit(%d, %d, %v) = %v, want %v", c.w, c.h, c.perDp, got, c.want)
		}
	}
}
