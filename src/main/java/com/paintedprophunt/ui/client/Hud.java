package com.paintedprophunt.ui.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.*;
import com.paintedprophunt.client.InputContext.Action;
import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.ui.HudLayout;
import com.paintedprophunt.ui.UiActions;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ChatScreen;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Texts are worked out once a tick, places when a text or the window changes; drawing a frame only reads them. Nothing here depends on
 * what a seeker is looking at.
 */
final class Hud {
    private Hud() {}
    private record Key(String[] caps, String label) {}
    static java.util.function.Supplier<BodyView> self = ClientState::me;
    /** Toggled with the HUD key. */
    static boolean minimal;

    private static String clock = "", clockLabel = "", count = "", countLabel = "", roleName = "", name = "", taunt = "", ammo = "", watching = "", watched = "", pause = "", test = "";
    private static UiArt roleArt = UiArt.ROLE_SPECTATOR; private static boolean locked, seeker, hider, spectator, urgent, free, editor, tall, away; private static List<String> reason = List.of();
    private static List<Key> keys = List.of(), watchLine = List.of(); private static int capsW, sinceShot = 99;
    private static int windowW = 640; private static HudLayout at; private static Object shape;

    static void clear() { keys = List.of(); at = null; shape = null; Ui.clearToasts(); }

    // ---- once a tick ----
    static void tick() {
        BodyView me = self.get();
        Phase p = ClientState.phase; boolean match = p.playing(); UiActions.Hider own = UiActions.Link.hider;
        editor = ClientServices.editor.isOpen();
        hider = me != null && (match && me.livingHider() || !p.inMatch() && ClientState.practice); seeker = me != null && match && me.livingSeeker(); spectator = match && !hider && !seeker;
        clock = match && p != Phase.RELEASE ? Ui.clock(ClientState.remainingTicks) : "";
        urgent = match && ClientState.remainingTicks <= 200 && !ClientState.paused;
        tall = !clock.isEmpty() && (!minimal || !hider || p == Phase.PREPARE);
        clockLabel = tr(p == Phase.PREPARE ? "clock.prepare" : "clock.hunt");
        int n = 0;
        if (match) for (BodyView v : ClientState.bodies.values()) if (v.livingHider()) n++;
        count = match ? "" + n : ""; countLabel = tr(n == 1 ? "hiders.one" : "hiders");
        boolean full = !editor && !(hider && minimal);
        roleName = !match || !full ? "" : tr(hider ? "role.hider" : seeker ? "role.seeker" : "role.spectator");
        roleArt = hider ? UiArt.ROLE_HIDER : seeker ? UiArt.ROLE_SEEKER : UiArt.ROLE_SPECTATOR;
        if (editor) count = "";
        locked = me != null && me.lock().isPresent();
        name = hider && full ? own.disguise() : "";
        boolean warn = hider && ClientState.tauntTicks >= 0 && ClientState.tauntTicks <= 200 && !ClientState.paused && p == Phase.HUNT;
        taunt = warn ? tr("taunt") : "";
        ammo = seeker && !editor ? ClientState.ammo < 0 ? "∞" : "" + ClientState.ammo : "";
        pause = match && ClientState.paused ? ClientState.pauseReason.isEmpty() ? tr("paused") : tr("paused") + ": " + ClientState.pauseReason : "";
        test = match && ClientState.testing && full ? tr("testing") : "";
        String why = editor ? null : hider ? own.locking() ? own.lockProblem() : own.reason() : seeker ? own.reason() : null;
        reason = why == null || why.isEmpty() ? List.of() : Ui.wrap(why, Type.HAND, HudLayout.reasonText(windowW), 2);
        if (hider && (ClientServices.cameras.roaming() || ClientServices.cameras.watched() != null)) reason = List.of();
        sinceShot = ClientState.cooldown > 0 ? 0 : Math.min(99, sinceShot + 1);
        free = spectator && ClientState.settings.elimination() == ElimMode.FREE;
        watching = watched = "";
        boolean roam = hider && ClientServices.cameras.roaming(); UUID peek = hider ? ClientServices.cameras.watched() : null;
        away = roam || peek != null; watchLine = List.of();
        if (spectator || away) {
            UUID id = free || roam ? null : peek != null ? peek : ClientServices.cameras.followed(); BodyView v = id == null ? null : ClientState.body(id);
            watching = free || roam ? tr("watch.free") : v == null ? tr("watch.nobody") : tr("watch"); watched = v == null ? "" : v.name();
            watchLine = roam ? List.of(key("key.fly", Action.FORWARD, Action.LEFT, Action.BACK, Action.RIGHT), key("key.rise", Action.JUMP, Action.SHIFT)) : free ? List.of(key("key.fly", Action.FORWARD))
                    : peek != null ? List.of(key("key.previous", Action.ATTACK), key("key.next", Action.USE), key("key.back", Action.SHIFT)) : List.of(key("key.previous", Action.ATTACK), key("key.next", Action.USE));
        }
        keys = editor || away ? List.of() : hints(me, p, own);
        capsW = 0; for (Key k : keys) { int w = -2; for (String c : k.caps) w += Ui.keyWidth(c) + 2; capsW = Math.max(capsW, w); }
        Moments.tick(me);
    }
    private static String tr(String k, Object... a) { return Ui.tr("paintedprophunt.ui." + k, a); }

