import { api, downloadBase64, escHtml, fmtBytes, fmtDate } from "../api.js";
import { mountGuiSimulator } from "../gui_preview.js";
import { icons } from "../icons.js";
import { renderMarkdown } from "../markdown.js";

function renderLabTree(nodes, activePath) {
  if (!nodes || !nodes.length) return `<div style="padding:12px;color:var(--text-muted);font-size:12px">Carpeta vacia.</div>`;
  const walk = (list) =>
    list
      .map((n) => {
        if (n.type === "dir") {
          return `<div><div class="tree-row tree-dir">${icons.folder}<span>${escHtml(n.name)}</span></div><div class="tree-children">${walk(n.children || [])}</div></div>`;
        }
        return `<button class="tree-row ${n.path === activePath ? "active" : ""}" data-lab-file="${escHtml(n.path)}">${icons.file}<span>${escHtml(n.name)}</span></button>`;
      })
      .join("");
  return walk(nodes);
}

function firstFile(nodes) {
  for (const n of nodes || []) {
    if (n.type === "file") return n.path;
    const sub = firstFile(n.children);
    if (sub) return sub;
  }
  return null;
}

function treeHasFile(nodes, target) {
  for (const n of nodes || []) {
    if (n.type === "file" && n.path === target) return true;
    if (n.type === "dir" && treeHasFile(n.children, target)) return true;
  }
  return false;
}

const PRESETS = {
  boxpvp_levels: {
    name: "ThunderBoxLevels",
    modality: "boxpvp",
    archetype: "levels",
    gui_mode: "both",
    gui_rows: 6,
    levels_count: 25,
    target_server: "pruebas",
    integrations: ["PlaceholderAPI", "Vault", "ItemsAdder", "DeluxeMenus", "WorldGuard", "Floodgate", "SQLite"],
    prompt: "Plugin de niveles para BoxPvP con 25 niveles y 5 rangos (Aspirante a Leyenda). Gana XP por kills en arena con bonus por racha, asistencias >=30% dano, minado en minas BoxPvP y captura de KoTH. Hitos con recompensas cada 5 niveles, sistema de prestigio, anti-kill-farming (cooldown 180s + bloqueo misma IP) y menus GUI sin textura y con textura custom estilo Thunder.",
  },
  survival_shop: {
    name: "ThunderMarketPro",
    modality: "survival",
    archetype: "economy",
    gui_mode: "both",
    gui_rows: 6,
    levels_count: 20,
    target_server: "pruebas",
    integrations: ["PlaceholderAPI", "Vault", "ItemsAdder", "DeluxeMenus", "Floodgate", "SQLite"],
    prompt: "Sistema de mercado avanzado y tienda por calidades (SUPER a DIVINA) para Survival RPG usando las 4 divisas canonicas (Dinero, Almas, Zafiros, XP), con boton de economia multimoneda y versiones GUI sin textura y con textura custom.",
  },
  skyblock_ranks: {
    name: "ThunderSkyLevels",
    modality: "skyblock",
    archetype: "levels",
    gui_mode: "textured",
    gui_rows: 6,
    levels_count: 30,
    target_server: "pruebas",
    integrations: ["PlaceholderAPI", "Vault", "ItemsAdder", "DeluxeMenus", "Floodgate", "SQLite"],
    prompt: "Progresion de niveles de isla para Skyblock con recompensas por hitos (borde de isla, slots de miembros, generadores y llaves), menu con textura custom paleta cian/oro y fallback automatico para Bedrock.",
  },
  gui_only_menu: {
    name: "MenuRecompensasBoxPvP",
    modality: "boxpvp",
    archetype: "gui_only",
    gui_mode: "both",
    gui_rows: 4,
    levels_count: 15,
    target_server: "pruebas",
    integrations: ["PlaceholderAPI", "ItemsAdder", "DeluxeMenus", "Floodgate"],
    prompt: "Solo configuracion de menus GUI (sin codigo Java) con variante sin textura completa con lore ThunderMC y variante con textura custom PNG 256x256 para ItemsAdder.",
  },
};

const ALL_INTEGRATIONS = ["PlaceholderAPI", "Vault", "ItemsAdder", "DeluxeMenus", "WorldGuard", "MythicMobs", "FancyNpcs", "Floodgate", "SQLite"];

