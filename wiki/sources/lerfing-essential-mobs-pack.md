# Desglose de Fuente: Pack Custom MythicMobs de Lerfing (`Lerfing_Essential_Mobs`, `Lerfing_Skills_ES`, `Bullets`)

- **Archivos Fuente Inmutables (`raw/`)**:
  - [`raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Essential_Mobs.yml`](file:///C:/Users/PC/Desktop/ThunderCerebro/raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Essential_Mobs.yml) (8.089 líneas | 165.630 bytes | **255 Mobs**)
  - [`raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Skills_ES.yml`](file:///C:/Users/PC/Desktop/ThunderCerebro/raw/thunderia/MythicMobs_Lerfing_Pack/Lerfing_Skills_ES.yml) (3.328 líneas | 127.282 bytes | **165 Skills traducidas al español**)
  - [`raw/thunderia/MythicMobs_Lerfing_Pack/Bullets.yml`](file:///C:/Users/PC/Desktop/ThunderCerebro/raw/thunderia/MythicMobs_Lerfing_Pack/Bullets.yml) (977 líneas | 30.941 bytes | **29 Proyectiles-Entidad / Bullets**)
- **Ubicación Remota en Servidor Survival (`ymykh9qy.575c7473`)**:
  - `/plugins/MythicMobs/mobs/AAPRUEBAS/Lerfing_Essential_Mobs.yml`
  - `/plugins/MythicMobs/skills/Lerfing_Skills_ES.yml`
  - `/plugins/MythicMobs/mobs/AAPRUEBAS/Bullets.yml`
- **Autor Original del Pack**: Lerfing (adaptado y traducido al español en `Lerfing_Skills_ES.yml` a partir del universo original *Cosmalverse / Planet Origin*).
- **Entidad Relacionada**: [[wiki/entities/thundermc/lerfing-essential-mobs-pack|Pack MythicMobs Lerfing (Mobs, Skills & Bullets)]] | [[wiki/entities/thundermc/mobs-mazmorras|Mobs y Jefes de Mazmorras]]

---

## 1. Arquitectura Técnica del Pack (Patrón Caster → Skill → Bullet)

El pack de Lerfing implementa una arquitectura modular de **3 capas** en MythicMobs:

1. **Capa de Entidades (`Lerfing_Essential_Mobs.yml`)**: Define 255 criaturas divididas en mobs genéricos mejorados, patrullas/escuadrones con monturas (`mount`), mercenarios contratables, 8 MiniBosses de tipo *Evergaol*, 6 MegaBosses de mazmorra, 70+ mobs de mazmorra por bioma/temática y variantes *Origin* de alto nivel (Lvl 65–80).
2. **Capa de Habilidades (`Lerfing_Skills_ES.yml`)**: Define 165 metaskills con mensajes de combate en español (`» <caster.name>&f ha lanzado...`), telegrafiado visual/sonoro (`GLOWING`, `SLOW`, sonidos vanilla), control de posturas (`stance neutral` / `stance casting`) para evitar solapamiento de casteos, y escalado dinámico por cantidad de jugadores (`boss_players1` a `boss_players5`).
3. **Capa de Proyectiles-Entidad (`Bullets.yml`)**: En lugar de depender únicamente del proyectil matemático de MythicMobs (`missile`/`projectile`), el pack invoca entidades invisibles e invulnerables (`SILVERFISH`, `ZOMBIE` con nombre `Dinnerbone`, `GIANT`, `WITHER_SKELETON`, `EVOKER`, `WITCH`, `BREEZE`, `ENDERMAN`) mediante `- summon{type=<bullet>}`. El lanzador manipula la trayectoria de estos "bullets" usando `@Children` con mecánicas `- throw` o `- pull`, o deja que el propio bullet ejecute daño periódico (`~onTimer`) y se autoelimine (`- remove{delay=...} @self ~onSpawn`).

---

## 2. Catálogo Completo de `Bullets.yml` (29 Proyectiles-Entidad)

Todos los proyectiles tienen por defecto `Collidable: false`, `KnockbackResistance: 1.0`, `PreventMobKillDrops: true`, `PreventOtherDrops: true` y `FALL 0` (salvo excepciones indicadas).

| # | ID del Bullet | Tipo Base / Disfraz o Equipo | Daño / Efecto Principal | Ciclo de Vida (`remove`) | Descripción y Mecánica |
|---|---|---|---|---|---|
| 1 | `Test_Bullet` | `SILVERFISH` (Invisible) | `2` dmg cada 5t (`r=3`) | 200t (10s) | Plantilla base de depuración con partículas `block_crack` de tierra. |
| 2 | `dirt_wave` | `SILVERFISH` (Invisible) | `8` dmg + `throw{v=3;vy=4}` cada 5t (`r=3`) | 50t (2.5s) | Onda sísmica terrestre (`ground_slam`, `tremors`). Lanza por los aires al contacto. |
| 3 | `ice_bullet` | `SILVERFISH` + Disguise `FALLING_BLOCK PACKED_ICE` | `5` dmg + `SLOW 4` (30t) cada 5t (`r=3`) | 90t (4.5s) | Bloque de hielo compacto con alto DPS y ralentización severa. |
| 4 | `ruin_bullet` | `SILVERFISH` + Disguise `DROPPED_ITEM CHORUS_FLOWER` | `4` dmg cada 5t (`r=2`) | 140t (7s) | Salta con `SLOW_FALLING` y partículas `reverse_portal`. Usado en `corrupted_nebula`. |
| 5 | `lightning_bullet` | `SILVERFISH` (Invisible) | `11` dmg a los 40t (`r=4`) | 57t (~2.85s) | Telegrafía con partículas amarillas en el suelo durante 2s (40t) y descarga un rayo con anillos `electric_spark`. |
| 6 | `sword_bullet` | `ZOMBIE` (`&5Dinnerbone`, `GOLDEN_SWORD` en mano) | `6` dmg cada 10t tras 30t (`r=3`) | 80t (4s) | Levita 70t invertido (parece una espada dorada flotando punta abajo) y se clava contra el suelo (`jump{v=-5;delay=70}`). |
| 7 | `demon_sword_bullet` | `ZOMBIE` (`&5Dinnerbone`, `netherite_sword` en mano) | `5` dmg cada 5t tras 40t (`r=2`) | 118t (~5.9s) | Levita 80t con `SLOW_FALLING` y a los 90t se lanza a toda velocidad (`leap{v=600} @target`) hacia el jugador. |
| 8 | `cloud_bullet` | `SILVERFISH` (Invisible) | `3` dmg cada 20t (`r=6`) | 400t (20s) | Nube blanca persistente (`particle=cloud`) de negación de área. |
| 9 | `dark_cloud_bullet` | `SILVERFISH` (Invisible) | `2` dmg + `WITHER 0` (40t) cada 20t (`r=6`) | 400t (20s) | Nube negra (`redstone #000000`) que aplica Wither en área. |
| 10 | `tornado_bullet` | `SILVERFISH` (Invisible, `movetowardstarget`) | `2` dmg cada 10t (`r=2`) + `leap{v=20} @target` cada 5t | 400t (20s) | Remolino perseguidor con partículas `sweep_attack`. |
| 11 | `tornado_slow_bullet` | `SILVERFISH` (Invisible, `SLOWNESS 5`) | `3` dmg cada 10t (`r=2`) | 500t (25s) | Remolino semi-estático para anillos y oleadas (`tornado_circle`, `tornado_waves`). |
| 12 | `hurricane_wave_bullet` | `SILVERFISH` (Invisible, `SLOWNESS 5`) | `4` dmg cada 10t (`r=3`) | 200t (10s) | Proyectil de viento para el abanico frontal de `hurricane_wave`. |
| 13 | `totem_bullet` | `WITHER_SKELETON` + Disguise `ENDER_CRYSTAL` (Vulnerable, 10 HP) | 5× `shoot{type=snowball;damage=20}` cada 60t | Al morir | Cristal corrupto estático que dispara perdigonadas de bolas de nieve cada 3s. |
| 14 | `totem_laser` | `EVOKER` (Vulnerable, 10 HP) | `enderbeam` continuo + `3` dmg cada 40t `@target` | Al morir | Tótem láser que rastrea al jugador con rayo de cristal del End. |
| 15 | `totem_healing` | `WITCH` (Vulnerable, 10 HP) | `enderbeam` + `heal{amount=10} @parent` cada 20t | Al morir | Tótem chamánico que cura 10 HP/s al jefe que lo invocó (`@parent`). |
| 16 | `harmless_hurricane` | `BREEZE` (500 HP, pierde 100 HP/s) | Sin daño directo; `pull` y `throw{vy=4..5}` (`r=6..27`) | ~5s (por autodaño) | Tornado gigante de 12 anillos verticales que succiona y lanza por los aires causando daño por caída. |
| 17 | `hurricane_bullet` | `SILVERFISH` (2.500 HP, pierde 100 HP/s, BossBar `&9Hurricane`) | `2` dmg/s (`r=7`) + succión/lanzamiento (`r=6..18`) | 25s (por autodaño) | Tornado gigante letal con BossBar propia y 12 anillos de partículas. |
| 18 | `blaze_bullet` | `BLAZE` (Invisible, 25 HP, `Damage: 30`) | IA nativa de Blaze (bolas de fuego) | 400t (20s) | Fuego flotante que dispara ráfagas de Blaze antes de desaparecer. |
| 19 | `explosion_bullet` | `SILVERFISH` + Disguise `PRIMED_TNT` | Explosión a los 80t: `16`/`8`/`4`/`2` dmg escalonado (`r=2..7`) | 83t (~4.15s) | TNT con caída lenta que detona a los 4s (`explosion{yield=2}`). |
| 20 | `explosion_bullet_launch` | `ENDERMAN` + Disguise `PRIMED_TNT` (100 HP) | Ejecuta `skill{s=cannonlaunch}` cada 40t | Tras `cannonlaunch` | TNT giratoria que tras cargar salta a velocidad extrema (`leap{v=910..1810}`) hacia el jugador y explota. |
| 21 | `explosion_bullet_instant_launch` | `ENDERMAN` + Disguise `PRIMED_TNT` (100 HP) | Ejecuta `skill{s=cannonlaunch}` `~onSpawn` | Tras `cannonlaunch` | Variante instantánea de lanzamiento de TNT teledirigido. |
| 22 | `blue_fire_bullet` | `SILVERFISH` (Invisible) | `3` dmg + `ignite{ticks=40}` cada 20t (`r=5`) | 400t (20s) | Llamas azules (`soul_fire_flame`) de área persistente. |
| 23 | `ghost_mist` | `SILVERFISH` (Invisible) | `5` dmg cada 15t (`r=5`) | 600t (30s) | Niebla de almas (`sculk_soul`) de alto daño sostenido durante 30s. |
| 24 | `dripstone_bullet` | `SILVERFISH` (1 HP, `FALL 10`, `POINTED_DRIPSTONE` HEAD) | `teleportY{y=20}` al spawnear; `8` dmg (`r=3`) `~onDeath` | Al caer y morir | Estalactita que se teletransporta 20 bloques arriba, cae y al morir por daño de caída daña en área. |
| 25 | `crystal_bullet` | `ZOMBIE` (`&5Dinnerbone`, `amethyst_cluster` HEAD) | `10` dmg cada 10t tras 30t (`r=3`) | 80t (4s) | Fragmento de amatista que levita 70t y se estrella contra el suelo. |
| 26 | `fire_dirt_wave` | `SILVERFISH` (Invisible) | `8` dmg + `ignite{ticks=60}` + `throw{v=3;vy=4}` cada 5t (`r=3`) | 30t (1.5s) | Onda sísmica ígnea usada en `fire_ground_slam`. |
| 27 | `giant_ice_bullet` | `GIANT` (`&5Dinnerbone`, `PACKED_ICE` en mano) | Levita 100t, `leap{v=600}` a los 100t y explota (`yield=6`, `16..2` dmg) a los 132t | 134t (6.7s) | Témpano gigante usado por el *Frost Giant King* (`ice_bombs`). |
| 28 | `ice_rain` | `ZOMBIE` (`&5Dinnerbone`, `ice` HEAD, 5 HP) | Salta (`jump{v=2}`) y al morir hace `5` dmg + `SLOW 1` (`r=3`) | 160t (8s) o `~onDeath` | Granizo aéreo invocado en lluvia sobre el objetivo. |
| 29 | `giant_sword_bullet` | `GIANT` (`&5Dinnerbone`, `golden_sword` en mano) | Levita 70t (`level=10`), cae (`jump{v=-4}`) y hace `16` dmg cada 2t (`r=7`) | 100t (5s) | Espada colosal dorada para `giant_sword_rain`. |

---

## 3. Catálogo Estructurado de `Lerfing_Skills_ES.yml` (165 Skills)

Las 165 habilidades están comentadas y con mensajes de chat traducidos al español:

### 3.1 Habilidades Cuerpo a Cuerpo, Posturas y Movilidad (L1–L1048)
- **Ataques físicos y especiales**:
  - `dynamic_entry_mob` (CD: 10s): *"Entrada relámpago"* — Carga frontal con `SPEED 12`, daña (`7`) y lanza por los aires en cono (`@LivingInCone{a=30;r=5}`).
  - `endure_mob` (CD: 10s): *"Resistencia"* — Equipa escudo en cabeza y otorga `DAMAGE_RESISTANCE 3` y `FIRE_RESISTANCE 3` durante 4s.
  - `super_smash_attack` + `super_smash_attack_hit_confirm` (CD: 6s): *"Golpe demoledor"* — Sonido de yunque, salto hacia el objetivo, levantamiento y explosión encadenada (`6` dmg en `r=15`).
  - `gravitas` (CD: 10s): *"Gravedad"* — Pulso gravitatorio de 4 ondas (`dragon_breath` en esfera `r=8`) que empuja hacia abajo (`velocityY=-5`), ralentiza y daña (`3`×4).
  - `circular_slash_mob` (CD: 5s): *"Gran corte giratorio"* — Giro con fuego, levitación breve y explosión circular (`9` dmg en `r=8`).
  - `raging_tornado` (CD: 5s): *"Vórtice"* — Giro rápido con `SPEED 10` y 6 pulsos de `4` dmg (`r=3`).
  - `dimension_slash_mob` + `dimensionSlash` (CD: 11s): *"Corte dimensional"* — Dispara proyectil invisible de corto alcance (`md=8`) que al impactar encadena 10 cortes mágicos con empuje continuo.
  - `sonic_boom_mob`: *"Estallido sónico"* — Misil de media distancia (`12..50` bloques) que reutiliza `blastHomer_TICK`/`blastHomer_HIT`.
  - `playerCrit` (CD: 7s): Salto corto + golpe crítico (`basedamage{m=2.0}`) con partículas `crit`.
  - `soul_fire` (CD: 0s): 4 ticks de `1` de daño verdadero (`ignoreArmor=true`) cada 20t; ideal para `~onAttack`.
- **Movilidad y Evasión**:
  - `SmallJump`, `LargeJump`, `BackAttack`, `Evade` (teleport aleatorio 3 bloques), `sidestep_left`, `sidestep_right`, `GiantJump` (4 saltos ascendentes + `explosion{yield=8}` al caer), `GuardianLeap`, `batAttack`, `playerJumpRun`, `walkBack`, `leapIntroEscape`, `playerBigLeapToward`, `playerBigLeapToward2`, `playerBigLeapAway`, `vexBigLeapAway`, `playerBigLeapUpward`, `playerJumpUp`.
- **Control y Proyectiles de Utilidad**:
  - `shoot_web` + `web_target` (CD: 5s): *"Ataque de telaraña"* — Misil que inflige `7` dmg y encierra en `prison{material=WEB;duration=40}`.
  - `pull_shot` + `pull_shot_hit` (CD: 4s): Dispara `enderpearl` (`30` dmg) que atrae al objetivo (`pull{velocity=12}`).

### 3.2 Alientos, Bolas de Fuego, Misiles y Arquería
- **Fuego y Alientos**:
  - `flamethrower_mob` (CD: 10s): *"Aliento ígneo"* — Equipa `dragon_head` en offhand y lanza 6 pulsos de daño (`3`×5 + `2`) e ignición en cono de 45° (`r=6`).
  - `FlameSpit` (CD: 5s) e `IceSpit` (CD: 5s): Alientos elementales en cono/radio.
  - `fireball_generic`, `extreme_fireball`, `normal_fireball` (con `stance neutral`), `normal_fireball2`, `giga_fireball`, `generic_fireball`, `fireball_barrage` (13 bolas de fuego en salto hacia atrás), `mini_fireball_barrage` (6 bolas de fuego).
  - Variantes de Ghast y Jefe Final: `ghast_fireball`, `ghast_dragon_fireball`, `ghast_blaze_fireball`, `ghast_tnt_fireball`, `super_normal_fireball`, `super_giga_fireball`, `planet_fireball_wave` (abanico de 15 bolas de fuego).
- **Misiles Teledirigidos y Ráfagas de Flechas**:
  - `soul_blast_mob` / `final_soul_blast_mob` + `blastHomer` / `blastHomer_TICK` / `blastHomer_HIT`: *"Ráfaga de almas teledirigida"* — Dispara 13 misiles perseguidores (`v=70`, `4` dmg + explosión visual por impacto).
  - `future_sight_mob` (CD: 10s): *"Visión del futuro"* — Salto atrás + flecha de alta velocidad (`damage=58`).
  - `SkullBarrage` (3 cráneos de Wither), `shulkerTurret` (16 voleas de flechas), `ArrowBarrage` (12 flechas rápidas con `damage=15`).

### 3.3 Curación, Pociones y Explosiones Especiales
- `eat_apple` (CD: 9s): *"Manzana dorada"* — Equipa `golden_apple` en offhand, reproduce 10 sonidos de comer + eructo y cura `20%` de la vida máxima (4× `healpercent{m=0.05}`), reequipando `shield` en offhand al terminar.
- `drink_regen_potion` (CD: 25s): *"Poción de combate superior"* — Otorga `ABSORPTION 5` (25s) y `REGENERATION 2` (25s).
- `drink_speed_potion` (CD: 20s): *"Poción de velocidad superior"* — Otorga `SPEED 3` (10s).
- `cripple_potion` (`SLOW 4`), `super_damage_potion` (`HARM 4`), `super_poison_potion` (`POISON 2`), `arakuna_potion` (`POISON 0` por 20s).
- `SuperCreeperExplode`: Cadena brutal de **24 explosiones** (`explosion{yield=8}`) separadas por 5 ticks en `@Origin`.

### 3.4 Magia Basada en Bullets (Tierra, Hielo, Rayo, Espadas, Nubes, Viento, Cristales)
- **Tierra y Estalactitas**: `ground_slam` (anillo de 40 `dirt_wave` lanzados hacia afuera), `tremors` (4 anillos concéntricos de `dirt_wave`), `fire_ground_slam` (anillo de 70 `fire_dirt_wave`), `dripstone_smasher` (5 oleadas de 20 `dripstone_bullet`), `dripstone_wave` (oleada frontal progresiva de `dripstone_bullet`).
- **Hielo**: `ice_bullets` (abanico frontal de 7 `ice_bullet` lanzados con `throw`), `ice_explode` y `ice_explode2` (9 oleadas de 4 `ice_bullet` con giro y dispersión), `ice_bombs` (6 `giant_ice_bullet`), `ice_rain` (12×5 `ice_rain` sobre el objetivo), `freeze_time` (*"Prisión de tiempo congelado"*: aplica `SLOW 6` y `freeze{ticks=300}` en `r=15` con cuenta atrás sonora).
- **Rayo**: `lightning_strike_mob` (20 `lightning_bullet` en `r=20`), `lightning_storm_mob` (10×5 `lightning_bullet`), `targeted_lightning` y `guardian_lightning` (6 `lightning_bullet` sobre `@Target`), `lightning_line_mob` (línea frontal de 10 `lightning_bullet` hasta 31 bloques), `lightning_chase` (20 `lightning_bullet` persiguiendo a `@Target` cada 4t).
- **Espadas y Cristales Flotantes**: `holy_sword_rain` (3 líneas en abanico de `sword_bullet` con 6 repeticiones), `defensive_sword_rain` (60×4 `sword_bullet` mientras retrocede), `golden_sword_fall` (6×4 `sword_bullet` sobre `@Target`), `giant_sword_rain` (30×4 `giant_sword_bullet`), `defensive_crystal_rain` (60×5 `crystal_bullet`), `demon_sword_summon` / `_nokb` / `_1`, `demon_sword_assault` / `_nokb` / `_final`, `demon_sword_encirclement` / `_nokb` / `_final`.
- **Niebla y Viento**: `cloud_summon`, `cloud_summon_self`, `reaper_clouds` (invoca `dark_cloud_bullet`), `tornado_bullets`, `skyking_tornado_bullets`, `tornado_circle` (anillo de 20 `tornado_slow_bullet`), `tornado_waves` (anillo de 10 `tornado_slow_bullet` atraídos repetidamente con `pull @Children`), `hurricane_wave` (abanico de 17 `hurricane_wave_bullet` empujados hacia adelante).
- **Vacío / Nebulosas**: `corrupted_nebula` (20×10 `ruin_bullet` dispersados alrededor del jefe), `explosive_nebula`.

### 3.5 Sistema de Escalado de Jefes, Música y Posturas de Jefe
- **Escalado Dinámico (`boss_players1` a `boss_players5`)**: Evalúa `playersinradius{a=1..5;r=200}` al spawnear el jefe y ajusta su nivel (`setlevel{a=set;l=2..5}`), escalando automáticamente su `Health` y `Damage` según los `LevelModifiers` del mob.
- **Cinemáticas de Inicio y Derrota (`*_music` y `*_defeated1`)**: Ejecutan `stopsound` por comando, reproducen discos de música vanilla (`pigstep`, `otherside`, `cat`, `blocks`, `mellohi`, `strad`, `ward`, `chirp`, `mall`, `5`, `11`) y envían títulos en pantalla (`sendtitle`).
- **Cambios de Postura de Armas**: `crossbow_stance` / `crossbow_stance2` (equipa ballestas dobles, salta y dispara 24–48 flechas, luego salta hacia el jugador con `kbresist_sword` y genera `dirt_wave`), `berserker_stance` / `berserker_stance2` (equipa `kbresist_axe` con `glow{color=GREEN}` y `RESISTANCE 1`, luego retrocede y dispara ballesta), `melee_stance` (alterna entre `Reaper_Axe` con `SPEED 1` y `Reaper_Bow`).

---

## 4. Estructura de Mobs en `Lerfing_Essential_Mobs.yml` (255 Mobs)

### 4.1 Mobs de Superficie, Patrullas y Élite Temáticos (L1–L4312)
- **Vanilla Mejorados y Variantes Elementales**: `Nuclear_Creeper` + `Nuclear_Left_Overs`, `Generic_Zombie`, `Generic_Ghast`, `Generic_Silverfish`, `Generic_Creeper`, `overworld_creeper`, `Generic_Charged_Creeper` + `Super_Creeper_Left_Overs`, `Generic_Drowned`, `Generic_Witch`, `Generic_Spider`, `Ravines_Spider`, `Generic_Skeleton`, `Generic_Wither_Skeleton`, `Generic_Slime`, `Flame_Skeleton`, `Shaman_Undead`, `Greenhorn_Archer`.
- **Caballeros, Campeones y Bandidos**: `Warrior_Of_The_Plains` (*Cave Warrior - Lvl 30*, Miniboss), `Zombie_Knight`, `zombie_dragon` (*Dragon Zombie*, usa `flamethrower_mob`), `sunflower_zombie`, `Electric_Knight` (usa `lightning_storm_mob`), `black_knight`, `black_knight_super`, `Wind_Sword_Master`, `Campfire_Golem`, `Titanic_Golem`, `Hunter_Vindicator`, `Hunter_Vampire_Vindicator`, `Hunter_Pillager`, `Web_Spider`, `Forest_Bandit`, `lightning_evoker` (Miniboss).
- **Escuadrones, Torres y Jinetes**:
  - Facción Geneor/Galford: `skeleton_soldier`, `skeleton_horse_soldier`, `galford_soldier`, `galford_archer`, `Bone_Horse_Jockey` + `Skeleton_Horse_Spit`.
  - Ravagers: `Forest_Ravager`, `Titanic_Ravager`, `Ravager_Jockey` + `Titanic_Ravager_Ride`, `Earth_Ravager` (usa `ground_slam`).
  - Legiones Piglin: `Steel_Legion_Follower` + `Steel_Legion_Follower_Leader`, `cave_camp` + `cave_camp_leader`, `Sword_Piglin` (*Golden Saint*, usa `defensive_sword_rain`).
  - Torre de Pillagers: `Pillager_Tower` + `Pillager_Stack1` a `Pillager_Stack9` (9 Pillagers montados en cadena vertical).
  - Los Cuatro Jinetes: `Four_Horseman_Leader` (usa `demon_sword_encirclement`) + `Four_Horseman_Other` + `Four_Horseman_Mount`.
- **Biomas (Jungla, Desierto, Cerezo/Ninja, Volcán, Pantano, Mansión)**:
  - Oscuridad/Profundidades: `Dark_Blight`, `Dark_Warden` (*Terror of The Dark - Lvl 60*, 620 HP base), `Death_Zombie`, `Gravity_Knight` (usa `gravitas`), `Earth_Slime` (usa `tremors`).
  - Jungla y Tribus: `Jungle_Frog`, `Jungle_Magma_Cube`, `Magma_Cube_Abomination`, `Jungle_Ocelot`, `Tribal_Zombie_Leader` + `Tribal_Zombie_Follower`, `Goblin_Leader` + `Goblin_Follower`.
  - Esqueletos por Rango de Metal: `Bronze_Skeleton` (Lvl 5), `Golden_Skeleton` (Lvl 15), `Iron_Skeleton` (Lvl 30), `Diamond_Skeleton` (Lvl 40).
  - Desfiladero de Cristal (`Glass_Ravines_*`): `Glass_Ravines_Magma_Cube_Upper`, `Glass_Ravines_Magma_Cube`, `Glass_Ravines_Blaze`, `Glass_Ravines_Fish`.
  - Bosque de Cerezos y Cascadas: `Forest_Elf`, `Spring_Essence`, `Glitter_Essence`, `Waterfall_Shulker`, `Cherry_Ninja`, `shrine_ninja`, `pagoda_ninja`, `Cave_Ninja` (usan `future_sight_mob`), `Waterfall_Skeleton`, `Sword_Summoner`, `Sword_Summoner_End`.
  - Pantano y Apariciones: `Poison_Snake`, `Swamp_Orc`, `Swamp_Witch` (usa `drink_regen_potion`), `Mist_Knight` (usa `cloud_summon`), `Zombie_Apparition`, `Apparition_Pillager`, `Apparition_Vindicator`, `evilbat`, `butler`, `living_armor`, `animated_armor`.

### 4.2 Mobs Pasivos, Interactivos y Mercenarios (L4313–L4865)
- **Fauna con Nivel (`Generic_*`)**: `Generic_Cow`, `Generic_Chicken`, `Generic_Sheep`, `Generic_Pig`, `Generic_Rabbit`, `Generic_Dolphin`, `Generic_Strider`, `Generic_Salmon`, `Generic_Tropical`, `Generic_Cod`, `Generic_Turtle`, `Generic_Squid`, `Generic_Glow_Squid`, `Generic_Goat`, `generic_alley`, `Generic_Parrot`, `generic_wolf`, `generic_wolf_tamed`.
- **Objetos de Entorno**: `Regenerating_Bush` + `Regenerating_Bush_Tamed`, `Explosive_Barrel` (barril explosivo al golpearlo), `Crate_Guard`.
- **Mercenarios Contratables (`Mercenary_*`)**: `Mercenary_Fighter`, `Mercenary_Archer`, `Mercenary_Berserker`, `Mercenary_Shaman`, `Mercenary_Hunter`.

### 4.3 Jefes Principales: MiniBosses (*Evergaols*) y MegaBosses (L4866–L6176)

| ID del Jefe | Nombre en Pantalla (`Display`) | Tipo Base / Disfraz | Vida Base (+Escala/Lvl) | Daño Base (+Escala/Lvl) | Habilidades Clave y Fases |
|---|---|---|---|---|---|
| `MiniBoss1` | `&cThe Immured Shaman` | `SKELETON` (`sculk` en cabeza) | `500` (+35/lvl) | `6` (+1/lvl) | Fase >25%: `normal_fireball`, `blue_flames_spread`, `giga_fireball`. Fase <25%: `shaman_phase2` (`fireball_barrage`). |
| `MiniBoss2` | `&3General of Lordgeneor` | `SKELETON` | `500` (+35/lvl) | `8` (+1/lvl) | Alterna espada de diamante y arco (`Geneor30Bow`), usa `playerCrit`, `eat_apple` y en <40% invoca jinetes (`evergaol2_phase2` → `Evergaol2_Skeleton` + `Evergaol2_Mount`). |
| `Rumpwart` | `&3Rumpwart the Scoundrel` | `WITCH` | `130` (+75/lvl) | `4` (+1/lvl) | Huye del jugador (`fleeplayers`), lanza `cripple_potion` e invoca `Evergaol3_Creeper` y `Evergaol3_Regen_Creeper` (`summon_poison_creepers`). |
| `MiniBoss4` | `&9Death Ice Knight` | `STRAY` | `80` (+50/lvl) | `12` (+2/lvl) | Fase >70%: `ice_bullets`. Fase <70%: `ice_explode`. Fase <50%: `freeze_time`. Fase <40%: `drink_speed_potion`. |
| `MiniBoss5` | `&6The Confined Apostle` | `ELDER_GUARDIAN` | `160` (+75/lvl) | `10` (+2/lvl) | Regeneración constante e invoca rayos (`guardian_lightning`). Acompañado por `Golden_Skeleton_Apostle`. |
| `MiniBoss6` | `&6The Weapon Master` | `VINDICATOR` (Disguise Player) | `85` (+50/lvl) | `10` (+2/lvl) | Cambia entre `berserker_stance` y `crossbow_stance`, esquiva lateralmente (`sidestep_left`/`right`), y en <50% lanza `holy_sword_rain` y `defensive_sword_rain`. |
| `MiniBoss7` | `&9Frost Giant King` | `GIANT` (montado en `frost_giant_throne`) | `100` (+50/lvl) | `19` (+3/lvl) | Lanza a los jugadores por los aires al golpear y alterna `ice_rain`, `ice_bombs` (`giant_ice_bullet`) e `ice_explode2`. |
| `MiniBoss9` | `&7Reaper of the West` | `WITHER_SKELETON` | `125` (+80/lvl) | `18` (+3/lvl) | Robo de vida (`3%` por golpe/flecha), alterna `melee_stance`, `reaper_clouds` y en <25% lanza `corrupted_nebula`. |
| `MiniBoss10` | `&7Abomination Ravager` | `RAVAGER` | `210` (+180/lvl) | `14` (+3/lvl) | Fase >50%: `tremors`, `ground_slam`. Fase <50%: añade lluvias de estalactitas (`dripstone_wave`, `dripstone_smasher`). |
| `MegaBoss1` | `&eThunder Evoker` | `EVOKER` | `1000` (+30/lvl) | `3` (+1/lvl) | Alterna `lightning_strike_mob`, `lightning_chase` y `lightning_storm_mob`. |
| `MegaBoss2` | `&bGhost King Phantom` | `VEX` (Disguise `PHANTOM` size 10) | `90` (+65/lvl) | `10` (+2/lvl) | Jefe aéreo de viento: `hurricane_wave`, `skyking_tornado_bullets`, `tornado_circle`. |
| `MegaBoss3` | `&2The Tower Master` | `TURTLE` + `Tower1`..`Tower9` | `1000` (+80/lvl) | `5` (+2/lvl) | En <65% ejecuta `towermaster` y se monta sobre una torre de 9 mobs apilados (`Tower1` a `Tower9`: Golem, Arqueros, Creeper, Hada Oscura, Chamán, Bruja y Ravager). |
| `MegaBoss4` | `&eFountain Guardian` | `VEX` (Disguise Player) | `150` (+120/lvl) | `12` (+2/lvl) | Inmune a efectos elementales, vuela fuera del suelo (`stay_out_of_ground`) y dispara ráfagas letales (`vex_shoot` con `damage=80`). |
| `MegaBoss5` | `&b&LDeath Crystal Heads` | `WITHER` | `210` (+190/lvl) | `10` (+2/lvl) | Aplica Wither al disparar y se defiende con `defensive_crystal_rain` (`crystal_bullet`). |
| `MegaBoss6` | `&B&Señor del origen` (*Lord of Origin*) | `VEX` (Disguise Player) | `1000` (+100/lvl) | `21` (+4/lvl) | Jefe Final: otorga vuelo (`fly{duration=100} @PIR{r=300}`) a los jugadores cercanos cada 10t, se cura 50% si el jugador se aleja >70 bloques (`origin_heal`), dispara `origin_arrow_barrage` y en <80% despliega `planet_fireball_wave`, `final_soul_blast_mob`, `explosive_nebula`, `final_boss_hurricane_attack`, `demon_sword_assault_final`, `demon_sword_encirclement_final` y `giant_sword_rain`. |

### 4.4 Mobs de Mazmorras y Variantes *Origin* (L6177–L8089)
- **Mobs de Mazmorra (`dungeon_*`, `azure_*`, `pirate_*`)**: `leather_zombie`, `quartz_zombie1` (usa `shoot_explosive_bullet`), `dungeon_skeleton`, `dungeon_zombie_knight`, `dungeon_spider`, `dungeon_electric_knight`, chamanes elementales (`dungeon_shaman`, `dungeon_ice_shaman`, `dungeon_lightning_shaman`, `dungeon_wind_shaman`, `azure_ice_shaman`, `azure_lightning_shaman`, `azure_wind_shaman`, `dungeon_demon_shaman`), `appearing_platform1`/`2`, `doppelganger` y `doppelganger_boss` (copian apariencia del jugador al atacar), `jewel_guard`, `labyrinth_skeleton`, piratas (`pirate_sword`, `pirate_archer`, `pirate_scythe`), `Lava_Spirit`, `demon_ghast`, `elder_guardian_dungeon`.
- **Jefes y Élite *Origin* (L7766–L8089)**: `origin_boss1` (*Gladiator Weapon Master*), `origin_boss2` (*Shaman of The Depths*), `origin_boss3` (*Soul Cake Baker*, Golem de 250 HP), `volcano_warrior` (Lvl 65), `gothic_knight` (Lvl 30), `origin_warrior` (Lvl 80), `origin_archer` (Lvl 80).

---

## 5. ⚠️ Red Teaming: Auditoría de Fallos, Referencias Rotas y Riesgos en Producción

Al auditar de forma cruzada los 3 archivos del pack en el servidor Survival, se identifican **6 riesgos críticos y referencias rotas** que deben corregirse antes de spawnear ciertos mobs en producción:

### 5.1 Proyectiles (`Bullets`) Faltantes Invocados por el Jefe Final (`MegaBoss6`)
Cuatro habilidades del Jefe Final en `Lerfing_Skills_ES.yml` invocan mediante `summon{type=...}` entidades que **NO existen** ni en `Bullets.yml` ni en `Lerfing_Essential_Mobs.yml`:
1. `super_blue_flames_spread` (L3131) → invoca `super_blue_fire_bullet` *(sustituir por `blue_fire_bullet` o definir en `Bullets.yml`)*.
2. `final_boss_hurricane_attack` (L3200) → invoca `final_boss_hurricane` *(sustituir por `hurricane_bullet` o definir en `Bullets.yml`)*.
3. `explosive_nebula` (L3217) → invoca `explosion_bullet_final_boss` *(sustituir por `explosion_bullet` o definir en `Bullets.yml`)*.
4. `demon_sword_assault_final` (L3274) y `demon_sword_encirclement_final` (L3291) → invocan `demon_sword_bullet_highdmg` *(sustituir por `demon_sword_bullet` o definir en `Bullets.yml`)*.

### 5.2 Habilidades (`Skills`) Faltantes Referenciadas en `Lerfing_Essential_Mobs.yml`
Siete habilidades referenciadas por mobs en `Lerfing_Essential_Mobs.yml` no fueron incluidas en `Lerfing_Skills_ES.yml`:
- `smasher_attack` (usada por `black_knight` y `black_knight_super` — equivale a `super_smash_attack`).
- `Mercenary_Hire_16`, `Mercenary_Intro`, `Mercenary_TP` (usadas por los 5 `Mercenary_*`).
- `feed_bush` (usada por `Regenerating_Bush`).
- `torch_man_runaway` (usada por `Torch_Man`).
- `getstar7-2` (usada por `volcano_warrior` al morir).

### 5.3 Ítems Custom de MythicMobs No Definidos en `items/`
Varios jefes y skills equipan ítems custom (`Geneor30Bow`, `Apostle_Bow`, `Reaper_Bow`, `Reaper_Axe`, `kbresist_sword`, `kbresist_axe`) mediante `- equip{item=...}`. En el servidor Survival (`/plugins/MythicMobs/items/` solo contiene `DROPS.yml` y `ExampleItems.yml`), estos ítems no existen, lo que provoca que el jefe se quede con la mano vacía o arroje warnings en consola al cambiar de postura (`crossbow_stance`, `berserker_stance`, `melee_stance`).

### 5.4 Coordenadas Hardcodeadas y Comandos deOtro Servidor (*Cosmalverse*)
- **Coordenada fija en `reaper_clouds` (L2523)**: Ejecuta `summon{type=dark_cloud_bullet;amount=7;radius=13} @Location{location=-22,-20,-227,0,0}`. Si `MiniBoss9` (*Reaper of the West*) se usa en cualquier otra arena, las nubes spawnearán en `-22, -20, -227` en lugar de `@Self` o `@Target`.
- **Comandos y textos de *Cosmalverse***: `tutorial_boss_defeated` ejecuta `scoreboard players set <target.name> intro 3` y los títulos de derrota (`boss_defeated1`, `finalboss_defeated1`) muestran textos en inglés del servidor original (*"Welcome to Cosmalverse!"*, *"Your Universe Level has Increased!"*).

### 5.5 Destrucción de Terreno y Explosiones Masivas (`explosion{yield=...}`)
- `SuperCreeperExplode` (ejecutado por `Nuclear_Left_Overs` y `Super_Creeper_Left_Overs`) genera **24 explosiones de `yield=8`**, `GiantJump` genera `explosion{yield=8}` y `giant_ice_bullet` genera `explosion{yield=6}` sin el flag `blockdamage=false` (`bd=false`). Si se spawnean fuera de regiones protegidas por WorldGuard (`other-explosion: deny`), destruirán construcciones.

### 5.6 Riesgo de Vuelo Permanente / Exploit en `MegaBoss6`
- `MegaBoss6` ejecuta `- fly{duration=100} @PIR{r=300} ~onTimer:10`, otorgando vuelo creativo temporal a todos los jugadores en un radio de **300 bloques**. En un mundo donde haya otras zonas o mazmorras a menos de 300 bloques de distancia, los jugadores recibirán vuelo gratuito fuera del combate.
