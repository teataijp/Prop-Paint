package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.remains.*;
import com.raiiiden.ragdollified.config.RagdollifiedConfig;
import com.raiiiden.ragdollified.network.GameplayConfigSyncPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/** The server's list of bodies with bots. Flight and picture are the clients' work and are proven by the real client tours. */
public final class RemainsTests {
    private static Elimination hit(int serial, Participant v, Participant by, Vec3 at, Vec3 dir) {
        return new Elimination(serial, v, by, new Snapshot(v.id, v.name, v.appearance, new Painting(), 90, 100, 0, false), at, 90, 1, at.add(0, .5, 0), dir);
    }
    private static RemainsNet.Fall fall(TestCtx t, TauntTests.Someone s) { return t.get(() -> { var f = s.bot.last(RemainsNet.Fall.class); return f == null ? null : TauntTests.trip(t, f, RemainsNet.Fall.CODEC); }); }
    private static void report(TestCtx t, TauntTests.Someone s, int match, int serial, Vec3 at) { TauntTests.send(t, s, new RemainsNet.Report(match, serial, Rest.lying(at, 0, 1)), RemainsNet.Report.CODEC); }

    private static void force(TestCtx t, boolean on) { t.run(() -> { for (int x = 4; x <= 9; x++) for (int z = 4; z <= 8; z++) t.level().setChunkForced(x, z, on); }); }

