package com.paintedprophunt.scenery;

import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/** Everything of a map that is neither block nor entity: meshes, texts, pictures, ropes. Immutable; in author coordinates in a manifest, in world coordinates once placed. */
public record Decor(List<Piece> pieces, List<Text> texts, List<Canvas> canvases, List<AABB> ropes) {
    public static final Decor NONE = new Decor(List.of(), List.of(), List.of(), List.of());
    public static final int MAX_PIECES = 2000, MAX_TEXTS = 64, MAX_CANVASES = 96, MAX_ROPES = 64;

    /** solid false: this copy has no collision, whatever its mesh says. */
    public record Piece(String mesh, Vec3 pos, float yaw, float pitch, float scale, Sway sway, boolean solid) {
        Piece move(Vec3 d) { return new Piece(mesh, pos.add(d), yaw, pitch, scale, sway, solid); }
        /** Mesh space to the world, relative to an origin. */
        public Matrix4f pose(Vec3 origin, double seconds) { return place(pos, origin, yaw, pitch, sway, seconds).scale(scale); }
    }

    public enum Style { HAND, BOLD, MARKER }
    /** pos is the middle of the text, size the height of its capital letters in blocks. outline 0 = none. bothSides: whoever looks from behind sees it turned around, so it always reads. phases: bit per Phase. */
    public record Text(String text, Vec3 pos, float yaw, float pitch, float size, Style style, int colour, int outline, float depth, boolean billboard, boolean glow, boolean bothSides, Sway sway, int phases) {
        Text move(Vec3 d) { return new Text(text, pos.add(d), yaw, pitch, size, style, colour, outline, depth, billboard, glow, bothSides, sway, phases); }
        public Matrix4f pose(Vec3 origin, double seconds, float yaw) { return place(pos, origin, yaw, pitch, sway, seconds); }
        public boolean shown(Phase p) { return (phases >> p.ordinal() & 1) != 0; }
    }

    private static Matrix4f place(Vec3 pos, Vec3 origin, float yaw, float pitch, Sway sway, double seconds) {
        Matrix4f m = new Matrix4f().translation((float) (pos.x - origin.x), (float) (pos.y - origin.y), (float) (pos.z - origin.z)).rotateY((float) -Math.toRadians(yaw)).rotateX((float) Math.toRadians(pitch));
        return sway.apply(m, seconds);
    }

    public boolean empty() { return pieces.isEmpty() && texts.isEmpty() && canvases.isEmpty() && ropes.isEmpty(); }

    public Decor move(Vec3i by) {
        Vec3 d = new Vec3(by.getX(), by.getY(), by.getZ());
        return new Decor(pieces.stream().map(p -> p.move(d)).toList(), texts.stream().map(t -> t.move(d)).toList(),
                canvases.stream().map(c -> new Canvas(c.id(), c.corner().add(d), c.facing(), c.w(), c.h(), c.texture())).toList(), ropes.stream().map(r -> r.move(d)).toList());
    }

    // ---- network

    void write(FriendlyByteBuf b) {
        List<String> names = pieces.stream().map(Piece::mesh).distinct().toList(); var index = new java.util.HashMap<String, Integer>(); for (String n : names) index.put(n, index.size());
        b.writeCollection(names, (x, n) -> x.writeUtf(n, 128));
        b.writeCollection(pieces, (x, p) -> { x.writeVarInt(index.get(p.mesh)); x.writeVec3(p.pos); x.writeFloat(p.yaw); x.writeFloat(p.pitch); x.writeFloat(p.scale); x.writeBoolean(p.solid); p.sway.write((FriendlyByteBuf) x); });
        b.writeCollection(texts, (x, t) -> {
            x.writeUtf(t.text, 256); x.writeVec3(t.pos); x.writeFloat(t.yaw); x.writeFloat(t.pitch); x.writeFloat(t.size); x.writeByte(t.style.ordinal()); x.writeInt(t.colour); x.writeInt(t.outline); x.writeFloat(t.depth);
            x.writeByte((t.billboard ? 1 : 0) | (t.glow ? 2 : 0) | (t.bothSides ? 4 : 0)); x.writeByte(t.phases); t.sway.write((FriendlyByteBuf) x);
        });
        b.writeCollection(canvases, (x, c) -> { x.writeUtf(c.id(), 64); x.writeVec3(c.corner()); x.writeByte(c.facing().get2DDataValue()); x.writeDouble(c.w()); x.writeDouble(c.h()); x.writeResourceLocation(c.texture()); });
        b.writeCollection(ropes, (x, r) -> { x.writeVec3(new Vec3(r.minX, r.minY, r.minZ)); x.writeVec3(new Vec3(r.maxX, r.maxY, r.maxZ)); });
    }

    static Decor read(FriendlyByteBuf b) {
        List<String> names = list(b, MAX_PIECES, () -> b.readUtf(128));
        List<Piece> pieces = list(b, MAX_PIECES, () -> { String n = names.get(b.readVarInt()); Vec3 at = b.readVec3(); float y = b.readFloat(), p = b.readFloat(), s = b.readFloat(); boolean solid = b.readBoolean(); return new Piece(n, at, y, p, s, Sway.read(b), solid); });
        List<Text> texts = list(b, MAX_TEXTS, () -> {
            String s = b.readUtf(256); Vec3 at = b.readVec3(); float y = b.readFloat(), p = b.readFloat(), size = b.readFloat(); Style st = Style.values()[Math.floorMod(b.readByte(), 3)]; int c = b.readInt(), o = b.readInt(); float d = b.readFloat(); int f = b.readByte(), ph = b.readUnsignedByte();
            return new Text(s, at, y, p, size, st, c, o, d, (f & 1) != 0, (f & 2) != 0, (f & 4) != 0, Sway.read(b), ph);
        });
        List<Canvas> canvases = list(b, MAX_CANVASES, () -> new Canvas(b.readUtf(64), b.readVec3(), Direction.from2DDataValue(b.readByte()), b.readDouble(), b.readDouble(), b.readResourceLocation()));
        return new Decor(pieces, texts, canvases, list(b, MAX_ROPES, () -> new AABB(b.readVec3(), b.readVec3())));
    }
    private static <T> List<T> list(FriendlyByteBuf b, int max, java.util.function.Supplier<T> one) {
        int n = b.readVarInt(); if (n < 0 || n > max) throw new io.netty.handler.codec.DecoderException("too many entries: " + n);
        List<T> l = new ArrayList<>(n); for (int i = 0; i < n; i++) l.add(one.get()); return List.copyOf(l);
    }

    /** Where the picture file of a "map/name" lies. */
    public static ResourceLocation picture(String name) { return ResourceLocation.fromNamespaceAndPath("paintedprophunt", "textures/scenery/" + name + ".png"); }
}
