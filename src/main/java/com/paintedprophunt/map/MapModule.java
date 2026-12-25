package com.paintedprophunt.map;

import com.paintedprophunt.api.Services;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Arenas, desk level, world rules, map catalogue (§3). */
public final class MapModule {
    private MapModule() {}

    public static void init(IEventBus bus) {
        Maps maps = new Maps();
        Services.maps = maps;
        bus.addListener(MapNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> Services.game.listen(maps));
        WorldRules.register();
        // Before every other module, so the catalogue exists when a session opens itself.
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, ServerStartedEvent.class, e -> maps.started(e.getServer()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerStoppingEvent.class, e -> maps.stopping());
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, ServerTickEvent.Post.class, e -> maps.serverTick());
    }
}
