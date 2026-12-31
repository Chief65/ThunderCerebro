import { api, escHtml, setCsrfToken, setUnauthorizedHandler } from "./api.js";
import { icons } from "./icons.js";
import { renderAdminView } from "./views/admin.js";
import { renderCreatorView } from "./views/creator.js";
import { renderLabView } from "./views/lab.js";
import { renderLogin } from "./views/login.js";
import { renderModelsView } from "./views/models.js";
import { renderPluginsView } from "./views/plugins.js";
import { renderSkillsView } from "./views/skills.js";

const root = document.getElementById("root");
const modalRoot = document.getElementById("modal-root");
const cmdkRoot = document.getElementById("cmdk-root");
const toastRoot = document.getElementById("toast-root");

let currentUser = null;
let currentStats = { plugins: 0, releases: 0, models: 0, skills: 0, lab_projects: 0, creator_active: 3, users: 0 };
let activeCleanup = null;
let cmdkOpen = false;

function toast(msg, type = "ok") {
  const el = document.createElement("div");
  el.className = `toast ${type === "err" ? "toast-err" : "toast-ok"}`;
  el.innerHTML = `${type === "err" ? icons.x : icons.check}<span>${escHtml(msg)}</span>`;
  toastRoot.appendChild(el);
  let timer = setTimeout(() => el.remove(), 3400);
  el.addEventListener("mouseenter", () => clearTimeout(timer));
  el.addEventListener("mouseleave", () => { timer = setTimeout(() => el.remove(), 1600); });
}

function closeModal() {
  modalRoot.innerHTML = "";
}

function openModal({ title, body, footer = "", onMount }) {
  modalRoot.innerHTML = `
    <div class="modal-backdrop" id="modal-bg">
      <div class="modal-card" role="dialog" aria-modal="true">
        <div class="modal-head">
          <h2>${escHtml(title)}</h2>
          <button class="btn btn-ghost btn-icon" data-close-modal aria-label="Cerrar">${icons.x}</button>
        </div>
        <div class="modal-body">${body}</div>
        ${footer ? `<div class="modal-foot">${footer}</div>` : ""}
      </div>
    </div>
  `;
  modalRoot.querySelector("#modal-bg").addEventListener("click", (e) => {
    if (e.target.id === "modal-bg") closeModal();
  });
  modalRoot.querySelectorAll("[data-close-modal]").forEach((b) => b.addEventListener("click", closeModal));
  if (onMount) onMount(modalRoot);
}

