package com.paintedprophunt.form.client;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.Aim;
import com.paintedprophunt.client.CameraHooks;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormActions;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.form.Bodies;
import com.paintedprophunt.form.FormNet;
import com.paintedprophunt.form.FormServer;
import com.paintedprophunt.form.Placement;
import com.paintedprophunt.form.Reason;
import com.paintedprophunt.form.Sink;
import com.paintedprophunt.form.Sources;
import com.paintedprophunt.form.Trace;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Optional;

/** The hider's keys, the local lock preview, and body sizes on this client. */
public final class FormClient implements InputContext {
    private static Vec3 sentAim;
    private static float sentYaw;
    private static int sentAgo;

    public static void init() {
        Bodies.clientViews = ClientState.bodies::values;
        FormNet.client = FormClient::receive;
        Inputs.register(new FormClient());
        CameraHooks.copyable = FormClient::copyable;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre e) -> tick());
        NeoForge.EVENT_BUS.addListener(LockPreview::render);
        NeoForge.EVENT_BUS.addListener(RopeFeel::render);
        Bodies.glide = Slider::origin;
    }

    private static void receive(CustomPacketPayload p) {
        if (p instanceof FormNet.Progress g) FormActions.lockProgress = Math.clamp(g.ticks() / (float) FormServer.LOCK_TICKS, 0, 1);
        else if (p instanceof FormNet.Refused r && r.reason() >= 0 && r.reason() < Reason.values().length) say(Reason.values()[r.reason()]);
    }

    private static void say(Reason r) { FormActions.reason = Component.translatable(r.key()); FormActions.reasonAge = 0; }

    private static boolean copyable(Aim.Target t) {
        LocalPlayer p = Minecraft.getInstance().player;
        if (p == null) return false;
        if (t.block() != null) return Sources.eligible(p.level().getBlockState(t.block().getBlockPos()));
        if (t.entity() instanceof Painting a) return Sources.painting(a) != null;
        return t.entity() instanceof Mob m && Sources.copyable(m) && t.distance() <= p.entityInteractionRange();
    }

    // ---- keys ----

    @Override public int priority() { return 300; }
    @Override public boolean active() { return ClientState.hiding() && Minecraft.getInstance().player != null && !ClientServices.editor.isOpen(); }

    @Override public boolean press(Action a) {
        LocalPlayer p = Minecraft.getInstance().player;
        boolean locked = FormActions.locked();
        if (FormActions.sunk()) switch (a) {
            // The mouse buttons belong to watching the others; where that is not allowed they do nothing.
            case ATTACK, USE -> { return true; }
            case FORWARD, BACK, LEFT, RIGHT -> { Slider.go(p, a, 0); return true; }
            // Consumed: who steps out of a picture does not jump at the same time.
            case JUMP -> { unlock(p); return true; }
            default -> {}
        }
        switch (a) {
            // In a round a click never costs a locked hider the place: it watches the others, or does nothing in Infection.
            case USE -> { return locked && ClientState.phase.playing() || copy(p); }
            case REVERT -> { send(FormNet.Op.REVERT, p); return true; }
            case SHIFT -> { sentAim = null; if (!locked) { FormActions.locking = true; reach(p); } return true; }
            case LEFT, RIGHT, TURN_LEFT, TURN_RIGHT -> { if (locked) send(a == Action.LEFT || a == Action.TURN_LEFT ? FormNet.Op.LEFT : FormNet.Op.RIGHT, p); return locked; }
            // Not consumed: the same press that lets go also moves.
            case FORWARD, BACK, JUMP -> { if (locked) unlock(p); return false; }
            default -> { return false; }
        }
    }

    @Override public void hold(Action a, int ticks) {
        if (a == Action.FORWARD || a == Action.BACK || a == Action.LEFT || a == Action.RIGHT) { if (FormActions.sunk()) Slider.go(Minecraft.getInstance().player, a, ticks); return; }
        if (a == Action.SHIFT && FormActions.locking) { if (FormActions.locked()) stop(); else reach(Minecraft.getInstance().player); }
    }

    @Override public void release(Action a, int ticks) {
        if (a != Action.SHIFT || !FormActions.locking) return;
        stop();
        if (Minecraft.getInstance().player != null) send(FormNet.Op.LET_GO, Minecraft.getInstance().player);
    }

    private static void stop() { FormActions.locking = false; FormActions.preview = null; FormActions.lockProgress = 0; }

    /** Tells the server where the lock is aimed, whenever that changes, and works out the same answer for the preview. */
    private static void reach(LocalPlayer p) {
        BodyView me = ClientState.me();
        if (p == null || me == null) return;
        double reach = p.blockInteractionRange();
        Vec3 aim = Aim.point(reach, 1, ClipContext.Block.COLLIDER);
        // A picture in the crosshair is meant by its own surface, not by the wall behind it.
        Aim.Ray ray = Aim.cameraRay(1);
        Sink.Seen art = Sink.look(p.level(), ray.origin(), aim.add(ray.dir().scale(0.2)));
        if (art != null) aim = art.at();
        java.util.List<net.minecraft.world.phys.AABB> model = art == null ? java.util.List.of() : Slider.model(me);
        float yaw = p.getYRot();
        if (sentAim == null || sentAim.distanceToSqr(aim) > 1e-6 || Math.abs(yaw - sentYaw) > 0.01f || ++sentAgo >= 10) {
            sentAim = aim; sentYaw = yaw; sentAgo = 0;
            send(new FormNet.Act(ClientState.matchId, FormNet.Op.HOLD, aim, yaw, BlockPos.ZERO, -1, model));
        }
        Placement.Result r = new Placement(p.level(), p).model(model).aim(me.appearance(), p.getEyePosition(), aim, reach, yaw);
        FormActions.preview = r.lock() == null ? null : new FormActions.Preview(r.lock().cell(), r.lock().support(), r.lock().turns(), r.look(), r.pos(), r.ok() ? null : Component.translatable(r.reason().key()), r.lock());
    }

    private static Sources.Aimed look(LocalPlayer p) {
        double reach = p.blockInteractionRange();
        Vec3 eye = p.getEyePosition(), at = Aim.point(reach, 1, ClipContext.Block.OUTLINE);
        if (Sources.looseBefore(p.level(), eye, reach, Aim.cameraRay(1).origin(), at)) return new Sources.Aimed(null, null, Reason.NOT_PLACED, at);
        return Sources.look(p.level(), p, eye, at, reach, p.entityInteractionRange());
    }

    /** In the lobby a click on anything else belongs to the thing clicked, such as the control panel. */
    private static boolean copy(LocalPlayer p) {
        Sources.Aimed s = look(p);
        if (s.refusal() != null) { if (!ClientState.live()) return false; say(s.refusal()); return true; }
        send(new FormNet.Act(ClientState.matchId, s.mob() != null ? FormNet.Op.COPY_MOB : FormNet.Op.COPY_BLOCK, s.at(), p.getYRot(), s.block() != null ? s.block() : BlockPos.ZERO, s.mob() != null ? s.mob().getId() : -1));
        return true;
    }

    /** The server does exactly the same with the same yaw, so the first step is not delayed by a round trip. Its next body update confirms or corrects this. */
    private static void unlock(LocalPlayer p) {
        BodyView me = ClientState.me();
        float yaw = p.getYRot();
        send(FormNet.Op.UNLOCK, p);
        Lock lock = me.lock().orElseThrow();
        Vec3 to = new Placement(p.level(), p).release(me.appearance(), lock);
        if (to == null) return;
        Appearance a = me.appearance();
        if (a.kind() == Appearance.Kind.BLOCK) { a = a.withTurn(a.parts(), a.turns(), yaw); p.yBodyRotO = p.yBodyRot = yaw; }
        ClientState.bodies.put(me.id(), me.with(a, Optional.empty()));
        p.setDeltaMovement(Vec3.ZERO);
        if (!to.equals(p.position())) p.setPos(to);
        Bodies.refresh(p);
    }

    private static void send(FormNet.Op op, LocalPlayer p) { send(new FormNet.Act(ClientState.matchId, op, p.getEyePosition(), p.getYRot())); }
    private static void send(FormNet.Act a) { if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(a); }

    // ---- every tick ----

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer me = mc.player;
        if (mc.level == null || me == null) { Slider.reset(); RopeFeel.reset(); stop(); FormActions.reason = null; FormActions.targetName = null; return; }
        Slider.tick(me); RopeFeel.tick(me);
        // Also outside a session: whoever just left gets the ordinary size back.
        for (Player p : mc.level.players()) Bodies.refresh(p);
        if (!ClientState.open || !Services.maps.isGameLevel(mc.level)) { stop(); FormActions.reason = null; FormActions.targetName = null; return; }
        for (BodyView v : ClientState.bodies.values()) if (!v.connected() && v.entityId() >= 0) { Entity e = mc.level.getEntity(v.entityId()); if (e != null) Bodies.refresh(e); }
        if (FormActions.reason != null && ++FormActions.reasonAge >= FormActions.REASON_TICKS) FormActions.reason = null;
        Bodies.Body b = Bodies.of(me);
        if (b != null && b.lock() != null) {
            me.setDeltaMovement(Vec3.ZERO);
            if (b.shape().isBlock() && !b.sunk() && b.origin(1).distanceToSqr(me.position()) > 1e-10) me.setPos(b.origin(1));
        }
        FormActions.targetName = ClientState.hiding() ? target(me) : null;
    }

    private static Component target(LocalPlayer p) {
        Sources.Aimed s = look(p);
        if (s.block() != null) return p.level().getBlockState(s.block()).getBlock().getName();
        if (s.mob() != null) return s.mob().getType().getDescription();
        if (s.refusal() != Reason.NOT_COPYABLE) return null;
        // Saying nothing here would tell a disguise from the real thing.
        Vec3 eye = p.getEyePosition();
        Trace.BodyHit h = Trace.nearest(p.level(), eye, eye.lerp(s.at(), 1.02), o -> o.entity() != p);
        return h == null || h.body().look().kind() == Appearance.Kind.HUMANOID || h.body().look().kind() == Appearance.Kind.SEEKER ? null : FormActions.name(h.body().look());
    }
}
