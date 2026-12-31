import { escHtml } from "./api.js";

const LEGACY_COLORS = {
  "0": "#3b3b3b",
  "1": "#2b4fd6",
  "2": "#25a843",
  "3": "#22a6b3",
  "4": "#cc2e2e",
  "5": "#9e3fd6",
  "6": "#f2a900",
  "7": "#b8b4ab",
  "8": "#78746c",
  "9": "#5578ff",
  "a": "#55ff55",
  "b": "#55ffff",
  "c": "#ff5555",
  "d": "#ff66ff",
  "e": "#ffff55",
  "f": "#f7f5f0",
};

/**
 * Convierte texto con codigos Minecraft (&#RRGGBB, &0-&f, &l, &o, &m, &n, &r) a HTML coloreado seguro.
 */
export function renderMcText(raw, defaultColor = "#f7f5f0") {
  const str = String(raw ?? "");
  if (!str) return "&nbsp;";
  let color = defaultColor;
  let bold = false;
  let italic = false;
  let strike = false;
  let under = false;

  let out = "";
  let i = 0;
  const pushSpan = (txt) => {
    if (!txt) return;
    const dec = [under ? "underline" : "", strike ? "line-through" : ""].filter(Boolean).join(" ");
    const style = [
      `color:${color}`,
      bold ? "font-weight:700" : "",
      italic ? "font-style:italic" : "",
      dec ? `text-decoration:${dec}` : "",
    ].filter(Boolean).join(";");
    out += `<span style="${style}">${escHtml(txt)}</span>`;
  };

  let buf = "";
  while (i < str.length) {
    if ((str[i] === "&" || str[i] === "§") && i + 1 < str.length) {
      if (str[i + 1] === "#" && i + 7 < str.length && /^[0-9a-fA-F]{6}$/.test(str.slice(i + 2, i + 8))) {
        pushSpan(buf);
        buf = "";
        color = `#${str.slice(i + 2, i + 8)}`;
        i += 8;
        continue;
      }
      const code = str[i + 1].toLowerCase();
      if (LEGACY_COLORS[code]) {
        pushSpan(buf);
        buf = "";
        color = LEGACY_COLORS[code];
        bold = false;
        italic = false;
        strike = false;
        under = false;
        i += 2;
        continue;
      }
      if (code === "l") { pushSpan(buf); buf = ""; bold = true; i += 2; continue; }
      if (code === "o") { pushSpan(buf); buf = ""; italic = true; i += 2; continue; }
      if (code === "m") { pushSpan(buf); buf = ""; strike = true; i += 2; continue; }
      if (code === "n") { pushSpan(buf); buf = ""; under = true; i += 2; continue; }
      if (code === "r") { pushSpan(buf); buf = ""; color = defaultColor; bold = italic = strike = under = false; i += 2; continue; }
    }
    buf += str[i];
    i++;
  }
  pushSpan(buf);
  return out || "&nbsp;";
}

/**
 * Sprite real 16x16 / 3D isometrico oficial de Minecraft 1.21.11 servido por /api/mc/icon/.
 */
function renderMaterialToken(material = "") {
  const clean = String(material || "STONE").trim();
  const src = `/api/mc/icon/${encodeURIComponent(clean)}.png`;
  return `<img class="mc-item-sprite" src="${src}" alt="${escHtml(clean)}" title="${escHtml(clean)}" draggable="false" />`;
}

/**
 * Construye el mapa slot -> item desde una spec DeluxeMenus.
 */
function buildSlotMap(spec) {
  const map = new Map();
  const items = spec?.items || {};
  for (const [key, item] of Object.entries(items)) {
    const slots = [];
    if (typeof item.slot === "number") slots.push(item.slot);
    if (Array.isArray(item.slots)) {
      for (const s of item.slots) {
        if (typeof s === "number") slots.push(s);
        else if (typeof s === "string" && s.includes("-")) {
          const [a, b] = s.split("-").map(Number);
          if (!Number.isNaN(a) && !Number.isNaN(b)) {
            for (let k = a; k <= b; k++) slots.push(k);
          }
        }
      }
    }
    for (const s of slots) {
      map.set(s, { key, ...item });
    }
  }
  return map;
}

/**
 * Renderiza el simulador interactivo de cofre Minecraft 9xN (Sin Textura / Con Textura PNG).
 */
