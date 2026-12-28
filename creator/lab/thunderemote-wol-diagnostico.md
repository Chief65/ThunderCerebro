# Diagnóstico Wake-on-LAN (WoL) — ThunderRemote [CLAVE: DESPERTAR]

**Fecha:** 2026-12-28  
**Palabra clave de sesión:** `DESPERTAR`  
**Conversación activa:** `7e2e96c1-1418-4dcb-85ed-e6133b18787b`  
**Equipo:** Portátil MSI GV62 7RD (`Micro-Star International Co., Ltd. MS-16J9 REV:1.0`, Windows 11 Home `22000`)  
**Objetivo:** Conseguir que `thunderemote` encienda el PC por Wake-on-LAN.

---

## 1. Síntoma actual
- Al apagar el PC (estado S5), **el LED del puerto LAN no se queda encendido**.
- Anteriormente **sí funcionó una vez**, pero dejó de funcionar después de realizar cambios en la configuración.
- Nota adicional del Sr Ramos: al poner el equipo en modo Suspensión (S3), la pantalla no vuelve a encenderse y requiere apagado forzado.

---

## 2. Estado verificado del sistema (2026-12-28)
- **Adaptador de red:** `Qualcomm Atheros AR8171/8175 PCI-E Gigabit Ethernet Controller (NDIS 6.30)`
- **Driver:** Versión `2.1.0.27` (`9/18/2017`), proveedor `Qualcomm Atheros` (`oem15.inf`)
- **Propiedades avanzadas del adaptador:**
  - `Wake on magic packet` (`*WakeOnMagicPacket`): **Enabled** (`1`)
  - `Wake on pattern match` (`*WakeOnPattern`): **Enabled** (`1`)
  - `Shutdown Wake Up` (`ShutdownWake`): **Enabled** (`1`)
  - `Energy Efficient Ethernet` (`*EEE`): **Disabled** (`0`)
  - `ARP Offload` (`*PMARPOffload`): **Enabled** (`1`)
  - `NS Offload` (`*PMNSOffload`): **Enabled** (`1`)
  - `Ecma`: **Disabled** (`0`)
- **Registro / Energía Windows:**
  - `PnPCapabilities`: `0`
  - `powercfg /devicequery wake_armed`: incluye la tarjeta `Qualcomm Atheros AR8171/8175`
  - `HibernateEnabled`: `1`
  - `HiberbootEnabled` (Fast Startup / Inicio Rápido): `0` (Desactivado; `powercfg /a` reporta Fast Startup deshabilitado por política del sistema)
  - `PCI Express Link State Power Management (ASPM)`: `0x00000000` (Off en AC y DC)
  - Estados de suspensión soportados: `Standby (S3)`, `Hibernate (S4)`

---

## 3. Hipótesis principales y próximos pasos al retomar
1. **Prueba con Inicio Rápido (`HiberbootEnabled = 1`) / S4 híbrido:**
   - Si Windows estaba en Inicio Rápido activado la vez que funcionó, al apagar entraba en S4 híbrido en lugar de S5 puro. Desactivarlo (`0`) puede haber hecho que el EC del MSI GV62 7RD corte la alimentación al puerto LAN en S5.
2. **Revisar BIOS (`DEL` al arrancar; menú oculto MSI: `Ctrl Der + Shift Der + Alt Izq + F2`):**
   - Verificar `ErP / EuP` = `Disabled` y opciones de `Wake on LAN` / `Resume by PCI-E`.
   - Probar siempre con el cargador (AC) conectado.
3. **Revisar qué cambios concretos se hicieron tras la vez que funcionó** (driver, registro, BIOS, plan de energía, router/cable).
4. **Prueba en S3 (Suspensión):** comprobar solo si el LED LAN queda encendido durante S3 (teniendo en cuenta el fallo de que la pantalla no despierta tras S3).

---

## 4. Resolución final verificada (2026-12-28) — CASO RESUELTO
- **Estado:** **EXITOSO / RESUELTO**
- **Causa raíz:** La opción **`Wake-up on LAN`** en la BIOS del portátil MSI GV62 7RD (`MS-16J9 REV:1.0`) estaba deshabilitada.
- **Proceso de verificación:**
  1. `W1` (**EXITO**): Captura en vivo con `wol_diag.py` confirmó llegada del Magic Packet desde ThundeRemote (`192.168.1.12` -> UDP puerto 9, 102 bytes, MAC `30:9C:23:16:22:A2`). Se descartó fallo de app móvil y red local.
  2. `W2` (**EXITO**): En Hibernación (**S4**) con cargador AC conectado, el LED LAN permanecía encendido y WoL encendía el equipo.
  3. `W4` (**EXITO**): Tras activar **`Wake-up on LAN = Enabled`** en la BIOS MSI, se realizó apagado total (**S5 puro**, con `HiberbootEnabled = 0`). El LED del puerto LAN permaneció encendido y ThundeRemote encendió el portátil correctamente por WoL.
  4. `W3` y `W5` (**DESCARTADA**): No fueron necesarias al quedar resuelto en S5 puro desde BIOS sin requerir Inicio Rápido ni cambios de driver.
- **Configuración operativa resultante:**
  - BIOS MSI: `Wake-up on LAN = Enabled`
  - Windows NIC (`Qualcomm Atheros AR8171/8175`): `*WakeOnMagicPacket=1`, `*WakeOnPattern=1`, `ShutdownWake=1`, `*EEE=0`, `PnPCapabilities=0`
  - Energía Windows: `HiberbootEnabled=0`, `powercfg /devicequery wake_armed` incluye el adaptador LAN.
  - Requisito físico: cable Ethernet conectado y cargador AC conectado.
