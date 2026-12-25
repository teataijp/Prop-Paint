package com.paintedprophunt.scenery;

import com.paintedprophunt.api.MapService.Canvas;
import com.paintedprophunt.api.MapService.SolidHit;
import com.paintedprophunt.core.Phase;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.io.IOException;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Boxes, motions, mesh files and the network form of scenery, without the game. */
public class SceneryTest {
    public static void main(String[] a) throws Exception { solids(); bake(); ring(); sway(); files(); wire(); speed(); }

    static List<AABB> scatter(Random r, int n) { List<AABB> l = new ArrayList<>(); for (int i = 0; i < n; i++) { double x = r.nextDouble() * 60 - 30, y = r.nextDouble() * 20 + 70, z = r.nextDouble() * 60 - 30; l.add(new AABB(x, y, z, x + .05 + r.nextDouble() * (i % 9 == 0 ? 14 : 2), y + .05 + r.nextDouble() * 3, z + .05 + r.nextDouble() * 2)); } return l; }

    static void solids() {
        Random r = new Random(5); List<AABB> all = scatter(r, 400); Solids s = new Solids(all); int hits = 0;
        for (int i = 0; i < 4000; i++) {
            double x = r.nextDouble() * 70 - 35, y = r.nextDouble() * 24 + 68, z = r.nextDouble() * 70 - 35; AABB q = new AABB(x, y, z, x + r.nextDouble() * 6, y + r.nextDouble() * 6, z + r.nextDouble() * 6);
            List<AABB> got = s.in(q); check(got.size() == all.stream().filter(q::intersects).count() && got.stream().distinct().count() == got.size() && got.stream().allMatch(q::intersects), "every box once");
            Vec3 from = new Vec3(x, y, z), to = i % 7 == 0 ? from.add(0, -9, 0) : new Vec3(r.nextDouble() * 80 - 40, r.nextDouble() * 24 + 68, r.nextDouble() * 80 - 40); double best = 2, shrink = i % 5 == 0 ? .1 : 0;
            for (AABB b : all) { AABB k = b.deflate(shrink); if (k.minX > k.maxX || k.minY > k.maxY || k.minZ > k.maxZ || b.getXsize() < shrink * 2 || b.getYsize() < shrink * 2 || b.getZsize() < shrink * 2) continue; if (k.contains(from)) best = 0; else { Vec3 p = k.clip(from, to).orElse(null); if (p != null) best = Math.min(best, p.distanceTo(from) / to.distanceTo(from)); } }
            SolidHit h = s.clip(from, to, shrink); if (h == null) { check(best > 1, "missed a box at " + best + " in line " + i); continue; }
            hits++; check(Math.abs(h.fraction() - best) < 1e-6, "nearest box " + h.fraction() + " / " + best); check(best == 0 || h.side() != null && to.subtract(from).dot(Vec3.atLowerCornerOf(h.side().getNormal())) < 0, "the side looks back");
        }
        check(hits > 1000, "hits " + hits); check(Solids.NONE.in(new AABB(0, 0, 0, 9, 9, 9)).isEmpty() && Solids.NONE.clip(Vec3.ZERO, new Vec3(9, 9, 9), 0) == null, "empty");
    }

    static Decor.Piece piece(float yaw, float pitch, float scale, Sway s) { return new Decor.Piece("t/m", new Vec3(100, 70, -40), yaw, pitch, scale, s, true); }
    static boolean in(List<AABB> l, Vec3 p) { return l.stream().anyMatch(b -> b.contains(p)); }

    /** Points of the turned mesh lie in the world boxes, points well outside do not. */
    static void bake() {
        Random r = new Random(3); AABB box = new AABB(-1.5, 0, -.25, 1.5, 2, .25);
        for (float yaw : new float[]{0, 90, 180, 270, -90, 30, 45, 200}) for (float pitch : new float[]{0, 25}) for (float scale : new float[]{1, 2}) {
            Decor.Piece p = piece(yaw, pitch, scale, Sway.NONE); List<AABB> out = new ArrayList<>(); Bake.place(p, List.of(box), out); Matrix4f m = p.pose(Vec3.ZERO, 0);
            boolean square = pitch == 0 && yaw % 90 == 0; check(!square || out.size() == 1 && Math.abs(out.getFirst().getXsize() * out.getFirst().getYsize() * out.getFirst().getZsize() - 3 * scale * scale * scale) < 1e-6, "quarter turns are exact"); check(out.size() < 400, "few boxes " + out.size());
            for (int i = 0; i < 500; i++) {
                double k = square ? .999 : .9; Vector3f v = m.transformPosition(new Vector3f((float) ((r.nextDouble() * 3 - 1.5) * k), (float) (1 + (r.nextDouble() * 2 - 1) * k), (float) ((r.nextDouble() * .5 - .25) * k))); check(in(out, new Vec3(v.x, v.y, v.z)) || !square && in(out.stream().map(b -> b.inflate(.12 * scale)).toList(), new Vec3(v.x, v.y, v.z)), "inside " + yaw + " " + pitch);
                v = m.transformPosition(new Vector3f((float) (r.nextDouble() * 3 - 1.5), (float) (r.nextDouble() * 2), (r.nextBoolean() ? 1 : -1) * (.25f + .5f / scale))); check(!in(out, new Vec3(v.x, v.y, v.z)), "outside " + yaw + " " + pitch);
            }
        }
    }

