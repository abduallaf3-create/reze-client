"""The Reze mod pack: picks the right Fabric build of each mod from Modrinth
for the chosen Minecraft version, downloads it, and keeps the mods folder in sync."""
import json
import os
import urllib.parse

import requests

API = "https://api.modrinth.com/v2"
HEADERS = {"User-Agent": "RezeClient/1.0 (reze-launcher)"}
LOCK_NAME = ".reze-mods.json"
REZE_JAR = "reze-client.jar"
REZE_VERSIONS = {"1.21.11"}

# slug on Modrinth, shown name, what it does, group, on by default
CATALOG = [
    # Performance
    ("fabric-api", "Fabric API", "Needed by most mods", "Core", True),
    ("sodium", "Sodium", "Much faster rendering, more FPS", "Performance", True),
    ("lithium", "Lithium", "Faster game logic and ticking", "Performance", True),
    ("ferrite-core", "FerriteCore", "Uses less memory", "Performance", True),
    ("immediatelyfast", "ImmediatelyFast", "Faster HUD, text and entity drawing", "Performance", True),
    ("entityculling", "Entity Culling", "Skips mobs and blocks you cannot see", "Performance", True),
    ("moreculling", "More Culling", "Skips hidden block faces", "Performance", True),
    ("modernfix", "ModernFix", "Faster loading and less memory", "Performance", True),
    ("dynamic-fps", "Dynamic FPS", "Saves power when the game is in the background", "Performance", True),
    ("badoptimizations", "BadOptimizations", "Small render speed-ups", "Performance", True),
    ("krypton", "Krypton", "Faster networking", "Performance", True),
    ("enhancedblockentities", "Enhanced Block Entities", "Chests, signs and beds drawn with the world: rooms full of chests run much faster", "Performance", True),
    ("scalablelux", "ScalableLux", "Faster light updates", "Performance", True),
    ("fastquit", "FastQuit", "Leave a world without waiting for it to save", "Performance", True),
    ("ksyxis", "Ksyxis", "Worlds load faster", "Performance", True),
    ("fast-ip-ping", "Fast IP Ping", "The server list loads faster", "Performance", True),
    ("c2me-fabric", "C2ME", "Faster chunk loading in singleplayer", "Performance", False),
    ("exordium", "Exordium", "Draws the HUD at a lower rate to save FPS", "Performance", False),
    # Visuals
    ("iris", "Iris Shaders", "Run shader packs", "Visuals", True),
    ("sodium-extra", "Sodium Extra", "More video options: fog, particles, animations", "Visuals", True),
    ("reeses-sodium-options", "Better Video Menu", "A cleaner video settings screen", "Visuals", True),
    ("continuity", "Continuity", "Connected glass and textures", "Visuals", False),
    ("lambdynamiclights", "Dynamic Lights", "Torches light up when you hold them", "Visuals", False),
    # HUD and tools
    ("modmenu", "Mod Menu", "See and set up every mod in game", "HUD and tools", True),
    ("zoomify", "Zoomify", "Smooth zoom on a key", "HUD and tools", True),
    ("freelook", "Freelook", "Look around without turning", "HUD and tools", True),
    ("appleskin", "AppleSkin", "Saturation shown on the hunger bar", "HUD and tools", True),
    ("xaeros-minimap", "Xaero's Minimap", "Minimap with waypoints", "HUD and tools", True),
    ("betterf3", "BetterF3", "A tidy, colour-coded F3 screen", "HUD and tools", False),
    ("status-effect-bars", "Effect Bars", "Time left on potion effects", "HUD and tools", True),
    ("mouse-tweaks", "Mouse Tweaks", "Faster inventory sorting with the mouse", "HUD and tools", True),
]


def catalog(disabled):
    return [
        {"slug": s, "name": n, "desc": d, "group": g,
         "enabled": (s not in disabled) if default else (("+" + s) in disabled),
         "required": s == "fabric-api"}
        for s, n, d, g, default in CATALOG
    ]


def wanted_slugs(disabled):
    return [m["slug"] for m in catalog(disabled) if m["enabled"] or m["required"]]


def _versions(project, mc_version):
    q = {"loaders": json.dumps(["fabric"]), "game_versions": json.dumps([mc_version])}
    url = f"{API}/project/{urllib.parse.quote(project)}/version?" + urllib.parse.urlencode(q)
    r = requests.get(url, headers=HEADERS, timeout=20)
    if r.status_code == 404:
        return []
    r.raise_for_status()
    return r.json()


