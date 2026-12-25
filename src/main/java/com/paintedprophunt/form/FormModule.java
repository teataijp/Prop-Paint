package com.paintedprophunt.form;

import com.paintedprophunt.api.Services;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

public final class FormModule {
    private FormModule() {}

    public static void init(IEventBus bus) {
        Services.forms = FormServer.INSTANCE;
        bus.addListener(FormNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> Services.game.listen(FormServer.INSTANCE));
        NeoForge.EVENT_BUS.addListener(Bodies::size);
        // Whoever leaves the game levels gets their ordinary size back at once.
        NeoForge.EVENT_BUS.addListener((PlayerEvent.PlayerChangedDimensionEvent e) -> Bodies.refresh(e.getEntity()));
        if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.form.client.FormClient.init();
    }
}
