//go:build windows

package main

import (
	"math"
	"syscall"
	"unsafe"
)

var (
	user32   = syscall.NewLazyDLL("user32.dll")
	gdi32    = syscall.NewLazyDLL("gdi32.dll")
	gdiplus  = syscall.NewLazyDLL("gdiplus.dll")
	kernel32 = syscall.NewLazyDLL("kernel32.dll")
	dwmapi   = syscall.NewLazyDLL("dwmapi.dll")
	shell32  = syscall.NewLazyDLL("shell32.dll")
	ole32    = syscall.NewLazyDLL("ole32.dll")
	advapi32 = syscall.NewLazyDLL("advapi32.dll")
)

func proc(dll *syscall.LazyDLL, name string) func(a ...uintptr) uintptr {
	p := dll.NewProc(name)
	return func(a ...uintptr) uintptr {
		if p.Find() != nil {
			return ^uintptr(0)
		}
		r, _, _ := p.Call(a...)
		return r
	}
}

var (
	pRegisterClassExW   = proc(user32, "RegisterClassExW")
	pCreateWindowExW    = proc(user32, "CreateWindowExW")
	pDefWindowProcW     = proc(user32, "DefWindowProcW")
	pGetMessageW        = proc(user32, "GetMessageW")
	pTranslateMessage   = proc(user32, "TranslateMessage")
	pDispatchMessageW   = proc(user32, "DispatchMessageW")
	pPostQuitMessage    = proc(user32, "PostQuitMessage")
	pShowWindow         = proc(user32, "ShowWindow")
	pUpdateWindow       = proc(user32, "UpdateWindow")
	pInvalidateRect     = proc(user32, "InvalidateRect")
	pBeginPaint         = proc(user32, "BeginPaint")
	pEndPaint           = proc(user32, "EndPaint")
	pSetTimer           = proc(user32, "SetTimer")
	pLoadCursorW        = proc(user32, "LoadCursorW")
	pLoadIconW          = proc(user32, "LoadIconW")
	pSetCursor          = proc(user32, "SetCursor")
	pGetSystemMetrics   = proc(user32, "GetSystemMetrics")
	pDestroyWindow      = proc(user32, "DestroyWindow")
	pPostMessageW       = proc(user32, "PostMessageW")
	pGetDpiForWindow    = proc(user32, "GetDpiForWindow")
	pSetDpiCtx          = proc(user32, "SetProcessDpiAwarenessContext")
	pSetProcessDPIAware = proc(user32, "SetProcessDPIAware")
	pGetDC              = proc(user32, "GetDC")
	pReleaseDC          = proc(user32, "ReleaseDC")
	pMessageBoxW        = proc(user32, "MessageBoxW")
	pSetWindowRgn       = proc(user32, "SetWindowRgn")
	pTrackMouseEvent    = proc(user32, "TrackMouseEvent")
	pGetCursorPos       = proc(user32, "GetCursorPos")
	pScreenToClient     = proc(user32, "ScreenToClient")
	pSetWindowPos       = proc(user32, "SetWindowPos")
	pGetDeviceCaps      = proc(gdi32, "GetDeviceCaps")

	pCreateCompatibleDC     = proc(gdi32, "CreateCompatibleDC")
	pCreateCompatibleBitmap = proc(gdi32, "CreateCompatibleBitmap")
	pSelectObject           = proc(gdi32, "SelectObject")
	pDeleteObject           = proc(gdi32, "DeleteObject")
	pDeleteDC               = proc(gdi32, "DeleteDC")
	pBitBlt                 = proc(gdi32, "BitBlt")
	pCreateRoundRectRgn     = proc(gdi32, "CreateRoundRectRgn")

	pGetModuleHandleW = proc(kernel32, "GetModuleHandleW")

	pDwmSetWindowAttribute = proc(dwmapi, "DwmSetWindowAttribute")

	pSHBrowseForFolderW    = proc(shell32, "SHBrowseForFolderW")
	pSHGetPathFromIDListW  = proc(shell32, "SHGetPathFromIDListW")
	pCoInitializeEx        = proc(ole32, "CoInitializeEx")
	pCoTaskMemFree         = proc(ole32, "CoTaskMemFree")

	pRegCreateKeyExW = proc(advapi32, "RegCreateKeyExW")
	pRegSetValueExW  = proc(advapi32, "RegSetValueExW")
	pRegCloseKey     = proc(advapi32, "RegCloseKey")
	pRegDeleteKeyW   = proc(advapi32, "RegDeleteKeyW")
	pRegOpenKeyExW   = proc(advapi32, "RegOpenKeyExW")
	pRegQueryValueExW = proc(advapi32, "RegQueryValueExW")
)

