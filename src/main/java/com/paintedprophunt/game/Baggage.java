package com.paintedprophunt.game;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.game.mixin.EquipmentAccess;
import com.paintedprophunt.game.mixin.ShoulderAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.game.ClientboundSetCarriedItemPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

/**
 * What a player owned before the session. It is stored on the player itself, so it is always written to disk in the same file and at the same
 * moment as the emptied inventory: whatever instant a crash hits, the file holds either the originals or the backup, never both or neither.
 */
final class Baggage {
    private Baggage() {}

    static boolean held(ServerPlayer p) { return p.hasData(GameModule.BAGGAGE); }

    /** Does nothing when a backup exists already, for instance after a crash during a match. */
    static void store(ServerPlayer p) {
        if (held(p)) return;
        p.stopRiding();
        if (p.isSleeping()) p.stopSleepInBed(true, true);
        p.doCloseContainer();
        Spare.write(p);
        CompoundTag t = new CompoundTag();
        t.putString("dim", p.level().dimension().location().toString());
        t.putDouble("x", p.getX()); t.putDouble("y", p.getY()); t.putDouble("z", p.getZ()); t.putFloat("yaw", p.getYRot()); t.putFloat("pitch", p.getXRot());
        t.putInt("mode", p.gameMode.getGameModeForPlayer().getId());
        t.put("inv", p.getInventory().save(new ListTag())); t.putInt("slot", p.getInventory().selected);
        t.putFloat("health", p.getHealth()); t.putFloat("absorb", p.getAbsorptionAmount()); t.putInt("air", p.getAirSupply()); t.putInt("fire", p.getRemainingFireTicks()); t.putInt("frozen", p.getTicksFrozen());
        CompoundTag food = new CompoundTag(); p.getFoodData().addAdditionalSaveData(food); t.put("food", food);
        t.putInt("level", p.experienceLevel); t.putFloat("bar", p.experienceProgress); t.putInt("xp", p.totalExperience); t.putInt("score", p.getScore());
        t.putBoolean("flying", p.getAbilities().flying); t.putBoolean("glowing", p.hasGlowingTag()); t.putBoolean("weightless", p.isNoGravity());
        ListTag fx = new ListTag();
        for (MobEffectInstance e : p.getActiveEffects()) fx.add(e.save());
        t.put("effects", fx);
        t.put("left", p.getShoulderEntityLeft().copy()); t.put("right", p.getShoulderEntityRight().copy());
        p.setData(GameModule.BAGGAGE, t);
    }

    /** Clean body for the lobby, a role or spectating. Only ever called for players whose belongings are stored. */
    static void strip(ServerPlayer p, GameType mode) {
        if (!held(p)) throw new IllegalStateException("no backup of " + p.getScoreboardName());
        ShoulderAccess s = (ShoulderAccess) p;
        s.paintedprophunt$left(new CompoundTag()); s.paintedprophunt$right(new CompoundTag());
        p.stopRiding(); p.doCloseContainer();
        p.getInventory().clearContent();
        p.setExperiencePoints(0); p.setExperienceLevels(0); p.totalExperience = 0;
        body(p, mode);
        p.setHealth(p.getMaxHealth());
        p.getFoodData().setFoodLevel(20); p.getFoodData().setSaturation(5); p.getFoodData().setExhaustion(0);
        p.inventoryMenu.sendAllDataToRemote();
    }

    private static void body(ServerPlayer p, GameType mode) {
        p.removeAllEffects(); p.setAbsorptionAmount(0);
        p.clearFire(); p.setAirSupply(p.getMaxAirSupply()); p.setTicksFrozen(0); p.setGlowingTag(false); p.setNoGravity(false);
        p.setDeltaMovement(Vec3.ZERO); p.resetFallDistance(); p.stopFallFlying();
        p.setCamera(p);
        if (p.gameMode.getGameModeForPlayer() != mode) p.setGameMode(mode);
        p.noPhysics = p.isSpectator(); // vanilla notices a tick later: a former spectator would sink into the floor and fall through
        if (mode == GameType.ADVENTURE && (p.getAbilities().flying || p.getAbilities().mayfly)) { mode.updatePlayerAbilities(p.getAbilities()); p.onUpdateAbilities(); }
    }

    /** Gives everything back, then forgets the backup, in one server task. Repeating it after a failure halfway overwrites, never adds. */
    static void restore(ServerPlayer p) {
        CompoundTag t = p.getExistingData(GameModule.BAGGAGE).orElse(null);
        if (t == null) return;
        strip(p, GameType.byId(t.getInt("mode")));
        p.getInventory().load(t.getList("inv", Tag.TAG_COMPOUND));
        p.getInventory().selected = Math.floorMod(t.getInt("slot"), 9);
        p.connection.send(new ClientboundSetCarriedItemPacket(p.getInventory().selected));
        ((EquipmentAccess) p).paintedprophunt$equip(); // armour that raises the maximum health must count before the health is set
        p.getFoodData().readAdditionalSaveData(t.getCompound("food"));
        p.experienceProgress = t.getFloat("bar"); p.totalExperience = t.getInt("xp"); p.setExperienceLevels(t.getInt("level")); p.setScore(t.getInt("score"));
        for (Tag e : t.getList("effects", Tag.TAG_COMPOUND)) { MobEffectInstance i = MobEffectInstance.load((CompoundTag) e); if (i != null) p.addEffect(i); }
        p.setHealth(t.getFloat("health")); p.setAbsorptionAmount(t.getFloat("absorb"));
        p.setAirSupply(t.getInt("air")); p.setRemainingFireTicks(t.getInt("fire")); p.setTicksFrozen(t.getInt("frozen"));
        p.setGlowingTag(t.getBoolean("glowing")); p.setNoGravity(t.getBoolean("weightless"));
        ShoulderAccess s = (ShoulderAccess) p;
        s.paintedprophunt$left(t.getCompound("left")); s.paintedprophunt$right(t.getCompound("right"));
        if (p.getAbilities().mayfly && t.getBoolean("flying")) { p.getAbilities().flying = true; p.onUpdateAbilities(); }
        ServerLevel l = p.server.getLevel(ResourceKey.create(Registries.DIMENSION, ResourceLocation.parse(t.getString("dim"))));
        if (l != null && !Services.maps.isGameLevel(l)) p.teleportTo(l, t.getDouble("x"), t.getDouble("y"), t.getDouble("z"), t.getFloat("yaw"), t.getFloat("pitch"));
        else {
            l = p.server.overworld();
            Vec3 at = p.adjustSpawnLocation(l, l.getSharedSpawnPos()).getBottomCenter();
            p.teleportTo(l, at.x, at.y, at.z, l.getSharedSpawnAngle(), 0);
        }
        p.removeData(GameModule.BAGGAGE);
        Spare.delete(p);
        p.inventoryMenu.sendAllDataToRemote();
    }

    static void move(ServerPlayer p, ServerLevel level, MapService.Spot at) {
        p.stopRiding();
        p.setDeltaMovement(Vec3.ZERO);
        p.resetFallDistance();
        p.teleportTo(level, at.pos().x, at.pos().y, at.pos().z, at.yaw(), 0);
        p.setYBodyRot(at.yaw());
    }
}
