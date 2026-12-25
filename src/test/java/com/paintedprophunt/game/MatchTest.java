package com.paintedprophunt.game;

import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;

import java.util.*;

public final class MatchTest {
    /** Seekers are their round counts, -1 infinite. */
    static final class World implements Match.World {
        int hiders = 2, active, results;
        final List<Integer> seekers = new ArrayList<>(List.of(-1));
        final List<Phase> log = new ArrayList<>();
        final List<Boolean> pauses = new ArrayList<>();
        public int livingHiders() { return hiders; }
        public int livingSeekers() { return seekers.size(); }
        public boolean allEmpty() { return seekers.stream().allMatch(a -> a == 0); }
        public void entered(Phase a, Phase b) { log.add(b); if (b == Phase.RESULTS) results++; }
        public void activeTick() { active++; }
        public void paused(boolean p) { pauses.add(p); }
    }

    static MatchSettings settings(int prepare, int hunt, int ammo) { return new MatchSettings("m", 1, prepare, hunt, ammo, true, 60, 32, ElimMode.FOLLOW, IdentMode.OFF, false, false); }
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static void eq(Object a, Object b, String what) { if (!Objects.equals(a, b)) throw new AssertionError(what + ": expected " + b + " but was " + a); }
    static void ticks(Match m, int n) { for (int i = 0; i < n; i++) m.tick(); }
    static Match hunting(World w, MatchSettings s) { Match m = new Match(w); m.begin(s, false); m.skip(); m.skip(); eq(m.phase(), Phase.HUNT, "hunting"); return m; }

    public static void main(String[] a) {
        clocks(); pauses(); shots(); infection(); roster(); time(); testMode(); draws();
    }

    static void clocks() {
        World w = new World(); Match m = new Match(w);
        check(m.begin(settings(180, 600, 0), false), "begins");
        check(!m.begin(settings(5, 10, 0), false), "no second start");
        eq(m.id(), 1, "one match");
        ticks(m, 3599); eq(m.phase(), Phase.PREPARE, "180 s of preparation");
        ticks(m, 1); eq(m.phase(), Phase.RELEASE, "then the countdown"); eq(m.remaining(), 60, "3 s");
        ticks(m, 59); eq(m.phase(), Phase.RELEASE, "countdown runs"); eq(m.huntTicks(), 0L, "no hunt time yet");
        ticks(m, 1); eq(m.phase(), Phase.HUNT, "released"); eq(m.remaining(), 12000, "full hunt");
        ticks(m, 1200); eq(m.huntTicks(), 1200L, "a minute"); eq(m.remaining(), 10800, "same clock");
        ticks(m, 10799); eq(m.phase(), Phase.HUNT, "last tick pending");
        ticks(m, 1); eq(m.phase(), Phase.RESULTS, "expired"); eq(m.winner(), Role.HIDER, "survivors win"); eq(m.huntTicks(), 12000L, "10 minutes");
        ticks(m, 599); eq(m.phase(), Phase.RESULTS, "30 s of results"); eq(m.huntTicks(), 12000L, "clock stands");
        ticks(m, 1); eq(m.phase(), Phase.LOBBY, "back"); eq(m.winner(), null, "cleared");
        eq(w.log, List.of(Phase.PREPARE, Phase.RELEASE, Phase.HUNT, Phase.RESULTS, Phase.LOBBY), "order"); eq(w.results, 1, "one result");
        m.tick(); check(!m.toLobby() && !m.skip(), "lobby is idle");
        eq(settings(601, 600, 0).prepareSeconds(), 600, "601 clamped"); eq(settings(600, 600, 0).prepareSeconds(), 600, "600 allowed");
        m.begin(settings(600, 600, 0), false); eq(m.remaining(), 12000, "600 s preparation"); eq(m.id(), 2, "ids grow");
    }

    static void pauses() {
        World w = new World(); Match m = hunting(w, settings(5, 60, 0));
        ticks(m, 100); int left = m.remaining(), act = w.active;
        check(m.pause(Match.Pause.SEEKER, true), "seeker pause"); check(m.pause(Match.Pause.ADMIN, true), "admin pause"); check(!m.pause(Match.Pause.ADMIN, true), "twice");
        ticks(m, 500); eq(m.remaining(), left, "frozen"); eq(m.huntTicks(), 100L, "frozen hunt"); eq(w.active, act, "no active ticks"); check(!m.skip(), "no skip while paused");
        check(!m.shot(() -> { throw new AssertionError("spent"); }, null, null), "no shots while paused");
        m.pause(Match.Pause.SEEKER, false); check(m.paused(), "reconnect keeps the admin pause");
        m.pause(Match.Pause.ADMIN, false); check(!m.paused(), "clear"); eq(w.pauses, List.of(true, false), "one pause, one resume");
        m.pause(Match.Pause.SEEKER, true); m.toLobby(); check(!m.paused(), "lobby is never paused"); check(!m.pause(Match.Pause.ADMIN, true), "nothing to pause");
    }

