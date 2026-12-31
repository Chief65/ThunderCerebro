// Visor 3D interactivo autocontenido estilo Blockbench Workshop
// - Soporta transformaciones jerarquicas de huesos (outliner) en .bbmodel 4.x/5.0 y Java Block/Item JSON
// - Mapeo afin real de texturas pixel art (con nearest-neighbor nitido) + fallback rapido para modelos >200 cubos
// - Arrastre orbital con pointerCapture, zoom con rueda, wireframe y auto-spin

function applyEulerXYZ(p, euler, origin) {
  let [x, y, z] = p;
  const [ox, oy, oz] = origin || [0, 0, 0];
  x -= ox; y -= oy; z -= oz;
  const [rx, ry, rz] = euler.map((d) => (d * Math.PI) / 180);
  if (rx) { const c = Math.cos(rx), s = Math.sin(rx); const ny = y * c - z * s, nz = y * s + z * c; y = ny; z = nz; }
  if (ry) { const c = Math.cos(ry), s = Math.sin(ry); const nx = x * c + z * s, nz = -x * s + z * c; x = nx; z = nz; }
  if (rz) { const c = Math.cos(rz), s = Math.sin(rz); const nx = x * c - y * s, ny = x * s + y * c; x = nx; y = ny; }
  return [x + ox, y + oy, z + oz];
}

function applyAxisRot(p, rot) {
  if (!rot || !rot.angle) return p;
  let [x, y, z] = p;
  const [ox, oy, oz] = rot.origin || [8, 8, 8];
  x -= ox; y -= oy; z -= oz;
  const rad = (rot.angle * Math.PI) / 180;
  const c = Math.cos(rad), s = Math.sin(rad);
  if (rot.axis === "x") { const ny = y * c - z * s, nz = y * s + z * c; y = ny; z = nz; }
  else if (rot.axis === "y") { const nx = x * c + z * s, nz = -x * s + z * c; x = nx; z = nz; }
  else { const nx = x * c - y * s, ny = x * s + y * c; x = nx; y = ny; }
  return [x + ox, y + oy, z + oz];
}

function collectBoneChains(bb) {
  const groups = {};
  for (const g of bb.groups || []) {
    if (g && g.uuid) groups[g.uuid] = g;
  }
  const map = {};
  const walk = (nodes, chain) => {
    for (const n of nodes || []) {
      if (typeof n === "string") {
        map[n] = chain.slice();
      } else if (n && typeof n === "object") {
        const g = groups[n.uuid] || n;
        if (g.visibility === false || g.export === false) continue;
        const next = chain.slice();
        if (Array.isArray(g.rotation) && g.rotation.some((a) => Math.abs(a) > 1e-5)) {
          next.push({ euler: g.rotation, origin: g.origin || [0, 0, 0] });
        }
        walk(n.children || [], next);
      }
    }
  };
  walk(bb.outliner || [], []);
  return map;
}

function loadTexture(dataUrl) {
  return new Promise((resolve) => {
    if (!dataUrl) return resolve(null);
    const img = new Image();
    img.onload = () => {
      const c = document.createElement("canvas");
      c.width = img.width;
      c.height = img.height;
      const g = c.getContext("2d");
      g.drawImage(img, 0, 0);
      const idata = g.getImageData(0, 0, img.width, img.height);
      resolve({ img, w: img.width, h: img.height, data: idata.data });
    };
    img.onerror = () => resolve(null);
    img.src = dataUrl;
  });
}

function sampleAvgRgb(tex, uv, uvW, uvH) {
  if (!tex || !uv || uv.length < 4) return [175, 170, 160];
  const frameH = (tex.h > uvH && tex.h % uvH === 0) ? uvH : tex.h;
  const x0 = Math.max(0, Math.min(tex.w - 1, Math.floor(Math.min(uv[0], uv[2]) * (tex.w / uvW))));
  const x1 = Math.max(x0 + 1, Math.min(tex.w, Math.ceil(Math.max(uv[0], uv[2]) * (tex.w / uvW))));
  const y0 = Math.max(0, Math.min(frameH - 1, Math.floor(Math.min(uv[1], uv[3]) * (frameH / uvH))));
  const y1 = Math.max(y0 + 1, Math.min(frameH, Math.ceil(Math.max(uv[1], uv[3]) * (frameH / uvH))));
  let r = 0, g = 0, b = 0, cnt = 0;
  const sx = Math.max(1, Math.floor((x1 - x0) / 5));
  const sy = Math.max(1, Math.floor((y1 - y0) / 5));
  for (let y = y0; y < y1; y += sy) {
    for (let x = x0; x < x1; x += sx) {
      const i = (y * tex.w + x) * 4;
      if (tex.data[i + 3] > 30) {
        r += tex.data[i]; g += tex.data[i + 1]; b += tex.data[i + 2]; cnt++;
      }
    }
  }
  if (!cnt) return null;
  return [Math.round(r / cnt), Math.round(g / cnt), Math.round(b / cnt)];
}

