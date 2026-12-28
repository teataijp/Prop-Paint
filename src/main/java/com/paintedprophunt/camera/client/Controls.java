package com.paintedprophunt.camera.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.InputContext.Action;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.core.Phase;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.client.player.Input;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.*;
import org.lwjgl.glfw.GLFW;

/** Feeds raw key, button and wheel edges into the router in the order they happened, and keeps vanilla from hearing consumed ones. */
public final class Controls {
    static final InputRouter ROUTER = new InputRouter(Inputs.contexts());
    private static final Action[] ACTIONS = Action.values();
    private static Phase phase = Phase.LOBBY;
    private static int matchId;
    private static boolean paused;
    private Controls() {}

    static void listen(IEventBus bus) {
        Inputs.keyName = Keys::name;
        bus.addListener(EventPriority.HIGHEST, Controls::key);
        bus.addListener(EventPriority.HIGHEST, Controls::mouse);
        bus.addListener(EventPriority.HIGHEST, Controls::wheel);
        bus.addListener(EventPriority.LOWEST, Controls::movement);
        bus.addListener(EventPriority.HIGHEST, (InputEvent.InteractionKeyMappingTriggered e) -> { if (vanillaHandsOff()) { e.setSwingHand(false); e.setCanceled(true); } });
        bus.addListener(EventPriority.LOWEST, (ScreenEvent.Opening e) -> { if (e.getNewScreen() != null) ROUTER.releaseAll(); });
    }

    /** An open session and one of its two worlds. Everything below does nothing elsewhere. */
    public static boolean inGame() {
        Minecraft mc = Minecraft.getInstance();
        return ClientState.open && mc.player != null && mc.level != null && Services.maps.isGameLevel(mc.level);
    }
    /** The mod owns view and controls: a match, or practice in the lobby. Otherwise the lobby plays like vanilla. */
    static boolean controlled() { return Director.active(); }
    /** No vanilla attack, use or pick. In lobby practice they stay possible, so the panel and other blocks can be clicked. */
    private static boolean vanillaHandsOff() { return controlled() && ClientState.phase.inMatch(); }