    private static List<Key> hints(BodyView me, Phase p, UiActions.Hider own) {
        List<Key> l = new ArrayList<>(7);
        if (p == Phase.LOBBY) l.add(key(ClientState.host ? "key.panel.host" : "key.panel", Action.PANEL));
        if (p == Phase.RESULTS) { l.add(key("key.results", Action.PANEL)); return l; }
        if (hider && !minimal) {
            String target = own.target();
            if (me != null && me.sunk()) { l.add(key("key.slide", Action.FORWARD, Action.LEFT, Action.BACK, Action.RIGHT)); l.add(key("key.turn", Action.TURN_LEFT, Action.TURN_RIGHT)); l.add(key("key.step_out", Action.JUMP)); }
            else if (locked) { l.add(key("key.turn", Action.LEFT, Action.RIGHT)); l.add(key("key.release", Action.FORWARD, Action.JUMP)); }
            else {
                if (target != null) l.add(new Key(caps(Action.USE), tr("key.copy", target)));
                l.add(key("key.lock", Action.SHIFT));
                if (me != null && me.appearance().kind() != com.paintedprophunt.api.Appearance.Kind.HUMANOID) l.add(key("key.revert", Action.REVERT));
            }
            if (locked && p.playing() && ClientState.settings.elimination() != ElimMode.INFECTION) l.add(key("key.watch", Action.ATTACK, Action.USE));
            l.add(key("key.free_camera", Action.FREE_CAMERA));
            l.add(key("key.paint", Action.PAINT));
            if (p != Phase.PREPARE && p != Phase.RELEASE) l.add(key("key.taunt", Action.TAUNT));
            if (p != Phase.LOBBY && l.size() < 7) l.add(key("key.less", Action.HUD));
        } else if (seeker && p == Phase.PREPARE) { l.add(key("key.paint", Action.PAINT)); l.add(key("key.prone", Action.SHIFT)); }
        return l;
    }
    private static Key key(String label, Action... a) { return new Key(caps(a), tr(label)); }
    private static String[] caps(Action... a) { String[] c = new String[a.length]; for (int i = 0; i < c.length; i++) c[i] = Inputs.keyName.apply(a[i]); return c; }

    // ---- once a frame ----
    private record Shape(int w, int h, int scale, int clockW, boolean tall, int countW, int roleW, int nameW, int keysW, int rows, int tauntW, int ammoW, int watchW, int pauseW, int reasonW, int reasonLines, int testW) {}
    private static HudLayout layout(int w, int h) {
        int clockW = clock.isEmpty() ? 0 : Math.max(tall ? (int) Ui.width(clockLabel, Type.HAND) + 14 : 0, (int) Ui.width(clock, Type.MARKER) / 8 * 8 + 24);
        int keysW = 0; for (Key k : keys) keysW = Math.max(keysW, Math.min(118, (int) Ui.width(k.label, Type.HAND))); if (keysW > 0) keysW += capsW + 18;
        int reasonW = 0; for (String s : reason) reasonW = Math.max(reasonW, (int) Ui.width(s, Type.HAND) + 32);
        int watchW = watching.isEmpty() ? 0 : Math.max((int) (Ui.width(watching, Type.HAND) + Ui.width(watched, Type.BOLD)) + 40, watchKeys() + 16);
        Shape s = new Shape(w, h, Ui.backend.scale(), clockW, tall, count.isEmpty() ? 0 : (int) (Ui.width(count, Type.MARKER) + (minimal && hider ? 0 : Ui.width(countLabel, Type.HAND) + 4)) + 35,
                roleName.isEmpty() ? 0 : (int) Ui.width(roleName, Type.BOLD) + 47, name.isEmpty() ? 0 : (int) Ui.width(name, Type.BOLD) + 34 + (locked ? 14 : 0), keysW, keys.size(), taunt.isEmpty() ? 0 : (int) Ui.width(taunt, Type.BOLD) + 62,
                ammo.isEmpty() ? 0 : (int) Ui.width(ammo, Type.MARKER) + 38, watchW, pause.isEmpty() ? 0 : (int) Ui.width(pause, Type.BOLD) + 54, reasonW, reason.size(), test.isEmpty() ? 0 : (int) Ui.width(test, Type.HAND) + 16);
        if (!s.equals(shape)) { shape = s; at = new HudLayout(new HudLayout.In(w, h, s.clockW, tall, s.countW, s.roleW, s.nameW, s.keysW, s.rows, s.tauntW, s.ammoW, s.watchW, s.pauseW, s.reasonW, s.reasonLines, s.testW)); }
        return at;
    }
    private static int watchKeys() { int n = -10; for (Key k : watchLine) { for (String c : k.caps) n += Ui.keyWidth(c) + 2; n += (int) Ui.width(k.label, Type.HAND) + 12; } return n; }

