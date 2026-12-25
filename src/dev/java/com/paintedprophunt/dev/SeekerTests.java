package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.seeker.Ballistics;
import com.paintedprophunt.seeker.Prone;
import com.paintedprophunt.seeker.RifleServer;
import com.paintedprophunt.seeker.SeekerNet;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.*;
import java.util.function.Predicate;

/** The rifle on a real server, with a stand-in for the match engine so that every rule can be tried alone. Shooters stand at 0.5, 101, 0.5 and look south. */
public final class SeekerTests {
    private static final class Man extends Participant {
        final Bot bot;
        Man(Bot b, Role r) { super(b.id(), b.player.getGameProfile().getName()); bot = b; role = r; alive = true; appearance = r == Role.SEEKER ? Appearance.SEEKER : Appearance.block(Blocks.STONE_BUTTON.defaultBlockState()); }
        @Override public ServerPlayer player() { return bot.player; }
        @Override public Entity body() { return bot.player; }
    }
    private record Call(Participant shooter, Participant victim, Vec3 hit, Vec3 dir, long at) {}

    /** Match engine, map and forms reduced to what a rifle asks them. */
    private static final class Range implements GameService {
        static Range now;
        final TestCtx t; final List<Man> men = new ArrayList<>(); final List<Call> calls = new ArrayList<>(); final Map<UUID, AABB> shapes = new HashMap<>();
        Phase phase = Phase.HUNT; boolean paused; long ticks; int match = 7; MatchSettings settings = MatchSettings.DEFAULT;
        private final GameService game = Services.game; private final MapService maps = Services.maps; private final FormService forms = Services.forms;
        private final java.util.function.Function<Entity, BodyView> view = BodyView.SERVER;
        private int seq;

        Range(TestCtx t) {
            this.t = t;
            t.run(() -> {
                now = this; Services.game = this;
                Services.maps = new MapService() { @Override public boolean isGameLevel(Level l) { return l == t.level(); } };
                Services.forms = new FormService() {
                    @Override public Hit trace(Level level, Vec3 a, Vec3 b, Predicate<BodyView> f) {
                        Hit best = null;
                        for (Man m : men) { AABB s = shapes.get(m.id); BodyView v = view(m); if (s == null || !m.alive || !f.test(v)) continue; Vec3 p = s.contains(a) ? a : s.clip(a, b).orElse(null); if (p != null && (best == null || p.distanceTo(a) < best.distance())) best = new Hit(m.body(), v, p, p.distanceTo(a)); }
                        return best;
                    }
                };
                BodyView.SERVER = e -> { Participant p = of(e); return p == null ? null : view(p); };
                for (BlockPos p : BlockPos.betweenClosed(-12, 100, -12, 12, 100, 40)) t.level().setBlock(p, Blocks.STONE.defaultBlockState(), 2);
                for (BlockPos p : BlockPos.betweenClosed(-12, 101, -12, 12, 108, 40)) t.level().setBlock(p, Blocks.AIR.defaultBlockState(), 2);
                RifleServer.INSTANCE.reset();
            });
        }
        void close() { t.run(() -> { RifleServer.INSTANCE.reset(); now = null; Services.game = game; Services.maps = maps; Services.forms = forms; BodyView.SERVER = view; }); }

        Man man(String name, Role r, double x, double z) {
            Bot b = t.bot(name);
            return t.get(() -> {
                Man m = new Man(b, r); men.add(m);
                b.player.teleportTo(t.level(), x, 101, z, 0, 0); b.player.setDeltaMovement(Vec3.ZERO); b.player.refreshDimensions();
                if (r == Role.SEEKER) Services.seekers.equip(m); else { b.physics = false; b.player.setNoGravity(true); }
                return m;
            });
        }
        static BodyView view(Participant p) { return new BodyView(p.id, p.name, p.body().getId(), p.role, p.alive, p.appearance, p.lock, p.prone, true); }

