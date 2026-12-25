package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Closing Time: loads, prepares, spawns fit, both shutters open, size rule, families, animals and staff, escalators carry a body. */
public final class MapClosingTimeTests {
    static final String ID = "paintedprophunt:closing_time";

    public static void register() {
        DevMod.add("map/closing_load", t -> {
            MapService.Info i = t.get(() -> Services.maps.info(ID));
            t.check(i != null && i.problem() == null, "playable: " + (i == null ? "absent" : i.problem()));
            Bot b = t.bot("Clo"); long[] worst = {0, 0}; MapService.Arena a = MapTests.prepare(t, ID, worst);
            t.log("slowest server tick while preparing " + worst[0] / 1_000_000 + " ms, " + worst[1] + " ticks");
            t.run(() -> {
                AABB p = a.play(); t.check(p.getXsize() * p.getZsize() >= 4200, "footprint " + p.getXsize() * p.getZsize());
                t.check(a.hiders().size() == 16 && a.seekers().size() >= 8 && a.conversions().size() >= 4, "spawns " + a.hiders().size() + " " + a.seekers().size());
                for (MapService.Spot s : a.hiders()) t.check(clear(a, s.pos(), .45, .9) && !a.waiting().contains(s.pos()), "hider fits at " + s.pos());
                for (List<MapService.Spot> l : List.of(a.seekers(), a.conversions(), List.of(a.safe()))) for (MapService.Spot s : l) t.check(clear(a, s.pos(), .9, 2.7), "seeker fits at " + s.pos());
                Map<Block, Integer> n = new HashMap<>(); BlockPos.betweenClosedStream(a.play()).forEach(q -> n.merge(a.level().getBlockState(q).getBlock(), 1, Integer::sum));
                long kinds = n.entrySet().stream().filter(e -> e.getValue() >= 6 && e.getKey() != Blocks.AIR && e.getKey() != Blocks.BARRIER).count();
                t.check(kinds >= 120, "block kinds with six or more: " + kinds);
                MapTests.tp(b, a.level(), a.hiders().get(0).pos());
            });
            t.ticks(60);
            t.run(() -> { List<Mob> m = a.level().getEntitiesOfClass(Mob.class, a.play()); t.check(m.size() == 9 && m.stream().allMatch(net.minecraft.world.entity.Entity::isInvulnerable), "five animals, four people: " + m.size()); });
            t.run(Services.maps::discard);
        });
        DevMod.add("map/closing_doors", t -> {
            Bot b = t.bot("Dusk"); MapService.Arena a = MapTests.prepare(t, ID, new long[2]); Vec3 in = a.seekers().get(0).pos();
            t.run(() -> { MapTests.tp(b, a.level(), in); b.walk = new Vec3(-.2, 0, 0); });
            t.ticks(60); double wall = in.x - 73.5 + 71;
            t.check(t.get(() -> b.player.getX()) > wall, "nobody leaves before release");
            t.run(Services.maps::openDoors); t.ticks(120);
            t.check(t.get(() -> b.player.getX()) < wall - 3, "the hunter walked out to the luggage: " + t.get(() -> b.player.getX()));
            t.run(Services.maps::discard);
        });
        DevMod.add("map/closing_escalator", t -> { // from the ground floor round Gerald up to the first gallery
            Bot b = t.bot("Rola"); MapService.Arena a = MapTests.prepare(t, ID, new long[2]); Vec3 o = a.seekers().get(0).pos().subtract(73.5, 5, 29.5).add(48, 5, 32);
            t.run(() -> MapTests.tp(b, a.level(), o.add(-.2, 0, 7.6)));
            t.ticks(20);
            for (int i = 0; i < 260 && t.get(() -> b.player.getY()) < o.y + 7.9; i++) {
                t.run(() -> { Vec3 p = b.player.position().subtract(o); double w = Math.atan2(p.z, p.x) - .22, r = 7.6; b.walk = new Vec3(Math.cos(w) * r - p.x, 0, Math.sin(w) * r - p.z).normalize().scale(.13); });
                t.ticks(1);
            }
            t.check(t.get(() -> b.player.getY()) > o.y + 7.9, "carried up to the first floor: " + t.get(() -> b.player.position().subtract(o)));
            t.run(Services.maps::discard);
        });
    }

    private static boolean clear(MapService.Arena a, Vec3 p, double w, double h) {
        AABB b = new AABB(p.x - w / 2, p.y + .01, p.z - w / 2, p.x + w / 2, p.y + h, p.z + w / 2);
        return a.level().noCollision(b) && Services.maps.solids(a.level(), b).isEmpty();
    }
}
