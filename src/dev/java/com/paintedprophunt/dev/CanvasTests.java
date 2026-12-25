package com.paintedprophunt.dev;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.FormService;
import com.paintedprophunt.api.GameService;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.dev.FormTests.Fake;
import com.paintedprophunt.dev.FormTests.Person;
import com.paintedprophunt.dev.FormTests.Stage;
import com.paintedprophunt.form.Bodies;
import com.paintedprophunt.form.FormNet;
import com.paintedprophunt.form.FormServer;
import com.paintedprophunt.form.Reason;
import com.paintedprophunt.form.Ropes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariants;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/** Hiders in pictures, hiders as pictures, and the ropes that keep seekers away. A wall at z = 6 with one picture of 4 x 3 blocks that faces north. */
public final class CanvasTests {
    private static final double PIXEL = 1 / 16.0;
    private static final class Museum implements MapService {
        final List<Canvas> canvases = new ArrayList<>(); final List<AABB> ropes = new ArrayList<>();
        @Override public boolean isGameLevel(Level l) { return l.dimension() == Level.OVERWORLD; }
        @Override public List<Canvas> canvases(Level l) { return canvases; }
        @Override public List<AABB> ropes(Level l) { return ropes; }
    }
    private interface Body { void run(Stage s, Museum m) throws Exception; }
    private static int next;

    private static void add(String name, Body body) {
        int ox = 40 + 40 * next++;
        DevMod.add("canvas/" + name, t -> {
            Fake game = new Fake(); Museum maps = new Museum();
            GameService g0 = Services.game; MapService m0 = Services.maps; var v0 = BodyView.SERVER;
            Consumer<ServerTickEvent.Post> tick = e -> FormServer.INSTANCE.tick();
            Stage s = new Stage(t, game, ox);
            t.run(() -> {
                Services.game = game; Services.maps = maps; BodyView.SERVER = game::view; FormServer.INSTANCE.reset();
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, tick);
                for (int cx = (ox - 16) >> 4; cx <= (ox + 24) >> 4; cx++) for (int cz = -1; cz <= 1; cz++) t.level().setChunkForced(cx, cz, true);
                t.level().getEntities((Entity) null, new AABB(ox - 16, -61, -16, ox + 24, -40, 24), e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
                for (int x = -2; x <= 9; x++) for (int y = -1; y <= 6; y++) for (int z = -4; z <= 7; z++) s.set(x, y, z, z >= 6 || y < 0 ? Blocks.STONE : Blocks.AIR);
                maps.canvases.add(new Canvas("hall", s.v(6, 1, 6), Direction.NORTH, 4, 3, ResourceLocation.withDefaultNamespace("block/stone")));
            });
            try { body.run(s, maps); }
            finally { t.run(() -> { NeoForge.EVENT_BUS.unregister(tick); FormServer.INSTANCE.reset(); game.people.clear(); Services.game = g0; Services.maps = m0; BodyView.SERVER = v0; for (Bot b : DevMod.BOTS) Bodies.refresh(b.player); }); }
        });
    }
    private static int reasons(Bot b, Reason r) { return (int) b.received(FormNet.Refused.class).stream().filter(x -> x.reason() == r.ordinal()).count(); }

    public static void register() {
        add("sink", CanvasTests::sink);
        add("slide", CanvasTests::slide);
        add("neighbours", CanvasTests::neighbours);
        add("step-out", CanvasTests::out);
        add("forms", CanvasTests::forms);
        add("stand-in", CanvasTests::standIn);
        add("hang", CanvasTests::hang);
        add("ropes", CanvasTests::ropes);
        add("rope-guard", CanvasTests::guard);
    }

