package com.paintedprophunt.api;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;
import java.util.Map;

/** Arena catalogue, isolated arena instance, desk world, world rules. Implemented by the map module. */
public interface MapService {
    record Spot(Vec3 pos, float yaw) {}
    /** Catalogue entry. problem is null for a playable map, otherwise a sentence for the host. preview is PNG bytes or empty. */
    record Info(String id, String name, String description, int minPlayers, int maxPlayers, byte[] preview, String problem) {}
    /** A placed arena in absolute coordinates. */
    record Arena(Info info, ServerLevel level, AABB play, AABB spectate, List<Spot> hiders, List<Spot> seekers, List<Spot> conversions, Spot safe, AABB waiting) {}
    /** Named markers of the desk world: spawn, panel, practice, trial_taunts, map_display, settings_board, exhibit_0..n, ... */
    record Desk(ServerLevel level, Spot spawn, AABB bounds, Map<String, Spot> markers) {}

    default List<Info> catalogue() { return List.of(); }
    default Info info(String id) { return catalogue().stream().filter(i -> i.id().equals(id)).findFirst().orElse(null); }
    /** Lobby only. Returns the problems found, empty = fine. */
    default List<String> reload() { return List.of(); }
    /** Builds a fresh isolated instance; done is called on the server thread with the arena, or null and a reason. Never blocks for long. */
    default void prepare(String id, java.util.function.BiConsumer<Arena, String> done) { done.accept(null, "no map module"); }
    default Arena arena() { return null; }
    default void openDoors() {}
    /** Clears the instance and everything spawned in it. Idempotent. */
    default void discard() {}
    /** Null when it cannot be built. Finishes a build that is under way at once, so ask deskSettled() first while people play. */
    default Desk desk() { return null; }
    /** Starts building the desk a little per tick. True once desk() answers without work, also when the build failed. */
    default boolean deskSettled() { return true; }
    /** Desk or arena dimension. All world rules, input changes and rendering are scoped to these. Works on both sides. */
    default boolean isGameLevel(Level l) { return false; }
    /** Block belongs to the authored build and may be copied by a hider (also in the desk practice area). */
    default boolean copyable(ServerLevel l, BlockPos p) { return true; }
    default void sync(ServerPlayer p) {}
    /** The world was made with the "Painted Prop Hunt" preset: a session opens by itself. */
    default boolean isPresetWorld(net.minecraft.server.MinecraftServer s) { return false; }

    /**
     * A picture on a wall a hider can sink into. corner: lower left corner of the visible surface as seen by somebody looking at it, on the
     * picture plane. facing: out of the wall, horizontal. w and h in blocks. texture: 16 texels per block, texel (0,0) is the upper left.
     */
    record Canvas(String id, Vec3 corner, net.minecraft.core.Direction facing, double w, double h, net.minecraft.resources.ResourceLocation texture) {
        /** Unit vector to the right along the picture for a viewer. */
        public Vec3 right() { var d = facing.getCounterClockWise(); return new Vec3(d.getStepX(), 0, d.getStepZ()); }
    }
    /** Pictures of the level this is asked about. Both sides, empty outside of a match. */
    default List<Canvas> canvases(Level l) { return List.of(); }
    /** Boxes no seeker's body may enter while hunting (roped off areas). Hiders and spectators walk through. Both sides. */
    default List<AABB> ropes(Level l) { return List.of(); }
    /** Collision boxes of scenery meshes that touch the box. They stop bodies, bullets, cameras and sight like a full block. Both sides, cheap to call often. */
    default List<AABB> solids(Level l, AABB box) { return List.of(); }
    /** side is null when the line starts inside. fraction runs from 0 at the start to 1 at the end. */
    record SolidHit(Vec3 point, net.minecraft.core.Direction side, double fraction, AABB box) {}
    /** First of those boxes on the way, or null. The one test for bullets, aim, reach and sight. */
    default SolidHit solidHit(Level l, Vec3 from, Vec3 to) { return solidHit(l, from, to, 0); }
    /** The same with every box made smaller by shrink on each side, for judging somebody who may see a little more than we do. */
    default SolidHit solidHit(Level l, Vec3 from, Vec3 to, double shrink) { return null; }
}
