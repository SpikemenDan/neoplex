package core

import (
	"os"
	"path/filepath"
	"slices"
	"strings"
)

// Shortcuts that get in the way of playing. The pack's options.txt has better
// ones, but only new installs get it, because that file belongs to the
// player. Older installs get them from here.
var keyFixes = []struct{ name, from, to string }{
	// The quest book's editor also listens during play. With Ctrl held to
	// sprint, A and D then don't move the player.
	{"key_key.ftbquests.gui_editor.select_all", "key.keyboard.a", "key.keyboard.unknown"},
	{"key_key.ftbquests.gui_editor.select_none", "key.keyboard.d", "key.keyboard.unknown"},
	// Voice chat uses V too.
	{"key_key.wi_zoom.zoom", "key.keyboard.v", "key.keyboard.c"},
}

// Minecraft 1.21.1 ignores an options.txt that doesn't say which version
// wrote it.
const optionsVersion = "version:3955"

// betterKeys returns options.txt with those shortcuts changed, unless the
// player picked other keys for them, and whether that changed anything.
func betterKeys(options string) (string, bool) {
	nl := "\n"
	if strings.Contains(options, "\r\n") {
		nl = "\r\n"
	}
	lines, changed := strings.Split(options, nl), false
	if !slices.ContainsFunc(lines, func(l string) bool { return strings.HasPrefix(l, "version:") }) {
		lines, changed = slices.Insert(lines, 0, optionsVersion), true
	}
	for _, k := range keyFixes {
		i := slices.IndexFunc(lines, func(l string) bool { return strings.HasPrefix(l, k.name+":") })
		if i < 0 {
			at := len(lines)
			if lines[at-1] == "" { // stay above the end of the last line
				at--
			}
			lines, changed = slices.Insert(lines, at, k.name+":"+k.to), true
			continue
		}
		if v := lines[i][len(k.name)+1:]; v == k.from || v == k.from+":CONTROL" || v == k.from+":NONE" {
			lines[i], changed = k.name+":"+k.to, true
		}
	}
	return strings.Join(lines, nl), changed
}

// fixKeys does that once. It only counts as done when a later start finds
// nothing to change, because a game that's still open writes its own copy of
// the file when it closes. After that, the player's keys are left alone.
func (a *App) fixKeys() {
	if a.Settings.KeysFixed {
		return
	}
	p := filepath.Join(a.GameDir(), "options.txt")
	old, err := os.ReadFile(p)
	if err != nil {
		if !os.IsNotExist(err) {
			a.Log("keys: %v", err)
		}
		return
	}
	text, changed := betterKeys(string(old))
	if changed {
		if err := writeFileAtomic(p, []byte(text)); err != nil {
			a.Log("keys: %v", err)
			return
		}
		a.Log("keys: changed the shortcuts that get in the way of playing")
		return
	}
	a.Settings.KeysFixed = true
	if err := a.SaveSettings(); err != nil {
		a.Log("keys: %v", err)
	}
}
