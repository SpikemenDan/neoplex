package core

import (
	"os"
	"path/filepath"
	"strings"
	"testing"
)

func TestSumOf(t *testing.T) {
	a, b := strings.Repeat("a", 64), strings.Repeat("b", 64)
	sums := a + "  Neoplex-Launcher.exe\n" + b + " *Neoplex-Launcher-Mac.zip\nshort  other.exe\n"
	for name, want := range map[string]string{"Neoplex-Launcher.exe": a, "Neoplex-Launcher-Mac.zip": b, "other.exe": "", "missing": ""} {
		if got := sumOf(sums, name); got != want {
			t.Errorf("%s: got %q", name, got)
		}
	}
}

func TestSwap(t *testing.T) {
	dir := t.TempDir()
	current, fresh, old := filepath.Join(dir, "app"), filepath.Join(dir, "new"), filepath.Join(dir, "old")
	read := func(p string) string { b, _ := os.ReadFile(p); return string(b) }
	os.WriteFile(current, []byte("one"), 0o644)

	// With nothing to put in its place, the current app has to survive.
	if err := swap(current, fresh, old); err == nil || read(current) != "one" {
		t.Fatalf("a failed swap lost the app: %v, %q", err, read(current))
	}
	os.WriteFile(fresh, []byte("two"), 0o644)
	if err := swap(current, fresh, old); err != nil || read(current) != "two" || read(old) != "one" {
		t.Fatalf("swap: %v, %q, %q", err, read(current), read(old))
	}
}
