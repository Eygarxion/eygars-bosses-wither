package com.eygarxion.eygarsbosses.wither.boss;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.boss.wither.WitherBoss;

/** Extra synced data on the vanilla WitherBoss (registered through WitherBossMixin).
 *  STATE / ACTION / SHOT hold (id | sequence << 8) so a repeat restarts its animation. */
public final class WitherData {
    private WitherData() {}

    static {
        // WitherBoss (and its parents) must reserve their own data ids before ours
        try {
            Class.forName(WitherBoss.class.getName(), true, WitherBoss.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    public static final EntityDataAccessor<Integer> STATE = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> ACTION = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> TARGET = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> HEADS = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
    public static final EntityDataAccessor<Integer> SHOT = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
    /** where the death laser ends right now (world position, from the server): the drawn beam, the head and the damage share it */
    public static final EntityDataAccessor<org.joml.Vector3f> BEAM = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.VECTOR3);
    public static final float BEAM_NONE = -30000f;
    /** how far each arm is drawn up in flight (0..1; right, left): set by the server, drawn by the client, used by the hitboxes */
    public static final EntityDataAccessor<Float> TUCK_R = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.FLOAT);
    /** the server's flight velocity (blocks/tick): the flight sway is driven by this smooth value, not by the
     *  client's interpolated position, which only advances in 3-tick packet steps */
    public static final EntityDataAccessor<org.joml.Vector3f> FLY_VEL = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.VECTOR3);
    public static final EntityDataAccessor<Float> TUCK_L = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.FLOAT);

    public static void init() {}

    // states
    public static final int BIRTH = 0, IDLE = 1, CRAWL = 2, DASH_AIR = 3, DEATH = 4, FLY = 5, FALL = 6;
    public static final String[] STATE_NAMES = {"birth", "idle", "crawl", "dash_air", "death", "fly", "fall"};
    // actions
    public static final int NONE = 0, CLAW_R = 1, CLAW_L = 2, SLAM = 3, GRAB_R = 4, VOMIT = 5, DASH_PREP = 6, DASH_LAND = 7, LOSE_L = 8, LOSE_R = 9,
            GRAB_L = 10, FLY_CLAW_R = 11, FLY_CLAW_L = 12, LOSE_AIR = 13, CRASH = 14, LASER_PREP = 15, LASER_FIRE = 16, LASER_END = 17;
    public static final String[] ACTION_NAMES = {"none", "claw_r", "claw_l", "slam", "grab_r", "vomit", "dash_prep", "dash_land", "lose_l", "lose_r",
            "grab_l", "fly_claw_r", "fly_claw_l", "lose_air", "crash", "laser_prep", "laser_fire", "laser_end"};
    // heads for SHOT: 0 = centre, 1 = right, 2 = left
    public static final String[] HEAD_NAMES = {"c", "r", "l"};

    /** the heads break off at these fractions of health - the boss bar's notches sit on the same values */
    public static final float PHASE_2 = 2f / 3f, PHASE_3 = 1f / 3f, ULT_AT = 0.15f;

    // timings (ticks) - match wgen/wanims.py
    public static final int T_BIRTH = 220;
    public static final int T_CLAW = 25, T_CLAW_A = 10, T_CLAW_B = 14;
    public static final int T_SLAM = 34, T_SLAM_HIT = 19;
    public static final int T_GRAB = 51, T_GRAB_SLAM = 25, T_GRAB_THROW = 37;
    public static final int T_VOMIT = 84, T_VOMIT_A = 42, T_VOMIT_B = 70;
    public static final int T_DASH_PREP = 28, T_DASH_LAND = 26;
    public static final int T_LOSE = 52, T_LOSE_POP = 30;
    public static final int T_CRASH = 52;
    public static final int T_LASER_PREP = 60, T_LASER_AIM = 20, T_LASER_FIRE = 80, T_LASER_END = 60;
    public static final int T_SHOT_FIRE = 5;
    /** death (v4): last scream, collapse (head hits the ground at T_DEATH_IMPACT), still corpse, then the bones crack and
     *  crumble to ash from T_DEATH_ANIM for T_DISSOLVE ticks; the star bursts free at T_STAR_BURST (the item drops there) */
    public static final int T_DEATH_IMPACT = 45, T_DEATH_ANIM = 72, T_DISSOLVE = 118, T_STAR_BURST = 190, T_DEATH_TOTAL = 202;

    public static int id(int packed) { return packed & 0xFF; }
}
