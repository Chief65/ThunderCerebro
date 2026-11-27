package com.thunderstudios.cosmetics.modules.chatcolor;

import com.thunderstudios.cosmetics.ThunderCosmeticsPlugin;
import com.thunderstudios.cosmetics.model.CosmeticQuality;
import com.thunderstudios.cosmetics.util.ColorUtil;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.ShadowColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exportador estatico de chatcolors para integracion con la tienda Tebex.
 * Utiliza exactamente el mismo motor de formateo que ChatListener/ChatColorManager
 * y normaliza los componentes Adventure resultantes con herencia de estilos resuelta.
 */
public final class ChatColorExporter {

    public static final String SCHEMA_VERSION = "1.0.0";
    public static final String DEFAULT_TARGET_MC_VERSION = "1.21.11";
    public static final String DEFAULT_PLUGIN_VERSION = "2.0.0";
    public static final String SAMPLE_SENDER = "Ejemplo";
    public static final String SAMPLE_MESSAGE = "¡Así se verá tu mensaje en ThunderMC!";

    private static final Pattern HEX_CODE_PATTERN = Pattern.compile("(?i)#([0-9a-f]{6})");
    private static final Pattern LEGACY_COLOR_PATTERN = Pattern.compile("(?i)[&§]([0-9a-f])");

    private ChatColorExporter() {}

    public static Path exportFromPlugin(ThunderCosmeticsPlugin plugin, Path outputPath) throws IOException {
        String mcVersion = DEFAULT_TARGET_MC_VERSION;
        try {
            if (Bukkit.getServer() != null) {
                mcVersion = Bukkit.getMinecraftVersion();
            }
        } catch (Throwable ignored) {
        }
        String pluginVersion = plugin != null ? plugin.getDescription().getVersion() : DEFAULT_PLUGIN_VERSION;
        String json = buildExportJson(plugin.getChatColorManager(), pluginVersion, mcVersion);
        writeAtomicUtf8(outputPath, json);
        return outputPath;
    }

    public static String buildExportJson(ChatColorManager manager, String pluginVersion, String mcVersion) {
        StringBuilder sb = new StringBuilder(32768);
        JsonBuilder j = new JsonBuilder(sb);

        j.beginObject();
        j.field("schemaVersion", SCHEMA_VERSION);
        j.field("generatedAt", Instant.now().toString());

        j.key("plugin").beginObject();
        j.field("name", "ThunderCosmetics");
        j.field("version", pluginVersion != null ? pluginVersion : DEFAULT_PLUGIN_VERSION);
        j.endObject();

        j.field("minecraftTargetVersion", mcVersion != null ? mcVersion : DEFAULT_TARGET_MC_VERSION);

        j.key("sampleContext").beginObject();
        j.field("senderName", SAMPLE_SENDER);
        j.field("sampleMessage", SAMPLE_MESSAGE);
        j.endObject();

        writeChatFormatSection(j);
        writeFontSection(j);
        writeTextFormatsSection(j);
        writeChatColorsSection(j, manager);

        j.endObject();
        sb.append('\n');
        return sb.toString();
    }

