package com.paintedprophunt.dev;

import com.paintedprophunt.api.Appearance;
import com.paintedprophunt.api.BodyView;
import com.paintedprophunt.api.FormService;
import com.paintedprophunt.api.GameService;
import com.paintedprophunt.api.Lock;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Participant;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import com.paintedprophunt.form.Bodies;
import com.paintedprophunt.form.FormNet;
import com.paintedprophunt.form.FormServer;
import com.paintedprophunt.form.FormShape;
import com.paintedprophunt.form.Reason;
import com.paintedprophunt.form.Sources;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

/** Copying, bodies, locks, stacking, hits. Runs against a tiny stand-in for the match engine, in the flat test world. */
public final class FormTests {
    private static final int Y = -60; // first free layer of the flat world

    static final class Person extends Participant {
        final ServerPlayer sp; Entity standIn;
        Person(Bot b, Role r) { super(b.id(), b.player.getScoreboardName()); sp = b.player; role = r; alive = true; }
        @Override public ServerPlayer player() { return standIn == null ? sp : null; }
        @Override public Entity body() { return standIn == null ? sp : standIn; }
    }

    static final class Fake implements GameService {
        final Map<UUID, Person> people = new LinkedHashMap<>();
        boolean paused;
        @Override public boolean open() { return true; }
        @Override public Phase phase() { return Phase.HUNT; }
        @Override public boolean paused() { return paused; }
        @Override public int matchId() { return 7; }
        @Override public Participant of(Entity e) { for (Person p : people.values()) if (p.body() == e) return p; return null; }
        @Override public Participant get(UUID id) { return people.get(id); }
        @Override public Collection<Participant> all() { return List.copyOf(people.values()); }
        BodyView view(Entity e) { Participant p = of(e); return p == null ? null : new BodyView(p.id, p.name, e.getId(), p.role, p.alive, p.appearance, p.lock, p.prone, p.player() != null); }
    }

