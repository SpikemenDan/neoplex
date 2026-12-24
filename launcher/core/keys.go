package core

import (
	"os"
	"path/filepath"
	"slices"
	"strings"
)

// The quest book's editor has shortcuts that also count during play: Ctrl+A
// and Ctrl+D. With Ctrl held to sprint, A and D then don't move the player.
// The pack turns them off for new installs only, because options.txt belongs
// to the player, so older installs get it from here.
const noKey = "key.keyboard.unknown"

var editorKeys = []struct{ name, key string }{
	{"key_key.ftbquests.gui_editor.select_all", "key.keyboard.a"},
	{"key_key.ftbquests.gui_editor.select_none", "key.keyboard.d"},
}

// freeEditorKeys returns options.txt with those shortcuts off, unless the
// player picked other keys for them, and whether that changed anything.
func freeEditorKeys(options string) (string, bool) {
	nl := "\n"
	if strings.Contains(options, "\r\n") {
		nl = "\r\n"
	}
	lines, changed := strings.Split(options, nl), false
	for _, k := range editorKeys {
		i := slices.IndexFunc(lines, func(l string) bool { return strings.HasPrefix(l, k.name+":") })
		if i < 0 {
			at := len(lines)
			if lines[at-1] == "" { // stay above the end of the last line
				at--
			}
			lines, changed = slices.Insert(lines, at, k.name+":"+noKey), true
			continue
		}
		if v := lines[i][len(k.name)+1:]; v == k.key || v == k.key+":CONTROL" || v == k.key+":NONE" {
			lines[i], changed = k.name+":"+noKey, true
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
	text, changed := freeEditorKeys(string(old))
	if changed {
		if err := writeFileAtomic(p, []byte(text)); err != nil {
			a.Log("keys: %v", err)
			return
		}
		a.Log("keys: turned off the quest editor's Ctrl+A and Ctrl+D")
		return
	}
	a.Settings.KeysFixed = true
	if err := a.SaveSettings(); err != nil {
		a.Log("keys: %v", err)
	}
}