    /** A turning body fills everything it passes and leaves the middle of a ring free. */
    static void ring() {
        Sway orbit = new Sway(Sway.Type.ORBIT, Sway.Axis.Y, 30, 0, 0, 4, 0, 4, 0, 0, 0), spin = new Sway(Sway.Type.SPIN, Sway.Axis.Y, 30, 0, 0, 4, 0, 0, 2, 0, 1);
        for (Sway s : new Sway[]{orbit, spin}) for (float yaw : new float[]{0, 70}) {
            Decor.Piece p = piece(yaw, 0, 1, s); AABB box = new AABB(-.5, 0, -.5, .5, 1, .5); List<AABB> out = new ArrayList<>(); Bake.place(p, List.of(box), out);
            for (double t = 0; t < 12; t += .1) { Vector3f v = p.pose(Vec3.ZERO, t).transformPosition(new Vector3f(.3f, .5f, .3f)); check(in(out.stream().map(b -> b.inflate(.13)).toList(), new Vec3(v.x, v.y, v.z)), "passes only its own ring at " + t); }
            Vec3 mid = s == orbit ? p.pos() : p.pos().add(new Vec3(2, 0, 1).yRot((float) -Math.toRadians(yaw))); check(!in(out, mid.add(0, .5, 0)) && !in(out, mid.add(1, .5, 0)), "the middle is free"); check(Bake.moving(p) == null, "allowed");
        }
        check(Bake.moving(piece(0, 0, 1, new Sway(Sway.Type.SWING, Sway.Axis.Z, 0, 10, 0, 4, 0, 0, 0, 0, 0))) != null, "swinging bodies are refused"); check(Bake.moving(piece(0, 10, 1, orbit)) != null, "tilted ones too");
    }

    static void sway() {
        Vector3f front = new Decor.Piece("a/b", Vec3.ZERO, 90, 0, 1, Sway.NONE, true).pose(Vec3.ZERO, 0).transformPosition(new Vector3f(0, 0, 1)); check(front.distance(-1, 0, 0) < 1e-5, "yaw 90 looks west");
        front = new Decor.Piece("a/b", Vec3.ZERO, 0, 90, 1, Sway.NONE, true).pose(Vec3.ZERO, 0).transformPosition(new Vector3f(0, 0, 1)); check(front.distance(0, -1, 0) < 1e-5, "pitch 90 looks down");
        Sway s = new Sway(Sway.Type.SPIN, Sway.Axis.Y, 90, 0, 0, 4, 0, 0, 0, 0, 0); check(s.apply(new Matrix4f(), 1).transformPosition(new Vector3f(0, 0, 1)).distance(-1, 0, 0) < 1e-5, "spins like yaw grows"); check(s.apply(new Matrix4f(), 4e6 + 1).transformPosition(new Vector3f(0, 0, 1)).distance(-1, 0, 0) < 1e-3, "also after a month");
        Sway b = new Sway(Sway.Type.BOB, Sway.Axis.Y, 0, 0, .5f, 4, .25f, 0, 0, 0, 0); check(Math.abs(b.apply(new Matrix4f(), 0).transformPosition(new Vector3f()).y - .5) < 1e-5, "phase is a quarter of a cycle");
        Sway w = new Sway(Sway.Type.SWING, Sway.Axis.Z, 0, 20, 0, 4, 0, 0, 0, 2, 0); Vector3f v = w.apply(new Matrix4f(), 1).transformPosition(new Vector3f(0, 1, 0)); check(Math.abs(v.x + Math.sin(Math.toRadians(20))) < 1e-5 && v.y > 1, "swings about its pivot, clockwise from the front " + v);
    }