    private static void writeChatFormatSection(JsonBuilder j) {
        j.key("chatFormat").beginObject();
        j.field("controlledByCore", false);
        j.field("listenerClass", "com.thunderstudios.cosmetics.listener.ChatListener");
        j.field("event", "io.papermc.paper.event.player.AsyncChatEvent");
        j.field("eventPriority", "HIGHEST");
        j.field("coreResponsibility", "Reemplaza exclusivamente event.message() tras limpiar colores previos; no construye prefijos, rangos, nicks ni separadores.");

        j.key("externalPlugins").beginArray();
        j.value("ZelChat");
        j.value("LuckPerms");
        j.value("PlaceholderAPI");
        j.endArray();

        j.field("template", "{prefix}{player}{separator}{message}");

        j.key("segments").beginObject();

        j.key("prefix").beginObject();
        j.field("controlledByCore", false);
        j.field("source", "ZelChat + LuckPerms / PlaceholderAPI (%thunder_tag%, %alonsotags_tag%)");
        j.field("placeholder", "{prefix}");
        j.endObject();

        j.key("player").beginObject();
        j.field("controlledByCore", false);
        j.field("source", "ZelChat + LuckPerms");
        j.field("placeholder", "{player}");
        j.field("fallbackSample", SAMPLE_SENDER);
        j.endObject();

        j.key("separator").beginObject();
        j.field("controlledByCore", false);
        j.field("source", "ZelChat (plugins/ZelChat/formatting/)");
        j.field("placeholder", "{separator}");
        j.endObject();

        j.key("message").beginObject();
        j.field("controlledByCore", true);
        j.field("source", "ThunderCosmetics (ChatColorManager.formatMessage)");
        j.field("placeholder", "{message}");
        j.field("defaultColorHex", "#AAAAAA");
        j.field("defaultColorCode", "&7");
        j.endObject();

        j.endObject();
        j.endObject();
    }

    private static void writeFontSection(JsonBuilder j) {
        j.key("font").beginObject();
        j.field("customFontAppliedByCore", false);
        j.field("defaultFont", "minecraft:default");
        j.fieldNull("resourcePackOverrides");
        j.endObject();
    }

    private static void writeTextFormatsSection(JsonBuilder j) {
        j.key("textFormats").beginArray();
        for (ChatFormatOption opt : ChatFormatOption.values()) {
            j.beginObject();
            j.field("id", opt.getId());
            j.field("displayName", ColorUtil.stripAll(opt.getDisplayName()));
            j.field("rawDisplayName", opt.getDisplayName());
            j.field("legacyCode", opt.getLegacyCode());
            j.field("miniMessageOpen", opt.getMiniOpen());
            j.field("miniMessageClose", opt.getMiniClose());
            j.field("permission", opt.getPermission());
            j.field("legacyPermission", opt.getLegacyCompatPermission());
            j.field("quality", opt.getQuality().name());
            j.field("clientAnimated", opt == ChatFormatOption.OBFUSCATED);
            j.endObject();
        }
        j.endArray();
    }

    private static void writeChatColorsSection(JsonBuilder j, ChatColorManager manager) {
        j.key("chatColors").beginArray();
        int order = 0;
        for (ChatColorFormat fmt : manager.getAllColors()) {
            writeChatColorEntry(j, manager, fmt, order++);
        }
        j.endArray();
    }

