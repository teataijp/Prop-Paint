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
        kinds.put("tall-plant", s -> s.getBlock() instanceof DoublePlantBlock);
        kinds.put("glass", s -> s.getBlock() instanceof TransparentBlock || s.getBlock() instanceof StainedGlassPaneBlock || s.is(Blocks.GLASS_PANE));
        kinds.put("chest", s -> s.getBlock() instanceof ChestBlock);
        kinds.forEach((name, want) -> { try { o.step("form-" + name, () -> block(name, want)); } catch (InterruptedException e) { throw new RuntimeException(e); } });
        o.step("same-light-lit-furnace", () -> light("furnace", s -> s.getBlock() instanceof AbstractFurnaceBlock && s.getValue(AbstractFurnaceBlock.LIT)));
        o.step("same-light-bookshelf", () -> light("bookshelf", s -> s.is(Blocks.BOOKSHELF)));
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
        java.util.List<Tour.View> all = o.find(name, (l, p) -> want.test(l.getBlockState(p)), null);
        for (int i = 0; i < Math.min(6, all.size()); i++) try { block(name, want, all.get(i)); return; } catch (Unreachable e) { t.log(name + " at " + all.get(i).target() + ": " + e.getMessage()); o.shot(a, "not-copied-" + name + "-" + i); }
        throw new AssertionError("none of " + all.size() + " could be copied");
    }
    private static final class Unreachable extends Exception { Unreachable(String s) { super(s); } }

    private void block(String name, Predicate<BlockState> want, Tour.View v) throws Exception {
        BlockPos src = t.get(() -> BlockPos.betweenClosedStream(BlockPos.containing(v.target()).offset(-1, -1, -1), BlockPos.containing(v.target()).offset(1, 1, 1)).map(BlockPos::immutable).filter(p -> want.test(o.level().getBlockState(p))).min(java.util.Comparator.comparingDouble(p -> Vec3.atCenterOf(p).distanceTo(v.target()))).orElseThrow());
        BlockState state = t.get(() -> o.level().getBlockState(src));
        String key = o.copy(a, v);
        if (!key.equals("block/" + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()))) throw new Unreachable("clicked " + state + ", wearing " + key);
        t.check(t.get(() -> o.level().getBlockState(src)).equals(state), "the original is untouched");
        Direction sup = support(state);
        BlockPos cell = t.get(() -> { // free neighbour with the same kind of support
            for (Direction d : Direction.values()) if (d.getAxis() != sup.getAxis()) { BlockPos q = src.relative(d); if (o.level().getBlockState(q).isAir() && state.canSurvive(o.level(), q) && o.level().getBlockState(q.relative(sup)).isFaceSturdy(o.level(), q.relative(sup), sup.getOpposite())
                    && o.stand(o.level(), q.relative(sup), Vec3.atCenterOf(q).relative(sup, .5), sup.getOpposite(), o.p(a).getEyeHeight()) != null) return q; }
            return null;
        });
        String problem = null;
        if (cell == null) t.log(name + ": no free cell beside the original, photographed where the copy was made");
        else {
            Vec3 at = Vec3.atCenterOf(cell).relative(sup, .5);
            Tour.View w = t.get(() -> o.stand(o.level(), cell.relative(sup), at, sup.getOpposite(), o.p(a).getEyeHeight()));
            o.place(a, w == null ? v.feet() : w.feet(), at); o.aim(a, at);
            try { o.lock(a, name + " locks beside its original"); BlockPos got = t.get(() -> o.of(a).lock.orElseThrow().cell()); if (!got.equals(cell)) problem = "locked in " + got + " instead of " + cell; } catch (AssertionError e) { problem = e.getMessage(); }
        }
        if (cell == null) { // alone, from two sides
            Vec3 f = Vec3.atBottomCenterOf(o.open(4, 4).offset(2, 0, 2)); o.place(a, f, f.add(0, .8, 3)); Vec3 m = f.add(0, .5, 0);
            o.film(b, o.see(m, new Vec3(1, 0, 1), 2.2), m, "alone-" + name + "-a"); o.film(b, o.see(m, new Vec3(-1, 0, -.6), 2.2), m, "alone-" + name + "-b");
        } else {
            Vec3 mid = Vec3.atCenterOf(src).add(Vec3.atCenterOf(cell)).scale(.5);
            Vec3 axis = Vec3.atCenterOf(cell).subtract(Vec3.atCenterOf(src)), view = v.feet().subtract(mid).multiply(1, 0, 1), across = axis.y != 0 ? view : new Vec3(-axis.z, 0, axis.x);
            o.film(b, o.see(mid, across.dot(view) < 0 ? across.scale(-1) : across, 2.4), mid, "pair-" + name);
        }
        t.check(problem == null, problem);
    }

    /** A white locked cube beside real snow: every side must be shaded alike. Snow's own colour is divided out. */
    private void light(String kind, Predicate<BlockState> what) throws Exception {
        ready(); boolean pack = System.getProperty("paintedprophunt.flavour", "").equals("shaders"); // tone mapping: colours cannot be divided out, so only nearly white snow is a fair reference
        if (pack && kind.equals("furnace")) { t.log("lit blocks are not compared under a shader pack"); return; }
        t.check(o.copy(a, o.find(kind, (l, p) -> what.test(l.getBlockState(p)))).contains(kind), "copied a " + kind);
        BlockPos c = o.open(6, 6).offset(2, 0, 2); Vec3 at = Vec3.atBottomCenterOf(c); o.place(a, Vec3.atBottomCenterOf(c.offset(0, 0, 2)), at); o.aim(a, at); o.lock(a, "lock on open floor");
        t.check(t.get(() -> o.of(a).lock.orElseThrow().cell()).equals(c), "in the cell aimed at");
        Map<BlockPos, net.minecraft.world.level.block.Block> real = kind.equals("furnace") ? Map.of(c.east(), Blocks.GLOWSTONE) : pack ? Map.of(c.east(), Blocks.SNOW_BLOCK) : Map.of(c.east(), Blocks.SNOW_BLOCK, c.west(), Blocks.WHITE_CONCRETE); // blocks that give light have no soft corner shadows
        Map<BlockPos, Double> own = new LinkedHashMap<>(); real.forEach((q, k) -> own.put(q, java.util.Arrays.stream(o.texels(b, k == Blocks.SNOW_BLOCK ? "minecraft:block/snow" : k == Blocks.GLOWSTONE ? "minecraft:block/glowstone" : "minecraft:block/white_concrete")).skip(2).mapToDouble(Tour::luma).average().orElseThrow() / 255));
        t.run(() -> real.forEach((q, k) -> o.level().setBlockAndUpdate(q, k.defaultBlockState())));
        try {
            double worst = 0;
            for (Direction d : new Direction[]{Direction.SOUTH, Direction.NORTH, Direction.UP}) {
                Vec3 n = Vec3.atLowerCornerOf(d.getNormal()), mid = Vec3.atCenterOf(c);
                o.film(b, o.see(mid, d == Direction.UP ? new Vec3(0, 0, 1) : n, 2.6), mid, "light-" + kind + "-" + d.getName());
                double mine = shade(c, d, 1);
                for (BlockPos q : real.keySet()) { double r = shade(q, d, own.get(q)); t.log(String.format("LIGHT " + kind + " %s: disguise %.1f, %s %.1f", d, mine, real.get(q), r)); worst = Math.max(worst, Math.abs(mine - r)); }
            }
            t.check(worst < (kind.equals("furnace") ? 9 : 5), "a disguise is lit like a block, largest difference " + worst + " of 255");
        } finally { t.run(() -> real.keySet().forEach(q -> o.level().setBlockAndUpdate(q, Blocks.AIR.defaultBlockState()))); }
    }
    /** Mean brightness of the middle of one side on Camera's screen, with the block's own colour divided out. */
    private double shade(BlockPos c, Direction d, double own) {
        java.util.List<Vec3> at = new java.util.ArrayList<>();
        // every texel once for an uneven texture, so that its known average really divides out; otherwise only the middle, clear of corner shadows
        boolean all = t.get(() -> o.level().getBlockState(c).is(Blocks.GLOWSTONE)); double step = all ? 1 / 16.0 : .1, end = all ? .5 : .3;
        for (double u = all ? -.5 + step / 2 : -.25; u < end; u += step) for (double w = all ? -.5 + step / 2 : -.25; w < end; w += step) at.add(Vec3.atCenterOf(c).add(d == Direction.UP ? new Vec3(u, .5, w) : new Vec3(u, w, d.getStepZ() * .5)));
        return java.util.Arrays.stream(o.pixels(b, at)).filter(v -> v >= 0).mapToDouble(Tour::luma).average().orElse(0) / own;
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
            if (!o.form(a).equals("humanoid")) { t.run(() -> Services.forms.unlock(o.of(a))); o.tap(a, "r"); }
            String key = ""; // it strolls, so a click can miss
            for (int n = 0; n < 5 && !key.equals("entity/minecraft:" + name); n++) {
                Vec3 at = t.get(e::position), feet = t.get(() -> { for (int i = 0; i < 16; i++) { BlockPos q = BlockPos.containing(at.x + Math.sin(i * Math.PI / 8) * 2, at.y, at.z + Math.cos(i * Math.PI / 8) * 2); if (o.free(o.level(), q, 2)) return Vec3.atBottomCenterOf(q); } return at.add(2, 0, 0); });
                o.place(a, feet, at.add(0, .7, 0)); Vec3 mid = t.get(() -> e.getBoundingBox().getCenter()); a.op("aim", mid.x, mid.y, mid.z); mid = t.get(() -> e.getBoundingBox().getCenter()); key = o.copyAt(a, mid);
            }
            Vec3 c = t.get(e::position);
            t.check(key.equals("entity/minecraft:" + name), "copied a " + name + ", wearing " + key);
            t.check(t.get(e::isAlive), "the original lives");
            Vec3 me = t.get(() -> o.p(a).position()), mid = me.add(t.get(e::position)).scale(.5).add(0, t.get(() -> (double) Services.forms.height(BodyView.of(o.p(a)))) / 2, 0), side = me.subtract(c).cross(new Vec3(0, 1, 0)).normalize();
            o.film(b, o.see(mid, side, 3.4), mid, "pair-" + name + "-a"); o.film(b, o.see(mid, side.scale(-1), 3.4), mid, "pair-" + name + "-b");
            o.track(b, t.get(() -> o.p(a)), 3, .8, 60); a.op("key", "key.keyboard.w", "down");
            try { b.op("burst", "walk-" + name, "4,8,12,16"); } finally { a.op("key", "key.keyboard.w", "up"); }
        } finally { if (spawned[0]) t.run(e::discard); }
    }
}
