# ThunderRemote — Guía de Uso, Seguridad y Acceso Fuera de Casa (4G/5G)

Puente móvil seguro para ver tu PC en tiempo real, controlar ratón/teclado y enviar prompts directamente a la ventana del CLI abierto (con soporte de dictado por voz desde el teclado de tu móvil).

---

## 1. Arranque Rápido (Wi-Fi de Casa)

1. Ejecuta `INICIAR_THUNDER_REMOTE.bat`.
2. La **primera vez** te pedirá definir tu **contraseña personal** (mínimo 8 caracteres). Se guarda hasheada con `PBKDF2-HMAC-SHA256` (260,000 iteraciones + salt aleatorio) en `config.json` (nunca en texto plano).
3. En la consola verás la URL de Wi-Fi local (ej. `http://192.168.1.45:8765`).
4. Ábrela en el navegador de tu móvil (Chrome/Safari) → introduce tu contraseña → elige arriba la ventana **`[CLI] ...`** → escribe o dicta tu prompt y pulsa **Enviar**.
   - **Nota de Firewall de Windows**: la primera vez que arranque Python escuchando en red local, Windows te pedirá permiso de Firewall; marca solo **Redes privadas** (NUNCA redes públicas).

---

## 2. Cómo Usarlo Seguro Desde Fuera de Casa (4G/5G) — Tailscale (Recomendado)

**NUNCA abras el puerto `8765` en tu router hacia internet.**

La arquitectura más segura y gratuita para 1 solo móvil personal es **Tailscale** (VPN privada WireGuard punto a punto entre tu PC y tu móvil):

1. Instala **Tailscale** en tu PC (`https://tailscale.com/download/windows`) e inicia sesión con tu cuenta personal (Google/GitHub).
2. Instala la app **Tailscale** en tu móvil (Android/iOS) e inicia sesión con la **misma cuenta**.
3. Activa Tailscale en ambos dispositivos. Tu PC recibirá una IP privada `100.x.y.z` (rango `100.64.0.0/10`) que **solo existe entre tus propios dispositivos** y va cifrada de extremo a extremo con WireGuard.
4. Al arrancar `INICIAR_THUNDER_REMOTE.bat`, ThunderRemote detectará automáticamente esa IP y te mostrará:
   ```text
   Tailscale 4G  : http://100.x.y.z:8765  [CIFRADO WIREGUARD]
   ```
5. Abre esa URL desde tu móvil en 4G/5G:
   - Cero puertos abiertos en el router.
   - Tráfico 100% cifrado por WireGuard.
   - Doble barrera: solo tu cuenta Tailscale puede alcanzar la IP + tu contraseña PBKDF2 + bloqueo a 1 sesión activa.

### Alternativa (si algún día prefieres dominio HTTPS sin VPN en el móvil)
- **Cloudflare Tunnel** (`cloudflared`) apuntando a `http://127.0.0.1:8765` + **Cloudflare Access** (OTP por correo a tu email personal). En ese caso cambia `"trust_local_tunnel": true` en `config.json`.

---

## 3. Capas de Seguridad Integradas

- **Whitelist de Red por Defecto**: rechaza (`403 Forbidden`) cualquier conexión que no venga de LAN privada (`192.168.x.x`, `10.x.x.x`, `172.16-31.x.x`) o Tailscale (`100.64.0.0/10`).
- **Contraseña Hasheada**: `PBKDF2-HMAC-SHA256` (`260,000` iteraciones + salt aleatorio de 128 bits). Para cambiarla ejecuta `CAMBIAR_CONTRASENA.bat`.
- **Bloqueo Anti-Fuerza Bruta**: 5 fallos → bloqueo de IP por 5 minutos (`audit.log`).
- **Bloqueo a 1 Dispositivo (`max_active_sessions: 1`)**: un nuevo login expulsa automáticamente la sesión anterior.
- **Cookie `HttpOnly; SameSite=Strict` + verificación `Origin` en WebSocket**: bloquea robos de sesión y CSWSH.
- **Modo `Solo Ver` al entrar**: evita clics accidentales en la pantalla hasta que actives manualmente `Control ON`.
- **Validación estricta de ventana (`HWND` + título)**: antes de pegar un prompt, verifica que el foco de Windows realmente está en la ventana del CLI seleccionada; si Windows bloquea el foco, **aborta** en lugar de pegar en Discord/Minecraft.
- **Kill Switch instantáneo**: pulsar **`Ctrl+C`** en la consola del PC o pulsar **`Salir`** en el móvil cierra el túnel y revoca todas las sesiones en RAM.
- **Auditoría**: todas las conexiones, intentos fallidos y prompts enviados se registran en `audit.log`.
