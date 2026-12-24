package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.boss.WitherBrain;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes;
import com.eygarxion.eygarsbosses.wither.rig.HeadAim;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.util.RenderUtil;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

public final class WitherProcedural {
    private WitherProcedural() {}

    static final class Smooth {
        final HeadAim[] aims = {new HeadAim(0), new HeadAim(1), new HeadAim(2)};
        float lean, roll, lag, lastFwd, turn, lastYaw = Float.NaN;
        float pLean, pRoll, pLag, pTurn;
        int flyTick = Integer.MIN_VALUE;
        final float[] handDy = new float[2];
        final float[] tuck = new float[2];
        int lastTick = -1;
        Vec3 beam;
        // Time since the last frame in 60ths of a second: the rates below are per frame at 60 fps
        // and must not make the heads or the beam slower on a slow client.
        float step, lastTime = Float.NaN;
        final Map<GeoBone, float[]> held = new HashMap<>();
        float heldAt;
        int shot;
        float shotAt = Float.NEGATIVE_INFINITY;
    }

    public static final Map<Integer, Vec3> BEAM = new HashMap<>();

    static final Map<Integer, Smooth> SMOOTH = new HashMap<>();

    /** Mouth of the big head and the way it faces, then the mouths of the right and left one. */
    public static final Map<Integer, Vec3[]> MOUTH = new HashMap<>();

    static final class Ctx {
        final WitherGeoModel model;
        final Matrix4f toWorld, toModel;
        Vec3 pos;
        final float pt;

        Ctx(WitherGeoModel m, WitherBoss w, float pt) {
            this.model = m;
            this.pt = pt;
            Vec3 pos =
                    new Vec3(
                            Mth.lerp(pt, w.xo, w.getX()),
                            Mth.lerp(pt, w.yo, w.getY()),
                            Mth.lerp(pt, w.zo, w.getZ()));
            this.pos = pos;
            float yaw = Mth.rotLerp(pt, w.yBodyRotO, w.yBodyRot);
            this.toWorld =
                    new Matrix4f()
                            .translation((float) pos.x, (float) pos.y, (float) pos.z)
                            .rotate(Axis.YP.rotationDegrees(180f - yaw));
            this.toModel = new Matrix4f(toWorld).invert();
        }

        GeoBone bone(String n) {
            return model.getAnimationProcessor().getBone(n);
        }

        Matrix4f matrix(GeoBone b) {
            ArrayDeque<GeoBone> chain = new ArrayDeque<>();
            for (GeoBone x = b; x != null; x = x.getParent()) chain.push(x);
            PoseStack ps = new PoseStack();
            for (GeoBone x : chain) RenderUtil.prepMatrixForBone(ps, x);
            return new Matrix4f(ps.last().pose());
        }

        Vector3f pivot(GeoBone b) {
            return matrix(b)
                    .transformPosition(
                            new Vector3f(
                                    b.getPivotX() / 16f, b.getPivotY() / 16f, b.getPivotZ() / 16f));
        }

        Vector3f point(GeoBone b, float x, float y, float z) {
            return matrix(b).transformPosition(new Vector3f(x / 16f, y / 16f, z / 16f));
        }

        Vec3 world(Vector3f m) {
            Vector3f v = toWorld.transformPosition(new Vector3f(m));
            return new Vec3(v.x, v.y, v.z);
        }

        Vector3f model(Vec3 w) {
            return toModel.transformPosition(new Vector3f((float) w.x, (float) w.y, (float) w.z));
        }
    }

    static void apply(WitherGeoModel model, AnimationState<WitherAnimatable> state) {
        Entity e = state.getData(DataTickets.ENTITY);
        if (!(e instanceof WitherBoss w)) return;
        float pt = state.getPartialTick();
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());
        float time = w.tickCount + pt;
        sm.step = Float.isNaN(sm.lastTime) ? 1f : Mth.clamp((time - sm.lastTime) * 3f, 0f, 12f);
        sm.lastTime = time;
        Ctx c = new Ctx(model, w, pt);
        int heads = w.getEntityData().get(WitherData.HEADS);
        int st = WitherData.id(w.getEntityData().get(WitherData.STATE));
        int act = WitherData.id(w.getEntityData().get(WitherData.ACTION));

