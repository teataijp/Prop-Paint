package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** What players do with each other's bodies: the lock preview, stacking, standing on a disguise, the seeker's outline at cover, and measured time in view. */
final class TourPlay implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b; private BlockPos floor;

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b;
        o.step("match-two-hiders", () -> { o.match(null, 1); floor = o.open(7, 7); });
        o.step("lock-preview", this::preview);
        o.step("stack", this::stack);
        o.step("support-leaves", this::falls);
        o.step("stand-on-disguised-stair", this::stair);
        o.step("cleanup", o::end);
        o.step("match-seeker", () -> { o.match(b, 1); o.hunt(); floor = o.open(7, 9); });
        o.step("outline-ends-at-cover", this::outline);
        o.step("time-in-view", this::inView);
        o.step("cleanup", o::end);
    }

    private void ready(Phase p) { o.needPhase(p); if (floor == null) throw new DevMod.Skip("no open floor"); }
    private String wear(RealClient x, String what, java.util.function.Predicate<BlockState> s) throws Exception { return o.copy(x, o.find(what, (l, p) -> s.test(l.getBlockState(p)))); }
    private void walkTo(RealClient x, BlockPos cell, Vec3 look) throws InterruptedException { o.place(x, Vec3.atBottomCenterOf(cell), look); }

    private void preview() throws Exception {
        ready(Phase.PREPARE); wear(a, "bookshelf", s -> s.is(Blocks.BOOKSHELF));
        BlockPos cell = floor.offset(3, 0, 5); Vec3 at = Vec3.atBottomCenterOf(cell), from = Vec3.atBottomCenterOf(floor.offset(3, 0, 2)); o.place(a, from, at); o.aim(a, at);
        Vec3 eye = o.see(at.add(0, .5, 0), new Vec3(1, 0, -.4), 3.5); b.op("hud", "off"); b.op("cam", eye.x, eye.y, eye.z, at.x, at.y + .5, at.z); b.op("settle", 6000);
        List<Vec3> line = new ArrayList<>(); for (double u = .06; u < .95; u += .04) line.add(Vec3.atLowerCornerOf(cell).add(u, 0.01, .5));
        o.shot(a, "preview-before"); int[] clean = o.pixels(b, line);
        a.op("key", "key.keyboard.left.shift", "down");
        try { t.ticks(18); o.both("preview-own-view", "preview-second-client"); int[] during = o.pixels(b, line); int differ = 0; for (int i = 0; i < clean.length; i++) if (Math.abs(Tour.luma(clean[i]) - Tour.luma(during[i])) > 12) differ++; t.check(differ <= 1, "the other client sees nothing of the preview, " + differ + " points changed"); }
        finally { a.op("key", "key.keyboard.left.shift", "up"); }
        t.ticks(6); t.check(!o.locked(a), "let go before two seconds");
        // a place that cannot be taken: the cell of a real block that stands there
        BlockPos busy = floor.offset(3, 0, 4); t.run(() -> { o.level().setBlockAndUpdate(busy, Blocks.STONE_BRICK_SLAB.defaultBlockState()); });
        try { Vec3 side = Vec3.atBottomCenterOf(busy).add(0, .25, -.5); o.aim(a, side); a.op("key", "key.keyboard.left.shift", "down"); t.ticks(14); o.shot(a, "preview-on-a-slab"); } finally { a.op("key", "key.keyboard.left.shift", "up"); t.run(() -> o.level().setBlockAndUpdate(busy, Blocks.AIR.defaultBlockState())); }
    }

    private void stack() throws Exception {
        ready(Phase.PREPARE); BlockPos cell = floor.offset(3, 0, 4);
        t.check(wear(b, "furnace", s -> s.is(Blocks.FURNACE)).contains("furnace"), "Camera is a furnace"); walkTo(b, cell.offset(0, 0, -2), Vec3.atBottomCenterOf(cell)); o.aim(b, Vec3.atBottomCenterOf(cell)); o.lock(b, "the lower cube locks");
        t.check(t.get(() -> o.of(b).lock.orElseThrow().cell()).equals(cell), "in the cell aimed at");
        wear(a, "bookshelf", s -> s.is(Blocks.BOOKSHELF)); walkTo(a, cell.offset(0, 0, -2), Vec3.atCenterOf(cell));
        o.editor(a, true); int id = t.get(() -> o.p(a).getId()); o.mustClick(a, "fill"); o.swatch(a, 0xB08040); a.op("drag", 1, ".5,.75;.52,.75", 2); a.op("cursor", .5, .5); a.op("mouse", 0, "hold", 1); t.ticks(8); o.editor(a, false); t.check(!o.painting(a).equals("none"), "the upper cube is painted");
        Vec3 top = Vec3.atBottomCenterOf(cell.above()); o.aim(a, top); o.shot(a, "stack-aim");
        a.op("key", "key.keyboard.left.shift", "down"); t.ticks(15); o.shot(a, "stack-preview"); a.op("key", "key.keyboard.left.shift", "up"); t.ticks(5);
        o.lock(a, "locks on top of the other player's cube, from the floor"); t.check(t.get(() -> o.of(a).lock.orElseThrow().cell()).equals(cell.above()), "one cell above the other");
        o.film(a, o.see(top, new Vec3(1, 0, -1), 3.4), top, "stacked");
    }

    private void falls() throws Exception {
        ready(Phase.PREPARE); if (!o.locked(a) || !o.locked(b)) throw new DevMod.Skip("nothing is stacked");
        double y = t.get(() -> o.p(a).getY()); o.tap(b, "w"); t.ticks(5); t.check(!o.locked(b), "W lets go below"); t.until(40, "the upper cube lets go and comes down", () -> o.of(a).lock.isEmpty() && o.p(a).getY() < y - .4); t.ticks(10);
        Vec3 m = t.get(() -> o.p(a).position()).add(0, .4, 0); o.film(a, o.see(m, new Vec3(1, 0, -1), 3.4), m, "fallen");
    }

    private void stair() throws Exception {
        ready(Phase.PREPARE); String key = wear(b, "stairs", s -> s.getBlock() instanceof StairBlock && s.getValue(StairBlock.HALF) == net.minecraft.world.level.block.state.properties.Half.BOTTOM); t.check(key.contains("stairs"), "Camera is a stair: " + key);
        BlockPos cell = floor.offset(3, 0, 4); walkTo(a, floor, Vec3.atCenterOf(cell)); // out of the way
        walkTo(b, cell.offset(0, 0, -2), Vec3.atBottomCenterOf(cell)); o.aim(b, Vec3.atBottomCenterOf(cell)); o.lock(b, "the stair locks");
        Direction up = t.get(() -> o.of(b).appearance.anchor().getValue(StairBlock.FACING)); BlockPos low = cell.relative(up.getOpposite(), 2);
        if (!o.form(a).equals("humanoid")) o.tap(a, "r");
        Vec3 beyond = Vec3.atBottomCenterOf(cell.relative(up, 4)).add(0, .8, 0); walkTo(a, low, beyond); double y = t.get(() -> o.p(a).getY());
        double fake = climb(y, cell, up, "disguised");
        // the same walk on a real stair of the same state is the measure
        BlockState real = t.get(() -> o.of(b).appearance.anchor()); BlockPos next = cell.relative(up.getClockWise(), 2); t.run(() -> o.level().setBlockAndUpdate(next, real)); double wanted;
        try { walkTo(a, next.relative(up.getOpposite(), 2), Vec3.atBottomCenterOf(next.relative(up, 4)).add(0, .8, 0)); wanted = climb(y, next, up, "real"); } finally { t.run(() -> o.level().setBlockAndUpdate(next, Blocks.AIR.defaultBlockState())); }
        t.check(wanted > .95, "the tour itself can walk up a real stair, climbed " + wanted); t.near(fake, wanted, .05, "a disguised stair is climbed like a real one");
        Vec3 on = Vec3.atBottomCenterOf(cell).add(Vec3.atLowerCornerOf(up.getNormal()).scale(.25)).add(0, 1, 0); o.place(a, on, beyond); t.ticks(20); t.near(t.get(() -> o.p(a).getY()), cell.getY() + 1, .05, "stands on it");
        o.film(a, o.see(Vec3.atCenterOf(cell).add(0, .4, 0), new Vec3(up.getClockWise().getStepX(), 0, up.getClockWise().getStepZ()), 3.4), Vec3.atCenterOf(cell).add(0, .4, 0), "standing-on-a-stair");
    }

    private double climb(double y, BlockPos cell, Direction up, String what) throws InterruptedException {
        t.ticks(10); Vec3 from = t.get(() -> o.p(a).position()); double best = 0; a.op("key", "key.keyboard.w", "down");
        try { for (int i = 0; i < 40 && best < .95; i++) { t.ticks(1); best = Math.max(best, t.get(() -> o.p(a).getY()) - y); } } finally { a.op("key", "key.keyboard.w", "up"); }
        Vec3 to = t.get(() -> o.p(a).position()); t.log("CLIMB " + what + ": from " + from + " to " + to + ", stair " + cell + " rising " + up + ", up " + best + ", yaw " + a.state("yaw")); o.shot(a, "climb-" + what); return best;
    }

    private Map<BlockPos, BlockState> wall(List<BlockPos> at) { Map<BlockPos, BlockState> old = new LinkedHashMap<>(); t.run(() -> at.forEach(q -> { old.put(q, o.level().getBlockState(q)); o.level().setBlockAndUpdate(q, Blocks.WHITE_CONCRETE.defaultBlockState()); })); return old; }
    private void restore(Map<BlockPos, BlockState> old) { t.run(() -> old.forEach((q, s) -> o.level().setBlockAndUpdate(q, s))); }

    /** A seeker half behind a white pillar: no outline colour on the pillar, but some beside it. */
    private void outline() throws Exception {
        ready(Phase.HUNT); BlockPos p = floor.offset(3, 0, 5); var old = wall(List.of(p, p.above(), p.above(2), p.above(3)));
        try {
            o.place(b, Vec3.atBottomCenterOf(p.offset(0, 0, 1)).add(.75, 0, .3), Vec3.atBottomCenterOf(p.offset(0, 1, -4))); o.place(a, Vec3.atBottomCenterOf(p.offset(0, 0, -4)), Vec3.atCenterOf(p.above()));
            Vec3 at = Vec3.atCenterOf(p.above()).add(.4, .2, 0), eye = Vec3.atCenterOf(p.offset(0, 1, -4)).add(0, .3, 0); o.film(a, eye, at, "outline-half-covered");
            List<Vec3> front = new ArrayList<>(), beside = new ArrayList<>();
            for (double y = .1; y < 2.9; y += .1) { for (double x = .5; x < .92; x += .02) front.add(Vec3.atLowerCornerOf(p).add(x, y, 0)); for (double x = 1.02; x < 2.2; x += .02) beside.add(Vec3.atLowerCornerOf(p).add(x, y, 0)); }
            int on = red(o.pixels(a, front)), off = red(o.pixels(a, beside)); t.log("OUTLINE points on the pillar " + on + " of " + front.size() + ", beside it " + off);
            t.check(off > 8, "the visible half is outlined"); t.check(on == 0, "nothing shines through the pillar: " + on + " points");
            o.place(b, Vec3.atBottomCenterOf(p.offset(0, 0, 1)).add(0, 0, .3), Vec3.atBottomCenterOf(p.offset(0, 1, -4)));
            var more = wall(List.of(p.east(), p.east().above(), p.east().above(2), p.east().above(3), p.west(), p.west().above(), p.west().above(2), p.west().above(3)));
            try { o.film(a, eye, Vec3.atCenterOf(p.above()), "outline-fully-covered"); List<Vec3> all = new ArrayList<>(); for (double y = .1; y < 3.9; y += .1) for (double x = -.95; x < 1.95; x += .05) all.add(Vec3.atLowerCornerOf(p).add(x, y, 0)); t.check(red(o.pixels(a, all)) == 0, "a covered seeker shows nothing at all"); } finally { restore(more); }
        } finally { restore(old); }
    }
    /** Points tinted by the red glow; the world behind is grey concrete and stone. */
    private static int red(int[] px) { int n = 0; for (int c : px) if (c >= 0 && (c >> 16 & 255) > 150 && (c >> 16 & 255) - Math.max(c >> 8 & 255, c & 255) > 70 && Math.abs((c >> 8 & 255) - (c & 255)) < 25) n++; return n; }

    /** Seeker looks away, looks at the hider for a known time, looks away again. The server's figure must agree. */
    private void inView() throws Exception {
        ready(Phase.HUNT); o.need(Services.view, "view"); BlockPos me = floor.offset(3, 0, 7), him = floor.offset(3, 0, 1);
        walkTo(a, me, Vec3.atCenterOf(me.offset(0, 0, 3))); Vec3 target = Vec3.atBottomCenterOf(me).add(0, .45, 0); o.place(b, Vec3.atBottomCenterOf(him), target); t.ticks(5);
        while (b.state("firstPerson").equals("false")) { b.op("scroll", 1); t.ticks(3); }
        o.aim(b, target); float yaw = Float.parseFloat(b.state("yaw")), pitch = Float.parseFloat(b.state("pitch")); o.shot(b, "in-view");
        b.op("look", yaw + 180, 0); t.ticks(20); java.util.UUID id = a.player.getUUID();
        double zero = time(id); t.ticks(60); t.near(time(id), zero, .01, "nothing is counted while the seeker looks away");
        for (int[] c : new int[][]{{60, 60}, {60, 60}, {3, 0}}) {
            double before = time(id); b.op("glance", yaw, pitch, c[0]); t.ticks(20); double got = time(id) - before;
            t.log("VIEW looked for " + c[0] / 20.0 + " s, counted " + String.format("%.2f", got / 20) + " s"); t.near(got, c[1], c[1] == 0 ? .01 : 3, "counted ticks for a look of " + c[0]);
        }
        List<BlockPos> w = new ArrayList<>(); for (int x = -2; x <= 2; x++) for (int y = 0; y < 4; y++) w.add(floor.offset(3 + x, y, 4)); var old = wall(w);
        try { t.ticks(10); double before = time(id); b.op("glance", yaw, pitch, 60); t.ticks(20); double got = time(id) - before; t.log("VIEW behind a wall counted " + got / 20 + " s"); t.near(got, 0, .01, "nothing through a wall"); } finally { restore(old); }
    }
    private double time(java.util.UUID id) { return t.get(() -> Services.view.viewTicks(id)); }
}
