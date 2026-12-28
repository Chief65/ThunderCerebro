# Bitácora del Analizador de Problemas (Método Científico)

**Última actualización:** 2026-12-28 22:57:41
**Caso activo:** `thunderemote-wol`

## Caso `s3-black-screen` — MSI GV62 7RD — Pantalla negra al despertar de Sleep (S3)
- **Síntoma:** Al poner el portátil en modo Sleep (Suspensión S3) y volver a encenderlo, el equipo enciende (ventiladores/LEDs/sistema activo) pero la pantalla interna se queda completamente negra/apagada.
- **Hechos verificados del sistema:**
  - Equipo: MSI GV62 7RD (MS-16J9 REV:1.0) | Windows 11 Home (22000)
  - iGPU: Intel(R) HD Graphics 630 (Driver 31.0.101.2114, 2022-08-24)
  - dGPU: NVIDIA GeForce GTX 1050 (Driver 31.0.15.2647, 2022-10-25)
  - powercfg /a: Standby (S3) y Hibernate disponibles; Hybrid Sleep deshabilitado por hypervisor
  - Estado (2026-12-28): Bug raiz de Sleep (S3) SIN RESOLVER (T6 DDU pendiente). Mitigacion alternativa activa: Hibernacion (S4) verificada en T7; botones/tapa ajustados.

### Matriz de Hipótesis y Pruebas
| ID | Estado | Prueba | Última actualización | Notas |
|---|---|---|---|---|
| `T1` | **FALLO** | Reinicio rápido de driver gráfico al despertar (Win+Ctrl+Shift+B) | 2026-12-28 22:03:01 |  |
| `T2` | **DESCARTADA** | Aislamiento con monitor externo (HDMI / MiniDP) o verificación de red | 2026-12-28 22:11:43 |  |
| `T3` | **FALLO** | Auditoría de Intel Management Engine (MEI) y errores Kernel-Power en S3 | 2026-12-28 22:25:46 | Solo Kernel-Power 41 y EventLog 6008 por apagado forzado + gupdate 7000/7009. Sin errores de igfx, nvlddmkm, MEI ni ACPI. |
| `T4` | **FALLO** | Aislar GPU dedicada (deshabilitar temporalmente GTX 1050 en S3) | 2026-12-28 22:08:42 |  |
| `T5` | **DESCARTADA** | Desactivar ahorro de energía en Intel MEI y revisar PCIe ASPM | 2026-12-28 22:25:46 | Ahorro de energia en Intel MEI #1 ya desmarcado y PCIe ASPM ya en Off (0x00000000 AC/DC). |
| `T6` | **PENDIENTE** | Actualización limpia de drivers Intel HD 630 + NVIDIA (DDU) | - | Pendiente (no ejecutada aun; el bug raiz S3 sigue sin resolver). |
| `T7` | **EXITO** | Mitigación estructural: Sustituir Sleep (S3) por Hibernación (S4) | 2026-12-28 22:25:46 | SOLUCION ALTERNATIVA (NO repara S3 de raiz). S4 despierta pantalla y restaura sesion. UIBUTTON_ACTION=1, PBUTTONACTION=2, SBUTTONACTION=2 (Hibernate), LIDACTION=0. Para terminal IA 24/7 debe quedar en S0. |

