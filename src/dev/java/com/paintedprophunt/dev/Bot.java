package com.paintedprophunt.dev;

import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.registration.NetworkRegistry;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * A simulated client on a loopback channel. It passes the real PlayerList join and leave paths, receives every packet
 * (inspect with received) and has simple gravity. It does NOT prove anything about rendering, voice or real latency.
 */
public final class Bot {
    /** Replaced by a respawn. */
    public ServerPlayer player;
    private final Connection connection;
    private final EmbeddedChannel channel;
    private final List<Object> inbox = new ArrayList<>();
    /** Horizontal velocity in blocks per tick while walking. */
    public Vec3 walk = Vec3.ZERO;
    public boolean physics = true;
    /** Moves like a real player instead: forward along the view with vanilla's own walking, jumping, swimming and climbing. */
    public boolean real, jump;
    public float forward;
    /** Set while network use is measured. */
    PacketMeter meter;
    private double fall;
    private boolean gone;

    private Bot(ServerPlayer p, Connection c, EmbeddedChannel ch) { player = p; connection = c; channel = ch; }

    static Bot join(MinecraftServer server, String name) {
        GameProfile profile = new GameProfile(UUIDUtil.createOfflinePlayerUUID(name), name);
        CommonListenerCookie cookie = CommonListenerCookie.createInitial(profile, false);
        ServerPlayer sp = new ServerPlayer(server, server.overworld(), profile, cookie.clientInformation());
        Connection c = new Connection(PacketFlow.SERVERBOUND);
        EmbeddedChannel ch = new EmbeddedChannel(c);
        NetworkRegistry.configureMockConnection(c);
        server.getPlayerList().placeNewPlayer(c, sp, cookie);
        Bot b = new Bot(sp, c, ch);
        DevMod.BOTS.add(b);
        return b;
    }

    public UUID id() { return player.getUUID(); }

    void tick() {
        if (gone) return;
        player = player.connection.player;
        drain();
        if (real) { player.zza = forward; player.setJumping(jump); }
        else if (physics && player.isAlive() && !player.isSpectator()) {
            fall = player.onGround() ? -0.08 : Math.max(-3, (fall - 0.08) * 0.98);
            player.move(MoverType.SELF, new Vec3(walk.x, fall, walk.z));
        }
        player.xo = player.getX(); player.yo = player.getY(); player.zo = player.getZ();
        player.doTick();
    }

    private void drain() {
        Object o;
        while ((o = channel.readOutbound()) != null) {
            if (meter != null) meter.count(o);
            if (o instanceof ClientboundCustomPayloadPacket p) inbox.add(p.payload()); else inbox.add(o);
            if (inbox.size() > 20000) inbox.subList(0, 10000).clear();
        }
    }

    /** All payloads or packets of a type received so far. Server thread only. */
    public <T> List<T> received(Class<T> type) {
        drain();
        List<T> out = new ArrayList<>();
        for (Object o : inbox) if (type.isInstance(o)) out.add(type.cast(o));
        return out;
    }

    public <T> T last(Class<T> type) { List<T> l = received(type); return l.isEmpty() ? null : l.get(l.size() - 1); }
    public void clearInbox() { drain(); inbox.clear(); }

    /** Delivers a client-to-server payload through the registered handler, exactly as a remote client would. */
    public void send(CustomPacketPayload payload) {
        player.connection.handleCustomPayload(new net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket(payload));
    }

    public void look(double x, double y, double z) {
        Vec3 d = new Vec3(x, y, z).subtract(player.getEyePosition());
        player.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z)));
        player.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
        player.setYHeadRot(player.getYRot());
    }

    public void disconnect() {
        if (gone) return;
        gone = true;
        DevMod.BOTS.remove(this);
        player.connection.onDisconnect(new net.minecraft.network.DisconnectionDetails(Component.literal("bot left")));
    }
}
