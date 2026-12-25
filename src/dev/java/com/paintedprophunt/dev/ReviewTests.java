package com.paintedprophunt.dev;

import com.paintedprophunt.api.Services;
import com.paintedprophunt.map.Dims;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.function.Consumer;

/** An ordinary world that merely has the mod installed, and the first time somebody opens the desk in it. */
public final class ReviewTests {
    public static void register() {
        DevMod.add("review/first-desk", t -> {
            Bot a = t.bot("Ada"), b = t.bot("Ben"); t.ticks(40);
            t.run(() -> {
                for (var d : new net.minecraft.resources.ResourceKey[]{Dims.DESK, Dims.ARENA}) { @SuppressWarnings("unchecked") ServerLevel l = t.server.getLevel(d); t.check(l != null && l.getChunkSource().getLoadedChunksCount() == 0, d.location() + " rests until it is needed"); }
                t.check(!Services.game.open() && Services.maps.arena() == null, "no session");
                b.player.getInventory().setItem(0, new ItemStack(Items.DIRT)); b.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); b.player.drop(false); t.check(b.player.getInventory().isEmpty(), "ordinary items can be thrown");
                t.server.getPlayerList().op(a.player.getGameProfile());
            });
            long[] w = {0, 0, 0}; Consumer<ServerTickEvent.Pre> pre = e -> w[2] = System.nanoTime(); Consumer<ServerTickEvent.Post> post = e -> { w[0] = Math.max(w[0], System.nanoTime() - w[2]); w[1]++; };
            long[] cmd = {0};
            t.run(() -> { NeoForge.EVENT_BUS.addListener(ServerTickEvent.Pre.class, pre); NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, ServerTickEvent.Post.class, post); });
            t.run(() -> { long n = System.nanoTime(); t.server.getCommands().performPrefixedCommand(a.player.createCommandSourceStack(), "paint lobby"); cmd[0] = System.nanoTime() - n; });
            t.until(1500, "the desk opens", () -> Services.game.open());
            t.run(() -> { NeoForge.EVENT_BUS.unregister(pre); NeoForge.EVENT_BUS.unregister(post); });
            t.log("command " + cmd[0] / 1_000_000 + " ms, slowest tick " + w[0] / 1_000_000 + " ms, open after " + w[1] + " ticks");
            t.check(t.get(() -> a.player.level().dimension() == Dims.DESK && b.player.level().dimension() == Dims.DESK), "everybody stands at the desk");
            t.check(cmd[0] < 1_500_000_000L && w[0] < 700_000_000L, "nobody waits for the desk");
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close"));
        });
        DevMod.add("review/credits", t -> {
            Bot a = t.bot("Eve"); t.ticks(5);
            t.run(() -> { a.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); a.player.getInventory().setItem(4, new ItemStack(Items.ELYTRA)); a.player.setExperienceLevels(30); a.player.showEndCredits(); t.check(a.player.isRemoved() && a.player.wonGame, "watching the credits"); });
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint lobby"));
            t.until(1500, "the desk opens", () -> Services.game.open()); t.ticks(5);
            t.check(t.get(() -> a.player.level().dimension() == Dims.DESK && a.player.getInventory().isEmpty()), "at the desk with empty hands");
            t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), "paint close")); t.ticks(5);
            t.check(t.get(() -> a.player.getInventory().getItem(4).is(Items.ELYTRA) && a.player.experienceLevel == 30), "everything is still there");
        });
        DevMod.add("review/health", t -> {
            Bot a = t.bot("Hal"); t.ticks(5);
            t.run(() -> {
                a.player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL); ItemStack plate = new ItemStack(Items.IRON_CHESTPLATE);
                plate.set(net.minecraft.core.component.DataComponents.ATTRIBUTE_MODIFIERS, net.minecraft.world.item.component.ItemAttributeModifiers.EMPTY.withModifierAdded(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH, new net.minecraft.world.entity.ai.attributes.AttributeModifier(com.paintedprophunt.PaintedPropHunt.id("test"), 16, net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE), net.minecraft.world.entity.EquipmentSlotGroup.CHEST));
                a.player.getInventory().armor.set(2, plate);
            });
            t.ticks(3); t.run(() -> { t.check(a.player.getMaxHealth() == 36, "raised to " + a.player.getMaxHealth()); a.player.setHealth(33.5f); });
            java.nio.file.Path f = t.server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("paintedprophunt/backup/" + a.id() + ".dat");
            command(t, "paint lobby"); t.until(1500, "the desk opens", () -> Services.game.open()); t.ticks(5);
            t.check(t.get(() -> a.player.getMaxHealth() == 20 && a.player.getHealth() == 20 && a.player.getInventory().isEmpty()), "ordinary health at the desk");
            // the spare copy is a player file vanilla can load
            t.run(() -> {
                try {
                    var spare = net.minecraft.nbt.NbtIo.readCompressed(f, net.minecraft.nbt.NbtAccounter.unlimitedHeap());
                    t.check(spare.contains("DataVersion") && spare.getString("Dimension").equals("minecraft:overworld") && !spare.toString().contains("baggage"), "a plain player file");
                    var other = new net.minecraft.server.level.ServerPlayer(t.server, t.server.overworld(), a.player.getGameProfile(), a.player.clientInformation()); other.load(spare);
                    t.check(other.getInventory().armor.get(2).is(Items.IRON_CHESTPLATE), "with everything in it");
                } catch (java.io.IOException e) { throw new AssertionError(e); }
            });
            command(t, "paint close");
            t.run(() -> t.check(a.player.getHealth() == 33.5f && a.player.getMaxHealth() == 36, "exactly as before at once: " + a.player.getHealth())); t.ticks(5);
            t.check(t.get(() -> a.player.getHealth()) >= 33.5f && !java.nio.file.Files.exists(f), "and later, and the spare copy is gone");
        });
        DevMod.add("review/throwing-map", t -> {
            var root = t.server.getServerDirectory().resolve("paintedprophunt/maps"); MapTests.wipe(root); var old = t.get(() -> Services.game.settings().map());
            byte[] nbt = MapTests.change(t.get(() -> MapTests.res(t, "pieces/part_0_0.nbt")), 20, 3, 25, "minecraft:chest");
            var c = net.minecraft.nbt.NbtIo.readCompressed(new java.io.ByteArrayInputStream(nbt), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
            for (var x : c.getList("blocks", 10)) { var b = (net.minecraft.nbt.CompoundTag) x; var at = b.getList("pos", 3); if (at.getInt(0) == 20 && at.getInt(1) == 3 && at.getInt(2) == 25) { var d = new net.minecraft.nbt.CompoundTag(); d.putString("id", "minecraft:chest"); d.putString("LootTable", "Not A Table"); b.put("nbt", d); } }
            var o = new java.io.ByteArrayOutputStream(); net.minecraft.nbt.NbtIo.writeCompressed(c, o);
            MapTests.pack(root, "thrower", t.get(() -> new String(MapTests.res(t, "map.json"), java.nio.charset.StandardCharsets.UTF_8)).replace(MapTests.ID, "test:thrower"), o.toByteArray(), t.get(() -> MapTests.res(t, "preview.png")));
            Bot a = t.bot("Ada"), b = t.bot("Ben");
            try {
                command(t, "paint lobby"); t.until(1500, "the desk opens", () -> Services.game.open()); command(t, "paint reload");
                t.check(t.get(() -> Services.maps.info("test:thrower")) != null && t.get(() -> Services.maps.info("test:thrower").problem()) == null, "the checks find nothing");
                t.run(a::clearInbox); command(t, "paint set map test:thrower"); command(t, "paint start");
                t.until(1500, "the host is told", () -> a.received(net.minecraft.network.protocol.game.ClientboundSystemChatPacket.class).stream().anyMatch(p -> p.content().toString().contains("start_failed")));
                t.check(t.get(() -> Services.game.phase() == com.paintedprophunt.core.Phase.LOBBY && Services.maps.arena() == null && b.player.level().dimension() == Dims.DESK), "everybody is still at the desk");
                command(t, "paint set map " + old); command(t, "paint start"); t.until(1500, "the next map works", () -> Services.game.phase() == com.paintedprophunt.core.Phase.PREPARE);
            } finally { command(t, "paint stop"); command(t, "paint set map " + old); command(t, "paint close"); MapTests.wipe(root); t.run(Services.maps::reload); }
        });
    }

    private static void command(TestCtx t, String c) { t.run(() -> t.server.getCommands().performPrefixedCommand(t.server.createCommandSourceStack(), c)); }
}
