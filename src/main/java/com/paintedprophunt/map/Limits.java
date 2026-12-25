package com.paintedprophunt.map;

import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.map.Manifest.Box;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Keeps bodies where the map allows them: back to the last good footing, or to a safe spot when that does not hold. */
final class Limits {
    private static final class Track { Vec3 good; int strikes, quiet; }
    private final Map<UUID, Track> tracks = new HashMap<>();
    private final Box play, spectate, waiting;
    private final List<Box> guarded;
    private final MapService.Arena arena;

    Limits(Stage s, MapService.Arena arena) {
        Manifest m = s.map.manifest(); this.arena = arena;
        play = m.play().move(s.shift); spectate = m.spectate().move(s.shift); waiting = m.waiting().move(s.shift); guarded = m.guarded().stream().map(r -> r.box().move(s.shift)).toList();
    }

    void tick(boolean released) {
        for (Participant p : Services.game.all()) {
            Entity body = p.body();
            if (body == null || body.level() != arena.level()) { tracks.remove(p.id); continue; }
            if (!p.alive || p.role == Role.SPECTATOR) { tracks.remove(p.id); if (body instanceof ServerPlayer sp && sp.isSpectator()) clamp(sp); continue; }
            Track t = tracks.computeIfAbsent(p.id, k -> new Track());
            if (allowed(p, body.position(), released)) {
                if (body.onGround() || p.lock.isPresent()) { t.good = body.position(); if (++t.quiet > 40) t.strikes = 0; }
                continue;
            }
            Vec3 to = t.good; t.quiet = 0;
            if (to == null || ++t.strikes > 1 || !allowed(p, to, released)) { to = home(p, released); t.strikes = 0; t.good = null; }
            if (p.lock.isPresent()) Services.forms.unlock(p);
            move(body, to);
        }
    }

    boolean allowed(Participant p, Vec3 at, boolean released) {
        if (!play.has(at, 0.3)) return false;
        if (!released && waiting.has(at, 0) != (p.role == Role.SEEKER)) return false;
        for (Box b : guarded) if (b.has(at, 0)) return false;
        return true;
    }

    private Vec3 home(Participant p, boolean released) {
        if (p.role != Role.SEEKER) return arena.safe().pos();
        List<MapService.Spot> l = released ? arena.conversions() : arena.seekers();
        return l.get(Math.floorMod(p.id.hashCode(), l.size())).pos();
    }

    private void clamp(ServerPlayer sp) {
        Vec3 at = sp.position();
        if (spectate.has(at, 0)) return;
        move(sp, new Vec3(Mth.clamp(at.x, spectate.x0() + 0.5, spectate.x1() + 0.5), Mth.clamp(at.y, spectate.y0() + 0.5, spectate.y1() - 1.0), Mth.clamp(at.z, spectate.z0() + 0.5, spectate.z1() + 0.5)));
    }

    static void move(Entity e, Vec3 to) {
        e.fallDistance = 0; e.setDeltaMovement(Vec3.ZERO);
        if (e instanceof ServerPlayer sp && sp.connection != null) sp.connection.teleport(to.x, to.y, to.z, sp.getYRot(), sp.getXRot()); else e.moveTo(to.x, to.y, to.z);
    }
}
