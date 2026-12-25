package com.paintedprophunt.taunt.client;

import com.paintedprophunt.taunt.TauntFolder;

import java.nio.file.*;

/** Decoding with the game's own decoder. Damaged data must end in null, not in an exception. */
public final class ClipDecodeTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }

    public static void main(String[] x) throws Exception {
        for (String n : new String[]{"boing", "raspberry"}) {
            byte[] d = Files.readAllBytes(Path.of("samples/taunts/" + n + ".ogg"));
            ClipStore.Pcm p = ClipStore.decode(d);
            check(p != null && p.rate() == 44100 && Math.abs(p.samples().length / 2 / 44100.0 - (n.equals("boing") ? 1.3 : 1.1)) < .03, n + " length " + (p == null ? null : p.samples().length));
            int peak = 0; for (int i = 0; i < p.samples().length; i += 2) peak = Math.max(peak, Math.abs(p.samples()[i] & 255 | p.samples()[i + 1] << 8));
            check(peak > 15000, n + " is audible, peak " + peak);
        }
        check(ClipStore.decode(new byte[100]) == null, "garbage");
        check(TauntFolder.id(new byte[1]).equals(TauntFolder.id(new byte[1])) && !TauntFolder.id(new byte[1]).equals(TauntFolder.id(new byte[2])), "content names the clip");
    }
}
