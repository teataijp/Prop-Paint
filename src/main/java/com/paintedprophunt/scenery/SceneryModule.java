package com.paintedprophunt.scenery;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Custom meshes, 3D lettering, pictures and ropes of maps and lobby (docs/SCENERY.md). */
public final class SceneryModule {
    private SceneryModule() {}

    public static void init(IEventBus bus) {
        bus.addListener(SceneryNet::register);
        // After the map module, so a finished arena is on its way in the same tick.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ServerTickEvent.Post.class, e -> SceneryNet.tick(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> { Scenery.clear(Scenery.DESK); Scenery.clear(Scenery.ARENA); SceneryNet.stop(); });
        if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.scenery.client.SceneryClient.init(bus);
    }
}
