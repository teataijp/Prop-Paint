package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.api.Press;
import com.paintedprophunt.form.Bodies.Body;
import com.paintedprophunt.form.Relief.Plate;
import com.paintedprophunt.form.Sink.Seen;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Pressing every kind of form into a picture: thickness, order, edges, neighbours, turning, pace. */
public final class SinkTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static void near(double a, double b, String what) { check(Math.abs(a - b) < 1e-6, what + ": " + a + " instead of " + b); }
    static final double PIXEL = 1 / 16.0;

    static Canvas canvas(Direction f, double w, double h) { return new Canvas("c", new Vec3(10, 64, -5), f, w, h, ResourceLocation.withDefaultNamespace("x")); }
    static Seen at(Canvas c, double x, double y) { return new Seen(c, c.corner().add(c.right().scale(x)).add(0, y, 0)); }
    static Appearance mob(EntityType<?> t) { return new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(t), new CompoundTag()); }

    /** All of the body lies less than a pixel before the picture, never behind it, and inside its edges. */
    static void flat(Placement.Result r, Canvas c, String who) {
        check(r.ok(), who + " fits: " + r.reason());
        Direction f = c.facing(); Vec3 right = c.right();
        for (AABB b : Relief.world(Sink.plates(r.look(), r.lock()), r.lock().sunk().origin(), f)) for (Vec3 p : new Vec3[]{new Vec3(b.minX, b.minY, b.minZ), new Vec3(b.maxX, b.maxY, b.maxZ)}) {
            Vec3 d = p.subtract(c.corner()); double out = d.x * f.getStepX() + d.z * f.getStepZ(), x = d.dot(right);
            check(out > -1e-9 && out < 0.9001 * PIXEL, who + " stands out " + out / PIXEL + " pixels");
            check(x > -1e-3 && x < c.w() + 1e-3 && d.y > -1e-3 && d.y < c.h() + 1e-3, who + " leaves the picture at " + x + " " + d.y);
        }
        near(r.pos().subtract(c.corner()).dot(Vec3.atLowerCornerOf(f.getNormal())), 0.03, who + ": the entity stands just before the picture");
    }

    public static void main(String[] args) {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        near(Press.depth(-3, -3, 5), 0.1 * PIXEL, "deepest"); near(Press.depth(5, -3, 5), 0.9 * PIXEL, "nearest"); near(Press.depth(1, -3, 5), 0.5 * PIXEL, "middle"); near(Press.depth(7, 7, 7), 0.5 * PIXEL, "a flat form");
        for (double d = -3; d < 5; d += 0.1) check(Press.depth(d + 0.1, -3, 5) > Press.depth(d, -3, 5), "order");

        int blocks = 0, mobs = 0;
        for (Direction f : Direction.Plane.HORIZONTAL) {
            Canvas c = canvas(f, 6, 4), big = canvas(f, 40, 40);
            flat(Sink.press(Appearance.HUMANOID, at(c, 3, 2), List.of(), List.of()), c, "figure " + f);
            for (Block b : BuiltInRegistries.BLOCK) for (BlockState s : f == Direction.SOUTH ? b.getStateDefinition().getPossibleStates() : List.of(b.defaultBlockState())) {
                if (!Sources.eligible(s)) continue;
                Appearance a = Appearance.block(s); Placement.Result r = Sink.press(a, at(c, 2.3, 1.7), List.of(), List.of());
                flat(r, c, s + " " + f); blocks++;
                double[] e = Relief.extent(Sink.plates(r.look(), r.lock()));
                check(Math.abs(e[3] - e[1] - FormShape.of(a).bounds.getYsize()) < 1e-6, "upright: " + s);
            }
            for (EntityType<?> t : BuiltInRegistries.ENTITY_TYPE) if (t != EntityType.PAINTING) { flat(Sink.press(mob(t), at(big, 20, 20), List.of(), List.of()), big, t + " " + f); mobs++; }
            for (int w = 1; w <= 4; w++) for (int h = 1; h <= 4; h++) flat(Sink.press(Appearance.picture(w, h), at(c, 0, 0), List.of(), List.of()), c, "painting " + w + "x" + h);
        }
        check(blocks > 20000 && mobs > 400, blocks + " blocks, " + mobs + " creatures");

        // Order: the front of the furnace's room side stays before its back, a chest before its lock's rear.
        List<Plate> figure = Relief.of(Appearance.HUMANOID, 0, Direction.SOUTH, List.of());
        check(figure.get(0).z1() > figure.get(1).z1(), "the head is deeper than the chest and still comes first");

        // A furnace looked at when it was copied shows its front to the room, wherever the picture hangs.
        for (Direction f : Direction.Plane.HORIZONTAL) for (Direction copied : Direction.Plane.HORIZONTAL) {
            BlockState s = Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, copied);
            Appearance a = Appearance.block(s).withTurn(Appearance.block(s).parts(), 0, copied.getOpposite().toYRot() + 20);
            Placement.Result r = Sink.press(a, at(canvas(f, 3, 3), 1.5, 1.5), List.of(), List.of());
            check(r.look().anchor().getValue(FurnaceBlock.FACING) == f, "front to the room: " + r.look().anchor() + " in a picture facing " + f);
        }

        Canvas c = canvas(Direction.WEST, 3, 2);
        Placement.Result low = Sink.press(Appearance.block(Blocks.STONE.defaultBlockState()), at(c, 0.1, 0.1), List.of(), List.of()), high = Sink.press(Appearance.block(Blocks.STONE.defaultBlockState()), at(c, 2.9, 1.9), List.of(), List.of());
        check(low.lock().sunk().u() == 8 && low.lock().sunk().v() == 0 && high.lock().sunk().u() == 40 && high.lock().sunk().v() == 16, "kept inside at the corners: " + low.lock() + high.lock());
        check(Sink.press(Appearance.picture(4, 2), at(c, 1, 1), List.of(), List.of()).reason() == Reason.TOO_BIG, "too wide");
        check(Sink.fit(0.5, -0.5, 0.5, 1) == 8 && Sink.fit(9, -0.5, 0.5, 1) == 8 && Sink.fit(0.5, -0.51, 0.5, 1) == null, "exactly as wide as the picture");

        // Neighbours: silhouettes may touch, not overlap. Between a figure's arm and its head there is room.
        List<Body> there = List.of(new Body(UUID.randomUUID(), null, low.look(), low.lock(), false));
        check(Sink.press(Appearance.block(Blocks.STONE.defaultBlockState()), at(c, 1, 0.5), List.of(), there).reason() == Reason.OCCUPIED, "overlap");
        check(Sink.press(Appearance.block(Blocks.STONE.defaultBlockState()), at(c, 1.5, 0.5), List.of(), there).ok(), "side by side");
        List<Plate> dot = Relief.of(Appearance.block(Blocks.STONE_BUTTON.defaultBlockState()), 0, Direction.SOUTH, List.of());
        check(!Relief.overlap(figure, 0, 0, dot, 0, 200), "far above");

        // Turning a creature with a model of its own shape
        AABB longCow = new AABB(-0.4, 0, -1, 0.4, 1.4, 0.6);
        Placement.Result cow = Sink.press(mob(EntityType.COW), at(canvas(Direction.NORTH, 6, 4), 3, 2), List.of(longCow), List.of());
        double[] e = Relief.extent(Sink.plates(cow.look(), cow.lock())); near(e[2] - e[0], 0.8, "from the front");
        e = Relief.extent(Relief.of(cow.look(), cow.lock().turns() + 1, Direction.NORTH, List.of(longCow))); near(e[2] - e[0], 1.6, "from the side");
        for (int k = 0; k < 4; k++) { Vec3 p = FormShape.turn(new Vec3(0.3, 0, 0.7), k * 90); AABB b = Relief.turned(new AABB(0.3, 0, 0.7, 0.3, 0, 0.7), k); near(p.x, b.minX, "turn " + k); near(p.z, b.minZ, "turn " + k); }
        check(FormServer.honest(cow.look(), List.of(longCow)).size() == 1 && FormServer.honest(cow.look(), List.of(new AABB(0, 0, 0, 0.1, 0.1, 0.1))).isEmpty() && FormServer.honest(cow.look(), List.of(new AABB(-50, 0, 0, 50, 1, 1))).isEmpty()
                && FormServer.honest(cow.look(), List.of(new AABB(Double.NaN, 0, 0, Double.NaN, 1, 1))).isEmpty(), "a model has to be believable");

        // The lock's own way of moving: exactly a sixteenth per step
        Lock l = low.lock().slid(9, 3);
        near(l.sunk().origin().subtract(low.lock().sunk().origin()).dot(c.right()), PIXEL, "one step right"); near(l.sunk().origin().y - c.corner().y, 3 * PIXEL, "three up");
        int sum = 0, last = 0; for (int i = 0; i < 80; i++) { int n = Sink.pace(i); sum += n; check(n <= Sink.FASTEST && (i < 18 || n >= last), "pace"); if (i >= 18) last = n; }
        check(Sink.pace(0) == 1 && sum > 100, "a tap is one step, holding gets fast: " + sum);

        // Hanging pictures: vanilla's own place for every size and side
        for (Direction f : Direction.Plane.HORIZONTAL) for (int w = 1; w <= 4; w++) for (int h = 1; h <= 4; h++) {
            var cell = new net.minecraft.core.BlockPos(3, 70, 9); Vec3 p = Placement.hook(Appearance.picture(w, h), cell, f), wall = Vec3.atCenterOf(cell).relative(f, -0.5);
            near(p.subtract(wall).dot(Vec3.atLowerCornerOf(f.getNormal())), 1 / 32.0, "flat on the wall");
            near(p.y - Math.floor(p.y), 0, "whole blocks high"); double s = p.subtract(0, 0, 0).dot(Vec3.atLowerCornerOf(f.getCounterClockWise().getNormal())) - w / 2.0; near(s - Math.rint(s), 0, "whole blocks wide");
        }
        System.out.println(blocks + " block states and " + mobs + " creatures lie flat");
    }
}
