package com.paintedprophunt.core.paint;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;
import net.minecraft.network.VarInt;

import java.util.function.Consumer;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Compact wire form of ops, pixel tiles and whole paintings. Tiles hold at most 64x64 pixels: one colour, or a palette with 1 to 8 bit
 * indices, or raw RGB, deflated when that is smaller. No tile is ever larger than MAX_TILE_BYTES. Decoders check every length before they allocate.
 */
public final class PaintCodec {
    private PaintCodec() {}
    public static final int TILE = PaintOp.TILE, MAX_TILE_BYTES = TILE * TILE * 3 + TILE * TILE / 8 + 32;
    private static final ThreadLocal<Deflater> DEFLATER = ThreadLocal.withInitial(() -> new Deflater(4, true));
    private static final ThreadLocal<Inflater> INFLATER = ThreadLocal.withInitial(() -> new Inflater(true));

    private static IllegalArgumentException bad(String s) { return new IllegalArgumentException("paint data: " + s); }
    private static int bounded(int v, int lo, int hi, String what) { if (v < lo || v > hi) throw bad(what + " " + v); return v; }
    public static void zig(ByteBuf b, int v) { VarInt.write(b, v << 1 ^ v >> 31); }
    public static int zag(ByteBuf b) { int v = VarInt.read(b); return v >>> 1 ^ -(v & 1); }
    private static void colour(ByteBuf b, int argb) { b.writeMedium(argb); }

    // ---- pixels ----
    public static void writePixels(ByteBuf b, int[] px) {
        bounded(px.length, 1, TILE * TILE, "tile");
        Int2IntOpenHashMap palette = new Int2IntOpenHashMap();
        palette.defaultReturnValue(-1);
        int[] order = new int[256];
        int last = px[0] + 1;
        for (int p : px) if (p != last) {
            last = p;
            if (palette.get(p) < 0) { if (palette.size() == 256) { palette = null; break; } order[palette.size()] = p; palette.put(p, palette.size()); }
        }
        if (palette == null) {
            int mask = (px.length + 7) / 8;
            byte[] raw = new byte[mask + px.length * 3];
            for (int i = 0, o = mask; i < px.length; i++) {
                int p = px[i];
                if (p != 0) raw[i >> 3] |= (byte) (1 << (i & 7));
                raw[o++] = (byte) (p >> 16); raw[o++] = (byte) (p >> 8); raw[o++] = (byte) p;
            }
            packed(b, 2, raw);
            return;
        }
        int n = palette.size();
        if (n == 1) { b.writeByte(px[0] == 0 ? 0 : 1); if (px[0] != 0) colour(b, px[0]); return; }
        int bits = bits(n);
        byte[] raw = new byte[(px.length * bits + 7) / 8];
        int prev = px[0], idx = palette.get(prev);
        for (int i = 0; i < px.length; i++) {
            if (px[i] != prev) { prev = px[i]; idx = palette.get(prev); }
            int bit = i * bits;
            raw[bit >> 3] |= (byte) (idx << (bit & 7));
        }
        int blank = palette.get(0); // -1 when every pixel is painted
        packedHeader(b, 4, raw, buf -> {
            buf.writeByte(n - 1); VarInt.write(buf, blank + 1);
            for (int i = 0; i < n; i++) if (i != blank) colour(buf, order[i]);
        });
    }

    private static int bits(int colours) { return colours <= 2 ? 1 : colours <= 4 ? 2 : colours <= 16 ? 4 : 8; }
    private static void packed(ByteBuf b, int kind, byte[] raw) { packedHeader(b, kind, raw, x -> {}); }

    /** kind = plain bytes, kind + 1 = deflated. */
    private static void packedHeader(ByteBuf b, int kind, byte[] raw, Consumer<ByteBuf> header) {
        byte[] z = new byte[raw.length];
        int len = 0;
        if (raw.length > 24) {
            Deflater d = DEFLATER.get();
            d.reset(); d.setInput(raw); d.finish();
            len = d.deflate(z);
            if (!d.finished()) len = 0;
        }
        boolean small = len > 0 && len + 2 < raw.length;
        b.writeByte(small ? kind + 1 : kind);
        header.accept(b);
        if (small) { VarInt.write(b, len); b.writeBytes(z, 0, len); } else b.writeBytes(raw);
    }