function openChangePasswordModal() {
  openModal({
    title: "Cambiar mi contrasena",
    body: `
      <form id="cp-form" style="display:flex;flex-direction:column;gap:12px">
        <div class="field"><label>Contrasena actual</label><input class="input" type="password" name="current_password" required /></div>
        <div class="field"><label>Nueva contrasena (min. 8 caracteres)</label><input class="input" type="password" name="new_password" required minlength="8" /></div>
      </form>
    `,
    footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="cp-save">Actualizar</button>`,
    onMount(m) {
      m.querySelector("#cp-save").addEventListener("click", async () => {
        const fd = new FormData(m.querySelector("#cp-form"));
        try {
          await api("/api/auth/change-password", {
            method: "POST",
            body: { current_password: fd.get("current_password"), new_password: fd.get("new_password") },
          });
          currentUser.must_change_password = false;
          closeModal();
          toast("Contrasena actualizada", "ok");
          renderShell();
        } catch (err) { toast(err.message, "err"); }
      });
    },
  });
}

function parseRoute() {
  const hash = (location.hash || "#/creator").replace(/^#\/?/, "");
  const [section, sub] = hash.split("/");
  const valid = ["creator", "plugins", "models", "skills", "lab", "admin"];
  return { section: valid.includes(section) ? section : "creator", subSlug: sub || null };
}

function navigate(path) {
  location.hash = `#/${path.replace(/^\/+/, "")}`;
}

// Command Palette (Ctrl+K) — CERO animacion por emil-design-eng
function closeCmdk() {
  cmdkOpen = false;
  cmdkRoot.innerHTML = "";
}

function openCmdk() {
  if (!currentUser) return;
  cmdkOpen = true;
  cmdkRoot.innerHTML = `
    <div class="cmdk-backdrop" id="cmdk-bg">
      <div class="cmdk-box">
        <input class="cmdk-input" id="cmdk-q" placeholder="Buscar plugins, modelos 3D, skills o proyectos del laboratorio..." autocomplete="off" />
        <div class="cmdk-list" id="cmdk-list">
          <div style="padding:14px;color:var(--text-muted);font-size:12.5px">Escribe para buscar en todo ThunderHub...</div>
        </div>
      </div>
    </div>
  `;
  const inp = cmdkRoot.querySelector("#cmdk-q");
  const list = cmdkRoot.querySelector("#cmdk-list");
  inp.focus();

  cmdkRoot.querySelector("#cmdk-bg").addEventListener("click", (e) => {
    if (e.target.id === "cmdk-bg") closeCmdk();
  });

  let debounce = 0;
  inp.addEventListener("input", () => {
    clearTimeout(debounce);
    const val = inp.value.trim();
    if (!val) {
      list.innerHTML = `<div style="padding:14px;color:var(--text-muted);font-size:12.5px">Escribe para buscar en todo ThunderHub...</div>`;
      return;
    }
    debounce = setTimeout(async () => {
      try {
        const res = await api(`/api/search?q=${encodeURIComponent(val)}`);
        if (!res.results.length) {
          list.innerHTML = `<div style="padding:14px;color:var(--text-muted);font-size:12.5px">Sin resultados para "${escHtml(val)}".</div>`;
          return;
        }
        const mapRoute = { plugin: "plugins", model: "models", skill: "skills", lab: "lab" };
        list.innerHTML = res.results
          .map((r) => `
            <button class="cmdk-row" data-go="${mapRoute[r.type]}/${escHtml(r.slug)}">
              <span>${escHtml(r.title)}</span>
              <span class="cmdk-sub">${escHtml(r.subtitle)}</span>
            </button>
          `)
          .join("");
        list.querySelectorAll("[data-go]").forEach((b) =>
          b.addEventListener("click", () => { closeCmdk(); navigate(b.dataset.go); })
        );
      } catch {}
    }, 120);
  });
}

window.addEventListener("keydown", (e) => {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === "k") {
    e.preventDefault();
    if (cmdkOpen) closeCmdk();
    else openCmdk();
  } else if (e.key === "Escape") {
    if (cmdkOpen) closeCmdk();
    else if (modalRoot.innerHTML) closeModal();
  }
});

async function renderCurrentRoute() {
  if (!currentUser) return;
  if (activeCleanup) { activeCleanup(); activeCleanup = null; }
  const { section, subSlug } = parseRoute();

  // Actualizar nav activo y breadcrumbs
  document.querySelectorAll(".nav-item[data-nav]").forEach((el) => {
    el.classList.toggle("active", el.dataset.nav === section);
  });
  const labels = { creator: "El Creador", plugins: "Plugins", models: "Modelos 3D", skills: "Skills", lab: "Laboratorio", admin: "Administracion" };
  const bc = document.getElementById("breadcrumbs");
  if (bc) {
    bc.innerHTML = `<span>ThunderHub</span><span>/</span><span class="${subSlug ? "" : "crumb-current"}">${labels[section] || section}</span>${subSlug ? `<span>/</span><span class="crumb-current">${escHtml(subSlug)}</span>` : ""}`;
  }
  document.querySelector(".sidebar")?.classList.remove("open");

  const body = document.getElementById("page-body");
  if (!body) return;
  body.innerHTML = `<div style="padding:32px;color:var(--text-muted);font-family:var(--font-mono);font-size:12.5px">Cargando...</div>`;

  const ctx = { user: currentUser, subSlug, toast, openModal, closeModal, navigate };
  try {
    if (section === "creator") activeCleanup = await renderCreatorView(body, ctx);
    else if (section === "plugins") await renderPluginsView(body, ctx);
    else if (section === "models") activeCleanup = await renderModelsView(body, ctx);
    else if (section === "skills") await renderSkillsView(body, ctx);
    else if (section === "lab") await renderLabView(body, ctx);
    else if (section === "admin") await renderAdminView(body, ctx);
  } catch (err) {
    body.innerHTML = `<div class="alert alert-danger">${escHtml(err.message)}</div>`;
  }
}

function renderShell() {
  if (!currentUser) {
    renderLogin(root, {
      async onSuccess() {
        await bootstrapSession();
      },
    });
    return;
  }

  const isAdmin = currentUser.role === "ADMIN";
  const initials = (currentUser.display_name || currentUser.username).slice(0, 2).toUpperCase();

  root.innerHTML = `
    <div class="app-shell">
      <aside class="sidebar" id="sidebar">
        <div class="brand">
          <div class="brand-mark">${icons.bolt}</div>
          <div class="brand-text">
            <span class="brand-name">ThunderHub</span>
            <span class="brand-sub">MC 1.21.11 STUDIO</span>
          </div>
        </div>

        <button class="cmdk-trigger" id="btn-cmdk">
          <span>${icons.search} Buscar...</span>
          <span class="kbd">Ctrl K</span>
        </button>

        <nav class="nav-group">
          <div class="nav-label">Plataforma</div>
          <button class="nav-item" data-nav="creator">
            <span class="nav-item-left">${icons.bolt} El Creador</span>
            <span class="nav-count">${currentStats.creator_active ?? 3}/6</span>
          </button>
          <button class="nav-item" data-nav="plugins">
            <span class="nav-item-left">${icons.plugins} Plugins & Docs</span>
            <span class="nav-count">${currentStats.plugins}</span>
          </button>
          <button class="nav-item" data-nav="models">
            <span class="nav-item-left">${icons.cube} Modelos 3D</span>
            <span class="nav-count">${currentStats.models}</span>
          </button>
          <button class="nav-item" data-nav="skills">
            <span class="nav-item-left">${icons.book} Skills</span>
            <span class="nav-count">${currentStats.skills}</span>
          </button>
          <button class="nav-item" data-nav="lab">
            <span class="nav-item-left">${icons.flask} Laboratorio</span>
            <span class="nav-count">${currentStats.lab_projects}</span>
          </button>
        </nav>

        ${isAdmin ? `
          <nav class="nav-group">
            <div class="nav-label">Control</div>
            <button class="nav-item" data-nav="admin">
              <span class="nav-item-left">${icons.shield} Usuarios & Admin</span>
              <span class="nav-count">${currentStats.users}</span>
            </button>
          </nav>
        ` : ""}

        <div class="sidebar-footer">
          <div class="user-chip">
            <div class="user-avatar">${escHtml(initials)}</div>
            <div class="user-meta">
              <div class="user-name">${escHtml(currentUser.display_name)}</div>
              <div class="user-role">${escHtml(currentUser.role)}</div>
            </div>
          </div>
          <div style="display:flex;gap:6px">
            <button class="btn btn-sm" style="flex:1" id="btn-my-pass">${icons.key} Clave</button>
            <button class="btn btn-ghost btn-sm" id="btn-logout" title="Cerrar sesion">${icons.logout}</button>
          </div>
        </div>
      </aside>

      <div class="main-col">
        <header class="topbar">
          <div style="display:flex;align-items:center;gap:10px;min-width:0">
            <button class="btn btn-ghost btn-icon mobile-menu-btn" id="btn-mobile-menu" aria-label="Menu">${icons.menu}</button>
            <div class="breadcrumbs" id="breadcrumbs"></div>
          </div>
          <div class="topbar-actions">
            <span class="badge ${isAdmin ? "badge-accent" : ""}">${escHtml(currentUser.role)}</span>
          </div>
        </header>

        ${currentUser.must_change_password ? `
          <div class="alert alert-warn" style="margin:14px 24px 0;display:flex;align-items:center;justify-content:space-between;gap:12px">
            <span>Tu cuenta usa una contrasena temporal. Cambiala ahora para mantener la seguridad del servidor.</span>
            <button class="btn btn-primary btn-sm" id="btn-force-pass">Cambiar contrasena</button>
          </div>
        ` : ""}

        <main class="page-body" id="page-body"></main>
      </div>
    </div>
  `;

  root.querySelector("#btn-cmdk").addEventListener("click", openCmdk);
  root.querySelector("#btn-mobile-menu").addEventListener("click", () => {
    root.querySelector("#sidebar").classList.toggle("open");
  });
  root.querySelectorAll(".nav-item[data-nav]").forEach((b) =>
    b.addEventListener("click", () => navigate(b.dataset.nav))
  );
  root.querySelector("#btn-my-pass").addEventListener("click", openChangePasswordModal);
  root.querySelector("#btn-force-pass")?.addEventListener("click", openChangePasswordModal);
  root.querySelector("#btn-logout").addEventListener("click", async () => {
    try { await api("/api/auth/logout", { method: "POST" }); } catch {}
    currentUser = null;
    setCsrfToken("");
    renderShell();
  });

  renderCurrentRoute();
}

async function bootstrapSession() {
  try {
    const data = await api("/api/auth/me");
    currentUser = data.user;
    currentStats = data.stats || currentStats;
    setCsrfToken(data.user.csrf_token);
  } catch {
    currentUser = null;
    setCsrfToken("");
  }
  renderShell();
}

setUnauthorizedHandler(() => {
  currentUser = null;
  setCsrfToken("");
  renderShell();
});

window.addEventListener("hashchange", renderCurrentRoute);
bootstrapSession();
