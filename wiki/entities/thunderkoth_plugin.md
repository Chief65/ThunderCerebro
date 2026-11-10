# ThunderKotH - Prototipo de King of the Hill con Cinemática, FancyNpcs y FancyHolograms

**Tipo**: Entidad / Plugin Custom Bukkit-Paper  
**Versión**: 1.0.0 (Actualizada)  
**Compatibilidad**: Minecraft Java 1.21.1+ (Paper / Purpur)  
**Ubicación de Código**: [`creator/lab/ThunderKoth/`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/lab/ThunderKoth/)  
**Binario Compilado**: [`creator/output/plugins/ThunderKoth-1.0.0.jar`](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/output/plugins/ThunderKoth-1.0.0.jar)  
**Despliegue Remoto**: Servidor de Pruebas (`ymykh9qy.274758bd`)

---

## 1. Arquitectura y Nuevos Componentes

1. **Barrera Holográfica con Displays (`ZoneBoundaryDisplay`)**:
   - Reemplaza por completo el sistema de partículas perimetrales por entidades nativas `BlockDisplay`.
   - Modela 4 paredes de cristal láser rasantes a nivel de suelo (`+0.02` a `+0.55`) con grosor ultra-fino (`0.05`).
   - **Estado pasivo / sin captura**: Bloque `LIME_STAINED_GLASS` con brillo glow verde (`Color.LIME`).
   - **Estado de captura activa**: Cambia instantáneamente a `RED_STAINED_GLASS` con brillo glow rojo (`Color.RED`).
   - **Estado de disputa**: Cambia a `ORANGE_STAINED_GLASS` con brillo glow naranja.
   - Cero partículas flotantes, nula sobrecarga de red y estética limpia de campo de fuerza.

2. **Estandarte Central (`KothFlag`)**:
   - Estandarte fijo central desplegado con `ItemDisplay` orientado permanentemente hacia la perspectiva del jugador (`Billboard.VERTICAL`).
   - Sin animaciones complejas de mástil:
     - **Verde (`LIME_BANNER`)**: Cuando el punto está libre y en espera.
     - **Rojo (`RED_BANNER`)**: Cuando un jugador lo está conquistando activamente.
     - **Naranja (`ORANGE_BANNER`)**: Cuando hay dos o más rivales disputándolo.

3. **NPC Gladiador (`InitiationCinematic`)**:
   - Skin oficial precargada con firma de sesión Mojang (`GladiatorSkin`).
   - **Sin Nametag**: Eliminado el texto flotante para una cinemática cinematográfica limpia.
   - **Mirada Dinámica**: Durante su crecimiento y secuencia en el centro, el NPC orienta su mirada continuamente hacia el jugador más cercano.
   - Emerge en el centro, escala de `0.8x` a `2.3x`, alza el cuerno (`GOAT_HORN`), detona el sonido de asedio, el rayo y se desvanece en implosión de partículas.

4. **Holograma FancyHolograms**:
   - Fondo totalmente transparente (`Color.fromARGB(0, 0, 0, 0)`).
   - Nombre del capturador en formato grande, nítido y blanco brillante.

---

## 2. Comandos

| Comando | Permiso | Descripción |
|---|---|---|
| `/koth pos1` | `thunderkoth.admin` | Esquina 1 de la zona de captura |
| `/koth pos2` | `thunderkoth.admin` | Esquina 2 de la zona de captura |
| `/koth setcenter` | `thunderkoth.admin` | Centro del KotH (estandarte y holograma) |
| `/koth start [quick]` | `thunderkoth.admin` | Inicia el evento (con cinemática o directo) |
| `/koth stop` | `thunderkoth.admin` | Detiene el evento y retira displays |
| `/koth status` | `thunderkoth.admin` | Estado en vivo y coordenadas de zona |
| `/koth reload` | `thunderkoth.admin` | Recarga de configuración |
