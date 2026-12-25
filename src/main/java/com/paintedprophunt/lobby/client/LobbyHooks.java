package com.paintedprophunt.lobby.client;

import com.mojang.blaze3d.vertex.PoseStack;

import java.util.function.Consumer;

/** Where other modules connect to the desk. Client thread. The bell is silent until the taunt module connects. */
public final class LobbyHooks {
    private LobbyHooks() {}
    /** Right click on the red button or the sketchbook. */
    public static volatile Runnable openPanel = com.paintedprophunt.client.UiScreens::openHostPanel;
    /** The bell was rung or the note stepped on: TauntActions::trial. */
    public static volatile Runnable trialTaunt = () -> {};
    /** The player stepped onto the practice mat or left it. */
    public static volatile Consumer<Boolean> practice = com.paintedprophunt.client.GameActions::practice;

    /** Draws a board of another module in place of ours. Pose: origin at the middle of the page, x right, y down, 16 points per block; keep to 288 x 288. */
    public interface Board { void draw(PoseStack pose, int light); }
    /** Null = our own drawing. */
    public static volatile Board settingsBoard, mapBoard;
}
