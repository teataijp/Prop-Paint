package com.paintedprophunt.lobby.client;

import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.client.ClientServices;
import com.paintedprophunt.client.FormMesh;
import com.paintedprophunt.core.paint.PaintCodec;
import com.paintedprophunt.core.paint.Painting;
import com.paintedprophunt.lobby.LobbyNet;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import org.joml.Vector3f;

import java.util.concurrent.CompletableFuture;

/** The exhibition as far as it has arrived. Paint is unpacked, and its textures live, only for the page on show. */
final class Works {
    /** Texture cache entry of one work. */
    private record Key(int serial, int index) {}
    static final class Work {
        final LobbyNet.Entry entry; final Key key;
        private byte[] raw; private int got;
        private Painting painting; private boolean asked;
        /** Size on the pot: scale, and the middle of the form's floor in its own coordinates. */
        float scale; private float x, y, z;
        WorldPen plate, back;
        Work(LobbyNet.Entry e) { entry = e; key = new Key(e.serial(), e.index()); raw = new byte[Math.max(0, Math.min(e.bytes(), com.paintedprophunt.lobby.Gallery.MAX_BYTES))]; }

        /** Null until everything is there, so nobody's work is ever shown unpainted by mistake. */
        Painting painting() {
            if (painting == null && !asked && got == raw.length) {
                asked = true; byte[] data = raw;
                CompletableFuture.supplyAsync(() -> PaintCodec.decode(data), Util.backgroundExecutor()).whenCompleteAsync((p, x) -> {
                    if (x != null) PaintedPropHunt.LOG.warn("Unreadable gallery painting of {}: {}", entry.name(), x.toString());
                    if (asked) painting = p == null ? new Painting() : p;
                }, Minecraft.getInstance());
            }
            return painting;
        }
        void rest() { if (painting != null) ClientServices.forms.release(key); painting = null; asked = false; }

        /** Fits the form over its pot: small ones up to twice their size, large ones reduced. False while there is no geometry. */
        boolean fit() {
            if (scale > 0) return true;
            FormMesh m = ClientServices.forms.mesh(entry.look(), entry.player());
            if (m.surfaces.isEmpty()) return false;
            Vector3f lo = new Vector3f(Float.MAX_VALUE), hi = new Vector3f(-Float.MAX_VALUE);
            for (FormMesh.Surface s : m.surfaces) for (Vector3f v : new Vector3f[]{s.a(), s.b(), s.c(), s.d()}) { lo.min(v); hi.max(v); }
            x = (lo.x + hi.x) / 2; y = lo.y; z = (lo.z + hi.z) / 2;
            float r = 0;
            for (FormMesh.Surface s : m.surfaces) for (Vector3f v : new Vector3f[]{s.a(), s.b(), s.c(), s.d()}) r = Math.max(r, (float) Math.hypot(v.x - x, v.z - z));
            scale = scale(r, hi.y - lo.y);
            return true;
        }
        void place(com.mojang.blaze3d.vertex.PoseStack pose, float turn) {
            pose.mulPose(com.mojang.math.Axis.YP.rotationDegrees(turn)); pose.scale(scale, scale, scale); pose.translate(-x, -y, -z);
        }
        Appearance look() { return entry.look(); }
    }
    static float scale(float radius, float height) { return Math.min(2, Math.min(1.5f / Math.max(.01f, radius), 2.4f / Math.max(.01f, height))); }

    private Work[] works = {};
    private int serial, page, perPage = 12;

    int serial() { return serial; }
    int count() { return works.length; }
    int page() { return page; }
    int pages() { return Math.max(1, (works.length + perPage - 1) / perPage); }
    /** Work on this pot, or null. */
    Work at(int pot) { int i = page * perPage + pot; return i < works.length ? works[i] : null; }

    /** Beyond the last work; one that is still on its way does not count. */
    boolean free(int pot) { return page * perPage + pot >= works.length; }

    void pots(int n) { if (n > 0 && n != perPage) { rest(); perPage = n; page = Math.min(page, pages() - 1); } }
    void show(LobbyNet.Show s) {
        if (s.serial() != serial || s.works() != works.length) { rest(); works = new Work[Math.max(0, s.works())]; serial = s.serial(); }
        int p = Math.max(0, Math.min(s.page(), pages() - 1));
        if (p != page) { rest(); page = p; }
    }
    void entry(LobbyNet.Entry e) { if (e.serial() == serial && e.index() >= 0 && e.index() < works.length) { if (works[e.index()] != null) works[e.index()].rest(); works[e.index()] = new Work(e); } }
    void paint(LobbyNet.Paint p) {
        if (p.serial() != serial || p.index() < 0 || p.index() >= works.length) return;
        Work w = works[p.index()];
        if (w == null || p.offset() != w.got || p.offset() + p.data().length > w.raw.length) return;
        System.arraycopy(p.data(), 0, w.raw, w.got, p.data().length); w.got += p.data().length;
    }
    private void rest() { for (Work w : works) if (w != null) w.rest(); }
    /** Lettering is recorded again, for a new language or font. */
    void relabel() { for (Work w : works) if (w != null) w.plate = w.back = null; }
    void clear() { rest(); works = new Work[0]; serial = page = 0; }
}
