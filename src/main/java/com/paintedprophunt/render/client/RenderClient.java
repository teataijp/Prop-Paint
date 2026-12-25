package com.paintedprophunt.render.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.core.Phase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

public final class RenderClient {
    private RenderClient() {}
    private static int match; private static Phase phase = Phase.LOBBY; private static Object level;

    public static void init(IEventBus bus) {
        ClientServices.forms = FormsImpl.INSTANCE;
        // stand-ins are drawn by Bodies like players; without a session there is nothing to see
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> BuiltInRegistries.ENTITY_TYPE.getOptional(PaintedPropHunt.id("standin")).ifPresent(t -> e.registerEntityRenderer(t, NoopRenderer::new)));
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) m -> FormsImpl.INSTANCE.clear()));
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> FormsImpl.INSTANCE.frame++);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> FormsImpl.INSTANCE.clear());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> {
            Minecraft mc = Minecraft.getInstance();
            boolean reset = match != ClientState.matchId || phase != Phase.LOBBY && ClientState.phase == Phase.LOBBY || level != mc.level;
            match = ClientState.matchId; phase = ClientState.phase; level = mc.level;
            if (reset) FormsImpl.INSTANCE.clear();
            FormsImpl.INSTANCE.tick(mc);
        });
    }
}
