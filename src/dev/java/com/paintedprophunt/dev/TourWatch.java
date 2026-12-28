package com.paintedprophunt.dev;

import com.paintedprophunt.api.Lock;
import com.paintedprophunt.core.ElimMode;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A hider who is locked in place watches the others with the mouse buttons, and flies around while the free camera key is held. The body never moves. */
final class TourWatch implements Tour.Scenario {
    private static final String ALT = "key.keyboard.left.alt";
    private Tour o; private TestCtx t; private RealClient a, b;
    private Vec3 body; private Lock lock;

    @Override public void run(Tour tour) throws Exception {
        o = tour; t = o.t; a = o.a; b = o.b;
        o.step("match", () -> { o.lobby(); o.cmd(a, "paint set elimination follow"); o.match(b, 1); });
        o.step("not-before-the-lock", () -> { click(1); t.check(who().equals("null"), "a hider who walks about watches nobody"); });
        o.step("locked", () -> { attach(); o.shot(a, "locked-with-hints"); });
        o.step("cycle", () -> {
            List<String> seen = new ArrayList<>(); for (int i = 0; i < 3; i++) { click(1); seen.add(who()); a.op("settle", 6000); o.shot(a, "watching-" + (i + 1)); }
            t.log("watched: " + seen); String bot = o.bots.getFirst().id().toString(), cam = b.player.getUUID().toString();
            t.check(seen.equals(List.of(bot, cam, "null")), "right click: Bot0, Camera, own view"); click(0); t.check(who().equals(cam), "left click goes the other way"); same("while watching");
            double far = Tour.vec(clean(a.state("camera"))).distanceTo(t.get(() -> o.p(b).position())); t.check(far < 12, "the camera is with the other player: " + far);
        });
        o.step("orbit", () -> { String cam = a.state("camera"), yaw = a.state("yaw"); a.op("swing", 400, 60, 8); t.ticks(6); t.check(!a.state("camera").equals(cam) && a.state("yaw").equals(yaw), "the mouse goes round the other player, the own head stays"); o.shot(a, "orbit"); });
        o.step("no-blind-turning", () -> { for (String k : new String[]{"a", "d", "q", "e", "r"}) o.tap(a, k); same("after A, D, Q, E and R while watching"); t.check(!who().equals("null"), "still watching"); });
        o.step("shift-goes-home", () -> { o.tap(a, "left.shift"); t.check(who().equals("null"), "own view"); same("after Shift"); near("back at the own body"); int n = turns(); o.tap(a, "e"); t.check(turns() == (n + 1 & 3), "E turns again"); o.tap(a, "q"); t.check(turns() == n, "Q turns back"); o.shot(a, "home"); });
        o.step("letting-go-goes-home", () -> { click(1); t.check(!who().equals("null"), "watching"); o.tap(a, "w"); t.ticks(6); t.check(!o.locked(a), "W lets go"); t.check(who().equals("null"), "and the own camera is back"); near("at the own body"); o.shot(a, "let-go"); click(1); t.check(who().equals("null"), "no watching without a lock"); });
        o.step("editor-goes-home", () -> { attach(); click(1); o.editor(a, true); o.shot(a, "editor"); o.editor(a, false); t.ticks(4); t.check(who().equals("null"), "the editor ends it"); });
        o.step("target-disappears", () -> { click(1); String bot = o.bots.getFirst().id().toString(); t.check(who().equals(bot), "watching Bot0"); o.cmd(a, "paint role Bot0 spectator"); t.ticks(10); t.check(who().equals(b.player.getUUID().toString()), "on to whoever is left: " + who()); o.tap(a, "left.shift"); });
        o.step("hunt", () -> { o.cmd(a, "paint role Bot0 hider"); t.ticks(10); o.hunt(); t.check(o.locked(a), "still locked"); click(0); t.check(who().equals(b.player.getUUID().toString()), "watching the seeker"); a.op("settle", 6000); o.shot(a, "watching-the-seeker"); o.tap(a, "left.shift"); });
        o.step("free-camera-locked", () -> fly("locked"));
        o.step("free-camera-from-another-player", () -> { click(1); String w = who(); a.op("key", ALT, "down"); t.ticks(4); t.check(a.state("roaming").equals("true") && who().equals("null"), "free camera"); a.op("key", ALT, "up"); t.ticks(4); t.check(who().equals(w), "back to the watched player"); o.tap(a, "left.shift"); });
        o.step("free-camera-walking", () -> { o.tap(a, "w"); t.ticks(20); t.check(!o.locked(a), "unlocked"); fly("walking"); Vec3 was = t.get(() -> o.p(a).position()); a.op("key", "key.keyboard.s", "hold", 10); t.ticks(4); t.check(t.get(() -> o.p(a).position()).distanceTo(was) > .3, "the keys are the body's again"); });
        o.step("infection", () -> {
            o.end(); o.lobby(); o.cmd(a, "paint set elimination infection"); t.check(t.get(() -> com.paintedprophunt.api.Services.game.settings().elimination()) == ElimMode.INFECTION, "infection");
            o.match(b, 1); attach(); for (int i = 0; i < 3; i++) { click(i % 2); t.check(who().equals("null"), "nobody is watched in Infection"); } same("after clicking"); o.shot(a, "infection-hints");
            a.op("key", ALT, "down"); t.ticks(4); t.check(a.state("roaming").equals("true"), "the free camera stays"); a.op("key", ALT, "up"); t.ticks(4);
        });
        o.step("cleanup", () -> { o.end(); o.cmd(a, "paint set elimination follow"); });
    }

