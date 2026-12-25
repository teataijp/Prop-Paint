package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.*;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** Self-test of the helpers that tours use to find their places, in a small fake arena. Runs only while no map module is installed. */
public final class HarnessTests {
    public static void register() {
        DevMod.add("harness/places", t -> {
            if (!Tour.inert(Services.maps)) throw new DevMod.Skip("a real map module is installed");
            Bot a = t.bot("Actor"), b = t.bot("Camera"); t.ticks(40);
            Tour o = Tour.fake(t, new RealClient(a.player), new RealClient(b.player));
            MapService real = Services.maps; BlockPos c = t.get(() -> t.level().getSharedSpawnPos().atY(-60)).offset(4, 0, 4);
            var arena = new MapService.Arena(null, t.level(), new AABB(Vec3.atLowerCornerOf(c), Vec3.atLowerCornerOf(c.offset(16, 6, 16))), null, List.of(), List.of(), List.of(), null, new AABB(0, 200, 0, 1, 201, 1));
            try {
                t.run(() -> {
                    Services.maps = new MapService() { @Override public Arena arena() { return arena; } };
                    for (int x = 0; x < 16; x++) for (int y = 0; y < 4; y++) t.level().setBlockAndUpdate(c.offset(x, y, 0), Blocks.STONE.defaultBlockState());
                    t.level().setBlockAndUpdate(c.offset(8, 0, 1), Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.SOUTH));
                    t.level().setBlockAndUpdate(c.offset(3, 1, 1), Blocks.OAK_BUTTON.defaultBlockState().setValue(ButtonBlock.FACING, Direction.SOUTH));
                    t.level().setBlockAndUpdate(c.offset(12, 3, 3), Blocks.STONE.defaultBlockState());
                    t.level().setBlockAndUpdate(c.offset(12, 2, 3), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
                });
                t.ticks(5);
                for (Class<?> k : new Class<?>[]{FurnaceBlock.class, ButtonBlock.class, LanternBlock.class}) {
                    Tour.View v = o.block(k.getSimpleName(), k); double d = v.feet().add(0, .81, 0).distanceTo(v.target()); t.log(k.getSimpleName() + " seen from " + v.feet() + " at " + v.target() + " face " + v.face());
                    t.check(d < 3.7 && t.get(() -> o.free(t.level(), BlockPos.containing(v.feet()), 2)), "a free standing place in reach");
                }
                t.check(o.findSide("furnace front", (l, p, d) -> l.getBlockState(p).getBlock() instanceof FurnaceBlock && l.getBlockState(p).getValue(FurnaceBlock.FACING) == d).face() == Direction.SOUTH, "the front on request");
                BlockPos floor = o.open(5, 7); t.check(t.get(() -> BlockPos.betweenClosedStream(floor, floor.offset(4, 2, 6)).allMatch(p -> t.level().getBlockState(p).isAir())), "open floor is empty");
                // a hider and a seeker with a clear line between them
                a.physics = b.physics = false; t.run(() -> a.player.connection.teleport(floor.getX() + 2.5, floor.getY(), floor.getZ() + 3.5, 0, 0)); t.ticks(2);
                Vec3 target = o.opposite(o.b, 4, () -> a.player); double d = t.get(() -> b.player.position().distanceTo(a.player.position()));
                t.check(d > 2 && d < 6, "seeker stands " + d + " away"); t.check(t.get(() -> b.player.getLookAngle().dot(target.subtract(b.player.getEyePosition()).normalize())) > .8, "and looks at the target");
            } finally { t.run(() -> Services.maps = real); }
        });
    }
}
