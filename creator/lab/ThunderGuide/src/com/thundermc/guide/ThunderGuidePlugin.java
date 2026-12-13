package com.thundermc.guide;

import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class ThunderGuidePlugin extends JavaPlugin implements CommandExecutor, TabCompleter {

    private record RightLine(String text, String color, boolean bold) {}
    private record GuideTab(String id, String icon, String label, String headerTitle, List<RightLine> lines) {}

    private final Map<String, GuideTab> tabs = new LinkedHashMap<>();

    @Override
    public void onEnable() {
        registerTabs();
        var cmd = getCommand("guia");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }
        getLogger().info("ThunderGuide v1.0.0 habilitado (2-Column Dialog UI).");
    }

    private void registerTabs() {
        tabs.put("primeros_pasos", new GuideTab("primeros_pasos", "\uED01", "Primeros pasos", "PRIMEROS PASOS", List.of(
                new RightLine("/menu", "#55FFFF", false),
                new RightLine("Accede a viajes, teams, subastas", "#E4E4E7", false),
                new RightLine("y otros men\u00FAs del servidor.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/niveles", "#55FFFF", false),
                new RightLine("Revisa tu progreso del nivel 1 al 90,", "#E4E4E7", false),
                new RightLine("emblemas y recompensas.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/cosmeticos", "#55FFFF", false),
                new RightLine("Equipa etiquetas, colores de chat,", "#E4E4E7", false),
                new RightLine("glows, auras y mascotas.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/spawn", "#55FFFF", false),
                new RightLine("Regresa al spawn para usar sus NPCs.", "#E4E4E7", false)
        )));

        tabs.put("viajes", new GuideTab("viajes", "\uED02", "Viajes y casas", "VIAJES Y CASAS", List.of(
                new RightLine("/sethome <nombre>", "#55FFFF", false),
                new RightLine("Guarda tu ubicaci\u00F3n actual como hogar", "#E4E4E7", false),
                new RightLine("para volver cuando quieras.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/home [nombre]", "#55FFFF", false),
                new RightLine("Abre tu men\u00FA de hogares o", "#E4E4E7", false),
                new RightLine("teletransp\u00F3rtate directamente.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/rtp", "#55FFFF", false),
                new RightLine("Teletransporte aleatorio a una zona", "#E4E4E7", false),
                new RightLine("segura del mundo Survival.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/pwarp", "#55FFFF", false),
                new RightLine("Visita tiendas y granjas de jugadores.", "#E4E4E7", false)
        )));

        tabs.put("economia", new GuideTab("economia", "\uED03", "Econom\u00EDa", "ECONOM\u00CDA", List.of(
                new RightLine("/bal", "#55FFFF", false),
                new RightLine("Consulta tu dinero disponible y el", "#E4E4E7", false),
                new RightLine("ranking econ\u00F3mico del servidor.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/shop", "#55FFFF", false),
                new RightLine("Compra y vende minerales, cultivos", "#E4E4E7", false),
                new RightLine("y bloques de construcci\u00F3n.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/ah", "#55FFFF", false),
                new RightLine("Explora la casa de subastas o vende", "#E4E4E7", false),
                new RightLine("tus \u00EDtems a otros jugadores.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/jobs", "#55FFFF", false),
                new RightLine("\u00DAnete a trabajos para ganar dinero.", "#E4E4E7", false)
        )));

        tabs.put("teams", new GuideTab("teams", "\uED04", "Teams", "TEAMS Y CLANES", List.of(
                new RightLine("/team create <nombre>", "#55FFFF", false),
                new RightLine("Funda tu propio team para jugar con", "#E4E4E7", false),
                new RightLine("amigos y competir.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/team invite <jugador>", "#55FFFF", false),
                new RightLine("Invita a otros jugadores a unirse", "#E4E4E7", false),
                new RightLine("a tu team.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/team chat", "#55FFFF", false),
                new RightLine("Habla por el canal privado exclusivo", "#E4E4E7", false),
                new RightLine("para miembros de tu team.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/team info", "#55FFFF", false),
                new RightLine("Consulta integrantes y estad\u00EDsticas.", "#E4E4E7", false)
        )));

        tabs.put("niveles", new GuideTab("niveles", "\uED05", "Niveles", "NIVELES Y EMBLEMAS", List.of(
                new RightLine("Progresi\u00F3n 1 - 90", "#55FFFF", false),
                new RightLine("Sube de nivel jugando, minando,", "#E4E4E7", false),
                new RightLine("cosechando y derrotando mobs.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("9 Franjas de Emblemas", "#55FFFF", false),
                new RightLine("Bronce, Plata, Oro, Esmeralda,", "#E4E4E7", false),
                new RightLine("Diamante, Amatista, Rub\u00ED, Zafiro...", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/nivel ascender", "#55FFFF", false),
                new RightLine("Al completar cada franja de 10 niveles,", "#E4E4E7", false),
                new RightLine("asciende al siguiente rango.", "#E4E4E7", false)
        )));

        tabs.put("comunidad", new GuideTab("comunidad", "\uED06", "Comunidad", "COMUNIDAD", List.of(
                new RightLine("/discord", "#55FFFF", false),
                new RightLine("\u00DAnete al Discord oficial para sorteos,", "#E4E4E7", false),
                new RightLine("soporte y novedades.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/voto", "#55FFFF", false),
                new RightLine("Vota diariamente por ThunderMC para", "#E4E4E7", false),
                new RightLine("recibir llaves y recompensas.", "#E4E4E7", false),
                new RightLine("", "#E4E4E7", false),
                new RightLine("/reglas", "#55FFFF", false),
                new RightLine("Consulta las normas de convivencia,", "#E4E4E7", false),
                new RightLine("comercio y PvP del servidor.", "#E4E4E7", false)
        )));
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Este comando solo puede ejecutarse in-game.");
            return true;
        }
        String tabId = (args.length > 0 && tabs.containsKey(args[0].toLowerCase()))
                ? args[0].toLowerCase()
                : "primeros_pasos";
        openGuideDialog(player, tabId);
        return true;
    }

    private void openGuideDialog(Player player, String activeTabId) {
        GuideTab active = tabs.getOrDefault(activeTabId, tabs.values().iterator().next());
        List<GuideTab> tabList = new ArrayList<>(tabs.values());

        // Construimos un array de componentes JSON/SNBT con alineacion exacta en pixeles (ancho 360px)
        List<String> parts = new ArrayList<>();

        // Filas 0..16:
        // - Tiras de fondo 360x20 en filas pares (0=bg_top, 2..14=bg_mid, 16=bg_bot)
        // - Cabecera derecha en fila 1 (x=138)
        // - 6 botones a la izquierda en filas 2, 4, 6, 8, 10, 12 (x=5)
        // - Contenido derecho en filas 3..16 (x=140)
        int totalRows = 16;
        for (int row = 0; row <= totalRows; row++) {
            parts.add("{text:\"\uED14" + space(-2) + "\",color:\"white\",shadow_color:0}");
            int curX = 0;

            if (row % 2 == 0) {
                String lSlice = (row == 0) ? "\uED15" : (row == totalRows ? "\uED17" : "\uED16");
                String rSlice = (row == 0) ? "\uED18" : (row == totalRows ? "\uED1A" : "\uED19");
                // left (124+1=125) + gap 7 (total 132) + right (228+1=229, total 361) -> retroceder 361
                parts.add("{text:\"" + lSlice + space(7) + rSlice + space(-361) + "\",color:\"white\",shadow_color:0}");
            }

            if (row == 1) {
                parts.add("{text:\"" + space(138) + "\uED13" + space(-211) + "\",color:\"white\",shadow_color:0}");
                parts.add("{text:\"" + active.icon() + " \",color:\"white\",shadow_color:0}");
                parts.add("{text:\"" + esc(active.headerTitle()) + " \",color:\"#A3FF75\",bold:true}");
                int titleW = pixelWidth(active.headerTitle() + " ", true);
                int dashCount = Math.max(4, (204 - 14 - titleW) / 9);
                String sep = "\u2500".repeat(dashCount);
                parts.add("{text:\"" + sep + "\",color:\"#4A505B\"}");
                curX = 138 + 6 + 14 + titleW + pixelWidth(sep, false);
            } else {
                // Botones en filas pares 2, 4, 6, 8, 10, 12
                if (row >= 2 && row <= 12 && row % 2 == 0) {
                    int tabIdx = (row / 2) - 1;
                    if (tabIdx < tabList.size()) {
                        GuideTab t = tabList.get(tabIdx);
                        boolean isActive = t.id().equals(active.id());
                        String bgGlyph = isActive ? "\uED11" : "\uED12";
                        String textColor = isActive ? "white" : "#A3FF75";
                        String hover = isActive
                                ? "{text:\"Pesta\u00F1a activa: " + esc(t.label()) + "\",color:\"#FEEB00\"}"
                                : "{text:\"Clic para abrir: " + esc(t.label()) + "\",color:\"gray\"}";
                        String click = "{action:\"run_command\",command:\"/guia " + t.id() + "\"}";

                        // Avanzar 5px desde borde izquierdo -> dibujar boton (114px + 1px) -> retroceder 111px
                        parts.add("{text:\"" + space(5) + bgGlyph + space(-111) + "\",color:\"white\",shadow_color:0,click_event:" + click + ",hover_event:{action:\"show_text\",value:" + hover + "}}");
                        parts.add("{text:\"" + t.icon() + " \",color:\"white\",shadow_color:0,click_event:" + click + ",hover_event:{action:\"show_text\",value:" + hover + "}}");
                        parts.add("{text:\"" + esc(t.label()) + "\",color:\"" + textColor + "\",bold:" + isActive + ",click_event:" + click + ",hover_event:{action:\"show_text\",value:" + hover + "}}");

                        int iconAndSpace = 10 + 4;
                        int labelW = pixelWidth(t.label(), isActive);
                        curX = 9 + iconAndSpace + labelW;
                    }
                } else if (row == 14) {
                    String hint = "Usa /guia <seccion>";
                    parts.add("{text:\"" + space(7) + hint + "\",color:\"#71717A\"}");
                    curX = 7 + pixelWidth(hint, false);
                } else if (row == 15) {
                    String hint = "para abrir directo.";
                    parts.add("{text:\"" + space(7) + hint + "\",color:\"#71717A\"}");
                    curX = 7 + pixelWidth(hint, false);
                }

                // Contenido derecho en filas 3..16 (mapeado a lines[row - 3])
                int lineIdx = row - 3;
                if (lineIdx >= 0 && lineIdx < active.lines().size()) {
                    RightLine rl = active.lines().get(lineIdx);
                    if (!rl.text().isEmpty()) {
                        int targetX = 138;
                        parts.add("{text:\"" + space(targetX - curX) + esc(rl.text()) + "\",color:\"" + rl.color() + "\",bold:" + rl.bold() + "}");
                        curX = targetX + pixelWidth(rl.text(), rl.bold());
                    }
                }
            }
            parts.add("{text:\"" + space(358 - curX) + "\uED14\",color:\"white\",shadow_color:0}");
            if (row < totalRows) {
                parts.add("{text:\"\\n\"}");
            }
        }

        String contentsArr = "[" + String.join(",", parts) + "]";
        String snbt = "{"
                + "type:\"minecraft:multi_action\","
                + "title:{text:\"Gu\u00EDa de ThunderMC\",color:\"#FEEB00\",bold:true},"
                + "can_close_with_escape:true,"
                + "pause:false,"
                + "columns:1,"
                + "body:[{type:\"minecraft:plain_message\",width:420,contents:" + contentsArr + "}],"
                + "actions:[{label:{text:\"Cerrar\",color:\"red\"},width:100}]"
                + "}";

        Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "minecraft:dialog show " + player.getName() + " " + snbt);
    }

    private static String space(int px) {
        if (px == 0) return "";
        StringBuilder sb = new StringBuilder();
        if (px < 0) {
            int rem = -px;
            int[] vals = {256, 128, 64, 32, 16, 8, 4, 2, 1};
            char[] chs = {'\uED28', '\uED27', '\uED26', '\uED25', '\uED24', '\uED23', '\uED22', '\uED21', '\uED20'};
            for (int i = 0; i < vals.length; i++) {
                while (rem >= vals[i]) { sb.append(chs[i]); rem -= vals[i]; }
            }
        } else {
            int rem = px;
            int[] vals = {256, 128, 64, 32, 16, 8, 4, 2, 1};
            char[] chs = {'\uED38', '\uED37', '\uED36', '\uED35', '\uED34', '\uED33', '\uED32', '\uED31', '\uED30'};
            for (int i = 0; i < vals.length; i++) {
                while (rem >= vals[i]) { sb.append(chs[i]); rem -= vals[i]; }
            }
        }
        return sb.toString();
    }

    private static int pixelWidth(String s, boolean bold) {
        int w = 0;
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            int adv = switch (c) {
                case 'i', '!', '.', ',', ':', ';', '|', '\u00ED' -> 2;
                case 'l', '`' -> 3;
                case 'I', 't', ' ' -> 4;
                case 'f', 'k' -> 5;
                case '\u2500' -> 9;
                default -> 6;
            };
            if (bold && c != ' ') adv += 1;
            w += adv;
        }
        return w;
    }

    private static String esc(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n");
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            List<String> out = new ArrayList<>();
            String prefix = args[0].toLowerCase();
            for (String k : tabs.keySet()) {
                if (k.startsWith(prefix)) out.add(k);
            }
            return out;
        }
        return List.of();
    }
}
