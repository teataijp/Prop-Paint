package com.paintedprophunt.dev;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.api.Snapshot;
import com.paintedprophunt.lobby.Gallery;
import com.paintedprophunt.lobby.Lobby;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** The artist's desk on real clients. Camera positions are those of tools/assets/lobby_look.py, so pictures and previews can be laid side by side. */
final class TourLobby implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b; private MapService.Desk desk; private Vec3 zero;
    /** Author coordinates, y counted from the table top. */
    private Vec3 v(double x, double y, double z) { return zero.add(x, y, z); }
    private Vec3 mark(String n) { return desk.markers().get(n).pos(); }

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b;
        o.step("arrive", () -> {
            o.lobby(); desk = t.get(() -> Services.maps.desk()); zero = desk.spawn().pos().subtract(6.8, 0, 29.6);
            for (RealClient x : o.clients()) x.op("settle", 40000);
            o.shot(a, "first-look"); t.log("SCENERY " + b.op("scenery"));
        });
        if (desk == null) return;
        o.step("empty-gallery", () -> {
            t.run(() -> { Gallery g = Lobby.INSTANCE.gallery(); g.works = List.of(); g.page = 0; g.serial++; for (RealClient x : o.clients()) Lobby.INSTANCE.sync(o.p(x)); }); t.ticks(20);
            film("spawn-empty", 6.8, 1.62, 29.6, 27.5, 4.2, 13.1); film("gallery-empty", 30, 1.62, 26, 31, 2.6, 34);
        });
        o.step("full-gallery", () -> {
            Block[] some = {Blocks.OAK_PLANKS, Blocks.BARREL, Blocks.MELON, Blocks.BOOKSHELF, Blocks.OAK_STAIRS, Blocks.LANTERN}; List<Snapshot> l = new ArrayList<>();
            for (int i = 0; i < 14; i++) l.add(LobbyTests.snap(i == 3 ? "WWWWWWWWWWWWWWWW" : i == 5 ? "Ada" : "Player" + i, i % 4 == 0 ? LobbyTests.furnace() : i % 4 == 1 ? new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(EntityType.COW), new CompoundTag()) : new Appearance(Appearance.Kind.BLOCK, List.of(new Appearance.Part(BlockPos.ZERO, some[i % some.length].defaultBlockState(), new CompoundTag())), Optional.empty(), new CompoundTag()), LobbyTests.art(i, 64)));
            int s = t.get(() -> Lobby.INSTANCE.gallery().serial); t.run(() -> Services.lobby.exhibit(l)); t.until(200, "fourteen works", () -> Lobby.INSTANCE.gallery().serial == s + 1); t.ticks(60);
            film("spawn", 6.8, 1.62, 29.6, 27.5, 4.2, 13.1); film("gallery", 13, 1.62, 27.6, 34, 2.4, 34); film("gallery-front", 30, 1.62, 26, 31, 2.6, 34);
        });
        o.step("places", () -> {
            film("step", 15, 1.62, 28.6, 33, 5.2, 14); film("button", 25, 1.62, 27.4, 35.4, 7.2, 13.8); film("pages", 26.8, 1.62, 24.6, 36.8, 8.3, 13.6); film("mat", 15, 1.62, 30, 11, 2, 14); film("tin", 15.5, 1.62, 18.5, 11.5, 4.4, 5);
            film("bell", 35.5, 1.62, 28.6, 46, 3.4, 25); film("backstage", 53.2, 1.62, 14.5, 42, 5, 5); film("half", 18, .81, 28.6, 34, 4, 16); film("half-mat", 10.6, .81, 25.4, 13, 1.7, 12);
            t.ticks(30); film("spawn-later", 6.8, 1.62, 29.6, 27.5, 4.2, 13.1); // name, words and steam have moved
        });
        o.step("button-opens-the-panel", () -> panel("button", mark("panel").add(-2.6, 0, 4.4), mark("panel").add(0, -.4, 0)));
        o.step("page-opens-the-panel", () -> { Vec3 p = mark("settings_board"), out = Vec3.directionFromRotation(0, desk.markers().get("settings_board").yaw()); panel("page", p.add(out.scale(5)), new Vec3(p.x, zero.y + 3, p.z).add(out.scale(1.3))); });
        o.step("bell", () -> { o.place(a, mark("trial_taunts").add(-4.2, 0, 0), mark("bell_from").add(2.3, 1.6, 2.3)); o.aim(a, mark("bell_from").add(2.3, 1.6, 2.3)); a.op("mouse", 1, "hold", 2); t.ticks(4); o.shot(a, "bell-rung"); });
        o.step("turn-the-page", () -> {
            Vec3 k = mark("page_next").add(0, -.4, 0); o.place(a, mark("page_next").add(0, -2, -3), k); o.aim(a, k); a.op("mouse", 1, "hold", 2); t.ticks(15);
            t.check(t.get(() -> Lobby.INSTANCE.gallery().page) == 1, "the green button turns to page two"); t.ticks(20); film("gallery-page-two", 30, 1.62, 26, 31, 2.6, 34);
        });
        o.step("every-map-on-the-page", () -> {
            List<MapService.Info> all = t.get(() -> Services.maps.catalogue()); int i = 0; t.log("maps: " + all.stream().map(MapService.Info::name).toList());
            String was = t.get(() -> Services.game.settings().map());
            for (MapService.Info m : all) { o.cmd(a, "paint set map " + m.id()); t.check(t.get(() -> Services.game.settings().map()).equals(m.id()), m.name() + " is chosen"); t.ticks(15); film("map-" + i++, 26.8, 1.62, 24.6, 36.8, 8.3, 13.6); }
            o.cmd(a, "paint set map " + was);
        });
        o.step("cost", () -> { b.op("cam", "off"); o.place(b, desk.spawn().pos(), mark("map_display")); b.op("settle", 20000); b.op("perf", "start"); t.ticks(100); t.log("PERF lobby " + b.op("perf", "stop") + " (software rendering) SCENERY " + b.op("scenery")); });
        o.step("cleanup", o::end);
    }
    private void film(String name, double x, double y, double z, double tx, double ty, double tz) { o.film(b, v(x, y, z), v(tx, ty, tz), name); }
    private void panel(String what, Vec3 feet, Vec3 at) throws Exception {
        RealClient h = a.state("host").equals("true") ? a : b; h.op("cam", "off"); h.op("hud", "on"); if (!h.state("screen").equals("none")) h.op("close");
        o.place(h, new Vec3(feet.x, zero.y, feet.z), at); o.aim(h, at); o.shot(h, "aim-" + what); h.op("mouse", 1, "hold", 2); t.ticks(8);
        try { t.check(!h.state("screen").equals("none"), "a right click on the " + what + " opens the host panel"); o.shot(h, "panel-by-" + what); } finally { for (int i = 0; i < 3 && !h.state("screen").equals("none"); i++) o.tap(h, "escape"); }
    }
}
