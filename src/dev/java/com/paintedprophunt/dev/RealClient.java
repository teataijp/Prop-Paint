package com.paintedprophunt.dev;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/** Server-side remote control of one real client process. Call from the test thread, never from the server thread. */
public final class RealClient {
    private static final AtomicInteger IDS = new AtomicInteger();
    private final Map<Integer, CompletableFuture<DevNet.Ack>> open = new ConcurrentHashMap<>();
    public final ServerPlayer player;

    RealClient(ServerPlayer p) { player = p; }

    void ack(DevNet.Ack a) { var f = open.remove(a.id()); if (f != null) f.complete(a); }

    /** An operation under way, so two clients can work at the same moment. */
    public final class Call {
        private final int id; private final String what; private final CompletableFuture<DevNet.Ack> f = new CompletableFuture<>();
        private Call(String name, String args) {
            id = IDS.incrementAndGet(); what = name + " " + args;
            open.put(id, f);
            PacketDistributor.sendToPlayer(player, new DevNet.Op(id, name, args));
        }
        public String done() {
            try {
                DevNet.Ack a = f.get(90, TimeUnit.SECONDS);
                if (!a.ok()) throw new AssertionError(player.getScoreboardName() + " " + what + ": " + a.text());
                return a.text();
            } catch (InterruptedException | java.util.concurrent.ExecutionException | java.util.concurrent.TimeoutException e) {
                open.remove(id);
                throw new AssertionError(player.getScoreboardName() + " did not answer " + what);
            }
        }
    }

    /** Starts an operation without waiting. Operations are listed in ClientRunner. */
    public Call go(String name, Object... args) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < args.length; i++) sb.append(i == 0 ? "" : "|").append(args[i]);
        return new Call(name, sb.toString());
    }

    /** Runs one operation and waits for the answer. */
    public String op(String name, Object... args) { return go(name, args).done(); }

    /** Closes the client. No answer comes back, the connection goes away. */
    public void quit() { PacketDistributor.sendToPlayer(player, new DevNet.Op(0, "quit", "")); }

    /** The client's whole state dump. Keys are listed in ClientRunner.state; a participant is "body.NAME" = role,alive,form,entity,locked,prone,connected. */
    public Map<String, String> state() {
        Map<String, String> m = new java.util.LinkedHashMap<>();
        for (String l : op("state").split("\n")) {
            int i = l.indexOf('='); if (i < 0) continue;
            if (l.startsWith("body=")) { int c = l.indexOf(','); m.put("body." + l.substring(5, c), l.substring(c + 1)); } else m.put(l.substring(0, i), l.substring(i + 1));
        }
        return m;
    }
    public String state(String key) { return state().getOrDefault(key, ""); }
    public String name() { return player.getScoreboardName(); }
}
