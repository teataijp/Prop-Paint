package com.paintedprophunt.map;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.map.Manifest.Behavior;
import com.paintedprophunt.map.Manifest.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The living and moving parts of a placed map: mobs, NPCs, props, doors, features. */
final class Dressing {
    /** On every entity the map owns. Item entities without it never enter a game level. */
    static final String TAG = "paintedprophunt.map";
    private static final Set<EntityType<?>> PROPS = Set.of(EntityType.ITEM_FRAME, EntityType.GLOW_ITEM_FRAME, EntityType.PAINTING, EntityType.ARMOR_STAND, EntityType.ITEM, EntityType.BLOCK_DISPLAY, EntityType.ITEM_DISPLAY, EntityType.TEXT_DISPLAY);
    /** Bosses build their own parts, bars and terrain effects. */
    private static final Set<EntityType<?>> NOT_MOBS = Set.of(EntityType.ENDER_DRAGON, EntityType.WITHER, EntityType.SHULKER);

    private static final class Actor { final Mob mob; final Vec3 home; final float yaw; final Box area; final Behavior behavior;
        Actor(Mob m, Vec3 h, float y, Box a, Behavior b) { mob = m; home = h; yaw = y; area = a; behavior = b; } }
    private static final class Feature { final Motion motion; final Manifest.Moving spec; int wait; Feature(Motion m, Manifest.Moving s) { motion = m; spec = s; wait = s.delay(); } }

    private final Stage stage;
    private final List<Actor> actors = new ArrayList<>();
    private final Map<String, Motion> doors = new LinkedHashMap<>();
    private final List<Feature> features = new ArrayList<>();
    private boolean frozen;

    Dressing(Stage stage) { this.stage = stage; }

    /** Names of types that cannot be used, checked when the map is loaded. */
    static void check(Manifest m, Blueprint b, List<String> bad) {
        for (Manifest.Mob o : m.mobs()) { EntityType<?> t = type(o.type()); if (t == null) bad.add("unknown mob type " + o.type()); else if (NOT_MOBS.contains(t) || !living(t)) bad.add(o.type() + " cannot be used as a mob or NPC"); }
        for (Manifest.Prop o : m.props()) { EntityType<?> t = type(o.type()); if (t == null) bad.add("unknown prop type " + o.type()); else if (!PROPS.contains(t)) bad.add(o.type() + " cannot be a prop, allowed are item_frame, glow_item_frame, painting, armor_stand, item, block_display, item_display, text_display"); }
        Set<String> seen = new java.util.HashSet<>();
        for (Blueprint.Thing o : b.things) { String id = o.tag().getString("id"); EntityType<?> t = type(id); if ((t == null || !PROPS.contains(t) && (NOT_MOBS.contains(t) || !living(t))) && seen.add(id)) bad.add("a structure piece contains the entity " + (id.isEmpty() ? "without id" : id) + ", which a map cannot use"); }
    }

    private static EntityType<?> type(String id) { ResourceLocation r = ResourceLocation.tryParse(id); return r == null ? null : BuiltInRegistries.ENTITY_TYPE.getOptional(r).orElse(null); }
    private static boolean living(EntityType<?> t) { return t != EntityType.PLAYER && t != EntityType.ARMOR_STAND && net.minecraft.world.entity.ai.attributes.DefaultAttributes.hasSupplier(t); }

    /** Null, or what could not be placed. */
    String place() {
        Manifest m = stage.map.manifest();
        for (Manifest.Mob o : m.mobs()) if (!mob(o.type(), o.at().pos(), o.at().yaw(), o.area(), o.behavior(), tag(o.nbt()))) return "the mob " + o.type() + " at " + Manifest.at(o.at().pos()) + " could not be created, check its nbt";
        for (Manifest.Prop o : m.props()) if (!prop(o.type(), o.at().pos(), o.at().yaw(), tag(o.nbt()))) return "the prop " + o.type() + " at " + Manifest.at(o.at().pos()) + " could not be created, check its nbt";
        for (Blueprint.Thing o : stage.print.things) {
            CompoundTag t = o.tag().copy(); String id = t.getString("id"); float yaw = t.getList("Rotation", Tag.TAG_FLOAT).getFloat(0);
            if (!(PROPS.contains(type(id)) ? prop(id, o.pos(), yaw, t) : mob(id, o.pos(), yaw, null, Behavior.STAND, t))) return "the entity " + id + " at " + Manifest.at(o.pos()) + " could not be created";
        }
        for (Manifest.Door d : m.doors()) doors.put(d.id(), new Motion(stage, d.region(), d.motion(), d.sound()));
        for (Manifest.Moving f : m.moving()) features.add(new Feature(new Motion(stage, f.region(), f.motion(), f.sound()), f));
        return null;
    }

    private static CompoundTag tag(JsonObject o) { return o.isEmpty() ? new CompoundTag() : JsonOps.INSTANCE.convertTo(NbtOps.INSTANCE, o) instanceof CompoundTag t ? t : new CompoundTag(); }

