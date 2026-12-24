//go:build !windows

package core

import (
	"fmt"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
)

func minecraftDir(cfg string) string {
	if runtime.GOOS == "darwin" {
		return filepath.Join(cfg, "minecraft")
	}
	home, _ := os.UserHomeDir()
	return filepath.Join(home, ".minecraft")
}

// longPath is only needed on Windows.
func longPath(p string) string { return p }

func hideWindow(*exec.Cmd) {}

func launcherRuntimeDirs(mcDir string) []string { return []string{filepath.Join(mcDir, "runtime")} }

func LauncherInstalled() bool {
	if runtime.GOOS == "darwin" {
		return macLauncher() != ""
	}
	_, err := exec.LookPath("minecraft-launcher")
	return err == nil
}

// macLauncher finds Minecraft.app in either Applications folder.
func macLauncher() string {
	home, _ := os.UserHomeDir()
	for _, p := range []string{"/Applications/Minecraft.app", filepath.Join(home, "Applications", "Minecraft.app")} {
		if _, err := os.Stat(p); err == nil {
			return p
		}
	}
	return ""
}

// OpenLauncher starts the official Minecraft Launcher. workDir is only set
// when the player moved the Minecraft folder.
func OpenLauncher(workDir string) error {
	if !LauncherInstalled() {
		return errNoLauncher()
	}
	if runtime.GOOS == "darwin" {
		return exec.Command("open", append([]string{macLauncher()}, withArgs(workDir)...)...).Run()
	}
	if workDir != "" {
		return exec.Command("minecraft-launcher", "--workDir", workDir).Start()
	}
	return exec.Command("minecraft-launcher").Start()
}

func withArgs(workDir string) []string {
	if workDir == "" {
		return nil
	}
	return []string{"--args", "--workDir", workDir}
}

func OpenPath(p string) error {
	if runtime.GOOS == "darwin" {
		return exec.Command("open", p).Run()
	}
	return exec.Command("xdg-open", p).Start()
}

func launcherRunning() bool {
	pattern := "minecraft-launcher"
	if runtime.GOOS == "darwin" {
		// The app starts a second copy of itself from its data folder.
		pattern = `Minecraft\.app/Contents/|Application Support/minecraft/launcher/`
	}
	return exec.Command("pgrep", "-f", pattern).Run() == nil
}

func totalMemoryMB() int {
	if runtime.GOOS != "darwin" {
		var kb int
		b, _ := os.ReadFile("/proc/meminfo")
		_, _ = fmt.Sscanf(string(b), "MemTotal: %d kB", &kb)
		return kb >> 10
	}
	out, err := exec.Command("sysctl", "-n", "hw.memsize").Output()
	if err != nil {
		return 0
	}
	n, _ := strconv.ParseInt(strings.TrimSpace(string(out)), 10, 64)
	return int(n >> 20)
}

// SingleInstance is only needed on Windows; macOS already brings the open
// copy forward.
func SingleInstance() bool { return true }

// ReducedMotion reports whether the player turned on Reduce Motion on a Mac.
func ReducedMotion() bool {
	if runtime.GOOS != "darwin" {
		return false
	}
	out, err := exec.Command("defaults", "read", "com.apple.universalaccess", "reduceMotion").Output()
	return err == nil && strings.TrimSpace(string(out)) == "1"
}