function drawTexturedTri(ctx, img, p0, p1, p2, u0, u1, u2) {
  const denom = (u0[0] - u2[0]) * (u1[1] - u2[1]) - (u1[0] - u2[0]) * (u0[1] - u2[1]);
  if (Math.abs(denom) < 1e-4) return;
  const a = ((p0[0] - p2[0]) * (u1[1] - u2[1]) - (p1[0] - p2[0]) * (u0[1] - u2[1])) / denom;
  const b = ((p0[1] - p2[1]) * (u1[1] - u2[1]) - (p1[1] - p2[1]) * (u0[1] - u2[1])) / denom;
  const c = ((u0[0] - u2[0]) * (p1[0] - p2[0]) - (u1[0] - u2[0]) * (p0[0] - p2[0])) / denom;
  const d = ((u0[0] - u2[0]) * (p1[1] - p2[1]) - (u1[0] - u2[0]) * (p0[1] - p2[1])) / denom;
  const e = p2[0] - a * u2[0] - c * u2[1];
  const f = p2[1] - b * u2[0] - d * u2[1];

  ctx.save();
  ctx.beginPath();
  ctx.moveTo(p0[0], p0[1]);
  ctx.lineTo(p1[0], p1[1]);
  ctx.lineTo(p2[0], p2[1]);
  ctx.closePath();
  ctx.clip();
  ctx.transform(a, b, c, d, e, f);
  ctx.imageSmoothingEnabled = false;
  ctx.drawImage(img, 0, 0);
  ctx.restore();
}

