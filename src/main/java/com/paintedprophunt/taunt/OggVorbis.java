package com.paintedprophunt.taunt;

/**
 * Structural check of an Ogg Vorbis file without decoding it: every page (length, order, checksum), the three Vorbis headers, and the length
 * from the last granule position. A dedicated server has no Vorbis decoder, and clients never see a file that fails here.
 */
public final class OggVorbis {
    private OggVorbis() {}
    public record Info(int channels, int rate, double seconds) {}
    /** The message completes a sentence that starts with the file name. */
    public static final class Bad extends Exception { public Bad(String why) { super(why, null, false, false); } }

    private static final int MAX_HEADER = 256 << 10;
    private static final int[] CRC = new int[256];
    static {
        for (int i = 0; i < 256; i++) { int r = i << 24; for (int k = 0; k < 8; k++) r = (r << 1) ^ (r < 0 ? 0x04c11db7 : 0); CRC[i] = r; }
    }

    public static Info check(byte[] f) throws Bad {
        if (f.length < 4 || !magic(f, 0)) throw new Bad("is not an Ogg file");
        int at = 0, serial = 0, packets = 0, page = 0, channels = 0, rate = 0;
        long end = -1;
        boolean open = false, eos = false;
        byte[] packet = new byte[1024]; int n = 0; // only the three header packets are collected
        while (at < f.length) {
            if (eos) throw new Bad("has something after the end of the sound (several streams in one file are not supported)");
            if (at + 27 > f.length || !magic(f, at) || f[at + 4] != 0) throw new Bad("is damaged at byte " + at);
            int flags = f[at + 5], segments = f[at + 26] & 255, body = at + 27 + segments;
            if (body > f.length) throw new Bad("is cut off");
            int size = 0;
            for (int i = 0; i < segments; i++) size += f[at + 27 + i] & 255;
            if (body + size > f.length) throw new Bad("is cut off");
            if (crc(f, at, body + size) != le32(f, at + 22)) throw new Bad("is damaged (wrong checksum in page " + page + ")");
            if (page == 0) serial = le32(f, at + 14);
            if (le32(f, at + 14) != serial) throw new Bad("contains more than one stream");
            if (le32(f, at + 18) != page || (page == 0) != ((flags & 2) != 0)) throw new Bad("has missing or misplaced pages");
            if (((flags & 1) != 0) != open) throw new Bad("has broken packets");
            int p = body;
            for (int i = 0; i < segments; i++) {
                int len = f[at + 27 + i] & 255;
                if (packets < 3) {
                    if (n + len > MAX_HEADER) throw new Bad("has oversized headers");
                    if (n + len > packet.length) packet = java.util.Arrays.copyOf(packet, Math.max(n + len, packet.length * 2));
                    System.arraycopy(f, p, packet, n, len); n += len;
                }
                p += len;
                open = len == 255;
                if (open) continue;
                if (packets < 3) {
                    header(packet, n, packets);
                    if (packets == 0) { channels = packet[11] & 255; rate = le32(packet, 12); }
                    n = 0;
                }
                packets++;
            }
            long granule = le64(f, at + 6);
            if (granule != -1) { if (granule < 0 || granule < end) throw new Bad("has impossible time stamps"); end = granule; }
            eos = (flags & 4) != 0;
            at = body + size; page++;
        }
        if (packets < 4 || end <= 0) throw new Bad("contains no sound");
        return new Info(channels, rate, end / (double) rate);
    }

    private static void header(byte[] p, int n, int index) throws Bad {
        if (n < 7 || p[1] != 'v' || p[2] != 'o' || p[3] != 'r' || p[4] != 'b' || p[5] != 'i' || p[6] != 's' || p[0] != 1 + 2 * index)
            throw new Bad(index == 0 ? "is Ogg, but not Vorbis (Opus, for example, does not work)" : "has broken Vorbis headers");
        if (index == 0) {
            int channels = n > 11 ? p[11] & 255 : 0, rate = n >= 30 ? le32(p, 12) : 0;
            if (n != 30 || le32(p, 7) != 0) throw new Bad("has broken Vorbis headers");
            if (channels < 1 || channels > 2) throw new Bad("has " + channels + " channels; use mono");
            if (rate < 8000 || rate > 96000) throw new Bad("has a sample rate of " + (rate & 0xffffffffL) + " Hz; use 8000 to 96000");
            int small = p[28] & 15, large = p[28] >> 4 & 15;
            if (small < 6 || large > 13 || small > large) throw new Bad("has broken Vorbis headers");
        }
        if (index != 1 && (p[n - 1] == 0 || index == 0 && (p[n - 1] & 1) == 0)) throw new Bad("has broken Vorbis headers");
        if (index == 1) {
            long at = 7;
            if (at + 8 > n) throw new Bad("has broken Vorbis headers");
            at += 4 + (le32(p, 7) & 0xffffffffL);
            if (at + 4 > n) throw new Bad("has broken Vorbis headers");
            long count = le32(p, (int) at) & 0xffffffffL; at += 4;
            if (count > n) throw new Bad("has broken Vorbis headers");
            for (long i = 0; i < count; i++) { if (at + 4 > n) throw new Bad("has broken Vorbis headers"); at += 4 + (le32(p, (int) at) & 0xffffffffL); }
            if (at >= n || (p[(int) at] & 1) == 0) throw new Bad("has broken Vorbis headers");
        }
        if (index == 2 && (n < 16 || p[8] != 'B' || p[9] != 'C' || p[10] != 'V')) throw new Bad("has broken Vorbis headers");
    }

    private static boolean magic(byte[] f, int at) { return f[at] == 'O' && f[at + 1] == 'g' && f[at + 2] == 'g' && f[at + 3] == 'S'; }
    static int le32(byte[] b, int at) { return b[at] & 255 | (b[at + 1] & 255) << 8 | (b[at + 2] & 255) << 16 | b[at + 3] << 24; }
    private static long le64(byte[] b, int at) { return le32(b, at) & 0xffffffffL | (long) le32(b, at + 4) << 32; }
    /** Checksum of one page; its own checksum field counts as zero. */
    static int crc(byte[] f, int from, int to) {
        int c = 0;
        for (int i = from; i < to; i++) c = c << 8 ^ CRC[c >>> 24 ^ (i >= from + 22 && i < from + 26 ? 0 : f[i] & 255)];
        return c;
    }
}
