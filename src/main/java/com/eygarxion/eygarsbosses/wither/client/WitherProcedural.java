package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.constant.DataTickets;
import software.bernie.geckolib.util.RenderUtil;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;

/**
 * Client-side procedural layer on top of the baked Wither animations:
 * lost heads stay gone, the Nether Star spins in the rib cage, the heads track
 * their target, and the corpse dissolves from the claws inwards to the star.
 */
public final class WitherProcedural {
    private WitherProcedural() {}

    static final class Smooth {
        final float[] yaw = new float[3], pitch = new float[3];
        float lean, roll, lag, lastFwd, turn, lastYaw = Float.NaN;
        float pLean, pRoll, pLag, pTurn;
        int flyTick = Integer.MIN_VALUE;
        final float[] handDy = new float[2];
        final float[] tuck = new float[2];
        int lastTick = -1;
        Vec3 beam;
    }

    /** where the death laser ends (from the server, smoothed) and whether it is the thin warning line */
    public static final Map<Integer, Vec3> BEAM = new HashMap<>();

    static final Map<Integer, Smooth> SMOOTH = new HashMap<>();
    /** world mouth position of the centre head on the last frame (vomit stream) */
    public static final Map<Integer, Vec3[]> MOUTH = new HashMap<>();

    static final String[] HEAD = {"head_c", "head_r", "head_l"};
    static final String[] NECK = {"neck_c3", "neck_r2", "neck_l2"};

    static final class Ctx {
        final WitherGeoModel model;
        final Matrix4f toWorld, toModel;
        Vec3 pos;
        final float pt;

        Ctx(WitherGeoModel m, WitherBoss w, float pt) {
            this.model = m;
            this.pt = pt;
            Vec3 pos = new Vec3(Mth.lerp(pt, w.xo, w.getX()), Mth.lerp(pt, w.yo, w.getY()), Mth.lerp(pt, w.zo, w.getZ()));
            this.pos = pos;
            float yaw = Mth.rotLerp(pt, w.yBodyRotO, w.yBodyRot);
            this.toWorld = new Matrix4f().translation((float) pos.x, (float) pos.y, (float) pos.z).rotate(Axis.YP.rotationDegrees(180f - yaw));
            this.toModel = new Matrix4f(toWorld).invert();
        }

        GeoBone bone(String n) { return model.getAnimationProcessor().getBone(n); }

        Matrix4f matrix(GeoBone b) {
            ArrayDeque<GeoBone> chain = new ArrayDeque<>();
            for (GeoBone x = b; x != null; x = x.getParent()) chain.push(x);
            PoseStack ps = new PoseStack();
            for (GeoBone x : chain) RenderUtil.prepMatrixForBone(ps, x);
            return new Matrix4f(ps.last().pose());
        }

        Vector3f pivot(GeoBone b) {
            return matrix(b).transformPosition(new Vector3f(b.getPivotX() / 16f, b.getPivotY() / 16f, b.getPivotZ() / 16f));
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
        Ctx c = new Ctx(model, w, pt);
        int heads = w.getEntityData().get(WitherData.HEADS);
        int st = WitherData.id(w.getEntityData().get(WitherData.STATE));
        int act = WitherData.id(w.getEntityData().get(WitherData.ACTION));
        // bones are shared by every wither: (re)set every flag each frame
        for (GeoBone b : model.getAnimationProcessor().getRegisteredBones()) {
            if (b.isHidden()) b.setHidden(false);
            if (b.isHidingChildren()) b.setChildrenHidden(false);
        }
        if (heads < 3 && act != WitherData.LOSE_L && act != WitherData.LOSE_AIR) hide(c, "neck_l2", "head_l", "jaw_l");
        if (heads < 2 && act != WitherData.LOSE_R) hide(c, "neck_r2", "head_r", "jaw_r");
        star(c, w, st, act, pt);
        flight(c, w, st, act);
        if (w.deathTime <= 0) tuck(c, w, pt);
        if (w.deathTime <= 0 && (st == WitherData.IDLE || st == WitherData.CRAWL)) handIK(c, w);
        if (w.deathTime <= 0) aim(c, w, heads, st, act);
        if (w.deathTime > 0) corpseOnGround(c, w, pt);
        // mouth of the centre head (for the vomit stream)
        GeoBone jaw = c.bone("jaw_c");
        GeoBone head = c.bone("head_c");
        if (jaw != null && head != null) {
            Vector3f m = c.point(jaw, 0, 125.6f, 12.9f);
            Vector3f ahead = c.point(head, 0, 120, -10);
            Vector3f mb = c.point(head, 0, 128, 30);
            Vec3 mw = c.world(m);
            Vec3 dir = c.world(ahead).subtract(c.world(mb)).normalize();
            MOUTH.put(w.getId(), new Vec3[]{mw, dir});
        }
    }

