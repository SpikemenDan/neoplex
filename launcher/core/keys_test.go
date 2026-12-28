package core

import (
	"os"
	"path/filepath"
	"testing"
)

func TestBetterKeys(t *testing.T) {
	const (
		all, none, zoom = "key_key.ftbquests.gui_editor.select_all:", "key_key.ftbquests.gui_editor.select_none:", "key_key.wi_zoom.zoom:"
		head            = "version:3955\n"
		off             = all + "key.keyboard.unknown\n" + none + "key.keyboard.unknown\n"
		good            = off + zoom + "key.keyboard.c\n"
		own             = head + all + "key.keyboard.apostrophe\n" + none + "key.keyboard.d:ALT\n" + zoom + "key.keyboard.z\n"
	)
	for _, c := range []struct{ name, in, want string }{
		{"defaults", head + "fov:0.5\n" + all + "key.keyboard.a:CONTROL\n" + none + "key.keyboard.d:CONTROL\n" + zoom + "key.keyboard.v\nkey_key.left:key.keyboard.a\nkey_key.push_to_talk:key.keyboard.v\n",
			head + "fov:0.5\n" + good + "key_key.left:key.keyboard.a\nkey_key.push_to_talk:key.keyboard.v\n"},
		{"without the modifier", head + all + "key.keyboard.a\n" + none + "key.keyboard.d\n" + zoom + "key.keyboard.c\n", head + good},
		{"missing", head + "fov:0.5\n", head + "fov:0.5\n" + good},
		{"missing, no last line end", head + "fov:0.5", head + "fov:0.5\n" + off + zoom + "key.keyboard.c"},
		{"windows", "version:3955\r\n" + all + "key.keyboard.a:CONTROL\r\n" + none + "key.keyboard.unknown\r\n" + zoom + "key.keyboard.v\r\n",
			"version:3955\r\n" + all + "key.keyboard.unknown\r\n" + none + "key.keyboard.unknown\r\n" + zoom + "key.keyboard.c\r\n"},
		{"never started: the pack's old file", zoom + "key.keyboard.c\n", head + zoom + "key.keyboard.c\n" + off},
		{"another version", "version:4000\n" + good, "version:4000\n" + good},
		{"nothing to do", head + good, head + good},
		{"the player's own", own, own},
		{"empty", "", head + good},
	} {
		got, changed := betterKeys(c.in, keyFixes[:3])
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
	if _, err := os.Stat(p); err == nil || a.Settings.KeysDone != 0 {
		t.Fatal("no options.txt yet, so there's nothing to do")
	}
	const defaults = "version:3955\nkey_key.ftbquests.gui_editor.select_all:key.keyboard.a:CONTROL\nkey_key.ftbquests.gui_editor.select_none:key.keyboard.d:CONTROL\nkey_key.wi_zoom.zoom:key.keyboard.v\n"
	write(defaults)
	a.fixKeys()
	fixed := read()
	if fixed == defaults {
		t.Fatal("not fixed")
	}
	write(defaults) // a game that was still open closes
	a.fixKeys()
	if read() != fixed || a.Settings.KeysDone != 0 {
		t.Fatal("not fixed again")
	}
	a.fixKeys()
	if a.Settings.KeysDone != 4 {
		t.Fatal("never done")
	}
	write(defaults) // now it's the player's choice
	a.fixKeys()
	if read() != defaults {
		t.Error("changed the player's keys")
	}
}

// A player who has the first fixes gets only the later ones, and one for a mod
// that isn't there yet waits for it.
func TestLaterKeyFixes(t *testing.T) {
	a := &App{DataDir: t.TempDir()}
	a.Settings.GameDir, a.Settings.KeysFixed = t.TempDir(), true
	p := filepath.Join(a.GameDir(), "options.txt")
	const zoom, iris, market = "version:3955\nkey_key.wi_zoom.zoom:key.keyboard.v\n", "key_iris.keybind.reload:key.keyboard.", "key_key.createmarketplace.open_market:key.keyboard."
	const shaders, moved = "key_iris.keybind.toggleShaders:key.keyboard.k\n", "key_iris.keybind.toggleShaders:key.keyboard.grave.accent\n"
	try := func(in, want string, done int) {
		t.Helper()
		os.WriteFile(p, []byte(in), 0o644)
		a.fixKeys()
		if b, _ := os.ReadFile(p); string(b) != want || a.Settings.KeysDone != done {
			t.Errorf("%q\nbecame %q, %d done\nwant   %q, %d done", in, b, a.Settings.KeysDone, want, done)
		}
	}
	try(zoom+iris+"r\n", zoom+iris+"unknown\n", 0)
	try(zoom+iris+"p\n", zoom+iris+"p\n", 4)
	try(zoom+iris+"r\n", zoom+iris+"r\n", 4) // done, so it's the player's

	os.MkdirAll(filepath.Join(a.GameDir(), "mods"), 0o755)
	os.WriteFile(filepath.Join(a.GameDir(), "mods", "create_marketplace-0.5.2.jar"), nil, 0o644)
	try(zoom+iris+"r\n"+shaders, zoom+iris+"r\n"+moved+market+"semicolon\n", 4)
	try(zoom+market+"m\n"+shaders, zoom+market+"semicolon\n"+moved, 4)
	try(zoom+market+"p\n"+moved, zoom+market+"p\n"+moved, 6)
	try(zoom+market+"m\n"+shaders, zoom+market+"m\n"+shaders, 6)

	a.Settings.KeysDone = 5 // everyone who had launcher 1.3.4 or 1.3.5
	try(zoom+market+"m\n"+shaders, zoom+market+"m\n"+moved, 5)
	try(zoom+market+"m\nkey_iris.keybind.toggleShaders:key.keyboard.o\n", zoom+market+"m\nkey_iris.keybind.toggleShaders:key.keyboard.o\n", 6)
}