// GDI+ flat API
var (
	gStartup               = proc(gdiplus, "GdiplusStartup")
	gCreateFromHDC         = proc(gdiplus, "GdipCreateFromHDC")
	gDeleteGraphics        = proc(gdiplus, "GdipDeleteGraphics")
	gSetSmoothingMode      = proc(gdiplus, "GdipSetSmoothingMode")
	gSetTextRenderingHint  = proc(gdiplus, "GdipSetTextRenderingHint")
	gSetPixelOffsetMode    = proc(gdiplus, "GdipSetPixelOffsetMode")
	gScaleWorldTransform   = proc(gdiplus, "GdipScaleWorldTransform")
	gCreateSolidFill       = proc(gdiplus, "GdipCreateSolidFill")
	gCreateLineBrush       = proc(gdiplus, "GdipCreateLineBrush")
	gDeleteBrush           = proc(gdiplus, "GdipDeleteBrush")
	gCreatePath            = proc(gdiplus, "GdipCreatePath")
	gDeletePath            = proc(gdiplus, "GdipDeletePath")
	gAddPathArc            = proc(gdiplus, "GdipAddPathArc")
	gAddPathEllipse        = proc(gdiplus, "GdipAddPathEllipse")
	gClosePathFigure       = proc(gdiplus, "GdipClosePathFigure")
	gFillPath              = proc(gdiplus, "GdipFillPath")
	gDrawPath              = proc(gdiplus, "GdipDrawPath")
	gCreatePen1            = proc(gdiplus, "GdipCreatePen1")
	gDeletePen             = proc(gdiplus, "GdipDeletePen")
	gSetPenLineCap         = proc(gdiplus, "GdipSetPenLineCap197819")
	gDrawLine              = proc(gdiplus, "GdipDrawLine")
	gDrawEllipse           = proc(gdiplus, "GdipDrawEllipse")
	gFillEllipse           = proc(gdiplus, "GdipFillEllipse")
	gFillRectangle         = proc(gdiplus, "GdipFillRectangle")
	gCreatePathGradientFromPath = proc(gdiplus, "GdipCreatePathGradientFromPath")
	gSetPathGradientCenterColor = proc(gdiplus, "GdipSetPathGradientCenterColor")
	gSetPathGradientSurroundColorsWithCount = proc(gdiplus, "GdipSetPathGradientSurroundColorsWithCount")
	gCreateFontFamilyFromName = proc(gdiplus, "GdipCreateFontFamilyFromName")
	gDeleteFontFamily      = proc(gdiplus, "GdipDeleteFontFamily")
	gCreateFont            = proc(gdiplus, "GdipCreateFont")
	gDeleteFont            = proc(gdiplus, "GdipDeleteFont")
	gCreateStringFormat    = proc(gdiplus, "GdipCreateStringFormat")
	gDeleteStringFormat    = proc(gdiplus, "GdipDeleteStringFormat")
	gSetStringFormatAlign  = proc(gdiplus, "GdipSetStringFormatAlign")
	gSetStringFormatLineAlign = proc(gdiplus, "GdipSetStringFormatLineAlign")
	gSetStringFormatFlags  = proc(gdiplus, "GdipSetStringFormatFlags")
	gSetStringFormatTrimming = proc(gdiplus, "GdipSetStringFormatTrimming")
	gDrawString            = proc(gdiplus, "GdipDrawString")
	gMeasureString         = proc(gdiplus, "GdipMeasureString")
	gSetClipPath           = proc(gdiplus, "GdipSetClipPath")
	gResetClip             = proc(gdiplus, "GdipResetClip")
)

func f(x float32) uintptr { return uintptr(math.Float32bits(x)) }

func wstr(s string) *uint16 {
	p, _ := syscall.UTF16PtrFromString(s)
	return p
}

type rectF struct{ X, Y, W, H float32 }
type pointF struct{ X, Y float32 }

// ---------- a tiny painter over GDI+ ----------

type painter struct {
	g uintptr
}

func argb(a uint8, c uint32) uint32 { return uint32(a)<<24 | (c & 0xFFFFFF) }

func (p *painter) solid(color uint32) uintptr {
	var b uintptr
	gCreateSolidFill(uintptr(color), uintptr(unsafe.Pointer(&b)))
	return b
}

func (p *painter) linear(x1, y1, x2, y2 float32, c1, c2 uint32) uintptr {
	var b uintptr
	a := pointF{x1, y1}
	z := pointF{x2, y2}
	gCreateLineBrush(uintptr(unsafe.Pointer(&a)), uintptr(unsafe.Pointer(&z)), uintptr(c1), uintptr(c2), 0, uintptr(unsafe.Pointer(&b)))
	return b
}

