package com.paintedprophunt.form.client;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;

import java.util.List;

/** The marked support face lies on the right side of the right cells. */
public final class LockPreviewTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] a) {
        BlockPos cell = new BlockPos(5, 64, -3);
        for (Direction d : Direction.values()) {
            List<AABB> l = LockPreview.plates(cell, List.of(BlockPos.ZERO), d);
            check(l.size() == 1, "one plate towards " + d);
            var c = l.getFirst().getCenter();
            check(Math.abs(c.x - (5.5 + d.getStepX() * .5)) < 1e-6 && Math.abs(c.y - (64.5 + d.getStepY() * .5)) < 1e-6 && Math.abs(c.z - (-2.5 + d.getStepZ() * .5)) < 1e-6, "on the face towards " + d + ": " + c);
            double thin = d.getAxis().choose(l.getFirst().getXsize(), l.getFirst().getYsize(), l.getFirst().getZsize());
            check(thin < .01, "flat towards " + d);
        }
        // a door stands on its lower half only, a bed on both, a door on a wall touches it with both
        check(LockPreview.plates(cell, List.of(BlockPos.ZERO, new BlockPos(0, 1, 0)), Direction.DOWN).size() == 1, "door on the floor");
        check(LockPreview.plates(cell, List.of(BlockPos.ZERO, new BlockPos(1, 0, 0)), Direction.DOWN).size() == 2, "bed on the floor");
        check(LockPreview.plates(cell, List.of(BlockPos.ZERO, new BlockPos(0, 1, 0)), Direction.WEST).size() == 2, "tall object at a wall");
    }
}
