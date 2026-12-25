package com.paintedprophunt.map;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.map.Manifest.Box;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/**
 * Puts one blueprint into a game level and takes it away again, a few milliseconds per tick. Steps: hold chunks, wipe them, place, wait for light,
 * verify, dress. Everything in the held chunks belongs to the stage, so a wipe never depends on what happened during the match.
 */
final class Stage {
    static final int SILENT = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    private static final TicketType<ChunkPos> TICKET = TicketType.create("paintedprophunt", Comparator.comparingLong(ChunkPos::toLong));
    private static final long BUDGET = 16_000_000L;
    private static final int LOAD_TICKS = 1200;
    enum Step { LOADING, WIPING, PLACING, SHELL, LIGHT, VERIFY, DRESSING, READY, CLEARING, GONE }

    final ServerLevel level;
    final LoadedMap map;
    final Blueprint print;
    /** Author coordinates + shift = world coordinates. */
    final BlockPos shift;
    final Box bounds;
    private final Box shell;
    private final List<ChunkPos> chunks = new ArrayList<>();
    private final LongSet held = new LongOpenHashSet();
    private final Consumer<String> done;
    private Step step = Step.LOADING;
    private int cursor, waited, minSection;
    private CompletableFuture<?> light;
    Dressing dressing;

    /** done(null) when ready, done(reason) when it failed; called once. shellOf = play area that gets an invisible wall, or null. */
    Stage(ServerLevel level, LoadedMap map, Consumer<String> done) {
        this.level = level; this.map = map; this.print = map.print(); this.done = done;
        Box b = map.manifest().bounds();
        shift = Dims.ORIGIN.subtract(new BlockPos(b.x0(), b.y0(), b.z0()));
        bounds = b.move(shift);
        shell = map.manifest().play() == null ? null : map.manifest().play().move(shift);
        Box g = bounds.grow(1);
        for (int x = g.x0() >> 4; x <= g.x1() >> 4; x++) for (int z = g.z0() >> 4; z <= g.z1() >> 4; z++) { ChunkPos c = new ChunkPos(x, z); chunks.add(c); held.add(c.toLong()); level.getChunkSource().addRegionTicket(TICKET, c, 2, c); }
    }

    Step step() { return step; }
    boolean ready() { return step == Step.READY; }
    boolean gone() { return step == Step.GONE; }

    /** Starts clearing, whatever the stage is doing. Safe to call twice. */
    void clear() {
        if (step == Step.CLEARING || step == Step.GONE) return;
        if (dressing != null) { dressing.remove(); dressing = null; }
        sweep(); step = Step.CLEARING; cursor = 0;
    }

    /** Runs to the end at once; only for a server that nobody plays on yet, or that is stopping. */
    void finish() {
        long end = System.nanoTime() + 60_000_000_000L;
        while (step != Step.READY && step != Step.GONE) {
            if (step == Step.LOADING) for (ChunkPos c : chunks) level.getChunk(c.x, c.z);
            tick(Long.MAX_VALUE);
            if (step == Step.LIGHT) step = Step.VERIFY;
            if (System.nanoTime() > end) { fail("placing the build took longer than a minute"); return; }
        }
    }

    void tick() { tick(System.nanoTime() + BUDGET); }

    /** A block, block entity or mob that throws while it is placed costs the map, never the server. */
    private void tick(long until) {
        boolean ready;
        try { ready = step(until); }
        catch (RuntimeException | LinkageError | StackOverflowError e) {
            PaintedPropHunt.LOG.error("Map {} failed in step {}", map.info().id(), step, e);
            if (step == Step.CLEARING) { release(); return; } // the level is never saved, so what is left goes with its chunks
            fail("something in it threw an error: " + e); return;
        }
        if (ready) done.accept(null);
    }

    /** True once, when everything stands. */
    private boolean step(long until) {
        if (step == Step.LOADING) {
            for (ChunkPos c : chunks) if (level.getChunkSource().getChunkNow(c.x, c.z) == null || until != Long.MAX_VALUE && !level.areEntitiesLoaded(c.toLong())) {
                if (++waited > LOAD_TICKS) fail("the arena chunks did not load within a minute");
                return false;
            }
            sweep(); next(Step.WIPING);
        }
        if (step == Step.WIPING && wipe(until)) next(Step.PLACING);
        if (step == Step.PLACING && place(until)) next(Step.SHELL);
        if (step == Step.SHELL && (shell == null || shell(until))) {
            next(Step.LIGHT);
            light = CompletableFuture.allOf(chunks.stream().map(c -> level.getChunkSource().getLightEngine().waitForPendingTasks(c.x, c.z)).toArray(CompletableFuture[]::new));
            return false;
        }
        if (step == Step.LIGHT && (light.isDone() || ++waited > 400)) next(Step.VERIFY);
        if (step == Step.VERIFY && verify(until)) { dressing = new Dressing(this); next(Step.DRESSING); }
        if (step == Step.DRESSING) {
            String problem = dressing.place(until);
            if (problem == null) return false;
            if (!problem.isEmpty()) { fail(problem); return false; }
            next(Step.READY); return true;
        }
        if (step == Step.CLEARING && (missing() || wipe(until))) {
            sweep(); release();
        }
        return false;
    }

