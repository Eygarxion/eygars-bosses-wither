package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherPoses;

import it.unimi.dsi.fastutil.ints.Int2IntOpenHashMap;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.wither.WitherBoss;

import software.bernie.geckolib.animatable.GeoReplacedEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.animation.PlayState;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.util.GeckoLibUtil;

public final class WitherAnimatable implements GeoReplacedEntity {
    public static final WitherAnimatable INSTANCE = new WitherAnimatable();
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    static final String P = "animation.wither.";

    private static RawAnimation loop(String n) {
        return RawAnimation.begin().thenLoop(P + n);
    }

    private static RawAnimation once(String n) {
        return RawAnimation.begin().thenPlay(P + n);
    }

    private static RawAnimation hold(String n) {
        return RawAnimation.begin().thenPlayAndHold(P + n);
    }

    private static final RawAnimation[] STATE_ANIMS = {
        hold("birth"),
        loop("idle"),
        loop("crawl"),
        loop("dash_air"),
        hold("death"),
        loop("fly"),
        loop("fall")
    };

    private static final RawAnimation IDLE_LOW = loop("idle_low"), CRAWL_LOW = loop("crawl_low");
    private static final RawAnimation[] ACTION_ANIMS = {
        null,
        once("claw_r"),
        once("claw_l"),
        once("slam"),
        once("grab_r"),
        once("vomit"),
        hold("dash_prep"),
        once("dash_land"),
        once("lose_l"),
        once("lose_r"),
        once("grab_l"),
        once("fly_claw_r"),
        once("fly_claw_l"),
        hold("lose_air"),
        once("crash"),
        hold("laser_prep"),
        loop("laser_fire"),
        once("laser_end")
    };
    private static final RawAnimation[] SHOTS = {once("shoot_c"), once("shoot_r"), once("shoot_l")};

    private final Int2IntOpenHashMap lastState = new Int2IntOpenHashMap();
    private final Int2IntOpenHashMap lastAction = new Int2IntOpenHashMap();
    private final Int2IntOpenHashMap lastShot = new Int2IntOpenHashMap();

    private WitherAnimatable() {}

    @Override
    public EntityType<?> getReplacingEntityType() {
        return EntityType.WITHER;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(new WitherMoveController<>(this, "move", 5, this::move));
        controllers.add(new ObservedController<>(this, "action", 3, this::action));
        controllers.add(new AnimationController<>(this, "shot", 2, this::shot));
    }

    private static WitherBoss wither(AnimationState<WitherAnimatable> s) {
        Entity e = s.getData(DataTickets.ENTITY);
        return e instanceof WitherBoss w ? w : null;
    }

    private PlayState move(AnimationState<WitherAnimatable> s) {
        WitherBoss w = wither(s);
        if (w == null) return PlayState.STOP;
        int packed = w.getEntityData().get(WitherData.STATE);
        int st = WitherData.id(packed);
        if (w.deathTime > 0) {
            st = WitherData.DEATH;
            packed = -7;
        }
        if (lastState.getOrDefault(w.getId(), Integer.MIN_VALUE) != packed) {
            lastState.put(w.getId(), packed);
            s.getController().forceAnimationReset();
        }
        if (s.getController() instanceof WitherMoveController<?> mc) {
            mc.lockTo =
                    st == WitherData.BIRTH && w.deathTime <= 0
                            ? Math.max(0, WitherData.T_BIRTH - w.getInvulnerableTicks())
                            : Double.NaN;
        }
        if (st == WitherData.CRAWL) {
            double sp = Math.sqrt(Math.pow(w.getX() - w.xo, 2) + Math.pow(w.getZ() - w.zo, 2));
            s.getController()
                    .setAnimationSpeed(Math.max(0.6, Math.min(1.8, sp / WitherPoses.CRAWL_SPEED)));
        } else {
            s.getController().setAnimationSpeed(1.0);
        }
        if (w.getEntityData().get(WitherData.HEADS) <= 1 && w.deathTime <= 0) {
            if (st == WitherData.IDLE) return s.setAndContinue(IDLE_LOW);
            if (st == WitherData.CRAWL) return s.setAndContinue(CRAWL_LOW);
        }
        return s.setAndContinue(STATE_ANIMS[Math.max(0, Math.min(STATE_ANIMS.length - 1, st))]);
    }

    private PlayState action(AnimationState<WitherAnimatable> s) {
        WitherBoss w = wither(s);
        if (w == null || w.deathTime > 0) return PlayState.STOP;
        int packed = w.getEntityData().get(WitherData.ACTION);
        int a = WitherData.id(packed);
        if (a == WitherData.NONE || a >= ACTION_ANIMS.length) {
            lastAction.put(w.getId(), packed);
            return PlayState.STOP;
        }
        if (lastAction.getOrDefault(w.getId(), Integer.MIN_VALUE) != packed) {
            lastAction.put(w.getId(), packed);
            s.getController().forceAnimationReset();
        }
        return s.setAndContinue(ACTION_ANIMS[a]);
    }

    private PlayState shot(AnimationState<WitherAnimatable> s) {
        WitherBoss w = wither(s);
        if (w == null || w.deathTime > 0) return PlayState.STOP;
        int packed = w.getEntityData().get(WitherData.SHOT);
        if (packed == 0) return PlayState.STOP;
        if (lastShot.getOrDefault(w.getId(), Integer.MIN_VALUE) != packed) {
            lastShot.put(w.getId(), packed);
            s.getController().forceAnimationReset();
        }
        int h = WitherData.id(packed);
        return s.setAndContinue(SHOTS[Math.max(0, Math.min(2, h))]);
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
