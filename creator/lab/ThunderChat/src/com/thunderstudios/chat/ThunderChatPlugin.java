package com.thunderstudios.chat;

import com.destroystokyo.paper.profile.ProfileProperty;
import io.papermc.paper.event.player.AsyncChatEvent;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.object.ObjectContents;
import net.kyori.adventure.text.object.PlayerHeadObjectContents;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import net.milkbowl.vault.chat.Chat;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.plugin.RegisteredServiceProvider;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class ThunderChatPlugin extends JavaPlugin implements Listener, TabCompleter {

    private static final MiniMessage FULL_MM = MiniMessage.miniMessage();

    private static final MiniMessage SAFE_PLAYER_MM = MiniMessage.builder()
            .tags(TagResolver.builder()
                    .resolver(StandardTags.color())
                    .resolver(StandardTags.gradient())
                    .resolver(StandardTags.rainbow())
                    .resolver(StandardTags.transition())
                    .resolver(StandardTags.pride())
                    .resolver(StandardTags.shadowColor())
                    .resolver(StandardTags.decorations())
                    .resolver(StandardTags.reset())
                    .build())
            .build();

    private static final LegacyComponentSerializer LEGACY_AMPERSAND =
            LegacyComponentSerializer.builder().character('&').hexColors().build();

    private static final LegacyComponentSerializer LEGACY_SECTION =
            LegacyComponentSerializer.builder().character('§').hexColors().build();

    private static final Pattern HEX_AMPERSAND = Pattern.compile("&#([0-9a-fA-F]{6})");

    private Chat vaultChat;
    private boolean placeholderApiEnabled;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        hookOptionalDependencies();

        getServer().getPluginManager().registerEvents(this, this);
        var cmd = getCommand("thunderchat");
        if (cmd != null) {
            cmd.setExecutor(this);
            cmd.setTabCompleter(this);
        }

        getLogger().info("ThunderChat habilitado correctamente (Paper 1.21.11 / MiniMessage).");
    }

    private void hookOptionalDependencies() {
        if (Bukkit.getPluginManager().isPluginEnabled("Vault")) {
            RegisteredServiceProvider<Chat> rsp = getServer().getServicesManager().getRegistration(Chat.class);
            if (rsp != null) {
                vaultChat = rsp.getProvider();
            }
        }
        placeholderApiEnabled = Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI");
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onAsyncChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        String rawMessage = extractPlainText(event.message());
        Component rendered = formatChatMessage(player, rawMessage);
        event.renderer((source, sourceDisplayName, message, viewer) -> rendered);
    }

    private static String extractPlainText(Component component) {
        StringBuilder sb = new StringBuilder();
        appendPlainText(component, sb);
        return sb.toString();
    }

    private static void appendPlainText(Component component, StringBuilder sb) {
        if (component instanceof TextComponent text) {
            sb.append(text.content());
        }
        for (Component child : component.children()) {
            appendPlainText(child, sb);
        }
    }

    private Component formatChatMessage(Player player, String rawMessage) {
        String format = getConfig().getString(
                "chat-format",
                "<prefix><player_head> <white><name></white> <dark_gray>»</dark_gray> <gray><message></gray>"
        );

        if (placeholderApiEnabled && getConfig().getBoolean("use-placeholderapi", false)) {
            try {
                format = me.clip.placeholderapi.PlaceholderAPI.setPlaceholders(player, format);
            } catch (Throwable ignored) {
                // Evita romper el chat si una expansion de PAPI no soporta ejecucion asincrona
            }
        }

        Component prefixComp = resolveVaultAffix(player, true);
        Component suffixComp = resolveVaultAffix(player, false);
        Component headComp = buildPlayerHeadComponent(player);
        Component messageComp = parsePlayerMessage(player, rawMessage);

        return FULL_MM.deserialize(
                format,
                Placeholder.component("prefix", prefixComp),
                Placeholder.component("suffix", suffixComp),
                Placeholder.component("player_head", headComp),
                Placeholder.component("head", headComp),
                Placeholder.unparsed("name", player.getName()),
                Placeholder.component("displayname", player.displayName()),
                Placeholder.component("message", messageComp)
        );
    }

    private Component parsePlayerMessage(Player player, String rawMessage) {
        if (player.hasPermission("thunderchat.minimessage.all")) {
            return FULL_MM.deserialize(rawMessage);
        }
        if (player.hasPermission("thunderchat.minimessage")) {
            return SAFE_PLAYER_MM.deserialize(rawMessage);
        }
        return Component.text(rawMessage);
    }

    private Component resolveVaultAffix(Player player, boolean prefix) {
        if (vaultChat == null) {
            return Component.empty();
        }
        String raw = prefix ? vaultChat.getPlayerPrefix(player) : vaultChat.getPlayerSuffix(player);
        if (raw == null || raw.isEmpty()) {
            return Component.empty();
        }
        if (raw.indexOf('<') >= 0 && raw.indexOf('>') > raw.indexOf('<')) {
            return FULL_MM.deserialize(raw);
        }
        if (getConfig().getBoolean("parse-legacy-vault-prefix", true)) {
            String normalized = translateHexAmpersand(raw);
            if (normalized.indexOf('§') >= 0) {
                return LEGACY_SECTION.deserialize(normalized);
            }
            return LEGACY_AMPERSAND.deserialize(normalized);
        }
        return Component.text(raw);
    }

    private static String translateHexAmpersand(String input) {
        Matcher matcher = HEX_AMPERSAND.matcher(input);
        StringBuilder sb = new StringBuilder(input.length());
        while (matcher.find()) {
            matcher.appendReplacement(sb, "&#" + matcher.group(1));
        }
        matcher.appendTail(sb);
        return sb.toString();
    }

    private Component buildPlayerHeadComponent(Player player) {
        PlayerHeadObjectContents.Builder builder = ObjectContents.playerHead()
                .id(player.getUniqueId())
                .name(player.getName())
                .hat(true);

        for (ProfileProperty prop : player.getPlayerProfile().getProperties()) {
            String sig = prop.getSignature();
            if (sig != null && !sig.isEmpty()) {
                builder.profileProperty(PlayerHeadObjectContents.property(prop.getName(), prop.getValue(), sig));
            } else {
                builder.profileProperty(PlayerHeadObjectContents.property(prop.getName(), prop.getValue()));
            }
        }
        return Component.object(builder.build());
    }

    private Component commandPrefix() {
        String raw = getConfig().getString(
                "command-prefix",
                "<bold><#FEEB00><shadow:#00E5FFFF>Thu</shadow><shadow:#55AAFFFF>nd</shadow><shadow:#CC44FFFF>er</shadow><shadow:#FF2E93FF>MC:</shadow></#FEEB00></bold> "
        );
        return FULL_MM.deserialize(raw);
    }

    private void sendPrefixed(CommandSender sender, String miniMessageBody) {
        sender.sendMessage(commandPrefix().append(FULL_MM.deserialize(miniMessageBody)));
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            sendHelp(sender);
            return true;
        }

        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "reload" -> {
                if (!sender.hasPermission("thunderchat.admin")) {
                    sendPrefixed(sender, getConfig().getString("messages.no-permission", "<red>No tienes permiso.</red>"));
                    return true;
                }
                reloadConfig();
                hookOptionalDependencies();
                sendPrefixed(sender, getConfig().getString("messages.reloaded", "<green>Configuracion recargada.</green>"));
                return true;
            }
            case "test" -> {
                if (!sender.hasPermission("thunderchat.admin")) {
                    sendPrefixed(sender, getConfig().getString("messages.no-permission", "<red>No tienes permiso.</red>"));
                    return true;
                }
                String sample = args.length > 1
                        ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length))
                        : "Hola <#FEEB00>ThunderMC</#FEEB00>!";
                sendPrefixed(sender, getConfig().getString("messages.test-preview", "<gray>Vista previa del chat:</gray>"));
                if (sender instanceof Player player) {
                    sender.sendMessage(formatChatMessage(player, sample));
                } else {
                    sendPrefixed(sender, "<white>Consola</white> <dark_gray>»</dark_gray> <gray>" + sample + "</gray>");
                }
                return true;
            }
            default -> {
                sendHelp(sender);
                return true;
            }
        }
    }

    private void sendHelp(CommandSender sender) {
        sendPrefixed(sender, getConfig().getString("messages.help-header", "<gray>Comandos disponibles:</gray>"));
        sendPrefixed(sender, getConfig().getString("messages.help-reload", "<#FEEB00>/tc reload</#FEEB00> <dark_gray>-</dark_gray> <gray>Recarga config.yml</gray>"));
        sendPrefixed(sender, getConfig().getString("messages.help-test", "<#FEEB00>/tc test [texto]</#FEEB00> <dark_gray>-</dark_gray> <gray>Vista previa</gray>"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return List.of("help", "reload", "test").stream()
                    .filter(s -> s.startsWith(prefix))
                    .toList();
        }
        return List.of();
    }
}
