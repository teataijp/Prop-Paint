package com.paintedprophunt.remains.client;

import com.paintedprophunt.client.CameraFrame;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.remains.RemainsNet;
import com.paintedprophunt.remains.Rest;
import com.paintedprophunt.remains.Tumble;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.List;

/** One body on this client. Survives a lost level, a restarted physics engine and a switched view: it is simply put back where it was. */
final class Corpse {
    private static final int TRIES = 3, WAIT = 40;
    final int match;
    final RemainsNet.Body body;
    /** The place everybody agreed on. */
    Rest rest;
    /** The latest pose seen here. */
    private Rest last;
    int id;
    boolean report;
    private boolean spawned, thrown, parked, kicked;
    private int age, waiting, tries, stray, thudTick = -100;
    /** Set where Ragdollified does not work. */
    Tumble tumble;
    private PlayerSkin skin;

    Corpse(int match, RemainsNet.Body b, boolean report) { this.match = match; body = b; rest = b.rest(); this.report = report; }

    void tick(ClientLevel level) {
        if (level == null || !level.dimension().location().equals(body.level())) { spawned = false; if (tumble != null) { last = null; tumble = null; } return; }
        age++;
        var c = Minecraft.getInstance().getConnection();
        var info = c == null ? null : c.getPlayerInfo(body.player());
        if (info != null && age % 20 == 1) skin = info.getSkin();
        if (!Rag.usable() || tries >= TRIES) { tumble(level); return; }
        if (!spawned) {
            id = Rag.nextId();
            Rest at = rest != null && !(thrown && last != null) ? rest : last;
            parked = at != null; spawned = Rag.spawn(level, body, id, at); thrown = true; waiting = 0;
            if (!spawned && ++stray > WAIT) tries = TRIES;
            return;
        }
        if (!Rag.exists(id)) {
            // still queued: the engine may be starting. Neither queued nor there: it was refused or lost.
            if (++waiting > (Rag.queued(id) ? 200 : 3)) { Rag.remove(id); spawned = false; tries++; }
            return;
        }
        waiting = 0; stray = 0;
        if (!kicked) { kicked = true; if (!parked) Rag.kick(id, body); }
        if (parked || age % 5 != 0) return;
        Rag.State s = Rag.state(id);
        if (s == null) return;
        if (age % 10 == 0 || s.settled()) { Rest p = Rag.pose(id); if (p != null) last = p; }
        if (last == null) return;
        if (report && (s.settled() || age > 220 && !s.frozen())) { report = false; tell(last); }
        // Two physics engines never agree completely. A body that lies elsewhere for the others moves there while nobody here is looking.
        if (rest != null && (s.settled() || s.frozen()) && last.torso().distanceToSqr(rest.torso()) > .75 * .75 && (s.frozen() || unseen(last.torso()) && unseen(rest.torso()))) { Rag.park(id, rest); last = rest; parked = true; }
    }

    private static boolean unseen(Vec3 p) {
        CameraFrame f = CameraFrame.last();
        Vec3 d = p.subtract(f.position());
        return d.length() > 6 && d.normalize().dot(Vec3.directionFromRotation(f.pitch(), f.yaw())) < .1;
    }

    private void tell(Rest r) {
        if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new RemainsNet.Report(match, body.serial(), r));
        if (rest == null) rest = r;
    }

    private void tumble(ClientLevel level) {
        if (tumble == null) {
            if (spawned) { Rag.remove(id); spawned = false; } // never two pictures of one body
            Rest at = rest != null ? rest : last;
            tumble = new Tumble(at == null ? body.torso() : at.torso(), at == null ? body.velocity() : Vec3.ZERO, (box, v) -> Entity.collideBoundingBox(null, v, box, level, List.of()));
            if (at != null) { tumble.tilt = tumble.tiltBefore = 90; tumble.still = true; }
        }
        tumble.tick();
        if (report && tumble.still) { report = false; tell(Rest.lying(tumble.pos, body.velocity().x, body.velocity().z)); }
    }

    boolean thud(int gap) { if (age - thudTick < gap) return false; thudTick = age; return true; }
    PlayerSkin skin() { return skin != null ? skin : DefaultPlayerSkin.get(body.player()); }

    /** False once the match it belongs to is gone. The server says so too; this covers a lost message. Its first ticks may run before the match state arrives. */
    boolean current() {
        if (ClientState.open && ClientState.matchId == match && ClientState.phase.inMatch()) { orphan = 0; return true; }
        return ++orphan < 60;
    }
    private int orphan;

    void remove() { if (spawned) Rag.remove(id); spawned = false; tumble = null; }
}
