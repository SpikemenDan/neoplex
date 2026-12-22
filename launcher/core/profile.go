package core

import (
	"bytes"
	"encoding/json"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"time"
)

// profileKey is fixed so that every run updates the same profile.
const profileKey = "neoplex"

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

// applyProfile returns the new file content and whether anything besides the
// last-used time changed. Everything it doesn't know stays as it was.
func applyProfile(raw []byte, s profileSpec, now time.Time) ([]byte, bool, error) {
	var doc map[string]json.RawMessage
	raw = bytes.TrimPrefix(raw, []byte("\xef\xbb\xbf"))
	if err := json.Unmarshal(raw, &doc); err != nil {
		return nil, false, err
	}
	if doc == nil {
		return nil, false, errors.New("empty profiles file")
	}
	profiles := map[string]json.RawMessage{}
	if p, ok := doc["profiles"]; ok {
		if err := json.Unmarshal(p, &profiles); err != nil {
			return nil, false, err
		}
		if profiles == nil {
			profiles = map[string]json.RawMessage{}
		}
	}
	prof := map[string]any{}
	if p, ok := profiles[profileKey]; ok {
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
	profiles[profileKey] = b
	if b, err = json.Marshal(profiles); err != nil {
		return nil, false, err
	}
	doc["profiles"] = b
	out, err := json.MarshalIndent(doc, "", "  ")
	return out, changed, err
}

// updateProfiles writes the Neoplex profile. The Minecraft Launcher
// overwrites this file while it runs, so a real change needs it closed.
func (a *App) updateProfiles(s profileSpec) error {
	files := existingProfileFiles(a.MinecraftDir)
	if len(files) == 0 {
		return errNoProfiles()
	}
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
		backup := p + ".before-neoplex"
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

func errNoProfiles() error {
	return &UserError{
		Msg:   "Open the Minecraft Launcher once and sign in, then close it and press Play here again.",
		Label: "Open Minecraft Launcher", URL: OpenLauncherAction,
	}
}
