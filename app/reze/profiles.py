"""Profiles: each has its own Minecraft version, game folder, mods, worlds and settings."""
import os
import re
import shutil
import time

from . import core

ICONS = ["spark", "cube", "sword", "pickaxe", "map", "star", "flame", "leaf"]


def _slug(name):
    base = re.sub(r"[^a-z0-9]+", "-", name.lower()).strip("-") or "profile"
    ids = {p["id"] for p in core.profiles()}
    if base not in ids:
        return base
    n = 2
    while f"{base}-{n}" in ids:
        n += 1
    return f"{base}-{n}"


def public(p):
    d = core.game_dir(p)
    mods_dir = os.path.join(d, "mods")
    try:
        count = sum(1 for f in os.listdir(mods_dir) if f.endswith(".jar"))
    except OSError:
        count = 0
    out = dict(p)
    out["mods"] = count
    out["active"] = p["id"] == core.active_profile()["id"]
    return out


def all_public():
    return [public(p) for p in core.profiles()]


def _save(ps):
    core.save_settings({"profiles": ps})


def get(pid):
    for p in core.profiles():
        if p["id"] == pid:
            return p
    raise ValueError("That profile doesn't exist any more.")


def select(pid):
    p = get(pid)
    core.save_settings({"profile": pid, "minecraft_version": p["version"]})
    return p


def create(name, version, pack=True, reze=True, icon="cube", loader="", source=""):
    name = (name or "").strip()[:40] or "New profile"
    ps = core.profiles()
    pid = _slug(name)
    p = {"id": pid, "name": name, "version": version, "dir": pid, "pack": bool(pack), "reze": bool(reze),
         "icon": icon if icon in ICONS else "cube", "loader": loader, "source": source,
         "last_played": 0, "created": time.time()}
    ps.append(p)
    _save(ps)
    core.game_dir(p)
    return p


def update(pid, changes):
    ps = core.profiles()
    allowed = {"name", "version", "pack", "reze", "icon", "loader", "last_played"}
    for p in ps:
        if p["id"] == pid:
            for k, v in changes.items():
                if k in allowed:
                    p[k] = v
            if "name" in changes:
                p["name"] = (str(changes["name"]).strip()[:40]) or p["name"]
            _save(ps)
            if p["id"] == core.active_profile()["id"] and "version" in changes:
                core.save_settings({"minecraft_version": p["version"]})
            return p
    raise ValueError("That profile doesn't exist any more.")


def duplicate(pid):
    src = get(pid)
    p = create(src["name"] + " copy", src["version"], src.get("pack", True), src.get("reze", True),
               src.get("icon", "cube"), src.get("loader", ""), src.get("source", ""))
    a, b = core.game_dir(src), core.game_dir(p)
    for item in os.listdir(a):
        if item in ("logs", "crash-reports"):
            continue
        s, d = os.path.join(a, item), os.path.join(b, item)
        if os.path.isdir(s):
            shutil.copytree(s, d, dirs_exist_ok=True)
        else:
            shutil.copy2(s, d)
    return p


def delete(pid):
    ps = core.profiles()
    if len(ps) <= 1:
        raise ValueError("You need at least one profile.")
    p = get(pid)
    folder = core.game_dir(p)
    ps = [x for x in ps if x["id"] != pid]
    _save(ps)
    if core.load_settings().get("profile") == pid:
        select(ps[0]["id"])
    # keep the folder in a trash folder for a while instead of erasing worlds outright
    trash = os.path.join(core.DATA_DIR, "deleted-profiles")
    os.makedirs(trash, exist_ok=True)
    try:
        shutil.move(folder, os.path.join(trash, f"{p['id']}-{int(time.time())}"))
    except OSError:
        pass
