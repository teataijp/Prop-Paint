package com.paintedprophunt.map;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;

/** Where a package's files come from. Paths were checked by Manifest; read() still never leaves the package. */
public interface MapSource {
    int MAX_PIECE = 24 << 20, MAX_PREVIEW = 512 << 10;
    String label();
    /** Whole file, at most max bytes. */
    byte[] read(String path, int max) throws IOException;

    /** data/(namespace)/(base)/... of any mod or data pack. */
    record Packed(ResourceManager manager, ResourceLocation base) implements MapSource {
        @Override public String label() { return base.getNamespace() + ":" + base.getPath().substring(base.getPath().lastIndexOf('/') + 1); }
        @Override public byte[] read(String path, int max) throws IOException {
            ResourceLocation id = ResourceLocation.tryBuild(base.getNamespace(), base.getPath() + "/" + path);
            Resource r = id == null ? null : manager.getResource(id).orElse(null);
            if (r == null) throw new FileNotFoundException(path);
            try (InputStream in = r.open()) { return limited(in, path, max); }
        }
    }

    /** One folder below (server)/paintedprophunt/maps. Links that lead out of the folder are refused. */
    record Folder(Path dir) implements MapSource {
        @Override public String label() { return "folder " + dir.getFileName(); }
        @Override public byte[] read(String path, int max) throws IOException {
            Path root = dir.toRealPath(), f = root.resolve(path).normalize();
            if (!f.startsWith(root) || !Files.isRegularFile(f)) throw new FileNotFoundException(path);
            if (!f.toRealPath().startsWith(root)) throw new IOException(path + " is a link that leaves the map folder");
            try (InputStream in = Files.newInputStream(f)) { return limited(in, path, max); }
        }
    }

    private static byte[] limited(InputStream in, String path, int max) throws IOException {
        byte[] b = in.readNBytes(max + 1);
        if (b.length > max) throw new IOException(path + " is larger than " + (max >= 1 << 20 ? (max >> 20) + " MB" : (max >> 10) + " KB"));
        return b;
    }
}
