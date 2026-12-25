package com.paintedprophunt.client;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.ui.client.HostScreen;
import com.paintedprophunt.ui.client.ResultsScreen;
import net.minecraft.client.Minecraft;

/** Opens the mod's screens. Client thread. */
public final class UiScreens {
    private UiScreens() {}

    /** The match panel: controls for the host, a list to read for everybody else. Results while they are being shown. */
    public static void openHostPanel() {
        Minecraft mc = Minecraft.getInstance();
        if (!inGame()) return;
        mc.setScreen(ClientState.phase == Phase.RESULTS ? new ResultsScreen() : new HostScreen());
    }
    /** An open session, and the player stands in one of its worlds. */
    public static boolean inGame() { Minecraft mc = Minecraft.getInstance(); return ClientState.open && mc.player != null && mc.level != null && Services.maps.isGameLevel(mc.level); }
}
