package com.paintedprophunt.map;

import com.paintedprophunt.map.Manifest.Weather;
import net.minecraft.network.protocol.game.ClientboundGameEventPacket;
import net.minecraft.network.protocol.game.ClientboundSetTimePacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.TriState;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobDespawnEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** Rules of the two game levels; every other level is left alone. The mixins read time and game rules from here. */
public final class WorldRules {
    private WorldRules() {}
    private static final GameRules RULES = rules();
    private static volatile long deskTime = 6000, arenaTime = 6000;

    private static GameRules rules() {
        GameRules r = new GameRules();
        for (GameRules.Key<GameRules.BooleanValue> k : java.util.List.of(GameRules.RULE_DOFIRETICK, GameRules.RULE_MOBGRIEFING, GameRules.RULE_DOMOBSPAWNING, GameRules.RULE_DOMOBLOOT, GameRules.RULE_DOBLOCKDROPS, GameRules.RULE_DOENTITYDROPS,
                GameRules.RULE_NATURAL_REGENERATION, GameRules.RULE_DAYLIGHT, GameRules.RULE_WEATHER_CYCLE, GameRules.RULE_DOINSOMNIA, GameRules.RULE_DO_PATROL_SPAWNING, GameRules.RULE_DO_TRADER_SPAWNING, GameRules.RULE_DISABLE_RAIDS, GameRules.RULE_SHOWDEATHMESSAGES, GameRules.RULE_ANNOUNCE_ADVANCEMENTS,
                GameRules.RULE_DO_WARDEN_SPAWNING, GameRules.RULE_DO_VINES_SPREAD, GameRules.RULE_FALL_DAMAGE, GameRules.RULE_FIRE_DAMAGE, GameRules.RULE_DROWNING_DAMAGE, GameRules.RULE_FREEZE_DAMAGE)) r.getRule(k).set(k == GameRules.RULE_DISABLE_RAIDS, null);
        r.getRule(GameRules.RULE_KEEPINVENTORY).set(true, null); r.getRule(GameRules.RULE_DO_IMMEDIATE_RESPAWN).set(true, null); r.getRule(GameRules.RULE_RANDOMTICKING).set(0, null); r.getRule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT).set(0, null);
        return r;
    }

    public static GameRules gameRules() { return RULES; }
    public static long time(Level l) { return l.dimension() == Dims.DESK ? deskTime : arenaTime; }

    /** Fixed hour and weather of a level, told to everyone who is already there. */
    static void set(ServerLevel l, int time, Weather w) {
        if (l.dimension() == Dims.DESK) deskTime = time; else arenaTime = time;
        l.setRainLevel(w == Weather.CLEAR ? 0 : 1); l.setThunderLevel(w == Weather.THUNDER ? 1 : 0); l.updateSkyBrightness();
        for (ServerPlayer p : l.players()) {
            p.connection.send(new ClientboundSetTimePacket(l.getGameTime(), time, false));
            p.connection.send(new ClientboundGameEventPacket(w == Weather.CLEAR ? ClientboundGameEventPacket.STOP_RAINING : ClientboundGameEventPacket.START_RAINING, 0));
            p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.RAIN_LEVEL_CHANGE, l.getRainLevel(1))); p.connection.send(new ClientboundGameEventPacket(ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE, l.getThunderLevel(1)));
        }
    }

    static void register() {
        // LOWEST: other modules may use a click for their own purpose first; vanilla's reaction never happens here.
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerInteractEvent.RightClickBlock.class, e -> stop(e, e.getLevel()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerInteractEvent.RightClickItem.class, e -> stop(e, e.getLevel()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerInteractEvent.LeftClickBlock.class, e -> stop(e, e.getLevel()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerInteractEvent.EntityInteract.class, e -> stop(e, e.getLevel()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, PlayerInteractEvent.EntityInteractSpecific.class, e -> stop(e, e.getLevel()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, AttackEntityEvent.class, e -> stop(e, e.getEntity().level()));
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ItemTossEvent.class, e -> { if (Dims.serverGame(e.getPlayer().level())) { e.getPlayer().getInventory().add(e.getEntity().getItem()); e.setCanceled(true); } });
        NeoForge.EVENT_BUS.addListener(ItemEntityPickupEvent.Pre.class, e -> { if (Dims.game(e.getPlayer().level())) e.setCanPickup(TriState.FALSE); });
        NeoForge.EVENT_BUS.addListener(BlockEvent.BreakEvent.class, e -> { if (e.getLevel() instanceof Level l) stop(e, l); });
        NeoForge.EVENT_BUS.addListener(BlockEvent.EntityPlaceEvent.class, e -> { if (e.getLevel() instanceof Level l) stop(e, l); });
        NeoForge.EVENT_BUS.addListener(BlockEvent.FarmlandTrampleEvent.class, e -> { if (e.getLevel() instanceof Level l) stop(e, l); });
        NeoForge.EVENT_BUS.addListener(LivingIncomingDamageEvent.class, e -> { if (!e.getSource().is(DamageTypes.GENERIC_KILL)) stop(e, e.getEntity().level()); });
        NeoForge.EVENT_BUS.addListener(MobDespawnEvent.class, e -> { if (Dims.game(e.getEntity().level())) e.setResult(MobDespawnEvent.Result.DENY); });
        NeoForge.EVENT_BUS.addListener(EntityJoinLevelEvent.class, e -> {
            if (Dims.serverGame(e.getLevel()) && (e.getEntity() instanceof ItemEntity || e.getEntity() instanceof ExperienceOrb || e.getEntity() instanceof FallingBlockEntity) && !e.getEntity().getTags().contains(Dressing.TAG)) e.setCanceled(true);
        });
        NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, e -> { if (Dims.serverGame(e.getEntity().level()) && e.getEntity().getFoodData().getExhaustionLevel() > 0) e.getEntity().getFoodData().setExhaustion(0); });
    }

    private static void stop(ICancellableEvent e, Level l) { if (Dims.game(l)) e.setCanceled(true); }
}
