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
            o.place(a, v(14.5, 0, 20.5), mark("panel")); o.place(b, v(12.5, 0, 14.5), mark("panel")); // nobody stands in front of the camera
            film("spawn-empty", 6.8, 1.62, 29.6, 27.5, 4.2, 13.1); film("gallery-empty", 30, 1.62, 26, 31, 2.6, 34); stands("empty");
        });
        o.step("full-gallery", () -> {
            Block[] some = {Blocks.OAK_PLANKS, Blocks.BARREL, Blocks.MELON, Blocks.BOOKSHELF, Blocks.OAK_STAIRS, Blocks.LANTERN}; List<Snapshot> l = new ArrayList<>();
            for (int i = 0; i < 14; i++) l.add(LobbyTests.snap(i == 3 ? "WWWWWWWWWWWWWWWW" : i == 5 ? "Ada" : "Player" + i, i % 4 == 0 ? LobbyTests.furnace() : i % 4 == 1 ? new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(EntityType.COW), new CompoundTag()) : new Appearance(Appearance.Kind.BLOCK, List.of(new Appearance.Part(BlockPos.ZERO, some[i % some.length].defaultBlockState(), new CompoundTag())), Optional.empty(), new CompoundTag()), LobbyTests.art(i, 64)));
            int s = t.get(() -> Lobby.INSTANCE.gallery().serial); t.run(() -> Services.lobby.exhibit(l)); t.until(200, "fourteen works", () -> Lobby.INSTANCE.gallery().serial == s + 1); t.ticks(60);
            film("spawn", 6.8, 1.62, 29.6, 27.5, 4.2, 13.1); written("spawn"); film("gallery", 13, 1.62, 27.6, 34, 2.4, 34); film("gallery-front", 30, 1.62, 26, 31, 2.6, 34); stands("full");
        });
        o.step("places", () -> {
            film("step", 15, 1.62, 28.6, 33, 5.2, 14); written("step"); film("button", 25, 1.62, 27.4, 35.4, 7.2, 13.8); written("button"); film("pages", 26.8, 1.62, 24.6, 36.8, 8.3, 13.6); written("pages"); film("mat", 15, 1.62, 30, 11, 2, 14); film("tin", 15.5, 1.62, 18.5, 11.5, 4.4, 5);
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
            for (MapService.Info m : all) { o.cmd(a, "paint set map " + m.id()); t.check(t.get(() -> Services.game.settings().map()).equals(m.id()), m.name() + " is chosen"); t.ticks(15); film("map-" + i++, 26.8, 1.62, 24.6, 36.8, 8.3, 13.6); written(m.name()); }
            o.cmd(a, "paint set map " + was);
        });
        o.step("cost", () -> { b.op("cam", "off"); o.place(b, desk.spawn().pos(), mark("map_display")); b.op("settle", 20000); b.op("perf", "start"); t.ticks(100); t.log("PERF lobby " + b.op("perf", "stop") + " (software rendering) SCENERY " + b.op("scenery")); });
        o.step("cleanup", o::end);
    }
    /** World points of a rectangle on a page: board points from its middle, x right, y down, 21 to the block, on the paper's curve (lobby/client/Page). */
    private List<Vec3> area(String page, double x0, double y0, double x1, double y1, double step) {
        Vec3 c = mark(page), r = mark(page + "_right").subtract(c).normalize(), u = mark(page + "_top").subtract(c).normalize(), n = r.cross(u); int spine = page.equals("map_display") ? 1 : -1; List<Vec3> l = new ArrayList<>();
        for (double x = x0; x < x1; x += step) for (double y = y0; y < y1; y += step) { double s = .5 - spine * x / 21 / 14.6; l.add(c.add(r.scale(x / 21)).add(u.scale(-y / 21)).add(n.scale(.95 * Math.sin(Math.PI * Math.pow(s, .6)) + .025))); }
        return l;
    }
    /** Some of it dark, not all of it: a body in front of the camera is dark everywhere. */
    private void ink(String view, String what, List<Vec3> at) {
        int dark = 0, seen = 0; for (int c : o.pixels(b, at)) if (c >= 0) { seen++; if (Tour.luma(c) < 130) dark++; }
        t.log("INK " + view + " " + what + " " + dark + " of " + seen); t.check(seen > at.size() * .9 && dark > seen * .03 && dark < seen * .8, view + ": no ink on paper where " + what + " must stand, " + dark + " of " + seen);
    }
    /** From the camera's present place: every value of the settings and both ends of every line can be read. */
    private void written(String view) {
        String[] rows = {"seekers", "preparation", "hunt", "shots", "taunt every", "found hiders"};
        for (int i = 0; i < rows.length; i++) { ink(view, "the name of " + rows[i], area("settings_board", -140, -96 + 26 * i, -100, -82 + 26 * i, 1.5)); ink(view, "the value of " + rows[i], area("settings_board", 129, -96 + 26 * i, 143, -82 + 26 * i, 1)); }
        ink(view, "the hint's left end", area("settings_board", -120, 71, -80, 81, 1.5)); ink(view, "the hint's right end", area("settings_board", 80, 71, 120, 81, 1.5));
        ink(view, "the description's left end", area("map_display", -110, 61, -70, 71, 1.5)); ink(view, "the description's right end", area("map_display", 70, 61, 110, 71, 1.5)); ink(view, "the number of players", area("map_display", -105, -1, -50, 8, 1.5));
    }
    /** Every stand from straight ahead: the plate has its four corners, and something stands on it. */
    private void stands(String when) {
        for (int i = 0; i < 12; i++) {
            Vec3 p = mark("exhibit_" + i), plate = p.add(0, -1, -1.53); double w = when.equals("empty") ? 1.25 : 1.3, h = when.equals("empty") ? .5 : .78;
            o.film(b, plate.add(0, .7, -2.6), plate.add(0, .5, 0), "stand-" + when + "-" + i); List<Vec3> at = new ArrayList<>();
            for (int sx = -1; sx < 2; sx += 2) for (int sy = -1; sy < 2; sy += 2) at.add(plate.add(sx * w, sy * h, 0));
            int[] c = o.pixels(b, at); for (int k = 0; k < 4; k++) t.check(c[k] >= 0 && Tour.luma(c[k]) > 150, when + " stand " + i + ": corner " + k + " of the plate is " + Integer.toHexString(c[k]));
        }
    }
    private void film(String name, double x, double y, double z, double tx, double ty, double tz) { o.film(b, v(x, y, z), v(tx, ty, tz), name); }
    private void panel(String what, Vec3 feet, Vec3 at) throws Exception {
        RealClient h = a.state("host").equals("true") ? a : b; h.op("cam", "off"); h.op("hud", "on"); if (!h.state("screen").equals("none")) h.op("close");
        o.place(h, new Vec3(feet.x, zero.y, feet.z), at); o.aim(h, at); o.shot(h, "aim-" + what); h.op("mouse", 1, "hold", 2); t.ticks(8);
        try { t.check(!h.state("screen").equals("none"), "a right click on the " + what + " opens the host panel"); o.shot(h, "panel-by-" + what); } finally { for (int i = 0; i < 3 && !h.state("screen").equals("none"); i++) o.tap(h, "escape"); }
    }
}
