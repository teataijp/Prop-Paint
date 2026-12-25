package com.paintedprophunt.dev;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.form.Placement;
import com.paintedprophunt.form.Sources;
import com.paintedprophunt.scenery.Decor;
import com.paintedprophunt.scenery.Scenery;
import com.paintedprophunt.scenery.SceneryNet;
import com.paintedprophunt.seeker.WorldScene;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/** Scenery on a real server: an external map folder with every feature, what its meshes stop, what clients are told, and what a broken one is told. */
public final class SceneryTests {
    static final String ID = "test:scenery_demo";

    /** The test arena's blocks with the demo's scenery (tools/assets/scenery_demo.py), as an external map folder. */
    static void install(TestCtx t, Path root, String name, Consumer<JsonObject> edit) throws Exception {
        JsonObject o = JsonParser.parseString(t.get(() -> new String(MapTests.res(t, "map.json"), StandardCharsets.UTF_8))).getAsJsonObject(), x;
        try (InputStream in = SceneryTests.class.getClassLoader().getResourceAsStream("scenery_demo/extra.json")) { x = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject(); }
        for (String k : x.keySet()) o.add(k, x.get(k));
        o.addProperty("id", "test:" + name); o.addProperty("name", "Scenery"); edit.accept(o);
        MapTests.pack(root, name, o.toString(), t.get(() -> MapTests.res(t, "pieces/part_0_0.nbt")), t.get(() -> MapTests.res(t, "preview.png")));
    }
    static Path root(TestCtx t) { return t.server.getServerDirectory().resolve("paintedprophunt/maps"); }
    private static JsonObject first(JsonObject o, String list) { return o.getAsJsonArray(list).get(0).getAsJsonObject(); }
    private static JsonArray arr(String s) { return JsonParser.parseString(s).getAsJsonArray(); }

