package com.paintedprophunt.game;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.*;
import com.paintedprophunt.core.*;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

/**
 * The session: who is in it, who is host, what happens to them when the match changes. Clocks and victory are decided by Match.
 * Server thread only, except listen().
 */
public final class Engine implements GameService, Match.World {
    public static final Engine INSTANCE = new Engine();

    private final List<GameListener> listeners = new CopyOnWriteArrayList<>();
    private final RandomSource random = RandomSource.create();
    private Match match = new Match(this);
    private MinecraftServer server;
    private Store store;
    private boolean open, wantOpen, preset;
    private final Map<UUID, Person> people = new LinkedHashMap<>();
    private UUID host;
    private long connections;

    private MapService.Arena arena;
    /** Identifies the arena request under way, 0 = none. */
    private int loading, requests;
    private MatchSettings chosen;
    private UUID tester;
    private Role testRole = Role.HIDER;

    private int serial;
    /** Everyone who played as a hider, in the order they became one, and their frozen final forms. */
    private final Set<UUID> billing = new LinkedHashSet<>();
    private final Map<UUID, Snapshot> finals = new HashMap<>();
    private List<byte[]> resultBytes = List.of();

    private final Set<Person> dirty = new LinkedHashSet<>();
    private final List<UUID> gone = new ArrayList<>();
    private boolean stateDirty, settingsDirty;
    private List<Component> problems = List.of();
    private int ticks, openTries;

    private Engine() {}

    // ------------------------------------------------------------------ server life

    void started(MinecraftServer s) {
        server = s;
        for (String bad : Config.reload()) PaintedPropHunt.LOG.warn(bad);
        store = Store.of(s);
        preset = Services.maps.isPresetWorld(s);
        wantOpen = preset && Config.now().autoOpen() || store.open; openTries = 0;
        if (wantOpen) safely("desk", () -> Services.maps.desk()); // nobody is here yet who would notice the pause
    }

    /** The world goes down: drop match state, leave the players' files as they are; login sorts them out. */
    void stopping() {
        if (open) { cancelLoading(); guard(GameListener::reset); for (Person p : people.values()) removeStandin(p); try { Services.maps.discard(); } catch (RuntimeException e) { oops("discard", e); } }
        people.clear(); dirty.clear(); gone.clear(); billing.clear(); finals.clear(); resultBytes = List.of();
        host = null; arena = null; open = wantOpen = false; loading = 0; match = new Match(this); server = null; store = null; problems = List.of(); lastSettings = null;
    }

