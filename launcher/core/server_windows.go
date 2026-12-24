package core

import (
	"os"
	"os/exec"
	"runtime"

	"golang.org/x/sys/windows"
	"golang.org/x/sys/windows/registry"
)

const (
	runKey  = `Software\Microsoft\Windows\CurrentVersion\Run`
	runName = "Neoplex Server"
)

// AutoStart reports whether the app opens and starts the server when the
// host signs in to the PC.
func AutoStart() bool {
	k, err := registry.OpenKey(registry.CURRENT_USER, runKey, registry.QUERY_VALUE)
	if err != nil {
		return false
	}
	defer k.Close()
	_, _, err = k.GetStringValue(runName)
	return err == nil
}

// SetAutoStart turns that on or off. Turning it on again also corrects the
// entry after the app was moved.
func SetAutoStart(on bool) error {
	k, _, err := registry.CreateKey(registry.CURRENT_USER, runKey, registry.SET_VALUE)
	if err != nil {
		return err
	}
	defer k.Close()
	if !on {
		if err := k.DeleteValue(runName); err != nil && err != registry.ErrNotExist {
			return err
		}
		return nil
	}
	self, err := os.Executable()
	if err != nil {
		return err
	}
	return k.SetStringValue(runName, `"`+self+`" `+StartArg)
}

func ownGroup(*exec.Cmd) {}

// keepAwake stops the PC from going to sleep until the server is done.
func keepAwake(_ int, done <-chan struct{}) {
	const continuous, systemRequired = 0x80000000, 1
	set := windows.NewLazySystemDLL("kernel32.dll").NewProc("SetThreadExecutionState")
	runtime.LockOSThread() // it counts for this thread only
	defer runtime.UnlockOSThread()
	_, _, _ = set.Call(continuous | systemRequired)
	<-done
	_, _, _ = set.Call(continuous)
}
