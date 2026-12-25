package com.paintedprophunt.view.client;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.view.Quads;
import com.paintedprophunt.view.Rays;
import it.unimi.dsi.fastutil.objects.Reference2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.ArrayList;
import java.util.List;

/**
 * Blocks as they are drawn: the model's own quads with the holes of their textures, block entity models included. Whatever is blended (water,
 * stained glass, ice, slime) lets sight through.
 */
final class WorldSight implements Rays.Grid {
    private static final Direction[] SIDES = Direction.values();
    /** Time per frame for turning new block states into quads. Past it, outline boxes stand in for this frame. */
    private static final long BUILD = 2_000_000;
    private static final Object CLEAR = new Object();

    private final Reference2ObjectOpenHashMap<BlockState, Object> known = new Reference2ObjectOpenHashMap<>();
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(), next = new BlockPos.MutableBlockPos();
    private ClientLevel level;
    private LevelChunk chunk;
    private long built;

    void frame(ClientLevel l) { level = l; chunk = null; built = 0; }
    void forget() { known.clear(); level = null; chunk = null; }

    private BlockState state(int x, int y, int z) {
        if (level.isOutsideBuildHeight(y)) return null;
        LevelChunk c = chunk;
        if (c == null || c.getPos().x != x >> 4 || c.getPos().z != z >> 4) { c = level.getChunk(x >> 4, z >> 4); chunk = c; } // an empty chunk where nothing is loaded
        return c.getBlockState(at.set(x, y, z));
    }

    @Override public Quads at(int x, int y, int z) {
        BlockState s = state(x, y, z);
        if (s == null || s.isAir()) return null;
        Object q = known.get(s);
        if (q == null) q = learn(s);
        return q == CLEAR ? null : (Quads) q;
    }

    private Object learn(BlockState s) {
        Object q;
        if (s.getRenderShape() == RenderShape.INVISIBLE) q = CLEAR;
        else if (!s.getBlock().hasDynamicShape() && s.isSolidRender(level, at)) q = Quads.FULL;
        else if (blended(s)) q = CLEAR;
        else {
            if (built > BUILD) return boxes(s);
            long t = System.nanoTime();
            FormMesh m = ClientServices.forms.mesh(Appearance.block(s), null);
            Quads b = m.surfaces.isEmpty() ? boxes(s) : Quads.of(m, 0, .5, 0, .5);
            b.shifted = s.hasOffsetFunction();
            q = b; built += System.nanoTime() - t;
        }
        known.put(s, q);
        return q;
    }

    private static boolean blended(BlockState s) {
        return s.getRenderShape() == RenderShape.MODEL && Minecraft.getInstance().getBlockRenderer().getBlockModel(s).getRenderTypes(s, RandomSource.create(42), ModelData.EMPTY).contains(RenderType.translucent());
    }

    private Quads boxes(BlockState s) {
        List<double[]> l = new ArrayList<>();
        s.getShape(level, at).forAllBoxes((a, b, c, d, e, f) -> l.add(new double[]{a, b, c, d, e, f}));
        return Quads.boxes(l.toArray(double[][]::new));
    }

    @Override public boolean culled(int x, int y, int z, int side) {
        Direction d = SIDES[side];
        BlockState n = state(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ()), s = state(x, y, z);
        return n != null && s != null && s.skipRendering(n, d);
    }

    @Override public void shift(int x, int y, int z, double[] out) {
        Vec3 o = state(x, y, z).getOffset(level, next.set(x, y, z));
        out[0] = o.x; out[1] = o.y; out[2] = o.z;
    }
}
