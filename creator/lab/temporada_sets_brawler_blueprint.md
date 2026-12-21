---
title: "Blueprint Piloto: Sistema de Temporadas y Sets Evolutivos (Estilo Brawler)"
status: borrador-v1
layer: creator/lab
target_server: "ThunderMC Survival (Paper 1.21.11 + Bedrock Floodgate)"
season_pilot: "Temporada 1 — Invierno Eterno"
created: 2026-12-20
---

# Blueprint Piloto: Sistema de Temporadas y Sets Evolutivos (ThunderMC 1.21.11)

Documento de diseño técnico y balance económico para el sistema central de **Temporadas de 60 días** basado en **Sets Temáticos Evolutivos** (arquitectura inspirada en progresión de *Brawl Stars*: **Niveles 1–5 → Refuerzos → Habilidades Estelares** + capa paralela de **Encantamientos Custom**).

> **Regla de Capa Creator**: Este archivo es un borrador de I+D en `creator/lab/`. No modifica la `wiki/` ni archivos en producción hasta aprobación explícita del Sr Ramos.

---

## 1. Reglas Estructurales Inmutables

| Pilar | Definición Aprobada |
| :--- | :--- |
| **Duración de Temporada** | **60 días corridos** (sin división en 2 Actos; Tiers 1–5 abiertos desde el Día 1). |
| **Renovación Mid-Season** | **Pulso de Mitad de Temporada (Día 28–30)**: Modo Heroico del mismo Jefe + **2.ª Estelar (Estelar B)** + Mutadores semanales (Semanas 5–8). |
| **Alcance del Set** | **5 piezas**: Armadura completa (4 piezas) + Arma Principal (1 pieza). |
| **Otros ítems (Cajas/Jefes)** | Herramientas de farmeo, armas secundarias/rango, talismanes, consumibles y cosméticos quedan para drops de Jefes y `ExcellentCrates` (sin canibalizar el Arma del Set). |
| **Ubicación de la Estelar** | **Bonus de Armadura 4/4** (se desbloquea al llevar las 4 piezas de armadura a Tier 5). Solo 1 Estelar equipada a la vez (intercambiable). |
| **Ranuras de Refuerzo** | **3 ranuras activas máximas por Set**: **2 en la Armadura** (perfil de set o Pechera + Botas) + **1 en el Arma Principal**. Intercambiables libremente tras comprarlos. |
| **Política PvE vs. PvP** | Refuerzos y Estelares al **100% en PvE** y **capados al 25%–35% en PvP** (techo máximo total del set en PvP: +12%–15% frente a Netherite Prot IV optimizada). |
| **Soft Reset (Día 61)** | Comienza nueva temporada desde 0 (nuevo Set, Jefe, Dungeon y Drops). El jugador **conserva** su Set viejo (completo o incompleto), su nivel y sus recursos generales. |
| **Token de Temporada** | **Siempre objeto físico y 100% tradeable** en todas sus fuentes (misiones, Pase, Jefes, Dungeons y KOTH). |
| **Post-Temporada** | Los drops del set viejo dejan de farmearse, pero siguen siendo tradeables. Se habilita el **Token Global (Comodín)** para terminar sets pasados (disponible en tienda **y** obtenible en cantidades limitadas in-game). |

---

## 2. Mapeo de Tiers 1–5 con el Estándar de Calidades ThunderMC

Los 5 niveles de cada pieza coinciden exactamente con la escala oficial de 5 estrellas del servidor (`estandar-calidades-items.md`), dando feedback visual inmediato:

| Tier | Calidad Oficial | Estrellas | Color Nombre | Qué desbloquea / introduce |
| :-: | :--- | :---: | :---: | :--- |
| **Tier 1** | **SUPER** | ⭐ | `&#3CDB10` | Crafteo base (Minerales + Coins + Mobs). **100% éxito.** |
| **Tier 2** | **RARA** | ⭐⭐ | `&#1DC8FF` | Introduce **Almas + Token de Temporada**. **100% éxito.** |
| **Tier 3** | **EPICA** | ⭐⭐⭐ | `&#732AE2` | Introduce **RNG suave + Pity** y drops de Dungeon. Desbloquea **Ranura de Refuerzo #1**. |
| **Tier 4** | **MITICA** | ⭐⭐⭐⭐ | `&#D02626` | Introduce **Plantilla del Jefe** (requisito de combate real). |
| **Tier 5** | **DIVINA** | ⭐⭐⭐⭐⭐ | `&#EFFF00` | Maxeo de pieza. Al llegar a T5 en Armadura (4/4): desbloquea **Ranura de Refuerzo #2** y habilita compra de **Estelar**. En Arma T5: desbloquea **Ranura de Refuerzo de Arma**. |

