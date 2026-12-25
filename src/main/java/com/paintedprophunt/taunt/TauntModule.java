package com.paintedprophunt.taunt;

import com.paintedprophunt.api.Services;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

import java.util.List;

public final class TauntModule {
    private TauntModule() {}

    public static void init(IEventBus bus) {
        bus.addListener(TauntNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> e.enqueueWork(() -> Services.game.listen(TauntServer.INSTANCE)));
        NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent e) -> TauntServer.INSTANCE.start(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> TauntServer.INSTANCE.stop());
        if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.taunt.client.TauntClient.init();
    }

    /** /paint reload: reads the host's clips again. Lobby only, server thread. Returns readable problems, empty when there are none. */
    public static List<String> reload() { return TauntServer.INSTANCE.reload(); }
}
