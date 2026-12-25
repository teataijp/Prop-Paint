package com.paintedprophunt.view;

import com.paintedprophunt.PaintedPropHunt;
import io.netty.handler.codec.DecoderException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.ArrayList;
import java.util.List;

/** One way only: a seeker's client reports, the server never answers. */
public final class ViewNet {
    private ViewNet() {}
    public static final int MAX = 128;

    /** Times in 1/16 hunt tick. Entries are ordered by start. */
    public record Report(int match, int seq, long from, long to, List<SightLog.Entry> seen) implements CustomPacketPayload {
        public static final Type<Report> TYPE = new Type<>(PaintedPropHunt.id("view/report"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Report> CODEC = StreamCodec.of((b, r) -> {
            b.writeVarInt(r.match); b.writeVarInt(r.seq); b.writeVarLong(r.from); b.writeVarInt((int) (r.to - r.from)); b.writeVarInt(r.seen.size());
            for (SightLog.Entry e : r.seen) {
                SightLog.Glimpse g = e.glimpse();
                b.writeUUID(g.hider()); b.writeVarInt((int) (e.start() - r.from)); b.writeVarInt((int) (e.end() - e.start())); b.writeBoolean(e.open());
                b.writeFloat(g.ex()); b.writeFloat(g.ey()); b.writeFloat(g.ez()); b.writeFloat(g.px()); b.writeFloat(g.py()); b.writeFloat(g.pz());
            }
        }, b -> {
            int match = b.readVarInt(), seq = b.readVarInt(); long from = b.readVarLong(); int len = span(b), n = b.readVarInt();
            if (n < 0 || n > MAX) throw new DecoderException("too many entries");
            List<SightLog.Entry> l = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                var id = b.readUUID(); long s = from + span(b), e = s + span(b); boolean open = b.readBoolean();
                l.add(new SightLog.Entry(new SightLog.Glimpse(id, coord(b), coord(b), coord(b), coord(b), coord(b), coord(b)), s, e, open));
            }
            return new Report(match, seq, from, from + len, l);
        });
        @Override public Type<Report> type() { return TYPE; }
    }
    private static int span(RegistryFriendlyByteBuf b) { int v = b.readVarInt(); if (v < 0 || v > ViewLedger.WINDOW) throw new DecoderException("window out of bounds"); return v; }
    private static float coord(RegistryFriendlyByteBuf b) { float f = b.readFloat(); if (!(Math.abs(f) < 3.2e7f)) throw new DecoderException("not a coordinate"); return f; }

    static void register(RegisterPayloadHandlersEvent e) {
        e.registrar("1").playToServer(Report.TYPE, Report.CODEC, (p, c) -> { if (c.player() instanceof ServerPlayer sp) ViewServer.INSTANCE.accept(sp, p); });
    }
}
