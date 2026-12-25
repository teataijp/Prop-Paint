package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

/** Two clients join and see the desk. Also proves the remote control itself: projection, keys, mouse, widgets, window and GUI scale. */
final class TourSmoke implements Tour.Scenario {
    @Override public void run(Tour o) throws Exception {
        TestCtx t = o.t; RealClient a = o.a, b = o.b;
        o.step("joined", () -> {
            var at = t.get(() -> a.player.position());
            t.log("Actor at " + at + " in " + a.state("dimension") + ", window " + a.state("window"));
            o.both("joined-actor", "joined-camera");
            t.check(t.get(() -> t.server.getPlayerList().getPlayerCount()) == o.clients().size(), "exactly the real clients are online");
        });
        o.step("harness-projection", () -> {
            Vec3 e = t.get(() -> a.player.getEyePosition()), at = e.add(5, .8, 2);
            String[] s = a.op("aim", at.x, at.y, at.z).split(",");
            t.near(Double.parseDouble(s[0]), .5, .02, "aimed point is in the middle, x"); t.near(Double.parseDouble(s[1]), .5, .02, "aimed point is in the middle, y");
            a.op("cam", e.x + 3, e.y + 4, e.z + 5, e.x, e.y, e.z); t.ticks(10);
            s = a.op("project", e.x, e.y, e.z).split(","); t.near(Double.parseDouble(s[0]), .5, .01, "film camera looks at its target, x"); t.near(Double.parseDouble(s[1]), .5, .01, "film camera looks at its target, y");
            o.shot(a, "film-camera");
            b.op("eyes", t.get(() -> a.player.getId())); t.ticks(5); o.shot(b, "through-actors-eyes");
        });
        o.step("harness-input", () -> {
            if (t.get(() -> Services.game.open())) { t.log("vanilla input check needs a world without a session, left out"); return; };
            // a real block broken with the real left button, so press, hold and aim are proven end to end
            var p = t.get(() -> { var q = a.player.blockPosition().offset(2, 1, 0); t.level().setBlockAndUpdate(q, Blocks.GLOWSTONE.defaultBlockState()); return q; });
            t.ticks(5); a.op("view", "first"); Vec3 m = Vec3.atCenterOf(p).relative(Direction.WEST, .5); a.op("aim", m.x, m.y, m.z);
            float yaw = t.get(() -> a.player.getYRot());
            a.op("mouse", 0, "down");
            try { t.until(200, "glowstone broken by the held button", () -> t.level().getBlockState(p).isAir()); } finally { a.op("mouse", 0, "up"); }
            a.op("swing", 300, 0, 6); t.ticks(6);
            t.check(Math.abs(t.get(() -> a.player.getYRot()) - yaw) > 10, "moving the mouse turns the player");
            double x = t.get(() -> a.player.getX()), z = t.get(() -> a.player.getZ());
            a.op("key", "key.keyboard.w", "hold", 12); t.ticks(4);
            t.check(t.get(() -> Math.hypot(a.player.getX() - x, a.player.getZ() - z)) > .8, "W walks");
        });
        o.step("harness-screens", () -> {
            if (!a.state("screen").equals("none")) a.op("close");
            o.tap(a, "escape"); t.ticks(5);
            t.check(!a.state("screen").equals("none"), "Escape opens the pause menu");
            t.log("controls: " + a.op("widgets").replace('\n', ' '));
            o.mustClick(a, "Options"); t.ticks(4);
            t.check(a.state("screen").endsWith("OptionsScreen"), "clicking the button opened " + a.state("screen"));
            o.shot(a, "options-clicked");
            for (int i = 0; i < 4 && !a.state("screen").equals("none"); i++) o.tap(a, "escape");
        });
        o.step("harness-window", () -> {
            for (int s = 1; s <= 3; s++) { t.log("gui " + s + ": " + a.op("gui", s)); t.ticks(3); }
            a.op("size", 854, 480); t.ticks(5); o.shot(a, "small-window"); a.op("size", 1280, 720); a.op("gui", 2); t.ticks(5);
            t.check(a.state("window").equals("1280x720"), "window size is back");
        });
        o.step("frame-time", () -> { a.op("perf", "start"); t.ticks(100); t.log("PERF " + a.op("perf", "stop") + " (software rendering, compare between runs only)"); });
        o.step("desk", () -> {
            o.lobby(); for (RealClient x : o.clients()) x.op("settle", 40000);
            var desk = t.get(() -> Services.maps.desk()); if (desk == null) throw new DevMod.Skip("map module has no desk yet");
            for (RealClient x : o.clients()) t.check(t.get(() -> desk.bounds().contains(o.p(x).position())), x.name() + " is on the desk");
            o.both("desk-actor", "desk-camera");
            Vec3 m = desk.bounds().getCenter(); double r = Math.max(desk.bounds().getXsize(), desk.bounds().getZsize()) / 2;
            Vec3 spawn = desk.spawn().pos();
            o.film(b, new Vec3(m.x + r * .7, spawn.y + r * .5, m.z + r * .7), new Vec3(m.x, spawn.y, m.z), "desk-overview-a");
            o.film(b, new Vec3(m.x - r * .7, spawn.y + r * .5, m.z - r * .7), new Vec3(m.x, spawn.y, m.z), "desk-overview-b");
            for (var e : desk.markers().entrySet()) if (e.getKey().matches("spawn|panel|practice|trial_taunts|map_display|settings_board|steam|page_next|exhibit_[03]")) {
                Vec3 p = e.getValue().pos().add(0, 1.2, 0), d = spawn.subtract(p).multiply(1, 0, 1); d = d.length() < 1 ? new Vec3(4, 0, 4) : d.normalize().scale(5);
                o.film(b, p.add(d).add(0, 1.6, 0), p, "desk-" + e.getKey().replaceAll("[^a-z0-9_]", "-"));
            }
        });
    }
}
