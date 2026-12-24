package com.eygarxion.eygarsbosses.wither.boss;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.world.entity.boss.wither.WitherBoss;

import org.joml.Vector3f;

public final class WitherData {
    private WitherData() {}

    public static EntityDataAccessor<Integer> STATE;
    public static EntityDataAccessor<Integer> ACTION;
    public static EntityDataAccessor<Integer> TARGET;
    public static EntityDataAccessor<Integer> HEADS;
    public static EntityDataAccessor<Integer> SHOT;

    public static EntityDataAccessor<Vector3f> BEAM;

    public static final float BEAM_NONE = -30000f;

    public static EntityDataAccessor<Float> TUCK_R;

    public static EntityDataAccessor<Vector3f> FLY_VEL;

    public static EntityDataAccessor<Float> TUCK_L;

    // whoever is in the fist, -1 for nobody
    public static EntityDataAccessor<Integer> HELD;

    // The accessors are created in the static block of the entity mixin, so they are defined
    // by the entity class itself (NeoForge warns otherwise) and right after the vanilla ones.
    // Loading the entity class here makes sure they exist before anyone reads them.
    public static void init() {
        try {
            Class.forName(WitherBoss.class.getName(), true, WitherBoss.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    public static final int BIRTH = 0,
            IDLE = 1,
            CRAWL = 2,
            DASH_AIR = 3,
            DEATH = 4,
            FLY = 5,
            FALL = 6;
    public static final String[] STATE_NAMES = {
        "birth", "idle", "crawl", "dash_air", "death", "fly", "fall"
    };

    public static final int NONE = 0,
            CLAW_R = 1,
            CLAW_L = 2,
            SLAM = 3,
            GRAB_R = 4,
            VOMIT = 5,
            DASH_PREP = 6,
            DASH_LAND = 7,
            LOSE_L = 8,
            LOSE_R = 9,
            GRAB_L = 10,
            FLY_CLAW_R = 11,
            FLY_CLAW_L = 12,
            LOSE_AIR = 13,
            CRASH = 14,
            LASER_PREP = 15,
            LASER_FIRE = 16,
            LASER_END = 17,
            SUMMON = 18;
    public static final String[] ACTION_NAMES = {
        "none",
        "claw_r",
        "claw_l",
        "slam",
        "grab_r",
        "vomit",
        "dash_prep",
        "dash_land",
        "lose_l",
        "lose_r",
        "grab_l",
        "fly_claw_r",
        "fly_claw_l",
        "lose_air",
        "crash",
        "laser_prep",
        "laser_fire",
        "laser_end",
        "summon"
    };

    public static final String[] HEAD_NAMES = {"c", "r", "l"};

    public static final float PHASE_2 = 2f / 3f, PHASE_3 = 1f / 3f, ULT_AT = 0.15f;

    public static final int T_BIRTH = 220;
    // Ticks of an action. GeckoLib blends for the first three, the clip starts after them.
    public static final int T_CLAW = 31, T_CLAW_A = 13, T_CLAW_B = 17;
    public static final int T_SLAM = 37, T_SLAM_HIT = 19;
    public static final int T_GRAB = 54, T_GRAB_SLAM = 25, T_GRAB_THROW = 37;
    public static final int T_VOMIT = 87, T_VOMIT_A = 45, T_VOMIT_B = 73;
    public static final int T_DASH_PREP = 31, T_DASH_LAND = 29;
    public static final int T_LOSE = 55, T_LOSE_POP = 30;
    public static final int T_CRASH = 55;
    public static final int T_LASER_PREP = 63,
            T_LASER_AIM = 20,
            T_LASER_FIRE = 80,
            T_LASER_END = 63;
    public static final int T_SUMMON = 67, T_SUMMON_DIG = 17, T_SUMMON_PULL = 42;
    public static final int T_SHOT_FIRE = 5;

    public static final int T_DEATH_IMPACT = 50,
            T_DEATH_ANIM = 72,
            T_DISSOLVE = 118,
            T_STAR_BURST = 190,
            T_DEATH_TOTAL = 202;

    public static int id(int packed) {
        return packed & 0xFF;
    }
}
