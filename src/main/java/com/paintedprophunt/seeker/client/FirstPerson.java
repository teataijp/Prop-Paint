package com.paintedprophunt.seeker.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.Canvas;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/** The rifle and the player's own two arms, skin and paint included, in front of the camera. */
final class FirstPerson {
    private FirstPerson() {}
    private static final ResourceLocation ARMS = PaintedPropHunt.id("dynamic/seeker_arms");
    private static final int SIZE = 256;

    static void render(RenderHandEvent e) {
        BodyView me = ClientState.me();
        LocalPlayer p = Minecraft.getInstance().player;
        if (me == null || p == null || !ClientState.open || !Services.maps.isGameLevel(p.level())) return;
        // A white cube or a cow does not look out over a skinned human arm.
        if (me.livingHider() || ClientState.practice) { e.setCanceled(true); return; }
        if (!SeekerClient.armed(me)) return;
        e.setCanceled(true);
        if (e.getHand() != InteractionHand.MAIN_HAND) return;
        Gunner g = Gunner.of(me.id());
        HandView h = g.hands;
        h.solve(g.inputs(p, e.getPartialTick()));
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.mulPose(h.rifle);
        RifleMesh.draw(pose, e.getMultiBufferSource(), e.getPackedLight(), g.stance.in.shot, g.spent(), g.fresh());
        pose.popPose();
        Vec3 cam = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
        g.muzzle = Effects.fromHand(h.rifle.transformPosition(new Vector3f(Stance.MUZZLE)), cam); g.port = Effects.fromHand(h.rifle.transformPosition(new Vector3f(Stance.PORT)), cam);
        g.scale = HandView.SCALE; g.seen = Gunner.clock;

        Painted.update(me);
        arm(p, pose, e.getMultiBufferSource(), e.getPackedLight(), h.right, h.rightArm, false);
        arm(p, pose, e.getMultiBufferSource(), e.getPackedLight(), h.left, h.leftArm, true);
    }

    /** fist: where the hand holds; elbow: unit direction the arm comes from. */
    private static void arm(LocalPlayer p, PoseStack pose, MultiBufferSource buffers, int light, Vector3f fist, Vector3f elbow, boolean left) {
        // The model's arm hangs along +y from the shoulder to the hand; x across, z towards the back.
        Vector3f y = new Vector3f(elbow).negate(), x = new Vector3f(y).cross(0, 0, 1).normalize(), z = new Vector3f(x).cross(y);
        Matrix4f m = new Matrix4f(x.x, x.y, x.z, 0, y.x, y.y, y.z, 0, z.x, z.y, z.z, 0, fist.x, fist.y, fist.z, 1);
        // A longer sleeve, so that its open end stays out of the picture.
        m.scale(HandView.ARM, HandView.ARM * 1.7f, HandView.ARM).translate(left ? -1 : 1, -9.2f, 0);
        pose.pushPose();
        pose.mulPose(m);
        if (!Painted.draw(pose, buffers, light, left)) vanilla(p, pose, buffers, light, left);
        pose.popPose();
    }

