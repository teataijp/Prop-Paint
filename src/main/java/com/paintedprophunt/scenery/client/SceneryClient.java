package com.paintedprophunt.scenery.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.scenery.Decor;
import com.paintedprophunt.scenery.Letters;
import com.paintedprophunt.scenery.MeshFile;
import com.paintedprophunt.scenery.Meshes;
import com.paintedprophunt.scenery.Scenery;
import com.paintedprophunt.scenery.SceneryNet;
import com.paintedprophunt.scenery.TrueType;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.SectionPos;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** Receives placements, loads what they need in the background and draws them. Client main thread unless said otherwise. */
public final class SceneryClient implements ClientServices.Decor {
    private SceneryClient() {}
    /** Baking per frame: while things are missing, and later when only light has changed. */
    private static final long FIRST = 8_000_000, LATER = 2_000_000;

    private static final byte[][] COMING = new byte[2][]; private static final int[] GOT = new int[2], VERSION = new int[2];
    private static final Map<Object, CompletableFuture<Model>> MODELS = new HashMap<>();
    private static final LongOpenHashSet DIRTY = new LongOpenHashSet();
    private static World world; private static boolean broken, smooth; private static int checked;
    // motion clock: ticks at the last client tick and the one before, and what the server said beyond that
    private static final double[] NOW = new double[2], BEFORE = new double[2], AHEAD = new double[2]; private static final boolean[] STOPPED = new boolean[2];

