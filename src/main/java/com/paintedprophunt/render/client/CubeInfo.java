package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.render.FaceGeo;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.core.Direction;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Faces of one model cube with a canvas direction and a name, attached to every ModelPart.Cube when it is made (vanilla keeps its polygons
 * private and Sodium draws cubes its own way, so neither is asked). Named "layer/part/path/index" by EntityModelSet.bakeLayer.
 */
public final class CubeInfo {
    public interface Holder { CubeInfo pph$info(); }
    /** p: corners a, b, c, d in blocks; uv: the same corners on the texture, 0..1. w, h in paint pixels. grown: how far the cube was inflated, in blocks. */
    public record Face(Direction dir, Vector3f[] p, float[] uv, Vector3f normal, int w, int h) {}
    public final List<Face> faces;
    /** All six faces with volume between them, so nobody can look at an inner side unless a face has holes. */
    public final boolean closed, flat;
    public final Vector3f center;
    public String name;
    /** Scratch of the capture that is running: how many different places this cube has been drawn at. */
    int stamp, uses;

    public CubeInfo(int u, int v, float x, float y, float z, float dx, float dy, float dz, float gx, float gy, float gz, boolean mirror, float tw, float th, Set<Direction> dirs) {
        float x0 = (x - gx) / 16, y0 = (y - gy) / 16, z0 = (z - gz) / 16, x1 = (x + dx + gx) / 16, y1 = (y + dy + gy) / 16, z1 = (z + dz + gz) / 16;
        center = new Vector3f(x0 + x1, y0 + y1, z0 + z1).mul(.5f);
        if (mirror) { float t = x0; x0 = x1; x1 = t; }
        Vector3f[] c = {new Vector3f(x0, y0, z0), new Vector3f(x1, y0, z0), new Vector3f(x1, y1, z0), new Vector3f(x0, y1, z0),
                new Vector3f(x0, y0, z1), new Vector3f(x1, y0, z1), new Vector3f(x1, y1, z1), new Vector3f(x0, y1, z1)};
        float u1 = u + dz, u2 = u1 + dx, u3 = u2 + dx, u4 = u2 + dz, u5 = u4 + dx, v1 = v + dz, v2 = v1 + dy;
        List<Face> out = new ArrayList<>(6);
        // vertex order and texture rectangle exactly as in ModelPart.Cube
        for (Direction d : new Direction[]{Direction.DOWN, Direction.UP, Direction.WEST, Direction.NORTH, Direction.EAST, Direction.SOUTH}) {
            if (!dirs.contains(d)) continue;
            switch (d) {
                case DOWN -> add(out, d, c, 5, 4, 0, 1, u1, v, u2, v1, dx, dz, mirror, tw, th);
                case UP -> add(out, d, c, 2, 3, 7, 6, u2, v1, u3, v, dx, dz, mirror, tw, th);
                case WEST -> add(out, d, c, 0, 4, 7, 3, u, v1, u1, v2, dz, dy, mirror, tw, th);
                case NORTH -> add(out, d, c, 1, 0, 3, 2, u1, v1, u2, v2, dx, dy, mirror, tw, th);
                case EAST -> add(out, d, c, 5, 1, 2, 6, u2, v1, u4, v2, dz, dy, mirror, tw, th);
                case SOUTH -> add(out, d, c, 4, 5, 6, 7, u4, v1, u5, v2, dx, dy, mirror, tw, th);
            }
        }
        faces = List.copyOf(out);
        flat = dx * dy * dz == 0; closed = !flat && out.size() == 6;
        name = "cube/" + Math.round(x * 16) + "," + Math.round(y * 16) + "," + Math.round(z * 16) + "," + u + "," + v;
    }

    private static void add(List<Face> out, Direction dir, Vector3f[] c, int i0, int i1, int i2, int i3, float u0, float v0, float u1, float v1, float wide, float high, boolean mirror, float tw, float th) {
        if (wide <= 0 || high <= 0) return;
        // plain: vertex 1 carries the texture's top left. Mirrored cubes would show the canvas mirrored, so there it starts at vertex 0 and runs the other way.
        int[] o = mirror ? new int[]{i0, i3, i2, i1} : new int[]{i1, i2, i3, i0};
        float ul = (mirror ? u1 : u0) / tw, ur = (mirror ? u0 : u1) / tw, vt = v0 / th, vb = v1 / th;
        Vector3f n = dir.step(); if (mirror) n.mul(-1, 1, 1);
        out.add(new Face(dir, new Vector3f[]{c[o[0]], c[o[1]], c[o[2]], c[o[3]]}, new float[]{ul, vt, ul, vb, ur, vb, ur, vt}, n, FaceGeo.side(wide / 16, wide), FaceGeo.side(high / 16, high)));
    }

    public static CubeInfo of(ModelPart.Cube c) { return ((Holder) c).pph$info(); }

    public static void nameLayer(String layer, ModelPart root) {
        String l = layer.replace("minecraft:", "").replace("#main", "").replace("player_slim", "player");
        root.visit(new PoseStack(), (pose, path, index, cube) -> of(cube).name = l + path + "/" + index);
    }
}
