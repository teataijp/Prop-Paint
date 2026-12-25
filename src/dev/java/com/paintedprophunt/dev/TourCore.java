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
        furnace = o.findSide("furnace front", (l, p, d) -> l.getBlockState(p).getBlock() instanceof FurnaceBlock && l.getBlockState(p).getValue(AbstractFurnaceBlock.FACING) == d);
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
        BlockPos floor = o.open(6, 6).offset(3, 0, 3); Vec3 feet = Vec3.atBottomCenterOf(floor);
        o.place(a, feet, feet.add(0, .8, 5)); t.ticks(5);
        o.editor(a, true); t.ticks(10); o.shot(a, "editor-open");
        // turn the editor camera until the front is in sight
        Tour.Face f = front();
        for (int i = 0; i < 24 && (i == 0 || !visible(f)); i++) { if (i % 4 == 0) { a.op("cursor", .5, .75); a.op("scroll", -1); } a.op("drag", 1, ".5,.75;.6,.76", 4); t.ticks(2); }
        t.check(visible(f), "dragging with the right button brings the front into view"); f = front(); t.ticks(5);
        int id = t.get(() -> o.p(a).getId()); Vec3 n = f.normal(), mid = f.centre(), eye = o.see(mid, n, 2.4);
        b.op("hud", "off"); b.op("cam", eye.x, eye.y, eye.z, mid.x, mid.y - .1, mid.z); b.op("settle", 8000); o.shot(b, "live-0-white");
        // one long slow drag, seen while the button is still down
        o.mustClick(a, "pencil"); o.swatch(a, 0x7f7f7f);
        var drag = a.go("stroke", id, f.id(), ".1,.15;.9,.15;.9,.35;.1,.35;.1,.55;.9,.55", 12);
        int live = 0; for (int i = 0; i < 8; i++) { t.ticks(4); String s = o.seen(b, a); if (!s.endsWith("|none") && live++ == 0) o.shot(b, "live-1-mid-stroke"); }
        drag.done(); t.ticks(5); o.shot(a, "editor-first-stroke");
        t.check(live > 0, "the second client saw paint while the button was still down");
        var film = b.go("burst", "live-2-painting", "100,200,320,460");
        o.copyPicture(a, id, f, "minecraft:block/furnace_front"); film.done(); o.shot(a, "editor-painted");
        art = o.painting(a);
        t.check(art.split(" ").length == 1 && art.startsWith(f.id() + ":"), "only the front " + f.id() + " is painted: " + art);
        o.synced(b, a); o.synced(a, a); o.shot(b, "live-3-done");
        o.editor(a, false);
        t.check(o.painting(a).equals(art), "closing the editor keeps the paint"); o.shot(a, "painted-own-view");
    }
    /** The front keeps its paint whichever way the block was turned since. */
    private Tour.Face front() { return o.face(o.faces(a, a), facing()); }
    private boolean visible(Tour.Face f) { try { for (double[] q : new double[][]{{.03, .03}, {.97, .03}, {.03, .97}, {.97, .97}}) a.op("point", t.get(() -> o.p(a).getId()), f.id(), q[0], q[1]); return true; } catch (AssertionError e) { return false; } }

    private void back() throws Exception {
        wearing(); walk("walk", front());
    }
    /** Around the disguise from its painted front to its back. */
    private void walk(String name, Tour.Face f) {
        Vec3 n = f.normal(), mid = t.get(() -> o.p(a).position()).add(0, .5, 0);
        int i = 0; for (int deg : new int[]{0, 45, 90, 135, 180}) { Vec3 d = n.yRot((float) Math.toRadians(deg)); o.film(b, o.see(mid, d, 2.8), mid, name + "-" + i++ + "-" + (deg == 0 ? "front" : deg == 180 ? "white-back" : deg)); }
    }

    /** A wall with free floor in front of it; the furnace has to end up in the floor cell against it. */
    private void lock() throws Exception {
        wearing();
        Tour.View w = o.findSide("wall with free floor in front of it", (l, p, d) -> l.getBlockState(p).isCollisionShapeFullBlock(l, p) && l.getBlockState(p.above()).isCollisionShapeFullBlock(l, p.above())
                && l.getBlockState(p.relative(d)).isAir() && o.free(l, p.relative(d), 2) && o.free(l, p.relative(d, 2), 2) && o.free(l, p.relative(d, 3), 2));
        BlockPos cell = BlockPos.containing(w.target()).relative(w.face()); // target is the middle of the wall block
        if (a.state("editor").equals("true")) o.editor(a, false);
        o.place(a, Vec3.atBottomCenterOf(cell.relative(w.face(), 2)), w.target()); o.aim(a, w.target().relative(w.face(), .5));
        long pressed = t.get(() -> (long) t.server.getTickCount()); a.op("key", "key.keyboard.left.shift", "down"); t.ticks(12); o.shot(a, "lock-progress");
        long held = t.get(() -> t.server.getTickCount() - pressed); boolean early = o.locked(a); // a slow picture may take longer than the lock itself
        if (held < 38) t.check(!early, "no lock after only " + held + " ticks"); else { t.log("the picture took " + held + " ticks, early release not tested here"); if (early) { a.op("key", "key.keyboard.left.shift", "up"); o.tap(a, "w"); o.place(a, Vec3.atBottomCenterOf(cell.relative(w.face(), 2)), w.target()); o.aim(a, w.target().relative(w.face(), .5)); } }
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
        // a real furnace beside it for comparison, only for the picture
        BlockPos next = t.get(() -> { for (Direction d : new Direction[]{w.face().getClockWise(), w.face().getCounterClockWise()}) if (o.level().getBlockState(cell.relative(d)).isAir() && !o.p(a).getBoundingBox().intersects(new net.minecraft.world.phys.AABB(cell.relative(d)))) return cell.relative(d); return null; });
        if (next != null) {
            t.run(() -> o.level().setBlockAndUpdate(next, Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, w.face())));
            Vec3 both = mid.add(Vec3.atCenterOf(next)).scale(.5); o.film(b, o.see(both, n, 2.6), both, "locked-beside-a-real-furnace"); o.film(b, o.see(both, n.add(side.scale(next.equals(cell.relative(w.face().getClockWise())) ? 1.2 : -1.2)), 2.8), both, "locked-beside-a-real-furnace-angled");
            t.run(() -> o.level().setBlockAndUpdate(next, Blocks.AIR.defaultBlockState()));
        }
        o.film(b, o.see(mid, n, 3), mid, "locked-front"); o.film(b, o.see(mid, side.add(n.scale(.4)), 2.6), mid, "locked-white-side");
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
        Vec3 target = o.opposite(b, a, 4); t.ticks(42); o.aim(b, target);
        Vec3 shot = target.subtract(t.get(() -> o.p(b).getEyePosition())).multiply(1, 0, 1).normalize(), look = target, eye = o.see(look, new Vec3(-shot.z, 0, shot.x).subtract(shot.scale(.6)), 4.5);
        // the shooter still aims with its own camera while this one films from the side
        b.op("hud", "off"); b.op("cam", eye.x, eye.y, eye.z, look.x, look.y, look.z); b.op("settle", 6000);
        o.pace(4);
        var x = a.go("burst", "hit-victim", "0,2,4,8,14,20"); var y = b.go("burst", "hit-side", "0,1,2,3,4,6,8,11,15,20,30");
        b.op("mouse", 0, "hold", 1);
        t.until(30, "the hit eliminates the hider", () -> !o.of(a).alive);
        x.done(); y.done(); o.pace(20);
        t.check(b.state("body.Actor").split(",")[1].equals("false"), "the seeker's client knows it");
    }

    private Vec3 lying() { return t.get(() -> { for (int i = 0; i < 64; i++) { var r = com.paintedprophunt.remains.RemainsServer.INSTANCE.rest(i); if (r != null) return r.torso(); } return null; }); }

    private void stays() throws Exception {
        o.needPhase(Phase.HUNT);
        if (t.get(() -> o.of(a).alive)) throw new DevMod.Skip("nobody was eliminated");
        o.need(Services.remains, "remains");
        t.check(t.get(() -> Services.remains.count()) == 1, "one body"); t.ticks(100);
        Vec3 at = lying(); t.check(at != null, "the server knows where it lies"); Vec3 from = t.get(() -> o.p(b).position());
        t.log("body lies " + at + ", " + String.format("%.1f", at.distanceTo(from)) + " blocks from the shooter");
        Vec3 up = at.add(0, .3, 0), side = o.see(up, from.subtract(at), 3);
        o.film(b, side, up, "body-5s"); o.shot(a, "eliminated-view");
        a.op("cam", side.x, side.y, side.z, up.x, up.y, up.z); t.ticks(5); o.shot(a, "body-seen-by-its-owner"); a.op("cam", "off");
        a.op("mouse", 1, "hold", 1); t.ticks(10); // another spectate target must not move anything
        t.ticks(300);
        t.check(t.get(() -> Services.remains.count()) == 1, "still exactly one body after 20 seconds"); t.near(lying().distanceTo(at), 0, .6, "it has not moved");
        o.film(b, side, up, "body-20s");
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
        Vec3 p = m.pos(), d = Vec3.directionFromRotation(0, m.yaw());
        o.film(b, p.add(d.scale(4.5)).add(1, 1.6, 0), p.add(1, .9, 0), "gallery"); o.film(b, p.add(d.scale(9)).add(7, 4, 0), p.add(5, 1, 0), "gallery-row"); o.shot(a, "back-in-lobby");
    }
}
