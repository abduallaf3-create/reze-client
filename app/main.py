"""Reze Client launcher entry point.

Starts the local server and opens the launcher in its own app window
(Microsoft Edge app mode, which every Windows 10/11 PC has)."""
import os
import shutil
import subprocess
import sys
import time
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))

from reze import core, game, server, updater  # noqa: E402

URL = f"http://127.0.0.1:{core.PORT}/"


def already_running():
    try:
        urllib.request.urlopen(URL + "api/game", timeout=1)
        return True
    except Exception:
        return False


def find_edge():
    if os.name != "nt":
        return shutil.which("chromium") or shutil.which("google-chrome")
    for base in (os.environ.get("ProgramFiles(x86)"), os.environ.get("ProgramFiles"), os.environ.get("LOCALAPPDATA")):
        if base:
            p = os.path.join(base, "Microsoft", "Edge", "Application", "msedge.exe")
            if os.path.exists(p):
                return p
    return None


def open_window():
    edge = find_edge()
    if edge:
        profile = os.path.join(core.DATA_DIR, "window")
        subprocess.Popen([edge, f"--app={URL}", f"--user-data-dir={profile}",
                          "--window-size=1180,740", "--no-first-run", "--no-default-browser-check",
                          "--disable-features=Translate", "--lang=en-US"])
    else:
        import webbrowser
        webbrowser.open(URL)


def main():
    core.ensure_dirs()
    if already_running():
        open_window()
        return
    server.serve()
    updater.check_in_background()
    open_window()
    # Keep running while the window is open (it pings every few seconds)
    # or while the game is still running.
    server.LAST_PING["t"] = time.time() + 20  # grace period while the window opens
    while True:
        time.sleep(3)
        snap = game.STATE.snapshot()
        busy = snap["phase"] in ("installing", "running")
        if not busy and time.time() - server.LAST_PING["t"] > 12:
            break


if __name__ == "__main__":
    main()
