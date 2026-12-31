# ThunderHub — Plataforma Web de Ingeniería ThunderMC

Herramienta web privada y autocontenida para el equipo de **ThunderMC**, diseñada para ejecutarse de forma independiente en **VPS / Docker / Vultam (Pterodactyl)** sin depender de ningún PC local.

## Módulos Incluidos
1. **Plugins & Documentación (GitHub + GitBook combinados):** árbol de código fuente con visor/editor y syntax highlighting, documentación lateral Markdown con tabla de contenidos (TOC), y gestor de Builds & Releases `.jar` con hash `SHA-256`.
2. **Catálogo de Modelos 3D:** modelos ItemsAdder `4.0.18` y blueprints ModelEngine `R4.2.0` con **visor 3D interactivo**, copia en 1 clic de `/iaget` y `/meg summon`, descarga ZIP optimizada y conversor directo de `.bbmodel`.
3. **Skills Disponibles:** directorio navegable estilo GitBook con visor/editor de `SKILL.md` y scripts adjuntos.
4. **Laboratorio (Creator Lab):** workspace de prototipado con plantillas ThunderMC (ItemsAdder, DeluxeMenus, MythicMobs, Plugin Spec), editor con validación YAML/JSON en vivo, descarga ZIP y **conversor batch `.bbmodel`** (downgrade BB 5.0 → 4.10, purga `reference_images`, compresión PNG lossless).
5. **Seguridad y Administración Exclusiva (RBAC):**
   - Inicio de sesión obligatorio (sin registro público).
   - Solo el rol **`ADMIN`** (Sr Ramos) puede crear usuarios, asignar/resetear contraseñas, cambiar roles (`ADMIN` / `DEV` / `BUILDER` / `VIEWER`), desactivar cuentas y auditar el historial (`audit_logs`).
   - Contraseñas con `scrypt` + salt individual, sesiones revocables en SQLite WAL (`HttpOnly`, `SameSite=Lax`), protección CSRF, rate-limit anti-fuerza bruta y defensa anti-path-traversal.

---

## Despliegue Rápido

### 1. En VPS con Docker (Recomendado)
```bash
cp .env.example .env
# Editar .env: definir THUNDERHUB_ADMIN_USER, THUNDERHUB_ADMIN_PASS, THUNDERHUB_SECRET_KEY
# Si corre detrás de Nginx/Caddy/Cloudflare HTTPS, poner THUNDERHUB_SECURE_COOKIES=1
docker compose up -d --build
```
La base de datos y los archivos se persisten en `./data`.

### 2. En Contenedor Python Vultam / Pterodactyl
1. Subir la carpeta `ThunderHub/` (incluyendo `data/` ya poblada si quieres arrancar con el catálogo actual) a `/home/container`.
2. Configurar `.env` (o variables de entorno del panel Pterodactyl).
3. Usar `bash start_vultam.sh` como comando de inicio (lee automáticamente `$SERVER_PORT`).

### 3. Ejecución Local de Prueba (Windows / Linux)
```powershell
python scripts/seed_from_cerebro.py
python run_local.py
# Abrir http://127.0.0.1:8080
```
Las credenciales iniciales del Admin (si no fijaste `THUNDERHUB_ADMIN_PASS` en `.env`) se imprimen en consola y se guardan en `data/INITIAL_ADMIN_CREDENTIALS.txt`.
