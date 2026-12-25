package com.paintedprophunt.dev;

import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;

/** Linear test script API. The test body runs on its own thread; run/get hop onto the server thread. */
public final class TestCtx {
    private static final Object TICK = new Object();
    private static long tick;
    public final MinecraftServer server;
    public final String name;

    TestCtx(MinecraftServer server, String name) { this.server = server; this.name = name; }

    static void onTick() { synchronized (TICK) { tick++; TICK.notifyAll(); } }

    public ServerLevel level() { return server.overworld(); }

    public void run(Runnable r) { get(() -> { r.run(); return null; }); }

    public <T> T get(Callable<T> c) {
        CompletableFuture<T> f = new CompletableFuture<>();
        server.execute(() -> { try { f.complete(c.call()); } catch (Throwable e) { f.completeExceptionally(e); } });
        try { return f.get(60, TimeUnit.SECONDS); }
        catch (java.util.concurrent.ExecutionException e) { if (e.getCause() instanceof DevMod.Skip s) throw s; throw new AssertionError(e.getCause().toString(), e.getCause()); }
        catch (Exception e) { throw new AssertionError(e); }
    }

    /** Waits for n full server ticks. */
    public void ticks(int n) throws InterruptedException {
        synchronized (TICK) { long end = tick + n; while (tick < end) TICK.wait(10_000); }
    }

    public void until(int maxTicks, String what, BooleanSupplier cond) throws InterruptedException {
        for (int i = 0; i < maxTicks; i++) { if (get(cond::getAsBoolean)) return; ticks(1); }
        throw new AssertionError("timed out waiting for: " + what);
    }

    public void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    public void near(double actual, double expected, double tol, String what) {
        if (Math.abs(actual - expected) > tol) throw new AssertionError(what + ": expected " + expected + " +/- " + tol + " but was " + actual);
    }
    public void log(String s) { PaintedPropHunt.LOG.info("[PPTEST]   {}: {}", name, s); }

    /** Joins a simulated player through the real login path. */
    public Bot bot(String botName) { return get(() -> Bot.join(server, botName)); }

    void cleanup() throws InterruptedException {
        run(() -> { for (Bot b : DevMod.BOTS) b.disconnect(); });
        ticks(2);
    }
}
