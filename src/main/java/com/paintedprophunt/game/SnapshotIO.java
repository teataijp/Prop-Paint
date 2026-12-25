package com.paintedprophunt.game;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.FinalPose;
import com.paintedprophunt.api.Snapshot;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import io.netty.buffer.Unpooled;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.neoforged.neoforge.network.connection.ConnectionType;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

/** Snapshots as compact bytes. Works off the server thread, since a snapshot never changes. */
public final class SnapshotIO {
    private SnapshotIO() {}

    public static byte[] write(Snapshot s, RegistryAccess registries) {
        RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.buffer(), registries, ConnectionType.NEOFORGE);
        try {
            b.writeUUID(s.player()); b.writeUtf(s.name()); Appearance.CODEC.encode(b, s.appearance()); b.writeFloat(s.bodyYaw());
            b.writeVarLong(s.survivedTicks()); b.writeDouble(s.viewTicks()); b.writeBoolean(s.survivor()); FinalPose.CODEC.encode(b, s.pose());
            byte[] head = new byte[b.readableBytes()];
            b.readBytes(head);
            ByteArrayOutputStream raw = new ByteArrayOutputStream();
            try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(new DeflaterOutputStream(raw), 1 << 15))) {
                out.writeInt(head.length); out.write(head);
                out.writeInt(s.painting().revision); out.writeInt(s.painting().faces().size());
                for (var f : s.painting().faces().entrySet()) {
                    Canvas c = f.getValue();
                    out.writeInt(f.getKey()); out.writeShort(c.w); out.writeShort(c.h);
                    for (int px : c.px) out.writeInt(px);
                }
            }
            return raw.toByteArray();
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
        finally { b.release(); }
    }

    public static Snapshot read(byte[] data, RegistryAccess registries) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new InflaterInputStream(new ByteArrayInputStream(data)), 1 << 15))) {
            int n = in.readInt();
            if (n < 0 || n > 4 << 20) throw new IOException("snapshot head " + n);
            RegistryFriendlyByteBuf b = new RegistryFriendlyByteBuf(Unpooled.wrappedBuffer(in.readNBytes(n)), registries, ConnectionType.NEOFORGE);
            Painting g = new Painting();
            Snapshot s = new Snapshot(b.readUUID(), b.readUtf(), Appearance.CODEC.decode(b), g, b.readFloat(), b.readVarLong(), b.readDouble(), b.readBoolean(), FinalPose.CODEC.decode(b));
            g.revision = in.readInt();
            for (int i = in.readInt(); i > 0; i--) {
                Canvas c = g.open(in.readInt(), in.readUnsignedShort(), in.readUnsignedShort());
                if (c == null) throw new IOException("snapshot canvas");
                for (int k = 0; k < c.px.length; k++) c.px[k] = in.readInt();
            }
            return s;
        }
    }
}
