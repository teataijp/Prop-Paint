package com.paintedprophunt.dev;

import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Real client processes that die, leave and come back (acceptance 19, 20, 21). Replacements wait loaded at the title screen, so they are back within the grace. */
final class TourReconnect implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b; private UUID hider, seeker; private String form, art, one; private BlockPos cell; private float yaw;

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b; hider = a.player.getUUID(); seeker = b.player.getUUID();
        o.step("match", () -> { o.lobby(); o.cmd(a, "paint set hunt 1500"); o.match(b, 1); });
        o.step("paint-and-lock", this::prepare);
        o.step("late-joiner", this::late);
        o.step("killed-and-back", this::back);
        o.step("shot-while-away", this::shot);
        o.step("only-seeker-leaves", this::pause);
        o.step("host-leaves", this::host);
        o.step("cleanup", () -> { o.end(); o.cmd(o.a, "paint set hunt 600"); });
    }

    private Participant him() { Participant p = Services.game.get(hider); if (p == null) throw new AssertionError("the hider's slot is gone"); return p; }
    private String server() { return t.get(() -> PaintSum.of(Services.paint.get(hider, form))); }
    /** Entities on that client's screen near the hider's cell that stand for it. */
    private int bodies(RealClient x) { int n = 0; for (var e : x.state().entrySet()) if (e.getKey().equals("body.Actor") && e.getValue().split(",")[1].equals("true")) n++; return n; }

    private void prepare() throws Exception {
        o.needPhase(Phase.PREPARE); form = o.copy(a, o.find("furnace", (l, p) -> l.getBlockState(p).is(Blocks.FURNACE))); BlockPos f = o.open(6, 6).offset(3, 0, 3); o.place(a, Vec3.atBottomCenterOf(f), Vec3.atBottomCenterOf(f).add(0, .5, 4));
        o.editor(a, true); a.op("drag", 1, ".5,.75;.52,.75", 2); int id = t.get(() -> o.p(a).getId()); o.mustClick(a, "fill"); o.swatch(a, 0x3060C0); a.op("cursor", .5, .5); a.op("mouse", 0, "hold", 1); t.ticks(8); one = server(); t.check(!one.equals("none"), "first action painted");
        o.swatch(a, 0xE0C030); a.op("cursor", .5, .5); a.op("mouse", 0, "hold", 1); t.ticks(8); art = server(); t.check(!art.equals(one), "second action painted"); o.editor(a, false);
        cell = f.offset(0, 0, 2); o.aim(a, Vec3.atBottomCenterOf(cell)); o.lock(a, "locked"); cell = t.get(() -> him().lock.orElseThrow().cell()); yaw = t.get(() -> o.p(a).getYRot()); o.shot(a, "before-own-view"); look(b, "before-second-client");
        o.hunt(); o.cmd(a, "paint time set 1400");
    }
    private void look(RealClient x, String name) { Vec3 m = Vec3.atCenterOf(cell); o.film(x, o.see(m, new Vec3(1, 0, -1), 3.2), m, name); x.op("cam", "off"); x.op("hud", "on"); }

    /** A third player joins in the middle: spectator, with everybody's paint. */
    private void late() throws Exception {
        o.needPhase(Phase.HUNT); if (art == null) throw new DevMod.Skip("nothing painted"); o.prepare("Third2"); o.c = o.enter("Third2"); RealClient c = o.c; t.ticks(40);
        t.check(t.get(() -> o.of(c).role) == Role.SPECTATOR && !t.get(() -> o.of(c).alive), "a late joiner watches"); o.shot(c, "late-joiner");
        String got = ""; for (int i = 0; i < 30 && !got.endsWith("|" + art); i++) { t.ticks(4); got = c.op("paintsum", hider, form); } t.check(got.endsWith("|" + art), "holds the hider's paint: " + got); look(c, "late-joiner-sees-the-paint");
    }

    private void back() throws Exception {
        o.needPhase(Phase.HUNT); if (art == null) throw new DevMod.Skip("nothing painted"); long rev = o.revision(a); o.prepare("Actor2"); o.kill("Actor", a);
        t.check(t.get(() -> him().alive && him().player() == null && him().body() != null), "a body stays without its player"); t.ticks(40); look(b, "away-second-client"); t.check(bodies(b) == 1, "the second client still has one living Actor");
        t.near(t.get(() -> him().body().position()).distanceTo(Vec3.atBottomCenterOf(cell)), 0, .01, "at the same place");
        o.a = a = o.enter("Actor2"); t.ticks(20); RealClient x = a;
        t.check(t.get(() -> him().player() == o.p(x) && him().livingHider()), "the same living hider again"); t.check(t.get(() -> him().lock.orElseThrow().cell()).equals(cell) && t.get(() -> him().appearance.formKey()).equals(form), "same form and lock");
        t.near(t.get(() -> o.p(x).position()).distanceTo(Vec3.atBottomCenterOf(cell)), 0, .01, "same position"); t.near(net.minecraft.util.Mth.wrapDegrees(t.get(() -> o.p(x).getYRot()) - yaw), 0, 1, "same direction"); t.near(net.minecraft.util.Mth.wrapDegrees(Float.parseFloat(a.state("yaw")) - yaw), 0, 1, "same direction on the client");
        t.check(server().equals(art) && o.revision(a) == rev, "same paint"); o.synced(a, a); t.check(a.state("firstPerson").equals("false"), "third person again"); o.shot(a, "after-own-view"); look(b, "after-second-client"); t.check(bodies(b) == 1, "one body");
        o.editor(a, true); o.shot(a, "after-editor"); a.op("key", "key.keyboard.left.control", "down"); a.op("key", "key.keyboard.z", "hold", 1); a.op("key", "key.keyboard.left.control", "up"); t.ticks(10); t.check(server().equals(one), "Ctrl+Z takes back the last action from before the crash");
        a.op("key", "key.keyboard.left.control", "down"); a.op("key", "key.keyboard.y", "hold", 1); a.op("key", "key.keyboard.left.control", "up"); t.ticks(10); t.check(server().equals(art), "and Ctrl+Y brings it back"); o.editor(a, false);
    }

    private void shot() throws Exception {
        o.needPhase(Phase.HUNT); if (art == null || !t.get(() -> him().livingHider())) throw new DevMod.Skip("the hider is not alive"); o.prepare("Actor3"); o.kill("Actor2", a);
        for (double d : new double[]{4, 3, 5}) { if (!t.get(() -> him().alive)) break; o.shoot(b, o.opposite(b, d, () -> him().body())); t.ticks(8); } t.check(!t.get(() -> him().alive), "shot while away"); t.ticks(60); look(b, "shot-while-away");
        t.check(t.get(() -> Services.remains.count()) == 1, "one fallen body");
        o.a = a = o.enter("Actor3"); t.ticks(30); RealClient x = a; t.check(!t.get(() -> him().alive) && t.get(() -> o.p(x).isSpectator()), "still out after coming back"); o.shot(a, "back-as-spectator");
        t.check(t.get(() -> Services.remains.count()) == 1, "still one fallen body"); t.check(bodies(b) == 0 && bodies(a) == 0, "no living body on any client"); look(a, "back-sees-the-fallen-body");
    }

    private void pause() throws Exception {
        o.needPhase(Phase.HUNT); if (a.player.getUUID().equals(seeker)) return; o.prepare("Camera2"); String settings = t.get(() -> Services.game.settings().toString()); o.leave("Camera", b); t.ticks(10);
        t.check(t.get(() -> Services.game.paused()), "the match pauses without its only seeker"); long h = t.get(() -> Services.game.huntTicks()); int left = t.get(() -> Services.game.remainingTicks()); o.shot(a, "paused-without-seeker"); t.log("pause text: " + a.state("pauseReason")); t.check(!a.state("pauseReason").isBlank(), "players are told why"); t.ticks(60);
        t.check(t.get(() -> Services.game.huntTicks()) == h && t.get(() -> Services.game.remainingTicks()) == left, "all play clocks stand still");
        o.b = b = o.enter("Camera2"); t.until(100, "goes on by itself", () -> !Services.game.paused()); RealClient y = b; t.check(t.get(() -> o.of(y).livingSeeker()), "the same seeker"); t.ticks(40); o.both("resumed-spectator", "resumed-seeker"); t.check(t.get(() -> Services.game.huntTicks()) > h, "the clock runs again"); t.check(t.get(() -> Services.game.settings().toString()).equals(settings), "settings kept");
        int c = Integer.parseInt(b.state("cooldown")); t.ticks(42); b.op("mouse", 0, "hold", 1); t.ticks(4); t.check(Integer.parseInt(b.state("cooldown")) > 0, "and can shoot, cooldown was " + c);
    }

    private void host() throws Exception {
        o.needPhase(Phase.HUNT); RealClient h = o.c; t.check(h != null, "the third client is here"); o.cmd(o.a, "paint host Third"); t.ticks(5); t.check(h.state("host").equals("true"), "Third is host"); String settings = t.get(() -> Services.game.settings().toString());
        // the bot was here first and would inherit; it goes before, so that a real client does
        t.run(() -> o.bots.forEach(Bot::disconnect)); t.ticks(5); t.check(t.get(() -> Services.game.phase()) == Phase.HUNT, "the hunt goes on during the bot's grace");
        o.leave("Third2", h); o.c = null; t.ticks(20);
        var hosts = o.clients().stream().filter(x -> x.state("host").equals("true")).toList(); t.check(hosts.size() == 1, "exactly one new host, found " + hosts.stream().map(RealClient::name).toList()); RealClient now = hosts.getFirst();
        t.check(now == o.a, "the one connected longest: " + now.name()); o.shot(now, "new-host");
        t.check(t.get(() -> Services.game.settings().toString()).equals(settings), "settings kept"); t.check(t.get(() -> Services.game.phase()) == Phase.HUNT, "the match goes on");
        o.tap(now, "h"); t.ticks(6); t.check(now.op("widgets").contains("Stop"), "the new host can stop the match"); o.shot(now, "new-host-panel"); if (!now.state("screen").equals("none")) o.tap(now, "escape");
    }
}