    private static void vanilla(LocalPlayer p, PoseStack pose, MultiBufferSource buffers, int light, boolean left) {
        if (!(Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(p) instanceof PlayerRenderer r)) return;
        PlayerModel<AbstractClientPlayer> model = r.getModel();
        ModelPart arm = left ? model.leftArm : model.rightArm, sleeve = left ? model.leftSleeve : model.rightSleeve;
        arm.resetPose(); sleeve.copyFrom(arm); arm.visible = sleeve.visible = true;
        pose.scale(16, 16, 16); pose.translate(-arm.x / 16, -arm.y / 16, -arm.z / 16);
        VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(p.getSkin().texture()));
        arm.render(pose, out, light, OverlayTexture.NO_OVERLAY); sleeve.render(pose, out, light, OverlayTexture.NO_OVERLAY);
    }

    /** Arm faces cut out of the seeker's paintable mesh, on a small atlas that follows the painting. */
    private static final class Painted {
        private record Face(FormMesh.Surface s, int u, int v, boolean left) {}
        private static final List<Face> FACES = new ArrayList<>();
        private static FormMesh mesh;
        private static int revision = -2;
        private static DynamicTexture texture;

        static void update(BodyView me) {
            FormMesh now = ClientServices.forms.mesh(Appearance.SEEKER, me.id());
            if (now != mesh) { mesh = now; revision = -2; pack(now); }
            if (FACES.isEmpty()) return;
            Painting p = ClientServices.paints.get(me.id(), Appearance.SEEKER.formKey());
            int r = p == null ? -1 : stamp(p);
            if (r == revision && texture != null) return;
            revision = r;
            if (texture == null) { texture = new DynamicTexture(SIZE, SIZE, true); Minecraft.getInstance().getTextureManager().register(ARMS, texture); }
            NativeImage img = texture.getPixels();
            if (img == null) return;
            for (Face f : FACES) {
                Canvas c = p == null ? null : p.get(f.s.id());
                int w = f.s.w(), h = f.s.h();
                if (c != null && (c.w != w || c.h != h)) c = null;
                for (int y = 0; y < h; y++) for (int x = 0; x < w; x++) {
                    int px = c == null ? 0 : c.get(x, y);
                    if (px == 0) px = f.s.base()[y * w + x];
                    img.setPixelRGBA(f.u + x, f.v + y, !f.s.opaque(x, y) ? 0 : 0xFF000000 | (px & 0xFF) << 16 | px & 0xFF00 | px >> 16 & 0xFF);
                }
            }
            texture.upload();
        }

        /** Predicted strokes change pixels before the server's revision does, so the pixels themselves decide. */
        private static int stamp(Painting p) {
            int h = 1;
            for (Face f : FACES) { Canvas c = p.get(f.s.id()); h = h * 31 + (c == null ? 0 : c.hashCode()); }
            return h;
        }

        private static void pack(FormMesh m) {
            FACES.clear();
            float u = 1 / Stance.UNIT;
            int x = 0, y = 0, row = 0;
            for (FormMesh.Surface s : m.surfaces) {
                if (s.base() == null) continue;
                float cx = (s.a().x + s.c().x) / 2 * u, cy = (s.a().y + s.c().y) / 2 * u;
                // At rest and facing south the right arm is at -x. The inner side of an arm lies on the flank of the body and only looks the other way.
                boolean left = cx > 0, inner = s.normal().x * cx < -0.5f * Math.abs(cx);
                if (cy < 11 || cy > 24.6f || !(Math.abs(cx) > 4.6f || inner && Math.abs(cx) > 3.2f)) continue;
                if (s.w() > SIZE || x + s.w() > SIZE) { x = 0; y += row; row = 0; }
                if (y + s.h() > SIZE) { FACES.clear(); return; }
                FACES.add(new Face(s, x, y, left));
                x += s.w(); row = Math.max(row, s.h());
            }
        }

        static boolean draw(PoseStack pose, MultiBufferSource buffers, int light, boolean left) {
            if (FACES.isEmpty() || texture == null) return false;
            VertexConsumer out = buffers.getBuffer(RenderType.entityCutoutNoCull(ARMS));
            PoseStack.Pose m = pose.last();
            for (Face f : FACES) {
                if (f.left != left) continue;
                Vector3f n = f.s.normal();
                float u0 = f.u / (float) SIZE, v0 = f.v / (float) SIZE, u1 = (f.u + f.s.w()) / (float) SIZE, v1 = (f.v + f.s.h()) / (float) SIZE;
                point(out, m, f.s.a(), n, u0, v0, light, left); point(out, m, f.s.b(), n, u0, v1, light, left); point(out, m, f.s.c(), n, u1, v1, light, left); point(out, m, f.s.d(), n, u1, v0, light, left);
            }
            return true;
        }
        /** World frame facing south to the model's own: half a turn about x. The joint sits 5 px aside and 22 px up. */
        private static void point(VertexConsumer out, PoseStack.Pose m, Vector3f p, Vector3f n, float u, float v, int light, boolean left) {
            float k = 1 / Stance.UNIT;
            out.addVertex(m, p.x * k - (left ? 5 : -5), 22 - p.y * k, -p.z * k).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(m, n.x, -n.y, -n.z);
        }
    }
}
