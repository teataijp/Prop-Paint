package com.paintedprophunt.dev;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import net.minecraft.world.phys.Vec3;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** One finished map on real clients: every design view (tools/tour_views.py) from the free camera with the cost of drawing it, then what a hider and a seeker see from their own eyes at the spawns. */
record TourMap(String map) implements Tour.Scenario {
    private record Look(String name, Vec3 eye, Vec3 at, double fov) {}

    @Override public void run(Tour o) throws Exception {
        TestCtx t = o.t; RealClient a = o.a, b = o.b; List<Look> looks = new ArrayList<>(); Vec3[] spawn = {Vec3.ZERO};
        try (InputStream in = TourMap.class.getResourceAsStream("/tour_views/" + map + ".txt")) {
            if (in == null) throw new DevMod.Skip("no views of " + map);
            for (String l : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\n")) {
                String[] w = l.trim().split(" "); double[] d = new double[w.length - 1]; for (int i = 1; i < w.length; i++) d[i - 1] = Double.parseDouble(w[i]);
                if (w[0].equals("spawn")) spawn[0] = new Vec3(d[0], d[1], d[2]); else looks.add(new Look(w[0], new Vec3(d[0], d[1], d[2]), new Vec3(d[3], d[4], d[5]), d[6]));
            }
        }
        o.step("prepare", () -> { o.lobby(); o.cmd(a, "paint set map paintedprophunt:" + map); long t0 = System.nanoTime(); o.match(b, 1); t.log("from the desk to the spawns " + (System.nanoTime() - t0) / 1_000_000 + " ms"); });
        MapService.Arena m = t.get(() -> Services.maps.arena()); t.check(m != null, "the arena stands"); Vec3 off = m.hiders().getFirst().pos().subtract(spawn[0]); t.log("offset " + off);
        o.step("spawns", () -> { for (int i = 0; i < m.hiders().size(); i += 3) { var s = m.hiders().get(i); o.place(a, s.pos(), s.pos().add(Vec3.directionFromRotation(0, s.yaw())).add(0, .8, 0)); t.ticks(10); a.op("settle", 12000); o.shot(a, "hider-" + i); } });
        o.step("views", () -> {
            for (Look l : looks) {
                b.op("fov", (int) l.fov); o.film(b, l.eye.add(off), l.at.add(off), l.name); String s = b.op("scenery"); t.log("VIEW " + l.name + " " + s);
            }
        });
        o.step("hunt", () -> { o.hunt(); t.ticks(100); b.op("settle", 12000); o.shot(b, "seeker-released"); o.shot(a, "hider-during-hunt"); });
        o.step("cost", () -> { for (int i = 0; i < Math.min(6, looks.size()); i++) { Look l = looks.get(i); b.op("cam", l.eye.x + off.x, l.eye.y + off.y, l.eye.z + off.z, l.at.x + off.x, l.at.y + off.y, l.at.z + off.z); b.op("settle", 12000); b.op("perf", "start"); t.ticks(60); t.log("PERF " + l.name + " " + b.op("perf", "stop")); } });
        o.step("cleanup", o::end);
        o.step("nothing-left", () -> { t.ticks(40); t.log("AFTER " + b.op("scenery")); });
    }
}
