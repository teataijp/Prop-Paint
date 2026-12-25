package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import net.minecraft.world.phys.Vec3;

/** Every screen and HUD state of both roles, at several GUI scales. Pictures are the evidence, layout() checks the clickable parts. */
final class TourHud implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b;

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b;
        o.step("lobby", () -> { o.lobby(); for (RealClient x : o.clients()) x.op("settle", 30000); o.both("lobby-actor", "lobby-camera"); });
        o.step("bell", () -> {
            o.lobby(); var desk = t.get(() -> Services.maps.desk());             Vec3 lo = desk.markers().get("taunt_from").pos(), hi = desk.markers().get("taunt_to").pos(), from = desk.markers().get("trial_taunts").pos(), at = new Vec3((lo.x + hi.x) / 2, from.y + 1, (lo.z + hi.z) / 2);
                        t.run(() -> o.place(o.p(a), from, at)); t.ticks(8); o.aim(a, at); o.shot(a, "bell"); a.op("mouse", 1, "hold", 2); t.ticks(10); o.shot(a, "bell-rung");
        });
        o.step("host-panel", () -> {
            o.lobby(); RealClient h = a.state("host").equals("true") ? a : b, g = h == a ? b : a; t.check(h.state("host").equals("true"), "one client is host");
            o.tap(h, "h"); t.ticks(6); t.check(!h.state("screen").equals("none"), "H opens the host panel"); t.log("panel controls: " + h.op("widgets").replace('\n', ' '));
            o.scales(h, "host-panel");
            o.tap(h, "escape"); t.check(h.state("screen").equals("none"), "Escape closes the host panel");
            o.tap(g, "h"); t.ticks(4); o.shot(g, "panel-as-guest"); if (!g.state("screen").equals("none")) o.tap(g, "escape");
        });
        o.step("map-browser", () -> {
            o.lobby(); RealClient h = a.state("host").equals("true") ? a : b; if (!h.state("screen").equals("none")) h.op("close"); o.tap(h, "h"); t.ticks(6);
            try { o.mustClick(h, "browse", "choose map", "select map", "change map", "^map", "arena"); t.ticks(6); t.log("browser controls: " + h.op("widgets").replace('\n', ' ')); o.scales(h, "map-browser"); }
            finally { for (int i = 0; i < 3 && !h.state("screen").equals("none"); i++) o.tap(h, "escape"); }
        });
        o.step("start-problems", () -> { o.lobby(); o.shot(a, "lobby-problems"); t.log("problems: " + a.state("problems")); });
        o.step("prepare", () -> { o.match(b, 2); o.both("hud-hider-prepare", "hud-seeker-waiting-room"); });
        o.step("waiting-room-closed", () -> {
            o.needPhase(Phase.PREPARE); Vec3 e = t.get(() -> o.p(b).getEyePosition());
            for (int y = 0; y < 4; y++) { b.op("look", y * 90, 0); t.ticks(4); o.shot(b, "waiting-room-" + y * 90); }
            t.check(t.get(() -> Services.maps.arena().waiting().contains(e)), "the seeker is inside the waiting area");
        });
        o.step("hider-scales", () -> { o.needPhase(Phase.PREPARE); hud(a, "hud-hider"); });
        o.step("hider-minimal", () -> { o.needPhase(Phase.PREPARE); t.check(!a.op("ctx", "HUD", 2).equals("unhandled"), "the minimal HUD can be toggled"); t.ticks(4); o.shot(a, "hud-hider-minimal"); a.op("ctx", "HUD", 2); });
        o.step("countdown", () -> { o.needPhase(Phase.PREPARE); var x = a.go("burst", "countdown-hider", "5,15,25,35,45,55,65,75"); var y = b.go("burst", "countdown-seeker", "5,15,25,35,45,55,65,75"); o.hunt(); x.done(); y.done(); o.both("hunt-hider", "hunt-seeker"); });
        o.step("seeker-scales", () -> { o.needPhase(Phase.HUNT); hud(b, "hud-seeker"); });
        o.step("pause", () -> { o.needPhase(Phase.HUNT); o.cmd(a, "paint pause"); t.ticks(10); long h = t.get(() -> Services.game.huntTicks()); o.both("paused-hider", "paused-seeker"); t.ticks(30); t.check(t.get(() -> Services.game.huntTicks()) == h, "the hunt clock stands still"); o.cmd(a, "paint resume"); t.ticks(5); t.check(!t.get(() -> Services.game.paused()), "resumed"); });
        o.step("taunt-warning", () -> {
            o.needPhase(Phase.HUNT); long period = t.get(() -> Services.game.settings().tauntInterval()) * 20L;
            t.until((int) period + 40, "the last ten seconds before the forced taunt", () -> { long k = Services.game.huntTicks() % period; return k > period - 140 && k < period - 60; });
            o.both("taunt-warning-hider", "taunt-warning-seeker"); o.editor(a, true); t.ticks(3); o.shot(a, "taunt-warning-in-editor"); o.editor(a, false);
        });
        o.step("taunt-warning-in-panel", () -> {
            o.needPhase(Phase.HUNT); long period = t.get(() -> Services.game.settings().tauntInterval()) * 20L; boolean was = a.state("host").equals("true");
            o.cmd(a, "paint host " + a.name()); t.ticks(5); t.check(a.state("host").equals("true"), "the hider is host: only hiders are warned");
            t.until((int) period + 40, "the next warning", () -> { long k = Services.game.huntTicks() % period; return k > period - 150 && k < period - 90; });
            o.tap(a, "h"); t.ticks(6); t.check(!a.state("screen").equals("none"), "the panel is open"); o.shot(a, "taunt-warning-in-panel");
            a.op("size", 2560, 1440); a.op("gui", 4); t.ticks(5); o.shot(a, "taunt-warning-in-panel-2560-gui4"); a.op("size", 1280, 720); a.op("gui", 2); t.ticks(3);
            if (!a.state("screen").equals("none")) o.tap(a, "escape"); if (!was) o.cmd(a, "paint host " + b.name());
        });
        o.step("manual-taunt", () -> { o.needPhase(Phase.HUNT); o.tap(a, "g"); o.shot(a, "manual-taunt"); });
        o.step("eliminated", () -> { o.needPhase(Phase.HUNT); o.need(Services.seekers, "seeker"); o.eliminate(b, a); t.ticks(6); o.both("hud-spectator", "hud-elimination-note"); t.check(!t.get(() -> o.of(a).alive), "Actor was hit"); });
        o.step("results", () -> { o.needPhase(Phase.HUNT); o.cmd(a, "paint skip"); t.until(200, "results", () -> Services.game.phase() == Phase.RESULTS); t.ticks(10); o.scales(a, "results"); o.shot(b, "results-camera"); });
        o.step("results-timeout", () -> { o.needPhase(Phase.RESULTS); t.until(700, "the lobby comes by itself after 30 seconds", () -> Services.game.phase() == Phase.LOBBY); a.op("settle", 20000); o.shot(a, "lobby-with-gallery"); });
        o.step("cleanup", o::end);
    }

    private void hud(RealClient x, String name) throws InterruptedException {
        try { for (int[] v : new int[][]{{1, 1280, 720}, {3, 1280, 720}, {4, 1920, 1000}, {4, 2560, 1440}, {2, 854, 480}}) { x.op("size", v[1], v[2]); x.op("gui", v[0]); t.ticks(5); o.shot(x, name + "-" + v[1] + "-gui" + v[0]); } }
        finally { x.op("size", 1280, 720); x.op("gui", 2); t.ticks(3); }
    }
}
