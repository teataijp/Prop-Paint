package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.FurnaceBlock;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

/** Every editor tool with real keys and mouse. After each action the server's pixels decide, and the second client must hold the same. */
final class TourEditor implements Tour.Scenario {
    private Tour o; private TestCtx t; private RealClient a, b; private int id;

    @Override public void run(Tour o) throws Exception {
        this.o = o; t = o.t; a = o.a; b = o.b;
        o.step("match", () -> o.match(b, 1));
        o.step("open", () -> {
            o.needPhase(Phase.PREPARE); o.need(Services.forms, "form"); o.need(Services.paint, "paint");
            o.copy(a, o.find("furnace", (l, p) -> l.getBlockState(p).getBlock() instanceof FurnaceBlock));
            BlockPos f = o.open(5, 5).offset(2, 0, 2); o.place(a, Vec3.atBottomCenterOf(f), Vec3.atBottomCenterOf(f).add(0, .5, 4)); id = t.get(() -> o.p(a).getId());
            o.editor(a, true); t.ticks(8); o.shot(a, "editor");
        });
        o.step("layout", () -> { open(); o.scales(a, "editor"); });
        o.step("pencil", () -> { open(); a.op("drag", 1, ".5,.75;.52,.75", 2); color(); size(9); Tour.Face f = shown(); a.op("stroke", id, f.id(), ".15,.2;.85,.2;.85,.8", 3); changed("none", "pencil"); o.shot(a, "tool-pencil"); });
        o.step("no-gaps", () -> { open(); Tour.Face f = shown(); String was = o.painting(a); a.op("stroke", id, f.id(), ".1,.5;.9,.5", 1); changed(was, "one jump across the face"); t.log("one mouse event across " + f.w() + " pixels: " + o.painting(a)); });
        o.step("undo-redo", () -> {
            open(); String now = o.painting(a); t.check(!now.equals("none"), "something is painted");
            combo("key.keyboard.left.control", "key.keyboard.z"); changed(now, "Ctrl+Z"); String before = o.painting(a);
            combo("key.keyboard.left.control", "key.keyboard.y"); changed(before, "Ctrl+Y"); t.check(o.painting(a).equals(now), "redo restores exactly the same pixels");
            if (o.click(a, "undo")) { t.ticks(6); t.check(o.painting(a).equals(before), "undo button"); o.mustClick(a, "redo"); t.ticks(6); t.check(o.painting(a).equals(now), "redo button"); }
        });
        o.step("eraser", () -> { open(); String was = o.painting(a); o.mustClick(a, "eraser"); a.op("stroke", id, shown().id(), ".2,.2;.6,.2", 3); changed(was, "eraser"); o.shot(a, "tool-eraser"); });
        o.step("fill-one-face", () -> { open(); Set<String> was = ids(); o.mustClick(a, "fill", "bucket"); Tour.Face f = shown(); point(f); a.op("mouse", 0, "hold", 1); t.ticks(8); Set<String> now = ids(); now.removeAll(was); t.check(now.size() <= 1 && o.painting(a).contains(f.id() + ":" + f.w() + "x" + f.h() + ":" + f.w() * f.h() + ":"), "exactly one full face: " + o.painting(a)); o.synced(b, a); o.shot(a, "tool-fill"); });
        o.step("eyedropper", () -> {
            open(); o.mustClick(a, "pencil"); point(shown());
            a.op("key", "key.keyboard.left.alt", "down"); a.op("mouse", 0, "hold", 1); a.op("key", "key.keyboard.left.alt", "up"); t.ticks(4); o.shot(a, "tool-alt-sample");
            String was = o.painting(a); a.op("stroke", id, shown().id(), ".3,.3;.7,.3", 3); t.ticks(6); t.check(o.painting(a).equals(was), "painting with the colour sampled from a filled face changes nothing there");
        });
        o.step("orbit-pan-zoom", () -> { open(); String yaw = turn(), cam = a.state("camera"); a.op("drag", 1, ".4,.75;.7,.8", 6); t.ticks(4); t.check(!a.state("camera").equals(cam), "right drag orbits"); o.shot(a, "orbit"); cam = a.state("camera"); a.op("drag", 2, ".5,.75;.55,.8", 4); t.ticks(4); t.check(!a.state("camera").equals(cam), "middle drag pans"); a.op("cursor", .5, .5); a.op("scroll", 3); t.ticks(6); o.shot(a, "zoomed"); a.op("scroll", -3); t.ticks(4); t.check(turn().equals(yaw), "the real body never turned"); });
        o.step("rotate-model-underside", () -> {
            open(); String yaw = turn(), was = o.painting(a); a.op("key", "key.keyboard.left.shift", "down"); a.op("drag", 1, ".5,.85;.5,.3", 10); a.op("key", "key.keyboard.left.shift", "up"); t.ticks(6); o.shot(a, "model-rotated");
            t.check(turn().equals(yaw), "rotating the model leaves the real body alone"); t.check(!o.locked(a), "Shift is not forwarded to the lock");
            o.mustClick(a, "fill", "bucket"); a.op("cursor", .5, .5); a.op("mouse", 0, "hold", 1); t.ticks(8); t.log("fill at the centre of the rotated model: " + was + " -> " + o.painting(a)); o.shot(a, "model-rotated-filled");
            o.mustClick(a, "reset"); t.ticks(6); o.shot(a, "model-reset");
        });
        o.step("camouflage-check", () -> { open(); a.op("key", "key.keyboard.space", "down"); t.ticks(6); o.shot(a, "space-held"); a.op("key", "key.keyboard.space", "up"); t.ticks(4); t.check(a.state("editor").equals("true"), "still open after Space"); });
        o.step("invisible-to-others", () -> { open(); o.film(b, t.get(() -> o.p(a).position().add(2, 1.4, 2)), t.get(() -> o.p(a).position().add(0, .5, 0)), "others-see-editor"); });
        o.step("limbs-independent", () -> {
            if (a.state("editor").equals("true")) o.editor(a, false);
            o.needPhase(Phase.PREPARE); String furnace = o.painting(a), key = o.form(a); o.tap(a, "r"); t.check(o.form(a).equals("humanoid"), "back to the humanoid"); t.ticks(5);
            o.editor(a, true); o.mustClick(a, "pencil"); Tour.Face f = shown(); a.op("stroke", id, f.id(), ".2,.3;.8,.3", 3); t.ticks(8);
            t.check(ids().equals(Set.of(String.valueOf(f.id()))), "only " + f.name() + " is painted: " + o.painting(a)); o.shot(a, "humanoid-painted");
            t.check(t.get(() -> PaintSum.of(Services.paint.get(a.player.getUUID(), key))).equals(furnace), "the furnace painting is untouched"); o.synced(b, a);
        });
        o.step("close-with-f", () -> { open(); String was = o.painting(a); o.tap(a, "f"); t.ticks(5); t.check(a.state("editor").equals("false"), "F closes"); t.check(o.painting(a).equals(was), "nothing lost"); });
        o.step("seeker-editor", () -> { o.needPhase(Phase.PREPARE); o.editor(b, true); t.ticks(6); o.shot(b, "editor-seeker-waiting-room"); o.editor(b, false); });
        o.step("shot-mid-stroke", this::midStroke);
        o.step("cleanup", o::end);
    }