    /** Fresh entity with the author's data but none of its identity, riders or motion. Names go too: a label on the real one would expose every painted copy. */
    private Entity create(String type, Vec3 at, float yaw, CompoundTag t) {
        for (String k : new String[]{"UUID", "Pos", "Motion", "Rotation", "Passengers", "leash", "Leash", "Fire", "CustomName", "CustomNameVisible", "DeathLootTable", "Tags", "block_pos"}) t.remove(k);
        Vec3 w = at.add(stage.shift.getX(), stage.shift.getY(), stage.shift.getZ()); BlockPos cell = BlockPos.containing(w);
        t.putString("id", ResourceLocation.parse(type).toString()); t.putInt("TileX", cell.getX()); t.putInt("TileY", cell.getY()); t.putInt("TileZ", cell.getZ());
        t.put("Pos", vec(w)); net.minecraft.nbt.ListTag r = new net.minecraft.nbt.ListTag(); r.add(net.minecraft.nbt.FloatTag.valueOf(yaw)); r.add(net.minecraft.nbt.FloatTag.valueOf(0)); t.put("Rotation", r);
        Entity e;
        try { e = EntityType.create(t, stage.level).orElse(null); } catch (RuntimeException x) { return null; }
        if (e == null) return null;
        e.setInvulnerable(true); e.addTag(TAG); e.getRandom().setSeed(cell.asLong());
        return e;
    }
    private static net.minecraft.nbt.ListTag vec(Vec3 v) { net.minecraft.nbt.ListTag l = new net.minecraft.nbt.ListTag(); for (double d : new double[]{v.x, v.y, v.z}) l.add(net.minecraft.nbt.DoubleTag.valueOf(d)); return l; }

    private boolean prop(String type, Vec3 at, float yaw, CompoundTag t) {
        t.putBoolean("Fixed", true); // frames: cannot be emptied, need no support check
        Entity e = create(type, at, yaw, t);
        if (e == null) return false;
        if (e instanceof ItemEntity i) { if (i.getItem().isEmpty()) return false; i.setNeverPickUp(); i.setUnlimitedLifetime(); i.setNoGravity(true); i.setDeltaMovement(Vec3.ZERO); }
        if (e instanceof ArmorStand) e.setNoGravity(true);
        return stage.level.addFreshEntity(e);
    }

    private boolean mob(String type, Vec3 at, float yaw, Box area, Behavior b, CompoundTag t) {
        t.putBoolean("PersistenceRequired", true); t.putBoolean("CanPickUpLoot", false); t.putBoolean("NoAI", b == Behavior.STILL);
        if (!(create(type, at, yaw, t) instanceof Mob m)) return false;
        // Only our two goals: nothing that attacks, follows, looks at or runs from a participant, which would give hiders away.
        m.goalSelector.removeAllGoals(g -> true); m.targetSelector.removeAllGoals(g -> true); m.getBrain().removeAllBehaviors();
        Box w = area == null ? null : area.move(stage.shift);
        if (b == Behavior.WANDER) m.goalSelector.addGoal(1, new Stroll(m, w));
        if (b != Behavior.STILL) m.goalSelector.addGoal(2, new RandomLookAroundGoal(m));
        m.setYBodyRot(yaw); m.setYHeadRot(yaw);
        actors.add(new Actor(m, m.position(), yaw, w, b));
        return stage.level.addFreshEntity(m);
    }

    /** A slow walk to a random free spot of the area, with long rests. */
    private static final class Stroll extends Goal {
        private final Mob mob; private final Box area; private int rest;
        Stroll(Mob m, Box a) { mob = m; area = a; rest = 40; setFlags(EnumSet.of(Flag.MOVE)); }
        @Override public boolean canUse() { return --rest <= 0; }
        @Override public void start() {
            rest = 80 + mob.getRandom().nextInt(160);
            mob.getNavigation().moveTo(area.x0() + 0.5 + mob.getRandom().nextInt(area.sizeX()), area.y0(), area.z0() + 0.5 + mob.getRandom().nextInt(area.sizeZ()), 0.8);
        }
        @Override public boolean canContinueToUse() { return !mob.getNavigation().isDone(); }
        @Override public void stop() { mob.getNavigation().stop(); }
        @Override public boolean requiresUpdateEveryTick() { return false; }
    }

    void openDoors() { doors.values().forEach(d -> d.start(true)); }
    boolean moved(BlockPos p, net.minecraft.world.level.block.state.BlockState s) {
        for (Motion d : doors.values()) if (d.moved(p, s)) return true;
        for (Feature f : features) if (f.motion.moved(p, s)) return true;
        return false;
    }

    void tick(boolean paused) {
        if (paused != frozen) { frozen = paused; for (Actor a : actors) if (a.behavior != Behavior.STILL) a.mob.setNoAi(paused); }
        if (paused) return;
        doors.values().forEach(Motion::tick);
        for (Feature f : features) {
            if (f.motion.moving()) { f.motion.tick(); continue; }
            if (--f.wait > 0) continue;
            if (occupied(f.motion.swept())) { f.wait = 20; continue; }
            f.motion.start(!f.motion.isOpen()); f.wait = f.motion.isOpen() ? f.spec.openFor() : f.spec.closedFor();
        }
        for (Actor a : actors) {
            a.mob.fallDistance = 0; a.mob.setNoActionTime(0);
            if (a.mob instanceof Chicken c) c.eggTime = 6000;
            if (a.mob.tickCount % 10 != 0) continue;
            Vec3 p = a.mob.position();
            if (a.area != null ? !a.area.has(p, 0.4) : p.distanceToSqr(a.home) > 0.25) {
                a.mob.getNavigation().stop(); a.mob.setDeltaMovement(Vec3.ZERO); a.mob.moveTo(a.home.x, a.home.y, a.home.z, a.yaw, 0);
            }
        }
    }

    /** A participant stands or hides there; the feature waits. */
    private boolean occupied(Box b) {
        for (Participant p : Services.game.all()) { Entity e = p.alive ? p.body() : null; if (e != null && e.level() == stage.level && e.getBoundingBox().intersects(b.aabb().inflate(0.05))) return true; }
        return false;
    }

    void remove() { actors.clear(); doors.clear(); features.clear(); }
}