    /** Two seconds with a trembling hand, then flat in the picture: hit where it is seen, nowhere else, and never more than a pixel deep. */
    private static void sink(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"); Person p = t.get(() -> s.join(a, Role.HIDER, 4.5, 0, 3.5)); t.ticks(3);
        for (int i = 0; i < 6; i++) { Vec3 aim = s.v(4 + i * 0.02, 2, 6); t.run(() -> s.act(a, FormNet.Op.HOLD, aim)); t.ticks(6); }
        t.check(t.get(() -> p.lock.isEmpty()), "not before 40 ticks"); t.ticks(7);
        t.run(() -> {
            t.check(p.lock.isPresent() && p.lock.get().sunk() != null, "sunk although the hand moved: " + p.lock); s.act(a, FormNet.Op.LET_GO, Vec3.ZERO); s.settle(a);
            Lock.Sunk k = p.lock.get().sunk();
            t.check(p.lock.get().support() == Direction.SOUTH && k.canvas().equals("hall") && p.lock.get().turns() == 2, "front to the room: " + p.lock);
            t.near(a.player.getZ(), 6 - 0.03, 1e-6, "just before the picture"); t.check(a.player.getBoundingBox().maxZ <= 6, "nothing of the body is in the wall"); t.check(!a.player.isInWall(), "no suffocation");
            Vec3 chest = k.origin().add(0, 0.5, 0);
            FormService.Hit h = s.shot(new Vec3(chest.x, chest.y, 0), new Vec3(chest.x, chest.y, 7));
            t.check(h != null && h.body() == a.player, "a shot from the front hits"); t.check(6 - h.point().z <= 0.9 * PIXEL + 1e-6 && h.point().z < 6, "less than a pixel stands out: " + (6 - h.point().z) * 16);
            t.check(s.shot(new Vec3(chest.x + 0.4, chest.y, 0), new Vec3(chest.x + 0.4, chest.y, 7)) == null, "a shot beside it does not");
            t.check(s.shot(new Vec3(chest.x - 3, chest.y, 6 - PIXEL), new Vec3(chest.x + 3, chest.y, 6 - PIXEL)) == null, "along the wall one pixel away there is nothing");
            t.check(s.shot(new Vec3(chest.x - 3, chest.y, 6 - 0.3 * PIXEL), new Vec3(chest.x + 3, chest.y, 6 - 0.3 * PIXEL)) != null, "a third of a pixel away there is");
            t.check(s.level.noCollision(null, new AABB(s.at(4, 1, 5))), "nobody bumps into it");
            a.player.setDeltaMovement(1, 1, 1);
        });
        Vec3 is = t.get(() -> a.player.position()); t.ticks(30); t.check(t.get(() -> a.player.position().equals(is) && p.lock.isPresent()), "immovable");
        t.run(() -> m.canvases.clear()); t.ticks(8);
        t.check(t.get(() -> p.lock.isEmpty() && a.player.getZ() < 5.86), "no picture, no place in it: back in the room at " + t.get(() -> a.player.position()));
    }

    /** Exact sixteenths, kept inside, and no faster than keys allow. */
    private static void slide(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"); Person p = t.get(() -> { Person x = s.join(a, Role.HIDER, 4.5, 0, 3.5); s.wear(x, Blocks.FURNACE.defaultBlockState()); return x; }); t.ticks(3);
        s.lock(a, p, s.v(4, 2.5, 6));
        t.run(() -> {
            Lock.Sunk k = p.lock.get().sunk(); t.check(k.u() == 32 && k.v() == 16, "middle of the picture: " + k);
            t.check(p.appearance.anchor().getBlock() == Blocks.FURNACE, "still a furnace");
            a.send(new FormNet.Slide(7, 33, 16)); t.check(p.lock.get().sunk().u() == 33, "one to the right"); t.near(a.player.getX(), s.ox + 6 - 33 / 16.0, 1e-9, "right is west here");
            a.send(new FormNet.Slide(7, 33, 14)); t.check(p.lock.get().sunk().v() == 14, "two down");
            a.send(new FormNet.Slide(6, 40, 14)); t.check(p.lock.get().sunk().u() == 33, "another match");
            a.send(new FormNet.Slide(7, 4000, 14)); int u = p.lock.get().sunk().u(); t.check(u > 33 && u <= 33 + 24, "a jump across the picture is cut short: " + u);
            for (int i = 0; i < 50; i++) a.send(new FormNet.Slide(7, 0, 0)); t.check(p.lock.get().sunk().u() >= u - 24, "and repeating it in the same tick does not help");
        });
        for (int i = 0; i < 40; i++) { t.run(() -> a.send(new FormNet.Slide(7, 4000, 4000))); t.ticks(1); }
        t.run(() -> { Lock.Sunk k = p.lock.get().sunk(); t.check(k.u() == 56 && k.v() == 32, "upper right corner, not a pixel over the frame: " + k); });
        for (int i = 0; i < 40; i++) { t.run(() -> a.send(new FormNet.Slide(7, -4000, -4000))); t.ticks(1); }
        t.run(() -> { Lock.Sunk k = p.lock.get().sunk(); t.check(k.u() == 8 && k.v() == 0, "lower left corner: " + k); s.game.paused = true; a.send(new FormNet.Slide(7, 9, 0)); t.check(p.lock.get().sunk().u() == 8, "not in a pause"); s.game.paused = false; });
        t.ticks(6);
        t.run(() -> {
            Direction f = p.appearance.anchor().getValue(FurnaceBlock.FACING); s.act(a, FormNet.Op.RIGHT, Vec3.ZERO); t.check(p.appearance.anchor().getValue(FurnaceBlock.FACING) == f.getClockWise() && p.lock.get().sunk() != null, "a quarter turn shows the side");
        });
        t.ticks(3); t.run(() -> { s.act(a, FormNet.Op.LEFT, Vec3.ZERO); t.check(p.lock.get().sunk().u() / 16 == 0, "and back"); });
        t.ticks(12); t.check(t.get(() -> p.lock.isPresent()), "holds");
    }