    /** One fixture's world: a cleared patch of ground far from the others. */
    static final class Stage {
        final TestCtx t; final Fake game; final ServerLevel level; final int ox;
        private final Map<Bot, Integer> answered = new java.util.HashMap<>();
        Stage(TestCtx t, Fake g, int ox) { this.t = t; game = g; level = t.level(); this.ox = ox; }
        BlockPos at(int x, int y, int z) { return new BlockPos(ox + x, Y + y, z); }
        void set(int x, int y, int z, BlockState s) { level.setBlock(at(x, y, z), s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE); }
        void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }
        Vec3 v(double x, double y, double z) { return new Vec3(ox + x, Y + y, z); }
        Person join(Bot b, Role r, double x, double y, double z) {
            Person p = new Person(b, r);
            game.people.put(p.id, p);
            Services.forms.resetForm(p);
            b.player.connection.teleport(ox + x, Y + y, z, 0, 0);
            settle(b);
            return p;
        }
        /** The bot's client answers the last teleport, as a real one does. */
        void settle(Bot b) {
            ClientboundPlayerPositionPacket last = b.last(ClientboundPlayerPositionPacket.class);
            if (last != null && !Integer.valueOf(last.getId()).equals(answered.put(b, last.getId()))) b.player.connection.handleAcceptTeleportPacket(new ServerboundAcceptTeleportationPacket(last.getId()));
        }
        void act(Bot b, FormNet.Op op, Vec3 aim) { b.send(new FormNet.Act(7, op, aim, b.player.getYRot())); }
        void copy(Bot b, int x, int y, int z, Vec3 aim) { b.send(new FormNet.Act(7, FormNet.Op.COPY_BLOCK, aim, b.player.getYRot(), at(x, y, z), -1)); }
        void copyMob(Bot b, Entity e) { b.send(new FormNet.Act(7, FormNet.Op.COPY_MOB, e.getBoundingBox().getCenter(), b.player.getYRot(), BlockPos.ZERO, e.getId())); }
        void wear(Person p, BlockState s) { p.appearance = Appearance.block(s); p.lock = java.util.Optional.empty(); Bodies.refresh(p.body()); }
        /** Holds Shift on a point until the server has locked, or for the given ticks. */
        void hold(Bot b, Vec3 aim, int ticks) throws InterruptedException {
            t.run(() -> act(b, FormNet.Op.HOLD, aim));
            t.ticks(ticks);
            t.run(() -> { act(b, FormNet.Op.LET_GO, aim); settle(b); });
        }
        Lock lock(Bot b, Person p, Vec3 aim) throws InterruptedException {
            hold(b, aim, 42);
            t.check(t.get(() -> p.lock.isPresent()), "locked " + p.name + " at " + aim + ", last refusal " + t.get(() -> why(b, aim)));
            return t.get(() -> p.lock.get());
        }
        String why(Bot b, Vec3 aim) {
            var r = new com.paintedprophunt.form.Placement(level, b.player).aim(game.people.get(b.id()).appearance, b.player.getEyePosition(), aim, 4.5, b.player.getYRot());
            return r.reason() + " " + r.lock() + " from " + b.player.position();
        }
        FormService.Hit shot(Vec3 from, Vec3 to) { return Services.forms.trace(level, from, to, v -> v.livingHider()); }
    }

    private interface Body { void run(Stage s) throws Exception; }
    private static int next;

    private static void add(String name, Body body) {
        int ox = 40 + 40 * next++;
        DevMod.add("form/" + name, t -> {
            Fake game = new Fake();
            GameService g0 = Services.game; MapService m0 = Services.maps; var v0 = BodyView.SERVER;
            Consumer<ServerTickEvent.Post> tick = e -> FormServer.INSTANCE.tick();
            Stage s = new Stage(t, game, ox);
            t.run(() -> {
                Services.game = game;
                Services.maps = new MapService() { @Override public boolean isGameLevel(net.minecraft.world.level.Level l) { return l.dimension() == net.minecraft.world.level.Level.OVERWORLD; } };
                BodyView.SERVER = game::view;
                FormServer.INSTANCE.reset();
                NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, tick);
                for (int cx = (ox - 16) >> 4; cx <= (ox + 24) >> 4; cx++) for (int cz = -1; cz <= 1; cz++) t.level().setChunkForced(cx, cz, true);
                t.level().getEntities((Entity) null, new net.minecraft.world.phys.AABB(ox - 16, Y - 1, -16, ox + 24, Y + 20, 24), e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
            });
            try { body.run(s); }
            finally {
                t.run(() -> { NeoForge.EVENT_BUS.unregister(tick); FormServer.INSTANCE.reset(); game.people.clear(); Services.game = g0; Services.maps = m0; BodyView.SERVER = v0; for (Bot b : DevMod.BOTS) Bodies.refresh(b.player); });
            }
        });
    }

    private static int reasons(Bot b, Reason r) { return (int) b.received(FormNet.Refused.class).stream().filter(x -> x.reason() == r.ordinal()).count(); }

    public static void register() {
        add("copy-eligibility", FormTests::eligibility);
        add("copy-whole-objects", FormTests::whole);
        add("lock-timing-and-turns", FormTests::timing);
        add("lock-attachments", FormTests::attachments);
        add("stack-and-stairs", FormTests::stacking);
        add("hop-onto", FormTests::hop);
        add("fit", FormTests::fit);
        add("precise-hits", FormTests::hits);
        add("humanoid-and-mob", FormTests::humanoid);
        add("moving", FormTests::moving);
        add("stand-in", FormTests::standIn);
        add("unlock-flood", FormTests::flood);
    }

    /** Acceptance 05. */
    private static void eligibility(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        Mob cow = t.get(() -> {
            s.set(2, 0, 0, Blocks.LANTERN);
            s.set(-1, 1, -1, Blocks.STONE); s.set(-1, 0, -1, Blocks.STONE);
            Mob c = EntityType.COW.create(s.level); c.setNoAi(true); c.moveTo(s.v(0.5, 0, 2.5)); s.level.addFreshEntity(c);
            return c;
        });
        Person ada = t.get(() -> { s.join(b, Role.HIDER, 0.5, 0, -0.5 - 1); return s.join(a, Role.HIDER, 0.5, 0, 0.5); });
        ItemEntity drop = t.get(() -> { ItemEntity e = new ItemEntity(s.level, s.ox - 1.5, Y, 0.5, new ItemStack(Items.LANTERN)); e.setNeverPickUp(); e.setDeltaMovement(Vec3.ZERO); s.level.addFreshEntity(e); return e; });
        Entity frame = t.get(() -> { ItemFrame f = new ItemFrame(s.level, s.at(-1, 1, 0), Direction.SOUTH); f.setItem(new ItemStack(Items.LANTERN), false); s.level.addFreshEntity(f); return f; });
        Entity display = t.get(() -> { Display.ItemDisplay d = EntityType.ITEM_DISPLAY.create(s.level); d.moveTo(s.v(2.5, 0.5, 2.5)); s.level.addFreshEntity(d); return d; });
        t.ticks(12);
        t.run(() -> {
            t.near(a.player.getBbHeight(), 0.9, 1e-4, "half size humanoid"); t.near(a.player.getEyeHeight(), 0.81, 1e-4, "eyes");
            for (Entity e : List.of(drop, frame, display)) {
                a.clearInbox();
                Vec3 aim = e == drop ? e.getBoundingBox().getCenter() : e == frame ? e.getBoundingBox().getCenter() : e.position();
                s.act(a, FormNet.Op.COPY_BLOCK, aim);
                BlockPos under = BlockPos.containing(aim.x, aim.y - 0.5, aim.z);
                s.copy(a, under.getX() - s.ox, under.getY() - Y, under.getZ(), aim);
                t.check(ada.appearance == Appearance.HUMANOID, "no copy of " + e);
            }
        });
        t.ticks(4);
        t.run(() -> { a.clearInbox(); s.copy(a, 0, 0, -2, b.player.getEyePosition()); t.check(ada.appearance == Appearance.HUMANOID && reasons(a, Reason.NOT_COPYABLE) == 1, "players refused"); });
        t.ticks(4);
        t.run(() -> { a.clearInbox(); a.send(new FormNet.Act(6, FormNet.Op.COPY_BLOCK, s.v(2.5, 0.3, 0.5), 0, s.at(2, 0, 0), -1)); t.check(ada.appearance == Appearance.HUMANOID, "stale match ignored");
            s.copy(a, 2, 0, 0, s.v(2.5, 0.3, 0.5)); t.check(ada.appearance.formKey().equals("block/minecraft:lantern"), "placed lantern copied, got " + ada.appearance.formKey());
            t.check(s.level.getBlockState(s.at(2, 0, 0)).is(Blocks.LANTERN), "lantern still there"); t.near(a.player.getBbWidth(), 0.375, 1e-4, "lantern width"); t.near(a.player.getBbHeight(), 0.5625, 1e-4, "lantern height"); });
        t.ticks(4);
        t.run(() -> { s.copyMob(a, cow); t.check(ada.appearance.formKey().equals("entity/minecraft:cow") && cow.isAlive(), "cow copied"); t.near(a.player.getBbHeight(), 1.4, 1e-4, "cow height"); });
        t.ticks(4);
        t.run(() -> { s.act(a, FormNet.Op.REVERT, Vec3.ZERO); t.check(ada.appearance == Appearance.HUMANOID, "back to humanoid"); });
        t.ticks(4);
        t.run(() -> { s.set(8, 0, 0, Blocks.LANTERN); s.copy(a, 8, 0, 0, s.v(8.5, 0.3, 0.5)); t.check(ada.appearance == Appearance.HUMANOID, "out of reach"); });
        t.run(() -> { ada.alive = false; Bodies.refresh(a.player); t.near(a.player.getBbHeight(), 1.8, 1e-4, "ordinary size once out"); ada.alive = true; });
    }

    /** Acceptance 07, shapes. */
    private static void whole(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda");
        Person p = t.get(() -> s.join(a, Role.HIDER, 0.5, 0, 0.5));
        t.run(() -> {
            BlockState door = Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST).setValue(DoorBlock.OPEN, true);
            s.set(1, 0, 5, door); s.set(1, 1, 5, door.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.WEST);
            s.set(4, 0, 5, bed); s.set(3, 0, 5, bed.setValue(BedBlock.PART, BedPart.HEAD));
            BlockState chest = Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.NORTH);
            s.set(6, 0, 5, chest.setValue(ChestBlock.TYPE, ChestType.LEFT));
            s.level.setBlock(s.at(6, 0, 5).relative(ChestBlock.getConnectedDirection(chest.setValue(ChestBlock.TYPE, ChestType.LEFT))), chest.setValue(ChestBlock.TYPE, ChestType.RIGHT), 18);
            BlockState piston = Blocks.STICKY_PISTON.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP).setValue(BlockStateProperties.EXTENDED, true);
            s.set(9, 0, 5, piston); s.set(9, 1, 5, Blocks.PISTON_HEAD.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.UP).setValue(BlockStateProperties.PISTON_TYPE, PistonType.STICKY));
            s.set(11, 0, 5, Blocks.BIG_DRIPLEAF_STEM); s.set(11, 1, 5, Blocks.BIG_DRIPLEAF_STEM); s.set(11, 2, 5, Blocks.BIG_DRIPLEAF);
            s.set(13, 0, 5, Blocks.TALL_GRASS); s.set(13, 1, 5, Blocks.TALL_GRASS.defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER));
            int[][] c = {{1, 1, 2, 1, 0}, {3, 0, 2, 4, 0}, {6, 0, 2, 6, 0}, {9, 1, 2, 9, 0}, {11, 1, 3, 11, 0}, {13, 1, 2, 13, 0}};
            for (int[] k : c) {
                Appearance look = Sources.block(s.level, s.at(k[0], k[1], 5)), same = Sources.block(s.level, s.at(k[3], k[4], 5));
                t.check(look.parts().size() == k[2] && look.equals(same), look.formKey() + " whole from either half: " + look.parts());
            }
            FormShape fb = FormShape.of(Sources.block(s.level, s.at(3, 0, 5)));
            t.near(fb.bounds.getXsize(), 2, 1e-6, "bed is two long"); t.near(fb.free.width(), 1.98, 1e-5, "bed body");
            Appearance turned = new Appearance(Appearance.Kind.BLOCK, FormShape.turned(Sources.block(s.level, s.at(4, 0, 5)).parts(), 1), java.util.Optional.empty(), new net.minecraft.nbt.CompoundTag());
            t.check(turned.anchor().getValue(BedBlock.FACING) == Direction.NORTH && turned.parts().get(1).offset().equals(new BlockPos(0, 0, -1)), "bed turns with its head");
            // Eligible and ineligible states.
            for (Block b : new Block[]{Blocks.STONE_BUTTON, Blocks.POTTED_POPPY, Blocks.OAK_STAIRS, Blocks.OAK_FENCE, Blocks.TRIPWIRE, Blocks.WHITE_CARPET, Blocks.OAK_SIGN, Blocks.SKELETON_SKULL, Blocks.DECORATED_POT, Blocks.POPPY, Blocks.SHULKER_BOX, Blocks.WHITE_BANNER})
                t.check(Sources.eligible(b.defaultBlockState()), b + " may be copied");
            for (Block b : new Block[]{Blocks.WATER, Blocks.LAVA, Blocks.AIR, Blocks.BARRIER, Blocks.LIGHT, Blocks.MOVING_PISTON, Blocks.END_PORTAL}) t.check(!Sources.eligible(b.defaultBlockState()), b + " may not");
            // Contents stay behind.
            s.set(1, 0, 8, Blocks.BARREL); ((net.minecraft.world.level.block.entity.BarrelBlockEntity) s.level.getBlockEntity(s.at(1, 0, 8))).setItem(0, new ItemStack(Items.DIAMOND));
            t.check(Sources.block(s.level, s.at(1, 0, 8)).parts().getFirst().visual().isEmpty(), "no contents");
        });
        // Every state must survive the network unchanged.
        t.run(() -> {
            BlockState fence = Blocks.OAK_FENCE.defaultBlockState().setValue(FenceBlock.NORTH, true).setValue(FenceBlock.EAST, true).setValue(FenceBlock.WATERLOGGED, true);
            s.set(2, 0, 0, fence);
            s.copy(a, 2, 0, 0, s.v(2.5, 0.5, 0.5));
            t.check(p.appearance.anchor() == fence, "connections, facing and waterlogging kept: " + p.appearance);
            var buf = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), s.level.registryAccess());
            Appearance.CODEC.encode(buf, p.appearance);
            t.check(Appearance.CODEC.decode(buf).equals(p.appearance), "round trip");
            Mob sheep = (Mob) EntityType.SHEEP.create(s.level);
            ((net.minecraft.world.entity.animal.Sheep) sheep).setSheared(true); ((net.minecraft.world.entity.animal.Sheep) sheep).setColor(net.minecraft.world.item.DyeColor.PINK); sheep.setBaby(true); sheep.setCustomName(net.minecraft.network.chat.Component.literal("Dolly"));
            var look = Sources.mob(sheep).visual();
            t.check(look.getBoolean("Sheared") && look.getInt("Age") < 0 && !look.contains("Color") && !look.contains("CustomName") && look.getFloat("H") < 1, "sheep looks: " + look);
        });
    }

    /** Acceptance 10. */
    private static void timing(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda");
        Person p = t.get(() -> { Person x = s.join(a, Role.HIDER, 0.5, 0, 0.5); s.wear(x, Blocks.FURNACE.defaultBlockState()); return x; });
        Vec3 floor = s.v(0.5, 0, 2.6);
        t.ticks(3);
        s.hold(a, floor, 35);
        t.check(t.get(() -> p.lock.isEmpty()), "no early lock");
        t.run(() -> { a.clearInbox(); s.act(a, FormNet.Op.HOLD, floor); });
        int[] at = {t.get(t.server::getTickCount), 0};
        Consumer<ServerTickEvent.Post> watch = e -> { if (at[1] == 0 && p.lock.isPresent()) at[1] = t.server.getTickCount(); };
        t.run(() -> NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, watch));
        t.until(60, "a lock", () -> at[1] != 0);
        t.run(() -> NeoForge.EVENT_BUS.unregister(watch));
        int n = at[1] - at[0];
        t.check(n >= 39 && n <= 42, "locks after 40 ticks, not " + n);
        t.run(() -> {
            t.check(a.received(FormNet.Progress.class).stream().mapToInt(FormNet.Progress::ticks).max().orElse(0) == 39, "progress told " + a.received(FormNet.Progress.class));
            s.settle(a);
            t.check(p.lock.get().equals(new Lock(s.at(0, 0, 2), Direction.DOWN, 0)), "aimed cell: " + p.lock);
            t.check(a.player.position().equals(s.v(0.5, 0, 2.5)), "exactly on the grid: " + a.player.position());
            t.check(p.appearance.anchor().getValue(FurnaceBlock.FACING) == Direction.NORTH && p.appearance.turns() == 0, "orientation kept");
            // Looking around and late movement packets change nothing.
            a.player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.PosRot(s.ox + 1.5, Y, 1.5, 133, 20, true));
            t.near(a.player.getYRot(), 133, 1e-3, "looks around"); t.check(a.player.position().equals(s.v(0.5, 0, 2.5)), "body stays");
            t.check(Services.forms.yaw(a.player, s.game.view(a.player), 1) == 0, "body does not turn");
            s.act(a, FormNet.Op.RIGHT, Vec3.ZERO);
            t.check(p.appearance.anchor().getValue(FurnaceBlock.FACING) == Direction.EAST && p.appearance.turns() == 1 && p.lock.isPresent(), "D: one quarter clockwise");
        });
        t.ticks(2);
        t.run(() -> { s.act(a, FormNet.Op.LEFT, Vec3.ZERO); t.check(p.appearance.anchor().getValue(FurnaceBlock.FACING) == Direction.NORTH && p.appearance.turns() == 0, "A: back"); });
        t.ticks(10);
        t.run(() -> {
            t.check(p.lock.isPresent() && a.player.position().equals(s.v(0.5, 0, 2.5)), "stays locked without Shift");
            a.clearInbox();
            a.send(new FormNet.Act(7, FormNet.Op.UNLOCK, Vec3.ZERO, 133));
            t.check(p.lock.isEmpty() && a.player.position().equals(s.v(0.5, 0, 2.5)), "unlocked in place");
            t.near(p.appearance.baseYaw(), 133, 1e-3, "nothing jumps"); t.near(Services.forms.yaw(a.player, s.game.view(a.player), 1), 0, 1e-3, "drawn as it stood");
            t.check(a.received(ClientboundPlayerPositionPacket.class).isEmpty(), "own unlock needs no teleport");
        });
        // Turning by a quarter before locking bakes it into the state, also for blocks without a facing.
        t.run(() -> { s.wear(p, Blocks.OAK_PLANKS.defaultBlockState()); a.player.setYRot(80); a.player.setYHeadRot(80); });
        t.ticks(2);
        s.lock(a, p, s.v(2.6, 0, 2.5));
        t.check(t.get(() -> p.appearance.turns()) == 1, "planks remember their turn");
        // Invalidation: the cell fills up midway.
        t.run(() -> { a.send(new FormNet.Act(7, FormNet.Op.UNLOCK, Vec3.ZERO, 0)); s.act(a, FormNet.Op.HOLD, s.v(4.5, 0, 2.5)); });
        t.ticks(30);
        t.run(() -> s.set(4, 0, 2, Blocks.STONE)); t.ticks(3); t.run(() -> s.set(4, 0, 2, Blocks.AIR));
        t.ticks(20);
        t.check(t.get(() -> p.lock.isEmpty()), "progress started over");
        t.run(() -> { s.act(a, FormNet.Op.LET_GO, Vec3.ZERO); s.game.paused = true; s.act(a, FormNet.Op.HOLD, s.v(4.5, 0, 2.5)); }); t.ticks(45);
        t.check(t.get(() -> p.lock.isEmpty()), "nothing locks in a pause"); t.run(() -> s.game.paused = false);
    }

    /** Buttons, lanterns, ceilings, walls, turning a wall button. */
    private static void attachments(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda");
        Person p = t.get(() -> {
            for (int x = -1; x <= 3; x++) { s.set(x, 1, 3, Blocks.STONE); s.set(x, 0, 3, Blocks.STONE); s.set(x, 2, 2, Blocks.STONE); }
            Person q = s.join(a, Role.HIDER, 0.5, 0, 0.5);
            s.wear(q, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.NORTH)); return q;
        });
        t.ticks(3);
        Lock l = s.lock(a, p, s.v(0.5, 1.5, 3));
        t.check(l.equals(new Lock(s.at(0, 1, 2), Direction.SOUTH, 0)), "button on the wall: " + l);
        t.run(() -> {
            FormService.Hit h = s.shot(s.v(0.5, 1.5, 0), s.v(0.5, 1.5, 3));
            t.check(h != null, "button can be hit"); t.near(h.point().z, 3 - 0.125, 1e-6, "flush on the wall");
            s.act(a, FormNet.Op.RIGHT, Vec3.ZERO);
            t.check(p.appearance.anchor().getValue(ButtonBlock.FACING) == Direction.NORTH && reasons(a, Reason.CANNOT_TURN) == 1, "no wall there to turn to");
        });
        t.run(() -> s.set(0, 0, 2, Blocks.AIR));
        t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 0, 0); s.settle(a); });
        t.ticks(3);
        s.hold(a, s.v(0.5, 0, 1.5), 45);
        t.check(t.get(() -> p.lock.isEmpty()), "a wall button does not lie on the floor");
        t.run(() -> s.wear(p, Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true)));
        s.hold(a, s.v(0.5, 0, 1.5), 45);
        t.check(t.get(() -> p.lock.isEmpty()), "a hanging lantern does not stand");
        l = s.lock(a, p, s.v(1.5, 2, 2.5));
        t.check(l.equals(new Lock(s.at(1, 1, 2), Direction.UP, 0)), "lantern hangs: " + l);
        t.ticks(10);
        t.check(t.get(() -> a.player.getY() == Y + 1), "no gravity");
        t.run(() -> s.set(1, 2, 2, Blocks.AIR));
        t.ticks(25);
        t.check(t.get(() -> p.lock.isEmpty() && Math.abs(a.player.getY() - Y) < 1e-6), "falls when the ceiling goes");
        // Cube on a wall and under a ceiling, floor button turning about its axis, door against a ceiling.
        t.run(() -> { s.wear(p, Blocks.GLASS.defaultBlockState()); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 0, 0); s.settle(a); });
        t.ticks(2);
        l = s.lock(a, p, s.v(2.5, 2, 2.5)); t.check(l.cell().equals(s.at(2, 1, 2)) && l.support() == Direction.UP, "cube under the ceiling");
        t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); s.wear(p, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.FLOOR).setValue(ButtonBlock.FACING, Direction.NORTH)); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 0, 0); s.settle(a); });
        t.ticks(2);
        s.lock(a, p, s.v(0.5, 0, 1.5));
        t.run(() -> { s.act(a, FormNet.Op.LEFT, Vec3.ZERO); t.check(p.appearance.anchor().getValue(ButtonBlock.FACING) == Direction.WEST, "floor button turns"); });
        // Mobs and humanoids: cell centre, quarter turns, on whatever the floor is.
        t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); s.set(0, 0, 1, Blocks.SMOOTH_STONE_SLAB); p.appearance = Appearance.HUMANOID; Bodies.refresh(a.player); a.player.connection.teleport(s.ox + 0.2, Y, 0.1, 100, 0); s.settle(a); });
        t.ticks(2);
        l = s.lock(a, p, s.v(0.4, 0.5, 1.4));
        Lock hl = l;
        t.run(() -> { t.check(hl.turns() == 1 && a.player.position().equals(s.v(0.5, 0.5, 1.5)), "humanoid on a slab: " + hl + a.player.position()); s.act(a, FormNet.Op.RIGHT, Vec3.ZERO); t.check(p.lock.get().turns() == 2, "humanoid turns"); });
        t.ticks(6); t.check(t.get(() -> p.lock.isPresent()), "stays");
    }

    /** Acceptance 11. */
    private static void stacking(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda"), b = t.bot("FormBen"), c = t.bot("FormCat");
        Person pa = t.get(() -> { Person x = s.join(a, Role.HIDER, 0.5, 0, 0.5); s.wear(x, Blocks.OAK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.EAST)); return x; });
        Person pb = t.get(() -> { Person x = s.join(b, Role.HIDER, 3.5, 0, 0.5); s.wear(x, Blocks.STONE.defaultBlockState()); return x; });
        Person pc = t.get(() -> s.join(c, Role.SEEKER, 0.5, 0, 6.5));
        t.ticks(3);
        s.lock(a, pa, s.v(1.6, 0, 2.5));
        t.run(() -> { t.near(c.player.getBbHeight(), 2.7, 1e-4, "seeker size"); c.player.connection.teleport(s.ox - 0.5, Y, 2.5, 0, 0); s.settle(c); c.walk = new Vec3(0.1, 0, 0); });
        t.until(40, "climbed the disguised stairs", () -> c.player.getX() > s.ox + 1.6);
        t.run(() -> { c.walk = Vec3.ZERO; });
        t.ticks(5);
        t.near(t.get(() -> c.player.getY()), Y + 1, 1e-6, "stands on the upper step");
        t.check(t.get(() -> a.player.position().equals(s.v(1.5, 0, 2.5))), "nobody pushed the stairs");
        // a real client steps up by itself and reports it; the server must not put it back
        t.run(() -> {
            c.player.connection.teleport(s.ox + 0.5, Y, 2.5, 0, 0); s.settle(c); c.physics = false;
            for (double[] p : new double[][]{{0.7, 0.5}, {0.95, 0.5}, {1.2, 1}, {1.5, 1}}) { c.player.connection.handleMovePlayer(new net.minecraft.network.protocol.game.ServerboundMovePlayerPacket.Pos(s.ox + p[0], Y + p[1], 2.5, true)); t.near(c.player.getY(), Y + p[1], 1e-6, "step reported at " + p[0]); t.near(c.player.getX(), s.ox + p[0], 1e-6, "place reported"); }
            c.physics = true;
        });
        s.hold(b, s.v(2, 0.9, 2.5), 45);
        t.run(() -> { c.player.connection.teleport(s.ox - 5, Y, 6.5, 0, 0); s.settle(c); });
        // b on top of a, then a's neighbour cell stays free, then the support goes.
        t.run(() -> { if (pb.lock.isPresent()) s.act(b, FormNet.Op.UNLOCK, Vec3.ZERO); b.player.connection.teleport(s.ox + 3.5, Y + 2, 0.5, 0, 0); s.settle(b); b.physics = false; b.player.setNoGravity(true); b.player.setDeltaMovement(Vec3.ZERO); });
        Lock l = s.lock(b, pb, s.v(1.75, 1, 2.5));
        t.check(l.equals(new Lock(s.at(1, 1, 2), Direction.DOWN, 0)), "stacked: " + l);
        t.run(() -> { b.physics = true; b.player.setNoGravity(false); });
        t.ticks(12);
        t.check(t.get(() -> pb.lock.isPresent() && b.player.getY() == Y + 1), "a stack of two holds");
        t.run(() -> { s.act(a, FormNet.Op.RIGHT, Vec3.ZERO); t.check(pa.appearance.anchor().getValue(StairBlock.FACING) == Direction.SOUTH && pb.lock.isPresent(), "the lower one turns under the upper one"); });
        t.run(() -> { a.send(new FormNet.Act(7, FormNet.Op.UNLOCK, Vec3.ZERO, 0)); t.check(pb.lock.isEmpty(), "the upper one lets go in the same moment"); });
        t.run(() -> { a.player.connection.teleport(s.ox - 5, Y, 0.5, 0, 0); s.settle(a); s.settle(b); });
        t.until(40, "falls to the ground", () -> Math.abs(b.player.getY() - Y) < 1e-6);
        t.check(t.get(() -> s.level.noCollision(b.player)), "in free space");
        // Eliminating a support releases as well.
        s.lock(b, pb, s.v(3.5, 0, 2.5));
        t.run(() -> { a.player.connection.teleport(s.ox + 3.5, Y + 2, 0.5, 0, 0); s.settle(a); a.physics = false; a.player.setNoGravity(true); a.player.setDeltaMovement(Vec3.ZERO); s.wear(pa, Blocks.FURNACE.defaultBlockState()); });
        s.lock(a, pa, s.v(3.5, 1, 2.5));
        t.run(() -> { a.physics = true; a.player.setNoGravity(false); pb.alive = false; Services.forms.unlock(pb); b.player.connection.teleport(s.ox - 6, Y, 0.5, 0, 0); });
        t.ticks(20);
        t.check(t.get(() -> pa.lock.isEmpty() && Math.abs(a.player.getY() - Y) < 1e-6), "eliminated support releases");
        t.check(t.get(() -> s.level.noCollision(null, new net.minecraft.world.phys.AABB(s.at(3, 0, 2)).deflate(0.1))), "no stale barrier");
        t.check(pc.alive, "seeker untouched");
    }

    /** From the floor onto things one jump high, whose top only the camera sees. */
    private static void hop(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        Person pa = t.get(() -> { Person x = s.join(a, Role.HIDER, 0.5, 0, 2.5); s.wear(x, Blocks.FURNACE.defaultBlockState()); return x; });
        Person pb = t.get(() -> { s.set(0, 0, 4, Blocks.STONE); Person x = s.join(b, Role.HIDER, 2.5, 0, 2.5); s.wear(x, Blocks.STONE.defaultBlockState()); return x; });
        t.ticks(3);
        Vec3 top = s.v(0.5, 1, 4.4);
        s.hold(a, top, 35); t.check(t.get(() -> pa.lock.isEmpty()), "still 40 ticks");
        Lock l = s.lock(a, pa, top);
        t.check(l.equals(new Lock(s.at(0, 1, 4), Direction.DOWN, 0)) && t.get(() -> a.player.position().equals(s.v(0.5, 1, 4.5))), "on the real block: " + l);
        // A second hider from the floor: beside, then on top of a disguise that stands on the floor.
        t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 0, 0); s.settle(a); });
        t.ticks(3); s.lock(a, pa, s.v(0.5, 0, 2.5));
        l = s.lock(b, pb, s.v(0.6, 1, 2.5));
        t.check(l.equals(new Lock(s.at(0, 1, 2), Direction.DOWN, 0)), "on the disguise: " + l);
        t.ticks(10); t.check(t.get(() -> pa.lock.isPresent() && pb.lock.isPresent()), "both hold");
        t.run(() -> { s.act(b, FormNet.Op.UNLOCK, Vec3.ZERO); b.player.connection.teleport(s.ox + 2.5, Y, 4.5, 0, 0); s.settle(b); });
        t.ticks(3);
        t.run(() -> {
            Vec3 aim = s.v(0.6, 1, 4.5);
            java.util.function.Supplier<com.paintedprophunt.form.Placement.Result> spot = () -> new com.paintedprophunt.form.Placement(s.level, b.player).aim(pb.appearance, b.player.getEyePosition(), aim, 4.5, 0);
            t.check(spot.get().ok() && spot.get().lock().cell().equals(s.at(0, 1, 4)), "free way");
            s.set(2, 1, 4, Blocks.STONE); t.check(!spot.get().ok(), "no headroom"); s.set(2, 1, 4, Blocks.AIR);
            s.set(1, 1, 4, Blocks.STONE); t.check(!spot.get().ok(), "wall in between"); s.set(1, 1, 4, Blocks.AIR);
            s.set(0, 1, 4, Blocks.STONE); t.check(!spot.get().ok() || !spot.get().lock().cell().equals(s.at(0, 1, 4)), "cell taken"); s.set(0, 1, 4, Blocks.AIR);
            t.check(spot.get().ok(), "free again");
            var side = new com.paintedprophunt.form.Placement(s.level, b.player).aim(pb.appearance, b.player.getEyePosition(), s.v(1, 0.7, 4.5), 4.5, 0);
            t.check(side.ok() == false || side.lock().support() == Direction.WEST, "the side face still means beside it");
            s.set(0, 1, 4, Blocks.STONE);
            Vec3 high = s.v(0.6, 2, 4.5);
            var r = new com.paintedprophunt.form.Placement(s.level, b.player).aim(pb.appearance, b.player.getEyePosition(), high, 4.5, 0);
            t.check(!r.ok() || r.lock().cell().getY() < Y + 2, "two blocks are too high");
            s.set(-2, 0, 4, Blocks.STONE); s.set(0, 1, 4, Blocks.AIR);
            var far = new com.paintedprophunt.form.Placement(s.level, b.player).aim(pb.appearance, b.player.getEyePosition(), s.v(-1.9, 1, 4.5), 3, 0);
            t.check(!far.ok(), "no extra reach");
        });
    }

    /** Acceptance 12. */
    private static void fit(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda");
        Person p = t.get(() -> {
            for (int x = -2; x <= 3; x++) for (int z = -2; z <= 3; z++) s.set(x, 1, z, Blocks.STONE);
            s.set(1, 0, 0, Blocks.OAK_DOOR); s.set(1, 1, 0, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER));
            Person q = s.join(a, Role.HIDER, 0.5, 0, 0.5); s.wear(q, Blocks.STONE_SLAB.defaultBlockState()); return q;
        });
        t.ticks(3);
        s.lock(a, p, s.v(0.5, 0, 1.6));
        t.run(() -> {
            Appearance before = p.appearance; Lock lock = p.lock.get(); Vec3 at = a.player.position();
            s.copy(a, 1, 0, 0, s.v(1.5, 0.5, 0.9));
            t.check(p.appearance == before && lock.equals(p.lock.orElse(null)) && a.player.position().equals(at), "door refused, all as before");
            t.check(reasons(a, Reason.NO_ROOM) == 1, "with a reason: " + a.received(FormNet.Refused.class));
        });
        // A bed that would turn into a wall stays.
        t.run(() -> {
            s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO);
            BlockState bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
            s.set(-1, 0, 5, bed); s.set(-1, 0, 6, bed.setValue(BedBlock.PART, BedPart.HEAD));
            p.appearance = Sources.block(s.level, s.at(-1, 0, 5));
            a.player.connection.teleport(s.ox + 5, Y, 6, 0, 0); s.settle(a); Bodies.refresh(a.player);
            s.set(3, 0, 7, Blocks.STONE);
        });
        t.ticks(3);
        s.lock(a, p, s.v(4.5, 0, 7.5));
        t.run(() -> {
            Appearance before = p.appearance; Vec3 at = a.player.position(); Lock lock = p.lock.get();
            t.check(before.parts().get(1).offset().equals(new BlockPos(0, 0, 1)), "bed as aimed");
            s.act(a, FormNet.Op.RIGHT, Vec3.ZERO);
            t.check(p.appearance == before && lock.equals(p.lock.orElse(null)) && a.player.position().equals(at), "turn into the block refused");
            t.check(reasons(a, Reason.CANNOT_TURN) == 1, "with a reason");
        });
        t.ticks(3);
        t.run(() -> { s.set(3, 0, 7, Blocks.AIR); s.act(a, FormNet.Op.RIGHT, Vec3.ZERO); t.check(p.appearance.parts().get(1).offset().equals(new BlockPos(-1, 0, 0)), "turns once there is room"); });
        // Small form beside a wall becoming a cube steps aside instead of being refused.
        t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); s.set(8, 0, 7, Blocks.STONE); p.appearance = Appearance.HUMANOID; Bodies.refresh(a.player); a.player.connection.teleport(s.ox + 7.8, Y, 7.5, 0, 0); s.settle(a); });
        t.ticks(4);
        t.run(() -> { s.copy(a, 8, 0, 7, s.v(8, 0.5, 7.5)); t.check(p.appearance.formKey().equals("block/minecraft:stone") && s.level.noCollision(a.player), "cube flush beside its source"); t.near(a.player.getX(), s.ox + 7.51, 0.002, "moved just enough"); });
    }

    /** Acceptance 13. */
    private static void hits(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        Person p = t.get(() -> { s.set(0, 0, 3, Blocks.STONE); s.set(0, 1, 3, Blocks.STONE); s.join(b, Role.SEEKER, 0.5, 0, -4.5); Person x = s.join(a, Role.HIDER, 0.5, 0, 0.5); s.wear(x, Blocks.STONE_BUTTON.defaultBlockState().setValue(ButtonBlock.FACE, AttachFace.WALL).setValue(ButtonBlock.FACING, Direction.NORTH)); return x; });
        t.ticks(3);
        s.lock(a, p, s.v(0.5, 1.5, 3));
        t.run(() -> {
            double z0 = -3, z1 = 2.99;
            t.check(s.shot(s.v(0.5, 1.5, z0), s.v(0.5, 1.5, z1)) != null, "centre");
            t.check(s.shot(s.v(0.32, 1.38, z0), s.v(0.32, 1.38, z1)) != null, "just inside the corner");
            t.check(s.shot(s.v(0.30, 1.5, z0), s.v(0.30, 1.5, z1)) == null, "a hair beside");
            t.check(s.shot(s.v(0.5, 1.64, z0), s.v(0.5, 1.64, z1)) == null, "a hair above");
            t.check(s.shot(s.v(0.5, 1.1, z0), s.v(0.5, 1.1, z1)) == null, "no hidden player below");
            t.check(Services.forms.trace(s.level, s.v(0.5, 1.5, z0), s.v(0.5, 1.5, z1), v -> v.livingSeeker()) == null, "filter respected");
        });
        t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); s.wear(p, Blocks.POPPY.defaultBlockState()); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 0, 0); s.settle(a); });
        t.ticks(3);
        s.lock(a, p, s.v(2.5, 0, 1.5));
        t.run(() -> {
            BlockPos cell = s.at(2, 0, 1);
            Vec3 o = Blocks.POPPY.defaultBlockState().getOffset(s.level, cell);
            t.check(o.horizontalDistance() > 0.01, "the test cell has an offset");
            var real = Blocks.POPPY.defaultBlockState().getShape(s.level, cell).bounds().move(cell);
            for (double[] k : new double[][]{{real.minX + 0.01, 1}, {real.maxX - 0.01, 1}, {real.minX - 0.01, 0}, {real.maxX + 0.01, 0}})
                t.check((s.shot(new Vec3(k[0], Y + 0.3, -2), new Vec3(k[0], Y + 0.3, 5)) != null) == (k[1] == 1), "flower edge at " + (k[0] - s.ox) + " offset " + o);
            t.check(s.level.noCollision(b.player, new net.minecraft.world.phys.AABB(cell)), "a flower is not solid");
        });
        // A moving form is tested where it is seen: turned, without the plant offset.
        t.run(() -> { s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); p.appearance = Appearance.block(Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, Direction.NORTH)).withTurn(Appearance.block(Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, Direction.NORTH)).parts(), 0, 0); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 45, 0); a.player.setYHeadRot(45); s.settle(a); Bodies.refresh(a.player); });
        t.ticks(3);
        t.run(() -> {
            double q = 0.4 * Math.sqrt(0.5);
            Vec3 c = a.player.position();
            // Copied across x at yaw 0; at 45 degrees it lies along (1, 1).
            t.check(s.shot(c.add(q, 3, q), c.add(q, 0.1, q)) != null && s.shot(c.add(-q, 3, -q), c.add(-q, 0.1, -q)) != null, "along the turned plate");
            t.check(s.shot(c.add(q, 3, -q), c.add(q, 0.1, -q)) == null, "not across it");
        });
    }

    private static void humanoid(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        Person p = t.get(() -> s.join(a, Role.HIDER, 0.5, 0, 0.5)), q = t.get(() -> s.join(b, Role.SEEKER, 5.5, 0, 0.5));
        t.ticks(5);
        t.run(() -> { a.player.yBodyRot = 0; b.player.yBodyRot = 0; });
        t.run(() -> {
            t.check(s.shot(s.v(0.5, 0.85, -3), s.v(0.5, 0.85, 3)) != null, "head");
            t.check(s.shot(s.v(0.72, 0.85, -3), s.v(0.72, 0.85, 3)) == null, "beside the head, above the arm");
            t.check(s.shot(s.v(0.72, 0.5, -3), s.v(0.72, 0.5, 3)) != null, "arm");
            t.check(s.shot(s.v(0.72, 0.2, -3), s.v(0.72, 0.2, 3)) == null, "below the arm");
            t.near(Services.forms.height(s.game.view(a.player)), 0.9, 1e-4, "height");
            q.prone = true; Bodies.refresh(b.player);
            t.near(b.player.getBbHeight(), 0.9, 1e-4, "prone height"); t.near(b.player.getEyeHeight(), 0.6, 1e-4, "prone eyes");
            t.check(Services.forms.trace(s.level, s.v(5.5, 5, 0.5), s.v(5.5, -0.1, 0.5), v -> v.livingSeeker()) != null, "the head is where the seeker is"); t.check(Services.forms.trace(s.level, s.v(5.5, 5, 1.6), s.v(5.5, -0.1, 1.6), v -> v.livingSeeker()) == null, "nothing of it in front");
            t.check(Services.forms.trace(s.level, s.v(5.5, 1.5, -3), s.v(5.5, 1.5, 3), v -> v.livingSeeker()) == null, "nothing upright");
            q.prone = false; Bodies.refresh(b.player); t.near(b.player.getBbHeight(), 2.7, 1e-4, "stands");
            t.check(!a.player.isPushable() && !b.player.isPushable(), "no pushing");
            a.player.setShiftKeyDown(true);
        });
        t.ticks(3);
        t.run(() -> { t.check(a.player.getPose() == net.minecraft.world.entity.Pose.STANDING && Math.abs(a.player.getBbHeight() - 0.9) < 1e-4, "no sneaking pose"); a.player.setShiftKeyDown(false); });
        Mob pig = t.get(() -> { Mob m = EntityType.PIG.create(s.level); m.setNoAi(true); m.moveTo(s.v(2, 0, 0.5)); s.level.addFreshEntity(m); return m; });
        t.until(400, "pig in a loaded chunk", () -> s.level.getEntity(pig.getId()) == pig && s.level.isPositionEntityTicking(pig.blockPosition()));
        t.run(() -> { s.copyMob(a, pig); t.check(p.appearance.kind() == Appearance.Kind.ENTITY, "pig: " + a.last(FormNet.Refused.class) + " from " + a.player.position() + " eye " + a.player.getEyeHeight() + ", pig at " + pig.position() + " " + pig.isAlive() + " " + Sources.copyable(pig) + ", range " + a.player.entityInteractionRange()); pig.discard(); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 0, 0); s.settle(a); });
        t.ticks(2);
        t.run(() -> t.check(s.shot(s.v(0.9, 0.8, -3), s.v(0.9, 0.8, 3)) != null && s.shot(s.v(0.97, 0.8, -3), s.v(0.97, 0.8, 3)) == null, "mob hitbox"));
    }

    /** Server and client sizes agree, so honest movement packets are never sent back. */
    private static void moving(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        Person p = t.get(() -> { for (int x = 2; x <= 6; x++) { s.set(x, 0, 1, Blocks.STONE); s.set(x, 0, -1, Blocks.STONE); s.set(x, 1, 0, Blocks.STONE); } Person q = s.join(a, Role.HIDER, 0.5, 0, 0.5); s.wear(q, Blocks.FURNACE.defaultBlockState()); return q; });
        t.run(() -> { a.physics = false; a.player.setNoGravity(true); a.player.setDeltaMovement(Vec3.ZERO); a.clearInbox(); });
        for (int i = 1; i <= 40; i++) { int k = i; t.run(() -> a.player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(s.ox + 0.5 + k * 0.2, Y, 0.5, true))); t.ticks(1); }
        t.check(t.get(() -> a.received(ClientboundPlayerPositionPacket.class).isEmpty()), "a cube slides through a one block tunnel");
        t.near(t.get(() -> a.player.getX()), s.ox + 8.5, 1e-6, "arrived");
        // Over the head of a locked disguise, on packets alone, without a flying kick.
        Person q = t.get(() -> { a.player.connection.teleport(s.ox + 0.5, Y, 5.5, 0, 0); s.settle(a); Person x = s.join(b, Role.SEEKER, 0.5, 0, 9.5); return x; });
        s.lock(a, p, s.v(2.5, 0, 5.5));
        t.run(() -> { b.physics = false; b.player.setNoGravity(true); b.player.setDeltaMovement(Vec3.ZERO); b.player.connection.teleport(s.ox + 1.5, Y + 1, 5.5, 0, 0); s.settle(b); b.clearInbox(); });
        for (int i = 1; i <= 10; i++) { int k = i; t.run(() -> b.player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(s.ox + 1.5 + k * 0.1, Y + 1, 5.5, true))); t.ticks(1); }
        for (int i = 0; i < 6; i++) { t.ticks(20); t.run(() -> b.player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(s.ox + 2.5, Y + 1, 5.5, true))); }
        t.run(() -> {
            t.check(b.received(ClientboundPlayerPositionPacket.class).isEmpty() && !b.player.hasDisconnected(), "stands on a disguise");
            b.player.connection.handleMovePlayer(new ServerboundMovePlayerPacket.Pos(s.ox + 2.5, Y + 0.2, 5.5, true));
            t.check(b.player.getY() > Y + 0.99, "and cannot sink into it");
        });
        t.check(q.alive, "alive");
        // Cost of the collision hook with a full house.
        t.run(() -> {
            long n0 = System.nanoTime();
            for (int i = 0; i < 20000; i++) s.level.getEntityCollisions(b.player, b.player.getBoundingBox().expandTowards(0.2, -0.1, 0));
            long hit = System.nanoTime() - n0; n0 = System.nanoTime();
            for (int i = 0; i < 20000; i++) s.level.getEntityCollisions(b.player, b.player.getBoundingBox().move(0, 30, 0));
            t.log("collision query " + hit / 20000 + " ns beside a disguise, " + (System.nanoTime() - n0) / 20000 + " ns away from it");
        });
    }

    /** Acceptance 19, the body: a stand-in keeps the exact lock, is hit once, and gives the same state back. */
    private static void standIn(Stage s) throws Exception {
        TestCtx t = s.t;
        Bot a = t.bot("FormAda"), b = t.bot("FormBen");
        Person p = t.get(() -> { s.join(b, Role.SEEKER, 0.5, 0, 9.5); Person x = s.join(a, Role.HIDER, 0.5, 0, 0.5); s.wear(x, Blocks.LECTERN.defaultBlockState()); return x; });
        t.ticks(3);
        Lock l = s.lock(a, p, s.v(2.5, 0, 0.5));
        Appearance look = p.appearance;
        t.run(() -> { Entity e = EntityType.ARMOR_STAND.create(s.level); e.moveTo(a.player.position()); s.level.addFreshEntity(e); p.standIn = e; FormServer.INSTANCE.left(p); Bodies.refresh(a.player); a.player.connection.teleport(s.ox - 8, Y, 0.5, 0, 0); });
        t.ticks(10);
        t.run(() -> {
            t.check(p.lock.get().equals(l) && p.appearance == look && p.standIn.position().equals(s.v(2.5, 0, 0.5)), "same lock");
            FormService.Hit h = s.shot(s.v(2.5, 0.5, -3), s.v(2.5, 0.5, 5));
            t.check(h != null && h.body() == p.standIn, "the stand-in is hit");
            t.check(!s.level.noCollision(b.player, new net.minecraft.world.phys.AABB(s.at(2, 0, 0))), "still solid");
            t.check(s.shot(s.v(-7.5, 1, -3), s.v(-7.5, 1, 5)) == null && a.player.getBbHeight() > 1.7, "no second body");
            Entity e = p.standIn; p.standIn = null; e.discard();
            a.player.connection.teleport(e.getX(), e.getY(), e.getZ(), 0, 0); s.settle(a); FormServer.INSTANCE.sync(p);
        });
        t.ticks(10);
        t.check(t.get(() -> p.lock.isPresent() && p.appearance == look && s.shot(s.v(2.5, 0.5, -3), s.v(2.5, 0.5, 5)).body() == a.player), "resumed");
        t.run(() -> { s.set(2, -1, 0, Blocks.AIR); s.set(2, -2, 0, Blocks.AIR); });
        t.ticks(15);
        t.check(t.get(() -> p.lock.isEmpty() && a.player.getY() < Y), "falls through the hole");
    }

    /** A bed is two blocks long but its free body is two wide as well: in a narrow gap it cannot let go. One answer, and no work for whoever keeps asking. */
    private static void flood(Stage s) throws Exception {
        TestCtx t = s.t; Bot a = t.bot("FormAda");
        Person p = t.get(() -> s.join(a, Role.HIDER, 0.5, 0, 0.5)); t.ticks(3);
        t.run(() -> {
            BlockState foot = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH);
            p.appearance = new Appearance(Appearance.Kind.BLOCK, List.of(new Appearance.Part(BlockPos.ZERO, foot, new net.minecraft.nbt.CompoundTag()), new Appearance.Part(BlockPos.ZERO.south(), foot.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), new net.minecraft.nbt.CompoundTag())), java.util.Optional.empty(), new net.minecraft.nbt.CompoundTag());
            p.lock = java.util.Optional.of(new Lock(s.at(0, 0, 0), Direction.DOWN, 0)); a.player.connection.teleport(s.ox + 0.5, Y, 0.5, 0, 0); s.settle(a); Bodies.refresh(a.player);
            for (int z = -1; z <= 2; z++) for (int x = -1; x <= 1; x++) if (x != 0 || z == -1 || z == 2) s.set(x, 0, z, Blocks.STONE);
        });
        t.ticks(8); t.check(t.get(() -> p.lock.isPresent()), "the bed holds");
        t.run(() -> { a.clearInbox(); for (int i = 0; i < 500; i++) s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); t.check(p.lock.isPresent() && reasons(a, Reason.NO_ROOM) == 1, "refused once, not " + reasons(a, Reason.NO_ROOM) + " times"); });
        t.ticks(6);
        t.run(() -> { for (int z = -1; z <= 2; z++) for (int x = -1; x <= 1; x++) s.set(x, 0, z, Blocks.AIR); s.act(a, FormNet.Op.UNLOCK, Vec3.ZERO); t.check(p.lock.isEmpty(), "free as soon as there is room"); });
    }
}
