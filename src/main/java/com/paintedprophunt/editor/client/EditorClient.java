package com.paintedprophunt.editor.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.client.PaintActions;
import com.paintedprophunt.client.Ui;
import com.paintedprophunt.client.UiArt;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.editor.View;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Opens and closes the editor and connects it to the frame. Client thread only. */
public final class EditorClient {
    private EditorClient() {}
    private static final Easel EASEL = new Easel();
    private static EditorScreen screen;
    /** Requests already announced. */
    private static final Set<UUID> ASKED = new HashSet<>();

    public static void init() {
        ClientServices.editor = new ClientServices.Editor() {
            @Override public boolean isOpen() { return screen != null; }
            @Override public void close() { EditorClient.close(); }
        };
        Inputs.register(new InputContext() {
            @Override public int priority() { return 900; }
            @Override public boolean active() { return screen != null || inGame() && ClientState.playing(); }
            @Override public boolean press(Action a) { if (a == Action.PAINT && screen == null) open(); return a == Action.PAINT || screen != null; }
            @Override public boolean blocksMovement() { return screen != null; }
            @Override public boolean blocksLook() { return screen != null; }
        });
        NeoForge.EVENT_BUS.addListener(EditorClient::frame);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> requests());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { close(); EditorScreen.forget(); ASKED.clear(); });
    }

    private static boolean inGame() { Minecraft mc = Minecraft.getInstance(); return ClientState.open && mc.player != null && mc.level != null && Services.maps.isGameLevel(mc.level); }

    private static void open() {
        Minecraft mc = Minecraft.getInstance(); BodyView me = ClientState.me();
        if (me == null || mc.screen != null || mc.level.getEntity(me.entityId()) == null || !PaintActions.begin(me.id(), me.appearance().formKey())) return;
        PaintActions.takeProblem();
        screen = new EditorScreen(EASEL, me.id());
        EASEL.begin(me.id());
        mc.setScreen(screen);
        if (screen != null && mc.screen != screen) closed(screen); // another mod refused the screen
    }

    /** The round still lets this player paint. A pause keeps the editor open, only without paint. */
    static boolean mayStay() {
        BodyView me = ClientState.me();
        return PaintActions.isOpen() && inGame() && me != null && (ClientState.playing() || ClientState.paused && ClientState.phase.playing() && me.alive() && me.role() != Role.SPECTATOR);
    }

    static void close() {
        Minecraft mc = Minecraft.getInstance(); EditorScreen s = screen;
        if (s == null) return;
        if (mc.screen == s && mc.level != null) mc.setScreen(null); else closed(s);
    }

    /** The screen is gone, whoever took it away. */
    static void closed(EditorScreen s) {
        if (screen != s) return;
        screen = null;
        EASEL.end(); PaintActions.end();
        Component why = PaintActions.takeProblem();
        if (why != null) Ui.toast(UiArt.I_WARN, why.getString());
    }

    private static void frame(RenderLevelStageEvent e) {
        if (screen == null || e.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) return;
        var w = Minecraft.getInstance().getWindow(); var c = e.getCamera().getPosition();
        EASEL.drawn(new View(e.getProjectionMatrix(), e.getModelViewMatrix(), c.x, c.y, c.z, w.getGuiScaledWidth(), w.getGuiScaledHeight()), e.getPartialTick().getGameTimeDeltaPartialTick(true), e.getModelViewMatrix());
    }

    /** Somebody asks to paint this player's disguise while the editor is closed. */
    private static void requests() {
        if (!PaintActions.collaborationAllowed()) { if (!ASKED.isEmpty()) ASKED.clear(); return; }
        Set<UUID> now = new HashSet<>();
        for (PaintActions.Partner p : PaintActions.partners()) if (p.state() == PaintActions.PartnerState.INCOMING) { now.add(p.id()); if (!ASKED.contains(p.id()) && screen == null) Ui.toast(UiArt.I_PLAYERS, Chrome.tr("asks", p.name(), Inputs.keyName.apply(InputContext.Action.PAINT))); }
        ASKED.clear(); ASKED.addAll(now);
    }

    // ---- keys of the mod while the screen has the keyboard ----
    private static KeyMapping mapping(InputContext.Action a) {
        String name = "key.paintedprophunt." + a.name().toLowerCase(java.util.Locale.ROOT);
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals(name)) return k;
        return null;
    }
    static boolean isKey(InputContext.Action a, int key, int scan) { KeyMapping k = mapping(a); return k != null && k.matches(key, scan); }
    static boolean isMouse(InputContext.Action a, int button) { KeyMapping k = mapping(a); return k != null && k.matchesMouse(button); }
    /** Painters may still taunt. */
    static void taunt() { for (InputContext c : Inputs.contexts()) if (c.priority() < 900 && c.active() && c.press(InputContext.Action.TAUNT)) { c.release(InputContext.Action.TAUNT, 0); return; } }

    /** Raw mouse movement in window pixels. */
    public static void moved(double x, double y) {
        if (screen == null) return;
        var w = Minecraft.getInstance().getWindow();
        screen.moved(x * w.getGuiScaledWidth() / w.getScreenWidth(), y * w.getGuiScaledHeight() / w.getScreenHeight());
    }
}
