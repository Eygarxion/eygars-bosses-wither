package com.eygarxion.eygarsbosses.wither.boss;

import com.eygarxion.eygarsbosses.wither.rig.AnimObserver;
import com.eygarxion.eygarsbosses.wither.rig.HeadAim;
import com.eygarxion.eygarsbosses.wither.rig.HitShape;
import com.eygarxion.eygarsbosses.wither.rig.Rig;
import com.eygarxion.eygarsbosses.wither.rig.RigOps;
import com.eygarxion.eygarsbosses.wither.rig.RigWorld;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import org.joml.Vector3f;

public final class WitherHitboxes {
    public static final String RIG = "wither", ANIM_FILE = "wither.animation.json";

    public static final String[] NAMES = {
        "head_c", "head_r", "head_l", "neck_c", "neck_r", "neck_l", "chest", "ribs", "spine",
        "arm_r", "fore_r", "hand_r", "arm_l", "fore_l", "hand_l"
    };

    public static final int PARTS = NAMES.length;
    static final int HAND_R = 11, HAND_L = 14, RIBS = 7, SPINE = 8;
    public static final float TUCK_LIFT_PX = 48f, TUCK_INWARD = 0.12f, TUCK_CURL = 0f;

    public static final double TUCK_LIFT = TUCK_LIFT_PX / 16.0;

    private static final String P = "animation.wither.";
    private static final int LOOP = 0, HOLD = 1, ONCE = 2;

    private record Seq(String name, int mode) {}

    private static Seq s(String n, int m) {
        return new Seq(n, m);
    }

    private static final Seq[] MOVE = {
        s("birth", HOLD),
        s("idle", LOOP),
        s("crawl", LOOP),
        s("dash_air", LOOP),
        s("death", HOLD),
        s("fly", LOOP),
        s("fall", LOOP)
    };
    private static final Seq IDLE_LOW = s("idle_low", LOOP), CRAWL_LOW = s("crawl_low", LOOP);
    private static final Seq[] ACTION = {
        null,
        s("claw_r", ONCE),
        s("claw_l", ONCE),
        s("slam", ONCE),
        s("grab_r", ONCE),
        s("vomit", ONCE),
        s("dash_prep", HOLD),
        s("dash_land", ONCE),
        s("lose_l", ONCE),
        s("lose_r", ONCE),
        s("grab_l", ONCE),
        s("fly_claw_r", ONCE),
        s("fly_claw_l", ONCE),
        s("lose_air", HOLD),
        s("crash", ONCE),
        s("laser_prep", HOLD),
        s("laser_fire", LOOP),
        s("laser_end", ONCE),
        s("summon", ONCE)
    };

    private final WitherBoss w;
    private Rig.Pose pose;
    private final RigWorld world = new RigWorld();
    private int lastState = Integer.MIN_VALUE,
            lastAction = Integer.MIN_VALUE,
            lastTick = Integer.MIN_VALUE;
    private double moveT, actT;
    private float lean, roll, lag, lastFwd, turn, lastYaw = Float.NaN;
    private float pLean, pRoll, pLag, pTurn;
    private final HeadAim[] aims = {new HeadAim(0), new HeadAim(1), new HeadAim(2)};
    private final int[][] aimBones = new int[3][];
    private Rig.Anim let;
    private float[] letRot, letPos;
    private double letT;
    private int[] bones;
    private int[][] fingers = new int[2][];

    public final double[] handLowX = {Double.NaN, Double.NaN},
            handLowY = {Double.NaN, Double.NaN},
            handLowZ = {Double.NaN, Double.NaN};

    public AABB core;

    public WitherHitboxes(WitherBoss w) {
        this.w = w;
    }

    public static WitherPart[] makeParts(WitherBoss w) {
        WitherPart[] out = new WitherPart[PARTS];
        for (int i = 0; i < PARTS; i++) out[i] = new WitherPart(w, NAMES[i]);
        return out;
    }

    private static Rig rig() {
        return Rig.get(RIG, ANIM_FILE);
    }

    private static void apply(Rig r, Rig.Pose p, Seq q, double t) {
        if (q == null) return;
        Rig.Anim a = r.anim(P + q.name);
        if (a == null) return;
        if (q.mode == LOOP) {
            p.apply(a, a.length > 0 ? t % a.length : 0);
            return;
        }
        if (q.mode == ONCE && t > a.length + 0.05) return;
        p.apply(a, Math.min(t, a.length));
    }

    public boolean update(WitherPart[] parts, float tuckR, float tuckL) {
        return update(parts, tuckR, tuckL, 0f);
    }

