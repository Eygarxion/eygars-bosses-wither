package com.eygarxion.eygarsbosses.wither;

import com.eygarxion.eygarsbosses.wither.boss.WitherAccess;
import com.eygarxion.eygarsbosses.wither.boss.WitherBrain;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Arrays;
import java.util.Comparator;

public final class WitherCommands {
    private WitherCommands() {}

    static final String ROOT = "eygarsbosses";

    public static void register(RegisterCommandsEvent e) {
        e.getDispatcher()
                .register(
                        Commands.literal(ROOT)
                                .requires(s -> s.hasPermission(2))
                                .then(
                                        Commands.literal("wither")
                                                .then(
                                                        Commands.literal("info")
                                                                .executes(WitherCommands::info))
                                                .then(
                                                        Commands.literal("action")
                                                                .then(
                                                                        Commands.argument(
                                                                                        "name",
                                                                                        StringArgumentType
                                                                                                .word())
                                                                                .suggests(
                                                                                        (c, b) ->
                                                                                                SharedSuggestionProvider
                                                                                                        .suggest(
                                                                                                                Arrays
                                                                                                                        .asList(
                                                                                                                                WitherData
                                                                                                                                        .ACTION_NAMES),
                                                                                                                b))
                                                                                .executes(
                                                                                        WitherCommands
                                                                                                ::action)))
                                                .then(
                                                        Commands.literal("heads")
                                                                .then(
                                                                        Commands.argument(
                                                                                        "n",
                                                                                        IntegerArgumentType
                                                                                                .integer(
                                                                                                        1,
                                                                                                        3))
                                                                                .executes(
                                                                                        WitherCommands
                                                                                                ::heads)))));
    }

    private static <T extends Entity> T nearest(
            CommandSourceStack src, Class<T> type, double range) {
        return src
                .getLevel()
                .getEntitiesOfClass(
                        type, new AABB(src.getPosition(), src.getPosition()).inflate(range))
                .stream()
                .min(Comparator.comparingDouble(d -> d.distanceToSqr(src.getPosition())))
                .orElse(null);
    }

    private static int index(String[] names, String name) {
        return Arrays.asList(names).indexOf(name);
    }

    private static Component msg(String key, Object... args) {
        return Component.translatable("commands." + EygarsWither.MODID + "." + key, args);
    }

    private static final double RANGE = 200;

    private static int info(CommandContext<CommandSourceStack> c) {
        WitherBoss w = nearest(c.getSource(), WitherBoss.class, RANGE);
        if (w == null) {
            c.getSource().sendFailure(msg("not_found", (int) RANGE));
            return 0;
        }
        WitherBrain b = ((WitherAccess) w).eygarsWither$brain();
        c.getSource()
                .sendSuccess(
                        () ->
                                msg(
                                        "info",
                                        WitherData.STATE_NAMES[b.state()],
                                        WitherData.ACTION_NAMES[b.action()],
                                        b.heads(),
                                        Math.round(w.getHealth()),
                                        Math.round(w.getMaxHealth()),
                                        b.target() == null ? "-" : b.target().getName()),
                        false);
        return 1;
    }

    private static int action(CommandContext<CommandSourceStack> c) {
        WitherBoss w = nearest(c.getSource(), WitherBoss.class, RANGE);
        if (w == null) {
            c.getSource().sendFailure(msg("not_found", (int) RANGE));
            return 0;
        }
        String name = StringArgumentType.getString(c, "name");
        int idx = index(WitherData.ACTION_NAMES, name);
        if (idx < 0) {
            c.getSource().sendFailure(msg("unknown", name));
            return 0;
        }
        ((WitherAccess) w).eygarsWither$brain().forceAction(idx);
        c.getSource().sendSuccess(() -> msg("action_set", name), true);
        return 1;
    }

    private static int heads(CommandContext<CommandSourceStack> c) {
        WitherBoss w = nearest(c.getSource(), WitherBoss.class, RANGE);
        if (w == null) {
            c.getSource().sendFailure(msg("not_found", (int) RANGE));
            return 0;
        }
        int n = IntegerArgumentType.getInteger(c, "n");
        ((WitherAccess) w).eygarsWither$brain().forceHeads(n);
        c.getSource().sendSuccess(() -> msg("heads_set", n), true);
        return 1;
    }
}
