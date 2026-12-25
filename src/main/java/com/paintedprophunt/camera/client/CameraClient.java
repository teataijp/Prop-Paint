package com.paintedprophunt.camera.client;

import com.paintedprophunt.client.Aim;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.Inputs;
import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;

/** Client side of this module. */
public final class CameraClient {
    private CameraClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener(Keys::register);
        ClientServices.cameras = Director.INSTANCE;
        Aim.source = Director::ray;
        Inputs.register(Director.SPECTATE);
        IEventBus bus = NeoForge.EVENT_BUS;
        Controls.listen(bus);
        bus.addListener((ClientTickEvent.Pre e) -> { Minecraft mc = Minecraft.getInstance(); Controls.tick(mc); Director.tick(mc); });
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { Controls.ROUTER.clear(); Director.leave(); });
        // Speed and size never change the field of view.
        bus.addListener(EventPriority.LOWEST, (ComputeFovModifierEvent e) -> { if (Director.active()) e.setNewFovModifier(1); });
        bus.addListener(EventPriority.LOWEST, (ViewportEvent.ComputeFov e) -> { if (e.usedConfiguredFov() && Director.active()) Director.publish(e.getCamera(), e.getFOV()); });
        bus.addListener(EventPriority.HIGHEST, (RenderHighlightEvent.Block e) -> { if (Director.active()) e.setCanceled(true); });
        // Eyes this close to a wall are normal for small bodies, and the camera keeps its own distance.
        bus.addListener((RenderBlockScreenEffectEvent e) -> { if (e.getOverlayType() == RenderBlockScreenEffectEvent.OverlayType.BLOCK && Director.active()) e.setCanceled(true); });
        bus.addListener(CopyHint::render);
    }

    public static void bounds(AABB b) { Director.bounds(b); }
}