    private static void key(InputEvent.Key e) {
        if (e.getAction() == GLFW.GLFW_REPEAT) { repeat(e); return; }
        boolean press = e.getAction() == GLFW.GLFW_PRESS;
        Minecraft mc = Minecraft.getInstance();
        if (press && (!inGame() || mc.screen != null || mc.getOverlay() != null || InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_F3))) return;
        boolean used = false;
        for (Action a : ACTIONS) {
            KeyMapping k = Keys.of(a);
            if (k == null || !k.matches(e.getKey(), e.getScanCode())) continue;
            if (!press) ROUTER.up(a); else if (Keys.modifier(k)) used |= ROUTER.down(a);
        }
        // Vanilla's swap hands or another mod's shortcut on the same key has already counted this press.
        if (used) for (KeyMapping k : mc.options.keyMappings) if (!Keys.isOurs(k) && !routed(k) && k.matches(e.getKey(), e.getScanCode())) silence(k);
    }

    /** Vanilla counts a repeated key as pressed again: a long Tab would bring up the player list after all. */
    private static void repeat(InputEvent.Key e) {
        boolean used = false;
        for (Action a : ACTIONS) { KeyMapping k = Keys.of(a); used |= k != null && ROUTER.owned(a) && k.matches(e.getKey(), e.getScanCode()); }
        if (used) for (KeyMapping k : Minecraft.getInstance().options.keyMappings) if (!Keys.isOurs(k) && !routed(k) && k.matches(e.getKey(), e.getScanCode())) silence(k);
    }

    private static boolean routed(KeyMapping k) { for (Action a : ACTIONS) if (Keys.of(a) == k) return true; return false; }

    private static void mouse(InputEvent.MouseButton.Pre e) {
        boolean press = e.getAction() == GLFW.GLFW_PRESS;
        Minecraft mc = Minecraft.getInstance();
        if (press && (!inGame() || mc.screen != null || mc.getOverlay() != null || !mc.mouseHandler.isMouseGrabbed() && !ClientServices.editor.isOpen())) return;
        boolean used = false;
        for (Action a : ACTIONS) {
            KeyMapping k = Keys.of(a);
            if (k == null || !k.matchesMouse(e.getButton())) continue;
            if (!press) ROUTER.up(a); else if (Keys.modifier(k)) used |= ROUTER.down(a);
        }
        // Middle click opens vanilla's spectator menu, which would teleport to any player.
        if (used || press && controlled() && mc.player.isSpectator() && e.getButton() == GLFW.GLFW_MOUSE_BUTTON_MIDDLE) e.setCanceled(true);
    }

    private static void wheel(InputEvent.MouseScrollingEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (!inGame() || mc.screen != null || mc.getOverlay() != null) return;
        double d = e.getScrollDeltaY();
        int notches = d == 0 ? 0 : (int) Math.max(1, Math.min(3, Math.abs(d)));
        boolean used = false, free = controlled() && Director.mode() != Director.Mode.FREE;
        for (int i = 0; i < notches; i++) {
            boolean u = ROUTER.tap(d > 0 ? Action.SCROLL_IN : Action.SCROLL_OUT);
            used |= u;
            if (!u && free) Director.zoom(d > 0 ? -1 : 1);
        }
        if (used || free) e.setCanceled(true);
    }

    /** Start of every client tick, before vanilla reads its keys. */
    static void tick(Minecraft mc) {
        if (!inGame()) { ROUTER.clear(); return; }
        if (phase != ClientState.phase || matchId != ClientState.matchId || paused != ClientState.paused) {
            phase = ClientState.phase; matchId = ClientState.matchId; paused = ClientState.paused;
            ROUTER.releaseAll();
        }
        if (mc.screen != null || mc.getOverlay() != null || !mc.isWindowActive()) { ROUTER.releaseAll(); ROUTER.verify(Keys::down); }
        else ROUTER.tick();
    }

    static boolean blocksLook() { return inGame() && ROUTER.blocksLook(); }

    private static void movement(MovementInputUpdateEvent e) {
        if (e.getEntity() != Minecraft.getInstance().player || !inGame()) return;
        Input in = e.getInput();
        boolean own = controlled(), frozen = own && ClientState.paused && ClientState.phase.playing() && Director.mode() != Director.Mode.FREE;
        if (ROUTER.blocksMovement() || frozen) {
            in.up = in.down = in.left = in.right = in.jumping = in.shiftKeyDown = false;
            in.leftImpulse = in.forwardImpulse = 0;
            return;
        }
        boolean cut = false;
        if (in.up && ROUTER.owned(Action.FORWARD)) { in.up = false; cut = true; }
        if (in.down && ROUTER.owned(Action.BACK)) { in.down = false; cut = true; }
        if (in.left && ROUTER.owned(Action.LEFT)) { in.left = false; cut = true; }
        if (in.right && ROUTER.owned(Action.RIGHT)) { in.right = false; cut = true; }
        if (cut) {
            float scale = Math.max(Math.abs(in.leftImpulse), Math.abs(in.forwardImpulse));
            in.forwardImpulse = ((in.up ? 1 : 0) - (in.down ? 1 : 0)) * scale;
            in.leftImpulse = ((in.left ? 1 : 0) - (in.right ? 1 : 0)) * scale;
        }
        if (ROUTER.owned(Action.JUMP)) in.jumping = false;
        // By the key itself, so "toggle sneak" cannot leave it latched, and a Shift held since before a screen does nothing.
        if (ROUTER.owned(Action.SHIFT) || own && !ROUTER.isHeld(Action.SHIFT)) in.shiftKeyDown = false;
    }

    /** Head of Minecraft.handleKeybinds: empties the queues vanilla must not act on. Chat, player list and all other keys keep working. */
    public static void beforeVanillaKeys(Minecraft mc) {
        if (mc.player == null || !controlled()) return;
        Options o = mc.options;
        silence(o.keyTogglePerspective); silence(o.keySwapOffhand); silence(o.keyDrop); silence(o.keyInventory); silence(o.keyAdvancements);
        for (KeyMapping k : o.keyHotbarSlots) silence(k);
        if (vanillaHandsOff()) { silence(o.keyAttack); silence(o.keyUse); silence(o.keyPickItem); }
    }

    private static void silence(KeyMapping k) { while (k.consumeClick()) {} k.setDown(false); }
}
