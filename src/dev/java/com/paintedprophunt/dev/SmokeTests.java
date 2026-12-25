package com.paintedprophunt.dev;

public final class SmokeTests {
    public static void register() {
        DevMod.add("smoke/bots", t -> {
            Bot a = t.bot("Ada"), b = t.bot("Ben");
            t.ticks(20);
            t.check(t.get(() -> t.server.getPlayerList().getPlayerCount()) == 2, "two bots joined");
            t.run(b::disconnect);
            t.ticks(2);
            t.check(t.get(() -> t.server.getPlayerList().getPlayerCount()) == 1, "one bot left");
        });
    }
}
