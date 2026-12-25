package com.paintedprophunt.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.PaintOp;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.paint.PaintNet;
import com.paintedprophunt.paint.client.PaintClient;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/**
 * Everything the editor needs to paint. Results show at once in ClientServices.paints; the server's answer corrects them later if needed.
 * Main thread only. surface, w and h come from FormMesh.Surface. rgb is 0xRRGGBB. All calls are harmless while nothing is open.
 */
public final class PaintActions {
    private PaintActions() {}
    public enum Tool { PENCIL, ERASER }
    /** AVAILABLE: may be asked. OUTGOING: asked by me. INCOMING: asks me. MAY_PAINT: accepted, begin(...) works. GUEST: may paint me. */
    public enum PartnerState { AVAILABLE, OUTGOING, INCOMING, MAY_PAINT, GUEST }
    /** formKey is only filled in for MAY_PAINT, so the list never tells what a teammate is disguised as. */
    public record Partner(UUID id, String name, String formKey, PartnerState state) {}

    /** Starts painting this player's current form (own, or a partner's with MAY_PAINT). False when that is not possible now. */
    public static boolean begin(UUID target, String formKey) { return PaintClient.begin(target, formKey); }
    /** Stops painting and keeps everything. Ends a partner's permission too. */
    public static void end() { PaintClient.end(); }
    public static boolean isOpen() { return PaintClient.target != null; }
    /** Null when nothing is open. If the server ends the session, this turns null and ClientServices.editor.close() is called. */
    public static UUID target() { return PaintClient.target; }
    public static String formKey() { return PaintClient.form; }
    /** Live pixels of the target, or null while blank. */
    public static Painting painting() { return isOpen() ? ClientServices.paints.get(target(), formKey()) : null; }
    /** False while paused, spectating, or closed. */
    public static boolean canPaint() { return isOpen() && PaintClient.allowed(); }

    /** Continues the drag, or starts one, through paint pixels x0, y0, x1, y1, ... of one face. Gaps between calls are filled. Another face is refused (false) until endGesture. */
    public static boolean stroke(int surface, int w, int h, Tool tool, int rgb, int size, int... points) {
        if (!canPaint() || !PaintClient.REPLICA.stroke(surface, w, h, tool == Tool.ERASER ? 0 : opaque(rgb), size, points)) return false;
        if (tool == Tool.PENCIL) RecentColors.use(rgb);
        return true;
    }
    /** The brush is off the face for a moment: the next stroke call starts a new line, still in the same undo step. */
    public static void liftBrush() { PaintClient.REPLICA.lift(); }
    /** Mouse released or face left. Everything since the first stroke becomes one undo step. */
    public static void endGesture() { PaintClient.REPLICA.endGesture(); }
    /** First pixel a square brush of this size covers around pixel c, along one axis; for the cursor. */
    public static int brushMin(int c, int size) { return PaintOp.brushMin(c, size); }

    public static boolean fill(int surface, int w, int h, int rgb) {
        if (!canPaint() || !PaintClient.REPLICA.fill(surface, w, h, opaque(rgb))) return false;
        RecentColors.use(rgb);
        return true;
    }

    public static boolean pasteAllowed() { return ClientState.settings.copyPaste(); }
    /** Pixels of a rectangle of the open painting, row by row: 0xFFRRGGBB, 0 = unpainted or outside. Null when switched off or nothing is open. */
    public static int[] copy(int surface, int x, int y, int w, int h) {
        if (!isOpen() || !pasteAllowed() || w < 1 || h < 1 || w > Canvas.MAX_SIDE || h > Canvas.MAX_SIDE) return null;
        int[] out = new int[w * h];
        Painting p = painting();
        Canvas c = p == null ? null : p.get(surface);
        if (c != null) for (int r = Math.max(0, -y); r < h && y + r < c.h; r++) for (int k = Math.max(0, -x); k < w && x + k < c.w; k++) out[r * w + k] = c.get(x + k, y + r);
        return out;
    }
    /** Puts argb (pw * ph, 0 = keep what is there) with its top left corner at x, y; the rest is clipped. One undo step. */
    public static boolean paste(int surface, int w, int h, int x, int y, int pw, int ph, int[] argb) {
        return canPaint() && pasteAllowed() && PaintClient.REPLICA.paste(surface, w, h, x, y, pw, ph, argb);
    }

    /** Undo and redo pixels come back from the server after one round trip; the buttons' state changes at once. */
    public static boolean undo() { return canPaint() && PaintClient.REPLICA.step(false); }
    public static boolean redo() { return canPaint() && PaintClient.REPLICA.step(true); }
    public static boolean canUndo() { return PaintClient.REPLICA.undoSteps() > 0; }
    public static boolean canRedo() { return PaintClient.REPLICA.redoSteps() > 0; }

    /** The server's latest refusal in words, or null. Reading it clears it. */
    public static Component takeProblem() {
        PaintNet.Reason r = PaintClient.problem;
        PaintClient.problem = PaintNet.Reason.NONE;
        return r == PaintNet.Reason.NONE ? null : Component.translatable("paint.paintedprophunt.problem." + r.name().toLowerCase(java.util.Locale.ROOT));
    }

    // ---- painting teammates ----
    public static boolean collaborationAllowed() { return ClientState.settings.collaboration(); }
    public static void requestCollaboration(UUID owner) { ask(PaintNet.Ask.REQUEST, owner); }
    public static void acceptCollaboration(UUID artist) { ask(PaintNet.Ask.ACCEPT, artist); }
    public static void declineCollaboration(UUID artist) { ask(PaintNet.Ask.DECLINE, artist); }
    /** Withdraws a request, or ends a running permission from either side. */
    public static void endCollaboration(UUID other) { ask(PaintNet.Ask.END, other); }
    private static void ask(PaintNet.Ask a, UUID other) { PaintClient.send(new PaintNet.Collaborate(ClientState.matchId, a, other)); }

    /** Other hiders, those with a relation to me first. Empty while switched off or when I am no hider. */
    public static List<Partner> partners() {
        var me = Minecraft.getInstance().player;
        if (me == null || !collaborationAllowed() || !ClientState.hiding()) return List.of();
        List<Partner> out = new ArrayList<>();
        for (PaintNet.Partner p : PaintClient.partners) {
            BodyView b = ClientState.body(p.other());
            if (b != null) out.add(new Partner(p.other(), b.name(), p.relation() == PaintNet.Relation.MAY_PAINT ? b.appearance().formKey() : "", PartnerState.valueOf(p.relation().name())));
        }
        out.sort(Comparator.comparing(Partner::state).reversed());
        for (BodyView b : ClientState.bodies.values())
            if (!b.id().equals(me.getUUID()) && b.connected() && (b.livingHider() || ClientState.phase == Phase.LOBBY) && out.stream().noneMatch(p -> p.id().equals(b.id()))) out.add(new Partner(b.id(), b.name(), "", PartnerState.AVAILABLE));
        return out;
    }

    private static int opaque(int rgb) { return 0xFF000000 | rgb; }
}
