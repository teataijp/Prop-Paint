package com.paintedprophunt.form;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;
import java.util.function.Function;

/** The level with some cells answered differently, so vanilla's own placement rules can judge disguises. Never written to. */
record Overlay(Level level, Function<BlockPos, BlockState> cells) implements LevelReader {
    @Override public BlockState getBlockState(BlockPos p) { BlockState s = cells.apply(p); return s != null ? s : level.getBlockState(p); }
    @Override public FluidState getFluidState(BlockPos p) { return getBlockState(p).getFluidState(); }
    @Override public BlockEntity getBlockEntity(BlockPos p) { return cells.apply(p) != null ? null : level.getBlockEntity(p); }
    @Override public ChunkAccess getChunk(int x, int z, ChunkStatus s, boolean load) { return level.getChunk(x, z, s, load); }
    @SuppressWarnings("deprecation") @Override public boolean hasChunk(int x, int z) { return level.hasChunk(x, z); }
    @Override public int getHeight(Heightmap.Types t, int x, int z) { return level.getHeight(t, x, z); }
    @Override public int getSkyDarken() { return level.getSkyDarken(); }
    @Override public BiomeManager getBiomeManager() { return level.getBiomeManager(); }
    @Override public Holder<Biome> getUncachedNoiseBiome(int x, int y, int z) { return level.getUncachedNoiseBiome(x, y, z); }
    @Override public boolean isClientSide() { return level.isClientSide; }
    @SuppressWarnings("deprecation") @Override public int getSeaLevel() { return level.getSeaLevel(); }
    @Override public DimensionType dimensionType() { return level.dimensionType(); }
    @Override public RegistryAccess registryAccess() { return level.registryAccess(); }
    @Override public FeatureFlagSet enabledFeatures() { return level.enabledFeatures(); }
    @Override public WorldBorder getWorldBorder() { return level.getWorldBorder(); }
    @Override public BlockGetter getChunkForCollisions(int x, int z) { return level.getChunkForCollisions(x, z); }
    @Override public List<VoxelShape> getEntityCollisions(Entity e, AABB b) { return List.of(); }
    @Override public float getShade(Direction d, boolean shade) { return level.getShade(d, shade); }
    @Override public LevelLightEngine getLightEngine() { return level.getLightEngine(); }
    @Override public int getBlockTint(BlockPos p, ColorResolver r) { return level.getBlockTint(p, r); }
}
