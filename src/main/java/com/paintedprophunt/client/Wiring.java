package com.paintedprophunt.client;

import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.ui.UiActions;
import net.minecraft.network.chat.Component;

import java.util.UUID;

/** Connects the client modules that only know each other through hooks. */
public final class Wiring {
    private Wiring() {}

    public static void init() {
        CameraHooks.follow = GameActions::follow;
        com.paintedprophunt.lobby.client.LobbyHooks.trialTaunt = TauntActions::trial;
        UiActions.Link.actions = new UiActions() {
            @Override public void change(MatchSettings s) { GameActions.change(s); }
            @Override public void start() { GameActions.start(); }
            @Override public void test() { GameActions.test(); }
            @Override public void stop() { GameActions.stop(); }
            @Override public void pause(boolean on) { GameActions.pause(on); }
            @Override public void continueResults() { GameActions.continueResults(); }
            @Override public void practice(boolean on) { GameActions.practice(on); }
            @Override public void transferHost(UUID to) { GameActions.transferHost(to); }
            @Override public boolean loading() { return ClientState.loading; }
        };
        UiActions.Link.hider = new UiActions.Hider() {
            @Override public float lockProgress() { return FormActions.lockProgress; }
            @Override public boolean locking() { return FormActions.locking; }
            @Override public String lockProblem() { return FormActions.preview == null ? null : text(FormActions.preview.problem()); }
            @Override public boolean surface() { return FormActions.preview != null; }
            @Override public String reason() { return text(FormActions.reason); }
            @Override public String target() { return text(FormActions.targetName); }
            @Override public String disguise() { return text(FormActions.disguiseName()); }
        };
    }

    private static String text(Component c) { return c == null ? null : c.getString(); }
}
