package com.paintedprophunt.map;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;

/** The empty overworld of a preset world: one small platform, so nobody ever falls while the session is closed. */
final class Void {
    private Void() {}
    static void platform(ServerLevel l) {
        BlockPos c = new BlockPos(0, 64, 0);
        if (l.getBlockState(c).isAir()) for (BlockPos p : BlockPos.betweenClosed(c.offset(-3, 0, -3), c.offset(3, 0, 3))) l.setBlock(p, (p.getX() + p.getZ() & 1) == 0 ? Blocks.BIRCH_PLANKS.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
        if (!l.getSharedSpawnPos().equals(c.above())) l.setDefaultSpawnPos(c.above(), 0);
    }
}
