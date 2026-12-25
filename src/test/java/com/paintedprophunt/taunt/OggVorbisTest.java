package com.paintedprophunt.taunt;

import java.io.ByteArrayOutputStream;
import java.nio.file.*;
import java.util.*;

/** Validation of host clips, with good, broken and hostile files. */
public final class OggVorbisTest {
    static void check(boolean ok, String what) { if (!ok) throw new AssertionError(what); }
    static String bad(byte[] f) { try { OggVorbis.check(f); return null; } catch (OggVorbis.Bad e) { return e.getMessage(); } }
    static void refuse(byte[] f, String part, String what) { String m = bad(f); check(m != null && m.contains(part), what + ": " + m); }

    static List<int[]> pages(byte[] f) {
        List<int[]> l = new ArrayList<>();
        for (int at = 0; at < f.length; ) { int s = f[at + 26] & 255, n = 27 + s; for (int i = 0; i < s; i++) n += f[at + 27 + i] & 255; l.add(new int[]{at, at + n}); at += n; }
        return l;
    }
    static void seal(byte[] f, int[] p) { int c = OggVorbis.crc(f, p[0], p[1]); for (int i = 0; i < 4; i++) f[p[0] + 22 + i] = (byte) (c >> 8 * i); }
    static byte[] with(byte[] f, java.util.function.Consumer<byte[]> edit) { byte[] g = f.clone(); edit.accept(g); for (int[] p : pages(g)) seal(g, p); return g; }
    static byte[] join(byte[]... parts) { ByteArrayOutputStream o = new ByteArrayOutputStream(); for (byte[] p : parts) o.writeBytes(p); return o.toByteArray(); }

    public static void main(String[] x) throws Exception {
        Path samples = Path.of("samples/taunts");
        byte[] boing = Files.readAllBytes(samples.resolve("boing.ogg")), rasp = Files.readAllBytes(samples.resolve("raspberry.ogg"));
        OggVorbis.Info i = OggVorbis.check(boing);
        check(i.channels() == 1 && i.rate() == 44100 && Math.abs(i.seconds() - 1.3) < .02, "sample is read: " + i);
        List<int[]> p = pages(boing);

        refuse(new byte[0], "not an Ogg", "empty"); refuse("ID3 this is an mp3 file".getBytes(), "not an Ogg", "mp3"); refuse("OggS".getBytes(), "damaged", "magic only");
        refuse(Arrays.copyOf(boing, boing.length - 9), "cut off", "cut in a page");
        refuse(Arrays.copyOf(boing, p.get(1)[1]), "no sound", "headers only");
        byte[] flip = boing.clone(); flip[boing.length / 2] ^= 4; refuse(flip, "checksum", "one bit");
        refuse(join(boing, new byte[]{1, 2, 3}), "after the end", "trailing bytes"); refuse(join(boing, rasp), "after the end", "chained streams");
        refuse(join(Arrays.copyOf(boing, p.get(1)[0]), Arrays.copyOfRange(boing, p.get(1)[1], boing.length)), "missing or misplaced", "a page is gone");
        int id = p.getFirst()[0] + 28; // identification packet
        refuse(with(boing, f -> f[id + 11] = 6), "6 channels", "surround"); refuse(with(boing, f -> f[id + 11] = 0), "0 channels", "no channel");
        refuse(with(boing, f -> { f[id + 12] = f[id + 13] = f[id + 14] = 0; f[id + 15] = 0; }), "sample rate", "rate 0"); refuse(with(boing, f -> f[id + 15] = (byte) 0xff), "sample rate", "rate 4 GHz");
        refuse(with(boing, f -> f[id + 28] = (byte) 0xff), "headers", "block sizes"); refuse(with(boing, f -> f[id + 1] = 'O'), "not Vorbis", "Opus like");
        int comment = p.get(1)[0] + 27 + (boing[p.get(1)[0] + 26] & 255);
        refuse(with(boing, f -> { for (int k = 7; k < 11; k++) f[comment + k] = (byte) 0xff; }), "headers", "comment of 4 GB");
        int[] last = p.getLast();
        refuse(with(boing, f -> { for (int k = 6; k < 14; k++) f[last[0] + k] = 0; }), "", "time runs backwards or is empty");
        refuse(with(boing, f -> f[last[0] + 13] = (byte) 0x80), "time stamps", "negative time");
        check(OggVorbis.check(with(boing, f -> f[last[0] + 9] = 1)).seconds() > 300, "claimed length is what counts");
        refuse(with(boing, f -> f[last[0] + 14] ^= 1), "more than one stream", "foreign serial");

        // whatever the bytes are: an answer, never an exception, never a hang
        Random r = new Random(5);
        for (int k = 0; k < 6000; k++) {
            byte[] f = boing.clone();
            for (int e = 1 + r.nextInt(6); e > 0; e--) f[r.nextInt(k % 2 == 0 ? 400 : f.length)] = (byte) r.nextInt();
            if (k % 3 == 0) f = Arrays.copyOf(f, r.nextInt(f.length));
            else try { for (int[] q : pages(f)) seal(f, q); } catch (IndexOutOfBoundsException ignored) {}
            bad(f);
        }

        // a whole folder
        Path d = Files.createTempDirectory("taunts");
        try {
            check(TauntFolder.read(d.resolve("missing")).messages().isEmpty(), "no folder is no problem");
            Files.write(d.resolve("Boing.ogg"), boing); Files.write(d.resolve("boing.OGG"), rasp); Files.write(d.resolve("copy of boing.ogg"), boing); Files.write(d.resolve("raspberry.ogg"), rasp);
            Files.write(d.resolve("song.mp3"), new byte[9]); Files.write(d.resolve("README.txt"), new byte[9]); Files.write(d.resolve("huge.ogg"), new byte[TauntFolder.MAX_BYTES + 1]); Files.createDirectory(d.resolve("folder.ogg"));
            Files.write(d.resolve("long.ogg"), with(boing, f -> f[last[0] + 9] = 1)); Files.write(d.resolve("broken.ogg"), flip);
            TauntFolder.Pool pool = TauntFolder.read(d);
            check(pool.clips().size() == 2, "two different sounds, not " + pool.clips().size());
            String all = String.join("\n", pool.messages());
            for (String s : new String[]{"same name", "same sound as", "only .ogg", "larger than 512 KB", "not a file", "the limit is 6", "checksum"}) check(all.contains(s), "'" + s + "' is missing in\n" + all);
            check(!all.contains("README") && pool.messages().size() == 7, "one line per problem:\n" + all);
            for (int k = 0; k < 60; k++) { int n = k; Files.write(d.resolve("many" + k + ".ogg"), with(boing, f -> { for (int[] q : pages(f)) f[q[0] + 14] = (byte) (n + 1); })); }
            pool = TauntFolder.read(d);
            check(pool.clips().size() == TauntFolder.MAX_CLIPS && String.join("", pool.messages()).contains("one too many"), "number of files is limited: " + pool.clips().size());
        } finally { try (var s = Files.walk(d)) { for (Path f : s.sorted(Comparator.reverseOrder()).toList()) Files.delete(f); } }
    }
}
