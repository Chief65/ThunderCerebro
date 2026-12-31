import { api, escHtml, setCsrfToken } from "../api.js";
import { icons } from "../icons.js";

export function renderLogin(container, { onSuccess }) {
  container.innerHTML = `
    <div class="login-page">
      <div class="login-card">
        <div class="login-head">
          <div class="brand" style="padding:0">
            <div class="brand-mark">${icons.bolt}</div>
            <div class="brand-text">
              <span class="brand-name">ThunderHub</span>
              <span class="brand-sub">ENGINEERING STUDIO</span>
            </div>
          </div>
          <h1>Iniciar sesion</h1>
          <p>Acceso privado para el equipo de ThunderMC. Las cuentas son creadas exclusivamente por el administrador.</p>
        </div>

        <div id="login-err"></div>

        <form id="login-form" style="display:flex;flex-direction:column;gap:14px">
          <div class="field">
            <label for="login-user">Usuario</label>
            <input id="login-user" class="input" name="username" autocomplete="username" required placeholder="Ej. SrRamos" />
          </div>
          <div class="field">
            <label for="login-pass">Contrasena</label>
            <input id="login-pass" class="input" type="password" name="password" autocomplete="current-password" required placeholder="Tu contrasena" />
          </div>
          <button type="submit" class="btn btn-primary" style="width:100%;height:38px" id="login-btn">
            Entrar a ThunderHub
          </button>
        </form>
      </div>
    </div>
  `;

  const form = container.querySelector("#login-form");
  const errBox = container.querySelector("#login-err");
  const btn = container.querySelector("#login-btn");
  container.querySelector("#login-user").focus();

  form.addEventListener("submit", async (e) => {
    e.preventDefault();
    errBox.innerHTML = "";
    btn.disabled = true;
    btn.textContent = "Verificando...";
    const fd = new FormData(form);
    try {
      const data = await api("/api/auth/login", {
        method: "POST",
        body: {
          username: String(fd.get("username") || "").trim(),
          password: String(fd.get("password") || ""),
        },
      });
      setCsrfToken(data.user.csrf_token);
      onSuccess(data.user);
    } catch (err) {
      errBox.innerHTML = `<div class="alert alert-danger">${escHtml(err.message)}</div>`;
      btn.disabled = false;
      btn.textContent = "Entrar a ThunderHub";
    }
  });
}
