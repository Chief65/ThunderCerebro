package com.thunderstudios.probe.bot.nms;

import io.netty.channel.ChannelDuplexHandler;
import io.netty.channel.ChannelFutureListener;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.channel.ChannelOutboundHandlerAdapter;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.network.Connection;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.server.network.ServerCommonPacketListenerImpl;

import java.lang.reflect.Field;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * In-memory zero-allocation Netty Connection for synthetic ServerPlayers on Paper 1.21.11.
 * Suppresses outbound packet serialization to protect low-RAM sandboxes while auto-responding
 * to KeepAlive packets so bots never time out during endurance tests.
 */
public final class FakeConnection extends Connection {

    private static final Field PACKET_LISTENER_FIELD;
    private static final Field DISCONNECT_LISTENER_FIELD;

    static {
        Field pl = null;
        Field dl = null;
        try {
            pl = Connection.class.getDeclaredField("packetListener");
            pl.setAccessible(true);
            dl = Connection.class.getDeclaredField("disconnectListener");
            dl.setAccessible(true);
        } catch (Throwable ignored) {}
        PACKET_LISTENER_FIELD = pl;
        DISCONNECT_LISTENER_FIELD = dl;
    }

    private final AtomicLong globalPacketsSuppressed;
    private final AtomicBoolean closed = new AtomicBoolean(false);
    private volatile PacketListener localPacketListener;

    public FakeConnection(AtomicLong globalPacketsSuppressed) {
        super(PacketFlow.SERVERBOUND);
        this.globalPacketsSuppressed = globalPacketsSuppressed;
        // Provide standard vanilla Netty handler names so ProtocolLib / PacketEvents inject cleanly
        this.channel = new EmbeddedChannel();
        this.channel.pipeline()
                .addLast("splitter", new ChannelInboundHandlerAdapter())
                .addLast("decoder", new ChannelInboundHandlerAdapter())
                .addLast("prepender", new ChannelOutboundHandlerAdapter())
                .addLast("encoder", new ChannelOutboundHandlerAdapter())
                .addLast("packet_handler", new ChannelDuplexHandler());
        this.address = new InetSocketAddress(InetAddress.getLoopbackAddress(), 0);
        this.virtualHost = new InetSocketAddress("127.0.0.1", 25565);
        this.preparing = false;
    }

    @Override
    public <T extends PacketListener> void setupInboundProtocol(ProtocolInfo<T> protocolInfo, T listener) {
        this.localPacketListener = listener;
        try {
            if (PACKET_LISTENER_FIELD != null) {
                PACKET_LISTENER_FIELD.set(this, listener);
            }
            if (DISCONNECT_LISTENER_FIELD != null) {
                DISCONNECT_LISTENER_FIELD.set(this, listener);
            }
        } catch (Throwable ignored) {}
    }

    @Override
    public void setupOutboundProtocol(ProtocolInfo<?> protocolInfo) {
        // No-op: synthetic in-memory channel has no codec pipeline to reconfigure
    }

    @Override
    public PacketListener getPacketListener() {
        PacketListener superListener = super.getPacketListener();
        return superListener != null ? superListener : localPacketListener;
    }

    @Override
    public void send(Packet<?> packet) {
        handleOutbound(packet);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener sendListener) {
        handleOutbound(packet);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener sendListener, boolean flush) {
        handleOutbound(packet);
    }

    private void handleOutbound(Packet<?> packet) {
        if (closed.get() || packet == null) return;
        globalPacketsSuppressed.incrementAndGet();

        // Auto-echo KeepAlive so Paper does not kick synthetic players for timing out
        if (packet instanceof ClientboundKeepAlivePacket ka) {
            PacketListener listener = getPacketListener();
            if (listener instanceof ServerCommonPacketListenerImpl common) {
                try {
                    common.handleKeepAlive(new ServerboundKeepAlivePacket(ka.getId()));
                } catch (Throwable ignored) {}
            }
        }
    }

    @Override
    public void flushChannel() {
        // No-op
    }

    @Override
    public void tick() {
        // Controlled externally by BotManager
    }

    @Override
    public boolean isConnected() {
        return !closed.get() && this.channel != null && this.channel.isOpen();
    }

    @Override
    public SocketAddress getRemoteAddress() {
        return this.address;
    }

    @Override
    public String getLoggableAddress(boolean logIPs) {
        return "127.0.0.1:0";
    }

    @Override
    public void disconnect(Component reason) {
        closeChannelCleanly();
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
        closeChannelCleanly();
    }

    public void closeChannelCleanly() {
        if (closed.compareAndSet(false, true)) {
            if (this.channel != null && this.channel.isOpen()) {
                try {
                    this.channel.close();
                } catch (Throwable ignored) {}
            }
        }
    }
}
