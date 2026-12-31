import { api, escHtml, fmtBytes, fmtDate } from "../api.js";
import { icons } from "../icons.js";
import { renderCodeWithLines, renderMarkdown } from "../markdown.js";

function renderTreeHtml(nodes, activePath) {
  if (!nodes || !nodes.length) {
    return `<div style="padding:14px;color:var(--text-muted);font-size:12px">Sin archivos todavia.</div>`;
  }
  const walk = (list) =>
    list
      .map((n) => {
        if (n.type === "dir") {
          return `<div>
            <div class="tree-row tree-dir">${icons.folder}<span>${escHtml(n.name)}</span></div>
            <div class="tree-children">${walk(n.children || [])}</div>
          </div>`;
        }
        const active = n.path === activePath ? "active" : "";
        return `<button class="tree-row ${active}" data-open-file="${escHtml(n.path)}">${icons.file}<span>${escHtml(n.name)}</span></button>`;
      })
      .join("");
  return walk(nodes);
}

function firstFileInTree(nodes) {
  for (const n of nodes || []) {
    if (n.type === "file") return n.path;
    const sub = firstFileInTree(n.children);
    if (sub) return sub;
  }
  return null;
}

function renderServerStatus(servers) {
  const list = Array.isArray(servers) ? [...servers] : [];
  if (!list.length) {
    return `<span class="srv-chip srv-chip-unused"><span class="srv-dot"></span>No usado</span>`;
  }
  const order = { survival: 0, pruebas: 1, lobby: 2, proxy: 3 };
  list.sort((a, b) => (order[a] ?? 9) - (order[b] ?? 9));
  return list
    .map((s) => {
      if (s === "survival") return `<span class="srv-chip srv-chip-survival"><span class="srv-dot"></span>Usado · Survival</span>`;
      if (s === "pruebas") return `<span class="srv-chip srv-chip-pruebas"><span class="srv-dot"></span>Usado · Pruebas</span>`;
      return `<span class="srv-chip"><span class="srv-dot"></span>Usado · ${escHtml(s)}</span>`;
    })
    .join("");
}