        /** Honest third person camera whose crosshair is on a point. */
        SeekerNet.Fire aim(Man m, Vec3 at) { return aim(m, at, 5); }
        SeekerNet.Fire aim(Man m, Vec3 at, double boom) {
            Vec3 pivot = m.bot.player.getEyePosition().add(0, 0.5, 0), d = at.subtract(pivot).normalize(), cam = pivot.add(d.scale(-boom));
            float yaw = (float) Math.toDegrees(Math.atan2(-d.x, d.z)), pitch = (float) -Math.toDegrees(Math.asin(d.y));
            m.bot.player.setYRot(yaw); m.bot.player.setXRot(pitch); m.bot.player.setYHeadRot(yaw);
            return new SeekerNet.Fire(match, ++seq, cam, yaw, pitch);
        }
        /** One shot from a cocked rifle; what the engine was told, or null. */
        Call shoot(Man m, Vec3 at) throws InterruptedException { return shoot(m, () -> aim(m, at)); }
        Call shoot(Man m, java.util.function.Supplier<SeekerNet.Fire> f) throws InterruptedException {
            t.run(() -> ticks += 100);
            int n = t.get(calls::size);
            t.run(() -> m.bot.send(f.get()));
            t.ticks(2);
            return t.get(() -> { t.check(calls.size() <= n + 1, "at most one result per shot"); return calls.size() > n ? calls.getLast() : null; });
        }
        void set(int x, int y, int z, Block b) { t.run(() -> t.level().setBlock(new BlockPos(x, y, z), b.defaultBlockState(), 2)); }

        void tick() { if (!paused && phase.inMatch()) { ticks++; RifleServer.INSTANCE.activeTick(); } RifleServer.INSTANCE.tick(); }
        @Override public boolean open() { return true; }
        @Override public Phase phase() { return phase; }
        @Override public boolean paused() { return paused; }
        @Override public int matchId() { return match; }
        @Override public MatchSettings settings() { return settings; }
        @Override public long huntTicks() { return ticks; }
        @Override public Participant of(Entity e) { for (Man m : men) if (m.bot.player == e) return m; return null; }
        @Override public Participant get(UUID id) { for (Man m : men) if (m.id.equals(id)) return m; return null; }
        @Override public Collection<Participant> all() { return List.copyOf(men); }
        @Override public void resolveShot(Participant s, Participant v, Vec3 hit, Vec3 dir) { calls.add(new Call(s, v, hit, dir, ticks)); if (s.ammo > 0) s.ammo--; if (v != null) v.alive = false; }
    }

    private static void command(Bot b, String c) { b.player.server.getCommands().performPrefixedCommand(b.player.createCommandSourceStack(), c); }
    private interface Body { void run(TestCtx t, Range r) throws Exception; }
    private static void add(String name, Body b) { DevMod.add("seeker/" + name, t -> { Range r = new Range(t); try { b.run(t, r); } finally { r.close(); } }); }
    private static MatchSettings ammo(int n) { MatchSettings d = MatchSettings.DEFAULT; return new MatchSettings(d.map(), 1, 180, 600, n, true, 60, 32, d.elimination(), d.ident(), false, false); }

