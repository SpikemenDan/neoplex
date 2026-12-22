package core

import (
	"context"
	"os"
	"path/filepath"
	"testing"
)

// TestLive installs the published pack for real into temporary folders: Java,
// NeoForge, every mod and the profile. It downloads about 500 MB, so it only
// runs with NEOPLEX_LIVE=1.
func TestLive(t *testing.T) {
	if os.Getenv("NEOPLEX_LIVE") == "" {
		t.Skip("set NEOPLEX_LIVE=1 to run")
	}
	dir := os.Getenv("NEOPLEX_LIVE_DIR") // keeps the install, to start the game from it
	if dir == "" {
		dir = t.TempDir()
	}
	a := &App{DataDir: filepath.Join(dir, "data"), MinecraftDir: filepath.Join(dir, "mc"), PackURL: packURL(),
		Icon: "Grass", Settings: Settings{MemoryMB: 4096}, launcherRunning: func() bool { return false }}
	if err := os.MkdirAll(a.MinecraftDir, 0o755); err != nil {
		t.Fatal(err)
	}
	profiles := filepath.Join(a.MinecraftDir, "launcher_profiles_microsoft_store.json")
	if err := os.WriteFile(profiles, []byte(`{"profiles":{},"version":3}`), 0o644); err != nil {
		t.Fatal(err)
	}
	last := ""
	report := func(p Progress) {
		if p.Total == 0 && p.Step != last {
			last = p.Step
			t.Log(p.Step)
		}
	}
	if note, err := a.Prepare(context.Background(), false, report); err != nil || note != "" {
		t.Fatalf("install: %q %v", note, err)
	}
	neo := a.installedNeoForge()
	if neo == "" || a.InstalledVersion() == "" {
		t.Fatal("the install isn't complete")
	}
	if _, err := os.Stat(filepath.Join(a.MinecraftDir, "versions", "neoforge-"+neo, "neoforge-"+neo+".json")); err != nil {
		t.Fatal(err)
	}
	mods, _ := filepath.Glob(filepath.Join(a.GameDir(), "mods", "*.jar"))
	t.Logf("pack %s, NeoForge %s, %d mods", a.InstalledVersion(), neo, len(mods))

	// Break one mod, then Repair.
	if err := os.WriteFile(mods[0], []byte("broken"), 0o644); err != nil {
		t.Fatal(err)
	}
	if _, err := a.Prepare(context.Background(), true, report); err != nil {
		t.Fatalf("repair: %v", err)
	}
	if info, err := os.Stat(mods[0]); err != nil || info.Size() < 100 {
		t.Fatal("repair didn't fix the broken mod")
	}

	// Without internet the installed pack still plays.
	a.PackURL = "https://127.0.0.1:1/pack.toml"
	if note, err := a.Prepare(context.Background(), false, report); err != nil || note == "" {
		t.Fatalf("offline: %q %v", note, err)
	}
}
