package com.thunderstudios.cosmetics.hook;

import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.event.PacketListenerAbstract;
import com.github.retrooper.packetevents.event.PacketListenerPriority;
import com.github.retrooper.packetevents.event.PacketSendEvent;
import com.github.retrooper.packetevents.protocol.chat.ChatType;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage;
import com.github.retrooper.packetevents.protocol.chat.message.ChatMessage_v1_19_3;
import com.github.retrooper.packetevents.protocol.packettype.PacketType;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerChatMessage;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerDisguisedChat;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerSystemChatMessage;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.geysermc.floodgate.api.FloodgateApi;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Reemplaza componentes ObjectComponent (&lt;head:...&gt;) en el chat saliente
 * por el glifo fijo de ItemsAdder (\uE978) unicamente para jugadores Bedrock.
 */
public class BedrockChatHeadHook extends PacketListenerAbstract {

    private static final String ICONIC_PLAYER_HEAD = "\uE978";

    public BedrockChatHeadHook() {
        super(PacketListenerPriority.NORMAL);
    }

    public void register() {
        PacketEvents.getAPI().getEventManager().registerListener(this);
        Bukkit.getLogger().info("[BedrockChatHeadHook] Listener PacketEvents registrado.");
    }

    public void unregister() {
        PacketEvents.getAPI().getEventManager().unregisterListener(this);
    }

    @Override
    public void onPacketSend(PacketSendEvent event) {
        var type = event.getPacketType();
        if (type != PacketType.Play.Server.SYSTEM_CHAT_MESSAGE
                && type != PacketType.Play.Server.DISGUISED_CHAT
                && type != PacketType.Play.Server.CHAT_MESSAGE) {
            return;
        }
        UUID uuid = event.getUser().getUUID();
        String uname = event.getUser().getName();
        boolean isBedrock = (uuid != null && FloodgateApi.getInstance().isFloodgatePlayer(uuid))
                || (uname != null && uname.startsWith("."));
        if (!isBedrock) {
            return;
        }

        try {
            if (type == PacketType.Play.Server.SYSTEM_CHAT_MESSAGE) {
                WrapperPlayServerSystemChatMessage wrapper = new WrapperPlayServerSystemChatMessage(event);
                Component original = wrapper.getMessage();
                Component replaced = replaceHeadComponents(original);
                if (replaced != original) {
                    wrapper.setMessage(replaced);
                    event.markForReEncode(true);
                    Bukkit.getLogger().info("[BedrockChatHeadHook] Reemplazado en " + type + " para " + uname);
                }
            } else if (type == PacketType.Play.Server.DISGUISED_CHAT) {
                WrapperPlayServerDisguisedChat wrapper = new WrapperPlayServerDisguisedChat(event);
                Component original = wrapper.getMessage();
                Component replaced = replaceHeadComponents(original);
                if (replaced != original) {
                    wrapper.setMessage(replaced);
                    event.markForReEncode(true);
                    Bukkit.getLogger().info("[BedrockChatHeadHook] Reemplazado en " + type + " para " + uname);
                }
            } else {
                WrapperPlayServerChatMessage wrapper = new WrapperPlayServerChatMessage(event);
                ChatMessage msg = wrapper.getMessage();
                boolean changed = false;

                Component original = msg.getChatContent();
                Component replaced = replaceHeadComponents(original);
                if (replaced != original) {
                    msg.setChatContent(replaced);
                    changed = true;
                }

                if (msg instanceof ChatMessage_v1_19_3 cm) {
                    var unsignedOpt = cm.getUnsignedChatContent();
                    if (unsignedOpt.isPresent()) {
                        Component uOrig = unsignedOpt.get();
                        Component uRep = replaceHeadComponents(uOrig);
                        if (uRep != uOrig) {
                            cm.setUnsignedChatContent(uRep);
                            changed = true;
                        }
                    }
                    ChatType.Bound fmt = cm.getChatFormatting();
                    if (fmt != null) {
                        Component nOrig = fmt.getName();
                        Component nRep = replaceHeadComponents(nOrig);
                        if (nRep != nOrig) {
                            fmt.setName(nRep);
                            changed = true;
                        }
                        Component tOrig = fmt.getTargetName();
                        if (tOrig != null) {
                            Component tRep = replaceHeadComponents(tOrig);
                            if (tRep != tOrig) {
                                fmt.setTargetName(tRep);
                                changed = true;
                            }
                        }
                    }
                }

                if (changed) {
                    event.markForReEncode(true);
                    Bukkit.getLogger().info("[BedrockChatHeadHook] Reemplazado en CHAT_MESSAGE para " + uname);
                }
            }
        } catch (Throwable t) {
            Bukkit.getLogger().warning("[BedrockChatHeadHook] Error procesando " + type + " para " + uname + ": " + t.getClass().getSimpleName() + " - " + t.getMessage());
        }
    }

    private static void logDebug(String type, Component c) {
        if (c == null) return;
        String s = c.toString();
        if (s.contains("head") || s.contains("Dragonmil65") || s.contains("Moon") || s.contains("Object")) {
            Bukkit.getLogger().info("[BedrockChatHeadHook] DEBUG " + type + " | " + s);
        }
    }

    private static Component replaceHeadComponents(Component component) {
        if (component == null) return null;

        boolean isObject = component.getClass().getName().contains("Object");
        boolean isFallbackText = component instanceof TextComponent tc && tc.content().matches("\\[.+ head\\]");

        List<Component> children = component.children();
        List<Component> updatedChildren = null;

        for (int i = 0; i < children.size(); i++) {
            Component child = children.get(i);
            Component nextChild = replaceHeadComponents(child);
            if (nextChild != child && updatedChildren == null) {
                updatedChildren = new ArrayList<>(children);
            }
            if (updatedChildren != null) {
                updatedChildren.set(i, nextChild);
            }
        }

        if (isObject || isFallbackText) {
            Component replacement = Component.text(ICONIC_PLAYER_HEAD, NamedTextColor.WHITE);
            return updatedChildren != null ? replacement.children(updatedChildren) : replacement;
        }

        return updatedChildren != null ? component.children(updatedChildren) : component;
    }
}
