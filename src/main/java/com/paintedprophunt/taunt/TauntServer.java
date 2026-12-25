package com.paintedprophunt.taunt;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.*;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.*;

/** Who taunts when, and how the host's own clips reach everybody. Server thread only. */
public final class TauntServer implements GameListener {
    public static final TauntServer INSTANCE = new TauntServer();
    /** Shortest time between two trial taunts. */
    public static final int TRIAL_GAP = 15;
    public static int manualGap() { return Config.now().tauntGapTicks(); }
    static final int WARN = 200;
    /** A camera or a followed body can be this far from the player it belongs to. */
    private static final double EARS = 24;
    /** Clip bytes per tick, for one player and for all together; half of it while a match runs. */
    private static final int EACH = 8 << 10, ALL = 32 << 10;

    private final TauntClock clock = new TauntClock();
    private final RandomSource random = RandomSource.create();
    private final Map<UUID, Integer> last = new HashMap<>();
    /** Whose client shows a countdown right now. */
    private final Set<UUID> warned = new HashSet<>();
    private MinecraftServer server;
    private TauntFolder.Pool pool = TauntFolder.Pool.EMPTY;
    private int version;

    private static final class Delivery { final Deque<TauntFolder.Clip> queue = new ArrayDeque<>(); int offset, asks; }
    private final Map<UUID, Delivery> deliveries = new LinkedHashMap<>();

    private TauntServer() {}

    // ---- pool

    static Path folder(MinecraftServer s) { return s.getServerDirectory().resolve("paintedprophunt").resolve("taunts"); }

    void start(MinecraftServer s) { server = s; load(); }
    void stop() { server = null; pool = TauntFolder.Pool.EMPTY; reset(); deliveries.clear(); }

    private void load() {
        Config.Values c = Config.now();
        pool = TauntFolder.read(folder(server), new TauntFolder.Limits(c.clips(), c.clipBytes(), c.clipTotalBytes(), c.clipSeconds()));
        version++;
        deliveries.clear();
        if (!pool.clips().isEmpty() || !pool.messages().isEmpty()) PaintedPropHunt.LOG.info("Taunts: {} built in, {} from {}", BuiltIn.ALL.size(), pool.clips().size(), folder(server));
        for (String m : pool.messages()) PaintedPropHunt.LOG.warn("{}", m);
    }

    /** Reads the folder again and hands new clips out. Returns what is wrong, empty if all is well. */
    List<String> reload() {
        if (server == null) return List.of();
        if (Services.game.phase() != Phase.LOBBY) return List.of("taunts: can only be read again in the lobby");
        load();
        for (Participant p : Services.game.all()) offer(p);
        return pool.messages();
    }
    public int customClips() { return pool.clips().size(); }

    private void offer(Participant p) {
        ServerPlayer sp = p.player();
        if (sp == null) return;
        deliveries.remove(p.id);
        Net.to(sp, new TauntNet.Pool(version, pool.clips().stream().map(c -> new TauntNet.Entry(c.id(), c.data().length)).toList()));
    }

    void want(ServerPlayer sp, TauntNet.Want w) {
        if (w.pool() != version || w.clips().isEmpty() || Services.game.of(sp) == null) return;
        Delivery d = deliveries.computeIfAbsent(sp.getUUID(), k -> new Delivery());
        if (d.asks++ > 0) return; // one order per offer; a reconnect brings a new offer
        for (TauntFolder.Clip c : pool.clips()) if (w.clips().contains(c.id())) d.queue.add(c);
    }

    private void deliver() {
        if (deliveries.isEmpty()) return;
        boolean match = Services.game.phase().inMatch();
        int each = match ? EACH / 2 : EACH, left = match ? ALL / 2 : ALL;
        List<UUID> served = new ArrayList<>();
        for (var e : deliveries.entrySet()) {
            Delivery d = e.getValue();
            TauntFolder.Clip c = d.queue.peek();
            if (c == null) continue;
            if (left <= 0) break;
            Participant p = Services.game.get(e.getKey());
            ServerPlayer sp = p == null ? null : p.player();
            if (sp == null) { d.queue.clear(); continue; }
            int n = Math.min(each, c.data().length - d.offset);
            Net.to(sp, new TauntNet.Piece(c.id(), d.offset, Arrays.copyOfRange(c.data(), d.offset, d.offset + n)));
            left -= n; d.offset += n;
            if (d.offset >= c.data().length) { d.queue.poll(); d.offset = 0; }
            served.add(e.getKey());
        }
        // whoever was served goes to the end of the line
        if (left <= 0) for (UUID u : served) deliveries.put(u, deliveries.remove(u));
    }

    // ---- taunts