    public static void init(IEventBus bus) {
        ClientServices.decor = new SceneryClient();
        bus.addListener((RegisterClientReloadListenersEvent e) -> e.registerReloadListener((ResourceManagerReloadListener) m -> { close(); MODELS.clear(); preload(); }));
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Pre e) -> frame());
        NeoForge.EVENT_BUS.addListener(SceneryClient::draw);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> forget());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> forget());
    }

    // ---- what the server tells

    public static void part(SceneryNet.Part p) {
        int k = p.kind();
        if (p.offset() == 0) { COMING[k] = new byte[p.total()]; GOT[k] = 0; VERSION[k] = p.version(); }
        if (COMING[k] == null || p.version() != VERSION[k] || p.offset() != GOT[k] || p.offset() + p.data().length > COMING[k].length) return;
        System.arraycopy(p.data(), 0, COMING[k], GOT[k], p.data().length); GOT[k] += p.data().length;
        if (GOT[k] < COMING[k].length) return;
        byte[] all = COMING[k]; COMING[k] = null;
        try { Scenery.show(k, p.version(), all.length == 0 ? Decor.NONE : SceneryNet.decode(all)); } catch (RuntimeException e) { PaintedPropHunt.LOG.error("Scenery from the server cannot be read", e); Scenery.show(k, p.version(), Decor.NONE); }
        broken = false; preload();
    }

    public static void clock(SceneryNet.Clock c) {
        int k = c.kind(); double off = c.ticks() - NOW[k] - AHEAD[k];
        // small differences are made up for bit by bit, so nothing ever jerks
        if (Math.abs(off) > 20) { NOW[k] = BEFORE[k] = c.ticks(); AHEAD[k] = 0; } else AHEAD[k] += off;
        STOPPED[k] = c.stopped();
    }

    private static void forget() {
        close(); MODELS.clear(); DIRTY.clear();
        for (int k = 0; k < 2; k++) { Scenery.show(k, 0, Decor.NONE); COMING[k] = null; NOW[k] = BEFORE[k] = AHEAD[k] = 0; STOPPED[k] = false; }
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        for (int k = 0; k < 2; k++) {
            BEFORE[k] = NOW[k];
            if (STOPPED[k]) { if (AHEAD[k] > 0) { double s = Math.min(1, AHEAD[k]); NOW[k] += s; AHEAD[k] -= s; } continue; }
            double catchUp = Mth.clamp(AHEAD[k] * .1, -.25, .25); NOW[k] += 1 + catchUp; AHEAD[k] -= catchUp;
        }
        if (world != null && !DIRTY.isEmpty() && mc.level.getGameTime() % 2 == 0) { world.dirty(DIRTY); DIRTY.clear(); }
        if (world == null) DIRTY.clear();
    }
    private static double seconds(int kind, float partial) { return Mth.lerp(partial, BEFORE[kind], NOW[kind]) / 20; }
    private static int kind(ClientLevel l) { return l.dimension() == com.paintedprophunt.map.Dims.ARENA ? Scenery.ARENA : Scenery.DESK; }

    /** Light or a block changed somewhere in this section. Called by the client level, render thread. */
    public static void changed(ClientLevel l, int sx, int sy, int sz) { if (world != null && world.level == l) DIRTY.add(SectionPos.asLong(sx, sy, sz)); }

    // ---- geometry, loaded in the background

    private static Object key(Decor.Text t) { return new Decor.Text(t.text(), Vec3.ZERO, 0, 0, t.size(), t.style(), t.colour(), t.outline(), t.depth(), false, t.glow(), false, com.paintedprophunt.scenery.Sway.NONE, 0); }

    /** Starts loading for both levels as soon as their placement is known, and drops what neither needs. */
    private static void preload() {
        Set<Object> need = new HashSet<>(); ResourceManager rm = Minecraft.getInstance().getResourceManager();
        for (int k = 0; k < 2; k++) {
            Decor d = Scenery.at(k, true).decor();
            for (Decor.Piece p : d.pieces()) if (need.add(p.mesh())) MODELS.computeIfAbsent(p.mesh(), n -> CompletableFuture.supplyAsync(() -> mesh(rm, p.mesh()), Util.backgroundExecutor()));
            for (Decor.Text t : d.texts()) if (need.add(key(t))) MODELS.computeIfAbsent(key(t), n -> CompletableFuture.supplyAsync(() -> text(rm, t), Util.backgroundExecutor()));
        }
        MODELS.keySet().retainAll(need);
    }

    private static Model mesh(ResourceManager rm, String name) {
        try (var in = rm.getResourceOrThrow(Meshes.location(name)).openAsReader()) { return Model.of(MeshFile.read(in, true)); }
        catch (Exception e) { PaintedPropHunt.LOG.warn("Scenery mesh {} cannot be shown: {}", name, e.toString()); return Model.EMPTY; }
    }
    private static Model text(ResourceManager rm, Decor.Text t) {
        String file = switch (t.style()) { case HAND -> "hand"; case BOLD -> "hand_bold"; case MARKER -> "marker"; };
        try (var in = rm.getResourceOrThrow(PaintedPropHunt.id("font/" + file + ".ttf")).open()) { return Model.of(Letters.build(new TrueType(in.readAllBytes()), t.text(), t.size(), t.depth(), t.colour(), t.outline()), t.glow()); }
        catch (Exception e) { PaintedPropHunt.LOG.warn("Text {} cannot be shown: {}", t.text(), e.toString()); return Model.EMPTY; }
    }

    // ---- frame

    private static void close() { if (world != null) { world.close(); world = null; } }

    private static void frame() {
        Minecraft mc = Minecraft.getInstance(); Scenery.Placed p = Scenery.at(mc.level); boolean ao = Minecraft.useAmbientOcclusion();
        if (world != null && (world.placed != p || world.level != mc.level)) close();
        if (world != null && ++checked % 10 == 0 && World.layout() != world.format) close(); // a shader pack was switched
        if (world != null && ao != smooth) world.allStale();
        smooth = ao;
        if (world != null || broken || mc.level == null || p.decor().empty()) return;
        if (!MODELS.values().stream().allMatch(CompletableFuture::isDone)) return;
        try { world = new World(p, mc.level, n -> MODELS.get(n).join(), t -> MODELS.get(key(t)).join()); } catch (RuntimeException e) { fail(e); }
    }
    private static void fail(RuntimeException e) { PaintedPropHunt.LOG.error("Scenery cannot be drawn", e); broken = true; close(); }

    private static void draw(RenderLevelStageEvent e) {
        // Opaque parts right after the bodies, so outlines and everything see-through know what they stand behind. See-through parts after the block entities.
        boolean solid = e.getStage() == RenderLevelStageEvent.Stage.AFTER_ENTITIES;
        if (world == null || !solid && e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || world.level != Minecraft.getInstance().level) return;
        long t = System.nanoTime(); Vec3 cam = e.getCamera().getPosition(); int phase = ClientState.phase.ordinal();
        try {
            if (solid) {
                world.quads = 0; world.nanos = 0; Batch.calls = 0;
                if (!world.bake(world.waiting > 0 ? FIRST : LATER)) { close(); return; }
                world.pose(seconds(kind(world.level), e.getPartialTick().getGameTimeDeltaPartialTick(true)), cam);
            }
            world.draw(!solid, new Matrix4f(RenderSystem.getModelViewMatrix()), e.getProjectionMatrix(), e.getFrustum(), cam, phase);
        } catch (RuntimeException x) { fail(x); return; }
        world.nanos += System.nanoTime() - t;
    }

    // ---- ClientServices.Decor

    @Override public Hit sample(Vec3 from, Vec3 dir, double reach, float partial) { return world == null || world.level != Minecraft.getInstance().level ? null : world.sample(from, dir, reach, ClientState.phase.ordinal()); }
    @Override public boolean hides(double x, double y, double z, double dx, double dy, double dz, double len) { return world != null && world.hides(x, y, z, dx, dy, dz, len, ClientState.phase.ordinal()); }

    /** For tours: things, quads and draw calls of the last frame, microseconds of this thread, bakes, live buffers and textures, clock. */
    public static String stats() {
        if (world == null) return "none buffers=" + Batch.live + " textures=" + Tex.live + " models=" + MODELS.size();
        return "things=" + world.things() + " quads=" + world.quads + " calls=" + Batch.calls + " us=" + world.nanos / 1000 + " waiting=" + world.waiting + " baked=" + world.baked + " buffers=" + Batch.live + " textures=" + Tex.live + " models=" + MODELS.size()
                + " clock=" + String.format(java.util.Locale.ROOT, "%.2f", NOW[kind(world.level)]);
    }
}
