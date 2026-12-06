"""Local web server: serves the launcher window and a small JSON API."""
import json
import mimetypes
import os
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse

from . import content, core, devicelogin, game, library, mods, perf, profiles, updater, winsys

UI_DIR = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))), "ui")
LAST_PING = {"t": time.time()}

THEMES = ["fuse", "neon", "frost", "venom", "ash"]


def _state():
    s = core.load_settings()
    return {
        "app": {"name": core.APP_NAME, "version": core.APP_VERSION},
        "settings": s,
        "profile": profiles.public(core.active_profile()),
        "account": game.account_public(),
        "game": game.STATE.snapshot(),
        "system_memory_mb": core.total_memory_mb(),
        "presets": {k: {"label": v["label"], "desc": v["desc"]} for k, v in perf.PRESETS.items()},
        "themes": THEMES,
        "redirect_uri": game.REDIRECT_URI,
        "data_dir": core.DATA_DIR,
    }


def _toggle_mod(slug, on):
    s = core.load_settings()
    disabled = set(s["disabled_mods"])
    default = {c[0]: c[4] for c in mods.CATALOG}.get(slug)
    if default is None or slug == "fabric-api":
        raise ValueError("That mod cannot be changed.")
    if default:
        (disabled.discard if on else disabled.add)(slug)
    else:
        (disabled.add if on else disabled.discard)("+" + slug)
    core.save_settings({"disabled_mods": sorted(disabled)})


def _open_folder(path):
    os.makedirs(path, exist_ok=True)
    if os.name == "nt":
        os.startfile(path)  # noqa