    public static void register() {
        DevMod.add("scenery/world", t -> {
            Path root = root(t); MapTests.wipe(root);
            try {
                install(t, root, "scenery_demo", o -> {}); List<String> said = t.get(() -> Services.maps.reload()); t.check(said.isEmpty(), "no problems: " + said);
                Bot b = t.bot("Mesh"); t.run(b::clearInbox); MapService.Arena a = MapTests.prepare(t, ID, new long[2]); ServerLevel l = a.level();
                t.run(() -> {
                    t.check(Services.maps.canvases(l).size() == 2 && Services.maps.canvases(l).getFirst().corner().equals(new Vec3(42, 85, 33)), "pictures in world coordinates"); t.check(Services.maps.ropes(l).getFirst().minY == 84, "ropes"); t.check(Services.maps.canvases(t.level()).isEmpty(), "nothing in the overworld");
                    t.check(Services.maps.solids(l, new AABB(33.2, 84.2, 30.2, 33.4, 84.4, 30.4)).size() == 1 && Services.maps.solids(l, new AABB(30, 84, 30, 31, 90, 31)).isEmpty(), "solids answer"); t.check(Services.maps.solids(l, new AABB(40.2, 84.2, 20.2, 40.8, 84.8, 20.8)).isEmpty(), "solid false has no body");
                });
                // a body falls onto the cube, walks into it, and passes the arch
                t.run(() -> { b.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); MapTests.tp(b, l, new Vec3(33.5, 86, 30.5)); }); t.ticks(30); t.check(Math.abs(t.get(() -> b.player.getY()) - 85) < 1e-3 && t.get(() -> b.player.onGround()), "stands on the mesh: " + t.get(() -> b.player.position() + " ground " + b.player.onGround() + " mode " + b.player.gameMode.getGameModeForPlayer() + " box " + b.player.getBoundingBox() + " move " + b.player.getDeltaMovement()));
                t.ticks(100); t.check(t.get(() -> !b.player.hasDisconnected()), "and is not thrown out for flying");
                t.run(() -> { MapTests.tp(b, l, new Vec3(33.5, 84, 32.5)); b.walk = new Vec3(0, 0, -.15); }); t.ticks(30); double z = t.get(() -> b.player.getZ()); t.check(z > 31.29 && z < 31.31, "stopped by its side: " + z);
                t.run(() -> { MapTests.tp(b, l, new Vec3(37, 84, 33.5)); }); t.ticks(30); t.check(t.get(() -> b.player.getZ()) < 30.5, "walks through the arch: " + t.get(() -> b.player.getZ())); t.run(() -> b.walk = Vec3.ZERO);
                t.run(() -> {
                    b.player.moveTo(33.5, 84, 28.5, 0, 0); Vec3 eye = new Vec3(33.5, 84.6, 28), far = new Vec3(33.5, 84.6, 36);
                    var hit = new WorldScene(l, b.player).first(eye, far); t.check(hit != null && Math.abs(hit.point().z - 30) < 1e-6 && hit.body() == null, "a bullet stops at the mesh: " + hit);
                    hit = new WorldScene(l, b.player).first(new Vec3(37, 85, 28), new Vec3(37, 85, 33.9)); t.check(hit == null, "and flies through the arch: " + hit);
                    BlockPos behind = new BlockPos(33, 84, 32); l.setBlock(behind, Blocks.OAK_PLANKS.defaultBlockState(), 2);
                    Sources.Aimed s = Sources.look(l, b.player, new Vec3(33.5, 84.5, 28.9), new Vec3(33.5, 84.5, 32), 6, 6); t.check(s.block() == null && s.refusal() != null && s.refusal().name().equals("SCENERY"), "a block behind a mesh is out of reach: " + s);
                    s = Sources.look(l, b.player, new Vec3(36, 84.5, 32.5), new Vec3(34, 84.5, 32.5), 6, 6); t.check(behind.equals(s.block()), "from the side it is not: " + s); l.setBlock(behind, Blocks.AIR.defaultBlockState(), 2);
                    Appearance crate = Appearance.block(Blocks.OAK_PLANKS.defaultBlockState()); Placement p = new Placement(l, b.player);
                    var r = p.aim(crate, new Vec3(33.5, 85.8, 29), new Vec3(33.5, 85, 30.4), 5, 0); t.check(!r.ok() && r.lock() != null && r.reason().name().equals("SCENERY"), "no lock on top of a mesh: " + r);
                    r = p.aim(crate, new Vec3(31.5, 85, 29.5), new Vec3(31.5, 84, 31.5), 5, 0); t.check(r.ok(), "the ground beside it is fine: " + r);
                    r = p.aim(crate, new Vec3(33.9, 85, 29.2), new Vec3(33.9, 84, 29.9), 5, 0); t.check(r.ok(), "flush in front of it as well: " + r);
                    r = p.aim(crate, new Vec3(39.5, 85, 32.5), new Vec3(39.2, 84, 33.1), 5, 0); t.check(!r.ok(), "not inside the turning drum: " + r);
                });
                t.run(() -> {
                    List<SceneryNet.Part> parts = b.received(SceneryNet.Part.class).stream().filter(p -> p.kind() == Scenery.ARENA && p.total() > 0).toList(); if (parts.isEmpty()) throw new DevMod.Skip("bots negotiate no channels");
                    byte[] all = new byte[parts.getFirst().total()]; for (var p : parts) System.arraycopy(p.data(), 0, all, p.offset(), p.data().length); t.log("sync " + all.length + " bytes in " + parts.size() + " packets");
                    t.check(SceneryNet.decode(all).equals(Scenery.at(Scenery.ARENA, false).decor()), "clients get exactly this"); t.check(b.last(SceneryNet.Clock.class) != null, "and the clock");
                });
                t.run(() -> { Services.maps.discard(); t.check(Services.maps.canvases(l).isEmpty() && Services.maps.solids(l, new AABB(30, 80, 20, 42, 95, 38)).isEmpty(), "gone with the arena"); }); t.ticks(3);
                t.run(() -> t.check(b.last(SceneryNet.Part.class).total() == 0, "clients are told"));
            } finally { MapTests.wipe(root); t.run(Services.maps::discard); t.until(200, "reload", () -> Services.maps.reload().isEmpty()); }
        });
        DevMod.add("scenery/problems", t -> {
            Path root = root(t); MapTests.wipe(root);
            try {
                install(t, root, "nomesh", o -> first(o, "scenery").addProperty("mesh", "demo/nothing")); install(t, root, "swing", o -> first(o, "scenery").add("motion", JsonParser.parseString("{\"type\":\"swing\"}")));
                install(t, root, "size", o -> first(o, "canvases").addProperty("w", 2)); install(t, root, "nopic", o -> first(o, "canvases").addProperty("texture", "demo/none"));
                install(t, root, "inside", o -> first(o, "scenery").add("pos", arr("[19.5,4,22.5]")));
                install(t, root, "many", o -> { JsonArray l = new JsonArray(); for (int i = 0; i < 1999; i++) { JsonObject p = new JsonObject(); p.addProperty("mesh", "demo/wheel"); p.add("pos", arr("[20,8,20]")); l.add(p); } o.add("scenery", l); });
                install(t, root, "stage", o -> { JsonObject s = o.getAsJsonObject("spawns").getAsJsonArray("hiders").get(0).getAsJsonObject(); s.add("pos", arr("[33.5,5,30.5]")); });
                List<String> all = t.get(() -> Services.maps.reload()); all.forEach(t::log);
                for (String[] w : new String[][]{{"nomesh", "the mesh does not exist"}, {"swing", "may only spin or orbit"}, {"size", "48x48 pixels"}, {"nopic", "is missing or not a PNG"}, {"inside", "is inside the collision of a mesh"}, {"many", "quads in total, the limit is 150000"}}) t.check(all.stream().anyMatch(s -> s.startsWith("folder " + w[0] + ":") && s.contains(w[1])), w[0] + " is reported with \"" + w[1] + "\"");
                t.check(all.stream().noneMatch(s -> s.startsWith("folder stage:")), "a mesh counts as floor below a spawn");
            } finally { MapTests.wipe(root); t.run(Services.maps::reload); }
        });
    }
}
