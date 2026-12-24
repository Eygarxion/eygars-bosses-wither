package com.eygarxion.eygarsbosses.wither.rig;

import com.eygarxion.eygarsbosses.wither.boss.WitherData;

import net.minecraft.util.Mth;

/** Keeps one head on the target. The model and the hitboxes run the same numbers. */
public final class HeadAim {
    public static final String[][] BONES = {
        {"neck_c1", "neck_c2", "neck_c3", "head_c"},
        {"neck_r1", "neck_r2", "head_r"},
        {"neck_l1", "neck_l2", "head_l"}
    };
    public static final float[][] SHARE = {
        {0.12f, 0.17f, 0.23f, 0.48f}, {0.2f, 0.3f, 0.5f}, {0.2f, 0.3f, 0.5f}
    };
    // the small heads are never in step with the big one
    private static final float[] QUICK = {5f, 3.4f, 4.3f};

    private final int head;
    public float yaw, pitch;
    private float yawSpeed, pitchSpeed;

    public HeadAim(int head) {
        this.head = head;
    }

    /** How much of the way to the target the heads turn, 0 while a clip needs them itself. */
    public static float weight(int st, int act) {
        if (st != WitherData.IDLE && st != WitherData.CRAWL && st != WitherData.FLY) return 0;
        return switch (act) {
            case WitherData.NONE,
                            WitherData.CLAW_R,
                            WitherData.CLAW_L,
                            WitherData.FLY_CLAW_R,
                            WitherData.FLY_CLAW_L ->
                    1;
            case WitherData.SLAM, WitherData.DASH_PREP, WitherData.DASH_LAND -> 0.7f;
            default -> 0;
        };
    }

    /**
     * @param offYaw how far the drawn head still points past the target, the aim itself included
     * @param dt seconds since the last call
     */
    public void follow(
            float weight, float offYaw, float offPitch, boolean fly, boolean beam, float dt) {
        float wy = 0, wp = 0;
        if (beam) {
            wy = Mth.clamp(wrap(yaw + offYaw), -1.35f, 1.35f);
            wp = Mth.clamp(pitch + offPitch, -1.1f, 0.7f);
        } else if (weight > 0) {
            wy = wrap(yaw + offYaw);
            // behind its back: let go instead of snapping from one shoulder to the other
            float k = weight * (1 - Mth.clamp((Math.abs(wy) - 1.3f) / 0.6f, 0, 1));
            if (fly) k *= head == 0 ? 0.85f : 0.55f;
            wy = Mth.clamp(wy, -0.95f, 0.95f) * k;
            wp = Mth.clamp(pitch + offPitch, -0.7f, 0.5f) * k;
        }
        float w = beam ? 12f : QUICK[head];
        yawSpeed = ease(yaw, wy, yawSpeed, w, dt);
        yaw += yawSpeed * dt;
        pitchSpeed = ease(pitch, wp, pitchSpeed, w, dt);
        pitch += pitchSpeed * dt;
    }

    private static float wrap(float a) {
        return Mth.wrapDegrees(a * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
    }

    /** Speed after dt seconds of a spring that does not swing past its goal. */
    private static float ease(float x, float goal, float v, float w, float dt) {
        float d = 1 + w * dt;
        return (v + w * w * dt * (goal - x)) / (d * d);
    }

    public static float yawOf(float x, float z) {
        return (float) Math.atan2(-x, -z);
    }

    public static float pitchOf(float x, float y, float z) {
        return (float) Math.atan2(y, Math.sqrt(x * x + z * z));
    }
}
