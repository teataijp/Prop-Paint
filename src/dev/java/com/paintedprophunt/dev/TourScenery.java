package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.scenery.Decor;
import com.paintedprophunt.scenery.Scenery;
import com.paintedprophunt.scenery.Sway;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Meshes, letters and pictures of the demo map (tools/assets/scenery_demo.py) on real clients: looks, light beside real blocks, motion, bodies, bullets, eyedropper, reload, cost. Actor hides, Camera seeks and films. */
final class TourScenery implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b;
    /** The statistics in the lobby before anything was loaded: the lobby has scenery of its own. */
    private String home = "";
    private static Vec3 v(double x, double y, double z) { return new Vec3(x, y + 80, z); }

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b; boolean pack = System.getProperty("paintedprophunt.flavour", "").equals("shaders");
        o.step("map-from-a-folder", () -> { SceneryTests.install(t, SceneryTests.root(t), "scenery_demo", x -> {}); o.lobby(); home = b.op("scenery"); t.log("before: " + home); List<String> bad = t.get(() -> Services.maps.reload()); t.check(bad.isEmpty(), "no problems " + bad); o.cmd(a, "paint set map " + SceneryTests.ID); o.match(b, 1); });
        o.step("looks", () -> {
            o.film(b, v(36.5, 7.5, 24.8), v(36.5, 5.6, 33), "courtyard"); t.log("SCENERY " + b.op("scenery"));
            o.film(b, v(38.4, 5.2, 27.6), v(40.5, 5, 29.5), "lamp"); o.film(b, v(33.9, 5.6, 28.4), v(36.6, 5.2, 31.5), "arch"); o.film(b, v(32.6, 5.6, 32.4), v(32.5, 4.3, 34.5), "tilted-cube"); o.film(b, v(36.4, 5.8, 18.4), v(33.6, 4.8, 21), "slanted-wall");
            o.film(b, v(38, 6.4, 34.5), v(42, 6.4, 34.5), "picture"); o.film(b, v(39.2, 6.2, 27.5), v(42, 6.2, 27.5), "picture-askew"); o.film(b, v(37.2, 6.8, 30), v(42, 6.3, 35.6), "picture-from-the-side");
        });
        o.step("letters", () -> { o.film(b, v(37, 8, 27.4), v(37, 8.6, 31.5), "text-front"); o.film(b, v(37, 8, 35.8), v(37, 8.6, 31.5), "text-behind"); o.film(b, v(35.6, 8.3, 30.2), v(37.6, 8.6, 31.5), "text-near"); o.film(b, v(39, 15, 62), v(37, 8.6, 31.5), "text-far"); o.film(b, v(36.5, 6.6, 34.3), v(33.5, 6.6, 33.5), "text-billboard"); o.film(b, v(38.6, 8.2, 34.5), v(41.8, 8.4, 34.5), "text-glow"); });
        o.step("same-light-as-blocks", () -> { if (pack) throw new DevMod.Skip("tone mapping changes colours"); light(); });
        o.step("picture-lit-like-the-wall", () -> { if (pack) throw new DevMod.Skip("tone mapping changes colours"); wall(); });
        o.step("light-changes", () -> {
            BlockPos p = new BlockPos(38, 84, 30); o.film(b, v(38.5, 6, 27.4), v(38.6, 5.2, 31.5), "before-the-lantern"); double x = Tour.luma(o.pixels(b, List.of(v(38.8, 4.5, 31)))[0]);
            t.run(() -> o.level().setBlockAndUpdate(p, Blocks.GLOWSTONE.defaultBlockState())); try { t.ticks(30); o.film(b, v(38.5, 6, 27.4), v(38.6, 5.2, 31.5), "with-a-lantern"); double y = Tour.luma(o.pixels(b, List.of(v(38.8, 4.5, 31)))[0]); t.log("LIGHT arch foot " + x + " -> " + y); } finally { t.run(() -> o.level().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState())); }
        });
        o.step("eyedropper", this::eyedropper);
        o.step("motion", () -> {
            o.film(b, v(36.6, 7.5, 14.8), v(35.8, 7.6, 23), "motion-a"); t.ticks(12); o.shot(b, "motion-b"); double d = clock(a) - clock(b); t.log("CLOCK difference " + d); t.check(Math.abs(d) < (pack ? 40 : 8), /* asked one after the other, at three frames a second with a pack */ "both clients show the same moment, apart " + d);
            o.cmd(a, "paint pause"); t.ticks(30); double x = clock(b); o.shot(b, "motion-paused-a"); t.ticks(20); t.check(clock(b) == x, "still while paused"); o.shot(b, "motion-paused-b"); o.cmd(a, "paint resume"); t.ticks(30); t.check(clock(b) > x + 10, "goes on");
        });
        o.step("bodies", () -> {
            o.place(a, v(33.5, 4, 32.6), v(33.5, 4.8, 30)); a.op("key", "key.keyboard.w", "hold", 25); t.ticks(30); double z = t.get(() -> o.p(a).getZ()); t.check(z > 31 && z < 31.4, "the cube stops a hider: " + z); o.track(b, t.get(() -> o.p(a)), 2.6, 1, 60); t.ticks(4); o.shot(b, "against-the-cube"); o.shot(a, "camera-behind-the-hider");
            o.place(a, v(33.5, 5.2, 30.5), v(33.5, 5.5, 33)); t.ticks(20); t.near(t.get(() -> o.p(a).getY()), 85, .01, "stands on top"); o.track(b, t.get(() -> o.p(a)), 2.6, 1, 60); t.ticks(4); o.shot(b, "on-the-cube");
            o.place(a, v(37, 4, 34), v(37, 4.8, 28)); o.shot(a, "before-the-arch"); a.op("key", "key.keyboard.w", "hold", 40); t.ticks(45); t.check(t.get(() -> o.p(a).getZ()) < 30, "through the arch");
        });
        o.step("no-lock-on-a-mesh", () -> {
            o.place(a, v(33.5, 4, 32.4), v(33.5, 4.6, 31)); o.aim(a, v(33.5, 4.6, 31)); a.op("key", "key.keyboard.left.shift", "down"); try { t.ticks(30); o.shot(a, "lock-refused"); t.check(!o.locked(a), "nothing locks onto a mesh"); } finally { a.op("key", "key.keyboard.left.shift", "up"); }
            o.aim(a, v(33.5, 4.6, 31)); a.op("mouse", 1, "hold", 2); t.ticks(4); o.shot(a, "copy-refused"); t.check(o.form(a).equals("humanoid"), "nor can it be copied");
        });
        o.step("reload", () -> { String x = b.op("scenery"); b.op("reload"); b.op("settle", 40000); t.ticks(20); String y = b.op("scenery"); t.log("RELOAD " + x + " / " + y); t.check(word(x, "buffers").equals(word(y, "buffers")) && word(x, "textures").equals(word(y, "textures")), "nothing doubled"); o.film(b, v(36.5, 7.5, 24.8), v(36.5, 5.6, 33), "after-reload"); });
        o.step("cost", this::cost);
        o.step("bullets", () -> {
            o.hunt(); o.film(b, v(36.6, 12, 28.5), v(36.5, 10.6, 20), "text-of-the-hunt"); b.op("cam", "off");
            o.place(a, v(33.5, 4, 32), v(33.5, 4.8, 36)); o.place(b, v(33.5, 4, 27), v(33.5, 4.45, 32)); o.shoot(b, v(33.5, 4.45, 32)); o.shot(b, "shot-at-the-cube"); t.ticks(5); t.check(t.get(() -> o.of(a).livingHider()), "the mesh stopped the bullet");
            t.log("SEEN behind the mesh " + t.get(() -> Services.view.viewTicks(a.player.getUUID()))); o.place(a, v(37, 4, 34), v(37, 4.8, 36)); o.place(b, v(37, 4, 29.4), v(37, 4.45, 34)); o.shoot(b, v(37, 4.45, 34)); t.ticks(5); o.shot(b, "shot-through-the-arch"); t.check(!t.get(() -> o.of(a).livingHider()), "and none stops it in the arch");
        });
        o.step("cleanup", o::end);
        o.step("nothing-left", () -> { t.ticks(40); String s = b.op("scenery"); t.log("AFTER " + s); for (String k : List.of("buffers", "textures", "models")) t.check(!word(home, k).equals("0") && word(s, k).equals(word(home, k)), k + " as before the match, not one more: " + home + " / " + s); t.check( t.get(() -> Scenery.at(Scenery.ARENA, false).decor().empty()), "buffers of the arena are gone: " + s); });
    }

    private static String word(String s, String key) { for (String w : s.split(" ")) if (w.startsWith(key + "=")) return w.substring(key.length() + 1); return "0"; }
    private static double clock(RealClient x) { return Double.parseDouble(word(x.op("scenery"), "clock")); }

    /** The mesh cube wears white concrete and stands between two real ones. */
    private void light() throws Exception {
        BlockPos c = new BlockPos(33, 84, 30); Map<BlockPos, Block> real = new LinkedHashMap<>(); real.put(c.east(), Blocks.WHITE_CONCRETE); real.put(c.west(), Blocks.WHITE_CONCRETE);
        t.run(() -> real.forEach((p, k) -> o.level().setBlockAndUpdate(p, k.defaultBlockState()))); t.ticks(20);
        try {
            double worst = 0;
            for (Direction d : new Direction[]{Direction.SOUTH, Direction.NORTH, Direction.UP}) {
                Vec3 n = Vec3.atLowerCornerOf(d.getNormal()), mid = Vec3.atCenterOf(c); o.film(b, mid.add(n.scale(2.4)).add(0, d == Direction.UP ? 0 : .5, d == Direction.UP ? 1 : 0), mid, "light-" + d.getName());
                for (double h : new double[]{-.44, -.2, .1, .44}) { double mine = row(c, d, h), one = row(c.east(), d, h), two = row(c.west(), d, h); t.log(String.format("LIGHT %s %.2f: mesh %.1f, blocks %.1f %.1f", d, h, mine, one, two)); worst = Math.max(worst, Math.min(Math.abs(mine - one), Math.abs(mine - two))); } // the ground beside one of them differs
            }
            t.check(worst < 4, "a mesh is lit like the blocks beside it, largest difference " + worst + " of 255");
        } finally { t.run(() -> real.keySet().forEach(p -> o.level().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState()))); }
    }
    private double row(BlockPos c, Direction d, double h) {
        List<Vec3> at = new ArrayList<>(); for (double u = -.4; u < .41; u += .1) at.add(Vec3.atCenterOf(c).add(d == Direction.UP ? new Vec3(u, .5, h) : new Vec3(u, h, d.getStepZ() * .5)));
        return java.util.Arrays.stream(o.pixels(b, at)).filter(p -> p >= 0).mapToDouble(Tour::luma).average().orElse(0);
    }

    /** Screen colour divided by the texel is the light: along the seam between the picture and white concrete in the wall it has to be the same on both. */
    private void wall() throws Exception {
        BlockPos w = new BlockPos(42, 86, 36); var old = t.get(() -> o.level().getBlockState(w)); var vine = t.get(() -> o.level().getBlockState(w.west()));
        t.run(() -> { o.level().setBlockAndUpdate(w.west(), Blocks.AIR.defaultBlockState()); o.level().setBlockAndUpdate(w, Blocks.WHITE_CONCRETE.defaultBlockState()); }); t.ticks(20);
        try {
            o.film(b, v(39.6, 6.5, 36), v(42, 6.5, 36), "picture-beside-the-wall"); int[] pic = o.texels(b, "paintedprophunt:scenery/demo/picture_a"); double own = java.util.Arrays.stream(o.texels(b, "minecraft:block/white_concrete")).skip(2).mapToDouble(Tour::luma).average().orElseThrow();
            double worst = 0;
            for (double y : new double[]{6.15, 6.5, 6.85}) {
                List<Vec3> in = new ArrayList<>(), out = new ArrayList<>(); double sum = 0; int n = 0;
                for (int i = 0; i < 6; i++) { double z = 35.97 - i * .0625; in.add(v(42, y, z)); out.add(v(42, y, 36.03 + i * .0625)); int tx = (int) ((z - 33) * 16), ty = (int) ((8 - y) * 16); sum += Tour.luma(pic[2 + ty * 48 + tx]); n++; }
                double one = java.util.Arrays.stream(o.pixels(b, in)).mapToDouble(Tour::luma).average().orElse(0) / (sum / n), two = java.util.Arrays.stream(o.pixels(b, out)).mapToDouble(Tour::luma).average().orElse(0) / own;
                t.log(String.format("LIGHT picture at %.2f: %.3f, wall %.3f", y, one, two)); worst = Math.max(worst, Math.abs(one - two));
            }
            t.check(worst < .03, "a picture is lit like the wall, largest difference " + worst);
        } finally { t.run(() -> { o.level().setBlockAndUpdate(w, old); o.level().setBlockAndUpdate(w.west(), vine); }); }
    }

    private void eyedropper() throws Exception {
        int[] pic = o.texels(b, "paintedprophunt:scenery/demo/picture_a"), stone = o.texels(b, "paintedprophunt:scenery/demo/stone"), white = o.texels(b, "minecraft:block/white_concrete"); int wrong = 0, n = 0;
        o.film(b, v(39, 6.6, 34.4), v(42, 6.5, 34.5), "eyedropper-picture");
        for (int i = 0; i < 48; i += 5) for (int j = 0; j < 48; j += 5) { String s = b.op("sample", 42, 88 - (j + .5) / 16, 33 + (i + .5) / 16); n++; if (Integer.parseInt(s, 16) != pic[2 + j * 48 + i]) wrong++; }
        t.check(wrong == 0, wrong + " of " + n + " picture texels wrong");
        o.film(b, v(33.4, 5.2, 28.2), v(33.5, 4.5, 30), "eyedropper-cube");
        for (int i = 1; i < 16; i += 4) for (int j = 1; j < 16; j += 4) { String s = b.op("sample", 34 - (i + .5) / 16, 85 - (j + .5) / 16, 30); if (Integer.parseInt(s, 16) != white[2 + j * 16 + i]) wrong++; }
        t.check(wrong == 0, wrong + " cube texels wrong");
        // foot of the arch, north side: u and v run over a quarter of the picture per block
        o.film(b, v(38.6, 5.2, 28.2), v(38.6, 4.7, 31), "eyedropper-arch");
        for (int i = 1; i < 12; i += 3) for (int j = 1; j < 20; j += 4) { String s = b.op("sample", 39 - (i + .5) / 16, 85.4 - (j + .5) / 16, 31); if (Integer.parseInt(s, 16) != stone[2 + j * 64 + i]) wrong++; }
        t.check(wrong == 0, wrong + " arch texels wrong"); String s = b.op("sample", 38.6, 84.4, 34); t.log("through the arch: " + s);
        o.film(b, v(37, 8.4, 28.5), v(37, 8.6, 31.5), "eyedropper-text"); boolean yellow = false; for (double x = 34; x < 40 && !yellow; x += .07) yellow = b.op("sample", x, 88.6, 31.35).equals("ffcc33"); t.check(yellow, "letters give their own colour");
        o.film(b, v(38.5, 5.4, 29.5), v(40.5, 5.5, 29.5), "eyedropper-lamp"); s = b.op("sample", 40.5, 85.47, 29.5); t.log("bulb behind glass: " + s); t.check(!s.equals("fff6d6"), "the glass is in front");
    }

    /** 100,000 quads in view: frame time with and without, and what this thread spends on them. */
    private void cost() throws Exception {
        Decor d = t.get(() -> Scenery.at(Scenery.ARENA, false).decor()); List<Decor.Piece> many = new ArrayList<>(d.pieces());
        for (int i = 0; i < 1520; i++) many.add(new Decor.Piece("demo/arch", v(20 + i % 38 * .95, 10 + i / 38 % 8 * 1.6, 34 + i / 304 * 2.2), 0, 0, .42f, Sway.NONE, false));
        b.op("hud", "off"); b.op("cam", 36.5, 91, 8, 36.5, 94, 40); b.op("settle", 12000); b.op("perf", "start"); t.ticks(80); String before = b.op("perf", "stop"), few = b.op("scenery");
        t.run(() -> Scenery.place(Scenery.ARENA, new Decor(many, d.texts(), d.canvases(), d.ropes())));
        for (int i = 0; i < 150 && !(b.op("scenery").contains("things=15") && word(b.op("scenery"), "waiting").equals("0")); i++) t.ticks(10);
        String full = b.op("scenery"); b.op("perf", "start"); int us = 0, n = 0; for (int i = 0; i < 10; i++) { t.ticks(8); us += Integer.parseInt(word(b.op("scenery"), "us")); n++; } String after = b.op("perf", "stop"); o.shot(b, "hundred-thousand-quads");
        t.log("PERF scenery-off " + before + " | " + few); t.log("PERF scenery-100k " + after + " | " + full + " | mean us " + us / n); t.run(() -> Scenery.place(Scenery.ARENA, d)); t.ticks(40);
        t.check(Integer.parseInt(word(full, "quads")) >= 95000, "all in view: " + full);
    }
}
