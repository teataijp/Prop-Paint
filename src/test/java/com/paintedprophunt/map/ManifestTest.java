package com.paintedprophunt.map;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.function.Consumer;

/** Manifest parsing without the game: the shipped files are valid, damaged ones are refused with a message that names the field. */
public class ManifestTest {
    static final Path ARENA = Path.of("examples/maps/test_arena/map.json"), DESK = Path.of("src/main/resources/data/paintedprophunt/desk/desk.json");

    public static void main(String[] a) throws Exception {
        Manifest m = Manifest.parse(Files.readString(ARENA), false);
        check(m.id().equals("paintedprophunt:test_arena") && m.doors().size() == 1 && m.moving().size() == 2 && m.mobs().size() == 4 && m.weather() == Manifest.Weather.CLEAR, "test arena");
        check(m.mobs().get(3).behavior() == Manifest.Behavior.STAND && m.mobs().get(0).behavior() == Manifest.Behavior.WANDER, "npcs stand, mobs wander");
        check(Manifest.parse(Files.readString(DESK), true).markers().containsKey("spawn"), "desk");

        bad(o -> o.addProperty("format", 2), "format 2 is not supported"); bad(o -> o.remove("format"), "format is missing"); bad(o -> o.addProperty("format", "1"), "format must be a whole number");
        bad(o -> o.addProperty("id", "No Good"), "id must look like"); bad(o -> o.remove("name"), "name is missing"); bad(o -> o.addProperty("time", 30000), "time must be between 0 and 23999"); bad(o -> o.addProperty("time", 5.5), "time must be a whole number"); bad(o -> o.addProperty("weather", "snow"), "must be one of clear, rain, thunder");
        for (String p : List.of("../x.nbt", "/etc/x.nbt", "a/../../x.nbt", "C:\\x.nbt", "a\\x.nbt", "a//x.nbt", "x\u0000.nbt")) bad(o -> obj(o, "pieces").addProperty("file", p), "is not allowed");
        bad(o -> obj(o, "pieces").addProperty("file", "x.zip"), "must end in .nbt"); bad(o -> o.addProperty("preview", "../../secret.png"), "preview"); bad(o -> o.add("pieces", new JsonArray()), "pieces is empty");
        bad(o -> obj(o, "pieces").add("origin", arr("[1,2]")), "pieces[0].origin must be three numbers"); bad(o -> obj(o, "pieces").add("origin", arr("[1,2,1e300]")), "three numbers"); bad(o -> obj(o, "doors").getAsJsonObject("motion").addProperty("type", "spin"), "doors[0].motion.type");
        bad(o -> obj(o, "doors").getAsJsonObject("motion").remove("direction"), "doors[0].motion.direction is missing"); bad(o -> o.getAsJsonObject("bounds").add("to", arr("[9000,10,10]")), "too large"); bad(o -> o.getAsJsonObject("play").add("to", arr("[80,10,10]")), "reaches outside bounds");
        bad(o -> o.getAsJsonObject("spawns").add("conversions", new JsonArray()), "conversions needs at least one"); bad(o -> o.getAsJsonObject("players").addProperty("min", 40), "min is larger than max"); bad(o -> o.getAsJsonObject("dressing").getAsJsonArray("mobs").get(0).getAsJsonObject().remove("area"), "mobs[0].area is missing");
        bad(o -> o.add("bounds", arr("[1]")), "bounds must be an object"); bad(o -> o.addProperty("wether", 1), "wether is not a known field");
        scenery();
        for (String s : List.of("", "[]", "{", "null", "{\"format\":1}", "[".repeat(100000))) refuse(s, "");
        // no input may escape as anything but Invalid: replace every value of the sample by junk
        JsonObject root = JsonParser.parseString(Files.readString(ARENA)).getAsJsonObject(); int n = 0;
        for (String k : List.copyOf(root.keySet())) for (JsonElement junk : new JsonElement[]{com.google.gson.JsonNull.INSTANCE, arr("[]"), arr("[null]"), arr("[[[]]]"), new JsonObject(), new com.google.gson.JsonPrimitive("x"), new com.google.gson.JsonPrimitive(-7), new com.google.gson.JsonPrimitive(true)}) {
            JsonObject o = root.deepCopy(); o.add(k, junk); try { Manifest.parse(o.toString(), false); } catch (Manifest.Invalid e) { n++; check(!e.problems.isEmpty(), "problems"); }
        }
        check(n > 100, "junk refused " + n);
        check(new Manifest.Box(0, 0, 0, 1, 1, 1).volume() == 8 && new Manifest.Box(0, 0, 0, 1, 1, 1).has(new Manifest.Box(1, 1, 1, 1, 1, 1)), "box");
    }

