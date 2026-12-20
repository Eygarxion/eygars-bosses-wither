package com.eygarxion.eygarsbosses.wither;

import net.minecraft.world.entity.boss.wither.WitherBoss;

import java.util.function.Consumer;

/** Side bridge: client code installs its hooks here, so common code never loads client classes. */
public final class ClientHooks {
    private ClientHooks() {}

    /** per-tick client effects of a wither; null on a dedicated server */
    public static Consumer<WitherBoss> witherTick = null;
}
