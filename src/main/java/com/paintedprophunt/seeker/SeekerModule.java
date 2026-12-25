package com.paintedprophunt.seeker;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import net.minecraft.world.entity.Entity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

public final class SeekerModule {
    private SeekerModule() {}

    public static void init(IEventBus bus) {
        Services.seekers = RifleServer.INSTANCE;
        Sounds.SOUNDS.register(bus);
        bus.addListener(SeekerNet::register);
        bus.addListener((FMLCommonSetupEvent e) -> Services.game.listen(RifleServer.INSTANCE));
        // A seeker shoots and paints, nothing else.
        IEventBus game = NeoForge.EVENT_BUS;
        game.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickBlock e) -> refuse(e, e.getEntity()));
        game.addListener(EventPriority.HIGH, (PlayerInteractEvent.RightClickItem e) -> refuse(e, e.getEntity()));
        game.addListener(EventPriority.HIGH, (PlayerInteractEvent.LeftClickBlock e) -> refuse(e, e.getEntity()));
        game.addListener(EventPriority.HIGH, (PlayerInteractEvent.EntityInteract e) -> refuse(e, e.getEntity()));
        game.addListener(EventPriority.HIGH, (PlayerInteractEvent.EntityInteractSpecific e) -> refuse(e, e.getEntity()));
        game.addListener(EventPriority.HIGH, (AttackEntityEvent e) -> refuse(e, e.getEntity()));
        if (FMLEnvironment.dist == Dist.CLIENT) com.paintedprophunt.seeker.client.SeekerClient.init(bus);
    }

    private static void refuse(ICancellableEvent e, Entity who) {
        if (!Services.maps.isGameLevel(who.level())) return;
        BodyView v = BodyView.of(who);
        if (v != null && v.livingSeeker()) e.setCanceled(true);
    }
}
