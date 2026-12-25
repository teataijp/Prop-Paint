package com.paintedprophunt.form.client;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.client.InputContext.Action;
import com.paintedprophunt.form.FormNet;
import com.paintedprophunt.form.Sink;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Moving inside a picture: the own steps ahead of the server's answer, and everybody's steps as one smooth movement. */
final class Slider {
    private Slider() {}
    /** Ticks after which the server's word counts although it never confirmed a step. */
    private static final int PATIENCE = 30;
    /** The view this class put into ClientState; any other object there came from the server. */
    private static BodyView mine;
    /** Places sent and not heard of yet, oldest first, and the last one the server confirmed. */
    private static final ArrayDeque<int[]> sent = new ArrayDeque<>();
    private static int ackU, ackV, waiting;

    static void reset() { mine = null; sent.clear(); waiting = 0; GLIDES.clear(); }

    /** One tick of a direction key. */
    static void go(LocalPlayer p, Action a, int held) {
        BodyView me = ClientState.me(); int n = Sink.pace(held);
        if (n == 0 || p == null || me == null || !me.sunk()) return;
        Lock l = me.lock().get(); int u = l.sunk().u(), v = l.sunk().v();
        Lock to = Sink.walk(p.level(), p, me.appearance(), l, u + (a == Action.RIGHT ? n : a == Action.LEFT ? -n : 0), v + (a == Action.FORWARD ? n : a == Action.BACK ? -n : 0), n);
        if (to == l) return;
        if (sent.isEmpty()) { ackU = u; ackV = v; waiting = 0; }
        put(me, to);
        sent.add(new int[]{to.sunk().u(), to.sunk().v()});
        PacketDistributor.sendToServer(new FormNet.Slide(ClientState.matchId, to.sunk().u(), to.sunk().v()));
    }

    private static void put(BodyView v, Lock l) { mine = v.with(v.appearance(), Optional.of(l)); ClientState.bodies.put(v.id(), mine); }

    /** Before anything else of the tick looks at the own body. */
    static void tick(LocalPlayer p) {
        BodyView me = ClientState.me();
        if (me == null || !me.sunk()) { sent.clear(); mine = null; }
        else if (me != mine) {
            Lock now = me.lock().get();
            boolean known = mine != null && !sent.isEmpty() && mine.lock().get().sunk().canvas().equals(now.sunk().canvas()) && mine.lock().get().turns() == now.turns() && mine.appearance().equals(me.appearance());
            if (known) {
                int u = now.sunk().u(), v = now.sunk().v(); boolean mineToo = false;
                for (int[] s : sent) mineToo |= s[0] == u && s[1] == v;
                if (mineToo) { while (true) { int[] s = sent.poll(); if (s[0] == u && s[1] == v) break; } ackU = u; ackV = v; waiting = 0; }
                else known = u == ackU && v == ackV;
            }
            // Behind the steps already taken: they stay. Somewhere else: the server has put us right.
            if (known && !sent.isEmpty()) put(me, mine.lock().get()); else { sent.clear(); mine = me; }
        }
        if (!sent.isEmpty() && ++waiting > PATIENCE) { put(ClientState.me(), ClientState.me().lock().get().slid(ackU, ackV)); sent.clear(); }
        glide();
        me = ClientState.me();
        if (me != null && me.sunk() && p != null) { Vec3 at = me.lock().get().sunk().feet(); if (at.distanceToSqr(p.position()) > 1e-10) p.setPos(at); }
    }

    // ---- pictures between the ticks ----

    private static final class Way { Appearance look; int turns; String canvas; double u0, v0, u, v; boolean here; }
    private static final Map<Integer, Way> GLIDES = new HashMap<>();

    private static void glide() {
        for (Way w : GLIDES.values()) w.here = false;
        for (BodyView b : ClientState.bodies.values()) {
            if (!b.sunk()) continue;
            Lock l = b.lock().get(); Way w = GLIDES.computeIfAbsent(b.entityId(), k -> new Way());
            w.here = true;
            if (!same(w, b)) { w.look = b.appearance(); w.turns = l.turns(); w.canvas = l.sunk().canvas(); w.u = l.sunk().u(); w.v = l.sunk().v(); }
            w.look = b.appearance(); w.u0 = w.u; w.v0 = w.v;
            w.u = near(w.u, l.sunk().u()); w.v = near(w.v, l.sunk().v());
        }
        for (Iterator<Way> i = GLIDES.values().iterator(); i.hasNext(); ) if (!i.next().here) i.remove();
    }
    /** Ends exactly on the step. Several ticks of steps that arrive at once are spread out a little. */
    private static double near(double is, double to) { return Math.abs(to - is) <= Sink.FASTEST ? to : is + (to - is) * 0.6; }
    private static boolean same(Way w, BodyView b) { return w.look != null && w.turns == b.lock().get().turns() && w.canvas.equals(b.lock().get().sunk().canvas()) && (w.look == b.appearance() || w.look.equals(b.appearance())); }

    static Vec3 origin(Entity e, Lock.Sunk s, float partial) {
        Way w = GLIDES.get(e.getId());
        if (w == null) return s.origin();
        BodyView b = BodyView.of(e);
        return b == null || !b.sunk() || !same(w, b) ? s.origin() : s.at(w.u0 + (w.u - w.u0) * partial, w.v0 + (w.v - w.v0) * partial);
    }

    // ---- the shape of a creature ----

    private static Appearance measured; private static List<AABB> model = List.of();

    /** Boxes of a creature's resting model, one per cube. Empty for everything else: blocks and figures are known to the server. */
    static List<AABB> model(BodyView me) {
        Appearance a = me.appearance();
        if (a.kind() != Appearance.Kind.ENTITY || a.picture()) return List.of();
        if (a == measured) return model;
        Map<String, AABB> cubes = new LinkedHashMap<>();
        for (FormMesh.Surface s : ClientServices.forms.mesh(a, me.id()).surfaces) {
            String n = s.name(); int cut = n.startsWith("quad/") ? -1 : n.lastIndexOf('/', n.lastIndexOf('/') - 1), use = n.lastIndexOf('~');
            AABB b = null;
            for (Vector3f c : new Vector3f[]{s.a(), s.b(), s.c(), s.d()}) { AABB q = new AABB(c.x, c.y, c.z, c.x, c.y, c.z); b = b == null ? q : b.minmax(q); }
            cubes.merge(cut < 0 ? n : n.substring(0, cut) + (use < 0 ? "" : n.substring(use)), b, AABB::minmax);
        }
        List<AABB> l = new ArrayList<>();
        for (AABB b : cubes.values()) { AABB q = b.inflate(1e-3); if (l.stream().noneMatch(o -> o.minmax(q).equals(o))) l.add(q); }
        while (l.size() > Lock.Sunk.MAX_BOXES) { AABB x = l.removeLast(); l.add(l.removeLast().minmax(x)); }
        measured = a;
        return model = List.copyOf(l);
    }
}
