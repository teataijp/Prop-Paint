package com.paintedprophunt.form;

/** Why a request was refused; the owner sees paintedprophunt.form.reason.(name). */
public enum Reason {
    NOTHING, NOT_PLACED, NOT_COPYABLE, OUT_OF_SIGHT, NO_ROOM, NO_SURFACE, NO_SUPPORT, OCCUPIED, CANNOT_TURN, TOO_BIG, NO_WAY_OUT, SCENERY;
    public String key() { return "paintedprophunt.form.reason." + name().toLowerCase(java.util.Locale.ROOT); }
}
