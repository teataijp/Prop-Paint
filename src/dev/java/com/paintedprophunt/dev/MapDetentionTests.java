package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** The map Detention: it loads, holds its seekers, opens, has room for everybody and is as big as promised. */
public final class MapDetentionTests {
    private static final String ID = "paintedprophunt:detention";

    public static void register() {
        DevMod.add("map/detention", t -> {
            MapService.Info i = t.get(() -> Services.maps.info(ID));
            t.check(i != null && i.problem() == null, "playable: " + (i == null ? "absent" : i.problem()));
            t.check(i.preview().length > 20_000, "preview " + i.preview().length);
            Bot b = t.bot("Ina"); long[] worst = {0, 0}; MapService.Arena a = MapTests.prepare(t, ID, worst);
            t.log("slowest server tick while preparing " + worst[0] / 1_000_000 + " ms, " + worst[1] + " ticks");
            t.run(() -> {
                ServerLevel l = a.level(); AABB p = a.play();
                t.check(p.getXsize() * p.getZsize() >= 4200, "footprint " + p.getXsize() * p.getZsize());
                t.check(a.hiders().size() == 16 && a.seekers().size() == 8 && a.conversions().size() >= 5, "spawns for 16 players");
                for (MapService.Spot s : a.hiders()) { t.check(free(l, s.pos(), .3, .9), "hider fits at " + s.pos()); t.check(!a.waiting().contains(s.pos()), "hider outside the office"); }
                for (MapService.Spot s : a.seekers()) { t.check(free(l, s.pos(), .9, 2.7), "seeker fits at " + s.pos()); t.check(a.waiting().contains(s.pos()), "seeker inside the office"); }
                for (MapService.Spot s : a.conversions()) t.check(free(l, s.pos(), .9, 2.7), "conversion fits at " + s.pos());
                MapTests.tp(b, l, a.hiders().get(0).pos());
            });
            t.ticks(60);
            t.run(() -> {
                ServerLevel l = a.level();
                int pool = l.getEntitiesOfClass(Mob.class, a.spectate(), m -> true).size(); t.check(pool >= 10, "villagers, cats and hens are there: " + pool);
                for (Chicken c : l.getEntitiesOfClass(Chicken.class, a.spectate())) t.check(a.play().contains(c.position()), "hen in its pen " + c.position());
                t.check(!free(l, door(a), .9, 2.7) && closed(l, a), "doors shut before the bell");
                Services.maps.openDoors();
            });
            t.until(200, "the double doors are open", () -> free(a.level(), door(a), .9, 2.7));
            t.ticks(50); // the wings glide for 34 ticks
            t.run(() -> { ServerLevel l = a.level(); BlockPos d = BlockPos.containing(door(a)); for (int y = 0; y < 4; y++) for (int z = -2; z < 2; z++) t.check(l.getBlockState(d.offset(0, y, z)).isAir(), "doorway clear at " + y + "," + z); Services.maps.discard(); });
            t.until(200, "arena empties", () -> { for (var e : a.level().getAllEntities()) if (!(e instanceof ServerPlayer)) return false; return true; });
        });
    }

    /** Middle of the doorway of the headmaster's office, author coordinates 58, 9, 58. The first seeker stands at 60.5, 9, 57.5. */
    private static Vec3 door(MapService.Arena a) { return a.seekers().get(0).pos().add(-2, 0, .5); }
    private static boolean closed(ServerLevel l, MapService.Arena a) { BlockPos d = BlockPos.containing(door(a)); return l.getBlockState(d).is(Blocks.MANGROVE_PLANKS); }
    private static boolean free(ServerLevel l, Vec3 p, double w, double h) { return l.noCollision(new AABB(p.x - w / 2, p.y + .01, p.z - w / 2, p.x + w / 2, p.y + h, p.z + w / 2)); }
}