    private String who() { return a.state("watched"); }
    private void click(int button) throws InterruptedException { a.op("mouse", button, "hold", 1); t.ticks(6); }
    private int turns() { return t.get(() -> o.of(a).appearance.turns()); }
    private static String clean(String s) { return s.replaceAll("[() ]", ""); }
    private void near(String what) { double d = Double.parseDouble(a.state("cameraDistance")); t.check(d < 9, what + ": " + d); }

    /** Becomes a bookshelf and locks on open floor. */
    private void attach() throws Exception {
        t.check(o.copy(a, o.find("bookshelf", (l, p) -> l.getBlockState(p).is(net.minecraft.world.level.block.Blocks.BOOKSHELF))).contains("bookshelf"), "a bookshelf");
        BlockPos c = o.open(6, 6).offset(2, 0, 2); Vec3 at = Vec3.atBottomCenterOf(c); o.place(a, Vec3.atBottomCenterOf(c.offset(0, 0, 2)), at); o.aim(a, at); o.lock(a, "lock on open floor"); t.ticks(6);
        body = t.get(() -> o.p(a).position()); lock = t.get(() -> o.of(a).lock.orElseThrow());
    }
    private void same(String when) { t.check(t.get(() -> o.p(a).position()).distanceTo(body) < 1e-3 && t.get(() -> o.of(a).lock.orElse(null)) != null && t.get(() -> o.of(a).lock.get()).equals(lock), "the body has not moved " + when); }

    /** Flies in many directions, also straight at walls, floor and sky. No place on the way may lie in a block, and nothing solid between two of them. */
    private void fly(String name) throws Exception {
        Vec3 stood = t.get(() -> o.p(a).position()); String yaw = a.state("yaw"); boolean locked = o.locked(a); AABB limit = t.get(() -> com.paintedprophunt.api.Services.maps.arena().spectate()).inflate(.01);
        List<Vec3> way = new ArrayList<>(); a.op("key", ALT, "down"); t.ticks(4); t.check(a.state("roaming").equals("true"), "flying"); way.add(Tour.vec(clean(a.state("camera"))));
        String[] keys = {"space", "w", "w", "d", "w", "left.shift", "w", "a", "s", "w", "space", "w"}; double far = 0;
        for (int i = 0; i < keys.length; i++) {
            a.op("swing", 330 + 70 * i, i % 3 == 0 ? 120 : -70, 4); a.op("key", "key.keyboard." + keys[i], "down");
            for (int j = 0; j < 6; j++) { t.ticks(3); way.add(Tour.vec(clean(a.state("camera")))); }
            a.op("key", "key.keyboard." + keys[i], "up"); t.ticks(2); way.add(Tour.vec(clean(a.state("camera")))); if (i % 3 == 1) o.shot(a, "free-camera-" + name + "-" + i);
        }
        for (Vec3 p : way) {
            far = Math.max(far, p.distanceTo(way.getFirst()));
            t.check(t.get(() -> o.level().noCollision(null, new AABB(p, p).inflate(.02))), "the camera is in a block at " + p); t.check(limit.contains(p), "outside the arena: " + p);
        }
        int crossed = 0; for (int i = 1; i < way.size(); i++) { Vec3 p = way.get(i - 1), q = way.get(i); if (p.distanceTo(q) > 1e-3 && t.get(() -> o.level().clip(new ClipContext(p, q, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, o.p(a)))).getType() != net.minecraft.world.phys.HitResult.Type.MISS) crossed++; }
        // Between two samples the camera may have gone round a corner, so the straight line may graze it now and then.
        t.log("FLIGHT " + name + ": " + way.size() + " places, farthest " + String.format("%.1f", far) + ", lines across a corner " + crossed); t.check(far > 4, "it went somewhere"); t.check(crossed <= way.size() / 5, "lines through blocks: " + crossed);
        t.check(t.get(() -> o.p(a).position()).distanceTo(stood) < 1e-3 && a.state("yaw").equals(yaw) && o.locked(a) == locked, "the body stayed");
        a.op("key", ALT, "up"); t.ticks(5); t.check(a.state("roaming").equals("false"), "let go"); near("the own camera is back"); o.shot(a, "after-free-camera-" + name);
    }
}
