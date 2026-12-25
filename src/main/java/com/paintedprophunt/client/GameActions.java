package com.paintedprophunt.client;

import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.game.GameNet;
import com.paintedprophunt.game.GameNet.Act;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.UUID;

/** Requests to the match engine for screens and controls. The server checks every one and ignores what is not allowed. */
public final class GameActions {
    private GameActions() {}

    /** Lobby, host or operator. The answer is the new ClientState.settings. */
    public static void change(MatchSettings s) { if (ready()) PacketDistributor.sendToServer(new GameNet.Choose(ClientState.matchId, s)); }
    public static void start() { act(Act.START, null); }
    /** Solo test session with this player as a hider. */
    public static void test() { act(Act.TEST, null); }
    /** Leaves the results screen for everyone. */
    public static void continueResults() { act(Act.CONTINUE, null); }
    /** Aborts the match, or the loading of its arena. */
    public static void stop() { act(Act.STOP, null); }
    public static void pause(boolean on) { act(on ? Act.PAUSE : Act.RESUME, null); }
    /** Lobby, anyone: try hider forms and painting. */
    public static void practice(boolean on) { act(on ? Act.PRACTICE_ON : Act.PRACTICE_OFF, null); }
    public static void transferHost(UUID to) { act(Act.HOST, to); }
    /** The camera now follows this participant; keeps the world around it loaded. Null lets the server choose. */
    public static void follow(UUID target) { if (ready()) PacketDistributor.sendToServer(new GameNet.Follow(ClientState.matchId, target == null ? GameNet.NOBODY : target)); }

    private static void act(Act a, UUID target) { if (ready()) PacketDistributor.sendToServer(new GameNet.Action(ClientState.matchId, a, target == null ? GameNet.NOBODY : target)); }
    private static boolean ready() { return ClientState.open && Minecraft.getInstance().getConnection() != null; }
}
