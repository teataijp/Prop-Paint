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
import net.minecraft.client.player.LocalPlayer;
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
    private static AABB mat, note, button, bell;
    private static Page left, right;
    private static Spot[] pots = {};
    private static int practiceWait, tauntWait, turnWait;
    private static boolean onNote, onMat, byMat;

    public static void init() {
        Inputs.register(new Buttons());
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> tick());
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGH, LobbyClient::render); // before the scenery's sunbeams and shadows, which then fall on boards and works too
        NeoForge.EVENT_BUS.addListener((ClientPlayerNetworkEvent.LoggingOut e) -> { marks = Map.of(); pots = new Spot[0]; WORKS.clear(); BOARDS.clear(); dropPicture(); onNote = onMat = byMat = false; });
    }

    // ---- from the server ----
    public static void layout(LobbyNet.Layout l) {
        marks = l.marks();
        mat = box("practice"); note = box("taunt"); button = box("panel"); bell = box("bell"); left = Page.of(marks, "map_display", 1); right = Page.of(marks, "settings_board", -1);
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
        if (steam != null && mc.level.getGameTime() % 16 == 0 && steam.pos().distanceToSqr(at) < 45 * 45) {
            var r = mc.level.random;
            mc.level.addParticle(ParticleTypes.WHITE_SMOKE, steam.pos().x + (r.nextDouble() - .5) * 4, steam.pos().y, steam.pos().z + (r.nextDouble() - .5) * 4, 0, .035, 0);
        }
    }
    private static void ring() {
        if (tauntWait > 0) return;
        tauntWait = 25;
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.NOTE_BLOCK_BELL.value(), 1.3f, .35f));
        LobbyHooks.trialTaunt.run();
    }

    private enum Thing { BUTTON, PANEL, BELL, NEXT, BACK }
    /** What the crosshair is on. Button, bell and sketchbook are no blocks, so the view line is tried against their outlines; blocks in front of them count. */
    private static Thing aimed() {
        LocalPlayer me = Minecraft.getInstance().player;
        if (!here() || me.isSpectator()) return null;
        double reach = me.blockInteractionRange(); Aim.Ray ray = Aim.cameraRay(1); BlockHitResult h = Aim.block(reach, 1);
        double b = near(ray, button), t = near(ray, bell), p = Math.min(leaf(ray, left), leaf(ray, right)), first = Math.min(Math.min(b, p), t), wall = h == null ? Double.POSITIVE_INFINITY : h.getLocation().distanceTo(ray.origin());
        if (first < wall && ray.at(first).distanceTo(me.getEyePosition()) <= reach) return first == t ? Thing.BELL : first == b ? Thing.BUTTON : Thing.PANEL;
        if (h == null || WORKS.pages() < 2) return null;
        Vec3 c = Vec3.atCenterOf(h.getBlockPos());
        return on("page_next", c) ? Thing.NEXT : on("page_prev", c) ? Thing.BACK : null;
    }
    private static double near(Aim.Ray r, AABB b) { return b == null ? Double.POSITIVE_INFINITY : b.contains(r.origin()) ? 0 : b.clip(r.origin(), r.at(64)).map(v -> v.distanceTo(r.origin())).orElse(Double.POSITIVE_INFINITY); }
    private static double leaf(Aim.Ray r, Page p) { return p == null ? Double.POSITIVE_INFINITY : p.hit(r.origin(), r.dir()); }
    private static boolean on(String mark, Vec3 c) { Spot s = marks.get(mark); return s != null && Math.abs(s.pos().x - c.x) < .6 && Math.abs(s.pos().z - c.z) < .6 && c.y < s.pos().y + .1 && c.y > s.pos().y - 2.1; }

    /** Above the hider's own right click, which would otherwise try to copy the button. */
    private static final class Buttons implements InputContext {
        @Override public int priority() { return 350; }
        @Override public boolean active() { return !ClientServices.editor.isOpen() && here(); }
        @Override public boolean press(Action a) {
            Thing t = a == Action.USE ? aimed() : null;
            if (t == null) return false;
            switch (t) {
                case BUTTON -> { Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.ITEM_PICKUP, .55f, .5f)); LobbyHooks.openPanel.run(); } // a soft pop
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
        if (visible(left, cam, f)) {
            if (LobbyHooks.mapBoard != null) foreign(LobbyHooks.mapBoard, left, pose, buffers);
            else {
                String id = ClientState.settings.map(); ClientState.MapCard c = null;
                for (ClientState.MapCard m : ClientState.maps) if (m.id().equals(id)) c = m;
                ClientState.MapCard card = c; Picture pic = picture(c);
                paper(left, board("map", Objects.requireNonNullElse(c, id), Boards.PAGE, p -> {
                    if (card == null) Boards.map(p, id.isEmpty() ? p.tr("paintedprophunt.lobby.no_map") : id.substring(id.indexOf(':') + 1).replace('_', ' '), "", 2, 64, null, false);
                    else Boards.map(p, card.name(), card.description(), card.minPlayers(), card.maxPlayers(), card.problem(), pic != null);
                    if (pic != null) p.picture(pic.texture, pic.w, pic.h, Boards.PICTURE_X, Boards.PICTURE_Y, Boards.PICTURE_W, Boards.PICTURE_H, 3);
                }), pose, buffers, cam);
            }
        }
        if (visible(right, cam, f)) {
            if (LobbyHooks.settingsBoard != null) foreign(LobbyHooks.settingsBoard, right, pose, buffers);
            else { String key = Inputs.keyName.apply(InputContext.Action.PANEL); paper(right, board("settings", new Shown(ClientState.settings, key), Boards.PAGE, p -> Boards.settings(p, ClientState.settings, key)), pose, buffers, cam); }
        }
    }
    private static boolean visible(Page p, Vec3 cam, Frustum f) { return p != null && p.faces(cam) && p.middle().distanceToSqr(cam) < 160 * 160 && f.isVisible(p.bounds()); }
    private static int light(Page p) { return LevelRenderer.getLightColor(Minecraft.getInstance().level, BlockPos.containing(p.middle().add(p.normal().scale(2)))); }
    /** Lettering lies on the paper as if it were drawn there. */
    private static void paper(Page p, WorldPen pen, PoseStack pose, MultiBufferSource buffers, Vec3 cam) { p.enter(pose, Boards.PAGE); pen.draw(pose, p.curved(buffers, cam), light(p), 12); pose.popPose(); }
    /** A board of another module is flat; it hovers over the highest place of the paper. */
    private static void foreign(LobbyHooks.Board b, Page p, PoseStack pose, MultiBufferSource.BufferSource buffers) {
        buffers.endBatch(); p.enter(pose, Boards.PAGE); pose.translate(0, 0, (Page.CURVE + .05) * Boards.PAGE); b.draw(pose, light(p)); pose.popPose();
    }
    private record Shown(Object settings, String key) {}

    private static void cards(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f) {
        card(pose, buffers, cam, f, "practice", "practice", 4.2f); card(pose, buffers, cam, f, "taunts", "taunts", 4.2f);
    }
    private static void card(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f, String name, String text, float blocks) {
        Spot s = marks.get("card_" + name);
        if (s == null || !face(pose, s.pos(), s.yaw(), Boards.CARD, blocks / 2, 48, cam, f)) return;
        board("card_" + name, text, Boards.CARD, p -> Boards.card(p, p.tr("paintedprophunt.lobby.card." + text), blocks)).draw(pose, buffers, light(s.pos(), s.yaw()));
        pose.popPose();
    }

    private static void exhibition(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f, float partial) {
        Minecraft mc = Minecraft.getInstance();
        float age = (mc.level.getGameTime() % 24000) + partial, turn = age % 480 * .75f; // a full turn in 24 seconds
        for (int i = 0; i < pots.length; i++) {
            Works.Work w = WORKS.at(i); Spot s = pots[i]; Vec3 at = s.pos();
            if (at.distanceToSqr(cam) > 90 * 90 || !f.isVisible(new AABB(at.x - 1.7, at.y - 2, at.z - 1.7, at.x + 1.7, at.y + 2.6, at.z + 1.7))) continue;
            int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(at.x, at.y + .5, at.z));
            if (w == null) { if (WORKS.free(i)) waiting(pose, buffers, cam, f, s, i, light); continue; }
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
    /** A stand nobody has earned yet. */
    private static void waiting(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 cam, Frustum f, Spot s, int i, int light) {
        double nx = -Math.sin(Math.toRadians(s.yaw())), nz = Math.cos(Math.toRadians(s.yaw())); int k = i % TAPES.length;
        WorldPen blank = board("waiting" + k, 0, Boards.PLATE, p -> Boards.waiting(p, TAPES[k]));
        for (int side = 0; side < 2; side++) if (face(pose, s.pos().add(0, 1.25, 0), s.yaw() + side * 180, Boards.PLATE, 1.8, 90, cam, f)) { blank.draw(pose, buffers, light); pose.popPose(); }
        if (face(pose, s.pos().add(nx * 1.5, -1, nz * 1.5), s.yaw(), Boards.PLATE, 1.6, 40, cam, f)) { board("reserved", 0, Boards.PLATE, p -> Boards.reserved(p)).draw(pose, buffers, light); pose.popPose(); }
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
