# ThunderBridge Local (Extensión Edge v2.0.0) & Suite de Automatización

Herramienta autónoma para aplicar archivos de paquetes `.zip` directamente sobre el editor de templates de **Tebex** dentro del navegador Edge del usuario, acompañada de utilidades Python locales en [`automation/`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/).

---

## 1. Extensión de Edge (`automation/edge_extension/`)

* **Nombre**: `ThunderBridge Local` (`v2.0.0`, Manifest V3).
* **Permisos mínimos**: `activeTab`, `scripting`, `notifications` (cero permisos de red, cero servidores externos).
* **Archivos**:
  * [`manifest.json`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/edge_extension/manifest.json)
  * [`popup.html`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/edge_extension/popup.html)
  * [`popup.js`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/edge_extension/popup.js)
  * [`unzip.js`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/edge_extension/unzip.js)
  * [`icon.png`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/edge_extension/icon.png)

### Capacidades técnicas
1. **Descompresión nativa en navegador (`unzip.js`)**: Lee el Central Directory del `.zip` y descomprime métodos `STORE (0)` y `DEFLATE (8)` mediante `DecompressionStream("deflate-raw")` sin dependencias externas ni CDN. Aplana automáticamente carpetas raíz únicas y separa archivos de texto/código de binarios.
2. **Integración específica con Tebex (`creator.tebex.io/templates/*/editor`)**:
   * **Editor**: **Ace Editor** (`window.ace.edit(document.querySelector(".ace_editor")).setValue(newCode, -1)`), con fallback a Monaco, CodeMirror 5 y `<textarea>`.
   * **Árbol lateral**: Enlaces `a.load-page` (y `a.load-page.asset-page` para archivos bajo `Assets/`), normalizando sufijos `*` de borrador y cabeceras `Editing ...: <archivo>`.
   * **Guardado seguro**: Pulsa **`Save As Draft`** (nunca `Publish` automáticamente).
3. **Control y alertas**: Botones **Pausar / Reanudar / Detener** entre archivos y notificación nativa vía `chrome.notifications.create`.

---

## 2. Módulos Python complementarios (`automation/`)

* **Control cooperativo**: [`control.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/core/control.py), [`ctrl.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/ctrl.py), [`ctrl.cmd`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/ctrl.cmd).
* **Notificaciones Windows Toast (WinRT)**: [`notify.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/core/notify.py).
* **Carga segura de ZIP (anti-ZipSlip)**: [`zip_loader.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/core/zip_loader.py).
* **Portapapeles UTF-16LE nativo**: [`clipboard.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/core/clipboard.py).
* **Asistente CLI `--watch` para Descargas**: [`assistant.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/tebex/assistant.py) y [`tebex_zip.cmd`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/tebex_zip.cmd).
* **Puente HTTP local opcional (`127.0.0.1:8765` con token)**: [`server.py`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/bridge/server.py) y [`bridge_server.cmd`](file:///C:/Users/PC/Desktop/ThunderCerebro/automation/bridge_server.cmd).
