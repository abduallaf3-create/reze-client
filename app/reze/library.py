"""Your own mods: what's in the mods folder, turning mods on/off, and finding and
installing mods from Modrinth (with the mods they need)."""
import json
import os
import urllib.parse

import requests

from . import core, mods

API = mods.API
HEADERS = mods.HEADERS
USER_LOCK = ".reze-user-mods.json"


def _mods_dir():
    return os.path.join(core.profile_dir(core.load_settings()["minecraft_version"]), "mods")


def _read(path, fallback):
    try:
        with open(path, "r", encoding="utf-8") as f:
            return json.load(f)
    except (OSError, ValueError):
        return fallback


def _write(path, data):
    with open(path + ".tmp", "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
    os.replace(path + ".tmp", path)


def installed():
    """Every jar in the mods folder, with where it came from."""
    d = _mods_dir()
    pack = _read(os.path.join(d, mods.LOCK_NAME), {})
    user = _read(os.path.join(d, USER_LOCK), {})
    pack_files = {e["file"]: e.get("name") for k, e in pack.items() if not k.startswith("_")}
    user_files = {e["file"]: e for e in user.values()}
    out = []
    for name in sorted(os.listdir(d), key=str.lower):
        if not (name.endswith(".jar") or name.endswith(".jar.disabled")):
            continue
        on = name.endswith(".jar")
        base = name if on else name[: -len(".disabled")]
        if base == mods.REZE_JAR:
            src, title, icon = "reze", "Reze Client", None
        elif base in pack_files:
            src, title, icon = "pack", pack_files[base] or base, None
        elif base in user_files:
            e = user_files[base]
            src, title, icon = "modrinth", e.get("title") or base, e.get("icon")
        else:
            src, title, icon = "file", base[:-4], None
        size = os.path.getsize(os.path.join(d, name))
        out.append({"file": base, "title": title, "on": on, "source": src, "icon": icon, "size": size})
    return out


def set_enabled(file, on):
    d = _mods_dir()
    file = os.path.basename(file)
    a, b = os.path.join(d, file), os.path.join(d, file + ".disabled")
    if on and os.path.exists(b):
        os.replace(b, a)
    elif not on and os.path.exists(a):
        os.replace(a, b)


def delete(file):
    d = _mods_dir()
    file = os.path.basename(file)
    for p in (os.path.join(d, file), os.path.join(d, file + ".disabled")):
        if os.path.exists(p):
            os.remove(p)
    lock_path = os.path.join(d, USER_LOCK)
    lock = _read(lock_path, {})
    lock = {k: v for k, v in lock.items() if v.get("file") != file}
    _write(lock_path, lock)


def search(query, offset=0, sort="relevance"):
    mc = core.load_settings()["minecraft_version"]
    facets = [["project_type:mod"], ["categories:fabric"], [f"versions:{mc}"]]
    q = {"query": query, "facets": json.dumps(facets), "limit": 20, "offset": int(offset),
         "index": sort if sort in ("relevance", "downloads", "follows", "newest", "updated") else "relevance"}
    r = requests.get(f"{API}/search?" + urllib.parse.urlencode(q), headers=HEADERS, timeout=20)
    r.raise_for_status()
    data = r.json()
    have = {m["file"] for m in installed()}
    user = _read(os.path.join(_mods_dir(), USER_LOCK), {})
    pack = _read(os.path.join(_mods_dir(), mods.LOCK_NAME), {})
    have_ids = set(user) | {k for k in pack if not k.startswith("_")}
    hits = []
    for h in data.get("hits", []):
        hits.append({
            "id": h["project_id"], "slug": h.get("slug"), "title": h.get("title"),
            "desc": h.get("description"), "icon": h.get("icon_url"), "downloads": h.get("downloads", 0),
            "author": h.get("author"), "categories": [c for c in h.get("categories", []) if c not in ("fabric", "forge", "quilt", "neoforge")][:3],
            "installed": h["project_id"] in have_ids or h.get("slug") in have_ids,
        })
    return {"hits": hits, "total": data.get("total_hits", 0), "mc": mc}


def install(project_id):
    """Install a mod and the mods it needs. Returns names added."""
    mc = core.load_settings()["minecraft_version"]
    d = _mods_dir()
    lock_path = os.path.join(d, USER_LOCK)
    lock = _read(lock_path, {})
    pack = _read(os.path.join(d, mods.LOCK_NAME), {})
    pack_ids = {k for k in pack if not k.startswith("_")}
    added, queue, seen = [], [project_id], set()
    while queue:
        pid = queue.pop(0)
        if pid in seen or pid in lock or pid in pack_ids:
            continue
        seen.add(pid)
        version = mods._pick(mods._versions(pid, mc))
        if version is None:
            if pid == project_id:
                raise ValueError(f"This mod has no Fabric build for Minecraft {mc} yet.")
            continue
        real_id = version.get("project_id", pid)
        if real_id in lock or real_id in pack_ids:
            continue
        f = mods._primary_file(version)
        if not f:
            continue
        info = requests.get(f"{API}/project/{real_id}", headers=HEADERS, timeout=20).json()
        r = requests.get(f["url"], headers=HEADERS, timeout=120)
        r.raise_for_status()
        target = os.path.join(d, f["filename"])
        with open(target + ".part", "wb") as out:
            out.write(r.content)
        os.replace(target + ".part", target)
        lock[real_id] = {"file": f["filename"], "version": version["id"], "title": info.get("title", f["filename"]),
                         "icon": info.get("icon_url")}
        added.append(info.get("title", f["filename"]))
        for dep in version.get("dependencies", []):
            if dep.get("dependency_type") == "required" and dep.get("project_id"):
                queue.append(dep["project_id"])
    _write(lock_path, lock)
    return added
