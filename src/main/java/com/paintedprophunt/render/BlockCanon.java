package com.paintedprophunt.render;

import net.minecraft.core.Direction;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.level.block.state.properties.SlabType;
import org.joml.Vector3f;

/**
 * Takes the geometry of any state of a block into one canonical pose, so that a face has the same name and the same canvas direction in every
 * state that is merely turned, tipped or shifted. The canonical pose looks north, stands on the floor, has its axis upright and its slab,
 * stair or trapdoor in the lower half. A rotation in whole quarter turns about the block centre, then a shift along y or z.
 *
 * Order: undo the quarter turns made since the copy (for blocks like planks whose state does not show them), then undo what the state says.
 * Connections (fence arms, vines) are left where they are, so an arm keeps its paint while others come and go.
 */
public final class BlockCanon {
    /** Row-major rotation; entries are -1, 0, 1. */
    private final int[] m;
    private float dy, dz, top = -1;

    private BlockCanon(int[] m) { this.m = m; }
    private static BlockCanon identity() { return new BlockCanon(new int[]{1, 0, 0, 0, 1, 0, 0, 0, 1}); }

    /** Quarter turns clockwise seen from above: north to east. */
    private BlockCanon y(int quarters) { for (int i = 0; i < (quarters & 3); i++) then(0, 0, -1, 0, 1, 0, 1, 0, 0); return this; }
    /** Blockstate "x" quarter turns: up to north. */
    private BlockCanon x(int quarters) { for (int i = 0; i < (quarters & 3); i++) then(1, 0, 0, 0, 0, 1, 0, -1, 0); return this; }
    private void then(int... r) {
        int[] o = m.clone();
        for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) m[i * 3 + j] = r[i * 3] * o[j] + r[i * 3 + 1] * o[3 + j] + r[i * 3 + 2] * o[6 + j];
    }

    /** Position in block space, 0..1 per block. */
    public Vector3f point(Vector3f p) {
        float x = p.x - .5f, y = p.y - .5f, z = p.z - .5f;
        return p.set(m[0] * x + m[1] * y + m[2] * z + .5f, m[3] * x + m[4] * y + m[5] * z + .5f + dy, m[6] * x + m[7] * y + m[8] * z + .5f + dz);
    }
    /** Offset of another part of the same object, without the shift. */
    public String offset(Vec3i o) {
        return (m[0] * o.getX() + m[1] * o.getY() + m[2] * o.getZ()) + "," + (m[3] * o.getX() + m[4] * o.getY() + m[5] * o.getZ()) + "," + (m[6] * o.getX() + m[7] * o.getY() + m[8] * o.getZ());
    }

    private static int toNorth(Direction horizontal) { return Math.floorMod(2 - horizontal.get2DDataValue(), 4); }

    public static BlockCanon of(BlockState s, int turns) {
        BlockCanon c = identity().y(-turns);
        if ((turns & 3) != 0) s = s.rotate(switch (turns & 3) { case 1 -> Rotation.COUNTERCLOCKWISE_90; case 2 -> Rotation.CLOCKWISE_180; default -> Rotation.CLOCKWISE_90; });
        if (s.hasProperty(BlockStateProperties.HORIZONTAL_FACING)) {
            c.y(toNorth(s.getValue(BlockStateProperties.HORIZONTAL_FACING)));
            if (s.hasProperty(BlockStateProperties.ATTACH_FACE)) {
                AttachFace f = s.getValue(BlockStateProperties.ATTACH_FACE);
                if (f == AttachFace.WALL) c.x(3); else if (f == AttachFace.CEILING) c.y(2).x(2);
            }
        } else if (s.hasProperty(BlockStateProperties.FACING)) {
            Direction f = s.getValue(BlockStateProperties.FACING);
            if (f == Direction.UP) c.x(1); else if (f == Direction.DOWN) c.x(3); else c.y(toNorth(f));
        } else if (s.hasProperty(BlockStateProperties.FACING_HOPPER)) {
            Direction f = s.getValue(BlockStateProperties.FACING_HOPPER);
            if (f != Direction.DOWN) c.y(toNorth(f));
        } else if (s.hasProperty(BlockStateProperties.AXIS)) {
            Direction.Axis a = s.getValue(BlockStateProperties.AXIS);
            if (a == Direction.Axis.Z) c.x(3); else if (a == Direction.Axis.X) c.y(3).x(3);
        } else if (s.hasProperty(BlockStateProperties.HORIZONTAL_AXIS)) {
            if (s.getValue(BlockStateProperties.HORIZONTAL_AXIS) == Direction.Axis.Z) c.y(1);
        }
        if (s.hasProperty(BlockStateProperties.RAIL_SHAPE)) c.y(-rail(s.getValue(BlockStateProperties.RAIL_SHAPE)));
        else if (s.hasProperty(BlockStateProperties.RAIL_SHAPE_STRAIGHT)) c.y(-rail(s.getValue(BlockStateProperties.RAIL_SHAPE_STRAIGHT)));
        if (s.hasProperty(BlockStateProperties.DOOR_HINGE) && s.getValue(BlockStateProperties.OPEN)) {
            c.y(s.getValue(BlockStateProperties.DOOR_HINGE) == DoorHingeSide.LEFT ? 1 : 3); c.dz = 13 / 16f; // swung shut again
        }
        if (s.hasProperty(BlockStateProperties.HALF) && s.hasProperty(BlockStateProperties.OPEN)) { // trapdoor laid down on the floor
            if (s.getValue(BlockStateProperties.OPEN)) { c.x(1); c.dy = -13 / 16f; }
            else if (s.getValue(BlockStateProperties.HALF) == Half.TOP) c.dy = -13 / 16f;
        } else if (s.hasProperty(BlockStateProperties.STAIRS_SHAPE) && s.getValue(BlockStateProperties.HALF) == Half.TOP) c.y(2).x(2);
        if (s.hasProperty(BlockStateProperties.SLAB_TYPE) && s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.TOP) c.dy = -.5f;
        else if (s.hasProperty(BlockStateProperties.SLAB_TYPE) && s.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) c.top = .5f;
        else if (s.hasProperty(BlockStateProperties.LAYERS)) c.top = .125f;
        else if (s.getBlock() instanceof BasePressurePlateBlock) c.top = 1 / 16f;
        if (s.hasProperty(BlockStateProperties.IN_WALL) && s.getValue(BlockStateProperties.IN_WALL)) c.dy = 3 / 16f; // fence gate lowered between walls
        if (s.getBlock() instanceof LanternBlock && s.getValue(BlockStateProperties.HANGING)) c.dy = -1 / 16f;
        return c;
    }
    private static int rail(RailShape r) {
        return switch (r) { case NORTH_SOUTH, ASCENDING_NORTH, SOUTH_EAST -> 0; case EAST_WEST, ASCENDING_EAST, SOUTH_WEST -> 1; case ASCENDING_SOUTH, NORTH_WEST -> 2; case ASCENDING_WEST, NORTH_EAST -> 3; };
    }

    /** Snow layers, double slabs and pressed plates only differ in height: their top is still the same top. */
    public void level(Vector3f[] quad, Vector3f normal) { if (top >= 0 && normal.y > .99f) for (Vector3f v : quad) v.y = top; }
}