    private static void neighbours(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        Person pa = t.get(() -> { Person x = s.join(a, Role.HIDER, 4.5, 0, 3.5); s.wear(x, Blocks.STONE.defaultBlockState()); return x; }), pb = t.get(() -> { Person x = s.join(b, Role.HIDER, 3, 0, 3.5); s.wear(x, Blocks.STONE.defaultBlockState()); return x; }); t.ticks(3);
        s.lock(a, pa, s.v(5, 2, 6)); s.hold(b, s.v(4.6, 2, 6), 45); t.check(t.get(() -> pb.lock.isEmpty()), "not into somebody else"); s.lock(b, pb, s.v(3, 2, 6));
        for (int i = 0; i < 30; i++) { t.run(() -> b.send(new FormNet.Slide(7, 0, pb.lock.get().sunk().v()))); t.ticks(1); }
        t.run(() -> { int gap = pb.lock.get().sunk().u() - pa.lock.get().sunk().u(); t.check(gap == 16, "edge to edge, no overlap: " + gap); });
        for (int i = 0; i < 20; i++) { t.run(() -> b.send(new FormNet.Slide(7, 0, 32))); t.ticks(1); }
        t.run(() -> { Lock.Sunk k = pb.lock.get().sunk(); t.check(k.v() >= 32 - 1 && k.u() < pa.lock.get().sunk().u() + 16, "slides over the top of the other: " + k + pa.lock.get().sunk()); });
        t.run(() -> { pa.alive = false; FormServer.INSTANCE.unlock(pa); }); t.ticks(6); t.check(t.get(() -> pb.lock.isPresent()), "one leaves, the other stays");
    }

