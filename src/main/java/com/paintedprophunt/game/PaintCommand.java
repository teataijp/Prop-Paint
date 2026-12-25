package com.paintedprophunt.game;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.ArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.paintedprophunt.PaintedPropHunt;
import com.paintedprophunt.api.MapService;
import com.paintedprophunt.api.Services;
import com.paintedprophunt.core.ElimMode;
import com.paintedprophunt.core.IdentMode;
import com.paintedprophunt.core.MatchSettings;
import com.paintedprophunt.core.Phase;
import com.paintedprophunt.core.Role;
import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Locale;
import java.util.function.BiFunction;

import static com.paintedprophunt.game.Engine.text;
import static net.minecraft.commands.Commands.argument;
import static net.minecraft.commands.Commands.literal;

/** /paint. Every action answers with one line; refusals say why. */
final class PaintCommand {
    private PaintCommand() {}

    private static final Engine E = Engine.INSTANCE;
    /** Null = done, silently or with its own message; otherwise the reason it was refused. */
    private interface Step { Component run(CommandContext<CommandSourceStack> c) throws CommandSyntaxException; }

    private enum Who { ANYONE, HOST, OPERATOR }

    static void register(CommandDispatcher<CommandSourceStack> d) {
        var time = literal("time");
        for (boolean add : new boolean[]{true, false})
            time.then(literal(add ? "add" : "set").then(argument("seconds", IntegerArgumentType.integer(1)).executes(run(Who.HOST, c -> time(c, add)))));
        var role = argument("player", EntityArgument.player());
        for (Role r : Role.values()) role.then(literal(name(r)).executes(run(Who.HOST, c -> {
            Person p = person(c);
            return p == null ? text("not_here") : answer(c, E.setRole(p, r), text("role.done", p.name, name(r)));
        })));
        var test = literal("test").executes(run(Who.HOST, c -> E.start(c.getSource().getPlayer(), true, Role.HIDER)));
        for (Role r : Role.values()) test.then(literal(name(r)).executes(run(Who.HOST, c -> E.start(c.getSource().getPlayer(), true, r))));

        d.register(literal("paint")
                .then(literal("start").executes(run(Who.HOST, c -> E.start(c.getSource().getPlayer(), false, Role.HIDER))))
                .then(literal("stop").executes(run(Who.HOST, c -> E.stop() ? done(c, text("stopped")) : text("not_running"))))
                .then(literal("pause").executes(run(Who.HOST, c -> !E.phase().playing() ? text("not_playing") : E.pause(true) ? done(c, text("paused")) : text("already_paused"))))
                .then(literal("resume").executes(run(Who.HOST, c -> !E.pause(false) ? text("not_paused") : done(c, E.paused() ? text("still_paused", E.pauseReason()) : text("resumed")))))
                .then(literal("skip").executes(run(Who.HOST, c -> E.phase() == Phase.LOBBY ? text("not_running") : E.paused() ? text("skip.paused") : E.match().skip() ? done(c, text("skipped", text("phase." + name(E.phase())))) : text("not_running"))))
                .then(literal("host").then(argument("player", EntityArgument.player()).executes(run(Who.HOST, c -> {
                    Person p = person(c);
                    if (p == null) return text("not_here");
                    if (p.id.equals(E.host())) return text("host.same", p.name);
                    E.setHost(p, true);
                    return null;
                }))))
                .then(literal("reload").executes(run(Who.HOST, c -> {
                    if (E.phase() != Phase.LOBBY || E.isLoading()) return text("lobby_only");
                    List<String> bad = new java.util.ArrayList<>(com.paintedprophunt.api.Config.reload());
                    bad.addAll(Services.maps.reload());
                    bad.addAll(com.paintedprophunt.taunt.TauntModule.reload());
                    E.reload();
                    E.change(E.settings());
                    if (bad.isEmpty()) return done(c, text("reloaded", Services.maps.catalogue().size()));
                    return text("reload_problems", String.join("\n", bad));
                })))
                .then(literal("role").then(role))
                .then(test)
                .then(literal("lobby").executes(run(Who.ANYONE, c -> {
                    if (E.open()) return !admin(c, Who.HOST) ? text("not_host") : E.stop() ? done(c, text("lobby_back")) : text("lobby_already");
                    if (!admin(c, Who.OPERATOR)) return text("not_operator");
                    Component no = E.open(c.getSource().getPlayer());
                    return no != null && E.opening() ? done(c, no) : answer(c, no, text("opened"));
                })))
                .then(literal("close").executes(run(Who.OPERATOR, c -> answer(c, E.close(), text("closed_now")))))
                .then(time)
                .then(literal("set").then(number("seekers", 1, 64, (s, v) -> with(s, v, null, null, null, null, null)))
                        .then(number("prepare", 5, MatchSettings.MAX_PREPARE, (s, v) -> with(s, null, v, null, null, null, null)))
                        .then(number("hunt", 10, MatchSettings.MAX_HUNT, (s, v) -> with(s, null, null, v, null, null, null)))
                        .then(number("ammo", 0, MatchSettings.MAX_AMMO, (s, v) -> with(s, null, null, null, v, null, null)))
                        .then(number("interval", 15, 600, (s, v) -> with(s, null, null, null, null, v, null)))
                        .then(number("radius", 4, 128, (s, v) -> with(s, null, null, null, null, null, v)))
                        .then(flag("taunts", (s, v) -> new MatchSettings(s.map(), s.seekers(), s.prepareSeconds(), s.huntSeconds(), s.ammo(), v, s.tauntInterval(), s.tauntRadius(), s.elimination(), s.ident(), s.copyPaste(), s.collaboration())))
                        .then(flag("copypaste", (s, v) -> new MatchSettings(s.map(), s.seekers(), s.prepareSeconds(), s.huntSeconds(), s.ammo(), s.forcedTaunts(), s.tauntInterval(), s.tauntRadius(), s.elimination(), s.ident(), v, s.collaboration())))
                        .then(flag("collaboration", (s, v) -> new MatchSettings(s.map(), s.seekers(), s.prepareSeconds(), s.huntSeconds(), s.ammo(), s.forcedTaunts(), s.tauntInterval(), s.tauntRadius(), s.elimination(), s.ident(), s.copyPaste(), v)))
                        .then(choice("elimination", ElimMode.values(), (s, v) -> new MatchSettings(s.map(), s.seekers(), s.prepareSeconds(), s.huntSeconds(), s.ammo(), s.forcedTaunts(), s.tauntInterval(), s.tauntRadius(), v, s.ident(), s.copyPaste(), s.collaboration())))
                        .then(choice("names", IdentMode.values(), (s, v) -> new MatchSettings(s.map(), s.seekers(), s.prepareSeconds(), s.huntSeconds(), s.ammo(), s.forcedTaunts(), s.tauntInterval(), s.tauntRadius(), s.elimination(), v, s.copyPaste(), s.collaboration())))
                        .then(literal("map").then(argument("id", StringArgumentType.greedyString())
                                .suggests((c, b) -> SharedSuggestionProvider.suggest(Services.maps.catalogue().stream().map(MapService.Info::id), b))
                                .executes(run(Who.HOST, c -> {
                                    String id = StringArgumentType.getString(c, "id");
                                    if (Services.maps.info(id) == null) return text("problem.map_missing", id);
                                    MatchSettings s = E.settings();
                                    return set(c, "map", id, new MatchSettings(id, s.seekers(), s.prepareSeconds(), s.huntSeconds(), s.ammo(), s.forcedTaunts(), s.tauntInterval(), s.tauntRadius(), s.elimination(), s.ident(), s.copyPaste(), s.collaboration()));
                                })))))
                .then(literal("join").executes(run(Who.ANYONE, c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    if (!E.open()) return text("closed");
                    if (E.person(p.getUUID()) != null) return text("joined_already");
                    E.store().out.remove(p.getUUID()); E.store().setDirty();
                    E.join(p);
                    return null;
                })))
                .then(literal("leave").executes(run(Who.ANYONE, c -> {
                    ServerPlayer p = c.getSource().getPlayerOrException();
                    Person me = E.person(p.getUUID());
                    if (me == null) return text("not_in");
                    if (E.preset()) return text("preset");
                    E.store().out.add(p.getUUID()); E.store().setDirty();
                    E.leave(me);
                    return done(c, text("left"));
                }))));
    }

    private static com.mojang.brigadier.Command<CommandSourceStack> run(Who who, Step step) {
        return c -> {
            Component no = !admin(c, who) ? text(who == Who.OPERATOR ? "not_operator" : "not_host") : step.run(c);
            if (no != null) { c.getSource().sendFailure(no); return 0; }
            if (who != Who.ANYONE) PaintedPropHunt.LOG.info("{} used /{}", c.getSource().getTextName(), c.getInput().startsWith("/") ? c.getInput().substring(1) : c.getInput());
            return 1;
        };
    }

    private static boolean admin(CommandContext<CommandSourceStack> c, Who who) {
        CommandSourceStack s = c.getSource();
        ServerPlayer p = s.getPlayer();
        return who == Who.ANYONE || s.hasPermission(2) || p != null && (who == Who.HOST ? E.admin(p) : E.operator(p));
    }

    private static Component done(CommandContext<CommandSourceStack> c, Component what) { c.getSource().sendSuccess(() -> what, false); return null; }
    private static Component answer(CommandContext<CommandSourceStack> c, Component no, Component yes) { return no != null ? no : done(c, yes); }
    private static Person person(CommandContext<CommandSourceStack> c) throws CommandSyntaxException { return E.person(EntityArgument.getPlayer(c, "player").getUUID()); }
    private static String name(Enum<?> e) { return e.name().toLowerCase(Locale.ROOT); }

    private static Component time(CommandContext<CommandSourceStack> c, boolean add) {
        Match m = E.match();
        return switch (m.time(IntegerArgumentType.getInteger(c, "seconds"), add)) {
            case NO_CLOCK -> text("time.none");
            case TOO_LONG -> text("time.long", m.limit());
            case TOO_SHORT -> text("time.short");
            case OK -> done(c, text("time.done", (m.remaining() + 19) / 20));
        };
    }

    private static Component set(CommandContext<CommandSourceStack> c, String what, Object value, MatchSettings s) { return answer(c, E.change(s), text("set.done", what, String.valueOf(value))); }

    /** Out-of-range numbers are refused with the limits instead of being clamped silently. */
    private static ArgumentBuilder<CommandSourceStack, ?> number(String key, int min, int max, BiFunction<MatchSettings, Integer, MatchSettings> f) {
        return literal(key).then(argument("value", IntegerArgumentType.integer()).executes(run(Who.HOST, c -> {
            int v = IntegerArgumentType.getInteger(c, "value");
            return v < min || v > max ? text("set.range", key, min, max) : set(c, key, v, f.apply(E.settings(), v));
        })));
    }

    private static ArgumentBuilder<CommandSourceStack, ?> flag(String key, BiFunction<MatchSettings, Boolean, MatchSettings> f) {
        return literal(key).then(argument("value", BoolArgumentType.bool()).executes(run(Who.HOST, c -> {
            boolean v = BoolArgumentType.getBool(c, "value");
            return set(c, key, v, f.apply(E.settings(), v));
        })));
    }

    private static <T extends Enum<T>> ArgumentBuilder<CommandSourceStack, ?> choice(String key, T[] values, BiFunction<MatchSettings, T, MatchSettings> f) {
        var l = literal(key);
        for (T v : values) l.then(literal(name(v)).executes(run(Who.HOST, c -> set(c, key, name(v), f.apply(E.settings(), v)))));
        return l;
    }

    private static MatchSettings with(MatchSettings s, Integer seekers, Integer prepare, Integer hunt, Integer ammo, Integer interval, Integer radius) {
        return new MatchSettings(s.map(), or(seekers, s.seekers()), or(prepare, s.prepareSeconds()), or(hunt, s.huntSeconds()), or(ammo, s.ammo()), s.forcedTaunts(), or(interval, s.tauntInterval()), or(radius, s.tauntRadius()),
                s.elimination(), s.ident(), s.copyPaste(), s.collaboration());
    }
    private static int or(Integer v, int old) { return v == null ? old : v; }
}
