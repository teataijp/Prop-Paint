package com.paintedprophunt.lobby;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.GameListener;
import com.paintedprophunt.api.LobbyService;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Net;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.api.Snapshot;
import net.minecraft.Util;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Server side of the desk. Server thread only. */
public final class Lobby implements LobbyService, GameListener {
    public static final Lobby INSTANCE = new Lobby();
    private static final int SLICES_PER_TICK = 3;
    /** How far the exhibition has been sent to one player. */
    private static final class Feed { int serial, index, offset = -1; Feed(int s) { serial = s; } }

    private MinecraftServer server;
    private Gallery gallery;
    private final Map<ServerPlayer, Feed> feeds = new HashMap<>();
    private CompletableFuture<List<Gallery.Work>> packing;
    private long turned;
    private Lobby() {}

    void started(MinecraftServer s) { server = s; gallery = Gallery.of(s); }

    void stopping() {
        // A match may end just before the server does; the world is saved after this.
        if (packing != null && gallery != null) try { gallery.show(packing.join()); } catch (RuntimeException e) { PaintedPropHunt.LOG.error("The gallery could not be updated", e); }
        server = null; gallery = null; packing = null; feeds.clear();
    }

    // ---- exhibition ----

    @Override public void exhibit(List<Snapshot> hiders) {
        if (server == null || hiders.isEmpty()) return;
        List<Snapshot> all = List.copyOf(hiders); MinecraftServer s = server;
        CompletableFuture<List<Gallery.Work>> mine = packing = CompletableFuture.supplyAsync(() -> Gallery.pack(all), Util.backgroundExecutor());
        mine.whenComplete((w, x) -> s.execute(() -> {
            if (packing != mine) return; // a newer match, or the server is stopping
            packing = null;
            if (x != null) { PaintedPropHunt.LOG.error("The gallery could not be updated", x); return; }
            gallery.show(w);
            for (Map.Entry<ServerPlayer, Feed> e : feeds.entrySet()) { e.setValue(new Feed(gallery.serial)); announce(e.getKey()); }
        }));
    }

    public Gallery gallery() { return gallery; }
    private int pots() { MapService.Desk d = Services.maps.desk(); int n = 0; while (d != null && d.markers().containsKey("exhibit_" + n)) n++; return Math.max(1, n); }
    private int pages() { return Math.max(1, (gallery.works.size() + pots() - 1) / pots()); }
    private void announce(ServerPlayer p) { Net.to(p, new LobbyNet.Show(gallery.serial, gallery.works.size(), Math.min(gallery.page, pages() - 1))); }

    /** Everything about the desk for a player who arrives. */
    public void sync(ServerPlayer p) {
        MapService.Desk d = Services.maps.desk();
        if (d == null || gallery == null) return;
        Net.to(p, new LobbyNet.Layout(d.markers()));
        announce(p);
        Feed f = feeds.get(p);
        if (f == null || f.serial != gallery.serial) feeds.put(p, new Feed(gallery.serial));
    }
    @Override public void sync(Participant p) { ServerPlayer s = p.player(); if (s != null) sync(s); }
    void forget(Player p) { if (p instanceof ServerPlayer s) feeds.remove(s); }

    void turn(ServerPlayer p, LobbyNet.Turn t) {
        MapService.Desk d = Services.maps.desk();
        if (d == null || gallery == null || t.serial() != gallery.serial || p.level() != d.level() || !feeds.containsKey(p) || Services.game.phase().inMatch() || pages() < 2) return;
        MapService.Spot b = d.markers().get(t.forward() ? "page_next" : "page_prev"); long now = server.getTickCount();
        if (b == null || b.pos().distanceToSqr(p.getEyePosition()) > 49 || now - turned < 6) return;
        turned = now; gallery.page = Math.floorMod(Math.min(gallery.page, pages() - 1) + (t.forward() ? 1 : -1), pages()); gallery.setDirty();
        feeds.keySet().forEach(this::announce);
    }

    void serverTick() {
        if (gallery == null) return;
        for (Iterator<Map.Entry<ServerPlayer, Feed>> it = feeds.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getKey().hasDisconnected()) it.remove(); else feed(e.getKey(), e.getValue());
        }
        // Asking for the desk builds it: a world that never opens a session must not get one.
        if ((server.getTickCount() & 3) == 0 && server.getPlayerList().getPlayers().stream().anyMatch(p -> Services.maps.isGameLevel(p.level()))) rescue();
    }

    private void feed(ServerPlayer p, Feed f) {
        for (int n = 0; n < SLICES_PER_TICK && f.index < gallery.works.size(); n++) {
            Gallery.Work w = gallery.works.get(f.index); int len = w.paint().length;
            if (f.offset < 0) { Net.to(p, new LobbyNet.Entry(f.serial, f.index, w.player(), w.name(), w.look(), w.survived(), w.view(), w.survivor(), len, w.pose())); f.offset = 0; }
            int end = Math.min(len, f.offset + LobbyNet.SLICE);
            Net.to(p, new LobbyNet.Paint(f.serial, f.index, f.offset, Arrays.copyOfRange(w.paint(), f.offset, end)));
            if ((f.offset = end) >= len) { f.index++; f.offset = -1; }
        }
    }

    /** The edges are closed. Should somebody still end up on the studio floor, they are put back on the desk. */
    private void rescue() {
        MapService.Desk d = Services.maps.desk();
        if (d == null || !d.markers().containsKey("panel")) return;
        double low = d.markers().get("panel").pos().y - 6; Vec3 to = d.spawn().pos();
        for (ServerPlayer p : List.copyOf(d.level().players())) if (p.getY() < low && !p.isSpectator()) { p.fallDistance = 0; p.connection.teleport(to.x, to.y, to.z, d.spawn().yaw(), p.getXRot()); }
    }
}
