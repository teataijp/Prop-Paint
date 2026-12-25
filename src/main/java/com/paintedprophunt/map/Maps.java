package com.paintedprophunt.map;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.GameListener;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.scenery.Scenery;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.BiConsumer;

/** Server thread only, except isGameLevel. */
final class Maps implements MapService, GameListener {
    private MinecraftServer server;
    private Catalogue catalogue;
    private Stage arenaStage, deskStage;
    /** A prepare that waits until the previous instance is gone. */
    private LoadedMap next;
    private BiConsumer<Arena, String> nextDone;
    private Arena arena;
    private Limits limits;
    private boolean released;
    private Desk desk;
    private List<Manifest.Box> practice = List.of();
    private boolean deskTried;
    /** Listener syncs already served, so a dimension change does not resend the pictures. */
    private final Map<ServerPlayer, Boolean> synced = new WeakHashMap<>();

    void started(MinecraftServer s) {
        server = s; load();
        if (isPresetWorld(s)) { Void.platform(s.overworld()); desk(); }
    }

    void stopping() {
        cancel("the server is stopping");
        if (arenaStage != null) { arenaStage.clear(); }
        server = null; catalogue = null; arenaStage = deskStage = null; arena = null; limits = null; desk = null; deskTried = false; synced.clear(); MapNet.changed(List.of());
    }

    private void load() {
        catalogue = new Catalogue(server); MapNet.changed(catalogue.infos);
        PaintedPropHunt.LOG.info("{} playable maps, {} problems", catalogue.maps.size(), catalogue.problems.size());
        for (String p : catalogue.problems) PaintedPropHunt.LOG.warn("Map problem: {}", p);
    }

    @Override public List<Info> catalogue() { return catalogue == null ? List.of() : Collections.unmodifiableList(catalogue.infos); }

    @Override public List<String> reload() {
        if (server == null) return List.of("the server is not running");
        if (Services.game.phase() != Phase.LOBBY || arena != null || next != null || arenaStage != null && arenaStage.step() != Stage.Step.CLEARING) return List.of("maps can only be reloaded in the lobby");
        load();
        for (ServerPlayer p : server.getPlayerList().getPlayers()) if (synced.containsKey(p)) MapNet.send(p);
        return List.copyOf(catalogue.problems);
    }

    // arena

    @Override public void prepare(String id, BiConsumer<Arena, String> done) {
        cancel("another map was requested");
        LoadedMap m = catalogue == null ? null : catalogue.maps.get(id); ServerLevel l = server == null ? null : server.getLevel(Dims.ARENA);
        if (m == null) { Info i = info(id); done.accept(null, i == null ? "there is no map " + id : i.problem()); return; }
        if (l == null) { done.accept(null, "the arena dimension is missing, is the data pack of the mod disabled?"); return; }
        next = m; nextDone = done;
        if (arenaStage != null) arenaStage.clear();
        arena = null; limits = null; Scenery.clear(Scenery.ARENA);
        begin();
    }

    private void begin() {
        if (next == null || arenaStage != null) return;
        LoadedMap m = next; BiConsumer<Arena, String> done = nextDone; ServerLevel l = server.getLevel(Dims.ARENA);
        Stage[] self = new Stage[1];
        self[0] = arenaStage = new Stage(l, m, why -> {
            if (nextDone != done) return; // replaced or discarded meanwhile
            next = null; nextDone = null;
            if (why != null) { done.accept(null, why); return; }
            Manifest f = m.manifest(); BlockPos d = self[0].shift; released = false;
            WorldRules.set(l, f.time(), f.weather());
            arena = new Arena(m.info(), l, f.play().move(d).aabb(), f.spectate().move(d).aabb(), spots(f.hiders(), d), spots(f.seekers(), d), spots(f.conversions(), d), spot(f.safe(), d), f.waiting().move(d).aabb());
            limits = new Limits(self[0], arena);
            Scenery.place(Scenery.ARENA, f.decor().move(d));
            done.accept(arena, null);
        });
    }

    private void cancel(String why) { BiConsumer<Arena, String> d = nextDone; next = null; nextDone = null; if (d != null) d.accept(null, why); }

    static Spot spot(Manifest.Spot s, BlockPos d) { return new Spot(s.pos().add(d.getX(), d.getY(), d.getZ()), s.yaw()); }
    private static List<Spot> spots(List<Manifest.Spot> l, BlockPos d) { return l.stream().map(s -> spot(s, d)).toList(); }

    @Override public Arena arena() { return arena; }
    @Override public void openDoors() { if (arena != null && !released) { released = true; arenaStage.dressing.openDoors(); } }

    @Override public void discard() {
        cancel("the arena was discarded");
        arena = null; limits = null; released = false; Scenery.clear(Scenery.ARENA);
        if (arenaStage != null) arenaStage.clear();
    }

    // desk

