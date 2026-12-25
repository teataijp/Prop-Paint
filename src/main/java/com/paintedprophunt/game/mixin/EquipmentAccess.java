package com.paintedprophunt.game.mixin;

import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

/** What vanilla does once a tick: attribute modifiers follow the items that are worn. */
@Mixin(LivingEntity.class)
public interface EquipmentAccess {
    @Invoker("detectEquipmentUpdates") void paintedprophunt$equip();
}