    public static void register() {
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> { if (Range.now != null) Range.now.tick(); });
        // Body sizes as the form module defines them.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, (EntityEvent.Size e) -> {
            Participant p = Range.now == null ? null : Range.now.of(e.getEntity());
            if (p != null && p.role == Role.SEEKER) e.setNewSize(p.prone ? EntityDimensions.fixed(0.9f, 0.9f).withEyeHeight(0.6f) : EntityDimensions.fixed(0.9f, 2.7f).withEyeHeight(2.43f));
        });

        add("cycle", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5), w = r.man("Watcher", Role.HIDER, 5, 5);
            t.run(() -> { s.bot.clearInbox(); w.bot.clearInbox(); });
            // Clicks on every single tick for a little over four cycles.
            for (int i = 0; i < 170; i++) { t.run(() -> s.bot.send(r.aim(s, new Vec3(0.5, 101, 20)))); t.ticks(1); }
            t.run(() -> {
                int n = r.calls.size();
                t.check(n >= 4 && n == (r.ticks - r.calls.getFirst().at) / 40 + 1, n + " shots in " + (r.ticks - r.calls.getFirst().at) + " ticks");
                for (int i = 1; i < n; i++) t.check(r.calls.get(i).at - r.calls.get(i - 1).at == 40, "exactly 40 ticks apart, not " + (r.calls.get(i).at - r.calls.get(i - 1).at));
                List<SeekerNet.Shot> seen = w.bot.received(SeekerNet.Shot.class);
                t.check(seen.size() == n, "one tracer per accepted shot, not " + seen.size());
                for (SeekerNet.Shot x : seen) t.check(Math.abs(x.to().y - 101) < 1e-6 && x.shooter().equals(s.id), "tracer ends on the floor");
                t.check(s.bot.received(SeekerNet.Shot.class).isEmpty(), "the shooter draws its own");
                t.check(s.bot.received(SeekerNet.Own.class).stream().filter(SeekerNet.Own::fired).count() == n, "one confirmation each");
                t.check(t.level().getBlockState(new BlockPos(0, 100, 20)).is(Blocks.STONE), "no damage to the map");
                t.check(s.ammo == -1, "infinite stays infinite");
            });
        });
        add("early-click", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5);
            r.shoot(s, new Vec3(0.5, 101, 9));
            t.until(60, "38 ticks", () -> r.ticks - r.calls.getLast().at >= 38);
            t.run(() -> s.bot.send(r.aim(s, new Vec3(0.5, 101, 9)))); t.ticks(4);
            t.check(t.get(() -> r.calls.size() == 2 && r.calls.get(1).at - r.calls.get(0).at == 40), "a click two ticks early fires on the tick it may");
        });
        add("ammo", (t, r) -> {
            r.settings = ammo(3);
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5);
            t.check(t.get(() -> s.ammo == 3 && s.bot.last(SeekerNet.Own.class).ammo() == 3), "full allowance, told to the owner");
            for (int i = 2; i >= 0; i--) { t.check(r.shoot(s, new Vec3(0.5, 101, 9)) != null, "shot"); int n = i; t.check(t.get(() -> s.ammo == n && s.bot.last(SeekerNet.Own.class).ammo() == n), "exactly one round per shot"); }
            t.check(r.shoot(s, new Vec3(0.5, 101, 9)) == null && s.ammo == 0, "nothing left");
            t.check(t.get(() -> !s.bot.last(SeekerNet.Own.class).fired()), "and the client is told");
            t.run(() -> Services.seekers.equip(s)); t.check(t.get(() -> s.ammo) == 3, "a new rifle is full");
        });
        add("cover", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5), h = r.man("Button", Role.HIDER, 0.5, 20.5);
            // A wall button: 0.375 x 0.25 x 0.125.
            t.run(() -> r.shapes.put(h.id, new AABB(0.3125, 101.375, 20.875, 0.6875, 101.625, 21)));
            // The block it hangs on, so that a miss ends right behind it and the crosshair and the barrel agree.
            r.set(0, 101, 21, Blocks.STONE);
            Vec3 edge = new Vec3(0.67, 101.61, 20.875);
            t.check(r.shoot(s, new Vec3(0.72, 101.61, 21)).victim == null, "a near miss passes");
            t.check(r.shoot(s, new Vec3(0.5, 101.66, 21)).victim == null, "just above it, too");
            r.set(0, 101, 15, Blocks.STONE); r.set(0, 102, 15, Blocks.STONE);
            Call c = r.shoot(s, () -> r.aim(s, edge));
            t.check(c.victim == null && c.hit.z < 15.01, "cover holds, ended at " + c.hit);
            r.set(0, 101, 15, Blocks.AIR); r.set(0, 102, 15, Blocks.AIR);
            c = r.shoot(s, () -> r.aim(s, edge));
            t.check(c.victim == h && c.hit.distanceTo(edge) < 0.01, "a precise hit on a tiny disguise, at " + c.hit);
            t.check(!h.alive, "eliminated");
        });
        add("corner", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5), h = r.man("Cube", Role.HIDER, 3.5, 9.5);
            t.run(() -> r.shapes.put(h.id, new AABB(3, 101, 9, 4, 102, 10)));
            // The wall begins half a block to the shooter's left. The camera hangs out over the left shoulder, as far as the server lets it.
            for (int x = 1; x < 9; x++) for (int y = 101; y < 105; y++) r.set(x, y, 2, Blocks.STONE);
            Vec3 at = new Vec3(3.5, 101.5, 9);
            Call c = r.shoot(s, () -> r.aim(s, at, 1.5));
            t.check(c.victim == null && c.hit.z < 3.01, "the corner takes the bullet, ended at " + c.hit);
            for (int x = 1; x < 9; x++) for (int y = 101; y < 105; y++) r.set(x, y, 2, Blocks.AIR);
            t.check(r.shoot(s, () -> r.aim(s, at, 1.5)).victim == h, "without the wall it hits");
        });
        add("at-the-wall", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5), h = r.man("Cube", Role.HIDER, 0.5, 3.5);
            t.run(() -> r.shapes.put(h.id, new AABB(0, 101, 2, 1, 104, 3)));
            // The barrel is longer than the way to this pane.
            for (int x = -2; x < 4; x++) for (int y = 101; y < 105; y++) r.set(x, y, 1, Blocks.GLASS);
            for (double y : new double[]{101.2, 102.4, 103.9}) { Call c = r.shoot(s, new Vec3(0.5, y, 1)); t.check(c.victim == null && c.hit.z < 1.001, "no shot through the wall, ended at " + c.hit); }
            t.check(t.get(() -> t.level().getBlockState(new BlockPos(0, 102, 1)).is(Blocks.GLASS)), "glass is not broken");
        });
        add("solids", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5);
            Block[] stop = {Blocks.GLASS, Blocks.OAK_LEAVES, Blocks.LANTERN, Blocks.FLOWER_POT, Blocks.POWDER_SNOW, Blocks.CHEST}, pass = {Blocks.POPPY, Blocks.OAK_SIGN, Blocks.TORCH, Blocks.WATER, Blocks.BARRIER, Blocks.RAIL};
            for (Block b : stop) { r.set(0, 101, 10, b); Call c = r.shoot(s, new Vec3(0.5, 101.1, 10.5)); t.check(c.hit.z < 10.75 && c.hit.z > 9.9, b + " stops a bullet, ended at " + c.hit); }
            r.set(0, 101, 11, Blocks.STONE);
            for (Block b : pass) { r.set(0, 101, 10, b); Call c = r.shoot(s, new Vec3(0.5, 101.4, 11)); t.check(Math.abs(c.hit.z - 11) < 0.01, b + " lets it pass, ended at " + c.hit); }
            r.set(0, 101, 10, Blocks.AIR);
            var cow = t.get(() -> { var e = EntityType.COW.create(t.level()); e.setNoAi(true); e.moveTo(0.5, 101, 7.5, 0, 0); t.level().addFreshEntity(e); return e; });
            Call c = r.shoot(s, new Vec3(0.5, 101.7, 7));
            t.check(c.victim == null && c.hit.z < 7.6 && cow.getHealth() == cow.getMaxHealth(), "a real cow stops it unharmed, ended at " + c.hit);
            t.run(cow::discard);
            Man other = r.man("Partner", Role.SEEKER, 0.5, 6.5); t.run(() -> r.shapes.put(other.id, new AABB(0, 101, 6, 1, 103.7, 7)));
            c = r.shoot(s, new Vec3(0.5, 102.5, 6));
            t.check(c.victim == null && other.alive && c.hit.z < 6.01, "a fellow seeker's body blocks, harmlessly");
        });
        add("refusals", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5), h = r.man("Cube", Role.HIDER, 0.5, 9.5);
            t.run(() -> r.shapes.put(h.id, new AABB(0, 101, 9, 1, 102, 10)));
            Vec3 at = new Vec3(0.5, 101.5, 9);
            t.check(r.shoot(s, () -> { var f = r.aim(s, at); return new SeekerNet.Fire(r.match - 1, f.seq(), f.cam(), f.yaw(), f.pitch()); }) == null, "an older match");
            t.check(r.shoot(s, () -> { var f = r.aim(s, at); return new SeekerNet.Fire(r.match, f.seq(), f.cam().add(0, 0, -30), f.yaw(), f.pitch()); }) == null, "camera far away");
            t.check(r.shoot(s, () -> { var f = r.aim(s, at); return new SeekerNet.Fire(r.match, f.seq(), new Vec3(0.5, 104, 8), f.yaw(), f.pitch()); }) == null, "camera at the target");
            t.check(r.shoot(s, () -> { var f = r.aim(s, at); return new SeekerNet.Fire(r.match, f.seq(), f.cam(), f.yaw() + 120, f.pitch()); }) == null, "shooting backwards");
            t.check(r.shoot(s, () -> { var f = r.aim(s, at); return new SeekerNet.Fire(r.match, f.seq(), new Vec3(Double.NaN, 1, 1), f.yaw(), f.pitch()); }) == null, "not a number");
            for (Phase p : new Phase[]{Phase.PREPARE, Phase.RELEASE, Phase.RESULTS}) { r.phase = p; t.check(r.shoot(s, at) == null, "in " + p); }
            r.phase = Phase.HUNT; r.paused = true; t.check(r.shoot(s, at) == null, "paused"); r.paused = false;
            t.check(r.shoot(h, new Vec3(0.5, 101, 20)) == null, "a hider has no rifle");
            s.alive = false; t.check(r.shoot(s, at) == null, "out of play"); s.alive = true;
            t.check(h.alive && t.get(() -> r.calls.isEmpty()), "nothing came through");
            SeekerNet.Fire f = t.get(() -> r.aim(s, at));
            t.check(r.shoot(s, () -> f).victim == h, "the honest shot"); h.alive = true;
            t.check(r.shoot(s, () -> f) == null, "the same packet again");
        });
        add("pause", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5);
            r.shoot(s, new Vec3(0.5, 101, 9));
            long at = t.get(() -> r.calls.getLast().at);
            t.ticks(10); t.run(() -> { r.paused = true; RifleServer.INSTANCE.paused(true); }); t.ticks(60); t.run(() -> { r.paused = false; RifleServer.INSTANCE.paused(false); });
            t.run(() -> s.bot.send(r.aim(s, new Vec3(0.5, 101, 9)))); t.ticks(2);
            t.check(t.get(() -> r.calls.size()) == 1, "the pause does not cock the rifle");
            t.until(40, "rest of the cycle", () -> r.ticks - at >= 40);
            t.run(() -> s.bot.send(r.aim(s, new Vec3(0.5, 101, 9)))); t.ticks(2);
            t.check(t.get(() -> r.calls.size()) == 2, "ready after 40 active ticks");
        });
        add("prone", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5);
            ServerPlayer p = s.bot.player;
            double walk = t.get(() -> p.getAttributeValue(Attributes.MOVEMENT_SPEED));
            t.run(() -> s.bot.send(new SeekerNet.Lie(r.match - 1, true))); t.check(!s.prone, "stale request");
            t.run(() -> { s.bot.send(new SeekerNet.Lie(r.match, true)); t.check(s.prone && p.getBbHeight() == 0.9f && p.getEyeHeight() == 0.6f, "lies down in the same tick, with eye and body"); });
            t.near(t.get(() -> p.getAttributeValue(Attributes.MOVEMENT_SPEED)) / walk, 0.4, 1e-6, "speed");
            // The muzzle lies low as well: through a gap of one block under a wall.
            for (int x = -3; x < 5; x++) for (int y = 102; y < 105; y++) r.set(x, y, 4, Blocks.STONE);
            Call c = r.shoot(s, () -> r.aim(s, new Vec3(0.5, 101.3, 12), 0));
            t.check(c != null && c.hit.z > 11, "shoots under furniture, ended at " + (c == null ? null : c.hit));
            // Furniture above: no standing up until it is gone.
            r.set(1, 102, 0, Blocks.OAK_SLAB);
            t.run(() -> { p.teleportTo(1.2, 101, 0.5); s.bot.send(new SeekerNet.Lie(r.match, false)); }); t.ticks(10);
            t.check(s.prone, "stays down below the slab");
            t.near(t.get(() -> p.getAttributeValue(Attributes.MOVEMENT_SPEED)) / walk, 0.4, 1e-6, "and stays slow");
            t.run(() -> p.teleportTo(0.57, 101, 0.5)); t.ticks(2);
            t.check(s.prone, "its edge is still in the way");
            t.run(() -> p.teleportTo(0.54, 101, 0.5)); t.ticks(2);
            t.check(!s.prone && p.getBbHeight() == 2.7f && p.getEyeHeight() == 2.43f, "stands up beside it");
            t.near(t.get(() -> p.getAttributeValue(Attributes.MOVEMENT_SPEED)), walk, 1e-9, "full speed again");
            // Crawling up a step below a ceiling.
            t.run(() -> { p.teleportTo(-5.5, 101, 0.5); s.bot.send(new SeekerNet.Lie(r.match, true)); });
            for (int z = 2; z < 5; z++) { r.set(-6, 101, z, Blocks.OAK_SLAB); r.set(-6, 103, z, Blocks.STONE); r.set(-5, 103, z, Blocks.STONE); r.set(-7, 103, z, Blocks.STONE); r.set(-5, 101, z, Blocks.AIR); }
            t.run(() -> s.bot.walk = new Vec3(0, 0, 0.09)); t.ticks(28);
            t.run(() -> { s.bot.walk = Vec3.ZERO; t.check(p.getZ() > 2 && Math.abs(p.getY() - 101.5) < 0.01, "crawls onto the slab: " + p.position()); s.bot.send(new SeekerNet.Lie(r.match, false)); }); t.ticks(5);
            t.check(s.prone, "too low to stand on the step");
            t.run(() -> Services.seekers.unequip(s)); t.ticks(1);
            t.check(!s.prone && t.get(() -> p.getAttributeValue(Attributes.MOVEMENT_SPEED)) == walk, "handing the rifle back ends it");
        });
        add("no-interaction", (t, r) -> {
            Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5);
            r.set(0, 101, 2, Blocks.LEVER);
            t.run(() -> {
                var hit = new net.minecraft.world.phys.BlockHitResult(new Vec3(0.5, 101.3, 2.5), net.minecraft.core.Direction.UP, new BlockPos(0, 101, 2), false);
                s.bot.player.gameMode.useItemOn(s.bot.player, t.level(), net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                t.check(!t.level().getBlockState(new BlockPos(0, 101, 2)).getValue(net.minecraft.world.level.block.LeverBlock.POWERED), "a seeker pulls no lever");
                s.role = Role.HIDER;
                s.bot.player.gameMode.useItemOn(s.bot.player, t.level(), net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                t.check(t.level().getBlockState(new BlockPos(0, 101, 2)).getValue(net.minecraft.world.level.block.LeverBlock.POWERED), "the test itself works");
                s.role = Role.SEEKER;
            });
        });
        // Everything real: match engine, arena, forms. Skipped until those modules are there.
        DevMod.add("seeker/real-match", t -> {
            Bot a = t.bot("Ada"), b = t.bot("Ben");
            t.run(() -> { t.server.getPlayerList().op(a.player.getGameProfile()); command(a, "paint lobby"); }); t.until(1500, "the desk is open", () -> Services.game.open()); t.ticks(5);
            if (!t.get(() -> Services.game.open())) throw new DevMod.Skip("no match engine");
            if (t.get(() -> Services.maps.catalogue().isEmpty())) throw new DevMod.Skip("no arenas");
            t.until(1200, "both at the desk", () -> Services.maps.isGameLevel(a.player.level()) && Services.maps.isGameLevel(b.player.level()));
            t.run(() -> { command(a, "paint set ammo 3"); command(a, "paint start"); });
            t.until(2400, "preparation", () -> Services.game.phase() == Phase.PREPARE); t.ticks(5);
            Bot s = t.get(() -> Services.game.of(a.player).livingSeeker()) ? a : b, h = s == a ? b : a;
            Participant ps = t.get(() -> Services.game.of(s.player)), ph = t.get(() -> Services.game.of(h.player));
            t.check(ps.livingSeeker() && ph.livingHider() && ps.ammo == 3, "roles and allowance");
            int[] seq = {0};
            java.util.function.Supplier<SeekerNet.Fire> fire = () -> {
                Vec3 eye = s.player.getEyePosition(), d = h.player.getBoundingBox().getCenter().subtract(eye).normalize(); s.look(eye.x + d.x, eye.y + d.y, eye.z + d.z);
                return new SeekerNet.Fire(Services.game.matchId(), ++seq[0], eye, (float) Math.toDegrees(Math.atan2(-d.x, d.z)), (float) -Math.toDegrees(Math.asin(d.y)));
            };
            t.run(() -> s.send(fire.get())); t.ticks(2); t.check(ps.ammo == 3, "no shot during preparation");
            t.run(() -> { s.send(new SeekerNet.Lie(Services.game.matchId(), true)); t.near(s.player.getBbHeight(), 0.9, 1e-6, "prone height"); t.near(s.player.getEyeHeight(), 0.6, 1e-6, "prone eye"); s.send(new SeekerNet.Lie(Services.game.matchId(), false)); });
            t.until(20, "stands", () -> !ps.prone); t.near(t.get(() -> s.player.getBbHeight()), 2.7, 1e-6, "standing height");
            t.run(() -> { command(a, "paint skip"); command(a, "paint skip"); }); t.until(200, "hunt", () -> Services.game.phase() == Phase.HUNT);
            t.run(() -> {
                Vec3 c = h.player.position();
                for (int i = 0; i < 96; i++) {
                    double r = 3 + i / 16, w = i * Math.PI / 8; Vec3 p = c.add(Math.cos(w) * r, 0.1, Math.sin(w) * r);
                    if (!s.player.level().noCollision(s.player, new AABB(p.x - 0.45, p.y, p.z - 0.45, p.x + 0.45, p.y + 2.7, p.z + 0.45))) continue;
                    s.player.teleportTo(h.player.serverLevel(), p.x, p.y, p.z, 0, 0);
                    if (s.player.hasLineOfSight(h.player)) return;
                }
                throw new AssertionError("no free line in the arena");
            });
            t.run(() -> { h.clearInbox(); s.clearInbox(); s.send(fire.get()); }); t.ticks(3);
            t.run(() -> {
                t.check(!ph.alive, "the hider is hit"); t.check(Services.game.phase() == Phase.RESULTS, "the last hider ends the hunt");
                t.check(ps.ammo == 2, "one round spent"); t.check(h.received(SeekerNet.Shot.class).size() == 1, "one tracer for the others"); t.check(s.last(SeekerNet.Own.class).ammo() == 2, "ammunition told");
                command(a, "paint stop");
            });
            t.until(200, "lobby", () -> Services.game.phase() == Phase.LOBBY); t.ticks(3);
            t.check(!ps.prone && t.get(() -> s.player.getAttributeValue(Attributes.MOVEMENT_SPEED)) < 0.11, "back to normal");
            t.run(() -> command(a, "paint close"));
        });
        DevMod.addManual("seeker-cost", t -> {
            Range r = new Range(t);
            try {
                Man s = r.man("Shooter", Role.SEEKER, 0.5, 0.5);
                t.run(() -> {
                    var f = r.aim(s, new Vec3(0.5, 101, 39)); var scene = new com.paintedprophunt.seeker.WorldScene(t.level(), s.bot.player);
                    long t0 = 0; for (int i = 0; i < 6000; i++) { if (i == 1000) t0 = System.nanoTime(); Ballistics.solve(scene, s.bot.player.getEyePosition(), f.cam(), f.yaw(), f.pitch() - i % 40, false); }
                    t.log("one shot costs " + (System.nanoTime() - t0) / 5_000_000 + " us");
                });
            } finally { r.close(); }
        });
    }
}
