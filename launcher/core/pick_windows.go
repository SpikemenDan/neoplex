package core

import (
	"fmt"
	"runtime"
	"syscall"
	"unsafe"

	"golang.org/x/sys/windows"
)

var (
	ole32           = windows.NewLazySystemDLL("ole32.dll")
	coCreate        = ole32.NewProc("CoCreateInstance")
	parsingName     = windows.NewLazySystemDLL("shell32.dll").NewProc("SHCreateItemFromParsingName")
	clsidOpenDialog = windows.GUID{Data1: 0xDC1C5A9C, Data2: 0xE88A, Data3: 0x4DDE, Data4: [8]byte{0xA5, 0xA1, 0x60, 0xF8, 0x2A, 0x20, 0xAE, 0xF7}}
	iidOpenDialog   = windows.GUID{Data1: 0xD57C7288, Data2: 0xD4AD, Data3: 0x4768, Data4: [8]byte{0xBE, 0x02, 0x9D, 0x96, 0x95, 0x32, 0xD9, 0x60}}
	iidShellItem    = windows.GUID{Data1: 0x43826D1E, Data2: 0xE718, Data3: 0x42EE, Data4: [8]byte{0xBC, 0x55, 0xA1, 0xE2, 0x61, 0xC3, 0x7B, 0xFE}}
)

// comObject is any COM interface pointer; methods are called by their place
// in its table.
type comObject struct{ table *[32]uintptr }

func (o *comObject) call(method int, args ...uintptr) error {
	r, _, _ := syscall.SyscallN(o.table[method], append([]uintptr{uintptr(unsafe.Pointer(o))}, args...)...)
	if int32(r) < 0 {
		return windows.Errno(uint32(r))
	}
	return nil
}

func (o *comObject) release() { _ = o.call(2) }

const errCancelled = windows.Errno(0x800704C7)

// PickFolder shows the normal Windows folder window, which can also make new
// folders. It returns "" if the player cancels.
func PickFolder(title, start string) (string, error) {
	runtime.LockOSThread()
	defer runtime.UnlockOSThread()
	if err := windows.CoInitializeEx(0, windows.COINIT_APARTMENTTHREADED); err == nil {
		defer windows.CoUninitialize()
	}
	var dlg *comObject
	r, _, _ := coCreate.Call(uintptr(unsafe.Pointer(&clsidOpenDialog)), 0, windows.CLSCTX_INPROC_SERVER,
		uintptr(unsafe.Pointer(&iidOpenDialog)), uintptr(unsafe.Pointer(&dlg)))
	if int32(r) < 0 || dlg == nil {
		return "", fmt.Errorf("the folder window didn't open (%#x)", uint32(r))
	}
	defer dlg.release()

	// IFileDialog: 3 Show, 9 SetOptions, 10 GetOptions, 12 SetFolder, 17 SetTitle, 20 GetResult.
	const pickFolders, fileSystemOnly = 0x20, 0x40
	var opts uint32
	if err := dlg.call(10, uintptr(unsafe.Pointer(&opts))); err != nil {
		return "", err
	}
	if err := dlg.call(9, uintptr(opts|pickFolders|fileSystemOnly)); err != nil {
		return "", err
	}
	if t, err := windows.UTF16PtrFromString(title); err == nil {
		_ = dlg.call(17, uintptr(unsafe.Pointer(t)))
	}
	if s, err := windows.UTF16PtrFromString(start); err == nil {
		var item *comObject
		r, _, _ := parsingName.Call(uintptr(unsafe.Pointer(s)), 0, uintptr(unsafe.Pointer(&iidShellItem)), uintptr(unsafe.Pointer(&item)))
		if int32(r) >= 0 && item != nil {
			_ = dlg.call(12, uintptr(unsafe.Pointer(item)))
			item.release()
		}
	}
	if err := dlg.call(3, uintptr(windows.GetForegroundWindow())); err != nil {
		if err == errCancelled {
			return "", nil
		}
		return "", err
	}
	var item *comObject
	if err := dlg.call(20, uintptr(unsafe.Pointer(&item))); err != nil {
		return "", err
	}
	defer item.release()
	const fileSystemPath = 0x80058000
	var name *uint16
	if err := item.call(5, fileSystemPath, uintptr(unsafe.Pointer(&name))); err != nil {
		return "", err
	}
	defer windows.CoTaskMemFree(unsafe.Pointer(name))
	return windows.UTF16PtrToString(name), nil
}
