package com.paintedprophunt.form;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.Appearance.Part;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.form.Bodies.Body;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Where a form may stand. Used unchanged by the client's preview and the server's decision; reads the level, changes nothing.
 * One instance describes the surroundings of one body at one moment.
 */
public final class Placement {
    /** reason null = valid. look already stands as it would in the world; pos is where the entity goes. */
    public record Result(Lock lock, Appearance look, Vec3 pos, Reason reason) {
        public boolean ok() { return reason == null; }
        static Result no(Reason r) { return new Result(null, null, null, r); }
        Result because(Reason r) { return new Result(lock, look, pos, r); }
    }

    private static final Set<Direction> ANY = EnumSet.noneOf(Direction.class);
    private static final Map<BlockState, Set<Direction>> NEEDS = new ConcurrentHashMap<>();

    private final Level level;
    private final Entity self;
    private final List<Body> locked = new ArrayList<>();
    /** Every cell a locked disguise fills. */
    private final Map<BlockPos, BlockState> filled = new HashMap<>();
    private final Map<BlockPos, UUID> owner = new HashMap<>();
    /** Who may carry us. Null = everyone. */
    private Set<UUID> carriers;
    /** Parts of the creature we are, for lying flat in a picture. */
    private List<AABB> model = List.of();

    public Placement(Level level, Entity self) { this(level, self, Bodies.in(level)); }

    Placement(Level level, Entity self, Collection<Body> bodies) {
        this.level = level; this.self = self;
        for (Body b : bodies) {
            if (b.entity() == self || b.lock() == null) continue;
            locked.add(b);
            if (b.lockedBlock()) for (Part p : b.look().parts()) { BlockPos c = b.lock().cell().offset(p.offset()); filled.put(c, p.state()); owner.put(c, b.id()); }
        }
    }

    Placement carriedBy(Set<UUID> ids) { carriers = ids; return this; }
    public Placement model(List<AABB> boxes) { model = boxes; return this; }

    // ---- choosing a spot ----

    /** Highest top a hider may lock onto from below: one ordinary jump above the feet. */
    static final double HOP = 1.25;

    /** The spot under the crosshair for this form. yaw is the body yaw, which decides the quarter turn. */
    public Result aim(Appearance a, Vec3 eye, Vec3 aim, double reach, float yaw) {
        Vec3 d = aim.subtract(eye);
        double len = d.length();
        if (len < 1e-4) return Result.no(Reason.NO_SURFACE);
        Vec3 end = eye.add(d.scale(Math.min(reach, len + 0.2) / len));
        Sink.Seen art = Sink.look(level, eye, end);
        if (art != null && Sink.open(level, self, eye, art)) return Sink.press(a, art, model, locked);
        BlockHitResult hit = surface(eye, end);
        if (!top(hit, aim)) {
            double rise = aim.y - self.getY();
            // The camera sees a top face the eyes do not: judged as if the body had hopped up to it.
            if (rise > 1e-4 && rise <= HOP + 1e-6 && top(surface(aim.add(0, 0.05, 0), aim.add(0, -0.05, 0)), aim)) {
                hit = hop(eye, aim, reach, rise);
                if (hit == null) return Result.no(Reason.NO_ROOM);
            }
        }
        if (hit == null) return Result.no(Reason.NO_SURFACE);
        if (hit == MESH) return scenery(a, aim, yaw);
        Direction face = hit.getDirection();
        if (a.picture()) return hang(a, hit.getLocation(), face);
        if (a.kind() != Appearance.Kind.BLOCK) {
            Vec3 l = hit.getLocation();
            BlockPos cell = face == Direction.UP ? BlockPos.containing(l.x, l.y + 1e-4, l.z) : hit.getBlockPos().relative(face);
            return stand(a, cell, FormShape.quarter(yaw), true);
        }
        int k = FormShape.quarter(yaw - a.baseYaw());
        List<Part> parts = FormShape.turned(a.parts(), k);
        Appearance look = a.withTurn(parts, a.turns() + k, 0);
        BlockPos cell = hit.getBlockPos().relative(face);
        Result first = null;
        // The aimed cell is normally the anchor's; under a ceiling it may be the door's upper half, against a wall the head of the bed.
        for (Part p : parts) {
            BlockPos at = cell.subtract(p.offset());
            Result r = put(look, at, face.getOpposite(), true);
            if (r.ok()) return r;
            if (first == null) first = r;
        }
        return first;
    }