    private static void writeChatColorEntry(JsonBuilder j, ChatColorManager manager, ChatColorFormat fmt, int order) {
        String rawCode = fmt.getColorCode() != null ? fmt.getColorCode() : "&7";
        EffectMeta effect = analyzeEffect(rawCode);
        Component rendered = manager.formatMessage(rawCode, Collections.emptySet(), SAMPLE_MESSAGE);
        List<NormalizedSpan> spans = normalizeComponent(rendered);

        j.beginObject();
        j.field("id", fmt.getId().toLowerCase(Locale.ROOT));
        j.field("order", order);
        j.field("displayName", ColorUtil.stripAll(fmt.getDisplayName()));
        j.field("rawDisplayName", fmt.getDisplayName());
        j.field("category", effect.category);

        CosmeticQuality quality = fmt.getQuality();
        j.key("quality").beginObject();
        j.field("id", quality.name());
        j.field("nameColorRaw", quality.getNameColor());
        j.field("nameColorHex", resolveFirstHex(quality.getNameColor(), "#FFFFFF"));
        j.endObject();

        j.key("availability").beginObject();
        j.field("permission", fmt.getPermission());
        j.key("compatPermissions").beginArray();
        j.value("chatcolor.color." + fmt.getId().toLowerCase(Locale.ROOT));
        j.value("thundercosmetics.chatcolor." + fmt.getId().toLowerCase(Locale.ROOT));
        j.endArray();
        j.field("defaultUnlocked", false);
        j.endObject();

        j.fieldNull("tebexPackageId");

        j.key("description").beginArray();
        for (String line : fmt.getDescription()) {
            j.value(ColorUtil.stripAll(line));
        }
        j.endArray();

        // Definicion original y reglas del efecto
        j.key("effect").beginObject();
        j.field("type", effect.type);
        j.field("rawCode", rawCode);
        j.field("dependsOnMessageContent", effect.dependsOnMessageContent);

        j.key("colors").beginArray();
        for (String c : effect.colors) {
            j.value(c);
        }
        j.endArray();

        j.key("decorations").beginObject();
        j.field("bold", effect.decorations.get(TextDecoration.BOLD));
        j.field("italic", effect.decorations.get(TextDecoration.ITALIC));
        j.field("underlined", effect.decorations.get(TextDecoration.UNDERLINED));
        j.field("strikethrough", effect.decorations.get(TextDecoration.STRIKETHROUGH));
        j.field("obfuscated", effect.decorations.get(TextDecoration.OBFUSCATED));
        j.endObject();

        j.field("font", "minecraft:default");

        if (effect.isGradient) {
            j.key("gradient").beginObject();
            j.field("engine", "Adventure MiniMessage");
            j.field("colorSpace", "srgb");
            j.field("interpolation", "linear_per_codepoint");
            j.field("phase", 0.0);
            j.field("includesSpaces", true);
            j.key("stops").beginArray();
            for (String c : effect.colors) {
                j.value(c);
            }
            j.endArray();
            j.endObject();
        } else {
            j.fieldNull("gradient");
        }

        j.key("animation").beginObject();
        j.field("animated", false);
        j.field("type", "none");
        j.fieldNull("intervalMs");
        j.key("frames").beginArray().endArray();
        j.endObject();

        j.endObject(); // effect

        // Muestra renderizada por el motor real del plugin
        j.key("preview").beginObject();
        j.field("senderName", SAMPLE_SENDER);
        j.field("messageText", SAMPLE_MESSAGE);
        j.key("normalizedComponents").beginArray();
        for (NormalizedSpan span : spans) {
            j.beginObject();
            j.field("text", span.text);
            j.field("color", span.colorHex);
            if (span.shadowColorHex != null) {
                j.field("shadowColor", span.shadowColorHex);
            } else {
                j.fieldNull("shadowColor");
            }
            j.field("bold", span.bold);
            j.field("italic", span.italic);
            j.field("underlined", span.underlined);
            j.field("strikethrough", span.strikethrough);
            j.field("obfuscated", span.obfuscated);
            j.field("font", span.font);
            j.endObject();
        }
        j.endArray();
        j.endObject(); // preview

        j.endObject(); // chatColor entry
    }

    /**
     * Normaliza un Component de Adventure resolviendo la herencia de estilos
     * (color, decoraciones y font) desde los nodos padre hacia cada TextComponent hoja.
     */
    public static List<NormalizedSpan> normalizeComponent(Component root) {
        List<NormalizedSpan> rawSpans = new ArrayList<>();
        ResolvedStyle base = new ResolvedStyle("#AAAAAA", null, false, false, false, false, false, "minecraft:default");
        flattenComponent(root, base, rawSpans);

        List<NormalizedSpan> merged = new ArrayList<>();
        for (NormalizedSpan span : rawSpans) {
            if (span.text.isEmpty()) continue;
            if (!merged.isEmpty()) {
                NormalizedSpan prev = merged.get(merged.size() - 1);
                if (prev.sameStyle(span)) {
                    merged.set(merged.size() - 1, new NormalizedSpan(
                            prev.text + span.text,
                            prev.colorHex, prev.shadowColorHex, prev.bold, prev.italic, prev.underlined, prev.strikethrough, prev.obfuscated, prev.font
                    ));
                    continue;
                }
            }
            merged.add(span);
        }
        return merged;
    }