*Nota*: Los encantamientos de `ExcellentEnchants` se pueden aplicar desde **Tier 1** y **se conservan intactos** en todas las mejoras.

---

## 3. Modelo Matemático de Progresión (60 Días)

> **Honestidad de calibración**: Los valores de Coins y Almas son **parámetros base editables en `config.yml`**. Deben ajustarse tras comprobar el balance medio real del servidor Survival en el momento del lanzamiento.

### 3.1 Costes de Mejora POR PIEZA (multiplicar ×5 para el Set completo)

| Salto | Cristal Estelar (`CataMines`) | Drops Mobs Invierno | Plantilla Jefe | Coins ($) | Almas | Token Temporada | % Éxito Base | Bono Pity por fallo | Fallos máx. hasta 100% |
| :--- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| **Craft → T1** | 32 | 16 | 0 | $15,000 | 0 | 0 | **100%** | — | 0 |
| **T1 → T2** | 64 | 32 | 0 | $40,000 | 50 | 4 | **100%** | — | 0 |
| **T2 → T3** | 128 | 64 | 0 | $100,000 | 150 | 8 | **75%** | +15% | 2 (3.º seguro) |
| **T3 → T4** | 256 | 128 | **1** | $250,000 | 350 | 14 | **50%** | +20% | 3 (4.º seguro) |
| **T4 → T5** | 512 | 256 | **2** | $500,000 | 700 | 24 | **35%** | +25% | 3 (4.º seguro) |
| **Total 1 pieza (sin fallos)** | **992** | **496** | **3** | **$905,000** | **1,250** | **50** | — | — | — |
| **Total Set 5 piezas (sin fallos)** | **4,960** | **2,480** | **15** | **$4,525,000** | **6,250** | **250** | — | — | — |
| **Total Set 5 piezas (promedio real con RNG)** | **~6,800** | **~3,400** | **15** *(nunca se pierde)* | **~$6,200,000** | **~8,500** | **250** *(nunca se pierde)* | — | — | — |

### 3.2 Regla de Oro del Fallo (Anti-Rage-Quit)

Cuando una mejora de Tier 3, 4 o 5 **falla**:
1. **La pieza NUNCA se rompe ni baja de nivel.**
2. **NUNCA se pierden** la **Plantilla del Jefe** ni los **Tokens de Temporada** (son recursos con cap/tiempo real; perderlos genera abandono).
3. **SÍ se consumen** (como sumidero de economía y farmeo): el **50% de los Coins**, el **50% de los Cristales Estelares**, el **50% de las Almas** y el **50% de los Drops de Mobs**.
4. El ítem guarda en su PDC `pity_fails + 1` y muestra en el menú su barra de **"Energía de Forja"** (ej. `Éxito actual: 50% (+20% Pity) = 70%`).

### 3.3 Costes Post-Tier 5 (Refuerzos y Estelares — Sumidero Días 25–60)

| Desbloqueo | Coins ($) | Almas | Token Temporada | Requisito Especial |
| :--- | :---: | :---: | :---: | :--- |
| **Refuerzo Nivel 1** (desbloqueo) | $150,000 | 250 | 12 | Ranura abierta (T3/T5) |
| **Refuerzo Nivel 1 → 2** | $250,000 | 400 | 18 | Drops Dungeon |
| **Refuerzo Nivel 2 → 3 (Max)** | $450,000 | 700 | 25 | Drops Jefe Heroico (Día 30+) |
| **Estelar A (Día 1)** | $600,000 | 1,000 | 35 | Armadura 4/4 en Tier 5 + 3 Plantillas Jefe |
| **Estelar B (Día 30 — Mid-Season)** | $750,000 | 1,200 | 45 | Armadura 4/4 en Tier 5 + **Núcleo Heroico** (Jefe Heroico) |

### 3.4 Presupuesto de Tokens en 60 Días (Equilibrio de Ritmo)

