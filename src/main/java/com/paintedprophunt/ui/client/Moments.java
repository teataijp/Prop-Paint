package com.paintedprophunt.ui.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.Ui.Type;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.client.UiBox;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.client.gui.GuiGraphics;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Short-lived announcements: role, countdown, release, being found, who was found. Watches ClientState once a tick. */
final class Moments {
    private Moments() {}
    private record Card(UiArt badge, String title, String text, int paint, float seconds, long born, boolean shout) {}
    record Notice(String text, UiArt icon, long born) {}
    private static final UiArt[] DIGITS = {UiArt.BIG_1, UiArt.BIG_2, UiArt.BIG_3};
    private static final int[] SPLATS = {0xFFEA4630, 0xFFFFBE1A, 0xFF1F8FE0};
    static final float NOTICE_S = 4.5f;

    static final List<Notice> NOTICES = new ArrayList<>();
    private static Card card;
    private static Phase phase = Phase.LOBBY; private static int matchId = -1; private static Role role; private static boolean alive, wasHost, known, told;
    private static final Map<UUID, String> hiders = new HashMap<>();

    static void clear() { card = null; phase = Phase.LOBBY; matchId = -1; role = null; alive = wasHost = known = told = false; hiders.clear(); NOTICES.clear(); }

    static void tick(BodyView me) {
        if (ClientState.host && !wasHost && !(PaperScreen.mc() != null && PaperScreen.mc().screen instanceof PaperScreen)) Ui.toast(UiArt.I_CROWN, Ui.tr("paintedprophunt.ui.toast.host", com.paintedprophunt.client.Inputs.keyName.apply(com.paintedprophunt.client.InputContext.Action.PANEL)));
        wasHost = ClientState.host;
        Phase now = ClientState.phase; boolean fresh = matchId != ClientState.matchId || phase == Phase.LOBBY && now != Phase.LOBBY;
        if (fresh) { matchId = ClientState.matchId; role = null; alive = false; told = false; known = false; hiders.clear(); NOTICES.clear(); card = null; }
        if (!now.playing()) { hiders.clear(); role = null; known = false; if (now != phase) card = null; phase = now; return; }
        if (now == Phase.HUNT && phase == Phase.RELEASE) {
            boolean seeker = me != null && me.livingSeeker();
            show(UiArt.ROLE_SEEKER, Ui.tr(seeker ? "paintedprophunt.ui.go" : "paintedprophunt.ui.released"), "", Ui.RED, 3.2f, true);
        }
        phase = now;
        roles(me);
        found(me);
    }

    private static void roles(BodyView me) {
        if (me == null) return;
        Role r = me.role();
        if (me.alive() && r != Role.SPECTATOR) {
            if (!told || role != r || !alive) {
                boolean turned = ClientState.settings.elimination() == ElimMode.INFECTION && (told && alive && role == Role.HIDER && r == Role.SEEKER || told && !alive && r == Role.SEEKER);
                if (r == Role.HIDER) show(UiArt.ROLE_HIDER, Ui.tr("paintedprophunt.ui.role.hider.title"), Ui.tr("paintedprophunt.ui.role.hider.text"), Ui.SKY, 6, false);
                else show(UiArt.ROLE_SEEKER, Ui.tr(turned ? "paintedprophunt.ui.role.turned.title" : "paintedprophunt.ui.role.seeker.title"), Ui.tr(turned ? "paintedprophunt.ui.role.turned.text" : ClientState.phase == Phase.HUNT ? "paintedprophunt.ui.role.seeker.hunt" : "paintedprophunt.ui.role.seeker.text"), Ui.RED, 6, false);
            }
            told = alive = true; role = r;
        } else {
            if (alive) show(UiArt.ROLE_SPECTATOR, Ui.tr("paintedprophunt.ui.found.title"), Ui.tr("paintedprophunt.ui.found.text"), Ui.VIOLET, 5, false);
            else if (!told) show(UiArt.ROLE_SPECTATOR, Ui.tr("paintedprophunt.ui.late.title"), Ui.tr("paintedprophunt.ui.late.text"), Ui.VIOLET, 6, false);
            told = true; alive = false; role = r;
        }
    }

    /** Living hiders that are none any more. Only the change is told, never who is still hiding. */
    private static void found(BodyView me) {
        if (known && ClientState.phase == Phase.HUNT) for (var e : hiders.entrySet()) {
            BodyView v = ClientState.bodies.get(e.getKey());
            if (v != null && v.livingHider() || me != null && me.id().equals(e.getKey())) continue;
            boolean joins = v != null && v.alive() && ClientState.settings.elimination() == ElimMode.INFECTION;
            NOTICES.add(new Notice(Ui.tr(joins ? "paintedprophunt.ui.notice.joins" : "paintedprophunt.ui.notice.out", e.getValue()), joins ? UiArt.I_SPLAT : UiArt.I_SEEKER, Ui.millis.getAsLong()));
        }
        if (NOTICES.size() > 4) NOTICES.subList(0, NOTICES.size() - 4).clear();
        hiders.clear();
        for (BodyView v : ClientState.bodies.values()) if (v.livingHider()) hiders.put(v.id(), v.name());
        known = true;
    }
    private static void show(UiArt badge, String title, String text, int paint, float seconds, boolean shout) { card = new Card(badge, title, text, paint, seconds, Ui.millis.getAsLong(), shout); }

