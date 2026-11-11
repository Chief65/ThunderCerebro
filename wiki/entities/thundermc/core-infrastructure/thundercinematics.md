# ThunderCinematics (Motor Desacoplado de Cinemáticas & Animaciones de Cámara)

**Módulo**: Infraestructura de Eventos & Bosses ThunderMC  
**Target**: Paper 1.21.11 / Geyser & Floodgate  
**Dependencias**: Paper API 1.21.1, Adventure API, JOML 1.10.8  
**Ubicación**: `creator/lab/ThunderCinematics/` -> `creator/output/plugins/ThunderCinematics-1.0.0.jar`

---

## 1. Propósito y Filosofía de Aislamiento
Plugin desacoplado diseñado para orquestar cinemáticas inmersivas in-world (invocación de jefes, eventos globales, finales de mazmorra, intros de eventos).
1. **Control de Cámara Cinemática Seguro**: Pasa a los jugadores a `GameMode.SPECTATOR` temporal sin riesgo de soft-locks.
2. **Trayectorias Suavizadas**:
   - `OrbitCameraPath`: Movimientos orbitales fluidos con interpolación Ease-In-Out coseno alrededor de un punto focal (`focalPoint`).
   - `DollyCameraPath`: Desplazamientos lineales y plongées con cálculo dinámico de `yaw` y `pitch` mirando siempre al objetivo.
3. **Screen Trauma / Shake**: Sacudidas aleatorias de alta frecuencia ante impactos de rayos o rugidos de jefes.
4. **Seguridad Absoluta (Fail-Safe)**:
   - Respaldo de estado previo (`PlayerStateBackup`): guarda `GameMode`, posición original, velocidades de caminar/volar, invulnerabilidad y efectos de poción.
   - En caso de desconexión (`PlayerQuitEvent`), muerte o deshabilitación del plugin, los jugadores son restaurados inmediatamente a su estado Vanilla seguro.

---

## 2. Escena de Ejemplo: `boss_summon` (5 Segundos / 100 Ticks)

```mermaid
sequenceDiagram
    autonumber
    actor Player as Espectador
    participant TC as ThunderCinematics
    participant Scene as BossSummonScene
    participant World as Mundo (Builds)

    Player->>TC: /cinematic test
    TC->>Player: Respalda estado, activa invulnerabilidad, Spectator & Blindness flash
    TC->>Scene: onStart() -> Spawnea Avatar del Boss (-2.2m bajo tierra) con armadura Netherite
    loop 100 Ticks de Cinemática
        TC->>Player: Teleporta cámara a lo largo del arco orbital suave
        Note over Scene,World: Ticks 0-35: Glifo ritual en suelo + 1er Rayo cósmico (Tick 20) + Camera Shake
        Note over Scene,World: Ticks 35-50: 2do Rayo + Grieta de lava y humo + Plunge de cámara
        Note over Scene,World: Ticks 50-65: 3er Rayo mayor + Rugido de Warden + Ascenso del Coloso desde la tierra
        Note over Scene,World: Tick 65: Shockwave de fuego/tótem + Title épico de "IGNIS EL DESTRUCTOR"
    end
    Scene->>World: Despawn atómico de entidades temporales
    TC->>Player: Blindness flash + Restauración a Survival/posición original + Mensaje de combate
```

---

## 3. Comandos de Administración
- `/cinematic test`: Ejecuta la cinemática de invocación de jefe frente al bloque que esté mirando el jugador.
- `/cinematic play <escena> [radio]`: Reproduce la escena para todos los jugadores en un radio determinado (ej. `/cinematic play boss_summon 40`).
- `/cinematic stop`: Detiene forzosamente cualquier cinemática activa y restaura a los jugadores.

---

## 4. API para Integración (`ThunderBosses`)
```java
// Ejecutar cinemática al invocar a un boss
CinematicAPI.play("boss_summon", bossSpawnLocation, nearbyPlayers, () -> {
    // Callback: La cinemática terminó, spawnear la entidad real de MythicMobs
    mythicMob.spawn(bossSpawnLocation);
});
```