    /** in the air nothing is rigid: the body tips into its movement and banks into its turns, the arms and the
     *  spine stub hang back when it speeds up and swing through when it brakes */
    static void flight(Ctx c, WitherBoss w, int st, int act) {
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());
        // stepped once per game tick from the server's own (smooth) flight velocity - the same steps as the
        // hitboxes (WitherHitboxes.flight) - then interpolated by the partial tick, so it is frame-rate independent
        if (w.tickCount != sm.flyTick) {
            boolean first = sm.flyTick == Integer.MIN_VALUE;
            sm.flyTick = w.tickCount;
            sm.pLean = sm.lean; sm.pRoll = sm.roll; sm.pLag = sm.lag; sm.pTurn = sm.turn;
            float wantLean = 0, wantRoll = 0;
            if (st == WitherData.FLY && w.deathTime <= 0) {
                org.joml.Vector3f v = w.getEntityData().get(WitherData.FLY_VEL);
                float yaw = w.getYRot() * Mth.DEG_TO_RAD;
                float fwd = -Mth.sin(yaw) * v.x + Mth.cos(yaw) * v.z;
                float right = -Mth.cos(yaw) * v.x - Mth.sin(yaw) * v.z;
                wantLean = Mth.clamp(fwd * 1.7f, -0.3f, 0.55f);
                wantRoll = Mth.clamp(-right * 1.3f, -0.36f, 0.36f);
                if (Float.isNaN(sm.lastYaw)) sm.lastYaw = w.getYRot();
                sm.lag += Mth.clamp((fwd - sm.lastFwd) * 12f, -0.6f, 0.6f) * 0.5f;      // a kick from every change of speed
                sm.lastFwd = fwd;
                float rate = Mth.wrapDegrees(w.getYRot() - sm.lastYaw);
                sm.lastYaw = w.getYRot();
                sm.turn += (Mth.clamp(rate * 0.05f, -0.3f, 0.3f) - sm.turn) * 0.25f;        // shoulders lead into a turn
            } else {
                sm.lastFwd = 0;
            }
            sm.lean += (wantLean - sm.lean) * 0.14f;
            sm.roll += (wantRoll - sm.roll) * 0.14f;
            sm.lag *= 0.83f;
            if (st != WitherData.FLY) { sm.turn *= 0.73f; sm.lastYaw = Float.NaN; }
            if (first) { sm.pLean = sm.lean; sm.pRoll = sm.roll; sm.pLag = sm.lag; sm.pTurn = sm.turn; }
        }
        float pt = c.pt;
        float lean = Mth.lerp(pt, sm.pLean, sm.lean), roll = Mth.lerp(pt, sm.pRoll, sm.roll);
        float lag = Mth.lerp(pt, sm.pLag, sm.lag), turn = Mth.lerp(pt, sm.pTurn, sm.turn);
        GeoBone root = c.bone("root");
        if (root != null) {
            // 'root' rotation is not keyed by any animation: set it absolutely (never add)
            root.setRotX(-lean);
            root.setRotZ(roll);
        }
        if (st == WitherData.FLY && Math.abs(lean) + Math.abs(lag) > 1e-3f) {
            for (String n : new String[]{"arm_r", "arm_l"}) {
                GeoBone b = c.bone(n);
                if (b != null) b.setRotX(b.getRotX() + lean * 0.5f - lag);
            }
            for (int i = 1; i <= 3; i++) {
                GeoBone b = c.bone("tail" + i);
                if (b != null) b.setRotX(b.getRotX() + lean * 0.35f - lag * 0.6f);
            }
            // the lower spine follows the chest late
            for (String n : new String[]{"spine1", "spine2"}) {
                GeoBone b = c.bone(n);
                if (b != null) b.setRotX(b.getRotX() + lean * 0.12f - lag * 0.25f);
            }
        }
        if (st == WitherData.FLY && Math.abs(turn) > 1e-3f) {
            // rotY sign: positive = towards the model's left; a right turn (yaw rising) needs the chest to its right
            GeoBone chest = c.bone("chest"), ribs = c.bone("ribcage");
            if (chest != null) chest.setRotY(chest.getRotY() - turn * 0.6f);
            if (ribs != null) ribs.setRotY(ribs.getRotY() - turn * 0.4f);
            for (int i = 1; i <= 3; i++) {
                GeoBone b = c.bone("tail" + i);
                if (b != null) b.setRotY(b.getRotY() + turn * 0.3f);
            }
        }
    }

