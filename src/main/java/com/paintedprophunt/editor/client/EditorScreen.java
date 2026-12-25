package com.paintedprophunt.editor.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.CameraFrame;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.PaintActions;
import com.paintedprophunt.client.RecentColors;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.editor.Clip;
import com.paintedprophunt.editor.EditorLayout;
import com.paintedprophunt.editor.EditorState;
import com.paintedprophunt.editor.EditorState.Hint;
import com.paintedprophunt.editor.EditorState.Tool;
import com.paintedprophunt.editor.StrokePath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * The paint editor: a transparent screen over the running game. Being a screen it has the cursor, keeps movement keys from the body and
 * comes before every input context. Everything is applied at once; closing only ends the session.
 */
public final class EditorScreen extends Screen {
    private enum Drag { NONE, STROKE, SELECT, ORBIT, TURN, PAN, SIZE, PAD, BUTTON }
    /** Degrees for dragging over the whole height of the window. */
    private static final double SWEEP = 200;
    /** Kept between openings: tool, colour, size, folded palette, copied pixels, hints already used. */
    static final EditorState S = new EditorState();
    static Clip clip;
    /** Match the copied pixels come from. */
    private static int clipMatch;
    private static final Set<Hint> USED = EnumSet.noneOf(Hint.class);
    private static boolean help;

    final Easel easel;
    private final UUID me;
    private EditorLayout layout;
    private List<Object> shape;
    private Drag drag = Drag.NONE;
    private int button = -1;
    private String down;
    private double mx, my, scrub;
    private int held; private boolean alt;
    private StrokePath stroke; private int strokeFace;
    private Tool before = Tool.PENCIL;
    // selection: a rectangle on one face, corners in paint pixels
    private int selFace; private int ax, ay, bx, by;
    private final Marks marks = new Marks();
    private final float[] quad = new float[8]; private final double[] at = new double[2];
    private String notice, tip; private float noticeUntil, tipSince;
    private int loupe = Easel.NOTHING; private float loupeAt = -1;
    private final Map<String, UUID> ids = new HashMap<>();

    EditorScreen(Easel easel, UUID me) {
        super(Component.translatable("editor.paintedprophunt.title"));
        // Paint prepared at the desk or in an earlier round must not come along.
        if (clipMatch != ClientState.matchId) { clipMatch = ClientState.matchId; clip = null; if (S.tool == Tool.PASTE) S.tool = Tool.PENCIL; }
        this.easel = easel; this.me = me; S.matesOpen = false; S.painting = "";
        if (S.tool == Tool.DROPPER) S.tool = Tool.PENCIL;
    }

    // ---- state ----
    @Override protected void init() { shape = null; refresh(); }

    /** Brings the state up to date and lays everything out again when something moved. */
    private void refresh() {
        S.undo = PaintActions.canUndo(); S.redo = PaintActions.canRedo(); S.paused = !PaintActions.canPaint(); S.turned = easel.turn.turned() || easel.orbit.panned();
        S.pasteTools = PaintActions.pasteAllowed(); S.mates = PaintActions.collaborationAllowed() && hider(); S.clip = clip != null; S.selection = selFace != 0;
        if (!S.pasteTools && (S.tool == Tool.SELECT || S.tool == Tool.PASTE)) { S.tool = Tool.PENCIL; selFace = 0; }
        if (!S.recent.equals(RecentColors.list())) S.recent = List.copyOf(RecentColors.list());
        List<Object> now = S.shape();
        if (!now.equals(shape) || layout == null || layout.w != width || layout.h != height) { hints(); shape = S.shape(); layout = new EditorLayout(width, height, S); }
    }
    private static boolean hider() { BodyView v = ClientState.me(); return ClientState.practice || v != null && v.livingHider(); }
    private void hints() {
        List<Hint> l = new ArrayList<>(); int w = 0;
        for (Hint h : Hint.values()) if (help || !USED.contains(h)) l.add(h);
        for (Hint h : l) w = Math.max(w, (int) Ui.width(Chrome.hint(h), Ui.Type.HAND));
        S.hints = l; S.hintWidth = w;
    }
    /** The note of hints is for the first look only: it goes with the first thing done here and stays away until the question mark is pressed. */
    private void used(Hint h) { acted(); }
    private void acted() { if (help || USED.size() < Hint.values().length) { help = false; USED.addAll(EnumSet.allOf(Hint.class)); hints(); } }

