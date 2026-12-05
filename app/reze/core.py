"""Paths, settings and small helpers shared by the whole launcher."""
import json
import os
import sys
import threading

APP_NAME = "Reze Client"
APP_VERSION = "1.0.0"
PORT = 47321  # fixed so the Microsoft login redirect URI stays the same

if sys.platform == "win32":
    DATA_DIR = os.path.join(os.environ.get("APPDATA", os.path.expanduser("~")), ".reze")
else:
    DATA_DIR = os.path.join(os.path.expanduser("~"), ".reze")

MC_DIR = os.path.join(DATA_DIR, "minecraft")      # shared libraries, assets, versions, java
PROFILES_DIR = os.path.join(DATA_DIR, "profiles")  # one game folder per Minecraft version
CONFIG_FILE = os.path.join(DATA_DIR, "settings.json")
ACCOUNT_FILE = os.path.join(DATA_DIR, "account.json")
LOG_DIR = os.path.join(DATA_DIR, "logs")

DEFAULTS = {
    "minecraft_version": "1.21.11",
    "memory_mb": 4096,
    "theme": "fuse",
    "fps_preset": "balanced",
    "close_on_play": False,
    "join_server": "",
    "fullscreen": False,
    "width": 1280,
    "height": 720,
    "extra_jvm_args": "",
    "disabled_mods": [],
    # Azure app (client) ID used for Microsoft sign-in. Register one at
    # portal.azure.com and add http://localhost:47321/auth/callback as a
    # "Mobile and desktop" redirect URI. New apps also need Minecraft API
    # access approved by Mojang (https://aka.ms/mce-reviewappid).
    "ms_client_id": "",
}

_lock = threading.Lock()


def ensure_dirs():
    for d in (DATA_DIR, MC_DIR, PROFILES_DIR, LOG_DIR):
        os.makedirs(d, exist_ok=True)


def _read_json(path, fallback):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return fallback


def _write_json(path, data):
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
    os.replace(tmp, path)


def load_settings():
    with _lock:
        data = dict(DEFAULTS)
        data.update(_read_json(CONFIG_FILE, {}))
        return data


def save_settings(changes):
    with _lock:
        data = dict(DEFAULTS)
        data.update(_read_json(CONFIG_FILE, {}))
        for k, v in changes.items():
            if k in DEFAULTS:
                data[k] = v
        _write_json(CONFIG_FILE, data)
        return data


def load_account():
    return _read_json(ACCOUNT_FILE, None)


def save_account(acc):
    with _lock:
        if acc is None:
            try:
                os.remove(ACCOUNT_FILE)
            except OSError:
                pass
        else:
            _write_json(ACCOUNT_FILE, acc)


def profile_dir(mc_version):
    d = os.path.join(PROFILES_DIR, mc_version)
    os.makedirs(os.path.join(d, "mods"), exist_ok=True)
    return d


def total_memory_mb():
    """Physical RAM in MB, used to cap the memory slider."""
    try:
        if sys.platform == "win32":
            import ctypes

            class MEMSTAT(ctypes.Structure):
                _fields_ = [("dwLength", ctypes.c_ulong), ("dwMemoryLoad", ctypes.c_ulong),
                            ("ullTotalPhys", ctypes.c_ulonglong), ("ullAvailPhys", ctypes.c_ulonglong),
                            ("ullTotalPageFile", ctypes.c_ulonglong), ("ullAvailPageFile", ctypes.c_ulonglong),
                            ("ullTotalVirtual", ctypes.c_ulonglong), ("ullAvailVirtual", ctypes.c_ulonglong),
                            ("sullAvailExtendedVirtual", ctypes.c_ulonglong)]
            m = MEMSTAT()
            m.dwLength = ctypes.sizeof(MEMSTAT)
            ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m))
            return int(m.ullTotalPhys // (1024 * 1024))
        return int(os.sysconf("SC_PAGE_SIZE") * os.sysconf("SC_PHYS_PAGES") // (1024 * 1024))
    except Exception:
        return 8192
