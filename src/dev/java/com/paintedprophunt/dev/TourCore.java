package com.paintedprophunt.dev;

import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

/**
 * Milestone 2, the central joke, with two real clients: copy a furnace, paint only its front with the mouse, watch it live from the second
 * client, walk around to the white back, lock flush to a wall, a shot stopped by a wall, a hit, the body that stays, and the final painting.
 */
final class TourCore implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b;
    private Tour.View furnace; private String art = "none", key = "";

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b;
        o.step("match", () -> { o.match(b, 1); o.both("prepare-hider", "prepare-seeker"); });
        o.step("copy-furnace", this::copy);
        o.step("paint-front", this::paint);
        o.step("white-back", this::back);
        o.step("lock-flush", this::lock);
        o.step("release", () -> { o.needPhase(Phase.PREPARE); var x = a.go("burst", "release-hider", "10,30,50,70,85"); var y = b.go("burst", "release-seeker", "10,30,50,70,85"); o.hunt(); x.done(); y.done(); });
        o.step("shot-blocked-by-wall", this::blocked);
        o.step("hit", this::hit);
        o.step("body-stays", this::stays);
        o.step("results", this::results);
        o.step("gallery", this::gallery);
        o.step("cleanup", o::end);
    }

    private void alive() { if (!t.get(() -> o.of(a) != null && o.of(a).livingHider())) throw new DevMod.Skip("Actor is not a living hider"); }
    private void wearing() { alive(); if (!o.form(a).contains("furnace")) throw new DevMod.Skip("Actor is not a furnace"); }
    private Direction facing() { return t.get(() -> { Participant p = o.of(a); return p.appearance.anchor().getValue(BlockStateProperties.HORIZONTAL_FACING); }); }

    private void copy() throws Exception {
        o.needPhase(Phase.PREPARE); alive(); o.need(Services.forms, "form");
        furnace = o.find("furnace seen from its front", (l, p) -> l.getBlockState(p).getBlock() instanceof FurnaceBlock, null).stream()
                .filter(v -> v.face() == t.get(() -> o.level().getBlockState(BlockPos.containing(v.target())).getValue(AbstractFurnaceBlock.FACING))).findFirst()
                .orElseThrow(() -> new AssertionError("no furnace whose front can be reached"));
        var before = t.get(() -> o.level().getBlockState(BlockPos.containing(furnace.target())));
        key = o.copy(a, furnace);
        t.check(key.equals("block/minecraft:furnace"), "a right click copies the furnace, now " + key);
        t.check(t.get(() -> o.level().getBlockState(BlockPos.containing(furnace.target()))).equals(before), "the original is still there");
        t.ticks(10); o.shot(a, "copied-own-view");
        o.track(b, t.get(() -> o.p(a)), 3, 1.2, 25); t.ticks(6); o.shot(b, "copied-second-client");
        String seen = b.state("body.Actor"); t.check(seen.contains("furnace"), "the second client knows the form: " + seen);
    }

    private void paint() throws Exception {
        wearing(); o.need(Services.paint, "paint");
        BlockPos floor = o.open(5, 5).offset(2, 0, 2); Vec3 feet = Vec3.atBottomCenterOf(floor);
        o.place(a, feet, feet.add(0, .8, 5)); t.ticks(5);
        Direction front = facing(); Vec3 n = Vec3.atLowerCornerOf(front.getNormal());
        o.editor(a, true); t.ticks(10); o.shot(a, "editor-open");
        t.log("editor controls: " + a.op("widgets").replace('\n', ' '));
        // turn the editor camera until the front is in sight
        Tour.Face f = o.face(o.faces(a, a), front);
        for (int i = 0; i < 24 && !visible(f); i++) a.op("drag", 1, ".5,.12;.62,.14", 4);
        t.check(visible(f), "dragging with the right button brings the front into view");
        o.click(a, "pencil");
        if (!o.click(a, "#7f7f7f", "grey", "gray", "swatch.*12[0-9]$")) t.log("no swatch found by name, painting with the current colour");
        for (int i = 0; i < 7; i++) a.op("key", "key.keyboard.right.bracket", "hold", 1);
        int id = t.get(() -> o.p(a).getId());
        o.track(b, t.get(() -> o.p(a)), 2.6, .8, 0); // a second viewer, live
        b.op("cam", feet.x + n.x * 2.6, feet.y + 1.4, feet.z + n.z * 2.6, feet.x, feet.y + .5, feet.z); t.ticks(4); o.shot(b, "live-0");
        o.pace(6);
        var drag = a.go("stroke", id, f.id(), ".1,.15;.9,.15;.9,.35;.1,.35;.1,.55;.9,.55", 5);
        int live = 0; for (int i = 0; i < 6; i++) { t.ticks(5); String s = o.seen(b, a); if (!s.endsWith("|none")) { live++; if (live == 1) o.shot(b, "live-mid-stroke"); } }
        drag.done(); o.pace(20); t.ticks(8);
        t.check(!o.painting(a).equals("none"), "the drag reached the server's painting");
        a.op("stroke", id, f.id(), ".3,.75;.7,.75;.7,.9;.3,.9", 3); t.ticks(8);
        art = o.painting(a);
        t.check(art.split(" ").length == 1 && art.startsWith(f.id() + ":"), "only the front " + f.id() + " is painted: " + art);
        t.check(live > 0, "the second client saw paint while the button was still down");
        o.synced(b, a); o.synced(a, a);
        o.both("painted-editor", "live-after");
        o.editor(a, false);
        t.check(o.painting(a).equals(art), "closing the editor keeps the paint");
    }
    private boolean visible(Tour.Face f) { try { a.op("point", t.get(() -> o.p(a).getId()), f.id(), .1, .1); a.op("point", t.get(() -> o.p(a).getId()), f.id(), .9, .9); return true; } catch (AssertionError e) { return false; } }

    private void back() throws Exception {
        wearing();
        Vec3 at = t.get(() -> o.p(a).position()), n = Vec3.atLowerCornerOf(facing().getNormal()), side = new Vec3(-n.z, 0, n.x), mid = at.add(0, .5, 0);
        o.film(b, mid.add(n.scale(2.6)).add(0, .7, 0), mid, "walk-1-front");
        o.film(b, mid.add(side.scale(2.6)).add(n.scale(.8)).add(0, .7, 0), mid, "walk-2-side");
        o.film(b, mid.add(n.scale(-2.6)).add(side.scale(.5)).add(0, .7, 0), mid, "walk-3-white-back");
    }

    /** A wall with free floor in front of it; the furnace has to end up in the floor cell against it. */
    private void lock() throws Exception {
        wearing();
        Tour.View w = o.find("wall with a free floor cell", (l, p) -> {
            if (!l.getBlockState(p).isCollisionShapeFullBlock(l, p) || !l.getBlockState(p.above()).isCollisionShapeFullBlock(l, p.above())) return false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (o.free(l, p.relative(d), 2) && o.free(l, p.relative(d, 2), 2) && o.free(l, p.relative(d, 3), 2)) return true;
            return false;
        }, null).stream().filter(v -> v.face().getAxis().isHorizontal() && t.get(() -> o.free(o.level(), BlockPos.containing(v.target()).relative(v.face()), 2) && o.free(o.level(), BlockPos.containing(v.target()).relative(v.face(), 3), 2))).findFirst().orElseThrow(() -> new AssertionError("no such wall"));
        BlockPos cell = BlockPos.containing(w.target()).relative(w.face());
        o.place(a, Vec3.atBottomCenterOf(cell.relative(w.face(), 2)), w.target()); o.aim(a, w.target().relative(w.face(), .5));
        a.op("key", "key.keyboard.left.shift", "down"); t.ticks(25); o.shot(a, "lock-progress");
        t.check(!o.locked(a) || t.get(() -> t.server.tickRateManager().tickrate()) != 20, "no lock before two seconds");
        a.op("key", "key.keyboard.left.shift", "up"); t.ticks(5); t.check(!o.locked(a), "an early release cancels");
        o.lock(a, "lock on the wall after 2 seconds");
        var lock = t.get(() -> o.of(a).lock.orElseThrow());
        t.check(lock.cell().equals(cell), "locked cell " + lock.cell() + ", wanted " + cell);
        Vec3 at = t.get(() -> o.p(a).position()); t.near(at.x, cell.getX() + .5, .001, "flush x"); t.near(at.y, cell.getY(), .001, "flush y"); t.near(at.z, cell.getZ() + .5, .001, "flush z");
        for (int i = 0; i < 4 && facing() != w.face(); i++) o.tap(a, "d");
        t.check(facing() == w.face(), "D turns the front away from the wall");
        t.check(o.painting(a).equals(art) || art.equals("none"), "turning keeps the paint");
        o.shot(a, "locked-own-view");
        Vec3 mid = Vec3.atCenterOf(cell), n = Vec3.atLowerCornerOf(w.face().getNormal()), side = new Vec3(-n.z, 0, n.x);
        o.film(b, mid.add(n.scale(3)).add(0, .6, 0), mid, "locked-front"); o.film(b, mid.add(side.scale(1.8)).add(n.scale(1.8)).add(0, 1, 0), mid, "locked-white-side");
    }

    private void blocked() throws Exception {
        o.needPhase(Phase.HUNT); alive(); o.need(Services.seekers, "seeker");
        cmdTime(); Vec3 target = o.opposite(b, a, 5); o.aim(b, target); o.shot(b, "seeker-aims");
        Vec3 from = t.get(() -> o.p(b).position()), d = target.subtract(from).multiply(1, 0, 1).normalize();
        BlockPos mid = BlockPos.containing(from.add(d.scale(2.2)));
        java.util.Map<BlockPos, net.minecraft.world.level.block.state.BlockState> old = new java.util.LinkedHashMap<>();
        t.run(() -> { for (int x = -1; x <= 1; x++) for (int y = 0; y < 4; y++) for (int z = -1; z <= 1; z++) { BlockPos q = mid.offset(x, y, z); if (Vec3.atCenterOf(q).subtract(from).multiply(1, 0, 1).dot(d) > 1.6 && o.level().getBlockState(q).isAir() && !o.p(a).getBoundingBox().inflate(.1).intersects(new net.minecraft.world.phys.AABB(q))) { old.put(q, o.level().getBlockState(q)); o.level().setBlockAndUpdate(q, Blocks.GLASS.defaultBlockState()); } } });
        try {
            t.ticks(10); for (int i = 0; i < 4; i++) b.op("scroll", -1); t.ticks(10); o.aim(b, target);
            var y = b.go("burst", "blocked", "0,1,2,4"); b.op("mouse", 0, "hold", 2); y.done(); t.ticks(10);
            t.check(t.get(() -> o.of(a).alive), "a glass wall between muzzle and hider stops the shot although the camera sees the hider");
        } finally { t.run(() -> old.forEach((q, s) -> o.level().setBlockAndUpdate(q, s))); }
        for (int i = 0; i < 4; i++) b.op("scroll", 1);
        t.ticks(40);
    }
    private void cmdTime() { o.cmd(a, "paint time set 600"); }

    private void hit() throws Exception {
        o.needPhase(Phase.HUNT); alive(); o.need(Services.seekers, "seeker");
        art = o.painting(a); key = o.form(a);
        Vec3 target = o.opposite(b, a, 4); t.ticks(40); o.aim(b, target);
        o.pace(5);
        var x = a.go("burst", "hit-victim", "0,2,4,8,14,20"); var y = b.go("burst", "hit-seeker", "0,2,4,8,14,20");
        b.op("mouse", 0, "hold", 2);
        t.until(30, "the hit eliminates the hider", () -> !o.of(a).alive);
        x.done(); y.done(); o.pace(20);
        t.check(b.state("body.Actor").split(",")[1].equals("false"), "the seeker's client knows it");
    }

    private void stays() throws Exception {
        o.needPhase(Phase.HUNT);
        if (t.get(() -> o.of(a).alive)) throw new DevMod.Skip("nobody was eliminated");
        o.need(Services.remains, "remains");
        t.check(t.get(() -> Services.remains.count()) == 1, "one body");
        Vec3 at = t.get(() -> o.p(b).position()); t.ticks(60);
        o.film(b, at.add(2, 5, 2), at.add(b.player.getLookAngle().multiply(4, 0, 4)), "body-3s"); o.shot(a, "eliminated-view");
        t.ticks(300);
        t.check(t.get(() -> Services.remains.count()) == 1, "still exactly one body after 15 seconds");
        o.film(b, at.add(2, 5, 2), at.add(b.player.getLookAngle().multiply(4, 0, 4)), "body-18s");
    }

    private void results() throws Exception {
        o.needPhase(Phase.HUNT);
        o.cmd(a, "paint skip"); t.until(200, "results", () -> Services.game.phase() == Phase.RESULTS); t.ticks(20);
        for (RealClient x : o.clients()) {
            String[] r = x.op("resultsum", a.player.getUUID()).split("\\|");
            t.log(x.name() + " results: " + String.join(" | ", r));
            if (t.get(() -> o.of(a) != null && !o.of(a).alive)) t.check(r.length == 4 && r[0].equals(key) && r[1].equals(art), "results show the last accepted paint " + art);
        }
        o.both("results-a", "results-b"); t.ticks(40); o.shot(a, "results-turned");
    }

    private void gallery() throws Exception {
        o.needPhase(Phase.RESULTS);
        RealClient h = a.state("host").equals("true") ? a : b; o.mustClick(h, "continue");
        t.until(400, "lobby after Continue", () -> Services.game.phase() == Phase.LOBBY);
        for (RealClient x : o.clients()) x.op("settle", 30000);
        var desk = t.get(() -> Services.maps.desk()); if (desk == null) throw new DevMod.Skip("no desk");
        var m = desk.markers().get("exhibit_0"); if (m == null) throw new DevMod.Skip("the desk has no exhibit_0 marker");
        Vec3 p = m.pos(), d = desk.bounds().getCenter().subtract(p).multiply(1, 0, 1).normalize();
        o.film(b, p.add(d.scale(5)).add(0, 2.5, 0), p.add(0, 1, 0), "gallery"); o.shot(a, "back-in-lobby");
    }
}