    private void release() { step = Step.GONE; for (ChunkPos c : chunks) level.getChunkSource().removeRegionTicket(TICKET, c, 2, c); }

    private boolean missing() { for (ChunkPos c : chunks) if (level.getChunkSource().getChunkNow(c.x, c.z) == null) return true; return false; }
    private void next(Step s) { step = s; cursor = 0; waited = 0; }
    private void fail(String why) { clear(); done.accept(why); }

    /** Everything that is not a player leaves the level. */
    private void sweep() {
        List<Entity> all = new ArrayList<>();
        for (Entity e : level.getAllEntities()) if (e != null && !(e instanceof ServerPlayer)) all.add(e);
        all.forEach(Entity::discard);
    }

    /** Layer by layer; cursor counts the 16x16 layers of all held chunks. */
    private boolean wipe(long until) {
        BlockState air = Blocks.AIR.defaultBlockState(); BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(); int sections = level.getSectionsCount(), n = chunks.size() * sections * 16;
        while (cursor < n) {
            ChunkPos c = chunks.get(cursor / 16 / sections); int si = cursor / 16 % sections, y = cursor & 15; LevelChunkSection s = level.getChunk(c.x, c.z).getSection(si);
            if (s.hasOnlyAir()) { cursor = (cursor | 15) + 1; continue; }
            int y0 = level.getSectionYFromSectionIndex(si) << 4;
            for (int i = 0; i < 256; i++) if (!s.getBlockState(i & 15, y, i >> 4).isAir()) level.setBlock(p.set(c.getMinBlockX() + (i & 15), y0 + y, c.getMinBlockZ() + (i >> 4)), air, SILENT);
            cursor++;
            if (System.nanoTime() > until) return cursor >= n;
        }
        return true;
    }

    private boolean place(long until) {
        for (int n = print.cells(); cursor < n; cursor++) {
            if ((cursor & 15) == 0 && System.nanoTime() > until) return false;
            BlockState s = print.at(cursor);
            if (s.isAir()) continue;
            BlockPos p = print.pos(cursor).offset(shift);
            level.setBlock(p, s, SILENT);
            if (print.data(cursor) != null) data(p, print.data(cursor));
        }
        return true;
    }

    void data(BlockPos p, CompoundTag tag) {
        BlockEntity e = level.getBlockEntity(p);
        if (e != null) { e.loadWithComponents(tag.copy(), level.registryAccess()); e.setChanged(); level.getChunkSource().blockChanged(p); }
    }

    /** Invisible walls and lid just outside the play area, only where the author left air. */
    private boolean shell(long until) {
        int w = shell.sizeX() + 2, d = shell.sizeZ() + 2, h = shell.sizeY() + 1, n = w * d * h; BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(); BlockState wall = Blocks.BARRIER.defaultBlockState();
        for (; cursor < n; cursor++) {
            int x = cursor % w, z = cursor / w % d, y = cursor / w / d;
            if (y < h - 1 && x > 0 && x < w - 1 && z > 0 && z < d - 1) { cursor += w - 2 - x; continue; }
            if ((cursor & 63) == 0 && System.nanoTime() > until) return false;
            p.set(shell.x0() - 1 + x, shell.y0() + y, shell.z0() - 1 + z);
            if (level.getBlockState(p).isAir()) level.setBlock(p, wall, SILENT);
        }
        return true;
    }

    private boolean verify(long until) {
        for (int n = print.cells(); cursor < n; cursor++) {
            if ((cursor & 255) == 0 && System.nanoTime() > until) return false;
            BlockState want = print.at(cursor), is = level.getBlockState(print.pos(cursor).offset(shift));
            if (want == is || want.isAir() && (is.isAir() || is.is(Blocks.BARRIER))) continue;
            BlockPos at = print.pos(cursor);
            PaintedPropHunt.LOG.warn("Map {}: block at {} is {} instead of {}", map.info().id(), at.toShortString(), is, want);
            fail("the block at " + at.toShortString() + " did not stay as built (" + want.getBlock().getName().getString() + ")"); return false;
        }
        return true;
    }

    /** Authored block at a world position, air outside the build. */
    BlockState authored(BlockPos p) { return print.at(p.getX() - shift.getX(), p.getY() - shift.getY(), p.getZ() - shift.getZ()); }

    /** The block a hider may copy: as authored, or moved by the map itself. */
    boolean copyable(BlockPos p) {
        BlockState s = level.getBlockState(p);
        if (s.isAir() || s.is(Blocks.BARRIER) || s.is(Blocks.LIGHT) || s.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock || !bounds.has(p)) return false;
        return s == authored(p) || dressing != null && dressing.moved(p, s);
    }
}