    static void draw(GuiGraphics g, int w, int h, float partial, boolean chat) {
        windowW = w;
        HudLayout l = layout(w, h);
        // A sheet of the mod covers the middle; scraps of paper sticking out behind it only confuse. It draws the notes itself.
        if (mc() != null && mc().screen instanceof PaperScreen) return;
        if (ClientState.phase.playing()) {
            if (!l.clock.empty()) clock(g, l.clock);
            if (!l.count.empty()) count(g, l.count);
            if (!l.role.empty()) { Ui.tag(g, new UiBox(l.role.x(), l.role.y(), l.role.w() - 12, 24), Ui.CREAM); Ui.right(g, Ui.fit(roleName, Type.BOLD, l.role.w() - 42), l.role.right() - 34, l.role.y() + 9, Type.BOLD, Ui.INK); Ui.art(g, roleArt, l.role.right() - 30, l.role.y() - 3); }
            if (!l.test.empty()) { Ui.tag(g, l.test, Ui.KRAFT); Ui.text(g, Ui.fit(test, Type.HAND, l.test.w() - 14), l.test.x() + 7, l.test.y() + 5, Type.HAND, Ui.INK); }
        }
        if (!editor) {
            crosshair(g, l, partial);
            if (!l.ammo.empty()) { Ui.tag(g, l.ammo, Ui.CREAM); Ui.art(g, UiArt.I_AMMO, l.ammo.x() + 7, l.ammo.y() + 5, ClientState.ammo == 0 ? 0x60FFFFFF : Ui.WHITE); Ui.right(g, ammo, l.ammo.right() - 9, l.ammo.y() + 6, Type.MARKER, ClientState.ammo == 0 ? Ui.RED_INK : Ui.INK); }
            if (!l.name.empty() && !chat) name(g, l.name);
            if (!l.keys.empty() && !chat) keys(g, l.keys);
            if (!l.spectate.empty() && !chat) watch(g, l.spectate);
            if (seeker || spectator) Moments.notices(g, l.cx, l.spectate.empty() ? l.noticeBottom : l.spectate.y() - 4, l.noticeW);
        }
        if (!l.taunt.empty()) taunt(g, l.taunt, partial);
        if (!l.pause.empty()) { Ui.banner(g, l.pause.x(), l.pause.y(), l.pause.w(), Ui.SUN); Ui.art(g, UiArt.I_PAUSE, l.pause.x() + 12, l.pause.y() + 5); Ui.text(g, Ui.fit(pause, Type.BOLD, l.pause.w() - 46), l.pause.x() + 34, l.pause.y() + 10, Type.BOLD, Ui.INK); }
        Moments.draw(g, w, h, l.announceY + (l.pause.empty() ? 0 : 30), partial, editor);
        if (ClientState.phase == Phase.LOBBY && UiActions.Link.actions.loading()) {
            String s = tr("loading"); int tw = (int) Ui.width(s, Type.BOLD) + 38; UiBox b = new UiBox(l.cx - tw / 2, 5, tw, 24);
            Ui.tag(g, b, Ui.NOTE); Ui.push(g, b.x() + 15, b.midY(), Ui.time() * 60 % 360, 1); Ui.art(g, UiArt.I_HOURGLASS, b.x() + 7, b.midY() - 8); Ui.pop(g); Ui.text(g, s, b.x() + 28, b.y() + 9, Type.BOLD, Ui.INK);
        }
        Ui.toasts(g, w - HudLayout.M, l.toastY, l.toastW);
    }

