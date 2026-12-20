package com.eygarxion.eygarsbosses.wither.rig;

import net.minecraft.world.entity.Entity;

import java.util.function.Function;

/**
 * Bridge to the client's GeckoLib controllers: which animation each layer plays and at what time, exactly as drawn.
 * The client's hitboxes follow this (so the crosshair and F3+B match the picture); the server, which has no model,
 * runs its own clock. Null on a dedicated server.
 */
public final class AnimObserver {
    private AnimObserver() {}

    /** one controller: animation name, its time in ticks, and whether GeckoLib is still blending into it */
    public record Layer(String anim, double tick, boolean blending) {}

    public record Observed(Layer move, Layer action) {}

    public static volatile Function<Entity, Observed> client;
}
