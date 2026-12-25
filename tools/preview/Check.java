package com.paintedprophunt.render.client;

import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.client.color.block.BlockColors;
import net.minecraft.client.model.geom.*;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockModelShaper;
import net.minecraft.client.renderer.block.model.BlockModel;
import net.minecraft.client.renderer.texture.*;
import net.minecraft.client.resources.model.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.*;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.profiling.InactiveProfiler;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.awt.image.BufferedImage;
import java.io.*;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.List;
import java.util.function.Function;
import java.util.zip.*;

/** See run.sh. Real model files, FaceBakery, ModelBakery, LayerDefinitions, ModelPart and our own classes; only sprites are stand-ins. */
public class Check {
    static sun.misc.Unsafe U; static int bad; static boolean holes = true;
    static Field field(Class<?> c, String n) throws Exception { for (; c != null; c = c.getSuperclass()) try { Field f = c.getDeclaredField(n); f.setAccessible(true); return f; } catch (NoSuchFieldException e) {} throw new NoSuchFieldException(n); }
    static void put(Object o, String n, Object v) throws Exception { Field f = field(o.getClass(), n); long a = U.objectFieldOffset(f); if (f.getType() == int.class) U.putInt(o, a, (Integer) v); else if (f.getType() == float.class) U.putFloat(o, a, (Float) v); else U.putObject(o, a, v); }
    static void fail(String s) { if (bad++ < 40) System.out.println("FAIL " + s); }
    static String text(ZipFile z, ZipEntry e) { try (InputStream in = z.getInputStream(e)) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); } catch (IOException x) { throw new RuntimeException(x); } }

    static ZipFile zip; static final Map<ResourceLocation, TextureAtlasSprite> SPRITES = new HashMap<>(); static final Map<BlockState, BakedModel> MODELS = new HashMap<>();
    static Pix image(ResourceLocation id) {
        ZipEntry e = zip.getEntry("assets/" + id.getNamespace() + "/" + id.getPath()); if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) { BufferedImage i = javax.imageio.ImageIO.read(in); return new Pix(i.getWidth(), i.getHeight(), i.getRGB(0, 0, i.getWidth(), i.getHeight(), null, 0, i.getWidth())); } catch (IOException x) { return null; }
    }
    static TextureAtlasSprite sprite(ResourceLocation id) {
        return SPRITES.computeIfAbsent(id, k -> { try {
            Pix p = image(k.withPath("textures/" + k.getPath() + ".png")); int w = p == null ? 16 : p.w(), h = p == null ? 16 : Math.min(p.h(), p.w());
            SpriteContents c = (SpriteContents) U.allocateInstance(SpriteContents.class); put(c, "name", k); put(c, "width", w); put(c, "height", h);
            TextureAtlasSprite s = (TextureAtlasSprite) U.allocateInstance(TextureAtlasSprite.class); put(s, "atlasLocation", TextureAtlas.LOCATION_BLOCKS); put(s, "contents", c);
            put(s, "u0", .25f); put(s, "u1", .25f + w / 4096f); put(s, "v0", .5f); put(s, "v1", .5f + h / 4096f); return s;
        } catch (Exception x) { throw new RuntimeException(x); } });
    }

    static void boot() throws Exception {
        Field uf = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); uf.setAccessible(true); U = (sun.misc.Unsafe) uf.get(null);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        var ml = net.neoforged.fml.ModList.of(List.of(), List.of()); var sl = net.neoforged.fml.ModList.class.getDeclaredMethod("setLoadedMods", List.class); sl.setAccessible(true); sl.invoke(ml, List.of());
        net.minecraft.SharedConstants.tryDetectVersion(); net.minecraft.server.Bootstrap.bootStrap();
        zip = new ZipFile("/home/claude/mcdev/mc-dev.jar");
        Pix.textureSource = Check::image;
        Pix.spriteSource = s -> { if (!holes) return null; Pix p = image(s.contents().name().withPath("textures/" + s.contents().name().getPath() + ".png")); if (p == null) return new Pix(1, 1, new int[]{-1}); int h = Math.min(p.h(), p.w()); return new Pix(p.w(), h, Arrays.copyOf(p.argb(), p.w() * h)); };
        Map<ResourceLocation, BlockModel> models = new HashMap<>(); Map<ResourceLocation, List<BlockStateModelLoader.LoadedJson>> states = new HashMap<>();
        zip.stream().forEach(e -> { String n = e.getName(); if (!n.startsWith("assets/minecraft/") || !n.endsWith(".json")) return; ResourceLocation id = ResourceLocation.withDefaultNamespace(n.substring(17));
            if (id.getPath().startsWith("models/")) models.put(id, BlockModel.fromString(text(zip, e))); else if (id.getPath().startsWith("blockstates/")) states.put(id, List.of(new BlockStateModelLoader.LoadedJson("vanilla", JsonParser.parseString(text(zip, e))))); });
        ModelBakery b = new ModelBakery(BlockColors.createDefault(), InactiveProfiler.INSTANCE, models, states); b.bakeModels((l, m) -> sprite(m.texture()));
        Map<ModelResourceLocation, BakedModel> baked = b.getBakedTopLevelModels();
        for (Block block : BuiltInRegistries.BLOCK) for (BlockState s : block.getStateDefinition().getPossibleStates()) MODELS.put(s, baked.get(BlockModelShaper.stateToModelLocation(s)));
    }

    static BlockForm form(BlockState s, int turns) { return form(Appearance.block(s).withTurn(List.of(new Appearance.Part(BlockPos.ZERO, s, new CompoundTag())), turns, 0)); }
    static BlockForm form(Appearance a) { return new BlockForm(a, MODELS::get, false); }
    static Set<String> names(BlockForm f) { return new TreeSet<>(f.shape.byName.keySet()); }

    static void shape(String what, Shape s) {
        if (s.collisions() > 0) fail(what + ": surface id used twice");
        BitSet px = new BitSet(); int pad = s.mips ? 8 : 1;
        for (Shape.Face f : s.faces) {
            if (f.x < pad || f.y < pad || f.x + f.w + pad > s.atlasW || f.y + f.h + pad > s.atlasH) fail(what + ": outside the atlas " + f.name);
            for (int y = f.y - pad; y < f.y + f.h + pad; y++) { int i = y * s.atlasW + f.x - pad, e = i + f.w + 2 * pad, hit = px.nextSetBit(i); if (hit >= 0 && hit < e) { fail(what + ": shared canvas pixels " + f.name); break; } px.set(i, e); }
        }
        FormMesh m = s.mesh();
        if (m.surfaces.size() != s.faces.size()) fail(what + ": mesh shows " + m.surfaces.size() + " of " + s.faces.size());
        for (FormMesh.Surface f : m.surfaces) { // a ray onto every canvas corner region must come back as that pixel
            Vector3f u = new Vector3f(f.d()).sub(f.a()), v = new Vector3f(f.b()).sub(f.a()), n = new Vector3f(u).cross(v).normalize();
            if (n.dot(f.normal()) > -.99f) { fail(what + ": canvas is mirrored or normal is wrong " + f.name()); continue; }
            int x = f.w() / 4, y = f.h() / 3; Vector3f p = new Vector3f(f.a()).add(new Vector3f(u).mul((x + .5f) / f.w())).add(new Vector3f(v).mul((y + .5f) / f.h()));
            FormMesh one = new FormMesh(List.of(f)); FormMesh.Hit h = one.trace(new Vec3(p.x + f.normal().x, p.y + f.normal().y, p.z + f.normal().z), new Vec3(-f.normal().x, -f.normal().y, -f.normal().z), 2);
            if (f.opaque(x, y) ? h == null || h.x() != x || h.y() != y : h != null) fail(what + ": ray misses pixel " + x + "," + y + " of " + f.name());
        }
    }

    static void check() throws Exception {
        int states = 0, quads = 0, faces = 0, most = 0, turnsOk = 0, turns = 0; String mostOf = ""; long t0 = System.nanoTime(); Set<Block> twisted = new LinkedHashSet<>();
        Map<Block, int[]> shared = new LinkedHashMap<>();
        for (Block b : BuiltInRegistries.BLOCK) {
            Set<String> first = null; int common = 0, total = 0;
            for (BlockState s : b.getStateDefinition().getPossibleStates()) {
                if (s.getRenderShape() != RenderShape.MODEL) continue;
                holes = first == null; BlockForm f = form(s, 0); holes = false; Pix.clear(); shape(s.toString(), f.shape); states++; faces += f.shape.faces.size();
                List<float[]> src = new ArrayList<>(); BlockForm.eachQuad(MODELS.get(s), s, 42, net.neoforged.neoforge.client.model.data.ModelData.EMPTY, (v, uv, q) -> { float[] p = new float[12]; for (int i = 0; i < 4; i++) { p[i * 3] = v[i].x; p[i * 3 + 1] = v[i].y; p[i * 3 + 2] = v[i].z; } src.add(p); });
                quads += src.size();
                for (float[] p : src) if (area(p) > 1e-4) { boolean found = false; for (FormMesh.Surface m : f.shape.mesh().surfaces) found |= same(p, m); if (!found) { fail(s + ": a source quad has no surface at its place"); break; } }
                if (f.shape.faces.size() > most) { most = f.shape.faces.size(); mostOf = s.toString(); }
                BlockState r = s.rotate(Rotation.CLOCKWISE_90); turns++;
                Set<String> a = names(f), c = names(form(r, 1)); if (a.equals(c)) turnsOk++; else twisted.add(b);
                if (first == null) first = a; else { total += a.size(); for (String n : a) if (first.contains(n)) common++; }
            }
            if (total > 0 && common < total) shared.put(b, new int[]{common, total});
        }
        System.out.printf("blocks: %d states, %d quads, %d surfaces, most %d (%s), %d ms%n", states, quads, faces, most, mostOf, (System.nanoTime() - t0) / 1000000);
        System.out.printf("a quarter turn keeps every name: %d of %d states; not: %s%n", turnsOk, turns, twisted.stream().map(b -> BuiltInRegistries.BLOCK.getKey(b).getPath()).toList());
        System.out.println("blocks whose states do not all map onto the first state (paint of the rest is kept, new faces start white): " + shared.size());
        if (Boolean.getBoolean("verbose")) shared.forEach((b, n) -> System.out.println("   " + BuiltInRegistries.BLOCK.getKey(b).getPath() + " " + n[0] + "/" + n[1]));
        equal("furnace lit", Blocks.FURNACE.defaultBlockState(), Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.LIT, true));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            equal("furnace " + d, Blocks.FURNACE.defaultBlockState(), Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, d));
            for (Half h : Half.values()) { equal("stairs " + d + h, Blocks.OAK_STAIRS.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, d).setValue(StairBlock.HALF, h));
                for (boolean o : new boolean[]{false, true}) equal("trapdoor " + d + h + o, Blocks.OAK_TRAPDOOR.defaultBlockState(), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.FACING, d).setValue(TrapDoorBlock.HALF, h).setValue(TrapDoorBlock.OPEN, o)); }
            for (AttachFace f : AttachFace.values()) equal("button " + d + f, Blocks.OAK_BUTTON.defaultBlockState(), Blocks.OAK_BUTTON.defaultBlockState().setValue(ButtonBlock.FACING, d).setValue(ButtonBlock.FACE, f));
            for (DoorHingeSide h : DoorHingeSide.values()) for (boolean o : new boolean[]{false, true}) equal("door " + d + h + o, Blocks.OAK_DOOR.defaultBlockState(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, d).setValue(DoorBlock.HINGE, h).setValue(DoorBlock.OPEN, o));
        }
        for (Direction.Axis x : Direction.Axis.values()) { equal("log " + x, Blocks.OAK_LOG.defaultBlockState(), Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS, x)); equal("chain " + x, Blocks.CHAIN.defaultBlockState(), Blocks.CHAIN.defaultBlockState().setValue(RotatedPillarBlock.AXIS, x)); }
        for (Direction d : Direction.values()) { equal("end rod " + d, Blocks.END_ROD.defaultBlockState(), Blocks.END_ROD.defaultBlockState().setValue(EndRodBlock.FACING, d)); equal("dispenser " + d, Blocks.DISPENSER.defaultBlockState(), Blocks.DISPENSER.defaultBlockState().setValue(DispenserBlock.FACING, d)); equal("barrel " + d, Blocks.BARREL.defaultBlockState(), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, d)); }
        equal("slab top", Blocks.OAK_SLAB.defaultBlockState(), Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.TOP));
        BlockState fence = Blocks.OAK_FENCE.defaultBlockState(), n = fence.setValue(FenceBlock.NORTH, true), ne = n.setValue(FenceBlock.EAST, true);
        contains("fence arm", ne, n); contains("fence post", n, fence); contains("wall", Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(WallBlock.NORTH_WALL, WallSide.LOW).setValue(WallBlock.EAST_WALL, WallSide.LOW), Blocks.COBBLESTONE_WALL.defaultBlockState().setValue(WallBlock.NORTH_WALL, WallSide.LOW));
        Set<String> top = names(form(Blocks.OAK_SLAB.defaultBlockState(), 0)), dbl = names(form(Blocks.OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.DOUBLE), 0)); dbl.retainAll(top); if (dbl.size() != 2) fail("double slab keeps top and bottom: " + dbl);
        // front of the furnace stays the front when it turns
        FormMesh a = form(Blocks.FURNACE.defaultBlockState(), 0).shape.mesh(), c = form(Blocks.FURNACE.defaultBlockState().setValue(FurnaceBlock.FACING, Direction.EAST), 1).shape.mesh();
        for (FormMesh.Surface s : a.surfaces) { Vector3f w = c.byId(s.id()).normal(); if (Math.abs(w.x + s.normal().z) + Math.abs(w.z - s.normal().x) > 1e-3) fail("furnace face did not turn with it: " + s.name()); }
        holes = true; layers();
        System.out.println(bad == 0 ? "CHECK OK" : "CHECK FAILED: " + bad); if (bad > 0) System.exit(1);
    }
    static double area(float[] p) { return new Vector3f(p[3] - p[0], p[4] - p[1], p[5] - p[2]).cross(p[6] - p[3], p[7] - p[4], p[8] - p[5]).length(); }
    static boolean same(float[] p, FormMesh.Surface m) { for (int i = 0; i < 4; i++) { boolean f = false; for (Vector3f c : new Vector3f[]{m.a(), m.b(), m.c(), m.d()}) f |= Math.abs(c.x + .5f - p[i * 3]) + Math.abs(c.y - p[i * 3 + 1]) + Math.abs(c.z + .5f - p[i * 3 + 2]) < 2e-2; if (!f) return false; } return true; }
    static void equal(String w, BlockState a, BlockState b) { Set<String> x = names(form(a, 0)), y = names(form(b, 0)); if (!x.equals(y)) { Set<String> d = new TreeSet<>(x); d.removeAll(y); y.removeAll(names(form(a, 0))); fail(w + ": only first " + d + ", only second " + y); } }
    static void contains(String w, BlockState more, BlockState less) { Set<String> x = names(form(more, 0)), y = names(form(less, 0)); y.removeAll(x); if (y.size() > 1) fail(w + ": lost " + y); }

    @SuppressWarnings("unchecked") static void layers() throws Exception {
        EntityModelSet set = new EntityModelSet(); set.onResourceManagerReload(null); int n = 0, faces = 0;
        for (ModelLayerLocation l : ((Map<ModelLayerLocation, ?>) field(EntityModelSet.class, "roots").get(set)).keySet()) {
            if (l.toString().contains("armor") && !l.toString().equals("minecraft:armor_stand#main")) continue; // never drawn on a disguise
            Shape s = layer(set.bakeLayer(l), Capture.Source.PLAIN, "cow/cow"); int[] cubes = {0};
            set.bakeLayer(l).visit(new PoseStack(), (p, path, i, c) -> cubes[0] += CubeInfo.of(c).faces.size());
            if (cubes[0] != s.faces.size()) fail(l + ": " + s.faces.size() + " of " + cubes[0] + " faces");
            shape(l.toString(), s); n++; faces += s.faces.size();
            for (Shape.Face f : s.faces) if (!f.name.contains("/" + f.w + "x" + f.h)) fail(l + ": " + f.name);
        }
        System.out.println("model layers: " + n + ", " + faces + " surfaces");
    }
    static Shape layer(ModelPart part, Capture.Source source, String texture) {
        Shape s = new Shape(1); PoseStack p = new PoseStack(); p.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180)); p.scale(-1, -1, 1); p.translate(0, -1.501f, 0);
        Capture.run(s, 0, "", s.rest, source, b -> part.render(p, b.getBuffer(RenderType.entityCutoutNoCull(ResourceLocation.withDefaultNamespace("textures/entity/" + texture + ".png"))), 0, 0)); return s;
    }

    // ---- pictures

    /** Paints a face with its source texture (what a good painter would do) or a test pattern. */
    static void art(Painting p, Shape.Face f, int seed) {
        Canvas c = p.open(f.id, f.w, f.h); int hue = java.awt.Color.HSBtoRGB(seed * .137f % 1, .55f, .9f);
        for (int y = 0; y < f.h; y++) for (int x = 0; x < f.w; x++) { boolean arrow = Math.abs(x - f.w / 2) <= (y - f.h / 6) / 2 && y > f.h / 6 && y < f.h / 2 || Math.abs(x - f.w / 2) < f.w / 10 && y >= f.h / 2 && y < f.h * 5 / 6; c.set(x, y, arrow ? 0xFF202020 : x < 2 || y < 2 ? 0xFFFFFFFF : hue); }
    }
    static Painting painted(Shape s) { Painting p = new Painting(); int i = 0; for (Shape.Face f : s.faces) if (i++ % 3 != 2) art(p, f, i); return p; }

    static void draw(BufferedImage im, float[] depth, Shape s, Painting p, float yaw, float pitch, float scale, int cx, int cy) {
        Matrix4f m = new Matrix4f().translate(cx, cy, 0).scale(scale, -scale, scale).rotateX(pitch).rotateY(yaw);
        for (FormMesh.Surface f : s.mesh().surfaces) for (int side = 0; side < (f.twoSided() ? 2 : 1); side++) {
            Shape.Face sf = s.faces.get(s.index(f.id())); Vector3f a = m.transformPosition(new Vector3f(f.a())), b = m.transformPosition(new Vector3f(f.b())), d = m.transformPosition(new Vector3f(f.d()));
            float det = (d.x - a.x) * (b.y - a.y) - (d.y - a.y) * (b.x - a.x); if (side == 0 ? det <= 1e-3 : det >= -1e-3) continue; // culled
            Vector3f q = m.transformPosition(new Vector3f(f.c())); int x0 = (int) Math.min(Math.min(a.x, b.x), Math.min(d.x, q.x)), x1 = (int) Math.max(Math.max(a.x, b.x), Math.max(d.x, q.x)) + 1, y0 = (int) Math.min(Math.min(a.y, b.y), Math.min(d.y, q.y)), y1 = (int) Math.max(Math.max(a.y, b.y), Math.max(d.y, q.y)) + 1;
            float g = BlockForm.shade(f.normal().x, f.normal().y, f.normal().z);
            for (int y = Math.max(0, y0); y < Math.min(im.getHeight(), y1); y++) for (int x = Math.max(0, x0); x < Math.min(im.getWidth(), x1); x++) {
                float px = x + .5f - a.x, py = y + .5f - a.y, u = (px * (b.y - a.y) - py * (b.x - a.x)) / det, v = ((d.x - a.x) * py - (d.y - a.y) * px) / det;
                if (u < 0 || v < 0 || u >= 1 || v >= 1) continue;
                float z = a.z + u * (d.z - a.z) + v * (b.z - a.z); int i = y * im.getWidth() + x; if (z <= depth[i]) continue;
                int c = PaintTexture.colour(sf, p == null ? null : p.get(sf.id), (int) (u * f.w()), (int) (v * f.h())); if (c >>> 24 < 26) continue;
                depth[i] = z; im.setRGB(x, y, 0xFF000000 | (int) ((c >> 16 & 255) * g) << 16 | (int) ((c >> 8 & 255) * g) << 8 | (int) ((c & 255) * g));
            }
        }
    }
    static void pictures(File out) throws Exception {
        out.mkdirs(); EntityModelSet set = new EntityModelSet(); set.onResourceManagerReload(null);
        List<Shape> all = new ArrayList<>(); BlockState fence = Blocks.OAK_FENCE.defaultBlockState().setValue(FenceBlock.EAST, true).setValue(FenceBlock.NORTH, true);
        for (BlockState s : new BlockState[]{Blocks.FURNACE.defaultBlockState(), Blocks.OAK_STAIRS.defaultBlockState(), fence, Blocks.POPPY.defaultBlockState(), Blocks.LANTERN.defaultBlockState(), Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true), Blocks.POTTED_FERN.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(), Blocks.GRASS_BLOCK.defaultBlockState(), Blocks.BREWING_STAND.defaultBlockState()}) all.add(form(s, 0).shape);
        for (String[] l : new String[][]{{"cow", "cow/cow"}, {"chicken", "chicken"}, {"creeper", "creeper/creeper"}, {"skeleton", "skeleton/skeleton"}, {"player", "player/wide/alex"}, {"villager", "villager/villager"}, {"spider", "spider/spider"}, {"bat", "bat"}, {"horse", "horse/horse_brown"}, {"wolf", "wolf/wolf"}}) all.add(layer(set.bakeLayer(new ModelLayerLocation(ResourceLocation.withDefaultNamespace(l[0]), "main")), l[0].equals("player") ? Capture.Source.SKIN : Capture.Source.MASK, l[1]));
        for (int view = 0; view < 2; view++) {
            BufferedImage im = new BufferedImage(1500, 1240, BufferedImage.TYPE_INT_RGB); for (int y = 0; y < 1240; y++) for (int x = 0; x < 1500; x++) im.setRGB(x, y, 0x8FA9B8);
            float[] z = new float[1500 * 1240]; Arrays.fill(z, -9e9f);
            for (int i = 0; i < all.size(); i++) { Shape s = all.get(i); s.settle(); float size = Math.max(s.radius * 1.6f, s.maxY - s.minY); draw(im, z, s, view == 0 ? painted(s) : i == 14 ? null : painted(s), view == 0 ? .6f : .6f + (float) Math.PI, view == 0 ? .45f : -.35f, 190 / size, 150 + i % 5 * 300, 230 + i / 5 * 305 + (int) (s.minY * 190 / size)); }
            javax.imageio.ImageIO.write(im, "png", new File(out, "forms" + view + ".png"));
        }
    }

    public static void main(String[] a) throws Exception {
        try { boot(); if (a[0].equals("pictures")) pictures(new File(a[1])); else check(); } catch (Throwable t) { t.printStackTrace(System.out); System.exit(1); }
    }
}