    private void partners() {
        List<EditorState.Partner> l = new ArrayList<>(); ids.clear();
        for (PaintActions.Partner p : PaintActions.partners()) {
            ids.put(p.name(), p.id());
            l.add(new EditorState.Partner(p.name(), switch (p.state()) { case AVAILABLE -> EditorState.Mate.ASK; case OUTGOING -> EditorState.Mate.WAITING; case INCOMING -> EditorState.Mate.ASKS_ME; case MAY_PAINT -> EditorState.Mate.MAY_PAINT; case GUEST -> EditorState.Mate.GUEST; }, p.id().equals(PaintActions.target())));
        }
        if (!l.equals(S.partners)) S.partners = l;
        S.matesScroll = Math.max(0, Math.min(S.matesScroll, l.size() - 1));
    }

    @Override public void tick() {
        if (!EditorClient.mayStay()) { EditorClient.close(); return; }
        easel.tick(); partners();
        BodyView v = ClientState.body(PaintActions.target());
        if (v == null || !v.appearance().formKey().equals(PaintActions.formKey()) || !easel.present()) { if (me.equals(PaintActions.target())) EditorClient.close(); else target(me); return; }
        Component problem = PaintActions.takeProblem();
        if (problem != null) say(problem.getString());
        if (easel.truth() && !key(GLFW.GLFW_KEY_SPACE)) easel.truth(false);
        // a pressed stepper or arrow repeats
        if (drag == Drag.BUTTON && down != null && ++held > 8 && (down.equals("larger") || down.equals("smaller"))) act(down);
    }
    private static boolean key(int code) { return InputConstants.isKeyDown(Minecraft.getInstance().getWindow().getWindow(), code); }
    private void say(String text) { notice = text; noticeUntil = Ui.time() + 2.8f; }
    private static String tr(String k, Object... a) { return Chrome.tr(k, a); }

    /** Starts painting another body, or the own one again. */
    private void target(UUID who) {
        BodyView v = ClientState.body(who);
        finish();
        if (v == null || !PaintActions.begin(who, v.appearance().formKey())) { EditorClient.close(); return; }
        selFace = 0; S.matesOpen = false; S.painting = who.equals(me) ? "" : v.name();
        easel.begin(who);
    }

    // ---- mouse ----
    @Override public boolean mouseClicked(double x, double y, int b) {
        if (EditorClient.isMouse(InputContext.Action.PAINT, b)) { onClose(); return true; }
        if (drag != Drag.NONE || layout == null) return true;
        mx = x; my = y; button = b;
        if (b == GLFW.GLFW_MOUSE_BUTTON_RIGHT) drag = hasShiftDown() && !easel.truth() ? Drag.TURN : Drag.ORBIT;
        else if (b == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) drag = Drag.PAN;
        else if (b == GLFW.GLFW_MOUSE_BUTTON_LEFT && !easel.truth()) {
            down = hasAltDown() ? null : layout.at(x, y);
            if (down != null) {
                held = 0;
                if (down.equals("size")) { drag = Drag.SIZE; scrub = S.size; } else if (down.equals("turn")) drag = Drag.PAD; else { drag = Drag.BUTTON; if (Chrome.enabled(S, down)) act(down); }
            } else if (!layout.covers(x, y)) world(x, y);
        }
        if (drag == Drag.NONE) button = -1;
        return true;
    }

