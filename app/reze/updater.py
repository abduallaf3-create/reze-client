"""Updates from GitHub Releases: find a newer version, download its installer,
check its SHA-256, and run it in update mode (it reopens Reze when done)."""
import hashlib
import os
import subprocess
import sys
import tempfile
import threading
import time

import requests

from . import core

ASSET = "Reze-Client-Setup.exe"
_lock = threading.Lock()
_state = {"phase": "idle"}  # idle | checking | none | available | downloading | ready | error


def _ver(v):
    out = []
    for part in v.lstrip("vV").split("."):
        num = "".join(c for c in part if c.isdigit())
        out.append(int(num) if num else 0)
    return tuple(out + [0] * (3 - len(out)))


def status():
    with _lock:
        s = dict(_state)
    s["current"] = core.APP_VERSION
    return s


def _set(**kw):
    with _lock:
        _state.clear()
        _state.update(kw)


def check():
    _set(phase="checking")
    try:
        r = requests.get(f"https://api.github.com/repos/{core.UPDATE_REPO}/releases/latest",
                         headers={"Accept": "application/vnd.github+json", "User-Agent": "RezeClient"}, timeout=15)
        if r.status_code == 404:
            _set(phase="none")
            return status()
        r.raise_for_status()
        rel = r.json()
        tag = rel.get("tag_name", "")
        asset = next((a for a in rel.get("assets", []) if a.get("name") == ASSET), None)
        if not asset or _ver(tag) <= _ver(core.APP_VERSION):
            _set(phase="none", latest=tag.lstrip("v"))
            return status()
        digest = (asset.get("digest") or "").removeprefix("sha256:")
        if not digest:  # fall back to a SHA256SUMS file in the release
            sums = next((a for a in rel.get("assets", []) if a.get("name") == "SHA256SUMS"), None)
            if sums:
                txt = requests.get(sums["browser_download_url"], timeout=15).text
                for line in txt.splitlines():
                    if line.strip().endswith(ASSET):
                        digest = line.split()[0]
        _set(phase="available", latest=tag.lstrip("v"), url=asset["browser_download_url"],
             size=asset.get("size", 0), sha256=digest.lower(), notes=(rel.get("body") or "")[:2000])
    except Exception as e:
        _set(phase="error", error=f"Couldn't check for updates ({e.__class__.__name__}).")
    return status()


def _download_and_run(info):
    try:
        path = os.path.join(tempfile.gettempdir(), f"Reze-Client-Setup-{info['latest']}.exe")
        h = hashlib.sha256()
        with requests.get(info["url"], stream=True, timeout=60, headers={"User-Agent": "RezeClient"}) as r:
            r.raise_for_status()
            total = int(r.headers.get("Content-Length") or info.get("size") or 0)
            got = 0
            with open(path, "wb") as f:
                for chunk in r.iter_content(256 * 1024):
                    f.write(chunk)
                    h.update(chunk)
                    got += len(chunk)
                    with _lock:
                        _state["progress"] = got / total if total else 0
        if not info.get("sha256"):
            raise ValueError("the release has no checksum, so it can't be checked")
        if h.hexdigest() != info["sha256"]:
            os.remove(path)
            raise ValueError("the download didn't match its checksum")
        with _lock:
            _state["phase"] = "ready"
        if sys.platform == "win32":
            subprocess.Popen([path, "/update"], creationflags=0x00000008 | 0x00000200)  # detached, new group
        time.sleep(1.5)
        os._exit(0)  # let the installer replace our files
    except Exception as e:
        _set(phase="error", error=f"Update failed: {e}")


def install():
    info = status()
    if info.get("phase") != "available":
        raise ValueError("No update to install.")
    data = {k: v for k, v in info.items() if k not in ("current", "phase", "progress")}
    data.update(phase="downloading", progress=0)
    _set(**data)
    threading.Thread(target=_download_and_run, args=(info,), daemon=True).start()
    return status()


def check_in_background():
    if core.load_settings().get("auto_update", True):
        threading.Thread(target=check, daemon=True).start()
