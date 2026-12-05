"""Small Windows settings: start with Windows, and run Java on the fast graphics card."""
import os
import sys

from . import core

RUN_KEY = r"Software\Microsoft\Windows\CurrentVersion\Run"
GPU_KEY = r"Software\Microsoft\DirectX\UserGpuPreferences"


def _winreg():
    if sys.platform != "win32":
        return None
    import winreg
    return winreg


def set_start_with_windows(on):
    reg = _winreg()
    if not reg:
        return
    exe = os.path.join(core.INSTALL_DIR, "Reze Client.exe")
    with reg.CreateKey(reg.HKEY_CURRENT_USER, RUN_KEY) as k:
        if on and os.path.exists(exe):
            reg.SetValueEx(k, "Reze Client", 0, reg.REG_SZ, f'"{exe}"')
        else:
            try:
                reg.DeleteValue(k, "Reze Client")
            except OSError:
                pass


def prefer_fast_gpu(java_path):
    """Same as Windows Settings > Display > Graphics > High performance, for this Java."""
    reg = _winreg()
    if not reg or not java_path:
        return
    try:
        with reg.CreateKey(reg.HKEY_CURRENT_USER, GPU_KEY) as k:
            for exe in {java_path, java_path.replace("java.exe", "javaw.exe")}:
                reg.SetValueEx(k, exe, 0, reg.REG_SZ, "GpuPreference=2;")
    except OSError:
        pass
