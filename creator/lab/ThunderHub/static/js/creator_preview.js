import { escHtml } from "./api.js";
import { renderMcText } from "./gui_preview.js";

/**
 * Devuelve la URL local del sprite oficial de Minecraft 1.21.11 (2D item o 3D isometrico de bloque/cabeza).
 */
export function mcIconUrl(material = "STONE") {
  const clean = String(material || "STONE").trim();
  return `/api/mc/icon/${encodeURIComponent(clean)}.png`;
}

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
    for (const s of slots) map.set(s, { key, ...item });
  }
  return map;
}

function getOrCreateFloatingTooltip() {
  let el = document.getElementById("mc-float-tip");
  if (!el) {
    el = document.createElement("div");
    el.id = "mc-float-tip";
    el.className = "mc-float-tip";
    document.body.appendChild(el);
  }
  return el;
}

function hideFloatingTooltip() {
  const el = document.getElementById("mc-float-tip");
  if (el) el.style.display = "none";
}

function renderMcTooltipInner(titleHtml, loreLines = [], extraMeta = "") {
  return `
    <div class="mc-tip-title">${titleHtml}</div>
    ${extraMeta ? `<div class="mc-tip-ench">${extraMeta}</div>` : ""}
    ${(loreLines || []).map((ln) => `<div class="mc-tip-line">${renderMcText(ln)}</div>`).join("")}
  `;
}

export function renderValidatorSummary(report) {
  if (!report || typeof report !== "object") return "";
  const score = Number(report.score_100 ?? 0);
  const passed = Boolean(report.passed);
  const p0 = report.p0_errors || [];
  const p1 = report.p1_warnings || [];
  const checks = report.checks || [];
  const badgeCls = !passed ? "badge-danger" : (score >= 90 ? "badge-ok" : "badge-warn");

  return `
    <div class="cr-val-box">
      <div class="cr-val-head">
        <span class="badge ${badgeCls}">Validador 0-Token: ${score}/100 ${passed ? "OK" : "P0"}</span>
        <span style="font-size:11.5px;color:var(--text-muted)">${p0.length} criticos · ${p1.length} avisos</span>
      </div>
      ${p0.length ? `<div class="cr-val-list cr-val-p0">${p0.map((e) => `<div>P0: ${escHtml(e)}</div>`).join("")}</div>` : ""}
      ${p1.length ? `<div class="cr-val-list cr-val-p1">${p1.map((w) => `<div>P1: ${escHtml(w)}</div>`).join("")}</div>` : ""}
      ${checks.length ? `
        <div class="cr-checks-row">
          ${checks.map((c) => `<span class="cr-chk ${c.ok ? "ok" : "bad"}">${c.ok ? "✓" : "✕"} ${escHtml(c.name)}</span>`).join("")}
        </div>
      ` : ""}
    </div>
  `;
}

function renderMcChestStageHtml(preview, variant = "auto", compact = false) {
  const spec = preview.spec || {};
  const size = Number(preview.size || spec.size || 36);
  const rows = Math.max(1, Math.min(6, Math.round(size / 9)));
  const slotMap = buildSlotMap(spec);
  const hasCustomTex = Boolean(preview.texture_data_url);
  const useTextured = variant === "textured" || (variant === "auto" && hasCustomTex && Boolean(preview.textured));

  const pw = 176;
  const topH = 17 + rows * 18;
  const ph = useTextured ? Number(preview.texture_info?.panel_h || (topH + 97)) : (topH + 97);
  const cw = Number(preview.texture_info?.canvas_w || 256);

  const gx = (7 / pw) * 100;
  const gy = (17 / ph) * 100;
  const gw = ((9 * 18) / pw) * 100;
  const gh = ((rows * 18) / ph) * 100;

  const titleTopPct = (5.5 / ph) * 100;
  const invLblTopPct = ((topH + 2.5) / ph) * 100;

  const cells = Array.from({ length: rows * 9 }, (_, i) => {
    const it = slotMap.get(i);
    const hasGlow = Boolean(it && (it.glow || (Array.isArray(it.enchantments) && it.enchantments.length)));
    const amt = it && Number(it.amount || 1) > 1 ? Number(it.amount) : 0;
    return `
      <div class="mc-ingame-slot ${it ? "occ" : ""} ${hasGlow ? "glint" : ""}" data-preview-slot="${i}">
        ${it ? `<img class="mc-item-sprite" src="${mcIconUrl(it.material)}" alt="${escHtml(it.material)}" draggable="false" />` : ""}
        ${amt ? `<span class="mc-item-amt">${amt}</span>` : ""}
      </div>
    `;
  }).join("");

  const bgHtml = useTextured
    ? `<img class="mc-stage-bg-tex" src="${preview.texture_data_url}" alt="Textura Custom GUI" style="width:${(cw / pw) * 100}%" draggable="false" />`
    : `<img class="mc-stage-bg-vanilla" src="/api/mc/gui/chest/${rows}.png" alt="Cofre Minecraft ${rows} filas" draggable="false" />`;

  const rawTitle = String(preview.vanilla_menu_title || spec.menu_title || preview.title || "Menu");
  const cleanVanillaTitle = rawTitle.includes(":offset_") ? `&0&l|&r &0Menu » &#FFF275${preview.title || "Vista Vanilla"}` : rawTitle;

  return `
    <div class="mc-ingame-wrap ${compact ? "compact" : ""}" data-mc-stage-wrap>
      <div class="mc-ingame-stage" style="aspect-ratio:${pw}/${ph}">
        ${bgHtml}
        ${!useTextured ? `
          <div class="mc-ingame-title" style="left:4.6%;top:${titleTopPct}%">${renderMcText(cleanVanillaTitle, "#404040")}</div>
          <div class="mc-ingame-inv-lbl" style="left:4.6%;top:${invLblTopPct}%">Inventario</div>
        ` : ""}
        <div class="mc-ingame-grid" style="left:${gx}%;top:${gy}%;width:${gw}%;height:${gh}%;grid-template-rows:repeat(${rows}, 1fr)">
          ${cells}
        </div>
      </div>
    </div>
  `;
}

