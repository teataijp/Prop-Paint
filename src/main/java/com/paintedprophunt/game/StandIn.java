package com.paintedprophunt.game;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;
import java.util.UUID;

/**
 * The body of a disconnected participant. Copies size, pose and rotations of the player; the form module may refine the size through the
 * same hooks it uses for players. Never saved, never touched by vanilla interaction.
 */
public final class StandIn extends Entity {
    private static final EntityDataAccessor<Optional<UUID>> OWNER = SynchedEntityData.defineId(StandIn.class, EntityDataSerializers.OPTIONAL_UUID);
    private static final EntityDataAccessor<Float> WIDTH = SynchedEntityData.defineId(StandIn.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEIGHT = SynchedEntityData.defineId(StandIn.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> EYE = SynchedEntityData.defineId(StandIn.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> BODY_YAW = SynchedEntityData.defineId(StandIn.class, EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Float> HEAD_YAW = SynchedEntityData.defineId(StandIn.class, EntityDataSerializers.FLOAT);

    public StandIn(EntityType<? extends StandIn> type, Level level) { super(type, level); }

    static StandIn of(ServerPlayer p) {
        StandIn s = new StandIn(GameModule.STANDIN.get(), p.level());
        s.entityData.set(OWNER, Optional.of(p.getUUID()));
        s.setPose(p.getPose());
        s.size(p.getBbWidth(), p.getBbHeight(), p.getEyeHeight());
        s.entityData.set(BODY_YAW, p.yBodyRot);
        s.entityData.set(HEAD_YAW, p.getYHeadRot());
        s.moveTo(p.getX(), p.getY(), p.getZ(), p.getYRot(), p.getXRot());
        s.refreshDimensions();
        return s;
    }

    /** A fresh entity in the same state, after the chunk took the old one away. */
    StandIn again() {
        StandIn s = new StandIn(GameModule.STANDIN.get(), level());
        for (var k : java.util.List.of(WIDTH, HEIGHT, EYE, BODY_YAW, HEAD_YAW)) s.entityData.set(k, entityData.get(k));
        s.entityData.set(OWNER, entityData.get(OWNER));
        s.setPose(getPose());
        s.moveTo(getX(), getY(), getZ(), getYRot(), getXRot());
        s.refreshDimensions();
        return s;
    }

    void size(float w, float h, float eye) { entityData.set(WIDTH, w); entityData.set(HEIGHT, h); entityData.set(EYE, eye); refreshDimensions(); }

    void place(Vec3 at, float yaw) {
        moveTo(at.x, at.y, at.z, yaw, 0);
        entityData.set(BODY_YAW, yaw); entityData.set(HEAD_YAW, yaw);
        setDeltaMovement(Vec3.ZERO);
    }

    public UUID owner() { return entityData.get(OWNER).orElse(null); }

    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(OWNER, Optional.empty()); b.define(WIDTH, 0.6f); b.define(HEIGHT, 1.8f); b.define(EYE, 1.62f); b.define(BODY_YAW, 0f); b.define(HEAD_YAW, 0f);
    }

    @Override public void onSyncedDataUpdated(EntityDataAccessor<?> k) {
        super.onSyncedDataUpdated(k);
        if (k == WIDTH || k == HEIGHT || k == EYE) refreshDimensions();
    }

    @Override public EntityDimensions getDimensions(Pose pose) { return EntityDimensions.scalable(entityData.get(WIDTH), entityData.get(HEIGHT)).withEyeHeight(entityData.get(EYE)); }

    /** Stationary, but not hanging in the air: falls like the player would when nothing carries it. */
    @Override public void tick() {
        xo = getX(); yo = getY(); zo = getZ(); yRotO = getYRot(); xRotO = getXRot();
        if (level().isClientSide) { firstTick = false; return; }
        Participant p = Services.game.of(this);
        if (p == null || !Services.game.live() || p.lock.isPresent()) { setDeltaMovement(Vec3.ZERO); return; }
        setDeltaMovement(0, onGround() ? -0.08 : Math.max(-3, (getDeltaMovement().y - 0.08) * 0.98), 0);
        move(MoverType.SELF, getDeltaMovement());
        MapService.Arena a = Services.maps.arena();
        if (a != null && a.level() == level() && getY() < a.play().minY - 4) place(a.safe().pos(), a.safe().yaw());
    }

    /** Same meaning as for living entities: the yaw the body faces. */
    @Override public float getVisualRotationYInDegrees() { return entityData.get(BODY_YAW); }
    @Override public float getYHeadRot() { return entityData.get(HEAD_YAW); }

    @Override public boolean fudgePositionAfterSizeChange(EntityDimensions d) { return false; }
    @Override public boolean isPickable() { return false; }
    @Override public boolean isPushable() { return false; }
    @Override public boolean isAttackable() { return false; }
    @Override public boolean skipAttackInteraction(Entity by) { return true; }
    @Override public boolean isInvulnerableTo(DamageSource s) { return true; }
    @Override public boolean hurt(DamageSource s, float amount) { return false; }
    @Override public boolean ignoreExplosion(Explosion e) { return true; }
    @Override public boolean displayFireAnimation() { return false; }
    @Override public boolean isPushedByFluid() { return false; }
    @Override public PushReaction getPistonPushReaction() { return PushReaction.IGNORE; }
    @Override protected MovementEmission getMovementEmission() { return MovementEmission.NONE; }
    @Override protected void readAdditionalSaveData(CompoundTag t) {}
    @Override protected void addAdditionalSaveData(CompoundTag t) {}
}