export async function renderLabView(container, ctx) {
  const { user, subSlug, toast, openModal, closeModal, navigate } = ctx;
  const canLab = user.permissions.includes("write:lab");
  const canModels = user.permissions.includes("write:models");
  const isAdmin = user.permissions.includes("delete:any");

  // mode: architect | brain | projects | project | converter
  let mode = subSlug ? "project" : "architect";
  let [projectsData, brainData] = await Promise.all([
    api("/api/lab/projects"),
    api("/api/architect/brain"),
  ]);

  let activeProj = subSlug || null;
  let projDetail = activeProj ? await api(`/api/lab/projects/${activeProj}`).catch(() => null) : null;
  let projSubTab = "files"; // preview | files
  let projPreviewMeta = null;
  let activeFile = null;
  let fileContent = "";
  let previewMd = false;
  let imgZoom = 2;
  let lintMsg = "";
  let convertResults = [];

  // Estado del formulario Architect (arranca pre-configurado con ejemplo BoxPvP limpio)
  let formState = { ...PRESETS.boxpvp_levels };
  let generating = false;

  // Estado del Cerebro ADN
  let brainDomain = "";
  let activeRuleSlug = brainData.rules[0]?.slug || null;
  let editingRule = false;

  const loadLabFile = async (p) => {
    activeFile = p;
    lintMsg = "";
    if (!p || !activeProj) { fileContent = ""; return; }
    if (/\.(png|jpg|jpeg|webp)$/i.test(p)) {
      fileContent = "";
      return;
    }
    try {
      const f = await api(`/api/lab/projects/${activeProj}/file?path=${encodeURIComponent(p)}`);
      fileContent = f.content;
    } catch {
      fileContent = "";
    }
  };

  const openProjectBySlug = async (slug, preferPreview = true) => {
    activeProj = slug;
    projDetail = await api(`/api/lab/projects/${slug}`);
    projPreviewMeta = null;
    if (treeHasFile(projDetail.tree, "gui_preview.json")) {
      try {
        const pf = await api(`/api/lab/projects/${slug}/file?path=gui_preview.json`);
        projPreviewMeta = JSON.parse(pf.content);
      } catch {
        projPreviewMeta = null;
      }
    }
    projSubTab = preferPreview && projPreviewMeta ? "preview" : "files";
    await loadLabFile(firstFile(projDetail.tree));
    mode = "project";
    previewMd = false;
  };

  if (activeProj && projDetail) {
    await openProjectBySlug(activeProj, true);
  }

  const draw = () => {
    let body = "";
    const bc = brainData.counts;

    if (mode === "architect") {
      const willBuild = [
        ...(formState.gui_mode !== "textured" ? [`Menu DeluxeMenus sin textura (menus/${formState.name.toLowerCase().replace(/[^a-z0-9]+/g, "-")}_vanilla.yml) con lore ThunderMC, item_flags y calidades`] : []),
        ...(formState.gui_mode !== "vanilla" ? [`Textura PNG pixel-art 256×256 alineada 1:1 al cofre (${formState.gui_rows} filas, paleta ${formState.modality.toUpperCase()})`, `Config ItemsAdder font_images + Menu DeluxeMenus con textura + fallback Bedrock`] : []),
        ...(formState.archetype !== "gui_only" ? [`Scaffold Java 21 / Paper 1.21.11 (pom.xml, plugin.yml, SQLite WAL async, bitmask anti-dupe, listeners, PapiExpansion)`] : []),
        `Auditoria Red Teaming especifica (${formState.modality.toUpperCase()} + Pruebas/Survival)`,
        `Contexto Maestro IA (docs/AI_HANDOFF_CONTEXT.md) con las ${bc.brain_rules_active} reglas activas del Cerebro ADN`,
        `Simulador visual interactivo 9×${formState.gui_rows} dentro del navegador`,
      ];

      body = `
        <div class="brain-pulse-bar">
          <span><strong>Cerebro ADN conectado:</strong> ${bc.brain_rules_active} reglas activas</span>
          <span><strong>Ecosistema vivo:</strong> ${bc.plugins_total} plugins (${bc.plugins_pruebas} Pruebas · ${bc.plugins_survival} Survival)</span>
          <span><strong>Assets:</strong> ${bc.models_total} modelos 3D · ${bc.skills_total} skills</span>
        </div>

        <div class="architect-grid">
          <div class="panel">
            <div class="panel-header">
              <span>Forja de Prototipos Thunder Architect</span>
              <div style="display:flex;gap:6px;flex-wrap:wrap">
                <button class="btn btn-sm" data-preset="boxpvp_levels">Ej: Niveles BoxPvP</button>
                <button class="btn btn-sm" data-preset="survival_shop">Ej: Mercado Survival</button>
                <button class="btn btn-sm" data-preset="skyblock_ranks">Ej: Skyblock Textura</button>
                <button class="btn btn-sm" data-preset="gui_only_menu">Ej: Solo Menus GUI</button>
              </div>
            </div>
            <div class="panel-body" style="display:flex;flex-direction:column;gap:14px">
              <div style="display:grid;grid-template-columns:1.3fr 1fr 1fr;gap:10px">
                <div class="field">
                  <label>Nombre del Plugin / Prototipo</label>
                  <input class="input" id="arch-name" value="${escHtml(formState.name)}" placeholder="Ej. ThunderBoxLevels" />
                </div>
                <div class="field">
                  <label>Modalidad ThunderMC</label>
                  <select class="select" id="arch-mod">
                    <option value="boxpvp" ${formState.modality === "boxpvp" ? "selected" : ""}>BoxPvP</option>
                    <option value="survival" ${formState.modality === "survival" ? "selected" : ""}>Survival RPG</option>
                    <option value="skyblock" ${formState.modality === "skyblock" ? "selected" : ""}>Skyblock</option>
                    <option value="eventos" ${formState.modality === "eventos" ? "selected" : ""}>Eventos / Temporada</option>
                    <option value="lobby" ${formState.modality === "lobby" ? "selected" : ""}>Lobby / Network</option>
                  </select>
                </div>
                <div class="field">
                  <label>Tipo de Sistema</label>
                  <select class="select" id="arch-type">
                    <option value="levels" ${formState.archetype === "levels" ? "selected" : ""}>Plugin Niveles / Progresion</option>
                    <option value="economy" ${formState.archetype === "economy" ? "selected" : ""}>Plugin Economia / Mercado</option>
                    <option value="combat" ${formState.archetype === "combat" ? "selected" : ""}>Plugin Combate / Arena / Boss</option>
                    <option value="gui_only" ${formState.archetype === "gui_only" ? "selected" : ""}>Solo Menus GUI (sin Java)</option>
                  </select>
                </div>
              </div>

              <div class="field">
                <label>Describe que debe hacer (mecanicas, fuentes de XP, recompensas, estilo)</label>
                <textarea class="textarea" id="arch-prompt" style="min-height:92px;font-family:var(--font-sans)">${escHtml(formState.prompt)}</textarea>
              </div>

              <div style="display:grid;grid-template-columns:1.6fr 0.9fr 0.8fr 0.9fr;gap:10px">
                <div class="field">
                  <label>Estilo de Menus GUI</label>
                  <select class="select" id="arch-guimode">
                    <option value="both" ${formState.gui_mode === "both" ? "selected" : ""}>Ambos (Sin textura + Con textura PNG)</option>
                    <option value="vanilla" ${formState.gui_mode === "vanilla" ? "selected" : ""}>Sin textura (GUI Vanilla + Lore completo)</option>
                    <option value="textured" ${formState.gui_mode === "textured" ? "selected" : ""}>Con textura Custom (PNG 256×256 + ItemsAdder)</option>
                  </select>
                </div>
                <div class="field">
                  <label>Tamano GUI</label>
                  <select class="select" id="arch-rows">
                    <option value="6" ${Number(formState.gui_rows) === 6 ? "selected" : ""}>6 filas (54 slots)</option>
                    <option value="4" ${Number(formState.gui_rows) === 4 ? "selected" : ""}>4 filas (36 slots)</option>
                  </select>
                </div>
                <div class="field">
                  <label>Niveles / Hitos</label>
                  <input class="input" type="number" min="5" max="60" id="arch-levels" value="${formState.levels_count}" />
                </div>
                <div class="field">
                  <label>Servidor Destino</label>
                  <select class="select" id="arch-srv">
                    <option value="pruebas" ${formState.target_server === "pruebas" ? "selected" : ""}>Pruebas (Sandbox)</option>
                    <option value="survival" ${formState.target_server === "survival" ? "selected" : ""}>Survival (Prod)</option>
                    <option value="boxpvp" ${formState.target_server === "boxpvp" ? "selected" : ""}>BoxPvP (Nuevo)</option>
                  </select>
                </div>
              </div>

              <div class="field">
                <label>Integraciones del Ecosistema Thunder</label>
                <div class="integ-checks">
                  ${ALL_INTEGRATIONS.map((ig) => `
                    <label class="integ-chip ${formState.integrations.includes(ig) ? "checked" : ""}">
                      <input type="checkbox" data-arch-integ="${escHtml(ig)}" ${formState.integrations.includes(ig) ? "checked" : ""} />
                      <span>${escHtml(ig)}</span>
                    </label>
                  `).join("")}
                </div>
              </div>

              <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;padding-top:6px;border-top:1px solid var(--border-subtle)">
                <span style="font-size:12px;color:var(--text-muted)">Aplica automaticamente el ADN Thunder y genera archivos + textura + preview interactivo.</span>
                <button class="btn btn-primary" id="btn-run-architect" ${!canLab || generating ? "disabled" : ""}>
                  ${icons.flask} ${generating ? "Forjando prototipo..." : "Generar Prototipo Thunder"}
                </button>
              </div>
            </div>
          </div>

          <div class="panel">
            <div class="panel-header"><span>Salidas que generara la Forja</span></div>
            <div class="panel-body" style="display:flex;flex-direction:column;gap:12px">
              <div class="arch-checklist">
                ${willBuild.map((item) => `<div class="arch-check-row">${icons.check}<span>${escHtml(item)}</span></div>`).join("")}
              </div>

              <div style="padding-top:10px;border-top:1px solid var(--border-subtle)">
                <div style="font-size:11.5px;font-weight:600;color:var(--text-secondary);margin-bottom:6px">Plugins activos tenidos en cuenta (Pruebas):</div>
                <div style="display:flex;flex-wrap:wrap;gap:4px">
                  ${brainData.pruebas_plugins.slice(0, 14).map((p) => `<span class="badge">${escHtml(p)}</span>`).join("")}
                  ${brainData.pruebas_plugins.length > 14 ? `<span class="badge">+${brainData.pruebas_plugins.length - 14} mas</span>` : ""}
                </div>
              </div>
            </div>
          </div>
        </div>
      `;
    } else if (mode === "brain") {
      const domains = brainData.domains || {};
      const filteredRules = brainData.rules.filter((r) => !brainDomain || r.domain === brainDomain);
      const curRule = filteredRules.find((r) => r.slug === activeRuleSlug) || filteredRules[0] || null;
      if (curRule) activeRuleSlug = curRule.slug;

      body = `
        <div class="brain-pulse-bar">
          <span><strong>Cerebro ADN Vivo:</strong> ${bc.brain_rules_active}/${bc.brain_rules_total} reglas activas</span>
          <span><strong>Skill sincronizada:</strong> <code>thunder-ecosystem-architect</code></span>
          <div style="margin-left:auto;display:flex;gap:8px;flex-wrap:wrap">
            <button class="btn btn-sm" id="btn-copy-brain">${icons.copy} Copiar Prompt Maestro del Cerebro</button>
            ${canLab ? `<button class="btn btn-primary btn-sm" id="btn-new-rule">${icons.plus} Nueva Regla / Leccion</button>` : ""}
          </div>
        </div>

        <div class="toolbar-row">
          <div class="filter-pills">
            <button class="pill ${!brainDomain ? "active" : ""}" data-bdom="">Todos (${brainData.rules.length})</button>
            ${Object.entries(domains).map(([k, lbl]) => {
              const cnt = brainData.rules.filter((r) => r.domain === k).length;
              return `<button class="pill ${brainDomain === k ? "active" : ""}" data-bdom="${escHtml(k)}">${escHtml(lbl)} (${cnt})</button>`;
            }).join("")}
          </div>
        </div>

        <div class="split-workspace" style="grid-template-columns:300px minmax(0,1fr)">
          <div class="panel">
            <div class="panel-header"><span>Reglas y Estandares (${filteredRules.length})</span></div>
            <div class="tree" style="max-height:68vh">
              ${filteredRules.map((r) => `
                <button class="brain-rule-row ${r.slug === curRule?.slug ? "active" : ""} ${!r.is_active ? "inactive" : ""}" data-select-rule="${escHtml(r.slug)}">
                  <div class="brain-rule-top">
                    <span class="brain-rule-title">${escHtml(r.title)}</span>
                    <span class="plugin-version">P${r.priority}</span>
                  </div>
                  <div class="brain-rule-sub">${escHtml(domains[r.domain] || r.domain)}${!r.is_active ? " · INACTIVA" : ""}</div>
                </button>
              `).join("") || `<div style="padding:14px;color:var(--text-muted);font-size:12px">Sin reglas en este dominio.</div>`}
            </div>
          </div>

          <div class="panel">
            ${curRule ? `
              <div class="panel-header">
                <div>
                  <span>${escHtml(curRule.title)}</span>
                  <span style="margin-left:8px;font-family:var(--font-mono);font-size:11px;color:var(--text-muted)">${escHtml(curRule.slug)}</span>
                </div>
                <div style="display:flex;gap:6px">
                  ${canLab && !editingRule ? `<button class="btn btn-sm" id="btn-toggle-rule">${curRule.is_active ? "Desactivar" : "Activar"}</button>` : ""}
                  ${canLab && !editingRule ? `<button class="btn btn-sm" id="btn-edit-rule">${icons.edit} Editar</button>` : ""}
                  ${canLab && editingRule ? `<button class="btn btn-sm" id="btn-cancel-rule">Cancelar</button><button class="btn btn-primary btn-sm" id="btn-save-rule">Guardar en Cerebro</button>` : ""}
                  ${isAdmin && !editingRule ? `<button class="btn btn-danger btn-sm btn-icon" id="btn-del-rule">${icons.trash}</button>` : ""}
                </div>
              </div>
              ${editingRule ? `
                <div class="panel-body" style="display:flex;flex-direction:column;gap:12px">
                  <div style="display:grid;grid-template-columns:2fr 1.2fr 0.6fr;gap:10px">
                    <div class="field"><label>Titulo</label><input class="input" id="er-title" value="${escHtml(curRule.title)}" /></div>
                    <div class="field">
                      <label>Dominio</label>
                      <select class="select" id="er-domain">
                        ${Object.entries(domains).map(([k, lbl]) => `<option value="${escHtml(k)}" ${k === curRule.domain ? "selected" : ""}>${escHtml(lbl)}</option>`).join("")}
                      </select>
                    </div>
                    <div class="field"><label>Prioridad</label><input class="input" type="number" min="1" max="100" id="er-prio" value="${curRule.priority}" /></div>
                  </div>
                  <div class="field"><label>Resumen corto</label><input class="input" id="er-summary" value="${escHtml(curRule.summary || "")}" /></div>
                  <div class="field"><label>Especificacion / Reglas (Markdown)</label><textarea class="code-editor" id="er-content" style="min-height:380px;border:1px solid var(--border-default);border-radius:var(--radius-md)">${escHtml(curRule.content)}</textarea></div>
                </div>
              ` : `
                <div class="md-body">
                  <div style="display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px">
                    <span class="badge">${escHtml(domains[curRule.domain] || curRule.domain)}</span>
                    <span class="badge">Prioridad ${curRule.priority}</span>
                    <span class="badge ${curRule.is_active ? "badge-ok" : ""}">${curRule.is_active ? "Activa en Forja & Skill" : "Inactiva"}</span>
                    <span class="plugin-version" style="margin-left:auto">${escHtml(curRule.updated_by)} · ${fmtDate(curRule.updated_at)}</span>
                  </div>
                  ${curRule.summary ? `<p style="color:var(--text-secondary);margin-top:0">${escHtml(curRule.summary)}</p>` : ""}
                  ${renderMarkdown(curRule.content).html}
                </div>
              `}
            ` : `<div class="empty-state" style="margin:16px"><h3>Selecciona una regla</h3></div>`}
          </div>
        </div>
      `;
    } else if (mode === "converter") {
      body = `
        <div class="panel">
          <div class="panel-header"><span>Conversor y Optimizador Batch .bbmodel (ItemsAdder + ModelEngine R4)</span></div>
          <div class="panel-body" style="display:flex;flex-direction:column;gap:14px">
            <div style="display:grid;grid-template-columns:repeat(auto-fit,minmax(200px,1fr));gap:12px">
              <div class="field">
                <label>Destino</label>
                <select class="select" id="conv-target">
                  <option value="auto">Automatico (ItemsAdder / MEG R4)</option>
                  <option value="itemsadder">Forzar ItemsAdder 4.0.18</option>
                  <option value="modelengine">Forzar ModelEngine R4.2.0</option>
                </select>
              </div>
              <div class="field">
                <label>Namespace ItemsAdder</label>
                <input class="input" id="conv-ns" value="thunder_weapons" />
              </div>
              <div class="field">
                <label>Material base (opcional)</label>
                <input class="input" id="conv-mat" placeholder="Automatico segun nombre" />
              </div>
              <div class="field">
                <label>Publicar en Catalogo</label>
                <select class="select" id="conv-save">
                  <option value="true">Si, guardar en Modelos 3D</option>
                  <option value="false">No, solo convertir y descargar ZIP</option>
                </select>
              </div>
            </div>

            <div class="dropzone" id="bb-dropzone">
              <div style="margin-bottom:6px;color:var(--accent)">${icons.upload}</div>
              <div style="font-weight:600">Arrastra uno o varios archivos .bbmodel aqui o haz clic para seleccionar</div>
              <div style="font-size:12px;color:var(--text-muted);margin-top:4px">Convierte BB 5.0 -> 4.10, purga reference_images, aplica inflate/box_uv y comprime PNGs sin perdida.</div>
              <input type="file" id="bb-file-input" accept=".bbmodel" multiple style="display:none" />
            </div>

            <div id="conv-status"></div>

            ${convertResults.length ? `
              <table class="data-table">
                <thead><tr><th>Modelo</th><th>Destino</th><th>Original</th><th>Optimizado</th><th>Ahorro</th><th>Comando</th><th></th></tr></thead>
                <tbody>
                  ${convertResults.map((r, i) => `
                    <tr>
                      <td style="font-weight:600">${escHtml(r.name)}</td>
                      <td><span class="badge ${r.target === "modelengine" ? "badge-info" : "badge-accent"}">${escHtml(r.target)}</span></td>
                      <td style="font-family:var(--font-mono)">${fmtBytes(r.source_bytes)}</td>
                      <td style="font-family:var(--font-mono)">${fmtBytes(r.optimized_bytes)}</td>
                      <td><span class="badge badge-ok">${r.savings_pct >= 0 ? `-${r.savings_pct}%` : `+${Math.abs(r.savings_pct)}%`}</span></td>
                      <td><code style="font-family:var(--font-mono);font-size:11.5px;color:var(--accent)">${escHtml(r.command)}</code></td>
                      <td style="text-align:right;white-space:nowrap">
                        <button class="btn btn-sm" data-dl-conv="${i}">${icons.download} ZIP</button>
                        ${r.saved_to_catalog ? `<button class="btn btn-ghost btn-sm" data-go-model="${escHtml(r.slug)}">Ver 3D</button>` : ""}
                      </td>
                    </tr>
                  `).join("")}
                </tbody>
              </table>
            ` : ""}
          </div>
        </div>
      `;
    } else if (mode === "project" && projDetail) {
      const pr = projDetail.project;
      const isMd = (activeFile || "").toLowerCase().endsWith(".md");
      const isImg = /\.(png|jpg|jpeg|webp)$/i.test(activeFile || "");
      const hasHandoff = treeHasFile(projDetail.tree, "docs/AI_HANDOFF_CONTEXT.md");

      body = `
        <div style="display:flex;align-items:center;justify-content:space-between;gap:12px;margin-bottom:14px;flex-wrap:wrap">
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
            <button class="btn btn-ghost btn-sm" id="btn-lab-list">${icons.arrowLeft} Proyectos</button>
            <h2 style="margin:0;font-size:17px">${escHtml(pr.name)}</h2>
            <span class="badge">${escHtml(pr.kind)}</span>
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap">
            ${projPreviewMeta ? `
              <div class="filter-pills">
                <button class="pill ${projSubTab === "preview" ? "active" : ""}" data-proj-sub="preview">Preview GUI & Textura</button>
                <button class="pill ${projSubTab === "files" ? "active" : ""}" data-proj-sub="files">Archivos & Codigo</button>
              </div>
            ` : ""}
            ${hasHandoff ? `<button class="btn btn-sm" id="btn-copy-handoff">${icons.copy} Copiar Contexto IA</button>` : ""}
            <a class="btn btn-sm" href="/api/lab/projects/${escHtml(activeProj)}/download">${icons.download} ZIP</a>
            ${canLab ? `<button class="btn btn-sm" id="btn-lab-upload">${icons.upload} Subir</button>` : ""}
            ${isAdmin ? `<button class="btn btn-danger btn-sm btn-icon" id="btn-lab-del-proj">${icons.trash}</button>` : ""}
          </div>
        </div>

        ${projSubTab === "preview" && projPreviewMeta ? `
          <div id="gui-sim-mount"></div>
        ` : `
          <div class="split-workspace">
            <div class="panel">
              <div class="panel-header">
                <span>Archivos</span>
                ${canLab ? `<button class="btn btn-sm" id="btn-lab-newfile">${icons.plus} Archivo</button>` : ""}
              </div>
              <div class="tree">${renderLabTree(projDetail.tree, activeFile)}</div>
            </div>

            <div class="panel">
              <div class="panel-header">
                <span style="font-family:var(--font-mono);font-size:12px">${escHtml(activeFile || "Sin archivo")}</span>
                <div style="display:flex;gap:6px">
                  ${isImg ? `
                    <button class="btn btn-sm" data-img-z="1">1×</button>
                    <button class="btn btn-sm" data-img-z="2">2×</button>
                    <button class="btn btn-sm" data-img-z="3">3×</button>
                    <a class="btn btn-sm" href="/api/lab/projects/${escHtml(activeProj)}/raw?path=${encodeURIComponent(activeFile)}" download>${icons.download} PNG</a>
                  ` : ""}
                  ${isMd ? `<button class="btn btn-sm" id="btn-toggle-md">${previewMd ? "Editor" : "Preview MD"}</button>` : ""}
                  ${canLab && activeFile && !isImg ? `<button class="btn btn-primary btn-sm" id="btn-lab-save">Guardar (Ctrl+S)</button>` : ""}
                  ${canLab && activeFile ? `<button class="btn btn-danger btn-sm btn-icon" id="btn-lab-delfile">${icons.trash}</button>` : ""}
                </div>
              </div>
              ${lintMsg ? `<div class="alert alert-warn" style="margin:10px 14px 0">${escHtml(lintMsg)}</div>` : ""}
              ${isImg ? `
                <div class="png-viewer-box">
                  <img src="/api/lab/projects/${escHtml(activeProj)}/raw?path=${encodeURIComponent(activeFile)}&t=${Date.now()}"
                       style="width:${256 * imgZoom}px;height:${256 * imgZoom}px;image-rendering:pixelated;border:1px solid var(--border-default);background:repeating-conic-gradient(#1a1714 0% 25%, #110f0c 0% 50%) 50% / 16px 16px" />
                </div>
              ` : (previewMd && isMd
                ? `<div class="md-body">${renderMarkdown(fileContent).html}</div>`
                : `<textarea class="code-editor" id="lab-editor" ${!canLab ? "readonly" : ""}>${escHtml(fileContent)}</textarea>`)}
            </div>
          </div>
        `}
      `;
    } else {
      body = `
        ${projectsData.projects.length ? `
          <div class="card-grid">
            ${projectsData.projects.map((p) => `
              <article class="card card-clickable" data-open-proj="${escHtml(p.slug)}">
                <div class="card-head">
                  <h3 class="card-title">${escHtml(p.name)}</h3>
                  <span class="badge">${escHtml(p.kind)}</span>
                </div>
                <p class="card-desc">${escHtml(p.description || "Proyecto de experimentacion y prototipado.")}</p>
                <div class="card-meta">
                  <span>${p.files_count} archivos</span>
                  <span style="margin-left:auto">${escHtml(p.created_by)} · ${fmtDate(p.updated_at)}</span>
                </div>
              </article>
            `).join("")}
          </div>
        ` : `<div class="empty-state"><h3>Laboratorio vacio</h3><p>Usa la pestana <strong>Forja Architect</strong> para crear un prototipo con menus, texturas y codigo Paper 1.21.11.</p></div>`}
      `;
    }

    container.innerHTML = `
      <div class="page-header">
        <div>
          <h1 class="page-title">Laboratorio & Cerebro Thunder</h1>
          <p class="page-desc">Forja prototipos completos (codigo Java 21, menus sin textura y texturas PNG ItemsAdder) guiados por el Cerebro ADN acumulativo de ThunderMC.</p>
        </div>
        ${canLab ? `<button class="btn btn-sm" id="btn-new-lab">${icons.plus} Plantilla rapida</button>` : ""}
      </div>

      <div class="tabs">
        <button class="tab ${mode === "architect" ? "active" : ""}" data-lab-tab="architect">${icons.flask} Forja Architect</button>
        <button class="tab ${mode === "brain" ? "active" : ""}" data-lab-tab="brain">${icons.book} Cerebro ADN (${bc.brain_rules_active})</button>
        <button class="tab ${mode === "projects" || mode === "project" ? "active" : ""}" data-lab-tab="projects">${icons.folder} Proyectos (${projectsData.projects.length})</button>
        <button class="tab ${mode === "converter" ? "active" : ""}" data-lab-tab="converter">${icons.cube} Conversor .bbmodel</button>
      </div>

      ${body}
    `;

    // Tabs principales
    container.querySelectorAll("[data-lab-tab]").forEach((t) =>
      t.addEventListener("click", () => {
        const next = t.dataset.labTab;
        if (next === "projects") mode = activeProj && projDetail ? "project" : "projects";
        else mode = next;
        draw();
      })
    );

    // Eventos Forja Architect
    const syncForm = () => {
      const nm = container.querySelector("#arch-name");
      if (!nm) return;
      formState.name = nm.value;
      formState.modality = container.querySelector("#arch-mod").value;
      formState.archetype = container.querySelector("#arch-type").value;
      formState.prompt = container.querySelector("#arch-prompt").value;
      formState.gui_mode = container.querySelector("#arch-guimode").value;
      formState.gui_rows = Number(container.querySelector("#arch-rows").value);
      formState.levels_count = Number(container.querySelector("#arch-levels").value) || 25;
      formState.target_server = container.querySelector("#arch-srv").value;
    };
    ["#arch-mod", "#arch-type", "#arch-guimode", "#arch-rows", "#arch-srv"].forEach((sel) =>
      container.querySelector(sel)?.addEventListener("change", () => { syncForm(); draw(); })
    );
    container.querySelectorAll("[data-arch-integ]").forEach((cb) =>
      cb.addEventListener("change", () => {
        syncForm();
        const k = cb.dataset.archInteg;
        if (cb.checked && !formState.integrations.includes(k)) formState.integrations = [...formState.integrations, k];
        if (!cb.checked) formState.integrations = formState.integrations.filter((x) => x !== k);
        draw();
      })
    );
    container.querySelectorAll("[data-preset]").forEach((b) =>
      b.addEventListener("click", () => {
        const p = PRESETS[b.dataset.preset];
        if (p) { formState = { ...p, integrations: [...p.integrations] }; draw(); }
      })
    );
    container.querySelector("#btn-run-architect")?.addEventListener("click", async () => {
      syncForm();
      if (!formState.name.trim() || formState.prompt.trim().length < 8) {
        toast("Indica nombre y descripcion del prototipo.", "err");
        return;
      }
      generating = true;
      draw();
      try {
        const res = await api("/api/architect/prototype", { method: "POST", body: formState });
        projectsData = await api("/api/lab/projects");
        await openProjectBySlug(res.slug, true);
        toast(`Prototipo '${res.name}' forjado (${res.files_count} archivos)`, "ok");
      } catch (err) {
        toast(err.message, "err");
      } finally {
        generating = false;
        draw();
      }
    });

    // Eventos Cerebro ADN
    container.querySelectorAll("[data-bdom]").forEach((b) =>
      b.addEventListener("click", () => { brainDomain = b.dataset.bdom; editingRule = false; draw(); })
    );
    container.querySelectorAll("[data-select-rule]").forEach((b) =>
      b.addEventListener("click", () => { activeRuleSlug = b.dataset.selectRule; editingRule = false; draw(); })
    );
    container.querySelector("#btn-copy-brain")?.addEventListener("click", async () => {
      try {
        const res = await api("/api/architect/context-pack");
        await navigator.clipboard.writeText(res.markdown);
        toast(`Cerebro Maestro copiado (${res.length} chars)`, "ok");
      } catch (err) { toast(err.message, "err"); }
    });
    container.querySelector("#btn-edit-rule")?.addEventListener("click", () => { editingRule = true; draw(); });
    container.querySelector("#btn-cancel-rule")?.addEventListener("click", () => { editingRule = false; draw(); });
    container.querySelector("#btn-toggle-rule")?.addEventListener("click", async () => {
      const cur = brainData.rules.find((r) => r.slug === activeRuleSlug);
      if (!cur) return;
      await api(`/api/architect/brain/${cur.slug}`, { method: "PUT", body: { is_active: !cur.is_active } });
      brainData = await api("/api/architect/brain");
      toast(cur.is_active ? "Regla desactivada" : "Regla activada", "ok");
      draw();
    });
    container.querySelector("#btn-save-rule")?.addEventListener("click", async () => {
      try {
        await api(`/api/architect/brain/${activeRuleSlug}`, {
          method: "PUT",
          body: {
            title: container.querySelector("#er-title").value.trim(),
            domain: container.querySelector("#er-domain").value,
            priority: Number(container.querySelector("#er-prio").value) || 80,
            summary: container.querySelector("#er-summary").value.trim(),
            content: container.querySelector("#er-content").value,
          },
        });
        brainData = await api("/api/architect/brain");
        editingRule = false;
        toast("Regla guardada y skill sincronizada", "ok");
        draw();
      } catch (err) { toast(err.message, "err"); }
    });
    container.querySelector("#btn-del-rule")?.addEventListener("click", async () => {
      if (!confirm(`Eliminar regla '${activeRuleSlug}' del Cerebro ADN?`)) return;
      await api(`/api/architect/brain/${activeRuleSlug}`, { method: "DELETE" });
      brainData = await api("/api/architect/brain");
      activeRuleSlug = brainData.rules[0]?.slug || null;
      toast("Regla eliminada", "ok");
      draw();
    });
    container.querySelector("#btn-new-rule")?.addEventListener("click", () => {
      const domOpts = Object.entries(brainData.domains || {}).map(([k, lbl]) => `<option value="${escHtml(k)}">${escHtml(lbl)}</option>`).join("");
      openModal({
        title: "Anadir regla / leccion al Cerebro ADN Thunder",
        body: `
          <form id="new-rule-form" style="display:flex;flex-direction:column;gap:12px">
            <div class="field"><label>Titulo de la regla o leccion</label><input class="input" name="title" required placeholder="Ej. Estilo de barras XP en BoxPvP" /></div>
            <div style="display:grid;grid-template-columns:1.5fr 0.7fr;gap:10px">
              <div class="field"><label>Dominio</label><select class="select" name="domain">${domOpts}</select></div>
              <div class="field"><label>Prioridad (1-100)</label><input class="input" type="number" name="priority" value="85" min="1" max="100" /></div>
            </div>
            <div class="field"><label>Resumen de una linea</label><input class="input" name="summary" placeholder="Resumen breve para el indice del cerebro" /></div>
            <div class="field"><label>Contenido tecnico (Markdown)</label><textarea class="textarea" name="content" required style="min-height:150px" placeholder="Describe convenciones, paleta, slots, codigo o riesgos a evitar..."></textarea></div>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="save-new-rule">Guardar en Cerebro</button>`,
        onMount(m) {
          m.querySelector("#save-new-rule").addEventListener("click", async () => {
            const fd = new FormData(m.querySelector("#new-rule-form"));
            try {
              const res = await api("/api/architect/brain", {
                method: "POST",
                body: {
                  title: fd.get("title"),
                  domain: fd.get("domain"),
                  priority: Number(fd.get("priority")) || 85,
                  summary: fd.get("summary"),
                  content: fd.get("content"),
                },
              });
              closeModal();
              brainData = await api("/api/architect/brain");
              activeRuleSlug = res.slug;
              brainDomain = "";
              toast("Regla incorporada al Cerebro ADN y skill sincronizada", "ok");
              draw();
            } catch (err) { toast(err.message, "err"); }
          });
        },
      });
    });

    // Proyectos & Preview GUI
    container.querySelectorAll("[data-open-proj]").forEach((c) =>
      c.addEventListener("click", async () => {
        await openProjectBySlug(c.dataset.openProj, true);
        draw();
      })
    );
    container.querySelector("#btn-lab-list")?.addEventListener("click", () => { activeProj = null; mode = "projects"; draw(); });
    container.querySelectorAll("[data-proj-sub]").forEach((b) =>
      b.addEventListener("click", () => { projSubTab = b.dataset.projSub; draw(); })
    );
    container.querySelector("#btn-copy-handoff")?.addEventListener("click", async () => {
      try {
        const f = await api(`/api/lab/projects/${activeProj}/file?path=docs/AI_HANDOFF_CONTEXT.md`);
        await navigator.clipboard.writeText(f.content);
        toast("Contexto completo IA del prototipo copiado", "ok");
      } catch (err) { toast(err.message, "err"); }
    });

    const simMount = container.querySelector("#gui-sim-mount");
    if (simMount && projPreviewMeta) {
      mountGuiSimulator(simMount, {
        projectSlug: activeProj,
        previewMeta: projPreviewMeta,
        canWrite: canLab,
        toast,
        onRegenerateTexture: async ({ modality, title }) => {
          const r = await api(`/api/architect/regenerate-texture/${activeProj}`, {
            method: "POST",
            body: { modality, title },
          });
          projPreviewMeta = r.preview;
          return r.preview;
        },
      });
    }

    container.querySelectorAll("[data-lab-file]").forEach((b) =>
      b.addEventListener("click", async () => {
        await loadLabFile(b.dataset.labFile);
        previewMd = false;
        draw();
      })
    );
    container.querySelectorAll("[data-img-z]").forEach((b) =>
      b.addEventListener("click", () => { imgZoom = Number(b.dataset.imgZ); draw(); })
    );
    container.querySelector("#btn-toggle-md")?.addEventListener("click", () => {
      const ed = container.querySelector("#lab-editor");
      if (ed) fileContent = ed.value;
      previewMd = !previewMd;
      draw();
    });

    const saveCurrent = async () => {
      if (!canLab || !activeFile) return;
      const ed = container.querySelector("#lab-editor");
      if (ed) fileContent = ed.value;
      try {
        const res = await api(`/api/lab/projects/${activeProj}/file`, {
          method: "PUT",
          body: { path: activeFile, content: fileContent },
        });
        lintMsg = res.lint_warning || "";
        toast(lintMsg ? "Guardado con aviso de sintaxis" : "Archivo guardado", lintMsg ? "err" : "ok");
        if (lintMsg) draw();
      } catch (err) { toast(err.message, "err"); }
    };
    container.querySelector("#btn-lab-save")?.addEventListener("click", saveCurrent);
    container.querySelector("#lab-editor")?.addEventListener("keydown", (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "s") {
        e.preventDefault();
        saveCurrent();
      }
    });

    container.querySelector("#btn-lab-delfile")?.addEventListener("click", async () => {
      if (!confirm(`Eliminar ${activeFile}?`)) return;
      await api(`/api/lab/projects/${activeProj}/file?path=${encodeURIComponent(activeFile)}`, { method: "DELETE" });
      projDetail = await api(`/api/lab/projects/${activeProj}`);
      await loadLabFile(firstFile(projDetail.tree));
      toast("Archivo eliminado", "ok");
      draw();
    });

    container.querySelector("#btn-lab-newfile")?.addEventListener("click", () => {
      openModal({
        title: "Nuevo archivo en proyecto",
        body: `<div class="field"><label>Ruta del archivo</label><input class="input" id="lab-nf" placeholder="Ej. configs/nuevo_item.yml" /></div>`,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="lab-nf-go">Crear</button>`,
        onMount(m) {
          m.querySelector("#lab-nf-go").addEventListener("click", async () => {
            const rel = m.querySelector("#lab-nf").value.trim().replace(/^\/+/, "");
            try {
              await api(`/api/lab/projects/${activeProj}/file`, { method: "PUT", body: { path: rel, content: "" } });
              closeModal();
              projDetail = await api(`/api/lab/projects/${activeProj}`);
              await loadLabFile(rel);
              draw();
            } catch (err) { toast(err.message, "err"); }
          });
        },
      });
    });

    container.querySelector("#btn-lab-upload")?.addEventListener("click", () => {
      openModal({
        title: "Subir archivo al proyecto",
        body: `
          <form id="lab-up-f" style="display:flex;flex-direction:column;gap:12px">
            <div class="field"><label>Subcarpeta (opcional)</label><input class="input" name="folder" placeholder="Ej. textures" /></div>
            <div class="field"><label>Archivo</label><input class="input" type="file" name="file" required /></div>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="lab-up-go">Subir</button>`,
        onMount(m) {
          m.querySelector("#lab-up-go").addEventListener("click", async () => {
            try {
              await api(`/api/lab/projects/${activeProj}/upload`, { method: "POST", body: new FormData(m.querySelector("#lab-up-f")) });
              closeModal();
              projDetail = await api(`/api/lab/projects/${activeProj}`);
              toast("Archivo subido", "ok");
              draw();
            } catch (err) { toast(err.message, "err"); }
          });
        },
      });
    });

    container.querySelector("#btn-lab-del-proj")?.addEventListener("click", async () => {
      if (!confirm(`Eliminar proyecto '${activeProj}'?`)) return;
      await api(`/api/lab/projects/${activeProj}`, { method: "DELETE" });
      projectsData = await api("/api/lab/projects");
      activeProj = null;
      projDetail = null;
      mode = "projects";
      toast("Proyecto eliminado", "ok");
      draw();
    });

    container.querySelector("#btn-new-lab")?.addEventListener("click", () => {
      openModal({
        title: "Nuevo proyecto desde plantilla rapida",
        body: `
          <form id="new-lab-form" style="display:flex;flex-direction:column;gap:12px">
            <div class="field"><label>Nombre del prototipo</label><input class="input" name="name" required placeholder="Ej. Evento Verano 2027" /></div>
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">
              <div class="field">
                <label>Plantilla base</label>
                <select class="select" name="template">
                  <option value="itemsadder_weapon">ItemsAdder Weapon YAML</option>
                  <option value="deluxemenus_gui">DeluxeMenus GUI ThunderMC</option>
                  <option value="mythicmobs_boss">MythicMobs Boss Spec</option>
                  <option value="plugin_spec">Plugin Spec Paper 1.21.11</option>
                  <option value="empty">Proyecto vacio</option>
                </select>
              </div>
              <div class="field"><label>Tipo</label><input class="input" name="kind" value="prototype" /></div>
            </div>
            <div class="field"><label>Descripcion</label><textarea class="textarea" name="description" style="min-height:70px;font-family:var(--font-sans)"></textarea></div>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="new-lab-go">Crear</button>`,
        onMount(m) {
          m.querySelector("#new-lab-go").addEventListener("click", async () => {
            const fd = new FormData(m.querySelector("#new-lab-form"));
            try {
              const res = await api("/api/lab/projects", {
                method: "POST",
                body: { name: fd.get("name"), template: fd.get("template"), kind: fd.get("kind"), description: fd.get("description") },
              });
              closeModal();
              projectsData = await api("/api/lab/projects");
              await openProjectBySlug(res.slug, false);
              toast("Prototipo creado", "ok");
              draw();
            } catch (err) { toast(err.message, "err"); }
          });
        },
      });
    });

    // Dropzone conversor batch .bbmodel
    const dz = container.querySelector("#bb-dropzone");
    const fi = container.querySelector("#bb-file-input");
    if (dz && fi) {
      const runFiles = async (fileList) => {
        if (!canModels) { toast("Tu rol no tiene permiso para convertir modelos.", "err"); return; }
        const st = container.querySelector("#conv-status");
        const target = container.querySelector("#conv-target").value;
        const ns = container.querySelector("#conv-ns").value.trim() || "thunder_weapons";
        const mat = container.querySelector("#conv-mat").value.trim();
        const save = container.querySelector("#conv-save").value;

        for (const f of Array.from(fileList)) {
          if (!f.name.toLowerCase().endsWith(".bbmodel")) continue;
          st.innerHTML = `<div class="alert alert-ok">Optimizando ${escHtml(f.name)}...</div>`;
          const fd = new FormData();
          fd.append("file", f);
          fd.append("target", target);
          fd.append("namespace", ns);
          fd.append("material", mat);
          fd.append("save_to_catalog", save);
          try {
            const r = await api("/api/models/convert", { method: "POST", body: fd });
            convertResults.unshift(r);
          } catch (err) {
            toast(`${f.name}: ${err.message}`, "err");
          }
        }
        toast("Lote .bbmodel procesado", "ok");
        draw();
      };

      dz.addEventListener("click", () => fi.click());
      fi.addEventListener("change", () => runFiles(fi.files));
      dz.addEventListener("dragover", (e) => { e.preventDefault(); dz.classList.add("dragover"); });
      dz.addEventListener("dragleave", () => dz.classList.remove("dragover"));
      dz.addEventListener("drop", (e) => {
        e.preventDefault();
        dz.classList.remove("dragover");
        runFiles(e.dataTransfer.files);
      });
    }

    container.querySelectorAll("[data-dl-conv]").forEach((b) =>
      b.addEventListener("click", () => {
        const r = convertResults[Number(b.dataset.dlConv)];
        if (r) downloadBase64(r.zip_base64, `${r.slug}_optimized.zip`);
      })
    );
    container.querySelectorAll("[data-go-model]").forEach((b) =>
      b.addEventListener("click", () => navigate(`models/${b.dataset.goModel}`))
    );
  };
  draw();
}
