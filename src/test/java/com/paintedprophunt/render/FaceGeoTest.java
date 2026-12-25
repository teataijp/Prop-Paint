package com.paintedprophunt.render;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import org.joml.Vector3f;

/** Canonical pose, canvas direction and names. The whole vanilla block list is covered by tools/preview/run.sh check. */
public class FaceGeoTest {
    static void eq(Object a, Object b, String w) { if (!a.equals(b)) throw new AssertionError(w + ": " + a + " != " + b); }
    static Vector3f v(float x, float y, float z) { return new Vector3f(x, y, z); }
    static void near(Vector3f a, float x, float y, float z, String w) { if (a.distance(x, y, z) > 1e-5f) throw new AssertionError(w + ": " + a); }

    public static void main(String[] args) {
        // south face seen from outside: left is west, so the canvas starts at the upper west corner and runs down first
        Vector3f[] south = {v(1, 1, 1), v(0, 1, 1), v(0, 0, 1), v(1, 0, 1)}; Vector3f n = FaceGeo.normal(south);
        near(n, 0, 0, 1, "normal"); int tl = FaceGeo.topLeft(south, n); near(south[tl], 0, 1, 1, "top left"); near(south[(tl + 1) & 3], 0, 0, 1, "then down"); near(south[(tl + 3) & 3], 1, 1, 1, "top right");
        for (int r = 1; r < 4; r++) { Vector3f[] o = new Vector3f[4]; for (int i = 0; i < 4; i++) o[i] = south[(i + r) & 3]; eq(FaceGeo.name("0,0,0", o, FaceGeo.normal(o), 64, 64), FaceGeo.name("0,0,0", south, n, 64, 64), "name does not depend on the first vertex"); near(o[FaceGeo.topLeft(o, n)], 0, 1, 1, "nor does the canvas"); }
        eq(FaceGeo.side(1, 16), 64, "full face"); eq(FaceGeo.side(1.272f, 16), 80, "crossed plant keeps whole texels"); eq(FaceGeo.side(.001f, 0), 1, "never empty"); eq(FaceGeo.side(20, 16), 512, "bounded");
        eq(FaceGeo.normal(new Vector3f[]{v(0, 0, 0), v(0, 0, 0), v(0, 0, 0), v(0, 0, 0)}).length(), 0f, "degenerate");

        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        BlockState f = Blocks.FURNACE.defaultBlockState(), planks = Blocks.OAK_PLANKS.defaultBlockState();
        for (Direction d : Direction.Plane.HORIZONTAL) near(BlockCanon.of(f.setValue(FurnaceBlock.FACING, d), 0).point(v(.5f + d.getStepX() * .5f, .5f, .5f + d.getStepZ() * .5f)), .5f, .5f, 0, "front " + d);
        // a furnace turned from north to east knows it twice (facing and turn count): only one may count
        near(BlockCanon.of(f.setValue(FurnaceBlock.FACING, Direction.EAST), 1).point(v(1, .5f, .5f)), .5f, .5f, 0, "turned front");
        near(BlockCanon.of(planks, 1).point(v(1, .5f, .5f)), .5f, .5f, 0, "planks turn by count"); near(BlockCanon.of(planks, 3).point(v(0, .5f, .5f)), .5f, .5f, 0, "planks three turns");
        eq(BlockCanon.of(planks, 1).offset(new BlockPos(1, 2, 0)), "0,2,-1", "part offsets turn along");
        BlockState log = Blocks.OAK_LOG.defaultBlockState();
        near(BlockCanon.of(log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), 0).point(v(.5f, .5f, 0)).sub(.5f, .5f, .5f), 1 * Math.signum(BlockCanon.of(log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), 0).point(v(.5f, .5f, 0)).x - .5f) * .5f, 0, 0, "bark stays at the side");
        eq(Math.abs(BlockCanon.of(log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.X), 0).point(v(1, .5f, .5f)).y - .5f), .5f, "cut end is upright");
        near(BlockCanon.of(Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.HALF, Half.TOP), 0).point(v(.5f, 1, .5f)), .5f, 0, .5f, "hanging stairs stand on their base");
        near(BlockCanon.of(Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true), 0).point(v(.5f, .5f, 1)), .5f, 3 / 16f, .5f, "open trapdoor lies down");
    }
}
