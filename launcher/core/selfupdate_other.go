//go:build !windows

package core

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
)

var updateSuffix = map[string]string{"darwin": "-Mac.zip", "linux": "-Linux.tar.gz"}[runtime.GOOS]

// appBundle finds the .app that an executable is in. It's "" when there is
// none, or when macOS runs a read-only copy from a hidden place, as it does
// with an app that was never moved out of Downloads.
func appBundle(self string) string {
	app := filepath.Dir(filepath.Dir(filepath.Dir(self)))
	if !strings.HasSuffix(app, ".app") || strings.Contains(app, "/AppTranslocation/") {
		return ""
	}
	return app
}

// replaceSelf swaps the whole .app. The new one is unpacked next to it, so
// that the swap itself is only two renames.
func replaceSelf(self string, fetch func(dest string) error) error {
	if runtime.GOOS == "linux" {
		return replaceLinux(self, fetch)
	}
	app := appBundle(self)
	if app == "" {
		return errCantUpdate
	}
	tmp, err := os.MkdirTemp(filepath.Dir(app), ".neoplex-update-")
	if err != nil {
		return fmt.Errorf("%w: %w", errCantUpdate, err)
	}
	defer os.RemoveAll(tmp)
	zip, out := filepath.Join(tmp, updateFile()), filepath.Join(tmp, "new")
	if err := fetch(zip); err != nil {
		return err
	}
	if b, err := exec.Command("ditto", "-x", "-k", zip, out).CombinedOutput(); err != nil {
		return fmt.Errorf("unpacking: %w: %s", err, b)
	}
	apps, _ := filepath.Glob(filepath.Join(out, "*.app"))
	if len(apps) != 1 {
		return fmt.Errorf("found %d apps in %s", len(apps), updateFile())
	}
	if b, err := exec.Command("codesign", "--verify", "--strict", apps[0]).CombinedOutput(); err != nil {
		return fmt.Errorf("the new app is damaged: %w: %s", err, b)
	}
	old := filepath.Join(tmp, "old.app")
	if err := swap(app, apps[0], old); err != nil {
		return err
	}
	// -n, because this copy is still open.
	if b, err := exec.Command("open", append([]string{"-n", app, "--args"}, relaunchArgs()...)...).CombinedOutput(); err != nil {
		_ = os.Rename(app, apps[0])
		_ = os.Rename(old, app)
		return fmt.Errorf("opening the new app: %w: %s", err, b)
	}
	return nil
}

// CleanUpUpdate is only needed on Windows.
func CleanUpUpdate() {}
