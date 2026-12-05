"""Render the SVG logo to transparent PNGs at the sizes a Windows icon needs."""
import asyncio
import os
import sys

from playwright.async_api import async_playwright


async def main(svg_path, out_dir):
    svg = open(svg_path, encoding="utf-8").read()
    async with async_playwright() as p:
        b = await p.chromium.launch()
        for size in (16, 24, 32, 48, 64, 256):
            pg = await b.new_page(viewport={"width": size, "height": size})
            html = f"<html><body style='margin:0;background:transparent'><div style='width:{size}px;height:{size}px'>{svg.replace('<svg ', f'<svg width=\"{size}\" height=\"{size}\" ', 1)}</div></body></html>"
            await pg.set_content(html)
            await pg.screenshot(path=os.path.join(out_dir, f"{size}.png"), omit_background=True)
            await pg.close()
        await b.close()


asyncio.run(main(sys.argv[1], sys.argv[2]))