    private static void flattenComponent(Component comp, ResolvedStyle parentStyle, List<NormalizedSpan> out) {
        if (comp == null) return;
        Style s = comp.style();

        TextColor tc = s.color();
        String colorHex = tc != null ? formatHex(tc.value()) : parentStyle.colorHex;

        ShadowColor sc = s.shadowColor();
        String shadowHex = sc != null ? String.format(Locale.ROOT, "#%08X", sc.value()) : parentStyle.shadowColorHex;

        boolean bold = resolveDecoration(s.decoration(TextDecoration.BOLD), parentStyle.bold);
        boolean italic = resolveDecoration(s.decoration(TextDecoration.ITALIC), parentStyle.italic);
        boolean underlined = resolveDecoration(s.decoration(TextDecoration.UNDERLINED), parentStyle.underlined);
        boolean strikethrough = resolveDecoration(s.decoration(TextDecoration.STRIKETHROUGH), parentStyle.strikethrough);
        boolean obfuscated = resolveDecoration(s.decoration(TextDecoration.OBFUSCATED), parentStyle.obfuscated);

        Key fontKey = s.font();
        String font = fontKey != null ? fontKey.asString() : parentStyle.font;

        ResolvedStyle current = new ResolvedStyle(colorHex, shadowHex, bold, italic, underlined, strikethrough, obfuscated, font);

        if (comp instanceof TextComponent textComp) {
            String content = textComp.content();
            if (content != null && !content.isEmpty()) {
                out.add(new NormalizedSpan(content, current.colorHex, current.shadowColorHex, current.bold, current.italic,
                        current.underlined, current.strikethrough, current.obfuscated, current.font));
            }
        }

        for (Component child : comp.children()) {
            flattenComponent(child, current, out);
        }
    }

    private static boolean resolveDecoration(TextDecoration.State state, boolean inherited) {
        if (state == TextDecoration.State.TRUE) return true;
        if (state == TextDecoration.State.FALSE) return false;
        return inherited;
    }

    private static EffectMeta analyzeEffect(String rawCode) {
        Map<TextDecoration, Boolean> decs = new EnumMap<>(TextDecoration.class);
        for (TextDecoration td : TextDecoration.values()) {
            decs.put(td, false);
        }

        if (rawCode.startsWith("<gradient:")) {
            List<String> stops = new ArrayList<>();
            Matcher m = HEX_CODE_PATTERN.matcher(rawCode);
            while (m.find()) {
                stops.add("#" + m.group(1).toUpperCase(Locale.ROOT));
            }
            if (stops.isEmpty()) {
                stops.add("#AAAAAA");
            }
            return new EffectMeta("gradient", "minimessage_gradient", true, true, stops, decs);
        }

        if (rawCode.startsWith("<rainbow>")) {
            return new EffectMeta("gradient", "minimessage_rainbow", true, true, Collections.emptyList(), decs);
        }

        if (rawCode.contains("<shadow:")) {
            List<String> colors = new ArrayList<>();
            Matcher m = HEX_CODE_PATTERN.matcher(rawCode);
            while (m.find()) {
                colors.add("#" + m.group(1).toUpperCase(Locale.ROOT));
            }
            if (colors.isEmpty()) {
                colors.add("#FFFFFF");
            }
            return new EffectMeta("shadow", "minimessage_shadow", false, false, colors, decs);
        }

        List<String> colors = new ArrayList<>();
        Matcher hexM = HEX_CODE_PATTERN.matcher(rawCode);
        if (hexM.find()) {
            colors.add("#" + hexM.group(1).toUpperCase(Locale.ROOT));
        } else {
            Matcher legM = LEGACY_COLOR_PATTERN.matcher(rawCode);
            while (legM.find()) {
                String hex = legacyCharToHex(legM.group(1).toLowerCase(Locale.ROOT).charAt(0));
                if (hex != null) {
                    colors.clear();
                    colors.add(hex);
                }
            }
        }
        if (colors.isEmpty()) {
            colors.add("#AAAAAA");
        }

        String lower = rawCode.toLowerCase(Locale.ROOT);
        if (lower.contains("&l") || lower.contains("§l")) decs.put(TextDecoration.BOLD, true);
        if (lower.contains("&o") || lower.contains("§o")) decs.put(TextDecoration.ITALIC, true);
        if (lower.contains("&n") || lower.contains("§n")) decs.put(TextDecoration.UNDERLINED, true);
        if (lower.contains("&m") || lower.contains("§m")) decs.put(TextDecoration.STRIKETHROUGH, true);
        if (lower.contains("&k") || lower.contains("§k")) decs.put(TextDecoration.OBFUSCATED, true);

        return new EffectMeta("solid", "solid_legacy", false, false, colors, decs);
    }

