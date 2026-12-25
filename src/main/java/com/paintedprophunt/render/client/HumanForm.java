package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import org.joml.Matrix4f;

/** The half-size white hider, the same for everyone, or a 1.5 times seeker with the player's own skin and its outer layer. */
final class HumanForm extends Form {
    private static final ResourceLocation ANY = ResourceLocation.withDefaultNamespace("textures/entity/player/wide/steve.png");
    final PlayerModel<LivingEntity> model; private final ResourceLocation skin; private final float scale;
    /** Right shoulder of the last pose, relative to the form's origin. */
    final Matrix4f rightArm = new Matrix4f();
    private static LivingEntity puppet;

    /** skin null: hider. */
    HumanForm(PlayerSkin skin) {
        super(new Shape(1));
        boolean slim = skin != null && skin.model() == PlayerSkin.Model.SLIM;
        this.skin = skin == null ? null : skin.texture(); scale = skin == null ? .5f : 1.5f;
        model = new PlayerModel<>(Minecraft.getInstance().getEntityModels().bakeLayer(slim ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), slim);
        model.young = false; rest();
    }

    @Override void pose(Shape.Pose out, Motion m) {
        out.on.clear();
        Minecraft mc = Minecraft.getInstance();
        if (puppet == null || puppet.level() != mc.level) { if (mc.level == null) return; puppet = new ArmorStand(EntityType.ARMOR_STAND, mc.level); }
        boolean outer = skin != null;
        model.setAllVisible(true);
        model.hat.visible = model.jacket.visible = model.leftSleeve.visible = model.rightSleeve.visible = model.leftPants.visible = model.rightPants.visible = outer;
        model.crouching = false; model.riding = false; model.attackTime = 0; model.swimAmount = 0;
        model.setupAnim(puppet, m.limb, m.stride, m.age, net.minecraft.util.Mth.wrapDegrees(m.headYaw - m.yaw), m.pitch);
        PoseStack s = new PoseStack();
        s.mulPose(Axis.YP.rotationDegrees(180 - m.yaw));
        if (m.posing != null) m.posing.bend(model, s, m.partial);
        s.scale(-scale * .9375f, -scale * .9375f, scale * .9375f); s.translate(0, -1.501f, 0);
        s.pushPose(); model.rightArm.translateAndRotate(s); rightArm.set(s.last().pose()); s.popPose();
        Capture.run(shape, 0, "", out, outer ? Capture.Source.SKIN : Capture.Source.PLAIN,
                b -> model.renderToBuffer(s, b.getBuffer(outer ? RenderType.entityCutoutNoCull(skin) : RenderType.entitySolid(ANY)), FULL_LIGHT, OverlayTexture.NO_OVERLAY));
    }

    static void forget() { puppet = null; }
}
