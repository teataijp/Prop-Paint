package com.paintedprophunt.map;

import com.mojang.math.Transformation;
import com.paintedprophunt.map.Manifest.Box;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.HashMap;
import java.util.List;
import java.util.ArrayList;
import java.util.Map;

/**
 * A door or a moving feature. Closed is always the authored state. A slide is drawn by block displays that glide in short steps, so a pause stops it,
 * while invisible barriers give way cell by cell behind the moving blocks.
 */
final class Motion {
    private static final int GLIDE = 4;
    private record Part(BlockPos cell, BlockState state, CompoundTag data, Display.BlockDisplay shown) {}

    private final Stage stage;
    private final Manifest.Motion spec;
    private final String sound;
    final Box region;
    private final int distance;
    private final List<Part> parts = new ArrayList<>();
    private final Map<BlockPos, BlockState> displaced = new HashMap<>();
    private boolean open, moving;
    private int tick;

    Motion(Stage stage, Box region, Manifest.Motion spec, String sound) {
        this.stage = stage; this.region = region.move(stage.shift); this.spec = spec; this.sound = sound;
        distance = spec.kind() != Manifest.Kind.SLIDE ? 0 : spec.distance() > 0 ? spec.distance() : Manifest.size(region, spec.direction());
    }

    boolean moving() { return moving; }
    boolean isOpen() { return open; }

    /** Cells a body must not be in when the motion starts. */
    Box swept() { return distance == 0 ? region : union(region, region.move(BlockPos.ZERO.relative(spec.direction(), distance))); }
    private static Box union(Box a, Box b) { return new Box(Math.min(a.x0(), b.x0()), Math.min(a.y0(), b.y0()), Math.min(a.z0(), b.z0()), Math.max(a.x1(), b.x1()), Math.max(a.y1(), b.y1()), Math.max(a.z1(), b.z1())); }

    void start(boolean toOpen) {
        if (moving || open == toOpen) return;
        play();
        switch (spec.kind()) {
            case TOGGLE -> { open = toOpen; toggle(); }
            case REPLACE -> { open = toOpen; replace(); }
            case SLIDE -> {
                open = toOpen; moving = true; tick = 0; displaced.clear(); parts.clear();
                for (BlockPos p : region.cells()) {
                    BlockState s = stage.authored(p);
                    if (s.isAir()) continue;
                    BlockPos c = p.immutable(), a = c.subtract(stage.shift), to = c.relative(spec.direction(), distance);
                    if (!toOpen && !region.has(to) && stage.level.getBlockState(to) == s && stage.authored(to).isAir()) put(to, Blocks.AIR.defaultBlockState());
                    parts.add(new Part(c, s, stage.print.data(stage.print.cell(a.getX(), a.getY(), a.getZ())), display(c, s, toOpen ? 0 : distance)));
                }
                for (Part p : parts) put(p.cell, Blocks.BARRIER.defaultBlockState());
            }
        }
    }

    /** One unpaused tick. */
    void tick() {
        if (!moving) return;
        tick++;
        double d = way(tick);
        if (tick % GLIDE == 1 || spec.ticks() < GLIDE) { double to = way(Math.min(spec.ticks(), tick + GLIDE - 1)); for (Part p : parts) glide(p.shown, open ? to : distance - to); }
        if (open) for (Part p : parts) if (d >= behind(p.cell) + 1 && stage.level.getBlockState(p.cell).is(Blocks.BARRIER)) put(p.cell, Blocks.AIR.defaultBlockState());
        if (tick >= spec.ticks() + 2) land();
    }

    private double way(int t) { return distance * Math.min(1.0, t / (double) spec.ticks()); }
    /** Cells of the region that still have to slide through this one. */
    private int behind(BlockPos p) { return switch (spec.direction()) { case UP -> p.getY() - region.y0(); case DOWN -> region.y1() - p.getY(); case EAST -> p.getX() - region.x0(); case WEST -> region.x1() - p.getX(); case SOUTH -> p.getZ() - region.z0(); case NORTH -> region.z1() - p.getZ(); }; }

