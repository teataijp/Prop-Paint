package com.paintedprophunt.dev;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.GameService;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.map.MapNet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

public final class MapTests {
    static final String ID = "paintedprophunt:test_arena";
    /** Author coordinates of the test arena to world coordinates. */
    static final BlockPos AT = new BlockPos(0, 80, 0);

    public static void register() {
        DevMod.add("map/bundled", t -> {
            MapService.Info i = t.get(() -> Services.maps.info(ID));
            t.check(i != null && i.problem() == null, "test arena is playable: " + (i == null ? "absent" : i.problem()));
            t.check(i.preview().length > 10_000 && i.preview().length <= 512 << 10, "preview " + i.preview().length);
            t.check(t.get(() -> reason(t, "nobody:nothing")).contains("no map"), "unknown map is refused with a reason");
        });
        DevMod.add("map/prepare", t -> {
            Bot b = t.bot("Mia"); long[] worst = {0, 0};
            MapService.Arena a = prepare(t, ID, worst);
            t.log("slowest server tick while preparing " + worst[0] / 1_000_000 + " ms, " + worst[1] + " ticks");
            t.check(worst[1] > 2 && worst[0] < 400_000_000L, "spread over several ticks, none long: " + worst[0] / 1_000_000 + " ms in " + worst[1] + " ticks");
            t.run(() -> {
                t.check(a.hiders().size() >= 11 && a.seekers().size() == 6 && a.conversions().size() == 5, "spawns");
                t.check(a.waiting().contains(a.seekers().get(0).pos()) && !a.waiting().contains(a.hiders().get(0).pos()), "waiting room holds the seekers only");
                for (MapService.Spot s : a.seekers()) t.check(a.level().noCollision(new AABB(s.pos().x - .45, s.pos().y + .01, s.pos().z - .45, s.pos().x + .45, s.pos().y + 2.7, s.pos().z + .45)), "seeker fits at " + s.pos());
                tp(b, a.level(), a.hiders().get(0).pos());
            });
            t.ticks(120);
            t.run(() -> {
                ServerLevel l = a.level();
                t.check(at(l, 10, 5, 6).is(Blocks.FURNACE) && at(l, 10, 5, 6).getValue(AbstractFurnaceBlock.LIT), "furnace stays lit");
                t.check(at(l, 18, 8, 11).getValue(LanternBlock.HANGING), "hanging lantern"); t.check(at(l, 21, 4, 12).getValue(TrapDoorBlock.OPEN), "open trapdoor");
                t.check(Services.maps.copyable(l, AT.offset(26, 6, 13)) && at(l, 26, 6, 13).is(Blocks.LANTERN), "placed lantern can be copied");
                t.check(Services.maps.copyable(l, AT.offset(26, 6, 15)) && !Services.maps.copyable(l, AT.offset(26, 6, 14)), "planks can, the air holding the loose lantern cannot");
                List<ItemEntity> items = l.getEntitiesOfClass(ItemEntity.class, a.play()); List<ItemFrame> frames = l.getEntitiesOfClass(ItemFrame.class, a.play());
                t.check(items.size() == 1 && items.get(0).getItem().is(Items.LANTERN) && items.get(0).position().distanceTo(new Vec3(26.5, 86, 14.5)) < 0.1, "one loose lantern in place"); t.check(frames.size() == 2 && frames.stream().allMatch(f -> !f.getItem().isEmpty()), "two filled frames");
                t.check(at(l, 3, 12, 20).is(Blocks.BARRIER) && !Services.maps.copyable(l, AT.offset(3, 12, 20)), "invisible limit above the wall");
                List<Mob> mobs = l.getEntitiesOfClass(Mob.class, a.play()); t.check(mobs.size() == 4 && mobs.stream().allMatch(Entity::isInvulnerable), "four mobs");
                b.player.connection.teleport(a.safe().pos().x, a.safe().pos().y, a.safe().pos().z, 0, 0);
            });
            Vec3 cow = t.get(() -> cow(a).position()); double moved = 0;
            for (int i = 0; i < 24; i++) { t.ticks(20); Vec3 p = t.get(() -> cow(a).position()); moved = Math.max(moved, p.distanceTo(cow)); t.check(p.x >= 5.5 && p.x <= 10.5 && p.z >= 19.5 && p.z <= 25.5, "cow stays in the pen: " + p); }
            t.check(moved > 1.2, "the cow walks about: " + moved);
            t.run(() -> t.check(at(a.level(), 20, 4, 35).isAir() != at(a.level(), 20, 7, 35).isAir() || !a.level().getEntitiesOfClass(Display.BlockDisplay.class, a.play()).isEmpty(), "hoist is up, down or moving"));
            t.run(Services.maps::discard);
        });
        DevMod.add("map/doors", t -> {
            Bot b = t.bot("Dora"); MapService.Arena a = prepare(t, ID, new long[2]); BlockPos door = AT.offset(36, 4, 14);
            t.run(() -> { tp(b, a.level(), a.seekers().get(0).pos()); b.walk = new Vec3(0, 0, 0.2); });
            t.ticks(60);
            t.check(t.get(() -> b.player.getZ()) < 14, "a seeker cannot walk out before release");
            t.check(t.get(() -> Services.maps.copyable(a.level(), door)), "closed door is part of the build");
            t.run(Services.maps::openDoors); t.ticks(6);
            t.run(() -> { t.check(a.level().getEntitiesOfClass(Display.BlockDisplay.class, a.waiting().inflate(2)).size() == 28, "door is drawn moving"); t.check(a.level().getBlockState(door).is(Blocks.BARRIER) && b.player.getZ() < 14, "still solid at the start"); });
            t.ticks(60);
            t.run(() -> {
                for (BlockPos p : BlockPos.betweenClosed(AT.offset(33, 4, 14), AT.offset(39, 7, 14))) t.check(a.level().getBlockState(p).isAir(), "opening is clear at " + p);
                t.check(a.level().getEntitiesOfClass(Display.BlockDisplay.class, a.waiting().inflate(2)).isEmpty(), "no display left"); t.check(b.player.getZ() > 15, "the seeker walked out");
            });
            t.run(Services.maps::discard);
        });
        DevMod.add("map/isolation", t -> {
            MapService.Arena a = prepare(t, ID, new long[2]); List<String> one = t.get(() -> picture(a));
            t.run(Services.maps::discard); long[] w = {0, 0}; prepare(t, ID, w); t.log("second instance: slowest tick " + w[0] / 1_000_000 + " ms, " + w[1] + " ticks");
            t.run(() -> {
                ServerLevel l = a.level();
                l.setBlockAndUpdate(AT.offset(10, 5, 6), Blocks.GOLD_BLOCK.defaultBlockState()); l.setBlockAndUpdate(AT.offset(19, 30, 22), Blocks.TNT.defaultBlockState()); l.removeBlock(AT.offset(18, 9, 11), false);
                t.check(at(l, 18, 8, 11).is(Blocks.LANTERN), "removing a beam does not drop the lantern below it");
                l.setBlockAndUpdate(AT.offset(20, 5, 9), Blocks.REDSTONE_BLOCK.defaultBlockState()); l.setBlockAndUpdate(AT.offset(20, 9, 22), Blocks.SAND.defaultBlockState());
                net.minecraft.world.entity.EntityType.PIG.spawn(l, AT.offset(20, 5, 22), net.minecraft.world.entity.MobSpawnType.COMMAND); cow(a).discard(); Services.maps.openDoors();
                t.check(!l.addFreshEntity(new ItemEntity(l, 20, 90, 22, new ItemStack(Items.DIRT))), "loose items never appear");
                t.check(!Services.maps.reload().isEmpty(), "no reload while an arena stands");
            });
            t.ticks(20); t.check(t.get(() -> at(a.level(), 20, 9, 22).is(Blocks.SAND)), "sand does not fall");
            t.run(() -> { Services.maps.discard(); Services.maps.discard(); });
            t.check(t.get(() -> Services.maps.arena() == null), "no arena after discard");
            MapService.Arena b = prepare(t, ID, new long[2]); List<String> two = t.get(() -> picture(b));
            for (int i = 0; i < Math.min(one.size(), two.size()); i++) t.check(one.get(i).equals(two.get(i)), "identical: " + one.get(i) + " / " + two.get(i));
            t.check(one.size() == two.size() && one.size() > 5000, "same amount, " + one.size() + " / " + two.size());
            t.run(Services.maps::discard);
            t.until(200, "arena empties", () -> { int n = 0; for (Entity e : a.level().getAllEntities()) if (!(e instanceof ServerPlayer)) n++; return n == 0 && a.level().getChunkSource().getChunkNow(1, 1) == null; });
            // twice in a row, and replaced half way
            AtomicReference<String> first = new AtomicReference<>(); t.run(() -> Services.maps.prepare(ID, (x, why) -> first.set(why))); t.ticks(2);
            MapService.Arena c = prepare(t, ID, new long[2]); t.check(first.get() != null, "a replaced preparation reports it"); t.check(t.get(() -> picture(c)).equals(one), "and the next instance is complete");
            t.run(Services.maps::discard); t.ticks(40);
            t.run(() -> { ((ServerLevel) a.level()).save(null, true, false); Path r = t.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("dimensions/paintedprophunt/arena/region"); try { t.check(!Files.exists(r) || dirSize(r) == 0, "nothing of the arena is written to disk"); } catch (java.io.IOException e) { throw new AssertionError(e); } });
        });
        DevMod.add("map/rules", t -> {
            Bot b = t.bot("Rosa"); MapService.Arena a = prepare(t, ID, new long[2]);
            t.run(() -> { t.server.overworld().setDayTime(18000); b.clearInbox(); tp(b, a.level(), a.hiders().get(0).pos()); });
            t.ticks(30);
            t.run(() -> {
                ServerLevel l = a.level();
                var n = b.last(net.neoforged.neoforge.network.payload.ClientboundCustomSetTimePayload.class); ClientboundSetTimePacket p = n != null ? new ClientboundSetTimePacket(n.gameTime(), n.dayTime(), n.gameRule()) : b.last(ClientboundSetTimePacket.class); t.check(l.getDayTime() == 3200 && l.isDay() && !t.server.overworld().isDay(), "own hour, server side");
                t.check(p != null && Math.abs(p.getDayTime()) == 3200 && p.getDayTime() < 0, "client is told the fixed hour and not to advance it: " + (p == null ? "none" : p.getDayTime()));
                t.check(!l.getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING) && t.server.overworld().getGameRules().getBoolean(GameRules.RULE_DOMOBSPAWNING), "rules only in the game levels");
                t.check(!b.player.hurt(l.damageSources().fall(), 5) && !b.player.hurt(l.damageSources().fellOutOfWorld(), 5), "no damage");
                b.player.getInventory().setItem(0, new ItemStack(Items.APPLE)); b.player.drop(true); t.check(b.player.getInventory().countItem(Items.APPLE) == 1, "items cannot be thrown away");
                b.player.causeFoodExhaustion(30); BlockPos pad = AT.offset(19, 4, 23); l.setBlockAndUpdate(pad, Blocks.STONE_PRESSURE_PLATE.defaultBlockState()); tp(b, l, Vec3.atBottomCenterOf(pad)); b.walk = new Vec3(0.001, 0, 0);
            });
            t.ticks(20);
            t.run(() -> { t.check(b.player.getFoodData().getFoodLevel() == 20, "no hunger"); t.check(!at(a.level(), 19, 4, 23).getValue(net.minecraft.world.level.block.PressurePlateBlock.POWERED), "plates are not pressed"); Services.maps.discard(); t.server.overworld().setDayTime(1000); });
        });
        DevMod.add("map/limits", t -> {
            Bot h = t.bot("Hana"), s = t.bot("Sid"), g = t.bot("Gus"); MapService.Arena a = prepare(t, ID, new long[2]); GameService real = Services.game;
            Person ph = new Person(h, Role.HIDER, true), ps = new Person(s, Role.SEEKER, true), pg = new Person(g, Role.SPECTATOR, false);
            t.run(() -> { Services.game = new GameService() { @Override public Collection<Participant> all() { return List.of(ph, ps, pg); } @Override public Phase phase() { return Phase.PREPARE; } };
                tp(h, a.level(), a.hiders().get(0).pos()); tp(s, a.level(), a.seekers().get(0).pos()); g.player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR); tp(g, a.level(), a.safe().pos()); });
            try {
                t.ticks(10);
                t.run(() -> { t.check(h.player.position().distanceTo(a.hiders().get(0).pos()) < 0.6, "hider undisturbed"); h.player.setPos(-20, 90, 5); s.player.setPos(36.5, 84, 20); g.player.setPos(300, 90, 0); }); t.ticks(3);
                t.run(() -> { t.check(h.player.position().distanceTo(a.hiders().get(0).pos()) < 1, "back to the last footing: " + h.player.position()); t.check(a.waiting().contains(s.player.position()), "seeker is back in the waiting room"); t.check(a.spectate().contains(g.player.position()), "spectator stays in range"); h.player.setPos(36, 84.1, 9); }); t.ticks(3);
                t.run(() -> { t.check(!a.waiting().contains(h.player.position()), "hider cannot be in the waiting room"); Services.maps.openDoors(); s.player.setPos(36.5, 84, 20); h.player.setPos(36, 94, 9); }); t.ticks(6);
                t.run(() -> { t.check(s.player.getZ() > 19, "after release the seeker may leave"); t.check(h.player.getY() < 90 || h.player.getZ() > 14, "protected garage roof"); });
            } finally { t.run(() -> { Services.game = real; Services.maps.discard(); }); }
        });
        DevMod.add("map/desk", t -> {
            Bot b = t.bot("Dee"); MapService.Desk d = t.get(() -> Services.maps.desk()); t.check(d != null, "desk loads");
            t.run(() -> {
                for (String m : List.of("spawn", "panel", "practice", "trial_taunts", "map_display", "settings_board", "exhibit_0", "exhibit_11")) t.check(d.markers().containsKey(m) && d.bounds().contains(d.markers().get(m).pos()), "marker " + m);
                t.check(d.level().dimension().location().equals(PaintedPropHunt.id("desk")) && Services.maps.isGameLevel(d.level()) && !Services.maps.isGameLevel(t.server.overworld()), "its own level");
                tp(b, d.level(), d.spawn().pos());
            });
            t.ticks(40);
            t.run(() -> { t.check(b.player.position().distanceTo(d.spawn().pos()) < 0.7, "spawn has a floor: " + b.player.position()); b.player.setPos(500, 20, 0); }); t.ticks(3);
            t.run(() -> t.check(b.player.position().distanceTo(d.spawn().pos()) < 1, "falling off returns to the spawn"));
            t.run(() -> { int can = 0, not = 0; for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(d.bounds().minX, d.bounds().minY, d.bounds().minZ), BlockPos.containing(d.bounds().maxX, d.bounds().maxY, d.bounds().maxZ))) if (!d.level().getBlockState(p).isAir()) { if (Services.maps.copyable(d.level(), p)) can++; else not++; } t.check(can > 5 && not > 100, "only the practice samples can be copied: " + can + " / " + not); });
        });
        DevMod.add("map/sync", t -> {
            Bot b = t.bot("Cleo"); t.run(() -> Services.maps.sync(b.player)); t.ticks(40);
            t.run(() -> { MapNet.Catalogue c = b.last(MapNet.Catalogue.class); if (c == null) throw new DevMod.Skip("bots negotiate no channels");
                int i = c.cards().stream().map(MapNet.Card::id).toList().indexOf(ID); t.check(i >= 0, "listed"); int n = b.received(MapNet.Preview.class).stream().filter(p -> p.card() == i && p.version() == c.version()).mapToInt(p -> p.data().length).sum(); t.check(n == c.cards().get(i).previewBytes(), "whole preview " + n); });
        });
        DevMod.add("map/external", MapTests::external);
        DevMod.addManual("mappreset/world", t -> {
            t.check(t.get(() -> Services.maps.isPresetWorld(t.server)), "preset world is recognised");
            Bot b = t.bot("Void"); t.ticks(40); t.check(t.get(() -> b.player.getY() > 60 || Services.maps.isGameLevel(b.player.level())), "nobody falls"); t.check(t.get(() -> Services.maps.desk()) != null, "desk stands");
        });
    }

    private static void external(TestCtx t) throws Exception {
        Path root = t.server.getServerDirectory().resolve("paintedprophunt/maps"); wipe(root); Files.createDirectories(root);
        String json = t.get(() -> new String(res(t, "map.json"), StandardCharsets.UTF_8)); byte[] nbt = t.get(() -> res(t, "pieces/part_0_0.nbt")), png = t.get(() -> res(t, "preview.png"));
        pack(root, "good", json.replace(ID, "someone:yard").replace("\"Test Arena\"", "\"Yard\""), nbt, png);
        bad(root, "version", json, nbt, png, o -> o.addProperty("format", 9));
        bad(root, "missing", json, nbt, png, o -> o.getAsJsonArray("pieces").get(0).getAsJsonObject().addProperty("file", "pieces/nowhere.nbt"));
        bad(root, "escape", json, nbt, png, o -> o.getAsJsonArray("pieces").get(0).getAsJsonObject().addProperty("file", "../../server.nbt"));
        bad(root, "inside", json, nbt, png, o -> pos(o, "hiders", 10.5, 5, 6.5));
        bad(root, "outside", json, nbt, png, o -> pos(o, "hiders", 90, 5, 6));
        bad(root, "tight", json, nbt, png, o -> pos(o, "conversions", 11.5, 5, 13.5));
        bad(root, "huge", json, nbt, png, o -> o.getAsJsonObject("bounds").add("to", arr(4000, 20, 40)));
        bad(root, "typo", json, nbt, png, o -> o.add("spawnz", new JsonObject()));
        bad(root, "nodoor", json, nbt, png, o -> o.add("doors", new JsonArray()));
        bad(root, "hole", json, change(nbt, 31, 5, 9, "minecraft:air"), png, o -> {});
        bad(root, "window", json, change(nbt, 31, 5, 9, "minecraft:glass"), png, o -> {});
        bad(root, "command", json, change(nbt, 20, 3, 25, "minecraft:command_block"), png, o -> {});
        bad(root, "modded", json, change(nbt, 20, 3, 25, "othermod:thing"), png, o -> {});
        bad(root, "garbage", json, new byte[]{1, 2, 3, 4, 5}, png, o -> {});
        bad(root, "cut", json, java.util.Arrays.copyOf(nbt, nbt.length / 2), png, o -> {});
        bad(root, "picture", json, nbt, new byte[100], o -> {});
        bad(root, "nopicture", json, nbt, png, o -> o.remove("preview"));
        bad(root, "dragon", json, nbt, png, o -> o.getAsJsonObject("dressing").getAsJsonArray("mobs").get(0).getAsJsonObject().addProperty("type", "minecraft:ender_dragon"));
        Path broken = root.resolve("broken"); Files.createDirectories(broken); Files.writeString(broken.resolve("map.json"), "{ \"format\": 1, ");
        Files.createDirectories(root.resolve("empty"));
        pack(root, "twin", json.replace(ID, "someone:yard"), nbt, png);
        pack(root, "link", json.replace(ID, "test:link"), nbt, png); Files.delete(root.resolve("link/pieces/part_0_0.nbt")); Files.createSymbolicLink(root.resolve("link/pieces/part_0_0.nbt"), root.resolve("good/pieces/part_0_0.nbt").toAbsolutePath());
        try {
            List<String> all = t.get(() -> Services.maps.reload()); for (String s : all) t.log(s);
            Map<String, String> want = Map.ofEntries(Map.entry("version", "format 9"), Map.entry("missing", "missing piece"), Map.entry("escape", "not allowed"), Map.entry("inside", "is inside a block"), Map.entry("outside", "outside the play area"), Map.entry("tight", "inside a block"), Map.entry("huge", "too large"), Map.entry("typo", "spawnz is not a known field"),
                    Map.entry("nopicture", "preview is missing"), Map.entry("nodoor", "doors is empty"), Map.entry("hole", "not closed"), Map.entry("window", "view into the play area"), Map.entry("command", "not allowed in a map"), Map.entry("modded", "unknown blocks: othermod:thing"), Map.entry("garbage", "cannot be read"), Map.entry("cut", "cannot be read"), Map.entry("picture", "not a PNG"), Map.entry("dragon", "cannot be used"),
                    Map.entry("broken", "not valid JSON"), Map.entry("empty", "map.json is missing"), Map.entry("twin", "already used"), Map.entry("link", "link that leaves"));
            want.forEach((k, v) -> t.check(all.stream().anyMatch(s -> s.startsWith("folder " + k + ":") && s.contains(v)), k + " is reported with \"" + v + "\""));
            t.check(all.size() == want.size(), "one sentence each, nothing else: " + all.size());
            t.run(() -> { t.check(Services.maps.info(ID).problem() == null, "bundled map unaffected"); t.check(Services.maps.info("someone:yard").problem() == null, "good external map is playable"); t.check(Services.maps.info("test:hole").problem() != null, "broken map is listed with its problem"); t.check(reason(t, "test:hole").contains("not closed"), "and cannot be prepared"); });
            MapService.Arena a = prepare(t, "someone:yard", new long[2]); t.check(a.info().name().equals("Yard"), "external map loads"); t.run(Services.maps::discard); t.until(200, "gone", () -> Services.maps.reload().size() == want.size());
        } finally { wipe(root); t.run(Services.maps::reload); }
    }

    private interface Edit { void on(JsonObject o); }
    private static void bad(Path root, String name, String json, byte[] nbt, byte[] png, Edit e) throws Exception { JsonObject o = JsonParser.parseString(json).getAsJsonObject(); o.addProperty("id", "test:" + name); e.on(o); pack(root, name, o.toString(), nbt, png); }
    private static void pack(Path root, String name, String json, byte[] nbt, byte[] png) throws Exception { Path d = root.resolve(name); Files.createDirectories(d.resolve("pieces")); Files.writeString(d.resolve("map.json"), json); Files.write(d.resolve("pieces/part_0_0.nbt"), nbt); Files.write(d.resolve("preview.png"), png); }
    private static JsonArray arr(double... v) { JsonArray a = new JsonArray(); for (double d : v) a.add(d); return a; }
    private static void pos(JsonObject o, String list, double x, double y, double z) { o.getAsJsonObject("spawns").getAsJsonArray(list).get(0).getAsJsonObject().add("pos", arr(x, y, z)); }
    private static byte[] res(TestCtx t, String path) throws Exception { try (InputStream in = t.server.getResourceManager().open(ResourceLocation.fromNamespaceAndPath("paintedprophunt", "paintedprophunt_maps/test_arena/" + path))) { return in.readAllBytes(); } }
    private static byte[] change(byte[] nbt, int x, int y, int z, String block) throws Exception {
        CompoundTag c = NbtIo.readCompressed(new ByteArrayInputStream(nbt), NbtAccounter.unlimitedHeap()); ListTag pal = c.getList("palette", Tag.TAG_COMPOUND), bl = c.getList("blocks", Tag.TAG_COMPOUND); CompoundTag s = new CompoundTag(); s.putString("Name", block); pal.add(s); boolean hit = false;
        for (int i = 0; i < bl.size(); i++) { ListTag p = bl.getCompound(i).getList("pos", Tag.TAG_INT); if (p.getInt(0) == x && p.getInt(1) == y && p.getInt(2) == z) { bl.getCompound(i).putInt("state", pal.size() - 1); hit = true; } }
        if (!hit) throw new AssertionError("no block to change at " + x + " " + y + " " + z);
        java.io.ByteArrayOutputStream o = new java.io.ByteArrayOutputStream(); NbtIo.writeCompressed(c, o); return o.toByteArray();
    }
    private static void wipe(Path p) throws java.io.IOException { if (!Files.exists(p)) return; try (var s = Files.walk(p)) { for (Path f : s.sorted(Comparator.reverseOrder()).toList()) Files.delete(f); } }
    private static long dirSize(Path p) throws java.io.IOException { try (var s = Files.walk(p)) { return s.filter(Files::isRegularFile).mapToLong(f -> f.toFile().length()).sum(); } }

    /** Prepares through the public service and waits; worst receives the longest tick and the number of ticks. */
    static MapService.Arena prepare(TestCtx t, String id, long[] worst) throws InterruptedException {
        AtomicReference<MapService.Arena> got = new AtomicReference<>(); AtomicReference<String> why = new AtomicReference<>();
        t.run(() -> Services.maps.prepare(id, (a, w) -> { got.set(a); why.set(w); }));
        // Processor time of the server thread, so other work on the machine does not count.
        long last = t.get(MapTests::cpu);
        for (int i = 0; i < 1500 && got.get() == null && why.get() == null; i++) { t.ticks(1); worst[1]++; long c = t.get(MapTests::cpu); worst[0] = Math.max(worst[0], c - last); last = c; }
        t.check(got.get() != null, "arena prepared: " + why.get());
        return got.get();
    }
    private static long cpu() { return java.lang.management.ManagementFactory.getThreadMXBean().getCurrentThreadCpuTime(); }
    private static String reason(TestCtx t, String id) { AtomicReference<String> r = new AtomicReference<>(""); Services.maps.prepare(id, (a, w) -> r.set(String.valueOf(w))); return r.get(); }
    static void tp(Bot b, ServerLevel l, Vec3 p) { b.player.teleportTo(l, p.x, p.y, p.z, 0, 0); }
    private static BlockState at(ServerLevel l, int x, int y, int z) { return l.getBlockState(AT.offset(x, y, z)); }
    private static LivingEntity cow(MapService.Arena a) { return a.level().getEntitiesOfClass(net.minecraft.world.entity.animal.Cow.class, a.play()).get(0); }
    /** Every block, block entity and entity of the level near the arena. */
    private static List<String> picture(MapService.Arena a) {
        List<String> out = new ArrayList<>(); ServerLevel l = a.level();
        for (BlockPos p : BlockPos.betweenClosed(-3, 70, -3, 50, 130, 48)) { BlockState s = l.getBlockState(p); if (s.isAir()) continue; BlockEntity e = l.getBlockEntity(p); out.add(p.toShortString() + " " + s + (e == null ? "" : e.saveWithoutMetadata(l.registryAccess()))); }
        List<String> ents = new ArrayList<>(); for (Entity e : l.getAllEntities()) if (!(e instanceof ServerPlayer)) ents.add(e.getType() + String.format(java.util.Locale.ROOT, " %.1f %.1f %.1f", e.getX() + 0.02, e.getY() + 0.06, e.getZ() + 0.02));
        ents.sort(null); out.addAll(ents); return out;
    }
    private static final class Person extends Participant {
        final Bot bot;
        Person(Bot b, Role r, boolean alive) { super(b.id(), "x"); bot = b; role = r; this.alive = alive; }
        @Override public ServerPlayer player() { return bot.player; } @Override public Entity body() { return bot.player; }
    }
}