    public static void register() {
        DevMod.add("remains/bodies", t -> {
            RemainsServer r = RemainsServer.INSTANCE;
            force(t, true);
            int y = t.get(() -> { t.level().getChunk(100 >> 4, 100 >> 4); return t.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, 100, 100); });
            Vec3 at = new Vec3(100.5, y, 100.5), dir = new Vec3(0, 0, 1);
            List<String> before = t.get(() -> List.copyOf(RagdollifiedConfig.DISABLED_DIMENSIONS.get()));
            try (var m = new TauntTests.Match(t, r)) {
                var v = m.join("BodyVictim", Role.HIDER, at); var s = m.join("BodySeek", Role.SEEKER, at.add(0, 0, -6)); var o = m.join("BodyOther", Role.HIDER, at.add(8, 0, 0));
                t.run(() -> v.appearance = Appearance.block(Blocks.FURNACE.defaultBlockState()));
                t.until(400, "the place is loaded", () -> t.level().hasChunksAt(BlockPos.containing(at).offset(-20, 0, -20), BlockPos.containing(at).offset(60, 0, 40)));
                t.run(() -> { m.go(Phase.PREPARE); m.go(Phase.RELEASE); m.go(Phase.HUNT); });
                t.check(t.get(() -> RagdollifiedConfig.DISABLED_DIMENSIONS.get()).contains("minecraft:overworld"), "the mod's own ragdolls are off in game levels");
                t.check(t.get(() -> s.bot.last(GameplayConfigSyncPacket.class)) != null, "clients know");
                List<String> entities = t.get(() -> t.level().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, net.minecraft.world.phys.AABB.ofSize(at, 60, 60, 60), e -> !(e instanceof net.minecraft.world.entity.Mob) && !m.people.containsKey(e.getUUID())).stream().map(e -> e.getType().toShortString() + " " + e.getScoreboardName() + " " + e.blockPosition()).sorted().toList());

                t.run(() -> { v.alive = false; r.eliminated(hit(1, v, s, at, dir)); r.eliminated(hit(1, v, s, at, dir)); });
                t.check(t.get(r::count) == 1, "one body, however often it is told");
                for (var p : new TauntTests.Someone[]{v, s, o}) t.check(t.get(() -> p.bot.received(RemainsNet.Fall.class)).size() == 1, "everybody is told once");
                var f = fall(t, s); var b = f.body();
                t.check(f.report() && !fall(t, o).report() && !fall(t, v).report(), "the shooter's client reports"); t.check(b.player().equals(v.id) && b.serial() == 1 && b.velocity().z > 7 && b.velocity().y > 6 && !b.lying() && b.rest() == null, "thrown along the shot: " + b);
                t.check(b.equals(fall(t, o).body()), "the same start for all"); t.check(f.form().equals(v.appearance), "the burst knows the form");
                List<String> now = t.get(() -> t.level().getEntitiesOfClass(net.minecraft.world.entity.Entity.class, net.minecraft.world.phys.AABB.ofSize(at, 60, 60, 60), e -> !(e instanceof net.minecraft.world.entity.Mob) && !m.people.containsKey(e.getUUID())).stream().map(e -> e.getType().toShortString() + " " + e.getScoreboardName() + " " + e.blockPosition()).sorted().toList()); t.check(now.equals(entities), "no entity on the server: " + entities + " became " + now);

                // a pause and somebody joining before anything is known
                t.run(() -> { m.paused = true; for (int i = 0; i < 40; i++) r.tick(); m.paused = false; });
                var late = m.join("BodyLate", Role.SPECTATOR, at.add(3, 0, -3)); t.run(() -> r.sync(late));
                var got = t.get(() -> TauntTests.trip(t, late.bot.last(RemainsNet.Bodies.class), RemainsNet.Bodies.CODEC)).bodies();
                t.check(got.size() == 1 && got.getFirst().rest() != null, "late joiner sees a body lying"); Vec3 guess = got.getFirst().rest().torso();
                t.check(guess.z - at.z > 5 && guess.z - at.z < 20 && Math.abs(guess.y - y) < .6, "the guess lies on the ground, blocks away: " + guess.subtract(at)); t.log("estimate " + guess.subtract(at));

                // who may say where it lies, and what
                Vec3 real = at.add(.7, .16, 11.8);
                report(t, o, 3, 1, real); report(t, s, 2, 1, real); report(t, s, 3, 9, real);
                t.check(t.get(() -> late.bot.last(RemainsNet.Lies.class)) == null, "not asked, old match, unknown body");
                report(t, s, 3, 1, at.add(0, 6, 11)); t.check(t.get(() -> late.bot.last(RemainsNet.Lies.class)) == null, "floating in the air");
                t.run(() -> { for (int i = 0; i < 20; i++) r.tick(); });
                t.check(t.get(() -> v.bot.last(RemainsNet.Ask.class)) != null || t.get(() -> late.bot.last(RemainsNet.Ask.class)) != null || t.get(() -> o.bot.last(RemainsNet.Ask.class)) != null, "a liar's turn is over, the next one is asked");
                report(t, s, 3, 1, at.add(0, -.7, 11)); t.check(t.get(() -> late.bot.last(RemainsNet.Lies.class)) == null, "inside the ground");
                report(t, s, 3, 1, real);
                t.check(t.get(() -> late.bot.last(RemainsNet.Lies.class)) != null && t.get(() -> s.bot.last(RemainsNet.Lies.class)) == null, "accepted and passed on"); t.check(t.get(() -> r.rest(1)).torso().equals(real), "known");
                report(t, s, 3, 1, at.add(0, .16, 9)); t.check(t.get(() -> r.rest(1)).torso().equals(real), "it does not move any more");
                t.run(() -> { late.bot.clearInbox(); r.sync(late); }); t.check(t.get(() -> late.bot.last(RemainsNet.Bodies.class)).bodies().getFirst().rest().torso().equals(real), "a reconnect sees it where it lies");

                // the reporter leaves: somebody else is asked. The victim becomes a seeker elsewhere; the body does not care.
                t.run(() -> { v.role = Role.SEEKER; v.alive = true; r.role(v); v.bot.player.teleportTo(at.x + 40, y, at.z); s.bot.clearInbox(); r.eliminated(hit(2, o, s, at.add(8, 0, 0), dir)); });
                t.check(t.get(r::count) == 2, "second body");
                t.run(() -> { m.people.remove(s.id); o.bot.clearInbox(); late.bot.clearInbox(); for (int i = 0; i < 20; i++) r.tick(); });
                t.check(t.get(() -> o.bot.last(RemainsNet.Ask.class)) != null, "the nearest one takes over"); t.check(t.get(() -> r.rest(1)).torso().equals(real), "the first body stays");

                t.run(() -> m.go(Phase.RESULTS)); t.check(t.get(r::count) == 2, "still there on the results screen");
                t.run(() -> { m.go(Phase.LOBBY); r.reset(); r.reset(); }); t.check(t.get(r::count) == 0 && t.get(() -> o.bot.last(RemainsNet.Bodies.class)).bodies().isEmpty(), "gone with the round");
                t.check(t.get(() -> List.copyOf(RagdollifiedConfig.DISABLED_DIMENSIONS.get())).equals(before), "Ragdollified has its settings back");
                t.run(() -> { m.match = 4; m.go(Phase.PREPARE); m.go(Phase.HUNT); late.bot.clearInbox(); r.sync(late); r.eliminated(hit(1, o, null, at, new Vec3(0, -1, 0))); });
                t.check(t.get(r::count) == 1 && t.get(() -> late.bot.last(RemainsNet.Bodies.class)) == null && fall(t, late).match() == 4, "next match starts clean, serials start over");
            }
            t.check(t.get(() -> List.copyOf(RagdollifiedConfig.DISABLED_DIMENSIONS.get())).equals(before), "settings after the session");
            force(t, false);
        });
        DevMod.add("remains/tight", t -> {
            RemainsServer r = RemainsServer.INSTANCE;
            BlockPos p = new BlockPos(110, 100, 110);
            force(t, true);
            try (var m = new TauntTests.Match(t, r)) {
                t.run(() -> { for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -1, -4), p.offset(2, 1, 4))) t.level().setBlockAndUpdate(q, q.getY() == p.getY() ? Blocks.AIR.defaultBlockState() : Blocks.STONE.defaultBlockState()); });
                var v = m.join("TightVictim", Role.HIDER, Vec3.atBottomCenterOf(p)); var s = m.join("TightSeek", Role.SEEKER, Vec3.atBottomCenterOf(p).add(0, 0, -3));
                t.run(() -> { m.go(Phase.HUNT); v.alive = false; r.eliminated(new Elimination(1, v, s, new Snapshot(v.id, v.name, v.appearance, new Painting(), 0, 1, 0, false), Vec3.atBottomCenterOf(p), 0, .9f, Vec3.atCenterOf(p), new Vec3(0, 0, 1))); });
                var b = fall(t, s).body();
                t.check(b.lying() && b.torso().y > 100 && b.torso().y < 101, "starts lying down in a crawlspace: " + b.torso());
                Vec3 end = t.get(() -> r.rest(1)).torso(); t.log("slides to " + end.subtract(Vec3.atBottomCenterOf(p)));
                t.check(end.z > p.getZ() + 1, "and still slides along the shot");
            } finally { t.run(() -> { for (BlockPos q : BlockPos.betweenClosed(p.offset(-2, -1, -4), p.offset(2, 1, 4))) t.level().setBlockAndUpdate(q, Blocks.AIR.defaultBlockState()); }); force(t, false); }
        });
    }
}
