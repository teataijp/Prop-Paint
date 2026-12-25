package com.paintedprophunt.remains.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.remains.RemainsNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.PlayerSkin;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;

import java.util.*;

public final class RemainsClient {
    private RemainsClient() {}
    /** By serial. Main thread only. */
    private static final Map<Integer, Corpse> BODIES = new LinkedHashMap<>();
    private static int match = -1;
    private static boolean listening;
    private static final Map<Boolean, PlayerModel<AbstractClientPlayer>> MODELS = new HashMap<>();

    public static void init() {
        RemainsNet.client = p -> {
            switch (p) {
                case RemainsNet.Fall f -> { if (begin(f.match()) && add(f.body(), f.report())) Burst.go(f); }
                case RemainsNet.Bodies b -> { if (b.bodies().isEmpty()) clear(); else { begin(b.match()); for (RemainsNet.Body x : b.bodies()) add(x, false); } }
                case RemainsNet.Lies l -> { Corpse c = l.match() == match ? BODIES.get(l.serial()) : null; if (c != null) c.rest = l.rest(); }
                case RemainsNet.Ask a -> { Corpse c = a.match() == match ? BODIES.get(a.serial()) : null; if (c != null) c.report = true; }
                default -> {}
            }
        };
        var bus = NeoForge.EVENT_BUS;
        bus.addListener((ClientTickEvent.Post e) -> tick());
        bus.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { clear(); Rag.retry(); });
        bus.addListener(RemainsClient::draw);
    }

    /** Another match than the known one: nothing of the old one may stay. Always true. */
    private static boolean begin(int m) { if (m != match) { clear(); match = m; } return true; }
    private static boolean add(RemainsNet.Body b, boolean report) {
        Corpse known = BODIES.get(b.serial());
        if (known != null) { if (known.rest == null) known.rest = b.rest(); return false; }
        BODIES.put(b.serial(), new Corpse(match, b, report));
        return true;
    }
    private static void clear() { BODIES.values().forEach(Corpse::remove); BODIES.clear(); }

    /** Bodies this client shows, for tests. */
    public static int count() { return BODIES.size(); }

    private static void tick() {
        if (BODIES.isEmpty()) return;
        if (!listening) { listening = true; Rag.onImpact(3.2, RemainsClient::impact); }
        ClientLevel level = Minecraft.getInstance().level;
        for (Iterator<Corpse> i = BODIES.values().iterator(); i.hasNext(); ) {
            Corpse c = i.next();
            if (c.current()) c.tick(level); else { c.remove(); i.remove(); }
        }
    }

    private static void impact(Rag.Hit h) {
        ClientLevel l = Minecraft.getInstance().level;
        if (l == null) return;
        for (Corpse c : BODIES.values()) if (c.id == h.id() && c.thud(7)) Burst.sound(l, "thud", h.at(), (float) Math.min(1, .25 + h.speed() * .07), .9f + l.random.nextFloat() * .2f);
    }

    /** Only bodies without Ragdollified are drawn here. */
    private static void draw(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || BODIES.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || !Services.maps.isGameLevel(mc.level)) return;
        Vec3 cam = e.getCamera().getPosition();
        float partial = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        PoseStack s = e.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        for (Corpse c : BODIES.values()) {
            if (c.tumble == null) continue;
            Vec3 at = c.tumble.before.lerp(c.tumble.pos, partial);
            PlayerSkin skin = c.skin();
            boolean slim = skin.model() == PlayerSkin.Model.SLIM;
            PlayerModel<AbstractClientPlayer> m = MODELS.computeIfAbsent(slim, k -> new PlayerModel<>(mc.getEntityModels().bakeLayer(k ? ModelLayers.PLAYER_SLIM : ModelLayers.PLAYER), k));
            m.young = false;
            m.rightArm.zRot = m.rightSleeve.zRot = 1.1f; m.leftArm.zRot = m.leftSleeve.zRot = -1.1f; m.rightLeg.zRot = m.rightPants.zRot = .15f; m.leftLeg.zRot = m.leftPants.zRot = -.15f;
            s.pushPose();
            s.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
            s.mulPose(Axis.YP.rotation((float) Math.atan2(c.body.velocity().x, c.body.velocity().z)));
            s.mulPose(Axis.XP.rotationDegrees(Mth.lerp(partial, c.tumble.tiltBefore, c.tumble.tilt)));
            s.scale(-.9375f, -.9375f, .9375f);
            s.translate(0, -6 / 16f, 0);
            RenderType t = RenderType.entityCutoutNoCull(skin.texture());
            m.renderToBuffer(s, buffers.getBuffer(t), LevelRenderer.getLightColor(mc.level, BlockPos.containing(at)), OverlayTexture.NO_OVERLAY);
            buffers.endBatch(t);
            s.popPose();
        }
    }
}