    static void scenery() throws Exception {
        JsonObject o = JsonParser.parseString(Files.readString(ARENA)).getAsJsonObject(), x = JsonParser.parseString(Files.readString(Path.of("src/dev/resources/scenery_demo/extra.json"))).getAsJsonObject(); for (String k : x.keySet()) o.add(k, x.get(k));
        var d = Manifest.parse(o.toString(), false).decor(); check(d.pieces().size() == 10 && d.texts().size() == 4 && d.canvases().size() == 2 && d.ropes().size() == 1, "scenery"); check(!d.pieces().get(9).solid() && d.pieces().get(4).sway().axis() == com.paintedprophunt.scenery.Sway.Axis.Z, "piece fields");
        check(d.texts().get(3).shown(com.paintedprophunt.core.Phase.HUNT) && !d.texts().get(3).shown(com.paintedprophunt.core.Phase.RELEASE) && d.texts().get(0).outline() == 0xFF2B2440, "text fields"); check(d.canvases().get(0).right().z == 1, "right of a picture that looks west is south");
        String one = "{\"mesh\":\"a/b\",\"pos\":[1,5,1]%s}", text = "{\"text\":\"Hi\",\"pos\":[1,5,1]%s}", can = "{\"id\":\"p\",\"corner\":[5,5,5],\"facing\":\"north\",\"w\":2,\"h\":2,\"texture\":\"a/b\"%s}";
        for (String[] t : new String[][]{{"scenery", one.replace("a/b", "../b"), "must look like my_map/name"}, {"scenery", one.replace("a/b", "b"), "must look like"}, {"scenery", String.format(one, ",\"scale\":0"), "scenery[0].scale must be between 0.05 and 32"}, {"scenery", String.format(one, ",\"yaw\":\"x\""), "scenery[0].yaw must be a number"}, {"scenery", one.replace("[1,5,1]", "[900,5,1]"), "more than 48 blocks outside"},
                {"scenery", String.format(one, ",\"motion\":{\"type\":\"dance\"}"), "must be one of none, spin"}, {"scenery", String.format(one, ",\"motion\":{\"type\":\"spin\",\"speed\":3}"), "motion.speed is not a known field"}, {"scenery", String.format(one, ",\"motion\":{\"type\":\"swing\",\"seconds\":0}"), "motion.seconds must be between"}, {"texts", String.format(text, ",\"color\":\"red\""), "must be a colour"}, {"texts", String.format(text, ",\"phases\":[\"night\"]"), "known are lobby"},
                {"texts", String.format(text, ",\"style\":\"comic\""), "must be one of hand, bold, marker"}, {"canvases", can.replace("north", "up"), "must be north, south"}, {"canvases", can.replace("\"w\":2", "\"w\":2.03"), "multiple of 1/16"}, {"canvases", can.replace("[5,5,5]", "[0,5,5]"), "reaches outside bounds"}, {"canvases", can.replace("%s", "") + "," + can, "two canvases are called p"}, {"ropes", "{\"from\":[1,1,1],\"to\":[1,2,2]}", "without volume"}, {"ropes", "{\"from\":[1,1,1],\"to\":[99,2,2]}", "outside bounds"}})
            bad(j -> j.add(t[0], arr("[" + t[1].replace("%s", "") + "]")), t[2]);
    }

    static JsonObject obj(JsonObject o, String list) { return o.getAsJsonArray(list).get(0).getAsJsonObject(); }
    static JsonArray arr(String s) { return JsonParser.parseString(s).getAsJsonArray(); }
    static void bad(Consumer<JsonObject> edit, String want) throws Exception { JsonObject o = JsonParser.parseString(Files.readString(ARENA)).getAsJsonObject(); edit.accept(o); refuse(o.toString(), want); }
    static void refuse(String json, String want) { try { Manifest.parse(json, false); } catch (Manifest.Invalid e) { check(e.getMessage().contains(want), "wanted \"" + want + "\" but got " + e.getMessage()); return; } check(false, "accepted, wanted " + want); }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
}
