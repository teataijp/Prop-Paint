package com.paintedprophunt.seeker;

import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

/** Rules for lying down, the same on both sides so that the owner's client can go ahead. */
public final class Prone {
    private Prone() {}
    /** Body size of a 1.5 times player: width, height standing. The form module gives a prone body 0.9 in height and 0.6 to the eye. */
    public static final double WIDTH = 0.9, HEIGHT = 2.7;
    public static final double SPEED = 0.4;
    private static final ResourceLocation ID = PaintedPropHunt.id("prone");
    private static final AttributeModifier SLOW = new AttributeModifier(ID, SPEED - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);

    /** One step of the posture: down at once, up only with room. */
    public static boolean next(boolean prone, boolean wanted, java.util.function.BooleanSupplier room) { return wanted || prone && !room.getAsBoolean(); }

    /** Could this body stand up here? Locked disguises count as the blocks they imitate. */
    public static boolean room(Entity e) {
        Level l = e.level();
        double r = WIDTH / 2 - 1e-5;
        return l.noCollision(e, new AABB(e.getX() - r, e.getY() + 1e-5, e.getZ() - r, e.getX() + r, e.getY() + HEIGHT - 1e-5, e.getZ() + r));
    }

    /** Puts the speed right. Cheap enough for every tick; a server update may have wiped the client's own. */
    public static void slow(LivingEntity e, boolean prone) {
        AttributeInstance a = e.getAttribute(Attributes.MOVEMENT_SPEED);
        if (a == null || a.hasModifier(ID) == prone) return;
        if (prone) a.addTransientModifier(SLOW); else a.removeModifier(ID);
    }
}
