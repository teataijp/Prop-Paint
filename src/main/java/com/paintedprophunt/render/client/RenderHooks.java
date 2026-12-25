package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.api.BodyView;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Extension points of the painted body renderer. Register once during client setup.
 * Model space is vanilla's: 1/16 block units through ModelPart, y down, already scaled (1.5 for seekers) and turned to the body's yaw.
 */
public final class RenderHooks {
    private RenderHooks() {}

    /** Called after vanilla's walk and idle animation has set the model, before it is drawn, painted, hit or outlined. */
    @FunctionalInterface public interface Posing {
        /** root: the whole body, feet at the origin, y up, before the model's own flip and scale; tip it over for prone. */
        void pose(Entity body, BodyView view, PlayerModel<LivingEntity> model, PoseStack root, float partial);
    }
    /** Draws something held by a living seeker. The pose stack stands in the shoulder joint of the posed right arm; the hand is at (-1/16, 10/16, 0). */
    @FunctionalInterface public interface SeekerLayer {
        void render(Entity body, BodyView view, PlayerModel<LivingEntity> model, PoseStack rightArm, MultiBufferSource buffers, int light, float partial);
    }
    public static final List<Posing> posing = new CopyOnWriteArrayList<>();
    public static final List<SeekerLayer> seekerLayers = new CopyOnWriteArrayList<>();

    /** World matrix of the posed right shoulder as drawn now (translation relative to origin = the body's interpolated position), or null when the body is not a humanoid. For the muzzle and ejected cartridges. */
    public static Matrix4f rightArm(Entity body, BodyView view, float partial) { return FormsImpl.INSTANCE.rightArm(body, view, partial); }
}