    /** Left button on the model or the world. */
    private void world(double x, double y) {
        if (!easel.ready()) return;
        if (hasAltDown() || S.tool == Tool.DROPPER) { pickColour(x, y); return; }
        if (!PaintActions.canPaint()) { say(tr("note.paused")); return; }
        FormMesh.Hit h = easel.pick(x, y);
        if (h == null) { if (S.tool == Tool.SELECT) selFace = 0; return; }
        FormMesh.Surface s = h.surface();
        switch (S.tool) {
            case PENCIL, ERASER -> {
                PaintActions.Tool tool = S.tool == Tool.PENCIL ? PaintActions.Tool.PENCIL : PaintActions.Tool.ERASER; strokeFace = s.id(); drag = Drag.STROKE;
                stroke = new StrokePath(s.w(), s.h(), 2 * unit(), (sx, sy, out) -> easel.probe(strokeFace, sx, sy, out), new StrokePath.Brush() {
                    @Override public void line(int[] points) { if (stroke != null && !PaintActions.stroke(s.id(), s.w(), s.h(), tool, S.colour, S.size, points)) refused(); }
                    @Override public void lift() { PaintActions.liftBrush(); }
                });
                stroke.start(x, y); acted();
            }
            case FILL -> { if (!PaintActions.fill(s.id(), s.w(), s.h(), S.colour)) say(tr("note.other")); }
            case SELECT -> { selFace = s.id(); ax = bx = h.x(); ay = by = h.y(); drag = Drag.SELECT; }
            case PASTE -> { if (clip != null && !PaintActions.paste(s.id(), s.w(), s.h(), h.x() - clip.w() / 2, h.y() - clip.h() / 2, clip.w(), clip.h(), clip.px())) say(tr(clip.blank() ? "note.blank" : "note.other")); }
            default -> {}
        }
    }
    private void refused() { say(tr(PaintActions.canPaint() ? "note.other" : "note.paused")); PaintActions.endGesture(); stroke = null; }
    /** One real pixel in GUI pixels. */
    private static double unit() { return 1.0 / Ui.backend.scale(); }

    private void pickColour(double x, double y) {
        int c = easel.sample(x, y);
        if (c < 0) { say(tr(c == Easel.HIDDEN ? "note.hidden" : "note.nothing")); return; }
        S.colour = c; RecentColors.use(c); used(Hint.SAMPLE);
        if (S.tool == Tool.DROPPER) S.tool = before;
        click();
    }

    /** Every movement the operating system reports, not only one per frame, so curves stay curves at low frame rates. */
    public void moved(double x, double y) {
        if (drag != Drag.STROKE || stroke == null) return;
        mx = x; my = y; stroke.to(x, y);
    }
    @Override public void mouseMoved(double x, double y) {
        double dx = (x - mx) / height, dy = (y - my) / height;
        if (drag == Drag.STROKE) { moved(x, y); return; }
        mx = x; my = y;
        switch (drag) {
            case ORBIT -> { easel.orbit.rotate(dx * SWEEP, dy * SWEEP); used(Hint.ORBIT); }
            case TURN -> { easel.turn.drag(dx * SWEEP, dy * SWEEP, easel.orbit.right(), easel.orbit.up()); used(Hint.TURN); }
            case PAD -> { easel.turn.drag(dx * SWEEP * 2, dy * SWEEP * 2, easel.orbit.right(), easel.orbit.up()); used(Hint.TURN); }
            case PAN -> { easel.orbit.pan(-dx, dy, CameraFrame.last().fov(), easel.turn.radius()); used(Hint.PAN); }
            case SIZE -> { scrub = Math.clamp(scrub - dy * height / 3, 1, EditorState.MAX_SIZE); S.size = (int) Math.round(scrub); }
            case SELECT -> { if (easel.probe(selFace, x, y, at) != StrokePath.NOWHERE) { FormMesh.Surface s = easel.surface(selFace); bx = (int) Math.clamp(Math.floor(at[0]), 0, s.w() - 1); by = (int) Math.clamp(Math.floor(at[1]), 0, s.h() - 1); } }
            default -> {}
        }
    }
    @Override public boolean mouseReleased(double x, double y, int b) {
        if (b != button) return true;
        mouseMoved(x, y);
        finish();
        return true;
    }
    private void finish() { if (drag == Drag.STROKE) PaintActions.endGesture(); stroke = null; drag = Drag.NONE; button = -1; down = null; }

    @Override public boolean mouseScrolled(double x, double y, double sx, double sy) {
        double n = Math.clamp(sy, -4, 4); String c = layout == null || easel.truth() ? null : layout.at(x, y);
        if (c != null && (c.equals("size") || c.equals("larger") || c.equals("smaller"))) size(S.size + (int) Math.signum(n));
        else if (layout != null && layout.mates.has(x, y)) S.matesScroll = Math.clamp(S.matesScroll - (int) Math.signum(n), 0, Math.max(0, S.partners.size() - layout.mateRows));
        else { easel.orbit.zoom(n, easel.turn); used(Hint.ZOOM); }
        return true;
    }