    @Override public Desk desk() {
        if (!deskSettled()) deskStage.finish();
        return desk;
    }

    @Override public boolean deskSettled() {
        if (desk == null && !deskTried && server != null) { deskTried = true; buildDesk(); }
        return desk != null || deskStage == null;
    }

    private void buildDesk() {
        ServerLevel l = server.getLevel(Dims.DESK);
        if (l == null) { PaintedPropHunt.LOG.error("The desk dimension is missing, the lobby cannot open"); return; }
        List<String> bad = new ArrayList<>();
        try {
            MapSource src = new MapSource.Packed(server.getResourceManager(), PaintedPropHunt.id("desk"));
            Manifest m = Manifest.parse(new String(src.read("desk.json", Manifest.MAX_JSON), StandardCharsets.UTF_8), true);
            Blueprint b = new Blueprint(m.bounds());
            for (Manifest.Piece p : m.pieces()) b.add(src, p.file(), p.origin(), server.getFixerUpper(), bad);
            Map<String, Blueprint> extra = Catalogue.extra(m, src, server.getFixerUpper(), bad);
            Dressing.check(m, b, bad); Scenery.check(m.decor(), m.bounds(), bad);
            if (!bad.isEmpty()) throw new Manifest.Invalid(bad);
            deskStage = new Stage(l, new LoadedMap(m, b, extra, new Info("paintedprophunt:desk", "Desk", "", 1, 64, new byte[0], null)), why -> deskDone(l, m, why));
        } catch (Manifest.Invalid e) { deskStage = null; for (String p : e.problems) PaintedPropHunt.LOG.error("Desk problem: {}", p); }
        catch (java.io.IOException e) { deskStage = null; PaintedPropHunt.LOG.error("Desk problem: {}", e.toString()); }
    }

    private void deskDone(ServerLevel l, Manifest m, String why) {
        if (why != null) { deskStage = null; PaintedPropHunt.LOG.error("Desk problem: {}", why); return; }
        BlockPos shift = deskStage.shift;
        WorldRules.set(l, m.time(), m.weather());
        Map<String, Spot> marks = new LinkedHashMap<>(); m.markers().forEach((k, v) -> marks.put(k, spot(v, shift)));
        Scenery.place(Scenery.DESK, m.decor().move(shift));
        practice = m.practice().stream().map(r -> r.box().move(shift)).toList();
        desk = new Desk(l, marks.get("spawn"), deskStage.bounds.aabb(), Collections.unmodifiableMap(marks));
    }

    // scenery, on both sides

    @Override public List<Canvas> canvases(Level l) { return Scenery.at(l).decor().canvases(); }
    @Override public List<AABB> ropes(Level l) { return Scenery.at(l).decor().ropes(); }
    @Override public List<AABB> solids(Level l, AABB box) { return Scenery.at(l).solids().in(box); }
    @Override public SolidHit solidHit(Level l, Vec3 from, Vec3 to, double shrink) { return Scenery.at(l).solids().clip(from, to, shrink); }

    // rules

    @Override public boolean isGameLevel(Level l) { return Dims.game(l); }

    @Override public boolean copyable(ServerLevel l, BlockPos p) {
        if (l.dimension() == Dims.ARENA) return arena != null && arenaStage.copyable(p);
        if (l.dimension() != Dims.DESK || deskStage == null || !deskStage.copyable(p)) return false;
        if (practice.isEmpty()) return true;
        for (Manifest.Box b : practice) if (b.has(p)) return true;
        return false;
    }

    @Override public boolean isPresetWorld(MinecraftServer s) { return s.overworld().getChunkSource().getGenerator() instanceof FlatLevelSource f && f.settings().getBiome().is(Dims.STUDIO); }

    void serverTick() {
        if (server == null) return;
        boolean paused = Services.game.paused();
        if (arenaStage != null) {
            arenaStage.tick();
            if (arenaStage.gone()) { arenaStage = null; begin(); }
            else if (arena != null && arenaStage.dressing != null) { arenaStage.dressing.tick(paused); if (!paused && limits != null) limits.tick(released); }
        }
        if (deskStage != null && desk == null) deskStage.tick();
        else if (deskStage != null && deskStage.dressing != null) {
            deskStage.dressing.tick(false);
            for (ServerPlayer p : desk.level().players()) if (!inside(p.position())) { Limits.move(p, desk.spawn().pos()); }
        }
        MapNet.tick();
    }

    private boolean inside(Vec3 v) { return desk.bounds().inflate(3, 8, 3).contains(v); }

    // catalogue transfer

    @Override public void sync(ServerPlayer p) { synced.put(p, true); MapNet.send(p); }
    @Override public void sync(Participant p) { ServerPlayer s = p.player(); if (s != null && !synced.containsKey(s)) sync(s); }
    @Override public void removed(Participant p) { ServerPlayer s = p.player(); if (s != null) synced.remove(s); }
}
