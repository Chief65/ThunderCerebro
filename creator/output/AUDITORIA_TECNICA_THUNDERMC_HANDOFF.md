# AUDITORÍA TÉCNICA INTEGRAL — MINECRAFT NETWORK ENGINEERING PLATFORM (THUNDERMC)

**Fecha de Auditoría:** 12 de noviembre de 2026  
**Modalidad:** Descubrimiento Técnico e Inspección de Infraestructura (Solo Lectura / Pasiva)  
**Ecosistema Auditado:** Red ThunderMC (Bloom.host + Vultam + Repositorios Git locales)  
**Propósito:** Documento de transferencia arquitectónica (*Technical Handoff*) para el diseño de la plataforma privada de ingeniería, observabilidad, testing, simulación de carga, analítica, seguridad y diagnóstico asistido por IA.

---

## 1. Resumen ejecutivo

### Estado actual del ecosistema
**ThunderMC** es una red de Minecraft Java Edition (**1.21.11**) con soporte crossplay Bedrock (**Geyser/Floodgate**) en modo *semi-online/cracked* gestionada por **nLogin**, estructurada sobre un plan **Performance+ Split** en **Bloom.host** (nodo `MIA-241005`, procesador **AMD Ryzen 9 9950X**, 6 núcleos lógicos / 600% CPU asignados mediante *CPU pinning* en los hilos `17..22`, **24 GB DDR5 RAM** y **450 GB NVMe** repartidos en 6 contenedores Pterodactyl). Adicionalmente, cuenta con un contenedor independiente en **Vultam** (`mia43.vultam.net`) que aloja el bot oficial de Discord (**Fabio**) en Python 3.12.

En el plano de desarrollo, la red se encuentra en plena transición desde un modelo clásico basado en configuración de plugins comerciales (72 plugins activos en `Survival`) hacia una arquitectura de **plugins propietarios a medida** (28 plugins propios/exclusivos identificados entre el monorepo `ThunderPlugins`, el entorno local `ThunderCerebro/creator/lab/` y los binarios desplegados en `Survival` y `Pruebas`).

### Preparación para la futura plataforma de ingeniería
El ecosistema presenta una **base operativa funcional y acceso programático privilegiado** (Client API de Pterodactyl activa con control de consola, telemetría de recursos, gestión de archivos y energía, además de acceso SFTP por clave pública a todos los nodos), pero **carece de infraestructura formal de ingeniería de software (SDLC)**:
1. **Ausencia de sistema de construcción declarativo:** Los 13 plugins propios con código fuente en `ThunderPlugins` y `creator/lab/` carecen de archivos `pom.xml` (Maven) o `build.gradle` (Gradle). Se compilan de forma ad-hoc con `javac` directo contra JARs locales en `creator/lab/libs/`.
2. **Ausencia de pruebas automatizadas y CI/CD:** No existen tests unitarios (JUnit/MockBukkit) ni pipelines de integración continua (GitHub Actions).
3. **Acoplamiento y riesgos en hilo principal (Main Thread):** Varios plugins propietarios recientes (`ThunderBosses`, `ThunderRanks`, `ThunderMounts`) ejecutan consultas SQLite o escrituras YAML completas de forma **síncrona en el hilo principal** (incluso dentro de *tickers* de 0.5s y expansiones de PlaceholderAPI), lo que constituye un riesgo directo de degradación de MSPT bajo carga.
4. **Silos de datos locales:** Salvo `LuckPerms` (MySQL), la práctica totalidad de los sistemas críticos (`nLogin`, `Plan`, `LiteBans`, `CoreProtect`, `QuickShop-Hikari`, `Jobs`, `ThunderCosmetics`, `ThunderBosses`, `ThunderCurrencys`) almacenan sus datos en archivos **SQLite/H2/YAML locales** dentro del contenedor de cada servidor, impidiendo consultas transversales desde una plataforma externa sin bloqueo de archivos o agentes intermediarios.
5. **Brechas críticas de seguridad detectadas pasivamente:** Token de GitHub (PAT) expuesto en texto plano en `.git/config`, archivos `.env` con secretos de Discord en repositorios locales, API Key de Pterodactyl en texto plano en documentación del repositorio, y discrepancias en `paper-global.yml` (`proxies.velocity.online-mode: false` en `Auth` y `Lobby` frente a `true` en `Survival`, `Pruebas` y `Building`).

---

## 2. Inventario verificado de infraestructura

### A1. Capacidades del proveedor de hosting y entorno de ejecución

| Parámetro | Estado | Clasificación | Evidencia Técnica |
|---|---|---|---|
| **Proveedor principal (MC)** | **Bloom.host** (Nodo `MIA-241005` — Miami, US) | **VERIFICADO** | API `GET /api/client` (`node: MIA-241005`) |
| **Proveedor secundario (Bot)** | **Vultam** (Nodo `mia43.vultam.net` — Miami, US) | **VERIFICADO** | SFTP `3ag1zpt6.22e65b5a@mia43.vultam.net:2022` |
| **Tipo de alojamiento** | Contenedores Docker dedicados por instancia (*Split Server* sobre bare-metal compartido a nivel de chasis con recursos dedicados/pinned) | **VERIFICADO** | API `limits.threads: 17,18,19,20,21,22`, `hs_err_pid1.log` |
| **Panel de control** | **Pterodactyl Panel** (tanto en Bloom.host como en Vultam) | **VERIFICADO** | Endpoints `/api/client` y estructura `/home/container` |
| **CPU física del host** | **AMD Ryzen 9 9950X 16-Core Processor** (32 hilos totales en host) | **VERIFICADO** | `/hs_err_pid1.log` en `575c7473` línea 25 |
| **Límite de CPU y Cores** | **600% CPU (6 hilos lógicos dedicados: `17, 18, 19, 20, 21, 22`)** compartidos entre los 6 splits del plan | **VERIFICADO** | API `limits.cpu: 600`, `limits.threads: "17,18,19,20,21,22"` |
| **RAM total asignada** | **24,000 MB (24 GB DDR5)** sumando los 6 contenedores activos (`1024 + 2048 + 1024 + 2048 + 1956 + 15900 MB`) | **VERIFICADO** | API `limits.memory` en los 6 servidores |
| **Almacenamiento total** | **450,000 MB (450 GB NVMe SSD)** asignados (`5 + 20 + 5 + 20 + 10 + 390 GB`) | **VERIFICADO** | API `limits.disk` en los 6 servidores |
| **Sistema operativo host** | **Ubuntu 26.04 LTS (Linux amd64)** en nodo contenedor | **VERIFICADO** | `/hs_err_pid1.log` (`Host: ... Ubuntu 26.04 LTS`) |
| **Imágenes Docker / Java** | `ghcr.io/bloom-host/yolks:java_21` (**OpenJDK Temurin 21.0.11+10 LTS**) en los 5 backends; `ghcr.io/bloom-host/yolks:java_25` (**Java 25**) en Proxy | **VERIFICADO** | API `docker_image` y `/hs_err_pid1.log` |
| **Acceso SFTP / Consola / API** | SFTP (`:2022`) con clave SSH (`id_ed25519` / `id_rsa`) y **Pterodactyl Client API** completa en Bloom.host; SFTP (`:2022`) en Vultam (sin API Key) | **VERIFICADO** | Pruebas de lectura REST API y listado SFTP |
| **Ejecución de procesos aux.** | Restringido al entrypoint del contenedor (`server.jar` / `ULoader.jar` / `velocity.jar`), aunque Java puede lanzar subprocesos o hilos embebidos dentro del límite de RAM/CPU del contenedor | **INFERIDO** | Arquitectura estándar Pterodactyl / Docker |
| **Puertos adicionales (Allocations)** | Límite de **10 puertos por instancia**. Actualmente en uso: Proxy (`25565`, `19132`), Survival (`25563`, `24454`, `8904`), Pruebas (`25566`, `24455`), Auth (`25564`), Lobby (`25567`), Building (`25568`) | **VERIFICADO** | API `GET /api/client/servers/{id}/network/allocations` |
| **Bases de datos MySQL host** | Límite de **20 bases de datos por instancia**. Actualmente 3 creadas en `mia-241005.bloom.host:3306` (`s114753_luckperms`, `s114753_sonar`, `s114753_floodgate`) | **VERIFICADO** | API `GET /api/client/servers/{id}/databases` |
| **Backups en panel** | Límite de **10 backups por instancia**. Actualmente **0 backups** en Proxy, Auth, Lobby, Pruebas y Building; **1 backup** en Survival | **VERIFICADO** | API `GET /api/client/servers/{id}/backups` |
| **Conectividad saliente HTTPS** | **Permitida** (confirmadas conexiones a Discord API, Mojang/MineSkin, Tebex, Spark `spark.lucko.me`, GitHub API) | **VERIFICADO** | Logs de Proxy/Survival y `spark_activity.json` |

> **ADVERTENCIA CRÍTICA — Flags JVM y Asignación de Memoria (`-Xmx`):**
> En la invocación de arranque de `Survival (575c7473)` (**VERIFICADO** vía API `invocation`), el contenedor tiene asignados `15,900 MB` y genera inicialmente `-Xms15900M -Xmx15900M`, pero al final de la línea de comandos se sobrescribe manualmente con **`-Xms13000M -Xmx13000M -jar ULoader.jar`**. Esto deja `2,900 MB` de margen para memoria nativa/off-heap (saludable para evitar que el OOM Killer de Linux mate el contenedor), pero difiere de los `15,100 MB` documentados previamente en la wiki.
> En cambio, en `Auth`, `Lobby`, `Pruebas`, `Building` y `Proxy`, la fórmula `-Xms$((MEMORY*100/100))M -Xmx$((MEMORY*100/100))M` asigna el **100% de la RAM del contenedor al Heap de Java**, dejando **0 MB de margen** para Metaspace, buffers Netty off-heap, hilos y librerías nativas (SQLite/RocksDB/AsyncProfiler), lo que provoca riesgo directo de cierres abruptos por OOM Killer del kernel.

### Tabla resumen de instancias verificadas

| Identificador lógico | ID Panel | Función | Software | Versión exacta | Java | RAM Contenedor (Heap real) | Disco (Uso / Límite) | Plugins (Activos / `.dis`) | Estado | Evidencia |
|---|---|---|---|---|---|---|---|---|---|---|
| **Proxy** | `5db0bd79` | Proxy de entrada, enrutamiento, Geyser y antibot | Velocity | Velocity 3.4.0-SNAPSHOT (`velocity.jar` 42.3 MB) | Java 25 (`yolks:java_25`) | 1,956 MB (`1956M` Heap) | 0.65 GB / 10 GB | 11 activos / 6 `.dis` | `running` (24 online) | API `/resources`, `/velocity.toml` |
| **Auth** | `2147fa66` | Limbo de autenticación para usuarios no-premium | Paper | `1.21.10-115-af06383` (MC: 1.21.10) | Java 21 (`yolks:java_21`) | 1,024 MB (`1024M` Heap) | 1.45 GB / 5 GB | 7 activos / 0 `.dis` | `running` (0 online) | `/version_history.json`, `/plugins` |
| **Lobby** | `64d5226d` | Hub central y selector de modalidades | Paper | `1.21.11-126-3f5728e` (MC: 1.21.11) | Java 21 (`yolks:java_21`) | 1,024 MB (`1024M` Heap) | 0.82 GB / 5 GB | 20 activos / 11 `.dis` | `running` (0 online) | `/version_history.json`, `/plugins` |
| **Survival** | `575c7473` | Modalidad principal Survival RPG (Mundos, Minas, Dungeons) | UniverseSpigot (fork Purpur/Paper vía `ULoader.jar`) | `1.21.11-8ae36c1` (MC: 1.21.11) | Java 21 (Temurin 21.0.11+10) | 15,900 MB (`13000M` Heap) | 254.38 GB / 390 GB | 72 activos / 22 `.dis` (+1 en raíz) | `running` (24 online) | `/uloader.properties`, `/universespigot.yml`, `/version_history.json` |
| **Ommited (Pruebas)** | `274758bd` | Entorno Sandbox de I+D y validación pre-producción | Paper | `1.21.11-126-3f5728e` (MC: 1.21.11) | Java 21 (`yolks:java_21`) | 2,048 MB (`2048M` Heap) | 3.67 GB / 20 GB | 45 activos / 34 `.dis` (+2 en raíz) | `running` (0 online) | `/version_history.json`, `/plugins` |
| **Building** | `fbdd8dad` | Servidor aislado de construcción y diseño de mapas | Paper | `1.21.11-132-c5eb079` (MC: 1.21.11) | Java 21 (`yolks:java_21`) | 2,048 MB (`2048M` Heap) | 0.45 GB / 20 GB | 8 activos / 0 `.dis` | `running` (0 online) | `/version_history.json`, `/plugins` |
| **Fabio (Bot Discord)** | `22e65b5a` (Vultam) | Bot Gateway v10 (Postulaciones, Sorteos, Reglas, Auto-Deploy) | Python Custom (`gateway_bot.py`) | v2.0.0 | Python 3.12 (`websockets`) | **DESCONOCIDO** (Sin API Vultam) | ~0.01 GB / **DESCONOCIDO** | N/A (Script monolítico) | Activo | SFTP `mia43.vultam.net`, `gateway_bot.py` |

---

## 3. Topología actual

### A2. Diagrama de arquitectura verificada

