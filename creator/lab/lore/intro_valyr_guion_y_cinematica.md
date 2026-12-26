# Guion Maestro y Cinemática Inicial: El Despertar de la "Leyenda"

Documento de diseño narrativo y técnico para la **Animación Introductoria**, **Tutorial en la Cripta** y **Onboarding en el Refugio Thunder** de **ThunderMC**.

- **Protagonista**: El Jugador (mudo, estilo *MediEvil*).
- **Narrador / Compañero**: **Valyr** (cerdo guerrero parlanchín).
- **Estándar de Diálogo**: [`estandar_dialogos_npcs.md`](file:///C:/Users/PC/Desktop/ThunderCerebro/wiki/concepts/estandar_dialogos_npcs.md) — ActionBar exclusivo, sprite/cabeza de Valyr a la izquierda + prefijo `&#FEEB00&lValyr &8» &f`, frases `DialoguePart` de **35 a 60 caracteres visibles**, `chars-per-tick: 1`, cursor `&7▌` **+ Voz Real Narrada sincronizada vía Resource Pack (`.ogg`)**.

---

## Parte 1: Animación Inicial (0:00 – 0:42) — Storyboard Técnico

Pensada para ejecutarse **in-game** dentro de `ValyrTutorial` usando una cámara cinemática (entidad invisible/ArmorStand en `SPECTATOR` o interpolación de cámara con respaldo seguro para Bedrock), NPCs estáticos/animados de `FancyNpcs` + `FancyAnimations`, partículas y sonidos vanilla 1.21.11.

- **Regla de Retención**: A partir del segundo `5` (`100 ticks`), mostrar en BossBar o Title sutil: `&7Pulsa &e[AGACHARSE] &7para saltar la intro` (si el jugador se agacha, corta limpio al Sarcófago en la Escena B con equipo listo).

### Plano 1: El Choque de Ejércitos (0:00 – 0:11 | `220 ticks`)
- **Escenario**: Campo de batalla oscuro en noche perpetua (`TIME=18000`, niebla/partículas `SMOKE` y `FLAME` en el suelo, siluetas de esqueletos/demonios chocando contra caballeros congelados en pose o animaciones loop).
- **Cámara**: Travelling rápido a ras de suelo siguiendo a un **NPC doble del jugador** (con skin del jugador si es posible, o caballero estándar) corriendo con espada en alto hacia una horda demoníaca.
- **Acción en escena (segundo 0:06)**: El doble del jugador pisa una losa/piedra saliente, se dispara animación/teleporte de tropiezo hacia delante (`ENTITY_PLAYER_HURT` + `BLOCK_STONE_BREAK` + `SOUL_ESCAPE`), cae de bruces contra una roca y queda inmóvil boca abajo mientras la batalla sigue.
- **Audio ambiente**: `ENTITY_WITHER_SPAWN` lejano (vol `0.3`, pitch `0.7`) + `ENTITY_ZOMBIE_VILLAGER_CURE` apagado al golpe.
- **Diálogos sincronizados (ActionBar)**:
  1. `Ah, la Gran Incursión. Acero, gloria y demonios...` *(51 chars)* — `[hold: 35 ticks]`
  2. `Y ahí ibas tú, directo a hacer historia.` *(42 chars)* — `[hold: 30 ticks]`
  3. `Hasta que una piedra mal puesta te mandó a dormir.` *(52 chars)* — `[hold: 40 ticks]`

### Plano 2: El Cementerio y la Lápida (0:11 – 0:24 | `260 ticks`)
- **Transición**: Corte a negro de `10 ticks` (`Title` con carácter sólido negro o `BLINDNESS` breve) + campanada (`BLOCK_BELL_USE`, pitch `0.65`).
- **Escenario**: Exterior de un **mausoleo tétrico** con lluvia ligera o ceniza (`ASH` / `SOUL`), velas (`SOUL_LANTERN`), verjas de hierro y tumbas.
- **Cámara**: Paneo ascendente lento desde el barro hasta la entrada iluminada con fuego azul de un mausoleo imponente.
- **Diálogos sincronizados (ActionBar)**:
  4. `Nadie supo si moriste o si solo hacías el ridículo.` *(53 chars)* — `[hold: 35 ticks]`
  5. `Así que improvisé un poco por el bien de ambos.` *(49 chars)* — `[hold: 35 ticks]`
  6. `Conté que mataste al Jefe Demonio antes de caer.` *(49 chars)* — `[hold: 40 ticks]`

### Plano 3: El Mausoleo y la Revelación de Valyr (0:24 – 0:42 | `360 ticks`)
- **Escenario**: Interior del mausoleo. En el centro, un **sarcófago de piedra abierto** con una lápida gigante detrás. Apoyado junto al sarcófago está **Valyr** (NPC con casco canónico de hierro y capa azul).
- **Cámara**: Entra suavemente por la puerta del mausoleo y hace zoom hacia Valyr mirando al sarcófago vacío/donde aparece el jugador.
- **Acción en escena**: Valyr hace animación de saludo/cabeceo (`FancyAnimations`).
- **Audio ambiente**: `ENTITY_PIG_AMBIENT` (pitch `0.85`, sutil) + `BLOCK_CHEST_OPEN` / piedra arrastrándose (`BLOCK_GRINDSTONE_USE` suave) al abrirse el sarcófago.
- **Diálogos sincronizados (ActionBar)**:
  7. `¿Por qué? Por tu honor... y el finiquito del Imperio.` *(54 chars)* — `[hold: 40 ticks]`
  8. `¿Y quién iba a dudar de un cerdo guerrero parlanchín?` *(53 chars)* — `[hold: 40 ticks]`
  9. `En fin, arriba. Que tenemos un problema enorme.` *(48 chars)* — `[hold: 35 ticks]`

> **Fin de Cinemática (`0:42`)**: Se devuelve el control al jugador dentro del mausoleo, frente a Valyr, en zona segura (sin agro de mobs todavía).

---

## Parte 2: Diálogos Exactos por Fases (Listos para `DialoguePart`)

Todos los textos llevan implícito el prefijo visual `&#FEEB00&lValyr &8» &f` y están medidos para no desbordar el ActionBar (~35–58 caracteres visibles por bloque).

### Bloque 1: Despertar en la Cripta (Zona Segura)
*Se dispara al recuperar el control frente a Valyr en el mausoleo. Al terminar la última línea, Valyr entrega el equipamiento básico (espada de hierro/piedra básica + armadura ligera no-dropeable) con sonido `ENTITY_ITEM_PICKUP`.*

1. `¡Por fin despiertas! No pongas esa cara...` *(42 chars)* — *Sonido: `ENTITY_PIG_AMBIENT`*
2. `Vale, tampoco es que hables mucho de por sí.` *(45 chars)* — *Sonido: `ENTITY_VILLAGER_NO`*
3. `El cementerio cree que sigues muerto, ¿sabes?` *(46 chars)* — *Sonido: `BLOCK_AMETHYST_BLOCK_CHIME`*
4. `Y no va a dejar que su "héroe" salga vivo de aquí.` *(51 chars)* — *Sonido: `ENTITY_SKELETON_AMBIENT`*
5. `Toma este equipo roñoso y ábrete paso afuera.` *(47 chars)* — *Sonido: `ITEM_ARMOR_EQUIP_IRON`*
6. `¡No dejes que nos cobren el alquiler de la tumba!` *(50 chars)* — *Sonido: `ENTITY_ILLUSIONER_CAST_SPELL`*

### Bloque 2: Combate y Escape del Cementerio (Frases Cortas en Acción)
*Se lanzan como avisos únicos de 1 sola línea en puntos clave (sin bloquear movimiento ni saturar mientras pelea).*

* **Al salir del mausoleo y ver los primeros esqueletos**:
  - `¡Esqueletos! Pégales antes de que te muerdan.` *(47 chars)*
* **Al matar al primer esqueleto**:
  - `¡Eso es! Aún recuerdas cómo sostener una espada.` *(49 chars)*
* **Si el jugador recibe mucho daño (< 4 corazones) — Red de seguridad**:
  - `¡Cuidado! No mueras otra vez, sería vergonzoso.` *(48 chars)*
* **Al cruzar el portón final hacia el viaje al Refugio**:
  - `¡Libre! Ahora corre hacia el Refugio Thunder.` *(47 chars)*

### Bloque 3: Llegada al Refugio Thunder (Transición al Spawn)
*El jugador llega al campamento diurno del Refugio Thunder. Suena música/campana limpia (`BLOCK_NOTE_BLOCK_CHIME`) y Valyr le espera en la entrada.*

1. `Respira hondo, leyenda de mentira. Llegamos.` *(46 chars)*
2. `Mientras dormías, el mal arrasó casi todo.` *(44 chars)*
3. `Este Refugio es de lo poco que queda del Imperio.` *(51 chars)*
4. `Como todos creen que eres un héroe imparable...` *(49 chars)*
5. `Más te vale empezar a parecerlo de verdad.` *(43 chars)*
6. `Vamos, te enseñaré a sobrevivir por aquí.` *(42 chars)*

### Bloque 4: Circuito Guiado en el Spawn (Early-Game)
*Cada paso se activa al acercarse al punto de interés / NPC o completar la micro-tarea.*

* **Paso 4.1 — Llegada a las Minas (`Catamines`)**:
  1. `Primera parada: la mina. Necesitamos materiales.` *(50 chars)*
  2. `Pica unos cuantos minerales y sígueme a la forja.` *(51 chars)*

* **Paso 4.2 — En la Forja (Sin Monedas)**:
  1. `Tienes el material, pero el herrero no trabaja gratis.` *(54 chars)*
  2. `Ni una triste moneda en el bolsillo, ¿eh?` *(41 chars)*
  3. `Consigue un trabajo o haz misiones para cobrar.` *(49 chars)*

* **Paso 4.3 — Regreso a la Forja (Equipo Nivel 2 Conseguido)**:
  1. `¡Eso ya es otra cosa! Equipo Nivel 2 listo.` *(45 chars)*
  2. `Al menos ya no te partirán en dos al primer golpe.` *(51 chars)*
  3. `Hora de ver fuego real. Sígueme al Portal.` *(44 chars)*

* **Paso 4.4 — Frente al Portal de Incursiones (Puente al Mid-Game)**:
  1. `Aquí empieza la verdad: la Incursión Básica.` *(45 chars)*
  2. `Saquea dentro hasta forjar equipo de nivel Épico.` *(50 chars)*
  3. `Cuando ganes suficiente Honor de Héroe...` *(42 chars)*
  4. `Se abrirá ante ti la Incursión de Temporada.` *(46 chars)*
  5. `Y ahí, amigo mío, esperan las reliquias Divinas.` *(50 chars)*
  6. `No me hagas quedar mal. ¡A conquistar!` *(39 chars)*

---

## Parte 3: Arquitectura de Sprite + Voz Narrada Sincronizada

Para combinar **ActionBar animado + Sprite de Valyr + Voz real narrando** en Minecraft 1.21.11 sin desincronizaciones ni ruido:

1. **Sprite de Valyr en ActionBar**:
   - **Opción A (Estándar actual)**: `ObjectContents.playerHead()` con la skin de `Valyr` en `FancyNpcs` (cero peso extra en Resource Pack).
   - **Opción B (Sprite 2D Custom)**: Glifo bitmap en el Resource Pack (ej. `\uE101` en `font/default.json` vía ItemsAdder, altura `16px–24px` con `ascent` ajustado) antepuesto al nombre `&#FEEB00&lValyr &8» &f`. Permite expresiones faciales distintas (normal, sarcástico, asustado).
2. **Locución troceada por frase (`.ogg` en Resource Pack)**:
   - Exportar **un `.ogg` Vorbis (mono, 64–96 kbps)** por cada línea (`valyr_intro_01.ogg` ... `valyr_intro_09.ogg`, etc.) registrado en `sounds.json` bajo `thundermc:lore.valyr_intro_XX` en categoría `SoundCategory.VOICE`.
   - **Ventaja crítica**: Al disparar `playSound` en `tickInPart == 0` de cada `DialoguePart`, si el servidor sufre un bajón de TPS, la voz y el texto **se resincronizan en cada frase** en lugar de acumular desfase.
3. **Reglas de Sincronización y Audio Limpio**:
   - **Silenciar el `tick-tick` de escritura**: Cuando la `DialoguePart` tenga archivo de voz asignado, **desactivar** `BLOCK_WOODEN_BUTTON_CLICK_ON` / `UI_BUTTON_CLICK` durante el typewriter para no ensuciar la voz de Valyr.
   - **Cálculo de `hold-ticks`**: `holdTicks = max(20, duracionAudioTicks - duracionEscrituraTicks)`. Así el ActionBar mantiene la frase visible exactamente hasta que Valyr termina de decirla.
   - **Corte limpio al saltar (`stopSound`)**: Si el jugador pulsa `[AGACHARSE]` para saltar la intro, ejecutar `player.stopSound(SoundCategory.VOICE)` antes de teletransportarlo a la Cripta.

---

## Parte 4: Notas Técnicas para `ValyrTutorial` (1.21.11 + Bedrock)

1. **Bedrock / Floodgate**: En los planos de cámara (`Plano 1-3`), usar entidades de vehículo/espectador estables con teletransporte suave en ticks pares o `Camera` compatible, evitando cambiar de mundo en mitad de una transición de cámara sin `fade` previo. Si el cliente Bedrock no descarga el `.ogg` en `.mcpack`, el sistema sigue funcionando visualmente con el ActionBar.
2. **Anti-Solapamiento**: Respetar el `Set<UUID>` del estándar para que si el jugador avanza rápido entre el Plano 3 y el Bloque 1, se cancele la tarea anterior (y se haga `stopSound`) antes de iniciar la nueva.
3. **Respaldo de Desconexión**: Si el jugador se desconecta durante la `Cinemática` o la `Cripta`, al reconectar reaparece directamente en la entrada del Mausoleo (Bloque 1) o en el Refugio si ya completó la salida.
