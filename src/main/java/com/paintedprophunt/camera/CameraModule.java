package com.paintedprophunt.camera;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.camera.client.CameraClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/** Input router, gameplay and spectator cameras. The server only knows the spectator bounds. */
public final class CameraModule {
    private CameraModule() {}

    public static void init(IEventBus bus) {
        bus.addListener((RegisterPayloadHandlersEvent e) -> e.registrar("1").playToClient(CameraNet.Bounds.TYPE, CameraNet.Bounds.CODEC, (p, c) -> CameraClient.bounds(p.box())));
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> Services.game.listen(CameraNet.LISTENER)));
        if (FMLEnvironment.dist == Dist.CLIENT) CameraClient.init(bus);
    }
}