```mermaid
flowchart TD
    subgraph Internet ["Clientes & Servicios Externos"]
        JavaClient["Cliente Minecraft Java (1.21.x)"]
        BedrockClient["Cliente Minecraft Bedrock (UDP :19132)"]
        VoiceClient["Mod Simple Voice Chat (UDP :24454 / :24455)"]
        Browser["Navegador Admin (HTTP/HTTPS :8904)"]
        DiscordAPI["Discord Gateway & REST API"]
        TebexAPI["Tebex Payment API"]
    end

    subgraph Vultam ["Vultam Hosting (Miami - mia43.vultam.net)"]
        Fabio["Bot Discord 'Fabio' (Python 3.12)\npostulaciones_db.json | sorteos_db.json"]
    end

    subgraph Bloom ["Bloom.host Nodo MIA-241005 (Ryzen 9 9950X - 6 Cores - 24GB RAM)"]
        Proxy["Proxy Velocity (5db0bd79)\n:25565 TCP | :19132 UDP (Geyser)\nnLogin | Sonar | ajQueue | LuckPerms | SkinsRestorer"]

        subgraph Backends ["Servidores Backend (Forwarding MODERN)"]
            Auth["Auth Limbo (2147fa66)\nPaper 1.21.10 (:25564)\nnLogin | Floodgate | ViaVersion"]
            Lobby["Lobby Hub (64d5226d)\nPaper 1.21.11 (:25567)\nDeluxeHub | Citizens | LuckPerms"]
            Survival["Survival Producción (575c7473)\nUniverseSpigot 1.21.11 (:25563)\n72 Plugins | Mundos: world, nether, end, Dungeons"]
            Pruebas["Sandbox Pruebas (274758bd)\nPaper 1.21.11 (:25566)\n45 Plugins (ThunderSuite v1.0)"]
            Building["Building Mapas (fbdd8dad)\nPaper 1.21.11 (:25568)\nFAWE | VoxelSniper | goPaint | ThunderNoPhysics"]
        end

        subgraph MySQL ["MySQL Host (mia-241005.bloom.host:3306)"]
            DB_LP[("s114753_luckperms")]
            DB_Sonar[("s114753_sonar")]
            DB_FG[("s114753_floodgate")]
        end
    end

    JavaClient -->|"TCP :25565"| Proxy
    BedrockClient -->|"UDP :19132 (NetherNet/RakNet)"| Proxy
    VoiceClient -->|"UDP :24454"| Survival
    VoiceClient -.->|"UDP :24455"| Pruebas
    Browser -->|"TCP :8904 (Plan Webserver)"| Survival

    Proxy -->|"1. No-Premium Login"| Auth
    Proxy -->|"2. Premium/Bedrock Auto-Login o Post-Auth"| Lobby
    Proxy -->|"3. Cola ajQueue / Transfer"| Survival
    Proxy -.->|"Send / Transfer Admin"| Pruebas
    Proxy -.->|"Send / Transfer Builders"| Building

    Proxy -->|"JDBC MySQL"| DB_LP
    Proxy -->|"JDBC MySQL"| DB_Sonar
    Lobby -->|"JDBC MySQL"| DB_LP
    Survival -->|"JDBC MySQL"| DB_LP
    Pruebas -->|"JDBC MySQL"| DB_LP

    Proxy <-->|"REST Polling"| TebexAPI
    Survival <-->|"REST Polling"| TebexAPI
    Fabio <-->|"WSS Gateway v10 / HTTPS"| DiscordAPI
```

### Explicación técnica de la topología y flujo de red
1. **Ingreso y Enrutamiento (`Proxy 5db0bd79`):**
   - Escucha en `:25565` (Java TCP) y `:19132` (Bedrock UDP vía `Geyser-Velocity`).
   - El flujo real de conexión (**VERIFICADO** en `/logs/latest.log` del Proxy) distingue tres tipos de usuarios mediante `nLogin` y `Floodgate`:
     - **Jugadores Java Premium:** `nLogin` verifica su sesión con Mojang, realiza auto-login y los conecta directamente a `lobby`.
     - **Jugadores Bedrock (`.Nick`):** `Geyser` + `Floodgate` los autentica y `nLogin` realiza auto-login (`logged in automatically (Bedrock account)`), enviándolos directamente a `lobby`.
     - **Jugadores Java No-Premium (Cracked):** Son enviados inicialmente a `auth` (`:25564`), introducen su contraseña (`/login`), `nLogin` valida la credencial y los transfiere a `lobby` (`:25567`).
   - Desde `lobby`, los jugadores ingresan a `survival` (`:25563`) a través de `ajQueue` o selectores de menú.
2. **Comunicación Inter-Servidor y Bases de Datos:**
   - **Forwarding:** Velocity utiliza `player-info-forwarding-mode = "MODERN"` con un secreto compartido de 12 bytes (`forwarding.secret`). Se ha **VERIFICADO** criptográficamente (comparación de hashes SHA-256: `49-12-1A-2C...`) que los 5 servidores backend poseen exactamente el mismo secreto en `config/paper-global.yml`.
   - **Ausencia de Redis / Broker de Mensajería:** **VERIFICADO** que no existe ninguna instancia de Redis, RabbitMQ ni NATS activa. `LuckPerms` utiliza `messaging-service: sql` (o `auto` sobre MySQL `s114753_luckperms`) para propagar cambios de permisos.
   - **Aislamiento de `nLogin`:** A pesar de que la documentación teórica en la wiki mencionaba MariaDB/MySQL, la inspección del archivo real `/plugins/nlogin/config.yml` en `Proxy` (**VERIFICADO**) revela que **`nLogin` está configurado con `type: SQLite`** local en el contenedor del Proxy.
   - **Desconexión Bot-Minecraft:** El bot de Discord `Fabio` en Vultam **no tiene conexión técnica directa** (ni SQL, ni RCON, ni HTTP/WebSocket) con los servidores de Minecraft en Bloom.host. Opera como una isla independiente conectada únicamente a la API de Discord.

---

## 4. Inventario de plugins

### B1.1 Plugins en Proxy Velocity (`5db0bd79`)

| Plugin | Versión | Tipo | Estado | Base de Datos / Servicios | Función y Observaciones Verificadas |
|---|---|---|---|---|---|
| `Geyser-Velocity (1).jar` | 2.9.x (50.1 MB) | Externo | Activo | N/A | Puente de protocolo Bedrock (UDP `:19132`) a Java. |
| `floodgate-velocity (1).jar` | 2.2.x | Externo | Activo | Local / Keys | Autenticación Xbox Live para usuarios Bedrock sin cuenta Java. |
| `nLogin-2.0.25.jar` | 2.0.25 | Externo | Activo | **SQLite** (`/plugins/nlogin/`) | Gestor de autenticación, sesiones y ruteo hacia `auth`. |
| `SonarLoader.jar` | 2.x | Externo | Activo | MySQL (`s114753_sonar`) | Antibot de capa 7 (verificación física/paquetes en ingreso). |
| `v4Guard-connector-velocity-3.2.0.jar` | 3.2.0 | Externo | Activo | `secret.key` | Conector anti-VPN / seguridad de proxy. |
| `ajQueue-2.9.1.jar` | 2.9.1 | Externo | Activo | Config local | Sistema de colas de entrada hacia `survival` (`wait-time: 5.0s`). |
| `LuckPerms-Velocity-5.5.20.jar` | 5.5.20 | Externo | Activo | MySQL (`s114753_luckperms`) | Permisos a nivel de proxy. |
| `SkinsRestorer.jar` | 15.x | Externo | Activo | Archivo local (`FILE`) | Restauración de skins en red offline (`online-mode = false`). |
| `minimotd-velocity-2.2.4.jar` | 2.2.4 | Externo | Activo | Config local | Formateo MiniMessage del MOTD en lista de servidores. |
| `Maintenance-Velocity-4.3.0.jar` | 4.3.0 | Externo | Activo | Config local | Modo mantenimiento global o por sub-servidor. |
| `tebex-velocity-2.2.1.jar` | 2.2.1 | Externo | Activo | API HTTPS Tebex | Ejecución de compras de tienda web a nivel de proxy. |
| `MySQL-And-Configurate-For-Velocity-3.0.0-RELEASE.jar` | 3.0.0 | Externo | Activo | Librería | Dependencia de drivers SQL y configuración para Velocity. |
| *Desactivados (`.dis`)* | Varios | Externo | Inactivo | N/A | `GeyserExtras-Velocity.dis`, `staffsuite-proxy-velocity-1.4.2.dis`, `nAntiBot.dis`, `PAFInstallOnBungeeCordAndLobbyServers.dis`, `Sonar-Velocity.dis`. |

### B1.2 Plugins en Servidores Auxiliares (`Auth`, `Lobby`, `Building`)

* **Auth (`2147fa66` — 7 activos):** `nLogin-10.4.27.jar` (conector backend ACK), `multiverse-core-5.3.4.jar`, `VoidGen-2.2.1 (1).jar`, `floodgate-spigot (2).jar`, `SkinsRestorer (2).jar`, `ViaVersion-5.12.2.jar`, `ViaBackwards-5.12.2.jar`. *(Nota: corre en Paper 1.21.10, una versión menor por detrás del resto de la red).*
* **Lobby (`64d5226d` — 20 activos / 11 `.dis`):** `DeluxeHub-3.7.0.jar`, `CommandPanels (1).jar`, `ConditionalEvents-4.72.1.jar`, `LuckPerms-Bukkit-5.5.20.jar`, `VaultUnlocked-2.17.0.jar`, `Citizens (1).jar`, `FancyHolograms-2.9.1.jar`, `FastAsyncWorldEdit-Paper-2.15.0.jar`, `multiverse-core-5.3.4.jar`, `VoidGen-2.2.1 (1).jar`, `VoidSpawn.jar`, `worldguard-bukkit-7.0.15.jar`, `packetevents-spigot-2.13.0.jar`, `ItemEdit-3.7.7.jar`, `SkinsRestorer (2).jar`, `ViaVersion-5.12.2.jar`, `ViaBackwards-5.12.2.jar`, `PlaceholderAPI-2.11.7.jar`, `HeadDatabase-4.22.0.jar`, `TAB v5.3.2.jar`, `ChatManager-1.21.5-0e26c74.jar`. *(Conflicto potencial: `Citizens` y `FancyHolograms` activos simultáneamente; `TAB 5.3.2` y `PAPI 2.11.7` desactualizados respecto a Survival).*
* **Building (`fbdd8dad` — 8 activos):** `FastAsyncWorldEdit-Paper-2.15.0.jar`, `voxelsniper-8.14.0-spigot (1).jar`, `goPaintAdvanced-1.8.2-all.jar`, `EssentialsX-2.22.1-dev+12-776f709.jar`, `multiverse-core-5.7.0.jar`, `VoidGen-2.3.4.jar`, `ViaVersion-5.12.2.jar`, y el plugin propietario **`ThunderNoPhysics-1.0.0.jar`**.

### B1.3 Inventario consolidado de Plugins Personalizados (Propietarios / A Medida)

Se han identificado **28 plugins personalizados o exclusivos** sumando el repositorio Git `ThunderPlugins`, el laboratorio local `creator/lab/` y las instancias `Survival` (`575c7473`) y `Pruebas` (`274758bd`):