    private static void clock(GuiGraphics g, UiBox b) {
        Ui.tag(g, b, urgent ? 0xFFFFD9CC : Ui.CREAM);
        Ui.tape(g, b.midX(), b.y(), 26, -3, Ui.alpha(Ui.MINT, .92f));
        float beat = urgent ? 1 + .10f * Math.max(0, 1 - (200 - ClientState.remainingTicks) % 20 / 6f) : 1;
        if (beat > 1.001f) Ui.push(g, b.midX(), b.y() + 13, 0, beat);
        Ui.centred(g, clock, b.x() + b.w() / 2f, b.y() + 7, Type.MARKER, urgent ? Ui.RED_INK : Ui.INK);
        if (beat > 1.001f) Ui.pop(g);
        if (tall) Ui.centred(g, Ui.fit(clockLabel, Type.HAND, b.w() - 8), b.x() + b.w() / 2f, b.y() + 25, Type.HAND, Ui.INK);
    }
    private static void count(GuiGraphics g, UiBox b) {
        Ui.tag(g, b, Ui.CREAM); Ui.art(g, UiArt.I_HIDER, b.x() + 6, b.y() + 4); Ui.text(g, count, b.x() + 26, b.y() + 5, Type.MARKER, Ui.INK);
        if (!(minimal && hider)) { float x = b.x() + 30 + Ui.width(count, Type.MARKER); Ui.text(g, Ui.fit(countLabel, Type.HAND, b.right() - 5 - x), x, b.y() + 10, Type.HAND, Ui.INK); }
    }
    private static void name(GuiGraphics g, UiBox b) {
        Ui.tag(g, b, Ui.CREAM); Ui.art(g, UiArt.I_HIDER, b.x() + 6, b.y() + 4);
        Ui.text(g, Ui.fit(name, Type.BOLD, b.w() - 34 - (locked ? 14 : 0)), b.x() + 26, b.y() + 9, Type.BOLD, Ui.INK);
        if (locked) Ui.art(g, UiArt.S_LOCK, b.right() - 16, b.y() + 7);
    }
    private static void keys(GuiGraphics g, UiBox b) {
        Ui.tag(g, b, 0xF0FBEBC8);
        for (int i = 0; i < keys.size(); i++) {
            Key k = keys.get(i); int y = b.y() + 4 + i * HudLayout.ROW, w = -2, x;
            for (String c : k.caps) w += Ui.keyWidth(c) + 2;
            x = b.x() + 6 + capsW - w;
            for (String c : k.caps) x += Ui.key(g, c, x, y) + 2;
            Ui.text(g, Ui.fit(k.label, Type.HAND, b.right() - 6 - (b.x() + 11 + capsW)), b.x() + 11 + capsW, y + 4, Type.HAND, Ui.INK);
        }
    }
    private static void watch(GuiGraphics g, UiBox b) {
        Ui.tag(g, b, Ui.CREAM);
        String who = Ui.fit(watched, Type.BOLD, b.w() - 34 - Ui.width(watching, Type.HAND)); float tw = 20 + Ui.width(watching, Type.HAND) + (who.isEmpty() ? 0 : 4 + Ui.width(who, Type.BOLD)), x = Math.round(b.x() + (b.w() - tw) / 2);
        Ui.art(g, free || away && watched.isEmpty() ? UiArt.I_FLY : UiArt.I_SPECTATOR, x, b.y() + 4); Ui.text(g, watching, x + 20, b.y() + 9, Type.HAND, Ui.INK); Ui.text(g, who, x + 24 + Ui.width(watching, Type.HAND), b.y() + 9, Type.BOLD, Ui.INK);
        int kx = b.x() + (b.w() - watchKeys()) / 2, y = b.y() + 23;
        for (Key k : watchLine) { for (String c : k.caps) kx += Ui.key(g, c, kx, y) + 2; kx += 2; Ui.text(g, k.label, kx, y + 4, Type.HAND, Ui.INK); kx += (int) Ui.width(k.label, Type.HAND) + 10; }
    }
    /** The countdown to the forced taunt over a sheet of the mod, which hides the HUD's own. */
    static void warning(GuiGraphics g, int w, int h, float partial, UiBox sheet) {
        if (!taunt.isEmpty()) taunt(g, HudLayout.warning(w, h, (int) Ui.width(taunt, Type.BOLD) + 62, sheet), partial);
    }
    private static void taunt(GuiGraphics g, UiBox b, float partial) {
        float left = Math.max(0, ClientState.tauntTicks - partial); int s = (int) Math.ceil(left / 20);
        Ui.tag(g, b, Ui.NOTE);
        float shake = left < 60 ? (float) Math.sin(left * 1.9) * 9 : 0;
        Ui.push(g, b.x() + 15, b.y() + 11, shake, 1); Ui.art(g, UiArt.I_TAUNT, b.x() + 7, b.y() + 3); Ui.pop(g);
        Ui.text(g, taunt, b.x() + 28, b.y() + 8, Type.BOLD, Ui.INK);
        Ui.right(g, "" + s, b.right() - 9, b.y() + 4, Type.MARKER, Ui.INK);
        Ui.slice(g, UiArt.PAINT_FULL, b.x() + 4, b.bottom() - 4, Math.max(2, (b.w() - 8) * left / 200), 3, 0xFFEA4630);
    }

