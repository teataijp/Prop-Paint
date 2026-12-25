package com.paintedprophunt.ui.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.client.UiScreens;
import com.paintedprophunt.core.Phase;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

import java.util.Set;

/** Hooks of the interface: layers, keys, hiding vanilla's bars, results opening by themselves. */
public final class UiClient {
    /** The player closed the results; the panel key brings them back. */
    static boolean resultsPutAway;
    private static boolean running;
    /** Of no use here, or saying things the match must not say. Chat, player list, captions and the debug screen stay. */
    private static final Set<ResourceLocation> HIDDEN = Set.of(VanillaGuiLayers.HOTBAR, VanillaGuiLayers.JUMP_METER, VanillaGuiLayers.EXPERIENCE_BAR, VanillaGuiLayers.PLAYER_HEALTH, VanillaGuiLayers.ARMOR_LEVEL,
            VanillaGuiLayers.FOOD_LEVEL, VanillaGuiLayers.VEHICLE_HEALTH, VanillaGuiLayers.AIR_LEVEL, VanillaGuiLayers.SELECTED_ITEM_NAME, VanillaGuiLayers.SPECTATOR_TOOLTIP, VanillaGuiLayers.EXPERIENCE_LEVEL, VanillaGuiLayers.EFFECTS,
            VanillaGuiLayers.BOSS_OVERLAY, VanillaGuiLayers.SCOREBOARD_SIDEBAR, VanillaGuiLayers.OVERLAY_MESSAGE);
    private UiClient() {}

    public static void init(IEventBus modBus) {
        modBus.addListener((RegisterGuiLayersEvent e) -> e.registerBelow(VanillaGuiLayers.DEBUG_OVERLAY, PaintedPropHunt.id("hud"), Hud::render));
        IEventBus bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post e) -> tick());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> stop());
        bus.addListener(EventPriority.HIGHEST, UiClient::before);
        // Lowest, so nobody can cancel a layer after it was moved.
        bus.addListener(EventPriority.LOWEST, (RenderGuiLayerEvent.Pre e) -> { if (e.getName().equals(VanillaGuiLayers.SUBTITLE_OVERLAY)) { e.getGuiGraphics().pose().pushPose(); if (Hud.visible()) e.getGuiGraphics().pose().translate(0, -Hud.captionShift(), 0); } });
        bus.addListener(EventPriority.HIGHEST, (RenderGuiLayerEvent.Post e) -> { if (e.getName().equals(VanillaGuiLayers.SUBTITLE_OVERLAY)) e.getGuiGraphics().pose().popPose(); });
        Inputs.register(PANEL); Inputs.register(RESULTS);
    }

    private static void before(RenderGuiLayerEvent.Pre e) {
        ResourceLocation n = e.getName();
        if (!HIDDEN.contains(n) && !n.equals(VanillaGuiLayers.CROSSHAIR) || !UiScreens.inGame()) return;
        if (!n.equals(VanillaGuiLayers.CROSSHAIR) || Hud.replacesCrosshair()) e.setCanceled(true);
    }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!UiScreens.inGame()) { if (running) stop(); return; }
        running = true;
        Hud.tick();
        HostScreen.sync(false);
        if (ClientState.phase != Phase.RESULTS) resultsPutAway = false;
        else if (mc.screen == null && !resultsPutAway && mc.getOverlay() == null) mc.setScreen(new ResultsScreen());
    }
    private static void stop() { running = false; Hud.clear(); Moments.clear(); MapPictures.clear(); }

    static boolean isPanelKey(int key, int scan) {
        for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (k.getName().equals("key.paintedprophunt.panel")) return k.matches(key, scan);
        return false;
    }

    private static final InputContext PANEL = new InputContext() {
        @Override public int priority() { return 100; }
        @Override public boolean active() { return UiScreens.inGame(); }
        @Override public boolean press(Action a) {
            if (a == Action.PANEL) { UiScreens.openHostPanel(); return true; }
            if (a == Action.HUD && ClientState.phase.playing()) { Hud.minimal = !Hud.minimal; return true; }
            return false;
        }
    };
    /** The round is over: nobody walks, shoots or copies any more. Only the panel key gets through. */
    private static final InputContext RESULTS = new InputContext() {
        @Override public int priority() { return 1000; }
        @Override public boolean active() { return ClientState.phase == Phase.RESULTS && UiScreens.inGame(); }
        @Override public boolean press(Action a) { return a != Action.PANEL && a != Action.SCROLL_IN && a != Action.SCROLL_OUT; }
        @Override public boolean blocksMovement() { return true; }
    };
}
