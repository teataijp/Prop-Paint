package com.paintedprophunt.map;

import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;

/** The two game levels. Keys are interned, so identity comparison is enough and cheap in hot paths. */
public final class Dims {
    private Dims() {}
    public static final ResourceKey<Level> DESK = ResourceKey.create(Registries.DIMENSION, PaintedPropHunt.id("desk")), ARENA = ResourceKey.create(Registries.DIMENSION, PaintedPropHunt.id("arena"));
    /** Biome of both levels and of the world preset. */
    public static final ResourceKey<Biome> STUDIO = ResourceKey.create(Registries.BIOME, PaintedPropHunt.id("studio"));
    /** The lowest corner of every build lands here, whatever coordinates its author used. Always the same place, so position-dependent looks repeat. */
    public static final BlockPos ORIGIN = new BlockPos(0, 80, 0);

    public static boolean game(ResourceKey<Level> d) { return d == DESK || d == ARENA; }
    public static boolean game(Level l) { return l != null && game(l.dimension()); }
    public static boolean serverGame(Level l) { return game(l) && !l.isClientSide; }
}