    private static byte[] unpack(ByteBuf b, int size, boolean deflated) {
        byte[] raw = new byte[size];
        if (!deflated) { b.readBytes(raw); return raw; }
        byte[] z = new byte[bounded(VarInt.read(b), 1, size, "length")];
        b.readBytes(z);
        Inflater f = INFLATER.get();
        f.reset(); f.setInput(z);
        try { if (f.inflate(raw) != size) throw bad("short tile"); } catch (DataFormatException e) { throw bad("corrupt tile"); }
        return raw;
    }

    public static int[] readPixels(ByteBuf b, int count) {
        int[] px = new int[bounded(count, 1, TILE * TILE, "tile")];
        int kind = b.readUnsignedByte();
        switch (kind) {
            case 0 -> {}
            case 1 -> java.util.Arrays.fill(px, 0xFF000000 | b.readUnsignedMedium());
            case 2, 3 -> {
                int o = (count + 7) / 8;
                byte[] raw = unpack(b, o + count * 3, kind == 3);
                for (int i = 0; i < count; i++, o += 3)
                    if ((raw[i >> 3] >> (i & 7) & 1) != 0) px[i] = 0xFF000000 | (raw[o] & 255) << 16 | (raw[o + 1] & 255) << 8 | raw[o + 2] & 255;
            }
            case 4, 5 -> {
                int n = b.readUnsignedByte() + 1, blank = bounded(VarInt.read(b), 0, n, "blank") - 1;
                int[] palette = new int[n];
                for (int i = 0; i < n; i++) if (i != blank) palette[i] = 0xFF000000 | b.readUnsignedMedium();
                int bits = bits(n), m = (1 << bits) - 1;
                byte[] raw = unpack(b, (count * bits + 7) / 8, kind == 5);
                for (int i = 0; i < count; i++) {
                    int idx = raw[i * bits >> 3] >> (i * bits & 7) & m;
                    if (idx >= n) throw bad("palette index");
                    px[i] = palette[idx];
                }
            }
            default -> throw bad("tile kind " + kind);
        }
        return px;
    }

    // ---- ops ----
    public static void writeOp(ByteBuf b, PaintOp op) {
        b.writeByte(switch (op) { case PaintOp.Stroke s -> s.argb() == 0 ? 0 : 1; case PaintOp.Fill f -> f.argb() == 0 ? 2 : 3; case PaintOp.Paste p -> 4; case PaintOp.Region r -> 5; });
        b.writeInt(op.surface()); VarInt.write(b, op.w()); VarInt.write(b, op.h());
        switch (op) {
            case PaintOp.Stroke s -> {
                if (s.argb() != 0) colour(b, s.argb());
                b.writeByte(s.size());
                int[] p = s.points();
                VarInt.write(b, p.length / 2);
                for (int i = 0; i < p.length; i++) zig(b, i < 2 ? p[i] : p[i] - p[i - 2]);
            }
            case PaintOp.Fill f -> { if (f.argb() != 0) colour(b, f.argb()); }
            case PaintOp.Paste p -> block(b, p.x(), p.y(), p.bw(), p.bh(), p.px());
            case PaintOp.Region r -> block(b, r.x(), r.y(), r.bw(), r.bh(), r.px());
        }
    }
    private static void block(ByteBuf b, int x, int y, int bw, int bh, int[] px) {
        zig(b, x); zig(b, y); b.writeByte(bw); b.writeByte(bh); writePixels(b, px);
    }

