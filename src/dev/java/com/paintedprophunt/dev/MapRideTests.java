package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** The map Last Ride in a real server: loads, stands, opens, keeps its promises. */
public final class MapRideTests {
    private static final String ID = "paintedprophunt:last_ride";

    public static void register() {
        DevMod.add("map/ride_info", t -> {
            MapService.Info i = t.get(() -> Services.maps.info(ID));
            t.check(i != null && i.problem() == null, "Last Ride is playable: " + (i == null ? "absent" : i.problem()));
            t.check(i.preview().length > 10_000 && i.preview().length <= 512 << 10, "preview " + i.preview().length);
        });
        DevMod.add("map/ride_play", t -> {
            Bot b = t.bot("Rita"); long[] worst = {0, 0}; MapService.Arena a = MapTests.prepare(t, ID, worst);
            t.log("slowest server tick while preparing " + worst[0] / 1_000_000 + " ms, " + worst[1] + " ticks");
            // author coordinates to the world, taken from a spot whose place in the file is known
            BlockPos o = t.get(() -> BlockPos.containing(a.safe().pos()).subtract(new BlockPos(46, 9, 23)));
            t.run(() -> {
                ServerLevel l = a.level(); AABB p = a.play();
                t.check(p.getXsize() * p.getZsize() >= 4200, "footprint " + p.getXsize() * p.getZsize());
                t.check(a.hiders().size() >= 16 && a.seekers().size() >= 10 && a.conversions().size() >= 4, "spawns for sixteen");
                List<MapService.Spot> big = new ArrayList<>(a.seekers()); big.addAll(a.conversions()); big.add(a.safe());
                for (MapService.Spot s : big) t.check(l.noCollision(new AABB(s.pos().x - .45, s.pos().y + .01, s.pos().z - .45, s.pos().x + .45, s.pos().y + 2.7, s.pos().z + .45)), "a seeker fits at " + s.pos());
                for (MapService.Spot s : a.hiders()) t.check(l.noCollision(new AABB(s.pos().x - .15, s.pos().y + .01, s.pos().z - .15, s.pos().x + .15, s.pos().y + .9, s.pos().z + .15)) && !a.waiting().contains(s.pos()), "a hider fits at " + s.pos());
                t.check(l.getBlockState(o.offset(46, 10, 13)).is(Blocks.YELLOW_CONCRETE) && Services.maps.copyable(l, o.offset(46, 10, 13)), "the painted flank stands and is a real block");
                MapTests.tp(b, l, a.seekers().get(0).pos()); b.walk = new Vec3(0, 0, .2);
            });
            t.ticks(50);
            t.check(t.get(() -> a.waiting().contains(b.player.position())), "nobody leaves the wagon before release");
            List<Mob> mobs = t.get(() -> a.level().getEntitiesOfClass(Mob.class, a.play())); t.check(mobs.size() == 11 && mobs.stream().allMatch(Entity::isInvulnerable), "eleven animals and people: " + mobs.size());
            Vec3 pig = t.get(() -> mobs.stream().filter(m -> m instanceof net.minecraft.world.entity.animal.Pig).findFirst().orElseThrow().position());
            t.check(Math.abs(pig.x - o.getX() - 76.5) < 3.5 && Math.abs(pig.z - o.getZ() - 41.5) < 3.5, "the pig stays in the ring: " + pig);
            t.run(Services.maps::openDoors); t.ticks(80);
            t.run(() -> {
                for (BlockPos p : BlockPos.betweenClosed(o.offset(41, 10, 13), o.offset(51, 13, 13))) t.check(a.level().getBlockState(p).isAir(), "the way out is clear at " + p);
                t.check(a.level().getBlockState(o.offset(46, 17, 13)).is(Blocks.YELLOW_CONCRETE) || a.level().getBlockState(o.offset(46, 14, 13)).is(Blocks.YELLOW_CONCRETE), "the flank stands above the roof as a billboard");
                t.check(b.player.getZ() - o.getZ() > 15, "the seeker walked out: " + b.player.position());
            });
            t.run(Services.maps::discard);
        });
    }
}