| # | Plugin | Versión | Autor en `plugin.yml` | Código Fuente Accesible | Instalado en Survival (`575c7473`) | Instalado en Pruebas (`274758bd`) | Instalado en Building (`fbdd8dad`) | Persistencia | Dependencias (`depend` / `softdepend`) |
|---|---|---|---|---|---|---|---|---|---|
| 1 | **ThunderCosmetics** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No (Usa `AlonsoTags`+`ChatColor2`+`FancyGlow`) | **Activo** | No | SQLite (`cosmetics.db`) + YAML | Soft: `PlaceholderAPI`, `TAB`, `Vault` |
| 2 | **ThunderBosses** | `1.0.0` | ThunderStudios | **SÍ** (`creator/lab/`) | No | **Activo** | No | SQLite (`bosses.db`) + YAML | Dep: `ThunderCinematics`; Soft: `FancyHolograms`, `MythicMobs`, `PlaceholderAPI` |
| 3 | **ThunderCinematics** | `1.0.0` | ThunderStudios | **SÍ** (`creator/lab/`) | No | **Activo** | No | Memoria (`PlayerStateBackup`) | Ninguna |
| 4 | **ThunderHomes** | `1.0.0` | Sr Ramos & ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | **Activo** | No | Delega en `EssentialsX` | Dep: `Essentials`; Soft: `LuckPerms` |
| 5 | **ThunderKoth** | `1.0.0` | ThunderStudios | **SÍ** (`creator/lab/`) | No (Usa `UltimateKoth`) | **Activo** | No | YAML (`config.yml`) | Soft: `FancyHolograms`, `FancyNpcs` |
| 6 | **ThunderMounts** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | **Activo** | No | YAML (`mounts_data.yml`) | Ninguna |
| 7 | **ThunderNoPhysics** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | **Activo** | **Activo** | YAML (`config.yml`) | Ninguna |
| 8 | **ThunderPets** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | Inactivo (`.dis`, absorbido por `ThunderCosmetics`) | No | YAML (`config.yml`) | Ninguna |
| 9 | **ThunderRanks** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No (Usa `RankUp-1.0`) | **Activo** | No | YAML (`data.yml`) | Soft: `Vault`, `ThunderCrops` |
| 10 | **ThunderCrops** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | **Activo** | No | YAML (`config.yml`) | Ninguna |
| 11 | **CrateEffects** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | **Activo** | No | YAML (`config.yml`) | Dep: `ExcellentCrates` (y usa API `FancyHolograms`) |
| 12 | **FancyAnimations** | `1.0.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | **Activo** | No | YAML (`config.yml`) | Dep: `FancyNpcs`; Soft: `packetevents`, `floodgate` |
| 13 | **HeadAnimator** | `1.0.0` / `1.2.0` | ThunderStudios | **SÍ** (`ThunderPlugins` & `lab`) | No | Inactivo (`.dis`) | No | YAML (`config.yml`) | Dep: `packetevents` |
| 14 | **ThunderShields** | `1.1.0-PAPER` | ThunderStudios | Parcial (Decompilado/Binario local) | **Activo** | **Activo** | No | N/A (Stateless / PDC) | Soft: `ExecutableItems`, `SCore`, `WorldGuard` |
| 15 | **ThunderCurrencys** | `1.0` | Relevate | Binario local (`creator/lab/`) | **Activo** | **Activo** (+1 copia en raíz) | No | SQLite (`DatabaseManager`) | Soft: `PlaceholderAPI`, `ShopGUIPlus` |
| 16 | **EnderChestPlus** | `1.0` | Custom | **NO** (Solo JAR remoto 4.75 MB) | **Activo** (+1 `.dis` de 18.2 MB) | Inactivo (`.dis`) | No | SQLite / YAML (Shaded driver) | `PvPManager` / `Vault` |
| 17 | **RankUp** | `1.0` | Custom | **NO** (Solo JAR remoto 18.2 MB) | **Activo** | **Activo** | No | SQL / YAML (Fat JAR) | `Vault`, `PlaceholderAPI`, `LuckPerms` |
| 18 | **ValyrTutorial** | `3.0` | Custom | **NO** (Solo JAR remoto 80 KB) | **Activo** (+ `v1.0.dis`) | Inactivo (`.dis`) | No | YAML | `Floodgate` |
| 19 | **ProtectionMenu** | `1.0` | Custom | **NO** (Solo JAR remoto 61 KB) | **Activo** (+ `.dis`) | Inactivo (`.dis`) | No | N/A (GUI Wrapper) | `ProtectionStones` |
| 20 | **LootChests** | `1.11` | Custom | **NO** (Solo JAR remoto 49 KB) | **Activo** | **Activo** | No | YAML (`chests.yml`) | Ninguna |
| 21 | **Hider** | `1.0` | Custom | **NO** (Solo JAR remoto 13 KB) | **Activo** | **Activo** | No | YAML | Ninguna |
| 22 | **ThunderWen** | `1.0` | Custom | **NO** (Solo JAR remoto) | En raíz (`/ThunderWen-1.0.jar`, 29 KB, no cargado) | **Activo** (`157 KB`) | No | Desconocido | `MythicMobs` / Warden skills |
| 23 | **ThunderSpawners** | `1.0` | Custom | **NO** (Solo JAR remoto 4.77 MB) | No | **Activo** | No | SQLite / YAML | Economía / Spawners |
| 24 | **ThunderShop** | `1.0` | Custom | **NO** (Solo JAR remoto 146 KB) | No | **Activo** | No | YAML / SQLite | `Vault` |
| 25 | **ValyrPlugin** | `1.0.0` | Custom | **NO** (Solo JAR remoto 21 KB) | No | **Activo** | No | YAML | Ninguna |
| 26 | **ThunderMines** | `1.9` | Custom | **NO** (Solo `.dis` remoto 42 KB) | Inactivo (`.dis`) | No | No | YAML | Reemplazado por `CataMines` |
| 27 | **ThunderNightmares** | `1.0` | Custom | **NO** (Solo `.dis` remoto 36 KB) | No | Inactivo (`.dis`) | No | YAML | Evento Halloween |
| 28 | **RewardCrates / SniperNPC / PlayerSettings** | `1.0` | Custom | **NO** (Solo `.dis` en Pruebas) | No | Inactivos (`.dis`) | No | YAML | Prototipos antiguos desactivados |

### B1.4 Plugins Externos en `Survival` (`575c7473`) y `Pruebas` (`274758bd`)

En `Survival` hay actualmente **72 archivos `.jar` activos** y **22 archivos `.dis`** (frente a los 74 activos documentados en agosto de 2026: **`EasyCommandBlocker-1.18.1.dis`**, **`PlayerPoints-3.3.4.dis`** y **`MythicLib-dist-1.7.1.dis`** han sido desactivados, mientras que se añadieron **`ThunderShields-1.1.0-PAPER.jar`** y **`ThunderCurrencys-1.0.jar`**).

| Categoría | Plugins Externos Activos en Survival (`575c7473`) | Persistencia Verificada | Conflictos / Observaciones |
|---|---|---|---|
| **Core, Permisos & Mundos** | `LuckPerms-Bukkit-5.5.42`, `Vault`, `PlaceholderAPI-2.12.2`, `EssentialsX-2.21.2`, `EssentialsXSpawn-2.21.2`, `multiverse-core-5.5.2`, `VoidGen-2.3.4`, `VoidSpawn`, `FastAsyncWorldEdit-Paper-2.15.0` | `LuckPerms` en **MySQL** (`s114753_luckperms`); `EssentialsX` en archivos JSON/YAML por UUID (`userdata/`). | `Pruebas` usa `EssentialsX 2.22.1-dev`, `Multiverse 5.7.0` y `PAPI 2.12.3` (divergencia de versiones entre staging y producción). |
| **Red, Crossplay & Paquetes** | `ViaVersion-5.12.2`, `floodgate-spigot (2)`, `SkinsRestorer`, `packetevents-spigot-2.13.0`, `voicechat-bukkit-2.6.21`, `Advanced-Portals-Spigot-2.7.1` | Archivos locales. | `Simple Voice Chat` usa UDP `:24454` en Survival y `:24455` en Pruebas. |
| **Economía & Tiendas** | `ShopGUIPlus-1.113.0`, `ShopGUIPlus-SellGUI-1.1.8-all`, `QuickShop-Hikari-6.2.0.11`, `ZelAuction-1.4-rc.1`, `Jobs5.2.6.6`, `ExcellentCrates-6.6.1`, `Shopkeepers-2.26.1 (1)`, `DeluxeCoinflip-2.11.2`, `GambleBarPro-2.2.0`, `AxAFKZone-1.10.1`, `DailyRewardsPlus-1.4.8`, `tebex-bukkit-2.4.2-19b0f2a` | **Todos en SQLite / H2 / YAML local** (`Jobs` verificado `method: sqlite`, `ShopGUIPlus` `database.db`, `QuickShop` H2/SQLite). | `PlayerPoints-3.3.4.dis` fue desactivado y reemplazado por `ThunderCurrencys-1.0.jar`. En `Pruebas` queda un archivo huérfano `/plugins/playerpoints.db` de **147.5 MB**. |
| **RPG, Combate & Minas** | `MythicMobs-5.11.2`, `ExecutableItems_Prem-7.26.5.17`, `SCore-5.26.5.17`, `ItemEdit-3.7.8`, `ExcellentEnchants-5.4.1`, `CataMines-2.5.11 (1)`, `BetterRTP-3.6.13`, `UltimateKoth-2.25.2`, `PvPManager-4.1.68`, `SilkSpawners_v2`, `PlayerKits2-1.22.2`, `GSit-3.4.2`, `Elevator`, `PetNameFix-1.0.5` | Archivos YAML / SQLite local (`SCore`). | En `Pruebas`, `UltimateKoth` está `.dis` porque se está probando su reemplazo propio (`ThunderKoth-1.0.0.jar`). `SilkSpawners_v2` carece de mob stacking. |
| **GUI, Hologramas, NPCs & Tops** | `DeluxeMenus-1.14.1-Release (1)`, `FancyNpcs-2.9.2.349`, `FancyHolograms-2.9.1`, `TAB v5.5.0 (1)`, `topper-spigot-plugin-4.7.0-shaded`, `CMILib1.5.9.9 (1)`, `nightcore-2.14.0`, `item-nbt-api-plugin-2.15.7 (1)` | YAML local. | En `Survival`, `CommandPanels.dis` ya fue desactivado (corrigiendo la duplicidad histórica con `DeluxeMenus`), pero en `Pruebas` y `Lobby` `CommandPanels.jar` sigue activo. |
| **Protección, Logs & Moderación** | `worldguard-bukkit-7.0.15`, `WorldGuardExtraFlags`, `ProtectionStones-2.10.6`, `CoreProtect-CE-24.0`, `InventoryRollbackPlus-1.8.3`, `LiteBans`, `Insights-6.20.2` | `CoreProtect` (`use-mysql: false` -> SQLite local); `LiteBans` (`driver: H2` local). | **Hallazgo importante:** `LiteBans` está usando `driver: H2` local en `Survival`, por lo que las sanciones no están centralizadas con el Proxy a nivel de base de datos. |
| **Chat, Social & Analítica** | `zelchat-2.0.0-pre-18`, `ZelTeams-3.3.4`, `PlayerWarps 7.10.0`, `AlonsoTagsPro-v2.3-BETA-PRO (1)`, `ChatColor2-1.15.1`, `FancyGlow-2.10.3`, `ChatGames-v1.2.1`, `Plan-5.8-build-3579` | `Plan` en **SQLite** (`plugins/Plan/database.db`). | En `Pruebas`, `AlonsoTagsPro`, `ChatColor2` y `FancyGlow` ya están `.dis` y reemplazados por el plugin unificado **`ThunderCosmetics-1.0.0.jar`**. |

---

## 5. Evaluación de calidad del código

### B2. Análisis profundo de los plugins personalizados con código fuente

Todos los proyectos inspeccionados en `ThunderPlugins/plugins/` y `ThunderCerebro/creator/lab/` comparten las siguientes características base (**VERIFICADO**):
- **Lenguaje y JDK:** Java 21 (uso de *text blocks* `"""`, *pattern matching* `instanceof`, `switch` expressions y records).
- **Sistema de construcción:** **Ninguno (0/5)**. No existe `pom.xml` ni `build.gradle`. Se compilan manualmente invocando `javac` contra los JARs de `creator/lab/libs/` (`paper-api.jar`, `paper-server.jar`, `adventure-api.jar`, `worldguard-bukkit-7.0.15.jar`, `FastAsyncWorldEdit-Paper-2.15.0.jar`).
- **Testing automatizado:** **Inexistente (0 tests)**. No hay carpeta `src/test/` en ningún plugin.
- **Separación de capas:** **Acoplamiento fuerte con Bukkit/Paper API**. Los modelos y gestores (`Manager`) importan y manipulan directamente `org.bukkit.entity.Player`, `Location`, `World`, `ItemStack` y `Bukkit.dispatchCommand`. Menos del 15% del código (cálculos trigonométricos en `CameraPath`, estructuras POJO como `WeeklyPlayerStats` o `HorseStyle`) puede probarse unitariamente sin un mock de servidor (MockBukkit) o refactorización previa.

#### Evaluación individualizada de los plugins principales:

1. **`ThunderBosses` (19 clases Java — Gestión de Jefes, Temporadas, DPS, Buzón y Tops):**
   - **Arquitectura:** Modular (`command`, `config`, `database`, `gui`, `hologram`, `hook`, `listener`, `manager`, `model`). Conecta con `ThunderCinematics`, `FancyHolograms`, `MythicMobs` y `PlaceholderAPI`.
   - **Persistencia:** SQLite (`bosses.db`) mediante `java.sql.DriverManager` con una **única conexión persistente (`Connection connection`)** sincronizada con `synchronized (lock)`.
   - **Riesgos críticos de rendimiento y concurrencia (VERIFICADO en código):**
     - En `LeaderboardHologramManager.java:41-48`, una tarea **síncrona** (`runTaskTimer` cada 10 ticks = 0.5s) ejecuta `plugin.getDatabaseManager().getTopKills(...)` o `getTopDamage(...)` para cada jefe directamente en el **Main Server Thread**.
     - En `ThunderBossesExpansion.java:47-70`, cada vez que un holograma o GUI solicita el placeholder `%thunderbosses_my_top_kills_<boss>%`, se ejecutan **2 consultas SQL `SELECT` con subconsultas `COUNT(*)` sin caché en memoria**, bloqueando el hilo desde el que se invoque (y compitiendo por el mismo `synchronized (lock)` de SQLite).
     - En `DamageTracker.java:84-105`, al morir el jefe (`EntityDeathEvent` en el hilo principal), itera sobre **todos los atacantes** y ejecuta secuencialmente en el hilo principal un `INSERT ... ON CONFLICT` en SQLite y otro `INSERT` en `player_mailbox` por cada jugador sin usar transacciones por lotes (`executeBatch`) ni hilos asíncronos.

2. **`ThunderCosmetics` (20 clases Java — Core Unificado de Tags, ChatColor, Glow y Mascotas):**
   - **Arquitectura:** Es el plugin mejor estructurado del repositorio. Reemplaza 4 plugins externos (`AlonsoTagsPro`, `ChatColor2`, `FancyGlow`, `ThunderPets`) manteniendo compatibilidad hacia atrás con placeholders `%alonsotags_tag%` y comandos puente.
   - **Persistencia y Concurrencia:** Usa SQLite (`cosmetics.db`) con `CompletableFuture.supplyAsync` / `runAsync` en `DatabaseManager.java:53-81` y caché en memoria (`ConcurrentHashMap`) con flag `dirty`.
   - **Deficiencia técnica detectada:** Comparte una única instancia `this.connection` entre hilos del `ForkJoinPool.commonPool()` sin usar un pool de conexiones (como HikariCP) y sin sincronizar la ejecución de los `PreparedStatement` dentro de `loadPlayerAsync`, lo que bajo conexiones simultáneas puede lanzar `SQLITE_BUSY` o condiciones de carrera en el driver JDBC.

3. **`ThunderCinematics` (12 clases Java — Motor de Cámara y Cinemáticas):**
   - **Arquitectura:** Expone `CinematicAPI` para otros plugins. Calcula trayectorias interpoladas (`OrbitCameraPath`, `DollyCameraPath`) y controla jugadores cambiándolos a `GameMode.SPECTATOR`.
   - **Seguridad de estado:** Incluye `PlayerStateBackup.java` en memoria que restaura inventario/modo en `PlayerQuitEvent`, `PlayerDeathEvent` y `onDisable`.
   - **Riesgo de fallo:** El backup de estado reside **únicamente en memoria RAM**. Si el servidor sufre un `SIGSEGV` o muerte súbita del contenedor (`kill -9` / Watchdog crash) a mitad de una cinemática de 5 segundos, el jugador quedará persistido en el disco del mundo en modo `SPECTATOR` en las coordenadas de la cámara al reiniciar el servidor.

4. **`ThunderRanks` (14 clases Java) y `ThunderMounts` (9 clases Java):**
   - **Riesgo grave de I/O bloqueante en hilo principal:** En `PlayerDataManager.java:51-65`, cada vez que un jugador sube de sub-etapa o rango (`processRankup`), el método `saveData()` vuelca toda la caché de jugadores a un único archivo YAML (`data.yml`) y ejecuta `dataConfig.save(dataFile)` de forma **síncrona en el hilo principal**. Además, en `unloadPlayer()` (línea 92), limpia el BossBar pero **no elimina el objeto del `HashMap cache`**, por lo que `cache` crece indefinidamente con cada jugador histórico que entra al servidor.
   - En `MountManager.java:214-252`, corre un `runTaskTimer` cada 20 ticks que clona el mapa `activeMounts` y envía ActionBars a los jinetes. Al igual que en `ThunderRanks`, `playerData` (`HashMap`) nunca desaloja a los jugadores desconectados.

5. **`ThunderHomes` (11 clases Java):**
   - **Arquitectura:** Interfaz animada de 28 hogares conectada a la API interna de `EssentialsX` (`com.earth2me.essentials.User`).
   - **Observación de diseño:** En `HomeManager.java:150-160`, las acciones de teletransporte, creación y borrado se ejecutan mediante `player.performCommand("home " + homeName)` / `"sethome "` / `"delhome "`. Aunque `ChatInputListener` valida estrictamente el nombre con la expresión regular `^[a-zA-Z0-9_]{1,16}$` (evitando inyección de comandos), delegar en `performCommand` acopla el flujo a que ningún plugin de chat/comandos intercepte o bloquee `/sethome` o `/delhome`.

6. **`FancyAnimations` (9 clases), `HeadAnimator` (5 clases) y `CrateEffects` (14 clases):**
   - **Uso intensivo de ticks y paquetes:** `FancyAnimations` y `HeadAnimator` ejecutan tareas **cada 1 tick (20 veces por segundo)**.
   - En `AnimationEngine.java:117`, por **cada NPC registrado** en `FancyNpcs`, itera sobre **`Bukkit.getOnlinePlayers()`** en cada tick y realiza cálculos de distancia y *RayTracing AABB* (`box.rayTrace`). Con 30 NPCs y 100 jugadores online, esto supone $30 \times 100 \times 20 = 60,000$ iteraciones por segundo en el hilo principal en lugar de consultar únicamente jugadores cercanos por chunk (`getNearbyPlayers`) o ejecutar la trigonometría en un hilo asíncrono.

7. **`ThunderCrops` (5 clases), `ThunderNoPhysics` (3 clases), `ThunderKoth` (12 clases) y `ThunderShields` (3 clases):**
   - Micro-plugins específicos bien acotados. `ThunderNoPhysics` cancela eventos de física en $O(1)$ usando un `Set<String>` de mundos. `ThunderCrops` emite un evento propio (`ThunderCropHarvestEvent`) consumido por `ThunderRanks` (buen patrón de desacoplamiento por eventos de Bukkit).

### B3. Calificación de madurez de ingeniería (Escala 0 a 5)

| Categoría | Puntuación | Justificación y Criterios Verificados |
|---|---|---|
| **Tests unitarios** | **0 / 5** | Inexistentes en los plugins Java. (Solo el bot de Discord en Python posee un archivo `test_fabio.py`). |
| **Tests de integración** | **0.5 / 5** | No existen tests automatizados (MockBukkit/Testcontainers). La validación se realiza manualmente pero en un servidor Sandbox dedicado (`Pruebas 274758bd`) con transferencia automatizada vía API. |
| **Compilaciones automatizadas** | **0.5 / 5** | No hay Maven ni Gradle en los proyectos Java; se compila por comandos `javac` manuales o scripts sueltos. |
| **Integración continua (CI/CD)** | **0.5 / 5** | No hay GitHub Actions ni pipelines para Minecraft. (El bot de Discord sí cuenta con un sistema propio de Auto-Deploy con validación `py_compile` y backup automático al subir un ZIP en Discord). |
| **Análisis estático** | **0 / 5** | Sin SpotBugs, Checkstyle, SonarLint ni linters configurados. |
| **Gestión de dependencias** | **1 / 5** | Carpeta plana `creator/lab/libs/` con 10 JARs sin control de versiones ni repositorios Maven. Además, varios plugins antiguos en producción (`RankUp-1.0.jar`, `EnderChestPlus-1.0.dis`) son *Fat JARs* de 18.2 MB con dependencias *shaded* duplicadas. |
| **Versionado** | **1.5 / 5** | Todos los plugins nuevos están fijos en `1.0.0` sin incremento semántico (SemVer) tras múltiples parches en producción/sandbox. |
| **Changelogs** | **3.5 / 5** | Excelente registro cronológico y técnico de cambios en `ThunderCerebro/log.md`, aunque no existen *Git Tags* ni *GitHub Releases* por artefacto. |
| **Revisiones de código** | **1 / 5** | Desarrollo directo sobre rama `main` sin Pull Requests ni revisiones cruzadas automatizadas. |
| **Estrategias de rollback** | **2 / 5** | En servidores Minecraft se renombra manualmente el JAR a `.dis` (lo que ha dejado 34 archivos `.dis` acumulados en `Pruebas` y 22 en `Survival`). En el bot de Discord sí hay rollback automático por ZIP. |
| **Artefactos reproducibles** | **0.5 / 5** | Al no existir `pom.xml`/`build.gradle.kts` ni lockfiles, los `.jar` de `creator/output/plugins/` no pueden reconstruirse de forma determinista en otra máquina limpia. |

---

## 6. Estado de Git, GitBook y DevOps

### C1. Repositorios Git inspeccionados

Se ha verificado la existencia de **dos repositorios Git principales** en la estación de trabajo:

1. **`ThunderPlugins` (`C:\Users\PC\Desktop\ThunderPlugins` -> `github.com/thundermc-plugins/ThunderPlugins.git`):**
   - **Estructura:** Monorepo recién inicializado (3 commits en rama `main`) que agrupa `./plugins/<NombrePlugin>/` (10 plugins propietarios) y `./docs/` (documentación sincronizada con GitBook).
   - **Deficiencias arquitectónicas detectadas (VERIFICADO):**
     - **Falta de código fuente de 18 plugins propios:** Faltan en el monorepo `ThunderBosses`, `ThunderCinematics`, `ThunderKoth` y `ThunderShields` (que están en `ThunderCerebro/creator/lab/`), además de los plugins en producción cuyo código fuente no está en ninguno de los dos repositorios (`EnderChestPlus`, `RankUp`, `ValyrTutorial`, `ThunderCurrencys`, `ProtectionMenu`, `LootChests`, `Hider`, `ThunderWen`, `ThunderSpawners`, `ThunderShop`, `ValyrPlugin`).
     - **Divergencia de código (Split-Brain):** `CrateEffects` tiene modificaciones y archivos nuevos sin commitear en `ThunderPlugins` (`git status` muestra `HalloweenOpening.java` untracked) mientras que se editó paralelamente en `ThunderCerebro/creator/lab/CrateEffects`.
     - **Estructura de carpetas heterogénea:** Unos plugins usan `src/com/...` + `resources/` (`CrateEffects`, `ThunderCrops`, `ThunderHomes`) y otros usan `src/main/java/com/...` + `src/main/resources/` (`ThunderCosmetics`, `FancyAnimations`, `ThunderPets`), mientras que `HeadAnimator` mete `config.yml` y `plugin.yml` directamente dentro de `src/`.
     - **Ausencia de módulo común (`thunder-commons`):** Utilidades repetidas como `TextUtil.java`, `ColorUtil.java` y `DatabaseManager.java` están copiadas y pegadas en cada plugin.

2. **`ThunderCerebro` (`C:\Users\PC\Desktop\ThunderCerebro` -> `github.com/Chief65/ThunderCerebro.git`):**
   - **Estructura:** Repositorio de conocimiento (LLM Wiki en `wiki/`), volcados inmutables (`raw/`), registro de auditoría (`log.md`) y entorno de laboratorio (`creator/lab/` y `creator/output/`).

### C2. Documentación GitBook
- **Configuración verificada:** Archivo `.gitbook.yaml` en la raíz de `ThunderPlugins` apuntando a `root: ./docs`, con índice en `docs/SUMMARY.md`.
- **Alcance actual:** Documenta con buen detalle de usuario/administrador (comandos, permisos y `config.yml`) los 10 plugins incluidos en el monorepo (`ThunderHomes`, `ThunderRanks`, `ThunderMounts`, `ThunderPets`, `ThunderCosmetics`, `ThunderCrops`, `ThunderNoPhysics`, `CrateEffects`, `FancyAnimations`, `HeadAnimator`).
- **Documentación faltante para mantenimiento profesional:**
  - Documentación de los otros 18 plugins personalizados (especialmente `ThunderBosses`, `ThunderCinematics`, `ThunderKoth`, `ThunderShields` y los plugins activos en `Survival`).
  - Documentación de **esquemas de bases de datos** (tablas SQLite/MySQL) y contratos de API entre plugins (`CinematicAPI`, `ThunderCropHarvestEvent`, placeholders PAPI expuestos).
  - Runbooks de arquitectura de red (puertos, Velocity forwarding, configuración de `ULoader` / `UniverseSpigot`) y procedimientos de compilación y despliegue.

### C3. Flujo real de desarrollo (Reconstruido por evidencia)
1. **Ideación y codificación:** Se escribe o edita el código Java directamente en `ThunderCerebro/creator/lab/<Plugin>/` (a veces duplicándolo en `ThunderPlugins/plugins/<Plugin>/`).
2. **Compilación manual:** Se ejecuta `javac` manualmente en PowerShell contra `creator/lab/libs/paper-api.jar` y se empaqueta con `jar cf` en `creator/output/plugins/<Plugin>-1.0.0.jar`.
3. **Despliegue en Sandbox (`Pruebas 274758bd`):** Se sube el `.jar` por SFTP (`MIA-241005.bloom.host:2022`), se envía señal `restart` mediante la Client API de Pterodactyl y, al pasar a `running`, se lanza `send Dragonmil65 pruebas` en el Proxy Velocity (`5db0bd79`).
4. **Validación manual in-game:** El Sr Ramos prueba visualmente el comportamiento en el servidor de pruebas.
5. **Promoción a Producción (`Survival 575c7473`):** Subida manual por SFTP previa confirmación explícita, renombrando versiones anteriores a `.dis`.

---

## 7. Rendimiento y observabilidad

### D1. Disponibilidad actual de métricas y registros

| Métrica / Dato | Estado Actual | Fuente Verificada | Cómo puede obtenerse para la Plataforma |
|---|---|---|---|
| **Consumo CPU, RAM, Disco, Red y Uptime del contenedor** | **Ya se recopila en tiempo real** | API Pterodactyl (`GET /api/client/servers/{id}/resources`) | Polling HTTP directo cada 5-15s con la Client API Key existente (sin tocar el servidor MC). |
| **TPS, MSPT (Media y P95), Entidades y Chunks cargados** | **Ya se recopila (cada 1 min)** | Plugin `Plan` (`plugins/Plan/database.db` -> tabla `plan_tps`) en `Survival` | Mediante la API HTTP de `Plan` (`:8904`), lectura de `database.db`, o agente de telemetría ligero en Paper. |
| **Perfiles de CPU a nivel de método Java y GC (Heap Summary)** | **Bajo demanda (Spark)** | Spark integrado en Paper/UniverseSpigot (`spark_activity.json`, archivos `.sparkprofile`) | Invocación de `/spark profiler` / `/spark healthreport` vía API de consola o exportación de perfiles. |
| **Thread Dumps por congelamiento (Watchdog) y Crashes nativos** | **En archivos de log** | `/logs/latest.log` y `/hs_err_pid1.log` en `Survival` | Ingesta de logs vía API de Pterodactyl (`/files/contents`) o WebSocket del panel. |
| **Consultas lentas SQL y latencia de operaciones de plugins** | **No se recopila** | N/A | Requiere instrumentar los plugins propios (wrappers de medición en `DatabaseManager` y listeners). |

### D2. Incidentes reales verificados y cuellos de botella estáticos

#### Incidentes reales ocurridos en Producción (`Survival 575c7473`) — **VERIFICADOS**:
1. **Crash Nativo de la JVM (`SIGSEGV` en `libjvm.so` + `libasyncProfiler.so`):**
   - **Evidencia:** Archivo `/hs_err_pid1.log` en la raíz de `Survival` (29 de septiembre de 2026).
   - **Causa técnica:** El hilo `HttpClient-8-SelectorManager` recibió una señal de muestreo de `spark` (`WallClock::signalHandler` -> `AsyncGetCallTrace` -> `Method::validate_bci_from_bcp`) que provocó una violación de segmento (`SEGV_MAPERR`). Es un bug conocido de `AsyncGetCallTrace` en OpenJDK cuando el profiler nativo de Spark muestrea ciertos estados JIT en hilos de I/O.
2. **Watchdog Hang de 10 segundos por colisiones $O(N^2)$ en mundo `Dungeons`:**
   - **Evidencia:** `log.md:194-207` y `creator/output/universespigot.yml`.
   - **Causa técnica:** Acumulación masiva de arañas de `MythicMobs` en `Dungeons` (las arañas trepadoras ignoran `maxEntityCramming` en Vanilla), colapsando el hilo principal en `LivingEntity.pushEntities`. *(El parche `behavior.onlyPlayersPushEntities: true` en `universespigot.yml` está preparado en local y pendiente de despliegue en Survival).*
3. **Degradación de MSPT (13ms -> 33ms) por macro-granjas sin Mob Stacking:**
   - **Evidencia:** `wiki/synthesis/optimizacion-granjas-survival.md`.
   - **Causa técnica:** Uso de `SilkSpawners_v2` sin apilado de entidades + `player-idle-timeout=0` en `server.properties` (41% del tiempo de juego en Survival es AFK manteniendo granjas encendidas). *(Nota: en `Pruebas` se observa que se probó `SmartSpawner-1.6.6.dis` y actualmente está activo `ThunderSpawners-1.0.jar`).*

#### Posibles cuellos de botella en plugins propios (Análisis Estático — Indicios en código):

| Hallazgo en Código | Plugin / Archivo | Impacto Potencial | Dificultad de Corrección |
|---|---|---|---|
| **Consultas SQLite síncronas cada 10 ticks (0.5s) en el hilo principal** | `ThunderBosses` (`LeaderboardHologramManager.java:41`, `ThunderBossesExpansion.java:49`) | **ALTO** (Micro-stuttering constante en MSPT y bloqueo del hilo principal si el disco NVMe tiene contención o la tabla crece). | **Baja** (Cachear el Top 10 y los rankings en un `ConcurrentHashMap` en memoria y actualizarlos asíncronamente cada 5-10s). |
| **Bucle de `INSERT` SQLite síncrono por cada participante al morir un Boss** | `ThunderBosses` (`DamageTracker.java:84-105`) | **ALTO** (Con 40 jugadores pegando a un jefe, ejecuta 80 `INSERT` individuales síncronos en el mismo tick de `EntityDeathEvent`, pudiendo causar un lag spike >100ms). | **Baja** (Envolver en `CompletableFuture.runAsync` con una única transacción `conn.setAutoCommit(false)` + `executeBatch()`). |
| **Escritura completa de `data.yml` en hilo principal y fuga de memoria en caché** | `ThunderRanks` (`PlayerDataManager.java:51, 92`) y `ThunderMounts` (`MountManager.java:60`) | **MEDIO-ALTO** (A medida que miles de UUIDs se acumulan en `data.yml`, `dataConfig.save()` en el hilo principal al subir de rango bloqueará el tick; el `HashMap` nunca libera desconectados). | **Media** (Migrar a SQLite asíncrono o guardar por jugador asíncronamente, y hacer `cache.remove(uuid)` en `PlayerQuitEvent`). |
| **Iteración $O(N \times M)$ y RayTracing por cada tick (20 Hz) en el hilo principal** | `FancyAnimations` (`AnimationEngine.java:117, 285`) | **MEDIO** (Escala linealmente con `NPCs × Jugadores Online` cada 50ms). | **Media** (Reducir frecuencia de chequeo de hover a cada 3-4 ticks y filtrar jugadores por distancia antes de iterar). |
| **Conexión JDBC SQLite única compartida entre hilos asíncronos sin pool** | `ThunderCosmetics` (`DatabaseManager.java:35, 53`) | **MEDIO** (Riesgo de `SQLITE_BUSY` o excepción concurrente cuando entran/salen varios jugadores en el mismo instante). | **Baja** (Sincronizar el acceso al `Connection` o usar un pool single-writer / WAL mode `PRAGMA journal_mode=WAL;`). |

### D3. Preparación para observabilidad
- **Qué puede ejecutarse dentro del hosting (Bloom.host):**
  - Un **agente ligero en formato plugin** (en Velocity y Paper/UniverseSpigot) que recolecte métricas de JVM (Heap, GC pauses vía `ManagementFactory`), MSPT/TPS (API de Paper), conteo de chunks/entidades y tiempos de ejecución de eventos/SQL de los plugins propios.
  - Exposición de un endpoint `/metrics` (formato Prometheus) en uno de los puertos adicionales libres de Pterodactyl (hay hasta 10 allocations disponibles por servidor) o envío *push* saliente por HTTPS.
- **Qué requiere infraestructura externa:**
  - La base de datos de series temporales (**Prometheus / VictoriaMetrics**), el agregador de logs (**Loki**), la base de datos analítica (**PostgreSQL**) y los paneles de visualización y alertas (**Grafana**) **NO deben ejecutarse dentro de los contenedores de Bloom.host** (no hay soporte para Docker arbitrario ni recursos de RAM sobrantes). Deben alojarse en un VPS externo o servidor local del equipo de ingeniería.

---

## 8. Simulación y laboratorio de testing

### E1. Evaluación de viabilidad por categoría

| Categoría de Prueba | Viabilidad | Necesidad de Servidor Real | Ejecución Fuera del Hosting | Herramientas Aprovechables | Requisitos, Recursos Estimados y Limitaciones |
|---|---|---|---|---|---|
| **1. Pruebas unitarias sin Minecraft** | **Alta (tras migrar a Gradle/Maven)** | No | **Sí** (Local / GitHub Actions) | **JUnit 5 + Mockito** | Requiere añadir `build.gradle.kts` y desacoplar lógica pura (fórmulas de economía, curvas de XP de `ThunderRanks`, sorteos de `CrateEffects`, esquemas SQLite en memoria `jdbc:sqlite::memory:`). Consume <500 MB RAM en CI. |
| **2. Simulación de eventos Bukkit/Paper** | **Media-Alta** | No (Servidor simulado en memoria) | **Sí** (Local / CI) | **MockBukkit (v1.21)** | Permite probar listeners (`InventoryClickEvent`, `BlockBreakEvent`, `EntityDamageByEntityEvent`), comandos y permisos sin levantar un servidor real. **Limitación:** No simula paquetes NMS ni `PacketEvents` (`HeadAnimator`, `FancyAnimations`). |
| **3. Pruebas de integración en Paper/Purpur** | **Alta** | Sí (Contenedor efímero o `Pruebas 274758bd`) | **Sí** (Docker local/CI) o en **Pruebas (`274758bd`)** | **Testcontainers** o instancia `Pruebas` vía Pterodactyl API | Ya existe `Pruebas` (`274758bd`, 2 GB RAM) conectado a la Client API. Para pruebas limpias y repetibles en CI, levantar un contenedor Docker `itzg/minecraft-server` (Paper 1.21.11, ~2-3 GB RAM) con los JARs compilados y verificar logs de arranque (`Done (...)! For help, type "help"`) sin excepciones `SEVERE`. |
| **4. Generación de jugadores simulados (Bots)** | **Media** | Sí (Servidor de laboratorio aislado) | **Sí** (Recomendado fuera de Bloom.host) | **Mineflayer** (Node.js) / **SoulFire** (Java) | **Riesgo crítico en hosting:** Conectar 50-100 bots a través de internet hacia Bloom.host activará las protecciones anti-DDoS de Cosmic Guard/Cloudflare, además de `Sonar` y `v4Guard` en el Proxy, pudiendo causar la suspensión de la cuenta por abuso de red/CPU (los 6 splits comparten los mismos 6 hilos físicos `17..22` que usa `Survival` en producción). **Recomendación:** Ejecutar el servidor de carga y el enjambre de bots en local (el PC del Sr Ramos o un VPS de testing) con `online-mode=false`. |
| **5. Simulación de operaciones de plugins** | **Alta** | Sí (MockBukkit o Paper Headless) | **Sí** | **JUnit + Arnés de comandos/eventos propio** | Crear un comando de test (solo activo en modo debug) que dispare sintéticamente p. ej. 500 llamadas a `DamageTracker.handleDamage()` + `handleBossDefeat()` o 200 aperturas de cajas y mida el tiempo exacto en microsegundos (`System.nanoTime()`). |
| **6. Benchmarks comparativos entre versiones** | **Alta** | No (JMH) / Sí (Spark en Paper) | **Sí** | **JMH (Java Microbenchmark Harness)** + **Spark** | JMH para métodos críticos (RayTracing de `FancyAnimations`, serialización SQLite, parsers MiniMessage). Spark para comparar el % de MSPT consumido por un plugin entre el commit $A$ y el commit $B$ bajo el mismo escenario sintético. |
| **7. Detección de regresiones de rendimiento** | **Media-Alta** | Parcial | **Sí** | **JMH + Guardas de tiempo en código** | Instrumentar el ejecutor de tareas y DB de los plugins propios para que cualquier operación en el hilo principal que supere **5 ms** emita un `WARN` estructurado con su stacktrace. |
| **8. Aproximación al hardware de producción** | **Media** | Sí | Parcial | Docker `--cpus` y `--cpuset-cpus` | El nodo de producción usa un **AMD Ryzen 9 9950X** (arquitectura Zen 5, altísimo IPC single-thread). Cualquier prueba en una CPU más lenta (o en runners gratuitos de GitHub Actions con Xeon/EPYC antiguos) dará MSPT más altos, pero los **tiempos relativos (% de mejora/regresión)** siguen siendo totalmente válidos si se fija la frecuencia o se calibra un factor de escala. |

### E2. Escenarios de carga representativos para ThunderMC (Basados en plugins verificados)
1. **Escenario 1 — Muerte de World Boss con 50 atacantes (`ThunderBosses` + `ThunderCinematics`):**
   - *Simulación:* 50 entidades/jugadores simulados registran daño en `DamageTracker`; se invoca `BossSummonScene` (100 ticks de partículas y `SPECTATOR` masivo) y luego `handleBossDefeat()`.
   - *Objetivo:* Medir el pico de MSPT en el tick de muerte (actualmente bloqueante por 50 escrituras SQLite + 50 depósitos en buzón) y verificar que ningún jugador quede atrapado en `SPECTATOR` si se desconecta a mitad de cinemática.
2. **Escenario 2 — Lobby/Spawn con 30 NPCs animados y 80 jugadores moviendo la cámara (`FancyAnimations` + `HeadAnimator`):**
   - *Simulación:* 30 instancias de `FancyNpcs` activas mientras 80 jugadores rotan el cursor dentro del radio de 20 bloques y 20 jugadores llevan cascos animados de `HeadAnimator`.
   - *Objetivo:* Medir el impacto de los 2,400 *RayTraces AABB* por tick y la recodificación de paquetes `ENTITY_EQUIPMENT` en Netty.
3. **Escenario 3 — Minería masiva y subida simultánea de rangos (`CataMines` + `ThunderCrops` + `ThunderRanks`):**
   - *Simulación:* Disparo de 200 eventos `BlockBreakEvent` / `ThunderCropHarvestEvent` por segundo actualizando BossBars en `ThunderRanks` y ejecutando 10 `processRankup()` simultáneos.
   - *Objetivo:* Detectar bloqueos de I/O al serializar `data.yml` en el hilo principal y verificar la ausencia de condiciones de carrera (doble cobro en Vault).

### E3. Datos de calibración necesarios
Para calibrar un entorno de laboratorio externo respecto al Ryzen 9 9950X de Bloom.host, bastará con comparar el tiempo de ejecución de un perfil `spark` de referencia en `Pruebas (274758bd)` (en horario valle) frente al mismo perfil en la máquina de laboratorio. **Advertencia arquitectónica:** Dado que `Pruebas (274758bd)` y `Survival (575c7473)` comparten exactamente los mismos 6 hilos físicos (`17,18,19,20,21,22`) en el nodo `MIA-241005`, **nunca debe ejecutarse una prueba de estrés de CPU en `Pruebas` mientras hay jugadores en `Survival`**, ya que robará ciclos de reloj al servidor de producción.

---

## 9. Datos y analítica de jugadores

### F1. Qué datos ya existen vs. qué falta instrumentar

| Categoría Analítica | ¿Ya existe hoy? | Dónde se almacena actualmente | Qué falta implementar para una visión completa |
|---|---|---|---|
| **Actividad (Conexiones, Nuevos/Recurrentes, Sesiones, Concurrencia, Ping, Geolocalización, Client Version)** | **SÍ (En Survival)** | `plugins/Plan/database.db` (`plan_users`, `plan_sessions`, `plan_tps`, `plan_ping`, `plan_version_protocol`, `plan_world_times`) | `Plan` solo está activo en `Survival` (en `Pruebas` está `.dis` y no está en `Proxy` ni `Lobby`). Falta trazabilidad del embudo de entrada (`Proxy` -> `Auth` -> `Lobby` -> `Survival`). |
| **Experiencia de Usuario (Abandonos en Auth/Tutorial, Fallos de login, Kicks por spam/anticheat)** | **Parcial (Solo en logs de texto)** | `/logs/latest.log` en Proxy (`disconnect.spam`, fallos de login) y `ValyrTutorial` | No existe métrica estructurada de cuántos jugadores nuevos abandonan en `Auth` sin registrarse o a mitad de `ValyrTutorial`. |
| **Funcionamiento de Plugins y Economía (Fuentes/Sumideros de dinero, Uso de comandos/menús, Bosses, Rangos)** | **Fragmentado y sin histórico temporal** | `bosses.db` (solo totales semanales), `ThunderRanks/data.yml` (solo estado actual), `ShopGUIPlus/database.db` | No hay registro histórico de eventos de economía (inflación diaria, compras/ventas por categoría) ni telemetría de qué menús/funciones (`ThunderMounts`, `ThunderCosmetics`, `ThunderHomes`) se usan más o fallan. |

### F2. Propuesta de Esquema de Eventos Estandarizado (v1.0)

Para alimentar el módulo **Player Analytics** sin acoplar los plugins entre sí, se propone un esquema JSON/SQL unificado de eventos de dominio emitidos de forma asíncrona:

```json
{
  "event_id": "uuid-v7",
  "timestamp_ms": 1794502800000,
  "server_id": "survival",
  "event_type": "economy.transaction | progression.rankup | combat.boss_kill | ux.funnel_step | plugin.error",
  "player_uuid": "00000000-0000-0000-0009-01f21af098e5",
  "session_id": "hash-sesion",
  "platform": "JAVA | BEDROCK",
  "payload": {
    "currency": "vault_money | zafiros | almas",
    "amount": -25000.0,
    "balance_after": 140500.0,
    "source_plugin": "ThunderRanks",
    "context": "tierup_knight_2_to_3",
    "duration_ms": 1.4
  }
}
```

### F3. Consideraciones de Privacidad y Protección de Datos (GDPR / LOPDGDD)
1. **Minimización y Seudonimización:** La plataforma analítica debe operar exclusivamente con `player_uuid` y `player_name` (seudónimos de juego). **No se deben exportar ni almacenar direcciones IP en texto plano, correos electrónicos ni hashes de contraseñas de `nLogin`** en la base de datos analítica. Si se requiere detectar multicuentas o calcular país/ASN, la IP debe transformarse en origen mediante un hash con sal rotativa (`HMAC-SHA256(ip, salt)`) + código de país ISO (`ES`, `MX`, `AR`).
2. **Retención:** Eventos granulares crudos (logs de transacciones/telemetría): **30 a 60 días** de retención con agregación diaria automática en tablas resumen.
3. **Control de acceso:** Separación estricta entre la base de datos de autenticación (`nLogin` / Discord `.env`) y el almacén de analítica, restringiendo el acceso al panel exclusivamente a los administradores autorizados.

---

## 10. Seguridad

### G1. Hallazgos pasivos de seguridad (Evidencia verificada)

| ID | Severidad | Hallazgo Verificado | Evidencia Técnica | Impacto y Recomendación |
|---|---|---|---|---|
| **SEC-01** | **CRÍTICO** | **Token Personal de GitHub (PAT) expuesto en texto plano en configuración Git local** | `C:\Users\PC\Desktop\ThunderPlugins\.git\config` (`url = https://thundermc-plugins:ghp_[REDACTED]@github.com/...`) | Cualquier script, backup o proceso que lea `.git/config` obtiene acceso de lectura/escritura al repositorio privado `ThunderPlugins`. **Acción:** Revocar el token `ghp_*` en GitHub inmediatamente y usar Git Credential Manager o SSH (`git@github.com:...`). |
| **SEC-02** | **CRÍTICO** | **Token de producción del Bot de Discord almacenado en archivos `.env` dentro de carpetas de proyecto locales** | `ThunderCerebro\creator\lab\discord_bot\.env` y `creator\output\deploy_fabio_vultam\.env` (130 bytes) | Aunque `.gitignore` en `ThunderCerebro` lo excluya si está bien configurado, mantener el token real de producción en múltiples carpetas de trabajo locales multiplica el riesgo de subida accidental o ejecución de doble instancia de Gateway. |
| **SEC-03** | **ALTO** | **API Key de Cliente de Pterodactyl (`ptlc_*`) en texto plano en documentación del repositorio** | `.agents/skills/startuppruebas/SKILL.md` (línea 27) versionado en el repositorio Git `ThunderCerebro` (`github.com/Chief65/ThunderCerebro`) | Esta clave tiene permisos administrativos totales (consola, lectura/escritura de archivos, borrado, energía y lectura de bases de datos) sobre **los 6 servidores de la network**, incluido `Survival` y `Proxy`. Si el repo `ThunderCerebro` es accedido por un tercero, toda la infraestructura queda comprometida. **Acción:** Mover la clave a una variable de entorno del sistema (`$env:BLOOM_API_KEY`) fuera de Git y rotarla en el panel. |
| **SEC-04** | **ALTO** | **Inconsistencia en `proxies.velocity.online-mode` entre servidores backend** | `config/paper-global.yml` en `2147fa66` (Auth) y `64d5226d` (Lobby) tienen `velocity.online-mode: false`, mientras que `575c7473` (Survival), `274758bd` (Pruebas) y `fbdd8dad` (Building) tienen `velocity.online-mode: true`, y Velocity tiene `online-mode = false`. | Aunque el secreto `forwarding.secret` coincide en los 5 servidores, esta divergencia en cómo Paper interpreta el modo online del proxy puede provocar discrepancias en la resolución de perfiles/UUIDs o validación de firmas de chat (`enforce-secure-profile` está en `true` en `Building` y en `false` en los demás). |
| **SEC-05** | **MEDIO** | **Keystore SSL por defecto (`default`) y CORS `*` en el servidor web de Plan (`:8904`)** | `Survival` `/plugins/Plan/config.yml` (`Port: 8904`, `Key_pass: default`, `Store_pass: default`, `CORS.Allow_origin: "*"`, `IP_whitelist.Enabled: false`) | El servidor web de `Plan` está publicado directamente en el puerto `8904` del contenedor de `Survival`. Aunque `Disable_authentication` es `false`, usa contraseñas de keystore por defecto y permite orígenes CORS universales sin whitelist de IP ni reverse proxy Cloudflare delante. |
| **SEC-06** | **MEDIO** | **`EasyCommandBlocker` desactivado en Survival y Pruebas** | `Survival` `/plugins/EasyCommandBlocker-1.18.1.dis` | Al estar desactivado el bloqueador de comandos en el backend de `Survival`, si los permisos negativos de `bukkit.command.plugins` / `paper.command.*` no están exhaustivamente denegados en `LuckPerms`, los jugadores pueden enumerar plugins o autocompletar comandos internos con `TAB`. |
| **SEC-07** | **MEDIO** | **Política de Backups insuficiente en el panel de hosting** | API `/api/client/servers/{id}/backups`: **0 backups** en `Proxy`, `Auth`, `Lobby`, `Pruebas` y `Building`; solo **1 backup** en `Survival` (de un límite disponible de 10 por servidor). | Dado que `nLogin` guarda las cuentas de toda la red en un archivo SQLite local dentro de `Proxy` (`5db0bd79`) y que `Proxy` tiene **0 backups en Pterodactyl**, una corrupción del disco del contenedor `Proxy` supondría la **pérdida de las credenciales de registro de todos los jugadores no-premium**. |
| **SEC-08** | **BAJO** | **Archivos `.tar.gz` masivos abandonados en la raíz de contenedores** | `Auth` tiene 2 archivos `.tar.gz` en `/` que suman **1.05 GB** (`02174ca7...tar.gz` de 701 MB y `archive-2026-02-19...tar.gz` de 354 MB); `Proxy` tiene `archive-2026-08-05...tar.gz` (228 MB); `Survival` tiene un core dump `hs_err_pid1.log` y `paper-1.21.11-126.dis` (54 MB). | Consumen hasta el 25% de la cuota de disco de los contenedores pequeños y ralentizan posibles backups completos. |

### G2. Riesgos que requieren comprobación posterior
- **Firewalling de puertos Backend (`25563`, `25564`, `25566`, `25567`, `25568`):** Todos los servidores tienen `server-ip=0.0.0.0` en `server.properties`. Como están configurados con `MODERN` forwarding de Velocity, un cliente normal de Minecraft no puede entrar directamente sin conocer el `forwarding.secret`. Sin embargo, no se ha realizado escaneo activo de puertos (prohibido por las reglas de esta auditoría) para verificar si los puertos TCP de los backends están abiertos a Internet para ataques de agotamiento de conexiones TCP/Netty.

---

## 11. Bot de Discord

### H1. Arquitectura técnica de "Fabio" (`gateway_bot.py`)
1. **Lenguaje, Framework y Runtime (VERIFICADO):**
   - **Python 3.12** ejecutándose en un contenedor Pterodactyl en **Vultam** (`mia43.vultam.net`).
   - **Arquitectura Zero-Framework:** No utiliza `discord.py`, `py-cord` ni `nextcord`. Es una implementación propia a medida de **2,479 líneas** (`gateway_bot.py`) construida exclusivamente sobre la librería estándar de Python (`asyncio`, `urllib.request`, `json`, `tempfile`, `zipfile`, `py_compile`) y una única dependencia externa: **`websockets`** (en `requirements.txt`).
2. **Capacidades del motor interno:**
   - **Cliente Gateway v10 propio (`GatewayClient`):** Implementa conexión WebSocket directa a `wss://gateway.discord.gg/?v=10&encoding=json`, bucle de *heartbeat* con detección de conexiones zombi, reconexión con *exponential backoff* + *jitter*, y soporte nativo de `RESUME` de sesión (`op 6`) frente a desconexiones transitorias.
   - **Cliente HTTP REST asíncrono (`discord_request` / `discord_multipart_request`):** Ejecuta llamadas bloqueantes de `urllib.request` en hilos (`asyncio.to_thread`), respeta cabeceras `Retry-After` en rate-limits (`HTTP 429`), reintenta automáticamente fallos `5xx` en métodos idempotentes y **redacta automáticamente tokens de interacción/webhook en los logs de error**.
   - **Persistencia Transaccional Atómica (`JsonStore`):** Lee y escribe `postulaciones_db.json` y `sorteos_db.json` mediante bloqueos asíncronos (`asyncio.Lock()`), escritura en archivo temporal (`tempfile.mkstemp`), vaciado a disco (`os.fsync`) y reemplazo atómico (`os.replace`). Si detecta corrupción JSON, hace backup `.corrupt-<timestamp>` y detiene la escritura sin sobrescribir datos.
   - **Motor Auto-Deploy en Caliente (`process_deployment_zip`):** Si el usuario autorizado (`RAMOS_USER_ID`) sube un archivo `.zip` al canal `#admin-panel`, el bot lo descarga en un directorio temporal, previene *Path Traversal*, compila todos los `.py` con `py_compile.compile` (si falla, genera automáticamente en `#cambios-log` un prompt formateado para que una IA corrija el bug sin tocar producción), protege `.env` y `*_db.json`, empaqueta un backup de rollback, reemplaza los archivos modificados y se reinicia en caliente mediante `os.execv`.
3. **Funciones actuales:**
   - Flujo completo de **Postulaciones** (Staff, Media, Contribuidor) con modales, revisión por administradores, envío de contratos por DM y asignación automática de roles seguros (bloquea explícitamente asignar roles con permiso `ADMINISTRATOR`).
   - **Sorteos interactivos** con actualización de contador en vivo en el embed.
   - **Normativa efímera** e hilos del portal principal en **Discord Components V2**.

### H2. Evaluación para integrarlo con la futura plataforma de ingeniería
- **¿Conviene usar el proceso `gateway_bot.py` como motor de la plataforma?** **NO** debe sobrecargarse `gateway_bot.py` con lógica de monitoreo de Minecraft ni abrir puertos de escucha en Vultam. Su diseño monolítico minimalista es excelente para su función en Discord, pero Vultam es un hosting externo sin acceso directo a la red interna de Bloom.host.
- **¿Cómo debe integrarse de forma segura?**
  - Para **enviar alertas, reportes de tests y notificaciones de incidentes a Discord**, la plataforma de ingeniería puede usar **Discord Webhooks** directos en canales privados de ingeniería (`#alertas-red`, `#ci-builds`, `#auditoria-seguridad`) o enviar mensajes vía REST API usando el token del bot sin necesidad de modificar la sesión WebSocket de Vultam.
  - Si se desean comandos interactivos en Discord (ej. `/status`, `/diagnosticar survival`), estos pueden añadirse como rutas `@route` en `gateway_bot.py` que consulten por HTTPS la API de la futura plataforma privada autenticándose mediante un header `X-Platform-Token` (HMAC/Bearer).

---

## 12. Arquitectura recomendada

### I1. Especificación de los 6 Módulos de la Plataforma Privada

#### Módulo 1 — Developer Hub
- **Objetivo:** Centralizar el código fuente de los 28 plugins personalizados, estandarizar su compilación con Gradle, gestionar la librería compartida `thunder-commons` y mantener sincronizada la documentación de GitBook.
- **Funcionalidades mínimas:** Monorepo Gradle multi-proyecto (`ThunderPlugins`), compilación reproducible con JDK 21, catálogo de versiones y dependencias, validador de `plugin.yml` y generador automático de tablas de comandos/permisos hacia `docs/plugins/*.md`.
- **Datos necesarios y fuente:** Código fuente en `ThunderPlugins`, `creator/lab/` y decompilación controlada de los 11 JARs huérfanos en `Survival`/`Pruebas` (ej. `EnderChestPlus`, `RankUp`, `ValyrTutorial`, `ThunderCurrencys`).
- **Dependencias técnicas:** Git, JDK 21, Gradle 8.x (Kotlin DSL), GitHub Actions (o runner local).
- **Riesgos:** Divergencia entre los JARs actualmente en `Survival` y el código fuente si no se auditan antes de migrar.
- **Complejidad:** Media | **Prioridad:** **P0 (Inmediata — Bloqueante para el resto)**.
- **Criterios de aceptación medibles:** 100% de los plugins propios compilan con un único comando `./gradlew build` en una máquina limpia en <60 segundos sin depender de `creator/lab/libs/`.
- **Reutilización:** Aprovecha el repositorio `ThunderPlugins` y la integración `.gitbook.yaml` ya existentes.

#### Módulo 2 — Testing Laboratory
- **Objetivo:** Verificar lógica de negocio, eventos de Bukkit, consultas SQLite y regresiones de MSPT antes de subir cambios a `Pruebas` o `Survival`.
- **Funcionalidades mínimas:** Suite de tests unitarios (JUnit 5), tests de eventos con MockBukkit 1.21, benchmarks JMH para funciones de tick frecuente (`FancyAnimations`, `HeadAnimator`, `ThunderBosses`), y orquestador de despliegue automático hacia `Pruebas (274758bd)` con verificación de logs post-arranque vía API Pterodactyl.
- **Datos necesarios y fuente:** Artefactos `.jar` del Módulo 1, configuraciones base de `Pruebas` y logs de consola vía API de Bloom.host.
- **Dependencias técnicas:** JUnit 5, MockBukkit-v1.21, JMH, SQLite JDBC in-memory, Client API de Pterodactyl.
- **Riesgos:** Ejecutar pruebas pesadas en `Pruebas (274758bd)` durante horas pico de `Survival` (comparten los mismos 6 hilos de CPU).
- **Complejidad:** Media-Alta | **Prioridad:** **P1 (Alta)**.
- **Criterios de aceptación medibles:** Ejecución automática de tests unitarios/MockBukkit en <30s por commit; bloqueo automático del despliegue a `Pruebas` si el arranque genera `SEVERE` o `NullPointerException` en `latest.log`.
- **Reutilización:** Reutiliza el flujo de reinicio + transferencia vía API de `startuppruebas`.

#### Módulo 3 — Network Observability
- **Objetivo:** Visibilidad unificada en tiempo real e histórica de los 6 contenedores de Bloom.host, métricas internas de JVM/TPS/MSPT y errores de consola.
- **Funcionalidades mínimas:** Recolector externo de recursos vía API Pterodactyl (CPU, RAM, Disco, Red, Estado de los 6 splits), plugin agente ultraligero (`ThunderTelemetry`) en Velocity y Paper para exponer MSPT (media, P95, P99), TPS, conteo de entidades/chunks por mundo, pauses de G1GC y detector de bloqueos en el hilo principal (>20ms), más alertas críticas en Discord.
- **Datos necesarios y fuente:** Endpoint `/api/client/servers/{id}/resources`, `/logs/latest.log` y métricas internas de Paper/JVM.
- **Dependencias técnicas:** Prometheus / VictoriaMetrics, Grafana, Webhook de Discord.
- **Riesgos:** Sobrecarga si el agente recolecta métricas de forma síncrona (debe usar hilos daemon asíncronos y buffers ring-buffer sin asignaciones de memoria pesadas).
- **Complejidad:** Media | **Prioridad:** **P1 (Alta)**.
- **Criterios de aceptación medibles:** Overhead del agente en el servidor <0.05 ms de MSPT; retardo de alerta en Discord ante caída de servidor o MSPT P95 >45ms inferior a 30 segundos.
- **Reutilización:** Reutiliza `Plan` (`plan_tps`) y `Spark` para perfiles profundos bajo demanda.

#### Módulo 4 — Player Analytics
- **Objetivo:** Analizar el embudo completo del jugador (Conexión -> Auth -> Lobby -> Survival), retención por cohortes (D1, D7, D30), salud macroeconómica (inflación, fuentes y sumideros de monedas) y participación en eventos/bosses.
- **Funcionalidades mínimas:** Ingesta periódica de la base de datos de `Plan` (`database.db`), bus de eventos asíncrono en `thunder-commons` (según el esquema estandarizado de la Sección 9) hacia PostgreSQL/SQLite analítico, y dashboards de retención, economía y uso de plugins.
- **Datos necesarios y fuente:** `plugins/Plan/database.db` (descarga programada o lectura SQLite WAL), eventos de `ThunderRanks`, `ThunderBosses`, `ThunderCosmetics`, `ThunderCurrencys` y `ShopGUIPlus`.
- **Dependencias técnicas:** Pipeline de sincronización SFTP/API, PostgreSQL (o DuckDB/SQLite local para analítica), scripts existentes de `analisisdelmes`.
- **Riesgos:** Bloqueo de `database.db` si se copia en caliente sin incluir `-wal` y `-shm` o sin usar la API/backup de `Plan`.
- **Complejidad:** Media | **Prioridad:** **P2 (Media)**.
- **Criterios de aceptación medibles:** Generación automatizada diaria y mensual de KPIs de retención, CCU, AFK% y balance neto de divisas con 0 IPs o contraseñas expuestas.
- **Reutilización:** Reutiliza directamente la lógica y consultas del skill `analisisdelmes` (`full_analysis.js`) y `Plan 5.8`.

#### Módulo 5 — Security & Architecture Auditor
- **Objetivo:** Detectar de forma continua derivas de configuración (*config drift*), secretos expuestos, archivos `.dis` o backups huérfanos, falta de backups en el panel y vulnerabilidades en dependencias.
- **Funcionalidades mínimas:** Escáner pasivo automatizado vía API de Pterodactyl y Git que valide: (a) coincidencia de `forwarding.secret` y `paper-global.yml` en los 5 backends, (b) ausencia de tokens (`ghp_`, `ptlc_`, Discord tokens) en commits de Git, (c) alerta si algún servidor crítico (`Proxy`, `Survival`) tiene <2 backups recientes en Bloom.host, (d) detección de llamadas SQL/IO en el hilo principal mediante reglas de análisis estático (ArchUnit / Semgrep) sobre `ThunderPlugins`.
- **Datos necesarios y fuente:** Archivos de configuración vía API Pterodactyl (`/files/contents`), árboles Git de `ThunderPlugins` y `ThunderCerebro`.
- **Dependencias técnicas:** Script auditor en Python/Node.js o tests de arquitectura con **ArchUnit** en Gradle.
- **Riesgos:** Falsos positivos si no se mantienen actualizadas las reglas de validación.
- **Complejidad:** Baja-Media | **Prioridad:** **P1 (Alta — por los hallazgos críticos detectados)**.
- **Criterios de aceptación medibles:** Ejecución del auditor en <15 segundos; 0 secretos en texto plano en repositorios Git; verificación diaria automática de backups de `Proxy` y `Survival`.
- **Reutilización:** Reutiliza los scripts de inspección de la API de Pterodactyl validados en esta auditoría.

#### Módulo 6 — AI Diagnostics
- **Objetivo:** Correlacionar incidentes de rendimiento (picos de MSPT, caídas de TPS, Watchdog dumps, perfiles Spark) con cambios recientes de código/configuración y generar diagnósticos accionables y parches sugeridos.
- **Funcionalidades mínimas:** Analizador automático de `latest.log`, `hs_err_pid*.log` y perfiles JSON de `Spark` que cruce los stacktraces calientes con el árbol de código fuente de `ThunderPlugins` y el historial de `log.md`, emitiendo un informe de causa raíz y propuesta de parche en Discord o en `ThunderCerebro`.
- **Datos necesarios y fuente:** Métricas del Módulo 3, logs de errores, perfiles de `Spark`, commits de `ThunderPlugins` y base de conocimiento `ThunderCerebro/wiki/`.
- **Dependencias técnicas:** API de LLM, indexador local del código fuente (`ThunderPlugins`) y de la wiki (`ThunderCerebro`).
- **Riesgos:** Alucinaciones si no se le entregan datos empíricos verificados (stacktraces reales y líneas exactas de código). Debe operar siempre en modo **recomendación pasiva** sin aplicar cambios en `Survival` sin confirmación humana.
- **Complejidad:** Media | **Prioridad:** **P3 (Posterior a tener Observabilidad y Developer Hub)**.
- **Criterios de aceptación medibles:** Ante un thread dump de Watchdog o excepción recurrente en consola, genera en <60s un reporte identificando la clase/línea exacta del plugin causante y el diff propuesto.
- **Reutilización:** Reutiliza la arquitectura de conocimiento de `ThunderCerebro` y el patrón de generación de prompts de reparación que ya existe en `gateway_bot.py` (líneas 2151-2163).

---

### I2. Arquitectura Inicial Privada y Autohospedada (Sin Sobreingeniería)

Para un equipo interno que administra una network de 6 instancias, desplegar Kubernetes, Kafka, Elasticsearch o microservicios distribuidos sería una **sobreingeniería contraproducente**. Se recomienda una arquitectura **Local-First / Single-Node VPS Docker Compose** complementada con una librería ligera (`thunder-commons`) dentro de los servidores Minecraft:

```mermaid
flowchart LR
    subgraph Bloom ["Bloom.host (Producción & Sandbox)"]
        Velocity["Velocity Proxy\n+ thunder-agent"]
        Survival["Survival 1.21.11\n+ thunder-agent\n+ Plan SQLite"]
        Pruebas["Pruebas Sandbox\n+ thunder-agent"]
        PteroAPI["Bloom Pterodactyl\nClient REST API"]
    end

    subgraph Platform ["Plataforma Privada (Docker Compose en Workstation / VPS Privado)"]
        Orchestrator["Thunder Control Plane (Python/FastAPI o Node.js)\n- Poller API Pterodactyl (15s)\n- Auditor de Configs y Backups\n- Sincronizador Plan DB & Logs\n- Motor AI Diagnostics"]
        Postgres[("PostgreSQL 16 + Timescale/DuckDB\n(Métricas, Eventos, Analítica)")]
        Grafana["Grafana OSS\n(Dashboards Observabilidad & Negocio)"]
    end

    subgraph Dev ["GitHub & Estación de Ingeniería"]
        GitRepo["Monorepo ThunderPlugins\n(Gradle + JUnit5 + MockBukkit + ArchUnit)"]
        ThunderCerebro["ThunderCerebro\n(Wiki & Runbooks)"]
    end

    subgraph Discord ["Discord Privado Staff"]
        Webhooks["Canales #alertas-red, #ci-cd, #diagnosticos-ia"]
    end

    GitRepo -->|"Compila & Testea"| Orchestrator
    Orchestrator -->|"Despliega en Sandbox / Lee Recursos & Configs"| PteroAPI
    Velocity -.->|"Métricas / Eventos Batch"| Orchestrator
    Survival -.->|"Métricas / Plan DB"| Orchestrator
    Orchestrator --> Postgres
    Postgres --> Grafana
    Orchestrator <-->|"Contexto Wiki"| ThunderCerebro
    Orchestrator -->|"Alertas & Reportes"| Webhooks
```

---

## 13. Roadmap de implementación

### Fase 1 — Saneamiento de Seguridad, Backups y Control de Código (Semana 1) — **Valor: Crítico | Coste: Bajo**
1. **Revocación y limpieza de secretos (SEC-01, SEC-02, SEC-03):**
   - Revocar el PAT de GitHub expuesto en `ThunderPlugins/.git/config` y rotar la Client API Key de Pterodactyl (`ptlc_*`), extrayéndola de `.agents/skills/startuppruebas/SKILL.md` hacia variables de entorno locales.
2. **Activación de Backups en Bloom.host (SEC-07):**
   - Programar o crear inmediatamente backups en el panel Pterodactyl para **`Proxy (5db0bd79)`** (que contiene la base de datos SQLite de cuentas de `nLogin`), **`Lobby (64d5226d)`** y **`Survival (575c7473)`** (aprovechando el cupo de 10 backups por instancia ya pagado en el plan).
3. **Limpieza de almacenamiento y alineación de configuraciones:**
   - Eliminar o descargar fuera del hosting los archivos `.tar.gz` huérfanos en `Auth` (1.05 GB) y `Proxy` (228 MB), y la base de datos huérfana `playerpoints.db` (147 MB) en `Pruebas`.
   - Alinear `proxies.velocity.online-mode` en `paper-global.yml` y ajustar el `-Xmx` de los contenedores auxiliares (`Proxy`, `Auth`, `Lobby`, `Pruebas`, `Building`) al **80-85% de la RAM del contenedor** (ej. `-Xmx1600M` en contenedores de `2048 MB`) para dejar margen a la memoria nativa de la JVM.
   - Aplicar en `Survival` (previa autorización) el parche ya preparado en `universespigot.yml` (`onlyPlayersPushEntities: true`).

### Fase 2 — Developer Hub y Corrección de Cuellos de Botella en Plugins Propios (Semanas 2–3) — **Valor: Muy Alto | Coste: Medio**
1. **Unificación del Monorepo `ThunderPlugins` con Gradle (Kotlin DSL):**
   - Incorporar al monorepo `ThunderBosses`, `ThunderCinematics`, `ThunderKoth` y `ThunderShields`.
   - Decompilar y recuperar el código fuente de los plugins huérfanos críticos en producción (`EnderChestPlus`, `RankUp`, `ValyrTutorial`, `ThunderCurrencys`, `LootChests`, `ProtectionMenu`, `Hider`).
   - Crear el módulo compartido `thunder-commons` (gestor SQLite asíncrono con HikariCP/WAL, utilidades MiniMessage/Color, y emisor de eventos de telemetría).
2. **Refactorización de rendimiento en plugins propios (Antes de promoverlos a `Survival`):**
   - En `ThunderBosses`: mover las consultas SQL de `LeaderboardHologramManager` y `ThunderBossesExpansion` a una caché en memoria actualizada asíncronamente cada 10s, y convertir el guardado de combate en `DamageTracker.handleBossDefeat()` en un batch asíncrono.
   - En `ThunderRanks` y `ThunderMounts`: eliminar el `dataConfig.save()` síncrono en el hilo principal, corregir la fuga de memoria en el `HashMap` al desconectarse el jugador (`PlayerQuitEvent`) y migrar la persistencia a SQLite asíncrono.
   - En `FancyAnimations`: optimizar el bucle de `tick()` filtrando jugadores por distancia/mundo y reduciendo la frecuencia de *RayTracing* a cada 4 ticks.

### Fase 3 — Testing Laboratory y Auditoría Automatizada (Semana 4) — **Valor: Alto | Coste: Medio**
1. **Suite de Tests en `ThunderPlugins`:**
   - Configurar **JUnit 5 + MockBukkit 1.21** para probar la lógica de `ThunderRanks`, `ThunderBosses`, `ThunderCosmetics` y `ThunderHomes`, más reglas **ArchUnit** que fallen la compilación si alguna clase de `listener` o `gui` invoca `java.sql.*` o `FileConfiguration.save()` directamente en el hilo principal.
2. **Pipeline de Despliegue y Smoke Test en `Pruebas (274758bd)`:**
   - Script automatizado que compile con Gradle, verifique que no hay carga alta en `Survival`, suba el JAR a `Pruebas`, reinicie, e inspeccione automáticamente `latest.log` buscando stacktraces de carga.

### Fase 4 — Network Observability, Player Analytics y AI Diagnostics (Semanas 5–6) — **Valor: Alto | Coste: Medio**
1. **Despliegue del stack Docker Compose privado (PostgreSQL + Grafana + Servicio Colector):**
   - Recolección continua cada 15s de `/api/client/servers/{id}/resources` en los 6 servidores y envío de alertas a Discord (vía Webhook) ante caídas, reinicios inesperados o saturación de CPU/RAM.
2. **Agente `ThunderTelemetry` e ingesta de `Plan`:**
   - Incorporar en `thunder-commons` la captura de MSPT P95, tiempos de consultas SQL y emisión de eventos estandarizados de negocio (economía, subidas de rango, kills de bosses).
   - Automatizar el pipeline de `analisisdelmes` sobre copias seguras de `Plan/database.db` y conectar el módulo **AI Diagnostics** para analizar automáticamente cualquier crash report o perfil de Spark.

---

## 14. Riesgos y decisiones pendientes

1. **Contención de CPU física entre Producción y Sandbox (`threads: 17..22`):**
   - **Hecho verificado:** Los 6 servidores de Bloom.host comparten exactamente los mismos 6 hilos físicos del Ryzen 9 9950X. Actualmente `Survival` consume ~76% de 1 hilo y `Proxy` ~23% con 24 jugadores online (~100% total de 100/600%), pero bajo picos de 100+ jugadores o aperturas de temporada, cualquier reinicio pesado, generación de chunks en `Building` o test de carga en `Pruebas` competirá por las mismas cachés L2/L3 y ciclos de CPU.
   - **Decisión arquitectónica:** Los tests de estrés y simulaciones con bots (Mineflayer/SoulFire) **deben ejecutarse fuera de Bloom.host** (en estación local o VPS efímero).
2. **Fragmentación de bases de datos (SQLite/H2 local vs. MySQL centralizado):**
   - **Hecho verificado:** `nLogin` (en Proxy), `LiteBans` (en Survival), `Plan` (en Survival) y todos los plugins de economía/RPG usan bases de datos de archivo local (`.db`). Solo `LuckPerms`, `Sonar` y `Floodgate` usan MySQL (`mia-241005.bloom.host:3306`).
   - **Decisión arquitectónica:** Decidir si se migran `nLogin` y `LiteBans` a MySQL en el propio nodo de Bloom.host (para permitir que sanciones y cuentas sean consultables desde toda la red y desde la plataforma de ingeniería sin bloqueos de archivo SQLite), manteniendo `CoreProtect` y `Plan` o los plugins de juego en SQLite con modo WAL (`PRAGMA journal_mode=WAL;`).
3. **Consolidación de plugins duplicados entre `Pruebas` y `Survival`:**
   - En `Pruebas` ya existen reemplazos propietarios (`ThunderCosmetics`, `ThunderRanks`, `ThunderHomes`, `ThunderKoth`, `ThunderSpawners`, `ThunderShop`), mientras que en `Survival` siguen operando los plugins antiguos (`AlonsoTagsPro`+`ChatColor2`+`FancyGlow`, `RankUp-1.0`, `DeluxeMenus homes`, `UltimateKoth`, `SilkSpawners_v2`). Es necesario definir el plan de migración de datos de los jugadores actuales antes de activar la nueva suite en `Survival`.

---

## 15. Preguntas que necesito responder personalmente

1. **Código fuente de los plugins huérfanos en producción (`RankUp-1.0`, `EnderChestPlus-1.0`, `ValyrTutorial-3.0`, `ThunderCurrencys-1.0`, `ThunderSpawners-1.0`, `ThunderShop-1.0`, `ThunderWen-1.0`):** ¿Conserva el código fuente original de estos plugins en otro equipo/cuenta, o autoriza que los decompilemos desde los `.jar` actuales para integrarlos en el monorepo `ThunderPlugins` bajo Gradle?
2. **Dónde alojar el núcleo de la Plataforma Privada (Observabilidad, PostgreSQL, Grafana, Runner de Tests):** ¿Prefiere ejecutarla en local bajo demanda en su estación de trabajo (vía Docker Desktop), o dispone/desea contratar un pequeño VPS externo independiente (ej. Hetzner/OVH de 4–8 GB RAM, ~5-10 €/mes) encendido 24/7 para monitoreo continuo y alertas?
3. **Plan de transición de `RankUp-1.0` a `ThunderRanks-1.0.0` y de `SilkSpawners_v2` a `ThunderSpawners` / `SmartSpawner`:** ¿Cuál es el calendario previsto para desplegar en `Survival` los nuevos plugins que hoy están en `Pruebas` (`ThunderCosmetics`, `ThunderHomes`, `ThunderBosses`, `ThunderCinematics`, `ThunderKoth`, `ThunderRanks`), y cuáles de los antiguos deben descartarse definitivamente?
4. **Migración de `nLogin` y `LiteBans` a MySQL:** Actualmente `nLogin` (en Proxy) está en SQLite y `LiteBans` (en Survival) está en H2 local. ¿Desea que planifiquemos su migración hacia las bases de datos MySQL incluidas en su plan de Bloom.host (`mia-241005.bloom.host:3306`) para centralizar cuentas y sanciones?
5. **Rotación de credenciales expuestas (GitHub PAT y Pterodactyl Client API Key):** ¿Podemos proceder tras esta auditoría a rotar el token de GitHub en `ThunderPlugins` y mover la API Key de Pterodactyl a variables de entorno fuera de los archivos Markdown del repositorio?
6. **Servidor `Auth` en versión 1.21.10:** Se ha verificado que `Auth (2147fa66)` corre Paper `1.21.10-115` mientras que el resto de la red corre `1.21.11`. ¿Existe algún motivo técnico para mantener `Auth` en `1.21.10` o debe actualizarse a Paper `1.21.11`?
7. **Recursos del contenedor de Vultam (`Fabio`):** Al no existir API Key de Vultam configurada, ¿qué límites de RAM/CPU tiene contratados ese contenedor y desea generar una Client API Key en el panel de Vultam para monitorear también la salud del bot desde la plataforma?
8. **Dominio y Reverse Proxy (Cloudflare):** ¿Gestiona el dominio `thundermc.es` (`mc.thundermc.es`) a través de Cloudflare u otro proveedor con posibilidad de crear subdominios protegidos por Cloudflare Access / Zero Trust para exponer de forma segura el panel de la futura plataforma y el puerto `:8904` de `Plan`?
9. **Presupuesto de recursos para CI/CD:** ¿Dispone de minutos de GitHub Actions en la organización `thundermc-plugins` (o cuenta Pro) para ejecutar compilaciones y tests automáticos en la nube en cada `git push`, o prefiere un runner autoalojado (*self-hosted runner*)?
10. **Política de retención y privacidad de analítica:** ¿Existe algún requisito legal o interno específico sobre el tiempo máximo de conservación de registros de sesiones/IPs en `Plan` y `CoreProtect` (actualmente `CoreProtect` y `Plan` acumulan datos sin purga agresiva, ocupando `Survival` 254 GB de sus 390 GB de disco)?

---

## 16. Resumen técnico transferible

**TECHNICAL HANDOFF — MINECRAFT ENGINEERING PLATFORM**

- **Hosting provider:** Bloom.host (Plan Performance+ Split, Node `MIA-241005`, Miami, US) para Minecraft Network; Vultam (Node `mia43.vultam.net`, Miami, US) para Discord Bot. [VERIFICADO]
- **Hosting control panel:** Pterodactyl Panel en ambos proveedores (`https://mc.bloom.host`). [VERIFICADO]
- **Hosting access capabilities:** SFTP (`:2022` con claves SSH `id_ed25519` / `id_rsa`) en todos los contenedores + Pterodactyl Client REST API completa (`GET/POST` recursos, consola, archivos, bases de datos, backups y energía) en los 6 servidores de Bloom.host. Sin API Key configurada en Vultam. [VERIFICADO]
- **CPU:** AMD Ryzen 9 9950X 16-Core Processor (32 hilos en nodo físico). [VERIFICADO]
- **Allocated RAM:** 24,000 MB (24 GB DDR5) totales asignados entre los 6 contenedores de Bloom.host: `Survival` (15,900 MB container / 13,000 MB JVM Heap), `Pruebas` (2,048 MB), `Building` (2,048 MB), `Proxy` (1,956 MB), `Auth` (1,024 MB), `Lobby` (1,024 MB). RAM de Vultam: DESCONOCIDO. [VERIFICADO]
- **Available CPU limits:** 600% CPU (6 hilos lógicos dedicados con CPU pinning en los hilos `17,18,19,20,21,22`) compartidos entre las 6 instancias del plan en `MIA-241005`. [VERIFICADO]
- **Storage:** 450,000 MB (450 GB NVMe SSD) asignados en total: `Survival` 390 GB (254.38 GB en uso), `Pruebas` 20 GB (3.67 GB en uso), `Building` 20 GB (0.45 GB en uso), `Proxy` 10 GB (0.65 GB en uso), `Auth` 5 GB (1.45 GB en uso), `Lobby` 5 GB (0.82 GB en uso). [VERIFICADO]
- **Operating system:** Linux `amd64` — Ubuntu 26.04 LTS en host contenedor Docker. Estación de desarrollo local: Windows. [VERIFICADO]
- **Java versions:** OpenJDK Temurin `21.0.11+10-LTS` (`ghcr.io/bloom-host/yolks:java_21`) en los 5 servidores backend; `ghcr.io/bloom-host/yolks:java_25` (Java 25) en `Proxy`. Todos usan Aikar's Flags (`G1GC`). [VERIFICADO]
- **Minecraft versions:** `1.21.11` en `Survival`, `Lobby`, `Pruebas` y `Building`; `1.21.10` en `Auth`. Soporte multiversión vía `ViaVersion 5.12.2` / `ViaBackwards 5.12.2` y crossplay Bedrock vía `Geyser` + `Floodgate`. [VERIFICADO]
- **Proxy software and version:** Velocity (`velocity.jar`, config v2.9), escuchando en `:25565` (TCP Java) y `:19132` (UDP Geyser Bedrock). [VERIFICADO]
- **Backend software and versions:** `Survival` ejecuta UniverseSpigot (`1.21.11-8ae36c1`, fork optimizado de Purpur/Paper cargado mediante `ULoader.jar`); `Lobby` y `Pruebas` ejecutan Paper `1.21.11-126-3f5728e`; `Building` ejecuta Paper `1.21.11-132-c5eb079`; `Auth` ejecuta Paper `1.21.10-115-af06383`. [VERIFICADO]
- **Number of instances:** 6 instancias Minecraft en Bloom.host (`Proxy`, `Auth`, `Lobby`, `Survival`, `Ommited/Pruebas`, `Building`) + 1 instancia Bot Discord en Vultam (`Fabio`) = 7 contenedores en total. [VERIFICADO]
- **Network topology:** Red en estrella detrás de Velocity (`online-mode = false`, `player-info-forwarding-mode = "MODERN"`). Jugadores Java No-Premium pasan por `Auth` (`:25564`) -> `Lobby` (`:25567`) -> `Survival` (`:25563` vía `ajQueue`); jugadores Java Premium y Bedrock pasan directamente a `Lobby` -> `Survival`. Servidores `Pruebas` (`:25566`) y `Building` (`:25568`) tienen `white-list=true` para administración y construcción. [VERIFICADO]
- **Custom plugins:** 28 identificados en total.
  - Con código fuente local (13): `ThunderCosmetics`, `ThunderBosses`, `ThunderCinematics`, `ThunderHomes`, `ThunderKoth`, `ThunderMounts`, `ThunderNoPhysics`, `ThunderPets`, `ThunderRanks`, `ThunderCrops`, `CrateEffects`, `FancyAnimations`, `HeadAnimator`.
  - Solo binario/decompilado (15): `ThunderShields` (`1.1.0-PAPER`), `ThunderCurrencys` (`1.0`), `EnderChestPlus` (`1.0`), `RankUp` (`1.0`), `ValyrTutorial` (`3.0`), `ProtectionMenu` (`1.0`), `LootChests` (`1.11`), `Hider` (`1.0`), `ThunderWen` (`1.0`), `ThunderSpawners` (`1.0`), `ThunderShop` (`1.0`), `ValyrPlugin` (`1.0.0`), y los desactivados `ThunderMines`, `ThunderNightmares`, `RewardCrates`, `SniperNPC`, `PlayerSettings`. [VERIFICADO]
- **External plugins:** 72 plugins activos en `Survival` (destacando `LuckPerms 5.5.42`, `Vault`, `PlaceholderAPI 2.12.2`, `EssentialsX 2.21.2`, `Multiverse-Core 5.5.2`, `WorldGuard 7.0.15`, `ProtectionStones 2.10.6`, `CoreProtect 24.0`, `LiteBans`, `Plan 5.8-b3579`, `ShopGUIPlus 1.113.0`, `QuickShop-Hikari 6.2.0.11`, `ZelAuction 1.4-rc.1`, `Jobs 5.2.6.6`, `ExcellentCrates 6.6.1`, `ExcellentEnchants 5.4.1`, `MythicMobs 5.11.2`, `ExecutableItems 7.26.5.17`, `SCore 5.26.5.17`, `ItemEdit 3.7.8`, `CataMines 2.5.11`, `BetterRTP 3.6.13`, `UltimateKoth 2.25.2`, `PvPManager 4.1.68`, `DeluxeMenus 1.14.1`, `FancyNpcs 2.9.2`, `FancyHolograms 2.9.1`, `TAB 5.5.0`, `Simple Voice Chat 2.6.21`, `Tebex 2.4.2`, `ZelChat`, `ZelTeams`, `PlayerWarps`). En `Proxy`: `Geyser`, `Floodgate`, `nLogin 2.0.25`, `Sonar`, `v4Guard 3.2.0`, `ajQueue 2.9.1`, `SkinsRestorer`, `LuckPerms-Velocity`, `MiniMOTD`, `Maintenance`, `Tebex-Velocity`. [VERIFICADO]
- **Build systems:** Ninguno formal (`pom.xml` y `build.gradle` ausentes en todos los proyectos Java). Compilación actual mediante `javac` directo contra JARs locales en `creator/lab/libs/`. [VERIFICADO]
- **Source repositories:** `github.com/thundermc-plugins/ThunderPlugins.git` (monorepo de 10 plugins + docs GitBook) y `github.com/Chief65/ThunderCerebro.git` (wiki de arquitectura + laboratorio `creator/`). [VERIFICADO]
- **Documentation:** GitBook configurado en `ThunderPlugins/docs/` (`.gitbook.yaml` + `SUMMARY.md` con 10 artículos de plugins) y Wiki LLM extensa en `ThunderCerebro/wiki/` (80+ documentos técnicos y de diseño). [VERIFICADO]
- **CI/CD status:** Inexistente para plugins Minecraft (0 workflows de GitHub Actions). El bot de Discord posee un pipeline propio de Auto-Deploy con compilación `py_compile`, backup automático y `os.execv` activado desde Discord. [VERIFICADO]
- **Databases:**
  - MySQL centralizado (`mia-241005.bloom.host:3306`): 3 bases de datos creadas (`s114753_luckperms`, `s114753_sonar`, `s114753_floodgate`).
  - SQLite / H2 / Archivos locales por contenedor: `nLogin` (SQLite en `Proxy`), `Plan` (SQLite `database.db` en `Survival`), `CoreProtect` (SQLite en `Survival`), `LiteBans` (H2 en `Survival`), `Jobs` (SQLite en `Survival`), `ShopGUIPlus` (SQLite en `Survival`), `ThunderBosses` (`bosses.db` SQLite), `ThunderCosmetics` (`cosmetics.db` SQLite), `ThunderCurrencys` (SQLite), `ThunderRanks` (`data.yml` YAML), `ThunderMounts` (`mounts_data.yml` YAML), `Fabio Bot` (`postulaciones_db.json` y `sorteos_db.json` en Vultam). [VERIFICADO]
- **Redis or messaging:** Inexistente. `LuckPerms` sincroniza entre servidores usando su cola SQL sobre MySQL (`s114753_luckperms`). [VERIFICADO]
- **Discord bot technology:** Python 3.12 (`gateway_bot.py`, 2,479 LOC), cliente Gateway v10 y REST propio basado únicamente en `asyncio`, `urllib.request` y `websockets`, con almacenamiento JSON transaccional atómico (`os.replace` + `fsync`). Desconectado de los servidores Minecraft. [VERIFICADO]
- **Current monitoring:** Pterodactyl resource metrics (API), `Plan 5.8` en `Survival` (puerto web `:8904` y base de datos SQLite con muestreo de TPS/MSPT/Entidades/Chunks), y `Spark` profiler bajo demanda. Sin Prometheus, Grafana ni alertas automáticas de caída. [VERIFICADO]
- **Performance baseline:** Con 24 jugadores online en `Survival`, uso de CPU ~76% (sobre 600% disponible) y RAM ~15.5 GB en contenedor (Heap JVM limitado a 13,000 MB). Incidentes históricos verificados: degradación de MSPT (13ms -> 33ms) por granjas AFK sin mob-stacking, hang de Watchdog (10s) por colisiones $O(N^2)$ de arañas en mundo `Dungeons`, y crash nativo `SIGSEGV` en `libasyncProfiler.so` (`Spark` + `AsyncGetCallTrace`). [VERIFICADO]
- **Known code issues:**
  1. Consultas SQLite síncronas cada 10 ticks (0.5s) en el hilo principal en `ThunderBosses` (`LeaderboardHologramManager` y `ThunderBossesExpansion`).
  2. Bucle de `INSERT` SQLite síncronos en el hilo principal al morir un jefe en `ThunderBosses` (`DamageTracker.handleBossDefeat`).
  3. Guardado completo de archivo YAML (`dataConfig.save`) en el hilo principal y fuga de memoria en `HashMap` (no libera jugadores desconectados) en `ThunderRanks` y `ThunderMounts`.
  4. Iteración $O(\text{NPCs} \times \text{Players})$ y *RayTracing AABB* cada 1 tick (20 Hz) en el hilo principal en `FancyAnimations`.
  5. Conexión JDBC SQLite única compartida entre hilos de `CompletableFuture` sin pool en `ThunderCosmetics`.
  6. Backup de estado `SPECTATOR` solo en RAM en `ThunderCinematics` (riesgo en caso de crash del servidor). [VERIFICADO]
- **Known security risks:**
  1. Crítico: GitHub PAT (`ghp_*`) en texto plano en `ThunderPlugins/.git/config`.
  2. Crítico: Archivos `.env` con el token de producción del bot de Discord en carpetas locales.
  3. Alto: Pterodactyl Client API Key (`ptlc_*`) en texto plano dentro de `.agents/skills/startuppruebas/SKILL.md` en el repo Git.
  4. Alto: Inconsistencia en `paper-global.yml` (`proxies.velocity.online-mode: false` en `Auth`/`Lobby` vs `true` en `Survival`/`Pruebas`/`Building`).
  5. Medio: 0 backups en el panel de Bloom.host para `Proxy` (donde reside el SQLite de cuentas de `nLogin`), `Auth`, `Lobby`, `Pruebas` y `Building`, y solo 1 backup en `Survival`.
  6. Medio: Servidor web de `Plan` expuesto en `:8904` con contraseñas de keystore por defecto y CORS `*`.
  7. Medio: Heap JVM (`-Xmx`) configurado al 100% de la RAM del contenedor en `Proxy`, `Auth`, `Lobby`, `Pruebas` y `Building` (riesgo de OOM Killer). [VERIFICADO]
- **Available host APIs:** Pterodactyl Client API (`https://mc.bloom.host/api/client`) con soporte verificado para `/resources`, `/command`, `/power`, `/files/list`, `/files/contents`, `/databases`, `/network/allocations` y `/backups`. [VERIFICADO]
- **Outbound connectivity:** Salida HTTPS irrestricta verificada desde los contenedores. [VERIFICADO]
- **Infrastructure restrictions:** Los 6 contenedores de Minecraft comparten los mismos 6 hilos físicos (`17..22`), por lo que cualquier carga intensiva en `Pruebas` o `Building` impacta directamente en la CPU disponible para `Survival` y `Proxy`. No se pueden ejecutar contenedores arbitrarios (Docker-in-Docker) dentro de Bloom.host. [VERIFICADO]
- **Testing capabilities:** Existencia de entorno Sandbox (`Pruebas 274758bd`) automatizable por API, pero ausencia total de Gradle/Maven, JUnit y MockBukkit. Los tests de carga con bots deben ejecutarse fuera de Bloom.host para no saturar los 6 hilos compartidos ni disparar el antibot `Sonar`. [VERIFICADO]
- **Recommended external infrastructure:** Instancia privada (Workstation local con Docker o VPS ligero de 4–8 GB RAM) ejecutando el Control Plane en Python/Node.js, PostgreSQL (o VictoriaMetrics/DuckDB) y Grafana, conectada por HTTPS a la Client API de Bloom.host y mediante Webhooks a Discord.
- **Highest-priority engineering actions:** (1) Rotar credenciales expuestas (PAT GitHub y API Key Pterodactyl) y configurar backups automáticos para `Proxy` y `Survival` en Bloom.host; (2) Ajustar `-Xmx` al 85% en los contenedores secundarios y desplegar `universespigot.yml` en `Survival`; (3) Inicializar Gradle multi-módulo en `ThunderPlugins` con módulo común `thunder-commons`; (4) Corregir las operaciones SQLite/YAML síncronas en el hilo principal de `ThunderBosses`, `ThunderRanks` y `ThunderMounts` antes de llevarlos a producción.
- **Important unknowns:** Disponibilidad del código fuente original de los 11 plugins custom antiguos en producción (`RankUp`, `EnderChestPlus`, `ValyrTutorial`, `ThunderCurrencys`, etc.), límites de recursos contratados en el contenedor de Vultam, y decisión sobre si alojar el servidor de observabilidad en local o en un VPS dedicado 24/7.
