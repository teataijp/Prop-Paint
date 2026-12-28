package com.paintedprophunt.camera.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.paintedprophunt.client.InputContext.Action;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyModifier;
import org.lwjgl.glfw.GLFW;

import java.util.EnumMap;

/** Bindings. Movement, attack, use, jump and sneak keep the player's own vanilla keys; the rest get mappings in one category. */
public final class Keys {
    private static final IKeyConflictContext GAME = new IKeyConflictContext() {
        @Override public boolean isActive() { return Controls.inGame(); }
        @Override public boolean conflicts(IKeyConflictContext o) { return o == this; }
    };
    private static final EnumMap<Action, KeyMapping> OWN = new EnumMap<>(Action.class);
    static {
        own(Action.PAINT, "paint", GLFW.GLFW_KEY_F); own(Action.REVERT, "revert", GLFW.GLFW_KEY_R); own(Action.TAUNT, "taunt", GLFW.GLFW_KEY_G);
        own(Action.PANEL, "panel", GLFW.GLFW_KEY_H); own(Action.HUD, "hud", GLFW.GLFW_KEY_J);
        own(Action.TURN_LEFT, "turn_left", GLFW.GLFW_KEY_Q); own(Action.TURN_RIGHT, "turn_right", GLFW.GLFW_KEY_E); own(Action.FREE_CAMERA, "free_camera", GLFW.GLFW_KEY_LEFT_ALT); own(Action.WATCH, "watch", GLFW.GLFW_KEY_TAB);
    }
    private Keys() {}

    private static void own(Action a, String name, int key) {
        OWN.put(a, new KeyMapping("key.paintedprophunt." + name, GAME, InputConstants.Type.KEYSYM, key, "key.categories.paintedprophunt"));
    }
    static void register(RegisterKeyMappingsEvent e) { OWN.values().forEach(e::register); }
    public static boolean isOurs(KeyMapping k) { return k.getKeyConflictContext() == GAME; }

    /** Null for the wheel. */
    static KeyMapping of(Action a) {
        Options o = Minecraft.getInstance().options;
        return switch (a) {
            case ATTACK -> o.keyAttack; case USE -> o.keyUse; case SHIFT -> o.keyShift; case JUMP -> o.keyJump;
            case FORWARD -> o.keyUp; case BACK -> o.keyDown; case LEFT -> o.keyLeft; case RIGHT -> o.keyRight;
            case SCROLL_IN, SCROLL_OUT -> null;
            default -> OWN.get(a);
        };
    }
    /** Ctrl, Shift or Alt asked for by the binding is down. Without one, held modifiers do not matter: Shift is a game key here. */
    static boolean modifier(KeyMapping k) { return k.getKeyModifier() == KeyModifier.NONE || k.getKeyModifier().isActive(null); }

    /** Whether the key is physically down. Keys that cannot be asked count as up. */
    static boolean down(Action a) {
        KeyMapping k = of(a);
        if (k == null || k.isUnbound()) return false;
        long w = Minecraft.getInstance().getWindow().getWindow();
        return switch (k.getKey().getType()) {
            case KEYSYM -> InputConstants.isKeyDown(w, k.getKey().getValue());
            case MOUSE -> GLFW.glfwGetMouseButton(w, k.getKey().getValue()) == GLFW.GLFW_PRESS;
            case SCANCODE -> false;
        };
    }

    /** Short enough for a key cap. */
    static String name(Action a) {
        KeyMapping k = of(a);
        if (k == null) return Component.translatable("key.paintedprophunt.cap.wheel").getString();
        if (k.isUnbound()) return Component.translatable("key.paintedprophunt.cap.unbound").getString();
        int v = k.getKey().getValue();
        if (k.getKey().getType() == InputConstants.Type.MOUSE && v < 3) return Component.translatable("key.paintedprophunt.cap.mouse" + v).getString();
        if (k.getKey().getType() == InputConstants.Type.KEYSYM && k.getKeyModifier() == KeyModifier.NONE && v == GLFW.GLFW_KEY_LEFT_SHIFT) return Component.translatable("key.paintedprophunt.cap.shift").getString();
        if (k.getKey().getType() == InputConstants.Type.KEYSYM && k.getKeyModifier() == KeyModifier.NONE && v == GLFW.GLFW_KEY_LEFT_ALT) return Component.translatable("key.paintedprophunt.cap.alt").getString();
        String s = k.getTranslatedKeyMessage().getString();
        return s.length() == 1 ? s.toUpperCase(java.util.Locale.ROOT) : s;
    }
}
