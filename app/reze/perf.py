"""FPS presets (written into the game's options.txt) and tuned Java flags."""
import os

PRESETS = {
    "performance": {
        "label": "Performance",
        "desc": "Highest FPS. Short view distance, fast graphics, few particles.",
        "options": {
            "renderDistance": "8", "simulationDistance": "6", "graphicsMode": "0",
            "particles": "2", "entityShadows": "false", "biomeBlendRadius": "0",
            "mipmapLevels": "0", "entityDistanceScaling": "0.75", "ao": "false",
            "enableVsync": "false", "maxFps": "260",
            "renderClouds": "\"false\"",
        },
    },
    "balanced": {
        "label": "Balanced",
        "desc": "Good FPS and the game still looks right. Best for most PCs.",
        "options": {
            "renderDistance": "12", "simulationDistance": "8", "graphicsMode": "0",
            "particles": "1", "entityShadows": "false", "biomeBlendRadius": "1",
            "mipmapLevels": "2", "entityDistanceScaling": "1.0", "ao": "true",
            "enableVsync": "false", "maxFps": "260",
            "renderClouds": "\"fast\"",
        },
    },
    "quality": {
        "label": "Quality",
        "desc": "Long view distance and fancy graphics. Needs a strong PC.",
        "options": {
            "renderDistance": "16", "simulationDistance": "10", "graphicsMode": "1",
            "particles": "0", "entityShadows": "true", "biomeBlendRadius": "2",
            "mipmapLevels": "4", "entityDistanceScaling": "1.0", "ao": "true",
            "enableVsync": "false", "maxFps": "260",
            "renderClouds": "\"true\"",
        },
    },
}

# Same options every preset applies: things that only cost FPS or add input lag.
COMMON = {
    "rawMouseInput": "true",
    "fullscreenResolution": "",
    "reducedDebugInfo": "false",
    "skipMultiplayerWarning": "true",
    "onboardAccessibility": "false",
    "tutorialStep": "none",
    "narrator": "0",
    "joinedFirstServer": "true",
}


def apply_preset(game_dir, preset):
    p = PRESETS.get(preset, PRESETS["balanced"])
    path = os.path.join(game_dir, "options.txt")
    lines, keys = [], {}
    if os.path.exists(path):
        with open(path, "r", encoding="utf-8", errors="replace") as f:
            for line in f.read().splitlines():
                if ":" in line:
                    keys[line.split(":", 1)[0]] = len(lines)
                lines.append(line)
    merged = dict(COMMON)
    merged.update(p["options"])
    merged = {k: v for k, v in merged.items() if v != ""}
    for k, v in merged.items():
        if k in keys:
            lines[keys[k]] = f"{k}:{v}"
        else:
            lines.append(f"{k}:{v}")
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def jvm_args(memory_mb, extra="", gc="g1", cds_file=None):
    mem = max(1024, int(memory_mb))
    young = 30 if mem < 12288 else 40
    if gc == "zgc":
        args = [f"-Xms{mem}M", f"-Xmx{mem}M", "-XX:+UseZGC", "-XX:+ZGenerational",
                "-XX:+AlwaysPreTouch", "-XX:+DisableExplicitGC", "-Dfile.encoding=UTF-8"]
        if cds_file:
            args += ["-XX:+AutoCreateSharedArchive", f"-XX:SharedArchiveFile={cds_file}"]
        if extra.strip():
            args += extra.split()
        return args
    args = [
        f"-Xms{mem}M", f"-Xmx{mem}M",
        "-XX:+UnlockExperimentalVMOptions",
        "-XX:+UseG1GC",
        "-XX:G1NewSizePercent=" + str(young),
        "-XX:G1MaxNewSizePercent=40",
        "-XX:G1HeapRegionSize=8M",
        "-XX:G1ReservePercent=20",
        "-XX:MaxGCPauseMillis=50",
        "-XX:G1HeapWastePercent=5",
        "-XX:G1MixedGCCountTarget=4",
        "-XX:InitiatingHeapOccupancyPercent=15",
        "-XX:G1MixedGCLiveThresholdPercent=90",
        "-XX:G1RSetUpdatingPauseTimePercent=5",
        "-XX:SurvivorRatio=32",
        "-XX:+PerfDisableSharedMem",
        "-XX:MaxTenuringThreshold=1",
        "-XX:+ParallelRefProcEnabled",
        "-XX:+DisableExplicitGC",
        "-XX:+AlwaysPreTouch",
        "-Dfile.encoding=UTF-8",
    ]
    if cds_file:  # "Fast start": Java keeps a ready copy of loaded classes (JDK 19+)
        args += ["-XX:+AutoCreateSharedArchive", f"-XX:SharedArchiveFile={cds_file}"]
    if extra.strip():
        args += extra.split()
    return args