    /** Acceptance 17: the hit lands while the button is down. The editor closes and both clients get the same last accepted picture. */
    private void midStroke() throws Exception {
        o.needPhase(Phase.PREPARE); o.need(Services.paint, "paint"); o.need(Services.seekers, "seeker"); if (id == 0) throw new DevMod.Skip("no form to paint");
        if (a.state("editor").equals("true")) o.editor(a, false);
        o.hunt(); String key = o.form(a); Vec3 target = o.opposite(b, a, 4); t.ticks(42); o.aim(b, target);
        o.editor(a, true); Tour.Face f = shown(); a.op("point", id, f.id(), .1, .4);
        String was = o.painting(a); var drag = a.go("stroke", id, f.id(), ".1,.4;.9,.4;.9,.6;.1,.6;.1,.8;.9,.8", 60);
        for (int i = 0; i < 20 && o.painting(a).equals(was); i++) t.ticks(1);
        var film = b.go("burst", "mid-stroke-hit", "0,2,4,8,16"); b.op("mouse", 0, "hold", 2);
        t.until(30, "the hit eliminates the painter", () -> !o.of(a).alive); film.done();
        try { drag.done(); } catch (AssertionError e) { t.log("the drag was cut off, as it should be"); }
        t.ticks(6); t.check(a.state("editor").equals("false"), "the editor closed"); o.shot(a, "mid-stroke-victim");
        o.cmd(a, "paint skip"); t.until(200, "results", () -> Services.game.phase() == Phase.RESULTS); t.ticks(20);
        String x = a.op("resultsum", a.player.getUUID()), y = b.op("resultsum", a.player.getUUID());
        t.check(x.equals(y) && x.startsWith(key + "|") && !x.contains("|none|") && !x.contains(was + "|"), "both clients show the picture of the impact, with paint of the last stroke: " + x + " / " + y); o.shot(a, "mid-stroke-results");
    }

