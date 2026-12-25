package com.paintedprophunt.game;

import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * A second copy of what somebody owned, for the case that the mod is removed while a session is open. It is a complete vanilla player file, so
 * copying it over (world)/playerdata/(uuid).dat undoes the session without the mod. The game itself never reads it; Baggage is the truth.
 */
final class Spare {
    private Spare() {}

    static Path file(ServerPlayer p) { return p.server.getWorldPath(LevelResource.ROOT).resolve("paintedprophunt").resolve("backup").resolve(p.getStringUUID() + ".dat"); }

    static void write(ServerPlayer p) {
        Path f = file(p);
        try {
            Files.createDirectories(f.getParent());
            // One is still there although nothing is stored: a crash, or the mod was gone for a while. It may be the only copy.
            if (Files.exists(f)) Files.move(f, f.resolveSibling(p.getStringUUID() + ".old.dat"), StandardCopyOption.REPLACE_EXISTING);
            Path t = Files.createTempFile(f.getParent(), p.getStringUUID(), ".tmp");
            NbtIo.writeCompressed(p.saveWithoutId(new CompoundTag()), t);
            Files.move(t, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException | RuntimeException e) { PaintedPropHunt.LOG.warn("The spare copy of {}'s belongings could not be written: {}", p.getScoreboardName(), e.toString()); }
    }

    static void delete(ServerPlayer p) {
        try { Files.deleteIfExists(file(p)); } catch (IOException e) { PaintedPropHunt.LOG.warn("The spare copy of {}'s belongings could not be removed: {}", p.getScoreboardName(), e.toString()); }
    }
}
