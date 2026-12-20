package com.eygarxion.eygarsbosses.wither.rig;

import net.minecraft.world.entity.Entity;

import java.util.function.Function;

public final class AnimObserver {
    private AnimObserver() {}

    public record Layer(String anim, double tick, boolean blending) {}

    public record Observed(Layer move, Layer action) {}

    public static volatile Function<Entity, Observed> client;
}