    /** Null on success, else why not. */
    Component open(ServerPlayer first) {
        if (open) return null;
        if (!Services.maps.deskSettled()) {
            if (first != null) { store.out.remove(first.getUUID()); store.setDirty(); }
            wantOpen = true; openTries = 0;
            return text("opening");
        }
        if (Services.maps.desk() == null) return text("no_desk");
        open = true; wantOpen = false;
        if (!store.open) store.settings = Config.now().lobby();
        store.open = true; store.setDirty();
        if (first != null) { store.out.remove(first.getUUID()); join(first); }
        for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) if (arrives(p)) join(p);
        return null;
    }

    Component close() {
        if (!open) return text("closed");
        if (preset) return text("preset");
        endToLobby();
        host = null;
        for (Person p : List.copyOf(people.values())) leave(p);
        guard(GameListener::reset);
        open = false; store.open = false; store.out.clear(); store.setDirty();
        people.clear(); host = null;
        return null;
    }

    // ------------------------------------------------------------------ roster

    void login(ServerPlayer p) {
        if (server == null) return;
        if (open && arrives(p)) join(p);
        else if (open && !store.out.contains(p.getUUID())) p.sendSystemMessage(text("invited"));
        else if (Baggage.held(p) && !wantOpen) safely("restore " + p.getScoreboardName(), () -> Baggage.restore(p));
    }

    /** Whoever was in the session, by their stored belongings or their seat, always comes back to it. */
    private boolean arrives(ServerPlayer p) { return !store.out.contains(p.getUUID()) && (Config.now().arriveAtLogin() || preset || Baggage.held(p) || people.containsKey(p.getUUID())); }

    /** Enters or re-enters the session. */
    void join(ServerPlayer who) {
        Person p = people.get(who.getUUID());
        if (p != null && p.connected) return;
        // Somebody on the death screen has no body to move: respawn them first, as their own button would.
        // Somebody in the credits after the dragon has not died and keeps everything.
        if (who.wonGame) { who.wonGame = false; who = who.connection.player = server.getPlayerList().respawn(who, true, Entity.RemovalReason.CHANGED_DIMENSION); }
        else if (who.isDeadOrDying() || who.isRemoved()) {
            who = who.connection.player = server.getPlayerList().respawn(who, false, Entity.RemovalReason.KILLED);
            if (server.isHardcore()) who.setGameMode(GameType.SPECTATOR);
        }
        ServerPlayer sp = who;
        boolean back = p != null;
        if (!back) people.put(sp.getUUID(), p = new Person(server, sp.getUUID(), sp.getScoreboardName()));
        gone.remove(p.id);
        StandIn body = p.standin;
        p.connected = true; p.since = ++connections; p.frozen = null;
        Person me = p;
        safely("join " + p.name, () -> {
            Baggage.store(sp);
            if (back && me.alive && body != null) {
                if (!body.isRemoved()) body.discard();
                Baggage.move(sp, arena.level(), new MapService.Spot(body.position(), body.getYRot()));
                sp.setXRot(body.getXRot()); sp.setYBodyRot(body.getVisualRotationYInDegrees()); sp.setYHeadRot(body.getYHeadRot());
                sp.connection.teleport(sp.getX(), sp.getY(), sp.getZ(), body.getYRot(), body.getXRot());
                if (sp.gameMode.getGameModeForPlayer() != GameType.ADVENTURE) sp.setGameMode(GameType.ADVENTURE);
                if (paused()) me.frozen = sp.position();
            } else if (match.phase() == Phase.LOBBY) toDesk(me);
            else {
                Baggage.strip(sp, GameType.SPECTATOR);
                Baggage.move(sp, arena.level(), body == null ? arena.safe() : new MapService.Spot(body.position(), body.getYRot()));
                if (!back) Services.forms.resetForm(me);
            }
        });
        p.standin = null;
        if (host == null) setHost(p, false);
        greet(p);
        if (p.unequipped) { p.unequipped = false; safely("equip", () -> Services.seekers.equip(me)); }
        guard(l -> l.sync(me));
        changed(p);
        seats();
    }

    /** Full state for one client, in the order it needs it. */
    private void greet(Person p) {
        ServerPlayer sp = p.player();
        Net.to(sp, state(p));
        Net.to(sp, new GameNet.Settings(settings(), problems));
        List<BodyView> all = people.values().stream().map(Person::view).toList();
        for (int i = 0; i == 0 || i < all.size(); i += 8) Net.to(sp, new GameNet.Bodies(i == 0, all.subList(i, Math.min(all.size(), i + 8)), List.of()));
        if (match.phase() == Phase.RESULTS) sendResults(p);
        settingsDirty = true; lastSettings = null;
    }

    void logout(ServerPlayer sp) {
        Person p = open ? people.get(sp.getUUID()) : null;
        if (p == null || !p.connected) return;
        if (match.phase() == Phase.LOBBY) remove(p);
        else {
            if (p.alive && match.phase().playing()) { p.standin = StandIn.of(sp); sp.serverLevel().addFreshEntity(p.standin); }
            p.connected = false; p.grace = Config.now().graceTicks(); p.frozen = null;
            guard(l -> l.left(p));
            safely("close editors", () -> Services.paint.closeEditors(p));
            changed(p);
        }
        if (p.id.equals(host)) succeed();
        seats();
    }

    /** The slot is given up for good. Follow with judge(). */
    private void remove(Person p) {
        if (p.alive && p.role == Role.HIDER && match.phase().playing()) lifeOver(p, false);
        p.alive = false;
        safely("unlock", () -> Services.forms.unlock(p));
        safely("close editors", () -> Services.paint.closeEditors(p));
        removeStandin(p);
        p.connected = false;
        people.remove(p.id); dirty.remove(p); gone.add(p.id);
        guard(l -> l.removed(p));
        settingsDirty = true;
    }

    private void removeStandin(Person p) { if (p.standin != null) { p.standin.discard(); p.standin = null; } }

    /** /paint leave: out of the session, everything returned. */
    void leave(Person p) {
        ServerPlayer sp = p.player();
        p.practice = false;
        if (sp != null) {
            if (p.alive && p.role == Role.HIDER && match.phase().playing()) lifeOver(p, false);
            p.alive = false; p.role = Role.SPECTATOR;
            safely("leave form", () -> { Services.forms.unlock(p); Services.seekers.unequip(p); Services.forms.resetForm(p); });
        }
        remove(p);
        if (sp != null) {
            Net.to(sp, new GameNet.State(0, Phase.LOBBY, 0, 0, 0, Component.empty(), Optional.empty()));
            safely("restore " + p.name, () -> Baggage.restore(sp));
        }
        if (p.id.equals(host)) succeed();
        match.judge();
        seats();
    }

    private void succeed() {
        Map<UUID, Long> since = new HashMap<>();
        for (Person p : people.values()) if (p.connected) since.put(p.id, p.since);
        UUID next = Match.longest(since);
        host = null;
        if (next != null) setHost(people.get(next), true);
    }

    void setHost(Person p, boolean announce) {
        host = p.id; stateDirty = true;
        PaintedPropHunt.LOG.info("Host is now {}", p.name);
        if (announce) say(text("host.now", p.name));
    }

    // ------------------------------------------------------------------ match

    /** What the host has to fix first. */
    private List<Component> findProblems(MatchSettings s, boolean test) {
        List<Component> out = new ArrayList<>();
        int n = (int) people.values().stream().filter(p -> p.connected).count();
        if (!test) {
            if (n < 2) out.add(text("problem.players", n));
            else if (s.seekers() >= n) out.add(text("problem.seekers", s.seekers(), n, n - 1));
        }
        MapService.Info m = Services.maps.info(s.map());
        if (m == null) out.add(text("problem.map_missing", s.map()));
        else if (m.problem() != null) out.add(text("problem.map", m.name(), m.problem()));
        return out;
    }

    /** Asks for an arena; the match itself begins when it stands. Null when under way, else the reason. */
    Component start(ServerPlayer by, boolean test, Role as) {
        if (!open) return text("closed");
        if (match.phase() != Phase.LOBBY) return text("running");
        if (loading != 0) return text("loading");
        MatchSettings s = store.settings;
        List<Component> bad = findProblems(s, test);
        if (!bad.isEmpty()) return joined(bad);
        int ticket = loading = ++requests;
        chosen = s; tester = test ? by == null ? firstConnected() : by.getUUID() : null; testRole = as;
        stateDirty = true;
        PaintedPropHunt.LOG.info("{} started a {} on {}: {}", by == null ? "Server" : by.getScoreboardName(), test ? "test" : "match", s.map(), s);
        try { Services.maps.prepare(s.map(), (a, why) -> arenaDone(ticket, a, why)); }
        catch (RuntimeException e) { oops("prepare", e); arenaDone(ticket, null, e.toString()); }
        return null;
    }

    private UUID firstConnected() { return people.values().stream().filter(p -> p.connected).map(p -> p.id).findFirst().orElse(null); }

    private void arenaDone(int ticket, MapService.Arena a, String why) {
        if (ticket != loading) {
            if (loading == 0 && match.phase() == Phase.LOBBY && server != null && a != null) safely("discard", () -> Services.maps.discard());
            return;
        }
        loading = 0; stateDirty = true;
        List<Component> bad = new ArrayList<>();
        if (a == null) bad.add(Component.literal(why == null ? "?" : why));
        else {
            bad.addAll(findProblems(chosen, tester != null));
            if (a.hiders().isEmpty() || a.seekers().isEmpty()) bad.add(text("problem.spots"));
            if (tester != null && (people.get(tester) == null || !people.get(tester).connected)) bad.add(text("problem.tester"));
        }
        if (!bad.isEmpty()) {
            safely("discard", () -> Services.maps.discard());
            say(text("start_failed", joined(bad)).withStyle(net.minecraft.ChatFormatting.RED));
            return;
        }
        arena = a;
        match.resultSeconds = Config.now().resultSeconds();
        match.begin(chosen, tester != null);
    }

    private boolean cancelLoading() {
        if (loading == 0) return false;
        loading = 0; stateDirty = true;
        safely("discard", () -> Services.maps.discard());
        return true;
    }

    private void castRoles() {
        serial = 0; billing.clear(); finals.clear(); resultBytes = List.of();
        List<Person> all = new ArrayList<>(people.values());
        for (Person p : all) clean(p);
        List<Person> pool = new ArrayList<>(all);
        Set<Person> seekers = new HashSet<>();
        Person t = tester == null ? null : people.get(tester);
        if (t != null) { pool.remove(t); if (testRole == Role.SEEKER) seekers.add(t); }
        java.util.random.RandomGenerator r = new java.security.SecureRandom();
        seekers.addAll(Match.draw(pool, t == null ? match.settings().seekers() : Math.min(match.settings().seekers() - seekers.size(), pool.size()), r));
        List<MapService.Spot> hs = Match.draw(arena.hiders(), arena.hiders().size(), r), ss = arena.seekers();
        int h = 0, s = 0;
        for (Person p : Match.draw(all, all.size(), r)) {
            if (p == t && testRole == Role.SPECTATOR) spectate(p, arena.safe());
            else if (seekers.contains(p)) cast(p, Role.SEEKER, ss.get(s++ % ss.size()));
            else cast(p, Role.HIDER, hs.get(h++ % hs.size()));
        }
    }

    /** Lobby leftovers off: practice paint, forms, flags. */
    private void clean(Person p) {
        p.practice = false; p.wasHider = false; p.survivedTicks = -1; p.ammo = -1; p.prone = false; p.unequipped = false; p.follow = null; p.frozen = null;
        p.role = Role.SPECTATOR; p.alive = false;
        safely("clean", () -> { Services.paint.closeEditors(p); Services.paint.clear(p); });
    }

    /** Puts someone into a playing role with everything that belongs to it. Works for stand-ins too. */
    private void cast(Person p, Role role, MapService.Spot at) {
        safely("unlock", () -> Services.forms.unlock(p));
        p.role = role; p.alive = true; p.prone = false; p.follow = null;
        p.ammo = role == Role.SEEKER && !match.settings().infiniteAmmo() ? match.settings().ammo() : -1;
        if (role == Role.HIDER) { p.wasHider = true; billing.add(p.id); if (!finals.containsKey(p.id) || match.testing()) { finals.remove(p.id); p.survivedTicks = -1; } }
        ServerPlayer sp = p.player();
        if (sp != null) {
            MapService.Spot spot = near(sp, arena.level(), arena.waiting().contains(at.pos()) ? arena.waiting() : arena.play(), at, role == Role.SEEKER ? 1.5f : 0.5f);
            safely("place " + p.name, () -> { Baggage.strip(sp, GameType.ADVENTURE); Baggage.move(sp, arena.level(), spot); });
            p.frozen = paused() ? spot.pos() : null;
        } else if (p.standin != null) {
            float k = role == Role.SEEKER ? 1.5f : 0.5f;
            p.standin.setPose(net.minecraft.world.entity.Pose.STANDING);
            p.standin.size(0.6f * k, 1.8f * k, 1.62f * k);
            p.standin.place(at.pos(), at.yaw());
        }
        safely("form", () -> Services.forms.resetForm(p));
        if (role != Role.SEEKER) p.unequipped = false;
        else if (sp == null) p.unequipped = true;
        else safely("equip", () -> Services.seekers.equip(p));
        guard(l -> l.role(p));
        changed(p);
    }

    /** Out of play until the lobby. Role stays what it was, so the client can say what happened. */
    private void spectate(Person p, MapService.Spot at) {
        p.alive = false; p.prone = false; p.follow = null; p.frozen = null; p.unequipped = false;
        ServerPlayer sp = p.player();
        if (sp != null) safely("spectate " + p.name, () -> {
            Services.seekers.unequip(p);
            Baggage.strip(sp, GameType.SPECTATOR);
            if (at != null) Baggage.move(sp, arena.level(), at);
        });
        removeStandin(p);
        safely("form", () -> Services.forms.resetForm(p));
        guard(l -> l.role(p));
        changed(p);
    }

    /** Fixes survival, visibility and final form of a hider's first life. Must run while the body still stands. */
    private Snapshot lifeOver(Person p, boolean survivor) {
        Snapshot old = finals.get(p.id);
        long survived = match.huntTicks();
        double[] seen = {0};
        safely("view time", () -> seen[0] = Services.view.viewTicks(p.id));
        Painting[] art = {null};
        safely("freeze paint", () -> { art[0] = Services.paint.freeze(p); Services.paint.closeEditors(p); });
        Entity b = p.connected ? p.player() : p.standin;
        Snapshot s = new Snapshot(p.id, p.name, p.appearance, art[0] == null ? new Painting() : art[0], b == null ? 0 : b.getVisualRotationYInDegrees(), survived, Math.clamp(seen[0], 0, survived), survivor, pose(p, b));
        if (old == null) { finals.put(p.id, s); p.survivedTicks = survived; }
        return s;
    }

    /** What others saw: a locked body or a block shows neither where its player looks nor how they walked. */
    private static FinalPose pose(Person p, Entity b) {
        if (b == null || p.lock.isPresent() || p.appearance.kind() == Appearance.Kind.BLOCK) return FinalPose.NONE;
        return new FinalPose(b.getYHeadRot() - b.getVisualRotationYInDegrees(), b.getXRot(), p.connected ? p.walk.position() : 0, p.connected ? p.walk.speed() : 0);
    }

    @Override public void resolveShot(Participant by, Participant victim, Vec3 hit, Vec3 dir) {
        if (!(by instanceof Person shooter) || people.get(shooter.id) != shooter || !shooter.livingSeeker() || !shooter.connected || shooter.ammo == 0) return;
        Person v = victim instanceof Person x && people.get(x.id) == x && x.livingHider() ? x : null;
        boolean[] settled = {v == null};
        match.shot(() -> { if (shooter.ammo > 0) shooter.ammo--; }, v == null ? null : () -> {
            Entity b = v.connected ? v.player() : v.standin;
            Vec3 at = b == null ? hit : b.position();
            float yaw = b == null ? 0 : b.getYRot();
            float[] height = {1};
            safely("height", () -> height[0] = Services.forms.height(v.view()));
            Snapshot s = lifeOver(v, false);
            v.alive = false;
            com.paintedprophunt.api.Lock lock = v.lock.orElse(null);
            safely("unlock", () -> Services.forms.unlock(v));
            Elimination e = new Elimination(++serial, v, shooter, s, at, yaw, height[0], hit, dir.normalize(), lock);
            guard(l -> l.eliminated(e));
            changed(v);
        }, () -> {
            settled[0] = true;
            if (match.settings().elimination() == ElimMode.INFECTION) cast(v, Role.SEEKER, roomiest(arena.conversions().isEmpty() ? arena.seekers() : arena.conversions()));
            else spectate(v, null);
        });
        if (!settled[0] && !v.alive && match.phase() == Phase.RESULTS) spectate(v, null);
        seats();
    }

    private MapService.Spot roomiest(List<MapService.Spot> spots) {
        MapService.Spot best = spots.getFirst();
        double far = -1;
        for (MapService.Spot s : spots) {
            double near = Double.MAX_VALUE;
            for (Person p : people.values()) { Entity b = p.alive ? p.body() : null; if (b != null) near = Math.min(near, b.distanceToSqr(s.pos())); }
            if (near > far) { far = near; best = s; }
        }
        return best;
    }

    /** Null on success. */
    Component setRole(Person p, Role role) {
        if (!match.phase().playing()) return text("not_playing");
        if (p.role == role && p.alive == (role != Role.SPECTATOR)) return text("role.same", p.name);
        if (!p.connected) return text("offline", p.name);
        if (!match.testing()) {
            if (p.livingHider() && livingHiders() == 1) return text("role.last_hider", p.name);
            if (p.livingSeeker() && livingSeekers() == 1) return text("role.last_seeker", p.name);
        }
        if (p.livingHider()) {
            if (match.phase() == Phase.HUNT) lifeOver(p, false); else { p.wasHider = false; billing.remove(p.id); }
        }
        boolean hunt = match.phase() == Phase.HUNT;
        // Someone who gets a new hider life may paint again; the frozen first life is safe in finals.
        safely("clear paint", () -> { Services.paint.closeEditors(p); if (role == Role.HIDER && finals.containsKey(p.id)) Services.paint.clear(p); });
        switch (role) {
            case HIDER -> cast(p, role, roomiest(arena.hiders()));
            case SEEKER -> cast(p, role, roomiest(hunt && !arena.conversions().isEmpty() ? arena.conversions() : arena.seekers()));
            case SPECTATOR -> { p.role = role; spectate(p, null); }
        }
        match.judge(); seats();
        return null;
    }

    /** Pauses while nobody who could still shoot is here: every seeker seat with rounds left is in its disconnect grace. */
    private void seats() {
        boolean any = false, here = false;
        for (Person p : people.values()) if (p.livingSeeker()) { any |= !p.connected; here |= p.connected && p.ammo != 0; }
        match.pause(Match.Pause.SEEKER, any && !here && !match.testing());
        stateDirty = settingsDirty = true;
    }

    boolean stop() {
        if (cancelLoading()) return true;
        return match.toLobby();
    }
    boolean pause(boolean on) { return match.pause(Match.Pause.ADMIN, on); }
    Match match() { return match; }

    // Match.World

    @Override public int livingHiders() { int n = 0; for (Person p : people.values()) if (p.livingHider()) n++; return n; }
    @Override public int livingSeekers() { int n = 0; for (Person p : people.values()) if (p.livingSeeker()) n++; return n; }
    @Override public boolean allEmpty() { for (Person p : people.values()) if (p.livingSeeker() && p.ammo != 0) return false; return true; }
    @Override public void activeTick() { guard(GameListener::activeTick); }

    @Override public void entered(Phase from, Phase to) {
        stateDirty = settingsDirty = true;
        boolean completed = from == Phase.RESULTS && to == Phase.LOBBY && !match.testing();
        List<Snapshot> show = completed ? finalForms() : List.of();
        switch (to) {
            case PREPARE -> castRoles();
            case HUNT -> safely("doors", () -> Services.maps.openDoors());
            case RESULTS -> {
                for (Person p : people.values()) { if (p.livingHider()) lifeOver(p, true); else safely("close editors", () -> Services.paint.closeEditors(p)); }
                packResults();
            }
            case LOBBY -> cleanUp();
            case RELEASE -> {}
        }
        guard(l -> l.phase(from, to));
        if (completed) safely("exhibit", () -> Services.lobby.exhibit(show));
    }

    @Override public void paused(boolean on) {
        for (Person p : people.values()) { ServerPlayer sp = p.player(); p.frozen = on && p.alive && sp != null ? sp.position() : null; }
        stateDirty = true;
        guard(l -> l.paused(on));
    }

    private List<Snapshot> finalForms() { return billing.stream().map(finals::get).filter(Objects::nonNull).toList(); }

    /** Every step stands alone, so one failing module cannot keep anybody in the arena. */
    private void cleanUp() {
        guard(GameListener::reset);
        for (Person p : List.copyOf(people.values())) {
            if (!p.connected) { p.role = Role.SPECTATOR; safely("clean", () -> Services.paint.clear(p)); remove(p); continue; }
            clean(p);
            safely("desk " + p.name, () -> toDesk(p));
            guard(l -> l.role(p));
            changed(p);
        }
        safely("discard", () -> Services.maps.discard());
        arena = null; tester = null; billing.clear(); finals.clear(); resultBytes = List.of();
    }

    private static MapService.Spot seat(ServerPlayer sp, MapService.Desk d) { return near(sp, d.level(), d.bounds(), d.spawn(), 1); }

    /** The spot itself, or the nearest free place around it on the same floor, so nobody appears inside somebody else. scale: size of the body to come. */
    private static MapService.Spot near(ServerPlayer sp, ServerLevel l, AABB bounds, MapService.Spot s, float scale) {
        var size = net.minecraft.world.entity.EntityType.PLAYER.getDimensions().scale(scale);
        for (int i = 0; i < 80; i++) {
            double r = 1.1 * Math.max(1, scale) * Math.sqrt(i), a = i * 2.39996; // sunflower spacing
            Vec3 at = s.pos().add(Math.cos(a) * r, 0, Math.sin(a) * r);
            AABB box = size.makeBoundingBox(at);
            if (i > 0 && (!bounds.contains(at) || !l.noCollision(box) || l.noCollision(box.move(0, -.1, 0)))) continue;
            if (l.players().stream().noneMatch(q -> q != sp && !q.isSpectator() && q.getBoundingBox().inflate(.15, 0, .15).intersects(box))) return new MapService.Spot(at, s.yaw());
        }
        return s;
    }

    private void toDesk(Person p) {
        ServerPlayer sp = p.player();
        MapService.Desk d = Services.maps.desk();
        safely("unlock", () -> { Services.forms.unlock(p); Services.seekers.unequip(p); });
        Baggage.strip(sp, GameType.ADVENTURE);
        if (d != null) Baggage.move(sp, d.level(), seat(sp, d));
        Services.forms.resetForm(p);
    }

    // ------------------------------------------------------------------ results

    private void packResults() {
        List<Snapshot> all = finalForms();
        int id = match.id();
        MinecraftServer s = server;
        var registries = s.registryAccess();
        Util.backgroundExecutor().execute(() -> {
            List<byte[]> bytes = new ArrayList<>();
            try { for (Snapshot x : all) bytes.add(SnapshotIO.write(x, registries)); }
            catch (RuntimeException e) { oops("pack results", e); return; }
            s.execute(() -> {
                if (server != s || match.id() != id || match.phase() != Phase.RESULTS) return;
                flush();
                resultBytes = bytes;
                for (Person p : people.values()) if (p.player() != null) sendResults(p);
            });
        });
    }

    private void sendResults(Person p) {
        ServerPlayer sp = p.player();
        for (int i = 0; i < resultBytes.size(); i++) {
            byte[] b = resultBytes.get(i);
            int n = Math.max(1, (b.length + GameNet.PIECE - 1) / GameNet.PIECE);
            for (int k = 0; k < n; k++) Net.to(sp, new GameNet.Result(match.id(), i, resultBytes.size(), k, n, Arrays.copyOfRange(b, k * GameNet.PIECE, Math.min(b.length, (k + 1) * GameNet.PIECE))));
        }
    }

    // ------------------------------------------------------------------ tick

    void tick() {
        if (server == null) return;
        ticks++;
        if (wantOpen && ticks % 10 == 0 && open(null) != null && ++openTries == 60) {
            // No desk after half a minute: do not keep anyone's belongings hostage.
            wantOpen = false;
            PaintedPropHunt.LOG.error("The desk world is not available, the session stays closed");
            for (ServerPlayer p : List.copyOf(server.getPlayerList().getPlayers())) login(p);
        }
        if (!open) return;
        match.tick();
        expire();
        for (Person p : List.copyOf(people.values())) upkeep(p);
        guard(GameListener::tick);
        if (ticks % 20 == 0) {
            stateDirty = true;
            if (match.phase() == Phase.LOBBY) settingsDirty = true;
        }
        flush();
    }

    private void expire() {
        if (match.phase() == Phase.LOBBY) return;
        boolean any = false;
        for (Person p : List.copyOf(people.values())) {
            if (p.connected || --p.grace > 0) continue;
            any = true;
            PaintedPropHunt.LOG.info("{} did not return in time", p.name);
            remove(p);
        }
        if (any) {
            if (!match.testing() && match.phase().playing() && livingSeekers() == 0) say(text("seekers_gone"));
            match.judge(); seats();
        }
    }

    private void upkeep(Person p) {
        if (!p.connected) {
            StandIn s = p.standin;
            if (p.alive && s != null && s.isRemoved() && s.level().hasChunkAt(s.blockPosition())) { p.standin = s.again(); s.level().addFreshEntity(p.standin); changed(p); }
            return;
        }
        ServerPlayer sp = p.player();
        if (sp == null) return;
        sp.getFoodData().setFoodLevel(20); sp.getFoodData().setExhaustion(0);
        // Out of breath, burning and freezing bodies show bubbles, flames and shivers.
        if (sp.getAirSupply() < sp.getMaxAirSupply()) sp.setAirSupply(sp.getMaxAirSupply());
        if (sp.getRemainingFireTicks() > 0) sp.clearFire();
        if (sp.getTicksFrozen() > 0) sp.setTicksFrozen(0);
        if (!Services.maps.isGameLevel(sp.level())) {
            if (ticks % 20 == 0) stray(p, sp);
            return;
        }
        if (p.livingHider() && !paused()) p.stride(sp.position());
        if (p.alive || !match.phase().inMatch()) {
            if (p.frozen != null && paused() && sp.position().distanceToSqr(p.frozen) > 0.0025) { sp.setDeltaMovement(Vec3.ZERO); sp.connection.teleport(p.frozen.x, p.frozen.y, p.frozen.z, sp.getYRot(), sp.getXRot()); }
            return;
        }
        if (following(sp)) {
            Person t = p.follow == null ? null : people.get(p.follow);
            if (t == null || !t.alive || t.body() == null) { t = null; for (Person o : people.values()) if (o.alive && o.body() != null) { t = o; break; } p.follow = t == null ? null : t.id; }
            Entity b = t == null ? null : t.body();
            if (b != null && b.level() == sp.level() && b.distanceToSqr(sp) > 1e-6) { sp.absMoveTo(b.getX(), b.getY(), b.getZ(), sp.getYRot(), sp.getXRot()); sp.serverLevel().getChunkSource().move(sp); }
        } else if (arena != null) {
            AABB a = arena.spectate();
            Vec3 at = sp.position(), in = new Vec3(Math.clamp(at.x, a.minX, a.maxX), Math.clamp(at.y, a.minY, a.maxY), Math.clamp(at.z, a.minZ, a.maxZ));
            if (in.distanceToSqr(at) > 1e-6) { sp.setDeltaMovement(Vec3.ZERO); sp.connection.teleport(in.x, in.y, in.z, sp.getYRot(), sp.getXRot()); }
        }
    }

    /** A teleport command or another mod took a participant out of the game levels. */
    private void stray(Person p, ServerPlayer sp) {
        safely("return " + p.name, () -> {
            MapService.Desk d = Services.maps.desk();
            if (match.phase() != Phase.LOBBY && arena != null) Baggage.move(sp, arena.level(), arena.safe());
            else if (d != null) Baggage.move(sp, d.level(), seat(sp, d));
        });
        guard(l -> l.sync(p));
    }

    // ------------------------------------------------------------------ network

    private GameNet.State state(Person p) {
        ServerPlayer sp = p.player();
        int f = GameNet.OPEN | (paused() ? GameNet.PAUSED : 0) | (p.id.equals(host) ? GameNet.HOST : 0) | (sp != null && operator(sp) ? GameNet.OPERATOR : 0)
                | (match.testing() ? GameNet.TESTING : 0) | (p.practice ? GameNet.PRACTICE : 0) | (loading != 0 ? GameNet.LOADING : 0);
        return new GameNet.State(match.id(), match.phase(), match.remaining(), match.huntTicks(), f, pauseReason(), Optional.ofNullable(match.winner()));
    }

    Component pauseReason() {
        if (match.paused(Match.Pause.ADMIN)) return text("pause.admin");
        if (!match.paused(Match.Pause.SEEKER)) return Component.empty();
        int left = 0;
        for (Person p : people.values()) if (p.livingSeeker() && !p.connected && p.ammo != 0) left = Math.max(left, p.grace);
        return text("pause.seeker", (left + 19) / 20);
    }

    private void flush() {
        if (!dirty.isEmpty() || !gone.isEmpty()) {
            List<BodyView> v = dirty.stream().map(Person::view).toList();
            for (int i = 0; i == 0 || i < v.size(); i += 8) toAll(new GameNet.Bodies(false, List.copyOf(v.subList(i, Math.min(v.size(), i + 8))), i == 0 ? List.copyOf(gone) : List.of()));
            dirty.clear(); gone.clear();
        }
        if (stateDirty) { stateDirty = false; for (Person p : people.values()) if (p.player() != null) Net.to(p.player(), state(p)); }
        if (settingsDirty) {
            settingsDirty = false;
            List<Component> now = match.phase() == Phase.LOBBY ? findProblems(store.settings, false) : List.of();
            GameNet.Settings s = new GameNet.Settings(settings(), now);
            if (!s.equals(lastSettings)) { lastSettings = s; problems = now; toAll(s); }
        }
    }
    private GameNet.Settings lastSettings;

    private void toAll(net.minecraft.network.protocol.common.custom.CustomPacketPayload x) { for (Person p : people.values()) if (p.player() != null) Net.to(p.player(), x); }

    void say(Component c) { for (Person p : people.values()) if (p.player() != null) p.player().sendSystemMessage(c); }

    void choose(ServerPlayer by, GameNet.Choose c) {
        if (people.get(by.getUUID()) == null || c.matchId() != match.id()) return;
        MatchSettings was = settings();
        Component no = admin(by) ? change(c.settings()) : text("not_host");
        if (no == null && !was.equals(c.settings())) log(by, "changed the settings to " + c.settings());
        if (no != null) by.displayClientMessage(no, true);
    }

    Component change(MatchSettings s) {
        if (!open) return text("closed");
        if (match.phase() != Phase.LOBBY || loading != 0) return text("lobby_only");
        store.settings = s; store.setDirty(); settingsDirty = true;
        return null;
    }

    void act(ServerPlayer by, GameNet.Action a) {
        Person p = people.get(by.getUUID());
        if (p == null || a.matchId() != match.id()) return;
        if (a.act() == GameNet.Act.PRACTICE_ON || a.act() == GameNet.Act.PRACTICE_OFF) { practise(p, a.act() == GameNet.Act.PRACTICE_ON); return; }
        Component no = null;
        if (!admin(by)) no = text("not_host");
        else switch (a.act()) {
            case START -> no = start(by, false, Role.HIDER);
            case TEST -> no = start(by, true, Role.HIDER);
            case CONTINUE -> { if (match.phase() == Phase.RESULTS && match.toLobby()) log(by, "left the results"); }
            case STOP -> { if (!stop()) no = text("not_running"); else log(by, "stopped the match"); }
            case PAUSE -> { if (pause(true)) log(by, "paused the match"); }
            case RESUME -> { if (pause(false)) log(by, "resumed the match"); }
            case HOST -> { Person t = people.get(a.target()); if (t == null || !t.connected) no = text("not_here"); else if (!t.id.equals(host)) setHost(t, true); }
            default -> {}
        }
        if (no != null) by.sendSystemMessage(no.copy().withStyle(net.minecraft.ChatFormatting.RED));
    }

    static void log(ServerPlayer by, String what) { PaintedPropHunt.LOG.info("{} {}", by.getScoreboardName(), what); }

    void follow(ServerPlayer by, GameNet.Follow f) {
        Person p = people.get(by.getUUID()), t = people.get(f.target());
        if (p == null || f.matchId() != match.id() || !following(by)) return;
        p.follow = t != null && t.alive ? t.id : null;
    }

    /** In the lobby a practising player simply is a living hider, so every module treats the two alike. */
    private void practise(Person p, boolean on) {
        if (match.phase() != Phase.LOBBY || loading != 0 || p.practice == on) return;
        p.practice = on; p.alive = on; p.role = on ? Role.HIDER : Role.SPECTATOR;
        safely("practice", () -> { Services.paint.closeEditors(p); Services.forms.unlock(p); Services.forms.resetForm(p); });
        guard(l -> l.role(p));
        changed(p); stateDirty = true;
    }

    // ------------------------------------------------------------------ questions

    boolean admin(ServerPlayer p) { return p.getUUID().equals(host) || operator(p); }
    boolean operator(ServerPlayer p) { return p.hasPermissions(2) || server != null && server.isSingleplayerOwner(p.getGameProfile()); }
    UUID host() { return host; }
    boolean preset() { return preset; }
    Store store() { return store; }
    /** The desk is being built; the session opens by itself when it stands. */
    boolean opening() { return !open && wantOpen; }
    boolean isLoading() { return loading != 0; }
    Person person(UUID id) { return people.get(id); }

    /** Vanilla rules are off for this player: a participant inside the game levels. */
    public boolean guarded(net.minecraft.world.entity.player.Player p) {
        return open && p instanceof ServerPlayer sp && of(sp) != null && Services.maps.isGameLevel(sp.level());
    }

    /** Out of play and tied to a living participant. */
    public boolean following(ServerPlayer sp) {
        if (!open || !match.phase().playing() || match.settings().elimination() == ElimMode.FREE) return false;
        Participant p = of(sp);
        if (p == null || p.alive || !sp.isSpectator()) return false;
        for (Person o : people.values()) if (o.alive && o.body() != null) return true;
        return false;
    }

    @Override public boolean open() { return open; }
    @Override public Phase phase() { return match.phase(); }
    @Override public boolean paused() { return match.paused(); }
    @Override public int matchId() { return match.id(); }
    @Override public MatchSettings settings() { return match.phase().inMatch() ? match.settings() : store == null ? MatchSettings.DEFAULT : store.settings; }
    @Override public long huntTicks() { return match.huntTicks(); }
    @Override public int remainingTicks() { return match.remaining(); }
    @Override public boolean testing() { return match.testing(); }
    @Override public Participant get(UUID id) { return people.get(id); }
    @Override public Collection<Participant> all() { return Collections.unmodifiableCollection(people.values()); }
    @Override public boolean practice(Participant p) { return p instanceof Person x && x.practice && match.phase() == Phase.LOBBY && loading == 0; }
    @Override public Participant of(Entity e) {
        if (e instanceof StandIn s) { UUID o = s.owner(); Person p = o == null ? null : people.get(o); return p != null && p.standin == s ? p : null; }
        if (e instanceof ServerPlayer sp) { Person p = people.get(sp.getUUID()); return p != null && p.connected ? p : null; }
        return null;
    }
    BodyView view(Entity e) {
        if (!open || !(e instanceof StandIn || e instanceof ServerPlayer)) return null;
        return of(e) instanceof Person p && Services.maps.isGameLevel(e.level()) ? p.view() : null;
    }
    @Override public void changed(Participant p) {
        if (!(p instanceof Person x) || people.get(x.id) != x) return;
        dirty.add(x);
        if (!x.connected && x.standin != null) x.standin.refreshDimensions();
    }
    @Override public void listen(GameListener l) { listeners.add(l); }
    @Override public void startMatch() { Component no = start(null, false, Role.HIDER); if (no != null) PaintedPropHunt.LOG.info("Match not started: {}", no.getString()); }
    @Override public void endToLobby() { stop(); }
    void reload() { guard(GameListener::reloaded); }

    // ------------------------------------------------------------------ helpers

    static MutableComponent text(String key, Object... args) { return Component.translatable("paintedprophunt.game." + key, args); }

    private static Component joined(List<Component> l) {
        MutableComponent c = Component.empty();
        for (int i = 0; i < l.size(); i++) { if (i > 0) c.append("\n"); c.append(l.get(i)); }
        return c;
    }

    private void guard(Consumer<GameListener> call) {
        for (GameListener l : listeners) try { call.accept(l); } catch (RuntimeException e) { oops(l.getClass().getName(), e); }
    }

    private static void safely(String what, Runnable r) { try { r.run(); } catch (RuntimeException e) { oops(what, e); } }

    private static long lastOops;
    private static synchronized void oops(String what, RuntimeException e) {
        long now = System.currentTimeMillis();
        if (now - lastOops < 1000) return;
        lastOops = now;
        PaintedPropHunt.LOG.error("Painted Prop Hunt step failed: {}", what, e);
    }
}
