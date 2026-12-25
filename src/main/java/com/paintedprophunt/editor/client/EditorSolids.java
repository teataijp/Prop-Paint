package com.paintedprophunt.editor.client;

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

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** What the editor's camera cannot enter: everything a body collides with, invisible limits and scenery meshes included, and other locked block disguises. */
final class EditorSolids implements Boom.Solids {
    private final List<AABB> locked = new ArrayList<>();
    private final BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
    private ClientLevel level;

    /** Before the camera moves, once per tick. target: the body being painted, never in its own way. */
    void refresh(ClientLevel l, UUID target) {
        level = l; locked.clear();
        for (BodyView v : ClientState.bodies.values()) {
            // A real cow stops no camera, so a painted one must not either.
            if (!v.alive() || v.id().equals(target) || v.lock().isEmpty() || v.appearance().kind() != Appearance.Kind.BLOCK) continue;
            for (Appearance.Part p : v.appearance().parts()) {
                BlockPos c = v.lock().get().cell().offset(p.offset());
                for (AABB b : p.state().getCollisionShape(l, c, CollisionContext.empty()).toAabbs()) locked.add(b.move(c));
            }
        }
    }

    @Override public void collect(double x0, double y0, double z0, double x1, double y1, double z1, Boom.Boxes out) {
        if (level == null) return;
        // Fences and walls reach half a block above their own cell.
        for (int x = Mth.floor(x0), xe = Mth.floor(x1); x <= xe; x++) for (int z = Mth.floor(z0), ze = Mth.floor(z1); z <= ze; z++) for (int y = Mth.floor(y0 - .5), ye = Mth.floor(y1); y <= ye; y++) {
            BlockState s = level.getBlockState(at.set(x, y, z));
            if (s.isAir()) continue;
            int bx = x, by = y, bz = z;
            s.getCollisionShape(level, at, CollisionContext.empty()).forAllBoxes((a, b, c, d, e, f) -> out.add(bx + a, by + b, bz + c, bx + d, by + e, bz + f));
        }
        for (AABB b : Services.maps.solids(level, new AABB(x0, y0, z0, x1, y1, z1))) out.add(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        for (AABB b : locked) if (b.intersects(x0, y0, z0, x1, y1, z1)) out.add(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
    }
}
