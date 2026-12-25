package com.paintedprophunt.taunt.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.taunt.OggVorbis;
import com.paintedprophunt.taunt.TauntFolder;
import com.paintedprophunt.taunt.TauntNet;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.sounds.JOrbisAudioStream;
import net.neoforged.neoforge.network.PacketDistributor;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.FileTime;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * The host's clips on this client: decoded in memory, and as files under paintedprophunt/cache so the next session needs no download.
 * Reading, decoding and writing happen on the I/O pool; the maps belong to the main thread. A clip that is not ready is simply not there.
 */
final class ClipStore {
    private ClipStore() {}
    /** 16 bit little endian mono samples. */
    record Pcm(byte[] samples, int rate) {}
    private static final int KEEP_FILES = 192;

    private static final Map<UUID, Pcm> READY = new HashMap<>();
    private static final Map<UUID, byte[]> COMING = new HashMap<>();
    private static final Map<UUID, Integer> FILLED = new HashMap<>();
    /** Grows whenever the pool changes, so late answers of the I/O pool to an old question are dropped. */
    private static int epoch;

    static Pcm get(UUID clip) { return READY.get(clip); }
    static int ready() { return READY.size(); }
    static void clear() { epoch++; READY.clear(); COMING.clear(); FILLED.clear(); }

    static void offer(TauntNet.Pool p) {
        int mine = ++epoch;
        COMING.clear(); FILLED.clear();
        Map<UUID, Integer> sizes = new LinkedHashMap<>();
        for (TauntNet.Entry e : p.clips()) sizes.put(e.clip(), e.size());
        READY.keySet().retainAll(sizes.keySet());
        List<UUID> look = sizes.keySet().stream().filter(c -> !READY.containsKey(c)).toList();
        if (look.isEmpty()) return;
        Path dir = dir();
        CompletableFuture.supplyAsync(() -> {
            Map<UUID, Pcm> found = new HashMap<>();
            for (UUID c : look) {
                try {
                    Path f = dir.resolve(c + ".ogg");
                    if (!Files.isRegularFile(f) || Files.size(f) != sizes.get(c)) continue;
                    byte[] d = Files.readAllBytes(f);
                    Pcm pcm = TauntFolder.id(d).equals(c) ? decode(d) : null;
                    if (pcm == null) { Files.deleteIfExists(f); continue; }
                    Files.setLastModifiedTime(f, FileTime.fromMillis(System.currentTimeMillis()));
                    found.put(c, pcm);
                } catch (IOException | RuntimeException ignored) {} // then it is downloaded
            }
            return found;
        }, Util.ioPool()).thenAcceptAsync(found -> {
            if (mine != epoch) return;
            READY.putAll(found);
            List<UUID> missing = look.stream().filter(c -> !found.containsKey(c)).toList();
            for (UUID c : missing) { COMING.put(c, new byte[sizes.get(c)]); FILLED.put(c, 0); }
            if (!missing.isEmpty() && Minecraft.getInstance().getConnection() != null) PacketDistributor.sendToServer(new TauntNet.Want(p.pool(), missing));
        }, Minecraft.getInstance());
    }

    static void piece(TauntNet.Piece p) {
        byte[] d = COMING.get(p.clip());
        if (d == null || FILLED.get(p.clip()) != p.offset() || p.offset() + p.data().length > d.length) return;
        System.arraycopy(p.data(), 0, d, p.offset(), p.data().length);
        int n = p.offset() + p.data().length;
        FILLED.put(p.clip(), n);
        if (n < d.length) return;
        COMING.remove(p.clip()); FILLED.remove(p.clip());
        int mine = epoch;
        Path dir = dir();
        CompletableFuture.supplyAsync(() -> {
            Pcm pcm = TauntFolder.id(d).equals(p.clip()) ? decode(d) : null;
            if (pcm != null) save(dir, p.clip(), d);
            return Optional.ofNullable(pcm);
        }, Util.ioPool()).thenAcceptAsync(pcm -> { if (mine == epoch) pcm.ifPresent(x -> READY.put(p.clip(), x)); }, Minecraft.getInstance());
    }

    /** Null for anything the game's own decoder cannot play. The length is limited again, because a file can lie about it. */
    static Pcm decode(byte[] ogg) {
        try {
            OggVorbis.Info info = OggVorbis.check(ogg);
            int max = (int) (info.rate() * (TauntFolder.MAX_SECONDS + .1)), channels = info.channels();
            short[] out = new short[(int) Math.min(max, Math.ceil(info.seconds() * info.rate()) + 1)];
            int[] n = {0}; float[] sum = {0};
            try (JOrbisAudioStream s = new JOrbisAudioStream(new ByteArrayInputStream(ogg))) {
                if (s.getFormat().getChannels() != channels) return null;
                while (n[0] < out.length * channels && s.readChunk(v -> {
                    int at = n[0]++;
                    sum[0] = at % channels == 0 ? v : sum[0] + v;
                    if (at % channels == channels - 1 && at / channels < out.length) out[at / channels] = (short) (Math.clamp(sum[0] / channels, -1f, 1f) * 32767);
                }));
            }
            int length = Math.min(out.length, n[0] / channels);
            if (length == 0) return null;
            byte[] b = new byte[length * 2];
            for (int i = 0; i < length; i++) { b[i * 2] = (byte) out[i]; b[i * 2 + 1] = (byte) (out[i] >> 8); }
            return new Pcm(b, info.rate());
        } catch (OggVorbis.Bad | IOException | RuntimeException | OutOfMemoryError e) {
            PaintedPropHunt.LOG.warn("A custom taunt cannot be decoded, a built-in sound replaces it: {}", e.toString());
            return null;
        }
    }

    private static Path dir() { return Minecraft.getInstance().gameDirectory.toPath().resolve("paintedprophunt").resolve("cache").resolve("taunts"); }

    private static void save(Path dir, UUID clip, byte[] d) {
        try {
            Files.createDirectories(dir);
            Path t = Files.createTempFile(dir, "new", ".tmp");
            Files.write(t, d);
            Files.move(t, dir.resolve(clip + ".ogg"), StandardCopyOption.REPLACE_EXISTING);
            List<Path> all;
            try (Stream<Path> s = Files.list(dir)) { all = new ArrayList<>(s.filter(f -> f.toString().endsWith(".ogg")).toList()); }
            if (all.size() <= KEEP_FILES) return;
            Map<Path, Long> age = new HashMap<>();
            for (Path f : all) age.put(f, Files.getLastModifiedTime(f).toMillis());
            all.sort(Comparator.comparing(age::get));
            for (Path f : all.subList(0, all.size() - KEEP_FILES)) Files.deleteIfExists(f);
        } catch (IOException | RuntimeException e) { PaintedPropHunt.LOG.debug("Taunt cache not written: {}", e.toString()); }
    }
}
