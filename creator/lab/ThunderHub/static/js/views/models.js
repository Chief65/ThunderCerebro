import { api, escHtml, fmtBytes, fmtDate } from "../api.js";
import { icons } from "../icons.js";
import { mountModelViewer } from "../viewer3d.js";

export async function renderModelsView(container, ctx) {
  const { user, subSlug, toast, openModal, closeModal, navigate } = ctx;
  const canWrite = user.permissions.includes("write:models");
  const isAdmin = user.permissions.includes("delete:any");

  let activeViewer = null;
  const cleanup = () => { if (activeViewer) { activeViewer.destroy(); activeViewer = null; } };

  if (subSlug) {
    await renderModelDetail(container, subSlug, { isAdmin, toast, navigate, setViewer: (v) => { cleanup(); activeViewer = v; } });
    return cleanup;
  }

  let q = "";
  let targetFilter = "";
  const data = await api("/api/models");

  const draw = () => {
    const list = data.models.filter((m) => {
      if (targetFilter && m.target !== targetFilter) return false;
      if (q && !(`${m.name} ${m.slug} ${m.command} ${m.namespace}`).toLowerCase().includes(q)) return false;
      return true;
    });

    container.innerHTML = `
      <div class="page-header">
        <div>
          <h1 class="page-title">Catalogo de Modelos 3D</h1>
          <p class="page-desc">Explora modelos ItemsAdder 4.0.18 y blueprints ModelEngine R4.2.0 con preview de estudio, visor 3D interactivo y descarga optimizada.</p>
        </div>
        ${canWrite ? `<button class="btn btn-primary" id="btn-upload-model">${icons.upload} Subir y optimizar .bbmodel</button>` : ""}
      </div>

      <div class="toolbar">
        <div class="search-box">
          ${icons.search}
          <input class="input" id="model-search" value="${escHtml(q)}" placeholder="Buscar por nombre, namespace o comando..." />
        </div>
        <div class="filter-pills">
          <button class="pill ${!targetFilter ? "active" : ""}" data-tf="">Todos (${data.models.length})</button>
          <button class="pill ${targetFilter === "itemsadder" ? "active" : ""}" data-tf="itemsadder">ItemsAdder 3D (${data.models.filter((x) => x.target === "itemsadder").length})</button>
          <button class="pill ${targetFilter === "modelengine" ? "active" : ""}" data-tf="modelengine">ModelEngine R4 (${data.models.filter((x) => x.target === "modelengine").length})</button>
        </div>
      </div>

      ${list.length ? `
        <div class="workshop-grid">
          ${list.map((m) => `
            <article class="model-tile" data-model-slug="${escHtml(m.slug)}">
              <div class="model-poster">
                <div class="model-poster-grid" aria-hidden="true"></div>
                <img
                  class="model-poster-img"
                  src="/api/models/${escHtml(m.slug)}/thumb?v=${m.created_at}"
                  alt="${escHtml(m.name)}, vista previa 3D"
                  loading="lazy"
                  decoding="async"
                />
                <div class="poster-pills">
                  <span class="poster-pill ${m.target === "modelengine" ? "poster-pill-meg" : "poster-pill-ia"}">
                    ${m.target === "modelengine" ? "MEG R4" : "ItemsAdder"}
                  </span>
                  ${m.animations.length ? `<span class="poster-pill poster-pill-anim">${m.animations.length} anim</span>` : ""}
                </div>
                <button
                  type="button"
                  class="poster-action"
                  data-copy-cmd="${escHtml(m.command)}"
                  title="Copiar ${escHtml(m.command)}"
                  aria-label="Copiar comando ${escHtml(m.command)}"
                >${icons.copy}</button>
              </div>
              <div class="model-tile-meta">
                <h3 class="model-tile-title">${escHtml(m.name)}</h3>
                <p class="model-tile-sub">@${escHtml(m.namespace)} · ${m.cubes} cubos</p>
                <span class="model-tile-stat">${fmtBytes(m.size_bytes)}</span>
              </div>
            </article>
          `).join("")}
        </div>
      ` : `<div class="empty-state"><h3>Sin modelos</h3><p>Sube un archivo .bbmodel para convertirlo, generar su preview 3D y agregarlo al catalogo.</p></div>`}
    `;

    container.querySelector("#model-search")?.addEventListener("input", (e) => {
      q = e.target.value.trim().toLowerCase();
      draw();
      const inp = container.querySelector("#model-search");
      inp.focus();
      inp.setSelectionRange(inp.value.length, inp.value.length);
    });
    container.querySelectorAll("[data-tf]").forEach((b) =>
      b.addEventListener("click", () => { targetFilter = b.dataset.tf; draw(); })
    );
    container.querySelectorAll("[data-copy-cmd]").forEach((b) =>
      b.addEventListener("click", async (e) => {
        e.stopPropagation();
        await navigator.clipboard.writeText(b.dataset.copyCmd);
        toast(`Copiado: ${b.dataset.copyCmd}`, "ok");
      })
    );
    container.querySelectorAll("[data-model-slug]").forEach((c) =>
      c.addEventListener("click", () => navigate(`models/${c.dataset.modelSlug}`))
    );
    container.querySelector("#btn-upload-model")?.addEventListener("click", () => {
      openModal({
        title: "Convertir y optimizar .bbmodel",
        body: `
          <form id="bb-upload-form" style="display:flex;flex-direction:column;gap:12px">
            <div class="field">
              <label>Archivo Blockbench (.bbmodel)</label>
              <input class="input" type="file" name="file" accept=".bbmodel" required />
            </div>
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">
              <div class="field">
                <label>Destino</label>
                <select class="select" name="target">
                  <option value="auto">Automatico (recomendado)</option>
                  <option value="itemsadder">ItemsAdder 4.0.18</option>
                  <option value="modelengine">ModelEngine R4.2.0</option>
                </select>
              </div>
              <div class="field">
                <label>Namespace ItemsAdder</label>
                <input class="input" name="namespace" value="thunder_weapons" />
              </div>
            </div>
            <div class="field">
              <label>Material base (opcional, solo ItemsAdder)</label>
              <input class="input" name="material" placeholder="Ej. NETHERITE_AXE, IRON_SWORD, PAPER" />
            </div>
            <div id="bb-result"></div>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cerrar</button><button class="btn btn-primary" id="bb-run">Optimizar y guardar</button>`,
        onMount(m) {
          m.querySelector("#bb-run").addEventListener("click", async () => {
            const btn = m.querySelector("#bb-run");
            const fd = new FormData(m.querySelector("#bb-upload-form"));
            fd.set("save_to_catalog", "true");
            btn.disabled = true;
            btn.textContent = "Optimizando y renderizando...";
            try {
              const res = await api("/api/models/convert", { method: "POST", body: fd });
              toast(`Modelo '${res.slug}' optimizado (${res.savings_pct}% ahorro)`, "ok");
              closeModal();
              navigate(`models/${res.slug}`);
            } catch (err) {
              m.querySelector("#bb-result").innerHTML = `<div class="alert alert-danger">${escHtml(err.message)}</div>`;
              btn.disabled = false;
              btn.textContent = "Optimizar y guardar";
            }
          });
        },
      });
    });
  };
  draw();
  return cleanup;
}