    // ------------------------------------------------------------------ arms drawn up near the ground (flight)
    /** the server decides how far each arm is drawn up (WitherData.TUCK_R/L, from the ground under the hands);
     *  here the same IK as the hitboxes: the wrist rises, the elbow bends in the arm's own plane, the palm keeps
     *  its angle, the fingers curl a little. Eased between the (every few ticks) data updates. */
    static void tuck(Ctx c, WitherBoss w, float pt) {
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());
        float[] want = {w.getEntityData().get(WitherData.TUCK_R), w.getEntityData().get(WitherData.TUCK_L)};
        String[] side = {"r", "l"};
        for (int i = 0; i < 2; i++) {
            sm.tuck[i] += (want[i] - sm.tuck[i]) * 0.18f;
            float k = sm.tuck[i];
            if (k < 0.004f) continue;
            GeoBone up = c.bone("arm_" + side[i]), mid = c.bone("fore_" + side[i]), hand = c.bone("hand_" + side[i]);
            if (up == null || mid == null || hand == null) continue;
            float rx = up.getRotX(), ry = up.getRotY(), rz = up.getRotZ(), mx = mid.getRotX(), my = mid.getRotY(), mz = mid.getRotZ();
            try {
                Matrix3f handBefore = normalise(get3(c.matrix(hand)));
                Vector3f wr = c.pivot(hand), sh = c.pivot(up);
                float in = com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes.TUCK_INWARD * k;
                Vector3f target = new Vector3f(wr.x + (sh.x - wr.x) * in, wr.y + com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes.TUCK_LIFT_PX / 16f * k, wr.z);
                twoBone(c, up, mid, hand, sh, target);
                if (Float.isNaN(up.getRotX() + up.getRotY() + up.getRotZ() + mid.getRotX() + mid.getRotY() + mid.getRotZ())) {
                    up.updateRotation(rx, ry, rz); mid.updateRotation(mx, my, mz);
                    continue;
                }
                setLocal(hand, new Matrix3f(normalise(get3(c.matrix(mid)))).transpose().mul(handBefore));
                float curl = com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes.TUCK_CURL * k;
                if (curl != 0f) for (int f = 0; f < 5; f++) for (int j = 1; j <= 3; j++) {
                    GeoBone fb = c.bone("f" + f + "_" + j + "_" + side[i]);
                    if (fb != null) fb.setRotX(fb.getRotX() + curl);
                }
            } catch (RuntimeException ex) {
                up.updateRotation(rx, ry, rz); mid.updateRotation(mx, my, mz);
            }
        }
    }

    // ------------------------------------------------------------------ hands on uneven ground
    static Matrix3f normalise(Matrix3f m) {
        return new Matrix3f(new Vector3f(m.m00, m.m01, m.m02).normalize(), new Vector3f(m.m10, m.m11, m.m12).normalize(), new Vector3f(m.m20, m.m21, m.m22).normalize());
    }

    static Matrix3f get3(Matrix4f m) { Matrix3f r = new Matrix3f(); m.get3x3(r); return r; }

    static Matrix3f local(GeoBone b) { return new Matrix3f().rotateZ(b.getRotZ()).rotateY(b.getRotY()).rotateX(b.getRotX()); }

    static void setLocal(GeoBone b, Matrix3f m) {
        float y = (float) Math.asin(Mth.clamp(-m.m02, -1f, 1f));
        float x = (float) Math.atan2(m.m12, m.m22);
        float z = (float) Math.atan2(m.m01, m.m00);
        b.updateRotation(x, y, z);
    }

    static void rotateModelSpace(Ctx c, GeoBone b, org.joml.Quaternionf q) {
        Matrix3f parent = b.getParent() == null ? new Matrix3f() : normalise(get3(c.matrix(b.getParent())));
        Matrix3f nl = new Matrix3f(parent).transpose().mul(new Matrix3f().rotation(q)).mul(parent).mul(local(b));
        setLocal(b, nl);
    }

    static float angle(Vector3f a, Vector3f b) {
        return (float) Math.acos(Mth.clamp(a.dot(b) / Math.max(1e-6f, a.length() * b.length()), -1f, 1f));
    }

    /** analytic two-bone IK (law of cosines): bend the elbow, then swing the upper arm, so the wrist reaches T */
    static void twoBone(Ctx c, GeoBone up, GeoBone mid, GeoBone end, Vector3f H, Vector3f T) {
        Vector3f K = c.pivot(mid), F = c.pivot(end);
        float a = K.distance(H), b = F.distance(K);
        float dist = Mth.clamp(T.distance(H), Math.abs(a - b) + 1e-3f, a + b - 1e-3f);
        Vector3f hk = new Vector3f(K).sub(H), kf = new Vector3f(F).sub(K);
        Vector3f n = new Vector3f(hk).cross(kf);
        if (n.lengthSquared() < 1e-8f) n.set(1, 0, 0); else n.normalize();
        float cur = angle(new Vector3f(H).sub(K), kf);
        float want = (float) Math.acos(Mth.clamp((a * a + b * b - dist * dist) / (2 * a * b), -1f, 1f));
        float delta = cur - want;
        if (Math.abs(delta) > 1e-4f) rotateModelSpace(c, mid, new org.joml.Quaternionf().rotateAxis(delta, n));
        Vector3f F2 = c.pivot(end);
        Vector3f from = new Vector3f(F2).sub(H).normalize(), to = new Vector3f(T).sub(H).normalize();
        rotateModelSpace(c, up, new org.joml.Quaternionf().rotationTo(from, to));
    }

    /** a hand that is down on the ground follows the real ground under it (steps, slopes, holes it has blasted):
     *  the arm is re-solved so the wrist sits on the block below, the palm keeps the flat pose of the animation.
     *  Hands that are in the air (the swing of a step, an attack) are left alone. */
    static void handIK(Ctx c, WitherBoss w) {
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());
        String[] side = {"r", "l"};
        for (int i = 0; i < 2; i++) {
            GeoBone up = c.bone("arm_" + side[i]), mid = c.bone("fore_" + side[i]), hand = c.bone("hand_" + side[i]);
            if (up == null || mid == null || hand == null) continue;
            Vec3 hw = c.world(c.pivot(hand));
            double lift = hw.y - c.pos.y;                                   // wrist above the Wither's own floor
            float want = 0f;
            if (lift < 0.85) {
                double g = com.eygarxion.eygarsbosses.wither.boss.WitherBrain.groundAt(w.level(), hw.x, hw.z, c.pos.y + 2.4);
                if (!Double.isNaN(g) && Math.abs(g - c.pos.y) <= 2.4) {
                    float k = (float) Mth.clamp(1.0 - (lift - 0.45) / 0.4, 0.0, 1.0);    // fades out as the hand lifts
                    want = (float) (g - c.pos.y) * k;
                }
            }
            sm.handDy[i] += (want - sm.handDy[i]) * 0.25f;
            if (Math.abs(sm.handDy[i]) < 0.02f) continue;
            float rx = up.getRotX(), ry = up.getRotY(), rz = up.getRotZ(), mx = mid.getRotX(), my = mid.getRotY(), mz = mid.getRotZ();
            try {
                Matrix3f handBefore = normalise(get3(c.matrix(hand)));
                twoBone(c, up, mid, hand, c.pivot(up), c.model(new Vec3(hw.x, hw.y + sm.handDy[i], hw.z)));
                if (Float.isNaN(up.getRotX() + up.getRotY() + up.getRotZ() + mid.getRotX() + mid.getRotY() + mid.getRotZ())) {
                    up.updateRotation(rx, ry, rz); mid.updateRotation(mx, my, mz);
                    continue;
                }
                setLocal(hand, new Matrix3f(normalise(get3(c.matrix(mid)))).transpose().mul(handBefore));
            } catch (RuntimeException ex) {
                // keep the animated arm rather than a half-solved one
                up.updateRotation(rx, ry, rz);
                mid.updateRotation(mx, my, mz);
            }
        }
    }

    static void hide(Ctx c, String... names) {
        for (String n : names) {
            GeoBone b = c.bone(n);
            if (b != null) { b.setHidden(true); b.setChildrenHidden(false); }
        }
    }

    static float yawOf(Vector3f v) { return (float) Math.atan2(-v.x, -v.z); }
    static float pitchOf(Vector3f v) { return (float) Math.atan2(v.y, Math.sqrt(v.x * v.x + v.z * v.z)); }

    static Matrix3f rot3(Matrix4f m) {
        Matrix3f r = new Matrix3f();
        m.get3x3(r);
        Vector3f c0 = new Vector3f(r.m00, r.m01, r.m02).normalize();
        Vector3f c1 = new Vector3f(r.m10, r.m11, r.m12).normalize();
        Vector3f c2 = new Vector3f(r.m20, r.m21, r.m22).normalize();
        return new Matrix3f(c0, c1, c2);
    }

    static void aim(Ctx c, WitherBoss w, int heads, int st, int act) {
        Smooth sm = SMOOTH.computeIfAbsent(w.getId(), k -> new Smooth());
        int tid = w.getEntityData().get(WitherData.TARGET);
        Entity t = tid >= 0 ? w.level().getEntity(tid) : null;
        float weight = 0f;
        if (st == WitherData.IDLE || st == WitherData.CRAWL || st == WitherData.FLY) {
            weight = switch (act) {
                case WitherData.NONE -> 1f;
                case WitherData.CLAW_R, WitherData.CLAW_L, WitherData.SLAM, WitherData.DASH_LAND, WitherData.FLY_CLAW_R, WitherData.FLY_CLAW_L -> 0.4f;
                default -> 0f;
            };
        }
        // the death laser: the head does not look at the player, it looks where the server says the beam ends
        org.joml.Vector3f bv = w.getEntityData().get(WitherData.BEAM);
        boolean beamOn = bv.y > WitherData.BEAM_NONE + 1 && (act == WitherData.LASER_PREP || act == WitherData.LASER_FIRE);
        if (beamOn) {
            Vec3 now = new Vec3(bv.x, bv.y, bv.z);
            sm.beam = sm.beam == null || sm.beam.distanceToSqr(now) > 40 * 40 ? now : sm.beam.lerp(now, 0.3);
            BEAM.put(w.getId(), sm.beam);
        } else {
            sm.beam = null;
            BEAM.remove(w.getId());
        }
        for (int i = 0; i < 3; i++) {
            if ((i == 1 && heads < 2) || (i == 2 && heads < 3)) continue;
            GeoBone head = c.bone(HEAD[i]);
            if (head == null) continue;
            float wy = 0, wp = 0;
            boolean laser = i == 0 && beamOn;
            float hw = st == WitherData.FLY ? (i == 0 ? 0.8f : 0.45f) : 1f;
            if (laser) {
                Vector3f hp = c.pivot(head);
                Vector3f want = c.model(sm.beam).sub(hp, new Vector3f()).normalize();
                Vector3f fwd = rot3(c.matrix(head)).transform(new Vector3f(0, 0, -1));
                wy = Mth.clamp(Mth.wrapDegrees((yawOf(want) - yawOf(fwd)) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD, -1.3f, 1.3f);
                wp = Mth.clamp(pitchOf(want) - pitchOf(fwd), -1.0f, 0.6f);
                sm.yaw[i] += Mth.clamp(wy / 0.7f - sm.yaw[i], -0.14f, 0.14f);
                sm.pitch[i] += Mth.clamp(wp / 0.7f - sm.pitch[i], -0.1f, 0.1f);
                head.setRotY(head.getRotY() + sm.yaw[i] * 0.5f);
                head.setRotX(head.getRotX() + sm.pitch[i] * 0.7f);
                // the whole neck turns with it (a head alone could not sweep that far)
                for (String nn : new String[]{"neck_c1", "neck_c2", "neck_c3"}) {
                    GeoBone nb = c.bone(nn);
                    if (nb != null) nb.setRotY(nb.getRotY() + sm.yaw[i] * 0.2f / 1.2f * 1.0f);
                }
                continue;
            }
            if (t != null && weight > 0) {
                Vector3f hp = c.pivot(head);
                Vector3f tp = c.model(t.getEyePosition());
                Vector3f want = tp.sub(hp, new Vector3f()).normalize();
                Vector3f fwd = rot3(c.matrix(head)).transform(new Vector3f(0, 0, -1));
                wy = Mth.wrapDegrees((yawOf(want) - yawOf(fwd)) * Mth.RAD_TO_DEG) * Mth.DEG_TO_RAD;
                wp = pitchOf(want) - pitchOf(fwd);
                if (Math.abs(wy) > 1.5f) { wy = 0; wp = 0; }
                // side heads look a little outwards, each keeps its own character
                wy = Mth.clamp(wy, -0.8f, 0.8f) * weight * hw;
                wp = Mth.clamp(wp, -0.6f, 0.5f) * weight * hw;
            }
            sm.yaw[i] += Mth.clamp(wy - sm.yaw[i], -0.06f, 0.06f);
            sm.pitch[i] += Mth.clamp(wp - sm.pitch[i], -0.05f, 0.05f);
            head.setRotY(head.getRotY() + sm.yaw[i] * 0.7f);
            head.setRotX(head.getRotX() + sm.pitch[i] * 0.7f);
            GeoBone neck = c.bone(NECK[i]);
            if (neck != null) {
                neck.setRotY(neck.getRotY() + sm.yaw[i] * 0.3f);
                neck.setRotX(neck.getRotX() + sm.pitch[i] * 0.3f);
            }
        }
    }

    public static float dissolveProgress(WitherBoss w, float pt) {
        if (w.deathTime <= WitherData.T_DEATH_ANIM) return 0f;
        return Mth.clamp((w.deathTime + pt - WitherData.T_DEATH_ANIM) / WitherData.T_DISSOLVE, 0f, 1f);
    }

    // ================================================================== the Nether Star
    /** star world position, brightness (1 = resting) and heartbeat pulse (0..1) of the last frame, for the glow */
    public static final Map<Integer, float[]> STAR = new HashMap<>();

    /** a heartbeat: a strong beat and a softer second one, then rest */
    static float heartbeat(float phase) {
        float lub = (float) Math.exp(-Math.pow((phase - 0.06f) / 0.05f, 2));
        float dub = 0.6f * (float) Math.exp(-Math.pow((phase - 0.30f) / 0.055f, 2));
        return Math.max(lub, dub);
    }

    /** the star floats upright in the rib cage (whatever the body does), turns slowly, beats like a heart; it
     *  burns brighter and beats faster while the laser charges and fires, and in the dying corpse */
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
            intensity = d < WitherData.T_DEATH_ANIM ? Mth.lerp(Mth.clamp(d / 30f, 0f, 1f), 1.2f, 0.7f) : 0.7f + 2.0f * dk * dk;
            period = 34f - 20f * dk;
        } else if (act == WitherData.LASER_PREP) {
            float k = Mth.clamp((at + pt) / WitherData.T_LASER_PREP, 0f, 1f);
            intensity = 1f + 0.9f * k; period = 26f - 14f * k;
        } else if (act == WitherData.LASER_FIRE) {
            intensity = 2.0f; period = 10f;
        } else if (act == WitherData.LASER_END) {
            float k = 1f - Mth.clamp((at + pt) / 40f, 0f, 1f);
            intensity = 1f + 1f * k; period = 26f - 14f * k;
        } else if (act == WitherData.VOMIT) {
            intensity = 1.25f;
        }
        float pulse = heartbeat((time % period) / period);
        // upright: undo the rib cage's own rotation, then spin about the vertical and wobble a little
        Matrix3f parent = star.getParent() == null ? new Matrix3f() : normalise(get3(c.matrix(star.getParent())));
        Matrix3f want = new Matrix3f().rotateY((time * 0.05f) % Mth.TWO_PI).rotateX(Mth.sin(time * 0.04f) * 0.12f);
        setLocal(star, new Matrix3f(parent).transpose().mul(want));
        float sc = 1f + 0.10f * pulse * Math.min(1.6f, intensity);
        boolean burst = w.deathTime > WitherData.T_STAR_BURST;
        if (burst) sc = 0.001f;            // it has burst free: the item is lying on the ground now
        star.updateScale(sc, sc, sc);
        star.setPosY(0f);
        star.setPosZ(0f);
        Vec3 sw = c.world(c.pivot(star));
        STAR.put(w.getId(), new float[]{(float) sw.x, (float) sw.y, (float) sw.z, burst ? 0f : intensity, pulse});
    }

    // ================================================================== the corpse on uneven ground
    static final class Lie { float pitch, roll, drop; }

    static final Map<Integer, Lie> LIE = new HashMap<>();

    /** as it falls and while it lies there the body follows the ground under head, hands, chest and spine:
     *  tipped and rolled to the best fitting plane and moved to it, so nothing floats and nothing sinks in */
    static void corpseOnGround(Ctx c, WitherBoss w, float pt) {
        float k = Mth.clamp((w.deathTime + pt - (WitherData.T_DEATH_IMPACT - 12)) / 14f, 0f, 1f);
        if (k <= 0f) return;
        String[] names = {"head_c", "hand_r", "hand_l", "ribcage", "tail3"};
        double sx = 0, sz = 0, sy = 0, sxx = 0, szz = 0, sxz = 0, sxy = 0, szy = 0;
        int n = 0;
        for (String nm : names) {
            GeoBone b = c.bone(nm);
            if (b == null) continue;
            Vector3f mp = c.pivot(b);                         // model space, blocks
            Vec3 wp = c.world(mp);
            double g = com.eygarxion.eygarsbosses.wither.boss.WitherBrain.groundAt(w.level(), wp.x, wp.z, c.pos.y + 3.0);
            if (Double.isNaN(g)) continue;
            double gy = Mth.clamp(g - c.pos.y, -2.5, 2.5);    // ground height there, relative to the body's own floor
            sx += mp.x; sz += mp.z; sy += gy; sxx += mp.x * mp.x; szz += mp.z * mp.z; sxz += mp.x * mp.z; sxy += mp.x * gy; szy += mp.z * gy;
            n++;
        }
        float wantPitch = 0, wantRoll = 0, wantDrop = 0;
        if (n >= 3) {
            // least squares plane y = a + b x + c z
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
        lie.pitch += (wantPitch * k - lie.pitch) * 0.2f;
        lie.roll += (wantRoll * k - lie.roll) * 0.2f;
        lie.drop += (wantDrop * k - lie.drop) * 0.2f;
        GeoBone root = c.bone("root");
        if (root == null) return;
        root.setRotX(root.getRotX() + lie.pitch);              // flight() has just set root's rotation absolutely
        root.setRotZ(root.getRotZ() + lie.roll);
        root.setPosY(root.getPosY() + lie.drop * 16f);         // root position is keyed by the death animation
    }

    static double[] solve3(double[][] A, double[] b) {
        double det = A[0][0] * (A[1][1] * A[2][2] - A[1][2] * A[2][1]) - A[0][1] * (A[1][0] * A[2][2] - A[1][2] * A[2][0]) + A[0][2] * (A[1][0] * A[2][1] - A[1][1] * A[2][0]);
        if (Math.abs(det) < 1e-9) return null;
        double[] x = new double[3];
        for (int i = 0; i < 3; i++) {
            double[][] m = {A[0].clone(), A[1].clone(), A[2].clone()};
            for (int r = 0; r < 3; r++) m[r][i] = b[r];
            x[i] = (m[0][0] * (m[1][1] * m[2][2] - m[1][2] * m[2][1]) - m[0][1] * (m[1][0] * m[2][2] - m[1][2] * m[2][0]) + m[0][2] * (m[1][0] * m[2][1] - m[1][1] * m[2][0])) / det;
        }
        return x;
    }
}
