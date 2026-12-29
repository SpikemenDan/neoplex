package core

import (
	"os"
	"path/filepath"
	"slices"
	"strings"
)

// Shortcuts that get in the way of playing. The pack's options.txt has better
// ones, but only new installs get it, because that file belongs to the
// player. Older installs get them from here, each one once, so new ones go at
// the end.
var keyFixes = []keyFix{
	// The quest book's editor also listens during play. With Ctrl held to
	// sprint, A and D then don't move the player.
	{name: "key_key.ftbquests.gui_editor.select_all", from: "key.keyboard.a", to: "key.keyboard.unknown"},
	{name: "key_key.ftbquests.gui_editor.select_none", from: "key.keyboard.d", to: "key.keyboard.unknown"},
	// Voice chat uses V too.
	{name: "key_key.wi_zoom.zoom", from: "key.keyboard.v", to: "key.keyboard.c"},
	// Recruit orders use R too, and this one reloads the shaders.
	{name: "key_iris.keybind.reload", from: "key.keyboard.r", to: "key.keyboard.unknown"},
	// The world map uses M too.
	{name: "key_key.createmarketplace.open_market", from: "key.keyboard.m", to: "key.keyboard.semicolon", mod: "marketplace"},
	// New Visual Keybing uses K too, and this one turns the shaders on and off.
	{name: "key_iris.keybind.toggleShaders", from: "key.keyboard.k", to: "key.keyboard.grave.accent"},
	// Recruits' claim map opens over the world map on M, hiding the land claims.
	{name: "key_key.recruits.map_screen_key", from: "key.keyboard.m", to: "key.keyboard.unknown", mod: "recruits"},
	// Keys that clash with ones players use often, or that do nothing on a
	// survival server. The voice chat menu (V) still has mute, groups and
	// turning voice chat off; Curios has a button in the inventory.
	{name: "key_key.saveToolbarActivator", from: "key.keyboard.c", to: "key.keyboard.unknown"},
	{name: "key_key.loadToolbarActivator", from: "key.keyboard.x", to: "key.keyboard.unknown"},
	{name: "key_key.mute_microphone", from: "key.keyboard.m", to: "key.keyboard.unknown", mod: "voicechat"},
	{name: "key_key.voice_chat_group", from: "key.keyboard.g", to: "key.keyboard.unknown", mod: "voicechat"},
	{name: "key_key.disable_voice_chat", from: "key.keyboard.n", to: "key.keyboard.unknown", mod: "voicechat"},
	{name: "key_key.hide_icons", from: "key.keyboard.h", to: "key.keyboard.unknown", mod: "voicechat"},
	{name: "key_key.curios.open.desc", from: "key.keyboard.g", to: "key.keyboard.unknown", mod: "curios"},
	{name: "key_gui.xaero_new_waypoint", from: "key.keyboard.b", to: "key.keyboard.unknown", mod: "xaerominimap"},
	{name: "key_key.recruits.team_screen_key", from: "key.keyboard.u", to: "key.keyboard.unknown", mod: "recruits"},
	{name: "key_key.oneenoughitem.open_editor", from: "key.keyboard.r", to: "key.keyboard.unknown", mod: "oneenoughitem"},
	{name: "key_placebo.toggleWings", from: "key.keyboard.keypad.8", to: "key.keyboard.unknown", mod: "placebo"},
	{name: "key_placebo.toggleTrails", from: "key.keyboard.keypad.9", to: "key.keyboard.unknown", mod: "placebo"},
	// Voice chat starts in push to talk with no key, so nobody can talk until
	// they set one. X is free once the creative hotbar key is cleared.
	{name: "key_key.push_to_talk", from: "key.keyboard.unknown", to: "key.keyboard.x", mod: "voicechat"},
}

// keyFix changes one shortcut. mod is part of the file name of a mod it has
// to wait for, because the game forgets the keys of mods it doesn't have.
type keyFix struct{ name, from, to, mod string }

// Minecraft 1.21.1 ignores an options.txt that doesn't say which version
// wrote it.
const optionsVersion = "version:3955"

// betterKeys returns options.txt with those shortcuts changed, unless the
// player picked other keys for them, and whether that changed anything.
func betterKeys(options string, fixes []keyFix) (string, bool) {
	nl := "\n"
	if strings.Contains(options, "\r\n") {
		nl = "\r\n"
	}
	lines, changed := strings.Split(options, nl), false
	if !slices.ContainsFunc(lines, func(l string) bool { return strings.HasPrefix(l, "version:") }) {
		lines, changed = slices.Insert(lines, 0, optionsVersion), true
	}
	for _, k := range fixes {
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

// fixKeys does that once for each shortcut. It only counts as done when a later start finds
// nothing to change, because a game that's still open writes its own copy of
// the file when it closes. After that, the player's keys are left alone.
func (a *App) fixKeys() {
	done := a.Settings.KeysDone
	if a.Settings.KeysFixed {
		done = max(done, 3)
	}
	mods, _ := os.ReadDir(filepath.Join(a.GameDir(), "mods"))
	ready := done
	for ready < len(keyFixes) && (keyFixes[ready].mod == "" || slices.ContainsFunc(mods, func(m os.DirEntry) bool {
		return strings.Contains(strings.ToLower(m.Name()), keyFixes[ready].mod)
	})) {
		ready++
	}
	if ready <= done {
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
	text, changed := betterKeys(string(old), keyFixes[done:ready])
	if changed {
		if err := writeFileAtomic(p, []byte(text)); err != nil {
			a.Log("keys: %v", err)
			return
		}
		a.Log("keys: changed the shortcuts that get in the way of playing")
		return
	}
	a.Settings.KeysDone = ready
	if err := a.SaveSettings(); err != nil {
		a.Log("keys: %v", err)
	}
}