    private static String resolveFirstHex(String raw, String fallback) {
        if (raw == null) return fallback;
        Matcher m = HEX_CODE_PATTERN.matcher(raw);
        if (m.find()) {
            return "#" + m.group(1).toUpperCase(Locale.ROOT);
        }
        return fallback;
    }

    private static String legacyCharToHex(char code) {
        NamedTextColor named = switch (code) {
            case '0' -> NamedTextColor.BLACK;
            case '1' -> NamedTextColor.DARK_BLUE;
            case '2' -> NamedTextColor.DARK_GREEN;
            case '3' -> NamedTextColor.DARK_AQUA;
            case '4' -> NamedTextColor.DARK_RED;
            case '5' -> NamedTextColor.DARK_PURPLE;
            case '6' -> NamedTextColor.GOLD;
            case '7' -> NamedTextColor.GRAY;
            case '8' -> NamedTextColor.DARK_GRAY;
            case '9' -> NamedTextColor.BLUE;
            case 'a' -> NamedTextColor.GREEN;
            case 'b' -> NamedTextColor.AQUA;
            case 'c' -> NamedTextColor.RED;
            case 'd' -> NamedTextColor.LIGHT_PURPLE;
            case 'e' -> NamedTextColor.YELLOW;
            case 'f' -> NamedTextColor.WHITE;
            default -> null;
        };
        return named != null ? formatHex(named.value()) : null;
    }

