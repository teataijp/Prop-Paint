package com.paintedprophunt.render.client;

import net.minecraft.world.level.Level;

/** Guard for the mixins that keep mob dummies from acting on the world. An integrated server runs on another thread and is never affected. */
public final class Dummies {
    private Dummies() {}
    public static boolean ticking(Level l) { return MobForm.ticking && l.isClientSide; }
}