    private static void out(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"); Person p = t.get(() -> { Person x = s.join(a, Role.HIDER, 4.5, 0, 3.5); s.wear(x, Blocks.STONE.defaultBlockState()); return x; }); t.ticks(3);
        s.lock(a, p, s.v(4, 2.5, 6));
        t.run(() -> { for (int x = 1; x <= 7; x++) for (int y = 0; y <= 6; y++) s.set(x, y, 5, Blocks.GLASS); a.clearInbox(); s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); t.check(p.lock.isPresent() && reasons(a, Reason.NO_WAY_OUT) == 1, "blocked, with a reason: " + p.lock + a.player.position() + a.received(FormNet.Refused.class)); });
        t.ticks(6);
        t.run(() -> { for (int x = 1; x <= 7; x++) for (int y = 0; y <= 6; y++) s.set(x, y, 5, Blocks.AIR); s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); t.check(p.lock.isEmpty() && a.player.getZ() < 5.6 && a.player.getZ() > 4.5 && s.level.noCollision(a.player), "steps out right in front: " + a.player.position()); s.settle(a); });
        t.ticks(25); t.run(() -> { t.near(a.player.getY(), -60, 1e-6, "falls to the floor"); a.player.connection.teleport(s.ox + 4.5, -60, 3.5, 0, 0); s.settle(a); });
        t.ticks(3); s.lock(a, p, s.v(4, 2.5, 6));
        t.run(() -> { s.act(a, FormNet.Op.REVERT, Vec3.ZERO); t.check(p.lock.isEmpty() && p.appearance.kind() == Appearance.Kind.HUMANOID && a.player.getZ() < 5.9 && s.level.noCollision(a.player), "R as well: " + a.player.position()); });
    }

    /** A creature by the shape its client reports, a flower, and something too big. */
    private static void forms(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"); Person p = t.get(() -> { Person x = s.join(a, Role.HIDER, 4.5, 0, 3.5); x.appearance = Appearance.picture(1, 1); x.appearance = new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(EntityType.COW), new net.minecraft.nbt.CompoundTag()); Bodies.refresh(a.player); return x; }); t.ticks(3);
        List<AABB> cow = List.of(new AABB(-0.375, 0.7, -0.6, 0.375, 1.4, 0.6), new AABB(-0.25, 1, 0.5, 0.25, 1.5, 0.95));
        t.run(() -> a.send(new FormNet.Act(7, FormNet.Op.HOLD, s.v(4, 2.5, 6), 0, BlockPos.ZERO, -1, cow))); t.ticks(43);
        t.run(() -> {
            t.check(p.lock.isPresent() && p.lock.get().sunk().boxes().equals(cow), "sunk with its model: " + p.lock); s.act(a, FormNet.Op.LET_GO, Vec3.ZERO); s.settle(a);
            s.act(a, FormNet.Op.RIGHT, Vec3.ZERO); Lock.Sunk k = p.lock.get().sunk(); Vec3 o = k.origin(); double side = p.lock.get().turns() == 3 ? 1 : -1;
            t.check(s.shot(o.add(0.8 * side, 1.25, -5), o.add(0.8 * side, 1.25, 1)) != null, "the head of the cow in profile can be hit"); t.check(s.shot(o.add(-0.8 * side, 1.25, -5), o.add(-0.8 * side, 1.25, 1)) == null, "behind its tail there is nothing");
            t.check(s.shot(o.add(0, 0.3, -5), o.add(0, 0.3, 1)) == null, "nor below it, as the client said no legs");
        });
        t.ticks(4); t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); t.check(p.lock.isEmpty(), "out"); s.settle(a); s.wear(p, Blocks.POPPY.defaultBlockState()); a.player.connection.teleport(s.ox + 4.5, -60, 3.5, 0, 0); s.settle(a); }); t.ticks(3);
        s.lock(a, p, s.v(4, 2.5, 6)); t.run(() -> { Vec3 o = p.lock.get().sunk().origin(); t.check(s.shot(o.add(0, 0.3, -5), o.add(0, 0.3, 1)) != null && s.shot(o.add(0.3, 0.3, -5), o.add(0.3, 0.3, 1)) == null, "a flower has the hits of a flower"); s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); s.settle(a);
            p.appearance = Appearance.picture(5, 1); Bodies.refresh(a.player); a.player.connection.teleport(s.ox + 4.5, -60, 3.5, 0, 0); s.settle(a); }); t.ticks(3);
        s.hold(a, s.v(4, 2.5, 6), 45); t.check(t.get(() -> p.lock.isEmpty()), "too big for the picture");
    }

    private static void standIn(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"); Person p = t.get(() -> s.join(a, Role.HIDER, 4.5, 0, 3.5)); t.ticks(3); Lock l = s.lock(a, p, s.v(4, 2, 6)); Vec3 o = l.sunk().origin();
        t.run(() -> { Entity e = EntityType.ARMOR_STAND.create(s.level); e.moveTo(a.player.position()); e.setNoGravity(true); s.level.addFreshEntity(e); p.standIn = e; FormServer.INSTANCE.left(p); Bodies.refresh(a.player); a.player.connection.teleport(s.ox - 8, -60, 0.5, 0, 0); });
        t.ticks(12);
        t.run(() -> {
            t.check(p.lock.get().equals(l), "the picture keeps it"); FormService.Hit h = s.shot(o.add(0, 0.5, -5), o.add(0, 0.5, 1)); t.check(h != null && h.body() == p.standIn, "and it can be shot");
            Entity e = p.standIn; p.standIn = null; e.discard(); a.player.connection.teleport(e.getX(), e.getY(), e.getZ(), 0, 0); s.settle(a); FormServer.INSTANCE.sync(p);
        });
        t.ticks(10); t.run(() -> { t.check(p.lock.isPresent() && p.lock.get().equals(l) && s.shot(o.add(0, 0.5, -5), o.add(0, 0.5, 1)).body() == a.player, "back in the same place"); a.send(new FormNet.Slide(7, l.sunk().u() + 1, l.sunk().v())); t.check(p.lock.get().sunk().u() == l.sunk().u() + 1, "and in control"); });
    }

    /** Copying a real painting and hanging where vanilla would hang it. */
    private static void hang(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda");
        var art = t.get(() -> { m.canvases.clear(); return s.level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT); });
        Painting real = t.get(() -> { Painting x = new Painting(s.level, s.at(1, 1, 5), Direction.NORTH, art.getHolderOrThrow(PaintingVariants.POOL)); t.check(x.survives(), "the original hangs"); s.level.addFreshEntity(x); return x; });
        Person p = t.get(() -> s.join(a, Role.HIDER, 2.5, 0, 3.5)); t.ticks(3);
        t.run(() -> { a.send(new FormNet.Act(7, FormNet.Op.COPY_MOB, real.getBoundingBox().getCenter(), 0, BlockPos.ZERO, real.getId())); t.check(p.appearance.picture() && p.appearance.pictureW() == 2 && p.appearance.pictureH() == 1 && real.isAlive(), "a blank picture of 2 x 1: " + p.appearance + reasons(a, Reason.NOT_PLACED)); t.check(p.appearance.formKey().equals("entity/minecraft:painting"), p.appearance.formKey()); t.near(a.player.getBbHeight(), 1, 1e-6, "height"); a.player.connection.teleport(s.ox + 5.5, -60, 3.5, 0, 0); s.settle(a); });
        t.ticks(3); Lock l = s.lock(a, p, s.v(5.1, 1.4, 6));
        t.run(() -> {
            Painting same = new Painting(s.level, l.cell(), Direction.NORTH, art.getHolderOrThrow(PaintingVariants.POOL)); AABB b = same.getBoundingBox(); Vec3 pos = a.player.position();
            t.near(pos.x, b.getCenter().x, 1e-6, "x"); t.near(pos.y, b.minY, 1e-6, "y"); t.near(pos.z, b.getCenter().z, 1e-6, "z"); t.check(l.support() == Direction.SOUTH && l.sunk() == null, "" + l);
            FormService.Hit h = s.shot(new Vec3(b.minX + 0.05, b.minY + 0.5, 0), new Vec3(b.minX + 0.05, b.minY + 0.5, 7)); t.check(h != null && Math.abs(h.point().z - (6 - PIXEL)) < 1e-6, "hit on its surface near the edge"); t.check(s.shot(new Vec3(b.minX - 0.05, b.minY + 0.5, 0), new Vec3(b.minX - 0.05, b.minY + 0.5, 7)) == null, "not beside it");
            a.clearInbox(); s.act(a, FormNet.Op.RIGHT, Vec3.ZERO); t.check(reasons(a, Reason.CANNOT_TURN) == 1 && p.lock.get().equals(l), "a picture hangs straight");
        });
        t.ticks(8); t.check(t.get(() -> p.lock.isPresent()), "hangs"); t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); t.check(p.lock.isEmpty() && s.level.noCollision(a.player), "comes off the wall: " + a.player.position()); s.settle(a); a.player.connection.teleport(s.ox + 2.5, -60, 3.5, 0, 0); s.settle(a); });
        t.ticks(3); s.hold(a, s.v(1.5, 0, 3), 45); t.check(t.get(() -> p.lock.isEmpty()), "not on the floor");
        t.run(() -> { a.player.connection.teleport(s.ox + 5.5, -60, 3.5, 0, 0); s.settle(a); }); t.ticks(3); Lock again = s.lock(a, p, s.v(5.1, 1.4, 6));
        t.run(() -> s.level.setBlock(again.cell().south(), Blocks.AIR.defaultBlockState(), 2)); t.ticks(8); t.check(t.get(() -> p.lock.isEmpty()), "falls when the wall goes");
    }

    /** Walks into the rope from all sides: never a hair inside, slides along, and only seekers care. */
    private static void ropes(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        t.run(() -> { m.canvases.clear(); m.ropes.add(new AABB(s.ox + 1, -60, 4, s.ox + 7, -56, 6)); });
        Person seeker = t.get(() -> s.join(a, Role.SEEKER, 4, 0, 1)), hider = t.get(() -> s.join(b, Role.HIDER, 2, 0, 1)); t.ticks(3);
        AABB rope = m.ropes.getFirst(); Vec3[] ways = {new Vec3(0, 0, 0.28), new Vec3(0.09, 0, 0.2), new Vec3(-0.08, 0, 0.28)};
        t.run(() -> { a.clearInbox(); b.walk = new Vec3(0, 0, 0.2); });
        for (Vec3 w : ways) {
            t.run(() -> a.walk = w);
            for (int i = 0; i < 14; i++) { t.ticks(1); t.run(() -> t.check(!a.player.getBoundingBox().deflate(1e-5).intersects(rope), "outside at " + a.player.position())); if (i == 7) t.run(() -> a.player.setDeltaMovement(0, 0.5, 0)); }
            t.run(() -> { t.near(a.player.getBoundingBox().maxZ, 4, 1e-4, "up against it, " + a.player.position() + " way " + w); if (w.x != 0) t.check(Math.abs(a.player.getX() - s.ox - 4) > 0.5, "slides along"); a.player.connection.teleport(s.ox + 4, -60, 1, 0, 0); s.settle(a); });
        }
        t.run(() -> {
            t.check(b.player.getZ() > 5, "a hider walks through: " + b.player.position()); a.walk = Vec3.ZERO; b.walk = Vec3.ZERO;
            t.check(s.level.noCollision(b.player, new AABB(s.at(4, 0, 5))) && !s.level.noCollision(a.player, new AABB(s.at(4, 0, 5))), "solid for one, air for the other");
            Vec3 eye = a.player.getEyePosition(), far = s.v(4, 2, 5.9); t.check(new com.paintedprophunt.seeker.WorldScene(s.level, a.player).first(eye, far) == null, "bullets pass");
            seeker.prone = true; Bodies.refresh(a.player); a.walk = new Vec3(0, 0, 0.12);
        });
        t.ticks(30); t.run(() -> { t.near(a.player.getBoundingBox().maxZ, 4, 1e-4, "prone"); a.walk = Vec3.ZERO; });
        // Without any rope of the map a picture keeps its own block of distance, down to the floor.
        t.run(() -> { m.ropes.clear(); m.canvases.add(new Canvas("hall", s.v(6, 1.5, 6), Direction.NORTH, 4, 3, ResourceLocation.withDefaultNamespace("block/stone"))); AABB z = Ropes.of(s.level).getFirst(); t.check(Math.abs(z.minZ - 5) < 1e-6 && Math.abs(z.minY + 60) < 1e-6 && Math.abs(z.minX - s.ox - 1) < 1e-6 && Math.abs(z.maxX - s.ox - 7) < 1e-6, "one block around: " + z); a.walk = new Vec3(0, 0, 0.12); });
        t.ticks(30); t.run(() -> { t.near(a.player.getBoundingBox().maxZ, 5, 1e-4, "crawling below the picture"); a.walk = Vec3.ZERO; seeker.role = Role.HIDER; a.walk = new Vec3(0, 0, 0.12); });
        t.ticks(12); t.check(t.get(() -> a.player.getZ()) > 5, "a hider again: free");
    }

    /** Inside against the rules: a teleport, a changed client, a conversion on the spot. */
    private static void guard(Stage s, Museum m) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda"); AABB rope = new AABB(s.ox + 1, -60, 3, s.ox + 7, -56, 6);
        t.run(() -> { m.canvases.clear(); m.ropes.add(rope); }); Person p = t.get(() -> s.join(a, Role.SEEKER, 4, 0, 1)); t.ticks(4);
        t.run(() -> { a.clearInbox(); a.player.setPos(s.v(4, 0, 4.4)); }); t.ticks(2); t.run(() -> { s.settle(a); t.near(a.player.getZ(), 1, 1e-6, "back to the last honest place"); });
        t.run(() -> { p.role = Role.HIDER; Services.forms.resetForm(p); a.player.connection.teleport(s.ox + 2, -60, 4, 0, 0); s.settle(a); }); t.ticks(3);
        t.run(() -> { t.check(rope.contains(a.player.position()), "a hider stands there"); p.role = Role.SEEKER; Services.forms.resetForm(p); a.clearInbox(); }); t.ticks(4);
        t.run(() -> { s.settle(a); t.check(!a.player.getBoundingBox().deflate(0.01).intersects(rope) && s.level.noCollision(a.player), "converted: put in front of it, " + a.player.position()); });
        t.ticks(10); t.check(t.get(() -> a.received(net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket.class).size()) <= 1, "once, no tug of war");
    }
}
