package com.paintedprophunt.api;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;
import java.util.Optional;

/**
 * The visible shape of a player, without any colour. Immutable, compared by value, sent to every participant.
 * BLOCK: parts holds the whole object; offsets are relative to the anchor block (0,0,0). A quarter turn of the body is already applied to
 * offsets and states, so what is stored is exactly what would stand in the world. visual tags hold only look-relevant block entity or
 * entity data (no items, no owner). ENTITY: type and visual; a hanging painting is one of them, see picture(). HUMANOID: nothing else. SEEKER: the player's own skin.
 */
public record Appearance(Kind kind, List<Part> parts, Optional<EntityType<?>> entity, CompoundTag visual) {
    public enum Kind { HUMANOID, SEEKER, BLOCK, ENTITY }
    public record Part(BlockPos offset, BlockState state, CompoundTag visual) {
        public static final StreamCodec<RegistryFriendlyByteBuf, Part> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Part::offset,
                ByteBufCodecs.idMapper(Block.BLOCK_STATE_REGISTRY), Part::state, ByteBufCodecs.COMPOUND_TAG, Part::visual, Part::new);
    }
    public static final Appearance HUMANOID = new Appearance(Kind.HUMANOID, List.of(), Optional.empty(), new CompoundTag());
    public static final Appearance SEEKER = new Appearance(Kind.SEEKER, List.of(), Optional.empty(), new CompoundTag());

    public static final StreamCodec<RegistryFriendlyByteBuf, Appearance> CODEC = StreamCodec.composite(
            ByteBufCodecs.idMapper(i -> Kind.values()[Math.floorMod(i, 4)], Kind::ordinal), Appearance::kind,
            Part.CODEC.apply(ByteBufCodecs.list(64)), Appearance::parts,
            ByteBufCodecs.optional(ByteBufCodecs.registry(Registries.ENTITY_TYPE)), Appearance::entity,
            ByteBufCodecs.COMPOUND_TAG, Appearance::visual, Appearance::new);

    public Appearance { parts = List.copyOf(parts); }

    public static Appearance block(BlockState s) { return new Appearance(Kind.BLOCK, List.of(new Part(BlockPos.ZERO, s, new CompoundTag())), Optional.empty(), new CompoundTag()); }
    /**
     * BLOCK forms only. Quarter turns (0-3, clockwise from above) already applied to parts since the copy. States without a facing (planks,
     * fence arms) do not show their turn, and this is what makes their paint turn with them.
     */
    public int turns() { return visual.getInt("turns") & 3; }
    /** BLOCK forms only. Body yaw at which the parts stand exactly as stored; an unlocked form is drawn turned by bodyYaw - baseYaw. */
    public float baseYaw() { return visual.getFloat("yaw"); }
    public Appearance withTurn(List<Part> parts, int turns, float baseYaw) {
        CompoundTag t = visual.copy(); t.putInt("turns", turns & 3); t.putFloat("yaw", baseYaw);
        return new Appearance(kind, parts, entity, t);
    }
    /** Copy of a hanging painting: a board of w x h blocks, a sixteenth thick, front to the south at rest. */
    public static Appearance picture(int w, int h) {
        CompoundTag t = new CompoundTag(); t.putInt("PictureW", w); t.putInt("PictureH", h);
        return new Appearance(Kind.ENTITY, List.of(), Optional.of(EntityType.PAINTING), t);
    }
    public boolean picture() { return kind == Kind.ENTITY && entity.isPresent() && entity.get() == EntityType.PAINTING; }
    /** Blocks, at most 8 so that a face fits one paint canvas. */
    public int pictureW() { return Math.clamp(visual.getInt("PictureW"), 1, 8); }
    public int pictureH() { return Math.clamp(visual.getInt("PictureH"), 1, 8); }
    public BlockState anchor() { return parts.isEmpty() ? null : parts.getFirst().state(); }

    /** Painting key: one painting per block or entity type (oak and birch differ, lit and unlit furnace do not). */
    public String formKey() {
        return switch (kind) {
            case HUMANOID -> "humanoid";
            case SEEKER -> "seeker";
            case BLOCK -> "block/" + BuiltInRegistries.BLOCK.getKey(anchor().getBlock());
            case ENTITY -> "entity/" + BuiltInRegistries.ENTITY_TYPE.getKey(entity.orElseThrow());
        };
    }
}