    private float lastSpeed = 1f;
    private double birthT = -1;

    static final double MOVE_BLEND = 5 / 20.0, ACTION_BLEND = 3 / 20.0;

    private void applySeen(Rig r, AnimObserver.Layer l) {
        if (l == null) return;
        Rig.Anim a = r.anim(l.anim());
        if (a != null) pose.apply(a, l.blending() ? 0.0 : l.tick() / 20.0);
    }

    public boolean update(WitherPart[] parts, float tuckR, float tuckL, float pt) {
        Rig r = rig();
        if (r == null || r.parts.length != PARTS || parts == null) return false;
        if (pose == null) {
            pose = r.newPose();
            bones =
                    new int[] {
                        r.bone("root"),
                        r.bone("arm_r"),
                        r.bone("arm_l"),
                        r.bone("tail1"),
                        r.bone("tail2"),
                        r.bone("tail3"),
                        r.bone("spine1"),
                        r.bone("spine2"),
                        r.bone("chest"),
                        r.bone("ribcage"),
                        r.bone("fore_r"),
                        r.bone("hand_r"),
                        r.bone("fore_l"),
                        r.bone("hand_l")
                    };
            for (int i = 0; i < 3; i++) {
                String[] n = HeadAim.BONES[i];
                aimBones[i] = new int[n.length];
                for (int k = 0; k < n.length; k++) aimBones[i][k] = r.bone(n[k]);
            }
            String[] sd = {"r", "l"};
            for (int i = 0; i < 2; i++) {
                fingers[i] = new int[15];
                int q = 0;
                for (int f = 0; f < 5; f++)
                    for (int j = 1; j <= 3; j++)
                        fingers[i][q++] = r.bone("f" + f + "_" + j + "_" + sd[i]);
            }
        }
        boolean newTick = pt == 0f && w.tickCount != lastTick;
        if (newTick) lastTick = w.tickCount;
        int packed = w.getEntityData().get(WitherData.STATE);
        int st = Mth.clamp(WitherData.id(packed), 0, MOVE.length - 1);
        boolean dead = w.deathTime > 0;
        if (dead) {
            st = WitherData.DEATH;
            packed = -7;
        }
        int heads = w.getEntityData().get(WitherData.HEADS);
        double speed = 1.0;
        if (st == WitherData.CRAWL) {
            double sp = Math.sqrt(Math.pow(w.getX() - w.xo, 2) + Math.pow(w.getZ() - w.zo, 2));
            speed = Mth.clamp(sp / WitherPoses.CRAWL_SPEED, 0.6, 1.8);
        }
        if (newTick) lastSpeed = (float) speed;
        if (packed != lastState) {
            lastState = packed;
            moveT = 0;
        } else if (newTick) moveT += speed / 20.0;
        int ap = w.getEntityData().get(WitherData.ACTION);
        int act = WitherData.id(ap);
        boolean acting = act != WitherData.NONE && act < ACTION.length && !dead;
        if (ap != lastAction) {
            lastAction = ap;
            actT = 0;
        } else if (newTick) actT += 1 / 20.0;
        pose.reset();
        Seq mv = MOVE[st];
        double mt = moveT + pt * lastSpeed / 20.0;
        birthT = -1;
        if (st == WitherData.BIRTH && !dead) {
            birthT = Math.max(0, WitherData.T_BIRTH - w.getInvulnerableTicks()) / 20.0;
            mt = birthT + pt / 20.0;
        }
        if (heads <= 1 && !dead) {
            if (st == WitherData.IDLE) mv = IDLE_LOW;
            else if (st == WitherData.CRAWL) mv = CRAWL_LOW;
        }
        // Client: the clip GeckoLib is drawing right now. Server: the same clips replayed
        // on our own clock, so both sides agree on where the bones are.
        AnimObserver.Observed seen =
                w.level().isClientSide && AnimObserver.client != null
                        ? AnimObserver.client.apply(w)
                        : null;
        if (seen != null) {
            applySeen(r, seen.move());
            if (acting && seen.action() != null) applySeen(r, seen.action());
        } else {
            apply(r, pose, mv, birthT >= 0 ? mt : Math.max(0.0, mt - MOVE_BLEND));
            if (acting) apply(r, pose, ACTION[act], Math.max(0.0, actT + pt / 20.0 - ACTION_BLEND));
        }
        if (newTick) letT += 1 / 20.0;
        if (acting) hold(r.anim(P + ACTION[act].name));
        else letGo(letT + pt / 20.0);
        flight(st, newTick, pt);
        pose.fk();
        world.set(
                Mth.lerp(pt, w.xo, w.getX()),
                Mth.lerp(pt, w.yo, w.getY()),
                Mth.lerp(pt, w.zo, w.getZ()),
                w.getYRot(),
                1.0 / 16.0);

        HitShape probe = parts[HAND_R].eygarsWither$shape();
        for (int i = 0; i < 2; i++) {
            AABB hb = world.fill(pose, r.parts[i == 0 ? HAND_R : HAND_L], probe);
            if (hb != null) {
                handLowY[i] = hb.minY;
                handLowX[i] = (hb.minX + hb.maxX) * 0.5;
                handLowZ[i] = (hb.minZ + hb.maxZ) * 0.5;
            }
        }

        if (!dead) {
            RigOps.armTuck(
                    pose,
                    bones[1],
                    bones[10],
                    bones[11],
                    fingers[0],
                    tuckR,
                    TUCK_LIFT_PX,
                    TUCK_INWARD,
                    TUCK_CURL);
            RigOps.armTuck(
                    pose,
                    bones[2],
                    bones[12],
                    bones[13],
                    fingers[1],
                    tuckL,
                    TUCK_LIFT_PX,
                    TUCK_INWARD,
                    TUCK_CURL);
            aim(heads, st, act, newTick);
            pose.fk();
        }
        for (int i = 0; i < PARTS; i++) {
            boolean on = !dead && st != WitherData.BIRTH;
            if ((i == 2 || i == 5) && heads < 3) on = false;
            if ((i == 1 || i == 4) && heads < 2) on = false;
            place(parts[i], r.parts[i], on);
        }
        core = parts[RIBS].eygarsWither$shape().bounds();
        return true;
    }

