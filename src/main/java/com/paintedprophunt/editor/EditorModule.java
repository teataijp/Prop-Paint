package com.paintedprophunt.editor;

import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;

/** The paint editor. Client only; the server's side of it is the paint module. */
public final class EditorModule {
    private EditorModule() {}

    public static void init(IEventBus bus) { if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.editor.client.EditorClient.init(); }
}
