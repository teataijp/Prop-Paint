package com.paintedprophunt.ui;

import com.paintedprophunt.ui.client.UiClient;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;

/** HUD, match panel, map browser, results. Client only; the server knows nothing of it. */
public final class UiModule {
    private UiModule() {}

    public static void init(IEventBus bus) { if (FMLEnvironment.dist == Dist.CLIENT) UiClient.init(bus); }
}
