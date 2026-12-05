//go:build windows

package main

import (
	"archive/zip"
	"bytes"
	_ "embed"
	"errors"
	"fmt"
	"io"
	"net/http"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"syscall"
	"time"
)

//go:embed payload/app.zip
var appZip []byte

//go:embed payload/stub.exe
var stubExe []byte

// appVersion is set at build time from the VERSION file (-ldflags -X main.appVersion=...).
var appVersion = "dev"

const (
	appName    = "Reze Client"
	pyVersion  = "3.12.10"
	uninstKey  = `Software\Microsoft\Windows\CurrentVersion\Uninstall\RezeClient`
)

var pyURLs = []string{
	"https://www.python.org/ftp/python/" + pyVersion + "/python-" + pyVersion + "-embed-amd64.zip",
}

type reporter func(status string, progress float64)

func defaultDir() string {
	if prev := regGet(uninstKey, "InstallLocation"); prev != "" {
		return prev
	}
	base := os.Getenv("LOCALAPPDATA")
	if base == "" {
		base, _ = os.UserHomeDir()
	}
	return filepath.Join(base, "Programs", appName)
}

func hidden(cmd *exec.Cmd) *exec.Cmd {
	cmd.SysProcAttr = &syscall.SysProcAttr{HideWindow: true, CreationFlags: 0x08000000}
	return cmd
}

func download(url string, report reporter, lo, hi float64) ([]byte, error) {
	var lastErr error
	for attempt := 1; attempt <= 3; attempt++ {
		client := &http.Client{Timeout: 10 * time.Minute}
		resp, err := client.Get(url)
		if err != nil {
			lastErr = err
			time.Sleep(time.Duration(attempt) * time.Second)
			continue
		}
		if resp.StatusCode != 200 {
			resp.Body.Close()
			lastErr = fmt.Errorf("the server answered %s", resp.Status)
			continue
		}
		total := resp.ContentLength
		var buf bytes.Buffer
		chunk := make([]byte, 64*1024)
		var got int64
		for {
			n, rerr := resp.Body.Read(chunk)
			if n > 0 {
				buf.Write(chunk[:n])
				got += int64(n)
				if total > 0 {
					report(fmt.Sprintf("Downloading Python %s  (%.1f of %.1f MB)", pyVersion, float64(got)/1e6, float64(total)/1e6),
						lo+(hi-lo)*float64(got)/float64(total))
				}
			}
			if rerr == io.EOF {
				break
			}
			if rerr != nil {
				err = rerr
				break
			}
		}
		resp.Body.Close()
		if err != nil {
			lastErr = err
			continue
		}
		return buf.Bytes(), nil
	}
	return nil, fmt.Errorf("could not download Python. Check your internet connection and try again. (%v)", lastErr)
}

// retry runs fn a few times: antivirus scanners often lock new files for a moment.
func retry(fn func() error) error {
	var err error
	for i := 0; i < 8; i++ {
		if err = fn(); err == nil {
			return nil
		}
		time.Sleep(time.Duration(250*(i+1)) * time.Millisecond)
	}
	return err
}

func unzipTo(data []byte, dest string, report reporter, status string, lo, hi float64) error {
	return unzipMapped(data, func(name string) string { return filepath.Join(dest, filepath.FromSlash(name)) }, dest, report, status, lo, hi)
}

func unzipMapped(data []byte, target func(string) string, dest string, report reporter, status string, lo, hi float64) error {
	zr, err := zip.NewReader(bytes.NewReader(data), int64(len(data)))
	if err != nil {
		return err
	}
	cleanDest := filepath.Clean(dest) + string(os.PathSeparator)
	for i, fz := range zr.File {
		target := target(fz.Name)
		if !strings.HasPrefix(target, cleanDest) {
			continue
		}
		if fz.FileInfo().IsDir() {
			os.MkdirAll(target, 0o755)
			continue
		}
		os.MkdirAll(filepath.Dir(target), 0o755)
		err := retry(func() error {
			rc, err := fz.Open()
			if err != nil {
				return err
			}
			defer rc.Close()
			out, err := os.Create(target)
			if err != nil {
				return err
			}
			_, err = io.Copy(out, rc)
			if cerr := out.Close(); err == nil {
				err = cerr
			}
			return err
		})
		if err != nil {
			return fmt.Errorf("could not write %s. If Reze is open, close it and try again (%v)", filepath.Base(target), err)
		}
		if i%10 == 0 {
			report(status, lo+(hi-lo)*float64(i)/float64(len(zr.File)))
		}
	}
	return nil
}

func psQuote(s string) string { return "'" + strings.ReplaceAll(s, "'", "''") + "'" }

func makeShortcuts(dir string, desktop bool) error {
	exe := filepath.Join(dir, appName+".exe")
	script := fmt.Sprintf(`$w = New-Object -ComObject WScript.Shell
$targets = @([IO.Path]::Combine([Environment]::GetFolderPath('Programs'), %s))
if (%s) { $targets += [IO.Path]::Combine([Environment]::GetFolderPath('Desktop'), %s) }
foreach ($t in $targets) {
  $s = $w.CreateShortcut($t)
  $s.TargetPath = %s
  $s.WorkingDirectory = %s
  $s.IconLocation = %s
  $s.Description = 'Reze Client launcher'
  $s.Save()
}`, psQuote(appName+".lnk"), map[bool]string{true: "$true", false: "$false"}[desktop], psQuote(appName+".lnk"),
		psQuote(exe), psQuote(dir), psQuote(exe+",0"))
	return hidden(exec.Command("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-Command", script)).Run()
}

