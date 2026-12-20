package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.rig.AnimObserver;
import it.unimi.dsi.fastutil.ints.Int2LongOpenHashMap;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;

/** Reads (never changes) the boss's GeckoLib controllers, so the client's hitboxes follow exactly what is drawn. */
public final class AnimObserverImpl {
    private AnimObserverImpl() {}

    /** game time each boss was last drawn: a boss that is not being drawn has stale controllers */
    static final Int2LongOpenHashMap DRAWN = new Int2LongOpenHashMap();

    static void drawn(Entity e) { DRAWN.put(e.getId(), e.level().getGameTime()); }

    public static AnimObserver.Observed read(Entity e) {
        if (!(e instanceof WitherBoss)) return null;
        long seen = DRAWN.getOrDefault(e.getId(), Long.MIN_VALUE);
        if (e.level().getGameTime() - seen > 3) return null;
        AnimatableManager<?> m = WitherAnimatable.INSTANCE.getAnimatableInstanceCache().getManagerForId(e.getId());
        if (m == null) return null;
        AnimObserver.Layer move = layer(m.getAnimationControllers().get("move"));
        if (move == null) return null;
        return new AnimObserver.Observed(move, layer(m.getAnimationControllers().get("action")));
    }

    private static AnimObserver.Layer layer(AnimationController<?> c) {
        if (c == null || c.getCurrentAnimation() == null) return null;
        AnimationController.State st = c.getAnimationState();
        if (st == AnimationController.State.STOPPED) return null;
        double t = c instanceof SmoothController<?> sc ? sc.observedTick : c instanceof ObservedController<?> oc ? oc.observedTick : Double.NaN;
        if (Double.isNaN(t)) return null;
        return new AnimObserver.Layer(c.getCurrentAnimation().animation().name(), t, st == AnimationController.State.TRANSITIONING);
    }
}
