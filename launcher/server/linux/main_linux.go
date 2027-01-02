// Neoplex Server for Linux. This program needs nothing from the system, so
// it also runs on a PC without a screen. The window is a second program
// inside it, because that one needs the libraries of a desktop.
package main

import (
	"bytes"
	"crypto/sha256"
	"embed"
	"errors"
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"slices"
	"syscall"

	"neoplex.dev/launcher/core"
	"neoplex.dev/launcher/server/terminal"
)

// version is set by the build (-ldflags "-X main.version=...").
var version = "dev"

//go:embed all:window
var window embed.FS

func main() {
	core.Product = "Server"
	args := os.Args[1:]
	plain := slices.ContainsFunc(args, func(a string) bool {
		return slices.Contains([]string{"--terminal", core.ServiceArg, core.SetupArg, "--version", "--help", "-h"}, a)
	})
	if !plain && os.Getenv("DISPLAY") != "" {
		err := openWindow(args)
		fmt.Fprintln(os.Stderr, "The window can't open here, so this continues in the terminal:", err)
	}
	os.Exit(terminal.Main(version, args))
}

// openWindow becomes the window. It only returns if that's not possible.
func openWindow(args []string) error {
	b, err := window.ReadFile("window/" + core.ServerBinName() + "-window")
	if err != nil {
		return errors.New("this copy was built without one")
	}
	self, err := os.Executable()
	if err != nil {
		return err
	}
	if self, err = filepath.EvalSymlinks(self); err != nil {
		return err
	}
	cache, err := os.UserCacheDir()
	if err != nil {
		return err
	}
	dir := filepath.Join(cache, core.ServerBinName())
	if err := os.MkdirAll(dir, 0o700); err != nil {
		return err
	}
	p := filepath.Join(dir, fmt.Sprintf("window-%x", sha256.Sum256(b)))
	if old, err := os.ReadFile(p); err != nil || !bytes.Equal(old, b) {
		others, _ := filepath.Glob(filepath.Join(dir, "window-*"))
		for _, o := range others {
			_ = os.Remove(o) // a running one keeps working
		}
		tmp := p + ".new"
		if err := os.WriteFile(tmp, b, 0o700); err != nil {
			return err
		}
		if err := os.Rename(tmp, p); err != nil {
			return err
		}
	}
	if out, err := exec.Command(p, "--probe").CombinedOutput(); err != nil {
		return fmt.Errorf("%w: %s", err, bytes.TrimSpace(out))
	}
	return syscall.Exec(p, append([]string{p}, args...), append(os.Environ(), core.SelfEnv+"="+self))
}
