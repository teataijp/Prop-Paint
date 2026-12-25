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
@SuppressWarnings({"unchecked", "rawtypes"}) public class Check {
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
        holes = true; layers(); renderers();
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

    // ---- real renderers, fed with dummies in a level that is only as real as they need

    static final Map<net.minecraft.world.entity.EntityType<?>, net.minecraft.client.renderer.entity.EntityRenderer<?>> MOBS = new HashMap<>();
    static net.minecraft.client.multiplayer.ClientLevel level; static Map<net.minecraft.world.level.block.entity.BlockEntityType<?>, net.minecraft.client.renderer.blockentity.BlockEntityRenderer<?>> BERS;
    static net.minecraft.client.Minecraft mc;
    static void stat(Class<?> c, String n, Object v) throws Exception { Field f = field(c, n); U.putObject(U.staticFieldBase(f), U.staticFieldOffset(f), v); }
    static void world() throws Exception {
        ((MappedRegistry<?>) BuiltInRegistries.REGISTRY).unfreeze(); ((MappedRegistry<?>) BuiltInRegistries.ATTRIBUTE).unfreeze();
        Registry.register((Registry) BuiltInRegistries.REGISTRY, net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES.key().location(), net.neoforged.neoforge.registries.NeoForgeRegistries.FLUID_TYPES);
        for (String n : new String[]{"VANILLA_FLUID_TYPES", "ATTRIBUTES"}) {
            var r = (net.neoforged.neoforge.registries.DeferredRegister<Object>) field(net.neoforged.neoforge.common.NeoForgeMod.class, n).get(null); Registry<Object> to = (Registry<Object>) BuiltInRegistries.REGISTRY.get(r.getRegistryKey().location());
            for (var e : ((Map<net.neoforged.neoforge.registries.DeferredHolder<Object, ?>, java.util.function.Supplier<?>>) field(r.getClass(), "entries").get(r)).entrySet()) Registry.register(to, e.getKey().getId(), e.getValue().get());
        }
        EntityModelSet set = new EntityModelSet(); set.onResourceManagerReload(null);
        mc = (net.minecraft.client.Minecraft) U.allocateInstance(net.minecraft.client.Minecraft.class); stat(net.minecraft.client.Minecraft.class, "instance", mc);
        put(mc, "entityModels", set); put(mc, "options", U.allocateInstance(net.minecraft.client.Options.class));
        var mm = (ModelManager) U.allocateInstance(FakeModels.class); var shaper = new BlockModelShaper(mm) { @Override public BakedModel getBlockModel(BlockState s) { return MODELS.get(s); } };
        var blocks = new net.minecraft.client.renderer.block.BlockRenderDispatcher(shaper, null, BlockColors.createDefault()); put(mc, "blockRenderer", blocks);
        var font = new net.minecraft.client.gui.Font(r -> null, false) { @Override public List<net.minecraft.util.FormattedCharSequence> split(net.minecraft.network.chat.FormattedText t, int w) { return List.of(); } @Override public int width(net.minecraft.util.FormattedCharSequence t) { return 0; } @Override public int drawInBatch(net.minecraft.util.FormattedCharSequence t, float x, float y, int c, boolean s, Matrix4f m, net.minecraft.client.renderer.MultiBufferSource b, DisplayMode d, int g, int l) { return 0; } };
        var ed = (net.minecraft.client.renderer.entity.EntityRenderDispatcher) U.allocateInstance(net.minecraft.client.renderer.entity.EntityRenderDispatcher.class); put(ed, "renderers", MOBS); put(ed, "playerRenderers", Map.of()); put(mc, "entityRenderDispatcher", ed); put(ed, "cameraOrientation", new org.joml.Quaternionf());
put(mc, "modelManager", mm);
        var hands = (net.minecraft.client.renderer.ItemInHandRenderer) U.allocateInstance(Hands.class); var items = (net.minecraft.client.renderer.entity.ItemRenderer) U.allocateInstance(Items.class);
        put(ed, "camera", new net.minecraft.client.Camera());
        var ctx = new net.minecraft.client.renderer.entity.EntityRendererProvider.Context(ed, items, blocks, hands, net.minecraft.server.packs.resources.ResourceManager.Empty.INSTANCE, set, font);
        for (var e : ((Map<net.minecraft.world.entity.EntityType<?>, net.minecraft.client.renderer.entity.EntityRendererProvider<?>>) (Map) field(net.minecraft.client.renderer.entity.EntityRenderers.class, "PROVIDERS").get(null)).entrySet()) try { MOBS.put(e.getKey(), e.getValue().create(ctx)); } catch (RuntimeException x) { System.out.println("no renderer " + e.getKey() + " " + x); }
        BERS = net.minecraft.client.renderer.blockentity.BlockEntityRenderers.createEntityRenderers(new net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider.Context(null, blocks, null, ed, set, font));
        var bd = (net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher) U.allocateInstance(net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher.class); put(bd, "renderers", BERS); put(mc, "blockEntityRenderDispatcher", bd);
        level = (net.minecraft.client.multiplayer.ClientLevel) U.allocateInstance(net.minecraft.client.multiplayer.ClientLevel.class); put(mc, "level", level);
        var lookup = net.minecraft.data.registries.VanillaRegistries.createLookup(); var ra = new Access(lookup);
        long a = U.objectFieldOffset(field(net.minecraft.world.level.Level.class, "isClientSide")); U.putBoolean(level, a, true);
        put(level, "random", net.minecraft.util.RandomSource.create(1)); put(level, "registryAccess", ra); put(level, "profiler", (java.util.function.Supplier<?>) () -> InactiveProfiler.INSTANCE);
        var data = new net.minecraft.client.multiplayer.ClientLevel.ClientLevelData(net.minecraft.world.Difficulty.NORMAL, false, false); put(level, "clientLevelData", data); put(level, "levelData", data);
        put(level, "thread", Thread.currentThread());
        put(level, "dimensionTypeRegistration", lookup.lookupOrThrow(net.minecraft.core.registries.Registries.DIMENSION_TYPE).getOrThrow(net.minecraft.world.level.dimension.BuiltinDimensionTypes.OVERWORLD));
        var con = U.allocateInstance(net.minecraft.client.multiplayer.ClientPacketListener.class); put(con, "enabledFeatures", net.minecraft.world.flag.FeatureFlags.VANILLA_SET); put(level, "connection", con);
        put(level, "damageSources", new net.minecraft.world.damagesource.DamageSources(ra)); put(con, "scoreboard", new net.minecraft.world.scores.Scoreboard()); put(level, "worldBorder", new net.minecraft.world.level.border.WorldBorder());
        put(mc, "player", U.allocateInstance(Me.class));
        Air air = (Air) U.allocateInstance(Air.class); put(level, "chunkSource", air); air.c = new net.minecraft.world.level.chunk.EmptyLevelChunk(level, new net.minecraft.world.level.ChunkPos(0, 0), null);
        put(mc, "userPropertiesFuture", java.util.concurrent.CompletableFuture.completedFuture(com.mojang.authlib.minecraft.UserApiService.OFFLINE_PROPERTIES));
    }
    static class FakeModels extends ModelManager { FakeModels() { super(null, null, 0); } @Override public TextureAtlas getAtlas(ResourceLocation id) { try { return atlas(id); } catch (Exception e) { throw new RuntimeException(e); } } }
    static class Me extends net.minecraft.client.player.LocalPlayer { Me() { super(null, null, null, null, null, false, false); } @Override public boolean isSpectator() { return false; } @Override public boolean canUseGameMasterBlocks() { return false; } @Override public net.minecraft.world.scores.PlayerTeam getTeam() { return null; } }
    static class Hands extends net.minecraft.client.renderer.ItemInHandRenderer { Hands() { super(null, null, null); } @Override public void renderItem(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.item.ItemStack s, net.minecraft.world.item.ItemDisplayContext c, boolean l, PoseStack p, net.minecraft.client.renderer.MultiBufferSource b, int i) { if (!s.isEmpty()) System.out.println("item " + s + " on " + e); } }
    static class Items extends net.minecraft.client.renderer.entity.ItemRenderer { Items() { super(null, null, null, null, null); } @Override public void renderStatic(net.minecraft.world.entity.LivingEntity e, net.minecraft.world.item.ItemStack s, net.minecraft.world.item.ItemDisplayContext c, boolean l, PoseStack p, net.minecraft.client.renderer.MultiBufferSource b, net.minecraft.world.level.Level w, int i, int o, int d) { if (!s.isEmpty()) System.out.println("item " + s + " on " + e); } }
    static class Air extends net.minecraft.client.multiplayer.ClientChunkCache {
        net.minecraft.world.level.chunk.EmptyLevelChunk c; Air() { super(null, 0); }
        @Override public net.minecraft.world.level.chunk.LevelChunk getChunk(int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus s, boolean b) { return c; }
    }
    static final Map<ResourceLocation, TextureAtlas> ATLASES = new HashMap<>();
    static TextureAtlas atlas(ResourceLocation id) throws Exception {
        TextureAtlas t = ATLASES.get(id); if (t == null) { t = (TextureAtlas) U.allocateInstance(TextureAtlas.class); put(t, "texturesByName", new AbstractMap<ResourceLocation, TextureAtlasSprite>() { @Override public TextureAtlasSprite get(Object k) { return sprite((ResourceLocation) k); } @Override public TextureAtlasSprite getOrDefault(Object k, TextureAtlasSprite d) { return sprite((ResourceLocation) k); } @Override public Set<Entry<ResourceLocation, TextureAtlasSprite>> entrySet() { return Set.of(); } }); ATLASES.put(id, t); }
        return t;
    }
    record Access(HolderLookup.Provider p) implements RegistryAccess {
        @Override public <E> Optional<Registry<E>> registry(net.minecraft.resources.ResourceKey<? extends Registry<? extends E>> k) {
            Optional<Registry<E>> r = (Optional<Registry<E>>) (Optional) BuiltInRegistries.REGISTRY.getOptional((net.minecraft.resources.ResourceKey) k); if (r.isPresent()) return r;
            return Optional.of(CACHE.computeIfAbsent(k, q -> { MappedRegistry<Object> m = new MappedRegistry<>((net.minecraft.resources.ResourceKey) k, com.mojang.serialization.Lifecycle.stable()); ((HolderLookup.RegistryLookup<Object>) (HolderLookup) p.lookupOrThrow((net.minecraft.resources.ResourceKey) k)).listElements().forEach(h -> m.register(h.key(), h.value(), RegistrationInfo.BUILT_IN)); return m.freeze(); })).map(x -> (Registry<E>) x);
        }
        static final Map<Object, Registry<?>> CACHE = new HashMap<>();
        @Override public java.util.stream.Stream<RegistryEntry<?>> registries() { return java.util.stream.Stream.of(); }
    }
    static List<Shape> renderers() throws Exception {
        world(); List<Shape> keep = new ArrayList<>(); int ok = 0, two = 0; StringBuilder sizes = new StringBuilder(); List<String> none = new ArrayList<>();
        for (var t : BuiltInRegistries.ENTITY_TYPE) {
            if (t.getCategory() == net.minecraft.world.entity.MobCategory.MISC && !Set.of("villager", "iron_golem", "snow_golem").contains(net.minecraft.world.entity.EntityType.getKey(t).getPath())) continue;
            String n = net.minecraft.world.entity.EntityType.getKey(t).getPath(); MobForm f = new MobForm(t, new CompoundTag());
            if (f.shape.faces.isEmpty()) { none.add(n); continue; }
            ok++; shape(n, f.shape); int before = f.shape.faces.size(); sizes.append(n).append(' ').append(before).append(' ').append(f.shape.atlasW).append('x').append(f.shape.atlasH).append("; ");
            Form.Motion m = new Form.Motion(); m.limb = 1.3f; m.stride = .8f; m.yaw = 40; m.headYaw = 70; m.pitch = 10; m.age = 33; Shape.Pose p = new Shape.Pose(); f.pose(p, m); two += f.shape.faces.size() - before;
            MobForm again = new MobForm(t, new CompoundTag()); for (int i = 0; i < before; i++) if (!again.shape.faces.get(i).name.equals(f.shape.faces.get(i).name)) { fail(n + ": names differ between two builds"); break; }
            if (Set.of("sheep", "mooshroom", "villager", "ender_dragon", "slime", "snow_golem", "iron_golem", "enderman", "horse", "warden").contains(n)) keep.add(f.shape);
        }
        System.out.println("mobs through their real renderers: " + ok + ", without a shape here: " + none + ", faces that only showed when moving: " + two); System.out.println("   " + sizes);
        for (var skin : new net.minecraft.client.resources.PlayerSkin[]{null, net.minecraft.client.resources.DefaultPlayerSkin.get(new UUID(0, 0)), net.minecraft.client.resources.DefaultPlayerSkin.get(new UUID(0, 1))}) {
            HumanForm f = new HumanForm(skin); String n = skin == null ? "hider" : "seeker " + skin.texture().getPath() + " " + skin.model(); shape(n, f.shape); f.shape.settle(); keep.add(f.shape);
            if (f.shape.faces.size() != (skin == null ? 36 : 72)) fail(n + " has " + f.shape.faces.size() + " faces"); System.out.printf("%s: %d surfaces, %.2f blocks tall, feet at %.3f%n", n, f.shape.faces.size(), f.shape.maxY - f.shape.minY, f.shape.minY);
            for (Shape.Face x : f.shape.faces) if (skin == null ? x.mask != null || x.base != null : x.base == null) fail(n + ": wrong base " + x.name);
        }
        int be = 0; none.clear(); sizes.setLength(0);
        for (Block b : BuiltInRegistries.BLOCK) {
            BlockState s = b.defaultBlockState(); if (!(b instanceof EntityBlock)) continue; String n = BuiltInRegistries.BLOCK.getKey(b).getPath();
            holes = true; BlockForm f = new BlockForm(Appearance.block(s), MODELS::get, true); if (f.shape.faces.isEmpty()) { none.add(n); continue; }
            be++; shape(n, f.shape); BlockForm g = new BlockForm(Appearance.block(s.rotate(Rotation.CLOCKWISE_90)), MODELS::get, true); if (!names(f).equals(names(g))) fail(n + ": block entity names change with the facing");
            if (n.matches("chest|oak_sign|red_bed|white_banner|decorated_pot|bell|shulker_box|conduit|creeper_head|dragon_head|oak_wall_hanging_sign|enchanting_table")) { keep.add(f.shape); sizes.append(n).append(' ').append(f.shape.faces.size()).append("; "); }
        }
        System.out.println("blocks with a block entity: " + be + ", without a shape: " + none + "   " + sizes); return keep;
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
        sheet(all, out, "forms"); sheet(renderers(), out, "renderers");
    }
    static void sheet(List<Shape> all, File out, String name) throws Exception {
        for (int view = 0; view < 2; view++) {
            BufferedImage im = new BufferedImage(1500, 1540, BufferedImage.TYPE_INT_RGB); for (int y = 0; y < 1540; y++) for (int x = 0; x < 1500; x++) im.setRGB(x, y, 0x8FA9B8);
            float[] z = new float[1500 * 1540]; Arrays.fill(z, -9e9f);
            for (int i = 0; i < all.size(); i++) { Shape s = all.get(i); s.settle(); float size = Math.max(s.radius * 1.6f, s.maxY - s.minY); draw(im, z, s, view == 0 ? painted(s) : i == 14 && name.equals("forms") ? null : painted(s), view == 0 ? .6f : .6f + (float) Math.PI, view == 0 ? .45f : -.35f, 190 / size, 150 + i % 5 * 300, 230 + i / 5 * 305 + (int) (s.minY * 190 / size)); }
            javax.imageio.ImageIO.write(im, "png", new File(out, name + view + ".png"));
        }
    }

    public static void main(String[] a) throws Exception {
        try { boot(); if (a[0].equals("renderers")) renderers(); else if (a[0].equals("pictures")) pictures(new File(a[1])); else check(); } catch (Throwable t) { t.printStackTrace(System.out); System.exit(1); }
    }
}