async function renderModelDetail(container, slug, { isAdmin, toast, navigate, setViewer }) {
  const res = await api(`/api/models/${slug}`);
  const m = res.model;
  let viewMode = "interactive"; // 'interactive' | 'studio'

  const drawDetail = async () => {
    container.innerHTML = `
      <div class="page-header">
        <div>
          <div style="display:flex;align-items:center;gap:8px;margin-bottom:6px;flex-wrap:wrap">
            <button class="btn btn-ghost btn-sm" id="btn-back-models">${icons.arrowLeft} Modelos</button>
            <span class="badge ${m.target === "modelengine" ? "badge-info" : "badge-accent"}">${m.target === "modelengine" ? "ModelEngine R4" : "ItemsAdder 4.0.18"}</span>
            ${m.material ? `<span class="badge">${escHtml(m.material)}</span>` : ""}
          </div>
          <h1 class="page-title">${escHtml(m.name)}</h1>
          <p class="page-desc">${escHtml(m.notes || m.source_format)}</p>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap">
          <a class="btn btn-primary" href="/api/models/${escHtml(slug)}/download">${icons.download} Descargar ZIP optimizado</a>
          ${isAdmin ? `<button class="btn btn-danger" id="btn-del-model">${icons.trash} Eliminar</button>` : ""}
        </div>
      </div>

      <div style="display:grid;grid-template-columns:minmax(0,1.45fr) minmax(290px,1fr);gap:16px;align-items:start">
        <div class="panel">
          <div class="panel-header">
            <div style="display:flex;gap:6px;align-items:center">
              <button class="btn btn-sm ${viewMode === "interactive" ? "btn-primary" : ""}" id="mode-3d">3D Interactivo</button>
              <button class="btn btn-sm ${viewMode === "studio" ? "btn-primary" : ""}" id="mode-studio">Render HD</button>
            </div>
            <div style="display:flex;gap:6px;${viewMode === "studio" ? "visibility:hidden" : ""}">
              <button class="btn btn-sm" id="v-wire">Wireframe</button>
              <button class="btn btn-sm" id="v-spin">Rotar</button>
              <button class="btn btn-sm" id="v-reset">${icons.refresh} Reset</button>
            </div>
          </div>
          <div class="viewer-stage" id="viewer-stage">
            ${viewMode === "studio" ? `<img class="studio-render-img" src="/api/models/${escHtml(slug)}/thumb?v=${m.created_at}" alt="${escHtml(m.name)}" />` : ""}
          </div>
          <div style="padding:10px 14px;display:flex;justify-content:space-between;font-size:12px;color:var(--text-muted);font-family:var(--font-mono)">
            <span>${viewMode === "interactive" ? "Arrastra para orbitar · Rueda para zoom" : "Render de estudio 512x512 con texturas UV reales"}</span>
            <span>${m.cubes} cubos · ${m.bones} huesos</span>
          </div>
        </div>

        <div style="display:flex;flex-direction:column;gap:14px">
          <div class="panel">
            <div class="panel-header"><span>Comando en juego</span></div>
            <div class="panel-body" style="display:flex;align-items:center;justify-content:space-between;gap:8px">
              <code style="font-family:var(--font-mono);color:var(--accent);font-size:12.5px">${escHtml(m.command)}</code>
              <button class="btn btn-sm" id="btn-copy-main-cmd">${icons.copy} Copiar</button>
            </div>
          </div>

          <div class="panel">
            <div class="panel-header"><span>Especificaciones & Animaciones</span></div>
            <div class="panel-body" style="display:grid;grid-template-columns:1fr 1fr;gap:10px;font-size:12.5px">
              <div><div style="color:var(--text-muted)">Namespace</div><div style="font-family:var(--font-mono)">${escHtml(m.namespace)}</div></div>
              <div><div style="color:var(--text-muted)">Peso paquete</div><div style="font-family:var(--font-mono);color:var(--ok)">${fmtBytes(m.size_bytes)}</div></div>
              <div><div style="color:var(--text-muted)">Huesos / Cubos</div><div style="font-family:var(--font-mono)">${m.bones} / ${m.cubes}</div></div>
              <div><div style="color:var(--text-muted)">Subido por</div><div>${escHtml(m.created_by)} · ${fmtDate(m.created_at)}</div></div>
              <div style="grid-column:1/-1">
                <div style="color:var(--text-muted);margin-bottom:4px">Animaciones</div>
                ${m.animations.length ? m.animations.map((a) => `<span class="badge badge-ok" style="margin:2px 4px 2px 0">${escHtml(a)}</span>`).join("") : `<span style="color:var(--text-muted)">Sin animaciones de keyframes</span>`}
              </div>
            </div>
          </div>

          <div class="panel">
            <div class="panel-header"><span>Archivos del paquete (${res.files.length})</span></div>
            <div style="max-height:220px;overflow-y:auto">
              <table class="data-table">
                <tbody>
                  ${res.files.map((f) => `<tr><td style="font-family:var(--font-mono);font-size:11.5px">${escHtml(f.path)}</td><td style="text-align:right;font-family:var(--font-mono);font-size:11.5px;color:var(--text-muted)">${fmtBytes(f.size)}</td></tr>`).join("")}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      </div>
    `;

    container.querySelector("#btn-back-models").addEventListener("click", () => navigate("models"));
    container.querySelector("#mode-3d").addEventListener("click", () => { if (viewMode !== "interactive") { viewMode = "interactive"; drawDetail(); } });
    container.querySelector("#mode-studio").addEventListener("click", () => { if (viewMode !== "studio") { viewMode = "studio"; setViewer(null); drawDetail(); } });
    container.querySelector("#btn-copy-main-cmd").addEventListener("click", async () => {
      await navigator.clipboard.writeText(m.command);
      toast("Comando copiado", "ok");
    });
    container.querySelector("#btn-del-model")?.addEventListener("click", async () => {
      if (!confirm(`Eliminar modelo '${m.name}' del catalogo?`)) return;
      try {
        await api(`/api/models/${slug}`, { method: "DELETE" });
        toast("Modelo eliminado", "ok");
        navigate("models");
      } catch (err) { toast(err.message, "err"); }
    });

    if (viewMode === "interactive") {
      const viewer = await mountModelViewer(container.querySelector("#viewer-stage"), res.viewer_payload);
      setViewer(viewer);
      container.querySelector("#v-wire").addEventListener("click", () => viewer.toggleWireframe());
      container.querySelector("#v-spin").addEventListener("click", () => viewer.toggleSpin());
      container.querySelector("#v-reset").addEventListener("click", () => viewer.reset());
    }
  };

  await drawDetail();
}
