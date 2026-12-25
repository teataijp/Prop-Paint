package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/**
 * perf/painting-16: tick cost, allocation, heap and network bytes of a match with 16 bots, first idle, then all painting at once.
 * Numbers for docs/PERFORMANCE.md are the log lines that start with PERF. Not part of "all".
 */
public final class PerfTests {
    /** How one bot paints, in real client payloads. The paint module's PaintTests.register() sets this, because the payloads are its own. */
    public interface Painter {
        /** Opens the editor for the bot's current form, exactly like F does. Server thread. */
        void open(Bot b);
        /** Sends what a client sends in one tick of a fast continuous drag. Server thread, every tick. */
        void drag(Bot b, int tick);
        /** Paint operations the server accepted from this bot so far, to prove that work was done. */
        long accepted(Bot b);
    }
    public static volatile Painter painter;

    private static final com.sun.management.ThreadMXBean THREADS = (com.sun.management.ThreadMXBean) ManagementFactory.getThreadMXBean();
    private static volatile List<long[]> samples;
    private static long begin, alloc, inbound;

    private PerfTests() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (ServerTickEvent.Pre e) -> { if (samples != null) { alloc = THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId()); begin = System.nanoTime(); } });
        // LOW runs after every module and before the bots themselves, which are LOWEST
        NeoForge.EVENT_BUS.addListener(EventPriority.LOW, (ServerTickEvent.Post e) -> { var s = samples; if (s != null && begin != 0) s.add(new long[]{System.nanoTime() - begin, THREADS.getThreadAllocatedBytes(Thread.currentThread().threadId()) - alloc, inbound}); inbound = 0; });
        DevMod.addManual("perf/painting-16", PerfTests::painting);
        DevMod.addManual("perf/two-matches", PerfTests::twoMatches);
    }

    private static void painting(TestCtx t) throws Exception {
        List<Bot> bots = new ArrayList<>();
        for (int i = 0; i < 16; i++) bots.add(t.bot("Painter" + i));
        t.ticks(400); // chunk loading of the joins is over
        t.log("PERF conditions: " + Runtime.getRuntime().availableProcessors() + " processors, max heap " + (Runtime.getRuntime().maxMemory() >> 20) + " MB, Java " + System.getProperty("java.version") + ", 16 bots, view distance " + t.get(() -> t.server.getPlayerList().getViewDistance()));
        measure(t, bots, "connected", 200, null);
        if (Tour.inert(Services.game)) throw new DevMod.Skip("game module is still the inert default, only the connection cost was measured");
        if (!t.get(() -> Services.game.open())) t.run(() -> t.server.getCommands().performPrefixedCommand(bots.getFirst().player.createCommandSourceStack().withPermission(4), "paint lobby"));
        t.until(600, "an open session", () -> Services.game.open());
        t.run(() -> Services.game.startMatch());
        t.until(1200, "preparation", () -> Services.game.phase() == Phase.PREPARE); t.ticks(60);
        measure(t, bots, "prepare, idle", 200, null);
        Painter p = painter;
        if (p == null || Tour.inert(Services.paint)) throw new DevMod.Skip("no painter registered by the paint module, only idle cost was measured");
        List<Bot> painting = t.get(() -> bots.stream().filter(b -> Services.game.get(b.id()).role != Role.SPECTATOR).toList());
        t.run(() -> painting.forEach(p::open)); t.ticks(10);
        long before = t.get(() -> painting.stream().mapToLong(p::accepted).sum());
        measure(t, bots, painting.size() + " painting", 600, tick -> { for (Bot b : painting) p.drag(b, tick); });
        t.ticks(20); long done = t.get(() -> painting.stream().mapToLong(p::accepted).sum()) - before;
        t.log("PERF accepted paint operations " + done); t.check(done > 0, "the server accepted paint");
        t.run(() -> Services.game.endToLobby()); t.until(600, "lobby", () -> Services.game.phase() == Phase.LOBBY); t.ticks(40);
        t.log("PERF heap after reset " + heap() + " MB");
    }

    /** Two whole matches in a row: 16 players paint, half the hiders are shot, everything is reset. What stays allocated afterwards must not grow. */
    private static void twoMatches(TestCtx t) throws Exception {
        List<Bot> bots = new ArrayList<>(); for (int i = 0; i < 16; i++) bots.add(t.bot("Painter" + i));
        t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint lobby")); t.until(600, "an open session", () -> Services.game.open()); t.ticks(400);
        t.log("PERF conditions: " + Runtime.getRuntime().availableProcessors() + " processors, max heap " + (Runtime.getRuntime().maxMemory() >> 20) + " MB, Java " + System.getProperty("java.version") + ", 16 bots, real Test Arena, 20 ticks per second");
        t.log("PERF heap at the desk before the first match " + heap() + " MB");
        for (int m = 1; m <= 2; m++) {
            String n = "match " + m; t.run(() -> Services.game.startMatch()); t.until(1200, "preparation", () -> Services.game.phase() == Phase.PREPARE); t.ticks(40);
            t.run(() -> bots.forEach(painter::open)); t.ticks(5); long before = t.get(() -> bots.stream().mapToLong(painter::accepted).sum());
            measure(t, bots, n + ", preparation, all paint", 300, tick -> { for (Bot b : bots) painter.drag(b, tick); });
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint time set 1")); t.until(200, "hunt", () -> Services.game.phase() == Phase.HUNT);
            int[] shot = {0};
            measure(t, bots, n + ", hunt, all paint, 7 hits", 300, tick -> {
                for (Bot b : bots) if (Services.game.get(b.id()).alive) painter.drag(b, tick);
                if (tick % 40 == 20 && shot[0] < 7) { var s = Services.game.living(Role.SEEKER).getFirst(); var h = Services.game.living(Role.HIDER).getFirst(); Services.game.resolveShot(s, h, h.body().position(), new net.minecraft.world.phys.Vec3(1, 0, 0)); shot[0]++; }
            });
            t.check(t.get(() -> Services.game.living(Role.HIDER).size()) == 8 && t.get(() -> Services.remains.count()) == 7, "seven hits"); long ops = t.get(() -> bots.stream().mapToLong(painter::accepted).sum()) - before; t.log("PERF " + n + ": " + ops + " paint operations accepted"); t.check(ops > 5000, "painted");
            // the packets of the change itself belong to the window
            measure(t, bots, n + ", end of the hunt, 15 paintings to 16 players", 100, tick -> { if (tick == 0) t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint time set 1"); }); t.check(t.get(() -> Services.game.phase()) == Phase.RESULTS, "results");
            measure(t, bots, n + ", back to the desk, new gallery", 200, tick -> { if (tick == 0) t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint skip"); }); t.check(t.get(() -> Services.game.phase()) == Phase.LOBBY, "lobby");
            t.log("PERF heap at the desk after " + n + ": " + heap() + " MB");
        }
        t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close"));
    }

    private static void measure(TestCtx t, List<Bot> bots, String what, int ticks, java.util.function.IntConsumer work) throws Exception {
        long heap = heap();
        t.run(() -> { for (Bot b : bots) { b.clearInbox(); b.meter = new PacketMeter(t.server.registryAccess()); } });
        List<long[]> s = java.util.Collections.synchronizedList(new ArrayList<>()); begin = 0; samples = s;
        for (int i = 0; i < ticks; i++) { int k = i; if (work != null) t.run(() -> { long n = System.nanoTime(); work.accept(k); inbound += System.nanoTime() - n; }); t.ticks(1); }
        samples = null;
        t.run(() -> bots.forEach(b -> b.received(Object.class)));
        double[] ms = s.stream().mapToDouble(x -> x[0] / 1e6).sorted().toArray(); int n = ms.length;
        t.log(String.format(Locale.ROOT, "PERF %s: tick avg %.2f ms, p95 %.2f, p99 %.2f, max %.2f; inbound handling avg %.2f ms, max %.2f; allocated %.0f KB per tick; heap %d -> %d MB; %d ticks", what,
                java.util.Arrays.stream(ms).average().orElse(0), ms[(int) (n * .95)], ms[(int) (n * .99)], ms[n - 1], s.stream().mapToLong(x -> x[2]).average().orElse(0) / 1e6, s.stream().mapToLong(x -> x[2]).max().orElse(0) / 1e6,
                s.stream().mapToLong(x -> x[1]).average().orElse(0) / 1024, heap, heap(), n));
        double sec = n / 20.0; PacketMeter one = bots.getFirst().meter; long all = bots.stream().mapToLong(b -> b.meter.total("")[2]).sum();
        t.log(String.format(Locale.ROOT, "PERF %s: to one client %.1f KB/s plain, %.1f KB/s on the wire, ours %.1f KB/s; to all %.1f KB/s", what, one.total("")[1] / sec / 1024, one.total("")[2] / sec / 1024, one.total("paintedprophunt:")[2] / sec / 1024, all / sec / 1024));
        one.by.entrySet().stream().sorted(Comparator.comparingLong(e -> -e.getValue()[2])).limit(6).forEach(e -> t.log(String.format(Locale.ROOT, "PERF %s:   %s %d packets, %.2f KB/s", what, e.getKey(), e.getValue()[0], e.getValue()[2] / sec / 1024)));
        t.run(() -> bots.forEach(b -> b.meter = null));
    }

    private static long heap() throws InterruptedException {
        long best = Long.MAX_VALUE;
        for (int i = 0; i < 3; i++) { System.gc(); Thread.sleep(150); best = Math.min(best, Runtime.getRuntime().totalMemory() - Runtime.getRuntime().freeMemory()); }
        return best >> 20;
    }
}
