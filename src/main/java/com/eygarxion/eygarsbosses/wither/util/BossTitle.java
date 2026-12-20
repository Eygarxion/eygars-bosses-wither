package com.eygarxion.eygarsbosses.wither.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerBossEvent;

/**
 * Boss-bar warning: "! Name !" with only the two exclamation marks red. The name component itself
 * is kept untouched (colour, language key, formatting). Setting the name on the existing bar
 * broadcasts to everyone on it, and players who join later receive the current name.
 */
public final class BossTitle {
    private BossTitle() {}

    public static Component warned(Component base) {
        MutableComponent c = Component.empty();
        c.append(Component.literal("! ").withStyle(ChatFormatting.RED));
        c.append(base);
        c.append(Component.literal(" !").withStyle(ChatFormatting.RED));
        return c;
    }

    public static void apply(ServerBossEvent bar, Component base, boolean warn) {
        if (bar == null || base == null) return;
        Component want = warn ? warned(base) : base;
        if (!want.equals(bar.getName())) bar.setName(want);
    }

    /** the boss name inside a (possibly warned) title */
    public static Component unwrap(Component c) {
        if (c.getContents() == net.minecraft.network.chat.contents.PlainTextContents.EMPTY && c.getSiblings().size() == 3)
            return c.getSiblings().get(1);
        return c;
    }
}
