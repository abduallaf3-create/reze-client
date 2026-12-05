//go:build windows

package main

import (
	"math"
	"math/rand"
	"os"
	"os/exec"
	"path/filepath"
	"runtime"
	"strings"
	"sync"
	"syscall"
	"time"
	"unsafe"
)

// ---------- palette (matches the launcher) ----------
const (
	cInk   = 0xFF141A2E
	cDeep  = 0xFF0F1424
	cPanel = 0xFF1B2340
	cLine  = 0xFF2B355A
	cText  = 0xFFE9ECF8
	cMute  = 0xFF8F98BB
	cAmber = 0xFFFFB347
	cPink  = 0xFFFF4F8B
	cDark  = 0xFF1A1530
)

const (
	W = 800
	H = 500
)

type screen int

const (
	sWelcome screen = iota
	sWorking
	sDone
	sError
	sUninstallAsk
)

type spark struct{ x, y, vx, vy, life float32 }

type app struct {
	mu        sync.Mutex
	hwnd      uintptr
	scale     float32
	screen    screen
	uninstall bool
	updating  bool // started by the launcher's updater: no questions, reopen Reze when done
	dir       string
	desktop   bool
	wipeData  bool
	status    string
	target    float64 // progress reported by the worker
	shown     float64 // eased progress drawn on screen
	errText   string
	hover     string
	press     string
	buttons   map[string]rectF
	sparks    []spark
	t0        time.Time
	lastFrame time.Time
	fonts     struct{ hero, title, body, small, btn, word font }
}

var A = &app{buttons: map[string]rectF{}, desktop: true, t0: time.Now()}

func (a *app) setProgress(status string, p float64) {
	a.mu.Lock()
	a.status = status
	if p > a.target {
		a.target = p
	}
	a.mu.Unlock()
}

// ---------- drawing ----------

func (a *app) paint(hdc uintptr) {
	s := a.scale
	pw, ph := int32(float32(W)*s+0.5), int32(float32(H)*s+0.5)
	mem := pCreateCompatibleDC(hdc)
	bmp := pCreateCompatibleBitmap(hdc, uintptr(pw), uintptr(ph))
	old := pSelectObject(mem, bmp)

	var g uintptr
	gCreateFromHDC(mem, uintptr(unsafe.Pointer(&g)))
	gSetSmoothingMode(g, 4)
	gSetPixelOffsetMode(g, 2)
	gSetTextRenderingHint(g, 4)
	gScaleWorldTransform(g, f(s), f(s), 0)
	p := &painter{g: g}

	a.mu.Lock()
	a.draw(p)
	a.mu.Unlock()

	gDeleteGraphics(g)
	pBitBlt(hdc, 0, 0, uintptr(pw), uintptr(ph), mem, 0, 0, 0x00CC0020)
	pSelectObject(mem, old)
	pDeleteObject(bmp)
	pDeleteDC(mem)
}

func (a *app) button(p *painter, id, label string, x, y, w, h float32, primary bool) {
	a.buttons[id] = rectF{x, y, w, h}
	hov := a.hover == id
	down := a.press == id && hov
	if down {
		y += 1
	}
	if primary {
		b := p.linear(x, y, x+w, y+h, cAmber, cPink)
		p.fillRound(b, x, y, w, h, 12)
		gDeleteBrush(b)
		if hov {
			p.fillRoundColor(argb(40, 0xFFFFFF), x, y, w, h, 12)
		}
		p.text(label, a.fonts.btn, cDark, x, y, w, h, alignCenter, alignCenter, false)
	} else {
		if hov {
			p.fillRoundColor(cPanel, x, y, w, h, 12)
		}
		p.strokeRound(map[bool]uint32{true: cMute, false: cLine}[hov], 1.2, x+0.5, y+0.5, w-1, h-1, 12)
		p.text(label, a.fonts.btn, cText, x, y, w, h, alignCenter, alignCenter, false)
	}
}

