"""Installing Fabric + Minecraft, signing in, and starting the game."""
import os
import subprocess
import sys
import threading
import time
import uuid

import minecraft_launcher_lib as mll

from . import core, mods, perf

REDIRECT_URI = f"http://localhost:{core.PORT}/auth/callback"


class State:
    """What the launcher is doing right now; the UI polls this."""

    def __init__(self):
        self.lock = threading.Lock()
        self.phase = "idle"      # idle | installing | running | error
        self.status = "Ready"
        self.progress = 0.0
        self.error = ""
        self.skipped = []
        self.process = None
        self.started_at = 0
        self.login = None        # pending Microsoft login data

    def snapshot(self):
        with self.lock:
            if self.process is not None and self.process.poll() is not None:
                code = self.process.returncode
                self.process = None
                if self.phase == "running":
                    self.phase = "idle"
                    self.status = "Ready" if code == 0 else f"The game closed with code {code}. See the log in Settings."
            return {"phase": self.phase, "status": self.status, "progress": round(self.progress, 4),
                    "error": self.error, "skipped": self.skipped}

    def set(self, **kw):
        with self.lock:
            for k, v in kw.items():
                setattr(self, k, v)


STATE = State()


# ---------- accounts ----------

def account_public():
    acc = core.load_account()
    if not acc:
        return None
    return {"name": acc["name"], "id": acc["id"], "type": acc["type"]}


def offline_login(name):
    name = "".join(c for c in name if c.isalnum() or c == "_")[:16]
    if len(name) < 3:
        raise ValueError("Use 3 to 16 letters, numbers or _.")
    acc = {"type": "offline", "name": name,
           "id": str(uuid.uuid3(uuid.NAMESPACE_OID, "OfflinePlayer:" + name)).replace("-", ""),
           "access_token": "0"}
    core.save_account(acc)
    return account_public()


def ms_login_url():
    cid = core.load_settings()["ms_client_id"].strip()
    if not cid:
        raise ValueError("Microsoft sign-in needs an Azure app ID. Add it in Settings, or play offline for now.")
    url, state, verifier = mll.microsoft_account.get_secure_login_data(cid, REDIRECT_URI)
    STATE.set(login={"state": state, "verifier": verifier, "client_id": cid})
    return url


def ms_finish(full_url):
    pending = STATE.login
    if not pending:
        raise ValueError("No sign-in was started.")
    code = mll.microsoft_account.parse_auth_code_url(full_url, pending["state"])
    data = mll.microsoft_account.complete_login(pending["client_id"], None, REDIRECT_URI, code, pending["verifier"])
    STATE.set(login=None)
    acc = {"type": "microsoft", "name": data["name"], "id": data["id"],
           "access_token": data["access_token"], "refresh_token": data["refresh_token"],
           "client_id": pending["client_id"], "saved": time.time()}
    core.save_account(acc)
    return account_public()


def _fresh_account():
    acc = core.load_account()
    if not acc:
        raise ValueError("Sign in first.")
    if acc["type"] == "microsoft" and acc.get("flow") == "device" and time.time() - acc.get("saved", 0) > 3600:
        from . import devicelogin
        return devicelogin.refresh(acc)
    if acc["type"] == "microsoft" and time.time() - acc.get("saved", 0) > 3600:
        data = mll.microsoft_account.complete_refresh(acc["client_id"], None, REDIRECT_URI, acc["refresh_token"])
        acc.update(name=data["name"], id=data["id"], access_token=data["access_token"],
                   refresh_token=data["refresh_token"], saved=time.time())
        core.save_account(acc)
    return acc


# ---------- versions ----------

_version_cache = {"t": 0, "list": []}


def release_versions():
    if time.time() - _version_cache["t"] > 600:
        try:
            fab = set(mll.mod_loader.get_mod_loader("fabric").get_minecraft_versions(True))
            rel = [v["id"] for v in mll.utils.get_version_list() if v["type"] == "release"]
            _version_cache["list"] = [v for v in rel if v in fab][:40]
            _version_cache["t"] = time.time()
        except Exception:
            pass
    return _version_cache["list"] or [core.load_settings()["minecraft_version"]]


# ---------- install + launch ----------

def _java_for(version_id):
    info = mll.runtime.get_version_runtime_information(version_id, core.MC_DIR)
    if info:
        path = mll.runtime.get_executable_path(info["name"], core.MC_DIR)
        if path:
            return path
    return "java"


