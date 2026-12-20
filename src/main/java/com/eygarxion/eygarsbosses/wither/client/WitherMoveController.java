package com.eygarxion.eygarsbosses.wither.client;

import software.bernie.geckolib.animatable.GeoAnimatable;

public class WitherMoveController<T extends GeoAnimatable> extends SmoothController<T> {
    public double lockTo = Double.NaN;

    private double shown, lastTick = Double.NaN;

    public WitherMoveController(
            T animatable, String name, int transition, AnimationStateHandler<T> handler) {
        super(animatable, name, transition, handler);
    }

    @Override
    protected double adjustTick(double tick) {
        if (Double.isNaN(lockTo)) {
            lastTick = Double.NaN;
            return super.adjustTick(tick);
        }
        if (this.shouldResetTick) {
            super.adjustTick(tick);
            shown = lockTo;
            lastTick = tick;
            return observedTick = shown;
        }
        if (Double.isNaN(lastTick) || tick < lastTick) {
            lastTick = tick;
            shown = lockTo;
        }
        shown += tick - lastTick;
        lastTick = tick;
        double err = lockTo - shown;
        if (Math.abs(err) > 30) shown = lockTo;
        else shown += err * 0.2;
        return observedTick = Math.max(0, shown);
    }
}