### Historial Cronológico de Ejecución
- `[2026-12-28 22:25:46]` **`T7` -> EXITO**: SOLUCION ALTERNATIVA (NO repara S3 de raiz). S4 despierta pantalla y restaura sesion. UIBUTTON_ACTION=1, PBUTTONACTION=2, SBUTTONACTION=2 (Hibernate), LIDACTION=0. Para terminal IA 24/7 debe quedar en S0.
- `[2026-12-28 22:25:46]` **`T5` -> DESCARTADA**: Ahorro de energia en Intel MEI #1 ya desmarcado y PCIe ASPM ya en Off (0x00000000 AC/DC).
- `[2026-12-28 22:25:46]` **`T3` -> FALLO**: Solo Kernel-Power 41 y EventLog 6008 por apagado forzado + gupdate 7000/7009. Sin errores de igfx, nvlddmkm, MEI ni ACPI.
- `[2026-12-28 22:15:45]` **`T6` -> EXITO**: 
- `[2026-12-28 22:14:17]` **`T5` -> DESCARTADA**: 
- `[2026-12-28 22:11:43]` **`T2` -> DESCARTADA**: 
- `[2026-12-28 22:11:37]` **`T3` -> FALLO**: 
- `[2026-12-28 22:08:42]` **`T4` -> FALLO**: 
- `[2026-12-28 22:08:28]` **`T2` -> DESCARTADA**: 
- `[2026-12-28 22:03:01]` **`T1` -> FALLO**: 

## Caso `thunderemote-wol` — ThundeRemote — Wake-on-LAN (encender PC por cable LAN desde móvil)
- **Síntoma:** Al apagar el PC (S5), el LED del puerto LAN no queda encendido y la app ThundeRemote del móvil no logra encender el portátil por Wake-on-LAN. Anteriormente funcionó una vez antes de cambios de configuración.
- **Hechos verificados del sistema:**
  - Equipo: MSI GV62 7RD (MS-16J9 REV:1.0) | Windows 11 Home (22000)
  - NIC: Qualcomm Atheros AR8171/8175 PCI-E Gigabit Ethernet (Driver 2.1.0.27, 2017-09-18)
  - Driver WoL: *WakeOnMagicPacket=1, *WakeOnPattern=1, ShutdownWake=1, *EEE=0, PnPCapabilities=0
  - Energia OS: powercfg wake_armed incluye AR8171/8175 | HiberbootEnabled=0 | ASPM=0 | S4 (Hibernacion) verificado funcional en caso s3-black-screen
  - BIOS MSI: Wake-up on LAN = Enabled (confirmado por Sr Ramos 2026-12-28)
  - SOLUCION RAIZ VERIFICADA (2026-12-28): Con Wake-up on LAN = Enabled en BIOS MSI y AC conectado, en apagado total (S5 puro, HiberbootEnabled=0) el LED LAN permanece encendido y el PC despierta por WoL.

### Matriz de Hipótesis y Pruebas
| ID | Estado | Prueba | Última actualización | Notas |
|---|---|---|---|---|
| `W1` | **EXITO** | Recepción en vivo del Magic Packet desde app ThundeRemote (PC encendido S0) | 2026-12-28 22:32:30 | Magic Packet recibido en UDP 9 desde 192.168.1.12 (102 bytes, MAC 30:9C:23:16:22:A2 exacta). App movil y red local descartadas como causa. |
| `W2` | **EXITO** | Prueba de LED LAN y WoL desde Hibernación (S4) con cargador AC | 2026-12-28 22:35:27 | LED LAN permanece encendido en Hibernacion (S4) con AC conectado y ThundeRemote enciende el PC correctamente por WoL. Explica por que dejo de funcionar en S5 puro tras desactivar Fast Startup (HiberbootEnabled=0). |
| `W3` | **DESCARTADA** | Probar HiberbootEnabled = 1 (Inicio Rápido) en Apagado normal | 2026-12-28 22:53:25 | No necesaria: WoL confirmado funcional en apagado total (S5) con HiberbootEnabled=0 tras habilitar Wake-up on LAN en BIOS. |
| `W4` | **EXITO** | Auditoría de BIOS MSI (ErP/EuP y Wake on LAN / PCI-E) | 2026-12-28 22:53:25 | Apagado total (S5 puro) verificado por Sr Ramos: LED LAN permanece encendido y el PC se enciende por WoL tras activar Wake-up on LAN = Enabled en BIOS MSI. |
| `W5` | **DESCARTADA** | Revisión de propiedades avanzadas restantes y driver Qualcomm AR8171 | 2026-12-28 22:53:25 | No necesaria: driver Qualcomm AR8171 y propiedades actuales funcionan correctamente en S4 y S5 tras habilitar Wake-up on LAN en BIOS. |

