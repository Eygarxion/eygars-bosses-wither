package com.eygarxion.eygarsbosses.wither.util;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.server.level.ServerBossEvent;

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

    public static Component unwrap(Component c) {
        if (c.getContents() == PlainTextContents.EMPTY && c.getSiblings().size() == 3)
            return c.getSiblings().get(1);
        return c;
    }
}
