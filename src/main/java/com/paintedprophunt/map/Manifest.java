package com.paintedprophunt.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** map.json, format version 1. All coordinates are the author's own; the build may start anywhere. Parsing touches no registry, so it runs outside the game. */
public record Manifest(String id, String name, String description, int minPlayers, int maxPlayers, String preview, List<Piece> pieces, Box bounds, int time, Weather weather,
                       Spot safe, List<Spot> hiders, List<Spot> seekers, List<Spot> conversions, Box waiting, List<Door> doors, Box play, Box spectate, List<Region> guarded,
                       List<Mob> mobs, List<Prop> props, List<Moving> moving, Map<String, Spot> markers, List<Region> practice) {
    public static final int FORMAT = 1, MAX_SIDE = 256, MAX_HEIGHT = 240, MAX_VOLUME = 6_000_000, MAX_PIECES = 256, MAX_DOOR = 512, MAX_JSON = 1 << 20;

    public enum Weather { CLEAR, RAIN, THUNDER }
    public record Spot(Vec3 pos, float yaw) {}
    public record Piece(String file, BlockPos origin) {}
    public record Region(String name, Box box) {}
    public record Door(String id, Box region, Motion motion, String sound) {}
    public record Moving(String id, Box region, Motion motion, String sound, int delay, int openFor, int closedFor) {}
    public enum Behavior { WANDER, STAND, STILL }
    public record Mob(String type, String name, Spot at, Box area, Behavior behavior, JsonObject nbt) {}
    public record Prop(String type, Spot at, JsonObject nbt) {}
    public enum Kind { SLIDE, TOGGLE, REPLACE }
    /** distance 0 = the size of the region along the direction. */
    public record Motion(Kind kind, Direction direction, int distance, int ticks, String property, String piece) {}

    /** Block box, both corners included. */
    public record Box(int x0, int y0, int z0, int x1, int y1, int z1) {
        public int sizeX() { return x1 - x0 + 1; }
        public int sizeY() { return y1 - y0 + 1; }
        public int sizeZ() { return z1 - z0 + 1; }
        public long volume() { return (long) sizeX() * sizeY() * sizeZ(); }
        public boolean has(int x, int y, int z) { return x >= x0 && x <= x1 && y >= y0 && y <= y1 && z >= z0 && z <= z1; }
        public boolean has(BlockPos p) { return has(p.getX(), p.getY(), p.getZ()); }
        public boolean has(Vec3 v, double slack) { return v.x >= x0 - slack && v.x <= x1 + 1 + slack && v.y >= y0 - slack && v.y <= y1 + 1 + slack && v.z >= z0 - slack && v.z <= z1 + 1 + slack; }
        public boolean has(Box o) { return has(o.x0, o.y0, o.z0) && has(o.x1, o.y1, o.z1); }
        public Box move(BlockPos d) { return new Box(x0 + d.getX(), y0 + d.getY(), z0 + d.getZ(), x1 + d.getX(), y1 + d.getY(), z1 + d.getZ()); }
        public Box grow(int n) { return new Box(x0 - n, y0 - n, z0 - n, x1 + n, y1 + n, z1 + n); }
        public AABB aabb() { return new AABB(x0, y0, z0, x1 + 1, y1 + 1, z1 + 1); }
        public Iterable<BlockPos> cells() { return BlockPos.betweenClosed(x0, y0, z0, x1, y1, z1); }
        @Override public String toString() { return x0 + " " + y0 + " " + z0 + " to " + x1 + " " + y1 + " " + z1; }
    }

    /** Every problem found, in plain sentences for the person who made the map. */
    public static final class Invalid extends Exception {
        public final List<String> problems;
        public Invalid(List<String> problems) { super(String.join("; ", problems), null, false, false); this.problems = List.copyOf(problems); }
        public Invalid(String problem) { this(List.of(problem)); }
    }

    /** desk = the lobby format: markers and practice regions instead of match data. */
    public static Manifest parse(String json, boolean desk) throws Invalid {
        if (json.length() > MAX_JSON) throw new Invalid("map.json is larger than 1 MB");
        JsonElement root;
        try { root = JsonParser.parseString(json); } catch (RuntimeException e) { throw new Invalid("map.json is not valid JSON: " + oneLine(e.getMessage())); }
        catch (StackOverflowError e) { throw new Invalid("map.json is nested too deeply"); }
        if (!root.isJsonObject()) throw new Invalid("map.json must be a JSON object");
        List<String> bad = new ArrayList<>();
        Node n = new Node(root.getAsJsonObject(), "", bad);
        if (!n.o.has("format")) throw new Invalid("format is missing, write \"format\": " + FORMAT);
        int f = n.integer("format", FORMAT, Integer.MIN_VALUE, Integer.MAX_VALUE);
        if (bad.isEmpty() && f != FORMAT) throw new Invalid("format " + f + " is not supported, this version of the mod reads format " + FORMAT);
        Manifest m = read(n, desk);
        if (!bad.isEmpty()) throw new Invalid(bad);
        m.consistency(bad, desk);
        if (!bad.isEmpty()) throw new Invalid(bad);
        return m;
    }

    private static Manifest read(Node n, boolean desk) {
        if (desk) n.only("format", "pieces", "bounds", "time", "weather", "practice", "markers", "generator", "dressing");
        else n.only("format", "id", "name", "description", "players", "preview", "pieces", "bounds", "time", "weather", "safe", "spawns", "waiting", "doors", "play", "spectate", "protected", "dressing");
        String id = "", name = "", description = "", preview = "";
        int min = 2, max = 64;
        if (!desk) {
            id = n.text("id", null, 128); if (!id.isEmpty() && (id.indexOf(':') < 1 || ResourceLocation.tryParse(id) == null)) n.bad("id", "must look like author:my_map, lower case letters, digits, _ - . only");
            name = n.text("name", null, 48); description = n.text("description", "", 400); preview = n.text("preview", null, 200); if (!preview.isEmpty()) path(n, "preview", preview, ".png");
            Node p = n.child("players", true); if (p != null) { p.only("min", "max"); min = p.integer("min", 2, 2, 64); max = p.integer("max", 64, 2, 64); if (min > max) n.bad("players", "min is larger than max"); }
        }
        List<Piece> pieces = n.list("pieces", true, MAX_PIECES, e -> { e.only("file", "origin"); String file = e.text("file", null, 200); path(e, "file", file, ".nbt"); return new Piece(file, BlockPos.containing(e.vec("origin", Vec3.ZERO))); });
        Box bounds = n.box("bounds", true), waiting = null, play = null, spectate = null;
        int time = n.integer("time", 6000, 0, 23999);
        Weather weather = n.choice("weather", Weather.CLEAR, Weather.class);
        Spot safe = null; List<Spot> hiders = List.of(), seekers = List.of(), conversions = List.of(); List<Door> doors = List.of(); List<Region> guarded = List.of(), practice = List.of(); Map<String, Spot> markers = new LinkedHashMap<>();
        if (!desk) {
            Node s = n.child("safe", true); if (s != null) { s.only("pos", "yaw"); safe = s.spot(); }
            Node sp = n.child("spawns", true);
            if (sp != null) { sp.only("hiders", "seekers", "conversions"); hiders = sp.list("hiders", true, 256, Node::onlySpot); seekers = sp.list("seekers", true, 64, Node::onlySpot); conversions = sp.list("conversions", true, 64, Node::onlySpot); }
            waiting = n.box("waiting", true); play = n.box("play", true); spectate = n.o.has("spectate") ? n.box("spectate", true) : play;
            doors = n.list("doors", true, 32, e -> { e.only("id", "region", "motion", "sound"); return new Door(e.text("id", null, 64), e.box("region", true), motion(e), e.sound("sound")); });
            guarded = n.list("protected", false, 64, Manifest::region);
        } else {
            practice = n.list("practice", false, 32, Manifest::region);
            Node m = n.child("markers", true);
            if (m != null) for (String k : m.o.keySet()) { Node c = m.child(k, true); if (c != null) markers.put(k, c.onlySpot()); }
        }
        List<Mob> mobs = new ArrayList<>(); List<Prop> props = List.of(); List<Moving> moving = List.of();
        Node d = n.child("dressing", false);
        if (d != null) {
            d.only("mobs", "npcs", "props", "moving");
            mobs.addAll(d.list("mobs", false, 64, e -> mob(e, Behavior.WANDER))); mobs.addAll(d.list("npcs", false, 64, e -> mob(e, Behavior.STAND)));
            props = d.list("props", false, 512, e -> { e.only("type", "pos", "yaw", "nbt"); return new Prop(e.key("type"), e.spot(), e.nbt()); });
            moving = d.list("moving", false, 64, e -> { e.only("id", "region", "motion", "sound", "delay", "open_for", "closed_for"); return new Moving(e.text("id", null, 64), e.box("region", true), motion(e), e.sound("sound"), e.integer("delay", 0, 0, 72000), e.integer("open_for", 200, 20, 72000), e.integer("closed_for", 200, 20, 72000)); });
        }
        return new Manifest(id, name, description, min, max, preview, pieces, bounds, time, weather, safe, hiders, seekers, conversions, waiting, doors, play, spectate, guarded, List.copyOf(mobs), props, moving, markers, practice);
    }

    private static Region region(Node e) { e.only("name", "region"); return new Region(e.text("name", "region", 64), e.box("region", true)); }

    private static Mob mob(Node e, Behavior normal) {
        e.only("type", "name", "pos", "yaw", "area", "behavior", "nbt");
        Behavior b = e.choice("behavior", normal, Behavior.class);
        Box area = e.o.has("area") ? e.box("area", true) : null;
        if (b == Behavior.WANDER && area == null) e.bad("area", "is missing, a wandering mob needs the region it stays in");
        return new Mob(e.key("type"), e.text("name", "", 64), e.spot(), area, b, e.nbt());
    }

    private static Motion motion(Node parent) {
        Node m = parent.child("motion", true);
        if (m == null) return null;
        m.only("type", "direction", "distance", "ticks", "property", "piece");
        Kind k = m.choice("type", null, Kind.class);
        Direction d = k == Kind.SLIDE ? m.choice("direction", null, Direction.class) : null;
        String piece = k == Kind.REPLACE ? m.text("piece", null, 200) : "";
        if (k == Kind.REPLACE) path(m, "piece", piece, ".nbt");
        return new Motion(k, d, m.integer("distance", 0, 0, 32), m.integer("ticks", 40, 1, 1200), m.text("property", "open", 32), piece);
    }

    /** Only plain relative paths inside the package are ever read. */
    private static void path(Node n, String key, String p, String end) {
        if (p.isEmpty()) return;
        if (!p.matches("[a-z0-9_\\-./]+") || p.startsWith("/") || p.contains("..") || p.contains("//")) n.bad(key, "\"" + p + "\" is not allowed, use a path inside the map folder with lower case letters, digits, _ - . /");
        else if (!p.endsWith(end)) n.bad(key, "\"" + p + "\" must end in " + end);
    }

    private void consistency(List<String> bad, boolean desk) {
        if (pieces.isEmpty()) bad.add("pieces is empty, a map needs at least one structure file");
        if (bounds.sizeX() > MAX_SIDE || bounds.sizeZ() > MAX_SIDE || bounds.sizeY() > MAX_HEIGHT || bounds.volume() > MAX_VOLUME)
            { bad.add("bounds " + bounds.sizeX() + "x" + bounds.sizeY() + "x" + bounds.sizeZ() + " is too large, the limit is " + MAX_SIDE + "x" + MAX_HEIGHT + "x" + MAX_SIDE + " and " + MAX_VOLUME + " blocks in total"); return; }
        if (desk) {
            if (!markers.containsKey("spawn")) bad.add("markers.spawn is missing");
            markers.forEach((k, s) -> { if (!bounds.has(s.pos, 0)) bad.add("markers." + k + " is outside bounds"); });
            for (Region r : practice) if (!bounds.has(r.box)) bad.add("practice region " + r.name + " is outside bounds");
        } else {
            if (hiders.isEmpty()) bad.add("spawns.hiders needs at least one spot");
            if (seekers.isEmpty()) bad.add("spawns.seekers needs at least one spot");
            if (conversions.isEmpty()) bad.add("spawns.conversions needs at least one spot for infected players");
            if (doors.isEmpty()) bad.add("doors is empty, the waiting room needs at least one door that opens at release");
            if (!bounds.has(play)) bad.add("play (" + play + ") reaches outside bounds (" + bounds + ")");
            if (!bounds.grow(32).has(spectate)) bad.add("spectate reaches more than 32 blocks outside bounds");
            if (!spectate.has(play)) bad.add("spectate must contain play");
            if (!bounds.has(waiting)) bad.add("waiting (" + waiting + ") reaches outside bounds");
            Set<String> ids = new java.util.HashSet<>();
            for (Door d : doors) { motion(bad, "door " + d.id, d.region, d.motion); if (!ids.add(d.id)) bad.add("two doors or moving features are called " + d.id); }
            for (Moving d : moving) if (!ids.add(d.id)) bad.add("two doors or moving features are called " + d.id);
            for (Region r : guarded) if (!bounds.has(r.box)) bad.add("protected region " + r.name + " is outside bounds");
        }
        for (Moving d : moving) motion(bad, "moving feature " + d.id, d.region, d.motion);
        for (Mob m : mobs) {
            if (!bounds.has(m.at.pos, 0)) bad.add("mob " + m.type + " at " + at(m.at.pos) + " is outside bounds");
            if (m.area != null && !m.area.has(m.at.pos, 0)) bad.add("mob " + m.type + " at " + at(m.at.pos) + " starts outside its own area");
        }
        for (Prop p : props) if (!bounds.has(p.at.pos, 0)) bad.add("prop " + p.type + " at " + at(p.at.pos) + " is outside bounds");
    }

    private void motion(List<String> bad, String what, Box r, Motion m) {
        if (!bounds.has(r)) bad.add(what + " (" + r + ") reaches outside bounds");
        if (r.volume() > MAX_DOOR) bad.add(what + " covers " + r.volume() + " blocks, the limit is " + MAX_DOOR);
        if (m.kind == Kind.SLIDE && m.distance == 0 && size(r, m.direction) > 32) bad.add(what + " slides more than 32 blocks");
    }

    public static int size(Box r, Direction d) { return switch (d.getAxis()) { case X -> r.sizeX(); case Y -> r.sizeY(); case Z -> r.sizeZ(); }; }
    public static String at(Vec3 v) { return num(v.x) + " " + num(v.y) + " " + num(v.z); }
    private static String num(double d) { return d == Math.rint(d) ? Long.toString((long) d) : Double.toString(Math.round(d * 100) / 100.0); }
    private static String oneLine(String s) { return s == null ? "unreadable" : s.lines().findFirst().orElse("unreadable"); }

    /** A JSON object that knows where it is, so every message names the exact field. */
    private record Node(JsonObject o, String at, List<String> bad) {
        String name(String key) { return at.isEmpty() ? key : at + "." + key; }
        void bad(String key, String why) { if (bad.size() < 40) bad.add(name(key) + " " + why); }
        void only(String... keys) { Set<String> k = Set.of(keys); for (String s : o.keySet()) if (!k.contains(s) && !s.startsWith("_")) bad(s, "is not a known field here"); }

        Node child(String key, boolean required) {
            JsonElement e = o.get(key);
            if (e == null) { if (required) bad(key, "is missing"); return null; }
            if (!e.isJsonObject()) { bad(key, "must be an object { }"); return null; }
            return new Node(e.getAsJsonObject(), name(key), bad);
        }
        String text(String key, String normal, int max) {
            JsonElement e = o.get(key);
            if (e == null) { if (normal == null) { bad(key, "is missing"); return ""; } return normal; }
            if (!e.isJsonPrimitive() || !e.getAsJsonPrimitive().isString()) { bad(key, "must be a text in quotes"); return ""; }
            String s = e.getAsString();
            if (s.length() > max) { bad(key, "is longer than " + max + " characters"); return ""; }
            if (normal == null && s.isBlank()) bad(key, "is empty");
            return s;
        }
        String key(String key) { String s = text(key, null, 128); if (!s.isEmpty() && ResourceLocation.tryParse(s) == null) bad(key, "\"" + s + "\" is not a valid id"); return s; }
        String sound(String key) { return o.has(key) ? key(key) : ""; }
        static double number(JsonElement e) { try { double d = e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber() ? e.getAsDouble() : Double.NaN; return Math.abs(d) < 1e7 ? d : Double.NaN; } catch (NumberFormatException x) { return Double.NaN; } }
        int integer(String key, int normal, int lo, int hi) {
            JsonElement e = o.get(key);
            if (e == null) return normal;
            double d = number(e);
            if (d != Math.rint(d)) { bad(key, "must be a whole number"); return normal; }
            if (d < lo || d > hi) { bad(key, "must be between " + lo + " and " + hi + " but is " + (long) d); return normal; }
            return (int) d;
        }
        <E extends Enum<E>> E choice(String key, E normal, Class<E> type) {
            String s = text(key, normal == null ? null : normal.name().toLowerCase(Locale.ROOT), 32);
            for (E e : type.getEnumConstants()) if (e.name().toLowerCase(Locale.ROOT).equals(s)) return e;
            if (!s.isEmpty()) bad(key, "\"" + s + "\" must be one of " + String.join(", ", java.util.Arrays.stream(type.getEnumConstants()).map(e -> e.name().toLowerCase(Locale.ROOT)).toList()));
            return normal;
        }
        Vec3 vec(String key, Vec3 normal) {
            JsonElement e = o.get(key);
            if (e == null) { if (normal == null) bad(key, "is missing"); return normal == null ? Vec3.ZERO : normal; }
            if (e.isJsonArray() && e.getAsJsonArray().size() == 3) {
                JsonArray a = e.getAsJsonArray(); double x = number(a.get(0)), y = number(a.get(1)), z = number(a.get(2));
                if (!Double.isNaN(x + y + z)) return new Vec3(x, y, z);
            }
            bad(key, "must be three numbers [x, y, z]"); return Vec3.ZERO;
        }
        Box box(String key, boolean required) {
            Node b = child(key, required);
            if (b == null) return new Box(0, 0, 0, 0, 0, 0);
            b.only("from", "to");
            BlockPos p = BlockPos.containing(b.vec("from", null)), q = BlockPos.containing(b.vec("to", null));
            return new Box(Math.min(p.getX(), q.getX()), Math.min(p.getY(), q.getY()), Math.min(p.getZ(), q.getZ()), Math.max(p.getX(), q.getX()), Math.max(p.getY(), q.getY()), Math.max(p.getZ(), q.getZ()));
        }
        Spot spot() {
            double yaw = o.has("yaw") ? number(o.get("yaw")) : 0;
            if (Double.isNaN(yaw)) { bad("yaw", "must be a number"); yaw = 0; }
            return new Spot(vec("pos", null), net.minecraft.util.Mth.wrapDegrees((float) yaw));
        }
        Spot onlySpot() { only("pos", "yaw"); return spot(); }
        JsonObject nbt() { Node c = child("nbt", false); return c == null ? new JsonObject() : c.o; }
        <T> List<T> list(String key, boolean required, int max, Function<Node, T> read) {
            JsonElement e = o.get(key);
            if (e == null) { if (required) bad(key, "is missing"); return List.of(); }
            if (!e.isJsonArray()) { bad(key, "must be a list [ ]"); return List.of(); }
            if (e.getAsJsonArray().size() > max) { bad(key, "has more than " + max + " entries"); return List.of(); }
            List<T> out = new ArrayList<>(); int i = 0;
            for (JsonElement x : e.getAsJsonArray()) {
                String where = name(key) + "[" + i++ + "]";
                if (x.isJsonObject()) out.add(read.apply(new Node(x.getAsJsonObject(), where, bad))); else if (bad.size() < 40) bad.add(where + " must be an object { }");
            }
            return List.copyOf(out);
        }
    }
}