    /** The same mark whatever is behind it. Around it: the lock filling up, or the rifle getting ready. */
    private static void crosshair(GuiGraphics g, HudLayout l, float partial) {
        if (!hider && !seeker || away) return;
        UiActions.Hider own = UiActions.Link.hider;
        float cx = l.w / 2f, cy = l.h / 2f; int x = l.cx - 8, y = l.cy - 8;
        if (seeker) {
            boolean hunt = ClientState.phase == Phase.HUNT && ClientState.ammo != 0;
            float left = Math.max(0, ClientState.cooldown - (ClientState.paused ? 0 : partial)) / 40;
            boolean ready = hunt && ClientState.cooldown <= 0;
            float pop = ready && sinceShot < 5 ? 1 + .35f * (1 - (sinceShot + partial) / 5) : 1;
            Ui.push(g, cx, cy, 0, Math.max(1, pop)); Ui.art(g, UiArt.CROSS, x, y, ready ? Ui.WHITE : 0x80FFFFFF); Ui.pop(g);
            if (hunt && !ready) Ui.ring(g, x + 8.5f, y + 8.5f, 1, 1 - left, 0xE0FFFFFF);
            why(g, l);
            return;
        }
        Ui.art(g, UiArt.CROSS, x, y);
        if (own.locking() && !locked) {
            boolean bad = own.lockProblem() != null || !own.surface();
            Ui.ring(g, x + 8.5f, y + 8.5f, 1, bad ? 0 : own.lockProgress(), Ui.SUN);
            if (bad) Ui.art(g, UiArt.I_CLOSE, l.lock.x(), l.lock.y() + 1); else Ui.art(g, UiArt.I_UNLOCK, l.lock.x(), l.lock.y() + 1);
        } else if (locked) Ui.art(g, UiArt.I_LOCK, l.lock.x(), l.lock.y());
        why(g, l);
    }
    private static void why(GuiGraphics g, HudLayout l) {
        if (!l.reason.empty()) {
            Ui.tag(g, l.reason, Ui.NOTE); Ui.art(g, UiArt.I_WARN, l.reason.x() + 5, l.reason.y() + (l.reason.h() - 16) / 2);
            for (int i = 0; i < reason.size(); i++) Ui.text(g, Ui.fit(reason.get(i), Type.HAND, l.reason.w() - 30), l.reason.x() + 25, l.reason.y() + 5 + i * 11, Type.HAND, Ui.INK);
        }
    }

    /** Own crosshair and texts are up, so vanilla's go. */
    static boolean replacesCrosshair() { return ClientState.phase.inMatch() || ClientState.practice; }
    /** How far the captions of sounds must move up to clear the lower right corner. */
    static int captionShift() { return at == null ? 0 : Math.max(0, at.h - 35 - Math.min(at.keys.empty() ? at.h : at.keys.y(), at.ammo.empty() ? at.h : at.ammo.y()) + 14); }
    static boolean visible() { Minecraft mc = mc(); return UiScreens.inGame() && !mc.options.hideGui; }
    static void render(GuiGraphics g, net.minecraft.client.DeltaTracker d) { if (visible()) draw(g, g.guiWidth(), g.guiHeight(), ClientState.paused ? 0 : d.getGameTimeDeltaPartialTick(true), mc().screen instanceof ChatScreen); }
    private static Minecraft mc() { return Minecraft.getInstance(); }
    static HudLayout layout() { return at; }
}
