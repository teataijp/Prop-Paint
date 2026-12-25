package com.paintedprophunt.game;

import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.MatchSettings;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/** Session facts that outlive the server: whether it is open, the host's choices and who stepped out. */
final class Store extends SavedData {
    boolean open;
    MatchSettings settings = MatchSettings.DEFAULT;
    final Set<UUID> out = new HashSet<>();

    static Store of(MinecraftServer s) { return s.overworld().getDataStorage().computeIfAbsent(new Factory<>(Store::new, Store::read, null), "paintedprophunt_session"); }

    private static Store read(CompoundTag t, HolderLookup.Provider r) {
        Store s = new Store();
        s.open = t.getBoolean("open");
        for (Tag u : t.getList("out", Tag.TAG_INT_ARRAY)) s.out.add(NbtUtils.loadUUID(u));
        if (t.contains("settings")) {
            CompoundTag c = t.getCompound("settings");
            s.settings = new MatchSettings(c.getString("map"), c.getInt("seekers"), c.getInt("prepare"), c.getInt("hunt"), c.getInt("ammo"), c.getBoolean("taunts"), c.getInt("interval"), c.getInt("radius"),
                    ElimMode.values()[Math.floorMod(c.getInt("elimination"), ElimMode.values().length)], IdentMode.values()[Math.floorMod(c.getInt("ident"), IdentMode.values().length)], c.getBoolean("copyPaste"), c.getBoolean("collaboration"));
        }
        return s;
    }

    @Override public CompoundTag save(CompoundTag t, HolderLookup.Provider r) {
        t.putBoolean("open", open);
        ListTag l = new ListTag();
        for (UUID u : out) l.add(NbtUtils.createUUID(u));
        t.put("out", l);
        CompoundTag c = new CompoundTag();
        MatchSettings s = settings;
        c.putString("map", s.map()); c.putInt("seekers", s.seekers()); c.putInt("prepare", s.prepareSeconds()); c.putInt("hunt", s.huntSeconds()); c.putInt("ammo", s.ammo());
        c.putBoolean("taunts", s.forcedTaunts()); c.putInt("interval", s.tauntInterval()); c.putInt("radius", s.tauntRadius());
        c.putInt("elimination", s.elimination().ordinal()); c.putInt("ident", s.ident().ordinal()); c.putBoolean("copyPaste", s.copyPaste()); c.putBoolean("collaboration", s.collaboration());
        t.put("settings", c);
        return t;
    }
}