export async function mountModelViewer(container, payload) {
  container.innerHTML = "";
  const canvas = document.createElement("canvas");
  container.appendChild(canvas);
  const ctx = canvas.getContext("2d");

  const data = payload?.data || {};
  const isBB = payload?.kind === "bbmodel";
  const rawEls = data.elements || [];
  const boneChains = isBB ? collectBoneChains(data) : {};

  const textures = [];
  if (isBB) {
    for (const t of data.textures || []) {
      const tex = await loadTexture(t.source);
      const uvw = t.uv_width || (tex ? tex.w : 64);
      const uvh = t.uv_height || (tex ? tex.h : 64);
      textures.push({ tex, uvw, uvh, fh: (tex && tex.h > uvh && tex.h % uvh === 0) ? uvh : (tex ? tex.h : uvh) });
    }
  } else {
    const texMap = data.textures || {};
    const provided = payload?.textures || {};
    for (const k of Object.keys(texMap).filter((k) => k !== "particle")) {
      const stem = String(texMap[k]).split("/").pop();
      const tex = await loadTexture(provided[stem] || Object.values(provided)[0]);
      const fh = (tex && tex.h > tex.w && tex.h % tex.w === 0) ? tex.w : (tex ? tex.h : 16);
      textures[Number(k) || 0] = { tex, uvw: 16, uvh: 16, fh };
    }
  }

  const quads = [];
  let minX = 1e9, minY = 1e9, minZ = 1e9, maxX = -1e9, maxY = -1e9, maxZ = -1e9;

  for (const el of rawEls) {
    if (isBB && (el.export === false || el.visibility === false)) continue;
    if (!el.from || !el.to) continue;
    let [x0, y0, z0] = el.from;
    let [x1, y1, z1] = el.to;
    const infl = Number(el.inflate || 0);
    if (Math.abs(infl) > 1e-6) {
      [x0, x1] = [Math.min(x0, x1) - infl, Math.max(x0, x1) + infl];
      [y0, y1] = [Math.min(y0, y1) - infl, Math.max(y0, y1) + infl];
      [z0, z1] = [Math.min(z0, z1) - infl, Math.max(z0, z1) + infl];
    }

    const faceVerts = {
      north: [[x1, y1, z0], [x0, y1, z0], [x0, y0, z0], [x1, y0, z0]],
      south: [[x0, y1, z1], [x1, y1, z1], [x1, y0, z1], [x0, y0, z1]],
      west:  [[x0, y1, z0], [x0, y1, z1], [x0, y0, z1], [x0, y0, z0]],
      east:  [[x1, y1, z1], [x1, y1, z0], [x1, y0, z0], [x1, y0, z1]],
      up:    [[x0, y1, z0], [x1, y1, z0], [x1, y1, z1], [x0, y1, z1]],
      down:  [[x0, y0, z1], [x1, y0, z1], [x1, y0, z0], [x0, y0, z0]],
    };
    const faceLight = { up: 1.06, east: 0.94, south: 0.98, west: 0.84, north: 0.88, down: 0.72 };
    const bchain = boneChains[el.uuid] || [];

    for (const [fn, pts] of Object.entries(faceVerts)) {
      const fdata = (el.faces || {})[fn];
      if (!fdata || (isBB && fdata.texture === null)) continue;
      if (!fdata.uv || fdata.uv.length < 4) continue;
      if (Math.abs(fdata.uv[2] - fdata.uv[0]) < 1e-5 || Math.abs(fdata.uv[3] - fdata.uv[1]) < 1e-5) continue;

      const rpts = pts.map((p) => {
        let q = p;
        if (isBB && Array.isArray(el.rotation) && el.rotation.some((v) => Math.abs(v) > 1e-5)) {
          q = applyEulerXYZ(q, el.rotation, el.origin || [0, 0, 0]);
        } else if (!isBB && el.rotation && el.rotation.angle) {
          q = applyAxisRot(q, el.rotation);
        }
        for (let bi = bchain.length - 1; bi >= 0; bi--) {
          q = applyEulerXYZ(q, bchain[bi].euler, bchain[bi].origin);
        }
        if (q[0] < minX) minX = q[0]; if (q[0] > maxX) maxX = q[0];
        if (q[1] < minY) minY = q[1]; if (q[1] > maxY) maxY = q[1];
        if (q[2] < minZ) minZ = q[2]; if (q[2] > maxZ) maxZ = q[2];
        return q;
      });

      let ti = 0;
      if (typeof fdata.texture === "number") ti = fdata.texture;
      else if (typeof fdata.texture === "string" && fdata.texture.startsWith("#")) ti = Number(fdata.texture.slice(1)) || 0;
      const tObj = textures[ti] || textures[0];
      const rgb = tObj ? sampleAvgRgb(tObj.tex, fdata.uv, tObj.uvw, tObj.uvh) : [175, 170, 160];
      if (!rgb) continue;

      let uvPts = null;
      if (tObj && tObj.tex) {
        const sx = tObj.tex.w / tObj.uvw;
        const sy = tObj.fh / tObj.uvh;
        const [u1, v1, u2, v2] = fdata.uv;
        uvPts = [[u1 * sx, v1 * sy], [u2 * sx, v1 * sy], [u2 * sx, v2 * sy], [u1 * sx, v2 * sy]];
        const steps = (Math.floor((fdata.rotation || 0) / 90) % 4 + 4) % 4;
        if (steps) uvPts = uvPts.slice(-steps).concat(uvPts.slice(0, -steps));
      }
      quads.push({ pts: rpts, rgb, light: faceLight[fn] || 0.9, tex: tObj?.tex?.img || null, uvPts });
    }
  }

  // Usar texturizado afin real hasta 1200 quads (~200 cubos); modelos gigantes como Hydra (513 cubos) usan flat-shaded ultra fluido a 60fps
  const useAffineTextures = quads.length <= 1200;

  const cx = isFinite(minX) ? (minX + maxX) * 0.5 : 8;
  const cy = isFinite(minY) ? (minY + maxY) * 0.5 : 8;
  const cz = isFinite(minZ) ? (minZ + maxZ) * 0.5 : 8;
  const span = Math.max(8, maxX - minX, maxY - minY, maxZ - minZ);

  // Angulo 3/4 frontal superior igual que los thumbnails de estudio
  let yaw = isBB ? 2.55 : 0.95;
  let pitch = 0.34;
  let zoom = 1.05;
  let wireframe = false;
  let autoSpin = false;
  let dragging = false;
  let lastX = 0, lastY = 0;
  let rafId = 0;

  const resize = () => {
    const rect = container.getBoundingClientRect();
    const dpr = Math.min(window.devicePixelRatio || 1, 2);
    canvas.width = Math.max(1, Math.floor(rect.width * dpr));
    canvas.height = Math.max(1, Math.floor(rect.height * dpr));
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
  };
  resize();

  const render = () => {
    const rect = container.getBoundingClientRect();
    const W = rect.width || 600;
    const H = rect.height || 440;
    ctx.clearRect(0, 0, W, H);

    const cyaw = Math.cos(yaw), syaw = Math.sin(yaw);
    const cpit = Math.cos(pitch), spit = Math.sin(pitch);
    const baseScale = (Math.min(W, H) * 0.62 * zoom) / span;
    const dist = span * 3.6;

    const proj = ([x, y, z]) => {
      const dx = x - cx, dy = y - cy, dz = z - cz;
      const rx = dx * cyaw + dz * syaw;
      const rz = -dx * syaw + dz * cyaw;
      const ry = dy * cpit - rz * spit;
      const rz2 = dy * spit + rz * cpit;
      const persp = dist / Math.max(1, dist - rz2);
      return [W * 0.5 + rx * baseScale * persp, H * 0.52 - ry * baseScale * persp, rz2];
    };

    const drawn = [];
    for (const q of quads) {
      const p0 = proj(q.pts[0]);
      const p1 = proj(q.pts[1]);
      const p2 = proj(q.pts[2]);
      const p3 = proj(q.pts[3]);
      drawn.push({ p0, p1, p2, p3, avgZ: (p0[2] + p1[2] + p2[2] + p3[2]) * 0.25, q });
    }
    drawn.sort((a, b) => a.avgZ - b.avgZ);

    for (const { p0, p1, p2, p3, q } of drawn) {
      if (useAffineTextures && q.tex && q.uvPts) {
        drawTexturedTri(ctx, q.tex, p0, p1, p2, q.uvPts[0], q.uvPts[1], q.uvPts[2]);
        drawTexturedTri(ctx, q.tex, p0, p2, p3, q.uvPts[0], q.uvPts[2], q.uvPts[3]);
        if (q.light < 0.96) {
          ctx.beginPath();
          ctx.moveTo(p0[0], p0[1]); ctx.lineTo(p1[0], p1[1]); ctx.lineTo(p2[0], p2[1]); ctx.lineTo(p3[0], p3[1]);
          ctx.closePath();
          ctx.fillStyle = `rgba(0,0,0,${(1 - q.light) * 0.85})`;
          ctx.fill();
        }
      } else {
        ctx.beginPath();
        ctx.moveTo(p0[0], p0[1]); ctx.lineTo(p1[0], p1[1]); ctx.lineTo(p2[0], p2[1]); ctx.lineTo(p3[0], p3[1]);
        ctx.closePath();
        const r = Math.min(255, Math.round(q.rgb[0] * q.light));
        const g = Math.min(255, Math.round(q.rgb[1] * q.light));
        const b = Math.min(255, Math.round(q.rgb[2] * q.light));
        ctx.fillStyle = `rgb(${r},${g},${b})`;
        ctx.fill();
        ctx.strokeStyle = `rgba(${r},${g},${b},0.4)`;
        ctx.lineWidth = 0.5;
        ctx.stroke();
      }
      if (wireframe) {
        ctx.beginPath();
        ctx.moveTo(p0[0], p0[1]); ctx.lineTo(p1[0], p1[1]); ctx.lineTo(p2[0], p2[1]); ctx.lineTo(p3[0], p3[1]);
        ctx.closePath();
        ctx.strokeStyle = "rgba(245,197,24,0.5)";
        ctx.lineWidth = 0.85;
        ctx.stroke();
      }
    }

    if (autoSpin) {
      yaw += 0.009;
      rafId = requestAnimationFrame(render);
    }
  };

  render();

  const onDown = (e) => {
    dragging = true;
    autoSpin = false;
    lastX = e.clientX;
    lastY = e.clientY;
    canvas.setPointerCapture?.(e.pointerId);
  };
  const onMove = (e) => {
    if (!dragging) return;
    yaw -= (e.clientX - lastX) * 0.011;
    pitch = Math.max(-1.45, Math.min(1.45, pitch + (e.clientY - lastY) * 0.011));
    lastX = e.clientX;
    lastY = e.clientY;
    render();
  };
  const onUp = (e) => {
    dragging = false;
    canvas.releasePointerCapture?.(e.pointerId);
  };
  const onWheel = (e) => {
    e.preventDefault();
    zoom = Math.max(0.35, Math.min(3.5, zoom * (e.deltaY > 0 ? 0.92 : 1.09)));
    render();
  };

  canvas.addEventListener("pointerdown", onDown);
  canvas.addEventListener("pointermove", onMove);
  canvas.addEventListener("pointerup", onUp);
  canvas.addEventListener("wheel", onWheel, { passive: false });
  const ro = new ResizeObserver(() => { resize(); render(); });
  ro.observe(container);

  return {
    reset() { yaw = isBB ? 2.55 : 0.95; pitch = 0.34; zoom = 1.05; render(); },
    toggleWireframe() { wireframe = !wireframe; render(); return wireframe; },
    toggleSpin() { autoSpin = !autoSpin; if (autoSpin) render(); return autoSpin; },
    destroy() {
      cancelAnimationFrame(rafId);
      ro.disconnect();
      canvas.removeEventListener("pointerdown", onDown);
      canvas.removeEventListener("pointermove", onMove);
      canvas.removeEventListener("pointerup", onUp);
      canvas.removeEventListener("wheel", onWheel);
    },
  };
}
