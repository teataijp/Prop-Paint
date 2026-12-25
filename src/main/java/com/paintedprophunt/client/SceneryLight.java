package com.paintedprophunt.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.ModList;

/**
 * World light for everything that is drawn beside blocks and must look like one of them. A result packs two things into a long: the lightmap
 * coordinate for setLight (sky << 16 | block, 0 to 240, fractions of a level kept) and the factor for the vertex colour (directional shade times
 * ambient occlusion). Use them with a block shader (RENDERTYPE_SOLID, CUTOUT ...) or any other that multiplies colour, texture and lightmap;
 * the entity shaders would shade a second time.
 *
 * Flat pictures: {@link #at(BlockAndTintGetter, Direction, Vec3)} is exactly what a full block face shows at that point.
 * A canvas is drawn as one quad per block cell, corners from {@link Face}. Things drawn on it take their vertices' light from the same place.
 */
public final class SceneryLight {
    private SceneryLight() {}
    /** Full light, no shade. */
    public static final long GLOW = pack(0xF000F0, 1);
    private static final Direction[] SIDES = Direction.values();

    public static long pack(int light, float shade) { return (long) Float.floatToRawIntBits(shade) << 32 | light & 0xFFFFFFFFL; }
    public static int light(long lit) { return (int) lit; }
    public static float shade(long lit) { return Float.intBitsToFloat((int) (lit >>> 32)); }
    /** Opaque grey ARGB vertex colour of the shade. */
    public static int colour(long lit) { int c = grey(shade(lit)); return 0xFF000000 | c << 16 | c << 8 | c; }
    /** The colour times the shade. */
    public static int colour(long lit, int argb) { return shaded(argb, shade(lit)); }
    static int grey(float s) { return Mth.clamp((int) (s * 255), 0, 255); }
    public static int shaded(int argb, float s) { return argb & 0xFF000000 | (int) (Math.min(255, (argb >> 16 & 255) * s)) << 16 | (int) (Math.min(255, (argb >> 8 & 255) * s)) << 8 | (int) Math.min(255, (argb & 255) * s); }

    /** Direction to the right on a face for somebody looking at it. */
    public static Direction right(Direction facing) { return facing.getAxis() == Direction.Axis.Y ? Direction.EAST : facing.getCounterClockWise(); }
    public static Direction up(Direction facing) { return facing == Direction.UP ? Direction.NORTH : facing == Direction.DOWN ? Direction.SOUTH : Direction.UP; }

    /** Light of a full block face looking along facing, at a point on it. Points up to half a block before or behind the block boundary count as on it. */
    public static long at(BlockAndTintGetter level, Direction facing, Vec3 p) { return ONE.get().at(level, facing, p.x, p.y, p.z); }
    private static final ThreadLocal<Face> ONE = ThreadLocal.withInitial(Face::new);

    /**
     * One block face, by vanilla's smooth lighting rules (ModelBlockRenderer.AmbientOcclusionFace for a full cube), or flat when smooth lighting is
     * off. Reusable, keeps the last cell. Corners in vanilla's vertex order: 0 upper left, 1 lower left, 2 lower right, 3 upper right.
     */
    public static final class Face {
        public final int[] light = new int[4];
        public final float[] shade = new float[4];
        /** Draw the quad as 1 2 3 0 instead of 0 1 2 3, so that it is split along the diagonal the neighbouring blocks use (Sodium chooses it by brightness). */
        public boolean flip;
        private Direction facing;
        private final BlockPos.MutableBlockPos cell = new BlockPos.MutableBlockPos(), at = new BlockPos.MutableBlockPos();
        private int lastLight; private float lastShade; private boolean lastOpen;

        public Face set(BlockAndTintGetter level, Direction facing, BlockPos front) { return set(level, facing, front.getX(), front.getY(), front.getZ()); }

