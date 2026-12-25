package com.paintedprophunt.dev;

import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.BundlePacket;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundCustomPayloadPacket;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.GameProtocols;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.util.Map;
import java.util.TreeMap;
import java.util.zip.Deflater;

/** Encodes what a bot is sent with the real game codec and counts bytes: plain, and as on the wire (compressed above 256 bytes like a vanilla server). */
final class PacketMeter {
    private final StreamCodec<io.netty.buffer.ByteBuf, Packet<? super ClientGamePacketListener>> codec;
    private final Deflater zip = new Deflater();
    /** packets, plain bytes, wire bytes by packet type */
    final Map<String, long[]> by = new TreeMap<>();

    PacketMeter(RegistryAccess r) { codec = GameProtocols.CLIENTBOUND_TEMPLATE.bind(RegistryFriendlyByteBuf.decorator(r, ConnectionType.NEOFORGE)).codec(); }

    @SuppressWarnings("unchecked")
    void count(Object o) {
        if (o instanceof BundlePacket<?> b) { b.subPackets().forEach(this::count); return; }
        if (!(o instanceof Packet<?> p)) return;
        String type = p instanceof ClientboundCustomPayloadPacket c ? c.payload().type().id().toString() : p.type().id().toString();
        long[] n = by.computeIfAbsent(type, k -> new long[3]);
        var buf = Unpooled.buffer();
        try { codec.encode(buf, (Packet<? super ClientGamePacketListener>) p); } catch (RuntimeException e) { by.computeIfAbsent("not encodable: " + type, k -> new long[3])[0]++; return; }
        int size = buf.readableBytes(), wire = size + 2;
        if (size >= 256) { zip.reset(); zip.setInput(buf.array(), buf.arrayOffset(), size); zip.finish(); byte[] out = new byte[8192]; wire = 5; while (!zip.finished()) wire += zip.deflate(out); }
        n[0]++; n[1] += size; n[2] += wire;
    }
    long[] total(String prefix) { long[] t = new long[3]; by.forEach((k, v) -> { if (k.startsWith(prefix)) for (int i = 0; i < 3; i++) t[i] += v[i]; }); return t; }
}
