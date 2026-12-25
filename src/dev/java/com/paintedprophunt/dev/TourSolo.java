package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.world.phys.Vec3;

/** One player on an integrated server: a refused normal start, then the whole cycle in /paint test. Server and client share one process. */
final class TourSolo implements Tour.Scenario {
    @Override public void run(Tour o) throws Exception {
        TestCtx t = o.t; RealClient a = o.a;
        o.step("world", () -> { t.check(!t.server.isDedicatedServer(), "integrated server"); t.log("in " + a.state("dimension")); a.op("view", "first"); o.shot(a, "solo-world"); });
        o.step("normal-start-refused", () -> { o.lobby(); a.op("settle", 30000); o.shot(a, "solo-desk"); String said = o.cmd(a, "paint start"); t.ticks(40); t.check(t.get(() -> Services.game.phase()) == Phase.LOBBY, "one player cannot start a normal match"); t.check(!said.isBlank() || !a.state("problems").isBlank(), "and is told why"); });
        o.step("test-mode", () -> { o.lobby(); o.cmd(a, "paint test"); t.until(1200, "test session", () -> Services.game.testing() && Services.game.phase().playing()); a.op("settle", 40000); o.shot(a, "solo-test-start"); });
        o.step("hider", () -> { test(o); role(o, Role.HIDER); a.op("settle", 20000); o.shot(a, "solo-hider"); var v = o.find("lantern", (l, p) -> l.getBlockState(p).getBlock() instanceof net.minecraft.world.level.block.LanternBlock); t.log("copied " + o.copy(a, v)); o.shot(a, "solo-lantern"); });
        o.step("dropped-lantern-ignored", () -> {
            test(o); role(o, Role.HIDER); o.need(Services.forms, "form"); o.tap(a, "r"); String was = o.form(a); Vec3 f = Vec3.atBottomCenterOf(o.open(4, 4).offset(1, 0, 1));
            var item = t.get(() -> { var e = new net.minecraft.world.entity.item.ItemEntity(o.level(), f.x, f.y + .1, f.z + 1.6, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LANTERN)); e.setNeverPickUp(); e.setDeltaMovement(Vec3.ZERO); o.level().addFreshEntity(e); return e; });
            try { t.ticks(10); o.place(a, f, t.get(() -> item.getBoundingBox().getCenter())); String now = o.copyAt(a, t.get(() -> item.getBoundingBox().getCenter())); o.shot(a, "solo-dropped-lantern"); t.check(!now.contains("lantern"), "a dropped lantern is no source, was " + was + ", now " + now); } finally { t.run(item::discard); }
        });
        o.step("phases", () -> { test(o); if (t.get(() -> Services.game.phase()) == Phase.PREPARE) { var x = a.go("burst", "solo-release", "10,30,50,70"); o.hunt(); x.done(); } t.check(t.get(() -> Services.game.phase()) == Phase.HUNT, "hunt without a second player"); });
        o.step("seeker", () -> { test(o); role(o, Role.SEEKER); o.need(Services.seekers, "seeker"); a.op("settle", 20000); o.shot(a, "solo-seeker"); t.ticks(45); a.op("mouse", 0, "hold", 2); t.ticks(2); o.shot(a, "solo-fired"); t.check(!a.state("cooldown").equals("0"), "the rifle fired"); });
        o.step("back-to-lobby", () -> { test(o); o.cmd(a, "paint lobby"); t.until(600, "lobby", () -> Services.game.phase() == Phase.LOBBY && !Services.game.testing()); a.op("settle", 30000); o.shot(a, "solo-lobby-again"); });
        o.step("leave", () -> { o.lobby(); String said = o.cmd(a, "paint leave"); t.ticks(40); t.check(t.get(() -> Services.maps.isPresetWorld(t.server)) ? !said.isBlank() : !t.get(() -> Services.maps.isGameLevel(o.p(a).level())) || a.state("open").equals("false"), "out of the session"); o.shot(a, "solo-left"); });
    }
    private static void test(Tour o) { o.need(Services.game, "game"); if (!o.t.get(() -> Services.game.testing())) throw new DevMod.Skip("no test session"); }
    private static void role(Tour o, Role r) throws Exception { if (o.t.get(() -> o.of(o.a).role) != r) { o.cmd(o.a, "paint role Actor " + r.name().toLowerCase()); o.t.until(60, "Actor becomes " + r, () -> o.of(o.a).role == r); o.t.ticks(10); } }
}
