package com.paintedprophunt.lobby.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.MapService.Spot;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.client.Aim;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.ClientState;
import com.paintedprophunt.client.InputContext;
import com.paintedprophunt.client.Inputs;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.lobby.LobbyNet;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;

/** Client side of the desk: boards, exhibition, panel, mat, bell, steam. Everything rests outside the lobby. */
public final class LobbyClient {
    private LobbyClient() {}
    private static final int[] TAPES = {0xE0FFC52E, 0xE086DCC8, 0xE0FFA3B8, 0xE062B9F5};
    private static final Works WORKS = new Works();
    private static Map<String, Spot> marks = Map.of();
    private static AABB mat, note, button, left, right;
    private static Spot[] pots = {};
    private static int practiceWait, tauntWait, turnWait;
    private static boolean onNote, onMat, byMat;

    public static void init() {
        Inputs.register(new Buttons());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener(LobbyClient::render);
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { marks = Map.of(); pots = new Spot[0]; WORKS.clear(); BOARDS.clear(); dropPicture(); onNote = onMat = byMat = false; });
    }

    // ---- from the server ----
    public static void layout(LobbyNet.Layout l) {
        marks = l.marks();
        mat = box("practice"); note = box("taunt"); button = box("panel"); left = box("panel_left"); right = box("panel_right");
        int n = 0; while (marks.containsKey("exhibit_" + n)) n++;
        pots = new Spot[n]; for (int i = 0; i < n; i++) pots[i] = marks.get("exhibit_" + i);
        WORKS.pots(n); BOARDS.clear();
    }
    private static AABB box(String name) { Spot a = marks.get(name + "_from"), b = marks.get(name + "_to"); return a == null || b == null ? null : new AABB(a.pos(), b.pos()); }
    public static void show(LobbyNet.Show s) { WORKS.show(s); }
    public static void entry(LobbyNet.Entry e) { WORKS.entry(e); }
    public static void paint(LobbyNet.Paint p) { WORKS.paint(p); }

    private static boolean here() {
        Minecraft mc = Minecraft.getInstance(); Spot s = marks.get("spawn");
        return s != null && ClientState.open && mc.player != null && mc.level != null && Services.maps.isGameLevel(mc.level) && ClientState.phase == Phase.LOBBY && mc.player.position().distanceToSqr(s.pos()) < 250 * 250;
    }

    // ---- mat, bell, steam ----
    private static void tick() {
        if (practiceWait > 0) practiceWait--;
        if (tauntWait > 0) tauntWait--;
        if (turnWait > 0) turnWait--;
        Minecraft mc = Minecraft.getInstance();
        if (!here() || mc.isPaused()) { onNote = onMat = byMat = false; return; }
        Vec3 at = mc.player.position();
        if (mat != null) {
            // Leaving needs a clear step off the mat, so its edge does not flicker. Practice started from the panel is left alone.
            boolean on = (onMat ? mat.inflate(1.5, 4, 1.5) : mat).contains(at) && !mc.player.isSpectator();
            if (on != onMat && practiceWait == 0) { onMat = on; practiceWait = 20; if (on ? !ClientState.practice : ClientState.practice && byMat) LobbyHooks.practice.accept(on); byMat = on && !ClientState.practice; }
        }
        boolean step = note != null && note.contains(at);
        if (step && !onNote) ring();
        onNote = step;
        Spot steam = marks.get("steam");
        if (steam != null && mc.level.getGameTime() % 14 == 0 && steam.pos().distanceToSqr(at) < 45 * 45) {
            var r = mc.level.random;
            mc.level.addParticle(ParticleTypes.WHITE_SMOKE, steam.pos().x + (r.nextDouble() - .5) * 7, steam.pos().y, steam.pos().z + (r.nextDouble() - .5) * 7, 0, .035, 0);
        }
    }
    private static void ring() {
        if (tauntWait > 0) return;
        tauntWait = 25;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.3f, .35f));
        LobbyHooks.trialTaunt.run();
    }

    private enum Thing { PANEL, BELL, NEXT, BACK }
    private static Thing aimed() {
        if (!here() || Minecraft.getInstance().player.isSpectator()) return null;
        BlockHitResult h = Aim.block(Minecraft.getInstance().player.blockInteractionRange(), 1);
        if (h == null) return null;
        Vec3 c = Vec3.atCenterOf(h.getBlockPos());
        for (AABB b : new AABB[]{button, left, right}) if (b != null && b.contains(c)) return Thing.PANEL;
        if (note != null && note.contains(c)) return Thing.BELL;
        if (WORKS.pages() > 1) { if (on("page_next", c)) return Thing.NEXT; if (on("page_prev", c)) return Thing.BACK; }
        return null;
    }
    private static boolean on(String mark, Vec3 c) { Spot s = marks.get(mark); return s != null && Math.abs(s.pos().x - c.x) < .6 && Math.abs(s.pos().z - c.z) < .6 && c.y < s.pos().y + .1 && c.y > s.pos().y - 2.1; }

    /** Above the hider's own right click, which would otherwise try to copy the button. */
    private static final class Buttons implements InputContext {
        @Override public int priority() { return 350; }
        @Override public boolean active() { return !ClientServices.editor.isOpen() && here(); }
        @Override public boolean press(Action a) {
            Thing t = a == Action.USE ? aimed() : null;
            if (t == null) return false;
            switch (t) {
                case PANEL -> { click(); LobbyHooks.openPanel.run(); }
                case BELL -> ring();
                case NEXT, BACK -> { if (turnWait == 0) { turnWait = 8; click(); PacketDistributor.sendToServer(new LobbyNet.Turn(WORKS.serial(), t == Thing.NEXT)); } }
            }
            Minecraft.getInstance().player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
            return true;
        }
        private static void click() { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1f, .25f)); }
    }

    // ---- drawing ----
    private record Board(Object content, WorldPen pen) {}
    private static final Map<String, Board> BOARDS = new HashMap<>();
    private static Language language;
    /** The recorded board, drawn anew only when its content differs. */
    private static WorldPen board(String name, Object content, float perBlock, Consumer<WorldPen> how) {
        Board b = BOARDS.get(name);
        if (b == null || !b.content.equals(content)) BOARDS.put(name, b = new Board(content, WorldPen.record(perBlock, how)));
        return b.pen;
    }

    private static void render(RenderLevelStageEvent e) {
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || !here()) return;
        Minecraft mc = Minecraft.getInstance(); Language now = Language.getInstance();
        if (language != now) { language = now; BOARDS.clear(); WORKS.relabel(); }
        Vec3 cam = e.getCamera().getPosition(); Frustum f = e.getFrustum(); PoseStack pose = new PoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        pose.translate(-cam.x, -cam.y, -cam.z);
        pages(pose, buffers, cam, f); cards(pose, buffers, cam, f); exhibition(pose, buffers, cam, f, e.getPartialTick().getGameTimeDeltaPartialTick(false));
        buffers.endBatch();
    }

    /** Pose of a board: middle at the marker, facing the marker's yaw, y down. False when it is out of sight. */
    private static boolean face(PoseStack pose, Vec3 at, float yaw, float perBlock, double half, double far, Vec3 cam, Frustum f) {
        double nx = -Math.sin(Math.toRadians(yaw)), nz = Math.cos(Math.toRadians(yaw));
        Vec3 d = cam.subtract(at);
        if (d.x * nx + d.z * nz <= 0 || d.lengthSqr() > far * far || !f.isVisible(new AABB(at, at).inflate(half))) return false;
        pose.pushPose(); pose.translate(at.x + nx * .02, at.y, at.z + nz * .02); pose.mulPose(Axis.YP.rotationDegrees(-yaw)); pose.scale(1 / perBlock, -1 / perBlock, 1 / perBlock);
        return true;
    }
    private static int light(Vec3 at, float yaw) { return LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(at.x - Math.sin(Math.toRadians(yaw)) * .5, at.y, at.z + Math.cos(Math.toRadians(yaw)) * .5)); }

    private static void pages(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f) {
        Spot s = marks.get("map_display");
        if (s != null && face(pose, s.pos(), s.yaw(), Boards.PAGE, 10, 160, cam, f)) {
            int light = light(s.pos(), s.yaw());
            if (LobbyHooks.mapBoard != null) { buffers.endBatch(); LobbyHooks.mapBoard.draw(pose, light); }
            else {
                String id = ClientState.settings.map(); ClientState.MapCard c = null;
                for (ClientState.MapCard m : ClientState.maps) if (m.id().equals(id)) c = m;
                ClientState.MapCard card = c; Picture pic = picture(c);
                board("map", Objects.requireNonNullElse(c, id), Boards.PAGE, p -> {
                    if (card == null) Boards.map(p, id.isEmpty() ? p.tr("paintedprophunt.lobby.no_map") : id.substring(id.indexOf(':') + 1).replace('_', ' '), "", 2, 64, null, false);
                    else Boards.map(p, card.name(), card.description(), card.minPlayers(), card.maxPlayers(), card.problem(), pic != null);
                    if (pic != null) p.picture(pic.texture, pic.w, pic.h, Boards.PICTURE_X, Boards.PICTURE_Y, Boards.PICTURE_W, Boards.PICTURE_H, 3);
                }).draw(pose, buffers, light);
            }
            pose.popPose();
        }
        s = marks.get("settings_board");
        if (s != null && face(pose, s.pos(), s.yaw(), Boards.PAGE, 10, 160, cam, f)) {
            int light = light(s.pos(), s.yaw());
            if (LobbyHooks.settingsBoard != null) { buffers.endBatch(); LobbyHooks.settingsBoard.draw(pose, light); }
            else { String key = Inputs.keyName.apply(InputContext.Action.PANEL); board("settings", new Shown(ClientState.settings, key), Boards.PAGE, p -> Boards.settings(p, ClientState.settings, key)).draw(pose, buffers, light); }
            pose.popPose();
        }
    }
    private record Shown(Object settings, String key) {}

    private static void cards(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f) {
        card(pose, buffers, cam, f, "practice", "practice.text", 9, 0xFF6CCB74); card(pose, buffers, cam, f, "taunts", "taunts.text", 7, 0xFFFFA04A);
        card(pose, buffers, cam, f, "gallery", WORKS.count() == 0 ? "gallery.empty" : "gallery.text", 7, 0xFFFFC52E);
    }
    private static void card(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f, String name, String text, float blocks, int paint) {
        Spot s = marks.get("card_" + name);
        if (s == null || !face(pose, s.pos(), s.yaw(), Boards.CARD, blocks / 2, 80, cam, f)) return;
        board("card_" + name, text, Boards.CARD, p -> Boards.card(p, p.tr("paintedprophunt.lobby.card." + name), p.tr("paintedprophunt.lobby.card." + text), blocks, paint)).draw(pose, buffers, light(s.pos(), s.yaw()));
        pose.popPose();
    }

    private static void exhibition(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float age = (mc.level.getGameTime() % 24000) + partial, turn = age % 480 * .75f; // a full turn in 24 seconds
        for (int i = 0; i < pots.length; i++) {
            Works.Work w = WORKS.at(i); Spot s = pots[i]; Vec3 at = s.pos();
            if (w == null || at.distanceToSqr(cam) > 90 * 90 || !f.isVisible(new AABB(at.x - 1.7, at.y - 2, at.z - 1.7, at.x + 1.7, at.y + 2.6, at.z + 1.7))) continue;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.x, at.y + .5, at.z));
            var painting = w.painting();
            if (painting != null && w.fit()) {
                pose.pushPose(); pose.translate(at.x, at.y, at.z); w.place(pose, turn + i * 40);
                ClientServices.forms.draw(w.key, w.look(), w.entry.player(), painting, pose, buffers, light, 0, age, w.entry.pose());
                pose.popPose();
            }
            LobbyNet.Entry e = w.entry; int tape = TAPES[i % TAPES.length];
            if (w.plate == null) { w.plate = WorldPen.record(Boards.PLATE, p -> Boards.plate(p, e.name(), e.survived(), e.view(), e.survivor(), tape)); w.back = WorldPen.record(Boards.PLATE, p -> Boards.back(p, e.name())); }
            double nx = -Math.sin(Math.toRadians(s.yaw())), nz = Math.cos(Math.toRadians(s.yaw()));
            if (face(pose, at.add(nx * 1.5, -1, nz * 1.5), s.yaw(), Boards.PLATE, 1.6, 40, cam, f)) { w.plate.draw(pose, buffers, light); pose.popPose(); }
            if (face(pose, at.add(-nx * 1.5, -1, -nz * 1.5), s.yaw() + 180, Boards.PLATE, 1.6, 40, cam, f)) { w.back.draw(pose, buffers, light); pose.popPose(); }
        }
        if (WORKS.pages() < 2) return;
        turner(pose, buffers, cam, f, "page_prev", false); turner(pose, buffers, cam, f, "page_next", true);
        Spot a = marks.get("page_prev"), b = marks.get("page_next");
        if (a != null && b != null && face(pose, a.pos().add(b.pos()).scale(.5).add(0, .6, 0), a.yaw(), Boards.PLATE, 1, 50, cam, f)) {
            board("page", WORKS.page() * 100 + WORKS.pages(), Boards.PLATE, p -> Boards.pageNumber(p, WORKS.page() + 1, WORKS.pages())).draw(pose, buffers, light(a.pos(), a.yaw())); pose.popPose();
        }
    }
    private static void turner(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f, String mark, boolean forward) {
        Spot s = marks.get(mark);
        if (s == null) return;
        double nx = -Math.sin(Math.toRadians(s.yaw())), nz = Math.cos(Math.toRadians(s.yaw()));
        if (!face(pose, s.pos().add(nx * .5, -.5, nz * .5), s.yaw(), Boards.PLATE, 1, 50, cam, f)) return;
        board(mark, forward, Boards.PLATE, p -> Boards.turner(p, forward)).draw(pose, buffers, light(s.pos(), s.yaw())); pose.popPose();
    }

    // ---- preview picture of the chosen map ----
    private record Picture(ResourceLocation texture, int w, int h) {}
    private static byte[] pictureSource;
    private static Picture picture;
    private static int pictureSerial;
    private static Picture picture(ClientState.MapCard m) {
        byte[] b = m == null ? null : m.preview();
        if (b == pictureSource) return picture;
        dropPicture(); pictureSource = b;
        // The header is read first: a small file can describe a gigantic picture.
        if (b == null || b.length < 25 || b[1] != 'P' || side(b, 16) < 1 || side(b, 20) < 1 || side(b, 16) > 2048 || side(b, 20) > 2048) return null;
        try {
            NativeImage im = NativeImage.read(new java.io.ByteArrayInputStream(b)); ResourceLocation id = PaintedPropHunt.id("lobby_picture/" + pictureSerial++);
            Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(im));
            picture = new Picture(id, im.getWidth(), im.getHeight());
        } catch (java.io.IOException | RuntimeException e) { PaintedPropHunt.LOG.warn("Unreadable preview of map {}: {}", m.id(), e.toString()); }
        return picture;
    }
    private static int side(byte[] b, int at) { return (b[at] & 255) << 24 | (b[at + 1] & 255) << 16 | (b[at + 2] & 255) << 8 | b[at + 3] & 255; }
    private static void dropPicture() { if (picture != null) Minecraft.getInstance().getTextureManager().release(picture.texture); picture = null; pictureSource = null; BOARDS.remove("map"); }
}
