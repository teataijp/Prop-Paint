package com.paintedprophunt.seeker.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.Aim;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.seeker.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

/** The seeker's keys, prediction of the own shots and posture, and what the server says about others. */
public final class SeekerClient implements InputContext {
    private static final int BUFFER = 3;
    private static int seq, dry, matchId;
    /** Clicked a moment too early: fires as soon as the bolt is home. */
    private static boolean queued;
    private static Phase phase = Phase.LOBBY;

    public static void init(IEventBus modBus) {
        com.paintedprophunt.render.client.RenderHooks.posing.add(SeekerBody::pose);
        com.paintedprophunt.render.client.RenderHooks.seekerLayers.add(SeekerBody::layer);
        SeekerNet.client = SeekerClient::receive;
        Inputs.register(new SeekerClient());
        modBus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) RifleMesh::load));
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Pre e) -> Posture.tick(Minecraft.getInstance()));
        bus.addListener((ClientTickEvent.Post e) -> tick(Minecraft.getInstance()));
        bus.addListener((MovementInputUpdateEvent e) -> { if (e.getEntity() == Minecraft.getInstance().player && Posture.lying()) e.getInput().jumping = false; });
        bus.addListener(FirstPerson::render);
        bus.addListener(Effects::render);
        bus.addListener(SeekerClient::kick);
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> reset());
    }

    /** This participant holds the rifle right now. */
    static boolean armed(BodyView v) {
        Minecraft mc = Minecraft.getInstance();
        return ClientState.open && ClientState.phase.inMatch() && v.livingSeeker() && mc.level != null && Services.maps.isGameLevel(mc.level);
    }

    private static void reset() { Gunner.clear(); Effects.clear(); Posture.reset(); queued = false; ClientState.cooldown = 0; }

    // ---- keys ----

    @Override public int priority() { return 400; }
    @Override public boolean active() { return ClientState.seeking() && Minecraft.getInstance().player != null && !ClientServices.editor.isOpen(); }
    @Override public boolean press(Action a) {
        switch (a) {
            case ATTACK -> trigger();
            case SHIFT -> Posture.want(true);
            case USE, REVERT, TAUNT -> {}
            case JUMP -> { return Posture.lying(); }
            default -> { return false; }
        }
        return true;
    }
    @Override public void release(Action a, int ticks) { if (a == Action.SHIFT) Posture.released(); }

    private static void trigger() {
        if (ClientState.phase != Phase.HUNT) return;
        if (ClientState.cooldown > 0) { queued = ClientState.cooldown <= BUFFER; return; }
        if (ClientState.ammo != 0) { fire(); return; }
        LocalPlayer p = Minecraft.getInstance().player;
        if (dry == 0) { dry = 7; Noise.DRY.at(p, true); }
    }

    private static void fire() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer p = mc.player;
        BodyView me = ClientState.me();
        if (p == null || me == null || mc.getConnection() == null) return;
        queued = false;
        float partial = mc.getTimer().getGameTimeDeltaPartialTick(true);
        Aim.Ray r = Aim.cameraRay(partial);
        float pitch = (float) -Math.toDegrees(Math.asin(Math.clamp(r.dir().y, -1, 1))), yaw = (float) Math.toDegrees(Math.atan2(-r.dir().x, r.dir().z));
        // The view of this very moment first; the regular update only goes out at the end of the tick.
        mc.getConnection().send(new ServerboundMovePlayerPacket.Rot(p.getYRot(), p.getXRot(), p.onGround()));
        PacketDistributor.sendToServer(new SeekerNet.Fire(ClientState.matchId, ++seq, r.origin(), yaw, pitch));

        Ballistics.Shot s = Ballistics.solve(new WorldScene(p.level(), p), p.getEyePosition(), r.origin(), yaw, pitch, me.prone());
        show(Gunner.of(me.id()), p, s.from(), s.to(), partial, true);
        ClientState.cooldown = ShotClock.CYCLE;
        if (ClientState.ammo > 0) ClientState.ammo--;
    }

    private static void show(Gunner g, Entity e, Vec3 from, Vec3 to, float partial, boolean own) {
        g.fire(partial);
        Effects.shot(g, from, to, own && ClientServices.cameras.firstPerson(), partial);
        if (e != null) Noise.SHOT.at(e, own); else Noise.SHOT.at(from);
    }

    // ---- server ----

    private static void receive(CustomPacketPayload packet) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        switch (packet) {
            case SeekerNet.Own o -> {
                if (o.seq() != 0 && o.seq() != seq) return; // an answer about an older shot; a newer one is on its way
                ClientState.ammo = o.ammo();
                if (o.fired()) return; // the prediction has been counting since the click
                ClientState.cooldown = o.cooldown();
                if (o.seq() != 0 && mc.player != null) Gunner.of(mc.player.getUUID()).unfire();
            }
            case SeekerNet.Shot s -> {
                BodyView v = ClientState.body(s.shooter());
                if (s.matchId() != ClientState.matchId || v == null) return;
                show(Gunner.of(v.id()), mc.level.getEntity(v.entityId()), s.from(), s.to(), mc.getTimer().getGameTimeDeltaPartialTick(true), false);
            }
            case SeekerNet.Raise r -> Gunner.of(r.seeker()).raise();
            default -> {}
        }
    }

    // ---- clock ----

    private static void tick(Minecraft mc) {
        if (!ClientState.open || mc.level == null || mc.player == null || !Services.maps.isGameLevel(mc.level)) { if (phase != Phase.LOBBY) { phase = Phase.LOBBY; reset(); } return; }
        if (matchId != ClientState.matchId || phase != ClientState.phase && ClientState.phase == Phase.LOBBY) { matchId = ClientState.matchId; Effects.clear(); Posture.reset(); queued = false; }
        phase = ClientState.phase;
        if (ClientState.paused) { queued = false; return; }
        if (mc.isPaused()) return;
        if (ClientState.cooldown > 0) ClientState.cooldown--;
        if (dry > 0) dry--;
        Gunner.tickAll(mc);
        Effects.tick(mc);
        if (queued && ClientState.cooldown == 0) { queued = false; if (ClientState.seeking() && !ClientServices.editor.isOpen()) trigger(); }
    }

    /** A small jump of the view with each shot. The shot itself has left before. */
    private static void kick(ViewportEvent.ComputeCameraAngles e) {
        BodyView me = ClientState.me();
        if (me == null || !armed(me) || ClientServices.editor.isOpen()) return;
        float k = Motion.recoil(Gunner.of(me.id()).shot((float) e.getPartialTick()));
        if (k != 0) e.setPitch(e.getPitch() - k * (ClientServices.cameras.firstPerson() ? 2.4f : 1.3f));
    }

    /** For the movement mixin. */
    public static boolean lying(Player p) { return p == Minecraft.getInstance().player && Posture.lying(); }
}
