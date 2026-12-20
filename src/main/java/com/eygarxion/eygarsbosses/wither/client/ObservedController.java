package com.eygarxion.eygarsbosses.wither.client;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationController;

/** a plain GeckoLib controller that only remembers the animation time it used (for the client's hitboxes); behaves exactly like AnimationController */
public class ObservedController<T extends GeoAnimatable> extends AnimationController<T> {
    public double observedTick;

    public ObservedController(T animatable, String name, int transition, AnimationStateHandler<T> handler) {
        super(animatable, name, transition, handler);
    }

    @Override
    protected double adjustTick(double tick) {
        return observedTick = super.adjustTick(tick);
    }
}