func roundPath(x, y, w, h, r float32) uintptr {
	var path uintptr
	gCreatePath(0, uintptr(unsafe.Pointer(&path)))
	if r <= 0.5 {
		r = 0.5
	}
	d := r * 2
	gAddPathArc(path, f(x), f(y), f(d), f(d), f(180), f(90))
	gAddPathArc(path, f(x+w-d), f(y), f(d), f(d), f(270), f(90))
	gAddPathArc(path, f(x+w-d), f(y+h-d), f(d), f(d), f(0), f(90))
	gAddPathArc(path, f(x), f(y+h-d), f(d), f(d), f(90), f(90))
	gClosePathFigure(path)
	return path
}

func (p *painter) fillRound(brush uintptr, x, y, w, h, r float32) {
	path := roundPath(x, y, w, h, r)
	gFillPath(p.g, brush, path)
	gDeletePath(path)
}

func (p *painter) strokeRound(color uint32, width, x, y, w, h, r float32) {
	path := roundPath(x, y, w, h, r)
	pen := p.pen(color, width)
	gDrawPath(p.g, pen, path)
	gDeletePen(pen)
	gDeletePath(path)
}

func (p *painter) fillRoundColor(color uint32, x, y, w, h, r float32) {
	b := p.solid(color)
	p.fillRound(b, x, y, w, h, r)
	gDeleteBrush(b)
}

func (p *painter) rect(color uint32, x, y, w, h float32) {
	b := p.solid(color)
	gFillRectangle(p.g, b, f(x), f(y), f(w), f(h))
	gDeleteBrush(b)
}

func (p *painter) pen(color uint32, width float32) uintptr {
	var pen uintptr
	gCreatePen1(uintptr(color), f(width), 0, uintptr(unsafe.Pointer(&pen)))
	gSetPenLineCap(pen, 2, 2, 2) // round caps
	return pen
}

func (p *painter) line(color uint32, width, x1, y1, x2, y2 float32) {
	pen := p.pen(color, width)
	gDrawLine(p.g, pen, f(x1), f(y1), f(x2), f(y2))
	gDeletePen(pen)
}

func (p *painter) circle(color uint32, cx, cy, r float32) {
	b := p.solid(color)
	gFillEllipse(p.g, b, f(cx-r), f(cy-r), f(r*2), f(r*2))
	gDeleteBrush(b)
}

func (p *painter) ring(color uint32, width, cx, cy, r float32) {
	pen := p.pen(color, width)
	gDrawEllipse(p.g, pen, f(cx-r), f(cy-r), f(r*2), f(r*2))
	gDeletePen(pen)
}

// glow: a soft radial blob, center colour fading to transparent.
func (p *painter) glow(cx, cy, r float32, center uint32) {
	var path, brush uintptr
	gCreatePath(0, uintptr(unsafe.Pointer(&path)))
	gAddPathEllipse(path, f(cx-r), f(cy-r), f(r*2), f(r*2))
	gCreatePathGradientFromPath(path, uintptr(unsafe.Pointer(&brush)))
	gSetPathGradientCenterColor(brush, uintptr(center))
	edge := center & 0x00FFFFFF
	n := int32(1)
	gSetPathGradientSurroundColorsWithCount(brush, uintptr(unsafe.Pointer(&edge)), uintptr(unsafe.Pointer(&n)))
	gFillPath(p.g, brush, path)
	gDeleteBrush(brush)
	gDeletePath(path)
}

func (p *painter) clipRound(x, y, w, h, r float32) {
	path := roundPath(x, y, w, h, r)
	gSetClipPath(p.g, path, 0)
	gDeletePath(path)
}

func (p *painter) unclip() { gResetClip(p.g) }

// ---------- text ----------

type font struct{ h uintptr }

var familyCache = map[string]uintptr{}

func family(names ...string) uintptr {
	for _, n := range names {
		if fam, ok := familyCache[n]; ok {
			return fam
		}
		var fam uintptr
		if gCreateFontFamilyFromName(uintptr(unsafe.Pointer(wstr(n))), 0, uintptr(unsafe.Pointer(&fam))) == 0 && fam != 0 {
			familyCache[n] = fam
			return fam
		}
	}
	return 0
}

func newFont(size float32, bold bool, names ...string) font {
	fam := family(names...)
	var fnt uintptr
	style := uintptr(0)
	if bold {
		style = 1
	}
	gCreateFont(fam, f(size), style, 2 /*UnitPixel*/, uintptr(unsafe.Pointer(&fnt)))
	return font{fnt}
}

const (
	alignNear   = 0
	alignCenter = 1
	alignFar    = 2
)