    private static String formatHex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    public static void writeAtomicUtf8(Path target, String content) throws IOException {
        Path parent = target.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        Path tempFile = target.resolveSibling(target.getFileName().toString() + ".tmp");
        Files.writeString(tempFile, content, StandardCharsets.UTF_8);
        try {
            Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tempFile, target, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Punto de entrada CLI offline para generar y validar chatcolors-preview.json
     * sin necesidad de levantar el servidor Paper.
     * Uso: java ... ChatColorExporter <ruta-chatcolors.yml> <ruta-salida.json> [mcVersion]
     */
    public static void main(String[] args) throws Exception {
        if (args.length < 2) {
            System.err.println("Uso: ChatColorExporter <chatcolors.yml> <output.json> [mcVersion]");
            System.exit(1);
        }
        File inputYaml = new File(args[0]);
        Path outputJson = Path.of(args[1]);
        String mcVersion = args.length >= 3 ? args[2] : DEFAULT_TARGET_MC_VERSION;

        YamlConfiguration config = YamlConfiguration.loadConfiguration(inputYaml);
        ChatColorManager manager = new ChatColorManager();
        manager.loadColorsFromYaml(config);

        String json = buildExportJson(manager, DEFAULT_PLUGIN_VERSION, mcVersion);
        writeAtomicUtf8(outputJson, json);
        System.out.println("Exportados " + manager.getAllColors().size() + " chatcolors a " + outputJson.toAbsolutePath());
    }

    private record ResolvedStyle(String colorHex, String shadowColorHex, boolean bold, boolean italic, boolean underlined,
                                 boolean strikethrough, boolean obfuscated, String font) {}

    public record NormalizedSpan(String text, String colorHex, String shadowColorHex, boolean bold, boolean italic, boolean underlined,
                                 boolean strikethrough, boolean obfuscated, String font) {
        boolean sameStyle(NormalizedSpan other) {
            return this.colorHex.equals(other.colorHex)
                    && java.util.Objects.equals(this.shadowColorHex, other.shadowColorHex)
                    && this.bold == other.bold
                    && this.italic == other.italic
                    && this.underlined == other.underlined
                    && this.strikethrough == other.strikethrough
                    && this.obfuscated == other.obfuscated
                    && this.font.equals(other.font);
        }
    }

    private record EffectMeta(String category, String type, boolean isGradient, boolean dependsOnMessageContent,
                              List<String> colors, Map<TextDecoration, Boolean> decorations) {}

    /**
     * Escritor JSON RFC 8259 compacto/formateado sin dependencias externas.
     */
    private static final class JsonBuilder {
        private final StringBuilder sb;
        private final List<Boolean> needsComma = new ArrayList<>();
        private final List<Boolean> isObject = new ArrayList<>();
        private boolean afterKey = false;

        JsonBuilder(StringBuilder sb) {
            this.sb = sb;
        }

        JsonBuilder beginObject() {
            prepareValue();
            sb.append('{');
            needsComma.add(false);
            isObject.add(true);
            return this;
        }

        JsonBuilder endObject() {
            int idx = needsComma.size() - 1;
            boolean hadItems = needsComma.remove(idx);
            isObject.remove(idx);
            if (hadItems) {
                sb.append('\n');
                indent();
            }
            sb.append('}');
            afterKey = false;
            return this;
        }

        JsonBuilder beginArray() {
            prepareValue();
            sb.append('[');
            needsComma.add(false);
            isObject.add(false);
            return this;
        }

        JsonBuilder endArray() {
            int idx = needsComma.size() - 1;
            boolean hadItems = needsComma.remove(idx);
            isObject.remove(idx);
            if (hadItems) {
                sb.append('\n');
                indent();
            }
            sb.append(']');
            afterKey = false;
            return this;
        }

        JsonBuilder key(String name) {
            int idx = needsComma.size() - 1;
            if (needsComma.get(idx)) {
                sb.append(',');
            }
            sb.append('\n');
            indent();
            appendEscapedString(name);
            sb.append(": ");
            needsComma.set(idx, true);
            afterKey = true;
            return this;
        }

        JsonBuilder field(String name, String value) {
            key(name);
            return value(value);
        }

        JsonBuilder field(String name, int value) {
            key(name);
            return value(value);
        }

        JsonBuilder field(String name, double value) {
            key(name);
            return value(value);
        }

        JsonBuilder field(String name, boolean value) {
            key(name);
            return value(value);
        }

        JsonBuilder fieldNull(String name) {
            key(name);
            return valueNull();
        }

        JsonBuilder value(String val) {
            prepareValue();
            if (val == null) {
                sb.append("null");
            } else {
                appendEscapedString(val);
            }
            return this;
        }

        JsonBuilder value(int val) {
            prepareValue();
            sb.append(val);
            return this;
        }

        JsonBuilder value(double val) {
            prepareValue();
            sb.append(val);
            return this;
        }

        JsonBuilder value(boolean val) {
            prepareValue();
            sb.append(val ? "true" : "false");
            return this;
        }

        JsonBuilder valueNull() {
            prepareValue();
            sb.append("null");
            return this;
        }

        private void prepareValue() {
            if (!afterKey && !needsComma.isEmpty()) {
                int idx = needsComma.size() - 1;
                if (needsComma.get(idx)) {
                    sb.append(',');
                }
                sb.append('\n');
                indent();
                needsComma.set(idx, true);
            }
            afterKey = false;
        }

        private void indent() {
            for (int i = 0; i < needsComma.size(); i++) {
                sb.append("  ");
            }
        }

        private void appendEscapedString(String s) {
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
                        if (c < 0x20) {
                            sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                        } else {
                            sb.append(c);
                        }
                    }
                }
            }
            sb.append('"');
        }
    }
}
