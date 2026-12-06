"""Resource packs, shader packs and modpacks from Modrinth, and picking a mod's version."""
import hashlib
import json
import os
import threading
import time
import urllib.parse
import zipfile

import requests

from . import core, library, mods, profiles

API = mods.API
HEADERS = mods.HEADERS

KINDS = {
    "resourcepack": {"folder": "resourcepacks", "loaders": ["minecraft"], "facet": "project_type:resourcepack"},
    "shader": {"folder": "shaderpacks", "loaders": ["iris", "optifine"], "facet": "project_type:shader"},
}


def _folder(kind):
    d = os.path.join(core.game_dir(), KINDS[kind]["folder"])
    os.makedirs(d, exist_ok=True)
    return d


# ---------------- resource packs and shaders on disk ----------------

def _options_path():
    return os.path.join(core.game_dir(), "options.txt")


def _enabled_resourcepacks():
    try:
        with open(_options_path(), encoding="utf-8", errors="replace") as f:
            for line in f:
                if line.startswith("resourcePacks:"):
                    return json.loads(line.split(":", 1)[1])
    except (OSError, ValueError):
        pass
    return ["vanilla"]


def _write_option(key, value):
    path = _options_path()
    lines, found = [], False
    try:
        with open(path, encoding="utf-8", errors="replace") as f:
            lines = f.read().splitlines()
    except OSError:
        pass
    for i, line in enumerate(lines):
        if line.startswith(key + ":"):
            lines[i] = f"{key}:{value}"
            found = True
    if not found:
        lines.append(f"{key}:{value}")
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def _iris_props():
    p = os.path.join(core.game_dir(), "config", "iris.properties")
    out = {}
    try:
        with open(p, encoding="utf-8") as f:
            for line in f:
                if "=" in line and not line.startswith("#"):
                    k, v = line.rstrip("\n").split("=", 1)
                    out[k] = v.replace("\\:", ":")
    except OSError:
        pass
    return p, out


def installed(kind):
    d = _folder(kind)
    lock = library._read(os.path.join(d, ".reze-content.json"), {})
    titles = {e["file"]: e for e in lock.values()}
    on = set()
    if kind == "resourcepack":
        on = {x[5:] for x in _enabled_resourcepacks() if x.startswith("file/")}
    else:
        _, props = _iris_props()
        if props.get("enableShaders", "true") == "true" and props.get("shaderPack"):
            on = {props["shaderPack"]}
    out = []
    for name in sorted(os.listdir(d), key=str.lower):
        if name.startswith("."):
            continue
        full = os.path.join(d, name)
        if not (name.endswith(".zip") or os.path.isdir(full)):
            continue
        e = titles.get(name, {})
        out.append({"file": name, "title": e.get("title") or os.path.splitext(name)[0], "icon": e.get("icon"),
                    "on": name in on, "folder": os.path.isdir(full),
                    "size": os.path.getsize(full) if os.path.isfile(full) else 0})
    return out


def set_enabled(kind, file, on):
    file = os.path.basename(file)
    if kind == "resourcepack":
        packs = [p for p in _enabled_resourcepacks() if p != "file/" + file]
        if on:
            packs.append("file/" + file)
        _write_option("resourcePacks", json.dumps(packs))
    else:
        path, props = _iris_props()
        if on:
            props["shaderPack"] = file
            props["enableShaders"] = "true"
        elif props.get("shaderPack") == file:
            props["enableShaders"] = "false"
        os.makedirs(os.path.dirname(path), exist_ok=True)
        with open(path, "w", encoding="utf-8") as f:
            f.write("# written by Reze Client\n")
            for k, v in props.items():
                f.write(f"{k}={v}\n")
    return installed(kind)


def delete(kind, file):
    import shutil
    file = os.path.basename(file)
    full = os.path.join(_folder(kind), file)
    if os.path.isdir(full):
        shutil.rmtree(full, ignore_errors=True)
    elif os.path.exists(full):
        os.remove(full)
    if kind == "resourcepack":
        set_enabled(kind, file, False)
    return installed(kind)


# ---------------- Modrinth search ----------------

