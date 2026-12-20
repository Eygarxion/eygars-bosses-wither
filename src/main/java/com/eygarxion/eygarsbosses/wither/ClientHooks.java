package com.eygarxion.eygarsbosses.wither;

import net.minecraft.world.entity.boss.wither.WitherBoss;

import java.util.function.Consumer;

public final class ClientHooks {
    private ClientHooks() {}

    public static Consumer<WitherBoss> witherTick = null;
}
