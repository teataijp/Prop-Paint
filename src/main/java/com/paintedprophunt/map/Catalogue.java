package com.paintedprophunt.map;

import com.mojang.datafixers.DataFixer;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.MapService;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Finds, reads and checks every map package. A package that fails stays listed with its first problem, so the host sees why. */
final class Catalogue {
    private static final int MAX_MAPS = 64;
    static final String PACKED = "paintedprophunt_maps";
    /** Playable maps by id. */
    final Map<String, LoadedMap> maps = new LinkedHashMap<>();
    final List<MapService.Info> infos = new ArrayList<>();
    final List<String> problems = new ArrayList<>();

    static Path folder(MinecraftServer s) { return s.getServerDirectory().resolve("paintedprophunt").resolve("maps"); }

    Catalogue(MinecraftServer server) {
        Map<String, Object> found = new TreeMap<>(); // id -> LoadedMap or the Info of a broken one; external packages replace packaged ones of the same id
        for (ResourceLocation r : server.getResourceManager().listResources(PACKED, p -> p.getPath().endsWith("/map.json")).keySet()) {
            String base = r.getPath().substring(0, r.getPath().length() - 9);
            if (base.indexOf('/') < 0 || base.indexOf('/') != base.lastIndexOf('/')) continue;
            MapSource s = new MapSource.Packed(server.getResourceManager(), r.withPath(base));
            put(found, load(s, server.getFixerUpper()), s.label());
        }
        Map<String, String> external = new HashMap<>();
        for (Path dir : folders(server)) {
            MapSource s = new MapSource.Folder(dir); Object o = load(s, server.getFixerUpper()); String id = o instanceof LoadedMap m ? m.info().id() : ((MapService.Info) o).id(), other = external.putIfAbsent(id, s.label());
            if (other != null) { problems.add(s.label() + ": the id " + id + " is already used by " + other); continue; }
            if (o instanceof LoadedMap || !found.containsKey(id)) put(found, o, s.label()); else problems.add(s.label() + " replaces nothing: the packaged map " + id + " is used instead");
        }
        for (Object o : found.values()) {
            if (infos.size() >= MAX_MAPS) { problems.add("more than " + MAX_MAPS + " maps are installed, the rest is ignored"); break; }
            if (o instanceof LoadedMap m) { maps.put(m.info().id(), m); infos.add(m.info()); } else infos.add((MapService.Info) o);
        }
    }

    private static void put(Map<String, Object> found, Object o, String label) { found.put(o instanceof LoadedMap m ? m.info().id() : ((MapService.Info) o).id(), o); }

    private List<Path> folders(MinecraftServer server) {
        List<Path> out = new ArrayList<>(); Path root = folder(server);
        try {
            Files.createDirectories(root);
            try (DirectoryStream<Path> d = Files.newDirectoryStream(root, Files::isDirectory)) { for (Path p : d) if (!p.getFileName().toString().startsWith(".")) out.add(p); }
        } catch (IOException | RuntimeException e) { problems.add("the map folder " + root + " cannot be read: " + e.getMessage()); }
        out.sort(null);
        return out.size() > MAX_MAPS ? out.subList(0, MAX_MAPS) : out;
    }

