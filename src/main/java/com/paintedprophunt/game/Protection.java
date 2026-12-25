package com.paintedprophunt.game;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingBreatheEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingSwapItemsEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.entity.player.PlayerXpEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** Ordinary survival rules are off for participants inside the game levels. Nobody else is affected. */
final class Protection {
    private Protection() {}

    private static boolean on(Entity e) { return e instanceof Player p && Engine.INSTANCE.guarded(p); }
    private static void stop(ICancellableEvent e, Entity who) { if (on(who)) e.setCanceled(true); }

    static void register(IEventBus bus) {
        bus.addListener((EntityInvulnerabilityCheckEvent e) -> { if (on(e.getEntity())) e.setInvulnerable(true); });
        bus.addListener(EventPriority.HIGHEST, (LivingDeathEvent e) -> { if (on(e.getEntity())) { e.setCanceled(true); e.getEntity().setHealth(e.getEntity().getMaxHealth()); } });
        bus.addListener((LivingDropsEvent e) -> stop(e, e.getEntity()));
        bus.addListener((ItemEntityPickupEvent.Pre e) -> { if (on(e.getPlayer())) e.setCanPickup(TriState.FALSE); });
        bus.addListener((PlayerXpEvent.PickupXp e) -> stop(e, e.getEntity()));
        bus.addListener((ItemTossEvent e) -> {
            if (!on(e.getPlayer())) return;
            e.setCanceled(true);
            e.getPlayer().getInventory().add(e.getEntity().getItem());
            e.getPlayer().inventoryMenu.sendAllDataToRemote();
        });
        // Nobody drowns, and a breath that never runs down is not broadcast twice a second.
        bus.addListener((LivingBreatheEvent e) -> { if (on(e.getEntity())) { e.setCanBreathe(true); e.setConsumeAirAmount(0); } });
        bus.addListener((LivingSwapItemsEvent.Hands e) -> stop(e, e.getEntity()));
        bus.addListener((EntityMountEvent e) -> { if (e.isMounting()) stop(e, e.getEntityMounting()); });
        // Last in line, so that a module can still react to a click on something of its own.
        bus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.RightClickBlock e) -> stop(e, e.getEntity()));
        bus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.RightClickItem e) -> stop(e, e.getEntity()));
        bus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.LeftClickBlock e) -> stop(e, e.getEntity()));
        bus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.EntityInteract e) -> stop(e, e.getEntity()));
        bus.addListener(EventPriority.LOWEST, (PlayerInteractEvent.EntityInteractSpecific e) -> stop(e, e.getEntity()));
        bus.addListener(EventPriority.LOWEST, (AttackEntityEvent e) -> stop(e, e.getEntity()));
        bus.addListener((BlockEvent.BreakEvent e) -> stop(e, e.getPlayer()));
        bus.addListener((BlockEvent.EntityPlaceEvent e) -> stop(e, e.getEntity()));
        bus.addListener((BlockEvent.FarmlandTrampleEvent e) -> stop(e, e.getEntity()));
    }
}
