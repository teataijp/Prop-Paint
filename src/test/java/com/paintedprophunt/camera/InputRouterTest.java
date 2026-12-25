package com.paintedprophunt.camera;

import com.paintedprophunt.camera.client.InputRouter;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.InputContext.Action;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

public final class InputRouterTest {
    static final List<String> LOG = new ArrayList<>();
    static final class Ctx implements InputContext {
        final String name; final int priority; final Set<Action> takes; boolean on = true, frozen;
        Ctx(String n, int p, Action... t) { name = n; priority = p; takes = t.length == 0 ? EnumSet.noneOf(Action.class) : EnumSet.copyOf(List.of(t)); }
        @Override public int priority() { return priority; }
        @Override public boolean active() { return on; }
        @Override public boolean press(Action a) { if (!takes.contains(a)) return false; LOG.add(name + "+" + a); return true; }
        @Override public void hold(Action a, int t) { LOG.add(name + "=" + t); }
        @Override public void release(Action a, int t) { LOG.add(name + "-" + a + t); }
        @Override public boolean blocksMovement() { return frozen; }
    }
    static void log(String want) { if (!LOG.toString().equals(want)) throw new AssertionError("expected " + want + " but got " + LOG); LOG.clear(); }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] args) {
        Ctx editor = new Ctx("e", 900, Action.PAINT, Action.SCROLL_IN), hider = new Ctx("h", 300, Action.PAINT, Action.SHIFT, Action.LEFT);
        InputRouter r = new InputRouter(List.of(editor, hider));

        check(r.down(Action.PAINT), "consumed"); r.up(Action.PAINT); log("[e+PAINT, e-PAINT0]");
        editor.on = false; r.down(Action.PAINT); editor.on = true; r.down(Action.PAINT); r.up(Action.PAINT); log("[h+PAINT, h-PAINT0]");   // the owner keeps the release, repeats ignored

        // Context ends while held: one release, then the key is dead until pressed again.
        r.down(Action.SHIFT); r.tick(); r.tick(); hider.on = false; r.tick(); hider.on = true; r.tick(); check(r.owned(Action.SHIFT), "still kept from vanilla");
        r.up(Action.SHIFT); log("[h+SHIFT, h=1, h=2, h-SHIFT3]"); check(!r.isHeld(Action.SHIFT), "up");
        r.down(Action.SHIFT); r.tick(); r.up(Action.SHIFT); log("[h+SHIFT, h=1, h-SHIFT1]");

        // Screen or phase change: walking goes on, everything else needs a new press.
        r.down(Action.FORWARD); r.down(Action.LEFT); r.down(Action.SHIFT); r.down(Action.JUMP); r.releaseAll(); r.releaseAll(); r.tick(); log("[h+LEFT, h+SHIFT, h-SHIFT0, h-LEFT0]");
        check(!r.owned(Action.FORWARD) && r.isHeld(Action.FORWARD), "walking goes on"); check(r.owned(Action.LEFT) && r.owned(Action.SHIFT) && r.owned(Action.JUMP), "others are dead");
        r.verify(a -> a == Action.FORWARD); check(!r.isHeld(Action.SHIFT) && r.isHeld(Action.FORWARD), "missed releases are found"); r.clear(); log("[]");

        check(r.tap(Action.SCROLL_IN) && !r.tap(Action.SCROLL_OUT), "wheel falls through to the zoom"); log("[e+SCROLL_IN, e-SCROLL_IN0]");
        hider.frozen = true; r.down(Action.JUMP); hider.frozen = false; check(r.owned(Action.JUMP), "no late jump"); r.up(Action.JUMP); check(!r.owned(Action.JUMP), "jump again");
        r.down(Action.SHIFT); r.clear(); log("[h+SHIFT, h-SHIFT0]");
    }
}
