package com.thunderstudios.cosmetics.export;

import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorExporter;
import com.thunderstudios.cosmetics.modules.chatcolor.ChatColorExporter.NormalizedSpan;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Herramienta independiente de exportacion estatica de cosmeticos para previews web (Tebex / Three.js).
 * No modifica ni requiere base de datos, jugadores conectados ni API privada.
 */
public final class CosmeticsPreviewExporter {

    public static final String SCHEMA_VERSION = "1.0.0";
    public static final String TARGET_MC_VERSION = "1.21.11";
    public static final String PLUGIN_VERSION = "2.0.0";
    public static final String SAMPLE_PLAYER = "Usuario";

    private CosmeticsPreviewExporter() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Uso: CosmeticsPreviewExporter <src/main/resources> <output-dir/cosmetics-preview.json>");
            System.exit(1);
        }
        File resRoot = new File(args[0]);
        Path outputJson = Path.of(args[1]);

        YamlConfiguration aurasCfg = YamlConfiguration.loadConfiguration(new File(resRoot, "auras/auras.yml"));
        YamlConfiguration trailsCfg = YamlConfiguration.loadConfiguration(new File(resRoot, "trails/trails.yml"));
        YamlConfiguration glowsCfg = YamlConfiguration.loadConfiguration(new File(resRoot, "glows/glows.yml"));
        YamlConfiguration tagsCfg = YamlConfiguration.loadConfiguration(new File(resRoot, "etiquetas/etiquetas.yml"));
        YamlConfiguration joinCfg = YamlConfiguration.loadConfiguration(new File(resRoot, "mensajes/mensajes.yml"));

        StringBuilder sb = new StringBuilder(131072);
        JsonWriter j = new JsonWriter(sb);

        j.beginObject();
        j.field("schemaVersion", SCHEMA_VERSION);
        j.field("generatedAt", Instant.now().toString());
        j.field("minecraftTargetVersion", TARGET_MC_VERSION);

        j.key("plugin").beginObject();
        j.field("name", "ThunderCosmetics");
        j.field("version", PLUGIN_VERSION);
        j.endObject();

        j.key("sampleContext").beginObject();
        j.field("samplePlayer", SAMPLE_PLAYER);
        j.field("placeholderToken", "{player}");
        j.field("substitutionRule", "Sustituir {player} en rawFormat antes de parsear, o reemplazar el texto del span correspondiente en normalizedComponents conservando su color/decoraciones.");
        j.endObject();

        j.key("cosmetics").beginObject();
        writeAuras(j, aurasCfg);
        writeTrails(j, trailsCfg);
        writeGlows(j, glowsCfg);
        writeTags(j, tagsCfg);
        writeJoinMessages(j, joinCfg);
        j.endObject();

        j.endObject();
        sb.append('\n');

        ChatColorExporter.writeAtomicUtf8(outputJson, sb.toString());
        System.out.println("Exportado cosmetics-preview.json en " + outputJson.toAbsolutePath());
    }

    private static void writeAuras(JsonWriter j, YamlConfiguration cfg) {
        j.key("auras").beginArray();
        ConfigurationSection sec = cfg.getConfigurationSection("auras");
        if (sec != null) {
            int order = 0;
            for (String key : sec.getKeys(false)) {
                String id = key.toLowerCase(Locale.ROOT);
                String name = sec.getString(key + ".name", key);
                String rawParticle = sec.getString(key + ".particle", null);
                String effectiveParticle = (rawParticle == null || rawParticle.isBlank()) ? "DUST" : rawParticle.toUpperCase(Locale.ROOT).trim();
                String rawSecParticle = sec.getString(key + ".secondary-particle", null);
                String rawColor = sec.getString(key + ".color", "#FFFFFF");
                boolean hasSize = sec.contains(key + ".size");
                double rawSize = sec.getDouble(key + ".size", 0.85);
                String perm = sec.getString(key + ".permission", "thundercosmetics.aura." + id);
                CosmeticQuality quality = CosmeticQuality.fromString(sec.getString(key + ".quality", "SUPER"));
                List<String> desc = sec.getStringList(key + ".description");
                if (desc.isEmpty()) {
                    desc = List.of("&7Energia ascendente que brota", "&7desde el suelo al estar quieto.");
                }

                boolean isDust = "DUST".equals(effectiveParticle);

                j.beginObject();
                j.field("id", id);
                j.field("order", order++);
                j.field("displayName", ColorUtil.stripAll(name));
                j.field("category", "auras");
                writeQuality(j, quality);
                writePermissions(j, perm, List.of("thundercosmetics.aura." + id));
                writeStringArray(j, "description", cleanLines(desc));
                j.fieldNull("tebexPackageId");

                j.key("rawConfig").beginObject();
                j.field("name", name);
                if (rawParticle != null) j.field("particle", rawParticle); else j.fieldNull("particle");
                if (rawSecParticle != null) j.field("secondary-particle", rawSecParticle); else j.fieldNull("secondary-particle");
                j.field("color", rawColor);
                if (hasSize) j.field("size", rawSize); else j.fieldNull("size");
                j.field("quality", quality.name());
                j.field("permission", perm);
                writeStringArray(j, "description", desc);
                j.endObject();

                List<String> diffs = new ArrayList<>();
                if (rawParticle == null) {
                    diffs.add("particle no esta declarado en auras.yml; AuraParticleManager usa Particle.DUST por defecto.");
                }
                if (!isDust) {
                    diffs.add("Para " + effectiveParticle + ", el campo color (" + rawColor + ") NO tine la particula en el mundo (solo tine la pocion del menu GUI).");
                    diffs.add("El campo size (" + (hasSize ? rawSize : 0.85) + ") se ignora en particulas no-DUST; se envia data=null a spawnParticle.");
                }
                writeStringArray(j, "configVsImplementationDiff", diffs);

                j.key("simulation").beginObject();
                j.field("sourceClass", "com.thunderstudios.cosmetics.modules.aura.AuraParticleManager");
                j.field("sourceMethod", "tickAuras() / spawnSpiralColumns()");
                j.field("pattern", "triple_spiral_columns");
                j.field("particle", effectiveParticle);
                if (rawSecParticle != null) j.field("secondaryParticle", rawSecParticle.toUpperCase(Locale.ROOT)); else j.fieldNull("secondaryParticle");
                j.field("tickIntervalTicks", 1);
                j.field("tickIntervalSeconds", 0.05);
                j.field("spawnEveryNTicks", isDust ? 1 : 2);
                j.field("columns", 3);
                j.field("columnAngleSpacingRad", 2.0943951023931953);
                j.field("cycleTicks", 24);
                j.field("cycleSeconds", 1.2);
                j.field("angularSpeedRadPerTick", isDust ? 0.10 : 0.12);
                j.field("radiusBlocks", 0.62);
                j.field("yMinBlocks", isDust ? 0.05 : 0.08);
                j.field("yHeightBlocks", isDust ? 2.00 : 1.95);
                j.field("particleCountPerColumn", 1);
                j.field("forceLongDistance", false);

                j.key("randomOffset").beginObject();
                j.field("x", isDust ? 0.01 : 0.0);
                j.field("y", 0.0);
                j.field("z", isDust ? 0.01 : 0.0);
                j.field("speedExtra", 0.0);
                j.endObject();

                if (isDust) {
                    j.key("dustOptions").beginObject();
                    j.field("colorHex", rawColor.toUpperCase(Locale.ROOT));
                    j.field("size", rawSize);
                    j.endObject();
                } else {
                    j.fieldNull("dustOptions");
                }

                writeParticleTextures(j, effectiveParticle);

                j.key("movementBehavior").beginObject();
                j.field("activeWhenStill", true);
                j.field("movementThresholdSquaredBlocks", 0.015);
                j.field("activeWhenWalkingOrRunning", false);
                j.field("activeWhenJumping", false);
                j.field("activeWhenGlidingOrRiptiding", false);
                j.field("activeWhenInvisibleOrSpectator", false);
                j.field("note", "Si distanceSquared(prev, current) > 0.015 en 1 tick, no spawnea nuevas particulas ese tick.");
                j.endObject();

                j.key("worldVsPlayerAttachment").beginObject();
                j.field("spawnCoordinatesFollowPlayer", true);
                j.field("alreadySpawnedParticlesStayInWorld", true);
                j.endObject();

                j.key("clientRenderingNotes").beginObject();
                j.field("dustTintAppliedByClient", isDust);
                j.field("clientSideLifetimeRandomness", true);
                j.field("spriteFrameAnimationInClient", true);
                j.endObject();

                j.endObject(); // simulation
                j.endObject(); // aura
            }
        }
        j.endArray();
    }

    private static void writeTrails(JsonWriter j, YamlConfiguration cfg) {
        j.key("trails").beginArray();
        ConfigurationSection sec = cfg.getConfigurationSection("trails");
        if (sec != null) {
            int order = 0;
            for (String key : sec.getKeys(false)) {
                String id = key.toLowerCase(Locale.ROOT);
                String name = sec.getString(key + ".name", key);
                String hex = sec.getString(key + ".color", "#FFFFFF");
                double size = sec.getDouble(key + ".size", 0.85);
                String perm = sec.getString(key + ".permission", "thundercosmetics.trail." + id);
                CosmeticQuality quality = CosmeticQuality.fromString(sec.getString(key + ".quality", "SUPER"));
                List<String> desc = sec.getStringList(key + ".description");

                j.beginObject();
                j.field("id", id);
                j.field("order", order++);
                j.field("displayName", ColorUtil.stripAll(name));
                j.field("category", "trails");
                writeQuality(j, quality);
                writePermissions(j, perm, List.of("thundercosmetics.trail." + id));
                writeStringArray(j, "description", cleanLines(desc));
                j.fieldNull("tebexPackageId");

                j.key("rawConfig").beginObject();
                j.field("name", name);
                j.field("color", hex);
                j.field("size", size);
                j.field("quality", quality.name());
                j.field("permission", perm);
                writeStringArray(j, "description", desc);
                j.endObject();

                writeStringArray(j, "configVsImplementationDiff", List.of(
                        "En vuelo (elytra/riptide), el tamano real se incrementa en +0.2f con tope de 1.25f y count=2.",
                        "Al correr (sprinting) genera count=2; al caminar genera count=1.",
                        "Todas las particulas son Particle.DUST aunque no se declare en trails.yml."
                ));

                j.key("simulation").beginObject();
                j.field("sourceClass", "com.thunderstudios.cosmetics.modules.trail.TrailManager");
                j.field("sourceMethod", "tickTrails()");
                j.field("particle", "DUST");
                j.field("colorHex", hex.toUpperCase(Locale.ROOT));
                j.field("baseSize", size);
                j.field("tickIntervalTicks", 2);
                j.field("tickIntervalSeconds", 0.10);
                j.field("movementThresholdSquaredBlocks", 0.015);
                j.field("groundBackOffsetBlocks", -0.28);
                j.field("groundYOffsetBlocks", 0.14);
                j.field("groundRandomOffset", 0.10);
                j.field("groundRandomOffsetY", 0.04);
                j.field("flightBackOffsetBlocks", -0.45);
                j.field("flightYOffsetBlocks", 0.55);
                j.field("flightRandomOffset", 0.16);
                j.field("flightRandomOffsetY", 0.12);
                j.field("flightSize", Math.min(1.25, size + 0.2));
                writeParticleTextures(j, "DUST");
                j.endObject();

                j.endObject();
            }
        }
        j.endArray();
    }

    private static void writeGlows(JsonWriter j, YamlConfiguration cfg) {
        List<String> disabledWorlds = cfg.getStringList("disabled-worlds");
        j.key("glows").beginArray();
        ConfigurationSection sec = cfg.getConfigurationSection("glows");
        if (sec != null) {
            int order = 0;
            for (String key : sec.getKeys(false)) {
                String id = key.toLowerCase(Locale.ROOT);
                String name = sec.getString(key + ".name", key);
                String potionColor = sec.getString(key + ".potion-color", "#FFFFFF");
                String perm = sec.getString(key + ".permission", "thundercosmetics.glow." + id);
                CosmeticQuality quality = CosmeticQuality.fromString(sec.getString(key + ".quality", "SUPER"));
                List<String> desc = sec.getStringList(key + ".description");
                boolean animated = id.equals("rainbow") || id.equals("flashing") || sec.getBoolean(key + ".animated", false);

                NamedTextColor realNamed = ColorUtil.parseNamedColor(id);
                String realHex = String.format(Locale.ROOT, "#%06X", realNamed.value() & 0xFFFFFF);

                j.beginObject();
                j.field("id", id);
                j.field("order", order++);
                j.field("displayName", ColorUtil.stripAll(name));
                j.field("category", "glows");
                writeQuality(j, quality);
                writePermissions(j, perm, List.of("thundercosmetics.aura." + id, "thundercosmetics.glow." + id, "fancyglow." + id));
                writeStringArray(j, "description", cleanLines(desc));
                j.fieldNull("tebexPackageId");

                j.key("rawConfig").beginObject();
                j.field("name", name);
                j.field("potion-color", potionColor);
                j.field("animated", animated);
                j.field("quality", quality.name());
                j.field("permission", perm);
                writeStringArray(j, "description", desc);
                j.endObject();

                List<String> diffs = new ArrayList<>();
                if (!id.equals("rainbow") && !id.equals("flashing") && !potionColor.equalsIgnoreCase(realHex)) {
                    diffs.add("potion-color en YAML es " + potionColor + " (solo usado para el icono del menu), pero el contorno vanilla del Scoreboard Team usa NamedTextColor." + realNamed.toString().toUpperCase(Locale.ROOT) + " (" + realHex + ").");
                }
                if (id.equals("rainbow")) {
                    diffs.add("Cicla entre 7 NamedTextColor (red, gold, yellow, green, aqua, blue, light_purple) cada 20 ticks (1.0s); no es un gradiente RGB continuo.");
                }
                if (id.equals("flashing")) {
                    diffs.add("Alterna player.setGlowing(true/false) en blanco cada 10 ticks (0.5s).");
                }
                writeStringArray(j, "configVsImplementationDiff", diffs);

                j.key("behavior").beginObject();
                j.field("sourceClass", "com.thunderstudios.cosmetics.modules.glow.GlowManager");
                j.field("mechanism", "Bukkit player.setGlowing(true) + Scoreboard Team color (tcg_<color>) + GlowPacketHook (PacketEvents/TAB)");
                j.field("animated", animated);
                j.field("effectiveOutlineHex", id.equals("rainbow") ? "#FF5555" : (id.equals("flashing") ? "#FFFFFF" : realHex));
                j.field("taskIntervalTicks", 10);
                writeStringArray(j, "disabledWorlds", disabledWorlds);
                j.endObject();

                j.endObject();
            }
        }
        j.endArray();
    }

    private static void writeTags(JsonWriter j, YamlConfiguration cfg) {
        j.key("tags").beginArray();
        ConfigurationSection sec = cfg.getConfigurationSection("Tags");
        if (sec != null) {
            int order = 0;
            for (String key : sec.getKeys(false)) {
                String id = key.toLowerCase(Locale.ROOT);
                String displayName = sec.getString(key + ".Displayname", key);
                String tagFormat = sec.getString(key + ".Tag", "[" + key + "]");
                String perm = sec.getString(key + ".Permission", "none");
                String defColor = sec.getString(key + ".Default-color", "&7");
                CosmeticQuality quality = CosmeticQuality.fromString(sec.getString(key + ".Quality", "SUPER"));
                List<String> desc = sec.getStringList(key + ".Description");
                String tagCat = sec.getString(key + ".Category", "");
                if (tagCat.isBlank()) {
                    String p = perm.toLowerCase(Locale.ROOT);
                    if (p.contains(".mundial.")) tagCat = "Paises";
                    else if (p.contains(".halloween.") || p.contains(".evento")) tagCat = "Eventos";
                    else if (p.contains(".pins.") || id.startsWith("pin")) tagCat = "Pins";
                    else tagCat = "Especiales";
                }

                String resolvedRaw = tagFormat.replace("{COLOR}", defColor);
                Component comp = ColorUtil.parseComponent(resolvedRaw);
                List<NormalizedSpan> spans = ChatColorExporter.normalizeComponent(comp);

                j.beginObject();
                j.field("id", id);
                j.field("order", order++);
                j.field("displayName", ColorUtil.stripAll(displayName));
                j.field("category", "tags");
                j.field("tagCategory", tagCat);
                writeQuality(j, quality);
                writePermissions(j, perm, List.of("thundercosmetics.tag." + id, "alonsotags.tag." + id));
                writeStringArray(j, "description", cleanLines(desc));
                j.fieldNull("tebexPackageId");

                j.key("rawConfig").beginObject();
                j.field("Displayname", displayName);
                j.field("Tag", tagFormat);
                j.field("Permission", perm);
                j.field("Default-color", defColor);
                j.field("Quality", quality.name());
                j.field("inferredMenuCategory", tagCat);
                writeStringArray(j, "Description", desc);
                j.endObject();

                writeStringArray(j, "configVsImplementationDiff", List.of(
                        "TagManager sustituye {COLOR} por Default-color y expone el resultado por PlaceholderAPI (%thunder_tag% y %alonsotags_tag%).",
                        "ThunderCosmetics NO inserta la etiqueta en el chat por si mismo; depende de ZelChat / TAB para ubicar el placeholder."
                ));

                j.field("resolvedLegacyFormat", resolvedRaw);
                writeNormalizedSpans(j, spans);
                j.endObject();
            }
        }
        j.endArray();
    }

    private static void writeJoinMessages(JsonWriter j, YamlConfiguration cfg) {
        j.key("joinMessages").beginArray();
        ConfigurationSection sec = cfg.getConfigurationSection("messages");
        if (sec != null) {
            int order = 0;
            for (String key : sec.getKeys(false)) {
                String id = key.toLowerCase(Locale.ROOT);
                String name = sec.getString(key + ".name", key);
                String format = sec.getString(key + ".format", "&a+ &f{player} &7ha entrado al servidor.");
                String perm = sec.getString(key + ".permission", "thundercosmetics.joinmessage." + id);
                CosmeticQuality quality = CosmeticQuality.fromString(sec.getString(key + ".quality", "SUPER"));
                List<String> desc = sec.getStringList(key + ".description");

                String sampleRaw = format.replace("{player}", SAMPLE_PLAYER);
                Component comp = ColorUtil.parseComponent(sampleRaw);
                List<NormalizedSpan> spans = ChatColorExporter.normalizeComponent(comp);

                j.beginObject();
                j.field("id", id);
                j.field("order", order++);
                j.field("displayName", ColorUtil.stripAll(name));
                j.field("category", "joinMessages");
                writeQuality(j, quality);
                writePermissions(j, perm, List.of("thundercosmetics.joinmessage." + id));
                writeStringArray(j, "description", cleanLines(desc));
                j.fieldNull("tebexPackageId");

                j.key("rawConfig").beginObject();
                j.field("name", name);
                j.field("format", format);
                j.field("quality", quality.name());
                j.field("permission", perm);
                writeStringArray(j, "description", desc);
                j.endObject();

                writeStringArray(j, "configVsImplementationDiff", List.of(
                        "JoinMessageManager.buildJoinBroadcast() solo reemplaza {player} y asigna event.joinMessage(component) en PlayerJoinEvent.",
                        "No reproduce sonidos, titulos ni particulas adicionales: es 100% representable como linea de chat."
                ));

                j.field("chatPreviewRepresentable", true);
                j.field("samplePlayer", SAMPLE_PLAYER);
                j.field("playerPlaceholderToken", "{player}");
                j.key("additionalEffects").beginObject();
                j.fieldNull("sound");
                j.fieldNull("title");
                j.fieldNull("particles");
                j.endObject();

                writeNormalizedSpans(j, spans);
                j.endObject();
            }
        }
        j.endArray();
    }

    private static void writeParticleTextures(JsonWriter j, String particle) {
        j.key("textures").beginArray();
        if ("DUST".equals(particle)) {
            for (int i = 0; i <= 7; i++) {
                j.value("assets/particles/generic_" + i + ".png");
            }
        } else if ("SCULK_SOUL".equals(particle)) {
            for (int i = 0; i <= 10; i++) {
                j.value("assets/particles/sculk_soul_" + i + ".png");
            }
        } else if ("TRIAL_SPAWNER_DETECTION".equals(particle)) {
            for (int i = 0; i <= 4; i++) {
                j.value("assets/particles/trial_spawner_detection_" + i + ".png");
            }
        }
        j.endArray();
    }

    private static void writeQuality(JsonWriter j, CosmeticQuality q) {
        j.key("quality").beginObject();
        j.field("id", q.name());
        j.field("nameColorRaw", q.getNameColor());
        j.endObject();
    }

    private static void writePermissions(JsonWriter j, String primary, List<String> compat) {
        j.key("availability").beginObject();
        j.field("permission", primary);
        writeStringArray(j, "compatPermissions", compat);
        j.field("defaultUnlocked", "none".equalsIgnoreCase(primary));
        j.endObject();
    }

    private static void writeNormalizedSpans(JsonWriter j, List<NormalizedSpan> spans) {
        j.key("normalizedComponents").beginArray();
        for (NormalizedSpan span : spans) {
            j.beginObject();
            j.field("text", span.text());
            j.field("color", span.colorHex());
            if (span.shadowColorHex() != null) j.field("shadowColor", span.shadowColorHex()); else j.fieldNull("shadowColor");
            j.field("bold", span.bold());
            j.field("italic", span.italic());
            j.field("underlined", span.underlined());
            j.field("strikethrough", span.strikethrough());
            j.field("obfuscated", span.obfuscated());
            j.field("font", span.font());
            j.endObject();
        }
        j.endArray();
    }

    private static void writeStringArray(JsonWriter j, String key, List<String> values) {
        j.key(key).beginArray();
        for (String v : values) {
            j.value(v);
        }
        j.endArray();
    }

    private static List<String> cleanLines(List<String> lines) {
        List<String> out = new ArrayList<>(lines.size());
        for (String l : lines) {
            out.add(ColorUtil.stripAll(l));
        }
        return out;
    }

    private static final class JsonWriter {
        private final StringBuilder sb;
        private final List<Boolean> needsComma = new ArrayList<>();
        private boolean afterKey = false;

        JsonWriter(StringBuilder sb) { this.sb = sb; }

        JsonWriter beginObject() {
            prepareValue();
            sb.append('{');
            needsComma.add(false);
            return this;
        }

        JsonWriter endObject() {
            boolean had = needsComma.remove(needsComma.size() - 1);
            if (had) { sb.append('\n'); indent(); }
            sb.append('}');
            afterKey = false;
            return this;
        }

        JsonWriter beginArray() {
            prepareValue();
            sb.append('[');
            needsComma.add(false);
            return this;
        }

        JsonWriter endArray() {
            boolean had = needsComma.remove(needsComma.size() - 1);
            if (had) { sb.append('\n'); indent(); }
            sb.append(']');
            afterKey = false;
            return this;
        }

        JsonWriter key(String name) {
            int idx = needsComma.size() - 1;
            if (needsComma.get(idx)) sb.append(',');
            sb.append('\n');
            indent();
            appendStr(name);
            sb.append(": ");
            needsComma.set(idx, true);
            afterKey = true;
            return this;
        }

        JsonWriter field(String k, String v) { key(k); return value(v); }
        JsonWriter field(String k, int v) { key(k); return value(v); }
        JsonWriter field(String k, double v) { key(k); return value(v); }
        JsonWriter field(String k, boolean v) { key(k); return value(v); }
        JsonWriter fieldNull(String k) { key(k); return valueNull(); }

        JsonWriter value(String v) {
            prepareValue();
            if (v == null) sb.append("null"); else appendStr(v);
            return this;
        }
        JsonWriter value(int v) { prepareValue(); sb.append(v); return this; }
        JsonWriter value(double v) { prepareValue(); sb.append(v); return this; }
        JsonWriter value(boolean v) { prepareValue(); sb.append(v ? "true" : "false"); return this; }
        JsonWriter valueNull() { prepareValue(); sb.append("null"); return this; }

        private void prepareValue() {
            if (!afterKey && !needsComma.isEmpty()) {
                int idx = needsComma.size() - 1;
                if (needsComma.get(idx)) sb.append(',');
                sb.append('\n');
                indent();
                needsComma.set(idx, true);
            }
            afterKey = false;
        }

        private void indent() {
            for (int i = 0; i < needsComma.size(); i++) sb.append("  ");
        }

        private void appendStr(String s) {
            sb.append('"');
            for (int i = 0; i < s.length(); i++) {
                char c = s.charAt(i);
                switch (c) {
                    case '"' -> sb.append("\\\"");
                    case '\\' -> sb.append("\\\\");
                    case '\b' -> sb.append("\\b");
                    case '\f' -> sb.append("\\f");
                    case '\n' -> sb.append("\\n");
                    case '\r' -> sb.append("\\r");
                    case '\t' -> sb.append("\\t");
                    default -> {
                        if (c < 0x20) sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                        else sb.append(c);
                    }
                }
            }
            sb.append('"');
        }
    }
}
