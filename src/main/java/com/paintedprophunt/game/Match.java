package com.paintedprophunt.game;

import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.random.RandomGenerator;

/** Phases, clocks, pauses and victory, free of Minecraft. The world does the moving; this class decides when and who won, once per match. */
public final class Match {
    public enum Pause { ADMIN, SEEKER }
    public enum TimeChange { OK, NO_CLOCK, TOO_LONG, TOO_SHORT }

    public interface World {
        int livingHiders();
        /** Seats, connected or in their disconnect grace. */
        int livingSeekers();
        /** No living seeker has a round left. Only asked with limited ammunition. */
        boolean allEmpty();
        /** The phase is already "to". */
        void entered(Phase from, Phase to);
        void activeTick();
        void paused(boolean paused);
    }

    public static final int RELEASE_TICKS = 60;
    /** Set before begin(). */
    int resultSeconds = 30;
    private final World world;
    private final EnumSet<Pause> pauses = EnumSet.noneOf(Pause.class);
    private Phase phase = Phase.LOBBY;
    private MatchSettings settings = MatchSettings.DEFAULT;
    private int id, remaining;
    private long hunt;
    private boolean testing;
    private Role winner;

    public Match(World world) { this.world = world; }

    public Phase phase() { return phase; }
    public MatchSettings settings() { return settings; }
    public int id() { return id; }
    public int remaining() { return remaining; }
    public long huntTicks() { return hunt; }
    public boolean testing() { return testing; }
    public Role winner() { return winner; }
    public boolean paused() { return !pauses.isEmpty(); }
    public boolean paused(Pause why) { return pauses.contains(why); }

    public boolean begin(MatchSettings s, boolean test) {
        if (phase != Phase.LOBBY) return false;
        settings = s; testing = test; id++; hunt = 0; winner = null; pauses.clear();
        go(Phase.PREPARE, s.prepareSeconds() * 20);
        return true;
    }

    public void tick() {
        if (phase == Phase.LOBBY || paused()) return;
        Phase was = phase;
        int match = id;
        if (phase == Phase.HUNT) hunt++;
        remaining--;
        world.activeTick();
        if (phase == was && id == match && remaining <= 0) advance();
    }

    /** One step along the normal path, as if the clock had run out. */
    public boolean skip() {
        if (phase == Phase.LOBBY || paused()) return false;
        advance();
        return true;
    }

    private void advance() {
        switch (phase) {
            case PREPARE -> go(Phase.RELEASE, RELEASE_TICKS);
            case RELEASE -> { hunt = 0; go(Phase.HUNT, settings.huntSeconds() * 20); }
            case HUNT -> finish(Role.HIDER);
            case RESULTS -> toLobby();
            case LOBBY -> {}
        }
    }

    /**
     * One accepted shot. eliminate is null for a miss. Afterwards: no hider left, seekers win; otherwise afterlife (infection conversion with
     * its fresh rounds, or spectating) happens before the ammunition check.
     */
    public boolean shot(Runnable spend, Runnable eliminate, Runnable afterlife) {
        if (phase != Phase.HUNT || paused()) return false;
        spend.run();
        if (eliminate != null) {
            eliminate.run();
            if (!testing && world.livingHiders() == 0) { finish(Role.SEEKER); return true; }
            afterlife.run();
        }
        judge();
        return true;
    }

    /** Victory check after anything that changed the roster. Without seekers, or without hiders before the hunt, there is no contest and no winner. */
    public void judge() {
        if (testing || !phase.playing()) return;
        if (world.livingSeekers() == 0 || phase != Phase.HUNT && world.livingHiders() == 0) toLobby();
        else if (phase != Phase.HUNT) return;
        else if (world.livingHiders() == 0) finish(Role.SEEKER);
        else if (!settings.infiniteAmmo() && world.allEmpty()) finish(Role.HIDER);
    }

    private void finish(Role by) {
        if (phase != Phase.HUNT) return;
        winner = testing ? null : by;
        unpause();
        go(Phase.RESULTS, resultSeconds * 20);
    }

    /** Safe to call at any time. winner() and testing() still describe the old match while the world cleans up. */
    public boolean toLobby() {
        if (phase == Phase.LOBBY) return false;
        unpause();
        go(Phase.LOBBY, 0);
        if (phase == Phase.LOBBY) { winner = null; testing = false; }
        return true;
    }

    private void unpause() { boolean was = paused(); pauses.clear(); if (was) world.paused(false); }

    /** The two reasons are independent; clearing one leaves the other. Returns whether this reason changed. */
    public boolean pause(Pause why, boolean on) {
        if (on && !phase.playing()) return false;
        boolean was = paused();
        if (!(on ? pauses.add(why) : pauses.remove(why))) return false;
        if (was != paused()) world.paused(paused());
        return true;
    }

    /** Longest the current clock may show, in seconds. 0 = this phase has no adjustable clock. */
    public int limit() {
        return switch (phase) { case PREPARE -> MatchSettings.MAX_PREPARE; case HUNT -> MatchSettings.MAX_HUNT; case RESULTS -> resultSeconds; default -> 0; };
    }

    public TimeChange time(long seconds, boolean add) {
        if (limit() == 0) return TimeChange.NO_CLOCK;
        long t = seconds * 20 + (add ? remaining : 0);
        if (t < 1) return TimeChange.TOO_SHORT;
        if (t > limit() * 20L) return TimeChange.TOO_LONG;
        remaining = (int) t;
        return TimeChange.OK;
    }

    private void go(Phase to, int ticks) {
        Phase from = phase;
        phase = to; remaining = ticks;
        world.entered(from, to);
    }

    /** n distinct entries, every one equally likely. */
    public static <T> List<T> draw(Collection<T> from, int n, RandomGenerator random) {
        List<T> l = new java.util.ArrayList<>(from);
        for (int i = 0; i < Math.min(n, l.size()); i++) java.util.Collections.swap(l, i, i + random.nextInt(l.size() - i));
        return List.copyOf(l.subList(0, Math.min(n, l.size())));
    }

    /** Host succession: the smallest connection serial has been here longest without a break. Null when nobody is connected. */
    public static <T> T longest(Map<T, Long> connectedSince) {
        return connectedSince.entrySet().stream().min(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse(null);
    }
}
