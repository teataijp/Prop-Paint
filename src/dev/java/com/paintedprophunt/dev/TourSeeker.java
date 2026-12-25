package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.phys.Vec3;

/** Rifle, camera and prone movement. Here Actor is the seeker and Camera films. */
final class TourSeeker implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b; private Vec3 stand, ahead;

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b;
        o.step("match", () -> { o.match(a, 1); o.hunt(); });
        o.step("zoom", () -> {
            ready(); spot(); t.check(a.state("firstPerson").equals("false"), "third person at the start"); o.shot(a, "third-person");
            for (int i = 0; i < 12 && a.state("firstPerson").equals("false"); i++) { a.op("scroll", 1); t.ticks(3); }
            t.check(a.state("firstPerson").equals("true"), "scrolling in ends in first person"); t.ticks(6); o.shot(a, "first-person");
            a.op("scroll", -1); t.ticks(8); t.check(a.state("firstPerson").equals("false"), "scrolling out returns"); for (int i = 0; i < 3; i++) a.op("scroll", -1); t.ticks(8); o.shot(a, "third-person-far");
        });
        o.step("camera-against-wall", () -> { ready(); double far = Double.parseDouble(a.state("cameraDistance")); var w = wallBehind(); t.ticks(8); double near = Double.parseDouble(a.state("cameraDistance")); o.shot(a, "camera-wall-behind"); t.run(() -> w.forEach(q -> o.level().setBlockAndUpdate(q, Blocks.AIR.defaultBlockState()))); t.ticks(12); double again = Double.parseDouble(a.state("cameraDistance")); t.check(near < far - .3 && Math.abs(again - far) < .2, "distance " + far + ", at the wall " + near + ", afterwards " + again); });
        o.step("right-click-nothing", () -> { ready(); a.op("mouse", 1, "down"); t.ticks(6); o.shot(a, "right-button-held"); a.op("mouse", 1, "up"); });
        o.step("rifle-views", () -> { ready(); spot(); for (int side : new int[]{20, 90, 200}) { o.track(b, t.get(() -> o.p(a)), 3.4, .7, side); t.ticks(5); o.shot(b, "rifle-" + side); } a.op("key", "key.keyboard.w", "down"); try { o.track(b, t.get(() -> o.p(a)), 3.6, .6, 60); b.op("burst", "walk", "3,6,9,12"); } finally { a.op("key", "key.keyboard.w", "up"); } });
        o.step("firing-cycle", () -> { ready(); spot(); t.ticks(45); cycle("fire-third", false); while (a.state("firstPerson").equals("false")) { a.op("scroll", 1); t.ticks(3); } t.ticks(45); cycle("fire-first", true); });
        o.step("two-second-cycle", () -> {
            ready(); spot(); t.ticks(45); int[] shots = {0}, prev = {0};
            a.op("mouse", 0, "hold", 2); t.ticks(3); String[] one = {a.state("cooldown")}; t.check(!one[0].equals("0"), "the rifle is not ready right after a shot");
            for (int i = 0; i < 6; i++) { a.op("mouse", 0, "hold", 1); t.ticks(4); int c = Integer.parseInt(a.state("cooldown")); if (c > prev[0] && i > 0) shots[0]++; prev[0] = c; }
            t.check(shots[0] == 0, "clicking during the cycle fires nothing"); t.ticks(45); t.check(a.state("cooldown").equals("0"), "ready again after 40 ticks");
        });
        o.step("prone", () -> {
            ready(); spot(); double speed = walk(20); o.track(b, t.get(() -> o.p(a)), 3.6, .6, 60);
            a.op("key", "key.keyboard.left.shift", "down");
            try {
                b.op("burst", "going-prone", "2,4,6,8,10,14"); t.check(t.get(() -> o.of(a).prone), "Shift makes the seeker prone"); o.shot(a, "prone-own-view"); double slow = walk(20); t.log("speed standing " + speed + " prone " + slow); t.near(slow / speed, .4, .1, "prone speed");
                t.ticks(42); cycle("fire-prone", false);
                BlockPos up = t.get(() -> { BlockPos q = o.p(a).blockPosition().above(); while (o.p(a).getBoundingBox().intersects(new net.minecraft.world.phys.AABB(q))) q = q.above(); BlockPos r = q; BlockPos.betweenClosed(q.offset(-1, 0, -1), q.offset(1, 0, 1)).forEach(z -> o.level().setBlockAndUpdate(z, Blocks.OAK_PLANKS.defaultBlockState())); return r; });
                t.ticks(3); a.op("key", "key.keyboard.left.shift", "up"); t.ticks(15); t.check(t.get(() -> o.of(a).prone), "no standing up below furniture"); o.shot(b, "prone-under-planks"); o.shot(a, "prone-under-planks-own");
                t.run(() -> BlockPos.betweenClosed(up.offset(-1, 0, -1), up.offset(1, 0, 1)).forEach(z -> o.level().setBlockAndUpdate(z, Blocks.AIR.defaultBlockState()))); t.until(20, "stands up once there is room", () -> !o.of(a).prone);
            } finally { a.op("key", "key.keyboard.left.shift", "up"); }
        });
        o.step("stairs", () -> { ready(); Tour.View v = o.block("stairs", StairBlock.class); o.place(a, v.feet(), v.target()); o.track(b, t.get(() -> o.p(a)), 4, 1, 100); a.op("key", "key.keyboard.w", "down"); try { b.op("burst", "stairs", "4,8,12,16,20"); } finally { a.op("key", "key.keyboard.w", "up"); } o.shot(a, "on-stairs"); });
        o.step("cleanup", o::end);
    }

    private void ready() { o.needPhase(Phase.HUNT); o.need(Services.seekers, "seeker"); if (!t.get(() -> o.of(a).livingSeeker())) throw new DevMod.Skip("Actor is not a seeker"); }
    private void spot() throws InterruptedException { if (stand == null) { stand = Vec3.atBottomCenterOf(o.open(5, 7).offset(2, 0, 1)); ahead = stand.add(0, 1.8, 6); } o.place(a, stand, ahead); o.aim(a, ahead); }
    private double walk(int ticks) throws InterruptedException { spot(); Vec3 p = t.get(() -> o.p(a).position()); a.op("key", "key.keyboard.w", "hold", ticks); t.ticks(3); return t.get(() -> o.p(a).position().subtract(p).horizontalDistance()) / ticks; }
    /** Bolt, ejection and chambering in slow motion. */
    private void cycle(String name, boolean own) throws InterruptedException {
        o.track(b, t.get(() -> o.p(a)), 3, own ? .5 : .7, own ? 60 : 100); t.ticks(4); o.pace(6);
        try { var y = b.go("burst", name + "-outside", "0,2,5,10,16,22,28,34,40"); var x = own ? a.go("burst", name, "0,2,5,10,16,22,28,34,40") : null; a.op("mouse", 0, "hold", 1); y.done(); if (x != null) x.done(); } finally { o.pace(20); }
    }
    private java.util.List<BlockPos> wallBehind() throws InterruptedException {
        spot(); var l = new java.util.ArrayList<BlockPos>();
        t.run(() -> { BlockPos c = BlockPos.containing(stand.add(0, 0, -1.6)); for (BlockPos q : BlockPos.betweenClosed(c.offset(-2, 0, 0), c.offset(2, 5, 0))) if (o.level().getBlockState(q).isAir()) { l.add(q.immutable()); o.level().setBlockAndUpdate(q, Blocks.STONE.defaultBlockState()); } });
        return l;
    }
}
