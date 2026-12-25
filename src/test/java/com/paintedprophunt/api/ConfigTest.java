package com.paintedprophunt.api;

import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.MatchSettings;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public final class ConfigTest {
    private static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] a) throws Exception {
        Path f = Files.createTempFile("pph", ".toml");
        try {
            Files.delete(f); check(Config.reload(f).isEmpty() && Config.now().equals(Config.Values.DEFAULT), "no file: the defaults of the rules, " + Config.now());
            check(Config.now().lobby().equals(MatchSettings.DEFAULT) && Config.now().graceTicks() == 1200 && Config.now().resultSeconds() == 30, "spec values");
            Files.writeString(f, "[lobby]\nseekers = 3\npreparation = 600\nammo = 4\nelimination = \"free\"\ntaunt_radius = 48\n[session]\nresults = 45\n[taunts]\nmanual_gap = 2\nmax_clips = 0\n");
            check(Config.reload(f).isEmpty(), "good file, missing entries are fine"); var v = Config.now();
            check(v.lobby().seekers() == 3 && v.lobby().prepareSeconds() == 600 && v.lobby().ammo() == 4 && v.lobby().elimination() == ElimMode.FREE && v.lobby().tauntRadius() == 48 && v.resultSeconds() == 45 && v.clips() == 0 && v.graceTicks() == 1200, "read " + v); check(v.tauntGapTicks() == 40, "a whole number is a number of seconds too: " + v.tauntGapTicks());
            Files.writeString(f, "[lobby]\npreparation = 601\nelimination = \"NOBODY\"\n[session]\ndisconnect_grace = \"long\"\nresuts = 5\n[taunts]\nmax_clip_kb = 9999\n");
            List<String> bad = Config.reload(f); check(bad.size() == 5, "one sentence each: " + bad); var d = Config.now(); check(d.lobby().prepareSeconds() == 600 && d.lobby().elimination() == ElimMode.FOLLOW && d.graceTicks() == 1200 && d.resultSeconds() == 30 && d.clipBytes() == 512 << 10, "nearest limit, otherwise the default: " + d); check(bad.stream().anyMatch(s -> s.contains("lobby.preparation = 601")), "names the setting");
            Files.writeString(f, "[lobby]\nseekers = 2\n"); Config.reload(f); Files.writeString(f, "[lobby\nseekers = "); check(Config.reload(f).size() == 1 && Config.now().lobby().seekers() == 2, "a broken file changes nothing");
        } finally { Files.deleteIfExists(f); }
    }
}
