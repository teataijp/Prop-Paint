package com.paintedprophunt.seeker.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.seeker.Motion;
import com.paintedprophunt.seeker.ShotClock;
import com.paintedprophunt.seeker.WorldScene;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/** Animation state of one seeker with the rifle on this client. Counts unpaused ticks; every picture interpolates between two of them. */
final class Gunner {
    private static final Map<UUID, Gunner> ALL = new HashMap<>();
    /** Unpaused client ticks. */
    static int clock;
    private static final float NEVER = 1000;

    final UUID id;
    final Stance stance = new Stance();
    final HandView hands = new HandView();
    private float fired = -NEVER, raised = -NEVER;
    /** Shots seen, which also decides the crayon colours. */
    int shots;
    private float prone, proneO, carry, carryO, tuck, tuckO, turnX, turnXO, turnY, turnYO, lastYaw, lastPitch;
    /** Where the muzzle and the breech were last drawn in the world, how big, and when. */
    Vec3 muzzle, port; float scale = Stance.UNIT; int seen = -100;
    private boolean first = true, thrown;

    private Gunner(UUID id) { this.id = id; shots = id.hashCode() & 0xFF; }

    static Gunner of(UUID id) { return ALL.computeIfAbsent(id, Gunner::new); }
    static void clear() { ALL.clear(); }

    /** Time inside the current tick; stands still while the match is paused. */
    static float now(float partial) { return clock + (ClientState.paused ? 0 : partial); }
    float shot(float partial) { return Math.min(NEVER, now(partial) - fired); }
    private float equip(float partial) { return Math.min(NEVER, now(partial) - raised); }

    void fire(float partial) { fired = now(partial); raised = -NEVER; shots++; carry = carryO = 0; thrown = false; }
    /** The server said no: as if nothing had happened. */
    void unfire() { fired = -NEVER; }
    void raise() { raised = clock; }
    /** Colour of the round that was fired, and of the one after it. */
    int spent() { return RifleMesh.colour(shots * 3 + 1); }
    int fresh() { return RifleMesh.colour((shots + 1) * 3 + 1); }

    static void tickAll(Minecraft mc) {
        clock++;
        for (Iterator<Gunner> i = ALL.values().iterator(); i.hasNext(); ) {
            Gunner g = i.next();
            BodyView v = ClientState.body(g.id);
            if (v == null || !v.livingSeeker()) { i.remove(); continue; }
            Entity e = v.entityId() < 0 ? null : mc.level.getEntity(v.entityId());
            g.tick(mc, v, e);
        }
        for (BodyView v : ClientState.bodies.values()) if (v.livingSeeker()) of(v.id());
    }

    private void tick(Minecraft mc, BodyView v, Entity e) {
        float shot = shot(0);
        proneO = prone; carryO = carry; tuckO = tuck; turnXO = turnX; turnYO = turnY;
        prone = Mth.approach(prone, v.prone() ? 1 : 0, 1f / Motion.LIE);
        boolean ready = ClientState.phase == Phase.HUNT && (e == null || !e.isSprinting() || shot < ShotClock.CYCLE + 4);
        carry = Mth.approach(carry, ready ? 0 : 1, ready ? 0.2f : 0.14f);
        if (e != null) {
            float yaw = e.getYHeadRot(), pitch = e.getXRot(), blocked = 0;
            if (e.distanceToSqr(mc.gameRenderer.getMainCamera().getPosition()) < 48 * 48) blocked = Math.min(1, new WorldScene(e.level(), e).blocked(e.getEyePosition(), e == mc.player ? e.getYRot() : yaw, pitch, v.prone()) * 1.5f);
            tuck += (blocked - tuck) * 0.35f;
            turnX += (Mth.clamp(Mth.wrapDegrees(yaw - lastYaw), -30, 30) - turnX) * 0.4f; turnY += (Mth.clamp(pitch - lastPitch, -30, 30) - turnY) * 0.4f;
            lastYaw = yaw; lastPitch = pitch;
        }
        if (first) { first = false; proneO = prone = v.prone() ? 1 : 0; carryO = carry; tuckO = tuck; turnX = turnXO = turnY = turnYO = 0; }
        if (e == null) return;
        boolean own = e == mc.player;
        if (passed(shot, Motion.OPEN)) Noise.OPEN.at(e, own);
        if (passed(shot, Motion.CHAMBER)) Noise.CHAMBER.at(e, own);
        if (passed(shot, Motion.CLOSE)) Noise.CLOSE.at(e, own);
        if (equip(0) == 1) Noise.EQUIP.at(e, own);
        if (!thrown && shot >= Motion.EJECT && shot < Motion.EJECT + 3) { thrown = true; Effects.eject(this, e, v); }
    }
    private static boolean passed(float t, int moment) { return t >= moment && t - 1 < moment; }

    /** Fills the shared inputs of both views. */
    Stance.In inputs(Entity e, float partial) {
        Stance.In in = stance.in;
        float pt = ClientState.paused ? 0 : partial;
        in.shot = shot(partial); in.equip = equip(partial); in.age = now(partial);
        in.prone = Mth.lerp(pt, proneO, prone); in.carry = Mth.lerp(pt, carryO, carry); in.tuck = Mth.lerp(pt, tuckO, tuck);
        in.limb = in.stride = 0;
        if (e instanceof LivingEntity l) {
            in.limb = l.walkAnimation.position(pt); in.stride = Math.min(1, l.walkAnimation.speed(pt));
            // Lying, forty percent of the speed is a full crawl.
            if (in.prone > 0) { in.limb *= 1 + in.prone; in.stride = Math.min(1, in.stride * (1 + 1.5f * in.prone)); }
        }
        hands.shift = Mth.sin(in.prone * Mth.PI); hands.swayX = Mth.lerp(pt, turnXO, turnX); hands.swayY = Mth.lerp(pt, turnYO, turnY);
        return in;
    }
    boolean drawn() { return clock - seen <= 3 && muzzle != null; }
}
