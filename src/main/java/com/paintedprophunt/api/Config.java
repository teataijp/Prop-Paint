package com.paintedprophunt.api;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.electronwill.nightconfig.toml.TomlParser;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.MatchSettings;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.ModConfigSpec;

import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * config/paintedprophunt.toml for whoever runs the server. NeoForge writes the file with its comments. The game never looks at the live values but
 * at now(), which changes only when a server starts and with /paint reload in the lobby, so a running match keeps what it began with.
 */
public final class Config {
    private Config() {}
    public static final String FILE = "paintedprophunt.toml";

    /** One consistent reading of the file. Ticks are server ticks, clip bytes and seconds are for one clip. */
    public record Values(MatchSettings lobby, int graceTicks, int resultSeconds, boolean autoOpen, boolean arriveAtLogin, int tauntGapTicks, int clips, int clipBytes, int clipTotalBytes, double clipSeconds) {
        public static final Values DEFAULT = new Values(MatchSettings.DEFAULT, 1200, 30, true, true, 30, 48, 512 << 10, 4 << 20, 6);
    }

    private static final ModConfigSpec.Builder B = new ModConfigSpec.Builder();
    private static final MatchSettings D = MatchSettings.DEFAULT;

    static { B.comment(" What the host panel shows when a NEW session opens. Afterwards the host's own choices are kept with the world.").push("lobby"); }
    private static final ModConfigSpec.ConfigValue<String> MAP = B.comment(" Id of the map.").define("map", D.map(), o -> o instanceof String s && s.length() <= 128);
    private static final ModConfigSpec.IntValue SEEKERS = B.comment(" Seekers per match.").defineInRange("seekers", D.seekers(), 1, 64),
            PREPARE = B.comment(" Preparation in seconds.").defineInRange("preparation", D.prepareSeconds(), 5, MatchSettings.MAX_PREPARE),
            HUNT = B.comment(" Hunt in seconds. Preparation and countdown take nothing from it.").defineInRange("hunt", D.huntSeconds(), 10, MatchSettings.MAX_HUNT),
            AMMO = B.comment(" Shots per seeker, 0 = infinite.").defineInRange("ammo", D.ammo(), 0, MatchSettings.MAX_AMMO);
    private static final ModConfigSpec.BooleanValue TAUNTS = B.comment(" All hiders taunt together on one clock.").define("forced_taunts", D.forcedTaunts());
    private static final ModConfigSpec.IntValue INTERVAL = B.comment(" Seconds between forced taunts.").defineInRange("taunt_interval", D.tauntInterval(), 15, 600),
            RADIUS = B.comment(" How far a taunt is heard, in blocks.").defineInRange("taunt_radius", D.tauntRadius(), 4, 128);
    private static final ModConfigSpec.EnumValue<ElimMode> ELIMINATION = B.comment(" FOLLOW: watch a living player. FREE: fly inside the map. INFECTION: become a seeker with fresh rounds.").defineEnum("elimination", D.elimination());
    private static final ModConfigSpec.EnumValue<IdentMode> IDENT = B.comment(" What hiders see of each other. OFF, LOOK: name when looked at, NAMES: always, OUTLINE: through walls.").defineEnum("hider_identification", D.ident());
    private static final ModConfigSpec.BooleanValue PASTE = B.comment(" Select, copy and paste in the paint editor.").define("copy_and_paste", D.copyPaste()),
            TOGETHER = B.comment(" Hiders may paint each other after asking.").define("painting_teammates", D.collaboration());
    static { B.pop().comment(" The session around the matches.").push("session"); }
    private static final ModConfigSpec.BooleanValue AUTO = B.comment(" Worlds made with the \"Painted Prop Hunt\" preset open the desk by themselves. Off: an operator uses /paint lobby.").define("open_preset_worlds", true),
            ARRIVE = B.comment(" While a session is open, everybody who joins the server arrives on the desk. Off: they stay where they are and use /paint join.", " Preset worlds have no other place, there it is always on.").define("arrive_at_login", true);
    private static final ModConfigSpec.IntValue GRACE = B.comment(" Seconds a disconnected player keeps their place in a match.").defineInRange("disconnect_grace", 60, 10, 600),
            RESULTS = B.comment(" Seconds the results stay when the host does not press Continue.").defineInRange("results", 30, 5, 300);
    static { B.pop().comment(" Taunts. Clips are read from the server's folder paintedprophunt/taunts, see docs/TAUNTS.md.").push("taunts"); }
    private static final ModConfigSpec.DoubleValue GAP = B.comment(" Shortest time between two taunts of the same hider by key, in seconds. Forced taunts ignore it.").defineInRange("manual_gap", 1.5, 0.5, 30);
    private static final ModConfigSpec.IntValue CLIPS = B.comment(" Number of custom clips, 0 = built-in sounds only.").defineInRange("max_clips", 48, 0, 48),
            CLIP_KB = B.comment(" Size of one clip in KB.").defineInRange("max_clip_kb", 512, 16, 512),
            TOTAL_KB = B.comment(" Size of all clips together in KB. Every player downloads them.").defineInRange("max_total_kb", 4096, 16, 4096);
    private static final ModConfigSpec.DoubleValue CLIP_SECONDS = B.comment(" Length of one clip in seconds.").defineInRange("max_clip_seconds", 6.0, 0.5, 6.0);
    static { B.pop(); }
    public static final ModConfigSpec SPEC = B.build();

