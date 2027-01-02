package core

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"strings"
	"time"
)

// profileKey names a new profile. The Minecraft Launcher may save it under an
// ID of its own, so later runs find it with ownProfiles.
const profileKey = "neoplex"

const profileName = "Neoplex"

// The Microsoft Store edition of the launcher keeps its own profiles file.
var profileFiles = []string{"launcher_profiles.json", "launcher_profiles_microsoft_store.json"}

type profileSpec struct {
	Name, VersionID, GameDir, Icon string
	MemoryMB                       int
}

func existingProfileFiles(mcDir string) []string {
	var out []string
	for _, n := range profileFiles {
		p := filepath.Join(mcDir, n)
		if _, err := os.Stat(p); err == nil {
			out = append(out, p)
		}
	}
	return out
}

var xmx = regexp.MustCompile(`-Xmx\S+`)

// defaultJavaArgs are the Minecraft Launcher's own defaults with more memory.
const defaultJavaArgs = "-Xmx%dM -XX:+UnlockExperimentalVMOptions -XX:+UseG1GC -XX:G1NewSizePercent=20 -XX:G1ReservePercent=20 -XX:MaxGCPauseMillis=50 -XX:G1HeapRegionSize=32M"

// readProfiles returns the whole file and the profiles in it.
func readProfiles(raw []byte) (doc, profiles map[string]json.RawMessage, err error) {
	raw = bytes.TrimPrefix(raw, []byte("\xef\xbb\xbf"))
	if err := json.Unmarshal(raw, &doc); err != nil {
		return nil, nil, err
	}
	if doc == nil {
		return nil, nil, errors.New("empty profiles file")
	}
	if p, ok := doc["profiles"]; ok {
		if err := json.Unmarshal(p, &profiles); err != nil {
			return nil, nil, err
		}
	}
	if profiles == nil {
		profiles = map[string]json.RawMessage{}
	}
	return doc, profiles, nil
}

func writeProfiles(doc, profiles map[string]json.RawMessage) ([]byte, error) {
	b, err := json.Marshal(profiles)
	if err != nil {
		return nil, err
	}
	doc["profiles"] = b
	return json.MarshalIndent(doc, "", "  ")
}

// ownProfiles are the keys of the profiles with our name and our game folder,
// the one used last first. Any other profile is the player's.
func ownProfiles(profiles map[string]json.RawMessage, name, gameDir string) []string {
	type own struct {
		key  string
		used time.Time
	}
	var found []own
	for k, raw := range profiles {
		var p struct{ Name, Type, GameDir, LastUsed string }
		if json.Unmarshal(raw, &p) != nil || p.Name != name || p.Type != "custom" || p.GameDir == "" || !samePath(p.GameDir, gameDir) {
			continue
		}
		used, _ := time.Parse(time.RFC3339, p.LastUsed)
		found = append(found, own{k, used})
	}
	slices.SortFunc(found, func(a, b own) int {
		if c := b.used.Compare(a.used); c != 0 {
			return c
		}
		return strings.Compare(a.key, b.key)
	})
	keys := make([]string, len(found))
	for i, f := range found {
		keys[i] = f.key
	}
	return keys
}

// applyProfile returns the new file content and whether the profile we keep
// changed in anything besides its last-used time.
// Everything else stays as it was.
func applyProfile(raw []byte, s profileSpec, now time.Time) ([]byte, bool, error) {
	doc, profiles, err := readProfiles(raw)
	if err != nil {
		return nil, false, err
	}
	key := ProfileKey()
	if own := ownProfiles(profiles, s.Name, s.GameDir); len(own) > 0 {
		key = own[0]
	}
	prof := map[string]any{}
	if p, ok := profiles[key]; ok {
		if err := json.Unmarshal(p, &prof); err != nil || prof == nil {
			prof = map[string]any{}
		}
	}
	stamp := now.UTC().Format("2006-01-02T15:04:05.000Z")
	changed := false
	set := func(k string, v string) {
		if prof[k] != v {
			prof[k] = v
			changed = true
		}
	}
	set("name", s.Name)
	set("type", "custom")
	set("lastVersionId", s.VersionID)
	set("gameDir", s.GameDir)
	set("icon", s.Icon)
	if _, ok := prof["created"]; !ok {
		set("created", stamp)
	}
	args, _ := prof["javaArgs"].(string)
	mem := fmt.Sprintf("-Xmx%dM", s.MemoryMB)
	switch {
	case strings.TrimSpace(args) == "":
		args = fmt.Sprintf(defaultJavaArgs, s.MemoryMB)
	case xmx.MatchString(args):
		args = xmx.ReplaceAllLiteralString(args, mem)
	default:
		args = mem + " " + args
	}
	set("javaArgs", args)
	prof["lastUsed"] = stamp // the launcher opens on the profile used last

	b, err := json.Marshal(prof)
	if err != nil {
		return nil, false, err
	}
	profiles[key] = b
	out, err := writeProfiles(doc, profiles)
	return out, changed, err
}

// updateProfiles writes the Neoplex profile. The Minecraft Launcher
// overwrites this file while it runs, so a real change needs it closed.
func (a *App) updateProfiles(s profileSpec) error {
	files := existingProfileFiles(a.MinecraftDir)
	if len(files) == 0 {
		return errNoProfiles()
	}
	a.TidyProfiles() // saves a copy before anything is removed
	running := a.launcherRunning()
	for _, p := range files {
		raw, err := os.ReadFile(p)
		if err != nil {
			return err
		}
		out, changed, err := applyProfile(raw, s, time.Now())
		if err != nil {
			return &UserError{Msg: "The Minecraft Launcher's profile list couldn't be read. Open the Minecraft Launcher once, close it, then try again.", Err: err}
		}
		if running {
			if changed {
				return &UserError{Msg: "Close the Minecraft Launcher, then press Play again. The Neoplex profile can only be updated while it's closed."}
			}
			continue
		}
		backup := p + ".before-" + ProfileKey()
		if _, err := os.Stat(backup); os.IsNotExist(err) {
			if err := os.WriteFile(backup, raw, 0o644); err != nil {
				return err
			}
		}
		if err := writeFileAtomic(p, out); err != nil {
			return err
		}
	}
	return nil
}

// TidyProfiles removes extra copies of the Neoplex profile and keeps the one
// used last. It waits for a later run while the Minecraft Launcher is open.
func (a *App) TidyProfiles() {
	for _, p := range existingProfileFiles(a.MinecraftDir) {
		if err := a.tidyProfiles(p); err != nil {
			a.Log("extra profiles in %s: %v", filepath.Base(p), err)
		}
	}
}

func (a *App) tidyProfiles(p string) error {
	raw, err := os.ReadFile(p)
	if err != nil {
		return err
	}
	doc, profiles, err := readProfiles(raw)
	if err != nil {
		return err
	}
	own := ownProfiles(profiles, ProfileName(), a.GameDir())
	if len(own) < 2 || a.launcherRunning() {
		return nil
	}
	for _, k := range own[1:] {
		delete(profiles, k)
	}
	out, err := writeProfiles(doc, profiles)
	if err != nil {
		return err
	}
	if err := os.WriteFile(p+".before-cleanup", raw, 0o644); err != nil {
		return err
	}
	if err := writeFileAtomic(p, out); err != nil {
		return err
	}
	a.Log("removed %d extra Neoplex profiles from %s", len(own)-1, filepath.Base(p))
	return nil
}

func errNoProfiles() error {
	return &UserError{
		Msg:   "Open the Minecraft Launcher once and sign in, then close it and press Play here again.",
		Label: "Open Minecraft Launcher", URL: OpenLauncherAction,
	}
}