def _install(mc_version):
    steps = {"max": 1}

    def set_status(s):
        STATE.set(status=s)

    def set_max(m):
        steps["max"] = max(1, m)

    def set_prog(p, lo, hi):
        STATE.set(progress=lo + (hi - lo) * min(1.0, p / steps["max"]))

    cb = lambda lo, hi: {"setStatus": set_status, "setMax": set_max,
                         "setProgress": lambda p: set_prog(p, lo, hi)}

    STATE.set(status=f"Getting Minecraft {mc_version}", progress=0.0)
    mll.install.install_minecraft_version(mc_version, core.MC_DIR, callback=cb(0.0, 0.55))
    java = _java_for(mc_version)

    fabric = mll.mod_loader.get_mod_loader("fabric")
    loader = core.active_profile().get("loader") or fabric.get_latest_loader_version(mc_version)
    version_id = fabric.get_installed_version(mc_version, loader)
    if not os.path.exists(os.path.join(core.MC_DIR, "versions", version_id, version_id + ".json")):
        STATE.set(status="Adding Fabric")
        fabric.install(mc_version, core.MC_DIR, loader_version=loader, callback=cb(0.55, 0.7), java=java)
    STATE.set(progress=0.7)

    settings = core.load_settings()
    profile = core.active_profile()
    game_dir = core.game_dir()
    _, skipped = mods.sync(mc_version, game_dir, settings["disabled_mods"],
                           status=set_status,
                           progress=lambda d, t: STATE.set(progress=0.7 + 0.28 * d / max(1, t)),
                           include_pack=profile.get("pack", True), include_reze=profile.get("reze", True))
    STATE.set(skipped=skipped)
    return version_id, game_dir, java


def _run():
    try:
        settings = core.load_settings()
        profile = core.active_profile()
        mc_version = profile["version"]
        acc = _fresh_account()
        STATE.set(phase="installing", error="", skipped=[])
        version_id, game_dir, java = _install(mc_version)
        if profile.get("pack", True):  # modpacks keep their own video settings
            perf.apply_preset(game_dir, settings["fps_preset"])
        from . import profiles as profiles_mod
        profiles_mod.update(profile["id"], {"last_played": time.time()})

        options = {
            "username": acc["name"], "uuid": acc["id"], "token": acc["access_token"],
            "executablePath": java.replace("java.exe", "javaw.exe") if sys.platform == "win32" else java,
            "jvmArguments": perf.jvm_args(settings["memory_mb"], settings["extra_jvm_args"], settings["gc"],
                                          os.path.join(core.DATA_DIR, "cache", version_id + ".jsa") if settings["fast_start"] else None),
            "launcherName": "RezeClient", "launcherVersion": core.APP_VERSION,
            "gameDirectory": game_dir,
        }
        if not os.path.exists(options["executablePath"]):
            options["executablePath"] = java
        if not settings["fullscreen"]:
            options.update(customResolution=True, resolutionWidth=str(settings["width"]),
                           resolutionHeight=str(settings["height"]))
        server = settings["join_server"].strip()
        if server:
            options["quickPlayMultiplayer"] = server
        cmd = mll.command.get_minecraft_command(version_id, core.MC_DIR, options)
        if settings["fullscreen"]:
            cmd.append("--fullscreen")

        STATE.set(status="Starting the game", progress=1.0)
        log = open(os.path.join(core.LOG_DIR, "latest-game.log"), "w", encoding="utf-8", errors="replace")
        os.makedirs(os.path.join(core.DATA_DIR, "cache"), exist_ok=True)
        flags = 0
        if sys.platform == "win32":
            flags = 0x08000000  # CREATE_NO_WINDOW
            if settings["high_priority"]:
                flags |= 0x00008000  # ABOVE_NORMAL_PRIORITY_CLASS
            if settings["fast_gpu"]:
                from . import winsys
                winsys.prefer_fast_gpu(options["executablePath"])
        proc = subprocess.Popen(cmd, cwd=game_dir, stdout=log, stderr=subprocess.STDOUT, creationflags=flags)
        STATE.set(process=proc, phase="running", status="Playing", started_at=time.time())
    except Exception as e:  # shown to the player as-is
        msg = str(e) or e.__class__.__name__
        with open(os.path.join(core.LOG_DIR, "launcher-error.log"), "a", encoding="utf-8") as f:
            import traceback
            f.write(time.ctime() + "\n" + traceback.format_exc() + "\n")
        STATE.set(phase="error", status="Could not start", error=msg, progress=0.0)


def play():
    snap = STATE.snapshot()
    if snap["phase"] in ("installing", "running"):
        return False
    threading.Thread(target=_run, daemon=True).start()
    return True


def stop():
    p = STATE.process
    if p and p.poll() is None:
        p.terminate()


def repair():
    """Delete the downloaded version files so the next Play downloads them again."""
    import shutil
    mc_version = core.active_profile()["version"]
    for name in os.listdir(os.path.join(core.MC_DIR, "versions")) if os.path.isdir(os.path.join(core.MC_DIR, "versions")) else []:
        if name == mc_version or name.endswith("-" + mc_version):
            shutil.rmtree(os.path.join(core.MC_DIR, "versions", name), ignore_errors=True)
    lock = os.path.join(core.game_dir(), "mods", mods.LOCK_NAME)
    try:
        os.remove(lock)
    except OSError:
        pass