func removeShortcuts() {
	script := fmt.Sprintf(`Remove-Item -Force -ErrorAction SilentlyContinue ([IO.Path]::Combine([Environment]::GetFolderPath('Programs'), %[1]s)), ([IO.Path]::Combine([Environment]::GetFolderPath('Desktop'), %[1]s))`, psQuote(appName+".lnk"))
	hidden(exec.Command("powershell.exe", "-NoProfile", "-NonInteractive", "-Command", script)).Run()
}

func dirSizeKB(dir string) uint32 {
	var total int64
	filepath.Walk(dir, func(_ string, info os.FileInfo, err error) error {
		if err == nil && !info.IsDir() {
			total += info.Size()
		}
		return nil
	})
	return uint32(total / 1024)
}

func runInstall(dir string, desktop bool, report reporter) error {
	report("Getting ready", 0.01)
	if err := os.MkdirAll(dir, 0o755); err != nil {
		return fmt.Errorf("could not create %s. Pick another folder", dir)
	}
	pyDir := filepath.Join(dir, "python")
	pyExe := filepath.Join(pyDir, "pythonw.exe")
	marker := filepath.Join(pyDir, ".reze-python-"+pyVersion)
	if _, err := os.Stat(marker); err != nil {
		os.RemoveAll(pyDir)
		var data []byte
		var err error
		for _, u := range pyURLs {
			data, err = download(u, report, 0.03, 0.62)
			if err == nil {
				break
			}
		}
		if err != nil {
			return err
		}
		if err := unzipTo(data, pyDir, report, "Unpacking Python", 0.62, 0.72); err != nil {
			return err
		}
		os.WriteFile(marker, []byte(pyVersion), 0o644)
	}
	report("Setting up Python", 0.73)
	pth := "python312.zip\r\n.\r\nLib\\site-packages\r\n..\\app\r\nimport site\r\n"
	if err := retry(func() error { return os.WriteFile(filepath.Join(pyDir, "python312._pth"), []byte(pth), 0o644) }); err != nil {
		return err
	}

	// launcher files + bundled Python packages (requests, minecraft-launcher-lib, ...).
	// Packages go straight to python\Lib\site-packages: moving a freshly written
	// folder fails while antivirus is still scanning it.
	sitePkgs := filepath.Join(pyDir, "Lib", "site-packages")
	retry(func() error { return os.RemoveAll(filepath.Join(dir, "app")) })
	retry(func() error { return os.RemoveAll(sitePkgs) })
	os.RemoveAll(filepath.Join(dir, "site-packages")) // left over from older versions
	mapPath := func(name string) string {
		if rest, ok := strings.CutPrefix(name, "site-packages/"); ok {
			return filepath.Join(sitePkgs, filepath.FromSlash(rest))
		}
		return filepath.Join(dir, filepath.FromSlash(name))
	}
	if err := unzipMapped(appZip, mapPath, dir, report, "Copying Reze files", 0.74, 0.9); err != nil {
		return err
	}

	report("Adding the Reze Client app", 0.91)
	if err := retry(func() error { return os.WriteFile(filepath.Join(dir, appName+".exe"), stubExe, 0o755) }); err != nil {
		return errors.New("could not write Reze Client.exe. If Reze is open, close it and try again")
	}
	self, _ := os.Executable()
	if src, err := os.ReadFile(self); err == nil {
		os.WriteFile(filepath.Join(dir, "Uninstall Reze.exe"), src, 0o755)
	}

	report("Making shortcuts", 0.94)
	makeShortcuts(dir, desktop)

	report("Checking Python", 0.97)
	if _, err := os.Stat(pyExe); err != nil {
		return errors.New("Python did not unpack correctly. Try again")
	}
	check := hidden(exec.Command(filepath.Join(pyDir, "python.exe"), "-c", "import requests, minecraft_launcher_lib"))
	if out, err := check.CombinedOutput(); err != nil {
		return fmt.Errorf("Python packages did not load: %s", strings.TrimSpace(string(out)))
	}

	regSet(uninstKey, map[string]string{
		"DisplayName":     appName,
		"DisplayVersion":  appVersion,
		"Publisher":       "Reze",
		"DisplayIcon":     filepath.Join(dir, appName+".exe") + ",0",
		"InstallLocation": dir,
		"UninstallString": `"` + filepath.Join(dir, "Uninstall Reze.exe") + `" /uninstall`,
	}, map[string]uint32{"NoModify": 1, "NoRepair": 1, "EstimatedSize": dirSizeKB(dir)})
	report("Done", 1)
	return nil
}

func runUninstall(dir string, report reporter) error {
	if dir == "" || !strings.Contains(strings.ToLower(dir), "reze") {
		return errors.New("could not find where Reze is installed")
	}
	report("Removing shortcuts", 0.2)
	removeShortcuts()
	report("Removing files", 0.4)
	var err error
	for i := 0; i < 5; i++ {
		err = os.RemoveAll(dir)
		if err == nil {
			break
		}
		time.Sleep(700 * time.Millisecond)
	}
	if err != nil {
		return errors.New("some files are in use. Close Reze Client and Minecraft, then try again")
	}
	regDelete(uninstKey)
	report("Done", 1)
	return nil
}