export async function renderPluginsView(container, ctx) {
  const { user, subSlug, toast, openModal, closeModal, navigate } = ctx;
  const canWrite = user.permissions.includes("write:plugins");
  const isAdmin = user.permissions.includes("delete:any");

  if (subSlug) {
    await renderPluginDetail(container, subSlug, { canWrite, isAdmin, toast, openModal, closeModal, navigate });
    return;
  }

  let q = "";
  let cat = "";
  let usageFilter = "all"; // all | used | pruebas | survival | unused
  const data = await api("/api/plugins");

  const draw = () => {
    const counts = {
      all: data.plugins.length,
      used: data.plugins.filter((p) => (p.deployed_servers || []).length > 0).length,
      pruebas: data.plugins.filter((p) => (p.deployed_servers || []).includes("pruebas")).length,
      survival: data.plugins.filter((p) => (p.deployed_servers || []).includes("survival")).length,
      unused: data.plugins.filter((p) => (p.deployed_servers || []).length === 0).length,
    };

    const filtered = data.plugins.filter((p) => {
      const srvs = p.deployed_servers || [];
      if (usageFilter === "used" && srvs.length === 0) return false;
      if (usageFilter === "pruebas" && !srvs.includes("pruebas")) return false;
      if (usageFilter === "survival" && !srvs.includes("survival")) return false;
      if (usageFilter === "unused" && srvs.length > 0) return false;
      if (cat && p.category !== cat) return false;
      if (q && !(`${p.name} ${p.slug} ${p.description} ${p.category} ${srvs.join(" ")}`).toLowerCase().includes(q)) return false;
      return true;
    });

    container.innerHTML = `
      <div class="page-header">
        <div>
          <h1 class="page-title">Plugins & Documentacion</h1>
          <p class="page-desc">Repositorios de codigo fuente (estilo GitHub), guias tecnicas (estilo GitBook), builds JAR y estado real de despliegue por servidor.</p>
        </div>
        ${canWrite ? `<button class="btn btn-primary" id="btn-new-plugin">${icons.plus} Nuevo plugin</button>` : ""}
      </div>

      <div class="toolbar-row">
        <div class="filter-pills">
          <button class="pill ${usageFilter === "all" ? "active" : ""}" data-usage="all">Todos (${counts.all})</button>
          <button class="pill ${usageFilter === "used" ? "active" : ""}" data-usage="used">Usados (${counts.used})</button>
          <button class="pill ${usageFilter === "pruebas" ? "active" : ""}" data-usage="pruebas">Usados · Pruebas (${counts.pruebas})</button>
          <button class="pill ${usageFilter === "survival" ? "active" : ""}" data-usage="survival">Usados · Survival (${counts.survival})</button>
          <button class="pill ${usageFilter === "unused" ? "active" : ""}" data-usage="unused">No usados (${counts.unused})</button>
        </div>
      </div>

      <div class="toolbar">
        <div class="search-box">
          ${icons.search}
          <input class="input" id="plugin-search" value="${escHtml(q)}" placeholder="Filtrar plugins por nombre, descripcion o servidor..." />
        </div>
        <div class="filter-pills">
          <button class="pill ${!cat ? "active" : ""}" data-cat="">Todas las categorias</button>
          ${data.categories.map((c) => `<button class="pill ${cat === c ? "active" : ""}" data-cat="${escHtml(c)}">${escHtml(c)}</button>`).join("")}
        </div>
      </div>

      ${filtered.length ? `
        <div class="card-grid">
          ${filtered.map((p) => `
            <article class="card card-clickable" data-plugin-slug="${escHtml(p.slug)}">
              <div class="card-head">
                <h3 class="card-title">${escHtml(p.name)}</h3>
                <span class="plugin-version">v${escHtml(p.version)}</span>
              </div>
              <p class="card-desc">${escHtml(p.description || "Sin descripcion registrada.")}</p>
              <div class="srv-row">
                ${renderServerStatus(p.deployed_servers)}
              </div>
              <div style="display:flex;gap:6px;flex-wrap:wrap">
                <span class="badge">${escHtml(p.category)}</span>
                <span class="badge">Paper ${escHtml(p.mc_version)}</span>
                ${p.releases_count ? `<span class="badge">${p.releases_count} JAR</span>` : ""}
              </div>
              <div class="card-meta">
                <span>${p.code_files} code</span>
                <span>${p.doc_files} docs</span>
                <span style="margin-left:auto">${fmtDate(p.updated_at)}</span>
              </div>
            </article>
          `).join("")}
        </div>
      ` : `
        <div class="empty-state">
          <h3>Sin resultados</h3>
          <p>No hay plugins que coincidan con el filtro actual.</p>
        </div>
      `}
    `;

    container.querySelector("#plugin-search")?.addEventListener("input", (e) => {
      q = e.target.value.trim().toLowerCase();
      draw();
      const inp = container.querySelector("#plugin-search");
      inp.focus();
      inp.setSelectionRange(inp.value.length, inp.value.length);
    });
    container.querySelectorAll("[data-usage]").forEach((b) =>
      b.addEventListener("click", () => { usageFilter = b.dataset.usage; draw(); })
    );
    container.querySelectorAll("[data-cat]").forEach((b) =>
      b.addEventListener("click", () => { cat = b.dataset.cat; draw(); })
    );
    container.querySelectorAll("[data-plugin-slug]").forEach((c) =>
      c.addEventListener("click", () => navigate(`plugins/${c.dataset.pluginSlug}`))
    );
    container.querySelector("#btn-new-plugin")?.addEventListener("click", () => {
      openModal({
        title: "Crear repositorio de plugin",
        body: `
          <form id="new-plugin-form" style="display:flex;flex-direction:column;gap:12px">
            <div class="field"><label>Nombre del plugin</label><input class="input" name="name" required placeholder="Ej. ThunderArenas" /></div>
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">
              <div class="field"><label>Version inicial</label><input class="input" name="version" value="1.0.0" /></div>
              <div class="field"><label>Categoria</label><input class="input" name="category" value="Gameplay" /></div>
            </div>
            <div class="field">
              <label>Servidores donde se usa actualmente</label>
              <div style="display:flex;gap:14px;padding-top:2px">
                <label style="display:flex;align-items:center;gap:6px;font-weight:500"><input type="checkbox" name="srv_pruebas" /> Pruebas</label>
                <label style="display:flex;align-items:center;gap:6px;font-weight:500"><input type="checkbox" name="srv_survival" /> Survival</label>
              </div>
            </div>
            <div class="field"><label>Descripcion breve</label><textarea class="textarea" name="description" style="min-height:70px;font-family:var(--font-sans)"></textarea></div>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="save-new-plugin">Crear plugin</button>`,
        onMount(m) {
          m.querySelector("#save-new-plugin").addEventListener("click", async () => {
            const fd = new FormData(m.querySelector("#new-plugin-form"));
            const srvs = [];
            if (fd.get("srv_pruebas") === "on") srvs.push("pruebas");
            if (fd.get("srv_survival") === "on") srvs.push("survival");
            try {
              const res = await api("/api/plugins", {
                method: "POST",
                body: {
                  name: fd.get("name"),
                  version: fd.get("version"),
                  category: fd.get("category"),
                  description: fd.get("description"),
                  deployed_servers: srvs,
                },
              });
              closeModal();
              toast("Plugin creado correctamente", "ok");
              navigate(`plugins/${res.slug}`);
            } catch (err) {
              toast(err.message, "err");
            }
          });
        },
      });
    });
  };
  draw();
}

