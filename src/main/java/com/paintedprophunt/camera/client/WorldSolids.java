package com.paintedprophunt.camera.client;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.camera.Boom;
import com.paintedprophunt.client.ClientState;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What stops a camera: everything a body collides with, invisible limits and scenery meshes included, and locked block disguises. */
final class WorldSolids implements Boom.Solids {
    private record Disguise(UUID id, AABB box) {}
    private final List<Disguise> locked = new ArrayList<>();
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    ClientLevel level;
    /** The body the camera belongs to. */
    UUID own;

    /** Once per tick. */
    void refresh(ClientLevel l) {
        level = l;
        locked.clear();
        for (BodyView v : ClientState.bodies.values()) {
            // Not mobs and humanoids: a real cow does not stop a camera, so a painted one that did would give itself away.
            if (!v.alive() || v.lock().isEmpty() || v.appearance().kind() != Appearance.Kind.BLOCK) continue;
            for (Appearance.Part p : v.appearance().parts()) {
                BlockPos c = v.lock().get().cell().offset(p.offset());
                for (AABB b : p.state().getCollisionShape(l, c, CollisionContext.empty()).toAabbs()) locked.add(new Disguise(v.id(), b.move(c)));
            }
        }
    }

    @Override public void collect(double x0, double y0, double z0, double x1, double y1, double z1, Boom.Boxes out) {
        // Fences and walls reach half a block above their own cell.
        for (int x = Mth.floor(x0), xe = Mth.floor(x1); x <= xe; x++) for (int z = Mth.floor(z0), ze = Mth.floor(z1); z <= ze; z++) for (int y = Mth.floor(y0 - 0.5), ye = Mth.floor(y1); y <= ye; y++) {
            BlockState s = level.getBlockState(at.set(x, y, z));
            if (s.isAir()) continue;
            VoxelShape shape = s.getCollisionShape(level, at, CollisionContext.empty());
            if (shape == Shapes.block()) { out.add(x, y, z, x + 1, y + 1, z + 1); continue; }
            if (shape.isEmpty()) continue;
            int bx = x, by = y, bz = z;
            shape.forAllBoxes((a, b, c, d, e, f) -> out.add(bx + a, by + b, bz + c, bx + d, by + e, bz + f));
        }
        for (AABB b : Services.maps.solids(level, new AABB(x0, y0, z0, x1, y1, z1))) out.add(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        for (int i = 0; i < locked.size(); i++) {
            Disguise d = locked.get(i);
            if (!d.id.equals(own) && d.box.intersects(x0, y0, z0, x1, y1, z1)) out.add(d.box.minX, d.box.minY, d.box.minZ, d.box.maxX, d.box.maxY, d.box.maxZ);
        }
    }
}
