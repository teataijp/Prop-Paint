package com.paintedprophunt.dev;

import com.paintedprophunt.api.Lock;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A hider watches the other hiders with Tab, attached or not, and any movement key leads back; the free camera flies while its key is held. The body never moves meanwhile. */
final class TourWatch implements Tour.Scenario {
    private static final String ALT = "key.keyboard.left.alt", TAB = "key.keyboard.tab";
    private Tour o; private TestCtx t; private RealClient a, b;
    private Vec3 body; private Lock lock;

    @Override public void run(Tour tour) throws Exception {
        o = tour; t = o.t; a = o.a; b = o.b;
        o.step("infection", () -> {
            o.lobby(); o.cmd(a, "paint set elimination infection"); o.match(b, 2); t.check(t.get(() -> com.paintedprophunt.api.Services.game.settings().elimination()) == com.paintedprophunt.core.ElimMode.INFECTION, "Infection");
            o.shot(a, "infection-hints"); nobody("walking"); attach(); o.shot(a, "infection-attached-hints"); nobody("attached"); same("after Tab in Infection"); o.hunt(); nobody("during the hunt"); same("still"); o.shot(a, "infection-hunt");
        });
        for (String mode : new String[]{"follow"}) {
            o.step("match-" + mode, () -> { if (mode.equals("follow")) o.end(); o.lobby(); o.cmd(a, "paint set elimination " + mode); o.match(b, 2); t.check(t.get(() -> com.paintedprophunt.api.Services.game.settings().elimination().name().toLowerCase()).equals(mode), mode); });
            o.step("walking-" + mode, () -> {
                o.shot(a, mode + "-hints"); body = t.get(() -> o.p(a).position()); String[] h = hiders(); List<String> seen = new ArrayList<>();
                for (int i = 0; i < 4; i++) { tab(); seen.add(who()); if (i < 2) { a.op("settle", 6000); o.shot(a, mode + "-watching-" + (i + 1)); } }
                t.check(seen.equals(List.of(h[0], h[1], h[0], h[1])), "Tab goes round the other hiders and never to the seeker: " + seen);
                double far = Tour.vec(clean(a.state("camera"))).distanceTo(t.get(() -> o.bots.get(1).player.position())); t.check(far < 12, "the camera is with the other hider: " + far);
                t.check(t.get(() -> o.p(a).position()).distanceTo(body) < 1e-3, "the body stands still");
            });
            for (String k : new String[]{"w", "a", "s", "d", "space", "left.shift"}) o.step("back-with-" + k + "-" + mode, () -> {
                if (who().equals("null")) tab(); t.check(!who().equals("null"), "watching"); Vec3 was = t.get(() -> o.p(a).position());
                a.op("key", "key.keyboard." + k, "down"); t.ticks(6); t.check(who().equals("null"), k + " leads back"); near("own camera"); double moved = t.get(() -> o.p(a).position()).distanceTo(was);
                a.op("key", "key.keyboard." + k, "up"); t.ticks(12); if (!k.equals("left.shift")) t.check(moved > .05, "and moves at once: " + moved);
            });
            o.step("attached-" + mode, () -> {
                attach(); o.shot(a, mode + "-attached-hints"); tab(); t.check(who().equals(hiders()[0]), "Tab works while attached"); a.op("settle", 6000); o.shot(a, mode + "-attached-watching"); same("while watching");
                for (String k : new String[]{"q", "e", "r"}) o.tap(a, k); click(0); click(1); same("after Q, E, R and clicks while watching"); t.check(who().equals(hiders()[0]), "clicks do not switch");
                for (String k : new String[]{"w", "a", "s", "d", "space", "left.shift"}) { if (who().equals("null")) tab(); o.tap(a, k); t.check(who().equals("null"), k + " leads back"); same("after " + k); near("own camera"); }
                int n = turns(); o.tap(a, "d"); t.check(turns() == (n + 1 & 3), "the next press turns again"); o.tap(a, "a"); click(0); click(1); same("after clicks in the own view"); t.check(who().equals("null"), "clicks watch nobody");
                o.tap(a, "w"); t.ticks(6); t.check(!o.locked(a), "and W lets go");
            });
        }
        o.step("no-player-list", () -> {
            a.op("key", TAB, "down"); t.ticks(2); for (int i = 0; i < 5; i++) { a.op("key", TAB, "repeat"); t.ticks(1); t.check(a.state("playerList").equals("false"), "a long Tab does not bring up the player list"); }
            t.check(who().equals(hiders()[0]), "and counts once"); a.op("key", TAB, "up"); o.tap(a, "w");
        });
        o.step("held-keys-stop", () -> {
            a.op("key", "key.keyboard.s", "down"); t.ticks(8); tab(); t.ticks(12); Vec3 was = t.get(() -> o.p(a).position()); t.ticks(12); t.check(t.get(() -> o.p(a).position()).distanceTo(was) < .02, "nobody walks on blindly");
            a.op("key", "key.keyboard.s", "up"); o.tap(a, "w");
        });
        o.step("orbit", () -> { tab(); String cam = a.state("camera"), yaw = a.state("yaw"); a.op("swing", 400, 60, 8); t.ticks(6); t.check(!a.state("camera").equals(cam) && a.state("yaw").equals(yaw), "the mouse goes round the other hider, the own head stays"); });
        o.step("editor-goes-home", () -> { o.editor(a, true); o.editor(a, false); t.ticks(4); t.check(who().equals("null"), "the editor ends it"); });
        o.step("target-disappears", () -> { tab(); String[] h = hiders(); t.check(who().equals(h[0]), "watching Bot0"); o.cmd(a, "paint role Bot0 spectator"); t.ticks(10); t.check(who().equals(h[1]), "on to whoever is left: " + who()); });
        o.step("nobody-left", () -> { o.cmd(a, "paint role Bot1 seeker"); t.ticks(10); t.check(who().equals("null"), "the last other hider is gone, back home: " + who()); tab(); t.check(who().equals("null") && a.state("playerList").equals("false"), "nobody to watch"); o.shot(a, "nobody-else"); o.cmd(a, "paint role Bot0 hider"); o.cmd(a, "paint role Bot1 hider"); t.ticks(10); });
        o.step("seekers-keep-tab", () -> { b.op("key", TAB, "down"); t.ticks(3); t.check(b.state("watched").equals("null") && b.state("playerList").equals("true"), "a seeker sees the player list as ever"); o.shot(b, "seeker-player-list"); b.op("key", TAB, "up"); t.ticks(3); t.check(b.state("playerList").equals("false"), "and closes it"); });
        o.step("hunt", () -> { o.hunt(); tab(); t.check(!who().equals("null"), "also during the hunt"); o.tap(a, "w"); attach(); });
        o.step("free-camera-locked", () -> fly("locked"));
        o.step("free-camera-from-another-player", () -> { tab(); String w = who(); a.op("key", ALT, "down"); t.ticks(4); t.check(a.state("roaming").equals("true") && who().equals("null"), "free camera"); a.op("key", ALT, "up"); t.ticks(4); t.check(who().equals(w), "back to the watched player"); o.tap(a, "w"); same("still attached"); });
        o.step("free-camera-walking", () -> { o.tap(a, "w"); t.ticks(20); t.check(!o.locked(a), "unlocked"); fly("walking"); });
        o.step("cleanup", o::end);
    }

    private String[] hiders() { return new String[]{o.bots.get(0).id().toString(), o.bots.get(1).id().toString()}; }
    private void tab() throws InterruptedException { a.op("key", TAB, "hold", 2); t.ticks(6); }
    /** Infection: Tab is the ordinary player list and the camera stays with its own hider. */
    private void nobody(String when) throws Exception {
        for (int i = 0; i < 3; i++) { tab(); t.check(who().equals("null"), "Infection, " + when + ": Tab watches nobody"); near("own camera, " + when); }
        a.op("key", TAB, "down"); t.ticks(3); t.check(who().equals("null") && a.state("playerList").equals("true"), "the player list, " + when); a.op("key", TAB, "up"); t.ticks(3); t.check(a.state("playerList").equals("false"), "and closed");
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