export function renderArtifactPreviewHtml(creatorSlug, preview, compact = false) {
  if (!preview || typeof preview !== "object") {
    return `<div class="cr-preview-empty">Sin vista previa disponible.</div>`;
  }

  if (creatorSlug === "menus" || preview.kind === "menu") {
    const spec = preview.spec || {};
    const size = Number(preview.size || spec.size || 36);
    const rows = Math.max(1, Math.min(6, Math.round(size / 9)));
    const slotMap = buildSlotMap(spec);
    const firstItem = Array.from(slotMap.entries()).find(([, it]) => !String(it.material || "").includes("GLASS_PANE"));
    const sample = firstItem ? firstItem[1] : null;
    const sampleSlot = firstItem ? firstItem[0] : null;
    const hasCustomTex = Boolean(preview.texture_data_url);
    const defaultVar = (hasCustomTex && preview.textured) ? "textured" : "vanilla";

    return `
      <div class="cr-menu-prev ${compact ? "compact" : ""}" data-menu-preview-root data-active-var="${defaultVar}">
        <div class="cr-menu-prev-head">
          <span class="badge badge-ok">Vista Minecraft 1.21.11 · ${rows}×9 (${size})</span>
          ${hasCustomTex ? `
            <div style="display:flex;gap:4px">
              <button type="button" class="btn btn-sm ${defaultVar === "textured" ? "btn-primary" : ""}" data-switch-gui-var="textured">Textura Custom</button>
              <button type="button" class="btn btn-sm ${defaultVar === "vanilla" ? "btn-primary" : ""}" data-switch-gui-var="vanilla">Vanilla / Bedrock</button>
            </div>
          ` : `<span style="font-size:11px;color:var(--text-muted)">Pasa el raton por los slots para ver tooltips</span>`}
        </div>

        <div data-stage-slot>
          ${renderMcChestStageHtml(preview, defaultVar, compact)}
        </div>

        ${sample ? `
          <div class="mc-ingame-tip-dock" data-slot-tooltip>
            <div class="mc-tip-dock-head">Slot #${sampleSlot} · <code>${escHtml(sample.material)}</code> (${escHtml(sample.key)})</div>
            <div class="mc-tooltip-real">
              ${renderMcTooltipInner(renderMcText(sample.display_name || sample.key), (sample.lore || []).slice(0, compact ? 7 : 16))}
            </div>
          </div>
        ` : ""}
      </div>
    `;
  }

  if (creatorSlug === "items" || preview.kind === "item") {
    const cm = preview.combat_math || {};
    const mathChips = cm.category === "weapon"
      ? [
          `Golpe: ${cm.hit_damage ?? "?"}`,
          `DPS: ${cm.raw_dps ?? "?"}`,
          `TTK PvP: ${cm.ttk_pvp_seconds ?? "?"}s`,
          `TTK Mob 80HP: ${cm.ttk_mob_80hp_seconds ?? "?"}s`,
        ]
      : [
          `Armadura: ${cm.armor ?? 0}`,
          `+HP: ${cm.max_health_bonus ?? 0}`,
          `Mitig: ${cm.mitigation_pct ?? 0}%`,
          `EHP: ${cm.estimated_ehp ?? 20}`,
        ];
    const enchs = Object.entries(preview.enchantments || {});
    const enchHtml = enchs.map(([k, v]) => `${escHtml(k.replaceAll("_", " "))} ${v}`).join(" · ");
    const hasGlint = enchs.length > 0;

    return `
      <div class="cr-item-prev">
        <div class="cr-math-strip">
          <span class="badge badge-accent">${escHtml(preview.rarity || "EPICA")}</span>
          <span class="badge">${escHtml(preview.material || "ITEM")}</span>
          ${mathChips.map((c) => `<span class="badge">${escHtml(c)}</span>`).join("")}
        </div>
        <div class="mc-item-showcase">
          <div class="mc-showcase-slot ${hasGlint ? "glint" : ""}" title="${escHtml(preview.material || "ITEM")}">
            <img class="mc-item-sprite" src="${mcIconUrl(preview.material || "DIAMOND_SWORD")}" alt="${escHtml(preview.material || "")}" draggable="false" />
          </div>
          <div class="mc-tooltip-real" style="flex:1;min-width:0">
            ${renderMcTooltipInner(renderMcText(preview.display_name || preview.name), preview.lore || [], enchHtml)}
          </div>
        </div>
      </div>
    `;
  }

  if (preview.kind === "npc_dialogue") {
    const turns = preview.turns || [];
    return `
      <div class="cr-npc-prev">
        <div class="mc-hud-stage">
          <div class="mc-hud-actionbar-list">
            ${turns.map((t, idx) => `
              <div class="mc-hud-ab-row">
                <span class="mc-hud-ab-text">${renderMcText(t.actionbar)}</span>
                <span class="badge">${t.visible_chars}ch · ~${t.duration_sec}s</span>
              </div>
            `).join("")}
          </div>
          <div class="mc-hud-hotbar-wrap">
            <img class="mc-hud-hotbar-img" src="/api/mc/gui/hotbar.png" alt="Hotbar Minecraft" draggable="false" />
          </div>
        </div>
      </div>
    `;
  }

  // Lore estandar con slot real + tooltip oficial de Minecraft
  return `
    <div class="mc-item-showcase">
      <div class="mc-showcase-slot glint" title="ENCHANTED_BOOK">
        <img class="mc-item-sprite" src="${mcIconUrl("ENCHANTED_BOOK")}" alt="Lore" draggable="false" />
      </div>
      <div class="mc-tooltip-real" style="flex:1;min-width:0">
        ${renderMcTooltipInner(renderMcText(preview.display_name || preview.title || "Lore"), preview.lore || [])}
      </div>
    </div>
  `;
}