func (a *app) check(p *painter, id, label string, on bool, x, y float32) {
	a.buttons[id] = rectF{x - 4, y - 4, 26 + p.measure(label, a.fonts.body) + 18, 28}
	if on {
		b := p.linear(x, y, x+20, y+20, cAmber, cPink)
		p.fillRound(b, x, y, 20, 20, 6)
		gDeleteBrush(b)
		p.line(cDark, 2.2, x+5, y+10.5, x+8.6, y+14)
		p.line(cDark, 2.2, x+8.6, y+14, x+15, y+6.5)
	} else {
		col := uint32(cLine)
		if a.hover == id {
			col = cMute
		}
		p.strokeRound(col, 1.5, x+0.75, y+0.75, 18.5, 18.5, 6)
	}
	p.text(label, a.fonts.body, cText, x+30, y-3, 400, 26, alignNear, alignCenter, false)
}

// left art panel: logo, shockwave rings and the wordmark
func (a *app) drawArt(p *painter) {
	t := float32(time.Since(a.t0).Seconds())
	p.rect(cDeep, 0, 0, 300, H)
	p.clipRound(0, 0, 300, H, 0)
	cx, cy := float32(250), float32(H+40)
	p.glow(cx, cy, 260, argb(110, cPink))
	for i := 0; i < 11; i++ {
		r := float32(60 + i*42)
		alpha := uint8(70 - i*6)
		p.ring(argb(alpha, cAmber), 1, cx, cy, r)
	}
	// a pulse travelling outwards
	pr := float32(math.Mod(float64(t*90), 520)) + 60
	pa := 1 - (pr-60)/520
	if pa > 0 {
		p.ring(argb(uint8(110*pa), cAmber), 1.6, cx, cy, pr)
	}
	p.unclip()

	// logo tile
	p.fillRoundColor(cPanel, 32, 32, 46, 46, 13)
	p.text("R", a.fonts.title, cText, 32, 32, 42, 47, alignCenter, alignCenter, false)
	sx, sy := float32(68), float32(42)
	flick := float32(0.85 + 0.15*math.Sin(float64(t*18)))
	p.glow(sx, sy, 11*flick, argb(200, cAmber))
	p.circle(0xFFFFFFFF, sx, sy, 2.6)

	p.text("Reze", a.fonts.word, cText, 28, 300, 270, 140, alignNear, alignFar, false)
	p.text("Client", a.fonts.body, cMute, 34, 440, 200, 24, alignNear, alignNear, false)

	// divider
	p.rect(0xFF1A2140, 300, 0, 1, H)
}

func (a *app) drawChrome(p *painter) {
	// minimise and close
	for _, id := range []string{"min", "close"} {
		x := float32(W - 92)
		if id == "close" {
			x = W - 50
		}
		a.buttons[id] = rectF{x, 12, 38, 32}
		if a.hover == id {
			col := uint32(cPanel)
			if id == "close" {
				col = 0xFFC4314B
			}
			p.fillRoundColor(col, x, 12, 38, 32, 8)
		}
		cxm, cym := x+19, float32(28)
		if id == "min" {
			p.line(cText, 1.4, cxm-5, cym, cxm+5, cym)
		} else {
			p.line(cText, 1.4, cxm-5, cym-5, cxm+5, cym+5)
			p.line(cText, 1.4, cxm+5, cym-5, cxm-5, cym+5)
		}
	}
}

func (a *app) drawFuse(p *painter, x, y, w float32) {
	prog := float32(a.shown)
	// rope: short dashes
	for dx := float32(0); dx < w; dx += 11 {
		seg := float32(7)
		if dx+seg > w {
			seg = w - dx
		}
		p.fillRoundColor(0xFF3A4573, x+dx, y-2, seg, 4, 2)
	}
	head := x + w*prog
	if prog > 0.002 {
		b := p.linear(x, y, head+1, y, argb(150, cPink), cAmber)
		p.fillRound(b, x, y-2, head-x, 4, 2)
		gDeleteBrush(b)
	}
	t := float32(time.Since(a.t0).Seconds())
	flick := float32(0.8 + 0.2*math.Sin(float64(t*23)))
	p.glow(head, y, 26*flick, argb(130, cPink))
	p.glow(head, y, 13*flick, argb(255, cAmber))
	p.circle(0xFFFFFFFF, head, y, 3)
	for _, s := range a.sparks {
		al := uint8(255 * s.life)
		p.circle(argb(al, cAmber), s.x, s.y, 1.2+s.life)
	}
}