        /** front: the cell the face looks into. */
        public Face set(BlockAndTintGetter level, Direction facing, int x, int y, int z) {
            this.facing = facing; cell.set(x, y, z);
            float side = level.getShade(facing, true);
            BlockState s = level.getBlockState(cell); int own = LevelRenderer.getLightColor(level, s, cell);
            if (!Minecraft.useAmbientOcclusion()) { java.util.Arrays.fill(light, own); java.util.Arrays.fill(shade, side); flip = false; return this; }
            float mid = s.getShadeBrightness(level, cell);
            Direction r = right(facing), u = up(facing);
            look(level, r, null); int rl = lastLight; float rs = lastShade; boolean ro = lastOpen;
            look(level, r.getOpposite(), null); int ll = lastLight; float ls = lastShade; boolean lo = lastOpen;
            look(level, u, null); int ul = lastLight; float us = lastShade; boolean uo = lastOpen;
            look(level, u.getOpposite(), null); int dl = lastLight; float ds = lastShade; boolean dn = lastOpen;
            // Between two blocked neighbours vanilla does not look at the corner behind them but counts one of the two twice.
            boolean across = facing.getAxis() == Direction.Axis.Y || facing == Direction.SOUTH;
            corner(level, 0, r.getOpposite(), u, ll, ls, lo, ul, us, uo, across, own, mid, side);
            corner(level, 1, r.getOpposite(), u.getOpposite(), ll, ls, lo, dl, ds, dn, across, own, mid, side);
            corner(level, 2, r, u.getOpposite(), rl, rs, ro, dl, ds, dn, across, own, mid, side);
            corner(level, 3, r, u, rl, rs, ro, ul, us, uo, across, own, mid, side);
            float a = shade[0] + shade[2], b = shade[1] + shade[3];
            flip = Sodium.LOADED && (a < b || a == b && light[0] + light[2] > light[1] + light[3]);
            return this;
        }

        private void look(BlockAndTintGetter level, Direction a, Direction b) {
            at.setWithOffset(cell, a); if (b != null) at.move(b);
            BlockState s = level.getBlockState(at);
            lastLight = LevelRenderer.getLightColor(level, s, at); lastShade = s.getShadeBrightness(level, at);
            lastOpen = !s.isViewBlocking(level, at) || s.getLightBlock(level, at) == 0;
        }

        private void corner(BlockAndTintGetter level, int i, Direction h, Direction v, int hl, float hs, boolean ho, int vl, float vs, boolean vo, boolean across, int own, float mid, float side) {
            int cl; float cs;
            if (ho || vo) { look(level, h, v); cl = lastLight; cs = lastShade; } else { cl = across ? hl : vl; cs = across ? hs : vs; }
            shade[i] = (hs + vs + cs + mid) * .25f * side;
            light[i] = (hl == 0 ? own : hl) + (vl == 0 ? own : vl) + (cl == 0 ? own : cl) + own >> 2 & 0xFF00FF;
        }

        /** Between the corners, u to the right and v up, both 0 to 1: the same two triangles the graphics card draws. */
        public long at(double u, double v) {
            float x = (float) Mth.clamp(u, 0, 1), y = (float) Mth.clamp(1 - v, 0, 1), a, b, c, d; // x right, y down; weights of upper left, lower left, lower right, upper right
            if (!flip) { if (y >= x) { a = 1 - y; b = y - x; c = x; d = 0; } else { a = 1 - x; b = 0; c = y; d = x - y; } }
            else if (x + y <= 1) { a = 1 - x - y; b = y; c = 0; d = x; } else { a = 0; b = 1 - x; c = x + y - 1; d = 1 - y; }
            int sky = Math.round((light[0] >> 16) * a + (light[1] >> 16) * b + (light[2] >> 16) * c + (light[3] >> 16) * d);
            int block = Math.round((light[0] & 255) * a + (light[1] & 255) * b + (light[2] & 255) * c + (light[3] & 255) * d);
            return pack(sky << 16 | block, shade[0] * a + shade[1] * b + shade[2] * c + shade[3] * d);
        }

        /** Light at a world position on this kind of face. Looks the cell up only when it is another one than before. Call {@link #forget} once per frame. */
        public long at(BlockAndTintGetter level, Direction f, double x, double y, double z) {
            int cx = Mth.floor(x + f.getStepX() * .5), cy = Mth.floor(y + f.getStepY() * .5), cz = Mth.floor(z + f.getStepZ() * .5);
            if (facing != f || cell.getX() != cx || cell.getY() != cy || cell.getZ() != cz) set(level, f, cx, cy, cz);
            return at(along(right(f), x - cx, y - cy, z - cz), along(up(f), x - cx, y - cy, z - cz));
        }
        public void forget() { facing = null; }
        private static double along(Direction d, double x, double y, double z) { double t = switch (d.getAxis()) { case X -> x; case Y -> y; case Z -> z; }; return d.getAxisDirection() == Direction.AxisDirection.POSITIVE ? t : 1 - t; }
    }

    private static final class Sodium { static final boolean LOADED = ModList.get() != null && ModList.get().isLoaded("sodium"); }