    private static volatile Values now = Values.DEFAULT;
    public static Values now() { return now; }

    /** Reads the file. Returns a sentence for every value that cannot be used; a number beyond its limits takes the limit, anything else its default. */
    public static List<String> reload() { return reload(FMLPaths.CONFIGDIR.get().resolve(FILE)); }

    public static List<String> reload(Path file) {
        List<String> bad = new ArrayList<>();
        CommentedConfig c = CommentedConfig.inMemory();
        if (Files.isRegularFile(file)) try (Reader r = Files.newBufferedReader(file)) { c = new TomlParser().parse(r); }
        catch (java.io.IOException | RuntimeException e) { return List.of("config/" + FILE + " cannot be read, the earlier values stay: " + e.getMessage()); }
        SPEC.correct(c, (action, path, was, is) -> {
            switch (action) {
                case REPLACE -> bad.add("config/" + FILE + ": " + String.join(".", path) + " = " + was + " is not allowed, using " + is);
                case REMOVE -> bad.add("config/" + FILE + ": " + String.join(".", path) + " is not a known setting");
                default -> {}
            }
        }, null);
        now = read(c);
        return bad;
    }

    private static Values read(UnmodifiableConfig c) {
        MatchSettings s = new MatchSettings(c.get(MAP.getPath()), num(c, SEEKERS), num(c, PREPARE), num(c, HUNT), num(c, AMMO), c.get(TAUNTS.getPath()), num(c, INTERVAL), num(c, RADIUS),
                c.getEnum(ELIMINATION.getPath(), ElimMode.class), c.getEnum(IDENT.getPath(), IdentMode.class), c.get(PASTE.getPath()), c.get(TOGETHER.getPath()));
        return new Values(s, num(c, GRACE) * 20, num(c, RESULTS), c.get(AUTO.getPath()), c.get(ARRIVE.getPath()), (int) Math.round(real(c, GAP) * 20), num(c, CLIPS), num(c, CLIP_KB) << 10, num(c, TOTAL_KB) << 10, real(c, CLIP_SECONDS));
    }
    private static int num(UnmodifiableConfig c, ModConfigSpec.IntValue v) { return c.<Number>get(v.getPath()).intValue(); }
    private static double real(UnmodifiableConfig c, ModConfigSpec.DoubleValue v) { return c.<Number>get(v.getPath()).doubleValue(); }
}