**Demanda total de Tokens para maxeo completo de temporada**:
- Subir 5 piezas a Tier 5: **250 Tokens**
- Comprar 3 Refuerzos (Nv.1) + Estelar A: **36 + 35 = 71 Tokens** → **Subtotal Core = 321 Tokens**
- Endgame Mid-Season (Estelar B + subir 3 Refuerzos a Nv.3): **45 + 129 = 174 Tokens** → **Maxeo Absoluto 100% = 495 Tokens**

**Oferta de Tokens por perfil de jugador (60 días)**:

| Fuente de Tokens | Tipo | Producción estimada | Límite / Cap |
| :--- | :--- | :--- | :--- |
| Misiones / Cap Diario | **Físico / Tradeable** | 3 Tokens / día | Máx. 3/día (180 en 60d) |
| Pase de Temporada (Gratis) | **Físico / Tradeable** | 60 Tokens totales | 1 vez por temporada |
| Pase de Temporada (Premium) | **Físico / Tradeable** | +40 Tokens totales | 1 vez por temporada |
| Jefe de Temporada (Normal / Heroico) | **Físico / Tradeable** | 2–4 Tokens por kill válida | Soft-cap: máx. 6/día |
| Dungeons / KOTH / Eventos Semanales | **Físico / Tradeable** | 2–5 Tokens por victoria/umbral | Según ventana horaria |

**Resultado del ritmo por jugador**:
- **Hardcore (4–5h/día + `/ah`)**: Consigue ~11–13 Tokens/día → alcanza el **Subtotal Core (321)** entre el **Día 25 y 29**, justo cuando abre el **Pulso Mid-Season (Día 30)** para ir a por la Estelar B y Refuerzos Nv.3.
- **Jugador Activo (1.5h/día)**: Consigue ~6–7 Tokens/día → alcanza el **Subtotal Core (321)** entre el **Día 44 y 50**, quedándole **10–16 días para disfrutar su set maxeado**.
- **Casual (45 min/día)**: Consigue ~4 Tokens/día → lleva su armadura a Tier 4–5 y 1–2 Refuerzos, y puede vender o comprar tokens en `/ah` o rematar con el Token Global en la temporada siguiente.

---

## 4. Piloto: Temporada 1 — "Invierno Eterno"

### 4.1 Lore, Dungeon y Jefe
- **Concepto**: Una grieta helada ha congelado la Prisión Glacial. El **Jinete Helado** (referencia existente en `mobs-mazmorras.md` como `JineteHelado` o variante estacional dedicada) ha despertado con un ejército gélido que corrompe los Cristales Estelares.
- **Set Invernal (5 piezas)**: Casco, Pechera, Pantalones, Botas de Escarcha + **Filo Invernal** (espada principal).
- **Resonancia Elemental**: El Set Invernal otorga un bonus pasivo PvE de resistencia/daño contra enemigos de Invierno (y servirá como punto de partida cómodo en los primeros Tiers de la Temporada 2 sin romperla).

### 4.2 Catálogo de Refuerzos (Gears) — Dual Scaling PvE / PvP

El jugador puede comprar varios y equipar **2 en Armadura + 1 en Arma**:

| Refuerzo | Ranura | Efecto en PvE (Nv.1 / Nv.2 / Nv.3) | Efecto Capado en PvP (Nv.1 / Nv.2 / Nv.3) | Rol |
| :--- | :---: | :--- | :--- | :--- |
| **1. Coraza de Hielo** | Armadura | +8% / +12% / +16% reducción de daño recibido | **+2% / +3% / +4.5%** reducción | Tanque |
| **2. Sangre Fría** | Armadura | Regenera 1.5 / 2.5 / 4 ❤ al matar un mob (CD 4s) | **0.5 / 0.8 / 1.2 ❤** al asistir/matar (CD 12s) | Sustain |
| **3. Paso Ártico** | Armadura | +10% / +15% / +20% velocidad de movimiento | **+3% / +5% / +7%** velocidad (sin anular slowness) | Movilidad |
| **4. Cosecha Helada** | Armadura | +12% / +20% / +30% drops de mobs y Almas | **0% en PvP** (efecto de utilidad puro) | Farmeo |
| **5. Filo de Escarcha** | Arma | +10% / +16% / +22% daño a mobs y jefes | **+2.5% / +4% / +5.5%** daño a jugadores | DPS |
| **6. Fractura** | Arma | Cada 4.º golpe aplica debuff +20% / +30% / +40% daño de golpe crítico al mob | Cada 6.º golpe: **+6% / +9% / +12%** daño extra | Burst |

