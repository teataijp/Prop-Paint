package com.paintedprophunt.seeker.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.core.Role;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Third person: bends the seeker's model and puts the rifle in its hands. Both methods have the shapes of the body renderer's hooks:
 * RenderHooks.posing.add(SeekerBody::pose) and RenderHooks.seekerLayers.add(SeekerBody::layer).
 */
public final class SeekerBody {
    private SeekerBody() {}

    /** root stands at the feet, y up, facing -z, in blocks. */
    public static void pose(Entity body, BodyView view, PlayerModel<LivingEntity> model, PoseStack root, float partial) {
        if (view.role() != Role.SEEKER || !view.alive()) return;
        Gunner g = Gunner.of(view.id());
        Stance s = g.stance;
        Stance.In in = g.inputs(body, partial);
        in.yaw = model.head.yRot; in.pitch = model.head.xRot; in.shoulderY = model.rightArm.getInitialPose().y;
        s.solve();
        root.mulPose(Axis.YP.rotationDegrees(s.rootTurn));
        root.translate(0, s.rootUp, s.rootBack);
        root.mulPose(Axis.XP.rotationDegrees(s.rootTip));
        set(model.head, s.head); set(model.body, s.body); set(model.rightArm, s.right); set(model.leftArm, s.left); set(model.rightLeg, s.rightLeg); set(model.leftLeg, s.leftLeg);
        model.hat.copyFrom(model.head); model.jacket.copyFrom(model.body); model.rightSleeve.copyFrom(model.rightArm); model.leftSleeve.copyFrom(model.leftArm); model.rightPants.copyFrom(model.rightLeg); model.leftPants.copyFrom(model.leftLeg);
    }
    private static void set(ModelPart p, Stance.Joint j) { p.setPos(j.x, j.y, j.z); p.setRotation(j.rx, j.ry, j.rz); }

    /** pose stands in the joint of the right arm, relative to the camera. */
    public static void layer(Entity body, BodyView view, PlayerModel<LivingEntity> model, PoseStack pose, MultiBufferSource buffers, int light, float partial) {
        Gunner g = Gunner.of(view.id());
        ModelPart arm = model.rightArm;
        pose.pushPose();
        // Back out of the arm: the rifle is placed on the body, and the arms reach for it.
        pose.mulPose(new Matrix4f().translation(arm.x / 16, arm.y / 16, arm.z / 16).rotateZYX(arm.zRot, arm.yRot, arm.xRot).invert());
        pose.scale(1 / 16f, 1 / 16f, 1 / 16f);
        pose.mulPose(g.stance.rifle);
        RifleMesh.draw(pose, buffers, light, g.stance.in.shot, g.spent(), g.fresh());
        Matrix4f m = pose.last().pose();
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        g.muzzle = world(m, Stance.MUZZLE, cam); g.port = world(m, Stance.PORT, cam); g.scale = Stance.UNIT; g.seen = Gunner.clock;
        pose.popPose();
    }
    private static Vec3 world(Matrix4f m, Vector3f p, Vec3 cam) { Vector3f v = m.transformPosition(new Vector3f(p)); return cam.add(v.x, v.y, v.z); }
}
