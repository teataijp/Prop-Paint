package com.paintedprophunt.scenery;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Meshes as the mod files contain them, on either side and without a resource manager: a dedicated server has none for assets. Collision always comes
 * from here, so a resource pack changes looks and never where one can walk.
 */
public final class Meshes {
    private Meshes() {}
    /** mesh is null when problem says why. */
    public record Head(MeshFile mesh, String problem) {}
    private static final Map<String, Head> HEADS = new ConcurrentHashMap<>();
    private static final Map<String, Object> FILES = new ConcurrentHashMap<>();
    /** Replaced by pure tests. */
    static volatile java.util.function.Function<String, Path> files = p -> {
        for (var f : ModList.get().getModFiles()) { Path x = f.getFile().findResource(p.split("/")); if (Files.isRegularFile(x)) return x; }
        return null;
    };

    static Path file(String path) { Object o = FILES.computeIfAbsent(path, p -> { Path x = files.apply(p); return x == null ? "" : x; }); return o instanceof Path p ? p : null; }
    /** Other packs may add textures a server cannot see; ours are always in a mod file. */
    static boolean texture(ResourceLocation t) { return !t.getNamespace().equals("paintedprophunt") || file("assets/paintedprophunt/textures/" + t.getPath() + ".png") != null; }

    public static ResourceLocation location(String mesh) { return ResourceLocation.fromNamespaceAndPath("paintedprophunt", "scenery/" + mesh + ".json"); }

    public static Head head(String name) {
        return HEADS.computeIfAbsent(name, n -> {
            Path p = file("assets/paintedprophunt/scenery/" + n + ".json");
            if (p == null) return new Head(null, "does not exist, it would be assets/paintedprophunt/scenery/" + n + ".json in the mod");
            try (var in = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
                MeshFile m = MeshFile.read(in, false);
                for (MeshFile.Group g : m.groups()) if (!texture(g.texture())) return new Head(null, "uses the missing texture " + g.texture() + " (assets/paintedprophunt/textures/" + g.texture().getPath() + ".png)");
                return new Head(m, null);
            } catch (IOException e) { return new Head(null, e instanceof MeshFile.Bad ? e.getMessage() : "cannot be read: " + e); }
        });
    }

    /** Width and height of a PNG of ours, or null. */
    static int[] size(ResourceLocation file) {
        Path p = file("assets/" + file.getNamespace() + "/" + file.getPath()); if (p == null) return null;
        try (InputStream in = Files.newInputStream(p)) { byte[] b = in.readNBytes(24); return b.length < 24 || b[1] != 'P' ? null : new int[]{java.nio.ByteBuffer.wrap(b).getInt(16), java.nio.ByteBuffer.wrap(b).getInt(20)}; } catch (IOException e) { return null; }
    }
}
