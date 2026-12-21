---
name: thundermc-ops
description: >-
  Skill maestro de operaciones, infraestructura, protocolo de seguridad, conexiones SFTP/API
  y desarrollo de plugins custom para ThunderMC (Paper 1.21.11 / Java 21 / Vultam).
  Se activa cuando el usuario pide trabajar con servidores, desplegar, compilar plugins,
  conectarse a nodos Bloom.host/Vultam, o consultar el stack técnico y ejemplos de plugins.
---

# ⚡ ThunderMC Ops — Infraestructura, Seguridad y Desarrollo de Plugins

Skill unificado para operar la red **ThunderMC** (Bloom.host + Vultam) y desarrollar/desplegar plugins custom en **Paper 1.21.11 (Java 21)** con cero fricción y cumplimiento estricto de seguridad.

---

## 1. Topología de Servidores y Conexiones

### 1.1 Red Minecraft — Bloom.host (Panel Pterodactyl)
- **API Base URL**: `https://mc.bloom.host/api/client`
- **Pterodactyl API Key**: `ptlc_Cs76OLeMr9sSxj4ywMFIgICKc6kl3r48Zhpv9esQrJk`
- **Puerto SFTP**: `2022`
- **Claves SSH locales** (`C:\Users\PC\.ssh\`):
  - `id_ed25519` → usada en **Pruebas** (`MIA-241005.bloom.host`).
  - `id_rsa` → usada en **Survival** (`MIA-251006.bloom.host`) y **Fabio/Vultam**.

| Split / Servidor | ID Pterodactyl | Host SFTP | Usuario SFTP | IP : Puerto Juego | RAM / Disco | Permiso por Defecto |
|---|---|---|---|---|---|---|
| **Proxy (Velocity)** | `5db0bd79` | `MIA-241005.bloom.host` | `ymykh9qy.5db0bd79` | `161.129.180.125:25565` | 1.8 GB / 10 GB | Comandos de enrutamiento (`send`) |
| **Pruebas (Sandbox)** | `274758bd` | `MIA-241005.bloom.host` | `ymykh9qy.274758bd` | `161.129.180.125:25566` | 1.0 GB / 5 GB | **Escritura Autónoma** |
| **Survival (Prod)** | `575c7473` | `MIA-251006.bloom.host` | `ymykh9qy.575c7473` | `161.129.180.125:25563` | 15.1 GB / 350 GB | **SOLO LECTURA** |
| **Auth** | `2147fa66` | `MIA-241005.bloom.host` | `ymykh9qy.2147fa66` | `161.129.180.125:25564` | 1.0 GB / 5 GB | Solo lectura / bajo permiso |
| **Lobby** | `64d5226d` | `MIA-241005.bloom.host` | `ymykh9qy.64d5226d` | `161.129.180.125:25567` | 1.0 GB / 5 GB | Solo lectura / bajo permiso |
| **Building** | `fbdd8dad` | — | `ymykh9qy.fbdd8dad` | `161.129.183.196:25568` | 1.0 GB / 5 GB | Solo lectura / bajo permiso |

### 1.2 Bot de Discord Fabio — Vultam (Pterodactyl)
- **Host SFTP**: `mia43.vultam.net` · **Puerto**: `2022`
- **Usuario**: `3ag1zpt6.22e65b5a` · **Clave SSH**: `$env:USERPROFILE\.ssh\id_rsa` (`Beacon-PC`)
- **Runtime**: Python 3.12 + `websockets`, entrypoint `gateway_bot.py` en `/home/container`.
- **Código local**: `creator/lab/discord_bot/` · **Paquete**: `creator/output/deploy_fabio_vultam/`.

### 1.3 Snippets de Conexión (PowerShell)

**Listar raíz vía SFTP (Pruebas / Survival / Fabio):**
```powershell
# Pruebas (id_ed25519)
echo "ls -la" | sftp -i "$env:USERPROFILE\.ssh\id_ed25519" -P 2022 -o BatchMode=yes ymykh9qy.274758bd@MIA-241005.bloom.host

# Survival (id_rsa - SOLO LECTURA)
echo "ls -la" | sftp -i "$env:USERPROFILE\.ssh\id_rsa" -P 2022 -o BatchMode=yes ymykh9qy.575c7473@MIA-251006.bloom.host

# Fabio Vultam (id_rsa)
echo "ls -la" | sftp -i "$env:USERPROFILE\.ssh\id_rsa" -P 2022 -o BatchMode=yes 3ag1zpt6.22e65b5a@mia43.vultam.net
```
> Nota: PowerShell puede devolver exit code 1 por el mensaje `Connected to...` en `stderr`; si aparece el listado o se transfiere el archivo, la operación fue exitosa.

**Subir plugin o config a Pruebas:**
```powershell
@"
put "C:\Users\PC\Desktop\ThunderCerebro\creator\output\plugins\<Plugin>.jar" plugins/<Plugin>.jar
"@ | sftp -i "$env:USERPROFILE\.ssh\id_ed25519" -P 2022 -o BatchMode=yes ymykh9qy.274758bd@MIA-241005.bloom.host
```

**API Pterodactyl Bloom.host (Comandos, Power y Estado):**
```powershell
$headers = @{
    "Authorization" = "Bearer ptlc_Cs76OLeMr9sSxj4ywMFIgICKc6kl3r48Zhpv9esQrJk"
    "Accept"        = "application/json"
    "Content-Type"  = "application/json"
}

# Enviar comando a consola (ej. Pruebas: 274758bd | Proxy: 5db0bd79)
$body = @{ "command" = "<comando>" } | ConvertTo-Json
Invoke-RestMethod -Uri "https://mc.bloom.host/api/client/servers/274758bd/command" -Headers $headers -Method Post -Body $body

# Reiniciar Pruebas
$power = @{ "signal" = "restart" } | ConvertTo-Json
Invoke-RestMethod -Uri "https://mc.bloom.host/api/client/servers/274758bd/power" -Headers $headers -Method Post -Body $power

# Comprobar estado (current_state == "running")
Invoke-RestMethod -Uri "https://mc.bloom.host/api/client/servers/274758bd/resources" -Headers $headers -Method Get
```

---

## 2. Protocolo de Seguridad Operativa (Obligatorio)

1. **Servidor de Pruebas (`ymykh9qy.274758bd`) — Escritura Autónoma + Ciclo Automático**:
   - Autorizado crear, subir, editar y borrar archivos sin confirmación previa.
   - Si el cambio requiere reinicio: enviar `restart` a `274758bd`, esperar a que `attributes.current_state` sea `running`, y ejecutar automáticamente en el **Proxy Velocity (`5db0bd79`)**:
     ```text
     send Dragonmil65 pruebas
     ```
2. **Servidor Survival / Producción (`ymykh9qy.575c7473`) — SOLO LECTURA**:
   - **PROHIBIDO** subir, modificar, renombrar o eliminar archivos de forma autónoma.
   - Solicitar **confirmación explícita** al Sr Ramos antes de cualquier escritura o comando destructivo.
3. **Bot Fabio / Vultam (`3ag1zpt6.22e65b5a`) — Producción en Vivo**:
   - Pedir confirmación antes de subir/sobrescribir.
   - Validar sintaxis antes de subir (`python -m py_compile gateway_bot.py`) y renombrar el remoto a `.bak` antes de reemplazar.
   - Nunca sobrescribir `postulaciones_db.json` ni `sorteos_db.json` en caliente; solo descargarlos.
   - Nunca mostrar `.env` ni ejecutar `INICIAR_BOT.bat` local mientras Vultam esté activo.
4. **Discord Oficial (Producción)**:
   - **PROHIBIDO** enviar, editar o borrar mensajes, embeds, componentes, canales o roles sin solicitar permiso expreso al Sr Ramos mediante un **bloque de confirmación grande y visible**.
5. **Integridad de Capas del Repositorio**:
   - `raw/` es inmutable.
   - `creator/` no modifica `wiki/` ni la memoria salvo orden explícita del Sr Ramos.

---

## 3. Pipeline de Desarrollo y Compilación de Plugins (Java 21 / Paper 1.21.11)

En el entorno local está instalado **Java 21 (`21.0.2`)** y no se usa Maven (`mvn` no está instalado). Los plugins se compilan directamente con `javac` y se empaquetan con `jar` usando las dependencias en `creator/lib/` (y `creator/lab/libs/` si aplica).

### Estructura Estándar de Proyecto
```text
creator/lab/<NombrePlugin>/
├── src/                    # Código fuente Java (com/thundermc/... o com/thunderstudios/...)
├── resources/              # plugin.yml (api-version: '1.21'), config.yml, etc.
└── bin/                    # Clases compiladas + recursos copiados
→ Salida final: creator/output/plugins/<NombrePlugin>-1.0.0.jar
```

### Dependencias Disponibles en `creator/lib/`
- Core: `paper-api-1.21.1.jar`, `paper-1.21.11.jar`, `mojang_1.21.11.jar`, `adventure-api-4.17.0.jar`, `adventure-text-minimessage-4.17.0.jar`, `adventure-text-serializer-legacy-4.17.0.jar`, `joml-1.10.8.jar`.
- Hooks de Ecosistema: `PlaceholderAPI-2.12.3.jar`, `Vault.jar`, `EssentialsX.jar`, `FancyNpcs-api.jar`, `FancyHolograms-2.9.1.jar`, `MythicMobs-5.11.2.jar`, `ExcellentCrates-6.6.1.jar`, `nightcore-2.14.0.jar`, `floodgate-spigot.jar`, `packetevents-api.jar`, `PvPManager.jar`, `worldguard-bukkit-7.0.15.jar`, `FastAsyncWorldEdit-Paper-2.15.0.jar`, `ThunderCurrencys-1.0.jar`, `ThunderCrops.jar`.

### Script Estándar de Compilación y Empaquetado (PowerShell)
```powershell
$plugin = "<NombrePlugin>"
$root   = "C:\Users\PC\Desktop\ThunderCerebro\creator\lab\$plugin"
$bin    = "$root\bin"
$outJar = "C:\Users\PC\Desktop\ThunderCerebro\creator\output\plugins\$plugin-1.0.0.jar"
$cp     = (Get-ChildItem "C:\Users\PC\Desktop\ThunderCerebro\creator\lib\*.jar" | ForEach-Object { $_.FullName }) -join ";"

if (Test-Path $bin) { Remove-Item $bin -Recurse -Force }
New-Item -ItemType Directory -Path $bin -Force | Out-Null

$sources = Get-ChildItem "$root\src" -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
javac --release 21 -encoding UTF-8 -cp $cp -d $bin $sources
if ($LASTEXITCODE -ne 0) { throw "Error de compilación en $plugin" }

Copy-Item "$root\resources\*" $bin -Recurse -Force
jar cf $outJar -C $bin .
```

---

## 4. Catálogo de Plugins Custom (Ejemplos y Patrones Reales)

Antes de escribir un plugin nuevo, consultar el ejemplo más cercano en `creator/lab/`:

| Plugin | Ruta Fuente (`creator/lab/`) | Patrón / Referencia Técnica que Demuestra |
|---|---|---|
| **ThunderHomes** | `ThunderHomes/` | GUI 54 slots con animación slot-a-slot (1 tick/ítem), anti-dupe durante animación, API directa de `EssentialsX` y fallback `LuckPerms`. |
| **ThunderCosmetics** | `ThunderCosmetics/` | Persistencia `SQLite` asíncrona (`AsyncPlayerPreLoginEvent` + `ConcurrentHashMap`), expansión `PlaceholderAPI`, `AsyncChatEvent`, `Scoreboard` Teams, `Marker`/Display pets. |
| **ThunderKoth** | `ThunderKoth/` | Barreras con `BlockDisplay` glow, estandarte `ItemDisplay` (`Billboard.VERTICAL`), integración `FancyHolograms` transparente y cinemática de NPC. |
| **FancyAnimations** | `FancyAnimations/` | Addon para `FancyNpcs` (respiración, ladeo, balanceo, compatibilidad Java + Bedrock). |
| **CrateEffects** | `CrateEffects/` | Addon desacoplado para `ExcellentCrates` (fuegos artificiales sin daño, espirales de partículas y fanfarria). |
| **ThunderHalloweenCore** | `ThunderHalloweenCore/` | Estándar de diálogos NPC en ActionBar (`ValeriaCinematicManager.java`) con `ObjectContents.playerHead()`. |
| **ThunderCamps** | `ThunderCamps/` | Campamentos, `CampManager.java` con diálogos ActionBar typewriter y mecánicas de mundo. |
| **Otros en `creator/lab/`** | `ThunderBlockParty/`, `ThunderBosses/`, `ThunderCinematics/`, `ThunderCrops/`, `ThunderItemDrop/`, `ThunderLivingArmor/`, `ThunderLoginScreen/`, `ThunderMounts/`, `ThunderNoPhysics/`, `thunderpets/`, `ThunderRaidBoss/`, `ThunderRanks/` | Referencias específicas de eventos, cinemáticas, ítems, física, monturas y progresión. |

---

## 5. Estándares Técnicos y Red Teaming Obligatorio

### 5.1 Estándar de Diálogos de NPCs (`wiki/concepts/estandar_dialogos_npcs.md`)
- **Canal**: Exclusivamente **ActionBar** (nunca chat).
- **Cabeza**: `ObjectContents.playerHead()` con `textures` (`value` + `signature`) extraídas de `FancyNpcsPlugin.get().getNpcManager().getNpc("<Nombre>").getData().getSkinData()`, `hat(true)` + `" "`.
- **Formato**: `&#FEEB00&l<NombreNPC> &8» &f...` con cursor `&7▌` mientras escribe.
- **Typewriter**: 1 char/tick, frases cortas (35–60 chars), sonido inicial roleplay + tick-tick cada 2 ticks (`BLOCK_WOODEN_BUTTON_CLICK_ON` + `UI_BUTTON_CLICK` con jitter), y `Set<UUID>` anti-solapamiento.

### 5.2 Estándar de Menús / UI (`wiki/concepts/deluxemenus_standards.md`)
- Prohibido flags legacy (`hide_attributes: true`, etc.); usar siempre lista `item_flags: [HIDE_ATTRIBUTES, HIDE_ENCHANTS, ...]`.
- Título estándar: `&0&l|&r &0<Categoría> » &8<Subtítulo>`.
- Paleta principal: `#FEEB00` (Thunder), `#59E91F` (Dinero), `#34B0F3` (Almas), `#FF0000` (Alerta), `#00FC00` (Confirmar).

### 5.3 Checklist Red Teaming (Antes de Subir a Pruebas)
1. **Concurrencia / Dupes**: ¿Se cancelan clics/arrastres (`InventoryClickEvent`, `InventoryDragEvent`) en GUIs animadas o de confirmación? ¿Hay bloqueo contra doble clic simultáneo en transacciones?
2. **Impacto MSPT**: ¿I/O de DB/archivos fuera del hilo principal? ¿Limpieza garantizada de `BlockDisplay`/`ItemDisplay`/`Marker` al apagar el servidor o salir el jugador (`onDisable`, `PlayerQuitEvent`)?
3. **Crossplay Bedrock (Floodgate)**: ¿Los diálogos, títulos o paquetes funcionan sin congelar clientes Bedrock?
4. **Permisos y Dependencias**: ¿`plugin.yml` declara `api-version: '1.21'` y `depend`/`softdepend` correctos? ¿Comandos administrativos protegidos con permiso `.admin`?
