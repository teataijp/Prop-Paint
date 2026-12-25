package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Closing Time: loads, prepares, spawns fit, both shutters open, size rule, animals and staff, both escalators carry a body. */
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
                t.check(kinds >= 40, "enough kinds of blocks to become, few enough for calm rooms: " + kinds);
                MapTests.tp(b, a.level(), a.hiders().get(0).pos());
            });
            t.ticks(60);
            t.run(() -> { List<Mob> m = a.level().getEntitiesOfClass(Mob.class, a.play()); t.check(m.size() == 4 && m.stream().allMatch(net.minecraft.world.entity.Entity::isInvulnerable), "two animals, two people: " + m.size()); });
            t.run(Services.maps::discard);
        });
        DevMod.add("map/closing_doors", t -> {
            Bot b = t.bot("Dusk"); MapService.Arena a = MapTests.prepare(t, ID, new long[2]); Vec3 in = a.seekers().get(0).pos();
            t.run(() -> { MapTests.tp(b, a.level(), in); b.walk = new Vec3(-.2, 0, 0); });
            t.ticks(60); double wall = in.x - 71.5 + 68;
            t.check(t.get(() -> b.player.getX()) > wall, "nobody leaves before release");
            t.run(Services.maps::openDoors); t.ticks(120);
            t.check(t.get(() -> b.player.getX()) < wall - 3, "the hunter walked out into the atrium: " + t.get(() -> b.player.getX()));
            t.run(Services.maps::discard);
        });
        DevMod.add("map/closing_escalator", t -> { // both escalators, up to the gallery and down again, as a hunter (1.5) and as a hider (0.5)
            Bot b = t.bot("Rola"); MapService.Arena a = MapTests.prepare(t, ID, new long[2]); Vec3 o = a.seekers().get(0).pos().subtract(71.5, 5, 30.5).add(48, 5, 32); double r = 8.9;
            for (double scale : new double[]{1.5, .5}) {
                t.run(() -> b.player.getAttribute(Attributes.SCALE).setBaseValue(scale));
                for (int turn : new int[]{1, -1}) for (int dir : new int[]{1, -1}) { // turn -1: the one on the other side
                    // way points from the floor in front to the gallery, first as the mesh stands (south to east), then a quarter turn on, as it is placed (east to north)
                    java.util.List<Vec3> way = new java.util.ArrayList<>(); way.add(new Vec3(-.6, 0, r));
                    for (int d = 86; d >= 10; d -= 4) way.add(new Vec3(r * Math.cos(Math.toRadians(d)), 0, r * Math.sin(Math.toRadians(d))));
                    way.add(new Vec3(9.6, 0, 0)); way.add(new Vec3(15.2, 0, 0));
                    way.replaceAll(w -> new Vec3(w.z, 0, -w.x));
                    if (dir < 0) java.util.Collections.reverse(way);
                    Vec3 first = way.get(0).scale(turn); double y0 = dir > 0 ? .1 : 9.1, goal = dir > 0 ? 9 : 0;
                    t.run(() -> { b.walk = Vec3.ZERO; MapTests.tp(b, a.level(), o.add(first.x, y0, first.z)); }); t.ticks(15);
                    int n = 0, k = 1;
                    for (; n < 420 && k < way.size(); n++) {
                        Vec3 to = way.get(k).scale(turn), p = t.get(() -> b.player.position().subtract(o)), d = new Vec3(to.x - p.x, 0, to.z - p.z);
                        if (d.length() < .3) { k++; continue; }
                        t.run(() -> b.walk = d.normalize().scale(Math.min(.13, d.length()))); t.ticks(1);
                    }
                    Vec3 end = t.get(() -> b.player.position().subtract(o));
                    t.check(k == way.size() && Math.abs(end.y - goal) < .2, "scale " + scale + ", side " + turn + ", direction " + dir + ": " + end + " after " + n + " ticks, way point " + k);
                }
            }
            t.run(() -> { b.walk = Vec3.ZERO; b.player.getAttribute(Attributes.SCALE).setBaseValue(1); Services.maps.discard(); });
        });
    }

    private static boolean clear(MapService.Arena a, Vec3 p, double w, double h) {
        AABB b = new AABB(p.x - w / 2, p.y + .01, p.z - w / 2, p.x + w / 2, p.y + h, p.z + w / 2);
        return a.level().noCollision(b) && Services.maps.solids(a.level(), b).isEmpty();
    }
}