    public int bone(String name) {
        Rig r = rig();
        return r == null ? -1 : r.bone(name);
    }

    public Vec3 world(int bone, float x, float y, float z) {
        if (pose == null || bone < 0) return null;
        float[] o = new float[3];
        pose.point(bone, x, y, z, o);
        return world.world(o);
    }

    private void place(WitherPart part, Rig.Part def, boolean on) {
        HitShape shape = part.eygarsWither$shape();
        shape.kind = def.kind;
        shape.ox = world.ox;
        shape.oy = world.oy;
        shape.oz = world.oz;
        Vec3 old = part.position();
        AABB bb = world.fill(pose, def, shape);
        shape.active = on && bb != null;
        if (bb == null || !on)
            bb = new AABB(w.getX(), w.getY(), w.getZ(), w.getX(), w.getY(), w.getZ());
        part.setPos((bb.minX + bb.maxX) * 0.5, bb.minY, (bb.minZ + bb.maxZ) * 0.5);
        part.setBoundingBox(bb);
        part.xo = old.x;
        part.yo = old.y;
        part.zo = old.z;
        part.xOld = old.x;
        part.yOld = old.y;
        part.zOld = old.z;
    }

    private void flight(int st, boolean newTick, float pt) {
        if (newTick) {
            pLean = lean;
            pRoll = roll;
            pLag = lag;
            pTurn = turn;
            float wantLean = 0, wantRoll = 0;
            if (st == WitherData.FLY && w.deathTime <= 0) {
                Vector3f v = w.getEntityData().get(WitherData.FLY_VEL);
                float yaw = w.getYRot() * Mth.DEG_TO_RAD;
                float fwd = -Mth.sin(yaw) * v.x + Mth.cos(yaw) * v.z;
                float right = -Mth.cos(yaw) * v.x - Mth.sin(yaw) * v.z;
                wantLean = Mth.clamp(fwd * 1.7f, -0.3f, 0.55f);
                wantRoll = Mth.clamp(-right * 1.3f, -0.36f, 0.36f);
                if (Float.isNaN(lastYaw)) lastYaw = w.getYRot();
                lag += Mth.clamp((fwd - lastFwd) * 12f, -0.6f, 0.6f) * 0.5f;
                lastFwd = fwd;
                float rate = Mth.wrapDegrees(w.getYRot() - lastYaw);
                lastYaw = w.getYRot();
                turn += (Mth.clamp(rate * 0.05f, -0.3f, 0.3f) - turn) * 0.25f;
            } else {
                lastFwd = 0;
            }
            lean += (wantLean - lean) * 0.14f;
            roll += (wantRoll - roll) * 0.14f;
            lag *= 0.83f;
            if (st != WitherData.FLY) {
                turn *= 0.73f;
                lastYaw = Float.NaN;
            }
        }

        float f = pt == 0f ? 1f : pt;
        float lean = Mth.lerp(f, pLean, this.lean),
                roll = Mth.lerp(f, pRoll, this.roll),
                lag = Mth.lerp(f, pLag, this.lag),
                turn = Mth.lerp(f, pTurn, this.turn);

        int root = bones[0];
        if (root >= 0) {
            pose.rot[root * 3] = -lean;
            pose.rot[root * 3 + 2] = roll;
        }
        if (st == WitherData.FLY && Math.abs(lean) + Math.abs(lag) > 1e-3f) {
            pose.addRot(bones[1], lean * 0.5f - lag, 0, 0);
            pose.addRot(bones[2], lean * 0.5f - lag, 0, 0);
            for (int i = 3; i <= 5; i++) pose.addRot(bones[i], lean * 0.35f - lag * 0.6f, 0, 0);
            pose.addRot(bones[6], lean * 0.12f - lag * 0.25f, 0, 0);
            pose.addRot(bones[7], lean * 0.12f - lag * 0.25f, 0, 0);
        }
        if (st == WitherData.FLY && Math.abs(turn) > 1e-3f) {
            pose.addRot(bones[8], 0, -turn * 0.6f, 0);
            pose.addRot(bones[9], 0, -turn * 0.4f, 0);
            for (int i = 3; i <= 5; i++) pose.addRot(bones[i], 0, turn * 0.3f, 0);
        }
    }

