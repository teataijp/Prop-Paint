package com.paintedprophunt.seeker.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.seeker.Prone;
import com.paintedprophunt.seeker.SeekerNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

/** The own body's posture, worked out by the server's rule a round trip ahead of it. */
final class Posture {
    private Posture() {}
    private static boolean wanted, prone, painting;
    /** The view this class put into ClientState; any other object there came from the server. */
    private static BodyView mine;
    private static boolean serverSays;
    private static int differs;

    static boolean lying() { return prone && ClientState.seeking(); }
    static void reset() { wanted = prone = painting = false; mine = null; differs = 0; }

    static void want(boolean down) {
        painting = false;
        wanted = down;
        send();
        if (down) step(Minecraft.getInstance());
    }
    /** Opening the editor lets go of the key, but the body keeps its pose while it is being painted. */
    static void released() { if (ClientServices.editor.isOpen()) painting = true; else want(false); }

    private static void send() { if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new SeekerNet.Lie(ClientState.matchId, wanted)); }

    static void tick(Minecraft mc) {
        LocalPlayer p = mc.player;
        BodyView me = ClientState.me();
        if (p == null || mc.level == null) { reset(); return; }
        if (me == null || !me.livingSeeker() || !ClientState.phase.inMatch()) { if (prone || wanted) reset(); Prone.slow(p, false); return; }
        if (!ClientState.live()) return;
        if (painting && !ClientServices.editor.isOpen()) want(false);
        step(mc);
    }

    private static void step(Minecraft mc) {
        LocalPlayer p = mc.player;
        BodyView me = ClientState.me();
        if (p == null || me == null) return;
        if (me != mine) serverSays = me.prone();
        prone = Prone.next(prone, wanted, () -> Prone.room(p));
        // A lost or refused request is repeated; standing up blocked only for the server solves itself with the next steps.
        if (serverSays == prone) differs = 0; else if (++differs >= 30) { differs = 0; send(); }
        if (me.prone() != prone) {
            mine = new BodyView(me.id(), me.name(), me.entityId(), me.role(), me.alive(), me.appearance(), me.lock(), prone, me.connected());
            ClientState.bodies.put(me.id(), mine);
            p.refreshDimensions();
        }
        Prone.slow(p, prone);
        if (prone) p.setSprinting(false);
    }
}
