# ⚔️ Pack MythicMobs de Lerfing (`Lerfing_Essential_Mobs`, `Lerfing_Skills_ES`, `Bullets`)

- **Categoría**: Librería de Mobs, Jefes, Habilidades y Proyectiles-Entidad (MythicMobs)
- **Servidor**: ThunderMC Survival (`ymykh9qy.575c7473`) — Alojado en `/plugins/MythicMobs/mobs/AAPRUEBAS/` y `/plugins/MythicMobs/skills/`
- **Fuentes Locales (`raw/`)**:
  - [`raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Essential_Mobs.yml`](file:///C:/Users/PC/Desktop/ThunderCerebro/raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Essential_Mobs.yml) (255 Mobs)
  - [`raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Skills_ES.yml`](file:///C:/Users/PC/Desktop/ThunderCerebro/raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Skills_ES.yml) (165 Skills en español)
  - [`raw/thunderia/MythicMobs_Lerfing_Pack/Bullets.yml`](file:///C:/Users/PC/Desktop/ThunderCerebro/raw/thunderia/MythicMobs_Lerfing_Pack/Bullets.yml) (29 Bullets / Proyectiles)
- **Desglose Técnico Completo**: [[wiki/sources/lerfing-essential-mobs-pack|Desglose de Fuente: Pack Custom MythicMobs de Lerfing]]
- **Parte de**: [[wiki/entities/thundermc/mobs-mazmorras|Mobs y Jefes de Mazmorras]] | [[wiki/entities/thundermc/ecosistema-plugins|Ecosistema Plugins ThunderMC]]

---

## 🎯 1. Propósito Operativo en ThunderMC

El pack de **Lerfing** actúa como el **arsenal modular de mecánicas avanzadas, proyectiles mágicos (`Bullets`) y plantillas de jefes/mobs** dentro del motor de MythicMobs del servidor Survival. Permite dotar a cualquier jefe o mob de mazmorra de ataques elementales complejos (terremotos, lluvias de espadas flotantes, rayos telegrafiados, tornados con succión gravitatoria, estalactitas, nebulosas y cambios de postura) simplemente invocando las skills de `Lerfing_Skills_ES.yml` o los proyectiles de `Bullets.yml`.

---

## 🧩 2. Resumen de Componentes Clave para Diseño de Jefes

### 2.1 Proyectiles-Entidad Listos para Usar (`Bullets.yml`)
Invocables mediante `- summon{type=<bullet>}` o directamente a través de sus metaskills en `Lerfing_Skills_ES.yml`:
- **Tierra / Roca**: `dirt_wave` (terremoto con knock-up), `fire_dirt_wave` (terremoto ígneo), `dripstone_bullet` (estalactita que cae 20 bloques desde el cielo).
- **Hielo**: `ice_bullet` (bloque de hielo que ralentiza y daña), `giant_ice_bullet` (`GIANT` invertido con hielo que levita y se lanza explotando), `ice_rain` (lluvia de granizo).
- **Rayo**: `lightning_bullet` (aviso en el suelo de 40 ticks + descarga eléctrica de `11` dmg con anillos de chispas).
- **Armas y Cristales Flotantes (`Dinnerbone` Trick)**:
  - `sword_bullet` (espada de oro que levita y se clava en el suelo).
  - `demon_sword_bullet` (espada de netherita que levita y se lanza como misil hacia el jugador).
  - `giant_sword_bullet` (`GIANT` invertido con espada de oro colosal).
  - `crystal_bullet` (fragmento de amatista levitante).
- **Viento / Tornados**: `tornado_bullet` (perseguidor), `tornado_slow_bullet` (anillos/oleadas), `hurricane_wave_bullet` (abanico de viento), `harmless_hurricane` y `hurricane_bullet` (tornados gigantes de 12 anillos verticales con succión progresiva).
- **Nubes, Fuego y Niebla**: `cloud_bullet`, `dark_cloud_bullet` (aplica Wither), `blue_fire_bullet` (llamas azules de almas), `ghost_mist` (niebla de sculk), `blaze_bullet` (fuego flotante que dispara).
- **Tótems y Explosivos**: `totem_bullet` (cristal del End que dispara perdigonadas), `totem_laser` (Evoker con `enderbeam`), `totem_healing` (Witch que cura `@parent`), `explosion_bullet`, `explosion_bullet_launch`, `explosion_bullet_instant_launch`.

### 2.2 Bloques de Skills Reutilizables (`Lerfing_Skills_ES.yml`)
- **Combate físico y movilidad**: `dynamic_entry_mob`, `endure_mob`, `super_smash_attack`, `circular_slash_mob`, `raging_tornado`, `dimension_slash_mob`, `gravitas`, `playerCrit`, `eat_apple` (cura 20% HP con animación de manzana dorada), `sidestep_left`/`right`, `playerBigLeapToward`/`Away`/`Upward`.
- **Combate elemental con Bullets**:
  - *Tierra*: `ground_slam`, `tremors`, `fire_ground_slam`, `dripstone_smasher`, `dripstone_wave`.
  - *Hielo*: `ice_bullets`, `ice_explode`, `ice_explode2`, `ice_bombs`, `ice_rain`, `freeze_time`.
  - *Rayo*: `lightning_strike_mob`, `lightning_storm_mob`, `targeted_lightning`, `lightning_line_mob`, `lightning_chase`, `guardian_lightning`.
  - *Espadas/Cristales*: `holy_sword_rain`, `defensive_sword_rain`, `golden_sword_fall`, `giant_sword_rain`, `defensive_crystal_rain`, `demon_sword_summon`, `demon_sword_assault`, `demon_sword_encirclement`.
  - *Viento/Nubes*: `tornado_bullets`, `tornado_circle`, `tornado_waves`, `hurricane_wave`, `cloud_summon`, `reaper_clouds`.

---

## ⚠️ 3. Reglas de Seguridad antes de Usar en Producción (Red Teaming)

1. **Inicializar `stance neutral` al spawnear**: Las skills que tienen condición `- stance neutral` (`normal_fireball`, `giga_fireball`, `lightning_strike_mob`, `lightning_storm_mob`, `targeted_lightning`, `lightning_line_mob`, `lightning_chase`, `planet_fireball_wave`, etc.) **nunca se activarán** a menos que el mob tenga `- setstance{stance=neutral} @self ~onSpawn`.
2. **Evitar las 4 skills rotas de `MegaBoss6` sin parchar `Bullets.yml`**: `super_blue_flames_spread`, `final_boss_hurricane_attack`, `explosive_nebula` y `demon_sword_*_final` llaman a bullets inexistentes (`super_blue_fire_bullet`, `final_boss_hurricane`, `explosion_bullet_final_boss`, `demon_sword_bullet_highdmg`).
3. **No usar `reaper_clouds` sin cambiar su targeter**: Actualmente spawnea las nubes en `@Location{location=-22,-20,-227,0,0}`. Debe cambiarse a `@Self` o `@Target`.
4. **Cuidado con `SuperCreeperExplode` y `GiantJump`**: Usan `explosion{yield=8}` sin `bd=false`; requieren región de WorldGuard con `other-explosion: deny`.
