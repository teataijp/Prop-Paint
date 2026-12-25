package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The museum: loads, every picture hangs on a thick wall behind a rope, everybody has room, both shutters open. */
public final class MapMuseumTests {
    static final String ID = "paintedprophunt:museum";

    public static void register() {
        DevMod.add("map/museum", t -> {
            MapService.Info i = t.get(() -> Services.maps.info(ID));
            t.check(i != null && i.problem() == null, "museum is playable: " + (i == null ? "absent" : i.problem()));
            t.check(i.preview().length > 10_000 && i.preview().length <= 512 << 10, "preview " + i.preview().length);
            Bot b = t.bot("Nina"); long[] worst = {0, 0}; MapService.Arena a = MapTests.prepare(t, ID, worst);
            t.log("slowest server tick while preparing " + worst[0] / 1_000_000 + " ms, " + worst[1] + " ticks");
            t.run(() -> {
                t.check(a.hiders().size() >= 16 && a.seekers().size() == 8 && a.conversions().size() == 5, "spawns for sixteen");
                for (List<MapService.Spot> l : List.of(a.seekers(), a.conversions())) for (MapService.Spot s : l) t.check(free(a, s.pos(), .45, 2.7), "seeker fits at " + s.pos());
                for (MapService.Spot s : a.hiders()) t.check(free(a, s.pos(), .25, 1) && !a.waiting().contains(s.pos()), "hider fits at " + s.pos());
                t.check(a.play().getXsize() * a.play().getZsize() >= 4200, "size of the play area");
                List<MapService.Canvas> art = Services.maps.canvases(a.level()); List<AABB> ropes = Services.maps.ropes(a.level());
                t.check(art.size() == 39, "39 pictures: " + art.size()); t.check(ropes.size() >= 20, "ropes: " + ropes.size());
                for (MapService.Canvas c : art) picture(t, a, c, ropes);
                List<Mob> mobs = a.level().getEntitiesOfClass(Mob.class, a.play()); t.check(mobs.size() == 5 && mobs.stream().allMatch(m -> m.isInvulnerable()), "five stuffed animals: " + mobs.size());
                int hung = a.level().getEntitiesOfClass(Painting.class, a.play()).size(); t.check(hung == 20, "twenty ordinary paintings: " + hung);
                t.check(titled(a), "signs carry the titles");
                b.player.connection.teleport(a.safe().pos().x, a.safe().pos().y, a.safe().pos().z, 0, 0);
            });
            t.ticks(60);
            t.check(t.get(() -> a.level().getEntitiesOfClass(Painting.class, a.play()).size()) == 20, "paintings stay up");
            t.run(Services.maps::openDoors); t.ticks(70);
            t.run(() -> {
                BlockPos at = BlockPos.containing(a.seekers().get(0).pos()).subtract(new BlockPos(74, 4, 12));
                for (BlockPos p : BlockPos.betweenClosed(at.offset(72, 4, 16), at.offset(77, 7, 17))) t.check(a.level().getBlockState(p).isAir(), "south shutter is up at " + p);
                for (BlockPos p : BlockPos.betweenClosed(at.offset(64, 4, 6), at.offset(65, 7, 9))) t.check(a.level().getBlockState(p).isAir(), "west shutter is up at " + p);
            });
            t.run(Services.maps::discard);
        });
    }

    private static boolean free(MapService.Arena a, Vec3 p, double r, double h) { AABB q = new AABB(p.x - r, p.y + .01, p.z - r, p.x + r, p.y + h, p.z + r); return a.level().noCollision(q) && Services.maps.solids(a.level(), q).isEmpty(); }

    /** Two solid blocks behind the whole picture, nothing solid in front of it, and a rope that keeps bodies a block away. */
    private static void picture(TestCtx t, MapService.Arena a, MapService.Canvas c, List<AABB> ropes) {
        Vec3 r = c.right(), out = Vec3.atLowerCornerOf(c.facing().getNormal());
        for (double u = .5; u < c.w(); u++) for (double v = .25; v < c.h(); v += .5) {
            Vec3 p = c.corner().add(r.scale(u)).add(0, v, 0);
            for (double d : new double[]{.5, 1.5}) { BlockPos q = BlockPos.containing(p.subtract(out.scale(d))); t.check(a.level().getBlockState(q).isCollisionShapeFullBlock(a.level(), q), c.id() + ": wall is open at " + q); }
            BlockPos f = BlockPos.containing(p.add(out.scale(.5))); t.check(a.level().getBlockState(f).isAir() || a.level().getBlockState(f).is(Blocks.LIGHT), c.id() + ": covered at " + f);
        }
        Vec3 m = c.corner().add(r.scale(c.w() / 2)).add(out.scale(1.4));
        t.check(ropes.stream().anyMatch(q -> q.contains(new Vec3(m.x, q.minY + .5, m.z)) && q.maxY >= c.corner().y + c.h() - .6), c.id() + ": no rope in front");
        t.check(c.facing().getAxis() != Direction.Axis.Y, c.id() + " hangs upright");
    }

    private static boolean titled(MapService.Arena a) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(a.play().minX, a.play().minY, a.play().minZ), BlockPos.containing(a.play().maxX, a.play().maxY, a.play().maxZ)))
            if (a.level().getBlockEntity(p) instanceof SignBlockEntity s && !s.getFrontText().getMessage(0, false).getString().isEmpty()) n++;
        return n >= 30;
    }
}