    // ---- keys ----
    @Override public boolean keyPressed(int key, int scan, int mods) {
        if (key == GLFW.GLFW_KEY_ESCAPE || EditorClient.isKey(InputContext.Action.PAINT, key, scan)) { onClose(); return true; }
        if (hasControlDown()) {
            switch (letter(key, scan)) {
                case 'z' -> act(hasShiftDown() ? "redo" : "undo"); case 'y' -> act("redo");
                case 'c' -> { if (S.pasteTools) act("copy"); } case 'v' -> { if (S.pasteTools) act("paste"); }
                default -> {}
            }
            return true;
        }
        switch (key) {
            case GLFW.GLFW_KEY_SPACE -> { if (drag != Drag.STROKE) { easel.truth(true); used(Hint.CHECK); } }
            case GLFW.GLFW_KEY_LEFT_BRACKET -> size(S.size - 1); case GLFW.GLFW_KEY_RIGHT_BRACKET -> size(S.size + 1);
            case GLFW.GLFW_KEY_1 -> tool(Tool.PENCIL); case GLFW.GLFW_KEY_2 -> tool(Tool.ERASER); case GLFW.GLFW_KEY_3 -> tool(Tool.DROPPER); case GLFW.GLFW_KEY_4 -> tool(Tool.FILL);
            case GLFW.GLFW_KEY_5 -> { if (S.pasteTools) tool(Tool.SELECT); }
            default -> {
                char c = letter(key, scan);
                if (c == '[') size(S.size - 1); else if (c == ']') size(S.size + 1);
                else if (EditorClient.isKey(InputContext.Action.TAUNT, key, scan)) EditorClient.taunt();
            }
        }
        return true;
    }
    @Override public boolean keyReleased(int key, int scan, int mods) { if (key == GLFW.GLFW_KEY_SPACE) easel.truth(false); return false; }
    /** The character printed on the key, so Ctrl + Z is where the player's own keyboard has it. */
    private static char letter(int key, int scan) {
        String n = GLFW.glfwGetKeyName(key, scan);
        return n != null && n.length() == 1 && n.charAt(0) < 128 ? Character.toLowerCase(n.charAt(0)) : key > 0 && key < 128 ? Character.toLowerCase((char) key) : 0;
    }

