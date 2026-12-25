package com.paintedprophunt.render;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;

/** Painted forms on the screen. Client only; the geometry rules in this package are pure and shared with tests. */
public final class RenderModule {
    private RenderModule() {}

    public static void init(IEventBus bus) { if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.render.client.RenderClient.init(bus); }
}
