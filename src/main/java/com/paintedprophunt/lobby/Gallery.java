package com.paintedprophunt.lobby;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.FinalPose;
import com.paintedprophunt.api.Snapshot;
import com.paintedprophunt.core.paint.PaintCodec;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** The works on show, saved with the world. Shapes are stored by name, so other installed mods may change between two starts. */
public final class Gallery extends SavedData {
    /** The paintings of one exhibition together. Beyond it further works are kept as plain shapes; ordinary ones take a few KB each. */
    public static final int MAX_WORKS = 64, MAX_BYTES = 32 << 20;
    /** paint is PaintCodec.encode; nobody changes the array. */
    public record Work(UUID player, String name, Appearance look, long survived, double view, boolean survivor, byte[] paint, FinalPose pose) {}

    /** Grows with every exhibition, across restarts. 0 = nothing was ever shown. */
    public int serial;
    public List<Work> works = List.of();
    /** Page on the pots, shared by everybody. */
    public int page;

    static Gallery of(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Gallery::new, Gallery::read, null), "paintedprophunt_gallery"); }

    /** Packs final forms. Off the server thread, snapshots never change. */
    static List<Work> pack(List<Snapshot> all) {
        List<Work> out = new ArrayList<>(); long sum = 0;
        for (Snapshot s : all) {
            if (out.size() == MAX_WORKS) break;
            byte[] paint = PaintCodec.encode(s.painting());
            if ((sum += paint.length) > MAX_BYTES) { PaintedPropHunt.LOG.warn("The painting of {} does not fit into the gallery any more ({} bytes)", s.name(), paint.length); sum -= paint.length; paint = PaintCodec.encode(new Painting()); }
            out.add(new Work(s.player(), s.name(), s.appearance(), s.survivedTicks(), s.viewTicks(), s.survivor(), paint, s.pose()));
        }
        return List.copyOf(out);
    }

    void show(List<Work> w) { works = w; serial++; page = 0; setDirty(); }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        ListTag l = new ListTag();
        for (Work w : works) {
            CompoundTag c = new CompoundTag();
            c.putUUID("player", w.player); c.putString("name", w.name); c.put("look", write(w.look)); c.putLong("survived", w.survived); c.putDouble("view", w.view); c.putBoolean("survivor", w.survivor); c.putByteArray("paint", w.paint);
            FinalPose p = w.pose;
            if (!p.equals(FinalPose.NONE)) { c.putFloat("head", p.headTurn()); c.putFloat("pitch", p.pitch()); c.putFloat("limb", p.limb()); c.putFloat("stride", p.stride()); }
            l.add(c);
        }
        t.put("works", l); t.putInt("serial", serial); t.putInt("page", page);
        return t;
    }

    public static Gallery read(CompoundTag t, HolderLookup.Provider r) {
        Gallery g = new Gallery(); List<Work> l = new ArrayList<>();
        g.serial = t.getInt("serial"); g.page = Math.max(0, t.getInt("page"));
        for (Tag x : t.getList("works", Tag.TAG_COMPOUND)) {
            CompoundTag c = (CompoundTag) x;
            try {
                byte[] paint = c.getByteArray("paint"); PaintCodec.decode(paint); // a damaged file must not reach the clients
                l.add(new Work(c.getUUID("player"), c.getString("name"), look(c.getCompound("look")), c.getLong("survived"), c.getDouble("view"), c.getBoolean("survivor"), paint, new FinalPose(c.getFloat("head"), c.getFloat("pitch"), c.getFloat("limb"), c.getFloat("stride")))); // zeros in older files
            } catch (RuntimeException e) { PaintedPropHunt.LOG.warn("One work of the gallery cannot be read: {}", e.toString()); }
        }
        g.works = List.copyOf(l);
        return g;
    }

    static CompoundTag write(Appearance a) {
        CompoundTag t = new CompoundTag(); ListTag l = new ListTag();
        t.putString("kind", a.kind().name()); t.put("visual", a.visual());
        a.entity().ifPresent(e -> t.putString("entity", BuiltInRegistries.ENTITY_TYPE.getKey(e).toString()));
        for (Appearance.Part p : a.parts()) { CompoundTag c = new CompoundTag(); c.putLong("at", p.offset().asLong()); c.put("state", NbtUtils.writeBlockState(p.state())); c.put("visual", p.visual()); l.add(c); }
        t.put("parts", l);
        return t;
    }

    static Appearance look(CompoundTag t) {
        Appearance.Kind k = Appearance.Kind.valueOf(t.getString("kind")); List<Appearance.Part> parts = new ArrayList<>(); Optional<EntityType<?>> type = Optional.empty();
        if (k == Appearance.Kind.ENTITY) type = Optional.of(BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(t.getString("entity"))).orElseThrow());
        for (Tag x : t.getList("parts", Tag.TAG_COMPOUND)) { CompoundTag c = (CompoundTag) x; parts.add(new Appearance.Part(BlockPos.of(c.getLong("at")), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), c.getCompound("state")), c.getCompound("visual"))); }
        if (k == Appearance.Kind.BLOCK && parts.isEmpty()) throw new IllegalArgumentException("a block without parts");
        return new Appearance(k, parts, type, t.getCompound("visual"));
    }
}