    /** Stands for a scenery mesh in front of everything else: nothing can be locked there. */
    private static final BlockHitResult MESH = BlockHitResult.miss(Vec3.ZERO, Direction.UP, BlockPos.ZERO);
    /** No, but shown where the form would have been, so the owner sees the refusal and its reason. */
    private Result scenery(Appearance a, Vec3 aim, float yaw) {
        BlockPos cell = BlockPos.containing(aim.add(self.getEyePosition().subtract(aim).normalize().scale(.05)));
        if (a.kind() != Appearance.Kind.BLOCK) return new Result(new Lock(cell, Direction.DOWN, FormShape.quarter(yaw)), a, new Vec3(cell.getX() + .5, aim.y, cell.getZ() + .5), Reason.SCENERY);
        int k = FormShape.quarter(yaw - a.baseYaw());
        return new Result(new Lock(cell, Direction.DOWN, 0), a.withTurn(FormShape.turned(a.parts(), k), a.turns() + k, 0), Vec3.atBottomCenterOf(cell), Reason.SCENERY);
    }

    /** First solid surface of the world or of a locked disguise, or null; also null when the line starts inside one. MESH when scenery comes first. */
    private BlockHitResult surface(Vec3 from, Vec3 to) {
        BlockHitResult hit = level.clip(new ClipContext(from, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, self));
        double best = hit.getType() == HitResult.Type.MISS ? Double.MAX_VALUE : hit.isInside() ? 0 : from.distanceToSqr(hit.getLocation());
        for (Map.Entry<BlockPos, BlockState> e : filled.entrySet()) {
            VoxelShape s = FormShape.collision(e.getValue(), e.getKey(), CollisionContext.empty());
            if (s.isEmpty()) continue;
            BlockHitResult h = s.move(-e.getKey().getX(), -e.getKey().getY(), -e.getKey().getZ()).clip(from, to, e.getKey());
            if (h == null) continue;
            double q = h.isInside() ? 0 : from.distanceToSqr(h.getLocation());
            if (q < best) { best = q; hit = h; }
        }
        MapService.SolidHit mesh = Services.maps.solidHit(level, from, to);
        if (mesh != null && from.distanceToSqr(mesh.point()) < best) return MESH;
        return best == Double.MAX_VALUE || hit.isInside() ? null : hit;
    }

    private static boolean top(BlockHitResult hit, Vec3 at) { return hit != null && hit.getDirection() == Direction.UP && hit.getLocation().distanceToSqr(at) < 1e-6; }

    /** The top face at aim, reached by rising that far and crossing over. Null when the body has no headroom or something stands in between. */
    private BlockHitResult hop(Vec3 eye, Vec3 aim, double reach, double rise) {
        AABB body = self.getBoundingBox();
        AABB way = body.expandTowards(0, rise, 0).deflate(1e-5);
        for (VoxelShape s : solids(way)) for (AABB b : s.toAabbs()) if (b.intersects(way)) return null;
        if (!Services.maps.solids(level, way).isEmpty()) return null;
        Vec3 up = eye.add(0, rise, 0), d = aim.subtract(up);
        double len = d.length();
        if (len > reach || len < 1e-4) return null;
        BlockHitResult hit = surface(up, up.add(d.scale((len + 0.05) / len)));
        // The middle of the body has to get across as well, not only the look.
        double mid = body.getYsize() / 2;
        return top(hit, aim) && surface(self.position().add(0, rise + mid, 0), aim.add(0, mid, 0)) == null ? hit : null;
    }

    /** A block form with its anchor in this cell, carried from this side. */
    Result put(Appearance look, BlockPos cell, Direction support, boolean bodies) {
        Result r = new Result(new Lock(cell, support, 0), look, Vec3.atBottomCenterOf(cell), null);
        Reason why = room(look.parts(), cell, bodies);
        if (why == null && !carried(look.parts(), cell, support)) why = Reason.NO_SUPPORT;
        return why == null ? r : r.because(why);
    }