    /** Checks only what protects memory; PaintOp.problem() does the rest on the main thread, where a refusal can be answered. */
    public static PaintOp readOp(ByteBuf b) {
        int kind = b.readUnsignedByte(), surface = b.readInt(), w = VarInt.read(b), h = VarInt.read(b);
        switch (kind) {
            case 0, 1 -> {
                int argb = kind == 0 ? 0 : 0xFF000000 | b.readUnsignedMedium(), size = b.readUnsignedByte();
                int[] p = new int[2 * bounded(VarInt.read(b), 1, PaintOp.MAX_POINTS, "points")];
                for (int i = 0; i < p.length; i++) p[i] = zag(b) + (i < 2 ? 0 : p[i - 2]);
                return new PaintOp.Stroke(surface, w, h, argb, size, p);
            }
            case 2, 3 -> { return new PaintOp.Fill(surface, w, h, kind == 2 ? 0 : 0xFF000000 | b.readUnsignedMedium()); }
            case 4, 5 -> {
                int x = zag(b), y = zag(b), bw = bounded(b.readUnsignedByte(), 1, TILE, "width"), bh = bounded(b.readUnsignedByte(), 1, TILE, "height");
                int[] px = readPixels(b, bw * bh);
                return kind == 4 ? new PaintOp.Paste(surface, w, h, x, y, bw, bh, px) : new PaintOp.Region(surface, w, h, x, y, bw, bh, px);
            }
            default -> throw bad("op " + kind);
        }
    }

    // ---- paintings ----
    /** Walks a painting tile by tile, so large ones can be sent over several ticks. Give it a private copy when edits go on. */
    public static final class Tiles {
        private final Painting painting;
        private final int[] surfaces;
        private int at, x, y;
        public Tiles(Painting p) { painting = p; surfaces = p.surfaces().stream().mapToInt(i -> i).toArray(); }
        public boolean done() { return at >= surfaces.length; }

        /** Writes the next tile worth sending. The first tile of a face always goes out, later blank ones do not. Returns the pixels looked at. */
        public int next(ByteBuf b) {
            int looked = 0;
            while (!done()) {
                Canvas c = painting.get(surfaces[at]);
                int tx = x, ty = y, tw = Math.min(TILE, c.w - x), th = Math.min(TILE, c.h - y), surface = surfaces[at];
                int[] px = read(c, tx, ty, tw, th);
                looked += px.length;
                if ((x += TILE) >= c.w) { x = 0; if ((y += TILE) >= c.h) { y = 0; at++; } }
                boolean blank = true;
                for (int p : px) if (p != 0) { blank = false; break; }
                if (blank && (tx | ty) != 0) continue;
                b.writeInt(surface); VarInt.write(b, c.w); VarInt.write(b, c.h); VarInt.write(b, tx / TILE); VarInt.write(b, ty / TILE);
                writePixels(b, px);
                break;
            }
            return looked;
        }
    }

    static int[] read(Canvas c, int x, int y, int w, int h) {
        int[] px = new int[w * h];
        for (int r = 0; r < h; r++) System.arraycopy(c.px, (y + r) * c.w + x, px, r * w, w);
        return px;
    }

    /** Puts tiles written by Tiles into a painting that starts empty. */
    public static void readTiles(ByteBuf b, Painting into) {
        while (b.isReadable()) {
            int surface = b.readInt(), w = VarInt.read(b), h = VarInt.read(b);
            Canvas c = into.open(surface, w, h);
            if (c == null) throw bad("face " + w + "x" + h);
            int x = bounded(VarInt.read(b), 0, (w - 1) / TILE, "tile") * TILE, y = bounded(VarInt.read(b), 0, (h - 1) / TILE, "tile") * TILE;
            int tw = Math.min(TILE, w - x), th = Math.min(TILE, h - y);
            int[] px = readPixels(b, tw * th);
            for (int r = 0; r < th; r++) System.arraycopy(px, r * tw, c.px, (y + r) * w + x, tw);
        }
    }

    /** Whole painting in one array, for results and the gallery. Large ones exceed a packet; split them. */
    public static byte[] encode(Painting p) {
        ByteBuf b = Unpooled.buffer();
        VarInt.write(b, p.revision);
        Tiles t = new Tiles(p);
        while (!t.done()) t.next(b);
        byte[] out = new byte[b.readableBytes()];
        b.readBytes(out);
        return out;
    }
    public static Painting decode(byte[] data) {
        ByteBuf b = Unpooled.wrappedBuffer(data);
        Painting p = new Painting();
        p.revision = VarInt.read(b);
        readTiles(b, p);
        return p;
    }
}