    void ask(ServerPlayer sp, TauntNet.Ask a) {
        GameService g = Services.game;
        Participant p = g.of(sp);
        if (p == null || !g.open() || a.match() != g.matchId() || !Services.maps.isGameLevel(sp.level())) return;
        if (a.trial() ? g.phase() != Phase.LOBBY : !g.mayHide(p)) return;
        int now = sp.server.getTickCount(), before = last.getOrDefault(p.id, Integer.MIN_VALUE / 2);
        if (now - before < (a.trial() ? TRIAL_GAP : manualGap())) return;
        last.put(p.id, now);
        MapService.Desk desk = a.trial() ? Services.maps.desk() : null;
        MapService.Spot spot = desk == null || desk.level() != sp.level() || desk.markers() == null ? null : desk.markers().get("trial_taunts");
        Vec3 at = !a.trial() ? voice(p) : spot != null ? spot.pos().add(0, 1, 0) : sp.position().add(0, 1, 0);
        if (at != null) send(sp.serverLevel(), List.of(note(at)));
    }

    /** Middle of what the hider looks like, where it really stands. */
    private static Vec3 voice(Participant p) {
        Entity b = p.body();
        if (b == null) return null;
        BodyView v = BodyView.of(b);
        return v == null ? b.getBoundingBox().getCenter() : Services.forms.origin(b, v, 1).add(0, Services.forms.height(v) / 2, 0);
    }

    private TauntNet.Note note(Vec3 at) {
        int n = random.nextInt(BuiltIn.ALL.size() + pool.clips().size()), custom = n - BuiltIn.ALL.size();
        UUID clip = custom < 0 ? null : pool.clips().get(custom).id();
        int builtin = clip == null ? n : BuiltIn.insteadOf(clip);
        BuiltIn.Voice v = BuiltIn.ALL.get(builtin);
        return new TauntNet.Note(at.x, at.y, at.z, builtin, clip, v.pitch() + (random.nextFloat() * 2 - 1) * v.spread(), random.nextInt());
    }

    /** Only to those who can hear it: a place nobody near can hear is nobody's business. */
    private static void send(ServerLevel level, List<TauntNet.Note> notes) {
        int radius = Services.game.settings().tauntRadius();
        double reach = (radius + EARS) * (radius + EARS);
        for (Participant p : Services.game.all()) {
            ServerPlayer sp = p.player();
            if (sp == null || sp.level() != level) continue;
            List<TauntNet.Note> near = notes.stream().filter(n -> sp.distanceToSqr(n.x(), n.y(), n.z()) <= reach).toList();
            if (!near.isEmpty()) Net.to(sp, new TauntNet.Play(radius, near));
        }
    }

    @Override public void activeTick() {
        GameService g = Services.game;
        MatchSettings s = g.settings();
        if (g.phase() != Phase.HUNT || !s.forcedTaunts()) return;
        int period = s.tauntInterval() * 20;
        long hunt = g.huntTicks();
        if (clock.due(hunt, period, g.remainingTicks())) {
            Map<Level, List<TauntNet.Note>> notes = new HashMap<>();
            for (Participant p : g.living(Role.HIDER)) {
                Vec3 at = voice(p);
                if (at != null) notes.computeIfAbsent(p.body().level(), k -> new ArrayList<>()).add(note(at));
            }
            notes.forEach((l, n) -> { if (l instanceof ServerLevel sl) send(sl, n); });
        }
        long t = TauntClock.until(hunt, period, g.remainingTicks());
        if (hunt % 20 == 0 || t == WARN) for (Participant p : g.living(Role.HIDER)) warn(p, t);
    }

    /** Clears the warning too, so extended time or a changed clock never leaves one behind. */
    private void warn(Participant p, long ticks) {
        ServerPlayer sp = p.player();
        int show = ticks > 0 && ticks <= WARN ? (int) ticks : -1;
        if (sp == null) { warned.remove(p.id); return; }
        boolean had = show < 0 ? warned.remove(p.id) : !warned.add(p.id);
        if (had || show >= 0) Net.to(sp, new TauntNet.Warn(show));
    }

    // ---- match

    @Override public void phase(Phase from, Phase to) {
        clock.reset();
        for (Participant p : Services.game.all()) warn(p, -1);
    }
    @Override public void eliminated(Elimination e) { warn(e.victim(), -1); }
    @Override public void role(Participant p) { if (!p.livingHider()) warn(p, -1); }
    @Override public void sync(Participant p) {
        offer(p);
        GameService g = Services.game;
        if (g.phase() == Phase.HUNT && g.settings().forcedTaunts() && p.livingHider()) warn(p, TauntClock.until(g.huntTicks(), g.settings().tauntInterval() * 20, g.remainingTicks()));
    }
    @Override public void left(Participant p) { deliveries.remove(p.id); warned.remove(p.id); }
    @Override public void removed(Participant p) { left(p); last.remove(p.id); }
    @Override public void tick() { deliver(); }
    @Override public void reset() { clock.reset(); last.clear(); for (Participant p : Services.game.all()) warn(p, -1); warned.clear(); }
}