async function renderPluginDetail(container, slug, { canWrite, isAdmin, toast, openModal, closeModal, navigate }) {
  let detail = await api(`/api/plugins/${slug}`);
  let tab = detail.docs_tree.length ? "docs" : "code";
  let activeFile = tab === "docs" ? firstFileInTree(detail.docs_tree) : firstFileInTree(detail.code_tree);
  let fileData = null;
  let editing = false;

  const loadFile = async (path) => {
    activeFile = path;
    editing = false;
    if (!path) { fileData = null; return; }
    try {
      fileData = await api(`/api/plugins/${slug}/file?path=${encodeURIComponent(path)}`);
    } catch {
      fileData = null;
    }
  };
  await loadFile(activeFile);

  const draw = () => {
    const p = detail.plugin;
    let bodyHtml = "";

    if (tab === "docs") {
      const md = fileData ? renderMarkdown(fileData.content) : { html: `<div class="empty-state"><h3>Sin documento seleccionado</h3><p>Elige una pagina de documentacion o crea una nueva.</p></div>`, toc: [] };
      bodyHtml = `
        <div class="gitbook-layout">
          <div class="panel">
            <div class="panel-header">
              <span>Paginas (GitBook)</span>
              ${canWrite ? `<button class="btn btn-sm" id="btn-new-doc">${icons.plus} Pagina</button>` : ""}
            </div>
            <div class="tree">${renderTreeHtml(detail.docs_tree, activeFile)}</div>
          </div>

          <div class="panel">
            <div class="panel-header">
              <span style="font-family:var(--font-mono);font-size:12px">${escHtml(activeFile || "docs/")}</span>
              <div style="display:flex;gap:6px">
                ${canWrite && activeFile && !editing ? `<button class="btn btn-sm" id="btn-edit-file">${icons.edit} Editar</button>` : ""}
                ${canWrite && editing ? `<button class="btn btn-sm" id="btn-cancel-edit">Cancelar</button><button class="btn btn-primary btn-sm" id="btn-save-file">Guardar</button>` : ""}
                ${canWrite && activeFile && !editing ? `<button class="btn btn-danger btn-sm btn-icon" id="btn-del-file" title="Eliminar archivo">${icons.trash}</button>` : ""}
              </div>
            </div>
            ${editing ? `<textarea class="code-editor" id="file-editor">${escHtml(fileData?.content || "")}</textarea>` : `<div class="md-body">${md.html}</div>`}
          </div>

          <aside class="toc-box">
            <div class="toc-title">En esta pagina</div>
            ${md.toc.length ? md.toc.map((h) => `<a class="toc-link ${h.level === 3 ? "toc-l3" : ""}" data-scroll-id="${escHtml(h.id)}">${escHtml(h.title)}</a>`).join("") : `<div style="color:var(--text-muted)">Sin secciones</div>`}
          </aside>
        </div>
      `;
    } else if (tab === "code") {
      bodyHtml = `
        <div class="split-workspace">
          <div class="panel">
            <div class="panel-header">
              <span>Codigo fuente</span>
              ${canWrite ? `<button class="btn btn-sm" id="btn-new-code">${icons.plus} Archivo</button>` : ""}
            </div>
            <div class="tree">${renderTreeHtml(detail.code_tree, activeFile)}</div>
          </div>

          <div class="panel">
            <div class="panel-header">
              <span style="font-family:var(--font-mono);font-size:12px">${escHtml(activeFile || "Selecciona un archivo")} ${fileData ? `<span style="color:var(--text-muted)">(${fmtBytes(fileData.size)})</span>` : ""}</span>
              <div style="display:flex;gap:6px">
                ${fileData && !editing ? `<button class="btn btn-sm" id="btn-copy-code">${icons.copy} Copiar</button>` : ""}
                ${canWrite && activeFile && !editing ? `<button class="btn btn-sm" id="btn-edit-file">${icons.edit} Editar</button>` : ""}
                ${canWrite && editing ? `<button class="btn btn-sm" id="btn-cancel-edit">Cancelar</button><button class="btn btn-primary btn-sm" id="btn-save-file">Guardar</button>` : ""}
                ${canWrite && activeFile && !editing ? `<button class="btn btn-danger btn-sm btn-icon" id="btn-del-file" title="Eliminar archivo">${icons.trash}</button>` : ""}
              </div>
            </div>
            ${editing
              ? `<textarea class="code-editor" id="file-editor">${escHtml(fileData?.content || "")}</textarea>`
              : (fileData ? renderCodeWithLines(fileData.content, fileData.ext) : `<div class="empty-state" style="margin:16px"><h3>Sin archivo abierto</h3><p>Selecciona un archivo del arbol de codigo.</p></div>`)}
          </div>
        </div>
      `;
    } else {
      bodyHtml = `
        <div class="panel">
          <div class="panel-header">
            <span>Builds & Releases (.jar)</span>
            ${canWrite ? `<button class="btn btn-primary btn-sm" id="btn-upload-jar">${icons.upload} Subir build JAR</button>` : ""}
          </div>
          ${detail.releases.length ? `
            <table class="data-table">
              <thead><tr><th>Version</th><th>Archivo</th><th>Tamano</th><th>SHA-256</th><th>Subido por</th><th>Fecha</th><th></th></tr></thead>
              <tbody>
                ${detail.releases.map((r) => `
                  <tr>
                    <td><span class="plugin-version">v${escHtml(r.version)}</span></td>
                    <td>
                      <div style="font-family:var(--font-mono);font-size:12px">${escHtml(r.filename)}</div>
                      ${r.changelog ? `<div style="font-size:12px;color:var(--text-secondary)">${escHtml(r.changelog)}</div>` : ""}
                    </td>
                    <td style="font-family:var(--font-mono)">${fmtBytes(r.size_bytes)}</td>
                    <td style="font-family:var(--font-mono);font-size:11px;color:var(--text-muted)">${escHtml(r.sha256.slice(0, 12))}</td>
                    <td>${escHtml(r.uploaded_by)}</td>
                    <td style="color:var(--text-muted)">${fmtDate(r.created_at)}</td>
                    <td style="text-align:right">
                      <a class="btn btn-sm" href="/api/plugins/${escHtml(slug)}/releases/${r.id}/download">${icons.download} JAR</a>
                    </td>
                  </tr>
                `).join("")}
              </tbody>
            </table>
          ` : `<div class="empty-state" style="margin:16px"><h3>Sin builds compilados</h3><p>Sube el archivo .jar compilado para que el equipo pueda descargarlo.</p></div>`}
        </div>
      `;
    }

    container.innerHTML = `
      <div class="page-header">
        <div>
          <div style="display:flex;align-items:center;gap:10px;margin-bottom:6px;flex-wrap:wrap">
            <button class="btn btn-ghost btn-sm" id="btn-back-plugins">${icons.arrowLeft} Plugins</button>
            <span class="plugin-version">v${escHtml(p.version)}</span>
            ${renderServerStatus(p.deployed_servers)}
            <span class="badge">${escHtml(p.category)}</span>
            <span class="badge">Paper ${escHtml(p.mc_version)}</span>
          </div>
          <h1 class="page-title">${escHtml(p.name)}</h1>
          <p class="page-desc">${escHtml(p.description || p.main_class || "")}</p>
        </div>
        <div style="display:flex;gap:8px;flex-wrap:wrap">
          ${canWrite ? `<button class="btn btn-sm" id="btn-edit-servers">${icons.edit} Servidores</button>` : ""}
          ${isAdmin ? `<button class="btn btn-danger btn-sm" id="btn-delete-plugin">${icons.trash} Eliminar plugin</button>` : ""}
        </div>
      </div>

      <div class="tabs">
        <button class="tab ${tab === "docs" ? "active" : ""}" data-tab="docs">${icons.book} Documentacion (GitBook)</button>
        <button class="tab ${tab === "code" ? "active" : ""}" data-tab="code">${icons.code} Codigo (GitHub)</button>
        <button class="tab ${tab === "releases" ? "active" : ""}" data-tab="releases">${icons.package} Builds & JAR (${detail.releases.length})</button>
      </div>

      ${bodyHtml}
    `;

    container.querySelector("#btn-back-plugins").addEventListener("click", () => navigate("plugins"));
    container.querySelectorAll("[data-tab]").forEach((t) =>
      t.addEventListener("click", async () => {
        tab = t.dataset.tab;
        if (tab === "docs") await loadFile(firstFileInTree(detail.docs_tree));
        else if (tab === "code") await loadFile(firstFileInTree(detail.code_tree));
        draw();
      })
    );
    container.querySelectorAll("[data-open-file]").forEach((b) =>
      b.addEventListener("click", async () => {
        await loadFile(b.dataset.openFile);
        draw();
      })
    );
    container.querySelectorAll("[data-scroll-id]").forEach((a) =>
      a.addEventListener("click", () => {
        const el = container.querySelector(`#${CSS.escape(a.dataset.scrollId)}`);
        if (el) el.scrollIntoView({ behavior: "smooth", block: "start" });
      })
    );
    container.querySelectorAll("[data-copy-enc]").forEach((b) =>
      b.addEventListener("click", async () => {
        await navigator.clipboard.writeText(decodeURIComponent(b.dataset.copyEnc));
        toast("Codigo copiado", "ok");
      })
    );
    container.querySelector("#btn-copy-code")?.addEventListener("click", async () => {
      await navigator.clipboard.writeText(fileData?.content || "");
      toast("Archivo copiado", "ok");
    });
    container.querySelector("#btn-edit-file")?.addEventListener("click", () => { editing = true; draw(); });
    container.querySelector("#btn-cancel-edit")?.addEventListener("click", () => { editing = false; draw(); });
    container.querySelector("#btn-save-file")?.addEventListener("click", async () => {
      const content = container.querySelector("#file-editor").value;
      try {
        await api(`/api/plugins/${slug}/file`, { method: "PUT", body: { path: activeFile, content } });
        toast("Cambios guardados", "ok");
        detail = await api(`/api/plugins/${slug}`);
        await loadFile(activeFile);
        draw();
      } catch (err) {
        toast(err.message, "err");
      }
    });
    container.querySelector("#btn-del-file")?.addEventListener("click", async () => {
      if (!confirm(`Eliminar ${activeFile}?`)) return;
      try {
        await api(`/api/plugins/${slug}/file?path=${encodeURIComponent(activeFile)}`, { method: "DELETE" });
        toast("Archivo eliminado", "ok");
        detail = await api(`/api/plugins/${slug}`);
        await loadFile(tab === "docs" ? firstFileInTree(detail.docs_tree) : firstFileInTree(detail.code_tree));
        draw();
      } catch (err) {
        toast(err.message, "err");
      }
    });

    const openNewFileModal = (prefix, placeholder) => {
      openModal({
        title: `Nuevo archivo en ${prefix}`,
        body: `
          <div class="field">
            <label>Ruta relativa dentro de ${prefix}</label>
            <input class="input" id="nf-path" placeholder="${placeholder}" />
            <span class="field-hint">Ejemplo: ${placeholder}</span>
          </div>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="nf-create">Crear</button>`,
        onMount(m) {
          m.querySelector("#nf-create").addEventListener("click", async () => {
            const rel = `${prefix}${m.querySelector("#nf-path").value.trim().replace(/^\/+/, "")}`;
            try {
              const initTxt = rel.endsWith(".md") ? `# ${rel.split("/").pop().replace(".md", "")}\n\n` : "";
              await api(`/api/plugins/${slug}/file`, { method: "PUT", body: { path: rel, content: initTxt } });
              closeModal();
              detail = await api(`/api/plugins/${slug}`);
              await loadFile(rel);
              editing = true;
              draw();
            } catch (err) {
              toast(err.message, "err");
            }
          });
        },
      });
    };

    container.querySelector("#btn-new-doc")?.addEventListener("click", () => openNewFileModal("docs/", "02-configuracion.md"));
    container.querySelector("#btn-new-code")?.addEventListener("click", () => openNewFileModal("code/", "resources/config.yml"));

    container.querySelector("#btn-upload-jar")?.addEventListener("click", () => {
      openModal({
        title: `Subir build JAR para ${p.name}`,
        body: `
          <form id="jar-form" style="display:flex;flex-direction:column;gap:12px">
            <div class="field"><label>Version</label><input class="input" name="version" value="${escHtml(p.version)}" required /></div>
            <div class="field"><label>Changelog</label><textarea class="textarea" name="changelog" style="min-height:70px;font-family:var(--font-sans)" placeholder="Cambios incluidos en este build..."></textarea></div>
            <div class="field"><label>Archivo .jar</label><input class="input" type="file" name="file" accept=".jar" required /></div>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="jar-submit">Subir release</button>`,
        onMount(m) {
          m.querySelector("#jar-submit").addEventListener("click", async () => {
            const fd = new FormData(m.querySelector("#jar-form"));
            try {
              await api(`/api/plugins/${slug}/releases`, { method: "POST", body: fd });
              closeModal();
              toast("Release JAR subida", "ok");
              detail = await api(`/api/plugins/${slug}`);
              draw();
            } catch (err) {
              toast(err.message, "err");
            }
          });
        },
      });
    });

    container.querySelector("#btn-edit-servers")?.addEventListener("click", () => {
      const cur = new Set(p.deployed_servers || []);
      openModal({
        title: `Servidores activos — ${p.name}`,
        body: `
          <form id="srv-form" style="display:flex;flex-direction:column;gap:12px">
            <label style="display:flex;align-items:center;gap:8px"><input type="checkbox" name="pruebas" ${cur.has("pruebas") ? "checked" : ""} /> <span><strong>Pruebas</strong> (Sandbox 274758bd)</span></label>
            <label style="display:flex;align-items:center;gap:8px"><input type="checkbox" name="survival" ${cur.has("survival") ? "checked" : ""} /> <span><strong>Survival</strong> (Produccion 575c7473)</span></label>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="srv-save">Guardar</button>`,
        onMount(m) {
          m.querySelector("#srv-save").addEventListener("click", async () => {
            const fd = new FormData(m.querySelector("#srv-form"));
            const srvs = [];
            if (fd.get("survival") === "on") srvs.push("survival");
            if (fd.get("pruebas") === "on") srvs.push("pruebas");
            try {
              await api(`/api/plugins/${slug}`, { method: "PATCH", body: { deployed_servers: srvs } });
              closeModal();
              detail = await api(`/api/plugins/${slug}`);
              toast("Estado de servidores actualizado", "ok");
              draw();
            } catch (err) { toast(err.message, "err"); }
          });
        },
      });
    });

    container.querySelector("#btn-delete-plugin")?.addEventListener("click", async () => {
      if (!confirm(`Eliminar por completo el plugin '${p.name}' y sus builds?`)) return;
      try {
        await api(`/api/plugins/${slug}`, { method: "DELETE" });
        toast("Plugin eliminado", "ok");
        navigate("plugins");
      } catch (err) {
        toast(err.message, "err");
      }
    });
  };
  draw();
}
