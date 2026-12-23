package core

import (
	"os"
	"os/exec"
	"time"
)

const (
	updateFile = "Neoplex-Launcher.exe"
	oldSuffix  = ".old"
)

// replaceSelf swaps the .exe. Windows doesn't let a running .exe be deleted,
// but it can be renamed, so the next start deletes it (see CleanUpUpdate).
func replaceSelf(self string, fetch func(dest string) error) error {
	fresh, old := self+".new", self+oldSuffix
	if err := fetch(fresh); err != nil {
		return err
	}
	defer os.Remove(fresh)
	_ = os.Remove(old)
	if err := swap(self, fresh, old); err != nil {
		return err
	}
	releaseInstance()
	if err := exec.Command(self, UpdatedArg).Start(); err != nil {
		_ = os.Rename(self, fresh)
		_ = os.Rename(old, self)
		return err
	}
	return nil
}

// CleanUpUpdate deletes the version that an update replaced. It may still be
// closing, so try for a little while.
func CleanUpUpdate() {
	self, err := os.Executable()
	if err != nil {
		return
	}
	for range 20 {
		if err := os.Remove(self + oldSuffix); err == nil || os.IsNotExist(err) {
			return
		}
		time.Sleep(500 * time.Millisecond)
	}
}
