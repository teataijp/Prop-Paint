package com.paintedprophunt.camera.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.camera.ViewMath;
import com.paintedprophunt.client.CameraHooks;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormActions;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.core.Role;
import net.minecraft.network.chat.Component;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Whom the camera follows. The eliminated walk backward and forward through all the living, in name order, with left and right click.
 * A living hider goes through the other hiders with one key, except in Infection. Only the picture changes for a hider; the server is not told and the body stays.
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

    // ---- a living hider ----

    private static boolean mayPeek() { return ClientState.mayWatchHiders() && ClientState.me() != null && ClientState.me().livingHider() && !ClientServices.editor.isOpen(); }
    /** Whom a living hider is watching, or null for the own view. */
    UUID peek() { return peek != null && mayPeek() ? peek : null; }
    void home() { peek = null; peekIndex = 0; }

    /** The other hiders. Seekers are not among them. */
    private static List<UUID> hiders() {
        BodyView me = ClientState.me();
        return living().stream().filter(id -> { BodyView v = ClientState.body(id); return v != null && v.livingHider() && (me == null || !id.equals(me.id())); }).toList();
    }

    private void next() {
        List<UUID> l = hiders();
        if (l.isEmpty()) { home(); FormActions.reason = Component.translatable("paintedprophunt.ui.watch.alone"); FormActions.reasonAge = 0; return; }
        // Whatever was held for the body, such as attaching or sliding, ends here. The body stands still until its player is back.
        if (peek == null) Controls.ROUTER.releaseAll();
        peek = l.get((l.indexOf(peek) + 1) % l.size()); peekIndex = l.indexOf(peek);
    }
    /** Found, or in the editor: back home for good. Someone who is gone makes room for the next. */
    void keep() {
        if (peek == null) return;
        if (!mayPeek()) { home(); return; }
        List<UUID> l = hiders();
        if (!l.contains(peek)) peek = ViewMath.cycle(l, peek, Math.max(0, peekIndex), 0);
        peekIndex = l.indexOf(peek);
    }

    @Override public int priority() { return 700; }
    @Override public boolean active() { return Director.mode() == Director.Mode.FOLLOW || mayPeek(); }
    @Override public boolean blocksMovement() { return Director.mode() == Director.Mode.FOLLOW || peek() != null; }
    @Override public boolean press(Action a) {
        if (!mayPeek()) switch (a) {
            case ATTACK -> { go(-1); return true; }
            case USE, WATCH -> { go(1); return true; }
            default -> { return false; }
        }
        if (a == Action.WATCH) { next(); return true; }
        if (peek() == null) return false;
        return switch (a) {
            // Any movement key leads back. An attached body only gets its player back; the next press lets go, slides or turns.
            case FORWARD, BACK, LEFT, RIGHT, JUMP, SHIFT -> { home(); yield FormActions.locked(); }
            // Nothing happens to a body that is not in view.
            case ATTACK, USE, TURN_LEFT, TURN_RIGHT, REVERT -> true;
            default -> false;
        };
    }
}
