package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/** Geometry of one appearance: its faces, and where they are for a given motion. */
abstract class Form {
    interface Bend { void bend(net.minecraft.client.model.PlayerModel<net.minecraft.world.entity.LivingEntity> model, PoseStack root, float partial); }
    /** Everything a pose depends on. Angles in degrees, yaw as in the world (0 south, clockwise). */
    static final class Motion {
        Level level; BlockPos cell = BlockPos.ZERO; boolean locked; float yaw, headYaw, pitch, limb, stride, age, partial = 1;
        /** Own dummy of an animated mob, or null for the resting one. */
        Entity dummy;
        /** Lets the seeker module bend the player model; null at rest and in pictures. */
        Bend posing;
    }
    static final int FULL_LIGHT = 0xF000F0;
    final Shape shape;
    long lastUse;
    Form(Shape s) { shape = s; }

    /** Writes corner positions relative to the form's origin, the feet centre. */
    abstract void pose(Shape.Pose out, Motion m);

    final void rest() { pose(shape.rest, new Motion()); shape.settle(); }

    static PoseStack turned(float yaw) { PoseStack s = new PoseStack(); if (yaw != 0) s.mulPose(com.mojang.math.Axis.YP.rotationDegrees(-yaw)); return s; }

    static final class Empty extends Form { Empty() { super(new Shape(1)); } @Override void pose(Shape.Pose out, Motion m) { out.on.clear(); } }
}
