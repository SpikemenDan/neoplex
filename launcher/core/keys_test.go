package core

import (
	"os"
	"path/filepath"
	"testing"
)

func TestFreeEditorKeys(t *testing.T) {
	const all, none = "key_key.ftbquests.gui_editor.select_all:", "key_key.ftbquests.gui_editor.select_none:"
	off := all + noKey + "\n" + none + noKey + "\n"
	for _, c := range []struct{ name, in, want string }{
		{"defaults", "fov:0.5\n" + all + "key.keyboard.a:CONTROL\n" + none + "key.keyboard.d:CONTROL\nkey_key.left:key.keyboard.a\n",
			"fov:0.5\n" + off + "key_key.left:key.keyboard.a\n"},
		{"without the modifier", all + "key.keyboard.a\n" + none + "key.keyboard.d\n", off},
		{"missing", "fov:0.5\n", "fov:0.5\n" + off},
		{"missing, no last line end", "fov:0.5", "fov:0.5\n" + all + noKey + "\n" + none + noKey},
		{"windows", "fov:0.5\r\n" + all + "key.keyboard.a:CONTROL\r\n" + none + noKey + "\r\n",
			"fov:0.5\r\n" + all + noKey + "\r\n" + none + noKey + "\r\n"},
		{"already off", off, off},
		{"the player's own", all + "key.keyboard.apostrophe\n" + none + "key.keyboard.d:ALT\n", all + "key.keyboard.apostrophe\n" + none + "key.keyboard.d:ALT\n"},
		{"empty", "", off},
	} {
		got, changed := freeEditorKeys(c.in)
		if got != c.want {
			t.Errorf("%s:\n%q\nwant\n%q", c.name, got, c.want)
		}
		if changed != (c.in != c.want) {
			t.Errorf("%s: changed = %v", c.name, changed)
		}
	}
}

func TestFixKeysOnce(t *testing.T) {
	a := &App{DataDir: t.TempDir()}
	a.Settings.GameDir = t.TempDir()
	p := filepath.Join(a.GameDir(), "options.txt")
	write := func(s string) { os.WriteFile(p, []byte(s), 0o644) }
	read := func() string { b, _ := os.ReadFile(p); return string(b) }

	a.fixKeys()
	if _, err := os.Stat(p); err == nil || a.Settings.KeysFixed {
		t.Fatal("no options.txt yet, so there's nothing to do")
	}
	const defaults = "key_key.ftbquests.gui_editor.select_all:key.keyboard.a:CONTROL\nkey_key.ftbquests.gui_editor.select_none:key.keyboard.d:CONTROL\n"
	write(defaults)
	a.fixKeys()
	fixed := read()
	if fixed == defaults {
		t.Fatal("not fixed")
	}
	write(defaults) // a game that was still open closes
	a.fixKeys()
	if read() != fixed || a.Settings.KeysFixed {
		t.Fatal("not fixed again")
	}
	a.fixKeys()
	if !a.Settings.KeysFixed {
		t.Fatal("never done")
	}
	write(defaults) // now it's the player's choice
	a.fixKeys()
	if read() != defaults {
		t.Error("changed the player's keys")
	}
}
