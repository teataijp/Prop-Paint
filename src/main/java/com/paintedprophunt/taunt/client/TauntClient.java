package com.paintedprophunt.taunt.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.client.TauntActions;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.taunt.TauntNet;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class TauntClient {
    private TauntClient() {}

    public static void init() {
        TauntNet.client = p -> {
            switch (p) {
                case TauntNet.Pool x -> ClipStore.offer(x);
                case TauntNet.Piece x -> ClipStore.piece(x);
                case TauntNet.Play x -> play(x);
                case TauntNet.Warn x -> ClientState.tauntTicks = x.ticks();
                default -> {}
            }
        };
        Inputs.register(new InputContext() {
            @Override public int priority() { return 290; }
            @Override public boolean active() { return ClientState.hiding(); }
            @Override public boolean press(Action a) { if (a != Action.TAUNT) return false; TauntActions.manual(); return true; }
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { ClipStore.clear(); ClientState.tauntTicks = -1; });
    }

    private static void play(TauntNet.Play p) {
        var level = Minecraft.getInstance().level;
        if (level == null || !Services.maps.isGameLevel(level)) return;
        for (TauntNet.Note n : p.notes()) TauntSound.play(n, p.radius());
    }

    /** Smooths the countdown between the server's messages, which come once a second. */
    private static void tick() {
        if (ClientState.tauntTicks < 0) return;
        BodyView me = ClientState.me();
        if (!ClientState.open || ClientState.phase != Phase.HUNT || me == null || !me.livingHider()) ClientState.tauntTicks = -1;
        else if (ClientState.tauntTicks > 0 && !ClientState.paused && !Minecraft.getInstance().isPaused()) ClientState.tauntTicks--;
    }
}