    /** Mobs and humanoids: middle of the cell on whatever floor is there. */
    Result stand(Appearance a, BlockPos cell, int turns, boolean bodies) {
        double x = cell.getX() + 0.5, z = cell.getZ() + 0.5;
        AABB feet = new AABB(x - 0.1, cell.getY() + 0.95, z - 0.1, x + 0.1, cell.getY() + 0.96, z + 0.1);
        double down = Shapes.collide(Direction.Axis.Y, feet, solids(feet.expandTowards(0, -1.6, 0)), -1.6);
        Vec3 pos = new Vec3(x, cell.getY() + 0.95 + down, z);
        // Floors sit on sixteenths; the sweep leaves rounding dust.
        double sixteenth = Math.round(pos.y * 16) / 16.0;
        if (Math.abs(sixteenth - pos.y) < 1e-5) pos = new Vec3(x, sixteenth, z);
        Result r = new Result(new Lock(cell, Direction.DOWN, turns), a, pos, null);
        if (down <= -1.6 + 1e-6) return r.because(Reason.NO_SUPPORT);
        EntityDimensions d = FormShape.of(a).free;
        AABB box = d.makeBoundingBox(pos).deflate(1e-5);
        for (VoxelShape s : solids(box)) if (Shapes.joinIsNotEmpty(s, Shapes.create(box), BooleanOp.AND)) return r.because(Reason.OCCUPIED);
        if (!Services.maps.solids(level, box).isEmpty()) return r.because(Reason.SCENERY);
        if (bodies) for (Body b : locked) if (!b.lockedBlock() && b.entity().getBoundingBox().intersects(box)) return r.because(Reason.OCCUPIED);
        return r;
    }

    // ---- hanging pictures ----

    /** Where vanilla would hang a painting of this size that belongs to this cell: bottom centre of the board, in the middle of its thickness. */
    static Vec3 hook(Appearance a, BlockPos cell, Direction facing) {
        Direction r = facing.getCounterClockWise();
        double x = a.pictureW() % 2 == 0 ? 0.5 : 0, y = a.pictureH() % 2 == 0 ? 0.5 : 0;
        return Vec3.atCenterOf(cell).add(facing.getStepX() * -0.46875 + r.getStepX() * x, y - a.pictureH() / 2.0, facing.getStepZ() * -0.46875 + r.getStepZ() * x);
    }

    /** The place on the wall whose board covers the point, nearest to having it in the middle. */
    private Result hang(Appearance a, Vec3 at, Direction face) {
        if (face.getAxis() == Direction.Axis.Y) return Result.no(Reason.NO_SUPPORT);
        BlockPos near = BlockPos.containing(at.add(face.getStepX() * 0.5, 0, face.getStepZ() * 0.5));
        Direction r = face.getCounterClockWise();
        int w = a.pictureW(), h = a.pictureH();
        record Spot(BlockPos cell, double far) {}
        List<Spot> spots = new ArrayList<>();
        for (int i = -w; i <= w; i++) for (int j = -h; j <= h; j++) {
            BlockPos c = near.relative(r, i).above(j);
            Vec3 d = at.subtract(hook(a, c, face));
            double x = d.x * r.getStepX() + d.z * r.getStepZ(), y = d.y - h / 2.0;
            if (Math.abs(x) <= w / 2.0 && Math.abs(y) <= h / 2.0) spots.add(new Spot(c, x * x + y * y));
        }
        spots.sort(java.util.Comparator.comparingDouble(Spot::far));
        Result first = null;
        for (Spot s : spots) {
            Result o = hung(a, s.cell, face);
            if (o.ok()) return o;
            if (first == null) first = o;
        }
        return first == null ? Result.no(Reason.NO_SURFACE) : first;
    }

