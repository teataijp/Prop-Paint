package com.paintedprophunt.taunt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.stream.Stream;

/** Reads the host's own sound clips. Never throws: what cannot be used is explained in words instead. */
public final class TauntFolder {
    private TauntFolder() {}
    public static final int MAX_BYTES = 512 << 10, MAX_CLIPS = 48, MAX_TOTAL = 4 << 20;
    public static final double MAX_SECONDS = 6;

    /** id is the first half of the content's SHA-256, so equal sounds are equal everywhere. */
    public record Clip(UUID id, String name, byte[] data) {}
    public record Pool(List<Clip> clips, List<String> messages) { public static final Pool EMPTY = new Pool(List.of(), List.of()); }

    /** What the server's owner allows, at most the limits above. */
    public record Limits(int clips, int bytes, int total, double seconds) {
        static final Limits HARD = new Limits(MAX_CLIPS, MAX_BYTES, MAX_TOTAL, MAX_SECONDS);
        public Limits { clips = Math.min(clips, MAX_CLIPS); bytes = Math.min(bytes, MAX_BYTES); total = Math.min(total, MAX_TOTAL); seconds = Math.min(seconds, MAX_SECONDS); }
    }

    public static Pool read(Path dir) { return read(dir, Limits.HARD); }
    public static Pool read(Path dir, Limits max) {
        List<String> notes = new ArrayList<>();
        Map<UUID, Clip> clips = new LinkedHashMap<>();
        if (!Files.isDirectory(dir)) return Pool.EMPTY;
        List<Path> files;
        try (Stream<Path> s = Files.list(dir)) { files = s.limit(1000).sorted(Comparator.comparing(p -> p.getFileName().toString().toLowerCase(Locale.ROOT))).toList(); }
        catch (IOException | RuntimeException e) { return new Pool(List.of(), List.of("taunts: the folder cannot be read (" + e.getClass().getSimpleName() + ")")); }
        Set<String> names = new HashSet<>();
        int total = 0;
        for (Path p : files) {
            String file = p.getFileName().toString(), low = file.toLowerCase(Locale.ROOT), say = "taunts/" + clean(file) + " ";
            if (!low.endsWith(".ogg")) {
                if (low.matches(".*\\.(mp3|wav|flac|m4a|opus|aac|wma|oga)")) notes.add(say + "was skipped: only .ogg files (Ogg Vorbis) work");
                continue;
            }
            if (!Files.isRegularFile(p)) { notes.add(say + "was skipped: it is not a file"); continue; }
            if (!names.add(low)) { notes.add(say + "was skipped: another file has the same name"); continue; }
            try {
                byte[] d;
                try (InputStream in = Files.newInputStream(p)) { d = in.readNBytes(max.bytes + 1); }
                if (d.length > max.bytes) throw new OggVorbis.Bad("is larger than " + (max.bytes >> 10) + " KB");
                OggVorbis.Info i = OggVorbis.check(d);
                if (i.seconds() > max.seconds) throw new OggVorbis.Bad(String.format(Locale.ROOT, "is %.1f seconds long, the limit is %s", i.seconds(), max.seconds == Math.rint(max.seconds) ? "" + (int) max.seconds : "" + max.seconds));
                Clip c = new Clip(id(d), clean(file.substring(0, file.length() - 4)), d), twin = clips.get(c.id);
                if (twin != null) throw new OggVorbis.Bad("is the same sound as " + twin.name + ".ogg");
                if (clips.size() >= max.clips) throw new OggVorbis.Bad("is one too many, the limit is " + max.clips + " files");
                if (total + d.length > max.total) throw new OggVorbis.Bad("does not fit, all files together may have " + (max.total >= 1 << 20 ? (max.total >> 20) + " MB" : (max.total >> 10) + " KB"));
                total += d.length;
                clips.put(c.id, c);
            } catch (OggVorbis.Bad e) { notes.add(say + "was skipped: it " + e.getMessage()); }
            catch (IOException | RuntimeException e) { notes.add(say + "was skipped: it cannot be read (" + e.getClass().getSimpleName() + ")"); }
        }
        return new Pool(List.copyOf(clips.values()), List.copyOf(notes));
    }

    public static UUID id(byte[] data) {
        try {
            ByteBuffer b = ByteBuffer.wrap(MessageDigest.getInstance("SHA-256").digest(data));
            return new UUID(b.getLong(), b.getLong());
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    private static String clean(String s) {
        s = s.replaceAll("[\\p{Cntrl}\\u00a7]", "?");
        return s.length() > 60 ? s.substring(0, 57) + "..." : s;
    }
}
