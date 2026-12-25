package com.paintedprophunt.remains.client;

import com.mojang.authlib.GameProfile;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.remains.RemainsNet;
import com.paintedprophunt.remains.Rest;
import com.raiiiden.ragdollified.MobPoseCapture;
import com.raiiiden.ragdollified.RagdollPart;
import com.raiiiden.ragdollified.RagdollTransform;
import com.raiiiden.ragdollified.api.*;
import com.raiiiden.ragdollified.client.ClientRagdollManager;
import com.raiiiden.ragdollified.config.RagdollifiedConfig;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.world.phys.Vec3;

import javax.vecmath.Quat4f;
import javax.vecmath.Vector3f;
import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.function.Consumer;

/**
 * Every client reference to Ragdollified. A body belongs to a puppet: a player entity with the victim's profile and an id of our own that never joins
 * the level. So it has the victim's skin, and no connection to the living player, who may be spectating or shooting already.
 * Bodies are not registered with the mod's server side; each client simulates its own.
 */
public final class Rag {
    private Rag() {}
    private static final int FIRST = -1_600_000_000, IDS = 1 << 24;
    private static int next;
    private static boolean broken;

    static boolean usable() { return !broken; }
    /** Ids are never used twice, because the mod removes bodies late, on its own thread. */
    static int nextId() { next = (next + 1) % IDS; return FIRST - next; }
    public static boolean ours(int id) { return id <= FIRST && id > FIRST - IDS; }

    private static void fail(String what, Throwable t) {
        if (!broken) PaintedPropHunt.LOG.warn("Ragdollified {} failed, bodies tumble without it: {}", what, t.toString());
        broken = true;
    }
    /** A new session gets another chance. */
    static void retry() { broken = false; }

    /** at: lie there without any physics. Otherwise the body starts flying. */
    static boolean spawn(ClientLevel level, RemainsNet.Body b, int id, Rest at) {
        try {
            RemotePlayer puppet = new RemotePlayer(level, new GameProfile(b.player(), b.name()));
            puppet.setId(id);
            Vec3 torso = at == null ? b.torso() : at.torso();
            puppet.setPos(torso.x, torso.y - 1.2, torso.z);
            puppet.setYRot(b.yaw()); puppet.yBodyRot = puppet.yBodyRotO = puppet.yHeadRot = b.yaw();
            Random r = new Random(b.serial());
            // Limbs thrown apart. Given here, or the mod would render the puppet to learn its pose, through everything that is hooked into players.
            Map<RagdollPart, MobPoseCapture.PartPose> pose = new EnumMap<>(RagdollPart.class);
            if (!b.lying()) {
                pose.put(RagdollPart.LEFT_ARM, new MobPoseCapture.PartPose(-.9f - r.nextFloat() * .7f, 0, -.25f)); pose.put(RagdollPart.RIGHT_ARM, new MobPoseCapture.PartPose(-.9f - r.nextFloat() * .7f, 0, .25f));
                pose.put(RagdollPart.LEFT_LEG, new MobPoseCapture.PartPose(-.35f, 0, 0)); pose.put(RagdollPart.RIGHT_LEG, new MobPoseCapture.PartPose(.3f, 0, 0));
            }
            MobPoseCapture.storePose(id, new MobPoseCapture.MobPose(pose));
            double scale = RagdollifiedConfig.get(RagdollifiedConfig.INITIAL_VELOCITY_SCALE);
            Vec3 v = at != null ? Vec3.ZERO : b.velocity().scale(scale > .01 ? 1 / scale : 1);
            RagdollifiedApi.spawn(puppet, SpawnOptions.builder().persistent(true).hideEntity(false).spawnTransform(new RagdollSpawnTransform(puppet.position(), b.yaw(), 0, v, b.lying())).build());
            if (at != null) RagdollifiedApi.park(id, transforms(at));
            return true;
        } catch (IllegalStateException e) { return false; } // its queue refused
        catch (Throwable t) { fail("spawn", t); return false; }
    }