class Handler(BaseHTTPRequestHandler):
    server_version = "Reze"

    def log_message(self, *a):
        pass

    def _send(self, code, body, ctype="application/json"):
        data = body if isinstance(body, bytes) else json.dumps(body).encode()
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("Cache-Control", "no-store")
        self.end_headers()
        self.wfile.write(data)

    def _json(self):
        n = int(self.headers.get("Content-Length") or 0)
        if not n:
            return {}
        return json.loads(self.rfile.read(n) or b"{}")

    def do_GET(self):
        u = urlparse(self.path)
        p = u.path
        if p == "/api/state":
            return self._send(200, _state())
        if p == "/api/game":
            LAST_PING["t"] = time.time()
            return self._send(200, game.STATE.snapshot())
        if p == "/api/versions":
            return self._send(200, {"versions": game.release_versions()})
        if p == "/api/mods":
            return self._send(200, {"mods": mods.catalog(core.load_settings()["disabled_mods"])})
        if p == "/api/profiles":
            return self._send(200, {"profiles": profiles.all_public(), "icons": profiles.ICONS})
        if p == "/api/content":
            from urllib.parse import parse_qs
            kind = parse_qs(u.query).get("kind", ["resourcepack"])[0]
            return self._send(200, {"items": content.installed(kind)})
        if p == "/api/content/search":
            from urllib.parse import parse_qs
            q = parse_qs(u.query)
            try:
                return self._send(200, content.search(q.get("kind", ["resourcepack"])[0], q.get("q", [""])[0],
                                                      q.get("offset", ["0"])[0], q.get("sort", ["relevance"])[0]))
            except Exception as e:
                return self._send(502, {"error": "Could not reach Modrinth. Check your connection. (" + str(e)[:120] + ")"})
        if p == "/api/modversions":
            from urllib.parse import parse_qs
            try:
                return self._send(200, content.mod_versions(parse_qs(u.query).get("file", [""])[0]))
            except Exception as e:
                return self._send(400, {"error": str(e)})
        if p == "/api/modpacks/status":
            return self._send(200, content.modpack_status())
        if p == "/api/update":
            return self._send(200, updater.status())
        if p == "/api/login/status":
            st = devicelogin.status()
            st["account"] = game.account_public()
            return self._send(200, st)
        if p == "/api/library":
            return self._send(200, {"mods": library.installed()})
        if p == "/api/modrinth/search":
            from urllib.parse import parse_qs
            q = parse_qs(u.query)
            try:
                return self._send(200, library.search(q.get("q", [""])[0], q.get("offset", ["0"])[0],
                                                      q.get("sort", ["relevance"])[0]))
            except Exception as e:
                return self._send(502, {"error": "Could not reach Modrinth. Check your connection. (" + str(e)[:120] + ")"})
        if p == "/auth/callback":
            try:
                acc = game.ms_finish(f"http://localhost:{core.PORT}{self.path}")
                msg = f"Signed in as {acc['name']}. You can close this tab and go back to Reze."
            except Exception as e:
                msg = f"Sign-in failed: {e}"
            html = ("<!doctype html><meta charset=utf-8><title>Reze</title>"
                    "<body style='font:16px Segoe UI,sans-serif;background:#141a2e;color:#e9ecf8;"
                    "display:grid;place-items:center;height:100vh;margin:0'>"
                    f"<p>{msg}</p><script>setTimeout(()=>window.close(),1500)</script>")
            return self._send(200, html.encode(), "text/html; charset=utf-8")
        # static files
        rel = "index.html" if p in ("/", "") else p.lstrip("/")
        full = os.path.normpath(os.path.join(UI_DIR, rel))
        if not full.startswith(UI_DIR) or not os.path.isfile(full):
            return self._send(404, {"error": "not found"})
        with open(full, "rb") as f:
            data = f.read()
        ctype = mimetypes.guess_type(full)[0] or "application/octet-stream"
        if ctype.startswith("text/") or ctype.endswith("javascript"):
            ctype += "; charset=utf-8"
        return self._send(200, data, ctype)

    def do_POST(self):
        p = urlparse(self.path).path
        if p == "/api/modpacks/import":
            try:
                n = int(self.headers.get("Content-Length") or 0)
                if n <= 0 or n > 2 * 1024 ** 3:
                    raise ValueError("Pick a .mrpack file.")
                name = os.path.basename(self.headers.get("X-Filename") or "modpack.mrpack")
                dest = os.path.join(core.DATA_DIR, "cache", name)
                os.makedirs(os.path.dirname(dest), exist_ok=True)
                with open(dest, "wb") as f:
                    left = n
                    while left > 0:
                        chunk = self.rfile.read(min(1 << 20, left))
                        if not chunk:
                            break
                        f.write(chunk)
                        left -= len(chunk)
                return self._send(200, content.import_mrpack(dest))
            except Exception as e:
                return self._send(400, {"error": str(e)})
        try:
            body = self._json()
            if p == "/api/settings":
                saved = core.save_settings(body)
                if "start_with_windows" in body:
                    winsys.set_start_with_windows(bool(body["start_with_windows"]))
                return self._send(200, {"settings": saved})
            if p == "/api/update/check":
                return self._send(200, updater.check())
            if p == "/api/update/install":
                return self._send(200, updater.install())
            if p == "/api/play":
                return self._send(200, {"started": game.play()})
            if p == "/api/stop":
                game.stop()
                return self._send(200, {"ok": True})
            if p == "/api/login/offline":
                return self._send(200, {"account": game.offline_login(body.get("name", ""))})
            if p == "/api/login/microsoft":
                return self._send(200, devicelogin.start())
            if p == "/api/login/microsoft/cancel":
                devicelogin.cancel()
                return self._send(200, {"ok": True})
            if p == "/api/login/open":
                import webbrowser
                webbrowser.open(body.get("url") or "https://www.microsoft.com/link")
                return self._send(200, {"ok": True})
            if p == "/api/logout":
                core.save_account(None)
                return self._send(200, {"ok": True})
            if p == "/api/mods/toggle":
                _toggle_mod(body["slug"], bool(body["on"]))
                return self._send(200, {"mods": mods.catalog(core.load_settings()["disabled_mods"])})
            if p == "/api/profiles/select":
                profiles.select(body["id"])
                return self._send(200, {"profiles": profiles.all_public(), "settings": core.load_settings()})
            if p == "/api/profiles/create":
                pr = profiles.create(body.get("name"), body.get("version") or core.load_settings()["minecraft_version"],
                                     body.get("pack", True), body.get("reze", True), body.get("icon", "cube"))
                profiles.select(pr["id"])
                return self._send(200, {"profiles": profiles.all_public(), "settings": core.load_settings()})
            if p == "/api/profiles/update":
                profiles.update(body["id"], body.get("changes", {}))
                return self._send(200, {"profiles": profiles.all_public(), "settings": core.load_settings()})
            if p == "/api/profiles/duplicate":
                profiles.duplicate(body["id"])
                return self._send(200, {"profiles": profiles.all_public()})
            if p == "/api/profiles/delete":
                profiles.delete(body["id"])
                return self._send(200, {"profiles": profiles.all_public(), "settings": core.load_settings()})
            if p == "/api/content/toggle":
                return self._send(200, {"items": content.set_enabled(body["kind"], body["file"], bool(body["on"]))})
            if p == "/api/content/delete":
                return self._send(200, {"items": content.delete(body["kind"], body["file"])})
            if p == "/api/content/install":
                return self._send(200, {"items": content.install(body["kind"], body["id"])})
            if p == "/api/modversions/use":
                return self._send(200, {"mods": content.use_mod_version(body["file"], body["version"])})
            if p == "/api/modpacks/install":
                return self._send(200, content.install_modpack(body["id"]))
            if p == "/api/library/toggle":
                library.set_enabled(body["file"], bool(body["on"]))
                return self._send(200, {"mods": library.installed()})
            if p == "/api/library/delete":
                library.delete(body["file"])
                return self._send(200, {"mods": library.installed()})
            if p == "/api/modrinth/install":
                added = library.install(body["id"])
                return self._send(200, {"added": added, "mods": library.installed()})
            if p == "/api/repair":
                game.repair()
                return self._send(200, {"ok": True})
            if p == "/api/open":
                which = body.get("what")
                s = core.load_settings()
                target = {"game": core.game_dir(),
                          "mods": os.path.join(core.game_dir(), "mods"),
                          "logs": core.LOG_DIR,
                          "screenshots": os.path.join(core.game_dir(), "screenshots"),
                          "resourcepacks": os.path.join(core.game_dir(), "resourcepacks"),
                          "data": core.DATA_DIR}.get(which, core.DATA_DIR)
                _open_folder(target)
                return self._send(200, {"ok": True})
            if p == "/api/ping":
                LAST_PING["t"] = time.time()
                return self._send(200, {"ok": True})
            return self._send(404, {"error": "not found"})
        except Exception as e:
            return self._send(400, {"error": str(e) or e.__class__.__name__})


def serve():
    httpd = ThreadingHTTPServer(("127.0.0.1", core.PORT), Handler)
    threading.Thread(target=httpd.serve_forever, daemon=True).start()
    return httpd