    // ---- actions ----
    private void size(int n) { S.size = Math.clamp(n, 1, EditorState.MAX_SIZE); }
    private void tool(Tool t) {
        if (drag == Drag.STROKE) return;
        if (t == Tool.DROPPER && S.tool != Tool.DROPPER) before = S.tool;
        if (t != Tool.SELECT && t != Tool.PASTE) selFace = 0;
        S.tool = t;
    }
    private void colour(int c) { S.colour = c; if (S.tool == Tool.ERASER || S.tool == Tool.DROPPER) tool(Tool.PENCIL); }
    private void click() { minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.3f, .15f)); }

    private void act(String n) {
        if (!Chrome.enabled(S, n)) return;
        if (n.charAt(0) == '#') { colour(Integer.parseInt(n.substring(1), 16)); click(); return; }
        int space = n.indexOf(' ');
        if (space > 0) { if (n.startsWith("recent ")) { int i = Integer.parseInt(n.substring(space + 1)) - 1; if (i < S.recent.size()) colour(S.recent.get(i)); } else mate(n.substring(0, space), ids.get(n.substring(space + 1))); click(); return; }
        for (Tool t : Tool.values()) if (t.id.equals(n)) { tool(t); click(); return; }
        switch (n) {
            case "undo" -> PaintActions.undo(); case "redo" -> PaintActions.redo();
            case "larger" -> size(S.size + 1); case "smaller" -> size(S.size - 1);
            case "fold" -> S.folded = !S.folded;
            case "help" -> { boolean shown = !S.hints.isEmpty() && !S.matesOpen; help = !shown; if (shown) USED.addAll(EnumSet.allOf(Hint.class)); S.matesOpen = false; hints(); }
            case "partners" -> { S.matesOpen = !S.matesOpen; partners(); }
            case "own" -> target(me);
            case "reset" -> { easel.turn.reset(); easel.orbit.resetPan(); }
            case "turn_left" -> step(-45, 0); case "turn_right" -> step(45, 0); case "turn_up" -> step(0, -45); case "turn_down" -> step(0, 45);
            case "copy" -> copy();
            case "flip_h" -> clip = clip.flipH(); case "flip_v" -> clip = clip.flipV(); case "rotate" -> clip = clip.rotate();
            default -> {}
        }
        if (n.startsWith("flip") || n.equals("rotate")) tool(Tool.PASTE);
        if (held == 0) click();
    }
    private void step(double right, double down) { easel.turn.drag(right, down, easel.orbit.right(), easel.orbit.up()); used(Hint.TURN); }
    private void copy() {
        FormMesh.Surface s = selFace == 0 ? null : easel.surface(selFace);
        if (s == null) return;
        int x = Math.min(ax, bx), y = Math.min(ay, by), w = Math.abs(ax - bx) + 1, h = Math.abs(ay - by) + 1; int[] px = PaintActions.copy(s.id(), x, y, w, h);
        if (px == null) return;
        Clip c = new Clip(w, h, px);
        if (c.blank()) { say(tr("note.blank")); return; }
        clip = c; tool(Tool.PASTE);
    }
    private void mate(String what, UUID id) {
        if (id == null) return;
        switch (what) {
            case "ask" -> PaintActions.requestCollaboration(id);
            case "accept" -> PaintActions.acceptCollaboration(id); case "decline" -> PaintActions.declineCollaboration(id);
            case "paint" -> target(id);
            // going back to the own disguise gives the permission back by itself
            case "stop" -> { if (id.equals(PaintActions.target())) target(me); else PaintActions.endCollaboration(id); }
            default -> {}
        }
    }

    // ---- drawing ----
    @Override public void renderBackground(GuiGraphics g, int x, int y, float partial) {}
    @Override public void render(GuiGraphics g, int ix, int iy, float partial) {
        if (drag == Drag.NONE) { var m = minecraft.mouseHandler; var w = minecraft.getWindow(); mx = m.xpos() * w.getGuiScaledWidth() / w.getScreenWidth(); my = m.ypos() * w.getGuiScaledHeight() / w.getScreenHeight(); }
        alt = hasAltDown(); refresh(); paint(g, ix, iy);
    }
    /** Everything visible; mx and my must be up to date. */
    void paint(GuiGraphics g, int ix, int iy) {
        if (easel.truth()) return;
        g.pose().pushPose(); g.pose().translate(0, 0, 50);
        String hover = drag == Drag.NONE ? layout.at(mx, my) : null; boolean over = layout.covers(mx, my), sampling = drag == Drag.NONE && !over && (alt || S.tool == Tool.DROPPER);
        if (easel.ready()) world(g, over, sampling);
        Chrome.draw(g, layout, S, hover, down);
        if (sampling) {
            if (Ui.time() - loupeAt > .04f || Ui.time() < loupeAt) { loupe = easel.sample(mx, my); loupeAt = Ui.time(); }
            Chrome.loupe(g, (float) mx, (float) my, loupe, width);
        }
        if (notice != null && Ui.time() < noticeUntil) Chrome.notice(g, notice, width, height); else if (easel.tight()) Chrome.notice(g, tr("note.tight"), width, height);
        if (!java.util.Objects.equals(hover, tip)) { tip = hover; tipSince = Ui.time(); }
        String text = tip != null && Ui.time() - tipSince > .45f ? Chrome.tip(S, tip) : null;
        if (text != null) Ui.tooltip(g, text, ix, iy, width, height);
        g.pose().popPose();
    }

    /** Marks on the model: brush, face to be filled, selection, what would be pasted. */
    private void world(GuiGraphics g, boolean over, boolean sampling) {
        float u = Math.max(1, Ui.backend.scale() / 2f) * (float) unit();
        FormMesh.Surface sel = selFace == 0 ? null : easel.surface(selFace);
        if (sel != null && easel.facing(sel) && easel.corners(sel, Math.min(ax, bx), Math.min(ay, by), Math.max(ax, bx) + 1, Math.max(ay, by) + 1, quad)) marks.dashes(quad, u, Ui.WHITE, Ui.time() % 1);
        if (!over && !sampling && (drag == Drag.NONE || drag == Drag.STROKE)) {
            FormMesh.Surface s; int x, y;
            if (drag == Drag.STROKE) {
                s = easel.surface(strokeFace); if (easel.probe(strokeFace, mx, my, at) != StrokePath.ON) s = null;
                x = (int) Math.floor(at[0]); y = (int) Math.floor(at[1]); if (s != null && (x < 0 || y < 0 || x >= s.w() || y >= s.h())) s = null;
            } else { FormMesh.Hit h = easel.pick(mx, my); s = h == null ? null : h.surface(); x = h == null ? 0 : h.x(); y = h == null ? 0 : h.y(); }
            if (s != null) switch (S.tool) {
                case PENCIL, ERASER -> {
                    int bx = PaintActions.brushMin(x, S.size), by = PaintActions.brushMin(y, S.size);
                    if (easel.corners(s, Math.max(0, bx), Math.max(0, by), Math.min(s.w(), bx + S.size), Math.min(s.h(), by + S.size), quad)) marks.outline(quad, u, S.tool == Tool.PENCIL ? Ui.WHITE : Ui.PINK);
                }
                case FILL -> { if (easel.corners(s, 0, 0, s.w(), s.h(), quad)) marks.outline(quad, u, 0xFF000000 | S.colour); }
                case SELECT -> { if (easel.corners(s, x, y, x + 1, y + 1, quad)) marks.outline(quad, u, Ui.WHITE); }
                case PASTE -> { if (clip != null) preview(s, x - clip.w() / 2, y - clip.h() / 2, u); }
                default -> {}
            }
        }
        // a large copy must not hide the taunt warning
        boolean below = S.tool == Tool.PASTE && ClientState.tauntTicks >= 0 && ClientState.tauntTicks <= 200;
        if (below) Ui.clip(g, new UiBox(0, 0, width, height - 50));
        marks.draw(g);
        if (below) Ui.unclip(g);
    }

    private float[] top = new float[0], bottom = new float[0];
    /** The copied pixels where a click would put them, clipped like the paste itself. */
    private void preview(FormMesh.Surface s, int x, int y, float u) {
        int x0 = Math.max(0, x), y0 = Math.max(0, y), x1 = Math.min(s.w(), x + clip.w()), y1 = Math.min(s.h(), y + clip.h()), k = (int) Math.ceil(Math.sqrt((x1 - x0) * (double) (y1 - y0) / 4096)), cols = (x1 - x0 + k - 1) / k;
        if (top.length < cols * 2 + 2) { top = new float[cols * 2 + 2]; bottom = new float[cols * 2 + 2]; }
        if (!row(s, x0, x1, y0, k, cols, top)) return;
        for (int r = y0; r < y1; r += k) {
            if (!row(s, x0, x1, Math.min(y1, r + k), k, cols, bottom)) return;
            for (int c = 0; c < cols; ) {
                int from = c, v = pixel(s, x, y, x0 + c * k, r);
                while (++c < cols && pixel(s, x, y, x0 + c * k, r) == v) {}
                if (v != 0) marks.quad(top[from * 2], top[from * 2 + 1], bottom[from * 2], bottom[from * 2 + 1], bottom[c * 2], bottom[c * 2 + 1], top[c * 2], top[c * 2 + 1], v);
            }
            float[] t = top; top = bottom; bottom = t;
        }
        if (easel.corners(s, x0, y0, x1, y1, quad)) marks.dashes(quad, u, Ui.WHITE, Ui.time() % 1);
    }
    private boolean row(FormMesh.Surface s, int x0, int x1, int y, int k, int cols, float[] out) { for (int c = 0; c <= cols; c++) if (!easel.point(s, Math.min(x1, x0 + c * k), y, out, c * 2)) return false; return true; }
    private int pixel(FormMesh.Surface s, int x, int y, int px, int py) { return s.opaque(px, py) ? clip.px()[(py - y) * clip.w() + px - x] : 0; }

    // ---- screen ----
    @Override public boolean isPauseScreen() { return false; }
    @Override public void removed() { finish(); acted(); EditorClient.closed(this); }
    /** Name to {x, y, width, height} in GUI pixels of everything that can be clicked now; for the tours, see docs/TESTING.md. */
    public Map<String, int[]> controls() { return layout == null || easel.truth() ? Map.of() : layout.boxes(); }
    static void forget() { clip = null; USED.clear(); help = false; S.partners = List.of(); S.recent = List.of(); }
    /** For the offline pictures. */
    void mouse(double x, double y) { mx = x; my = y; }
    void select(int face, int x0, int y0, int x1, int y1) { selFace = face; ax = x0; ay = y0; bx = x1; by = y1; }
    void layOut(int w, int h) { width = w; height = h; hints(); layout = new EditorLayout(w, h, S); }
}
