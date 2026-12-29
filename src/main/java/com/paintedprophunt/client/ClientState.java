package com.paintedprophunt.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Snapshot;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.client.Minecraft;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** What the server told this client. Written only by the payload handlers of the named module, read by everyone. Main thread only. */
public final class ClientState {
    private ClientState() {}
    // game module
    public static boolean open, paused, host, operator, testing;
    /** Why the match is paused, for the HUD, or empty. */
    public static String pauseReason = "";
    public static Phase phase = Phase.LOBBY;
    public static int matchId, remainingTicks;
    public static long huntTicks;
    /** Ticks until the next forced taunt, -1 when none is scheduled (written by the taunt module). */
    public static int tauntTicks = -1;
    public static MatchSettings settings = MatchSettings.DEFAULT;
    /** The host pressed Start and the arena is being built; everyone is still in the lobby. */
    public static boolean loading;
    /** Reasons the match cannot start, shown to the host. */
    public static List<String> startProblems = List.of();
    public static final Map<UUID, BodyView> bodies = new LinkedHashMap<>();
    /** This player tries out hider forms in the lobby. */
    public static boolean practice;
    // game module, RESULTS phase
    public static List<Snapshot> results = List.of();
    public static Role winner;
    // map module
    public record MapCard(String id, String name, String description, int minPlayers, int maxPlayers, byte[] preview, String problem) {}
    public static List<MapCard> maps = List.of();
    // seeker module: own rounds, -1 infinite; ticks until the rifle is ready
    public static int ammo = -1, cooldown;

    public static BodyView body(UUID id) { return bodies.get(id); }
    public static BodyView me() { var p = Minecraft.getInstance().player; return p == null ? null : bodies.get(p.getUUID()); }
    public static boolean live() { return open && phase.playing() && !paused; }
    public static boolean hiding() { BodyView m = me(); return m != null && (live() && m.livingHider() || practice); }
    public static boolean seeking() { BodyView m = me(); return m != null && live() && m.livingSeeker(); }
    /** Has a painted body under own control right now. */
    /** Whether living hiders may watch each other. Not in Infection: whoever is found becomes a seeker and would know where the others hide. */
    public static boolean mayWatchHiders() { return phase.playing() && settings.elimination() != com.paintedprophunt.core.ElimMode.INFECTION; }
    public static boolean playing() { return hiding() || seeking(); }
    public static boolean spectating() { BodyView m = me(); return open && phase.playing() && (m == null || !m.alive()); }

    public static void reset() {
        open = paused = host = operator = testing = practice = loading = false; pauseReason = ""; phase = Phase.LOBBY; matchId = remainingTicks = cooldown = 0; huntTicks = 0;
        tauntTicks = ammo = -1; settings = MatchSettings.DEFAULT; startProblems = List.of(); bodies.clear(); results = List.of(); winner = null; maps = List.of();
    }
}