func (a *app) draw(p *painter) {
	a.buttons = map[string]rectF{}
	p.rect(cInk, 0, 0, W, H)
	a.drawArt(p)
	a.drawChrome(p)

	x, w := float32(348), float32(W-348-48)
	switch a.screen {
	case sWelcome:
		p.text("Install Reze Client", a.fonts.hero, cText, x, 64, w, 60, alignNear, alignNear, false)
		p.text("Setup downloads Python (about 11 MB) and adds the Reze launcher. Minecraft and the mods download the first time you press Play.",
			a.fonts.body, cMute, x, 128, w-20, 70, alignNear, alignNear, true)

		p.text("Install to", a.fonts.small, cMute, x, 214, w, 20, alignNear, alignNear, false)
		box := rectF{x, 238, w, 48}
		p.fillRoundColor(cPanel, box.X, box.Y, box.W, box.H, 12)
		p.strokeRound(cLine, 1, box.X+0.5, box.Y+0.5, box.W-1, box.H-1, 12)
		p.text(a.dir, a.fonts.body, cText, box.X+16, box.Y, box.W-120, box.H, alignNear, alignCenter, false)
		cx := box.X + box.W - 96
		a.buttons["change"] = rectF{cx, box.Y + 8, 86, 32}
		if a.hover == "change" {
			p.fillRoundColor(0xFF263055, cx, box.Y+8, 86, 32, 8)
		}
		p.text("Change", a.fonts.btn, cAmber, cx, box.Y+8, 86, 32, alignCenter, alignCenter, false)

		a.check(p, "desktop", "Add a shortcut to the desktop", a.desktop, x+2, 312)

		a.button(p, "install", "Install", x+w-160, H-90, 160, 50, true)
		a.button(p, "cancel", "Cancel", x+w-160-12-116, H-90, 116, 50, false)

	case sUninstallAsk:
		p.text("Remove Reze Client", a.fonts.hero, cText, x, 64, w, 60, alignNear, alignNear, false)
		p.text("This removes the launcher, its Python and the shortcuts from "+a.dir+".",
			a.fonts.body, cMute, x, 128, w-20, 70, alignNear, alignNear, true)
		a.check(p, "wipe", "Also delete game files, worlds and settings", a.wipeData, x+2, 214)
		if a.wipeData {
			p.text("Worlds saved in Reze will be gone for good.", a.fonts.small, 0xFFFF8FAE, x+32, 240, w, 22, alignNear, alignNear, false)
		}
		a.button(p, "remove", "Remove", x+w-160, H-90, 160, 50, true)
		a.button(p, "cancel", "Keep it", x+w-160-12-116, H-90, 116, 50, false)

	case sWorking:
		title := "Installing"
		if a.uninstall {
			title = "Removing"
		} else if a.updating {
			title = "Updating Reze"
		}
		p.text(title, a.fonts.hero, cText, x, 64, w, 60, alignNear, alignNear, false)
		p.text(a.status, a.fonts.body, cMute, x, 128, w, 26, alignNear, alignNear, false)
		pct := int(a.shown*100 + 0.5)
		p.text(itoa(pct)+"%", a.fonts.word, cText, x, 200, w, 110, alignFar, alignCenter, false)
		a.drawFuse(p, x+6, 340, w-12)

	case sDone:
		title, body := "Reze is ready", "Open it any time from the Start menu"
		if a.desktop {
			body += " or your desktop"
		}
		body += "."
		if a.uninstall {
			title, body = "Reze is removed", "Thanks for playing. You can install it again at any time."
		}
		p.text(title, a.fonts.hero, cText, x, 64, w, 60, alignNear, alignNear, false)
		p.text(body, a.fonts.body, cMute, x, 128, w-20, 60, alignNear, alignNear, true)
		a.drawFuse(p, x+6, 340, w-12)
		if a.uninstall {
			a.button(p, "close2", "Close", x+w-160, H-90, 160, 50, true)
		} else {
			a.button(p, "launch", "Open Reze", x+w-170, H-90, 170, 50, true)
			a.button(p, "close2", "Close", x+w-170-12-116, H-90, 116, 50, false)
		}

	case sError:
		title := "Install stopped"
		if a.uninstall {
			title = "Could not remove Reze"
		}
		p.text(title, a.fonts.hero, cText, x, 64, w, 60, alignNear, alignNear, false)
		p.fillRoundColor(0xFF2A1F3E, x, 130, w, 120, 12)
		p.rect(cPink, x, 142, 3, 96)
		p.text(capitalize(a.errText), a.fonts.body, cText, x+20, 140, w-36, 104, alignNear, alignNear, true)
		a.button(p, "retry", "Try again", x+w-160, H-90, 160, 50, true)
		a.button(p, "close2", "Close", x+w-160-12-116, H-90, 116, 50, false)
	}
}