### Historial Cronológico de Ejecución
- `[2026-12-28 22:53:25]` **`W5` -> DESCARTADA**: No necesaria: driver Qualcomm AR8171 y propiedades actuales funcionan correctamente en S4 y S5 tras habilitar Wake-up on LAN en BIOS.
- `[2026-12-28 22:53:25]` **`W3` -> DESCARTADA**: No necesaria: WoL confirmado funcional en apagado total (S5) con HiberbootEnabled=0 tras habilitar Wake-up on LAN en BIOS.
- `[2026-12-28 22:53:25]` **`W4` -> EXITO**: Apagado total (S5 puro) verificado por Sr Ramos: LED LAN permanece encendido y el PC se enciende por WoL tras activar Wake-up on LAN = Enabled en BIOS MSI.
- `[2026-12-28 22:52:52]` **`W4` -> EXITO**: BIOS MSI Wake-up on LAN = Enabled. Comprobacion de Wake-on-LAN verificada por Sr Ramos: EXITO, el equipo se enciende.
- `[2026-12-28 22:49:08]` **`W4` -> PENDIENTE**: BIOS actualizada por Sr Ramos: Wake-up on LAN = Enabled. Pendiente verificar en apagado S5 si el LED LAN queda encendido y despierta por WoL.
- `[2026-12-28 22:35:27]` **`W2` -> EXITO**: LED LAN permanece encendido en Hibernacion (S4) con AC conectado y ThundeRemote enciende el PC correctamente por WoL. Explica por que dejo de funcionar en S5 puro tras desactivar Fast Startup (HiberbootEnabled=0).
- `[2026-12-28 22:32:30]` **`W1` -> EXITO**: Magic Packet recibido en UDP 9 desde 192.168.1.12 (102 bytes, MAC 30:9C:23:16:22:A2 exacta). App movil y red local descartadas como causa.

## Caso `thunderemote-remote-todo` — ThundeRemote — Tareas por hacer: Acceso fuera de casa (4G/5G) y arranque automático
- **Síntoma:** [POR HACER — No es un problema/bug] Hoja de ruta pendiente para usar y encender el PC con ThundeRemote desde datos móviles (4G/5G) u otra red Wi-Fi.
- **Hechos verificados del sistema:**
  - Acceso remoto actual: config.json escucha en 0.0.0.0:8765 con allowed_cidrs LAN + Tailscale (100.64.0.0/10), sin Tailscale/Cloudflare instalado aun.
  - WoL externo: Magic Packet es Layer 2/broadcast local; Tailscale no enciende el PC en S5, requiere router con WoL/VPN o dispositivo puente 24/7 en LAN.
  - Autostart actual: ThunderRemote_AutoStart.vbs en carpeta Startup del usuario (se ejecuta tras iniciar sesion en Windows, no en pantalla de bloqueo).

### Matriz de Hipótesis y Pruebas
| ID | Estado | Prueba | Última actualización | Notas |
|---|---|---|---|---|
| `P1` | **PENDIENTE** | Instalar y configurar Tailscale en PC y móvil para acceso 4G/5G a ThundeRemote | - | Por hacer: instalar Tailscale en PC y movil. |
| `P2` | **PENDIENTE** | Definir e implementar encendido WoL desde fuera de casa (router o puente 24/7) | - | Por hacer: revisar capacidades del router o definir puente 24/7. |
| `P3` | **PENDIENTE** | Verificar flujo de inicio de sesión Windows tras WoL para ThunderRemote_AutoStart.vbs | - | Por hacer: comprobar si el equipo pide PIN/contrasena al arrancar. |