    private void open() throws InterruptedException { o.needPhase(Phase.PREPARE); o.need(Services.paint, "paint"); if (id == 0) throw new DevMod.Skip("no form to paint"); o.editor(a, true); }
    /** The face that looks most toward the camera and can be painted from corner to corner. */
    private Tour.Face shown() throws InterruptedException {
        for (int i = 0; i < 16; i++) {
            Vec3 cam = Tour.vec(a.state("camera").replaceAll("[() ]", ""));
            var l = o.faces(a, a).stream().filter(f -> f.w() * f.h() >= 256).sorted(java.util.Comparator.comparingDouble(f -> -f.normal().dot(cam.subtract(f.centre()).normalize()))).limit(3).toList();
            for (Tour.Face f : l) try { point(f, .1, .1); point(f, .9, .9); point(f, .5, .5); return f; } catch (AssertionError ignored) {}
            if (i % 4 == 0) { a.op("cursor", .5, .75); a.op("scroll", -1); } a.op("drag", 1, ".5,.75;.6,.76", 4); t.ticks(2);
        }
        throw new AssertionError("no face can be seen completely");
    }
    private void point(Tour.Face f) { point(f, .5, .5); }
    private void point(Tour.Face f, double u, double v) { a.op("point", id, f.id(), u, v); }
    private String turn() { return t.get(() -> o.p(a).getYRot() + "/" + o.of(a).appearance.anchor()); }
    private Set<String> ids() { return Arrays.stream(o.painting(a).split(" ")).filter(s -> s.contains(":")).map(s -> s.substring(0, s.indexOf(':'))).collect(Collectors.toSet()); }
    private void color() throws InterruptedException { if (!o.click(a, "#[0-9a-f]{6}", "swatch")) t.log("no swatch found by name, painting with the current colour"); }
    private void size(int more) { for (int i = 0; i < more; i++) a.op("key", "key.keyboard.right.bracket", "hold", 1); }
    private void combo(String mod, String key) throws InterruptedException { a.op("key", mod, "down"); a.op("key", key, "hold", 1); a.op("key", mod, "up"); t.ticks(8); }
    private void changed(String was, String what) throws InterruptedException { for (int i = 0; i < 15 && o.painting(a).equals(was); i++) t.ticks(2); t.check(!o.painting(a).equals(was), what + " changes the server's painting"); o.synced(b, a); o.synced(a, a); }
}
