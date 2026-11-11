# ThunderBosses (Sistema Integral de Jefes, DPS Leaderboards & Mailbox)

**Módulo**: Infraestructura de Combate & Eventos ThunderMC  
**Target**: Paper 1.21.11 / Geyser & Floodgate  
**Dependencias**: `ThunderCinematics`, `FancyHolograms`, `MythicMobs` (Opcional/Fallback nativo), Adventure API, SQLite JDBC  
**Ubicación**: `creator/lab/ThunderBosses/` -> `creator/output/plugins/ThunderBosses-1.0.0.jar`

---

## 1. Arquitectura y Componentes
Plugin integral de gestión de Jefes diseñado para orquestar la invocación, combate y recompensas sin depender de scripts propietarios:

1. **Invocación & Alertas Programadas**:
   - Alertas pre-spawn automáticas a los 10 min, 5 min y 1 min (Título + Campana de alarma).
   - Cuenta atrás segundo a segundo desde 5s hasta 1s (`BLOCK_NOTE_BLOCK_PLING` con pitch creciente).
   - Al llegar a 0s, dispara la cinemática de `ThunderCinematics` para todos los jugadores en el radio y spawnea el jefe al culminar.
2. **Control de Combate**:
   - **Visual Limpio**: Suprimido cualquier holograma o texto flotante artificial encima del boss. Solo se muestra el nombre nativo de la entidad (`Display` de MythicMobs) y la BossBar oficial de salud.
   - Tiempo límite de combate (ej. 15 minutos). Si expira sin vencedor, el boss escapa al abismo.
3. **Tracking de Daño & Podio Inmediato**:
   - Registro de daño directo e indirecto (flechas, tridentes, pociones, lobos/mascotas).
   - Al morir el jefe:
     - **Top 1**: Recompensa exclusiva (ej. 2x Llaves Alien + $5,000).
     - **Top 2**: Recompensa de plata (1x Llave Alien + $3,000).
     - **Top 3**: Recompensa de bronce ($1,500).
     - **Top 4-10**: Recompensa élite ($500).
     - **Participación (>= 1 hit)**: Recompensa de cazador ($150).
     - Se deposita directamente en el **Buzón de Recompensas** del jugador con notificación sonora.
4. **GUI Interactiva & Buzón (`/boss`)**:
   - **Slot 13**: Información del siguiente jefe (estado en combate / espera, vida, ubicación y premios).
   - **Slot 22**: Estadísticas semanales del jugador (bajas, daño y posición en el ranking).
   - **Slot 31**: Buzón de recompensas acumuladas con reclamo individual o botón **"Reclamar Todo"**.
5. **Holograma de Leaderboard Persistente (`/bossmanager settops <boss>`)**:
   - Integrado con `FancyHolograms` (con fallback a `TextDisplay`).
   - Muestra 2 Tops rotativos con barra de carga/progreso animada (`&a&m       &8&m       `):
     - **Top 10 Asesinatos (Kills)**.
     - **Top 10 Daño Infligido (Damage)**.
   - Temporizador de ciclo semanal (7 días) para la entrega de premios de temporada.
   - Al vencer los 7 días, un task evalúa a los ganadores, deposita los premios semanales en sus buzones y arranca la nueva temporada automáticamente.

---

## 2. Comandos de Administración
- `/boss` (alias `/bosses`): Abre el menú GUI de jefes y buzón.
- `/boss mailbox`: Abre directamente el buzón de recompensas.
- `/bossmanager spawn <bossId>`: Inicia inmediatamente la cinemática e invoca al jefe.
- `/bossmanager setspawn <bossId>`: Establece tu ubicación exacta (mundo, X, Y, Z, yaw y pitch) como punto de invocación del jefe y actualiza la configuración.
- `/bossmanager settops <bossId>`: Fija el holograma rotativo de Tops en la ubicación actual del jugador.
- `/bossmanager resetseason`: Fuerza el cierre de la temporada semanal y el depósito de premios en los buzones.
- `/bossmanager reload`: Recarga caliente de `config.yml`.
