package com.paintedprophunt.dev;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The mechanic on the real museum. Actor hides, Camera is the seeker with its own eyes, Third is the free camera. Names of pictures end in -hider, -seeker or -free. */
final class TourMuseumPlay implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b, c; private Vec3 off; private boolean pack;
    private Vec3 v(double x, double y, double z) { return new Vec3(x, y, z).add(off); }

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b; c = o.c; pack = System.getProperty("paintedprophunt.flavour", "").equals("shaders");
        o.step("prepare", () -> { o.lobby(); o.cmd(a, "paint set map paintedprophunt:museum"); o.match(b, 0); off = t.get(() -> Services.maps.arena().hiders().getFirst().pos()).subtract(44.5, 4.0625, 49.5); t.log("offset " + off); });
        o.step("walk-to-the-market", () -> {
            Vec3 spawn = t.get(() -> Services.maps.arena().hiders().get(8).pos()); o.place(a, spawn, spawn.add(-3, .8, 0)); t.ticks(10); a.op("settle", 12000); o.shot(a, "at-the-spawn-hider");
            c.op("hud", "off"); c.op("track", t.get(() -> o.p(a).getId()), 3, 1.2, 160); Vec3 there = front(art("market"), .5, 2.3); walk(there, "market"); o.shot(c, "walked-to-the-market-free"); t.check(t.get(() -> o.p(a).position()).multiply(1, 0, 1).distanceTo(there.multiply(1, 0, 1)) < .8, "stands before the picture");
        });
        o.step("sink-into-the-market", () -> { Canvas m = art("market"); Vec3 at = on(m, .5, .32); alone(m, at); sink(m, at, "market"); near(m, "white-figure-market"); beside(m, "white-figure-market-side"); });
        o.step("a-few-strokes", () -> {
            o.editor(a, true); t.ticks(8); o.shot(a, "editor-market-hider"); int id = t.get(() -> o.p(a).getId()); Canvas m = art("market"); Vec3 out = Vec3.atLowerCornerOf(m.facing().getNormal()); int before = o.revision(a);
            Tour.Face chest = o.faces(a, a).stream().filter(f -> f.normal().dot(out) > .9).max(java.util.Comparator.comparingInt(f -> f.w() * f.h())).orElseThrow();
            a.op("stroke", id, chest.id(), "0.15,0.2;0.85,0.35;0.2,0.6/0.5,0.1;0.5,0.9", 5); t.ticks(20); t.check(o.revision(a) > before, "strokes arrive"); o.synced(b, a); o.synced(c, a); o.shot(a, "strokes-hider"); near(m, "strokes-market"); o.editor(a, false);
        });
        o.step("matched-figure", () -> { Canvas m = art("market"); match(m); same(m, "figure-market"); beside(m, "matched-figure-market-side"); });
        o.step("block-in-the-audience", () -> {
            leave(); String key = ""; for (Tour.View w : o.find("barrel", (l, p) -> l.getBlockState(p).is(Blocks.BARREL), null).stream().limit(5).toList()) if ((key = o.copy(a, w)).contains("barrel")) break; t.check(key.contains("barrel"), "a barrel: " + key);
            Vec3 spawn = t.get(() -> Services.maps.arena().hiders().get(7).pos()); o.place(a, spawn, spawn.add(-3, .8, 0)); t.ticks(6); Canvas m = art("audience"); walk(front(m, .5, 2.4), "audience"); Vec3 at = on(m, .5, .45); alone(m, at); sink(m, at, "audience"); near(m, "white-block-audience"); match(m); same(m, "block-audience"); beside(m, "matched-block-audience-side");
        });
        o.step("empty-canvas", () -> { leave(); Canvas m = art("untitled_teal"); Vec3 at = on(m, .5, .4); Vec3 f = front(m, .5, 2.3); o.place(a, f, at); alone(m, at); sink(m, at, "teal"); near(m, "white-figure-teal"); match(m); same(m, "figure-teal"); beside(m, "matched-figure-teal-side"); });
        o.step("hide-for-the-hunt", () -> { leave(); Canvas m = art("market"); Vec3 at = on(m, .5, .32); o.place(a, front(m, .5, 2.3), at); alone(m, at); sink(m, at, "hunt"); match(m); });
        o.step("hunt", () -> { o.hunt(); t.ticks(70); b.op("settle", 12000); o.shot(b, "released-seeker"); });
        o.step("rope-before-every-picture", this::ropes);
        o.step("looks-from-the-rope", () -> {
            Canvas m = art("market"); Vec3 body = middle();
            for (double[] w : new double[][]{{.5, 0}, {.2, 1}, {.92, 2}}) { Vec3 q = need(stand(m, w[0], 1.97)); o.place(b, q, body); t.ticks(4); o.aim(b, body); b.op("settle", 6000); o.shot(b, "from-the-rope-" + (int) w[1] + "-seeker"); }
            t.log("SEEN " + t.get(() -> Services.view.viewTicks(a.player.getUUID()))); t.check(t.get(() -> Services.view.viewTicks(a.player.getUUID())) > 5, "time in view counts");
        });
        o.step("steps-out-in-the-hunt", () -> {
            o.place(b, need(stand(art("market"), .8, 5)), middle()); c.op("hud", "off"); c.op("track", t.get(() -> o.p(a).getId()), 3.2, 1, 150); o.tap(a, "space"); t.ticks(12); t.check(!o.locked(a), "out"); o.shot(a, "stepped-out-hider"); o.shot(c, "stepped-out-free"); Vec3 was = t.get(() -> o.p(a).position());
            Canvas m = art("market"); walk(front(m, .25, 2.4), "in-the-hunt"); t.check(t.get(() -> o.p(a).position()).distanceTo(was) > 1.5, "and moves"); sink(m, on(m, .25, .3), "again"); match(m); near(m, "second-place");
        });
        o.step("shot-in-the-picture", () -> {
            Canvas m = art("market"); o.place(b, need(stand(m, .3, 3.5)), middle()); t.ticks(6); o.aim(b, middle()); o.shot(b, "before-the-shot-seeker"); Vec3 n = Vec3.atLowerCornerOf(m.facing().getNormal()), look = middle().add(n.scale(1)); o.film(c, look.add(m.right().scale(4.5)).add(n.scale(1.2)).add(0, .8, 0), look, "before-the-shot-free"); t.ticks(42);
            o.pace(5); try { var f = c.go("burst", "shot-free", "0,1,2,3,5,7,10,14,20,28"); var g = b.go("burst", "shot-seeker", "0,1,2,4,7,12"); b.op("mouse", 0, "hold", 1); f.done(); g.done(); } finally { o.pace(20); }
            t.check(!t.get(() -> o.of(a).livingHider()), "the bullet passes the rope and hits"); t.ticks(60); o.shot(c, "body-free"); o.shot(b, "body-seeker"); o.shot(a, "found-hider");
        });
        o.step("cleanup", o::end);
    }

    // ---- pictures

    private Canvas art(String id) { return t.get(() -> Services.maps.canvases(o.level()).stream().filter(x -> x.id().endsWith(id)).findFirst().orElseThrow()); }
    /** Point of a picture, from its lower left corner, 0 to 1 each way. */
    private static Vec3 on(Canvas m, double x, double y) { return m.corner().add(m.right().scale(m.w() * x)).add(0, m.h() * y, 0); }
    /** Floor before a picture for a hider, as near to the wanted spot along it as the furniture allows. */
    private Vec3 front(Canvas m, double x, double out) {
        Vec3 at = t.get(() -> { for (int i = 0; i < 24; i++) { Vec3 p = on(m, x + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 * .25 / m.w(), 0).add(Vec3.atLowerCornerOf(m.facing().getNormal()).scale(out)); double y = floor(p.x, p.y + .8, p.z, .6, .9); if (!Double.isNaN(y)) return new Vec3(p.x, y, p.z); } return null; });
        t.check(at != null, "a place for a hider before " + m.id()); return at;
    }
    private Lock.Sunk sunk() { return t.get(() -> o.of(a).lock.map(Lock::sunk).orElse(null)); }
    private Vec3 middle() { return t.get(() -> { ServerPlayer p = o.p(a); BodyView w = BodyView.of(p); return Services.forms.origin(p, w, 1).add(0, Services.forms.height(w) * .55, 0); }); }
    private void leave() throws Exception { t.run(() -> Services.forms.unlock(o.of(a))); t.ticks(4); if (!o.form(a).equals("humanoid")) o.tap(a, "r"); }

    private Vec3 target;
    private void alone(Canvas m, Vec3 at) { target = at; view(m, 3); c.op("keep", "alone-3"); view(m, 6); c.op("keep", "alone-6"); }
    private void view(Canvas m, double dist) { c.op("hud", "off"); Vec3 e = target.add(Vec3.atLowerCornerOf(m.facing().getNormal()).scale(dist)); c.op("cam", e.x, e.y, e.z, target.x, target.y, target.z); c.op("settle", 12000); }
    private void near(Canvas m, String name) { view(m, 3); o.shot(c, name + "-free"); }
    /** From the rope line, 45 degrees and then as flat as the picture allows, from the side without a column between. */
    private void beside(Canvas m, String name) {
        Vec3 n = Vec3.atLowerCornerOf(m.facing().getNormal()), body = middle(); int i = 0;
        for (double side : new double[]{1.6, 3.6}) { Vec3 l = body.add(n.scale(1.5)).add(m.right().scale(-side)).add(0, .7, 0), r = l.add(m.right().scale(2 * side)), e = t.get(() -> free(l, body.add(n.scale(.3)))) ? l : r; o.film(c, e, body, name + "-" + i++ + "-free"); }
    }
    private boolean free(Vec3 eye, Vec3 at) { return o.level().clip(new net.minecraft.world.level.ClipContext(eye, at, net.minecraft.world.level.ClipContext.Block.VISUAL, net.minecraft.world.level.ClipContext.Fluid.NONE, o.p(a))).getType() == net.minecraft.world.phys.HitResult.Type.MISS; }
    private void sink(Canvas m, Vec3 at, String name) throws Exception {
        o.aim(a, at); a.op("key", "key.keyboard.left.shift", "down"); t.ticks(14); o.shot(a, "preview-" + name + "-hider"); a.op("key", "key.keyboard.left.shift", "up"); t.ticks(3); o.lock(a, "sinks"); t.check(sunk() != null && sunk().canvas().equals(m.id()), "into " + m.id() + ": " + sunk()); t.ticks(8); o.shot(a, "sunk-" + name + "-hider");
    }
    /** The front only: the sides have to follow by themselves. */
    private void match(Canvas m) throws Exception {
        o.editor(a, true); t.ticks(5); String said = a.op("fit", t.get(() -> o.p(a).getId()), m.texture().toString().replace("textures/", "").replace(".png", ""), String.format(Locale.ROOT, "%.4f,%.4f,%.4f", m.corner().x, m.corner().y, m.corner().z), m.right().x + "," + m.right().z, m.w() + "," + m.h());
        t.log("FIT " + said); t.check(said.endsWith(" 0 refused"), said); t.ticks(40); o.synced(b, a); o.synced(c, a); o.shot(a, "matched-" + m.id().replaceAll("[^a-z_]", "") + "-hider"); o.editor(a, false); t.ticks(4);
    }
    private void same(Canvas m, String name) {
        t.check(sunk() != null, "somebody is in the picture"); boolean good = true; String all = "";
        for (int far : new int[]{3, 6}) {
            view(m, far); c.op("keep", name + far); o.shot(c, "matched-" + name + "-" + far + "-free"); Vec3 r = m.right();
            Vec3 lo = target.subtract(r.scale(.8)).subtract(0, .7, 0), hi = target.add(r.scale(.8)).add(0, .7, 0); String s = c.op("diff", "alone-" + far, name + far, p(lo) + ";" + p(hi), "difference-" + name + "-" + far + "-free");
            t.log("DIFF " + name + " " + far + " " + s); all += s + "; "; String[] f = s.split("[= ]"); good &= Integer.parseInt(f[7]) <= 4;
        }
        t.check(good || pack, "no more than parallax: " + all);
        String white = c.op("white", t.get(() -> o.p(a).getId()), p(m.corner()), m.right().x + "," + m.right().z); t.check(white.startsWith("0 "), "no texel is left white, sides included: " + white);
    }
    private static String p(Vec3 p) { return String.format(Locale.ROOT, "%.3f,%.3f,%.3f", p.x, p.y, p.z); }

    // ---- ways

    /** Height of the floor below a point for a body of this size, NaN when there is none or no room. Server thread. */
    private double floor(double x, double y, double z, double w, double h) {
        var l = o.level(); double r = w / 2 - 1e-3; AABB box = new AABB(x - r, y, z - r, x + r, y + h, z + r);
        for (int i = 0; i < 40; i++) { if (!l.noCollision(null, box)) return i == 0 ? Double.NaN : box.minY + 1 / 16.0; box = box.move(0, -1 / 16.0, 0); }
        return Double.NaN;
    }

    /** A real walk with W along the shortest way, found on a grid of half blocks. */
    private void walk(Vec3 to, String name) throws Exception {
        List<Vec3> way = t.get(() -> {
            ServerPlayer p = o.p(a); double w = Math.max(.5, p.getBbWidth() + .15), h = p.getBbHeight() + .05; Vec3 from = p.position(); ArrayDeque<Vec3> open = new ArrayDeque<>(); Map<Long, Vec3> back = new HashMap<>(); Vec3 s = new Vec3(Math.floor(from.x * 2) / 2 + .25, from.y, Math.floor(from.z * 2) / 2 + .25); open.add(s); back.put(key(s), s); Map<Vec3, Vec3> prev = new HashMap<>();
            while (!open.isEmpty()) {
                Vec3 q = open.poll();
                if (q.multiply(1, 0, 1).distanceTo(to.multiply(1, 0, 1)) < .5) { List<Vec3> l = new ArrayList<>(); for (Vec3 x = q; x != null; x = prev.get(x)) l.add(x); Collections.reverse(l); return l; }
                for (double[] d : new double[][]{{.5, 0}, {-.5, 0}, {0, .5}, {0, -.5}}) {
                    double x = q.x + d[0], z = q.z + d[1], y = floor(x, q.y + .55, z, w, h); if (Double.isNaN(y) || q.y - y > 1 || from.distanceToSqr(x, y, z) > 40 * 40) continue;
                    Vec3 n = new Vec3(x, y, z); if (back.putIfAbsent(key(n), q) == null) { prev.put(n, q); open.add(n); }
                }
            }
            return List.<Vec3>of();
        });
        t.check(!way.isEmpty(), "there is a way to " + name); t.log("WAY " + name + " " + way.size() / 2 + " blocks"); double len = 0; boolean half = false; int i = 0;
        a.op("key", "key.keyboard.w", "down");
        try {
            for (int tries = 0; tries < 400 && i < way.size(); tries++) {
                Vec3 at = t.get(() -> o.p(a).position()); while (i < way.size() && way.get(i).multiply(1, 0, 1).distanceTo(at.multiply(1, 0, 1)) < .55) i++;
                if (i >= way.size()) break;
                Vec3 q = way.get(i); a.op("look", (float) Math.toDegrees(Math.atan2(-(q.x - at.x), q.z - at.z)), 12); t.ticks(1);
                if (!half && i > way.size() / 2) { half = true; o.shot(a, "walking-to-" + name + "-hider"); }
            }
        } finally { a.op("key", "key.keyboard.w", "up"); }
        t.ticks(5); t.check(i >= way.size(), "arrives, point " + i + " of " + way.size() + " at " + t.get(() -> o.p(a).position()));
    }
    private static long key(Vec3 p) { return BlockPos.asLong((int) Math.floor(p.x * 2), (int) Math.floor(p.y * 2), (int) Math.floor(p.z * 2)); }

    // ---- ropes

    private Vec3 need(Vec3 place) { t.check(place != null, "a place for the seeker"); return place; }
    /** A place for a standing seeker this far before the picture, on the floor or on furniture (crates stand close before the parcel), as near to the wanted spot along it as there is room. Null when there is none. */
    private Vec3 stand(Canvas m, double x, double out) {
        return t.get(() -> {
            Vec3 n = Vec3.atLowerCornerOf(m.facing().getNormal());
            for (double more : new double[]{0, .5, 1, 1.5, 2}) for (int i = 0; i < 24; i++) {
                double s = x + (i % 2 == 0 ? 1 : -1) * (i + 1) / 2 / 24.0; if (s < .03 || s > .97) continue;
                Vec3 p = on(m, s, 0).add(n.scale(out + more)); double y = Double.NaN; for (int up = 0; up < 4 && Double.isNaN(y); up++) y = floor(p.x, m.corner().y + .2 + up, p.z, .92, 2.72); if (Double.isNaN(y) || m.corner().y - y > 3) continue;
                Vec3 q = new Vec3(p.x, y, p.z); if (Services.maps.ropes(o.level()).stream().noneMatch(r -> r.intersects(new AABB(q.x - .44, q.y + .1, q.z - .44, q.x + .44, q.y + 2.6, q.z + .44)))) return q;
            }
            return null;
        });
    }

    /** Runs at every picture of the museum from the front, then along the rope both ways. The eyes never come nearer than the rope lets them. */
    private void ropes() throws Exception {
        List<String> bad = new ArrayList<>(); int n = 0;
        for (Canvas m : t.get(() -> Services.maps.canvases(o.level()))) {
            Vec3 s = stand(m, .5, 2.6); if (s == null) { bad.add(m.id() + ": no place to stand before it"); continue; }
            Vec3 out = Vec3.atLowerCornerOf(m.facing().getNormal()), at = new Vec3(s.x, m.corner().y + m.h() / 2, s.z).subtract(out.scale(5)); o.place(b, s, at); double least = 99;
            b.op("key", "key.keyboard.w", "down");
            try {
                for (int i = 0; i < 9; i++) { t.ticks(2); least = Math.min(least, before(m)); if (i == 6 && n % 5 == 0) o.shot(b, "rope-" + m.id().replaceAll("[^a-z_]", "") + "-seeker"); }
                for (String k : new String[]{"d", "a"}) { b.op("key", "key.keyboard." + k, "down"); try { for (int i = 0; i < 6; i++) { t.ticks(2); least = Math.min(least, before(m)); } } finally { b.op("key", "key.keyboard." + k, "up"); } }
            } finally { b.op("key", "key.keyboard.w", "up"); }
            n++; double end = before(m); t.log(String.format(Locale.ROOT, "ROPE %s: nearest eye %.2f, stopped at %.2f", m.id(), least, end)); if (least < 1.44) bad.add(m.id() + ": " + least); if (n % 10 == 0) b.op("settle", 4000);
        }
        t.check(n >= 30 && bad.isEmpty(), n + " pictures, " + bad);
    }
    /** Distance of the seeker's eyes from the picture's plane while they are level with some part of it, else far. */
    private double before(Canvas m) {
        return t.get(() -> { Vec3 d = o.p(b).getEyePosition().subtract(m.corner()); double x = d.dot(m.right()); return x < -.45 || x > m.w() + .45 ? 99 : d.dot(Vec3.atLowerCornerOf(m.facing().getNormal())); });
    }
}
