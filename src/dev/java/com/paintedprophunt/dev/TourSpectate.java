package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.Phase;

import java.util.ArrayList;
import java.util.List;

/** An eliminated player follows the living: both click directions, independent orbit, no body of its own. Uses a third client. */
final class TourSpectate implements Tour.Scenario {
    @Override public void run(Tour o) throws Exception {
        TestCtx t = o.t; RealClient a = o.a, b = o.b;
        o.step("match", () -> { o.match(b, 1); o.hunt(); });
        o.step("eliminate", () -> { o.needPhase(Phase.HUNT); o.need(Services.seekers, "seeker"); t.check(t.get(() -> Services.game.settings().elimination()) == ElimMode.FOLLOW, "follow spectator is the default"); o.shoot(b, o.opposite(b, a, 4)); t.until(20, "Actor eliminated", () -> !o.of(a).alive); t.ticks(30); o.shot(a, "spectating"); });
        o.step("cycle", () -> {
            dead(o); List<String> seen = new ArrayList<>(); seen.add(a.state("followed"));
            for (int i = 0; i < 3; i++) { a.op("mouse", 1, "hold", 1); t.ticks(8); seen.add(a.state("followed")); o.shot(a, "follow-forward-" + (i + 1)); }
            t.log("followed: " + seen); t.check(!seen.contains("null") && seen.stream().distinct().count() == 3, "a right click goes through all three living participants");
            t.check(seen.get(3).equals(seen.get(0)), "and comes back to the first");
            a.op("mouse", 0, "hold", 1); t.ticks(8); t.check(a.state("followed").equals(seen.get(2)), "a left click goes the other way");
        });
        o.step("orbit", () -> { dead(o); String who = a.state("followed"), cam = a.state("camera"); a.op("swing", 400, 60, 8); t.ticks(8); t.check(!a.state("camera").equals(cam) && a.state("followed").equals(who), "the mouse orbits around the same participant"); o.shot(a, "orbit"); });
        o.step("no-actions", () -> {
            dead(o); o.tap(a, "g"); o.tap(a, "r"); o.tap(a, "f"); t.check(a.state("editor").equals("false"), "no editor for the dead"); t.check(!t.get(() -> o.of(a).alive), "still dead");
            t.check(b.state("body.Actor").startsWith("HIDER,false") || b.state("body.Actor").startsWith("SPECTATOR,false"), "others know: " + b.state("body.Actor"));
            t.check(t.get(() -> Services.remains.count()) <= 1, "one body at most"); o.track(b, t.get(() -> o.p(a)), 3, 1, 0); t.ticks(4); o.shot(b, "where-the-spectator-is");
        });
        o.step("target-disappears", () -> { dead(o); for (int i = 0; i < 4 && !a.state("followed").equals(o.bots.getFirst().id().toString()); i++) { a.op("mouse", 1, "hold", 1); t.ticks(8); } o.cmd(a, "paint role Bot0 spectator"); t.ticks(10); t.check(!a.state("followed").equals("null") && !a.state("followed").equals(o.bots.getFirst().id().toString()), "the camera moved on to " + a.state("followed")); o.shot(a, "target-gone"); });
        o.step("cleanup", o::end);
        o.step("free", () -> {
            o.lobby(); o.cmd(a, "paint set elimination free"); t.check(t.get(() -> Services.game.settings().elimination()) == ElimMode.FREE, "free spectating chosen");
            o.match(b, 1); o.hunt(); o.need(Services.seekers, "seeker"); o.shoot(b, o.opposite(b, a, 4)); t.until(20, "Actor eliminated", () -> !o.of(a).alive); t.ticks(30);
            String cam = a.state("camera"); a.op("look", 0, -30); a.op("key", "key.keyboard.w", "hold", 60); t.ticks(5); t.check(!a.state("camera").equals(cam), "flies"); o.shot(a, "free-flying");
            a.op("key", "key.keyboard.w", "hold", 300); t.ticks(5); t.check(t.get(() -> Services.maps.arena().spectate().inflate(1).contains(o.p(a).position())), "stays inside the spectator bounds"); o.shot(a, "free-at-the-limit");
        });
        o.step("infection", () -> {
            o.end(); o.lobby(); o.cmd(a, "paint set elimination infection"); o.cmd(a, "paint set ammo 3"); o.match(b, 1); o.hunt(); o.need(Services.seekers, "seeker");
            o.shoot(b, o.opposite(b, a, 4)); t.until(60, "Actor becomes a seeker", () -> o.of(a).livingSeeker()); t.ticks(20);
            t.check(t.get(() -> o.of(a).ammo) == 3, "a full allowance of its own"); t.check(t.get(() -> o.of(b).ammo) == 2, "the shooter paid one round"); t.check(t.get(() -> Services.remains.count()) == 1, "the body stays behind"); o.shot(a, "infected"); o.track(b, t.get(() -> o.p(a)), 4, 1, 20); t.ticks(4); o.shot(b, "infected-outside");
        });
        o.step("cleanup", () -> { o.end(); if (!Tour.inert(Services.game)) { o.cmd(a, "paint set elimination follow"); o.cmd(a, "paint set ammo 0"); } });
    }
    private static void dead(Tour o) { o.needPhase(Phase.HUNT); if (o.t.get(() -> o.of(o.a).alive)) throw new DevMod.Skip("Actor is alive"); }
}
