package com.paintedprophunt.camera.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.camera.ViewMath;
import com.paintedprophunt.client.CameraHooks;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormActions;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.Role;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Left and right click walk backward and forward through the living, in name order: for the eliminated, and for a hider who is locked in place.
 * The hider's own view is one stop of that round. Only the picture changes for a hider; the server is not told and the body stays.
 */
final class Spectate implements InputContext {
    private UUID current, told, peek;
    private int index, since, peekIndex;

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

    // ---- a locked hider ----

    /** Not in Infection: a hider who joins the seekers later must not have seen where the others are. */
    private static boolean mayPeek() {
        BodyView me = ClientState.me();
        return ClientState.phase.playing() && me != null && me.livingHider() && me.lock().isPresent() && ClientState.settings.elimination() != ElimMode.INFECTION && !ClientServices.editor.isOpen();
    }
    /** Whom a locked hider is watching, or null for the own view. */
    UUID peek() { return peek != null && mayPeek() ? peek : null; }
    void home() { peek = null; peekIndex = 0; }

    private static List<UUID> others() { BodyView me = ClientState.me(); return living().stream().filter(id -> me == null || !id.equals(me.id())).toList(); }

    private void look(int step) {
        List<UUID> stops = new ArrayList<>(); stops.add(null); stops.addAll(others());
        int i = Math.max(0, stops.indexOf(peek));
        peek = stops.get(Math.floorMod(i + step, stops.size())); peekIndex = others().indexOf(peek);
    }
    /** Let go, moved by the server or opened the editor: back home for good. Someone who is gone makes room for the next. */
    void keep() {
        if (peek == null) return;
        if (!mayPeek()) { home(); return; }
        List<UUID> l = others();
        if (!l.contains(peek)) peek = ViewMath.cycle(l, peek, Math.max(0, peekIndex), 0);
        peekIndex = l.indexOf(peek);
    }

    @Override public int priority() { return 700; }
    @Override public boolean active() { return Director.mode() == Director.Mode.FOLLOW || mayPeek(); }
    @Override public boolean blocksMovement() { return Director.mode() == Director.Mode.FOLLOW; }
    @Override public boolean press(Action a) {
        boolean click = a == Action.ATTACK || a == Action.USE;
        int step = a == Action.ATTACK ? -1 : 1;
        if (!mayPeek()) { if (click) go(step); return click; }
        if (click) { look(step); return true; }
        if (peek() == null) return false;
        return switch (a) {
            case SHIFT -> { home(); yield true; }
            // Nobody turns or slides a body that is not in view. Letting go still works, and leads back.
            case LEFT, RIGHT, TURN_LEFT, TURN_RIGHT, REVERT -> true;
            case FORWARD, BACK -> FormActions.sunk();
            default -> false;
        };
    }
}