func capitalize(s string) string {
	if s == "" {
		return s
	}
	return strings.ToUpper(s[:1]) + s[1:]
}

func itoa(n int) string {
	if n == 0 {
		return "0"
	}
	var b []byte
	for n > 0 {
		b = append([]byte{byte('0' + n%10)}, b...)
		n /= 10
	}
	return string(b)
}

// ---------- animation ----------

func (a *app) tick() {
	a.mu.Lock()
	defer a.mu.Unlock()
	now := time.Now()
	dt := float32(now.Sub(a.lastFrame).Seconds())
	a.lastFrame = now
	if dt > 0.1 {
		dt = 0.1
	}
	// ease the drawn progress toward the reported one
	a.shown += (a.target - a.shown) * float64(1-float32(math.Exp(float64(-dt*6))))
	if a.target >= 1 && a.shown > 0.995 {
		a.shown = 1
	}
	if a.screen == sWorking || a.screen == sDone {
		x, w := float32(354), float32(W-348-48-12)
		hx := x + w*float32(a.shown)
		if a.screen == sWorking || len(a.sparks) < 6 {
			for i := 0; i < 3; i++ {
				ang := -math.Pi/2 + (rand.Float64()-0.5)*2.2
				sp := float32(60 + rand.Float64()*120)
				a.sparks = append(a.sparks, spark{hx, 340, sp * float32(math.Cos(ang)), sp * float32(math.Sin(ang)), 1})
			}
		}
	}
	kept := a.sparks[:0]
	for _, s := range a.sparks {
		s.x += s.vx * dt
		s.y += s.vy * dt
		s.vy += 260 * dt
		s.life -= dt * 2.2
		if s.life > 0 {
			kept = append(kept, s)
		}
	}
	a.sparks = kept
}

// ---------- input ----------

func (a *app) hit(lx, ly float32) string {
	for id, r := range a.buttons {
		if lx >= r.X && lx <= r.X+r.W && ly >= r.Y && ly <= r.Y+r.H {
			return id
		}
	}
	return ""
}

func (a *app) click(id string) {
	switch id {
	case "close", "cancel", "close2":
		if a.screen == sWorking {
			return
		}
		pDestroyWindow(a.hwnd)
	case "min":
		pShowWindow(a.hwnd, 6)
	case "desktop":
		a.desktop = !a.desktop
	case "wipe":
		a.wipeData = !a.wipeData
	case "change":
		if dir := pickFolder(a.hwnd, "Choose where to install Reze Client"); dir != "" {
			if !strings.EqualFold(filepath.Base(dir), appName) {
				dir = filepath.Join(dir, appName)
			}
			a.dir = dir
		}
	case "install", "retry", "remove":
		a.start()
	case "launch":
		cmd := exec.Command(filepath.Join(a.dir, appName+".exe"))
		cmd.Dir = a.dir
		cmd.Start()
		pDestroyWindow(a.hwnd)
	}
}