def search(kind, query, offset=0, sort="relevance"):
    mc = core.active_profile()["version"]
    if kind == "modpack":
        facets = [["project_type:modpack"], ["categories:fabric"]]
    else:
        facets = [[KINDS[kind]["facet"]], [f"versions:{mc}"]]
    q = {"query": query, "facets": json.dumps(facets), "limit": 20, "offset": int(offset),
         "index": sort if sort in ("relevance", "downloads", "follows", "newest", "updated") else "relevance"}
    r = requests.get(f"{API}/search?" + urllib.parse.urlencode(q), headers=HEADERS, timeout=20)
    r.raise_for_status()
    data = r.json()
    have = set()
    if kind != "modpack":
        lock = library._read(os.path.join(_folder(kind), ".reze-content.json"), {})
        have = set(lock)
    else:
        have = {p.get("source") for p in core.profiles()}
    hits = [{"id": h["project_id"], "slug": h.get("slug"), "title": h.get("title"), "desc": h.get("description"),
             "icon": h.get("icon_url"), "downloads": h.get("downloads", 0), "author": h.get("author"),
             "categories": [c for c in h.get("categories", []) if c not in ("fabric", "forge", "quilt", "neoforge", "iris", "optifine", "minecraft")][:3],
             "installed": h["project_id"] in have} for h in data.get("hits", [])]
    return {"hits": hits, "total": data.get("total_hits", 0), "mc": mc}


def _versions(project, loaders, game_versions=None):
    q = {"loaders": json.dumps(loaders)}
    if game_versions:
        q["game_versions"] = json.dumps(game_versions)
    r = requests.get(f"{API}/project/{urllib.parse.quote(project)}/version?" + urllib.parse.urlencode(q),
                     headers=HEADERS, timeout=20)
    if r.status_code == 404:
        return []
    r.raise_for_status()
    return r.json()


def _download(url, target, sha1=None):
    r = requests.get(url, headers=HEADERS, timeout=180)
    r.raise_for_status()
    if sha1 and hashlib.sha1(r.content).hexdigest() != sha1:
        raise ValueError(f"{os.path.basename(target)} didn't match its checksum.")
    os.makedirs(os.path.dirname(target), exist_ok=True)
    with open(target + ".part", "wb") as f:
        f.write(r.content)
    os.replace(target + ".part", target)


def install(kind, project_id):
    mc = core.active_profile()["version"]
    v = mods._pick(_versions(project_id, KINDS[kind]["loaders"], [mc]))
    if v is None:
        raise ValueError(f"No version of this for Minecraft {mc} yet.")
    f = mods._primary_file(v)
    info = requests.get(f"{API}/project/{project_id}", headers=HEADERS, timeout=20).json()
    _download(f["url"], os.path.join(_folder(kind), f["filename"]), f.get("hashes", {}).get("sha1"))
    lock_path = os.path.join(_folder(kind), ".reze-content.json")
    lock = library._read(lock_path, {})
    lock[project_id] = {"file": f["filename"], "version": v["id"], "title": info.get("title"), "icon": info.get("icon_url")}
    library._write(lock_path, lock)
    return installed(kind)


# ---------------- a mod's versions ----------------

def _mod_project(file):
    d = os.path.join(core.game_dir(), "mods")
    user = library._read(os.path.join(d, library.USER_LOCK), {})
    for pid, e in user.items():
        if e.get("file") == file:
            return pid, "user"
    pack = library._read(os.path.join(d, mods.LOCK_NAME), {})
    for slug, e in pack.items():
        if not slug.startswith("_") and e.get("file") == file:
            return slug, "pack"
    return None, None


def mod_versions(file):
    pid, _ = _mod_project(file)
    if not pid:
        raise ValueError("Reze doesn't know where this mod came from, so it can't list its versions.")
    mc = core.active_profile()["version"]
    out = []
    for v in _versions(pid, ["fabric"], [mc])[:25]:
        out.append({"id": v["id"], "name": v.get("name") or v.get("version_number"), "number": v.get("version_number"),
                    "type": v.get("version_type"), "date": (v.get("date_published") or "")[:10]})
    return {"project": pid, "versions": out}


def use_mod_version(file, version_id):
    pid, where = _mod_project(file)
    if not pid:
        raise ValueError("Unknown mod.")
    v = requests.get(f"{API}/version/{version_id}", headers=HEADERS, timeout=20).json()
    f = mods._primary_file(v)
    d = os.path.join(core.game_dir(), "mods")
    _download(f["url"], os.path.join(d, f["filename"]), f.get("hashes", {}).get("sha1"))
    if f["filename"] != file:
        for old in (file, file + ".disabled"):
            try:
                os.remove(os.path.join(d, old))
            except OSError:
                pass
    lock_name = library.USER_LOCK if where == "user" else mods.LOCK_NAME
    lock = library._read(os.path.join(d, lock_name), {})
    entry = lock.get(pid, {})
    entry.update(file=f["filename"], version=v["id"], pinned=True)
    lock[pid] = entry
    library._write(os.path.join(d, lock_name), lock)
    return library.installed()


