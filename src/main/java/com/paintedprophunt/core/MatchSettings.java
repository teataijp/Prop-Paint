package com.paintedprophunt.core;

/** One immutable set of host choices. Clamped on construction, so an instance is always inside its limits (map id aside). ammo 0 = infinite. */
public record MatchSettings(String map, int seekers, int prepareSeconds, int huntSeconds, int ammo, boolean forcedTaunts, int tauntInterval, int tauntRadius,
                            ElimMode elimination, IdentMode ident, boolean copyPaste, boolean collaboration) {
    public static final int MAX_PREPARE = 600, MAX_HUNT = 3600, MAX_AMMO = 999;
    public static final MatchSettings DEFAULT = new MatchSettings("paintedprophunt:test_arena", 1, 180, 600, 0, true, 60, 32, ElimMode.FOLLOW, IdentMode.OFF, false, false);

    public MatchSettings {
        if (map == null || map.length() > 128) map = "";
        seekers = clamp(seekers, 1, 64); prepareSeconds = clamp(prepareSeconds, 5, MAX_PREPARE); huntSeconds = clamp(huntSeconds, 10, MAX_HUNT);
        ammo = clamp(ammo, 0, MAX_AMMO); tauntInterval = clamp(tauntInterval, 15, 600); tauntRadius = clamp(tauntRadius, 4, 128);
        if (elimination == null) elimination = ElimMode.FOLLOW;
        if (ident == null) ident = IdentMode.OFF;
    }

    public boolean infiniteAmmo() { return ammo == 0; }
    private static int clamp(int v, int lo, int hi) { return Math.max(lo, Math.min(hi, v)); }
}