func (a *app) start() {
	a.screen = sWorking
	a.target, a.shown, a.errText = 0, 0, ""
	a.status = "Getting ready"
	dir, desktop, uninstall, wipe := a.dir, a.desktop, a.uninstall, a.wipeData
	go func() {
		var err error
		if uninstall {
			err = runUninstall(dir, a.setProgress)
			if err == nil && wipe {
				if appdata := os.Getenv("APPDATA"); appdata != "" {
					os.RemoveAll(filepath.Join(appdata, ".reze"))
				}
			}
		} else {
			err = runInstall(dir, desktop, a.setProgress)
		}
		if err == nil && a.updating {
			time.Sleep(700 * time.Millisecond)
			cmd := exec.Command(filepath.Join(dir, appName+".exe"))
			cmd.Dir = dir
			cmd.Start()
			pPostMessageW(a.hwnd, 0x0010, 0, 0) // WM_CLOSE
		}
		time.Sleep(500 * time.Millisecond)
		a.mu.Lock()
		if err != nil {
			a.screen = sError
			a.errText = err.Error()
		} else {
			a.screen = sDone
			a.target = 1
		}
		a.mu.Unlock()
		pPostMessageW(a.hwnd, 0x8001, 0, 0)
	}()
}

// ---------- window ----------

type wndClassEx struct {
	size       uint32
	style      uint32
	wndProc    uintptr
	clsExtra   int32
	wndExtra   int32
	instance   uintptr
	icon       uintptr
	cursor     uintptr
	background uintptr
	menuName   *uint16
	className  *uint16
	iconSm     uintptr
}

type msgT struct {
	hwnd    uintptr
	message uint32
	wParam  uintptr
	lParam  uintptr
	time    uint32
	ptX     int32
	ptY     int32
	private uint32
}

type paintStruct struct {
	hdc        uintptr
	erase      int32
	rc         [4]int32
	restore    int32
	incUpdate  int32
	reserved   [32]byte
}

type trackMouse struct {
	size  uint32
	flags uint32
	hwnd  uintptr
	hover uint32
}

var cursorArrow, cursorHand uintptr
var tracking bool

func lparamXY(l uintptr) (float32, float32) {
	x := int16(l & 0xFFFF)
	y := int16((l >> 16) & 0xFFFF)
	return float32(x) / A.scale, float32(y) / A.scale
}