    /** Directional shade for any unit normal: vanilla's six values on the axes, NeoForge's blend in between. */
    public static float shade(BlockAndTintGetter level, float nx, float ny, float nz) {
        float y = (1 + ny) * .5f, down = level.getShade(Direction.DOWN, true), up = level.getShade(Direction.UP, true);
        return Math.min(1, nx * nx * level.getShade(Direction.EAST, true) + nz * nz * level.getShade(Direction.NORTH, true) + ny * ny * (down + (up - down) * y));
    }

    /**
     * Light of the cells in a box, copied once and then read at any point. For a corner of a block face this is the same average of four cells as
     * smooth lighting; for free shapes it fades evenly from cell to cell.
     */
    public static final class Volume {
        public final int x0, y0, z0, sx, sy, sz;
        /** Per cell: sky and block light 0 to 240, -1 for cells light does not enter; brightness for ambient occlusion. */
        private final short[] sky, block; private final float[] open;
        private final float[] dir = new float[6];
        private final boolean smooth;

        /** Box in blocks, both ends included; a cell more on every side is added here. */
        public Volume(BlockAndTintGetter level, int ax, int ay, int az, int bx, int by, int bz) {
            x0 = ax - 1; y0 = ay - 1; z0 = az - 1; sx = bx - ax + 3; sy = by - ay + 3; sz = bz - az + 3;
            int n = Math.multiplyExact(Math.multiplyExact(sx, sy), sz); sky = new short[n]; block = new short[n]; open = new float[n];
            smooth = Minecraft.useAmbientOcclusion();
            for (Direction d : SIDES) dir[d.ordinal()] = level.getShade(d, true);
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(); int i = 0;
            for (int y = 0; y < sy; y++) for (int z = 0; z < sz; z++) for (int x = 0; x < sx; x++, i++) {
                BlockState s = level.getBlockState(p.set(x0 + x, y0 + y, z0 + z));
                int l = LevelRenderer.getLightColor(level, s, p);
                boolean closed = !s.isAir() && s.isSolidRender(level, p) && s.getLightEmission(level, p) == 0;
                sky[i] = (short) (closed ? -1 : l >> 16 & 255); block[i] = (short) (closed ? -1 : l & 255);
                open[i] = smooth && !s.isAir() ? s.getShadeBrightness(level, p) : 1;
            }
        }

        /** Vertex at a world position with a unit normal. Looks half a block out along the normal, like a block face looks into the cell before it. */
        public long at(double x, double y, double z, float nx, float ny, float nz) {
            float side = Math.min(1, nx * nx * dir[Direction.EAST.ordinal()] + nz * nz * dir[Direction.NORTH.ordinal()] + ny * ny * (dir[0] + (dir[1] - dir[0]) * (1 + ny) * .5f));
            long r = mix(x + nx * .5, y + ny * .5, z + nz * .5, side);
            // Sunk into the ground or pressed against a wall: whatever light there is right here, then above.
            if (r == NONE) r = mix(x, y, z, side);
            if (r == NONE) r = mix(x, y + 1, z, side);
            return r == NONE ? pack(0, side * .4f) : r;
        }
        private static final long NONE = Long.MIN_VALUE;

        private long mix(double x, double y, double z, float side) {
            double gx = x - x0 - .5, gy = y - y0 - .5, gz = z - z0 - .5;
            int ix = Mth.floor(gx), iy = Mth.floor(gy), iz = Mth.floor(gz); float fx = (float) (gx - ix), fy = (float) (gy - iy), fz = (float) (gz - iz);
            float w = 0, sk = 0, bl = 0, ao = 0;
            for (int k = 0; k < 8; k++) {
                float q = ((k & 1) == 0 ? 1 - fx : fx) * ((k & 2) == 0 ? 1 - fy : fy) * ((k & 4) == 0 ? 1 - fz : fz);
                if (q <= 0) continue;
                int i = (Mth.clamp(iy + (k >> 1 & 1), 0, sy - 1) * sz + Mth.clamp(iz + (k >> 2), 0, sz - 1)) * sx + Mth.clamp(ix + (k & 1), 0, sx - 1);
                ao += open[i] * q;
                if (sky[i] < 0) continue;
                w += q; sk += sky[i] * q; bl += block[i] * q;
            }
            return w < .01f ? NONE : pack(Math.round(sk / w) << 16 | Math.round(bl / w), side * ao);
        }
    }
}
