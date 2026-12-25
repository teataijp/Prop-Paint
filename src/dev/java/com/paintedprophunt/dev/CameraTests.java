package com.paintedprophunt.dev;

import com.paintedprophunt.api.*;
import com.paintedprophunt.core.Role;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;

import java.util.Optional;

public final class CameraTests {
    public static void register() {
        DevMod.add("camera/body-turn", t -> {
            Bot b = t.bot("Cam");
            t.ticks(5);
            var view = BodyView.SERVER; var maps = Services.maps;
            BodyView[] now = new BodyView[1];
            t.run(() -> {
                BodyView.SERVER = e -> e == b.player ? now[0] : view.apply(e);
                Services.maps = new MapService() { @Override public boolean isGameLevel(Level l) { return l == b.player.level(); } };
            });
            try {
                Appearance furnace = Appearance.block(Blocks.FURNACE.defaultBlockState());
                t.run(() -> { now[0] = view(b, furnace, Optional.empty()); b.player.setYRot(20); });
                t.ticks(2);
                t.near(t.get(() -> b.player.yBodyRot), 20, 0.01, "unlocked block follows the view");
                t.run(() -> { now[0] = view(b, furnace, Optional.of(new Lock(BlockPos.ZERO, Direction.DOWN, 0))); b.player.setYRot(160); });
                t.ticks(20);
                t.near(t.get(() -> b.player.yBodyRot), 20, 0.01, "locked block ignores the view");
                t.run(() -> { now[0] = view(b, Appearance.HUMANOID, Optional.of(new Lock(BlockPos.ZERO, Direction.DOWN, 0))); b.player.setYRot(-100); });
                t.ticks(20);
                t.near(t.get(() -> b.player.yBodyRot), 20, 0.01, "locked humanoid ignores the view");
                t.run(() -> now[0] = view(b, Appearance.HUMANOID, Optional.empty()));
                t.ticks(1);
                float one = t.get(() -> b.player.yBodyRot);
                t.check(Math.abs(one - 20) > 1 && Math.abs(net.minecraft.util.Mth.wrapDegrees(one + 100)) > 1, "humanoid keeps the vanilla lag, was " + one);
            } finally { t.run(() -> { BodyView.SERVER = view; Services.maps = maps; }); }
            t.run(() -> { b.player.yBodyRot = 0; b.player.setYRot(90); });
            t.ticks(1);
            t.check(t.get(() -> b.player.yBodyRot) < 89, "players outside the game are untouched");
        });
    }
    private static BodyView view(Bot b, Appearance a, Optional<Lock> l) { return new BodyView(b.id(), "Cam", b.player.getId(), Role.HIDER, true, a, l, false, true); }
}