    /** Vanilla's rule for paintings: free air, wall behind all of it, nothing else hanging there. */
    private Result hung(Appearance a, BlockPos cell, Direction face) {
        Vec3 pos = hook(a, cell, face);
        Result r = new Result(new Lock(cell, face.getOpposite(), face.get2DDataValue()), a, pos, null);
        AABB board = board(a, pos, face), box = board.deflate(1e-4);
        for (VoxelShape s : solids(box)) for (AABB b : s.toAabbs()) if (b.intersects(box)) return r.because(Reason.OCCUPIED);
        if (!Services.maps.solids(level, box).isEmpty()) return r.because(Reason.SCENERY);
        for (Body b : locked) if (b.look().picture() && !b.sunk() && board(b.look(), b.entity().position(), Direction.from2DDataValue(b.lock().turns())).intersects(box)) return r.because(Reason.OCCUPIED);
        if (!level.getEntitiesOfClass(net.minecraft.world.entity.decoration.HangingEntity.class, box).isEmpty()) return r.because(Reason.OCCUPIED);
        for (BlockPos p : BlockPos.betweenClosed(BlockPos.containing(box.minX - face.getStepX() * 0.5, box.minY, box.minZ - face.getStepZ() * 0.5), BlockPos.containing(box.maxX - face.getStepX() * 0.5, box.maxY, box.maxZ - face.getStepZ() * 0.5)))
            if (!Block.canSupportCenter(level, p, face) && !level.getBlockState(p).isSolid()) return r.because(Reason.NO_SUPPORT);
        return r;
    }
    private static AABB board(Appearance a, Vec3 pos, Direction face) {
        double w = a.pictureW() / 2.0, x = face.getAxis() == Direction.Axis.X ? 1 / 32.0 : w, z = face.getAxis() == Direction.Axis.X ? w : 1 / 32.0;
        return new AABB(pos.x - x, pos.y, pos.z - z, pos.x + x, pos.y + a.pictureH(), pos.z + z);
    }

    /** Where the entity of a locked form stands; height NaN when only the floor under it knows. */
    static Vec3 spot(Appearance a, Lock l) {
        if (l.sunk() != null) return l.sunk().feet();
        if (a.picture()) return hook(a, l.cell(), l.support().getOpposite());
        Vec3 c = Vec3.atBottomCenterOf(l.cell());
        return a.kind() == Appearance.Kind.BLOCK ? c : new Vec3(c.x, Double.NaN, c.z);
    }

    /** Turn a locked form a quarter clockwise (1) or back (-1). */
    Result turn(Appearance a, Lock lock, int by) {
        if (lock.sunk() != null) return Sink.turn(level, a, lock, by, locked);
        if (a.picture()) return Result.no(Reason.CANNOT_TURN);
        if (a.kind() != Appearance.Kind.BLOCK) return stand(a, lock.cell(), Math.floorMod(lock.turns() + by, 4), false);
        Appearance look = a.withTurn(FormShape.turned(a.parts(), by), a.turns() + by, 0);
        Direction s = lock.support(), t = s.getAxis() == Direction.Axis.Y ? s : by > 0 ? s.getClockWise() : s.getCounterClockWise();
        Result r = put(look, lock.cell(), s, true);
        if (r.reason != Reason.NO_SUPPORT) return r;
        List<Direction> others = new ArrayList<>(List.of(t));
        for (Direction d : Direction.values()) if (d != s && d != t) others.add(d);
        for (Direction d : others) { Result o = put(look, lock.cell(), d, true); if (o.ok()) return o; }
        return r;
    }

    /** Is this lock still good? People brushing against it do not matter any more. */
    Result still(Body b) {
        if (b.sunk()) return Sink.still(level, b.look(), b.lock());
        if (b.look().picture()) return hung(b.look(), b.lock().cell(), b.lock().support().getOpposite());
        if (b.lockedBlock()) return put(b.look(), b.lock().cell(), b.lock().support(), false);
        Result r = stand(b.look(), b.lock().cell(), b.lock().turns(), false);
        return r.ok() && Math.abs(r.pos.y - b.entity().getY()) > 0.01 ? r.because(Reason.NO_SUPPORT) : r;
    }

    // ---- rules ----

    private Reason room(List<Part> parts, BlockPos cell, boolean bodies) {
        AABB all = null;
        for (Part p : parts) {
            BlockPos c = cell.offset(p.offset());
            if (level.isOutsideBuildHeight(c) || !level.isLoaded(c)) return Reason.OCCUPIED;
            BlockState there = level.getBlockState(c);
            if (!there.isAir() && !there.is(Blocks.WATER) && !there.is(Blocks.LIGHT) || filled.containsKey(c)) return Reason.OCCUPIED;
            AABB b = new AABB(c);
            all = all == null ? b : all.minmax(b);
        }
        if (all != null) for (Part p : parts) if (sunk(p.state(), cell.offset(p.offset()))) return Reason.SCENERY;
        if (!bodies || all == null) return null;
        List<VoxelShape> solid = new ArrayList<>();
        for (Part p : parts) { VoxelShape s = FormShape.collision(p.state(), cell.offset(p.offset()), CollisionContext.empty()); if (!s.isEmpty()) solid.add(s); }
        if (solid.isEmpty()) return null;
        for (Entity e : level.getEntities(self, all.inflate(0.6), e -> e.isAlive() && !e.isSpectator() && (e instanceof LivingEntity || Bodies.of(e) != null))) {
            Body b = Bodies.of(e);
            if (b != null && b.lockedBlock()) continue; // its cells were checked above
            VoxelShape box = Shapes.create(e.getBoundingBox().deflate(1e-4));
            for (VoxelShape s : solid) if (Shapes.joinIsNotEmpty(s, box, BooleanOp.AND)) return Reason.OCCUPIED;
        }
        return null;
    }