### 4.3 Habilidades Estelares (Bonus Armadura 4/4 — Solo 1 equipada)

- **Estelar A — *Bastión Glacial* (Disponible desde el Día 1)**:
  - **PvE**: Al bajar del 40% de vida, genera un escudo de absorción de **12 ❤** durante 6s y congela (Slowness III) a los mobs en 5 bloques (CD 30s).
  - **PvP (Capado)**: Escudo de **4 ❤** durante 4s y Slowness I durante 1.5s (CD 45s).
- **Estelar B — *Ventisca Letal* (Desbloqueo Mid-Season Día 30 con Jefe Heroico)**:
  - **PvE**: Cada 5 golpes recibidos o asestados, libera una onda helada en 5 bloques que inflige daño en área alto y marca a los enemigos para que reciban +20% de daño del **Filo Invernal** durante 4s (CD 12s).
  - **PvP (Capado)**: Onda visual con daño capado fijo (máx. 2 ❤ reales) y +5% de daño extra durante 3s (CD 20s).

### 4.4 Calendario de 60 Días (Pulso Mid-Season sin 2 Actos)

```text
[ DÍA 1 - 29: ARRANQUE Y CONSTRUCCIÓN ]
  • Tiers 1–5 abiertos + Dungeon Normal + Jefe Normal + Estelar A + Refuerzos Nv.1–2.
  • Mercado P2P activo de Tokens y Drops.

[ DÍA 30: PULSO MID-SEASON — "TORMENTA PERFECTA" ]
  • Se activa el MODO HEROICO del mismo Jefe y Dungeon (mismo mapa/modelo, nuevas mecánicas).
  • Se desbloquea la ESTELAR B (Ventisca Letal) y la mejora de Refuerzos a Nivel 3.
  • Sumidero automático para los hardcore que ya terminaron Tier 5.

[ DÍAS 31 - 53: MUTADORES SEMANALES ]
  • Semana 5: Doble Almas en Minas + Ranking de Daño al Jefe Heroico.
  • Semana 6: Evento Horario "Ventisca en Arena" (drops extra).
  • Semana 7: Reto Speedrun de Dungeon Heroica (cosméticos exclusivos Top 10).

[ DÍAS 54 - 60: ÚLTIMA LLAMADA Y CIERRE ]
  • Cap diario de tokens +50% para que los casuales rematen piezas pendientes.
  • Evento narrativo final (derrota definitiva del Jinete / teaser de Temporada 2).

[ DÍA 61: TRANSICIÓN A TEMPORADA 2 ]
  • Se conservan sets, niveles y recursos.
  • Drops de Invierno dejan de caer (siguen tradeables).
  • Se habilita el Token Global para terminar sets de Temporada 1.
```

---

## 5. Blindaje Económico: Token Físico y Token Global

### 5.1 Economía 100% Física y Freno Anti-Saltos
1. **Un único Token físico y tradeable**: Todos los Tokens de Temporada (Misiones diarias, Pase Gratis, Pase Premium, Jefes, Dungeons y KOTH) son **el mismo ítem físico apilable y 100% comercializable** en `/ah` (`ZelAuction`) y `QuickShop-Hikari`. La protección frente a multicuentas recae en el cap existente del servidor (`nLogin` / límite por IP).
2. **Candado de Maestría Personal (Tier 4 y 5)**: Aunque el jugador compre todos los tokens en `/ah`, subir a Tier 4 y Tier 5 exige aportar la **Plantilla del Jefe** (o tener registradas las kills personales del jefe validadas por umbral de daño). Así se dinamiza el comercio de tokens sin permitir maxear un set sin pisar la dungeon ni enfrentar al jefe.

### 5.2 Regla del Token Global (Post-Temporada Ética)
- **Función**: Comodín que sustituye los drops exclusivos de una temporada ya cerrada (incluyendo tokens de esa temporada) para poder terminar sets pasados.
- **Obtención Dual (Cero P2W puro)**:
  - **Vía In-Game**: Se entrega 1–2 en niveles finales del Pase de la nueva temporada, o se craftea quemando sobrantes de la temporada activa (ej. 3 Tokens nuevos = 1 Token Global).
  - **Vía Tienda (Tebex)**: Disponible en packs como atajo de conveniencia para coleccionistas o jugadores nuevos que se perdieron una temporada antigua.

