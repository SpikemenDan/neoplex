package core

import (
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"unsafe"

	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

const storeFamily = "Microsoft.4297127D64EC6_8wekyb3d8bbwe"

func minecraftDir(cfg string) string { return filepath.Join(cfg, ".minecraft") }

func hideWindow(c *exec.Cmd) {
	c.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: windows.CREATE_NO_WINDOW}
}

func launcherRuntimeDirs(mcDir string) []string {
	return []string{
		filepath.Join(os.Getenv("LOCALAPPDATA"), "Packages", storeFamily, "LocalCache", "Local", "runtime"),
		filepath.Join(os.Getenv("ProgramFiles(x86)"), "Minecraft Launcher", "runtime"),
		filepath.Join(mcDir, "runtime"),
	}
}

func storeLauncherInstalled() bool {
	k, err := registry.OpenKey(registry.CURRENT_USER,
		`Software\Classes\Local Settings\Software\Microsoft\Windows\CurrentVersion\AppModel\Repository\Packages`, registry.ENUMERATE_SUB_KEYS)
	if err != nil {
		return false
	}
	defer k.Close()
	names, _ := k.ReadSubKeyNames(-1)
	for _, n := range names {
		if strings.HasPrefix(n, "Microsoft.4297127D64EC6_") {
			return true
		}
	}
	return false
}

func classicLauncher() string {
	for _, p := range []string{
		filepath.Join(os.Getenv("ProgramFiles(x86)"), "Minecraft Launcher", "MinecraftLauncher.exe"),
		filepath.Join(os.Getenv("ProgramFiles"), "Minecraft Launcher", "MinecraftLauncher.exe"),
		filepath.Join(os.Getenv("SystemDrive")+`\`, "XboxGames", "Minecraft Launcher", "Content", "Minecraft.exe"),
	} {
		if _, err := os.Stat(p); err == nil {
			return p
		}
	}
	return ""
}

func LauncherInstalled() bool { return storeLauncherInstalled() || classicLauncher() != "" }

// OpenLauncher starts the official Minecraft Launcher. workDir is only set
// when the player moved the Minecraft folder; the Store edition can't take it.
func OpenLauncher(workDir string) error {
	if p := classicLauncher(); p != "" && workDir != "" {
		c := exec.Command(p, "--workDir", workDir)
		c.Dir = filepath.Dir(p)
		return c.Start()
	}
	if storeLauncherInstalled() {
		return exec.Command("explorer.exe", `shell:AppsFolder\`+storeFamily+`!Minecraft`).Start()
	}
	if p := classicLauncher(); p != "" {
		c := exec.Command(p)
		c.Dir = filepath.Dir(p)
		return c.Start()
	}
	return errNoLauncher()
}

// OpenPath opens a folder, file or web page.
func OpenPath(p string) error {
	return windows.ShellExecute(0, windows.StringToUTF16Ptr("open"), windows.StringToUTF16Ptr(p), nil, nil, windows.SW_SHOWNORMAL)
}

func launcherRunning() bool {
	snap, err := windows.CreateToolhelp32Snapshot(windows.TH32CS_SNAPPROCESS, 0)
	if err != nil {
		return false
	}
	defer windows.CloseHandle(snap)
	e := windows.ProcessEntry32{Size: uint32(unsafe.Sizeof(windows.ProcessEntry32{}))}
	for err = windows.Process32First(snap, &e); err == nil; err = windows.Process32Next(snap, &e) {
		switch strings.ToLower(windows.UTF16ToString(e.ExeFile[:])) {
		case "minecraftlauncher.exe", "minecraft.exe":
			return true
		}
	}
	return false
}

func totalMemoryMB() int {
	var m struct {
		Length, Load                                                          uint32
		TotalPhys, AvailPhys, TotalPage, AvailPage, TotalVirt, AvailVirt, Ext uint64
	}
	m.Length = uint32(unsafe.Sizeof(m))
	r, _, _ := windows.NewLazySystemDLL("kernel32.dll").NewProc("GlobalMemoryStatusEx").Call(uintptr(unsafe.Pointer(&m)))
	if r == 0 {
		return 0
	}
	return int(m.TotalPhys >> 20)
}

// SingleInstance reports whether this is the only running copy.
func SingleInstance() bool {
	var err error
	instance, err = windows.CreateMutex(nil, false, windows.StringToUTF16Ptr("Neoplex"+Product+strings.ReplaceAll(AppSuffix(), " ", "")))
	return err != windows.ERROR_ALREADY_EXISTS
}

var instance windows.Handle

// releaseInstance lets another copy start while this one closes.
func releaseInstance() { _ = windows.CloseHandle(instance) }

// ReducedMotion reports whether the player turned animations off in Windows.
func ReducedMotion() bool {
	const spiGetClientAreaAnimation = 0x1042
	on := int32(1)
	r, _, _ := windows.NewLazySystemDLL("user32.dll").NewProc("SystemParametersInfoW").Call(spiGetClientAreaAnimation, 0, uintptr(unsafe.Pointer(&on)), 0)
	return r != 0 && on == 0
}

// longPath spells out shortened names such as RUNNER~1. The server's mods
// fail to load from a folder that's written that way.
func longPath(p string) string {
	rest := ""
	for dir := p; ; {
		if u, err := windows.UTF16PtrFromString(dir); err == nil {
			buf := make([]uint16, windows.MAX_LONG_PATH)
			if n, err := windows.GetLongPathName(u, &buf[0], uint32(len(buf))); err == nil && n > 0 && int(n) < len(buf) {
				return filepath.Join(windows.UTF16ToString(buf[:n]), rest)
			}
		}
		// It may not exist yet; its parent does.
		up := filepath.Dir(dir)
		if up == dir {
			return p
		}
		rest, dir = filepath.Join(filepath.Base(dir), rest), up
	}
}
