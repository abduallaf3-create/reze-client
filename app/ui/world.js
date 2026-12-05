/* A small block world drawn live behind the launcher: hills, trees, water,
   drifting clouds, and a sky that follows the time of day. */
(function () {
  "use strict";
  const cv = document.getElementById("world");
  const ctx = cv.getContext("2d");
  const B = 14; // block size in CSS px
  const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
  let W = 0, H = 0, cols = 0, terrain = [], trees = [], clouds = [], stars = [];

  function rnd(seed) { // small deterministic random
    let s = seed >>> 0;
    return () => ((s = (s * 1664525 + 1013904223) >>> 0) / 4294967296);
  }
  function noise(r, n, smooth) {
    const a = Array.from({ length: n }, r);
    for (let k = 0; k < smooth; k++)
      for (let i = 1; i < n - 1; i++) a[i] = (a[i - 1] + a[i] * 2 + a[i + 1]) / 4;
    return a;
  }

  function build() {
    const dpr = Math.min(2, window.devicePixelRatio || 1);
    W = cv.clientWidth; H = cv.clientHeight;
    cv.width = W * dpr; cv.height = H * dpr;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    cols = Math.ceil(W / B) + 2;
    const r = rnd(7);
    const rows = Math.ceil(H / B);
    // three layers, far to near: each sits lower on screen, gently rolling
    terrain = [[0.42, 0.10, 22], [0.53, 0.08, 16], [0.64, 0.07, 12]].map(([base, amp, smooth]) => {
      const n = noise(r, cols, smooth);
      const lo = Math.min(...n), hi = Math.max(...n);
      return n.map((v) => Math.round(rows * (base + ((v - lo) / (hi - lo || 1) - 0.5) * 2 * amp)));
    });
    trees = [];
    const near = terrain[2];
    for (let x = 3; x < cols - 3; x++) if (r() < 0.07 && near[x] < rows - 2) trees.push({ x, h: 3 + Math.floor(r() * 2) });
    clouds = Array.from({ length: 7 }, () => ({ x: r() * W, y: 20 + r() * H * 0.28, w: 4 + Math.floor(r() * 6), s: 4 + r() * 6 }));
    stars = Array.from({ length: 70 }, () => ({ x: r() * W, y: r() * H * 0.55, a: r() }));
  }

  function sky(h) {
    // colour stops for night, dawn, day, sunset
    const night = ["#0b1030", "#1c1f4a"], dawn = ["#3a4a8c", "#f2a07b"], day = ["#4f8fd8", "#a9d2f2"], dusk = ["#2b2a6b", "#f07a5c"];
    if (h < 5 || h >= 20.5) return night;
    if (h < 7.5) return dawn;
    if (h < 17) return day;
    return dusk;
  }
  function shade(hex, f) {
    const n = parseInt(hex.slice(1), 16);
    const c = [n >> 16, (n >> 8) & 255, n & 255].map((v) => Math.max(0, Math.min(255, Math.round(v * f))));
    return `rgb(${c[0]},${c[1]},${c[2]})`;
  }

  function draw(t) {
    const d = new Date();
    const h = d.getHours() + d.getMinutes() / 60;
    const [top, bottom] = sky(h);
    const night = h < 5 || h >= 20.5;
    const g = ctx.createLinearGradient(0, 0, 0, H);
    g.addColorStop(0, top); g.addColorStop(0.75, bottom);
    ctx.fillStyle = g; ctx.fillRect(0, 0, W, H);

    if (night) for (const s of stars) {
      ctx.fillStyle = `rgba(255,255,255,${0.35 + 0.4 * Math.abs(Math.sin(t / 1400 + s.a * 9))})`;
      ctx.fillRect(Math.round(s.x), Math.round(s.y), 2, 2);
    }
    // sun or moon: a square, as in the game
    const sx = W * 0.72, sy = H * (night ? 0.18 : h < 12 ? 0.22 : 0.3);
    ctx.fillStyle = night ? "rgba(230,235,255,.18)" : "rgba(255,230,170,.25)";
    ctx.fillRect(sx - 54, sy - 54, 108, 108);
    ctx.fillStyle = night ? "#e8ecff" : "#fff3c4";
    ctx.fillRect(sx - 30, sy - 30, 60, 60);

    // clouds
    ctx.fillStyle = night ? "rgba(200,210,255,.10)" : "rgba(255,255,255,.75)";
    for (const c of clouds) {
      const x = ((c.x + (still ? 0 : t / 1000 * c.s)) % (W + 200)) - 100;
      ctx.fillRect(Math.round(x), Math.round(c.y), c.w * B, B);
      ctx.fillRect(Math.round(x + B * 2), Math.round(c.y - B * 0.6), (c.w - 3) * B, B * 0.6);
    }

    // terrain layers, far to near
    const tints = night ? [0.32, 0.42, 0.55] : [0.62, 0.8, 1];
    const grass = "#5fae3c", dirt = "#8a5a3a", stone = "#6f7480", far = "#6e8fb8";
    terrain.forEach((col, li) => {
      for (let x = 0; x < cols; x++) {
        const top = col[x] * B, px = x * B - B;
        if (li === 0) { ctx.fillStyle = shade(far, tints[0] + (night ? 0 : 0.2)); ctx.fillRect(px, top, B, H - top); continue; }
        ctx.fillStyle = shade(grass, tints[li]); ctx.fillRect(px, top, B, B);
        ctx.fillStyle = shade(dirt, tints[li]); ctx.fillRect(px, top + B, B, B * 3);
        ctx.fillStyle = shade(stone, tints[li]); ctx.fillRect(px, top + B * 4, B, H - top);
        ctx.fillStyle = "rgba(0,0,0,.08)"; ctx.fillRect(px, top, 1, H - top);
      }
    });
    // water in the dips of the near layer
    const near = terrain[2], sea = Math.max(...near) - 2;
    ctx.fillStyle = night ? "rgba(40,70,140,.8)" : "rgba(60,120,210,.8)";
    for (let x = 0; x < cols; x++) if (near[x] > sea) ctx.fillRect(x * B - B, sea * B + 3, B, (near[x] - sea) * B - 3);
    // trees
    for (const tr of trees) {
      const base = near[tr.x] * B, px = tr.x * B - B;
      ctx.fillStyle = shade("#6b4a2b", tints[2]); ctx.fillRect(px, base - tr.h * B, B, tr.h * B);
      ctx.fillStyle = shade("#3f8a3a", tints[2]); ctx.fillRect(px - B * 2, base - (tr.h + 2) * B, B * 5, B * 2);
      ctx.fillRect(px - B, base - (tr.h + 3) * B, B * 3, B);
    }
  }

  let last = 0;
  function loop(t) {
    const calm = document.body.classList.contains("calm");
    if (t - last > (calm ? 1000 : 50)) { draw(calm ? 0 : t); last = t; } // 20 fps is plenty for drifting clouds
    if (!still) requestAnimationFrame(loop);
  }
  addEventListener("resize", () => { build(); draw(performance.now()); });
  build();
  still ? draw(0) : requestAnimationFrame(loop);
})();
