package com.paintedprophunt.dev;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.api.Snapshot;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.PaintCodec;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.lobby.Gallery;
import com.paintedprophunt.lobby.Lobby;
import com.paintedprophunt.lobby.LobbyNet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class LobbyTests {
    private static final List<String> MARKS = List.of("spawn", "panel", "panel_from", "panel_to", "bell_from", "bell_to", "practice", "practice_from", "practice_to", "trial_taunts", "taunt_from", "taunt_to",
            "map_display", "map_display_right", "map_display_top", "settings_board", "settings_board_right", "settings_board_top", "card_practice", "card_taunts", "page_prev", "page_next", "steam", "exhibit_0", "exhibit_11");

    public static void register() {
        DevMod.add("lobby/desk", t -> {
            var clock = java.lang.management.ManagementFactory.getThreadMXBean(); long t0 = System.nanoTime();
            long cpu = t.get(() -> { long c = clock.getCurrentThreadCpuTime(); Services.maps.desk(); return clock.getCurrentThreadCpuTime() - c; }) / 1_000_000; MapService.Desk d = desk(t);
            t.log("desk ready: " + cpu + " ms of server time, " + (System.nanoTime() - t0) / 1_000_000 + " ms on the clock"); t.check(cpu < 1000, "the first desk costs less than a second of server time");
            t.until(400, "three calm animals", () -> d.level().getEntitiesOfClass(Mob.class, d.bounds()).size() == 3); // a new chunk lists its entities a little later
            t.run(() -> {
                for (String m : MARKS) t.check(d.markers().containsKey(m) && d.bounds().contains(d.markers().get(m).pos()), "marker " + m);
                int entities = 0, blockEntities = 0; ServerLevel l = d.level();
                for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(d.bounds().minX, d.bounds().minY, d.bounds().minZ), BlockPos.containing(d.bounds().maxX - 1, d.bounds().maxY - 1, d.bounds().maxZ - 1))) if (l.getBlockState(p).hasBlockEntity()) blockEntities++;
                for (var e : l.getAllEntities()) if (!(e instanceof net.minecraft.world.entity.player.Player)) entities++;
                t.log(blockEntities + " block entities, " + entities + " entities"); t.check(blockEntities < 12 && entities < 16, "a light build");
                t.check(l.getEntitiesOfClass(Mob.class, d.bounds()).size() == 3, "three calm animals");
                Vec3 p = d.markers().get("practice").pos(); BlockPos from = BlockPos.containing(d.markers().get("practice_from").pos()), to = BlockPos.containing(d.markers().get("practice_to").pos()); boolean furnace = false;
                for (BlockPos q : BlockPos.betweenClosed(from, to)) if (l.getBlockState(q).is(Blocks.FURNACE)) furnace = Services.maps.copyable(l, q);
                t.check(furnace, "the furnace on the mat can be copied"); t.check(!Services.maps.copyable(l, BlockPos.containing(d.markers().get("panel").pos()).below()), "the red button cannot"); t.check(p.y == Math.floor(p.y), "mat is level");
            });
        });
        DevMod.add("lobby/walk", t -> {
            MapService.Desk d = desk(t);
            for (double[] size : new double[][]{{.6, 1.8}, {.3, .9}}) t.run(() -> flood(t, d, size[0], size[1]));
            Bot a = t.bot("Edda"), b = t.bot("Rim"); double y = d.markers().get("trial_taunts").pos().y; Vec3 corner = d.spawn().pos(), east = d.markers().get("page_prev").pos();
            t.run(() -> { tp(a, d, corner.add(0, 0, 3)); a.walk = new Vec3(0, 0, .25); tp(b, d, new Vec3(east.x - .5, y, east.z - 6)); b.walk = new Vec3(.25, 0, 0); });
            for (int i = 0; i < 30; i++) { t.ticks(3); t.run(() -> { a.player.setDeltaMovement(0, .42, 0); a.player.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(0, 1.2, .3)); b.player.move(net.minecraft.world.entity.MoverType.SELF, new Vec3(.3, 1.2, 0)); }); }
            t.run(() -> { t.check(a.player.getY() > y - .1 && b.player.getY() > y - .1, "jumping at the edges for 90 ticks stays on the desk: " + a.player.position() + " " + b.player.position()); a.walk = b.walk = Vec3.ZERO; tp(a, d, new Vec3(d.bounds().maxX - 12, d.bounds().minY + 1, d.bounds().maxZ - 8)); });
            t.ticks(8); t.check(t.get(() -> a.player.position().distanceTo(d.spawn().pos()) < 1.5), "whoever reaches the floor is lifted back");
        });
        DevMod.add("lobby/exhibit", t -> {
            MapService.Desk d = desk(t); Bot a = t.bot("Ivo"); t.run(() -> { tp(a, d, d.spawn().pos()); a.clearInbox(); Lobby.INSTANCE.sync(a.player); });
            t.check(t.get(() -> a.last(LobbyNet.Layout.class)) != null && t.get(() -> a.last(LobbyNet.Layout.class)).marks().keySet().containsAll(MARKS), "the client learns the places");
            List<Snapshot> first = List.of(snap("Ada", furnace(), art(1, 64)), snap("Ben", new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(EntityType.COW), new CompoundTag()), art(2, 200)), snap("Cy", Appearance.HUMANOID, new Painting()));
            int s0 = t.get(() -> Lobby.INSTANCE.gallery().serial);
            t.run(() -> Services.lobby.exhibit(first)); t.until(100, "exhibition is up", () -> Lobby.INSTANCE.gallery().serial == s0 + 1);
            // the live painting may go on changing, the exhibited copy must not
            t.ticks(20); same(t, a, first);
            Bot late = t.bot("Lou"); t.run(() -> { tp(late, d, d.spawn().pos()); late.clearInbox(); Lobby.INSTANCE.sync(late.player); }); t.ticks(20); same(t, late, first);
            t.run(() -> Services.lobby.exhibit(List.of())); t.ticks(20); t.check(t.get(() -> Lobby.INSTANCE.gallery().works.size()) == 3 && t.get(() -> Lobby.INSTANCE.gallery().serial) == s0 + 1, "an empty result replaces nothing");
            java.io.File file = t.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data/paintedprophunt_gallery.dat").toFile();
            t.run(() -> t.server.overworld().getDataStorage().save()); t.until(100, "the gallery file", () -> file.length() > 1000);
            List<Snapshot> second = List.of(snap("Dot", new Appearance(Appearance.Kind.BLOCK, List.of(new Appearance.Part(BlockPos.ZERO, Blocks.OAK_PLANKS.defaultBlockState(), new CompoundTag())), Optional.empty(), new CompoundTag()), art(7, 64)));
            t.run(() -> { Services.lobby.exhibit(first); Services.lobby.exhibit(second); }); t.until(100, "newer match", () -> Lobby.INSTANCE.gallery().works.size() == 1); t.ticks(20);
            t.check(t.get(() -> Lobby.INSTANCE.gallery().works.getFirst().name()).equals("Dot"), "of two quick results the later one stays"); same(t, a, second); same(t, late, second);
        });
        DevMod.add("lobby/pages", t -> {
            MapService.Desk d = desk(t); Bot a = t.bot("Pia"), far = t.bot("Fay"); List<Snapshot> many = new ArrayList<>(); for (int i = 0; i < 30; i++) many.add(snap("P" + i, furnace(), art(i, 16)));
            int s0 = t.get(() -> Lobby.INSTANCE.gallery().serial); t.run(() -> { tp(a, d, d.markers().get("page_next").pos().add(0, -2, -2)); tp(far, d, d.spawn().pos()); Lobby.INSTANCE.sync(a.player); Lobby.INSTANCE.sync(far.player); Services.lobby.exhibit(many); });
            t.until(100, "thirty works", () -> Lobby.INSTANCE.gallery().serial == s0 + 1); t.ticks(30);
            t.check(t.get(() -> a.received(LobbyNet.Entry.class).stream().filter(e -> e.serial() == s0 + 1).count()) == 30, "all works arrive");
            t.run(() -> far.send(new LobbyNet.Turn(s0 + 1, true))); t.ticks(8); t.check(page(t) == 0, "nobody turns pages from afar");
            t.run(() -> a.send(new LobbyNet.Turn(s0, true))); t.ticks(8); t.check(page(t) == 0, "an old exhibition's button is dead");
            for (int want : new int[]{1, 2, 0}) { t.run(() -> a.send(new LobbyNet.Turn(s0 + 1, true))); t.ticks(8); t.check(page(t) == want, "page " + want + " but is " + page(t)); }
            t.run(() -> { a.send(new LobbyNet.Turn(s0 + 1, false)); a.send(new LobbyNet.Turn(s0 + 1, false)); }); t.ticks(8); t.check(page(t) == 2, "a double click turns once");
            t.check(t.get(() -> far.last(LobbyNet.Show.class)).page() == 2, "everybody sees the page");
        });
        DevMod.add("lobby/match", t -> {
            if (t.get(() -> t.server.getCommands().getDispatcher().getRoot().getChild("paint")) == null) throw new DevMod.Skip("no game module");
            MapService.Desk d = desk(t); List<Bot> all = List.of(t.bot("Ada"), t.bot("Ben"), t.bot("Cid"));
            try {
                paint(t, "lobby"); t.until(100, "everybody on the desk", () -> all.stream().allMatch(b -> b.player.level() == d.level() && b.player.position().distanceTo(d.spawn().pos()) < 4));
                t.check(t.get(() -> all.get(0).last(LobbyNet.Layout.class)) != null && t.get(() -> all.get(0).last(LobbyNet.Show.class)) != null, "arriving players get the desk's places and the exhibition");
                int s0 = t.get(() -> Lobby.INSTANCE.gallery().serial); all.forEach(b -> t.run(b::clearInbox));
                hunt(t); paint(t, "stop"); t.until(200, "lobby", () -> Services.game.phase() == Phase.LOBBY); t.ticks(20); t.check(t.get(() -> Lobby.INSTANCE.gallery().serial) == s0, "a stopped match changes nothing");
                hunt(t); paint(t, "skip"); t.until(200, "results", () -> Services.game.phase() == Phase.RESULTS); paint(t, "skip"); t.until(200, "lobby again", () -> Services.game.phase() == Phase.LOBBY);
                t.until(100, "new exhibition", () -> Lobby.INSTANCE.gallery().serial == s0 + 1); t.ticks(20);
                t.run(() -> { var w = Lobby.INSTANCE.gallery().works; t.check(w.size() == 2 && w.stream().allMatch(x -> x.survivor() && x.look().kind() == Appearance.Kind.HUMANOID), "both hiders of the completed match: " + w.size()); t.check(all.get(1).received(LobbyNet.Entry.class).stream().filter(e -> e.serial() == s0 + 1).count() == 2, "and everybody receives them"); });
            } finally { paint(t, "stop"); t.ticks(10); paint(t, "close"); }
        });
        // Two runs: tools/server.sh lobbykeep/write, then KEEP=1 tools/server.sh lobbykeep/read
        DevMod.addManual("lobbykeep/write", t -> { desk(t); t.run(() -> Services.lobby.exhibit(kept())); /* the server stops at once: packing must be finished by the shutdown */ });
        DevMod.addManual("lobbykeep/read", t -> { MapService.Desk d = desk(t); Bot a = t.bot("Ivo"); t.run(() -> { tp(a, d, d.spawn().pos()); a.clearInbox(); Lobby.INSTANCE.sync(a.player); }); t.ticks(40); same(t, a, kept()); });
    }

    private static void paint(TestCtx t, String cmd) { t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack().withSuppressedOutput(), "paint " + cmd)); }
    private static void hunt(TestCtx t) throws InterruptedException {
        paint(t, "start"); t.until(600, "preparation", () -> Services.game.phase() == Phase.PREPARE); paint(t, "skip"); t.until(200, "release", () -> Services.game.phase() != Phase.PREPARE);
        t.until(200, "hunt", () -> Services.game.phase() == Phase.HUNT);
    }
    private static List<Snapshot> kept() { return List.of(snap("Ada", furnace(), art(1, 64)), snap("Ben", new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(EntityType.COW), new CompoundTag()), art(2, 200)), snap("Cy", Appearance.HUMANOID, new Painting())); }
    private static int page(TestCtx t) { return t.get(() -> Lobby.INSTANCE.gallery().page); }
    private static MapService.Desk desk(TestCtx t) { MapService.Desk d = t.get(() -> Services.maps.desk()); t.check(d != null, "desk loads"); return d; }
    private static void tp(Bot b, MapService.Desk d, Vec3 p) { b.player.teleportTo(d.level(), p.x, p.y, p.z, 0, 0); }

    private static Appearance furnace() {
        BlockState s = Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.LIT, true).setValue(FurnaceBlock.FACING, Direction.EAST);
        return Appearance.block(s).withTurn(Appearance.block(s).parts(), 1, 90);
    }
    private static Snapshot snap(String name, Appearance a, Painting p) { return new Snapshot(UUID.nameUUIDFromBytes(name.getBytes()), name, a, p, 30, 5000, 812.5, name.equals("Ada")); }
    /** Noise does not compress, so a 200 pixel face needs several packets. */
    private static Painting art(int seed, int side) {
        Painting p = new Painting(); RandomSource r = RandomSource.create(seed); Canvas c = p.open(5, side, side), one = p.open(9, 64, 64);
        for (int i = 0; i < c.px.length; i++) if (i % 5 != 0) c.px[i] = 0xFF000000 | r.nextInt(0x1000000);
        Arrays.fill(one.px, 0xFF102030 + seed); p.revision = 40 + seed; return p;
    }

    /** What the bot received adds up to exactly these snapshots. */
    private static void same(TestCtx t, Bot b, List<Snapshot> want) {
        t.run(() -> {
            LobbyNet.Show s = b.last(LobbyNet.Show.class); t.check(s != null && s.works() == want.size(), "announced"); int slices = 0;
            for (int i = 0; i < want.size(); i++) {
                int at = i; Snapshot w = want.get(i); LobbyNet.Entry e = b.received(LobbyNet.Entry.class).stream().filter(x -> x.serial() == s.serial() && x.index() == at).reduce((x, y) -> y).orElse(null);
                t.check(e != null && e.name().equals(w.name()) && e.look().equals(w.appearance()) && e.survived() == w.survivedTicks() && e.view() == w.viewTicks() && e.survivor() == w.survivor() && e.player().equals(w.player()), "work " + i + " is " + e);
                byte[] raw = new byte[e.bytes()]; int got = 0;
                for (LobbyNet.Paint p : b.received(LobbyNet.Paint.class)) if (p.serial() == s.serial() && p.index() == i) { t.check(p.offset() == got || p.offset() == 0, "slices in order"); System.arraycopy(p.data(), 0, raw, p.offset(), p.data().length); got = p.offset() + p.data().length; slices++; }
                t.check(got == raw.length, "complete"); Painting p = PaintCodec.decode(raw);
                t.check(p.revision == w.painting().revision && p.surfaces().equals(w.painting().surfaces()), "same faces");
                w.painting().faces().forEach((k, c) -> t.check(Arrays.equals(c.px, p.get(k).px), "same pixels"));
            }
            if (want.size() == 3) t.check(slices > 4, "a large painting is split, " + slices);
        });
    }

    /** Everywhere a body of this size gets by walking, jumping one block and dropping, on the real collision shapes. Never off the desk, always bright, and panel, mat, bell and pots are among the places. */
    private static void flood(TestCtx t, MapService.Desk d, double w, double h) {
        ServerLevel l = d.level(); double top = d.markers().get("practice").pos().y; Map<Long, Double> seen = new HashMap<>(); ArrayDeque<double[]> todo = new ArrayDeque<>(); Vec3 s = d.spawn().pos();
        todo.add(new double[]{Math.floor(s.x), s.y, Math.floor(s.z)}); int dark = 15; double high = 0;
        while (!todo.isEmpty()) {
            double[] n = todo.poll(); int x = (int) n[0], z = (int) n[2]; double y = n[1];
            for (int k = 0; k < 4; k++) {
                Direction dir = Direction.from2DDataValue(k); int nx = x + dir.getStepX(), nz = z + dir.getStepZ(); Double f = null; boolean open = false;
                for (int by = (int) Math.floor(y + 1.25); by >= top - 3 && f == null; by--) {
                    BlockPos p = new BlockPos(nx, by, nz); VoxelShape c = l.getBlockState(p).getCollisionShape(l, p); double to = c.isEmpty() ? by : by + c.max(Direction.Axis.Y);
                    if (!c.isEmpty() && to > y + 1.25) { open = false; continue; }
                    if (!free(l, nx, to, nz, w, h)) { if (open) break; continue; }
                    open = true;
                    if (!c.isEmpty()) f = to;
                }
                // tops of meshes: pencils, note, button
                for (AABB q : Services.maps.solids(l, new AABB(nx + .5 - w / 2, top - .5, nz + .5 - w / 2, nx + .5 + w / 2, y + 1.25, nz + .5 + w / 2))) if (q.maxY <= y + 1.25 && (f == null || q.maxY > f) && free(l, nx, q.maxY, nz, w, h)) f = q.maxY;
                if (f == null) { t.check(!open || !free(l, nx, y, nz, w, h), "a fall at " + nx + " " + nz + " from " + x + " " + y + " " + z); continue; }
                if (!free(l, x, Math.max(y, f), z, w, h) || !free(l, nx, Math.max(y, f), nz, w, h)) continue;
                long key = BlockPos.asLong(nx, (int) Math.round(f * 4), nz);
                if (seen.putIfAbsent(key, f) != null) continue;
                t.check(f >= top - 1.01, "below the desk at " + nx + " " + f + " " + nz); high = Math.max(high, f);
                dark = Math.min(dark, l.getMaxLocalRawBrightness(BlockPos.containing(nx, f + .5, nz), 0)); todo.add(new double[]{nx, f, nz});
            }
        }
        t.log("body " + w + ": " + seen.size() + " places, highest " + (high - top) + " above the desk, darkest " + dark);
        t.check(seen.size() > 1500 && dark >= 7 && high < top + 6, "large, bright and bounded");
        for (String m : new String[]{"panel", "practice", "trial_taunts", "page_next", "page_prev", "exhibit_0", "exhibit_11", "map_display", "settings_board"}) {
            Vec3 p = d.markers().get(m).pos(); double best = 99; for (long k : seen.keySet()) best = Math.min(best, Math.hypot(BlockPos.getX(k) + .5 - p.x, BlockPos.getZ(k) + .5 - p.z)); t.check(best <= 4, "way to " + m + ": " + best);
        }
    }
    private static boolean free(ServerLevel l, int x, double y, int z, double w, double h) { return l.noCollision(new AABB(x + .5 - w / 2, y + .001, z + .5 - w / 2, x + .5 + w / 2, y + h, z + .5 + w / 2)); }
}
