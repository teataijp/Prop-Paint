package com.paintedprophunt.dev;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Predicate;

/** Every kind of source copied by a real click, locked beside its original by a real Shift hold, and photographed as a pair in the same light. */
final class TourForms implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b;

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b;
        o.step("match", () -> o.match(b, 1));
        Map<String, Predicate<BlockState>> kinds = new LinkedHashMap<>();
        kinds.put("stairs", s -> s.getBlock() instanceof StairBlock);
        kinds.put("slab-bottom", s -> s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) == SlabType.BOTTOM);
        kinds.put("slab-top", s -> s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) == SlabType.TOP);
        kinds.put("fence", s -> s.getBlock() instanceof FenceBlock);
        kinds.put("trapdoor-open", s -> s.getBlock() instanceof TrapDoorBlock && s.getValue(TrapDoorBlock.OPEN));
        kinds.put("flower", s -> s.getBlock() instanceof FlowerBlock || s.getBlock() instanceof TallFlowerBlock);
        kinds.put("potted-plant", s -> s.getBlock() instanceof FlowerPotBlock && !s.is(Blocks.FLOWER_POT));
        kinds.put("lantern-hanging", s -> s.getBlock() instanceof LanternBlock && s.getValue(LanternBlock.HANGING));
        kinds.put("button-wall", s -> s.getBlock() instanceof ButtonBlock && s.getValue(ButtonBlock.FACE) == AttachFace.WALL);
        kinds.put("furnace-lit", s -> s.getBlock() instanceof AbstractFurnaceBlock && s.getValue(AbstractFurnaceBlock.LIT));
        kinds.put("bed-or-door", s -> s.getBlock() instanceof BedBlock || s.getBlock() instanceof DoorBlock);
        kinds.put("chest", s -> s.getBlock() instanceof ChestBlock);
        kinds.forEach((name, want) -> { try { o.step("form-" + name, () -> block(name, want)); } catch (InterruptedException e) { throw new RuntimeException(e); } });
        o.step("form-cow", () -> creature("cow", EntityType.COW));
        o.step("form-villager", () -> creature("villager", EntityType.VILLAGER));
        o.step("revert", () -> { ready(); o.tap(a, "r"); t.check(o.form(a).equals("humanoid"), "R returns to the humanoid"); o.track(b, t.get(() -> o.p(a)), 2.5, .8, 30); t.ticks(5); o.shot(b, "humanoid-front"); o.track(b, t.get(() -> o.p(a)), 2.5, .8, 210); t.ticks(5); o.shot(b, "humanoid-back"); });
        o.step("cleanup", o::end);
    }

    private void ready() { o.needPhase(Phase.PREPARE); o.need(Services.forms, "form"); if (!t.get(() -> o.of(a).livingHider())) throw new DevMod.Skip("Actor is not a living hider"); }

    /** Direction from the block to what carries it. */
    private static Direction support(BlockState s) {
        if (s.getBlock() instanceof FaceAttachedHorizontalDirectionalBlock) return switch (s.getValue(FaceAttachedHorizontalDirectionalBlock.FACE)) { case FLOOR -> Direction.DOWN; case CEILING -> Direction.UP; case WALL -> s.getValue(BlockStateProperties.HORIZONTAL_FACING).getOpposite(); };
        return s.hasProperty(BlockStateProperties.HANGING) && s.getValue(BlockStateProperties.HANGING) ? Direction.UP : Direction.DOWN;
    }

    private void block(String name, Predicate<BlockState> want) throws Exception {
        ready();
        Tour.View v = o.find(name, (l, p) -> want.test(l.getBlockState(p)));
        BlockPos src = t.get(() -> BlockPos.betweenClosedStream(BlockPos.containing(v.target()).offset(-1, -1, -1), BlockPos.containing(v.target()).offset(1, 1, 1)).map(BlockPos::immutable).filter(p -> want.test(o.level().getBlockState(p))).min(java.util.Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceTo(v.target()))).orElseThrow());
        BlockState state = t.get(() -> o.level().getBlockState(src));
        String key = o.copy(a, v);
        t.check(key.equals("block/" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())), "copied " + state + ", wearing " + key);
        t.check(t.get(() -> o.level().getBlockState(src)).equals(state), "the original is untouched");
        Direction sup = support(state);
        BlockPos cell = t.get(() -> { // free neighbour with the same kind of support
            for (Direction d : Direction.values()) if (d.getAxis() != sup.getAxis()) { BlockPos q = src.relative(d); if (o.level().getBlockState(q).isAir() && state.canSurvive(o.level(), q) && o.level().getBlockState(q.relative(sup)).isFaceSturdy(o.level(), q.relative(sup), sup.getOpposite())) return q; }
            return null;
        });
        String problem = null;
        if (cell == null) t.log(name + ": no free cell beside the original, photographed where the copy was made");
        else {
            Vec3 at = Vec3.atCenterOf(cell).relative(sup, .5);
            o.place(a, v.feet(), at); o.aim(a, at);
            try { o.lock(a, name + " locks beside its original"); BlockPos got = t.get(() -> o.of(a).lock.orElseThrow().cell()); if (!got.equals(cell)) problem = "locked in " + got + " instead of " + cell; } catch (AssertionError e) { problem = e.getMessage(); }
        }
        Vec3 me = t.get(() -> o.p(a).position()), mid = Vec3.atCenterOf(src).add(cell != null && problem == null ? Vec3.atCenterOf(cell) : me.add(0, .5, 0)).scale(.5);
        Vec3 out = v.feet().add(0, .9, 0).subtract(mid), eye = mid.add(out.normalize().scale(Math.min(2.6, Math.max(1.6, out.length()))));
        o.film(b, eye, mid, "pair-" + name);
        t.check(problem == null, problem);
    }

    private void creature(String name, EntityType<?> type) throws Exception {
        ready();
        BlockPos spot = o.open(5, 5);
        boolean[] spawned = {false};
        LivingEntity e = t.get(() -> {
            LivingEntity c = Tour.creature(o.level(), Services.maps.arena().play(), net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(type).getPath());
            if (c == null) { c = (LivingEntity) type.create(o.level()); c.moveTo(Vec3.atBottomCenterOf(spot.offset(2, 0, 2))); if (c instanceof net.minecraft.world.entity.Mob m) m.setPersistenceRequired(); o.level().addFreshEntity(c); spawned[0] = true; }
            return c;
        });
        try {
            if (spawned[0]) t.log(name + " is not part of the arena, spawned one"); t.ticks(5);
            Vec3 c = t.get(e::position), feet = t.get(() -> { for (int i = 0; i < 16; i++) { BlockPos q = BlockPos.containing(c.x + Math.sin(i * Math.PI / 8) * 2, c.y, c.z + Math.cos(i * Math.PI / 8) * 2); if (o.free(o.level(), q, 2)) return Vec3.atBottomCenterOf(q); } return c.add(2, 0, 0); });
            o.place(a, feet, c.add(0, .7, 0));
            String key = o.copyAt(a, t.get(() -> e.getBoundingBox().getCenter()));
            t.check(key.equals("entity/minecraft:" + name), "copied a " + name + ", wearing " + key);
            t.check(t.get(e::isAlive), "the original lives");
            Vec3 me = t.get(() -> o.p(a).position()), mid = me.add(t.get(e::position)).scale(.5).add(0, t.get(() -> (double) Services.forms.height(BodyView.of(o.p(a)))) / 2, 0), side = me.subtract(c).cross(new Vec3(0, 1, 0)).normalize();
            o.film(b, mid.add(side.scale(3.4)).add(0, .8, 0), mid, "pair-" + name + "-a"); o.film(b, mid.add(side.scale(-3.4)).add(0, .8, 0), mid, "pair-" + name + "-b");
            o.track(b, t.get(() -> o.p(a)), 3, .8, 60); a.op("key", "key.keyboard.w", "down");
            try { b.op("burst", "walk-" + name, "4,8,12,16"); } finally { a.op("key", "key.keyboard.w", "up"); }
        } finally { if (spawned[0]) t.run(e::discard); }
    }
}