func wndProc(hwnd, msg, wp, lp uintptr) uintptr {
	a := A
	switch msg {
	case 0x0014: // WM_ERASEBKGND
		return 1
	case 0x000F: // WM_PAINT
		var ps paintStruct
		hdc := pBeginPaint(hwnd, uintptr(unsafe.Pointer(&ps)))
		a.paint(hdc)
		pEndPaint(hwnd, uintptr(unsafe.Pointer(&ps)))
		return 0
	case 0x0113: // WM_TIMER
		a.tick()
		pInvalidateRect(hwnd, 0, 0)
		return 0
	case 0x8001:
		pInvalidateRect(hwnd, 0, 0)
		return 0
	case 0x0084: // WM_NCHITTEST
		var pt struct{ x, y int32 }
		pt.x, pt.y = int32(int16(lp&0xFFFF)), int32(int16((lp>>16)&0xFFFF))
		pScreenToClient(hwnd, uintptr(unsafe.Pointer(&pt)))
		lx, ly := float32(pt.x)/a.scale, float32(pt.y)/a.scale
		a.mu.Lock()
		id := a.hit(lx, ly)
		a.mu.Unlock()
		if id == "" {
			return 2 // HTCAPTION: drag the window from anywhere empty
		}
		return 1
	case 0x0020: // WM_SETCURSOR
		a.mu.Lock()
		h := a.hover != ""
		a.mu.Unlock()
		if h {
			pSetCursor(cursorHand)
		} else {
			pSetCursor(cursorArrow)
		}
		return 1
	case 0x0200: // WM_MOUSEMOVE
		if !tracking {
			tm := trackMouse{size: uint32(unsafe.Sizeof(trackMouse{})), flags: 2, hwnd: hwnd}
			pTrackMouseEvent(uintptr(unsafe.Pointer(&tm)))
			tracking = true
		}
		x, y := lparamXY(lp)
		a.mu.Lock()
		a.hover = a.hit(x, y)
		a.mu.Unlock()
		return 0
	case 0x00A0: // WM_NCMOUSEMOVE: pointer over a drag area
		a.mu.Lock()
		a.hover = ""
		a.mu.Unlock()
		return pDefWindowProcW(hwnd, msg, wp, lp)
	case 0x02A3: // WM_MOUSELEAVE
		tracking = false
		a.mu.Lock()
		a.hover = ""
		a.mu.Unlock()
		return 0
	case 0x0201: // WM_LBUTTONDOWN
		x, y := lparamXY(lp)
		a.mu.Lock()
		a.press = a.hit(x, y)
		a.mu.Unlock()
		return 0
	case 0x0202: // WM_LBUTTONUP
		x, y := lparamXY(lp)
		a.mu.Lock()
		id := a.hit(x, y)
		pressed := a.press
		a.press = ""
		a.mu.Unlock()
		if id != "" && id == pressed {
			if id == "change" || id == "close" || id == "cancel" || id == "close2" || id == "launch" || id == "min" {
				a.click(id) // these may open dialogs or close the window; run without the lock
			} else {
				a.mu.Lock()
				a.click(id)
				a.mu.Unlock()
			}
		}
		return 0
	case 0x0010: // WM_CLOSE
		a.mu.Lock()
		busy := a.screen == sWorking
		a.mu.Unlock()
		if busy {
			return 0
		}
		pDestroyWindow(hwnd)
		return 0
	case 0x02E0: // WM_DPICHANGED
		a.scale = float32(wp&0xFFFF) / 96
		r := (*[4]int32)(unsafe.Pointer(lp))
		pSetWindowPos(hwnd, 0, uintptr(r[0]), uintptr(r[1]), uintptr(int32(float32(W)*a.scale)), uintptr(int32(float32(H)*a.scale)), 0x14)
		applyShape(hwnd)
		return 0
	case 0x0002: // WM_DESTROY
		pPostQuitMessage(0)
		return 0
	}
	return pDefWindowProcW(hwnd, msg, wp, lp)
}

func applyShape(hwnd uintptr) {
	pref := int32(2) // DWMWCP_ROUND (Windows 11)
	if pDwmSetWindowAttribute(hwnd, 33, uintptr(unsafe.Pointer(&pref)), 4) != 0 {
		// Windows 10: clip to a rounded region instead
		w, h := int32(float32(W)*A.scale), int32(float32(H)*A.scale)
		rad := int32(16 * A.scale)
		rgn := pCreateRoundRectRgn(0, 0, uintptr(w+1), uintptr(h+1), uintptr(rad), uintptr(rad))
		pSetWindowRgn(hwnd, rgn, 1)
	}
	dark := int32(1)
	pDwmSetWindowAttribute(hwnd, 20, uintptr(unsafe.Pointer(&dark)), 4)
}

