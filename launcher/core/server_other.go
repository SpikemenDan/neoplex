//go:build !windows

package core

import (
	"encoding/xml"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strconv"
	"strings"
	"syscall"
)

const agentName = "dev.neoplex.server"

func agentPath() string {
	home, _ := os.UserHomeDir()
	return filepath.Join(home, "Library", "LaunchAgents", agentName+".plist")
}

// AutoStart reports whether the app opens and starts the server when the
// host logs in to the Mac.
func AutoStart() bool {
	if runtime.GOOS == "linux" {
		return linuxAutoStart()
	}
	_, err := os.Stat(agentPath())
	return runtime.GOOS == "darwin" && err == nil
}

// SetAutoStart turns that on or off. Turning it on again also corrects the
// entry after the app was moved.
func SetAutoStart(on bool) error {
	if runtime.GOOS == "linux" {
		return linuxSetAutoStart(on)
	}
	if !on {
		if err := os.Remove(agentPath()); err != nil && !os.IsNotExist(err) {
			return err
		}
		return nil
	}
	self, err := os.Executable()
	if err != nil {
		return err
	}
	app := appBundle(self)
	if runtime.GOOS != "darwin" || app == "" {
		return &UserError{Msg: "Move Neoplex Server to your Applications folder first, then open it from there."}
	}
	var esc strings.Builder
	_ = xml.EscapeText(&esc, []byte(app))
	return writeFileAtomic(agentPath(), []byte(`<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0"><dict>
<key>Label</key><string>`+agentName+`</string>
<key>ProgramArguments</key><array>
<string>/usr/bin/open</string><string>`+esc.String()+`</string><string>--args</string><string>`+StartArg+`</string>
</array>
<key>RunAtLoad</key><true/>
</dict></plist>
`))
}

// keepAwake stops the PC from going to sleep while the server runs.
func keepAwake(pid int, _ <-chan struct{}) {
	id := strconv.Itoa(pid)
	if runtime.GOOS == "darwin" {
		_ = exec.Command("caffeinate", "-i", "-w", id).Run()
		return
	}
	_ = exec.Command("systemd-inhibit", "--what=sleep:idle", "--who=Neoplex Server", "--why=The server is on",
		"tail", "--pid="+id, "-f", "/dev/null").Run()
}

// ownGroup keeps a Ctrl+C in the terminal away from the server, so that it's
// always stopped properly.
func ownGroup(cmd *exec.Cmd) { cmd.SysProcAttr = &syscall.SysProcAttr{Setpgid: true} }
