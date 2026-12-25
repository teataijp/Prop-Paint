package com.paintedprophunt.render.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.paintedprophunt.PaintedPropHunt;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** A mob drawn by its own renderer from a dummy that exists only here and is never part of a level. */
final class MobForm extends Form {
    /** True while a dummy ticks: it may not push anyone, make a sound or leave particles (see DummyMixins). */
    static boolean ticking;
    private final EntityType<?> type; private final CompoundTag visual; private final Entity still;
    private boolean broken;

    MobForm(EntityType<?> type, CompoundTag visual) {
        super(new Shape(1)); this.type = type; this.visual = visual; still = dummy(Minecraft.getInstance().level); rest();
    }

    /** Null when this type cannot be made on a client. */
    Entity dummy(Level level) {
        if (level == null) return null;
        try {
            Entity e = type.create(level);
            if (e == null) return null;
            if (!visual.isEmpty()) e.load(visual);
            e.setCustomName(null); e.setSilent(true); e.setRemainingFireTicks(0); e.setInvisible(false); e.setPose(e.getPose());
            if (e instanceof Mob m) for (EquipmentSlot s : EquipmentSlot.values()) m.setItemSlot(s, net.minecraft.world.item.ItemStack.EMPTY);
            e.tickCount = 0; e.setId(-7); // never mistaken for a real entity
            return e;
        } catch (RuntimeException x) { PaintedPropHunt.LOG.warn("no shape for {}: {}", type, x.toString()); return null; }
    }

    /** Moves the dummy along with its body and runs its own idle and walk animation. */
    void tick(Entity d, Vec3 from, Vec3 to, float yaw, float headYaw, float pitch, boolean ground) {
        d.setPos(from); d.setOldPosAndRot(); d.setPos(to); d.setDeltaMovement(Vec3.ZERO); d.setOnGround(ground); d.fallDistance = 0; d.tickCount++;
        face(d, yaw, headYaw, pitch);
        if (!broken) {
            ticking = true;
            try { d.tick(); } catch (RuntimeException x) { broken = true; PaintedPropHunt.LOG.warn("{} does not animate on its own: {}", type, x.toString()); } finally { ticking = false; }
        }
        if (broken && d instanceof LivingEntity l) l.calculateEntityAnimation(false);
        d.setPos(to);
    }

    /** Puts the cycle exactly there. Vanilla only offers steps, and later takes back the part of the last one that lies ahead of the frame. */
    private static void walk(net.minecraft.world.entity.WalkAnimationState w, Motion m) {
        float step = m.limb + m.stride * (1 - m.partial) - w.position();
        w.setSpeed(m.stride); w.update(step, 1); w.setSpeed(m.stride);
    }

    private static void face(Entity d, float yaw, float headYaw, float pitch) {
        d.setYRot(yaw); d.yRotO = yaw; d.setXRot(pitch); d.xRotO = pitch;
        if (d instanceof LivingEntity l) { l.yBodyRot = l.yBodyRotO = yaw; l.yHeadRot = l.yHeadRotO = headYaw; l.hurtTime = l.deathTime = 0; }
    }

    @Override void pose(Shape.Pose out, Motion m) {
        out.on.clear();
        Entity d = m.dummy != null ? m.dummy : still;
        if (d == null) return;
        if (m.dummy == null) {
            d.tickCount = (int) m.age;
            if (d instanceof LivingEntity l) walk(l.walkAnimation, m);
        }
        face(d, m.yaw, m.headYaw, m.pitch); draw(d, out, m.partial, m.yaw);
    }

    private <E extends Entity> void draw(E d, Shape.Pose out, float partial, float yaw) {
        EntityRenderer<? super E> r = Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(d);
        if (r == null) return;
        PoseStack s = new PoseStack(); Vec3 o = r.getRenderOffset(d, partial); s.translate(o.x, o.y, o.z);
        try { Capture.run(shape, 0, "", out, Capture.Source.MASK, b -> r.render(d, yaw, partial, s, b, FULL_LIGHT)); }
        catch (RuntimeException x) { if (!broken) PaintedPropHunt.LOG.warn("cannot draw {}", type, x); broken = true; }
    }
}
