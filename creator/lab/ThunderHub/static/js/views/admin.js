import { api, escHtml, fmtDate } from "../api.js";
import { icons } from "../icons.js";

function generateStrongPass() {
  const chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789!@#$%";
  const arr = new Uint32Array(14);
  crypto.getRandomValues(arr);
  return "Th-" + Array.from(arr, (n) => chars[n % chars.length]).join("");
}

const ROLE_DESC = {
  ADMIN: "Control total + gestionar usuarios y auditoria",
  DEV: "Editar Plugins, Docs, Modelos, Skills y Lab",
  BUILDER: "Subir/convertir Modelos 3D y crear en Lab",
  VIEWER: "Solo lectura en toda la plataforma",
};

export async function renderAdminView(container, ctx) {
  const { user, toast, openModal, closeModal } = ctx;
  if (user.role !== "ADMIN") {
    container.innerHTML = `<div class="alert alert-danger">Acceso restringido exclusivamente al Administrador.</div>`;
    return;
  }

  let tab = "users";
  let usersData = await api("/api/admin/users");
  let auditData = await api("/api/admin/audit?limit=120");

  const reload = async () => {
    usersData = await api("/api/admin/users");
    auditData = await api("/api/admin/audit?limit=120");
    draw();
  };

  const draw = () => {
    const roleBadge = (r) => {
      if (r === "ADMIN") return "badge-accent";
      if (r === "DEV") return "badge-info";
      if (r === "BUILDER") return "badge-ok";
      return "";
    };

    container.innerHTML = `
      <div class="page-header">
        <div>
          <h1 class="page-title">Administracion de Equipo</h1>
          <p class="page-desc">Gestion exclusiva de cuentas, roles granulares, revocacion de sesiones y registro de auditoria.</p>
        </div>
        <button class="btn btn-primary" id="btn-create-user">${icons.plus} Crear usuario</button>
      </div>

      <div class="tabs">
        <button class="tab ${tab === "users" ? "active" : ""}" data-atab="users">${icons.users} Usuarios (${usersData.users.length})</button>
        <button class="tab ${tab === "audit" ? "active" : ""}" data-atab="audit">${icons.shield} Auditoria (${auditData.logs.length})</button>
      </div>

      ${tab === "users" ? `
        <div class="panel">
          <table class="data-table">
            <thead>
              <tr><th>Usuario</th><th>Rol</th><th>Estado</th><th>Sesiones</th><th>Ultimo acceso</th><th>Creado por</th><th></th></tr>
            </thead>
            <tbody>
              ${usersData.users.map((u) => `
                <tr>
                  <td>
                    <div style="font-weight:600">${escHtml(u.display_name)}</div>
                    <div style="font-family:var(--font-mono);font-size:11.5px;color:var(--text-muted)">@${escHtml(u.username)}</div>
                  </td>
                  <td><span class="badge ${roleBadge(u.role)}">${escHtml(u.role)}</span></td>
                  <td><span class="badge ${u.is_active ? "badge-ok" : "badge-danger"}">${u.is_active ? "Activo" : "Desactivado"}</span></td>
                  <td style="font-family:var(--font-mono)">${u.active_sessions}</td>
                  <td style="color:var(--text-muted)">${fmtDate(u.last_login_at)}</td>
                  <td style="color:var(--text-muted)">${escHtml(u.created_by)}</td>
                  <td style="text-align:right;white-space:nowrap">
                    <button class="btn btn-sm" data-edit-user="${u.id}">${icons.edit} Gestionar</button>
                    ${u.id !== user.id ? `<button class="btn btn-danger btn-sm btn-icon" data-del-user="${u.id}" data-uname="${escHtml(u.username)}" title="Eliminar">${icons.trash}</button>` : ""}
                  </td>
                </tr>
              `).join("")}
            </tbody>
          </table>
        </div>
      ` : `
        <div class="panel">
          <table class="data-table">
            <thead><tr><th>Fecha</th><th>Actor</th><th>Accion</th><th>Objetivo</th><th>Detalles</th><th>IP</th></tr></thead>
            <tbody>
              ${auditData.logs.map((l) => `
                <tr>
                  <td style="font-family:var(--font-mono);font-size:11.5px;color:var(--text-muted);white-space:nowrap">${fmtDate(l.created_at)}</td>
                  <td><strong>${escHtml(l.actor_username)}</strong> <span class="badge" style="margin-left:4px">${escHtml(l.actor_role)}</span></td>
                  <td><span class="badge ${l.action.includes("FAILED") || l.action.includes("DELETE") ? "badge-danger" : "badge-info"}">${escHtml(l.action)}</span></td>
                  <td style="font-family:var(--font-mono);font-size:12px">${escHtml(l.target)}</td>
                  <td style="font-size:12px;color:var(--text-secondary)">${escHtml(l.details)}</td>
                  <td style="font-family:var(--font-mono);font-size:11.5px;color:var(--text-muted)">${escHtml(l.ip_address)}</td>
                </tr>
              `).join("")}
            </tbody>
          </table>
        </div>
      `}
    `;

    container.querySelectorAll("[data-atab]").forEach((t) =>
      t.addEventListener("click", () => { tab = t.dataset.atab; draw(); })
    );

    container.querySelector("#btn-create-user").addEventListener("click", () => {
      const gen = generateStrongPass();
      openModal({
        title: "Crear cuenta de equipo",
        body: `
          <form id="cu-form" style="display:flex;flex-direction:column;gap:12px">
            <div style="display:grid;grid-template-columns:1fr 1fr;gap:10px">
              <div class="field"><label>Usuario (login)</label><input class="input" name="username" required placeholder="Ej. TouchIm" /></div>
              <div class="field"><label>Nombre visible</label><input class="input" name="display_name" placeholder="Ej. TouchIm" /></div>
            </div>
            <div class="field">
              <label>Rol y permisos</label>
              <select class="select" name="role">
                ${Object.entries(ROLE_DESC).map(([k, v]) => `<option value="${k}" ${k === "DEV" ? "selected" : ""}>${k} — ${v}</option>`).join("")}
              </select>
            </div>
            <div class="field">
              <label>Contrasena inicial</label>
              <div style="display:flex;gap:6px">
                <input class="input" id="cu-pass" name="password" value="${escHtml(gen)}" required style="font-family:var(--font-mono)" />
                <button type="button" class="btn btn-sm" id="cu-gen">${icons.refresh}</button>
                <button type="button" class="btn btn-sm" id="cu-copy">${icons.copy}</button>
              </div>
              <span class="field-hint">Minimo 8 caracteres. Copia y entregala de forma privada al miembro.</span>
            </div>
            <label style="display:flex;align-items:center;gap:8px;font-size:12.5px;color:var(--text-secondary)">
              <input type="checkbox" name="must_change_password" checked /> Pedir cambio de contrasena al primer acceso
            </label>
          </form>
        `,
        footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="cu-submit">Crear cuenta</button>`,
        onMount(m) {
          m.querySelector("#cu-gen").addEventListener("click", () => { m.querySelector("#cu-pass").value = generateStrongPass(); });
          m.querySelector("#cu-copy").addEventListener("click", async () => {
            await navigator.clipboard.writeText(m.querySelector("#cu-pass").value);
            toast("Contrasena copiada", "ok");
          });
          m.querySelector("#cu-submit").addEventListener("click", async () => {
            const fd = new FormData(m.querySelector("#cu-form"));
            try {
              await api("/api/admin/users", {
                method: "POST",
                body: {
                  username: fd.get("username"),
                  display_name: fd.get("display_name"),
                  role: fd.get("role"),
                  password: fd.get("password"),
                  must_change_password: fd.get("must_change_password") === "on",
                },
              });
              closeModal();
              toast("Usuario creado correctamente", "ok");
              await reload();
            } catch (err) { toast(err.message, "err"); }
          });
        },
      });
    });

    container.querySelectorAll("[data-edit-user]").forEach((b) =>
      b.addEventListener("click", () => {
        const u = usersData.users.find((x) => x.id === Number(b.dataset.editUser));
        if (!u) return;
        openModal({
          title: `Gestionar @${u.username}`,
          body: `
            <form id="eu-form" style="display:flex;flex-direction:column;gap:12px">
              <div class="field"><label>Nombre visible</label><input class="input" name="display_name" value="${escHtml(u.display_name)}" /></div>
              <div class="field">
                <label>Rol</label>
                <select class="select" name="role">
                  ${Object.entries(ROLE_DESC).map(([k, v]) => `<option value="${k}" ${k === u.role ? "selected" : ""}>${k} — ${v}</option>`).join("")}
                </select>
              </div>
              <div class="field">
                <label>Estado de cuenta</label>
                <select class="select" name="is_active">
                  <option value="1" ${u.is_active ? "selected" : ""}>Activa</option>
                  <option value="0" ${!u.is_active ? "selected" : ""}>Desactivada (revoca sesiones)</option>
                </select>
              </div>
              <div class="field">
                <label>Resetear contrasena (dejar vacio para mantener actual)</label>
                <div style="display:flex;gap:6px">
                  <input class="input" id="eu-pass" name="password" placeholder="Nueva contrasena opcional..." style="font-family:var(--font-mono)" />
                  <button type="button" class="btn btn-sm" id="eu-gen">${icons.refresh}</button>
                </div>
              </div>
            </form>
          `,
          footer: `<button class="btn" data-close-modal>Cancelar</button><button class="btn btn-primary" id="eu-save">Guardar cambios</button>`,
          onMount(m) {
            m.querySelector("#eu-gen").addEventListener("click", () => { m.querySelector("#eu-pass").value = generateStrongPass(); });
            m.querySelector("#eu-save").addEventListener("click", async () => {
              const fd = new FormData(m.querySelector("#eu-form"));
              try {
                await api(`/api/admin/users/${u.id}`, {
                  method: "PATCH",
                  body: {
                    display_name: fd.get("display_name"),
                    role: fd.get("role"),
                    is_active: fd.get("is_active") === "1",
                    password: String(fd.get("password") || ""),
                  },
                });
                closeModal();
                toast("Usuario actualizado", "ok");
                await reload();
              } catch (err) { toast(err.message, "err"); }
            });
          },
        });
      })
    );

    container.querySelectorAll("[data-del-user]").forEach((b) =>
      b.addEventListener("click", async () => {
        if (!confirm(`Eliminar definitivamente la cuenta @${b.dataset.uname}?`)) return;
        try {
          await api(`/api/admin/users/${b.dataset.delUser}`, { method: "DELETE" });
          toast("Cuenta eliminada", "ok");
          await reload();
        } catch (err) { toast(err.message, "err"); }
      })
    );
  };
  draw();
}
