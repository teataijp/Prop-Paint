package com.paintedprophunt.paint;

import com.paintedprophunt.api.Services;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class PaintModule {
    private PaintModule() {}

    public static void init(IEventBus bus) {
        Services.paint = PaintServer.INSTANCE;
        bus.addListener(PaintNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> Services.game.listen(PaintServer.INSTANCE)));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> PaintServer.INSTANCE.serverTick());
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> PaintServer.INSTANCE.forget());
        if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.paint.client.PaintClient.init();
    }
}