        for (GeoBone b : model.getAnimationProcessor().getRegisteredBones()) {
            if (b.isHidden()) b.setHidden(false);
            if (b.isHidingChildren()) b.setChildrenHidden(false);
        }
        if (heads < 3 && act != WitherData.LOSE_L && act != WitherData.LOSE_AIR)
            hide(c, "neck_l2", "head_l", "jaw_l");
        if (heads < 2 && act != WitherData.LOSE_R) hide(c, "neck_r2", "head_r", "jaw_r");
        star(c, w, st, act, pt);
        if (w.deathTime <= 0) fadeAction(c, sm, w, act, time);
        flight(c, w, st, act);
        if (w.deathTime <= 0) tuck(c, w, pt);
        if (w.deathTime <= 0 && (st == WitherData.IDLE || st == WitherData.CRAWL)) handIK(c, w);
        if (w.deathTime <= 0) {
            aim(c, sm, w, heads, st, act);
            spit(c, sm, w, time);
        }
        if (w.deathTime > 0) corpseOnGround(c, w, pt);

        GeoBone jaw = c.bone("jaw_c"), head = c.bone("head_c");
        if (jaw != null && head != null) {
            Vec3 ahead = c.world(c.point(head, 0, 120, -10));
            Vec3 dir = ahead.subtract(c.world(c.point(head, 0, 128, 30))).normalize();
            MOUTH.put(
                    w.getId(),
                    new Vec3[] {
                        c.world(c.point(jaw, 0, 125.6f, 12.9f)),
                        dir,
                        c.world(c.point(c.bone("head_r"), 40, 115.8f, 25.6f)),
                        c.world(c.point(c.bone("head_l"), -40, 115.8f, 25.6f))
                    });
        }
    }

    /**
     * GeckoLib drops a finished action from one frame to the next, so the last pose is faded out.
     * Turned as quaternions: after a swing the angles of an arm can be a full turn apart.
     */
    static void fadeAction(Ctx c, Smooth sm, WitherBoss w, int act, float time) {
        if (act != WitherData.NONE) {
            sm.held.clear();
            for (String n : AnimObserverImpl.actionBones(w)) {
                GeoBone b = c.bone(n);
                if (b == null) continue;
                sm.held.put(
                        b,
                        new float[] {
                            b.getRotX(),
                            b.getRotY(),
                            b.getRotZ(),
                            b.getPosX(),
                            b.getPosY(),
                            b.getPosZ()
                        });
            }
            sm.heldAt = time;
            return;
        }
        if (sm.held.isEmpty()) return;
        float t = (time - sm.heldAt) / 20f / (float) WitherHitboxes.LET_GO;
        if (t >= 1 || t < 0) {
            sm.held.clear();
            return;
        }
        float k = 1 - (float) Mth.smoothstep(t);
        Quaternionf q = new Quaternionf(), old = new Quaternionf();
        Vector3f e = new Vector3f();
        sm.held.forEach(
                (b, o) -> {
                    old.rotationZYX(o[2], o[1], o[0]);
                    q.rotationZYX(b.getRotZ(), b.getRotY(), b.getRotX()).slerp(old, k);
                    q.getEulerAnglesZYX(e);
                    b.updateRotation(e.x, e.y, e.z);
                    b.updatePosition(
                            Mth.lerp(k, b.getPosX(), o[3]),
                            Mth.lerp(k, b.getPosY(), o[4]),
                            Mth.lerp(k, b.getPosZ(), o[5]));
                });
    }

    static float ease(float k, Smooth sm) {
        return 1f - (float) Math.pow(1f - k, sm.step);
    }

    static void flight(Ctx c, WitherBoss w, int st, int act) {
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());

        if (w.tickCount != sm.flyTick) {
            boolean first = sm.flyTick == Integer.MIN_VALUE;
            sm.flyTick = w.tickCount;
            sm.pLean = sm.lean;
            sm.pRoll = sm.roll;
            sm.pLag = sm.lag;
            sm.pTurn = sm.turn;
            float wantLean = 0, wantRoll = 0;
            if (st == WitherData.FLY && w.deathTime <= 0) {
                Vector3f v = w.getEntityData().get(WitherData.FLY_VEL);
                float yaw = w.getYRot() * Mth.DEG_TO_RAD;
                float fwd = -Mth.sin(yaw) * v.x + Mth.cos(yaw) * v.z;
                float right = -Mth.cos(yaw) * v.x - Mth.sin(yaw) * v.z;
                wantLean = Mth.clamp(fwd * 1.7f, -0.3f, 0.55f);
                wantRoll = Mth.clamp(-right * 1.3f, -0.36f, 0.36f);
                if (Float.isNaN(sm.lastYaw)) sm.lastYaw = w.getYRot();
                sm.lag += Mth.clamp((fwd - sm.lastFwd) * 12f, -0.6f, 0.6f) * 0.5f;
                sm.lastFwd = fwd;
                float rate = Mth.wrapDegrees(w.getYRot() - sm.lastYaw);
                sm.lastYaw = w.getYRot();
                sm.turn += (Mth.clamp(rate * 0.05f, -0.3f, 0.3f) - sm.turn) * 0.25f;
            } else {
                sm.lastFwd = 0;
            }
            sm.lean += (wantLean - sm.lean) * 0.14f;
            sm.roll += (wantRoll - sm.roll) * 0.14f;
            sm.lag *= 0.83f;
            if (st != WitherData.FLY) {
                sm.turn *= 0.73f;
                sm.lastYaw = Float.NaN;
            }
            if (first) {
                sm.pLean = sm.lean;
                sm.pRoll = sm.roll;
                sm.pLag = sm.lag;
                sm.pTurn = sm.turn;
            }
        }
        float pt = c.pt;
        float lean = Mth.lerp(pt, sm.pLean, sm.lean), roll = Mth.lerp(pt, sm.pRoll, sm.roll);
        float lag = Mth.lerp(pt, sm.pLag, sm.lag), turn = Mth.lerp(pt, sm.pTurn, sm.turn);
        GeoBone root = c.bone("root");
        if (root != null) {
            root.setRotX(-lean);
            root.setRotZ(roll);
        }
        if (st == WitherData.FLY && Math.abs(lean) + Math.abs(lag) > 1e-3f) {
            for (String n : new String[] {"arm_r", "arm_l"}) {
                GeoBone b = c.bone(n);
                if (b != null) b.setRotX(b.getRotX() + lean * 0.5f - lag);
            }
            for (int i = 1; i <= 3; i++) {
                GeoBone b = c.bone("tail" + i);
                if (b != null) b.setRotX(b.getRotX() + lean * 0.35f - lag * 0.6f);
            }

            for (String n : new String[] {"spine1", "spine2"}) {
                GeoBone b = c.bone(n);
                if (b != null) b.setRotX(b.getRotX() + lean * 0.12f - lag * 0.25f);
            }
        }
        if (st == WitherData.FLY && Math.abs(turn) > 1e-3f) {
            GeoBone chest = c.bone("chest"), ribs = c.bone("ribcage");
            if (chest != null) chest.setRotY(chest.getRotY() - turn * 0.6f);
            if (ribs != null) ribs.setRotY(ribs.getRotY() - turn * 0.4f);
            for (int i = 1; i <= 3; i++) {
                GeoBone b = c.bone("tail" + i);
                if (b != null) b.setRotY(b.getRotY() + turn * 0.3f);
            }
        }
    }

    static void tuck(Ctx c, WitherBoss w, float pt) {
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());
        float[] want = {
            w.getEntityData().get(WitherData.TUCK_R), w.getEntityData().get(WitherData.TUCK_L)
        };
        String[] side = {"r", "l"};
        for (int i = 0; i < 2; i++) {
            sm.tuck[i] += (want[i] - sm.tuck[i]) * ease(0.18f, sm);
            float k = sm.tuck[i];
            if (k < 0.004f) continue;
            GeoBone up = c.bone("arm_" + side[i]),
                    mid = c.bone("fore_" + side[i]),
                    hand = c.bone("hand_" + side[i]);
            if (up == null || mid == null || hand == null) continue;
            float rx = up.getRotX(),
                    ry = up.getRotY(),
                    rz = up.getRotZ(),
                    mx = mid.getRotX(),
                    my = mid.getRotY(),
                    mz = mid.getRotZ();
            try {
                Matrix3f handBefore = normalise(get3(c.matrix(hand)));
                Vector3f wr = c.pivot(hand), sh = c.pivot(up);
                float in = WitherHitboxes.TUCK_INWARD * k;
                Vector3f target =
                        new Vector3f(
                                wr.x + (sh.x - wr.x) * in,
                                wr.y + WitherHitboxes.TUCK_LIFT_PX / 16f * k,
                                wr.z);
                twoBone(c, up, mid, hand, sh, target);
                if (Float.isNaN(
                        up.getRotX()
                                + up.getRotY()
                                + up.getRotZ()
                                + mid.getRotX()
                                + mid.getRotY()
                                + mid.getRotZ())) {
                    up.updateRotation(rx, ry, rz);
                    mid.updateRotation(mx, my, mz);
                    continue;
                }
                setLocal(
                        hand,
                        new Matrix3f(normalise(get3(c.matrix(mid)))).transpose().mul(handBefore));
                float curl = WitherHitboxes.TUCK_CURL * k;
                if (curl != 0f)
                    for (int f = 0; f < 5; f++)
                        for (int j = 1; j <= 3; j++) {
                            GeoBone fb = c.bone("f" + f + "_" + j + "_" + side[i]);
                            if (fb != null) fb.setRotX(fb.getRotX() + curl);
                        }
            } catch (RuntimeException ex) {
                up.updateRotation(rx, ry, rz);
                mid.updateRotation(mx, my, mz);
            }
        }
    }

    static Matrix3f normalise(Matrix3f m) {
        return new Matrix3f(
                new Vector3f(m.m00, m.m01, m.m02).normalize(),
                new Vector3f(m.m10, m.m11, m.m12).normalize(),
                new Vector3f(m.m20, m.m21, m.m22).normalize());
    }

    static Matrix3f get3(Matrix4f m) {
        Matrix3f r = new Matrix3f();
        m.get3x3(r);
        return r;
    }

    static Matrix3f local(GeoBone b) {
        return new Matrix3f().rotateZ(b.getRotZ()).rotateY(b.getRotY()).rotateX(b.getRotX());
    }

    static void setLocal(GeoBone b, Matrix3f m) {
        float y = (float) Math.asin(Mth.clamp(-m.m02, -1f, 1f));
        float x = (float) Math.atan2(m.m12, m.m22);
        float z = (float) Math.atan2(m.m01, m.m00);
        b.updateRotation(x, y, z);
    }

    static void rotateModelSpace(Ctx c, GeoBone b, Quaternionf q) {
        Matrix3f parent =
                b.getParent() == null ? new Matrix3f() : normalise(get3(c.matrix(b.getParent())));
        Matrix3f nl =
                new Matrix3f(parent)
                        .transpose()
                        .mul(new Matrix3f().rotation(q))
                        .mul(parent)
                        .mul(local(b));
        setLocal(b, nl);
    }

    static float angle(Vector3f a, Vector3f b) {
        return (float)
                Math.acos(Mth.clamp(a.dot(b) / Math.max(1e-6f, a.length() * b.length()), -1f, 1f));
    }

    static void twoBone(Ctx c, GeoBone up, GeoBone mid, GeoBone end, Vector3f H, Vector3f T) {
        Vector3f K = c.pivot(mid), F = c.pivot(end);
        float a = K.distance(H), b = F.distance(K);
        float dist = Mth.clamp(T.distance(H), Math.abs(a - b) + 1e-3f, a + b - 1e-3f);
        Vector3f hk = new Vector3f(K).sub(H), kf = new Vector3f(F).sub(K);
        Vector3f n = new Vector3f(hk).cross(kf);
        if (n.lengthSquared() < 1e-8f) n.set(1, 0, 0);
        else n.normalize();
        float cur = angle(new Vector3f(H).sub(K), kf);
        float want =
                (float) Math.acos(Mth.clamp((a * a + b * b - dist * dist) / (2 * a * b), -1f, 1f));
        float delta = cur - want;
        if (Math.abs(delta) > 1e-4f)
            rotateModelSpace(c, mid, new Quaternionf().rotateAxis(delta, n));
        Vector3f F2 = c.pivot(end);
        Vector3f from = new Vector3f(F2).sub(H).normalize(),
                to = new Vector3f(T).sub(H).normalize();
        rotateModelSpace(c, up, new Quaternionf().rotationTo(from, to));
    }

    static void handIK(Ctx c, WitherBoss w) {
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());
        String[] side = {"r", "l"};
        for (int i = 0; i < 2; i++) {
            GeoBone up = c.bone("arm_" + side[i]),
                    mid = c.bone("fore_" + side[i]),
                    hand = c.bone("hand_" + side[i]);
            if (up == null || mid == null || hand == null) continue;
            Vec3 hw = c.world(c.pivot(hand));
            double lift = hw.y - c.pos.y;
            float want = 0f;
            if (lift < 0.85) {
                double g = WitherBrain.groundAt(w.level(), hw.x, hw.z, c.pos.y + 2.4);
                if (!Double.isNaN(g) && Math.abs(g - c.pos.y) <= 2.4) {
                    float k = (float) Mth.clamp(1.0 - (lift - 0.45) / 0.4, 0.0, 1.0);
                    want = (float) (g - c.pos.y) * k;
                }
            }
            sm.handDy[i] += (want - sm.handDy[i]) * ease(0.25f, sm);
            if (Math.abs(sm.handDy[i]) < 0.02f) continue;
            float rx = up.getRotX(),
                    ry = up.getRotY(),
                    rz = up.getRotZ(),
                    mx = mid.getRotX(),
                    my = mid.getRotY(),
                    mz = mid.getRotZ();
            try {
                Matrix3f handBefore = normalise(get3(c.matrix(hand)));
                twoBone(
                        c,
                        up,
                        mid,
                        hand,
                        c.pivot(up),
                        c.model(new Vec3(hw.x, hw.y + sm.handDy[i], hw.z)));
                if (Float.isNaN(
                        up.getRotX()
                                + up.getRotY()
                                + up.getRotZ()
                                + mid.getRotX()
                                + mid.getRotY()
                                + mid.getRotZ())) {
                    up.updateRotation(rx, ry, rz);
                    mid.updateRotation(mx, my, mz);
                    continue;
                }
                setLocal(
                        hand,
                        new Matrix3f(normalise(get3(c.matrix(mid)))).transpose().mul(handBefore));
            } catch (RuntimeException ex) {
                up.updateRotation(rx, ry, rz);
                mid.updateRotation(mx, my, mz);
            }
        }
    }

    static void hide(Ctx c, String... names) {
        for (String n : names) {
            GeoBone b = c.bone(n);
            if (b != null) {
                b.setHidden(true);
                b.setChildrenHidden(false);
            }
        }
    }

    static void aim(Ctx c, Smooth sm, WitherBoss w, int heads, int st, int act) {
        int tid = w.getEntityData().get(WitherData.TARGET);
        Entity t = tid >= 0 ? w.level().getEntity(tid) : null;
        Vector3f bv = w.getEntityData().get(WitherData.BEAM);
        boolean beamOn = WitherHitboxes.beamOn(bv, act);
        if (beamOn) {
            Vec3 now = new Vec3(bv);
            sm.beam =
                    sm.beam == null || sm.beam.distanceToSqr(now) > 40 * 40
                            ? now
                            : sm.beam.lerp(now, ease(0.3f, sm));
            BEAM.put(w.getId(), sm.beam);
        } else {
            sm.beam = null;
            BEAM.remove(w.getId());
        }
        float weight = t == null ? 0 : HeadAim.weight(st, act);
        for (int i = 0; i < heads; i++) {
            HeadAim a = sm.aims[i];
            String[] bones = HeadAim.BONES[i];
            for (int k = 0; k < bones.length; k++) {
                GeoBone b = c.bone(bones[k]);
                if (b == null) continue;
                b.setRotX(b.getRotX() + a.pitch * HeadAim.SHARE[i][k]);
                b.setRotY(b.getRotY() + a.yaw * HeadAim.SHARE[i][k]);
            }
            boolean beam = i == 0 && beamOn;
            GeoBone head = c.bone(bones[bones.length - 1]);
            float oy = 0, op = 0;
            if (head != null && (beam || weight > 0)) {
                Vector3f want = c.model(beam ? sm.beam : t.getEyePosition(c.pt)).sub(c.pivot(head));
                Vector3f fwd = normalise(get3(c.matrix(head))).transform(new Vector3f(0, 0, -1));
                oy = HeadAim.yawOf(want.x, want.z) - HeadAim.yawOf(fwd.x, fwd.z);
                op = HeadAim.pitchOf(want.x, want.y, want.z) - HeadAim.pitchOf(fwd.x, fwd.y, fwd.z);
            }
            a.follow(weight, oy, op, st == WitherData.FLY, beam, sm.step / 60f);
        }
    }

    /** A small head rears up, spits the skull and is thrown back by it. */
    static void spit(Ctx c, Smooth sm, WitherBoss w, float time) {
        int shot = w.getEntityData().get(WitherData.SHOT);
        if (shot != sm.shot) {
            sm.shot = shot;
            sm.shotAt = time;
        }
        float t = time - sm.shotAt, fire = WitherData.T_SHOT_FIRE;
        if (shot == 0 || t < 0 || t > 20) return;
        String side = WitherData.HEAD_NAMES[WitherData.id(shot)];
        GeoBone head = c.bone("head_" + side), jaw = c.bone("jaw_" + side);
        GeoBone neck = c.bone(side.equals("c") ? "neck_c3" : "neck_" + side + "2");
        if (head == null || jaw == null || neck == null) return;
        float rear = ramp(0, fire - 1, t) * (1 - ramp(fire - 0.5f, fire + 1, t));
        float push = ramp(fire - 0.5f, fire + 1, t) * (1 - ramp(fire + 1, fire + 4, t));
        float back = ramp(fire + 1, fire + 4, t) * (1 - ramp(fire + 4, 20, t));
        float open = ramp(1, fire, t) * (1 - ramp(fire + 2, 17, t));
        neck.setRotX(neck.getRotX() + 0.16f * rear - 0.2f * push + 0.14f * back);
        head.setRotX(head.getRotX() + 0.24f * rear - 0.14f * push + 0.2f * back);
        jaw.setRotX(jaw.getRotX() - 0.6f * open);
    }

    private static float ramp(float a, float b, float t) {
        return (float) Mth.smoothstep(Mth.clamp((t - a) / (b - a), 0, 1));
    }

    public static float dissolveProgress(WitherBoss w, float pt) {
        if (w.deathTime <= WitherData.T_DEATH_ANIM) return 0f;
        return Mth.clamp(
                (w.deathTime + pt - WitherData.T_DEATH_ANIM) / WitherData.T_DISSOLVE, 0f, 1f);
    }

    public static final Map<Integer, float[]> STAR = new HashMap<>();

    static float heartbeat(float phase) {
        float lub = (float) Math.exp(-Math.pow((phase - 0.06f) / 0.05f, 2));
        float dub = 0.6f * (float) Math.exp(-Math.pow((phase - 0.30f) / 0.055f, 2));
        return Math.max(lub, dub);
    }

    static void star(Ctx c, WitherBoss w, int st, int act, float pt) {
        GeoBone star = c.bone("core");
        if (star == null) return;
        float time = w.tickCount + pt;
        WitherClientFx.Track trk = WitherClientFx.TRACK.get(w.getId());
        int at = trk == null ? 0 : trk.at;
        float intensity = 1f, period = 26f;
        if (st == WitherData.BIRTH && w.deathTime <= 0) {
            int bt = WitherData.T_BIRTH - w.getInvulnerableTicks();
            float k = Mth.clamp((bt + pt - 178f) / 14f, 0f, 1f);
            intensity = 0.25f + 0.75f * k + 0.6f * Mth.sin(k * Mth.PI);
        } else if (w.deathTime > 0) {
            float d = w.deathTime + pt;
            float dk = dissolveProgress(w, pt);
            intensity =
                    d < WitherData.T_DEATH_ANIM
                            ? Mth.lerp(Mth.clamp(d / 30f, 0f, 1f), 1.2f, 0.7f)
                            : 0.7f + 2.0f * dk * dk;
            period = 34f - 20f * dk;
        } else if (act == WitherData.LASER_PREP) {
            float k = Mth.clamp((at + pt) / WitherData.T_LASER_PREP, 0f, 1f);
            intensity = 1f + 0.9f * k;
            period = 26f - 14f * k;
        } else if (act == WitherData.LASER_FIRE) {
            intensity = 2.0f;
            period = 10f;
        } else if (act == WitherData.LASER_END) {
            float k = 1f - Mth.clamp((at + pt) / 40f, 0f, 1f);
            intensity = 1f + 1f * k;
            period = 26f - 14f * k;
        } else if (act == WitherData.VOMIT) {
            intensity = 1.25f;
        }
        float pulse = heartbeat((time % period) / period);

        Matrix3f parent =
                star.getParent() == null
                        ? new Matrix3f()
                        : normalise(get3(c.matrix(star.getParent())));
        Matrix3f want =
                new Matrix3f()
                        .rotateY((time * 0.05f) % Mth.TWO_PI)
                        .rotateX(Mth.sin(time * 0.04f) * 0.12f);
        setLocal(star, new Matrix3f(parent).transpose().mul(want));
        float sc = 1f + 0.10f * pulse * Math.min(1.6f, intensity);
        boolean burst = w.deathTime > WitherData.T_STAR_BURST;
        if (burst) sc = 0.001f;
        star.updateScale(sc, sc, sc);
        star.setPosY(0f);
        star.setPosZ(0f);
        Vec3 sw = c.world(c.pivot(star));
        STAR.put(
                w.getId(),
                new float[] {
                    (float) sw.x, (float) sw.y, (float) sw.z, burst ? 0f : intensity, pulse
                });
    }

    static final class Lie {
        float pitch, roll, drop;
    }

    static final Map<Integer, Lie> LIE = new HashMap<>();

    static void corpseOnGround(Ctx c, WitherBoss w, float pt) {
        float k = Mth.clamp((w.deathTime + pt - (WitherData.T_DEATH_IMPACT - 12)) / 14f, 0f, 1f);
        if (k <= 0f) return;
        String[] names = {"head_c", "hand_r", "hand_l", "ribcage", "tail3"};
        double sx = 0, sz = 0, sy = 0, sxx = 0, szz = 0, sxz = 0, sxy = 0, szy = 0;
        int n = 0;
        for (String nm : names) {
            GeoBone b = c.bone(nm);
            if (b == null) continue;
            Vector3f mp = c.pivot(b);
            Vec3 wp = c.world(mp);
            double g = WitherBrain.groundAt(w.level(), wp.x, wp.z, c.pos.y + 3.0);
            if (Double.isNaN(g)) continue;
            double gy = Mth.clamp(g - c.pos.y, -2.5, 2.5);
            sx += mp.x;
            sz += mp.z;
            sy += gy;
            sxx += mp.x * mp.x;
            szz += mp.z * mp.z;
            sxz += mp.x * mp.z;
            sxy += mp.x * gy;
            szy += mp.z * gy;
            n++;
        }
        float wantPitch = 0, wantRoll = 0, wantDrop = 0;
        if (n >= 3) {
            double[][] A = {{n, sx, sz}, {sx, sxx, sxz}, {sz, sxz, szz}};
            double[] r = {sy, sxy, szy};
            double[] sol = solve3(A, r);
            if (sol != null) {
                wantDrop = (float) Mth.clamp(sol[0], -1.5, 1.5);
                wantRoll = (float) Mth.clamp(Math.atan(sol[1]), -0.35, 0.35);
                wantPitch = (float) Mth.clamp(Math.atan(-sol[2]), -0.35, 0.35);
            }
        }
        Lie lie = LIE.computeIfAbsent(w.getId(), q -> new Lie());
        float settle = ease(0.2f, SMOOTH.computeIfAbsent(w.getId(), q -> new Smooth()));
        lie.pitch += (wantPitch * k - lie.pitch) * settle;
        lie.roll += (wantRoll * k - lie.roll) * settle;
        lie.drop += (wantDrop * k - lie.drop) * settle;
        GeoBone root = c.bone("root");
        if (root == null) return;
        root.setRotX(root.getRotX() + lie.pitch);
        root.setRotZ(root.getRotZ() + lie.roll);
        root.setPosY(root.getPosY() + lie.drop * 16f);
    }

    static double[] solve3(double[][] A, double[] b) {
        double det =
                A[0][0] * (A[1][1] * A[2][2] - A[1][2] * A[2][1])
                        - A[0][1] * (A[1][0] * A[2][2] - A[1][2] * A[2][0])
                        + A[0][2] * (A[1][0] * A[2][1] - A[1][1] * A[2][0]);
        if (Math.abs(det) < 1e-9) return null;
        double[] x = new double[3];
        for (int i = 0; i < 3; i++) {
            double[][] m = {A[0].clone(), A[1].clone(), A[2].clone()};
            for (int r = 0; r < 3; r++) m[r][i] = b[r];
            x[i] =
                    (m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1])
                                    - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0])
                                    + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0]))
                            / det;
        }
        return x;
    }
}
