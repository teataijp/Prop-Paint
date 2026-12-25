package com.paintedprophunt.game.mixin;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(Player.class)
public interface ShoulderAccess {
    @Invoker("setShoulderEntityLeft") void paintedprophunt$left(CompoundTag t);
    @Invoker("setShoulderEntityRight") void paintedprophunt$right(CompoundTag t);
}
