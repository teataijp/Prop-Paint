package com.paintedprophunt.client;

import com.paintedprophunt.taunt.TauntNet;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.PacketDistributor;

/** Requests to the server, which decides. Harmless at any time. */
public final class TauntActions {
    private TauntActions() {}
    /** The practice button on the desk: everybody near hears a random taunt with the lobby's radius. */
    public static void trial() { ask(true); }
    /** The hider's own taunt key. Works in every form, also while locked or painting. */
    public static void manual() { ask(false); }
    private static void ask(boolean trial) { if (ClientState.open && Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new TauntNet.Ask(ClientState.matchId, trial)); }
}
