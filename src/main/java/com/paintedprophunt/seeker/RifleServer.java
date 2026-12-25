package com.paintedprophunt.seeker;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.Phase;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Decides every shot and every posture. The rifle is no item: having one of these records is having the rifle. */
public final class RifleServer implements SeekerService, GameListener {
    public static final RifleServer INSTANCE = new RifleServer();
    private RifleServer() {}

    private static final class Rifle {
        final ShotClock clock = new ShotClock();
        /** A request that came up to three ticks early. */
        SeekerNet.Fire waiting;
        /** Shift is held. */
        boolean down;
        int sentAmmo = Integer.MIN_VALUE;
    }
    private final Map<UUID, Rifle> rifles = new HashMap<>();

    // ---- equipment ----

    @Override public void equip(Participant p) {
        var s = Services.game.settings();
        p.ammo = s.infiniteAmmo() ? -1 : s.ammo();
        rifles.put(p.id, new Rifle());
        if (p.prone) { p.prone = false; Services.game.changed(p); }
        own(p, 0, false);
        if (p.body() != null) Net.tracking(p.body(), new SeekerNet.Raise(p.id));
    }

    @Override public void unequip(Participant p) {
        rifles.remove(p.id);
        if (p.prone) { p.prone = false; Services.game.changed(p); }
        if (p.player() != null) Prone.slow(p.player(), false);
    }

    private void own(Participant p, int seq, boolean fired) {
        Rifle r = rifles.get(p.id);
        ServerPlayer sp = p.player();
        if (r == null || sp == null) return;
        r.sentAmmo = p.ammo;
        Net.to(sp, new SeekerNet.Own(Services.game.matchId(), seq, fired, p.ammo, r.clock.left(Services.game.huntTicks())));
    }

    // ---- firing ----

    void fire(ServerPlayer sp, SeekerNet.Fire f) {
        Participant p = Services.game.of(sp);
        Rifle r = p == null ? null : rifles.get(p.id);
        if (r == null || f.matchId() != Services.game.matchId()) return;
        if (!mayFire(p, sp) || !Ballistics.plausible(sp.getEyePosition(), f.cam(), f.yaw(), f.pitch(), sp.getYRot(), sp.getXRot(), sp.getKnownMovement().length())) { own(p, f.seq(), false); return; }
        switch (r.clock.ask(f.seq(), Services.game.huntTicks(), p.ammo)) {
            case NOW -> shoot(p, sp, r, f);
            case WAIT -> r.waiting = f;
            case NO -> own(p, f.seq(), false);
        }
    }

    private static boolean mayFire(Participant p, ServerPlayer sp) {
        return Services.game.live() && Services.game.phase() == Phase.HUNT && p.livingSeeker() && p.player() == sp && p.body() == sp && Services.maps.isGameLevel(sp.level());
    }

    private void shoot(Participant p, ServerPlayer sp, Rifle r, SeekerNet.Fire f) {
        r.waiting = null;
        Ballistics.Shot s = Ballistics.solve(new WorldScene(sp.level(), sp), sp.getEyePosition(), f.cam(), f.yaw(), f.pitch(), p.prone);
        FormService.Hit body = s.impact() == null ? null : s.impact().body();
        Participant victim = body == null ? null : Services.game.of(body.body());
        if (victim != null && !victim.livingHider()) victim = null;
        r.clock.fired(Services.game.huntTicks());
        SeekerNet.Shot shown = new SeekerNet.Shot(f.matchId(), p.id, s.from(), s.to());
        for (ServerPlayer o : ((ServerLevel) sp.level()).players()) if (o != sp && near(o.position(), s)) Net.to(o, shown);
        Services.game.resolveShot(p, victim, s.to(), s.dir());
        own(p, f.seq(), true);
    }

    /** In sight or earshot of any part of the shot. */
    private static boolean near(Vec3 o, Ballistics.Shot s) {
        double t = Math.max(0, Math.min(s.to().distanceTo(s.from()), o.subtract(s.from()).dot(s.dir())));
        return s.from().add(s.dir().scale(t)).distanceToSqr(o) < 128 * 128;
    }

    // ---- posture ----

    void lie(ServerPlayer sp, SeekerNet.Lie l) {
        Participant p = Services.game.of(sp);
        Rifle r = p == null ? null : rifles.get(p.id);
        if (r == null || l.matchId() != Services.game.matchId() || !Services.game.live() || !p.livingSeeker()) return;
        r.down = l.down();
        // Down at once, before the movement packets behind this one are judged against the taller body. Up at the next tick.
        if (r.down) posture(p, sp, true);
    }

    private static void posture(Participant p, ServerPlayer sp, boolean prone) {
        if (p.prone == prone) return;
        p.prone = prone;
        Prone.slow(sp, prone);
        sp.refreshDimensions();
        Services.game.changed(p);
    }

    // ---- clock ----

    @Override public void activeTick() {
        for (Map.Entry<UUID, Rifle> e : Map.copyOf(rifles).entrySet()) {
            Participant p = Services.game.get(e.getKey());
            Rifle r = e.getValue();
            ServerPlayer sp = p == null ? null : p.player();
            if (sp == null || !p.livingSeeker()) { r.waiting = null; continue; }
            posture(p, sp, Prone.next(p.prone, r.down, () -> Prone.room(sp)));
            SeekerNet.Fire f = r.waiting;
            if (f != null && r.clock.left(Services.game.huntTicks()) == 0) {
                r.waiting = null;
                if (mayFire(p, sp) && p.ammo != 0) shoot(p, sp, r, f); else own(p, f.seq(), false);
            }
        }
    }

    @Override public void tick() {
        for (Participant p : Services.game.all()) {
            ServerPlayer sp = p.player();
            if (sp == null) continue;
            Prone.slow(sp, p.prone && p.livingSeeker());
            Rifle r = rifles.get(p.id);
            if (r != null && r.sentAmmo != p.ammo) own(p, 0, false);
        }
    }

    @Override public void phase(Phase from, Phase to) { if (to != Phase.HUNT) drop(); }
    @Override public void paused(boolean on) { if (on) for (Map.Entry<UUID, Rifle> e : rifles.entrySet()) { e.getValue().down = false; refuse(e.getKey(), e.getValue()); } }
    @Override public void role(Participant p) { if (!p.livingSeeker()) unequip(p); }
    @Override public void sync(Participant p) {
        Rifle r = rifles.get(p.id);
        if (r != null) r.clock.rejoined();
        own(p, 0, false);
    }
    /** The stand-in keeps lying where it lay; the key is up when its owner returns. */
    @Override public void left(Participant p) { Rifle r = rifles.get(p.id); if (r != null) { r.waiting = null; r.down = false; } }
    @Override public void removed(Participant p) { unequip(p); }
    @Override public void reset() { rifles.clear(); }

    private void drop() { rifles.forEach(this::refuse); }
    private void refuse(UUID id, Rifle r) {
        SeekerNet.Fire f = r.waiting;
        r.waiting = null;
        Participant p = f == null ? null : Services.game.get(id);
        if (p != null) own(p, f.seq(), false);
    }
}