    static String mesh(String group, String rest) { return "{\"groups\":[{" + group + "}]" + rest + "}"; }
    static void files() throws IOException {
        StringBuilder q = new StringBuilder("\"vertices\":["); for (int i = 0; i < 4; i++) q.append(i > 0 ? "," : "").append(i == 0 || i == 3 ? 1 : 0).append(',').append(i < 2 ? 1 : 0).append(",0,0.5,0.5,0,0,1"); String quad = q.append("]").toString(), tex = "\"texture\":\"paintedprophunt:scenery/a/b\",";
        MeshFile m = MeshFile.read(new StringReader(mesh(tex + quad, ",\"collision\":[[0,0,0,1,1,1]]")), true); check(m.quads() == 1 && m.collision().size() == 1 && m.groups().getFirst().mode() == MeshFile.Mode.SOLID && m.bounds().maxX == 1, "mesh");
        check(MeshFile.read(new StringReader(mesh(tex + quad, "")), false).groups().getFirst().vertices().length == 0, "server keeps no vertices"); check(MeshFile.read(new StringReader(mesh(tex + quad + ",\"shade\":[1,1,0.5,0]", "")), true).groups().getFirst().shade()[3] == 0, "baked shadow");
        refuse(mesh(quad, ""), "texture is missing"); refuse(mesh(tex + "\"vertices\":[1,2]", ""), "32 each"); refuse(mesh(tex + quad.replace("0.5,0.5", "3,0.5"), ""), "between 0 and 1"); refuse(mesh(tex + quad.replace("0,0,1", "0,0,0"), ""), "normal"); refuse(mesh(tex + "\"mode\":\"shiny\"," + quad, ""), "must be solid"); refuse(mesh(tex + quad, ",\"colision\":[]"), "not a known field");
        refuse(mesh(tex + quad, ",\"collision\":[[1,0,0,0,1,1]]"), "low to the high"); refuse(mesh(tex + quad + ",\"shade\":[1]", ""), "one per vertex"); refuse(mesh(tex + quad.replace("[1,1", "[1e9,1"), ""), "limit"); refuse("{\"groups\":[]}", "no groups"); refuse("[]", "not valid"); refuse("{", ""); refuse(mesh(tex + quad.replace("[1", "[\"x\""), ""), "not valid");
        for (Path p : Files.list(Path.of("src/dev/resources/assets/paintedprophunt/scenery/demo")).toList()) check(MeshFile.read(Files.newBufferedReader(p), true).quads() > 0, p.toString());
    }
    static void refuse(String json, String want) { try { MeshFile.read(new StringReader(json), true); } catch (IOException e) { check(e.getMessage() != null && e.getMessage().contains(want), "wanted " + want + ", got " + e.getMessage()); return; } check(false, "accepted, wanted " + want); }

    static void wire() {
        Decor d = new Decor(List.of(piece(10, 5, 2, new Sway(Sway.Type.ORBIT, Sway.Axis.Y, 30, 1, 2, 3, .5f, 4, 5, 6, 7)), new Decor.Piece("t/n", Vec3.ZERO, 0, 0, 1, Sway.NONE, false)),
                List.of(new Decor.Text("Zum\nTor", new Vec3(1, 2, 3), 4, 5, 6, Decor.Style.HAND, -1, 0, .1f, true, false, true, Sway.NONE, 0xFF)), List.of(new Canvas("c", new Vec3(1, 2, 3.5), Direction.WEST, 2, 3, Decor.picture("a/b"))), List.of(new AABB(0, 0, 0, 1, 2, 3)));
        var b = new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer()); d.write(b); check(Decor.read(b).equals(d) && !b.isReadable(), "round trip");
        Decor m = d.move(new BlockPos(1, 2, 3)); check(m.canvases().getFirst().corner().equals(new Vec3(2, 4, 6.5)) && m.ropes().getFirst().minY == 2 && m.pieces().getFirst().pos().x == 101, "moves"); check(d.texts().getFirst().shown(Phase.RESULTS), "phases");
    }

    static void speed() {
        Solids s = new Solids(scatter(new Random(1), 5000)); Random r = new Random(2); Vec3[] p = new Vec3[1000]; for (int i = 0; i < p.length; i++) p[i] = new Vec3(r.nextDouble() * 60 - 30, 70 + r.nextDouble() * 20, r.nextDouble() * 60 - 30);
        long t = 0; int n = 0; for (int k = 0; k < 60; k++) { if (k == 20) t = System.nanoTime(); for (Vec3 v : p) n += s.in(new AABB(v.x, v.y, v.z, v.x + .9, v.y + 2.7, v.z + .9)).size(); } System.out.println("body query among 5000 boxes: " + (System.nanoTime() - t) / 40 / p.length + " ns, " + n);
        for (int k = 0; k < 60; k++) { if (k == 20) t = System.nanoTime(); for (int i = 0; i < p.length; i++) if (s.clip(p[i], p[(i + 1) % p.length], 0) != null) n++; } System.out.println("line among 5000 boxes: " + (System.nanoTime() - t) / 40 / p.length + " ns, " + n);
    }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