    /** The visible block would stick into a mesh. Slight overlaps, such as a skirting board, are fine. */
    private boolean sunk(BlockState s, BlockPos c) {
        List<AABB> near = Services.maps.solids(level, new AABB(c));
        if (near.isEmpty()) return false;
        for (AABB b : FormShape.outline(s).toAabbs()) { AABB in = b.move(c).deflate(Math.min(.125, b.getXsize() / 4), Math.min(.125, b.getYsize() / 4), Math.min(.125, b.getZsize() / 4)); for (AABB m : near) if (m.intersects(in)) return true; }
        return false;
    }

    private BlockState carrier(BlockPos p) {
        BlockState s = filled.get(p);
        return s == null ? null : carriers == null || carriers.contains(owner.get(p)) ? s : Blocks.AIR.defaultBlockState();
    }

    private boolean carried(List<Part> parts, BlockPos cell, Direction support) {
        Map<BlockPos, BlockState> own = new HashMap<>();
        for (Part p : parts) own.put(cell.offset(p.offset()), p.state());
        Overlay world = new Overlay(level, p -> { BlockState s = own.get(p); return s != null ? s : carrier(p); });
        boolean touch = false;
        for (BlockPos p : own.keySet()) {
            BlockPos n = p.relative(support);
            if (!own.containsKey(n) && !world.getBlockState(n).getCollisionShape(level, n).isEmpty()) { touch = true; break; }
        }
        if (soil(parts)) {
            // Plants need a firm floor or their own soil; a flower on a kitchen floor is the hider's risk, not an error.
            BlockPos n = cell.below();
            return support == Direction.DOWN && (survives(parts, cell, world) || world.getBlockState(n).isFaceSturdy(world, n, Direction.UP, SupportType.CENTER));
        }
        Set<Direction> needs = needs(parts);
        if (needs != ANY && !needs.isEmpty() && !needs.contains(support)) return false;
        // Hanging signs, vines and the like know supports without a solid shape; everything else has to touch something.
        return survives(parts, cell, world) && (touch || needs != ANY);
    }

    private static boolean survives(List<Part> parts, BlockPos cell, Overlay world) {
        for (Part p : parts) if (!p.state().canSurvive(world, cell.offset(p.offset()))) return false;
        return true;
    }

    private static boolean soil(List<Part> parts) {
        Block b = parts.getFirst().state().getBlock();
        return b instanceof BushBlock || b instanceof SugarCaneBlock || b instanceof CactusBlock || b instanceof BambooStalkBlock || b instanceof BambooSaplingBlock
                || b instanceof ChorusPlantBlock || b instanceof ChorusFlowerBlock || b instanceof BigDripleafBlock || b instanceof BigDripleafStemBlock;
    }

    /**
     * Which sides can carry the object, found by asking vanilla's rule about an empty world with one solid side. ANY = needs nothing (a plain
     * cube). Empty but not ANY = something the probe does not understand, then only the real surroundings decide.
     */
    private Set<Direction> needs(List<Part> parts) {
        if (parts.size() > 1) return probe(parts);
        Set<Direction> s = NEEDS.get(parts.getFirst().state());
        if (s == null) NEEDS.put(parts.getFirst().state(), s = probe(parts));
        return s;
    }

    private Set<Direction> probe(List<Part> parts) {
        BlockPos at = self.blockPosition();
        Map<BlockPos, BlockState> own = new HashMap<>();
        for (Part p : parts) own.put(at.offset(p.offset()), p.state());
        BlockState air = Blocks.AIR.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
        if (survives(parts, at, new Overlay(level, p -> own.getOrDefault(p, air)))) return ANY;
        EnumSet<Direction> out = EnumSet.noneOf(Direction.class);
        for (Direction d : Direction.values()) {
            Set<BlockPos> side = new HashSet<>();
            for (BlockPos p : own.keySet()) side.add(p.relative(d));
            if (survives(parts, at, new Overlay(level, p -> { BlockState s = own.get(p); return s != null ? s : side.contains(p) ? stone : air; }))) out.add(d);
        }
        return out;
    }

