package com.paintedprophunt.view;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.view.client.ViewClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** Time in seekers' view: clients of seekers measure, the server checks and adds up. See docs/VISIBILITY.md. */
public final class ViewModule {
    private ViewModule() {}

    public static void init(IEventBus bus) {
        Services.view = ViewServer.INSTANCE;
        bus.addListener(ViewNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> Services.game.listen(ViewServer.INSTANCE)));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> ViewServer.INSTANCE.reset());
        if (FMLEnvironment.dist == Dist.CLIENT) ViewClient.init(bus);
    }
}