    private void aim(int heads, int st, int act, boolean newTick) {
        for (int i = 0; i < heads; i++)
            for (int k = 0; k < aimBones[i].length; k++) {
                float share = HeadAim.SHARE[i][k];
                pose.addRot(aimBones[i][k], aims[i].pitch * share, aims[i].yaw * share, 0);
            }
        if (!newTick) return;
        pose.fk();
        int tid = w.getEntityData().get(WitherData.TARGET);
        Entity t = tid >= 0 ? w.level().getEntity(tid) : null;
        Vector3f bv = w.getEntityData().get(WitherData.BEAM);
        float weight = t == null ? 0 : HeadAim.weight(st, act);
        float[] hp = new float[3], tp = new float[3], fw = new float[3];
        for (int i = 0; i < heads; i++) {
            boolean beam = i == 0 && beamOn(bv, act);
            Vec3 at = beam ? new Vec3(bv) : weight > 0 ? t.getEyePosition() : null;
            float oy = 0, op = 0;
            if (at != null) {
                int head = aimBones[i][aimBones[i].length - 1];
                pose.pivot(head, hp);
                world.model(at.x, at.y, at.z, tp);
                pose.dir(head, 0, 0, -1, fw);
                float dx = tp[0] - hp[0], dy = tp[1] - hp[1], dz = tp[2] - hp[2];
                oy = HeadAim.yawOf(dx, dz) - HeadAim.yawOf(fw[0], fw[2]);
                op = HeadAim.pitchOf(dx, dy, dz) - HeadAim.pitchOf(fw[0], fw[1], fw[2]);
            }
            aims[i].follow(weight, oy, op, st == WitherData.FLY, beam, 0.05f);
        }
    }

    public static boolean beamOn(Vector3f beam, int act) {
        return beam.y > WitherData.BEAM_NONE + 1
                && (act == WitherData.LASER_PREP || act == WitherData.LASER_FIRE);
    }

    public static final double LET_GO = 0.25;

    /**
     * GeckoLib drops a finished action from one frame to the next, so the last pose is faded out.
     */
    private void hold(Rig.Anim a) {
        let = a;
        letT = 0;
        letRot = pose.rot.clone();
        letPos = pose.pos.clone();
    }

    private void letGo(double t) {
        if (let == null) return;
        if (t >= LET_GO) {
            let = null;
            return;
        }
        pose.blend(let, letRot, letPos, 1 - (float) Mth.smoothstep(t / LET_GO));
    }

    /** Inside the closed hand, null until the rig has run once. */
    public Vec3 palm(boolean right) {
        if (pose == null) return null;
        float[] p = new float[3];
        pose.fromPivot(bones[right ? 11 : 13], 0, -18, 11.5f, p);
        return world.world(p);
    }

    /** Where a skull leaves head c, r or l. Null until the rig has run once. */
    public Vec3 mouth(int head) {
        if (pose == null) return null;
        float[] p = new float[3];
        int b = aimBones[head][aimBones[head].length - 1];
        if (head == 0) pose.fromPivot(b, 0, -0.4f, -30.7f, p);
        else pose.fromPivot(b, 0, -1.2f, -18.4f, p);
        return world.world(p);
    }
}