export function mountGuiSimulator(root, { projectSlug, previewMeta, onRegenerateTexture, canWrite, toast }) {
  const hasVanilla = Boolean(previewMeta?.menus?.vanilla);
  const hasTextured = Boolean(previewMeta?.menus?.textured && previewMeta?.texture);
  let activeVariant = hasTextured ? "textured" : "vanilla";
  let selectedSlot = null;

  const draw = () => {
    const menuEntry = activeVariant === "textured" ? previewMeta.menus.textured : previewMeta.menus.vanilla;
    const spec = menuEntry?.spec || {};
    const size = Number(spec.size || 54);
    const rows = Math.max(1, Math.min(6, Math.round(size / 9)));
    const slotMap = buildSlotMap(spec);
    const tex = previewMeta.texture;

    if (selectedSlot === null || !slotMap.has(selectedSlot)) {
      // Seleccionar primer item no decorativo por defecto para mostrar su tooltip en el inspector
      const firstReal = Array.from(slotMap.entries()).find(([, it]) => !String(it.material || "").includes("GLASS_PANE"));
      selectedSlot = firstReal ? firstReal[0] : null;
    }
    const selItem = selectedSlot !== null ? slotMap.get(selectedSlot) : null;

    const slotsHtml = Array.from({ length: rows * 9 }, (_, idx) => {
      const it = slotMap.get(idx);
      const isSelected = idx === selectedSlot;
      const isEnchanted = Boolean(it?.enchantments?.length);
      return `
        <button type="button" class="mc-slot ${it ? "has-item" : ""} ${isSelected ? "selected" : ""} ${isEnchanted ? "enchanted" : ""}" data-mc-slot="${idx}">
          ${it ? renderMaterialToken(it.material) : ""}
          ${it && it.amount && it.amount > 1 ? `<span class="mc-amt">${it.amount}</span>` : ""}
          <span class="mc-slot-idx">${idx}</span>
        </button>
      `;
    }).join("");

    let stageHtml = "";
    if (activeVariant === "textured" && tex) {
      const pw = tex.panel_w || 176;
      const ph = tex.panel_h || (rows === 4 ? 186 : 222);
      const cw = tex.canvas_w || 256;
      const gx = ((tex.grid_x ?? 7) / pw) * 100;
      const gy = ((tex.grid_y ?? 17) / ph) * 100;
      const gw = ((9 * (tex.slot_px || 18)) / pw) * 100;
      const gh = ((rows * (tex.slot_px || 18)) / ph) * 100;
      const imgScaleW = (cw / pw) * 100;
      const texUrl = `/api/lab/projects/${encodeURIComponent(projectSlug)}/raw?path=${encodeURIComponent(tex.path)}&t=${tex.updated_at || 1}`;

      stageHtml = `
        <div class="mc-tex-stage" style="aspect-ratio:${pw}/${ph}">
          <img class="mc-tex-bg" src="${texUrl}" alt="Textura GUI Custom" style="width:${imgScaleW}%" />
          <div class="mc-slot-grid mc-slot-grid-overlay" style="left:${gx}%;top:${gy}%;width:${gw}%;height:${gh}%;grid-template-rows:repeat(${rows},1fr)">
            ${slotsHtml}
          </div>
        </div>
      `;
    } else {
      const topH = 17 + rows * 18;
      const ph = topH + 97;
      const gx = (7 / 176) * 100;
      const gy = (17 / ph) * 100;
      const gw = ((9 * 18) / 176) * 100;
      const gh = ((rows * 18) / ph) * 100;
      stageHtml = `
        <div class="mc-ingame-stage" style="aspect-ratio:176/${ph};max-width:528px">
          <img class="mc-stage-bg-vanilla" src="/api/mc/gui/chest/${rows}.png" alt="Cofre Minecraft" draggable="false" />
          <div class="mc-ingame-title" style="left:4.6%;top:${(5.5 / ph) * 100}%">${renderMcText(spec.menu_title || previewMeta.name, "#404040")}</div>
          <div class="mc-ingame-inv-lbl" style="left:4.6%;top:${((topH + 2.5) / ph) * 100}%">Inventario</div>
          <div class="mc-slot-grid mc-slot-grid-overlay" style="left:${gx}%;top:${gy}%;width:${gw}%;height:${gh}%;grid-template-rows:repeat(${rows},1fr)">
            ${slotsHtml}
          </div>
        </div>
      `;
    }

    root.innerHTML = `
      <div class="gui-sim-toolbar">
        <div class="filter-pills">
          ${hasTextured ? `<button class="pill ${activeVariant === "textured" ? "active" : ""}" data-gui-var="textured">Con Textura Custom (ItemsAdder PNG)</button>` : ""}
          ${hasVanilla ? `<button class="pill ${activeVariant === "vanilla" ? "active" : ""}" data-gui-var="vanilla">Sin Textura (GUI Vanilla + Lore)</button>` : ""}
        </div>
        <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
          <span class="badge">${rows} filas · ${size} slots</span>
          <span class="badge">${escHtml(menuEntry?.path || "")}</span>
          ${tex ? `<a class="btn btn-sm" href="/api/lab/projects/${encodeURIComponent(projectSlug)}/raw?path=${encodeURIComponent(tex.path)}" download="${escHtml(projectSlug)}_gui.png">Descargar PNG 256×256</a>` : ""}
        </div>
      </div>

      <div class="gui-sim-grid">
        <div class="panel">
          <div class="panel-header">
            <span>Vista Previa Interactiva Minecraft (${activeVariant === "textured" ? "Textura Custom Pixel-Exact" : "Cofre Vanilla ThunderMC"})</span>
            <span style="font-family:var(--font-mono);font-size:11px;color:var(--text-muted)">Haz clic o pasa el cursor por los slots</span>
          </div>
          <div class="gui-sim-stage-wrap">
            ${stageHtml}
          </div>
          ${activeVariant === "textured" && tex && canWrite ? `
            <div class="gui-tex-controls">
              <div class="field" style="flex:1;min-width:140px">
                <label>Paleta de Modalidad</label>
                <select class="select" id="regen-mod">
                  ${["boxpvp", "survival", "skyblock", "eventos", "lobby"].map((m) => `<option value="${m}" ${m === previewMeta.modality ? "selected" : ""}>${m.toUpperCase()}</option>`).join("")}
                </select>
              </div>
              <div class="field" style="flex:2;min-width:180px">
                <label>Titulo grabado en cabecera PNG</label>
                <input class="input" id="regen-title" value="${escHtml(tex.title || "")}" maxlength="28" />
              </div>
              <button class="btn btn-primary" id="btn-regen-tex" style="align-self:flex-end">Regenerar Textura PNG</button>
            </div>
          ` : ""}
        </div>

        <div class="panel">
          <div class="panel-header">
            <span>Inspector de Slot ${selectedSlot !== null ? `#${selectedSlot}` : ""}</span>
            ${selItem ? `<span style="font-family:var(--font-mono);font-size:11px;color:var(--text-muted)">${escHtml(selItem.key)}</span>` : ""}
          </div>
          <div class="panel-body" style="display:flex;flex-direction:column;gap:14px">
            ${selItem ? `
              <div class="mc-tooltip">
                <div class="mc-tooltip-title">${renderMcText(selItem.display_name || selItem.material)}</div>
                ${(selItem.lore || []).map((line) => `<div class="mc-tooltip-line">${renderMcText(line)}</div>`).join("")}
              </div>

              <div class="slot-meta-box">
                <div><span class="slot-meta-k">Material:</span> <code>${escHtml(selItem.material)}</code></div>
                <div><span class="slot-meta-k">Slot:</span> <code>${selectedSlot}</code> (Fila ${Math.floor(selectedSlot / 9) + 1}, Col ${(selectedSlot % 9) + 1})</div>
                ${selItem.item_flags ? `<div><span class="slot-meta-k">item_flags:</span> <code>${escHtml(selItem.item_flags.join(", "))}</code></div>` : ""}
                ${selItem.left_click_commands ? `
                  <div>
                    <span class="slot-meta-k">Comandos al clic:</span>
                    <div class="slot-cmd-list">${selItem.left_click_commands.map((c) => `<code>${escHtml(c)}</code>`).join("")}</div>
                  </div>
                ` : ""}
                ${selItem.left_click_requirement ? `<div><span class="slot-meta-k">Validacion:</span> <span class="badge badge-ok">Requisitos anti-dupe activos</span></div>` : ""}
              </div>
            ` : `<div style="color:var(--text-muted);font-size:12.5px">Selecciona un slot con item para inspeccionar su tooltip, lore y comandos.</div>`}
          </div>
        </div>
      </div>
    `;

    root.querySelectorAll("[data-gui-var]").forEach((b) =>
      b.addEventListener("click", () => { activeVariant = b.dataset.guiVar; draw(); })
    );
    root.querySelectorAll("[data-mc-slot]").forEach((b) => {
      const idx = Number(b.dataset.mcSlot);
      b.addEventListener("click", () => {
        if (slotMap.has(idx)) { selectedSlot = idx; draw(); }
      });
      b.addEventListener("mouseenter", () => {
        if (slotMap.has(idx) && selectedSlot !== idx) {
          selectedSlot = idx;
          // Actualizacion ligera solo del inspector sin perder foco
          const insp = root.querySelector(".mc-tooltip");
          if (insp) draw();
        }
      });
    });
    root.querySelector("#btn-regen-tex")?.addEventListener("click", async () => {
      const mod = root.querySelector("#regen-mod").value;
      const ttl = root.querySelector("#regen-title").value.trim();
      try {
        const updated = await onRegenerateTexture({ modality: mod, title: ttl });
        if (updated) {
          previewMeta = updated;
          toast("Textura PNG 256x256 regenerada", "ok");
          draw();
        }
      } catch (err) {
        toast(err.message, "err");
      }
    });
  };
  draw();
}