    static boolean exists(int id) {
        try { return RagdollifiedApi.hasRagdoll(id); } catch (Throwable t) { fail("lookup", t); return false; }
    }
    @SuppressWarnings("OptionalAssignedToNull") static boolean queued(int id) {
        try { var h = RagdollifiedApi.getHandle(id); return h != null && h.isPresent(); } catch (Throwable t) { fail("lookup", t); return false; }
    }
    static void remove(int id) {
        try { RagdollifiedApi.remove(id); } catch (Throwable t) { fail("removal", t); }
    }

    /** The shot catches a leg or the head, so the body turns over in the air instead of gliding. */
    static void kick(int id, RemainsNet.Body b) {
        try {
            Random r = new Random(b.serial() * 7L);
            RagdollPart p = r.nextInt(3) == 0 ? RagdollPart.HEAD : r.nextBoolean() ? RagdollPart.LEFT_LEG : RagdollPart.RIGHT_LEG;
            double h = Math.max(1e-6, Math.hypot(b.velocity().x, b.velocity().z)), f = 46 / h;
            ClientRagdollManager.enqueueImpulse(id, p.index, (float) (b.velocity().x * f), 9, (float) (b.velocity().z * f));
            RagdollifiedApi.flail(id, 26, 3, 42, 6);
        } catch (Throwable t) { fail("impulse", t); }
    }

    static void park(int id, Rest r) {
        try { RagdollifiedApi.park(id, transforms(r)); } catch (Throwable t) { fail("placing", t); }
    }

    /** frozen: too far away to be simulated. */
    record State(boolean settled, boolean frozen) {}
    static State state(int id) {
        try { return RagdollifiedApi.getState(id).map(s -> new State(s.settled(), s.frozen() && !s.settled())).orElse(null); } catch (Throwable t) { fail("state", t); return null; }
    }

    static Rest pose(int id) {
        try {
            Optional<RagdollTransform[]> o = RagdollifiedApi.worldPose(id);
            if (o.isEmpty()) return null;
            RagdollTransform[] w = o.get();
            float[] p = new float[Rest.PARTS * Rest.STRIDE];
            Vector3f c = w[0].position;
            for (int i = 0; i < Rest.PARTS; i++) {
                if (w[i] == null) return null;
                int a = i * Rest.STRIDE;
                p[a] = w[i].position.x - c.x; p[a + 1] = w[i].position.y - c.y; p[a + 2] = w[i].position.z - c.z;
                p[a + 3] = w[i].rotation.x; p[a + 4] = w[i].rotation.y; p[a + 5] = w[i].rotation.z; p[a + 6] = w[i].rotation.w;
            }
            return new Rest(new Vec3(c.x, c.y, c.z), p);
        } catch (Throwable t) { fail("pose", t); return null; }
    }

    private static RagdollTransform[] transforms(Rest r) {
        RagdollTransform[] t = new RagdollTransform[RagdollTransform.MAX_PARTS];
        for (int i = 0; i < Rest.PARTS; i++) {
            int a = i * Rest.STRIDE; float[] p = r.parts();
            t[i] = new RagdollTransform(i, new Vector3f((float) (r.torso().x + p[a]), (float) (r.torso().y + p[a + 1]), (float) (r.torso().z + p[a + 2])), new Quat4f(p[a + 3], p[a + 4], p[a + 5], p[a + 6]));
        }
        return t;
    }

    record Hit(int id, Vec3 at, double speed) {}
    /** Called on the client thread. */
    static void onImpact(double from, Consumer<Hit> c) {
        try { RagdollifiedApi.addCollisionListener(h -> { if (h.isTerrain() && ours(h.entityId())) c.accept(new Hit(h.entityId(), h.position(), h.impactSpeed())); }, from); }
        catch (Throwable t) { fail("listener", t); }
    }
}
