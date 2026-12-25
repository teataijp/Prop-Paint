package com.paintedprophunt.map;

import com.mojang.datafixers.DataFixer;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.Object2IntOpenHashMap;
import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** The authored build as one dense, immutable block grid in author coordinates. Reading it never touches a level. */
public final class Blueprint {
    private static final Set<Block> REFUSED = Set.of(Blocks.COMMAND_BLOCK, Blocks.CHAIN_COMMAND_BLOCK, Blocks.REPEATING_COMMAND_BLOCK, Blocks.STRUCTURE_BLOCK, Blocks.JIGSAW, Blocks.NETHER_PORTAL, Blocks.END_PORTAL,
            Blocks.END_GATEWAY, Blocks.SPAWNER, Blocks.TRIAL_SPAWNER, Blocks.MOVING_PISTON, Blocks.TNT);
    public record Thing(Vec3 pos, CompoundTag tag) {}

    public final Manifest.Box box;
    private final short[] grid;
    private final List<BlockState> palette = new ArrayList<>();
    private final Object2IntOpenHashMap<BlockState> index = new Object2IntOpenHashMap<>();
    private final Int2ObjectOpenHashMap<CompoundTag> data = new Int2ObjectOpenHashMap<>();
    public final List<Thing> things = new ArrayList<>();
    public int solidCells;

    public Blueprint(Manifest.Box box) { this.box = box; grid = new short[(int) box.volume()]; palette.add(Blocks.AIR.defaultBlockState()); index.put(palette.get(0), 0); }

    public int cells() { return grid.length; }
    public int cell(int x, int y, int z) { return ((y - box.y0()) * box.sizeZ() + z - box.z0()) * box.sizeX() + x - box.x0(); }
    public BlockPos pos(int cell) { int sx = box.sizeX(), sz = box.sizeZ(); return new BlockPos(box.x0() + cell % sx, box.y0() + cell / sx / sz, box.z0() + cell / sx % sz); }
    public BlockState at(int cell) { return palette.get(grid[cell] & 0xffff); }
    public BlockState at(int x, int y, int z) { return box.has(x, y, z) ? at(cell(x, y, z)) : palette.get(0); }
    public BlockState at(BlockPos p) { return at(p.getX(), p.getY(), p.getZ()); }
    /** Block entity data without position, or null. Callers copy. */
    public CompoundTag data(int cell) { return data.get(cell); }

    public void set(int x, int y, int z, BlockState s, CompoundTag nbt) {
        int i = index.computeIfAbsent(s, k -> { palette.add(s); return palette.size() - 1; }), c = cell(x, y, z);
        if (i > 0xffff) throw new IllegalStateException("too many block states");
        solidCells += (i == 0 ? 0 : 1) - (grid[c] == 0 ? 0 : 1);
        grid[c] = (short) i;
        if (nbt == null) data.remove(c); else data.put(c, nbt);
    }

    /** Adds a structure file; every problem becomes a sentence in bad. */
    public void add(MapSource src, String file, BlockPos origin, DataFixer fixer, List<String> bad) {
        CompoundTag t;
        try { t = NbtIo.readCompressed(new ByteArrayInputStream(src.read(file, MapSource.MAX_PIECE)), NbtAccounter.create(400L << 20)); }
        catch (FileNotFoundException e) { bad.add("missing piece " + file); return; }
        catch (java.io.IOException | RuntimeException e) { bad.add(file + " cannot be read as a structure file: " + (e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage().lines().findFirst().orElse(""))); return; }
        try { add(t, file, origin, fixer, bad); }
        catch (RuntimeException e) { bad.add(file + " is damaged: " + e); }
    }

    private void add(CompoundTag t, String file, BlockPos origin, DataFixer fixer, List<String> bad) {
        int version = NbtUtils.getDataVersion(t, 500), now = SharedConstants.getCurrentVersion().getDataVersion().getVersion();
        if (version > now) { bad.add(file + " was saved by a newer Minecraft version (data version " + version + ", this game has " + now + ")"); return; }
        if (version < now) t = DataFixTypes.STRUCTURE.updateToCurrentVersion(fixer, t, version);
        ListTag size = t.getList("size", Tag.TAG_INT), pal = t.getList("palette", Tag.TAG_COMPOUND), blocks = t.getList("blocks", Tag.TAG_COMPOUND);
        if (pal.isEmpty() && t.contains("palettes", Tag.TAG_LIST)) pal = t.getList("palettes", Tag.TAG_LIST).getList(0);
        if (size.size() != 3 || pal.isEmpty()) { bad.add(file + " is not a structure file (no size or palette)"); return; }
        List<BlockState> states = new ArrayList<>(); Set<String> unknown = new TreeSet<>(), refused = new TreeSet<>();
        for (int i = 0; i < pal.size(); i++) {
            CompoundTag c = pal.getCompound(i); String name = c.getString("Name"); ResourceLocation id = ResourceLocation.tryParse(name);
            if (id == null || !BuiltInRegistries.BLOCK.containsKey(id)) { unknown.add(name); states.add(palette.get(0)); continue; }
            BlockState s = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), c);
            if (REFUSED.contains(s.getBlock())) refused.add(name);
            states.add(s.is(Blocks.CAVE_AIR) || s.is(Blocks.VOID_AIR) ? palette.get(0) : s);
        }
        if (!unknown.isEmpty()) bad.add(file + " uses unknown blocks: " + String.join(", ", unknown.stream().limit(8).toList()));
        if (!refused.isEmpty()) bad.add(file + " contains blocks that are not allowed in a map: " + String.join(", ", refused));
        int outside = 0; BlockPos first = null;
        for (int i = 0; i < blocks.size(); i++) {
            CompoundTag b = blocks.getCompound(i); ListTag p = b.getList("pos", Tag.TAG_INT); int s = b.getInt("state");
            if (p.size() != 3 || s < 0 || s >= states.size()) { bad.add(file + " has a damaged block entry " + i); return; }
            BlockState st = states.get(s);
            if (st.is(Blocks.STRUCTURE_VOID)) continue;
            int x = origin.getX() + p.getInt(0), y = origin.getY() + p.getInt(1), z = origin.getZ() + p.getInt(2);
            if (!box.has(x, y, z)) { if (!st.isAir()) { outside++; if (first == null) first = new BlockPos(x, y, z); } continue; }
            CompoundTag nbt = null;
            if (b.contains("nbt", Tag.TAG_COMPOUND) && st.hasBlockEntity()) { nbt = b.getCompound("nbt").copy(); nbt.remove("x"); nbt.remove("y"); nbt.remove("z"); }
            set(x, y, z, st, nbt);
        }
        if (outside > 0) bad.add(file + " has " + outside + " blocks outside bounds, the first at " + first.toShortString());
        ListTag ents = t.getList("entities", Tag.TAG_COMPOUND);
        for (int i = 0; i < ents.size() && things.size() < 1024; i++) {
            CompoundTag e = ents.getCompound(i); ListTag p = e.getList("pos", Tag.TAG_DOUBLE);
            if (p.size() == 3 && e.contains("nbt", Tag.TAG_COMPOUND)) things.add(new Thing(new Vec3(p.getDouble(0) + origin.getX(), p.getDouble(1) + origin.getY(), p.getDouble(2) + origin.getZ()), e.getCompound("nbt")));
        }
    }
}
