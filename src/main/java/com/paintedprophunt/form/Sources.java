package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Appearance.Part;
import com.paintedprophunt.api.Services;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.Marker;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.piston.MovingPistonBlock;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.PistonType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** What a hider may copy, and what exactly is taken from it: shape only, never contents, owners, names or colours. */
public final class Sources {
    private Sources() {}

    /** First thing on the line. Exactly one of block, mob, refusal is set. mob: a creature or a hanging painting. */
    public record Aimed(BlockPos block, Entity mob, Reason refusal, Vec3 at) {}

    /** Looks from the eye through the aim point, no farther than the ordinary reaches. */
    public static Aimed look(Level level, Entity self, Vec3 eye, Vec3 aim, double blockReach, double mobReach) {
        Vec3 d = aim.subtract(eye);
        double len = d.length();
        if (len < 1e-4) return new Aimed(null, null, Reason.NOTHING, eye);
        // A little past the point, so rounding does not stop just in front of the surface.
        Vec3 end = eye.add(d.scale(Math.min(blockReach, len + 0.2) / len));
        BlockHitResult block = level.clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, self));
        Vec3 stop = block.getType() == HitResult.Type.MISS ? end : block.getLocation();
        var mesh = Services.maps.solidHit(level, eye, stop);
        if (mesh != null) stop = mesh.point();
        double best = eye.distanceToSqr(stop);
        Entity hit = null;
        for (Entity e : level.getEntities(self, new AABB(eye, end).inflate(1), e -> !e.isSpectator() && !(e instanceof ExperienceOrb) && !(e instanceof Marker))) {
            if (Bodies.of(e) != null) continue;
            AABB b = box(e);
            Optional<Vec3> at = b.contains(eye) ? Optional.of(eye) : b.clip(eye, end);
            if (at.isEmpty() || eye.distanceToSqr(at.get()) >= best) continue;
            best = eye.distanceToSqr(at.get()); hit = e; stop = at.get();
        }
        var body = Trace.nearest(level, eye, stop, b -> b.entity() != self);
        if (body != null) return new Aimed(null, null, Reason.NOT_COPYABLE, body.point());
        if (hit != null) {
            // A painting hangs on the wall like a block of the build, so it may be as far away as one.
            if (hit instanceof Painting p) return painting(p) == null ? new Aimed(null, null, Reason.NOT_COPYABLE, stop) : new Aimed(null, p, null, stop);
            if (!(hit instanceof Mob m) || !copyable(m)) return new Aimed(null, null, Reason.NOT_PLACED, stop);
            return best > mobReach * mobReach ? new Aimed(null, null, Reason.NOTHING, stop) : new Aimed(null, m, null, stop);
        }
        if (mesh != null) return new Aimed(null, null, Reason.SCENERY, stop);
        if (block.getType() == HitResult.Type.MISS) return new Aimed(null, null, Reason.NOTHING, end);
        return eligible(level.getBlockState(block.getBlockPos())) ? new Aimed(block.getBlockPos(), null, null, stop) : new Aimed(null, null, Reason.NOT_COPYABLE, stop);
    }

    /** A dropped or displayed item on this line, near enough to be what the player means. The crosshair ignores such things, a click on one must not. */
    public static boolean looseBefore(Level level, Vec3 eye, double reach, Vec3 from, Vec3 to) {
        for (Entity e : level.getEntities((Entity) null, new AABB(from, to).inflate(1), e -> e instanceof ItemEntity || e instanceof Display)) {
            Vec3 at = box(e).clip(from, to).orElse(null);
            if (at != null && at.distanceToSqr(eye) <= reach * reach && at.subtract(eye).dot(to.subtract(from)) > 0) return true;
        }
        return false;
    }

    /** Displays have no box of their own, yet a click on one must not reach the block behind it. */
    private static AABB box(Entity e) {
        if (e instanceof Display.BlockDisplay) return new AABB(e.position(), e.position().add(1, 1, 1));
        if (e instanceof Display) return AABB.ofSize(e.position(), 0.6, 0.6, 0.6);
        return e.getBoundingBox();
    }

    public static boolean copyable(Mob m) { return m.isAlive() && !m.isInvisible() && !foreign(m) && Bodies.of(m) == null; }

    /** Remains and helper creatures of the mods involved are not part of the map's cast. */
    private static boolean foreign(Mob m) {
        String ns = BuiltInRegistries.ENTITY_TYPE.getKey(m.getType()).getNamespace();
        return ns.equals("paintedprophunt") || ns.equals("ragdollified") || ns.equals("zarith");
    }

    public static boolean eligible(BlockState s) {
        Block b = s.getBlock();
        return !s.isAir() && !(b instanceof LiquidBlock || b instanceof BarrierBlock || b instanceof LightBlock || b instanceof StructureVoidBlock || b instanceof BubbleColumnBlock
                || b instanceof MovingPistonBlock || b instanceof EndPortalBlock || b instanceof EndGatewayBlock) && !FormShape.outline(s).isEmpty();
    }

    // ---- blocks ----

    /** The whole object this cell belongs to, or null when part of it may not be copied. */
    public static Appearance block(Level level, BlockPos pos) {
        List<BlockPos> cells = whole(level, pos);
        List<Part> parts = new ArrayList<>();
        for (BlockPos c : cells) {
            BlockState s = level.getBlockState(c);
            if (!eligible(s) || level instanceof ServerLevel l && !Services.maps.copyable(l, c)) return null;
            // Vanilla block entities change colour, text or contents but no geometry beyond their state (lids, bells and books move only while used), so nothing is taken from them.
            parts.add(new Part(c.subtract(cells.getFirst()), s, new CompoundTag()));
        }
        return new Appearance(Appearance.Kind.BLOCK, parts, Optional.empty(), new CompoundTag());
    }

    /** All cells of the object, anchor first. */
    static List<BlockPos> whole(Level level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        Block b = s.getBlock();
        if (b instanceof BigDripleafBlock || b instanceof BigDripleafStemBlock) {
            BlockPos low = pos, top = pos;
            for (int i = 0; i < 24 && level.getBlockState(low.below()).is(Blocks.BIG_DRIPLEAF_STEM); i++) low = low.below();
            for (int i = 0; i < 24 && level.getBlockState(top).is(Blocks.BIG_DRIPLEAF_STEM) && dripleaf(level.getBlockState(top.above())); i++) top = top.above();
            List<BlockPos> l = new ArrayList<>();
            for (BlockPos p = low; p.getY() <= top.getY(); p = p.above()) l.add(p);
            return l;
        }
        BlockPos other = null;
        boolean anchor = true;
        BlockState o = null;
        if (s.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            anchor = s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER;
            other = anchor ? pos.above() : pos.below(); o = level.getBlockState(other);
            if (!o.is(b) || o.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == s.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF)) other = null;
        } else if (b instanceof BedBlock) {
            Direction f = s.getValue(BedBlock.FACING);
            anchor = s.getValue(BedBlock.PART) == BedPart.FOOT;
            other = pos.relative(anchor ? f : f.getOpposite()); o = level.getBlockState(other);
            if (!o.is(b) || o.getValue(BedBlock.PART) == s.getValue(BedBlock.PART) || o.getValue(BedBlock.FACING) != f) other = null;
        } else if (b instanceof ChestBlock && s.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            anchor = s.getValue(ChestBlock.TYPE) == ChestType.LEFT;
            other = pos.relative(ChestBlock.getConnectedDirection(s)); o = level.getBlockState(other);
            if (!o.is(b) || o.getValue(ChestBlock.TYPE) != s.getValue(ChestBlock.TYPE).getOpposite() || o.getValue(ChestBlock.FACING) != s.getValue(ChestBlock.FACING)) other = null;
        } else if (b instanceof PistonBaseBlock && s.getValue(PistonBaseBlock.EXTENDED)) {
            other = pos.relative(s.getValue(PistonBaseBlock.FACING)); o = level.getBlockState(other);
            if (!(o.getBlock() instanceof PistonHeadBlock) || o.getValue(PistonHeadBlock.FACING) != s.getValue(PistonBaseBlock.FACING)) other = null;
        } else if (b instanceof PistonHeadBlock) {
            anchor = false;
            other = pos.relative(s.getValue(PistonHeadBlock.FACING).getOpposite()); o = level.getBlockState(other);
            boolean sticky = s.getValue(PistonHeadBlock.TYPE) == PistonType.STICKY;
            if (!o.is(sticky ? Blocks.STICKY_PISTON : Blocks.PISTON) || !o.getValue(PistonBaseBlock.EXTENDED) || o.getValue(PistonBaseBlock.FACING) != s.getValue(PistonHeadBlock.FACING)) other = null;
        }
        return other == null ? List.of(pos) : anchor ? List.of(pos, other) : List.of(other, pos);
    }

    private static boolean dripleaf(BlockState s) { return s.is(Blocks.BIG_DRIPLEAF_STEM) || s.is(Blocks.BIG_DRIPLEAF); }

    // ---- paintings ----

    /** Size only, the picture itself is the hider's to paint. Null when a canvas could not hold it. */
    public static Appearance painting(Painting p) {
        var v = p.getVariant().value();
        return v.width() < 1 || v.height() < 1 || v.width() > 8 || v.height() > 8 ? null : Appearance.picture(v.width(), v.height());
    }

    // ---- mobs ----

    /**
     * Saved flags that change which parts a model shows or how they are posed, under vanilla's own names so a client can feed them to
     * readAdditionalSaveData. Colours, breeds, trades, equipment, names and owners stay behind.
     *  Sheared sheep | Size slime, magma cube, phantom | PuffState pufferfish | Has..Horn goat | Pumpkin snow golem | ChestedHorse donkey, llama |
     *  HasEgg turtle | HasStung bee | Sitting, Sleeping, Crouching tamed animals, fox | state armadillo | AttachFace, Peek shulker | BatFlags hanging bat
     */
    private static final String[] SHAPE = {"Sheared", "Size", "PuffState", "HasLeftHorn", "HasRightHorn", "Pumpkin", "ChestedHorse", "HasEgg", "HasStung", "Sitting", "Sleeping", "Crouching", "state", "AttachFace", "Peek", "BatFlags"};

    public static Appearance mob(Mob m) {
        CompoundTag all = new CompoundTag(), t = new CompoundTag();
        m.addAdditionalSaveData(all);
        for (String k : SHAPE) if (all.contains(k)) t.put(k, all.get(k).copy());
        if (m.isBaby()) { if (all.contains("Age")) t.putInt("Age", -24000); else t.putBoolean("IsBaby", true); }
        // Small or large body and fin pattern, without the two colour bytes.
        if (m instanceof net.minecraft.world.entity.animal.TropicalFish) t.putInt("Variant", all.getInt("Variant") & 0xFFFF);
        if (m instanceof net.minecraft.world.entity.animal.camel.Camel && all.getLong("LastPoseTick") < 0) t.putLong("LastPoseTick", -1);
        EntityDimensions d = m.getDimensions(m.getPose());
        t.putFloat("W", d.width()); t.putFloat("H", d.height()); t.putFloat("E", d.eyeHeight());
        if (m.getScale() != 1) t.putFloat("Scale", m.getScale());
        return new Appearance(Appearance.Kind.ENTITY, List.of(), Optional.of(m.getType()), t);
    }
}