    // ---- free space ----

    /** Solid shapes near a box: the world, and the locked disguises that may carry us. */
    private List<VoxelShape> solids(AABB box) {
        List<VoxelShape> l = new ArrayList<>();
        for (VoxelShape s : level.getBlockCollisions(self, box)) l.add(s);
        for (Body b : locked) if (b.lockedBlock() && (carriers == null || carriers.contains(b.id()))) Bodies.collect(b.look(), b.lock().cell(), box, CollisionContext.empty(), l);
        return l;
    }

    /**
     * Nearest free position for a body of this size around a point, moving sideways at most shift and never through anything. Null when it does
     * not fit. The exact point is preferred, so a form that fits is never moved.
     */
    public Vec3 settle(EntityDimensions d, Vec3 at, double shift) {
        List<AABB> solid = new ArrayList<>();
        AABB room = d.makeBoundingBox(at).inflate(shift, 0, shift);
        for (VoxelShape s : solids(room)) solid.addAll(s.toAabbs());
        solid.addAll(Services.maps.solids(level, room));
        if (free(solid, d, at)) return at;
        Vec3 best = null;
        double dist = Double.MAX_VALUE;
        // Candidate offsets are the ones that just clear an obstacle, so a wide form ends up flush against it.
        List<Double> xs = new ArrayList<>(List.of(0.0)), zs = new ArrayList<>(List.of(0.0));
        double h = d.width() / 2.0 + 1e-4;
        for (AABB b : solid) { add(xs, b.minX - h - at.x, shift); add(xs, b.maxX + h - at.x, shift); add(zs, b.minZ - h - at.z, shift); add(zs, b.maxZ + h - at.z, shift); }
        for (double x : xs) for (double z : zs) {
            double q = x * x + z * z;
            if (q >= dist || q > shift * shift) continue;
            Vec3 p = at.add(x, 0, z);
            if (free(solid, d, p) && clear(solid, at.add(0, d.height() / 2, 0), p.add(0, d.height() / 2, 0))) { best = p; dist = q; }
        }
        return best;
    }

    /** Nothing solid on this line, its start included. */
    boolean open(Vec3 from, Vec3 to) {
        List<AABB> all = new ArrayList<>();
        for (VoxelShape s : solids(new AABB(from, to).inflate(0.01))) all.addAll(s.toAabbs());
        all.addAll(Services.maps.solids(level, new AABB(from, to).inflate(0.01)));
        return Trace.enter(all, from, to) > 1;
    }

    private static void add(List<Double> l, double v, double shift) { if (Math.abs(v) <= shift && !l.contains(v)) l.add(v); }
    private static boolean free(List<AABB> solid, EntityDimensions d, Vec3 at) {
        AABB box = d.makeBoundingBox(at).deflate(1e-5);
        for (AABB b : solid) if (b.intersects(box)) return false;
        return true;
    }
    /** The middle may start inside an obstacle's edge (a button's box reaches into its wall), but must not cross a whole one. */
    private static boolean clear(List<AABB> solid, Vec3 from, Vec3 to) {
        for (AABB b : solid) if (!b.contains(from) && Trace.enter(b, from, to) <= 1) return false;
        return true;
    }

    /** Where a locked form's body goes when it lets go: under the visible shape. Null when even that has no room. */
    public Vec3 release(Appearance a, Lock lock) {
        FormShape s = FormShape.of(a);
        if (lock.sunk() != null) return Sink.out(this, a, lock, s.free);
        if (a.picture()) {
            Direction f = lock.support().getOpposite();
            return settle(s.free, self.position().add(f.getStepX() * (s.free.width() / 2 + 0.01), 0, f.getStepZ() * (s.free.width() / 2 + 0.01)), 0.6);
        }
        if (!s.isBlock()) return self.position();
        Vec3 at = Vec3.atBottomCenterOf(lock.cell()).subtract(s.rest);
        Vec3 r = settle(s.free, at, 0.6);
        return r != null ? r : settle(s.free, at, 1.1);
    }
}
