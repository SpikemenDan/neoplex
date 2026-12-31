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

// Product is which of our two apps this is: "Launcher" for players or
// "Server" for the host. Each main sets it before anything else.
var Product = "Launcher"

// updateFile is this app's file in a release.
func updateFile() string {
	if updateSuffix == "" {
		return ""
	}
	return "Neoplex-" + Product + FileSuffix() + updateSuffix
}

// relaunchArgs keeps what this copy was started with, for the new one.
func relaunchArgs() []string {
	args := []string{UpdatedArg}
	for _, a := range os.Args[1:] {
		if a != UpdatedArg {
			args = append(args, a)
		}
	}
	return args
}

// errCantUpdate means this copy of the app can't replace itself, for example
// because it's in a folder the player can't change.
var errCantUpdate = errors.New("this copy can't replace itself")

// UpdateSelf puts version v in place of this app and starts it. When it
// returns nil, this copy has to close. On any error this copy is still whole.
func (a *App) UpdateSelf(ctx context.Context, v string) error {
	self, err := selfPath()
	if err != nil {
		return err
	}
	if self, err = filepath.EvalSymlinks(self); err != nil {
		return err
	}
	file := updateFile()
	if file == "" {
		return errCantUpdate
	}
	sums, err := fetchBytes(ctx, releaseFilesBase()+v+"/SHA256SUMS.txt")
	if err != nil {
		return err
	}
	want := sumOf(string(sums), file)
	if want == "" {
		return fmt.Errorf("no checksum for %s in version %s", file, v)
	}
	return replaceSelf(self, func(dest string) error {
		return download(ctx, releaseFilesBase()+v+"/"+file, dest, "sha256", want, nil)
	})
}

// selfPath is the file that the host opened. On Linux the window is a
// second program inside it, which gets told where it came from.
func selfPath() (string, error) {
	if p := os.Getenv(SelfEnv); p != "" {
		return p, nil
	}
	return os.Executable()
}

const SelfEnv = "NEOPLEX_SERVER_SELF"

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