// text draws s inside the box. wrap=false keeps it on one line with "…" at the end if it is too long.
func (p *painter) text(s string, fnt font, color uint32, x, y, w, h float32, align, valign int, wrap bool) {
	var fmtp uintptr
	gCreateStringFormat(0, 0, uintptr(unsafe.Pointer(&fmtp)))
	gSetStringFormatAlign(fmtp, uintptr(align))
	gSetStringFormatLineAlign(fmtp, uintptr(valign))
	if !wrap {
		gSetStringFormatFlags(fmtp, 0x1000|0x4000) // NoWrap | NoClip
	}
	gSetStringFormatTrimming(fmtp, 3) // EllipsisCharacter
	b := p.solid(color)
	r := rectF{x, y, w, h}
	u, _ := syscall.UTF16FromString(s)
	gDrawString(p.g, uintptr(unsafe.Pointer(&u[0])), ^uintptr(0), fnt.h, uintptr(unsafe.Pointer(&r)), fmtp, b)
	gDeleteBrush(b)
	gDeleteStringFormat(fmtp)
}

func (p *painter) measure(s string, fnt font) float32 {
	var fmtp uintptr
	gCreateStringFormat(0, 0, uintptr(unsafe.Pointer(&fmtp)))
	gSetStringFormatFlags(fmtp, 0x1000)
	layout := rectF{0, 0, 10000, 1000}
	var out rectF
	u, _ := syscall.UTF16FromString(s)
	gMeasureString(p.g, uintptr(unsafe.Pointer(&u[0])), ^uintptr(0), fnt.h, uintptr(unsafe.Pointer(&layout)), fmtp, uintptr(unsafe.Pointer(&out)), 0, 0)
	gDeleteStringFormat(fmtp)
	return out.W
}

// ---------- registry ----------

const hkcu = 0x80000001

func regSet(sub string, strs map[string]string, dwords map[string]uint32) {
	var key uintptr
	if pRegCreateKeyExW(hkcu, uintptr(unsafe.Pointer(wstr(sub))), 0, 0, 0, 0x20006, 0, uintptr(unsafe.Pointer(&key)), 0) != 0 {
		return
	}
	defer pRegCloseKey(key)
	for k, v := range strs {
		u, _ := syscall.UTF16FromString(v)
		pRegSetValueExW(key, uintptr(unsafe.Pointer(wstr(k))), 0, 1, uintptr(unsafe.Pointer(&u[0])), uintptr(len(u)*2))
	}
	for k, v := range dwords {
		val := v
		pRegSetValueExW(key, uintptr(unsafe.Pointer(wstr(k))), 0, 4, uintptr(unsafe.Pointer(&val)), 4)
	}
}

func regGet(sub, name string) string {
	var key uintptr
	if pRegOpenKeyExW(hkcu, uintptr(unsafe.Pointer(wstr(sub))), 0, 0x20019, uintptr(unsafe.Pointer(&key))) != 0 {
		return ""
	}
	defer pRegCloseKey(key)
	buf := make([]uint16, 1024)
	size := uint32(len(buf) * 2)
	var typ uint32
	if pRegQueryValueExW(key, uintptr(unsafe.Pointer(wstr(name))), 0, uintptr(unsafe.Pointer(&typ)), uintptr(unsafe.Pointer(&buf[0])), uintptr(unsafe.Pointer(&size))) != 0 {
		return ""
	}
	return syscall.UTF16ToString(buf)
}

func regDelete(sub string) { pRegDeleteKeyW(hkcu, uintptr(unsafe.Pointer(wstr(sub)))) }

// ---------- folder picker ----------

type browseInfo struct {
	owner       uintptr
	root        uintptr
	displayName *uint16
	title       *uint16
	flags       uint32
	fn          uintptr
	lparam      uintptr
	image       int32
}

func pickFolder(owner uintptr, title string) string {
	pCoInitializeEx(0, 2) // apartment threaded
	name := make([]uint16, 260)
	bi := browseInfo{owner: owner, displayName: &name[0], title: wstr(title), flags: 0x1 | 0x40 | 0x200}
	pidl := pSHBrowseForFolderW(uintptr(unsafe.Pointer(&bi)))
	if pidl == 0 {
		return ""
	}
	defer pCoTaskMemFree(pidl)
	buf := make([]uint16, 1024)
	if pSHGetPathFromIDListW(pidl, uintptr(unsafe.Pointer(&buf[0]))) == 0 {
		return ""
	}
	return syscall.UTF16ToString(buf)
}

func messageBox(owner uintptr, text, title string, flags uintptr) uintptr {
	return pMessageBoxW(owner, uintptr(unsafe.Pointer(wstr(text))), uintptr(unsafe.Pointer(wstr(title))), flags)
}
