package com.paintedprophunt.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.core.paint.Painting;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

/** Cross-module client API with inert defaults. */
public final class ClientServices {
    private ClientServices() {}

    /** Paintings known to this client, own predictions included. Paint module. */
    public interface Paints {
        /** Null when never painted. */
        default Painting get(UUID player, String formKey) { return null; }
    }

    /** Painted model geometry and drawing. Render module. */
    public interface Forms {
        /** Geometry of a form at rest (no world position), cached. Coordinates: blocks, origin at the entity's feet centre, facing south (yaw 0) for mobs and humanoids. */
        default FormMesh mesh(Appearance a, UUID skinOwner) { return FormMesh.EMPTY; }
        /** The mesh in world space with the pose this body is drawn with right now. Same surface ids and order as mesh(). */
        default FormMesh posed(Entity body, BodyView view, float partial) { return FormMesh.EMPTY; }
        /** Draws any painted form standing on the pose stack's origin, for the editor, results, burst and gallery. painting may be null. key identifies a texture cache entry; reuse it while the picture shows the same thing. */
        default void draw(Object key, Appearance a, UUID skinOwner, Painting painting, PoseStack pose, MultiBufferSource buffers, int light, float yaw, float ageTicks) {}
        /** The same with the head and limbs of a final pose. Blocks ignore it. */
        default void draw(Object key, Appearance a, UUID skinOwner, Painting painting, PoseStack stack, MultiBufferSource buffers, int light, float yaw, float ageTicks, com.paintedprophunt.api.FinalPose pose) { draw(key, a, skinOwner, painting, stack, buffers, light, yaw, ageTicks); }
        default void release(Object key) {}
        /** Pixels of a canvas changed; w and h may cover the whole canvas. */
        default void dirty(UUID player, String formKey, int surface, int x, int y, int w, int h) {}
        /** Unlit colour 0xRRGGBB of the visible surface under this ray: world blocks, entities, painted forms. Or -1. */
        default int sample(Vec3 from, Vec3 dir, double reach, float partial) { return -1; }
        /** Colour 0xRRGGBB everybody sees on this pixel of a body in the world, without light: its paint, else its skin or white, or, for the sides of a body in a picture, what its front has there. */
        default int colour(Entity body, BodyView view, FormMesh.Surface surface, int x, int y) { return 0xFFFFFF; }
        /** Hide the world rendering of this body for the local viewer (editor inspection view). */
        default void suppress(UUID player, boolean hidden) {}
    }

    /** Camera module. */
    public interface Cameras {
        /** Aim of the crosshair from the gameplay camera, first thing it meets, never farther than reach blocks from the player's eyes. */
        default Vec3 aimPoint(double reach, float partial) { return Vec3.ZERO; }
        default boolean firstPerson() { return true; }
        /** Another module owns the camera (editor). Null gives it back; the gameplay zoom is preserved. */
        default void override(CameraOverride o) {}
        /** Followed participant while spectating, or null. */
        default UUID followed() { return null; }
        /** Participant whom a living, locked hider is looking at, or null for the own view. The own body has not moved. */
        default UUID watched() { return null; }
        /** A living hider holds the key of the free camera. */
        default boolean roaming() { return false; }
    }
    public interface CameraOverride { Vec3 position(float partial); float yaw(float partial); float pitch(float partial); }

    /** Meshes, lettering and pictures as they are drawn. Scenery module. */
    public interface Decor {
        /** colour is the unlit texel, 0xRRGGBB. */
        record Hit(double distance, int colour) {}
        /** What the eyedropper finds first within reach, or null. dir of unit length. */
        default Hit sample(Vec3 from, Vec3 dir, double reach, float partial) { return null; }
        /** Something opaque is drawn on this line. Holes in textures and see-through parts do not count. */
        default boolean hides(double x, double y, double z, double dx, double dy, double dz, double len) { return false; }
    }

    /** Editor module. */
    public interface Editor {
        default boolean isOpen() { return false; }
        default void close() {}
    }

    public static volatile Paints paints = new Paints() {};
    public static volatile Forms forms = new Forms() {};
    public static volatile Cameras cameras = new Cameras() {};
    public static volatile Decor decor = new Decor() {};
    public static volatile Editor editor = new Editor() {};
}