---

## 6. Arquitectura Técnica Recomendada (Paper 1.21.11 + Bedrock)

> **Conclusión de ingeniería**: No montar esto sobre scripts de `DeluxeMenus` + reemplazo de ítems en `ExecutableItems`. Eso borrará encantamientos de `ExcellentEnchants`, abrirá dupes en clicks rápidos y disparará el MSPT.

Se recomienda un **plugin custom ligero en Java 21** (ej. `ThunderSeasons`) con 4 responsabilidades limpias:

1. **Mutación In-Place por `PersistentDataContainer` (PDC)**:
   - El ítem guarda sus claves NBT directamente:
     - `thundermc:season_id` (`"s1_invierno"`)
     - `thundermc:piece_type` (`"helmet" | "chestplate" | "leggings" | "boots" | "weapon"`)
     - `thundermc:tier` (`1..5`)
     - `thundermc:pity_fails` (`0..3`)
     - `thundermc:gears` (`["coraza_hielo:2", "sangre_fria:1"]`)
     - `thundermc:star_power` (`"bastion_glacial" | "ventisca_letal"`)
   - Al subir de Tier, el plugin **modifica el mismo `ItemStack`** (sube atributos, cambia `CustomModelData`/textura si aplica y regenera solo las líneas del lore del sistema), dejando **100% intactos** `ExcellentEnchants`, nombre, reparaciones y metadata ajena.
2. **Transacción Atómica Anti-Dupe**:
   - Bloqueo por `UUID` en el inventario de forja (debounce + lock). Primero valida y retira materiales/monedas, luego muta el ítem en el slot y hace `player.updateInventory()`. Si el jugador cierra o desconecta en medio, rollback limpio.
3. **Motor de Combate por Eventos (0 Loops Pesados)**:
   - Caché en memoria del set equipado del jugador actualizado solo en `PlayerArmorChangeEvent` / `PlayerItemHeldEvent` / `PlayerJoinEvent`.
   - En `EntityDamageByEntityEvent`, comprueba si la víctima es `Player` → aplica el multiplicador **PvP capado** (`0.25x–0.35x`); si no, aplica valor **PvE 100%**. Todo daño indirecto/AoE de Estelares etiqueta su origen para no saltarse el cap PvP.
4. **Lore Compacto Compatible con Bedrock (`Floodgate`)**:
   - Máximo 10–12 líneas fijas de sistema para que en pantalla móvil de Bedrock no se corte ni tape los encantamientos:
     ```text
      ⁂ DIVINA ⭐⭐⭐⭐⭐
      Temporada 1 · Invierno Eterno

      Estadísticas: +X Armadura · +X Vida
      Refuerzos: [Coraza Nv.2] [Sangre Fría Nv.1]
      Estelar (4/4): ✦ Bastión Glacial

      (Debajo aparecen automáticamente los encantamientos)
     ```

---

## 7. Lo que sé vs. Lo que asumo

- **Lo que sé (comprobado en el repositorio)**:
  - Stack activo en Survival 1.21.11: `MythicMobs 5.11.2`, `ExcellentEnchants 5.4.1`, `CataMines 2.5.11` (drop base: **Cristal Estelar**), `ZelAuction`, `QuickShop-Hikari`, `ExcellentCrates`, `PlayerPoints`, `Floodgate`.
  - Estándar oficial de 5 calidades (`SUPER`, `RARA`, `EPICA`, `MITICA`, `DIVINA`) que encaja 1:1 con los 5 Tiers.
  - Existe temática base de Prisión Glacial / `JineteHelado` en `MythicMobs`.
  - Las multicuentas ya están capadas en la red (vía `nLogin`), por lo que el Token de Temporada opera como ítem físico 100% tradeable en todas sus fuentes.
- **Lo que asumo (por confirmar antes de programar)**:
  - El sistema de **Almas** todavía necesita definir si vive en `PlayerPoints` o como moneda/campo SQLite propio dentro de `ThunderSeasons`.
  - Los precios en Coins (`$905k` por pieza / `$4.5M` set base) son una estimación inicial pendiente de contrastar con el balance medio real de los jugadores del Survival actual.
  - Se asume que los modelos/texturas del Set Invernal pasarán por el pipeline `ItemsAdder` → Bedrock (`ia_to_bedrock.py`) ya documentado en la wiki.
