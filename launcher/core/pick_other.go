//go:build !windows

package core

import (
	"errors"
	"os"
	"os/exec"
	"runtime"
	"strings"
)

// pickScript gets its texts as arguments, so nothing in them can run as script.
const pickScript = `on run argv
	activate
	try
		set f to choose folder with prompt (item 1 of argv) default location (POSIX file (item 2 of argv)) with invisibles
	on error number -128
		return ""
	end try
	return POSIX path of f
end run`

// PickFolder shows the system's folder window, which can also make new
// folders. It returns "" if the player cancels.
func PickFolder(title, start string) (string, error) {
	cmd := exec.Command("zenity", "--file-selection", "--directory", "--title", title, "--filename", start+"/")
	if runtime.GOOS == "darwin" {
		if _, err := os.Stat(start); err != nil {
			start, _ = os.UserHomeDir()
		}
		cmd = exec.Command("osascript", "-e", pickScript, title, start)
	}
	out, err := cmd.Output()
	var exit *exec.ExitError
	if runtime.GOOS != "darwin" && errors.As(err, &exit) && exit.ExitCode() == 1 {
		return "", nil
	}
	p := strings.TrimRight(string(out), "\n")
	if len(p) > 1 {
		p = strings.TrimSuffix(p, "/")
	}
	return p, err
}