    static void draw(GuiGraphics g, int w, int h, int y, float partial, boolean editor) {
        if (ClientState.phase == Phase.RELEASE && ClientState.remainingTicks > 0 && !ClientState.paused) { countdown(g, w, h, partial); return; }
        if (card == null) return;
        float age = (Ui.millis.getAsLong() - card.born) / 1000f;
        if (age > card.seconds) { card = null; return; }
        if (editor && !card.shout) return;
        float in = Ui.bounce(age / .4f), out = Ui.easeIn((age - card.seconds + .25f) / .25f);
        if (card.shout) {
            // The editor's tools and palette fill the upper corners: go below them, and in front of whatever is left there.
            g.pose().pushPose(); if (editor) g.pose().translate(0, 0, 60);
            shout(g, w, editor ? Math.round(h * .64f) : y, in, out); g.pose().popPose();
        } else sheet(g, w, y, in, out);
    }

    private static void sheet(GuiGraphics g, int w, int y, float in, float out) {
        int max = Math.min(w - 30, 330), tw = (int) Math.min(max - 56, Ui.width(card.title, Type.MARKER));
        List<String> l = Ui.wrap(card.text, Type.HAND, Math.max(tw, Math.min(max - 56, 190)), 3);
        int lw = tw; for (String s : l) lw = Math.max(lw, (int) Ui.width(s, Type.HAND));
        int bw = lw + 58, bh = Math.max(48, 39 + l.size() * 11);
        UiBox b = new UiBox(w / 2 - bw / 2, y - bh / 2, bw, bh);
        g.pose().pushPose(); g.pose().translate(0, Math.round(-(1 - in) * 90 - out * 130), 0);
        Ui.panel(g, b); Ui.tape(g, b.midX(), b.y() + 1, 52, -3, Ui.alpha(card.paint, .92f));
        Ui.art(g, card.badge, b.x() + 10, b.y() + (bh - 30) / 2);
        Ui.text(g, Ui.fit(card.title, Type.MARKER, lw), b.x() + 47, b.y() + 11, Type.MARKER, Ui.INK);
        for (int i = 0; i < l.size(); i++) Ui.text(g, l.get(i), b.x() + 47, b.y() + 32 + i * 11, Type.HAND, Ui.INK);
        g.pose().popPose();
    }
    private static void shout(GuiGraphics g, int w, int y, float in, float out) {
        List<String> l = Ui.wrap(card.title, Type.MARKER, w - 90, 2);
        for (int i = 0; i < l.size(); i++) {
            float tw = Ui.width(l.get(i), Type.MARKER) + 46, cx = w / 2f + (i % 2 == 0 ? -1 : 1) * ((1 - in) * w * .8f + out * w), yy = y - 13 + i * 24;
            Ui.push(g, cx, yy + 13, i % 2 == 0 ? -1.5f : 1, 1);
            Ui.banner(g, Math.round(cx - tw / 2), yy, tw, card.paint);
            Ui.centred(g, l.get(i), cx, yy + 6, Type.MARKER, Ui.INK);
            Ui.pop(g);
        }
    }
    /** 3, 2, 1: each number drops onto a fresh splash of paint. */
    private static void countdown(GuiGraphics g, int w, int h, float partial) {
        float left = Math.max(.001f, ClientState.remainingTicks - partial) / 20; int n = Math.clamp((int) Math.ceil(left), 1, 3);
        float t = n - left, size = h >= 320 ? 1.25f : 1, cx = w / 2f, cy = Math.max(50 * size, h * .27f);
        if (left > 3) t = 0;
        float splat = Ui.bounce(t / .22f), drop = Ui.easeOut(t / .16f), fade = 1 - Ui.easeIn((t - .8f) / .2f);
        Ui.push(g, cx, cy, n * 40, size * (1.15f + .1f * splat) * Math.max(.2f, splat)); Ui.art(g, UiArt.SPLAT, cx - 40, cy - 40, Ui.alpha(SPLATS[n - 1], fade)); Ui.pop(g);
        Ui.push(g, cx, cy, (n - 2) * -5, size * (1.9f - .9f * drop)); Ui.art(g, DIGITS[n - 1], cx - 28, cy - 36, Ui.alpha(Ui.WHITE, Math.min(drop * 1.5f, fade))); Ui.pop(g);
    }

    static void notices(GuiGraphics g, int cx, int bottom, int max) {
        long now = Ui.millis.getAsLong();
        NOTICES.removeIf(n -> now - n.born > NOTICE_S * 1000);
        int y = bottom - 18;
        for (int i = NOTICES.size() - 1; i >= 0; i--, y -= 21) {
            Notice n = NOTICES.get(i); float age = (now - n.born) / 1000f, a = 1 - Ui.easeIn((age - NOTICE_S + .4f) / .4f);
            String s = Ui.fit(n.text, Type.BOLD, max - 34); int w = (int) Ui.width(s, Type.BOLD) + 34;
            int x = cx - w / 2, yy = y + Math.round((1 - Ui.easeOut(age / .2f)) * 16);
            Ui.tag(g, new UiBox(x, yy, w, 18), Ui.alpha(Ui.SHEET, a)); Ui.art(g, n.icon, x + 6, yy + 1, Ui.alpha(Ui.WHITE, a)); Ui.text(g, s, x + 26, yy + 6, Type.BOLD, Ui.alpha(Ui.INK, a));
        }
    }
}
