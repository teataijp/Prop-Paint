package com.paintedprophunt.editor;

import java.util.ArrayList;
import java.util.List;

/** Everything the editor's interface shows. Filled by the screen, read by layout and drawing; free of Minecraft classes. */
public final class EditorState {
    public enum Tool {
        PENCIL("pencil"), ERASER("eraser"), DROPPER("eyedropper"), FILL("fill"), SELECT("select"), PASTE("paste");
        public final String id;
        Tool(String id) { this.id = id; }
    }
    /** Gestures explained until they have been used once. */
    public enum Hint { ORBIT, TURN, ZOOM, PAN, SAMPLE, CHECK }
    public enum Mate { ASK, WAITING, ASKS_ME, MAY_PAINT, GUEST }
    public record Partner(String name, Mate state, boolean painting) {}

    public static final int MAX_SIZE = 32;
    public Tool tool = Tool.PENCIL;
    /** 0xRRGGBB. */
    public int colour = 0xB19860;
    public int size = 4;
    public boolean folded, turned, undo, redo, paused;
    /** The host allows copying: more tools. */
    public boolean pasteTools, selection, clip;
    /** The host allows painting teammates. */
    public boolean mates, matesOpen;
    public int matesScroll;
    public List<Partner> partners = List.of();
    /** Name of the teammate being painted, or empty. */
    public String painting = "";
    public List<Integer> recent = new ArrayList<>();
    public List<Hint> hints = List.of();
    /** Width of the widest hint, for the layout. */
    public int hintWidth;

    public int waiting() { int n = 0; for (Partner p : partners) if (p.state == Mate.ASKS_ME) n++; return n; }
    /** Changes whenever the layout must be made again. */
    public List<Object> shape() { return List.of(folded, turned, pasteTools, mates, matesOpen, matesScroll, partners, painting, recent.size(), recent, hints, hintWidth); }
}
