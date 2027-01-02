package look

import (
	"gioui.org/layout"
)

// Version is the pack version in the bottom right corner. While an update is
// waiting it reads "Version 0.1.28 > 0.1.40" (or "Version 0.1.59 > Update"
// when the pack files changed under the same version), with the new one in coral.
func (l *Look) Version(gtx layout.Context, installed, latest string, hasUpdate bool) layout.Dimensions {
	gtx.Constraints.Min.X = gtx.Constraints.Max.X
	show, next := installed, ""
	switch {
	case show == "":
		show = latest
	case latest != "" && latest != installed:
		next = latest
	case hasUpdate:
		next = "Update"
	}
	if show == "" {
		return layout.Dimensions{Size: gtx.Constraints.Min}
	}
	return layout.E.Layout(gtx, func(gtx layout.Context) layout.Dimensions {
		if next == "" {
			return l.Text(10, Muted, "Version "+show)(gtx)
		}
		return layout.Flex{Alignment: layout.Baseline}.Layout(gtx,
			layout.Rigid(l.Text(10, Muted, "Version "+show+"  >  ")),
			layout.Rigid(l.Text(10, CoralText, next)),
		)
	})
}