    /** A LoadedMap, or the Info of a package that cannot be played. */
    private Object load(MapSource src, DataFixer fixer) {
        List<String> bad = new ArrayList<>(); Manifest m = null; byte[] preview = new byte[0];
        try {
            m = Manifest.parse(new String(src.read("map.json", Manifest.MAX_JSON), StandardCharsets.UTF_8), false);
            if (!m.preview().isEmpty()) {
                try { preview = src.read(m.preview(), MapSource.MAX_PREVIEW); String why = png(preview); if (why != null) { bad.add("preview " + m.preview() + " " + why); preview = new byte[0]; } }
                catch (FileNotFoundException e) { bad.add("missing preview " + m.preview()); } catch (IOException e) { bad.add("preview: " + e.getMessage()); }
            }
            Blueprint b = new Blueprint(m.bounds());
            for (Manifest.Piece p : m.pieces()) b.add(src, p.file(), p.origin(), fixer, bad);
            Map<String, Blueprint> extra = extra(m, src, fixer, bad);
            if (bad.isEmpty()) { Dressing.check(m, b, bad); features(m, b, bad); com.paintedprophunt.scenery.Scenery.check(m.decor(), m.bounds(), bad); }
            if (bad.isEmpty()) Geometry.check(m, b, com.paintedprophunt.scenery.Scenery.solids(m.decor()), bad);
            if (bad.isEmpty()) return new LoadedMap(m, b, extra, new MapService.Info(m.id(), m.name(), m.description(), m.minPlayers(), m.maxPlayers(), preview, null));
        } catch (Manifest.Invalid e) { bad.addAll(e.problems); }
        catch (FileNotFoundException e) { bad.add("map.json is missing"); }
        catch (IOException e) { bad.add("map.json cannot be read: " + e.getMessage()); }
        catch (RuntimeException | OutOfMemoryError e) { bad.add("the package is damaged: " + e); PaintedPropHunt.LOG.warn("Map package {} failed", src.label(), e); }
        for (String s : bad) problems.add(src.label() + ": " + s);
        String id = m != null ? m.id() : src instanceof MapSource.Packed ? src.label() : "folder:" + src.label().substring(7), name = m != null ? m.name() : src.label();
        return new MapService.Info(id, name, m == null ? "" : m.description(), m == null ? 2 : m.minPlayers(), m == null ? 64 : m.maxPlayers(), preview, bad.get(0) + (bad.size() > 1 ? " (and " + (bad.size() - 1) + " more, see /paint reload)" : ""));
    }

    static Map<String, Blueprint> extra(Manifest m, MapSource src, DataFixer fixer, List<String> bad) {
        Map<String, Blueprint> out = new HashMap<>();
        java.util.stream.Stream.concat(m.doors().stream().map(d -> Map.entry(d.region(), d.motion())), m.moving().stream().map(d -> Map.entry(d.region(), d.motion()))).filter(e -> e.getValue().kind() == Manifest.Kind.REPLACE).forEach(e -> {
            Blueprint b = new Blueprint(e.getKey()); b.add(src, e.getValue().piece(), new net.minecraft.core.BlockPos(e.getKey().x0(), e.getKey().y0(), e.getKey().z0()), fixer, bad);
            if (out.put(e.getValue().piece(), b) != null) bad.add("piece " + e.getValue().piece() + " is used by two doors or features, give each its own file");
        });
        return out;
    }

    private static void features(Manifest m, Blueprint b, List<String> bad) {
        for (Manifest.Door d : m.doors()) toggles(b, "door " + d.id(), d.region(), d.motion(), bad);
        for (Manifest.Moving d : m.moving()) toggles(b, "moving feature " + d.id(), d.region(), d.motion(), bad);
    }

    private static void toggles(Blueprint b, String what, Manifest.Box region, Manifest.Motion m, List<String> bad) {
        boolean any = false;
        for (net.minecraft.core.BlockPos p : region.cells()) { var s = b.at(p); any |= !s.isAir() && (m.kind() != Manifest.Kind.TOGGLE || s.getBlock().getStateDefinition().getProperty(m.property()) instanceof net.minecraft.world.level.block.state.properties.BooleanProperty); }
        if (!any) bad.add(what + (m.kind() == Manifest.Kind.TOGGLE ? " has no block with the on/off property " + m.property() : " has no blocks") + " in its region");
    }

    /** Null, or why clients could not show this picture. */
    static String png(byte[] b) {
        if (b.length < 33 || (b[0] & 255) != 0x89 || b[1] != 'P' || b[2] != 'N' || b[3] != 'G') return "is not a PNG picture";
        int w = java.nio.ByteBuffer.wrap(b).getInt(16), h = java.nio.ByteBuffer.wrap(b).getInt(20);
        return w < 16 || h < 16 || w > 1024 || h > 1024 ? "is " + w + "x" + h + " pixels, use 16 to 1024 on each side" : null;
    }
}