/**
 * Conecta hover con tooltip flotante real de Minecraft + seleccion por clic + cambio Vanilla/Textura.
 */
export function wireMenuPreviewInteractions(rootEl, preview, compact = false) {
  if (!rootEl || !preview || !preview.spec) return;
  const slotMap = buildSlotMap(preview.spec);
  const floatTip = getOrCreateFloatingTooltip();

  const bindSlots = () => {
    const dockEl = rootEl.querySelector("[data-slot-tooltip]");
    rootEl.querySelectorAll("[data-preview-slot]").forEach((cell) => {
      const idx = Number(cell.dataset.previewSlot);
      const it = slotMap.get(idx);
      if (!it) return;

      const tipHtml = renderMcTooltipInner(
        renderMcText(it.display_name || it.key),
        it.lore || []
      );

      const moveTip = (e) => {
        floatTip.style.display = "block";
        const pad = 14;
        const rect = floatTip.getBoundingClientRect();
        let x = e.clientX + pad;
        let y = e.clientY - 12;
        if (x + rect.width > window.innerWidth - 10) x = Math.max(8, e.clientX - rect.width - pad);
        if (y + rect.height > window.innerHeight - 10) y = Math.max(8, window.innerHeight - rect.height - 10);
        if (y < 8) y = 8;
        floatTip.style.left = `${x}px`;
        floatTip.style.top = `${y}px`;
      };

      cell.addEventListener("mouseenter", (e) => {
        floatTip.innerHTML = tipHtml;
        moveTip(e);
      });
      cell.addEventListener("mousemove", moveTip);
      cell.addEventListener("mouseleave", hideFloatingTooltip);

      cell.addEventListener("click", (e) => {
        e.stopPropagation();
        rootEl.querySelectorAll("[data-preview-slot].sel").forEach((c) => c.classList.remove("sel"));
        cell.classList.add("sel");
        if (dockEl) {
          dockEl.innerHTML = `
            <div class="mc-tip-dock-head">Slot #${idx} · <code>${escHtml(it.material)}</code> (${escHtml(it.key)})</div>
            <div class="mc-tooltip-real">${tipHtml}</div>
          `;
        }
      });
    });
  };

  rootEl.querySelectorAll("[data-switch-gui-var]").forEach((btn) => {
    btn.addEventListener("click", (e) => {
      e.stopPropagation();
      const targetVar = btn.dataset.switchGuiVar;
      const stageSlot = rootEl.querySelector("[data-stage-slot]");
      if (!stageSlot) return;
      stageSlot.innerHTML = renderMcChestStageHtml(preview, targetVar, compact);
      rootEl.querySelectorAll("[data-switch-gui-var]").forEach((b) => {
        b.classList.toggle("btn-primary", b.dataset.switchGuiVar === targetVar);
      });
      bindSlots();
    });
  });

  bindSlots();
}
