package com.paintedprophunt.dev;

import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariants;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** A hider in the picture of the scenery demo map, on real clients. Actor hides, Camera films and is the seeker. The picture hangs at x = 42, 3 x 3 blocks, and looks west. */
final class TourCanvas implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b; private Canvas art; private boolean pack;
    private static Vec3 v(double x, double y, double z) { return new Vec3(x, y + 80, z); }
    private static final Vec3 MIDDLE = v(42, 6.5, 34.5), STAND = v(39.4, 4, 34.5);
    private static final double PIXEL = 1 / 16.0;

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b; pack = System.getProperty("paintedprophunt.flavour", "").equals("shaders");
        o.step("map", () -> {
            SceneryTests.install(t, SceneryTests.root(t), "scenery_demo", x -> x.add("scenery", new com.google.gson.JsonArray())); o.lobby(); t.check(t.get(() -> Services.maps.reload()).isEmpty(), "no problems"); o.cmd(a, "paint set map " + SceneryTests.ID); o.match(b, 1);
            art = t.get(() -> Services.maps.canvases(o.level()).getFirst()); t.log("picture " + art);
            t.run(() -> { for (BlockPos p : BlockPos.betweenClosed(38, 84, 29, 41, 89, 37)) if (!o.level().getBlockState(p).isAir()) o.level().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState()); }); t.ticks(20);
        });
        o.step("picture-alone", () -> { park(); view(3); b.op("keep", "alone-near"); o.shot(b, "picture-alone"); view(6); b.op("keep", "alone-far"); });
        o.step("figure-sinks", () -> {
            o.place(a, STAND, MIDDLE); o.aim(a, MIDDLE); a.op("key", "key.keyboard.left.shift", "down"); t.ticks(16); o.shot(a, "preview"); a.op("key", "key.keyboard.left.shift", "up"); t.ticks(3); o.lock(a, "the figure sinks"); t.check(sunk() != null, "into the picture: " + sunk());
            t.ticks(8); o.shot(a, "own-view-with-keys"); view(3); o.shot(b, "white-figure"); side("white-figure-side");
        });
        o.step("editor", () -> { o.editor(a, true); t.ticks(12); o.shot(a, "editor-straight-on"); a.op("mouse", 1, "down"); a.op("swing", 900, 60, 12); a.op("mouse", 1, "up"); t.ticks(8); o.shot(a, "editor-at-the-side"); o.editor(a, false); });
        o.step("figure-painted", () -> { paint(); same("figure"); side("painted-figure-side"); });
        o.step("block-painted", () -> {
            out(); t.check(o.copy(a, o.find("bookshelf", (l, p) -> l.getBlockState(p).is(Blocks.BOOKSHELF))).contains("bookshelf"), "a bookshelf"); sink(); view(3); o.shot(b, "white-block"); far(); paint(); side("painted-block-side"); same("block");
        });
        o.step("slide", () -> {
            Lock.Sunk k = sunk(); a.op("key", "key.keyboard.d", "hold", 1); t.ticks(6); t.check((sunk().u() == k.u() + 1 || pack && sunk().u() > k.u()) && sunk().v() == k.v(), /* a tap lasts several ticks at three frames a second */ "a tap is one pixel: " + k + sunk()); view(3); o.shot(b, "slid-by-one-pixel");
            a.op("key", "key.keyboard.a", "hold", 60); t.ticks(8); t.check(sunk().u() == 8, "held to the edge and not over it: " + sunk()); a.op("key", "key.keyboard.w", "hold", 60); t.ticks(8); t.check(sunk().v() == 32, "up to the upper edge: " + sunk()); o.shot(b, "in-the-corner"); o.shot(a, "own-view-in-the-corner");
            var move = b.go("burst", "slide", "0,3,6,9,12,15"); a.op("key", "key.keyboard.d", "hold", 16); move.done(); t.ticks(6); String at = b.op("faces", t.get(() -> o.p(a).getId())); t.check(!at.isEmpty(), "drawn on the other client");
        });
        o.step("turn", () -> { int n = t.get(() -> o.of(a).appearance.turns()); o.tap(a, "e"); t.check(t.get(() -> o.of(a).appearance.turns()) == (n + 1 & 3), "E turns"); o.tap(a, "q"); t.ticks(6); t.check(t.get(() -> o.of(a).appearance.turns()) == n, "Q turns back"); });
        o.step("watch-from-the-picture", () -> {
            Lock.Sunk k = sunk(); a.op("mouse", 1, "hold", 1); t.ticks(6); t.check(!a.state("watched").equals("null"), "right click watches somebody"); t.ticks(10); o.shot(a, "watching-from-the-picture");
            for (String key : new String[]{"a", "d", "w", "s", "q", "e"}) o.tap(a, key); t.check(sunk().equals(k), "nothing slides or turns unseen: " + k + sunk()); o.tap(a, "left.shift"); t.check(a.state("watched").equals("null") && sunk().equals(k), "Shift: own view, still in the picture"); o.shot(a, "own-view-again");
            a.op("mouse", 0, "hold", 1); t.ticks(6); t.check(!a.state("watched").equals("null"), "left click too"); o.tap(a, "space"); t.ticks(6); t.check(sunk() == null && a.state("watched").equals("null"), "Space steps out and the own camera is back"); sink();
        });
        o.step("cow", () -> {
            out(); Mob cow = t.get(() -> { Mob m = EntityType.COW.create(o.level()); m.setNoAi(true); m.moveTo(v(38.5, 4, 32.2)); o.level().addFreshEntity(m); return m; });
            try { t.ticks(6); o.place(a, v(38.5, 4, 34.4), v(38.5, 4.8, 32.2)); t.check(o.copyAt(a, v(38.5, 4.9, 32.6)).contains("cow"), "a cow: " + o.form(a)); } finally { t.run(cow::discard); }
            sink(); view(3); o.shot(b, "white-cow"); o.tap(a, "e"); t.ticks(6); o.shot(b, "white-cow-profile"); t.check(sunk().boxes().size() > 4, "its own shape: " + sunk().boxes().size() + " boxes"); paint(); same("cow"); side("painted-cow-side");
        });
        o.step("step-out", () -> { o.tap(a, "space"); t.ticks(6); t.check(!o.locked(a) && t.get(() -> o.p(a).getX()) < 41.9, "Space steps into the room"); o.track(b, t.get(() -> o.p(a)), 3, 1, 60); t.ticks(4); o.shot(b, "stepped-out"); });
        o.step("own-painting", this::hang);
        o.step("ropes", this::ropes);
        o.step("shot-out-of-the-picture", () -> {
            o.place(b, v(37.5, 4, 34.5), v(42, 6, 34.5)); Vec3 at = t.get(() -> Services.forms.origin(o.p(a), com.paintedprophunt.api.BodyView.of(o.p(a)), 1).add(0, .5, 0)); o.aim(b, at); t.ticks(30); t.log("SEEN " + t.get(() -> Services.view.viewTicks(a.player.getUUID()))); t.check(t.get(() -> Services.view.viewTicks(a.player.getUUID())) > 5, "time in view counts");
            t.ticks(12); o.pace(5); var film = b.go("burst", "out-of-the-wall", "0,2,4,6,9,12,16,22,30"); b.op("mouse", 0, "hold", 1); film.done(); o.pace(20); t.check(!t.get(() -> o.of(a).livingHider()), "hit"); t.ticks(60); o.shot(b, "body-in-the-room");
        });
        o.step("cleanup", o::end);
    }

    private Lock.Sunk sunk() { return t.get(() -> o.of(a).lock.map(Lock::sunk).orElse(null)); }
    private void out() throws Exception { t.run(() -> Services.forms.unlock(o.of(a))); t.ticks(4); if (!o.form(a).equals("humanoid")) o.tap(a, "r"); }
    private void park() throws InterruptedException { o.place(a, v(37, 4, 20), v(37, 5, 10)); }
    private void sink() throws InterruptedException { o.place(a, STAND, MIDDLE); o.aim(a, MIDDLE); o.lock(a, "sinks"); t.check(sunk() != null, "into the picture"); t.ticks(6); }
    /** Camera straight in front of the middle. */
    private void view(double dist) { o.film(b, MIDDLE.add(-dist, 0, 0), MIDDLE, "view-" + (int) dist); }
    /** As near to the wall as the rope lets a seeker, beside the picture: the most anybody ever sees of the edge. */
    private void side(String name) { o.film(b, v(40.55, 6.5, 32), v(42, 6.5, 34.6), name); }

    /** A white block from 2 to 40 blocks away, askew: every sampled point of its front is white, so nothing of the picture comes through. */
    private void far() {
        Vec3 o0 = sunk().origin().add(-.9 * PIXEL, 0, 0); java.util.List<Vec3> at = new java.util.ArrayList<>(); for (double y = .06; y < .95; y += .04) for (double z = -.44; z < .45; z += .04) at.add(o0.add(0, y, z));
        for (Vec3 eye : new Vec3[]{v(40, 6.5, 33.6), v(34, 9, 32), v(23, 14, 32), v(12, 31, 37)}) {
            double dist = eye.distanceTo(MIDDLE); b.op("fov", dist > 15 ? 30 : 0); o.film(b, eye, MIDDLE, "far-" + (int) dist); double lo = 999, hi = 0; int n = 0;
            for (int c : o.pixels(b, at)) if (c >= 0) { double l = Tour.luma(c); lo = Math.min(lo, l); hi = Math.max(hi, l); n++; }
            t.log(String.format(Locale.ROOT, "FAR %.1f blocks: %d points, brightness %.1f to %.1f", dist, n, lo, hi)); t.check(pack || n > 400 && hi - lo < 12, "white all over from " + dist + " blocks: " + lo + " to " + hi);
        }
        b.op("fov", 0);
    }

    /** The picture's own texels onto the body, stroke by stroke through the editor's session. */
    private void paint() throws Exception {
        t.check(sunk() != null, "somebody is in the picture");
        o.editor(a, true); t.ticks(5);
        String said = a.op("fit", t.get(() -> o.p(a).getId()), art.texture().toString().replace("textures/", "").replace(".png", ""), num(art.corner()), "0,1", art.w() + "," + art.h()); t.log("FIT " + said); t.check(said.endsWith(" 0 refused"), said);
        t.ticks(40); o.synced(b, a); o.shot(a, "editor-painted"); o.editor(a, false); t.ticks(4);
    }
    private static String num(Vec3 p) { return String.format(Locale.ROOT, "%.4f,%.4f,%.4f", p.x, p.y, p.z); }

    /** The painted hider against the empty picture, pixel by pixel on the seeker's screen. */
    private void same(String name) {
        t.check(sunk() != null, "somebody is in the picture, otherwise this compares it with itself"); String all = ""; boolean good = true;
        for (String far : new String[]{"near", "far"}) {
            view(far.equals("near") ? 3 : 6); b.op("keep", name + "-" + far); o.shot(b, "painted-" + name + "-" + far);
            String r = b.op("diff", "alone-" + far, name + "-" + far, num(art.corner().add(0, .02, .02)) + ";" + num(art.corner().add(0, art.h() - .02, art.w() - .02)), "difference-" + name + "-" + far);
            t.log("DIFF " + name + " " + far + " " + r); all += far + " " + r + "; ";
            // Paint up to 0.9 pixels before the picture is seen a screen pixel beside it, so rows along the borders of texels differ and nothing else may.
            String[] f = r.split("[= ]"); double over = Double.parseDouble(f[5]); int near = Integer.parseInt(f[7]); good &= over < .01 && near <= 3;
        }
        String white = b.op("white", t.get(() -> o.p(a).getId()), num(art.corner()), "0,1"); t.check(white.startsWith("0 "), "no texel is left white, sides included: " + white);
        t.check(good || pack, "a painted hider is the picture: " + all);
    }

    private void hang() throws Exception {
        out(); BlockPos cell = new BlockPos(41, 87, 30);
        Painting real = t.get(() -> { Painting p = new Painting(o.level(), cell, Direction.WEST, o.level().registryAccess().registryOrThrow(Registries.PAINTING_VARIANT).getHolderOrThrow(PaintingVariants.POOL)); o.level().addFreshEntity(p); return p; });
        try {
            t.ticks(8); Vec3 mid = t.get(() -> real.getBoundingBox().getCenter()); o.place(a, v(39.6, 6, 30.5).add(0, -2, 0), mid); t.check(o.copyAt(a, mid).equals("entity/minecraft:painting"), "copied the painting: " + o.form(a)); Vec3 below = v(42, 5.5, 31);
            o.place(a, v(39.4, 4, 31), below); o.aim(a, below); o.lock(a, "hangs on the wall"); t.check(sunk() == null, "as itself, not in a picture"); t.near(t.get(() -> o.p(a).getX()), 42 - 1 / 32.0, 1e-4, "flat on the wall");
            o.film(b, v(39.3, 6.6, 31), v(42, 6.5, 31), "own-painting-below-a-real-one"); o.film(b, v(40.6, 6.2, 28.6), v(42, 6.3, 31), "own-painting-side"); int c = Integer.parseInt(b.op("sample", mid.x, mid.y, mid.z), 16); t.log("eyedropper on the real one " + Integer.toHexString(c)); t.check(c != 0xFFFFFF, "a colour of the painting");
            o.editor(a, true); t.ticks(10); o.shot(a, "own-painting-editor"); o.editor(a, false);
        } finally { t.run(real::discard); }
    }

    private void ropes() throws Exception {
        out(); sink(); o.hunt(); o.place(b, v(37.5, 4, 34.5), v(42, 6, 34.5)); t.ticks(5); b.op("key", "key.keyboard.w", "down");
        try {
            for (int i = 0; i < 8; i++) { t.ticks(5); double x = t.get(() -> o.p(b).getX()), seen = Double.parseDouble(b.op("where", t.get(() -> o.p(b).getId())).split(",")[0]); t.check(x < 40.56 && seen < 40.56, "never past the rope: server " + x + ", client " + seen); }
            t.check(t.get(() -> o.p(b).getX()) > 40.4, "and right up to it: " + t.get(() -> o.p(b).getX())); o.shot(b, "seeker-at-the-rope"); b.op("key", "key.keyboard.d", "hold", 12); o.shot(b, "seeker-sliding-along"); t.check(Math.abs(t.get(() -> o.p(b).getX()) - 40.55) < .02, "slides along it");
        } finally { b.op("key", "key.keyboard.w", "up"); }
        o.place(b, v(38.6, 4, 36), v(42, 6, 34.5)); b.op("key", "key.keyboard.left.shift", "down"); b.op("key", "key.keyboard.w", "hold", 40); t.ticks(20); b.op("key", "key.keyboard.left.shift", "up"); t.check(t.get(() -> o.p(b).getX()) < 40.56, "nor crawling: " + t.get(() -> o.p(b).getX()));
    }
}
