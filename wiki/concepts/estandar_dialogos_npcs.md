# Estándar Oficial de Diálogos de NPCs (ThunderMC)

Estándar canónico obligatorio para cualquier diálogo de NPCs (Valeria, Valyr, Jack, etc.) dentro de los plugins y cinemáticas de **ThunderMC** (Minecraft 1.21.11).

---

## 1. Formato Visual (ActionBar)

- **Canal**: Exclusivamente por **ActionBar** (nunca enviar los diálogos narrativos al chat para mantener inmersión).
- **Cabeza del NPC a la izquierda**:
  - Construida mediante Adventure `ObjectContents.playerHead()` (vía API o reflexión sobre `net.kyori.adventure.text.object.ObjectContents` en Adventure `4.26.1+`), inyectando la propiedad `textures` (`value` + `signature`) obtenida directamente del NPC en `FancyNpcs` (`FancyNpcsPlugin.get().getNpcManager().getNpc("<NombreNPC>").getData().getSkinData()`), con `hat(true)` y un espacio separador `" "`.
  - Esto garantiza que la skin personalizada del NPC se muestre en la cabeza incluso cuando el NPC no corresponde a una cuenta premium de Mojang.
- **Color del Nombre del NPC**:
  - **Siempre `#FEEB00`** (`&#FEEB00&l<NombreNPC> &8» &f...`).
  - Renderizar con `LegacyComponentSerializer.legacySection().deserialize(...)` tras traducir `&#FEEB00` a `§x§F§E§E§B§0§0` para preservar el color hexadecimal en cada frame.
- **Cursor de Escritura**:
  - **`&7▌`** mientras `stillTyping == true` (desaparece durante los `hold-ticks`).

---

## 2. Mecánica de Escritura (Typewriter) y Sonidos

Basado en [ValeriaCinematicManager.java](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/lab/ThunderHalloweenCore/src/com/thunderstudios/halloweencore/cinematic/ValeriaCinematicManager.java) y [CampManager.java](file:///C:/Users/PC/Desktop/ThunderCerebro/creator/lab/ThunderCamps/src/main/java/com/thunderstudios/camps/manager/CampManager.java):

1. **Frases Cortas Secuenciales**: Dividir el diálogo en `DialoguePart` cortas (`~35-60` caracteres visibles por frase) para evitar líneas largas que desborden el ActionBar.
2. **Velocidad**: `chars-per-tick: 1` (ejecutado en `BukkitRunnable` cada `1` tick), usando `typewriterSlice(fullColored, revealedChars)` para no romper códigos `§` ni hexadecimales `§x§R§R§G§G§B§B`.
3. **Sonido al iniciar cada frase (`tickInPart == 0`)**: Sonido de roleplay configurable (ej. `ENTITY_ILLUSIONER_CAST_SPELL`, `ENTITY_VILLAGER_AMBIENT`, `BLOCK_AMETHYST_BLOCK_CHIME`).
4. **Sonido tick-tick mientras escribe (`stillTyping && tickInPart % 2 == 0`)**:
   - `Sound.BLOCK_WOODEN_BUTTON_CLICK_ON` (`volume = 0.45f`, `pitch = 1.75f + jitter`)
   - `Sound.UI_BUTTON_CLICK` (`volume = 0.25f`, `pitch = 1.90f + jitter`)
   - Con `jitter = (ThreadLocalRandom.current().nextFloat() - 0.5f) * 0.14f`.
5. **Anti-Solapamiento**: Mantener un `Set<UUID>` de diálogos activos para evitar que múltiples clics superpongan dos tareas de escritura en el mismo jugador.