    static void shots() {
        World w = new World(); w.seekers.set(0, 1); w.hiders = 1; Match m = hunting(w, settings(5, 60, 1));
        check(m.shot(() -> w.seekers.set(0, 0), () -> w.hiders--, () -> { throw new AssertionError("no afterlife after victory"); }), "accepted");
        eq(m.winner(), Role.SEEKER, "last bullet, last hider"); eq(w.results, 1, "one result");
        check(!m.shot(() -> {}, null, () -> {}), "late shot"); m.judge(); eq(w.results, 1, "still one");

        World v = new World(); v.seekers.set(0, 1); v.hiders = 1; m = hunting(v, settings(5, 60, 1));
        m.shot(() -> v.seekers.set(0, 0), null, () -> {}); eq(m.winner(), Role.HIDER, "last bullet missed"); eq(v.results, 1, "one result");

        World t = new World(); t.seekers.set(0, 1); t.seekers.add(3); m = hunting(t, settings(5, 60, 3));
        m.shot(() -> t.seekers.set(0, 0), null, () -> {}); eq(m.phase(), Phase.HUNT, "another seeker has rounds");
        t.seekers.remove(1); m.judge(); eq(m.winner(), Role.HIDER, "until that one is gone");

        World x = new World(); m = hunting(x, settings(5, 10, 0)); ticks(m, 200);
        check(!m.shot(() -> { throw new AssertionError("spent"); }, () -> x.hiders = 0, () -> {}), "expired hunt rejects shots"); eq(m.winner(), Role.HIDER, "result stands");
        World p = new World(); m = new Match(p); m.begin(settings(5, 10, 0), false); check(!m.shot(() -> {}, null, () -> {}), "no shots before release");
    }

    static void infection() {
        World w = new World(); w.seekers.set(0, 1); w.hiders = 2; Match m = hunting(w, settings(5, 60, 1));
        List<String> order = new ArrayList<>();
        m.shot(() -> { order.add("spend"); w.seekers.set(0, 0); }, () -> { order.add("eliminate"); w.hiders--; }, () -> { order.add("convert"); w.seekers.add(1); });
        eq(order, List.of("spend", "eliminate", "convert"), "order"); eq(m.phase(), Phase.HUNT, "fresh rounds keep it going");
        m.shot(() -> w.seekers.set(1, 0), null, () -> {}); eq(m.winner(), Role.HIDER, "now everyone is empty");
    }

    static void roster() {
        World w = new World(); Match m = hunting(w, settings(5, 60, 0));
        w.hiders = 0; m.judge(); eq(m.winner(), Role.SEEKER, "all hiders forfeited");
        World v = new World(); m = hunting(v, settings(5, 60, 0)); v.seekers.clear(); m.judge(); eq(m.phase(), Phase.LOBBY, "no seekers, no winner"); eq(v.results, 0, "no result");
        World u = new World(); m = new Match(u); m.begin(settings(5, 60, 0), false); u.hiders = 0; m.judge(); eq(m.phase(), Phase.LOBBY, "nobody left to hide"); eq(u.results, 0, "no result");
    }

    static void time() {
        World w = new World(); Match m = new Match(w);
        eq(m.time(10, false), Match.TimeChange.NO_CLOCK, "lobby");
        m.begin(settings(180, 600, 0), false);
        eq(m.time(600, false), Match.TimeChange.OK, "600"); eq(m.time(601, false), Match.TimeChange.TOO_LONG, "601"); eq(m.time(1, true), Match.TimeChange.TOO_LONG, "over by adding"); eq(m.remaining(), 12000, "unchanged");
        m.skip(); eq(m.time(5, true), Match.TimeChange.NO_CLOCK, "countdown is fixed"); m.skip();
        eq(m.remaining(), 12000, "preparation never touches the hunt"); eq(m.time(Integer.MAX_VALUE, true), Match.TimeChange.TOO_LONG, "no overflow");
        ticks(m, 100); m.time(60, true); eq(m.huntTicks(), 100L, "added time is not survival"); eq(m.remaining(), 13100, "added");
    }

    static void testMode() {
        World w = new World(); w.hiders = 1; w.seekers.clear(); Match m = new Match(w); m.begin(settings(5, 10, 1), true);
        m.judge(); eq(m.phase(), Phase.PREPARE, "alone is fine"); m.skip(); m.skip();
        m.shot(() -> {}, () -> w.hiders = 0, () -> {}); eq(m.phase(), Phase.HUNT, "no victory checks");
        ticks(m, 200); eq(m.phase(), Phase.RESULTS, "the clock still shows results"); eq(m.winner(), null, "nobody won"); check(m.testing(), "still a test");
        m.skip(); check(!m.testing(), "over");
    }

    static void draws() {
        Random r = new Random(5); int[] hits = new int[6];
        for (int i = 0; i < 6000; i++) { List<Integer> d = Match.draw(List.of(0, 1, 2, 3, 4, 5), 2, r); eq(new HashSet<>(d).size(), 2, "distinct"); for (int x : d) hits[x]++; }
        for (int h : hits) check(h > 1800 && h < 2200, "even odds " + Arrays.toString(hits));
        eq(Match.draw(List.of(1), 3, r).size(), 1, "bounded");
        eq(Match.longest(Map.of("a", 4L, "b", 2L, "c", 9L)), "b", "longest connected"); eq(Match.longest(Map.<String, Long>of()), null, "empty server");
    }
}
