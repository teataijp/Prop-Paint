package com.paintedprophunt.game;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.game.client.GameClient;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

import java.util.function.Supplier;

public final class GameModule {
    private GameModule() {}

    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, PaintedPropHunt.MODID);
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, PaintedPropHunt.MODID);

    public static final Supplier<EntityType<StandIn>> STANDIN = ENTITIES.register("standin", () -> EntityType.Builder.<StandIn>of(StandIn::new, MobCategory.MISC)
            .sized(0.6f, 1.8f).clientTrackingRange(10).updateInterval(2).noSave().noSummon().fireImmune().build("paintedprophunt:standin"));
    static final Supplier<AttachmentType<CompoundTag>> BAGGAGE = ATTACHMENTS.register("baggage", () -> AttachmentType.builder(() -> new CompoundTag()).serialize(CompoundTag.CODEC).copyOnDeath().build());

    public static void init(IEventBus bus) {
        ENTITIES.register(bus);
        ATTACHMENTS.register(bus);
        Services.game = Engine.INSTANCE;
        BodyView.SERVER = Engine.INSTANCE::view;
        bus.addListener(GameNet::register);
        var events = NeoForge.EVENT_BUS;
        events.addListener((RegisterCommandsEvent e) -> PaintCommand.register(e.getDispatcher()));
        events.addListener(EventPriority.LOWEST, (ServerStartedEvent e) -> Engine.INSTANCE.started(e.getServer()));
        events.addListener((ServerStoppingEvent e) -> Engine.INSTANCE.stopping());
        events.addListener((ServerTickEvent.Post e) -> Engine.INSTANCE.tick());
        events.addListener((PlayerEvent.PlayerLoggedInEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Engine.INSTANCE.login(p); });
        events.addListener((PlayerEvent.PlayerLoggedOutEvent e) -> { if (e.getEntity() instanceof ServerPlayer p) Engine.INSTANCE.logout(p); });
        Protection.register(events);
        if (FMLEnvironment.dist.isClient()) GameClient.init(bus);
    }
}