    private void land() {
        moving = false;
        for (Part p : parts) p.shown.discard();
        for (Part p : parts) put(p.cell, open ? Blocks.AIR.defaultBlockState() : p.state);
        for (Part p : parts) {
            if (!open) { if (p.data != null) stage.data(p.cell, p.data); continue; }
            BlockPos to = p.cell.relative(spec.direction(), distance);
            if (!stage.bounds.has(to) || !stage.level.getBlockState(to).isAir()) continue; // slid into the wall
            put(to, p.state); displaced.put(to, p.state);
            if (p.data != null) stage.data(to, p.data);
        }
        parts.clear();
    }

    private void toggle() {
        for (BlockPos p : region.cells()) {
            BlockState s = stage.authored(p);
            if (!s.isAir() && s.getBlock().getStateDefinition().getProperty(spec.property()) instanceof BooleanProperty b) put(p, s.setValue(b, s.getValue(b) != open));
        }
    }

    private void replace() {
        Blueprint other = stage.map.extra().get(spec.piece());
        for (BlockPos p : region.cells()) {
            BlockPos a = p.subtract(stage.shift); Blueprint b = open ? other : stage.print; int c = b.cell(a.getX(), a.getY(), a.getZ());
            put(p, b.at(c)); if (b.data(c) != null) stage.data(p.immutable(), b.data(c));
        }
    }

    boolean moved(BlockPos p, BlockState s) {
        if (displaced.get(p) == s) return true;
        if (!region.has(p)) return false;
        return spec.kind() == Manifest.Kind.TOGGLE ? stage.authored(p).is(s.getBlock()) : spec.kind() == Manifest.Kind.REPLACE && open && stage.map.extra().get(spec.piece()).at(p.subtract(stage.shift)) == s;
    }

    private void put(BlockPos p, BlockState s) { stage.level.setBlock(p, s, Stage.SILENT); }

    private void play() {
        ResourceLocation id = sound.isEmpty() ? null : ResourceLocation.tryParse(sound);
        Vec3 c = region.aabb().getCenter();
        if (id != null) stage.level.playSound(null, c.x, c.y, c.z, SoundEvent.createVariableRangeEvent(id), SoundSource.BLOCKS, 1.6f, 0.9f);
    }

    // Displays are driven through their saved form, the only access vanilla gives. Slightly shrunk so they never fight with the wall they slide into.
    private Display.BlockDisplay display(BlockPos p, BlockState s, double offset) {
        Display.BlockDisplay d = new Display.BlockDisplay(EntityType.BLOCK_DISPLAY, stage.level);
        d.moveTo(p.getX(), p.getY(), p.getZ(), 0, 0);
        CompoundTag t = d.saveWithoutId(new CompoundTag());
        t.put("block_state", NbtUtils.writeBlockState(s)); shape(t, offset, 0); d.load(t); d.addTag(Dressing.TAG);
        stage.level.addFreshEntity(d);
        return d;
    }

    private void glide(Display.BlockDisplay d, double offset) { CompoundTag t = d.saveWithoutId(new CompoundTag()); shape(t, offset, GLIDE); d.load(t); }

    private void shape(CompoundTag t, double offset, int ticks) {
        Direction v = spec.direction();
        Transformation m = new Transformation(new Vector3f((float) (v.getStepX() * offset) + 0.001f, (float) (v.getStepY() * offset) + 0.001f, (float) (v.getStepZ() * offset) + 0.001f), new Quaternionf(), new Vector3f(0.998f), new Quaternionf());
        t.put("transformation", Transformation.EXTENDED_CODEC.encodeStart(NbtOps.INSTANCE, m).getOrThrow());
        t.putInt("interpolation_duration", ticks); t.putInt("start_interpolation", 0);
    }
}
