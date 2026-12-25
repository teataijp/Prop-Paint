package com.paintedprophunt.game.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.api.Snapshot;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.game.GameModule;
import com.paintedprophunt.game.GameNet;
import com.paintedprophunt.game.SnapshotIO;
import com.paintedprophunt.game.StandIn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/** Client half of the match engine: fills ClientState, counts the clock on between packets, holds paused players still. */
public final class GameClient {
    private GameClient() {}

    private static int resultMatch = -1;
    private static byte[][][] pieces = {};
    private static Snapshot[] entries = {};

    public static void init(IEventBus bus) {
        BodyView.CLIENT = GameClient::view;
        // A drawable default: the render module registers its own renderer for this type later in the same event and replaces it.
        bus.addListener((EntityRenderersEvent.RegisterRenderers e) -> e.registerEntityRenderer(GameModule.STANDIN.get(), NoopRenderer::new));
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> clear());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener((PlayerTickEvent.Pre e) -> { if (e.getEntity() instanceof LocalPlayer p && held()) p.setDeltaMovement(Vec3.ZERO); });
        NeoForge.EVENT_BUS.addListener((MovementInputUpdateEvent e) -> {
            if (!held()) return;
            var i = e.getInput();
            i.leftImpulse = i.forwardImpulse = 0; i.up = i.down = i.left = i.right = i.jumping = i.shiftKeyDown = false;
        });
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            var l = Minecraft.getInstance().level;
            if (ClientState.open && l != null && e.getNewScreen() instanceof InventoryScreen && Services.maps.isGameLevel(l)) e.setCanceled(true);
        });
    }

    private static BodyView view(Entity e) {
        if (!ClientState.open || !Services.maps.isGameLevel(e.level())) return null;
        if (e instanceof Player) { BodyView v = ClientState.bodies.get(e.getUUID()); return v != null && v.connected() ? v : null; }
        if (e instanceof StandIn s) { UUID o = s.owner(); BodyView v = o == null ? null : ClientState.bodies.get(o); return v == null || v.connected() ? null : v; }
        return null;
    }

    private static boolean held() { BodyView me; return ClientState.open && ClientState.paused && ClientState.phase.playing() && (me = ClientState.me()) != null && me.alive(); }

    private static void tick() {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientState.open || mc.level == null || mc.player == null || mc.isPaused()) return;
        if (ClientState.phase.inMatch() && !ClientState.paused) {
            if (ClientState.remainingTicks > 0) ClientState.remainingTicks--;
            if (ClientState.phase == Phase.HUNT) ClientState.huntTicks++;
        }
        // The server keeps a following spectator at the followed body and ignores movement packets; agree with it.
        if (!ClientState.spectating() || !mc.player.isSpectator() || ClientState.settings.elimination() == ElimMode.FREE) return;
        UUID f = ClientServices.cameras.followed();
        BodyView v = f == null ? null : ClientState.bodies.get(f);
        Entity body = v == null || v.entityId() < 0 ? null : mc.level.getEntity(v.entityId());
        if (body != null && body != mc.player) { mc.player.setPos(body.position()); mc.player.setDeltaMovement(Vec3.ZERO); }
    }

    private static void clear() { ClientState.reset(); resultMatch = -1; pieces = new byte[0][][]; entries = new Snapshot[0]; }

    public static void state(GameNet.State s) {
        if (!s.open()) { clear(); return; }
        ClientState.open = true; ClientState.matchId = s.matchId(); ClientState.phase = s.phase(); ClientState.remainingTicks = s.remaining(); ClientState.huntTicks = s.hunt();
        ClientState.paused = s.paused(); ClientState.host = s.host(); ClientState.operator = s.operator(); ClientState.testing = s.testing(); ClientState.practice = s.practice(); ClientState.loading = s.loading();
        ClientState.pauseReason = s.pause().getString(); ClientState.winner = s.winner().orElse(null);
        if (s.phase() != Phase.RESULTS && !ClientState.results.isEmpty()) { ClientState.results = List.of(); resultMatch = -1; pieces = new byte[0][][]; entries = new Snapshot[0]; }
    }

    public static void settings(GameNet.Settings s) {
        ClientState.settings = s.settings();
        ClientState.startProblems = s.problems().stream().map(Component::getString).toList();
    }

    public static void bodies(GameNet.Bodies b) {
        if (b.fresh()) ClientState.bodies.clear();
        for (UUID u : b.gone()) ClientState.bodies.remove(u);
        for (BodyView v : b.bodies()) ClientState.bodies.put(v.id(), v);
    }

    public static void result(GameNet.Result r, RegistryAccess registries) {
        if (r.matchId() != ClientState.matchId || ClientState.phase != Phase.RESULTS) return;
        if (r.entries() < 1 || r.entries() > 1024 || r.pieces() < 1 || r.pieces() > 1024 || r.entry() < 0 || r.entry() >= r.entries() || r.piece() < 0 || r.piece() >= r.pieces()) return;
        if (r.matchId() != resultMatch || entries.length != r.entries()) { resultMatch = r.matchId(); pieces = new byte[r.entries()][][]; entries = new Snapshot[r.entries()]; }
        if (entries[r.entry()] != null) return;
        byte[][] mine = pieces[r.entry()];
        if (mine == null || mine.length != r.pieces()) mine = pieces[r.entry()] = new byte[r.pieces()][];
        mine[r.piece()] = r.data();
        if (Arrays.stream(mine).anyMatch(Objects::isNull)) return;
        byte[] all = new byte[Arrays.stream(mine).mapToInt(a -> a.length).sum()];
        int at = 0;
        for (byte[] a : mine) { System.arraycopy(a, 0, all, at, a.length); at += a.length; }
        pieces[r.entry()] = null;
        try { entries[r.entry()] = SnapshotIO.read(all, registries); }
        catch (Exception e) { PaintedPropHunt.LOG.warn("Unreadable results entry", e); return; }
        List<Snapshot> known = new ArrayList<>();
        for (Snapshot s : entries) if (s != null) known.add(s);
        ClientState.results = List.copyOf(known);
    }
}
