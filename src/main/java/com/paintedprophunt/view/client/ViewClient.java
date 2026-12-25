package com.paintedprophunt.view.client;

import com.paintedprophunt.api.*;
import com.paintedprophunt.client.CameraFrame;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.view.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/** Measures which hiders are on a living seeker's screen, right after each frame and with that frame's camera and poses. Shows nothing to anybody. */
public final class ViewClient {
    private ViewClient() {}

    /** Frames closer together than this many units (1/16 tick) are not measured one by one: 160 per second are plenty. */
    private static final long SPACING = 2;
    private static final double RANGE = 250;
    /** Lines per frame shared by all hidden hiders. */
    private static final int LINES = 320;

    /** One possible obstacle or target of this frame. */
    private static final class Thing implements Rays.Body {
        Entity entity; BodyView view; float partial; double x, y, z, r; Quads quads;
        @Override public Quads quads() {
            if (quads == null) quads = view != null ? Quads.of(ClientServices.forms.posed(entity, view, partial)) : mob();
            return quads;
        }
        /** An ordinary animal or NPC in its resting pose. */
        private Quads mob() {
            Vec3 p = entity.getPosition(partial); float yaw = entity instanceof LivingEntity l ? net.minecraft.util.Mth.rotLerp(partial, l.yBodyRotO, l.yBodyRot) : entity.getViewYRot(partial);
            return Quads.of(ClientServices.forms.mesh(new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(entity.getType()), new CompoundTag()), null), yaw, p.x, p.y, p.z);
        }
    }
    private static final class Target { final Sight sight = new Sight(); long used; }
    /** Size of a form at rest. */
    private record Size(Appearance form, double middle, double radius) {}

    private static final WorldSight WORLD = new WorldSight();
    private static final Rays RAYS = new Rays(WORLD);
    private static final Sight.Eye EYE = new Sight.Eye();
    private static final Vector3f AXIS = new Vector3f();
    private static final Map<UUID, Target> TARGETS = new HashMap<>();
    private static final Map<UUID, Size> SIZES = new HashMap<>();
    private static final List<Thing> THINGS = new ArrayList<>(), WANTED = new ArrayList<>();
    private static final SightLog LOG = new SightLog(ViewClient::send);
    private static int match, seq;
    private static long frame, serial;

    public static void init(IEventBus bus) {
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) m -> forget()));
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> frame(e.getPartialTick().getGameTimeDeltaPartialTick(true)));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> { LOG.clear(); forget(); seq = 0; });
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { LOG.clear(); forget(); });
    }

    private static void forget() { TARGETS.clear(); SIZES.clear(); WORLD.forget(); }

    private static long time(float partial) { return ClientState.huntTicks * ViewLedger.UNIT + Math.clamp((long) (partial * ViewLedger.UNIT), 0, ViewLedger.UNIT - 1); }

    /** A living seeker with working eyes. The waiting room is over when HUNT begins. */
    private static boolean seeking(Minecraft mc) {
        BodyView me = ClientState.me();
        return ClientState.open && ClientState.phase == Phase.HUNT && me != null && me.livingSeeker() && mc.level != null && Services.maps.isGameLevel(mc.level);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (match != ClientState.matchId || !seeking(mc)) { match = ClientState.matchId; if (!LOG.idle()) LOG.clear(); if (!TARGETS.isEmpty() || !SIZES.isEmpty()) forget(); return; }
        // No new picture for a while: loading, a stopped window.
        if (!ClientState.paused && !LOG.idle() && time(0) - LOG.last() > 10 * ViewLedger.UNIT) LOG.stop(LOG.last() + 10 * ViewLedger.UNIT);
    }

    private static void frame(float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!seeking(mc) || ClientState.paused || mc.isPaused()) return;
        CameraFrame c = CameraFrame.last(); long now = time(partial);
        if (match != ClientState.matchId || LOG.last() - now > 40 * ViewLedger.UNIT) { LOG.clear(); match = ClientState.matchId; }
        if (c.serial() == serial) return;
        serial = c.serial();
        if (!c.gameplay() || ClientServices.editor.isOpen()) { LOG.stop(now); for (Target t : TARGETS.values()) t.sight.away(); return; }
        if (!LOG.idle() && now - LOG.last() < SPACING && now >= LOG.last()) return;
        LOG.frame(now, look(mc, mc.level, c, partial));
    }

    private static List<SightLog.Glimpse> look(Minecraft mc, ClientLevel level, CameraFrame c, float partial) {
        frame++;
        Vec3 p = c.position();
        EYE.set(p.x, p.y, p.z, c.fov(), c.aspect());
        c.rotation().transform(AXIS.set(0, 0, -1)); EYE.fx = AXIS.x; EYE.fy = AXIS.y; EYE.fz = AXIS.z;
        c.rotation().transform(AXIS.set(0, 1, 0)); EYE.ux = AXIS.x; EYE.uy = AXIS.y; EYE.uz = AXIS.z;
        c.rotation().transform(AXIS.set(1, 0, 0)); EYE.rx = AXIS.x; EYE.ry = AXIS.y; EYE.rz = AXIS.z;
        THINGS.clear(); WANTED.clear();
        for (BodyView v : ClientState.bodies.values()) {
            Entity e = !v.alive() || v.entityId() < 0 ? null : level.getEntity(v.entityId());
            if (e == null || BodyView.of(e) == null || e == mc.player && ClientServices.cameras.firstPerson()) continue;
            Thing t = thing(e, v, partial);
            THINGS.add(t);
            if (v.livingHider() && EYE.sees(t.x, t.y, t.z, t.r, RANGE)) WANTED.add(t);
        }
        if (WANTED.isEmpty()) { away(); return List.of(); }
        for (Entity e : level.entitiesForRendering())
            if (e instanceof LivingEntity l && !(e instanceof Player) && !l.isBaby() && !e.isInvisible() && BodyView.of(e) == null && !e.getType().builtInRegistryHolder().key().location().getNamespace().equals("ragdollified")) {
                Thing t = new Thing(); t.entity = e; t.partial = partial; Vec3 at = e.getPosition(partial);
                t.r = .5 * Math.sqrt(2 * e.getBbWidth() * e.getBbWidth() + e.getBbHeight() * e.getBbHeight()) + .6; t.x = at.x; t.y = at.y + e.getBbHeight() / 2; t.z = at.z;
                if (EYE.sees(t.x, t.y, t.z, t.r, RANGE)) THINGS.add(t);
            }
        WORLD.frame(level);
        RAYS.veil = ClientServices.decor::hides;
        int hidden = 0;
        for (Thing t : WANTED) { Target g = target(t); if (!g.sight.visible()) hidden++; }
        int budget = Math.clamp(LINES / Math.max(1, hidden), 8, 32);
        List<SightLog.Glimpse> seen = new ArrayList<>();
        for (Thing t : WANTED) {
            Target g = target(t); g.used = frame;
            obstacles(t);
            if (g.sight.look(EYE, t.quads(), RAYS, budget)) seen.add(new SightLog.Glimpse(t.view.id(), (float) p.x, (float) p.y, (float) p.z, (float) g.sight.px, (float) g.sight.py, (float) g.sight.pz));
        }
        away();
        return seen;
    }

    private static Target target(Thing t) { return TARGETS.computeIfAbsent(t.view.id(), k -> new Target()); }
    private static void away() { for (Target t : TARGETS.values()) if (t.used != frame) t.sight.away(); }

    /** Bodies whose ball touches the space between the camera and the target. */
    private static void obstacles(Thing t) {
        RAYS.clear();
        double dx = t.x - EYE.x, dy = t.y - EYE.y, dz = t.z - EYE.z, dd = Math.max(1e-6, dx * dx + dy * dy + dz * dz);
        for (Thing o : THINGS) {
            if (o == t) continue;
            double x = o.x - EYE.x, y = o.y - EYE.y, z = o.z - EYE.z, k = Math.clamp((x * dx + y * dy + z * dz) / dd, 0, 1), r = o.r + t.r;
            x -= dx * k; y -= dy * k; z -= dz * k;
            if (x * x + y * y + z * z < r * r) RAYS.add(o, o.x, o.y, o.z, o.r);
        }
    }

    private static Thing thing(Entity e, BodyView v, float partial) {
        Thing t = new Thing(); t.entity = e; t.view = v; t.partial = partial;
        Size s = SIZES.get(v.id());
        if (s == null || s.form != v.appearance()) SIZES.put(v.id(), s = size(v));
        Vec3 o = v.lock().isPresent() && v.appearance().kind() == Appearance.Kind.BLOCK ? Vec3.atBottomCenterOf(v.lock().get().cell()) : Services.forms.origin(e, v, partial);
        t.x = o.x; t.y = o.y + s.middle; t.z = o.z; t.r = s.radius;
        return t;
    }

    /** Ball around the axis of the form, so it holds for every yaw, with room for moving limbs and model offsets. */
    private static Size size(BodyView v) {
        double lo = 9e9, hi = -9e9, side = 0;
        for (FormMesh.Surface s : ClientServices.forms.mesh(v.appearance(), v.id()).surfaces) for (Vector3f c : new Vector3f[]{s.a(), s.b(), s.c(), s.d()}) {
            lo = Math.min(lo, c.y); hi = Math.max(hi, c.y); side = Math.max(side, c.x * c.x + c.z * c.z);
        }
        if (hi < lo) { lo = 0; hi = 1; }
        return new Size(v.appearance(), (lo + hi) / 2, Math.sqrt(side + (hi - lo) * (hi - lo) / 4) * 1.1 + (v.appearance().kind() == Appearance.Kind.BLOCK ? .3 : .8));
    }

    private static void send(long from, long to, List<SightLog.Entry> seen) {
        if (Minecraft.getInstance().getConnection() == null) return;
        PacketDistributor.sendToServer(new ViewNet.Report(match, seq++, from, to, seen.size() > ViewNet.MAX ? seen.subList(0, ViewNet.MAX) : seen));
    }
}