func main() {
	runtime.LockOSThread()

	// Uninstall: "Uninstall Reze.exe /uninstall" copies itself to %TEMP% first,
	// so the copy can delete the install folder (including the original exe).
	args := os.Args[1:]
	self, _ := os.Executable()
	if len(args) >= 1 && strings.EqualFold(args[0], "/uninstall") {
		dir := filepath.Dir(self)
		tmp := filepath.Join(os.TempDir(), "reze-uninstall.exe")
		if data, err := os.ReadFile(self); err == nil && os.WriteFile(tmp, data, 0o755) == nil {
			exec.Command(tmp, "/uninstall-in", dir).Start()
			return
		}
		args = []string{"/uninstall-in", dir}
	}
	if len(args) >= 2 && strings.EqualFold(args[0], "/uninstall-in") {
		A.uninstall = true
		A.dir = args[1]
		A.screen = sUninstallAsk
		defer func() {
			// remove this temporary copy once it has closed
			hidden(exec.Command("cmd.exe", "/c", "ping -n 3 127.0.0.1 >nul & del /f /q \""+self+"\"")).Start()
		}()
	} else {
		A.dir = defaultDir()
		if len(args) >= 1 && strings.EqualFold(args[0], "/update") {
			A.updating = true
			A.desktop = false // keep whatever desktop shortcut the player already has
		}
	}

	if pSetDpiCtx(^uintptr(3)) == 0 { // DPI_AWARENESS_CONTEXT_PER_MONITOR_AWARE_V2 = -4
		pSetProcessDPIAware()
	}
	var in struct {
		version  uint32
		cb       uintptr
		noThread int32
		noCodecs int32
	}
	in.version = 1
	var token uintptr
	gStartup(uintptr(unsafe.Pointer(&token)), uintptr(unsafe.Pointer(&in)), 0)

	A.fonts.hero = newFont(42, false, "Bahnschrift SemiBold Condensed", "Bahnschrift", "Segoe UI Semibold", "Segoe UI")
	A.fonts.title = newFont(30, false, "Bahnschrift SemiBold Condensed", "Bahnschrift", "Segoe UI Semibold", "Segoe UI")
	A.fonts.word = newFont(104, false, "Bahnschrift SemiBold Condensed", "Bahnschrift", "Segoe UI Semibold", "Segoe UI")
	A.fonts.body = newFont(15, false, "Segoe UI Variable Text", "Segoe UI")
	A.fonts.small = newFont(13, false, "Segoe UI Variable Text", "Segoe UI")
	A.fonts.btn = newFont(15, false, "Segoe UI Semibold", "Segoe UI")

	inst := pGetModuleHandleW(0)
	cursorArrow = pLoadCursorW(0, 32512)
	cursorHand = pLoadCursorW(0, 32649)
	icon := pLoadIconW(inst, 1)
	cls := wstr("RezeSetup")
	wc := wndClassEx{
		size: uint32(unsafe.Sizeof(wndClassEx{})), style: 0x20000 | 0x3, // drop shadow, redraw on size
		wndProc: syscall.NewCallback(wndProc), instance: inst, icon: icon, iconSm: icon,
		cursor: cursorArrow, className: cls,
	}
	pRegisterClassExW(uintptr(unsafe.Pointer(&wc)))

	// size for the monitor DPI
	A.scale = 1
	if hdc := pGetDC(0); hdc != 0 {
		A.scale = float32(pGetDeviceCaps(hdc, 88)) / 96 // LOGPIXELSX
		pReleaseDC(0, hdc)
	}
	if A.scale < 1 {
		A.scale = 1
	}
	w, h := int32(float32(W)*A.scale), int32(float32(H)*A.scale)
	sx := (int32(pGetSystemMetrics(0)) - w) / 2
	sy := (int32(pGetSystemMetrics(1)) - h) / 2
	title := "Reze Client Setup"
	if A.uninstall {
		title = "Remove Reze Client"
	}
	hwnd := pCreateWindowExW(0, uintptr(unsafe.Pointer(cls)), uintptr(unsafe.Pointer(wstr(title))),
		0x80000000|0x00020000|0x00080000, // WS_POPUP | WS_MINIMIZEBOX | WS_SYSMENU
		uintptr(sx), uintptr(sy), uintptr(w), uintptr(h), 0, 0, inst, 0)
	A.hwnd = hwnd
	if d := pGetDpiForWindow(hwnd); d != ^uintptr(0) && d != 0 {
		A.scale = float32(d) / 96
	}
	applyShape(hwnd)
	A.lastFrame = time.Now()
	pShowWindow(hwnd, 1)
	pUpdateWindow(hwnd)
	if A.updating {
		A.mu.Lock()
		A.start()
		A.mu.Unlock()
	}
	pSetTimer(hwnd, 1, 16, 0)

	var m msgT
	for {
		r := pGetMessageW(uintptr(unsafe.Pointer(&m)), 0, 0, 0)
		if r == 0 || r == ^uintptr(0) {
			break
		}
		pTranslateMessage(uintptr(unsafe.Pointer(&m)))
		pDispatchMessageW(uintptr(unsafe.Pointer(&m)))
	}
}
