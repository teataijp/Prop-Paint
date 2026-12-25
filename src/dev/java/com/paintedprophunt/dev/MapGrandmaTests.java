package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RedstoneLampBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** Grandma's House in a real server: loads, everybody fits, the clock opens on both sides and its hours light up. */
public final class MapGrandmaTests {
    private static final String ID = "paintedprophunt:grandmas_house";

    public static void register() {
        DevMod.add("map/grandma", t -> {
            MapService.Info i = t.get(() -> Services.maps.info(ID));
            t.check(i != null && i.problem() == null, "playable: " + (i == null ? "absent" : i.problem()));
            t.check(i.preview().length > 10_000 && i.minPlayers() <= 6 && i.maxPlayers() >= 16, "preview and player range");
            Bot b = t.bot("Nan"); long[] worst = {0, 0};
            MapService.Arena a = MapTests.prepare(t, ID, worst);
            t.log("slowest server tick while preparing " + worst[0] / 1_000_000 + " ms, " + worst[1] + " ticks");
            t.check(a.play().getXsize() * a.play().getZsize() >= 4200, "play area " + a.play());
            Vec3 door = t.get(() -> a.seekers().stream().map(MapService.Spot::pos).reduce(Vec3.ZERO, Vec3::add).scale(1.0 / a.seekers().size()));
            BlockPos inside = BlockPos.containing(door), front = new BlockPos(inside.getX() + 3, inside.getY(), inside.getZ()), back = front.offset(-6, 0, 0);
            t.run(() -> {
                t.check(a.hiders().size() >= 16 && a.seekers().size() >= 6 && a.conversions().size() >= 4, "spawns");
                fits(t, a, a.hiders(), .45, .9); fits(t, a, a.seekers(), .9, 2.7); fits(t, a, a.conversions(), .9, 2.7); fits(t, a, List.of(a.safe()), .9, 2.7);
                for (MapService.Spot s : a.hiders()) t.check(!a.waiting().contains(s.pos()), "no hider in the clock");
                for (BlockPos p : List.of(front, back)) t.check(!a.level().getBlockState(p).isAir(), "clock closed at " + p.toShortString());
                t.check(lamps(a, false) == 12 && lamps(a, true) == 0, "twelve dark hours");
                t.check(!Services.maps.solids(a.level(), a.play()).isEmpty(), "furniture meshes have bodies");
                MapTests.tp(b, a.level(), a.safe().pos()); Services.maps.openDoors();
            });
            t.ticks(140);
            t.run(() -> {
                for (BlockPos p : List.of(front, back)) for (int y = 0; y < 5; y++) for (int z = -2; z <= 2; z++) { BlockState s = a.level().getBlockState(p.offset(0, y, z)); t.check(s.isAir(), "door open at " + p.offset(0, y, z).toShortString() + " " + s); }
                t.check(lamps(a, true) == 12, "the hours are lit");
                Services.maps.discard();
            });
        });
    }

    private static void fits(TestCtx t, MapService.Arena a, List<MapService.Spot> l, double w, double h) {
        List<String> bad = new ArrayList<>();
        for (MapService.Spot s : l) {
            AABB box = new AABB(s.pos().x - w / 2, s.pos().y + .01, s.pos().z - w / 2, s.pos().x + w / 2, s.pos().y + h, s.pos().z + w / 2);
            if (!a.level().noCollision(box) || !Services.maps.solids(a.level(), box).isEmpty()) bad.add(s.pos().toString());
        }
        t.check(bad.isEmpty(), "everybody fits " + bad);
    }
    private static int lamps(MapService.Arena a, boolean lit) {
        ServerLevel l = a.level(); int n = 0; AABB w = a.waiting();
        for (BlockPos p : BlockPos.betweenClosed((int) w.minX, (int) w.minY, (int) w.minZ, (int) w.maxX, (int) w.maxY + 20, (int) w.maxZ)) { BlockState s = l.getBlockState(p); if (s.is(Blocks.REDSTONE_LAMP) && s.getValue(RedstoneLampBlock.LIT) == lit) n++; }
        return n;
    }
}
