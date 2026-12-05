//go:build windows

// Reze Client.exe: starts the launcher with the Python that setup installed next to it.
package main

import (
	"os"
	"os/exec"
	"path/filepath"
	"syscall"
	"unsafe"
)

func main() {
	self, _ := os.Executable()
	dir := filepath.Dir(self)
	py := filepath.Join(dir, "python", "pythonw.exe")
	script := filepath.Join(dir, "app", "main.py")
	if _, err := os.Stat(py); err != nil {
		fail("Reze Client is missing some files. Run Reze Client Setup again to repair it.")
		return
	}
	cmd := exec.Command(py, script)
	cmd.Dir = filepath.Join(dir, "app")
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true}
	if err := cmd.Start(); err != nil {
		fail("Reze Client could not start: " + err.Error())
	}
}

func fail(msg string) {
	user32 := syscall.NewLazyDLL("user32.dll")
	t, _ := syscall.UTF16PtrFromString(msg)
	c, _ := syscall.UTF16PtrFromString("Reze Client")
	user32.NewProc("MessageBoxW").Call(0, uintptr(unsafe.Pointer(t)), uintptr(unsafe.Pointer(c)), 0x10)
}