def _pick(versions):
    if not versions:
        return None
    for vtype in ("release", "beta", "alpha"):
        for v in versions:
            if v.get("version_type") == vtype:
                return v
    return versions[0]


def _primary_file(version):
    files = version.get("files", [])
    for f in files:
        if f.get("primary"):
            return f
    return files[0] if files else None


def sync(mc_version, game_dir, disabled, status=print, progress=lambda done, total: None,
         include_pack=True, include_reze=True):
    """Make the mods folder match the pack. Returns (installed names, skipped names)."""
    mods_dir = os.path.join(game_dir, "mods")
    os.makedirs(mods_dir, exist_ok=True)
    lock_path = os.path.join(mods_dir, LOCK_NAME)
    try:
        with open(lock_path, "r", encoding="utf-8") as f:
            lock = json.load(f)
    except (OSError, ValueError):
        lock = {}
    if lock.get("_mc") != mc_version:
        lock = {"_mc": mc_version}

    queue = list(wanted_slugs(disabled)) if include_pack else (["fabric-api"] if include_reze else [])
    names = {s: n for s, n, *_ in CATALOG}
    seen, seen_ids, keep, skipped, installed = set(), set(), {}, [], []
    total = len(queue)
    done = 0
    while queue:
        project = queue.pop(0)
        if project in seen:
            continue
        seen.add(project)
        label = names.get(project, "a library mod")
        if lock.get(project, {}).get("pinned") and os.path.exists(os.path.join(mods_dir, lock[project]["file"])):
            keep[project] = lock[project]  # the player picked this version: leave it
            done += 1
            progress(done, total)
            continue
        status(f"Checking {label}")
        try:
            version = _pick(_versions(project, mc_version))
        except requests.RequestException:
            version = None
            # keep the file we already have if Modrinth is unreachable
            if project in lock:
                keep[project] = lock[project]
                done += 1
                progress(done, total)
                continue
        if version is None:
            if project in names:
                skipped.append(label)
            done += 1
            progress(done, total)
            continue
        pid = version.get("project_id") or project
        if pid in seen_ids:  # same mod reached by slug and by ID: only one copy
            done += 1
            progress(done, total)
            continue
        seen_ids.add(pid)
        for dep in version.get("dependencies", []):
            if dep.get("dependency_type") == "required" and dep.get("project_id"):
                if dep["project_id"] not in seen and dep["project_id"] not in seen_ids:
                    queue.append(dep["project_id"])
                    total += 1
        f = _primary_file(version)
        if not f:
            skipped.append(label)
            done += 1
            progress(done, total)
            continue
        entry = {"file": f["filename"], "version": version["id"], "name": label}
        target = os.path.join(mods_dir, f["filename"])
        prev = lock.get(project)
        if not (prev and prev.get("version") == version["id"] and os.path.exists(target)):
            status(f"Downloading {label}")
            r = requests.get(f["url"], headers=HEADERS, timeout=60)
            r.raise_for_status()
            with open(target + ".part", "wb") as out:
                out.write(r.content)
            os.replace(target + ".part", target)
            if prev and prev.get("file") != f["filename"]:
                try:
                    os.remove(os.path.join(mods_dir, prev["file"]))
                except OSError:
                    pass
        keep[project] = entry
        if project in names:
            installed.append(label)
        done += 1
        progress(done, total)

    # remove pack mods that were turned off; mods the player added by hand are left alone
    kept_files = {e["file"] for e in keep.values()}
    for project, e in lock.items():
        if project.startswith("_"):
            continue
        if e.get("file") not in kept_files:
            try:
                os.remove(os.path.join(mods_dir, e["file"]))
            except OSError:
                pass
    # Reze's own mod (Right Shift menu, HUD): built for Minecraft 1.21.11
    bundled = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "mods", REZE_JAR)
    target = os.path.join(mods_dir, REZE_JAR)
    if include_reze and mc_version in REZE_VERSIONS and os.path.exists(bundled):
        status("Adding the Reze menu")
        import shutil
        shutil.copyfile(bundled, target)
    elif os.path.exists(target):
        os.remove(target)
    keep["_mc"] = mc_version
    with open(lock_path, "w", encoding="utf-8") as fh:
        json.dump(keep, fh, indent=2)
    return installed, skipped
