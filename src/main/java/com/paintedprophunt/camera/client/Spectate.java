package com.paintedprophunt.camera.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.camera.ViewMath;
import com.paintedprophunt.client.CameraHooks;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.core.Role;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** Follow spectator: left and right click walk backward and forward through the living, in name order. */
final class Spectate implements InputContext {
    private UUID current, told;
    private int index, since;

    private static List<UUID> living() {
        return ClientState.bodies.values().stream().filter(v -> v.alive() && v.role() != Role.SPECTATOR)
                .sorted(Comparator.comparing((BodyView v) -> v.name().toLowerCase(java.util.Locale.ROOT)).thenComparing(BodyView::id)).map(BodyView::id).toList();
    }

    UUID current() { return current; }

    private void go(int step) {
        List<UUID> l = living();
        current = ViewMath.cycle(l, current, index, step);
        index = Math.max(0, l.indexOf(current));
        if (!java.util.Objects.equals(current, told) || ++since >= 20) { told = current; since = 0; CameraHooks.follow.accept(current); }
    }

    /** Keeps the target valid. The hook is repeated, so a server that missed or could not yet serve it catches up. */
    void tick() { go(0); }

    void leave() { if (told != null) CameraHooks.follow.accept(null); current = told = null; index = since = 0; }

    @Override public int priority() { return 700; }
    @Override public boolean active() { return Director.mode() == Director.Mode.FOLLOW; }
    @Override public boolean blocksMovement() { return true; }
    @Override public boolean press(Action a) {
        if (a != Action.ATTACK && a != Action.USE) return false;
        go(a == Action.ATTACK ? -1 : 1);
        return true;
    }
}
