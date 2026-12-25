package com.paintedprophunt.remains;

import com.paintedprophunt.api.Services;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

public final class RemainsModule {
    private RemainsModule() {}

    public static void init(IEventBus bus) {
        Services.remains = RemainsServer.INSTANCE;
        bus.addListener(RemainsNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> Services.game.listen(RemainsServer.INSTANCE)));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> RemainsServer.INSTANCE.stop());
        if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.remains.client.RemainsClient.init();
    }
}
