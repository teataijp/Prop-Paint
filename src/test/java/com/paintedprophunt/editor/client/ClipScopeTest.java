package com.paintedprophunt.editor.client;

import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.editor.Clip;
import com.paintedprophunt.editor.EditorState.Tool;

import java.util.UUID;

/** Copied pixels last for one match, across closing and opening the editor, and no longer. */
public final class ClipScopeTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] a) throws Exception {
        UUID me = new UUID(1, 1); Clip c = new Clip(1, 1, new int[]{0xFF112233});
        ClientState.matchId = 4; new EditorScreen(new Easel(), me);
        EditorScreen.clip = c; EditorScreen.S.tool = Tool.PASTE;
        new EditorScreen(new Easel(), me); check(EditorScreen.clip == c && EditorScreen.S.tool == Tool.PASTE, "kept within the match");
        ClientState.matchId = 5; new EditorScreen(new Easel(), me); check(EditorScreen.clip == null && EditorScreen.S.tool == Tool.PENCIL, "gone in the next match");
    }
}
