package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.EygarsWither;
import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.boss.WitherAccess;
import com.eygarxion.eygarsbosses.wither.boss.WitherBrain;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes;
import com.eygarxion.eygarsbosses.wither.boss.WitherPoses;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import org.joml.Vector3f;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class WitherClientFx {
    private WitherClientFx() {}

    static final class Track {
        int state = Integer.MIN_VALUE, action = Integer.MIN_VALUE, shot = 0, heads = 3;
        int st, at, shotT = -1;
    }

    static final Map<Integer, Track> TRACK = new HashMap<>();
    static final DustParticleOptions POISON =
            new DustParticleOptions(new Vector3f(0.12f, 0.1f, 0.12f), 2.2f);
    static final DustParticleOptions POISON_GREEN =
            new DustParticleOptions(new Vector3f(0.18f, 0.22f, 0.12f), 1.6f);

    static Vec3 at(WitherBoss w, float[] p) {
        return WitherBrain.modelToWorld(w, p, w.getYRot());
    }

    static void local(WitherBoss w, SoundEvent ev, float vol, float pitch) {
        w.level()
                .playLocalSound(
                        w.getX(), w.getY(), w.getZ(), ev, SoundSource.HOSTILE, vol, pitch, false);
    }

    static void shake(WitherBoss w, float s) {
        var p = Minecraft.getInstance().player;
        if (p == null) return;
        float f = (float) Math.max(0, 1.0 - p.distanceTo(w) / 60.0);
        CameraShake.add(s * f * f);
    }

    static BlockState ground(Level lv, Vec3 p) {
        BlockState bs = lv.getBlockState(BlockPos.containing(p.x, p.y - 0.5, p.z));
        return bs.isAir() ? Blocks.SOUL_SOIL.defaultBlockState() : bs;
    }

    static void burst(Level lv, Vec3 c, double r, int n, double up) {
        BlockState bs = ground(lv, c);
        RandomSource rnd = lv.random;
        for (int i = 0; i < n; i++) {
            double a = rnd.nextDouble() * Math.PI * 2, rr = rnd.nextDouble() * r;
            lv.addParticle(
                    new BlockParticleOption(ParticleTypes.BLOCK, bs),
                    c.x + Math.cos(a) * rr,
                    c.y + 0.1,
                    c.z + Math.sin(a) * rr,
                    Math.cos(a) * 0.3,
                    up * (0.5 + rnd.nextDouble()),
                    Math.sin(a) * 0.3);
            if (i % 3 == 0)
                lv.addParticle(
                        ParticleTypes.LARGE_SMOKE,
                        c.x + Math.cos(a) * rr,
                        c.y + 0.3,
                        c.z + Math.sin(a) * rr,
                        0,
                        0.05,
                        0);
        }
    }

    static void ring(WitherBoss w, Vec3 c, double r, int life) {
        CameraShake.ring(c, r, life);
    }

    private static final class Sample {
        final String bone;
        final float x, y, z;
        final int order;
        int idx = -2;

        Sample(String b, float x, float y, float z, int o) {
            bone = b;
            this.x = x;
            this.y = y;
            this.z = z;
            order = o;
        }
    }

    private static List<Sample> samples;

    private static List<Sample> samples() {
        if (samples != null) return samples;
        samples = new ArrayList<>();
        try (InputStream in =
                WitherClientFx.class.getResourceAsStream(
                        "/assets/eygars_wither/rig/wither_dissolve_points.json")) {
            if (in != null) {
                JsonArray arr =
                        JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                                .getAsJsonArray();
                for (JsonElement el : arr) {
                    JsonObject o = el.getAsJsonObject();
                    JsonArray q = o.getAsJsonArray("p");
                    samples.add(
                            new Sample(
                                    o.get("b").getAsString(),
                                    q.get(0).getAsFloat(),
                                    q.get(1).getAsFloat(),
                                    q.get(2).getAsFloat(),
                                    o.get("o").getAsInt()));
                }
            }
        } catch (Exception ex) {
            EygarsWither.LOG.warn("wither dissolve points could not be read", ex);
        }
        return samples;
    }

    static final DustParticleOptions ASH_DARK =
            new DustParticleOptions(new Vector3f(0.09f, 0.08f, 0.11f), 1.8f);
    static final DustParticleOptions SPARK =
            new DustParticleOptions(new Vector3f(0.75f, 0.88f, 1.0f), 0.9f);

    static void deathFx(WitherBoss w, Level lv, RandomSource rnd, int amt) {
        int t = w.deathTime;

        if (t == 2) {
            local(w, SoundEvents.WITHER_AMBIENT, 6f, 0.45f);
            local(w, SoundEvents.RAVAGER_ROAR, 4f, 0.5f);
        }
        if (t > 6 && t < 28) shake(w, 0.12f);
        if (t == 14) local(w, SoundEvents.WITHER_HURT, 5f, 0.4f);

        if (t == WitherData.T_DEATH_IMPACT) {
            Vec3[] m = WitherProcedural.MOUTH.get(w.getId());
            Vec3 h = m != null ? m[0] : at(w, WitherPoses.MOUTH_C);
            double g = WitherBrain.groundAt(lv, h.x, h.z, w.getY() + 3);
            Vec3 hit = new Vec3(h.x, Double.isNaN(g) ? w.getY() : g, h.z);
            burst(lv, hit, 2.6, 30 * (amt + 1), 0.45);
            burst(lv, w.position(), 3.5, 18 * (amt + 1), 0.3);
            shake(w, 0.55f);
            local(w, SoundEvents.WITHER_BREAK_BLOCK, 3.5f, 0.45f);
            local(w, SoundEvents.SKELETON_DEATH, 4f, 0.35f);
        }

        float dk = WitherProcedural.dissolveProgress(w, 0f);
        if (dk > 0f && dk < 1f) {
            WitherHitboxes hb = w instanceof WitherAccess iw ? iw.eygarsWither$hitboxes() : null;
            List<Sample> ss = samples();
            if (hb != null && !ss.isEmpty()) {
                float a = dk * 262f, rim = 14f;
                int budget = 3 + 2 * amt, tries = 40;
                while (budget > 0 && tries-- > 0) {
                    Sample sp = ss.get(rnd.nextInt(ss.size()));
                    if (sp.order <= a || sp.order > a + rim) continue;
                    if (sp.idx == -2) sp.idx = hb.bone(sp.bone);
                    Vec3 p = hb.world(sp.idx, sp.x, sp.y, sp.z);
                    if (p == null) break;
                    budget--;
                    lv.addParticle(
                            ParticleTypes.LARGE_SMOKE,
                            p.x,
                            p.y,
                            p.z,
                            rnd.nextGaussian() * 0.01,
                            0.035,
                            rnd.nextGaussian() * 0.01);
                    lv.addParticle(
                            ASH_DARK,
                            p.x + rnd.nextGaussian() * 0.2,
                            p.y,
                            p.z + rnd.nextGaussian() * 0.2,
                            0,
                            0.01,
                            0);
                    if (rnd.nextFloat() < 0.5f)
                        lv.addParticle(
                                ParticleTypes.WHITE_ASH,
                                p.x,
                                p.y,
                                p.z,
                                rnd.nextGaussian() * 0.04,
                                0.06,
                                rnd.nextGaussian() * 0.04);
                    if (rnd.nextFloat() < 0.25f) lv.addParticle(SPARK, p.x, p.y, p.z, 0, 0.03, 0);
                }
            }
            if (t % 12 == 0)
                local(w, SoundEvents.BONE_BLOCK_BREAK, 1.8f, 0.5f + rnd.nextFloat() * 0.2f);
            if (t % 16 == 0) local(w, SoundEvents.FIRE_EXTINGUISH, 1.0f, 0.4f);
        }

        float[] st = WitherProcedural.STAR.get(w.getId());
        if (st != null && dk > 0.3f && rnd.nextFloat() < dk * 0.5f)
            lv.addParticle(
                    ParticleTypes.END_ROD,
                    st[0] + rnd.nextGaussian() * 0.3,
                    st[1] + rnd.nextGaussian() * 0.3,
                    st[2] + rnd.nextGaussian() * 0.3,
                    0,
                    0.02,
                    0);

        if (t == WitherData.T_STAR_BURST - 14 && st != null)
            local(w, SoundEvents.BEACON_ACTIVATE, 3f, 1.6f);
        if (t == WitherData.T_STAR_BURST && st != null) {
            lv.addParticle(ParticleTypes.FLASH, st[0], st[1], st[2], 0, 0, 0);
            for (int i = 0; i < 40; i++)
                lv.addParticle(
                        ParticleTypes.END_ROD,
                        st[0],
                        st[1],
                        st[2],
                        rnd.nextGaussian() * 0.22,
                        rnd.nextGaussian() * 0.22,
                        rnd.nextGaussian() * 0.22);
            for (int i = 0; i < 16; i++)
                lv.addParticle(
                        SPARK,
                        st[0],
                        st[1],
                        st[2],
                        rnd.nextGaussian() * 0.3,
                        rnd.nextGaussian() * 0.3,
                        rnd.nextGaussian() * 0.3);
            local(w, SoundEvents.AMETHYST_BLOCK_RESONATE, 4f, 0.7f);
            local(w, SoundEvents.BEACON_DEACTIVATE, 3f, 1.4f);
            shake(w, 0.35f);
        }
    }

    public static void tick(WitherBoss w) {
        Level lv = w.level();
        RandomSource rnd = lv.random;
        int amt = WitherConfig.ci(WitherConfig.PARTICLE_AMOUNT, 1);
        Track tr = TRACK.computeIfAbsent(w.getId(), k -> new Track());
        int sp = w.getEntityData().get(WitherData.STATE),
                ap = w.getEntityData().get(WitherData.ACTION);
        if (sp != tr.state) {
            tr.state = sp;
            tr.st = 0;
        } else tr.st++;
        if (ap != tr.action) {
            tr.action = ap;
            tr.at = 0;
        } else tr.at++;
        int st = WitherData.id(sp), act = WitherData.id(ap);
        int heads = w.getEntityData().get(WitherData.HEADS);

        if (w.deathTime > 0) {
            deathFx(w, lv, rnd, amt);
            return;
        }

        if (st == WitherData.BIRTH) {
            int t = WitherData.T_BIRTH - w.getInvulnerableTicks();
            CameraShake.add(
                    0.04f
                            + 0.2f
                                    * Math.min(1f, t / 150f)
                                    * (float)
                                            Math.max(
                                                    0,
                                                    1
                                                            - (Minecraft.getInstance().player
                                                                            != null
                                                                    ? Minecraft.getInstance()
                                                                                    .player
                                                                                    .distanceTo(w)
                                                                            / 60.0
                                                                    : 1)));

            if (t < 150 && t % 6 == 0) burst(lv, w.position(), 3.5, 3 * (amt + 1), 0.25);
            if (t % 3 == 0) {
                double rr = 27 * Math.min(1.0, t / 170.0);
                for (int i = 0; i < 2 * (amt + 1); i++) {
                    double a = rnd.nextDouble() * Math.PI * 2,
                            r = rr * (0.85 + 0.15 * rnd.nextDouble());
                    lv.addParticle(
                            ParticleTypes.SOUL,
                            w.getX() + Math.cos(a) * r,
                            w.getY() + 0.2,
                            w.getZ() + Math.sin(a) * r,
                            0,
                            0.06 + rnd.nextDouble() * 0.08,
                            0);
                }
            }
            if (t == 60 || t == 100) {
                Vec3 h = at(w, t == 60 ? new float[] {72, 0, -88} : new float[] {-72, 0, -88});
                burst(lv, h, 2.5, 20 * (amt + 1), 0.6);
                shake(w, 0.8f);
            }
            if (t == 89) {
                burst(lv, w.position().add(0, 1.5, 0), 2, 25 * (amt + 1), 0.7);
                shake(w, 1.0f);
            }
            if (t > 120 && t < 176 && t % 8 == 0) burst(lv, w.position(), 4.5, 6 * (amt + 1), 0.5);
            if (t == 205) shake(w, 0.6f);

            if (t > 150 && t < 206 && t % 2 == 0) {
                BlockState bs = ground(lv, w.position());
                for (int i = 0; i < 2 * (amt + 1); i++)
                    lv.addParticle(
                            new BlockParticleOption(ParticleTypes.BLOCK, bs),
                            w.getX() + rnd.nextGaussian() * 2.2,
                            w.getY() + 2.5 + rnd.nextDouble() * 4.5,
                            w.getZ() + rnd.nextGaussian() * 1.6,
                            0,
                            -0.1,
                            0);
            }

            if (t == 180) {
                Vec3 s0 = at(w, WitherPoses.STAR);
                for (int i = 0; i < 50; i++)
                    lv.addParticle(
                            ParticleTypes.END_ROD,
                            s0.x,
                            s0.y,
                            s0.z,
                            rnd.nextGaussian() * 0.2,
                            rnd.nextGaussian() * 0.2,
                            rnd.nextGaussian() * 0.2);
                local(w, SoundEvents.BEACON_ACTIVATE, 4f, 1.2f);
            }
            return;
        }

        if (st == WitherData.CRAWL && act == WitherData.NONE) {
            int half = WitherPoses.CRAWL_CYCLE_TICKS / 2;
            if (tr.st % half == 0 && tr.st > 0) {
                boolean right = (tr.st / half) % 2 == 0;
                Vec3 h = at(w, right ? WitherPoses.HAND_R : WitherPoses.HAND_L);
                Vec3 g = new Vec3(h.x, w.getY(), h.z);
                burst(lv, g, 1.6, 10 * (amt + 1), 0.25);
                local(w, SoundEvents.RAVAGER_STEP, 2.5f, 0.45f);
                local(w, SoundEvents.SKELETON_STEP, 2f, 0.4f);
                shake(w, 0.18f);
            }
        }

        int shot = w.getEntityData().get(WitherData.SHOT);
        if (shot != tr.shot) {
            tr.shot = shot;
            tr.shotT = 0;
        }
        if (tr.shotT >= 0) {
            if (tr.shotT == WitherData.T_SHOT_FIRE) {
                int h = WitherData.id(shot);
                boolean air = st == WitherData.FLY || st == WitherData.FALL;
                Vec3 m =
                        at(
                                w,
                                h == 0
                                        ? WitherPoses.MOUTH_C
                                        : h == 1
                                                ? (air
                                                        ? WitherPoses.MOUTH_R_FLY
                                                        : WitherPoses.MOUTH_R)
                                                : (air
                                                        ? WitherPoses.MOUTH_L_FLY
                                                        : WitherPoses.MOUTH_L));
                for (int i = 0; i < 8; i++)
                    lv.addParticle(
                            ParticleTypes.LARGE_SMOKE,
                            m.x,
                            m.y,
                            m.z,
                            rnd.nextGaussian() * 0.05,
                            0.05,
                            rnd.nextGaussian() * 0.05);
                tr.shotT = -1;
            } else tr.shotT++;
        }

        int t = tr.at;
        switch (act) {
            case WitherData.SLAM -> {
                if (t == WitherData.T_SLAM_HIT) {
                    Vec3 p = at(w, WitherPoses.TRACK_SLAM[WitherData.T_SLAM_HIT]);
                    Vec3 g = new Vec3(p.x, w.getY(), p.z);
                    burst(lv, g, 3, 60 * (amt + 1), 0.6);
                    ring(w, g, 9, 12);
                    shake(w, 1.0f);
                }
            }
            case WitherData.CLAW_R, WitherData.CLAW_L -> {
                if (t == 12) {
                    Vec3 p =
                            at(
                                    w,
                                    (act == WitherData.CLAW_R
                                                    ? WitherPoses.TRACK_CLAW_R
                                                    : WitherPoses.TRACK_CLAW_L)
                                            [12]);
                    burst(lv, new Vec3(p.x, w.getY(), p.z), 2, 14 * (amt + 1), 0.3);
                    shake(w, 0.3f);
                }
            }
            case WitherData.CRASH -> {
                if (t <= 1) {
                    for (float[] hand : new float[][] {WitherPoses.HAND_R, WitherPoses.HAND_L}) {
                        Vec3 h = at(w, hand);
                        burst(lv, new Vec3(h.x, w.getY(), h.z), 3, 50 * (amt + 1), 0.7);
                    }
                    if (t == 0) {
                        ring(w, w.position(), 11, 13);
                        shake(w, 1.4f);
                    }
                }
            }
            case WitherData.LASER_PREP -> {
                if (t == 13) {
                    for (float[] hand : new float[][] {WitherPoses.HAND_R, WitherPoses.HAND_L}) {
                        Vec3 h = at(w, hand);
                        burst(lv, new Vec3(h.x, w.getY(), h.z), 2.5, 35 * (amt + 1), 0.6);
                    }
                    shake(w, 0.9f);
                }

                Vec3[] m = WitherProcedural.MOUTH.get(w.getId());
                if (m != null && t > 16) {
                    Vec3 star = at(w, WitherPoses.STAR);
                    int n = 1 + t / 15;
                    for (int i = 0; i < n; i++) {
                        Vec3 v =
                                m[0].subtract(star)
                                        .scale(0.07)
                                        .add(
                                                rnd.nextGaussian() * 0.02,
                                                rnd.nextGaussian() * 0.02,
                                                rnd.nextGaussian() * 0.02);
                        lv.addParticle(
                                ParticleTypes.END_ROD,
                                star.x + rnd.nextGaussian() * 0.3,
                                star.y + rnd.nextGaussian() * 0.3,
                                star.z + rnd.nextGaussian() * 0.3,
                                v.x,
                                v.y,
                                v.z);
                    }
                    for (int i = 0; i < 2; i++) {
                        Vec3 off =
                                new Vec3(rnd.nextGaussian(), rnd.nextGaussian(), rnd.nextGaussian())
                                        .normalize()
                                        .scale(2.5 + rnd.nextDouble() * 2);
                        lv.addParticle(
                                ParticleTypes.REVERSE_PORTAL,
                                m[0].x + off.x,
                                m[0].y + off.y,
                                m[0].z + off.z,
                                -off.x * 0.1,
                                -off.y * 0.1,
                                -off.z * 0.1);
                    }
                    shake(w, 0.1f + 0.25f * t / WitherData.T_LASER_PREP);
                }
            }
            case WitherData.LASER_FIRE -> {
                Vec3[] m = WitherProcedural.MOUTH.get(w.getId());
                Vec3 beam = WitherProcedural.BEAM.get(w.getId());
                if (m != null && beam != null) {
                    Vec3 d = beam.subtract(m[0]);

                    for (int i = 0; i < 8 * (amt + 1); i++) {
                        Vec3 p =
                                m[0].add(d.scale(rnd.nextDouble()))
                                        .add(
                                                rnd.nextGaussian() * 0.45,
                                                rnd.nextGaussian() * 0.45,
                                                rnd.nextGaussian() * 0.45);
                        lv.addParticle(
                                i % 2 == 0 ? ParticleTypes.SQUID_INK : ParticleTypes.WITCH,
                                p.x,
                                p.y,
                                p.z,
                                rnd.nextGaussian() * 0.02,
                                rnd.nextGaussian() * 0.02,
                                rnd.nextGaussian() * 0.02);
                    }
                    for (int i = 0; i < 5 * (amt + 1); i++)
                        lv.addParticle(
                                i % 2 == 0
                                        ? ParticleTypes.SOUL_FIRE_FLAME
                                        : ParticleTypes.LARGE_SMOKE,
                                beam.x + rnd.nextGaussian() * 0.6,
                                beam.y + 0.2,
                                beam.z + rnd.nextGaussian() * 0.6,
                                rnd.nextGaussian() * 0.12,
                                0.08 + rnd.nextDouble() * 0.2,
                                rnd.nextGaussian() * 0.12);
                }
                shake(w, 0.55f);
            }
            case WitherData.LASER_END -> {
                Vec3[] m = WitherProcedural.MOUTH.get(w.getId());
                if (m != null && t < 40 && t % 2 == 0)
                    lv.addParticle(ParticleTypes.LARGE_SMOKE, m[0].x, m[0].y, m[0].z, 0, 0.05, 0);
            }
            case WitherData.GRAB_R, WitherData.GRAB_L -> {
                if (t == WitherData.T_GRAB_SLAM) {
                    Vec3 p =
                            at(
                                    w,
                                    (act == WitherData.GRAB_R
                                                    ? WitherPoses.TRACK_GRAB_R
                                                    : WitherPoses.TRACK_GRAB_L)
                                            [WitherData.T_GRAB_SLAM]);
                    burst(lv, new Vec3(p.x, w.getY(), p.z), 2.5, 40 * (amt + 1), 0.5);
                    shake(w, 0.7f);
                }
            }
            case WitherData.VOMIT -> {
                Vec3[] m = WitherProcedural.MOUTH.get(w.getId());
                if (m != null) {
                    if (t < WitherData.T_VOMIT_A && t > 14 && rnd.nextFloat() < 0.4f)
                        lv.addParticle(POISON, m[0].x, m[0].y - 0.3, m[0].z, 0, -0.05, 0);
                    if (t >= WitherData.T_VOMIT_A && t <= WitherData.T_VOMIT_B) {
                        for (int i = 0; i < 10 * (amt + 1); i++) {
                            Vec3 d =
                                    m[1].add(
                                                    rnd.nextGaussian() * 0.12,
                                                    rnd.nextGaussian() * 0.12,
                                                    rnd.nextGaussian() * 0.12)
                                            .scale(0.55 + rnd.nextDouble() * 0.5);
                            lv.addParticle(
                                    i % 3 == 0 ? ParticleTypes.SQUID_INK : POISON,
                                    m[0].x,
                                    m[0].y,
                                    m[0].z,
                                    d.x,
                                    d.y,
                                    d.z);
                            if (i % 4 == 0)
                                lv.addParticle(
                                        POISON_GREEN,
                                        m[0].x,
                                        m[0].y,
                                        m[0].z,
                                        d.x * 0.8,
                                        d.y * 0.8,
                                        d.z * 0.8);
                        }
                        if (t % 2 == 0) {
                            double k = m[1].y < -0.05 ? (m[0].y - w.getY()) / -m[1].y : 6;
                            Vec3 hit = m[0].add(m[1].scale(Math.min(10, k)));
                            for (int i = 0; i < 6; i++)
                                lv.addParticle(
                                        ParticleTypes.LARGE_SMOKE,
                                        hit.x + rnd.nextGaussian(),
                                        w.getY() + 0.2,
                                        hit.z + rnd.nextGaussian(),
                                        0,
                                        0.04,
                                        0);
                        }
                        shake(w, 0.12f);
                    }
                }
            }
            case WitherData.DASH_PREP -> {
                if (t == 26) shake(w, 0.5f);
            }
            case WitherData.DASH_LAND -> {
                if (t == 0) {
                    burst(lv, w.position(), 6, 120 * (amt + 1), 0.8);
                    ring(w, w.position(), 12, 14);
                    ring(w, w.position(), 7, 9);
                    shake(w, 1.5f);
                }
            }
            case WitherData.LOSE_L, WitherData.LOSE_R -> {
                if (t == WitherData.T_LOSE_POP) {
                    float[] hp =
                            act == WitherData.LOSE_L ? WitherPoses.MOUTH_L : WitherPoses.MOUTH_R;
                    Vec3 h = at(w, hp);
                    lv.addParticle(ParticleTypes.EXPLOSION_EMITTER, h.x, h.y, h.z, 0, 0, 0);
                    for (int i = 0; i < 40; i++) {
                        lv.addParticle(
                                new ItemParticleOption(
                                        ParticleTypes.ITEM, new ItemStack(Items.BONE)),
                                h.x,
                                h.y,
                                h.z,
                                rnd.nextGaussian() * 0.35,
                                0.2 + rnd.nextDouble() * 0.4,
                                rnd.nextGaussian() * 0.35);
                        lv.addParticle(
                                ParticleTypes.SOUL,
                                h.x,
                                h.y,
                                h.z,
                                rnd.nextGaussian() * 0.15,
                                rnd.nextDouble() * 0.2,
                                rnd.nextGaussian() * 0.15);
                    }
                    shake(w, 1.0f);
                }
            }
            default -> {}
        }
        if (st == WitherData.DASH_AIR) {
            for (int i = 0; i < 4; i++)
                lv.addParticle(
                        ParticleTypes.LARGE_SMOKE,
                        w.getX() + rnd.nextGaussian() * 1.5,
                        w.getY() + 2 + rnd.nextGaussian(),
                        w.getZ() + rnd.nextGaussian() * 1.5,
                        0,
                        0,
                        0);
        }
        if (heads != tr.heads) tr.heads = heads;

        if (heads <= 1 && rnd.nextFloat() < 0.5f) {
            lv.addParticle(
                    ParticleTypes.SOUL_FIRE_FLAME,
                    w.getX() + rnd.nextGaussian() * 2.0,
                    w.getY() + 1 + rnd.nextDouble() * 5,
                    w.getZ() + rnd.nextGaussian() * 2.0,
                    0,
                    0.03,
                    0);
        }

        if (rnd.nextFloat() < 0.35f) {
            Vec3 m = at(w, WitherPoses.MOUTH_C);
            lv.addParticle(
                    ParticleTypes.SMOKE,
                    m.x + rnd.nextGaussian() * 0.4,
                    m.y + 0.8,
                    m.z + rnd.nextGaussian() * 0.4,
                    0,
                    0.02,
                    0);
        }
    }
}
