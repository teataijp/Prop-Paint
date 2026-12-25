package com.paintedprophunt.render.client;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientState;
import it.unimi.dsi.fastutil.longs.Long2ObjectMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Cells filled by locked block forms. The world really holds air there, so floors and walls around a disguise would miss the soft shadow that a
 * real block leaves on them. The shade lookup of the chunk builders (vanilla's and Sodium's) asks here first.
 */
public final class Ghosts {
    private Ghosts() {}
    private static final Long2ObjectOpenHashMap<BlockState> NONE = new Long2ObjectOpenHashMap<>();
    /** Never changed after it is published: chunk builders read it from their own threads. */
    private static volatile Long2ObjectOpenHashMap<BlockState> cells = NONE;

    public static BlockState at(BlockPos p) { Long2ObjectOpenHashMap<BlockState> c = cells; return c == NONE ? null : c.get(p.asLong()); }

    static void tick(Minecraft mc) {
        Long2ObjectOpenHashMap<BlockState> now = NONE;
        if (mc.level != null && ClientState.open) for (BodyView v : ClientState.bodies.values()) {
            if (!v.alive() || v.lock().isEmpty() || v.appearance().kind() != Appearance.Kind.BLOCK || mc.level.getEntity(v.entityId()) == null) continue;
            if (now == NONE) now = new Long2ObjectOpenHashMap<>();
            for (Appearance.Part p : v.appearance().parts()) now.put(v.lock().get().cell().offset(p.offset()).asLong(), p.state());
        }
        Long2ObjectOpenHashMap<BlockState> old = cells;
        if (old.equals(now)) return;
        cells = now;
        if (mc.level == null) return;
        for (Long2ObjectMap.Entry<BlockState> e : old.long2ObjectEntrySet()) if (now.get(e.getLongKey()) != e.getValue()) rebuild(mc, e.getLongKey());
        for (Long2ObjectMap.Entry<BlockState> e : now.long2ObjectEntrySet()) if (old.get(e.getLongKey()) != e.getValue()) rebuild(mc, e.getLongKey());
    }
    private static void rebuild(Minecraft mc, long cell) { BlockPos p = BlockPos.of(cell); mc.levelRenderer.setBlocksDirty(p.getX() - 1, p.getY() - 1, p.getZ() - 1, p.getX() + 1, p.getY() + 1, p.getZ() + 1); } // Sodium adds no margin of its own
    static void clear() { cells = NONE; }
}
