import { api, escHtml, fmtDate } from "../api.js";
import { renderArtifactPreviewHtml, renderValidatorSummary, wireMenuPreviewInteractions } from "../creator_preview.js";
import { icons } from "../icons.js";

const STAGE_LABELS = [
  { num: 0, short: "Brief & Cache" },
  { num: 1, short: "Sketches (Barato)" },
  { num: 2, short: "Desarrollo Pro" },
  { num: 3, short: "Bugs & Seguridad" },
  { num: 4, short: "Visual & UX" },
  { num: 5, short: "Optimizacion" },
  { num: 6, short: "Validacion HITL" },
];

const PIPELINE_PRESETS = {
  menus: {
    title: "Forja de Reliquias Survival",
    modality: "survival",
    lane: "standard",
    prompt: "Menu de Forja de Reliquias de 4 o 6 filas donde el jugador puede mejorar armas usando Dinero y Almas, ver probabilidades, consultar recetas y revisar su balance multimoneda en el navbar.",
  },
  items: {
    title: "Espada Relampago del Vigia",
    modality: "survival",
    lane: "standard",
    prompt: "Espada de calidad EPICA para Mazmorras 4-6 y PvP equilibrado. Mecanica tactica de acumulacion electrica con cooldown justo y totalmente comoda para jugadores Bedrock movil.",
  },
  lores: {
    title: "Reliquia Corazon de Tormenta",
    modality: "survival",
    lane: "express",
    prompt: "Lore de item MITICA para un nucleo electrico que reduce cooldowns en mazmorras. Maximo 36 caracteres visibles por linea, tono THUNDERVERSE concreto sin cliches.",
  },
};

const BATCH_PRESETS = {
  menus: {
    title: "Lote Menus Economia & Eventos",
    modality: "survival",
    topic_brief: "5 disenos variados de menus DeluxeMenus para tiendas, recompensas diarias, forja y eventos de temporada en ThunderMC 1.21.11.",
  },
  items: {
    title: "Lote Armas & Reliquias Mazmorras",
    modality: "survival",
    topic_brief: "5 disenos variados de armas y reliquias RPG tematica Tormenta/Forja equilibradas para Mazmorras 3 a 7 y PvP justo sin power creep.",
  },
  lores: {
    title: "Lote Lores de Objetos & NPCs",
    modality: "survival",
    topic_brief: "5 lores distintos (reliquias de mazmorra y equipamiento de temporada) con tono THUNDERVERSE, concisos y <=36 chars visibles por linea.",
  },
};

function fmtNum(n) {
  return Number(n || 0).toLocaleString("es-ES");
}

function statusBadge(st) {
  const map = {
    awaiting_session: ["badge-info", "EN COLA · SESION JORDAN"],
    awaiting_sketch_selection: ["badge-warn", "GATE #1 · ELEGIR SKETCH"],
    awaiting_final_review: ["badge-accent", "GATE #2 · VALIDACION FINAL"],
    approved: ["badge-ok", "APROBADO"],
    running_stage_1: ["badge-info", "ETAPA 1..."],
    running_build: ["badge-info", "CONSTRUYENDO..."],
    awaiting_validation: ["badge-warn", "PAUSA HITL · VALIDAR 5"],
    generating: ["badge-info", "ESPERANDO TANDA DE 5..."],
    stopped: ["badge", "DETENIDA"],
    error: ["badge-danger", "ERROR"],
  };
  const [cls, lbl] = map[st] || ["badge", st || "—"];
  return `<span class="badge ${cls}">${escHtml(lbl)}</span>`;
}

