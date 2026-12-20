package com.eygarxion.eygarsbosses.wither.client;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationController;

public class ObservedController<T extends GeoAnimatable> extends AnimationController<T> {
    public double observedTick;

    public ObservedController(
            T animatable, String name, int transition, AnimationStateHandler<T> handler) {
        super(animatable, name, transition, handler);
    }

    @Override
    protected double adjustTick(double tick) {
        return observedTick = super.adjustTick(tick);
    }
}
