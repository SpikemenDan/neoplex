//go:build !windows

package core

import (
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
)

func minecraftDir(cfg string) string {
	if runtime.GOOS == "darwin" {
		return filepath.Join(cfg, "minecraft")
	}
	home, _ := os.UserHomeDir()
	return filepath.Join(home, ".minecraft")
}

func hideWindow(*exec.Cmd) {}

func launcherRuntimeDirs(mcDir string) []string { return []string{filepath.Join(mcDir, "runtime")} }

func LauncherInstalled() bool {
	if runtime.GOOS == "darwin" {
		_, err := os.Stat("/Applications/Minecraft.app")
		return err == nil
	}
	_, err := exec.LookPath("minecraft-launcher")
	return err == nil
}

func OpenLauncher() error {
	if !LauncherInstalled() {
		return errNoLauncher()
	}
	if runtime.GOOS == "darwin" {
		return exec.Command("open", "-a", "Minecraft").Start()
	}
	return exec.Command("minecraft-launcher").Start()
}

func OpenPath(p string) error {
	if runtime.GOOS == "darwin" {
		return exec.Command("open", p).Start()
	}
	return exec.Command("xdg-open", p).Start()
}

func launcherRunning() bool { return exec.Command("pgrep", "-if", "minecraft-?launcher").Run() == nil }

func totalMemoryMB() int { return 0 }

func SingleInstance() bool { return true }
