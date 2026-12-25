package com.paintedprophunt.paint.client;

import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.RecentColors;
import com.paintedprophunt.core.paint.PaintAction;
import com.paintedprophunt.core.paint.PaintReplica;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.core.paint.Rect;
import com.paintedprophunt.paint.PaintNet;
import io.netty.buffer.Unpooled;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Connects the replica to the game. The editor talks to com.paintedprophunt.client.PaintActions instead. */
public final class PaintClient {
    private PaintClient() {}

    public static final PaintReplica REPLICA = new PaintReplica(new PaintReplica.Out() {
        @Override public void dirty(UUID player, String form, int surface, Rect r) { ClientServices.forms.dirty(player, form, surface, r.x(), r.y(), r.w(), r.h()); }
        @Override public void resync(int[] handles) { PaintClient.send(new PaintNet.Resync(handles)); }
        @Override public void send(int session, int firstSeq, List<PaintAction> actions) { PaintClient.send(new PaintNet.Edit(session, match, firstSeq, actions)); }
    });
    public static UUID target;
    public static String form = "";
    /** Match the open session belongs to. */
    private static int match;
    public static PaintNet.Reason problem = PaintNet.Reason.NONE;
    public static List<PaintNet.Partner> partners = List.of();

    public static void init() {
        ClientServices.paints = new ClientServices.Paints() { @Override public Painting get(UUID player, String formKey) { return REPLICA.get(player, formKey); } };
        PaintNet.client = PaintClient::receive;
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> REPLICA.tick());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> clear());
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingIn e) -> clear());
    }

    private static void clear() { REPLICA.clear(); target = null; form = ""; problem = PaintNet.Reason.NONE; partners = List.of(); RecentColors.clear(); }

    public static void send(CustomPacketPayload p) { if (Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(p); }

    /** Own body and round allow painting at this moment. */
    public static boolean allowed() { return ClientState.open && !ClientState.paused && ClientState.playing(); }

    public static boolean begin(UUID who, String key) {
        end();
        BodyView b = ClientState.body(who);
        if (!allowed() || b == null || !b.appearance().formKey().equals(key)) return false;
        target = who; form = key; match = ClientState.matchId; problem = PaintNet.Reason.NONE;
        send(new PaintNet.Open(REPLICA.open(who, key), match, who, key));
        return true;
    }

    public static void end() {
        if (target == null) return;
        int s = REPLICA.session();
        REPLICA.close();
        target = null; form = "";
        if (s != 0) send(new PaintNet.Close(s));
    }

    private static void receive(CustomPacketPayload payload) {
        switch (payload) {
            case PaintNet.Live l -> { for (PaintNet.Batch b : l.batches()) REPLICA.live(b.handle(), b.player(), b.form(), b.first(), b.ops()); }
            case PaintNet.Ack a -> { REPLICA.ack(a.session(), a.seq(), a.undo(), a.redo()); if (a.reason() != PaintNet.Reason.NONE) problem = a.reason(); }
            case PaintNet.Closed c -> {
                boolean mine = target != null && (REPLICA.session() == c.session() || REPLICA.session() == 0);
                REPLICA.closed(c.session());
                if (!mine) return;
                target = null; form = ""; problem = c.reason();
                ClientServices.editor.close();
            }
            case PaintNet.Index i -> REPLICA.index(i.defs());
            case PaintNet.Chunk c -> REPLICA.snapshot(c.handle(), c.revision(), c.first(), c.last(), Unpooled.wrappedBuffer(c.tiles()));
            case PaintNet.Drop d -> REPLICA.drop(d.handles());
            case PaintNet.Partners p -> partners = new ArrayList<>(p.list());
            default -> {}
        }
    }
}
