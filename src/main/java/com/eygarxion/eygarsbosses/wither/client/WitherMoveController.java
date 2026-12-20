package com.eygarxion.eygarsbosses.wither.client;

import software.bernie.geckolib.animatable.GeoAnimatable;

/**
 * Movement controller of the Wither. During the birth the animation does not run on its own clock: it is
 * locked to the SERVER's birth clock (which the server also uses to break the statue), so the hand reaches the
 * statue on the very tick the blocks break - however much either side stutters while the arena is built.
 */
public class WitherMoveController<T extends GeoAnimatable> extends SmoothController<T> {
    /** server animation time in ticks, or NaN when the animation runs freely */
    public double lockTo = Double.NaN;
    private double shown, lastTick = Double.NaN;

    public WitherMoveController(T animatable, String name, int transition, AnimationStateHandler<T> handler) {
        super(animatable, name, transition, handler);
    }

    @Override
    protected double adjustTick(double tick) {
        if (Double.isNaN(lockTo)) {
            lastTick = Double.NaN;
            return super.adjustTick(tick);       // (SmoothController records it)
        }
        if (this.shouldResetTick) {
            super.adjustTick(tick);          // let GeckoLib note the reset
            shown = lockTo;
            lastTick = tick;
            return observedTick = shown;
        }
        if (Double.isNaN(lastTick) || tick < lastTick) { lastTick = tick; shown = lockTo; }
        shown += tick - lastTick;            // runs smoothly with the frames...
        lastTick = tick;
        double err = lockTo - shown;         // ...and is pulled onto the server's time
        if (Math.abs(err) > 30) shown = lockTo; else shown += err * 0.2;
        return observedTick = Math.max(0, shown);
    }
}
