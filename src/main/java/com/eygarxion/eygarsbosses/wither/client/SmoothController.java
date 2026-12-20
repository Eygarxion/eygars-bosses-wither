package com.eygarxion.eygarsbosses.wither.client;

import software.bernie.geckolib.animatable.GeoAnimatable;
import software.bernie.geckolib.animation.AnimationController;

public class SmoothController<T extends GeoAnimatable> extends AnimationController<T> {
    private double phase, last = Double.NaN;

    public double observedTick;

    public SmoothController(
            T animatable, String name, int transition, AnimationStateHandler<T> handler) {
        super(animatable, name, transition, handler);
    }

    @Override
    protected double adjustTick(double tick) {
        if (this.shouldResetTick) {
            phase = 0;
            last = tick;
            return observedTick = super.adjustTick(tick);
        }
        if (Double.isNaN(last) || tick < last) last = tick;
        phase += this.animationSpeedModifier.apply(this.animatable) * (tick - last);
        last = tick;
        return observedTick = phase;
    }
}
