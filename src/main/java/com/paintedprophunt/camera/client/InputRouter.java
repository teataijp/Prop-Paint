package com.paintedprophunt.camera.client;

import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.InputContext.Action;

import java.util.EnumMap;
import java.util.List;
import java.util.function.Predicate;

/** Press ownership: whichever context takes a press also gets its holds and its one release. Free of Minecraft classes. */
public final class InputRouter {
    /** Takes what is left of a press whose owner is gone, until the key is really let go. */
    private static final InputContext SINK = new InputContext() {
        @Override public int priority() { return 0; }
        @Override public boolean active() { return true; }
    };
    private static final Action[] ACTIONS = Action.values();
    private final List<InputContext> contexts;
    private final EnumMap<Action, InputContext> owner = new EnumMap<>(Action.class);
    private final int[] held = new int[ACTIONS.length];

    /** contexts must stay sorted by descending priority, as Inputs keeps them. */
    public InputRouter(List<InputContext> contexts) { this.contexts = contexts; java.util.Arrays.fill(held, -1); }

    /** Returns true when a context consumed the press. Key repeats change nothing. */
    public boolean down(Action a) {
        if (isHeld(a)) return owned(a);
        held[a.ordinal()] = 0;
        for (int i = 0; i < contexts.size(); i++) {
            InputContext c = contexts.get(i);
            if (c.active() && c.press(a)) { owner.put(a, c); return true; }
        }
        // A jump asked for while something holds the body must not fire the moment it lets go.
        if (a == Action.JUMP && blocksMovement()) owner.put(a, SINK);
        return false;
    }

    public void up(Action a) {
        int t = held[a.ordinal()];
        held[a.ordinal()] = -1;
        InputContext c = owner.remove(a);
        if (t >= 0 && c != null) c.release(a, t);
    }

    /** An input without a duration, such as a wheel notch. */
    public boolean tap(Action a) { if (isHeld(a)) return false; boolean used = down(a); up(a); return used; }

    /** Once per client tick: holds, and the release of presses whose context has ended. */
    public void tick() {
        for (Action a : ACTIONS) {
            InputContext c = owner.get(a);
            if (!isHeld(a)) continue;
            int t = ++held[a.ordinal()];
            if (c == null || c == SINK) continue;
            if (c.active()) c.hold(a, t); else drop(a);
        }
    }

    private void drop(Action a) {
        InputContext c = owner.put(a, SINK);
        if (c != null && c != SINK) c.release(a, held[a.ordinal()]);
    }

    /** Screen, focus loss, phase change: every owner hears its release, and the keys stay dead until pressed again. Plain walking goes on. */
    public void releaseAll() {
        for (Action a : ACTIONS) if (isHeld(a) && (owner.get(a) != null || a.ordinal() < Action.FORWARD.ordinal() || a.ordinal() > Action.RIGHT.ordinal())) drop(a);
    }

    /** Drops held keys that are no longer down in reality; their release may have gone to a screen. */
    public void verify(Predicate<Action> reallyDown) { for (Action a : ACTIONS) if (isHeld(a) && !reallyDown.test(a)) up(a); }

    /** World left. */
    public void clear() { for (Action a : ACTIONS) up(a); }

    public boolean isHeld(Action a) { return held[a.ordinal()] >= 0; }
    /** Belongs to a context (or did), so plain movement and vanilla must not see it. */
    public boolean owned(Action a) { return owner.get(a) != null; }
    public boolean anyActive() { for (int i = 0; i < contexts.size(); i++) if (contexts.get(i).active()) return true; return false; }
    public boolean blocksMovement() { for (int i = 0; i < contexts.size(); i++) { InputContext c = contexts.get(i); if (c.active() && c.blocksMovement()) return true; } return false; }
    public boolean blocksLook() { for (int i = 0; i < contexts.size(); i++) { InputContext c = contexts.get(i); if (c.active() && c.blocksLook()) return true; } return false; }
}