export async function renderCreatorView(container, ctx) {
  const { user, toast, navigate } = ctx;
  const canWrite = user.permissions.includes("write:lab");

  // Sub-vista activa: pipeline | batch | mastery | settings
  let subTab = "pipeline";
  let selectedCreator = "menus";
  let busyMsg = "";

  let overview = await api("/api/creator/overview");
  let activeRun = overview.runs[0] ? await api(`/api/creator/runs/${overview.runs[0].id}`).catch(() => null) : null;
  let activeBatch = overview.batches[0] ? await api(`/api/creator/batches/${overview.batches[0].id}`).catch(() => null) : null;
  let masteryDetail = await api(`/api/creator/skills/${selectedCreator}`).catch(() => null);
  let lastCompileResult = null;
  let testConnResult = null;

  // Formularios en memoria
  let pipeForm = { ...PIPELINE_PRESETS[selectedCreator], seed: "" };
  let batchForm = { ...BATCH_PRESETS[selectedCreator], seed1: "", seed2: "" };
  let steerNoteBatch = "";
  let selectedSketchIdx = 0;
  let steerNoteSketch = "";
  let focusedArtId = null;

  // Estado temporal de rechazo y nota 1-10 por tarjeta en Sala de Triaje
  const rejectDrafts = new Map(); // artId -> { tags: Set, comment: string, score: number }
  let pipeScore10 = 9;

  const refreshOverview = async () => {
    overview = await api("/api/creator/overview");
  };

  const refreshAllActive = async () => {
    await refreshOverview();
    if (activeRun?.id) activeRun = await api(`/api/creator/runs/${activeRun.id}`).catch(() => activeRun);
    if (activeBatch?.id) activeBatch = await api(`/api/creator/batches/${activeBatch.id}`).catch(() => activeBatch);
    if (subTab === "mastery") masteryDetail = await api(`/api/creator/skills/${selectedCreator}`).catch(() => masteryDetail);
  };

  // Auto-refresco ligero cada 3.5s SOLO cuando hay encargos esperando a la Sesion Jordan
  let lastPendingIds = (overview.session_jobs || []).map((j) => j.id).join(",");
  const pollTimer = setInterval(async () => {
    const curJobs = overview.session_jobs || [];
    if (!curJobs.length || busyMsg) return;
    try {
      const fresh = await api("/api/creator/overview");
      const newIds = (fresh.session_jobs || []).map((j) => j.id).join(",");
      if (newIds !== lastPendingIds) {
        lastPendingIds = newIds;
        overview = fresh;
        if (activeRun?.id) activeRun = await api(`/api/creator/runs/${activeRun.id}`).catch(() => activeRun);
        if (activeBatch?.id) activeBatch = await api(`/api/creator/batches/${activeBatch.id}`).catch(() => activeBatch);
        if (subTab === "mastery") masteryDetail = await api(`/api/creator/skills/${selectedCreator}`).catch(() => masteryDetail);
        toast("Encargo procesado por Sesion Jordan — vista actualizada", "ok");
        draw();
      }
    } catch {}
  }, 3500);

  const loadMastery = async (slug) => {
    selectedCreator = slug;
    masteryDetail = await api(`/api/creator/skills/${slug}`);
  };

  const applyCreatorPreset = (slug) => {
    selectedCreator = slug;
    if (PIPELINE_PRESETS[slug]) pipeForm = { ...PIPELINE_PRESETS[slug], seed: pipeForm.seed || "" };
    if (BATCH_PRESETS[slug]) batchForm = { ...BATCH_PRESETS[slug], seed1: batchForm.seed1 || "", seed2: batchForm.seed2 || "" };
  };

  // Atajos de teclado en Sala de Triaje (A=Oro, D=Enfocar Descarte, E=Promover)
  const onKeyDown = (e) => {
    if (subTab !== "batch" || !activeBatch || !focusedArtId) return;
    const tag = (e.target?.tagName || "").toLowerCase();
    if (tag === "input" || tag === "textarea" || tag === "select") return;
    const k = e.key.toLowerCase();
    if (k === "a") {
      e.preventDefault();
      container.querySelector(`[data-triage-gold="${focusedArtId}"]`)?.click();
    } else if (k === "e") {
      e.preventDefault();
      container.querySelector(`[data-triage-promote="${focusedArtId}"]`)?.click();
    }
  };
  window.addEventListener("keydown", onKeyDown);

  const renderCreatorSelector = () => `
    <div class="cr-selector-grid">
      ${overview.creators.map((c) => {
        const isActivePhase = c.phase === "active";
        const isSel = c.slug === selectedCreator;
        return `
          <button type="button" class="cr-creator-card ${isSel ? "selected" : ""} ${!isActivePhase ? "planned" : ""}" data-pick-creator="${escHtml(c.slug)}">
            <div class="cr-cc-top">
              <span class="cr-cc-name">${escHtml(c.name.replace("Creador Acertado de ", ""))}</span>
              <span class="badge ${isActivePhase ? "badge-ok" : ""}">${isActivePhase ? escHtml(c.active_version_tag) : "FASE 2/3"}</span>
            </div>
            <div class="cr-cc-meta">
              <span>Maestria <strong>${c.mastery_score}%</strong></span>
              <span>Oro <strong>${c.golden_count}</strong></span>
              ${c.pending_feedback_count ? `<span class="badge badge-warn">+${c.pending_feedback_count} fb</span>` : ""}
            </div>
          </button>
        `;
      }).join("")}
    </div>
  `;

  const renderPipelineStepper = (run) => {
    const stageMap = new Map();
    for (const s of run.stages || []) stageMap.set(s.stage_num, s);
    return `
      <div class="cr-stepper">
        ${STAGE_LABELS.map((st) => {
          const rec = stageMap.get(st.num);
          let cls = "pending";
          if (st.num === 6 && run.status === "approved") cls = "ok";
          else if (st.num === 6 && run.status === "awaiting_final_review") cls = "waiting";
          else if (st.num === 1 && run.status === "awaiting_sketch_selection") cls = "waiting";
          else if (rec) cls = rec.status === "ok" ? "ok" : (rec.status === "error" ? "err" : (rec.status === "skipped" ? "skip" : "waiting"));
          return `
            <div class="cr-step ${cls}">
              <div class="cr-step-num">${st.num}</div>
              <div class="cr-step-body">
                <div class="cr-step-lbl">${escHtml(st.short)}</div>
                <div class="cr-step-sub">${rec ? `${escHtml(rec.model_used || "local")} · ${rec.latency_ms}ms` : "Pendiente"}</div>
              </div>
            </div>
          `;
        }).join("")}
      </div>
    `;
  };

  const renderPipelineTab = () => {
    const curCreatorObj = overview.creators.find((c) => c.slug === selectedCreator);
    const isPhaseActive = curCreatorObj?.phase === "active";

    return `
      ${renderCreatorSelector()}

      <div class="cr-split-main">
        <div style="display:flex;flex-direction:column;gap:14px;min-width:0">
          <!-- Formulario Nuevo Encargo -->
          <div class="panel">
            <div class="panel-header">
              <span>1. Nuevo Encargo Multi-Etapa — ${escHtml(curCreatorObj?.name || selectedCreator)}</span>
              ${isPhaseActive ? `<button class="btn btn-sm" id="btn-load-pipe-preset">Cargar ejemplo</button>` : `<span class="badge">Disponible en Fase 2/3</span>`}
            </div>
            <div class="panel-body" style="display:flex;flex-direction:column;gap:12px">
              ${!isPhaseActive ? `
                <div class="alert alert-warn">
                  Este Creador (${escHtml(curCreatorObj?.name || selectedCreator)}) esta registrado en el tablero y se activara en Fase 2/3. Selecciona <strong>Menus</strong>, <strong>Items</strong> o <strong>Lores</strong> para crear ahora.
                </div>
              ` : `
                <div style="display:grid;grid-template-columns:1.5fr 1fr 1fr;gap:10px">
                  <div class="field">
                    <label>Titulo del Diseno</label>
                    <input class="input" id="pipe-title" value="${escHtml(pipeForm.title)}" placeholder="Ej. Menu Forja Survival" />
                  </div>
                  <div class="field">
                    <label>Modalidad</label>
                    <select class="select" id="pipe-mod">
                      ${["survival", "boxpvp", "skyblock", "eventos", "lobby"].map((m) => `<option value="${m}" ${pipeForm.modality === m ? "selected" : ""}>${m.toUpperCase()}</option>`).join("")}
                    </select>
                  </div>
                  <div class="field">
                    <label>Carril de Pipeline</label>
                    <select class="select" id="pipe-lane">
                      <option value="express" ${pipeForm.lane === "express" ? "selected" : ""}>Express (rapido)</option>
                      <option value="standard" ${pipeForm.lane === "standard" ? "selected" : ""}>Estandar (6 etapas)</option>
                      <option value="industrial" ${pipeForm.lane === "industrial" ? "selected" : ""}>Industrial (Gemini Pro)</option>
                    </select>
                  </div>
                </div>
                <div class="field">
                  <label>Que necesitas crear? (Describe mecanica, objetivo, estilo y detalles)</label>
                  <textarea class="textarea" id="pipe-prompt" rows="3">${escHtml(pipeForm.prompt)}</textarea>
                </div>
                <div class="field">
                  <label>Ejemplo de referencia opcional (YAML, lore o idea base a imitar)</label>
                  <textarea class="textarea" id="pipe-seed" rows="2" placeholder="Opcional: pega un ejemplo que te guste para fijar estilo en el Prefix Cache...">${escHtml(pipeForm.seed || "")}</textarea>
                </div>
                <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap">
                  <span style="font-size:12px;color:var(--text-muted)">Etapa 1 crea 3 sketches baratos automaticamente (${escHtml((overview.gemini.engine_mode || "agy_cli") === "agy_cli" ? (overview.gemini.settings.agy_model_fast || "gemini-helium-low") : overview.gemini.settings.model_fast)}) y pausa para tu eleccion.</span>
                  <button class="btn btn-primary" id="btn-start-pipe" ${!canWrite || busyMsg ? "disabled" : ""}>
                    ${icons.bolt} Generar 3 Sketches (Etapa 1)
                  </button>
                </div>
              `}
            </div>
          </div>

          <!-- Controlador de Ejecucion Activa -->
          ${activeRun ? `
            <div class="panel">
              <div class="panel-header">
                <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap">
                  <span>Controlador en Vivo · Run #${activeRun.id}: ${escHtml(activeRun.title)}</span>
                  ${statusBadge(activeRun.status)}
                </div>
                <div style="display:flex;gap:8px;align-items:center;font-family:var(--font-mono);font-size:11.5px;color:var(--text-secondary)">
                  <span>In: ${fmtNum(activeRun.total_input_tokens)}</span>
                  <span>Cache: ${activeRun.cache_hit_pct}%</span>
                  <span>Out: ${fmtNum(activeRun.total_output_tokens)}</span>
                </div>
              </div>
              <div class="panel-body" style="display:flex;flex-direction:column;gap:14px">
                ${renderPipelineStepper(activeRun)}

                ${activeRun.error_message ? `<div class="alert alert-danger">${escHtml(activeRun.error_message)}</div>` : ""}

                <!-- GATE #1: SELECCION DE SKETCHES -->
                ${activeRun.sketches?.length ? `
                  <div>
                    <div class="cr-subhead">Gate HITL #1 — Selecciona el Sketch ganador para construir (Etapas 2 → 5)</div>
                    <div class="cr-sketches-grid">
                      ${activeRun.sketches.map((sk, idx) => {
                        const isPicked = (activeRun.selected_sketch_idx ?? selectedSketchIdx) === idx;
                        return `
                          <div class="cr-sketch-card ${isPicked ? "picked" : ""}" data-pick-sketch="${idx}">
                            <div style="display:flex;justify-content:space-between;align-items:center;gap:6px">
                              <strong>${escHtml(sk.label || `Opc ${idx + 1}`)} · ${escHtml(sk.name || "")}</strong>
                              ${isPicked ? `<span class="badge badge-accent">Elegido</span>` : ""}
                            </div>
                            <div style="font-size:12px;color:var(--accent);margin:4px 0">${escHtml(sk.angle || "")}</div>
                            <p style="margin:4px 0 8px;font-size:12.5px;color:var(--text-secondary)">${escHtml(sk.summary || "")}</p>
                            ${(sk.key_highlights || []).length ? `<ul class="cr-hl-list">${sk.key_highlights.map((h) => `<li>${escHtml(h)}</li>`).join("")}</ul>` : ""}
                            ${sk.risk_watch ? `<div style="font-size:11px;color:var(--text-muted);margin-top:6px">Riesgo a vigilar: ${escHtml(sk.risk_watch)}</div>` : ""}
                          </div>
                        `;
                      }).join("")}
                    </div>
                    <div style="display:flex;gap:10px;align-items:flex-end;margin-top:10px;flex-wrap:wrap">
                      <div class="field" style="flex:1;min-width:240px">
                        <label>Ajuste o mezcla opcional antes de construir (ej. "usa B pero con 4 filas y menos texto")</label>
                        <input class="input" id="pipe-steer-sketch" value="${escHtml(steerNoteSketch)}" placeholder="Opcional..." />
                      </div>
                      <button class="btn btn-primary" id="btn-build-sketch" ${!canWrite || busyMsg ? "disabled" : ""}>
                        ${icons.bolt} Construir y Auditar (Etapas 2 → 5)
                      </button>
                    </div>
                  </div>
                ` : ""}

                <!-- GATE #2: RESULTADO FINAL + RE-EJECUCION QUIRURGICA + FEEDBACK -->
                ${activeRun.final_artifact ? `
                  <div class="cr-final-box">
                    <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap;margin-bottom:10px">
                      <div class="cr-subhead" style="margin:0">Gate HITL #2 — Entregable Final (#${activeRun.final_artifact.id})</div>
                      <div style="display:flex;gap:6px;flex-wrap:wrap">
                        <button class="btn btn-sm" id="btn-copy-final-yaml">${icons.copy} Copiar YAML</button>
                        <button class="btn btn-sm btn-primary" id="btn-export-lab">${icons.flask} Guardar en Laboratorio</button>
                        ${activeRun.lab_project_slug ? `<button class="btn btn-sm" id="btn-open-lab-proj">Abrir en Lab</button>` : ""}
                      </div>
                    </div>

                    ${renderValidatorSummary(activeRun.final_artifact.validator_report)}

                    <div class="cr-result-split">
                      <div id="pipe-preview-host">
                        ${renderArtifactPreviewHtml(activeRun.creator_slug, activeRun.final_artifact.preview, false)}
                      </div>
                      <div style="display:flex;flex-direction:column;gap:8px;min-width:0">
                        <label style="font-size:12px;color:var(--text-secondary);font-weight:600">Codigo / YAML Compilado (puedes editarlo y guardarlo como feedback)</label>
                        <textarea class="textarea" id="pipe-final-yaml" rows="15">${escHtml(activeRun.final_artifact.compiled_output)}</textarea>
                      </div>
                    </div>

                    <!-- Re-ejecucion quirurgica de una sola etapa -->
                    <div class="cr-rerun-bar">
                      <input class="input" id="pipe-rerun-instr" placeholder="Instruccion puntual para re-ejecutar solo 1 etapa (ej. haz el lore mas corto y sube el contraste)..." style="flex:1;min-width:220px" />
                      <button class="btn btn-sm" data-rerun-stage="2" ${!canWrite || busyMsg ? "disabled" : ""}>${icons.refresh} Re-lanzar Etapa 2 (Desarrollo)</button>
                      <button class="btn btn-sm" data-rerun-stage="4" ${!canWrite || busyMsg ? "disabled" : ""}>${icons.refresh} Re-lanzar Etapa 4 (Visual/UX)</button>
                    </div>

                    <!-- Validacion SOMA (Escala 1-10) + Auto-Aprendizaje -->
                    <div class="cr-fb-panel">
                      <div style="display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap;margin-bottom:8px">
                        <span style="font-size:12px;font-weight:600;color:var(--text-primary)">Calificar y Entrenar a ${escHtml(curCreatorObj?.name || activeRun.creator_slug)}</span>
                        <span class="badge badge-accent">Nota actual: ${pipeScore10}/10</span>
                      </div>
                      <div style="display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin-bottom:10px">
                        <div class="cr-score10-bar" role="group" aria-label="Nota del 1 al 10">
                          ${[1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map((n) => `
                            <button type="button" class="cr-s10-btn ${Number(pipeScore10) === n ? "active" : ""} ${n <= 4 ? "low" : (n <= 7 ? "mid" : "high")}" data-pipe-s10="${n}">${n}</button>
                          `).join("")}
                        </div>
                        <label class="cr-soma-lbl">Exacta (1-10): <input type="number" id="pipe-soma-score" min="1" max="10" step="0.5" value="${pipeScore10}" class="input" style="width:74px;display:inline-block" /></label>
                      </div>
                      <div style="display:flex;gap:10px;align-items:center;flex-wrap:wrap;margin-bottom:10px">
                        <input class="input" id="pipe-fb-comment" placeholder="Que te gusto o que debe mejorar en futuras ejecuciones?" style="flex:1;min-width:220px" />
                      </div>
                      <div style="display:flex;gap:8px;flex-wrap:wrap">
                        <button class="btn btn-primary btn-sm" data-pipe-fb="golden">${icons.check} Aprobar como ORO (Golden Bank)</button>
                        <button class="btn btn-sm" data-pipe-fb="approved">Aprobar (con mi edicion YAML)</button>
                        <button class="btn btn-danger btn-sm" data-pipe-fb="rejected">${icons.x} Rechazar (guardar fallo)</button>
                      </div>
                    </div>
                  </div>
                ` : ""}

                <!-- Log detallado de etapas -->
                <details class="cr-details">
                  <summary>Telemetria detallada por etapa (${(activeRun.stages || []).length} registros · Prefix SHA ${escHtml(activeRun.prefix_sha256 || "—")})</summary>
                  <table class="data-table" style="margin-top:8px">
                    <thead><tr><th>Etapa</th><th>Modelo</th><th>Estado</th><th>In / Cache / Out</th><th>Tiempo</th></tr></thead>
                    <tbody>
                      ${(activeRun.stages || []).map((s) => `
                        <tr>
                          <td>E${s.stage_num} · ${escHtml(s.stage_name)} (int. ${s.attempt_num})</td>
                          <td><code>${escHtml(s.model_used)}</code></td>
                          <td><span class="badge">${escHtml(s.status)}</span></td>
                          <td style="font-family:var(--font-mono);font-size:11.5px">${s.input_tokens} / ${s.cached_tokens} / ${s.output_tokens}</td>
                          <td style="font-family:var(--font-mono);font-size:11.5px">${s.latency_ms} ms</td>
                        </tr>
                      `).join("")}
                    </tbody>
                  </table>
                </details>
              </div>
            </div>
          ` : `
            <div class="empty-state">
              <h3>Ninguna ejecucion abierta</h3>
              <p>Lanza un encargo arriba para iniciar la Etapa 1 (3 sketches baratos) o abre uno del historial lateral.</p>
            </div>
          `}
        </div>

        <!-- Historial lateral de Runs -->
        <aside class="panel">
          <div class="panel-header"><span>Ejecuciones Recientes</span><span class="badge">${overview.runs.length}</span></div>
          <div class="panel-body" style="padding:8px;display:flex;flex-direction:column;gap:4px">
            ${overview.runs.length ? overview.runs.map((r) => `
              <button type="button" class="brain-rule-row ${activeRun && activeRun.id === r.id ? "active" : ""}" data-open-run="${r.id}">
                <div class="brain-rule-top">
                  <span class="brain-rule-title">#${r.id} ${escHtml(r.title)}</span>
                  <span class="badge">${escHtml(r.creator_slug)}</span>
                </div>
                <div class="brain-rule-sub">${escHtml(r.status)} · E${r.current_stage} · ${fmtDate(r.updated_at)}</div>
              </button>
            `).join("") : `<div style="padding:12px;font-size:12px;color:var(--text-muted)">Aun no hay ejecuciones.</div>`}
          </div>
        </aside>
      </div>
    `;
  };

  const renderBatchTab = () => {
    const curCreatorObj = overview.creators.find((c) => c.slug === selectedCreator);
    const isPhaseActive = curCreatorObj?.phase === "active";
    const roundArts = activeBatch?.current_round_artifacts || [];
    const rejectCatalog = activeBatch?.reject_tags_catalog || [];

    return `
      ${renderCreatorSelector()}

      <div class="cr-split-main">
        <div style="display:flex;flex-direction:column;gap:14px;min-width:0">
          <!-- Lanzador de Micro-Lote de 5 -->
          <div class="panel">
            <div class="panel-header">
              <span>Creacion en Masa — Micro-Lotes de 5 con Pausa Obligatoria (${escHtml(curCreatorObj?.name || selectedCreator)})</span>
              <span class="badge badge-accent">5 disenos / tanda · Prefix Cache + Compact DSL</span>
            </div>
            <div class="panel-body" style="display:flex;flex-direction:column;gap:12px">
              ${!isPhaseActive ? `
                <div class="alert alert-warn">Selecciona <strong>Menus</strong>, <strong>Items</strong> o <strong>Lores</strong> para lanzar lotes de entrenamiento en Fase 1.</div>
              ` : `
                <div style="display:grid;grid-template-columns:1.5fr 1fr;gap:10px">
                  <div class="field">
                    <label>Nombre de la Sesion de Entrenamiento</label>
                    <input class="input" id="batch-title" value="${escHtml(batchForm.title)}" />
                  </div>
                  <div class="field">
                    <label>Modalidad</label>
                    <select class="select" id="batch-mod">
                      ${["survival", "boxpvp", "skyblock", "eventos", "lobby"].map((m) => `<option value="${m}" ${batchForm.modality === m ? "selected" : ""}>${m.toUpperCase()}</option>`).join("")}
                    </select>
                  </div>
                </div>
                <div class="field">
                  <label>Directriz del Lote (que tipo de disenos quieres explorar para entrenar la IA)</label>
                  <textarea class="textarea" id="batch-topic" rows="2">${escHtml(batchForm.topic_brief)}</textarea>
                </div>
                <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">
                  <div class="field">
                    <label>Ejemplo Semilla #1 (opcional — se fija en el Prefix Cache)</label>
                    <textarea class="textarea" id="batch-seed1" rows="2" placeholder="Pega un YAML, lore o diseno tuyo que marque el estilo...">${escHtml(batchForm.seed1 || "")}</textarea>
                  </div>
                  <div class="field">
                    <label>Ejemplo Semilla #2 (opcional)</label>
                    <textarea class="textarea" id="batch-seed2" rows="2" placeholder="Segundo ejemplo de referencia opcional...">${escHtml(batchForm.seed2 || "")}</textarea>
                  </div>
                </div>
                <div style="display:flex;align-items:center;justify-content:space-between;gap:10px;flex-wrap:wrap">
                  <span style="font-size:12px;color:var(--text-muted)">Genera <strong>exactamente 5 disenos</strong> en 1 sola llamada optimizada y <strong>se detiene</strong> esperando tu validacion.</span>
                  <button class="btn btn-primary" id="btn-start-batch" ${!canWrite || busyMsg ? "disabled" : ""}>
                    ${icons.bolt} Lanzar Tanda de 5 Disenos
                  </button>
                </div>
              `}
            </div>
          </div>

          <!-- Sala de Triaje HITL de la Sesion Activa -->
          ${activeBatch ? `
            <div class="panel">
              <div class="panel-header">
                <div style="display:flex;align-items:center;gap:10px;flex-wrap:wrap">
                  <span>Sala de Triaje · Lote #${activeBatch.id}: ${escHtml(activeBatch.title)} (Ronda ${activeBatch.round_num})</span>
                  ${statusBadge(activeBatch.status)}
                </div>
                <div style="display:flex;gap:8px;font-family:var(--font-mono);font-size:11.5px;color:var(--text-secondary)">
                  <span>Total: ${activeBatch.total_generated}</span>
                  <span style="color:var(--ok)">Aprob: ${activeBatch.total_approved}</span>
                  <span style="color:var(--danger)">Rech: ${activeBatch.total_rejected}</span>
                  <span>Cache: ${activeBatch.cache_hit_pct}%</span>
                </div>
              </div>
              <div class="panel-body" style="display:flex;flex-direction:column;gap:14px">
                ${activeBatch.last_error ? `<div class="alert alert-danger">${escHtml(activeBatch.last_error)}</div>` : ""}

                <div class="cr-pause-banner">
                  <div>
                    <strong>${activeBatch.status === "stopped" ? "Sesion Detenida" : `PAUSA OBLIGATORIA — Ronda #${activeBatch.round_num} (${activeBatch.current_round_validated}/${roundArts.length} validados)`}</strong>
                    <div style="font-size:12px;color:var(--text-secondary)">
                      Valida cada tarjeta (clic para enfocar · atajos <code>A</code>=Oro, <code>E</code>=Promover a Pro). La herramienta NO creara los siguientes 5 hasta que pulses Continuar.
                    </div>
                  </div>
                  <button class="btn btn-sm" id="btn-go-compile-from-batch">Compilar Aprendizaje en Skill →</button>
                </div>

                <!-- Las 5 tarjetas de la Ronda Actual -->
                <div class="cr-triage-grid">
                  ${roundArts.map((art) => {
                    const prevScore = art.feedback?.soma?.global;
                    const draft = rejectDrafts.get(art.id) || { tags: new Set(), comment: "", score: prevScore ?? 8 };
                    const stCls = art.triage_state === "golden" || art.triage_state === "approved"
                      ? "state-ok"
                      : (art.triage_state === "rejected" ? "state-bad" : (art.triage_state === "promoted" ? "state-pro" : ""));
                    return `
                      <div class="cr-triage-card ${stCls} ${focusedArtId === art.id ? "focused" : ""}" data-focus-art="${art.id}">
                        <div class="cr-tc-head">
                          <div>
                            <span class="badge">${escHtml(art.variant_label)}</span>
                            <strong style="margin-left:6px">${escHtml(art.title)}</strong>
                          </div>
                          <div style="display:flex;gap:5px;align-items:center">
                            ${prevScore ? `<span class="badge badge-accent">${prevScore}/10</span>` : ""}
                            <span class="badge ${art.triage_state === "golden" ? "badge-ok" : (art.triage_state === "rejected" ? "badge-danger" : (art.triage_state === "promoted" ? "badge-purple" : ""))}">${escHtml(art.triage_state.toUpperCase())}</span>
                          </div>
                        </div>

                        ${renderValidatorSummary(art.validator_report)}

                        <div class="cr-tc-preview" data-art-preview-host="${art.id}">
                          ${renderArtifactPreviewHtml(art.creator_slug, art.preview, true)}
                        </div>

                        <details class="cr-details">
                          <summary>Ver YAML compilado</summary>
                          <pre class="cr-code-pre">${escHtml(art.compiled_output)}</pre>
                        </details>

                        <!-- Nota exacta 1 a 10 por tarjeta -->
                        <div style="display:flex;align-items:center;justify-content:space-between;gap:6px;flex-wrap:wrap">
                          <span style="font-size:11px;color:var(--text-muted);font-weight:600">Nota (1-10):</span>
                          <div class="cr-score10-bar compact">
                            ${[1, 2, 3, 4, 5, 6, 7, 8, 9, 10].map((n) => `
                              <button type="button" class="cr-s10-btn ${Number(draft.score) === n ? "active" : ""} ${n <= 4 ? "low" : (n <= 7 ? "mid" : "high")}" data-art-s10="${art.id}:${n}">${n}</button>
                            `).join("")}
                          </div>
                        </div>

                        <!-- Chips rapidos de motivo (para feedback instantaneo) -->
                        <div class="cr-tags-wrap">
                          ${rejectCatalog.map((t) => {
                            const on = draft.tags.has(t.id);
                            return `<button type="button" class="cr-tag-chip ${on ? "on" : ""}" data-toggle-rtag="${art.id}:${escHtml(t.id)}">${escHtml(t.label)}</button>`;
                          }).join("")}
                        </div>

                        <input class="input" style="font-size:12px;padding:6px 9px" data-art-comment="${art.id}" value="${escHtml(draft.comment)}" placeholder="Nota breve opcional para entrenar la skill..." />

                        <div class="cr-tc-actions">
                          <button type="button" class="btn btn-primary btn-sm" data-triage-gold="${art.id}" ${!canWrite || busyMsg ? "disabled" : ""}>${icons.check} [A] Oro</button>
                          <button type="button" class="btn btn-danger btn-sm" data-triage-reject="${art.id}" ${!canWrite || busyMsg ? "disabled" : ""}>${icons.x} Descartar</button>
                          <button type="button" class="btn btn-sm" data-triage-promote="${art.id}" ${!canWrite || busyMsg ? "disabled" : ""}>${icons.bolt} [E] Promover Pro</button>
                        </div>
                      </div>
                    `;
                  }).join("")}
                </div>

                <!-- Barra de Control: Continuar (+5) o Detener -->
                ${activeBatch.status !== "stopped" ? `
                  <div class="cr-continue-bar">
                    <div class="field" style="flex:1;min-width:240px">
                      <label>Ajuste de rumbo para la Ronda #${activeBatch.round_num + 1} (lo aprobado y descartado se inyecta automaticamente)</label>
                      <input class="input" id="batch-steer-next" value="${escHtml(steerNoteBatch)}" placeholder="Ej. Me gustaron #1 y #4, haz los siguientes 5 mas compactos y con tematica de hielo..." />
                    </div>
                    <button class="btn btn-primary" id="btn-batch-next5" ${!canWrite || busyMsg || activeBatch.current_round_validated === 0 ? "disabled" : ""}>
                      ${icons.bolt} Continuar: Generar Siguientes 5 (+5)
                    </button>
                    <button class="btn btn-danger" id="btn-batch-stop" ${!canWrite || busyMsg ? "disabled" : ""}>
                      Detener Lote
                    </button>
                  </div>
                ` : ""}

                <!-- Rondas anteriores colapsadas -->
                ${activeBatch.round_num > 1 ? `
                  <details class="cr-details">
                    <summary>Historial de rondas anteriores (${activeBatch.artifacts.length - roundArts.length} disenos previos)</summary>
                    <div style="display:flex;flex-direction:column;gap:6px;margin-top:8px">
                      ${activeBatch.artifacts.filter((a) => a.round_num < activeBatch.round_num).map((a) => `
                        <div style="display:flex;justify-content:space-between;align-items:center;padding:6px 10px;background:var(--bg-canvas);border:1px solid var(--border-subtle);border-radius:6px;font-size:12px">
                          <span><strong>${escHtml(a.variant_label)}</strong> ${escHtml(a.title)}</span>
                          <span class="badge">${escHtml(a.triage_state)}</span>
                        </div>
                      `).join("")}
                    </div>
                  </details>
                ` : ""}
              </div>
            </div>
          ` : `
            <div class="empty-state">
              <h3>Ninguna tanda de 5 activa</h3>
              <p>Configura el tema arriba, opcionalmente pega 1 o 2 ejemplos semilla y pulsa <strong>Lanzar Tanda de 5 Disenos</strong>.</p>
            </div>
          `}
        </div>

        <!-- Lateral sesiones Batch -->
        <aside class="panel">
          <div class="panel-header"><span>Lotes Recientes</span><span class="badge">${overview.batches.length}</span></div>
          <div class="panel-body" style="padding:8px;display:flex;flex-direction:column;gap:4px">
            ${overview.batches.length ? overview.batches.map((b) => `
              <button type="button" class="brain-rule-row ${activeBatch && activeBatch.id === b.id ? "active" : ""}" data-open-batch="${b.id}">
                <div class="brain-rule-top">
                  <span class="brain-rule-title">#${b.id} ${escHtml(b.title)}</span>
                  <span class="badge">R${b.round_num}</span>
                </div>
                <div class="brain-rule-sub">${escHtml(b.creator_slug)} · ${b.total_approved}✓/${b.total_rejected}✕ · ${escHtml(b.status)}</div>
              </button>
            `).join("") : `<div style="padding:12px;font-size:12px;color:var(--text-muted)">Aun no hay lotes.</div>`}
          </div>
        </aside>
      </div>
    `;
  };

  const renderMasteryTab = () => {
    const d = masteryDetail;
    const candidates = (d?.versions || []).filter((v) => v.status === "candidate");
    const activeV = d?.active_version;

    return `
      <!-- KPI Grid de los 6 Creadores -->
      <div class="cr-mastery-grid">
        ${overview.creators.map((c) => `
          <button type="button" class="cr-mastery-card ${c.slug === selectedCreator ? "selected" : ""}" data-mastery-pick="${escHtml(c.slug)}">
            <div style="display:flex;justify-content:space-between;align-items:center;gap:6px">
              <strong>${escHtml(c.name.replace("Creador Acertado de ", ""))}</strong>
              <span class="badge ${c.phase === "active" ? "badge-accent" : ""}">${escHtml(c.active_version_tag)}</span>
            </div>
            <div class="cr-prog-track"><div class="cr-prog-fill" style="width:${Math.min(100, c.mastery_score)}%"></div></div>
            <div class="cr-m-stats">
              <span>Maestria: <strong>${c.mastery_score}%</strong></span>
              <span>Acierto: <strong>${c.first_pass_rate}%</strong></span>
              <span>Oro/Anti: <strong>${c.golden_count}/${c.anti_count}</strong></span>
              <span>Cache: <strong>${c.cache_hit_pct}%</strong></span>
            </div>
            <div style="font-size:11px;color:var(--text-muted);margin-top:4px;font-family:var(--font-mono)">
              ${fmtNum(c.total_input_tokens + c.total_output_tokens)} tok · ${c.pending_feedback_count} feedback sin compilar
            </div>
          </button>
        `).join("")}
      </div>

      ${d ? `
        <div class="cr-split-main" style="margin-top:14px">
          <div style="display:flex;flex-direction:column;gap:14px;min-width:0">
            <!-- Compilador de Evolucion (Feedback Flywheel) -->
            <div class="panel">
              <div class="panel-header">
                <span>Compilador de Auto-Mejora (Feedback Flywheel) — ${escHtml(d.name)}</span>
                <span class="badge ${d.pending_feedback_count ? "badge-warn" : ""}">${d.pending_feedback_count} validaciones pendientes</span>
              </div>
              <div class="panel-body" style="display:flex;flex-direction:column;gap:10px">
                ${d.top_reject_tags?.length ? `
                  <div style="display:flex;gap:6px;align-items:center;flex-wrap:wrap;font-size:12px">
                    <span style="color:var(--text-muted)">Top fallos detectados:</span>
                    ${d.top_reject_tags.map((t) => `<span class="badge badge-danger">${escHtml(t.tag)} (${t.count}x)</span>`).join("")}
                  </div>
                ` : ""}
                <div class="field">
                  <label>Directriz explicita opcional para inyectar al compilar la nueva version de Skill</label>
                  <textarea class="textarea" id="compile-directive" rows="2" placeholder="Ej. A partir de ahora todos los menus de tiendas deben incluir boton de filtro en slot 45 y nunca pasar de 34 chars de ancho en el lore..."></textarea>
                </div>
                <div style="display:flex;justify-content:space-between;align-items:center;gap:10px;flex-wrap:wrap">
                  <span style="font-size:12px;color:var(--text-muted)">Crea una candidata <code>v(N+1)</code> comprimida (&lt;=2,500 tok) con Diff y Shadow Eval. Nunca sobreescribe sin tu aprobacion.</span>
                  <button class="btn btn-primary" id="btn-compile-skill" ${!canWrite || busyMsg ? "disabled" : ""}>
                    ${icons.bolt} Compilar Evolucion de Skill
                  </button>
                </div>
              </div>
            </div>

            <!-- Candidatas Pendientes de Aprobacion (Diff + Promover 1-clic) -->
            ${candidates.map((cand) => {
              let det = {};
              try { det = JSON.parse(cand.eval_details_json || "{}"); } catch {}
              const sh = det.shadow_eval || {};
              return `
                <div class="panel" style="border-color:var(--accent-border)">
                  <div class="panel-header">
                    <span>Propuesta Candidata ${escHtml(cand.version_tag)} (vs ${escHtml(det.old_tag || "anterior")})</span>
                    <div style="display:flex;gap:8px;align-items:center">
                      <span class="badge badge-accent">Shadow: ${sh.old_score_10 ?? "?"} → ${sh.new_score_10 ?? cand.eval_score}/10</span>
                      <span class="badge">Delta: ${det.delta_tokens >= 0 ? "+" : ""}${det.delta_tokens ?? 0} tok</span>
                      <button class="btn btn-primary btn-sm" data-promote-ver="${cand.id}">${icons.check} Promover a Activa</button>
                    </div>
                  </div>
                  <div class="panel-body" style="display:flex;flex-direction:column;gap:10px">
                    <div style="font-size:13px">${escHtml(cand.diff_summary)}</div>
                    ${sh.token_budget_warning ? `<div class="alert alert-warn">${escHtml(sh.token_budget_warning)}</div>` : ""}
                    ${(det.changes_made || []).length ? `<ul class="cr-hl-list">${det.changes_made.map((c) => `<li>${escHtml(c)}</li>`).join("")}</ul>` : ""}
                    <pre class="cr-diff-pre">${escHtml(det.unified_diff || cand.system_prompt_md)}</pre>
                  </div>
                </div>
              `;
            }).join("")}

            <!-- Editor Directo de la Skill Activa -->
            <div class="panel">
              <div class="panel-header">
                <span>Skill Activa (${escHtml(activeV?.version_tag || "v1.0")} · ~${activeV?.token_count || 0} tokens)</span>
                <button class="btn btn-sm btn-primary" id="btn-save-manual-skill" ${!canWrite ? "disabled" : ""}>Guardar como Nueva Version</button>
              </div>
              <div class="panel-body" style="display:flex;flex-direction:column;gap:8px">
                <textarea class="textarea" id="manual-skill-md" rows="14">${escHtml(activeV?.system_prompt_md || "")}</textarea>
                <input class="input" id="manual-skill-note" placeholder="Resumen del cambio manual (para historial de rollback)..." />
              </div>
            </div>
          </div>

          <!-- Lateral: Historial Versiones (Rollback) + Banco Golden/Anti -->
          <div style="display:flex;flex-direction:column;gap:14px">
            <div class="panel">
              <div class="panel-header"><span>Versiones & Rollback</span><span class="badge">${d.versions.length}</span></div>
              <div class="panel-body" style="padding:8px;display:flex;flex-direction:column;gap:6px">
                ${d.versions.map((v) => `
                  <div class="cr-ver-row">
                    <div>
                      <strong>${escHtml(v.version_tag)}</strong>
                      <span class="badge ${v.status === "active" ? "badge-ok" : (v.status === "candidate" ? "badge-warn" : "")}" style="margin-left:5px">${escHtml(v.status)}</span>
                      <div style="font-size:11px;color:var(--text-muted)">~${v.token_count} tok · ${escHtml(v.diff_summary || "")}</div>
                    </div>
                    ${v.status !== "active" ? `<button class="btn btn-sm" data-promote-ver="${v.id}">${v.status === "candidate" ? "Activar" : "Rollback"}</button>` : ""}
                  </div>
                `).join("")}
              </div>
            </div>

            <div class="panel">
              <div class="panel-header">
                <span>Banco Golden (${d.golden_count}) & Anti (${d.anti_count})</span>
                <button class="btn btn-sm" id="btn-add-example">+ Anadir</button>
              </div>
              <div class="panel-body" style="padding:8px;display:flex;flex-direction:column;gap:6px;max-height:420px;overflow-y:auto">
                ${d.examples.length ? d.examples.map((ex) => `
                  <div class="cr-ver-row">
                    <div style="min-width:0">
                      <span class="badge ${ex.kind === "golden" ? "badge-ok" : "badge-danger"}">${ex.kind === "golden" ? "ORO" : "ANTI"}</span>
                      <strong style="margin-left:5px;font-size:12px">${escHtml(ex.title)}</strong>
                      <div style="font-size:11px;color:var(--text-muted);margin-top:2px">${escHtml(ex.reason_note || "")}</div>
                    </div>
                    <button class="btn btn-ghost btn-icon btn-sm" data-del-example="${ex.id}" title="Eliminar">${icons.trash}</button>
                  </div>
                `).join("") : `<div style="padding:10px;font-size:12px;color:var(--text-muted)">Sin ejemplos guardados.</div>`}
              </div>
            </div>
          </div>
        </div>
      ` : ""}
    `;
  };

  const renderSessionQueueBanner = () => {
    const jobs = overview.session_jobs || [];
    if (!jobs.length) return "";
    return `
      <div class="panel" style="margin-bottom:14px;border-color:var(--accent-border)">
        <div class="panel-header">
          <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap">
            <span>${icons.bolt} Cola de Sesion Jordan (${jobs.length} pendiente${jobs.length === 1 ? "" : "s"})</span>
            <span class="badge badge-info">Auto-actualizacion activa · 0 API Key</span>
          </div>
          <button class="btn btn-sm" id="btn-refresh-session-queue">${icons.refresh} Actualizar ahora</button>
        </div>
        <div class="panel-body" style="display:flex;flex-direction:column;gap:8px">
          <div style="font-size:12.5px;color:var(--text-secondary)">
            Dime en el chat de esta sesion <strong>"procesa la cola"</strong> (o <strong>"procesa el job #${jobs[0].id}"</strong>) y en cuanto lo resuelva aparecera aqui automaticamente.
          </div>
          ${jobs.map((j) => `
            <div class="cr-ver-row">
              <div>
                <strong>Job #${j.id} · ${escHtml(j.title)}</strong>
                <div style="font-size:11px;color:var(--text-muted);font-family:var(--font-mono)">${escHtml(j.job_type)} · ${escHtml(j.creator_slug)} · ~${j.prefix_est_tokens + j.prompt_est_tokens} tok</div>
              </div>
              <div style="display:flex;gap:6px;flex-wrap:wrap">
                <button class="btn btn-sm" data-inspect-job="${j.id}">Prompt / Pegar JSON</button>
                <button class="btn btn-danger btn-sm" data-cancel-job="${j.id}" ${!canWrite ? "disabled" : ""}>Cancelar</button>
              </div>
            </div>
          `).join("")}
        </div>
      </div>
    `;
  };

  const renderSettingsTab = () => {
    const g = overview.gemini;
    const s = g.settings;
    const mode = g.engine_mode || s.engine_mode || "agy_cli";
    const badgeLabel = mode === "agy_cli"
      ? (g.agy_available ? "Antigravity Auto Conectado (0 API Key)" : "agy.exe no detectado")
      : (mode === "session" ? "Cola Manual de Sesion" : (g.configured ? `Gemini API (${escHtml(g.masked_key)})` : "Gemini API sin Key"));
    const badgeCls = (mode === "agy_cli" && g.agy_available) || mode === "session" || g.configured ? "badge-ok" : "badge-danger";

    return `
      <div class="panel" style="max-width:780px">
        <div class="panel-header">
          <span>Motor IA de ThunderHub Desktop</span>
          <span class="badge ${badgeCls}">${badgeLabel}</span>
        </div>
        <div class="panel-body" style="display:flex;flex-direction:column;gap:14px">
          <div class="field">
            <label>Modo de Ejecucion</label>
            <select class="select" id="cfg-engine-mode">
              <option value="agy_cli" ${mode === "agy_cli" ? "selected" : ""}>Antigravity Local Automatico (agy CLI · 0 API Key · Sin procesar cola)</option>
              <option value="session" ${mode === "session" ? "selected" : ""}>Cola Manual con Jordan en Chat (0 API Key)</option>
              <option value="gemini_api" ${mode === "gemini_api" ? "selected" : ""}>Google Gemini API directa (Requiere GEMINI_API_KEY)</option>
            </select>
          </div>

          ${mode === "agy_cli" ? `
            <div class="alert" style="font-size:12.5px">
              <strong>Conectado automaticamente en PC:</strong> Usa el CLI oficial de Antigravity (<code>${escHtml(g.agy_binary || "agy.exe")}</code>) con tu sesion iniciada. Al pulsar cualquier boton en El Creador, se ejecuta y responde directo aqui sin volver al chat ni usar API Keys.
            </div>
            <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:10px">
              <div class="field">
                <label>Modelo Rapido (Sketches, Critic & Tandas x5)</label>
                <input class="input" id="cfg-agy-fast" value="${escHtml(s.agy_model_fast || "gemini-helium-low")}" />
              </div>
              <div class="field">
                <label>Modelo Estandar (Desarrollo Pro & Skills)</label>
                <input class="input" id="cfg-agy-std" value="${escHtml(s.agy_model_standard || "gemini-4-neon-medium")}" />
              </div>
              <div class="field">
                <label>Modelo Pro (Carril Industrial)</label>
                <input class="input" id="cfg-agy-pro" value="${escHtml(s.agy_model_pro || "gemini-4-neon-high")}" />
              </div>
            </div>
          ` : ""}

          ${mode === "session" ? `
            <div class="alert" style="font-size:12.5px">
              <strong>Modo Cola Manual:</strong> Encola encargos en SQLite para que los resuelva Jordan desde el chat cuando escribas "procesar cola".
            </div>
          ` : ""}

          ${mode === "gemini_api" ? `
            <div style="display:flex;flex-direction:column;gap:12px">
              <div class="field">
                <label>GEMINI_API_KEY (local: <code>data/.gemini_api_key</code>)</label>
                <input class="input" type="password" id="cfg-gemini-key" placeholder="${g.configured ? "Deja vacio para conservar la key actual o pega una nueva..." : "Pega tu AIzaSy... de Google AI Studio"}" autocomplete="off" />
              </div>
              <div style="display:grid;grid-template-columns:1fr 1fr 1fr;gap:10px">
                <div class="field">
                  <label>Modelo Rapido</label>
                  <input class="input" id="cfg-model-fast" value="${escHtml(s.model_fast)}" />
                </div>
                <div class="field">
                  <label>Modelo Estandar</label>
                  <input class="input" id="cfg-model-std" value="${escHtml(s.model_standard)}" />
                </div>
                <div class="field">
                  <label>Modelo Pro</label>
                  <input class="input" id="cfg-model-pro" value="${escHtml(s.model_pro)}" />
                </div>
              </div>
            </div>
          ` : ""}

          <div style="display:flex;gap:8px;flex-wrap:wrap">
            <button class="btn btn-primary" id="btn-save-gemini" ${!canWrite ? "disabled" : ""}>${icons.check} Guardar Motor y Configuracion</button>
            ${mode !== "session" ? `<button class="btn" id="btn-test-gemini" ${!canWrite ? "disabled" : ""}>${icons.refresh} Probar Conexion (${mode === "agy_cli" ? "Antigravity CLI" : "Gemini API"})</button>` : ""}
          </div>
          ${testConnResult ? `
            <div class="alert ${testConnResult.ok ? "" : "alert-danger"}" style="font-size:12px">
              ${testConnResult.ok
                ? `<strong>Conexion OK.</strong> Modelos disponibles: <code>${escHtml((testConnResult.models || []).slice(0, 10).map((m) => (typeof m === "string" ? m : m.id)).join(", "))}</code>`
                : `<strong>Error de conexion:</strong> ${escHtml(testConnResult.error || "Fallo")}`}
            </div>
          ` : ""}
        </div>
      </div>
    `;
  };

  const draw = () => {
    const engineMode = overview.gemini.engine_mode || overview.gemini.settings?.engine_mode || "agy_cli";
    lastPendingIds = (overview.session_jobs || []).map((j) => j.id).join(",");
    const headerBadgeCls = (engineMode === "agy_cli" && overview.gemini.agy_available) || engineMode === "session" || overview.gemini.configured ? "badge-ok" : "badge-warn";
    const headerBadgeTxt = engineMode === "agy_cli"
      ? (overview.gemini.agy_available ? `Motor: Antigravity Auto (${overview.gemini.settings?.agy_model_fast || "helium"})` : "Antigravity CLI no encontrado")
      : (engineMode === "session"
        ? "Motor: Cola Manual (Jordan)"
        : (overview.gemini.configured ? `Gemini OK (${overview.gemini.settings.model_fast})` : "Gemini sin API Key"));
    container.innerHTML = `
      <div class="page-head">
        <div>
          <h1 class="page-title">El Creador — Fabrica IA Auto-Mejorable</h1>
          <p class="page-desc">6 Creadores Acertados · Pipeline 6 Etapas con Sketches · Creacion en Masa por Tandas de 5 · Feedback Flywheel.</p>
        </div>
        <div style="display:flex;gap:8px;align-items:center;flex-wrap:wrap">
          <span class="badge ${headerBadgeCls}">
            ${escHtml(headerBadgeTxt)}
          </span>
          <div class="tabs-bar" style="margin:0">
            <button class="tab-btn ${subTab === "pipeline" ? "active" : ""}" data-cr-tab="pipeline">Forja 6 Etapas</button>
            <button class="tab-btn ${subTab === "batch" ? "active" : ""}" data-cr-tab="batch">Creacion en Masa (x5)</button>
            <button class="tab-btn ${subTab === "mastery" ? "active" : ""}" data-cr-tab="mastery">Controlador & Maestria</button>
            <button class="tab-btn ${subTab === "settings" ? "active" : ""}" data-cr-tab="settings">Motor IA</button>
          </div>
        </div>
      </div>

      ${busyMsg ? `
        <div class="alert alert-warn" style="margin-bottom:14px;display:flex;align-items:center;gap:10px">
          <span>${icons.bolt}</span>
          <strong>${escHtml(busyMsg)}</strong>
        </div>
      ` : ""}

      ${renderSessionQueueBanner()}

      ${subTab === "pipeline" ? renderPipelineTab() : ""}
      ${subTab === "batch" ? renderBatchTab() : ""}
      ${subTab === "mastery" ? renderMasteryTab() : ""}
      ${subTab === "settings" ? renderSettingsTab() : ""}
    `;

    // Eventos de la Cola de Sesion Local
    container.querySelector("#btn-refresh-session-queue")?.addEventListener("click", async () => {
      await refreshAllActive();
      toast("Estado actualizado", "ok");
      draw();
    });
    container.querySelectorAll("[data-cancel-job]").forEach((b) =>
      b.addEventListener("click", async () => {
        try {
          await api(`/api/creator/session-jobs/${Number(b.dataset.cancelJob)}/cancel`, { method: "POST", body: {} });
          await refreshAllActive();
          toast("Encargo cancelado", "ok");
          draw();
        } catch (err) { toast(err.message, "err"); }
      })
    );
    container.querySelectorAll("[data-inspect-job]").forEach((b) =>
      b.addEventListener("click", async () => {
        const jid = Number(b.dataset.inspectJob);
        try {
          const job = await api(`/api/creator/session-jobs/${jid}`);
          const fullPrompt = `${job.system_prefix}\n\n---\n\n${job.user_prompt}`;
          ctx.openModal({
            title: `Encargo de Sesion #${job.id} (${job.job_type})`,
            body: `
              <div style="display:flex;flex-direction:column;gap:10px">
                <div style="font-size:12px;color:var(--text-secondary)">
                  Normalmente solo di a Jordan en el chat <strong>"procesa la cola"</strong>. Si prefieres inyectar el JSON manualmente, puedes copiar el prompt y pegar la respuesta aqui:
                </div>
                <div class="field">
                  <label>Prompt Compilado (Skill + Cerebro ADN + Encargo)</label>
                  <textarea class="textarea" id="sj-prompt" rows="7" readonly>${escHtml(fullPrompt)}</textarea>
                </div>
                <div class="field">
                  <label>Respuesta JSON (opcional manual)</label>
                  <textarea class="textarea" id="sj-resp" rows="7" placeholder="Pega aqui el JSON si quieres completarlo manualmente..."></textarea>
                </div>
              </div>
            `,
            footer: `<button class="btn" id="sj-copy">${icons.copy} Copiar Prompt</button><button class="btn" data-close-modal>Cerrar</button><button class="btn btn-primary" id="sj-submit">${icons.check} Aplicar JSON</button>`,
            onMount(m) {
              m.querySelector("#sj-copy").addEventListener("click", async () => {
                await navigator.clipboard.writeText(fullPrompt);
                toast("Prompt copiado", "ok");
              });
              m.querySelector("#sj-submit").addEventListener("click", async () => {
                const raw = m.querySelector("#sj-resp").value.trim();
                if (!raw) { toast("Pega un JSON primero", "err"); return; }
                try {
                  await api(`/api/creator/session-jobs/${jid}/complete`, { method: "POST", body: { response: raw } });
                  ctx.closeModal();
                  await refreshAllActive();
                  toast(`Encargo #${jid} completado y validado`, "ok");
                  draw();
                } catch (err) { toast(err.message, "err"); }
              });
            },
          });
        } catch (err) { toast(err.message, "err"); }
      })
    );

    // Enlazar eventos globales de tabs y selector de creadores
    container.querySelectorAll("[data-cr-tab]").forEach((b) =>
      b.addEventListener("click", async () => {
        subTab = b.dataset.crTab;
        if (subTab === "mastery") await loadMastery(selectedCreator);
        draw();
      })
    );
    container.querySelectorAll("[data-pick-creator]").forEach((b) =>
      b.addEventListener("click", async () => {
        applyCreatorPreset(b.dataset.pickCreator);
        if (subTab === "mastery") await loadMastery(selectedCreator);
        draw();
      })
    );
    container.querySelectorAll("[data-mastery-pick]").forEach((b) =>
      b.addEventListener("click", async () => {
        await loadMastery(b.dataset.masteryPick);
        draw();
      })
    );

    // ---- EVENTOS PIPELINE ----
    if (subTab === "pipeline") {
      if (activeRun?.final_artifact?.preview && activeRun.creator_slug === "menus") {
        wireMenuPreviewInteractions(container.querySelector("#pipe-preview-host"), activeRun.final_artifact.preview, false);
      }
      container.querySelector("#btn-load-pipe-preset")?.addEventListener("click", () => {
        if (PIPELINE_PRESETS[selectedCreator]) {
          pipeForm = { ...PIPELINE_PRESETS[selectedCreator], seed: "" };
          draw();
        }
      });
      container.querySelector("#btn-start-pipe")?.addEventListener("click", async () => {
        pipeForm.title = container.querySelector("#pipe-title")?.value.trim() || "";
        pipeForm.modality = container.querySelector("#pipe-mod")?.value || "survival";
        pipeForm.lane = container.querySelector("#pipe-lane")?.value || "standard";
        pipeForm.prompt = container.querySelector("#pipe-prompt")?.value.trim() || "";
        pipeForm.seed = container.querySelector("#pipe-seed")?.value.trim() || "";
        busyMsg = "Ejecutando Etapa 0 (Context Knapsack) + Etapa 1 (3 Sketches baratos con Gemini)...";
        draw();
        try {
          activeRun = await api("/api/creator/runs", {
            method: "POST",
            body: {
              creator_slug: selectedCreator,
              title: pipeForm.title,
              modality: pipeForm.modality,
              lane: pipeForm.lane,
              prompt: pipeForm.prompt,
              seed_examples: pipeForm.seed ? [pipeForm.seed] : [],
            },
          });
          selectedSketchIdx = 0;
          await refreshOverview();
          toast(
            activeRun.status === "awaiting_session"
              ? `Encolado para Sesion Jordan (Job #${activeRun.pending_session_job?.id || ""}) — avisame en el chat`
              : "Etapa 1 lista: elige el Sketch ganador en Gate #1",
            "ok"
          );
        } catch (err) {
          toast(err.message, "err");
        } finally {
          busyMsg = "";
          draw();
        }
      });

      container.querySelectorAll("[data-pick-sketch]").forEach((card) =>
        card.addEventListener("click", () => {
          selectedSketchIdx = Number(card.dataset.pickSketch);
          if (activeRun) activeRun.selected_sketch_idx = selectedSketchIdx;
          draw();
        })
      );
      container.querySelector("#btn-build-sketch")?.addEventListener("click", async () => {
        if (!activeRun) return;
        steerNoteSketch = container.querySelector("#pipe-steer-sketch")?.value || "";
        busyMsg = "Ejecutando Etapas 2 (Desarrollo) → 3 (Bugs & Red-Team) → 4 (Visual/UX) → 5 (Optimizacion)...";
        draw();
        try {
          activeRun = await api(`/api/creator/runs/${activeRun.id}/select-sketch`, {
            method: "POST",
            body: { sketch_idx: activeRun.selected_sketch_idx ?? selectedSketchIdx, steer_notes: steerNoteSketch },
          });
          await refreshOverview();
          toast(
            activeRun.status === "awaiting_session"
              ? `Construccion encolada para Sesion Jordan (Job #${activeRun.pending_session_job?.id || ""})`
              : "Pipeline completado hasta Gate #2 — listo para validar",
            "ok"
          );
        } catch (err) {
          toast(err.message, "err");
        } finally {
          busyMsg = "";
          draw();
        }
      });

      container.querySelectorAll("[data-rerun-stage]").forEach((btn) =>
        btn.addEventListener("click", async () => {
          if (!activeRun) return;
          const stageNum = Number(btn.dataset.rerunStage);
          const instr = container.querySelector("#pipe-rerun-instr")?.value || "";
          busyMsg = `Re-ejecutando quirurgicamente Etapa ${stageNum}...`;
          draw();
          try {
            activeRun = await api(`/api/creator/runs/${activeRun.id}/rerun-stage`, {
              method: "POST",
              body: { stage_num: stageNum, instruction: instr },
            });
            await refreshOverview();
            toast(`Etapa ${stageNum} actualizada`, "ok");
          } catch (err) {
            toast(err.message, "err");
          } finally {
            busyMsg = "";
            draw();
          }
        })
      );

      container.querySelector("#btn-copy-final-yaml")?.addEventListener("click", async () => {
        const txt = container.querySelector("#pipe-final-yaml")?.value || "";
        await navigator.clipboard.writeText(txt);
        toast("YAML copiado al portapapeles", "ok");
      });
      container.querySelector("#btn-export-lab")?.addEventListener("click", async () => {
        if (!activeRun) return;
        try {
          const res = await api(`/api/creator/runs/${activeRun.id}/export-lab`, { method: "POST", body: {} });
          activeRun.lab_project_slug = res.lab_slug;
          toast(`Guardado en Laboratorio: ${res.lab_slug}`, "ok");
          draw();
        } catch (err) {
          toast(err.message, "err");
        }
      });
      container.querySelector("#btn-open-lab-proj")?.addEventListener("click", () => {
        if (activeRun?.lab_project_slug) navigate(`lab/${activeRun.lab_project_slug}`);
      });

      container.querySelectorAll("[data-pipe-s10]").forEach((b) =>
        b.addEventListener("click", () => {
          pipeScore10 = Number(b.dataset.pipeS10);
          draw();
        })
      );
      container.querySelector("#pipe-soma-score")?.addEventListener("input", (e) => {
        const v = Number(e.target.value);
        if (!Number.isNaN(v)) pipeScore10 = Math.max(1, Math.min(10, v));
      });
      container.querySelectorAll("[data-pipe-fb]").forEach((btn) =>
        btn.addEventListener("click", async () => {
          if (!activeRun?.final_artifact) return;
          const verdict = btn.dataset.pipeFb;
          const score = Math.max(1, Math.min(10, Number(container.querySelector("#pipe-soma-score")?.value || pipeScore10 || 8)));
          const comment = container.querySelector("#pipe-fb-comment")?.value || "";
          const editedYaml = container.querySelector("#pipe-final-yaml")?.value || "";
          try {
            await api(`/api/creator/artifacts/${activeRun.final_artifact.id}/feedback`, {
              method: "POST",
              body: {
                verdict,
                soma_scores: { global: score },
                comment,
                human_diff_text: editedYaml !== activeRun.final_artifact.compiled_output ? editedYaml : "",
              },
            });
            activeRun = await api(`/api/creator/runs/${activeRun.id}`);
            await refreshOverview();
            toast(`Feedback '${verdict}' (${score}/10) registrado para auto-entrenamiento`, "ok");
            draw();
          } catch (err) {
            toast(err.message, "err");
          }
        })
      );

      container.querySelectorAll("[data-open-run]").forEach((b) =>
        b.addEventListener("click", async () => {
          activeRun = await api(`/api/creator/runs/${Number(b.dataset.openRun)}`);
          selectedCreator = activeRun.creator_slug;
          draw();
        })
      );
    }

    // ---- EVENTOS BATCH (MICRO-LOTES DE 5) ----
    if (subTab === "batch") {
      for (const art of activeBatch?.current_round_artifacts || []) {
        if (art.creator_slug === "menus") {
          wireMenuPreviewInteractions(container.querySelector(`[data-art-preview-host="${art.id}"]`), art.preview, true);
        }
      }
      container.querySelector("#btn-start-batch")?.addEventListener("click", async () => {
        batchForm.title = container.querySelector("#batch-title")?.value.trim() || `Lote ${selectedCreator}`;
        batchForm.modality = container.querySelector("#batch-mod")?.value || "survival";
        batchForm.topic_brief = container.querySelector("#batch-topic")?.value.trim() || "";
        batchForm.seed1 = container.querySelector("#batch-seed1")?.value.trim() || "";
        batchForm.seed2 = container.querySelector("#batch-seed2")?.value.trim() || "";
        busyMsg = "Generando Ronda #1 (5 disenos optimizados con Prefix Cache + Compact DSL)...";
        draw();
        try {
          activeBatch = await api("/api/creator/batches", {
            method: "POST",
            body: {
              creator_slug: selectedCreator,
              title: batchForm.title,
              modality: batchForm.modality,
              topic_brief: batchForm.topic_brief,
              seed_examples: [batchForm.seed1, batchForm.seed2].filter(Boolean),
            },
          });
          focusedArtId = activeBatch.current_round_artifacts?.[0]?.id || null;
          await refreshOverview();
          toast(
            activeBatch.status === "generating"
              ? `Tanda de 5 encolada para Sesion Jordan (Job #${activeBatch.pending_session_job?.id || ""}) — avisame en el chat`
              : "Tanda de 5 generada y PAUSADA para tu validacion",
            "ok"
          );
        } catch (err) {
          toast(err.message, "err");
        } finally {
          busyMsg = "";
          draw();
        }
      });

      container.querySelectorAll("[data-focus-art]").forEach((card) =>
        card.addEventListener("click", () => {
          focusedArtId = Number(card.dataset.focusArt);
          container.querySelectorAll(".cr-triage-card.focused").forEach((c) => c.classList.remove("focused"));
          card.classList.add("focused");
        })
      );

      container.querySelectorAll("[data-art-s10]").forEach((btn) =>
        btn.addEventListener("click", (e) => {
          e.stopPropagation();
          const [idStr, nStr] = btn.dataset.artS10.split(":");
          const id = Number(idStr);
          const n = Number(nStr);
          const d = rejectDrafts.get(id) || { tags: new Set(), comment: "", score: n };
          d.score = n;
          d.scoreTouched = true;
          rejectDrafts.set(id, d);
          const bar = btn.parentElement;
          bar?.querySelectorAll(".cr-s10-btn").forEach((b) => b.classList.toggle("active", b === btn));
        })
      );

      container.querySelectorAll("[data-toggle-rtag]").forEach((btn) =>
        btn.addEventListener("click", (e) => {
          e.stopPropagation();
          const [idStr, tagId] = btn.dataset.toggleRtag.split(":");
          const id = Number(idStr);
          const d = rejectDrafts.get(id) || { tags: new Set(), comment: "", score: 8 };
          if (d.tags.has(tagId)) d.tags.delete(tagId);
          else d.tags.add(tagId);
          rejectDrafts.set(id, d);
          btn.classList.toggle("on", d.tags.has(tagId));
        })
      );

      container.querySelectorAll("[data-art-comment]").forEach((inp) =>
        inp.addEventListener("input", () => {
          const id = Number(inp.dataset.artComment);
          const d = rejectDrafts.get(id) || { tags: new Set(), comment: "", score: 8 };
          d.comment = inp.value;
          rejectDrafts.set(id, d);
        })
      );

      const submitTriage = async (artId, verdict) => {
        const d = rejectDrafts.get(artId) || { tags: new Set(), comment: "", score: verdict === "golden" ? 9 : 3 };
        const finalScore = d.scoreTouched ? d.score : (verdict === "golden" ? Math.max(8, d.score || 9) : Math.min(4, d.score || 3));
        try {
          await api(`/api/creator/artifacts/${artId}/feedback`, {
            method: "POST",
            body: {
              verdict,
              soma_scores: { global: finalScore },
              reason_tags: Array.from(d.tags),
              comment: d.comment,
            },
          });
          activeBatch = await api(`/api/creator/batches/${activeBatch.id}`);
          await refreshOverview();
          toast(verdict === "golden" ? `Guardado como ORO (${finalScore}/10) en Golden Bank` : `Descartado (${finalScore}/10) y registrado para entrenamiento`, "ok");
          draw();
        } catch (err) {
          toast(err.message, "err");
        }
      };

      container.querySelectorAll("[data-triage-gold]").forEach((b) =>
        b.addEventListener("click", (e) => { e.stopPropagation(); submitTriage(Number(b.dataset.triageGold), "golden"); })
      );
      container.querySelectorAll("[data-triage-reject]").forEach((b) =>
        b.addEventListener("click", (e) => { e.stopPropagation(); submitTriage(Number(b.dataset.triageReject), "rejected"); })
      );
      container.querySelectorAll("[data-triage-promote]").forEach((b) =>
        b.addEventListener("click", async (e) => {
          e.stopPropagation();
          const artId = Number(b.dataset.triagePromote);
          busyMsg = "Promoviendo diseno ganador al Pipeline Pro (Etapas 2 → 5)...";
          draw();
          try {
            activeRun = await api(`/api/creator/artifacts/${artId}/promote`, { method: "POST", body: {} });
            selectedCreator = activeRun.creator_slug;
            await refreshOverview();
            subTab = "pipeline";
            toast("Diseno promovido y pulido en Pipeline Pro", "ok");
          } catch (err) {
            toast(err.message, "err");
          } finally {
            busyMsg = "";
            draw();
          }
        })
      );

      container.querySelector("#btn-batch-next5")?.addEventListener("click", async () => {
        if (!activeBatch) return;
        steerNoteBatch = container.querySelector("#batch-steer-next")?.value || "";
        busyMsg = `Generando Ronda #${activeBatch.round_num + 1} (+5 nuevos aplicando tu feedback de la ronda previa)...`;
        draw();
        try {
          activeBatch = await api(`/api/creator/batches/${activeBatch.id}/continue`, {
            method: "POST",
            body: { steer_note: steerNoteBatch },
          });
          steerNoteBatch = "";
          focusedArtId = activeBatch.current_round_artifacts?.[0]?.id || null;
          await refreshOverview();
          toast(
            activeBatch.status === "generating"
              ? `Ronda #${activeBatch.round_num + 1} (+5) encolada para Sesion Jordan`
              : `Ronda #${activeBatch.round_num} lista y PAUSADA para validacion`,
            "ok"
          );
        } catch (err) {
          toast(err.message, "err");
        } finally {
          busyMsg = "";
          draw();
        }
      });

      container.querySelector("#btn-batch-stop")?.addEventListener("click", async () => {
        if (!activeBatch) return;
        try {
          activeBatch = await api(`/api/creator/batches/${activeBatch.id}/stop`, { method: "POST", body: {} });
          await refreshOverview();
          toast("Sesion detenida. Puedes compilar el aprendizaje en Controlador & Maestria.", "ok");
          draw();
        } catch (err) {
          toast(err.message, "err");
        }
      });

      container.querySelector("#btn-go-compile-from-batch")?.addEventListener("click", async () => {
        if (activeBatch) selectedCreator = activeBatch.creator_slug;
        subTab = "mastery";
        await loadMastery(selectedCreator);
        draw();
      });

      container.querySelectorAll("[data-open-batch]").forEach((b) =>
        b.addEventListener("click", async () => {
          activeBatch = await api(`/api/creator/batches/${Number(b.dataset.openBatch)}`);
          selectedCreator = activeBatch.creator_slug;
          focusedArtId = activeBatch.current_round_artifacts?.[0]?.id || null;
          draw();
        })
      );
    }

    // ---- EVENTOS MAESTRIA & COMPILADOR ----
    if (subTab === "mastery") {
      container.querySelector("#btn-compile-skill")?.addEventListener("click", async () => {
        const dir = container.querySelector("#compile-directive")?.value || "";
        busyMsg = `Compilando evolucion de skill para ${selectedCreator} (analizando causas raiz + comprimiendo)...`;
        draw();
        try {
          lastCompileResult = await api(`/api/creator/skills/${selectedCreator}/compile-evolution`, {
            method: "POST",
            body: { extra_directive: dir },
          });
          await loadMastery(selectedCreator);
          await refreshOverview();
          toast(
            lastCompileResult.queued
              ? `Evolucion ${lastCompileResult.version_tag} encolada para Sesion Jordan (Job #${lastCompileResult.session_job?.id || ""})`
              : `Candidata ${lastCompileResult.version_tag} generada — revisa el Diff antes de promover`,
            "ok"
          );
        } catch (err) {
          toast(err.message, "err");
        } finally {
          busyMsg = "";
          draw();
        }
      });

      container.querySelectorAll("[data-promote-ver]").forEach((b) =>
        b.addEventListener("click", async () => {
          const vid = Number(b.dataset.promoteVer);
          try {
            const res = await api(`/api/creator/skills/${selectedCreator}/versions/${vid}/promote`, { method: "POST", body: {} });
            await loadMastery(selectedCreator);
            await refreshOverview();
            toast(`Version ${res.version_tag} activa y sincronizada con Skills`, "ok");
            draw();
          } catch (err) {
            toast(err.message, "err");
          }
        })
      );

      container.querySelector("#btn-save-manual-skill")?.addEventListener("click", async () => {
        const md = container.querySelector("#manual-skill-md")?.value || "";
        const note = container.querySelector("#manual-skill-note")?.value || "Edicion manual del Sr Ramos";
        try {
          const res = await api(`/api/creator/skills/${selectedCreator}/manual-version`, {
            method: "POST",
            body: { system_prompt_md: md, diff_summary: note },
          });
          await loadMastery(selectedCreator);
          await refreshOverview();
          toast(`Nueva version ${res.version_tag} guardada y activa`, "ok");
          draw();
        } catch (err) {
          toast(err.message, "err");
        }
      });

      container.querySelector("#btn-add-example")?.addEventListener("click", () => {
        ctx.openModal({
          title: `Anadir Ejemplo al Banco (${selectedCreator})`,
          body: `
            <form id="ex-form" style="display:flex;flex-direction:column;gap:10px">
              <div style="display:grid;grid-template-columns:1fr 1.6fr;gap:10px">
                <div class="field"><label>Tipo</label><select class="select" name="kind"><option value="golden">Oro (Golden Example)</option><option value="anti">Anti-Ejemplo (Evitar)</option></select></div>
                <div class="field"><label>Titulo</label><input class="input" name="title" required placeholder="Ej. Menu Tienda Almas Perfecto" /></div>
              </div>
              <div class="field"><label>Por que es bueno / malo</label><input class="input" name="reason_note" placeholder="Regla o motivo concreto..." /></div>
              <div class="field"><label>Contenido (YAML / JSON / Texto)</label><textarea class="textarea" name="output_payload" rows="7" required></textarea></div>
            </form>
          `,
          footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="ex-save">Guardar</button>`,
          onMount(m) {
            m.querySelector("#ex-save").addEventListener("click", async () => {
              const fd = new FormData(m.querySelector("#ex-form"));
              try {
                await api(`/api/creator/skills/${selectedCreator}/examples`, {
                  method: "POST",
                  body: {
                    kind: fd.get("kind"),
                    title: fd.get("title"),
                    reason_note: fd.get("reason_note"),
                    output_payload: fd.get("output_payload"),
                  },
                });
                ctx.closeModal();
                await loadMastery(selectedCreator);
                await refreshOverview();
                toast("Ejemplo anadido al banco", "ok");
                draw();
              } catch (err) {
                toast(err.message, "err");
              }
            });
          },
        });
      });

      container.querySelectorAll("[data-del-example]").forEach((b) =>
        b.addEventListener("click", async () => {
          try {
            await api(`/api/creator/examples/${Number(b.dataset.delExample)}`, { method: "DELETE" });
            await loadMastery(selectedCreator);
            await refreshOverview();
            toast("Ejemplo eliminado", "ok");
            draw();
          } catch (err) {
            toast(err.message, "err");
          }
        })
      );
    }

    // ---- EVENTOS CONFIG MOTOR IA ----
    if (subTab === "settings") {
      container.querySelector("#cfg-engine-mode")?.addEventListener("change", () => {
        const modeVal = container.querySelector("#cfg-engine-mode")?.value || "session";
        overview.gemini.engine_mode = modeVal;
        if (overview.gemini.settings) overview.gemini.settings.engine_mode = modeVal;
        draw();
      });
      container.querySelector("#btn-save-gemini")?.addEventListener("click", async () => {
        const modeVal = container.querySelector("#cfg-engine-mode")?.value || "agy_cli";
        const keyVal = container.querySelector("#cfg-gemini-key")?.value.trim() || "";
        const body = { engine_mode: modeVal };
        const agyF = container.querySelector("#cfg-agy-fast")?.value.trim();
        const agyS = container.querySelector("#cfg-agy-std")?.value.trim();
        const agyP = container.querySelector("#cfg-agy-pro")?.value.trim();
        if (agyF) body.agy_model_fast = agyF;
        if (agyS) body.agy_model_standard = agyS;
        if (agyP) body.agy_model_pro = agyP;
        const mF = container.querySelector("#cfg-model-fast")?.value.trim();
        const mS = container.querySelector("#cfg-model-std")?.value.trim();
        const mP = container.querySelector("#cfg-model-pro")?.value.trim();
        if (mF) body.model_fast = mF;
        if (mS) body.model_standard = mS;
        if (mP) body.model_pro = mP;
        if (keyVal) body.api_key = keyVal;
        try {
          await api("/api/creator/settings", { method: "POST", body });
          await refreshOverview();
          const lbl = modeVal === "agy_cli" ? "Antigravity Auto (0 API Key)" : (modeVal === "session" ? "Cola Manual (Jordan)" : "Gemini API");
          toast(`Motor guardado: ${lbl}`, "ok");
          draw();
        } catch (err) {
          toast(err.message, "err");
        }
      });

      container.querySelector("#btn-test-gemini")?.addEventListener("click", async () => {
        const modeVal = container.querySelector("#cfg-engine-mode")?.value || "agy_cli";
        busyMsg = modeVal === "agy_cli" ? "Probando conexion con Antigravity CLI local..." : "Probando conexion con Google Gemini API...";
        draw();
        try {
          testConnResult = await api("/api/creator/settings/test", { method: "POST", body: { engine_mode: modeVal } });
          toast("Conexion verificada", "ok");
        } catch (err) {
          testConnResult = { ok: false, error: err.message };
          toast(err.message, "err");
        } finally {
          busyMsg = "";
          draw();
        }
      });
    }
  };

  draw();
  return () => {
    clearInterval(pollTimer);
    window.removeEventListener("keydown", onKeyDown);
    const ft = document.getElementById("mc-float-tip");
    if (ft) ft.style.display = "none";
  };
}