# ---------------- modpacks (.mrpack) ----------------

_mp_lock = threading.Lock()
_mp_state = {"phase": "idle"}


def modpack_status():
    with _mp_lock:
        return dict(_mp_state)


def _mp_set(**kw):
    with _mp_lock:
        _mp_state.clear()
        _mp_state.update(kw)


def _safe_join(root, rel):
    full = os.path.normpath(os.path.join(root, rel))
    if not full.startswith(os.path.normpath(root) + os.sep):
        raise ValueError("The modpack has a file outside its folder.")
    return full


def _install_mrpack(path, title, source, icon=None):
    with zipfile.ZipFile(path) as z:
        index = json.loads(z.read("modrinth.index.json"))
        deps = index.get("dependencies", {})
        if "fabric-loader" not in deps:
            other = ", ".join(k for k in deps if k != "minecraft") or "another loader"
            raise ValueError(f"This modpack uses {other}. Reze runs Fabric modpacks for now.")
        p = profiles.create(title or index.get("name", "Modpack"), deps["minecraft"], pack=False,
                            reze=False, icon="cube", loader=deps["fabric-loader"], source=source)
        root = core.game_dir(p)
        files = [f for f in index.get("files", []) if (f.get("env") or {}).get("client", "required") != "unsupported"]
        for i, f in enumerate(files):
            _mp_set(phase="installing", title=title, progress=0.1 + 0.8 * i / max(1, len(files)),
                    status=f"Downloading {os.path.basename(f['path'])}")
            target = _safe_join(root, f["path"])
            last = None
            for url in f.get("downloads", []):
                try:
                    _download(url, target, f.get("hashes", {}).get("sha1"))
                    last = None
                    break
                except Exception as e:  # try the next mirror
                    last = e
            if last:
                raise last
        _mp_set(phase="installing", title=title, progress=0.92, status="Copying settings")
        for prefix in ("overrides/", "client-overrides/"):
            for name in z.namelist():
                if name.startswith(prefix) and not name.endswith("/"):
                    target = _safe_join(root, name[len(prefix):])
                    os.makedirs(os.path.dirname(target), exist_ok=True)
                    with z.open(name) as src, open(target, "wb") as out:
                        out.write(src.read())
    return p


def _modpack_worker(project_id):
    try:
        info = requests.get(f"{API}/project/{project_id}", headers=HEADERS, timeout=20).json()
        title = info.get("title", "Modpack")
        _mp_set(phase="installing", title=title, progress=0.02, status="Finding the latest version")
        v = mods._pick(_versions(project_id, ["fabric"]))
        if v is None:
            raise ValueError("This modpack has no Fabric version.")
        f = mods._primary_file(v)
        tmp = os.path.join(core.DATA_DIR, "cache", f["filename"])
        _mp_set(phase="installing", title=title, progress=0.05, status="Downloading the modpack")
        _download(f["url"], tmp, f.get("hashes", {}).get("sha1"))
        p = _install_mrpack(tmp, title, project_id, info.get("icon_url"))
        try:
            os.remove(tmp)
        except OSError:
            pass
        profiles.select(p["id"])
        _mp_set(phase="done", title=title, profile=p["id"], progress=1)
    except Exception as e:
        _mp_set(phase="error", error=str(e) or e.__class__.__name__)


def install_modpack(project_id):
    if modpack_status().get("phase") == "installing":
        raise ValueError("A modpack is already installing.")
    _mp_set(phase="installing", progress=0, status="Starting")
    threading.Thread(target=_modpack_worker, args=(project_id,), daemon=True).start()
    return modpack_status()


def import_mrpack(path):
    """Install a .mrpack file the player picked."""
    def work():
        try:
            title = os.path.splitext(os.path.basename(path))[0]
            p = _install_mrpack(path, title, "")
            profiles.select(p["id"])
            _mp_set(phase="done", title=title, profile=p["id"], progress=1)
        except Exception as e:
            _mp_set(phase="error", error=str(e) or e.__class__.__name__)
    _mp_set(phase="installing", progress=0, status="Reading the file", title=os.path.basename(path))
    threading.Thread(target=work, daemon=True).start()
    return modpack_status()
