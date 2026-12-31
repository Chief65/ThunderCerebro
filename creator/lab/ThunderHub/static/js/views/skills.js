import { api, escHtml, fmtBytes, fmtDate } from "../api.js";
import { icons } from "../icons.js";
import { renderCodeWithLines, renderMarkdown } from "../markdown.js";

export async function renderSkillsView(container, ctx) {
  const { user, subSlug, toast, openModal, closeModal, navigate } = ctx;
  const canWrite = user.permissions.includes("write:skills");
  const isAdmin = user.permissions.includes("delete:any");

  let q = "";
  let cat = "";
  let listData = await api("/api/skills");
  let activeSlug = subSlug || (listData.skills[0]?.slug ?? null);
  let detail = activeSlug ? await api(`/api/skills/${activeSlug}`).catch(() => null) : null;
  let editing = false;
  let extraFile = null;

  const selectSkill = async (slug) => {
    activeSlug = slug;
    editing = false;
    extraFile = null;
    detail = await api(`/api/skills/${slug}`);
    draw();
  };

  const draw = () => {
    const filtered = listData.skills.filter((s) => {
      if (cat && s.category !== cat) return false;
      if (q && !(`${s.name} ${s.slug} ${s.description} ${s.category}`).toLowerCase().includes(q)) return false;
      return true;
    });

    const md = detail ? renderMarkdown(detail.content) : { html: "", toc: [] };

    container.innerHTML = `
      <div class="page-header">
        <div>
          <h1 class="page-title">Skills Disponibles</h1>
          <p class="page-desc">Playbooks operativos, estandares de ingenieria y automatizaciones del ecosistema ThunderMC.</p>
        </div>
        ${canWrite ? `<button class="btn btn-primary" id="btn-new-skill">${icons.plus} Nueva skill</button>` : ""}
      </div>

      <div class="toolbar">
        <div class="search-box">
          ${icons.search}
          <input class="input" id="skill-search" value="${escHtml(q)}" placeholder="Buscar skill por nombre o funcion..." />
        </div>
        <div class="filter-pills">
          <button class="pill ${!cat ? "active" : ""}" data-scat="">Todas (${listData.skills.length})</button>
          ${listData.categories.map((c) => `<button class="pill ${cat === c ? "active" : ""}" data-scat="${escHtml(c)}">${escHtml(c)}</button>`).join("")}
        </div>
      </div>

      <div class="gitbook-layout">
        <div class="panel">
          <div class="panel-header"><span>Directorio (${filtered.length})</span></div>
          <div class="tree">
            ${filtered.map((s) => `
              <button class="tree-row ${s.slug === activeSlug ? "active" : ""}" data-skill="${escHtml(s.slug)}" title="${escHtml(s.description)}">
                ${icons.book}<span>${escHtml(s.name)}</span>
              </button>
            `).join("") || `<div style="padding:12px;color:var(--text-muted)">Sin coincidencias.</div>`}
          </div>
        </div>

        <div class="panel">
          ${detail ? `
            <div class="panel-header">
              <div style="display:flex;align-items:center;gap:8px;min-width:0">
                <span>${escHtml(detail.skill.name)}</span>
                <span class="badge">${escHtml(detail.skill.category)}</span>
                ${detail.skill.has_scripts ? `<span class="badge badge-accent">CLI Script</span>` : ""}
              </div>
              <div style="display:flex;gap:6px">
                ${extraFile ? `<button class="btn btn-sm" id="btn-back-skillmd">Ver SKILL.md</button>` : ""}
                ${canWrite && !editing && !extraFile ? `<button class="btn btn-sm" id="btn-edit-skill">${icons.edit} Editar</button>` : ""}
                ${canWrite && editing ? `<button class="btn btn-sm" id="btn-cancel-skill">Cancelar</button><button class="btn btn-primary btn-sm" id="btn-save-skill">Guardar</button>` : ""}
                ${isAdmin && !editing ? `<button class="btn btn-danger btn-sm btn-icon" id="btn-del-skill">${icons.trash}</button>` : ""}
              </div>
            </div>
            ${editing
              ? `<textarea class="code-editor" id="skill-editor">${escHtml(detail.content)}</textarea>`
              : extraFile
                ? renderCodeWithLines(extraFile.content, extraFile.path.slice(extraFile.path.lastIndexOf(".")))
                : `<div class="md-body">${md.html}</div>`}
          ` : `<div class="empty-state" style="margin:16px"><h3>Selecciona una skill</h3><p>Elige una skill del panel izquierdo para consultar su documentacion.</p></div>`}
        </div>

        <aside class="toc-box">
          <div class="toc-title">Contenido</div>
          ${md.toc.map((h) => `<a class="toc-link ${h.level === 3 ? "toc-l3" : ""}" data-scroll-id="${escHtml(h.id)}">${escHtml(h.title)}</a>`).join("")}
          ${detail?.files?.length ? `
            <div class="toc-title" style="margin-top:16px">Scripts y anexos</div>
            ${detail.files.map((f) => `<a class="toc-link" data-skill-file="${escHtml(f.path)}">${escHtml(f.path)} (${fmtBytes(f.size)})</a>`).join("")}
          ` : ""}
          ${detail ? `<div style="margin-top:16px;font-size:11px;color:var(--text-muted)">Actualizado: ${fmtDate(detail.skill.updated_at)}</div>` : ""}
        </aside>
      </div>
    `;

    container.querySelector("#skill-search")?.addEventListener("input", (e) => {
      q = e.target.value.trim().toLowerCase();
      draw();
      const inp = container.querySelector("#skill-search");
      inp.focus();
      inp.setSelectionRange(inp.value.length, inp.value.length);
    });
    container.querySelectorAll("[data-scat]").forEach((b) =>
      b.addEventListener("click", () => { cat = b.dataset.scat; draw(); })
    );
    container.querySelectorAll("[data-skill]").forEach((b) =>
      b.addEventListener("click", () => selectSkill(b.dataset.skill))
    );
    container.querySelectorAll("[data-skill-file]").forEach((a) =>
      a.addEventListener("click", async () => {
        try {
          extraFile = await api(`/api/skills/${activeSlug}/file?path=${encodeURIComponent(a.dataset.skillFile)}`);
          draw();
        } catch (err) { toast(err.message, "err"); }
      })
    );
    container.querySelector("#btn-back-skillmd")?.addEventListener("click", () => { extraFile = null; draw(); });
    container.querySelector("#btn-edit-skill")?.addEventListener("click", () => { editing = true; draw(); });
    container.querySelector("#btn-cancel-skill")?.addEventListener("click", () => { editing = false; draw(); });
    container.querySelector("#btn-save-skill")?.addEventListener("click", async () => {
      try {
        await api(`/api/skills/${activeSlug}`, { method: "PUT", body: { content: container.querySelector("#skill-editor").value } });
        toast("Skill actualizada", "ok");
        await selectSkill(activeSlug);
      } catch (err) { toast(err.message, "err"); }
    });
    container.querySelector("#btn-del-skill")?.addEventListener("click", async () => {
      if (!confirm(`Eliminar la skill '${detail.skill.name}'?`)) return;
      try {
        await api(`/api/skills/${activeSlug}`, { method: "DELETE" });
        toast("Skill eliminada", "ok");
        listData = await api("/api/skills");
        activeSlug = listData.skills[0]?.slug ?? null;
        detail = activeSlug ? await api(`/api/skills/${activeSlug}`) : null;
        draw();
      } catch (err) { toast(err.message, "err"); }
    });
    container.querySelectorAll("[data-scroll-id]").forEach((a) =>
      a.addEventListener("click", () => {
        const el = container.querySelector(`#${CSS.escape(a.dataset.scrollId)}`);
        if (el) el.scrollIntoView({ behavior: "smooth" });
      })
    );
    container.querySelectorAll("[data-copy-enc]").forEach((b) =>
      b.addEventListener("click", async () => {
        await navigator.clipboard.writeText(decodeURIComponent(b.dataset.copyEnc));
        toast("Bloque copiado", "ok");
      })
    );
    container.querySelector("#btn-new-skill")?.addEventListener("click", () => {
      openModal({
        title: "Crear nueva skill",
        body: `
          <form id="new-skill-form" style="display:flex;flex-direction:column;gap:12px">
            <div class="field"><label>Nombre</label><input class="input" name="name" required placeholder="Ej. dungeon-qa-thundermc" /></div>
            <div class="field"><label>Categoria</label><input class="input" name="category" value="ThunderMC" /></div>
            <div class="field"><label>Descripcion</label><textarea class="textarea" name="description" style="min-height:70px;font-family:var(--font-sans)"></textarea></div>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="save-new-skill">Crear</button>`,
        onMount(m) {
          m.querySelector("#save-new-skill").addEventListener("click", async () => {
            const fd = new FormData(m.querySelector("#new-skill-form"));
            try {
              const res = await api("/api/skills", {
                method: "POST",
                body: { name: fd.get("name"), category: fd.get("category"), description: fd.get("description") },
              });
              closeModal();
              listData = await api("/api/skills");
              toast("Skill creada", "ok");
              await selectSkill(res.slug);
            } catch (err) { toast(err.message, "err"); }
          });
        },
      });
    });
  };
  draw();
}
