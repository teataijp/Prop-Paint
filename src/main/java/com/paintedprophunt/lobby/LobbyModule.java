package com.paintedprophunt.lobby;

import com.paintedprophunt.api.Services;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** The artist's desk at runtime: exhibition, boards, panel, practice mat, trial taunts. The build itself comes from tools/assets/lobby.py. */
public final class LobbyModule {
    private LobbyModule() {}

    public static void init(IEventBus bus) {
        Services.lobby = Lobby.INSTANCE;
        bus.addListener(LobbyNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> Services.game.listen(Lobby.INSTANCE));
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> Lobby.INSTANCE.started(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppingEvent e) -> Lobby.INSTANCE.stopping());
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> Lobby.INSTANCE.serverTick());
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> Lobby.INSTANCE.forget(e.getEntity()));
        if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.lobby.client.LobbyClient.init();
    }
}
