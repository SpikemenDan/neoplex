package core

import (
	"context"
	"errors"
	"fmt"
	"os"
	"path/filepath"
	"strings"
)

const releaseFiles = "https://github.com/SpikemenDan/neoplex/releases/download/" + tagPrefix

// errCantUpdate means this copy of the app can't replace itself, for example
// because it's in a folder the player can't change.
var errCantUpdate = errors.New("this copy can't replace itself")

// UpdateSelf puts version v in place of this app and starts it. When it
// returns nil, this copy has to close. On any error this copy is still whole.
func (a *App) UpdateSelf(ctx context.Context, v string) error {
	self, err := os.Executable()
	if err != nil {
		return err
	}
	if self, err = filepath.EvalSymlinks(self); err != nil {
		return err
	}
	if updateFile == "" {
		return errCantUpdate
	}
	sums, err := fetchBytes(ctx, releaseFiles+v+"/SHA256SUMS.txt")
	if err != nil {
		return err
	}
	want := sumOf(string(sums), updateFile)
	if want == "" {
		return fmt.Errorf("no checksum for %s in launcher %s", updateFile, v)
	}
	return replaceSelf(self, func(dest string) error {
		return download(ctx, releaseFiles+v+"/"+updateFile, dest, "sha256", want, nil)
	})
}

// sumOf finds a file in the output of sha256sum.
func sumOf(sums, name string) string {
	for _, l := range strings.Split(sums, "\n") {
		if f := strings.Fields(l); len(f) == 2 && strings.TrimPrefix(f[1], "*") == name && len(f[0]) == 64 {
			return f[0]
		}
	}
	return ""
}

// swap moves fresh to where current is and keeps current as old. If the
// second step fails, current goes back.
func swap(current, fresh, old string) error {
	if err := os.Rename(current, old); err != nil {
		return err
	}
	if err := os.Rename(fresh, current); err != nil {
		return errors.Join(err, os.Rename(old, current))
	}
	return nil
}
