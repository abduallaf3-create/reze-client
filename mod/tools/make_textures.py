"""Render the mod's GUI textures: module icons (white, tinted in game), a round
corner piece for smooth rounded panels, and a soft glow."""
import asyncio
import os
import sys

from playwright.async_api import async_playwright

OUT = sys.argv[1] if len(sys.argv) > 1 else "res/assets/reze/textures/gui"

S = 'fill="none" stroke="#fff" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"'
ICONS = {
    "fps": f'<path {S} d="M4 15a8 8 0 1 1 16 0"/><path {S} d="M12 15l4-5"/><circle cx="12" cy="15" r="1.6" fill="#fff"/>',
    "cps": f'<path {S} d="M9 9l11 4-5 1.5L13.5 20z"/><path {S} d="M5 3.5l1.2 2.4M3 8h2.6M9 2.5v2.6"/>',
    "ping": f'<path {S} d="M2.5 9a14 14 0 0 1 19 0M5.5 12.5a9.5 9.5 0 0 1 13 0M8.5 16a5 5 0 0 1 7 0"/><circle cx="12" cy="19.5" r="1.4" fill="#fff"/>',
    "keys": f'<rect {S} x="2.5" y="6" width="19" height="12" rx="2.5"/><path {S} d="M6 10h.01M10 10h.01M14 10h.01M18 10h.01M8 14h8"/>',
    "armor": f'<path {S} d="M12 3l7.5 3v5.5c0 4.6-3.2 8.3-7.5 9.5-4.3-1.2-7.5-4.9-7.5-9.5V6z"/>',
    "potions": f'<path {S} d="M9.5 3h5M10 3v6L5 18.5A2 2 0 0 0 6.8 21h10.4a2 2 0 0 0 1.8-2.5L14 9V3"/><path {S} d="M7.5 15h9"/>',
    "coords": f'<circle {S} cx="12" cy="12" r="9"/><path {S} d="M15.5 8.5l-2 5-5 2 2-5z"/>',
    "clock": f'<circle {S} cx="12" cy="12" r="9"/><path {S} d="M12 7v5l3 2"/>',
    "memory": f'<rect {S} x="4" y="7" width="16" height="10" rx="2"/><path {S} d="M8 7V4.5M12 7V4.5M16 7V4.5M8 17v2.5M12 17v2.5M16 17v2.5"/>',
    "server": f'<rect {S} x="3.5" y="4" width="17" height="7" rx="2"/><rect {S} x="3.5" y="13" width="17" height="7" rx="2"/><path {S} d="M7.5 7.5h.01M7.5 16.5h.01"/>',
    "fullbright": f'<circle {S} cx="12" cy="12" r="4"/><path {S} d="M12 2.5v2M12 19.5v2M2.5 12h2M19.5 12h2M5.3 5.3l1.4 1.4M17.3 17.3l1.4 1.4M5.3 18.7l1.4-1.4M17.3 6.7l1.4-1.4"/>',
    "zoom": f'<circle {S} cx="10.5" cy="10.5" r="6.5"/><path {S} d="M20 20l-4.6-4.6M10.5 7.5v6M7.5 10.5h6"/>',
    "sprint": f'<path {S} d="M13 3L5 13.5h6L10 21l8-10.5h-6z"/>',
    "hud": f'<rect {S} x="3.5" y="3.5" width="7" height="7" rx="1.8"/><rect {S} x="13.5" y="3.5" width="7" height="7" rx="1.8"/><rect {S} x="3.5" y="13.5" width="7" height="7" rx="1.8"/><rect {S} x="13.5" y="13.5" width="7" height="7" rx="1.8"/>',
    "visuals": f'<path {S} d="M10 3l1.6 4.4L16 9l-4.4 1.6L10 15l-1.6-4.4L4 9l4.4-1.6z"/><path {S} d="M18 13.5l.8 2.2 2.2.8-2.2.8-.8 2.2-.8-2.2-2.2-.8 2.2-.8z"/>',
    "utility": f'<path {S} d="M14.5 6.5a4 4 0 0 0-5.3 5.3L4 17l3 3 5.2-5.2a4 4 0 0 0 5.3-5.3l-2.6 2.6-2.4-.6-.6-2.4z"/>',
    "settings": f'<circle {S} cx="12" cy="12" r="3.2"/><path {S} d="M12 2.8v2.6M12 18.6v2.6M21.2 12h-2.6M5.4 12H2.8M18.5 5.5l-1.8 1.8M7.3 16.7l-1.8 1.8M18.5 18.5l-1.8-1.8M7.3 7.3 5.5 5.5"/>',
    "back": f'<path {S} stroke-width="2.4" d="M14.5 5.5L8 12l6.5 6.5"/>',
    "search": f'<circle {S} cx="11" cy="11" r="6.5"/><path {S} d="M20 20l-4.2-4.2"/>',
    "move": f'<path {S} d="M12 3v18M3 12h18M12 3l-2.5 2.5M12 3l2.5 2.5M12 21l-2.5-2.5M12 21l2.5-2.5M3 12l2.5-2.5M3 12l2.5 2.5M21 12l-2.5-2.5M21 12l-2.5 2.5"/>',
    "theme": f'<path {S} d="M12 3a9 9 0 1 0 0 18c1 0 1.5-.7 1.5-1.5 0-1.2-1-1.6-1-2.7 0-1 .8-1.8 1.8-1.8H17a4 4 0 0 0 4-4C21 6.6 17 3 12 3z"/><circle cx="7.5" cy="11" r="1.3" fill="#fff"/><circle cx="10" cy="7" r="1.3" fill="#fff"/><circle cx="14.5" cy="7" r="1.3" fill="#fff"/>',
    "font": f'<path {S} d="M5 19l5.5-14h3L19 19M7.5 13.5h9"/>',
    "spark": '<path fill="#fff" d="M12 2l2 7.5L21.5 12 14 14.5 12 22l-2-7.5L2.5 12 10 9.5z"/>',
    "chevron": f'<path {S} stroke-width="2.4" d="M9.5 5.5L16 12l-6.5 6.5"/>',
    "check": f'<path {S} stroke-width="2.6" d="M5 12.5l4.5 4.5L19 7.5"/>',
    "shake": f'<path {S} d="M12 21s-7.5-4.5-7.5-10A4.5 4.5 0 0 1 12 7.5 4.5 4.5 0 0 1 19.5 11c0 5.5-7.5 10-7.5 10z"/><path {S} d="M2 6l2 1M22 6l-2 1"/>',
    "wobble": f'<path {S} d="M3 12c2-4 4-4 6 0s4 4 6 0 4-4 6 0"/><path {S} d="M3 17c2-4 4-4 6 0s4 4 6 0 4-4 6 0" opacity=".5"/>',
    "fov": f'<path {S} d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle {S} cx="12" cy="12" r="3"/>',
    "arrow": '<path fill="#fff" stroke="#10142a" stroke-width="1.6" stroke-linejoin="round" d="M12 2.5l7 18-7-4.2-7 4.2z"/>',
    "pin": f'<path {S} d="M12 21s-6.5-6.2-6.5-11a6.5 6.5 0 0 1 13 0c0 4.8-6.5 11-6.5 11z"/><circle {S} cx="12" cy="10" r="2.3"/>',
    "map": f'<path {S} d="M3.5 6.5l5.5-2.5 6 2.5 5.5-2.5v13.5L15 20l-6-2.5L3.5 20z"/><path {S} d="M9 4v13.5M15 6.5V20"/>',
    "skull": f'<path {S} d="M12 3a7.5 7.5 0 0 0-4.5 13.5V20h9v-3.5A7.5 7.5 0 0 0 12 3z"/><circle cx="9.3" cy="11" r="1.6" fill="#fff"/><circle cx="14.7" cy="11" r="1.6" fill="#fff"/><path {S} d="M10.5 20v-2M13.5 20v-2"/>',
    "radar": f'<circle {S} cx="12" cy="12" r="9"/><circle {S} cx="12" cy="12" r="4.5"/><path {S} d="M12 12l6-6"/><circle cx="15.5" cy="15" r="1.4" fill="#fff"/>',
    "paw": '<g fill="#fff"><ellipse cx="7" cy="9" rx="1.9" ry="2.5"/><ellipse cx="12" cy="6.8" rx="1.9" ry="2.5"/><ellipse cx="17" cy="9" rx="1.9" ry="2.5"/><path d="M12 11.5c3 0 5.5 3.5 5.5 6 0 1.6-1.3 2.5-2.8 2.5-1.1 0-1.7-.6-2.7-.6s-1.6.6-2.7.6C7.8 20 6.5 19.1 6.5 17.5c0-2.5 2.5-6 5.5-6z"/></g>',
    "cave": f'<path {S} d="M2.5 19.5L8 8l3 4 3-6 7.5 13.5z"/><path {S} d="M9.5 19.5c0-2 1.1-3.5 2.5-3.5s2.5 1.5 2.5 3.5"/>',
    "eye": f'<path {S} d="M2.5 12S6 5.5 12 5.5 21.5 12 21.5 12 18 18.5 12 18.5 2.5 12 2.5 12z"/><circle {S} cx="12" cy="12" r="3"/>',
    "eyeoff": f'<path {S} d="M3 3l18 18M10.6 5.6A9.5 9.5 0 0 1 12 5.5c6 0 9.5 6.5 9.5 6.5a17 17 0 0 1-3 3.8M6.6 6.6A16.5 16.5 0 0 0 2.5 12S6 18.5 12 18.5c1.8 0 3.4-.5 4.8-1.3M9.9 9.9a3 3 0 0 0 4.2 4.2"/>',
    "trash": f'<path {S} d="M4.5 7h15M10 7V4.5h4V7M6.5 7l1 13h9l1-13"/>',
    "close": f'<path {S} stroke-width="2.4" d="M6 6l12 12M18 6L6 18"/>',
}


async def main():
    os.makedirs(os.path.join(OUT, "icons"), exist_ok=True)
    async with async_playwright() as p:
        b = await p.chromium.launch()
        pg = await b.new_page(viewport={"width": 64, "height": 64})
        async def shot(html, path, size=64):
            await pg.set_viewport_size({"width": size, "height": size})
            await pg.set_content(f"<html><body style='margin:0;background:transparent'>{html}</body></html>")
            await pg.screenshot(path=path, omit_background=True)
        for name, body in ICONS.items():
            await shot(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" width="64" height="64">{body}</svg>',
                       os.path.join(OUT, "icons", name + ".png"))
        # round: a white disc; a quarter of it is a smooth corner
        await shot('<div style="width:64px;height:64px;border-radius:50%;background:#fff"></div>', os.path.join(OUT, "round.png"))
        # glow: soft white blob, tinted in game
        await shot('<div style="width:64px;height:64px;border-radius:50%;background:radial-gradient(circle,rgba(255,255,255,.9) 0,rgba(255,255,255,.35) 35%,rgba(255,255,255,0) 70%)"></div>',
                   os.path.join(OUT, "glow.png"))
        await b.close()


asyncio.run(main())
