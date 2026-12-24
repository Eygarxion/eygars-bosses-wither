package com.eygarxion.eygarsbosses.wither.boss;

import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.entity.WitherGhoul;
import com.eygarxion.eygarsbosses.wither.entity.WitherMiasma;
import com.eygarxion.eygarsbosses.wither.mixin.WitherBossAccessor;
import com.eygarxion.eygarsbosses.wither.registry.ModRegistry;
import com.eygarxion.eygarsbosses.wither.util.BossTitle;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonStructureResolver;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;

import org.joml.Vector3f;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class WitherBrain {
    private final WitherBoss w;
    int state = WitherData.IDLE;
    int action = WitherData.NONE;
    int stateTicks, actionTicks;
    private int stateSeq, actionSeq, shotSeq;
    private boolean initialised;
    LivingEntity target;
    private int attackCd = 40, vomitCd = 200, dashCd = 160, kiteTicks;
    private final int[] skullCd = {140, 60, 95};
    private final int[] pendingShot = {-1, -1, -1};
    private LivingEntity held;
    private final Set<Integer> hitThisAction = new HashSet<>();
    private double vy;

    private Vec3 dashFrom, dashTo;
    private int dashTime;
    private double dashApex;

    private WitherMiasma pool;
    private int breakCd;

    final List<BlockPos> statue = new ArrayList<>();
    private WitherArena arena;
    private final GhoulCall call;
    private int callCd;

    private Vec3 flyVel = Vec3.ZERO;
    private double birthBaseY = Double.NaN;
    private Vec3 laserAim;
    private int swoopCd = 80, flyClawSide;

    private boolean grabRolled;
    private Vec3 heldFrom;

    private boolean ultUsed;

    private record Beam(Vec3 from, Vec3 to) {}

    private final ArrayDeque<Beam> beams = new ArrayDeque<>();
    static final int BEAM_DELAY = 3;
    static final double BEAM_RADIUS = 1.25;

    // blocks per tick, the clip is sped up to match
    private static final double PACE = 0.1215;

    public WitherBrain(WitherBoss w) {
        this.w = w;
        call = new GhoulCall(w);
    }

    public static Vec3 modelToWorld(WitherBoss w, float[] p, float yaw) {
        double s = 1.0 / 16.0;
        double x = p[0] * s, y = p[1] * s, z = p[2] * s;
        double th = Math.toRadians(180.0 - yaw);
        double c = Math.cos(th), sn = Math.sin(th);
        return new Vec3(w.getX() + x * c + z * sn, w.getY() + y, w.getZ() - x * sn + z * c);
    }

    static Vec3 forward(float yaw) {
        double r = Math.toRadians(yaw);
        return new Vec3(-Math.sin(r), 0, Math.cos(r));
    }

    private Vec3 track(float[][] tr, int t) {
        return modelToWorld(w, tr[Mth.clamp(t, 0, tr.length - 1)], w.getYRot());
    }

    private ServerLevel level() {
        return (ServerLevel) w.level();
    }

    public int heads() {
        return w.getEntityData().get(WitherData.HEADS);
    }

    private void setHeads(int h) {
        w.getEntityData().set(WitherData.HEADS, h);
    }

    void setState(int s) {
        state = s;
        stateTicks = 0;
        stateSeq = (stateSeq + 1) & 0xFFFF;
        w.getEntityData().set(WitherData.STATE, s | (stateSeq << 8));
    }

    void setAction(int a) {
        action = a;
        actionTicks = 0;
        hitThisAction.clear();
        grabRolled = false;
        actionSeq = (actionSeq + 1) & 0xFFFF;
        w.getEntityData().set(WitherData.ACTION, a | (actionSeq << 8));
    }

    private void sound(SoundEvent ev, float vol, float pitch) {
        w.level()
                .playSound(null, w.getX(), w.getY(), w.getZ(), ev, SoundSource.HOSTILE, vol, pitch);
    }

    private double aggression() {
        return 1.0 + (3 - heads()) * 0.22;
    }

    private static double cfg(ModConfigSpec.DoubleValue v, double def) {
        return WitherConfig.d(v, def);
    }

    public void beginBirth(List<BlockPos> statueBlocks) {
        statue.clear();
        statue.addAll(statueBlocks);
    }

    // The statue stands until the Wither breaks out of it. Its blocks are already spent, so they
    // can't be mined back or used for a second Wither.
    public static boolean inBirth(Level level, BlockPos pos) {
        for (WitherBoss w : level.getEntitiesOfClass(WitherBoss.class, new AABB(pos).inflate(4)))
            if (((WitherAccess) w).eygarsWither$brain().statue.contains(pos)) return true;
        return false;
    }

    public static void onBreak(BlockEvent.BreakEvent e) {
        if (e.getLevel() instanceof ServerLevel lv && inBirth(lv, e.getPos())) e.setCanceled(true);
    }

    public static void onPiston(PistonEvent.Pre e) {
        if (!(e.getLevel() instanceof ServerLevel lv)) return;
        if (!e.getPistonMoveType().isExtend) {
            if (pulls(lv, e.getFaceOffsetPos().relative(e.getDirection()))) e.setCanceled(true);
            return;
        }
        PistonStructureResolver moved = e.getStructureHelper();
        if (moved == null || !moved.resolve()) return;
        if (moved.getToPush().stream().anyMatch(p -> inBirth(lv, p))
                || moved.getToDestroy().stream().anyMatch(p -> inBirth(lv, p))) e.setCanceled(true);
    }

    // The resolver can't be asked about a retracting piston, its own head is still in the way.
    private static boolean pulls(ServerLevel lv, BlockPos start) {
        Set<BlockPos> seen = new HashSet<>(List.of(start));
        Deque<BlockPos> open = new ArrayDeque<>(seen);
        while (!open.isEmpty() && seen.size() <= 6 * PistonStructureResolver.MAX_PUSH_DEPTH) {
            BlockPos p = open.remove();
            if (inBirth(lv, p)) return true;
            if (!lv.getBlockState(p).isStickyBlock()) continue;
            for (Direction d : Direction.values())
                if (seen.add(p.relative(d))) open.add(p.relative(d));
        }
        return false;
    }

    public static void onExplosion(ExplosionEvent.Detonate e) {
        if (e.getLevel() instanceof ServerLevel lv)
            e.getAffectedBlocks().removeIf(p -> inBirth(lv, p));
    }

    // Everything else that can break a skull, such as flowing water.
    public static void onDrops(BlockDropsEvent e) {
        if (inBirth(e.getLevel(), e.getPos())) e.setCanceled(true);
    }

    private void init() {
        var hpA = w.getAttribute(Attributes.MAX_HEALTH);
        double wantHp = WitherConfig.d(WitherConfig.MAX_HEALTH, 768.0);
        // Config max health changed since the save: keep the share, never refill.
        if (hpA != null && hpA.getBaseValue() != wantHp) {
            float frac = w.getHealth() / Math.max(1f, w.getMaxHealth());
            hpA.setBaseValue(wantHp);
            w.setHealth((float) (wantHp * frac));
        }
        initialised = true;
        if (w.getEntityData().get(WitherData.HEADS) <= 0) setHeads(3);
        if (w.getInvulnerableTicks() > 0) {
            setState(WitherData.BIRTH);
            if (WitherConfig.b(WitherConfig.ARENA, true))
                arena().grow(
                                w.blockPosition(),
                                WitherConfig.i(WitherConfig.ARENA_RADIUS, 26),
                                SPREAD_TICKS,
                                false);
        } else if (state == WitherData.BIRTH || (heads() >= 3 && state != WitherData.FLY)) {
            setState(heads() >= 3 ? WitherData.FLY : WitherData.IDLE);
        } else {
            // Saved between losing the head and landing: only three heads can fly.
            boolean airborne = state == WitherData.FALL || state == WitherData.FLY;
            setState(airborne ? WitherData.IDLE : state);
        }
    }

    private static final int SPREAD_TICKS = 1100;

    private WitherArena arena() {
        if (arena == null) arena = new WitherArena(level(), statue);
        return arena;
    }

    public boolean invulnerable() {
        return state == WitherData.BIRTH
                || state == WitherData.FALL
                || action == WitherData.LOSE_L
                || action == WitherData.LOSE_R
                || action == WitherData.LOSE_AIR
                || action == WitherData.LASER_PREP
                || action == WitherData.LASER_FIRE;
    }

    public boolean shielded() {
        return heads() <= 1;
    }

    public void serverTick() {
        if (!initialised) init();
        WitherBoss self = w;
        self.fallDistance = 0;
        self.yBodyRot = self.getYRot();
        self.yHeadRot = self.getYRot();
        ((WitherBossAccessor) self)
                .eygarsWither$bossEvent()
                .setProgress(self.getHealth() / self.getMaxHealth());

        BossTitle.apply(
                ((WitherBossAccessor) self).eygarsWither$bossEvent(),
                self.getDisplayName(),
                !self.isDeadOrDying()
                        && (action == WitherData.LASER_PREP || action == WitherData.LASER_FIRE));
        if (self.isDeadOrDying()) {
            deathTick();
            return;
        }
        if (arena != null) arena.tick();
        if (state == WitherData.BIRTH) {
            tickBirth();
            return;
        }

        for (int i = 0; i < 3; i++) self.setAlternativeTarget(i, 0);

        if (self.tickCount % 20 == 0) self.heal(1.0f);

        if (target != null && !valid(target)) target = null;
        if (target == null || self.tickCount % 40 == 0) {
            LivingEntity t = findTarget();
            if (t != null) target = t;
        }
        self.getEntityData().set(WitherData.TARGET, target == null ? -1 : target.getId());
        self.getEntityData().set(WitherData.HELD, held == null ? -1 : held.getId());

        float hp = self.getHealth() / self.getMaxHealth();
        boolean changing =
                action == WitherData.LOSE_L
                        || action == WitherData.LOSE_R
                        || action == WitherData.LOSE_AIR
                        || action == WitherData.CRASH
                        || action == WitherData.LASER_PREP
                        || action == WitherData.LASER_FIRE
                        || action == WitherData.LASER_END;
        if (!changing && state != WitherData.DASH_AIR && state != WitherData.FALL) {
            if (heads() == 3 && hp <= WitherData.PHASE_2) {
                releaseHeld();
                setAction(state == WitherData.FLY ? WitherData.LOSE_AIR : WitherData.LOSE_L);
            } else if (heads() == 2 && hp <= WitherData.PHASE_3) {
                releaseHeld();
                setAction(WitherData.LOSE_R);
            } else if (heads() == 1
                    && !ultUsed
                    && hp <= WitherData.ULT_AT
                    && WitherConfig.b(WitherConfig.LASER, true)) {
                releaseHeld();
                ultUsed = true;
                if (state != WitherData.IDLE) setState(WitherData.IDLE);
                setAction(WitherData.LASER_PREP);
            }
        }

        stateTicks++;
        if (action != WitherData.NONE) actionTicks++;
        tuckControl();
        attackCd--;
        vomitCd--;
        dashCd--;
        swoopCd--;
        if (callCd > 0) callCd--;
        if (breakCd > 0 && (state == WitherData.FLY || state == WitherData.FALL)) breakCd--;
        if (state == WitherData.FLY) {
            tickFly();
            publishFlyVel();
            return;
        }
        publishFlyVel();
        if (state == WitherData.FALL) {
            tickFall();
            return;
        }

        Vec3 move = Vec3.ZERO;
        if (state == WitherData.DASH_AIR) {
            tickDashAir();
            return;
        }
        if (action != WitherData.NONE) {
            tickAction();
        } else {
            move = decide();
        }
        tickSkulls();
        shoveOut();

        vy = self.onGround() ? -0.08 : Math.max(vy - 0.08, -2.5);
        Vec3 before = self.position();
        self.move(MoverType.SELF, new Vec3(move.x, vy, move.z));
        if (breakCd > 0) breakCd--;
        if (move.lengthSqr() > 1e-4 && self.horizontalCollision && breakCd <= 0) {
            breakObstacles(move);
            breakCd = 12;
        }
        if (self.onGround()) vy = 0;
    }

    private boolean deathStarted;

    private void deathTick() {
        if (!deathStarted) {
            deathStarted = true;
            releaseHeld();
            publishBeam(null);
            beams.clear();
            pool = null;
            flyVel = Vec3.ZERO;
            if (action != WitherData.NONE) setAction(WitherData.NONE);
            if (vy > 0) vy = 0;
        }
        vy = w.onGround() ? -0.08 : Math.max(vy - 0.08, -2.0);
        w.setDeltaMovement(Vec3.ZERO);
        w.move(MoverType.SELF, new Vec3(0, vy, 0));
        if (w.onGround()) vy = 0;
    }

    private boolean valid(LivingEntity e) {
        if (e == null || !e.isAlive() || e.level() != w.level() || e.isRemoved()) return false;
        if (e instanceof Player p && (p.isCreative() || p.isSpectator())) return false;
        return e.distanceToSqr(w) < 80 * 80;
    }

    private boolean hittable(LivingEntity e) {
        if (e instanceof WitherBoss || e instanceof WitherGhoul) return false;
        return e.isAlive() && EntitySelector.NO_CREATIVE_OR_SPECTATOR.test(e);
    }

    private LivingEntity findTarget() {
        Player best = null;
        double bd = 64 * 64;
        for (ServerPlayer p : level().players()) {
            if (!valid(p)) continue;
            double dd = p.distanceToSqr(w);
            if (dd < bd) {
                bd = dd;
                best = p;
            }
        }
        if (best != null) return best;
        LivingEntity last = w.getLastHurtByMob();
        if (last != null && valid(last) && !last.getType().is(EntityTypeTags.UNDEAD)) return last;
        return null;
    }

    private void tickBirth() {
        int inv = w.getInvulnerableTicks();
        int t = WitherData.T_BIRTH - inv;
        w.setDeltaMovement(Vec3.ZERO);
        if (t == 2) sound(SoundEvents.WARDEN_DIG, 6f, 0.5f);
        if (t == 58 || t == 98) sound(SoundEvents.WARDEN_EMERGE, 6f, 0.6f);
        if (t == 120) sound(SoundEvents.WARDEN_EMERGE, 8f, 0.45f);

        if (t == WitherPoses.BIRTH_HIT_TICK && !statue.isEmpty()) {
            Vec3 dir = forward(w.getYRot() - 90).scale(-1);
            Vec3 probe =
                    modelToWorld(w, new float[] {-16, 0, 0}, w.getYRot()).subtract(w.position());
            if (probe.lengthSqr() > 1e-6) dir = new Vec3(probe.x, 0, probe.z).normalize();
            for (BlockPos p : statue) {
                BlockState bs = w.level().getBlockState(p);
                if (bs.isAir()) continue;
                level().sendParticles(
                                new BlockParticleOption(ParticleTypes.BLOCK, bs),
                                p.getX() + 0.5,
                                p.getY() + 0.5,
                                p.getZ() + 0.5,
                                0,
                                dir.x,
                                0.35,
                                dir.z,
                                1.0);
                for (int i = 0; i < 14; i++) {
                    double sx = dir.x + w.getRandom().nextGaussian() * 0.25,
                            sy = 0.25 + w.getRandom().nextDouble() * 0.5,
                            sz = dir.z + w.getRandom().nextGaussian() * 0.25;
                    level().sendParticles(
                                    new BlockParticleOption(ParticleTypes.BLOCK, bs),
                                    p.getX() + 0.5 + w.getRandom().nextGaussian() * 0.3,
                                    p.getY() + 0.5 + w.getRandom().nextGaussian() * 0.3,
                                    p.getZ() + 0.5 + w.getRandom().nextGaussian() * 0.3,
                                    0,
                                    sx,
                                    sy,
                                    sz,
                                    0.9 + w.getRandom().nextDouble() * 0.8);
                }
                w.level().destroyBlock(p, false, w);
            }
            statue.clear();
            sound(SoundEvents.WITHER_BREAK_BLOCK, 6f, 0.7f);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 2.5f, 0.8f);
        }

        if (Double.isNaN(birthBaseY)) birthBaseY = w.getY();
        {
            double u = Mth.clamp((t - 180) / 28.0, 0.0, 1.0);
            u = u * u * (3 - 2 * u);
            w.setPos(w.getX(), birthBaseY + WitherPoses.BIRTH_RISE * u, w.getZ());
        }
        if (inv > 0) {
            w.setInvulnerableTicks(inv - 1);
            if (w.tickCount % 10 == 0) w.heal(w.getMaxHealth() * (2f / 3f) / 22f);
            if (t == 202) sound(SoundEvents.WITHER_AMBIENT, 6f, 0.6f);
        } else {
            w.level()
                    .explode(
                            w,
                            w.getX(),
                            w.getEyeY(),
                            w.getZ(),
                            7.0f,
                            false,
                            Level.ExplosionInteraction.NONE);
            if (!w.isSilent()) w.level().globalLevelEvent(1023, w.blockPosition(), 0);
            w.setHealth(w.getMaxHealth());
            attackCd = 30;
            flyVel = Vec3.ZERO;
            birthBaseY = Double.NaN;
            swoopCd = 70;
            setState(heads() >= 3 ? WitherData.FLY : WitherData.IDLE);
        }
    }

    private Vec3 decide() {
        if (target == null) {
            if (state != WitherData.IDLE) setState(WitherData.IDLE);
            return Vec3.ZERO;
        }
        Vec3 to = target.position().subtract(w.position());
        double dist = Math.sqrt(to.x * to.x + to.z * to.z);
        float want = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
        float diff = Mth.wrapDegrees(want - w.getYRot());
        Vec3 fw = forward(w.getYRot());
        Vec3 rt = new Vec3(-fw.z, 0, fw.x);
        double fwd = to.x * fw.x + to.z * fw.z;
        double side = to.x * rt.x + to.z * rt.z;
        double agg = aggression();

        if (heads() == 2
                && callCd <= 0
                && attackCd <= 0
                && dist < 36
                && WitherConfig.b(WitherConfig.GHOULS, true)
                && !call.anyLeft()) {
            setAction(WitherData.SUMMON);
            callCd = WitherConfig.i(WitherConfig.GHOUL_COOLDOWN, 600);
            attackCd = 20;
            return Vec3.ZERO;
        }

        if (dist > 17) kiteTicks++;
        else kiteTicks = Math.max(0, kiteTicks - 2);
        if (dashCd <= 0
                && attackCd <= 0
                && Math.abs(diff) < 50
                && dist < 40
                && (kiteTicks > 45 || dist > 26)) {
            setAction(WitherData.DASH_PREP);
            dashCd = (int) (240 / agg);
            attackCd = 20;
            kiteTicks = 0;
            return Vec3.ZERO;
        }
        if (attackCd <= 0 && Math.abs(diff) < 32) {
            float r = w.getRandom().nextFloat();
            if (vomitCd <= 0 && dist < 13 && r < 0.22f) {
                setAction(WitherData.VOMIT);
                vomitCd = (int) (420 / agg);
                attackCd = (int) (60 / agg);
                return Vec3.ZERO;
            }
            if (fwd > 5.0 && fwd < 10.8 && Math.abs(side) < 7.0) {
                if (fwd > 6.0 && fwd < 10.5 && Math.abs(side) < 4.5 && r < 0.3f) {
                    setAction(WitherData.SLAM);
                    attackCd = (int) (36 / agg);
                } else {
                    setAction(side >= 0 ? WitherData.CLAW_R : WitherData.CLAW_L);
                    attackCd = (int) (24 / agg);
                }
                return Vec3.ZERO;
            }
            if (fwd > -2 && fwd <= 5.0 && Math.abs(side) < 5) {
                setAction(WitherData.SLAM);
                attackCd = (int) (36 / agg);
                return Vec3.ZERO;
            }
        }

        if (dist < 5.2 && attackCd > 6) {
            w.setYRot(Mth.approachDegrees(w.getYRot(), want, 3.2f));
            if (state != WitherData.CRAWL) setState(WitherData.CRAWL);
            return forward(w.getYRot()).scale(-PACE * 0.85);
        }

        w.setYRot(Mth.approachDegrees(w.getYRot(), want, 3.2f));
        boolean crawl = dist > 8.8 && Math.abs(diff) < 60;
        if (crawl) {
            if (state != WitherData.CRAWL) setState(WitherData.CRAWL);
            double sp = PACE * cfg(WitherConfig.SPEED, 1.0) * (1 + (agg - 1) * 0.5);
            return forward(w.getYRot()).scale(sp);
        }
        if (state != WitherData.IDLE) setState(WitherData.IDLE);
        return Vec3.ZERO;
    }

    private void tickAction() {
        int t = actionTicks;
        switch (action) {
            case WitherData.CLAW_R, WitherData.CLAW_L -> {
                boolean right = action == WitherData.CLAW_R;
                if (t == WitherData.T_CLAW_A - 2) sound(SoundEvents.PLAYER_ATTACK_SWEEP, 4f, 0.4f);
                if (t >= WitherData.T_CLAW_A && t <= WitherData.T_CLAW_B) {
                    Vec3 push =
                            forward(w.getYRot() + (right ? 90 : -90))
                                    .scale(1.2)
                                    .add(forward(w.getYRot()).scale(0.6))
                                    .add(0, 0.4, 0);
                    LivingEntity v =
                            sweepHit(
                                    right ? WitherPoses.TRACK_CLAW_R : WitherPoses.TRACK_CLAW_L,
                                    t,
                                    2.0,
                                    (float) cfg(WitherConfig.CLAW_DAMAGE, 24.0),
                                    push);
                    if (v != null) {
                        v.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 0), w);

                        if (!grabRolled) {
                            grabRolled = true;
                            if (v.isAlive()
                                    && v.getBbHeight() < 3.5
                                    && w.getRandom().nextFloat()
                                            < cfg(WitherConfig.GRAB_CHANCE, 0.20)) {
                                setAction(right ? WitherData.GRAB_R : WitherData.GRAB_L);
                                grabRolled = true;
                                held = v;
                                heldFrom = v.position();
                                attackCd = (int) (40 / aggression());
                                sound(SoundEvents.PLAYER_ATTACK_CRIT, 3f, 0.5f);
                                return;
                            }
                        }
                    }
                }
                if (t >= WitherData.T_CLAW) setAction(WitherData.NONE);
            }
            case WitherData.SLAM -> {
                if (t == 10) sound(SoundEvents.WITHER_AMBIENT, 5f, 0.5f);
                if (t == WitherData.T_SLAM_HIT) {
                    Vec3 p = track(WitherPoses.TRACK_SLAM, t);
                    Vec3 g = new Vec3(p.x, w.getY(), p.z);
                    sound(SoundEvents.GENERIC_EXPLODE.value(), 4f, 0.5f);
                    shockwave(
                            g,
                            cfg(WitherConfig.SLAM_RADIUS, 8.0),
                            (float) cfg(WitherConfig.SLAM_DAMAGE, 22.0),
                            1.1);
                }
                if (t >= WitherData.T_SLAM) setAction(WitherData.NONE);
            }
            case WitherData.GRAB_R -> tickGrab(t, true);
            case WitherData.GRAB_L -> tickGrab(t, false);
            case WitherData.CRASH -> {
                if (t >= WitherData.T_CRASH) {
                    setAction(WitherData.NONE);
                    attackCd = 20;
                    callCd = 100;
                }
            }
            case WitherData.SUMMON -> {
                if (t == 1) call.start(target != null ? target : w, this::arena);
                call.tick(t);
                if (t >= WitherData.T_SUMMON) setAction(WitherData.NONE);
            }
            case WitherData.LASER_PREP, WitherData.LASER_FIRE, WitherData.LASER_END -> tickLaser(t);
            case WitherData.VOMIT -> tickVomit(t);
            case WitherData.DASH_PREP -> {
                if (target != null) {
                    Vec3 to = target.position().subtract(w.position());
                    w.setYRot(
                            Mth.approachDegrees(
                                    w.getYRot(),
                                    (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG),
                                    4f));
                }
                if (t == 4) sound(SoundEvents.RAVAGER_ROAR, 6f, 0.5f);
                if (t >= WitherData.T_DASH_PREP) launch();
            }
            case WitherData.DASH_LAND -> {
                if (t >= WitherData.T_DASH_LAND) setAction(WitherData.NONE);
            }
            case WitherData.LOSE_L, WitherData.LOSE_R -> {
                if (t == 2) sound(SoundEvents.WITHER_HURT, 6f, 0.5f);
                if (t == WitherData.T_LOSE_POP) {
                    setHeads(action == WitherData.LOSE_L ? 2 : 1);
                    sound(SoundEvents.WITHER_BREAK_BLOCK, 6f, 0.6f);
                    sound(SoundEvents.GENERIC_EXPLODE.value(), 5f, 0.7f);

                    shockwave(w.position(), 9.0, 6f, 1.6);
                    if (heads() == 1) sound(SoundEvents.WITHER_SPAWN, 3f, 1.4f);
                }
                if (t >= WitherData.T_LOSE) {
                    setAction(WitherData.NONE);
                    attackCd = 10;
                }
            }
            default -> setAction(WitherData.NONE);
        }
    }

    private void tickGrab(int t, boolean right) {
        float[][] tr = right ? WitherPoses.TRACK_GRAB_R : WitherPoses.TRACK_GRAB_L;
        if (held != null) {
            if (!held.isAlive() || held.level() != w.level()) {
                held = null;
            } else if (t < WitherData.T_GRAB_THROW) {
                Vec3 p = track(tr, t).subtract(0, held.getBbHeight() * 0.5, 0);

                if (t < 5 && heldFrom != null) p = heldFrom.lerp(p, t / 5.0);
                // a player hangs on to the drawn hand on their own client, see WitherClientFx
                if (!(held instanceof ServerPlayer) || t <= 2) holdAt(held, safeSpot(held, p));
                held.fallDistance = 0;
                held.addEffect(
                        new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 9, false, false));
                held.addEffect(new MobEffectInstance(MobEffects.JUMP, 5, 128, false, false));
                if (t == WitherData.T_GRAB_SLAM) {
                    held.invulnerableTime = 0;
                    held.hurt(
                            w.damageSources().mobAttack(w),
                            (float) cfg(WitherConfig.GRAB_DAMAGE, 26.0));
                    sound(SoundEvents.GENERIC_EXPLODE.value(), 3f, 0.6f);
                    sound(SoundEvents.ANVIL_LAND, 2f, 0.5f);
                }
            } else {
                Vec3 out =
                        forward(w.getYRot() + (right ? -90 : 90))
                                .scale(0.7)
                                .add(forward(w.getYRot()).scale(0.6))
                                .normalize()
                                .scale(cfg(WitherConfig.THROW_STRENGTH, 2.4));
                Vec3 free = safeSpot(held, held.position().add(0, 0.2, 0));
                holdAt(held, free);
                held.setDeltaMovement(out.x, 0.85, out.z);
                held.hurtMarked = true;
                sound(SoundEvents.WITHER_SHOOT, 3f, 0.5f);
                held = null;
            }
        }
        if (t >= WitherData.T_GRAB) setAction(WitherData.NONE);
    }

    private Vec3 safeSpot(LivingEntity v, Vec3 p) {
        double y = Math.max(p.y, w.getY() + 0.1);
        for (int i = 0; i < 12; i++) {
            AABB bb = v.getDimensions(v.getPose()).makeBoundingBox(p.x, y, p.z).deflate(0.05);
            if (w.level().noCollision(bb)) break;
            y += 0.25;
        }
        return new Vec3(p.x, y, p.z);
    }

    private void releaseHeld() {
        if (held != null) {
            held.setDeltaMovement(0, 0.3, 0);
            held.hurtMarked = true;
            held = null;
        }
    }

    private void holdAt(LivingEntity v, Vec3 p) {
        // A rider would stay on the mount and only take the damage.
        if (v.isPassenger()) v.stopRiding();
        if (v instanceof ServerPlayer sp)
            sp.connection.teleport(p.x, p.y, p.z, sp.getYRot(), sp.getXRot());
        else v.setPos(p.x, p.y, p.z);
        v.setDeltaMovement(Vec3.ZERO);
        v.fallDistance = 0;
    }

    private void tickVomit(int t) {
        if (t == 12) sound(SoundEvents.RAVAGER_STUNNED, 5f, 0.4f);
        if (t == 22 || t == 31) sound(SoundEvents.RAVAGER_STUNNED, 4f, 0.5f);
        if (t == WitherData.T_VOMIT_A - 1) sound(SoundEvents.RAVAGER_ROAR, 5f, 0.4f);
        if (t >= WitherData.T_VOMIT_A && t <= WitherData.T_VOMIT_B) {
            Vec3 m = track(WitherPoses.TRACK_VOMIT, t);
            float[] dl =
                    WitherPoses.TRACK_VOMIT_DIR[
                            Mth.clamp(t, 0, WitherPoses.TRACK_VOMIT_DIR.length - 1)];
            Vec3 dir = rotate(new Vec3(dl[0], dl[1], dl[2]), w.getYRot()).normalize();

            double k = dir.y < -0.05 ? (m.y - w.getY()) / -dir.y : 6;
            Vec3 hit = m.add(dir.scale(Math.min(10, k)));
            Vec3 ground = new Vec3(hit.x, w.getY(), hit.z);
            if (t % 3 == 0) sound(SoundEvents.GENERIC_DRINK, 3f, 0.3f);
            if (pool == null || pool.isRemoved()) {
                pool = ModRegistry.WITHER_MIASMA.get().create(w.level());
                if (pool != null) {
                    pool.moveTo(ground.x, ground.y, ground.z);
                    pool.setLife(WitherConfig.i(WitherConfig.VOMIT_TICKS, 240));
                    w.level().addFreshEntity(pool);
                }
            } else {
                float maxR = (float) cfg(WitherConfig.VOMIT_RADIUS, 16.0);
                float k2 =
                        (t - WitherData.T_VOMIT_A)
                                / (float) (WitherData.T_VOMIT_B - WitherData.T_VOMIT_A);
                pool.growTo(2.5f + (maxR - 2.5f) * Mth.sqrt(k2));
            }

            if (t % 5 == 0) {
                for (LivingEntity le :
                        w.level()
                                .getEntitiesOfClass(
                                        LivingEntity.class,
                                        new AABB(m, ground).inflate(2.0),
                                        this::hittable)) {
                    if (segBoxDist(m, ground, le.getBoundingBox()) > 1.4) continue;
                    le.invulnerableTime = 0;
                    le.hurt(
                            w.damageSources().indirectMagic(w, w),
                            (float) cfg(WitherConfig.VOMIT_DAMAGE, 6.0));
                    le.addEffect(new MobEffectInstance(MobEffects.WITHER, 140, 1), w);
                }
            }
        }
        if (t >= WitherData.T_VOMIT) {
            pool = null;
            setAction(WitherData.NONE);
        }
    }

    static Vec3 rotate(Vec3 p, float yaw) {
        double th = Math.toRadians(180.0 - yaw);
        double c = Math.cos(th), sn = Math.sin(th);
        return new Vec3(p.x * c + p.z * sn, p.y, -p.x * sn + p.z * c);
    }

    private void launch() {
        Vec3 to =
                target != null
                        ? target.position()
                        : w.position().add(forward(w.getYRot()).scale(18));

        if (target != null) to = to.add(target.getDeltaMovement().multiply(8, 0, 8));
        Vec3 d = to.subtract(w.position());
        double dist = Math.sqrt(d.x * d.x + d.z * d.z);
        double max = 34;
        if (dist > max) {
            to = w.position().add(d.scale(max / dist));
            dist = max;
        }

        Vec3 dir = dist > 0.01 ? new Vec3(d.x / dist, 0, d.z / dist) : forward(w.getYRot());
        to = to.subtract(dir.scale(Math.min(5.5, dist * 0.3)));
        double gy = groundAt(w.level(), to.x, to.z, Math.max(to.y, w.getY()) + 10);
        if (Double.isNaN(gy)) gy = to.y;
        dashFrom = w.position();
        dashTo = new Vec3(to.x, gy, to.z);
        dashTime = (int) Mth.clamp(dist / 1.25, 14, 30);
        dashApex = 7 + dist * 0.22;
        w.setYRot((float) (Mth.atan2(-dir.x, dir.z) * Mth.RAD_TO_DEG));
        sound(SoundEvents.WITHER_SHOOT, 6f, 0.4f);
        setAction(WitherData.NONE);
        setState(WitherData.DASH_AIR);
    }

    private void tickDashAir() {
        double s = Mth.clamp(stateTicks / (double) dashTime, 0, 1);
        Vec3 p = dashFrom.lerp(dashTo, s).add(0, 4 * dashApex * s * (1 - s), 0);
        w.setPos(p.x, p.y, p.z);
        w.setDeltaMovement(Vec3.ZERO);
        if (s >= 1) {
            vy = 0;
            setState(WitherData.IDLE);
            setAction(WitherData.DASH_LAND);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 6f, 0.4f);
            sound(SoundEvents.WITHER_BREAK_BLOCK, 4f, 0.5f);

            shockwave(
                    w.position(),
                    cfg(WitherConfig.DASH_RADIUS, 7.0),
                    (float) cfg(WitherConfig.DASH_DAMAGE, 26.0),
                    1.3);
            if (w.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING))
                breakAround(w.getBoundingBox().inflate(0.5, 0, 0.5).move(0, 0.6, 0), 40);
        }
    }

    private void tickSkulls() {
        int hs = heads();
        boolean busy =
                action == WitherData.GRAB_R
                        || action == WitherData.GRAB_L
                        || action == WitherData.DASH_PREP
                        || action == WitherData.LOSE_L
                        || action == WitherData.LOSE_R
                        || action == WitherData.VOMIT
                        || action == WitherData.LOSE_AIR
                        || action == WitherData.CRASH
                        || action == WitherData.LASER_PREP
                        || action == WitherData.LASER_FIRE
                        || action == WitherData.LASER_END
                        || action == WitherData.SUMMON
                        || state == WitherData.FALL;
        for (int i = 0; i < 3; i++) {
            boolean alive = i == 0 ? true : (i == 1 ? hs >= 2 : hs >= 3);

            boolean shoots = alive && i != 0;
            if (pendingShot[i] >= 0) {
                if (--pendingShot[i] <= 0) {
                    pendingShot[i] = -1;
                    if (shoots && target != null) fireSkull(i);
                }
                continue;
            }
            if (!shoots || target == null || busy) continue;
            if (--skullCd[i] > 0) continue;
            if (!w.hasLineOfSight(target)) {
                skullCd[i] = 20;
                continue;
            }
            int base = WitherConfig.i(WitherConfig.SKULL_INTERVAL, 90);
            skullCd[i] = (int) ((base + w.getRandom().nextInt(base / 2 + 1)) / aggression());
            pendingShot[i] = WitherData.T_SHOT_FIRE;
            shotSeq = (shotSeq + 1) & 0xFFFF;
            w.getEntityData().set(WitherData.SHOT, i | (shotSeq << 8));
        }
    }

    private void fireSkull(int head) {
        WitherHitboxes hb = ((WitherAccess) w).eygarsWither$hitboxes();
        Vec3 m = hb == null ? null : hb.mouth(head);
        if (m == null) {
            boolean air = state == WitherData.FLY || state == WitherData.FALL;
            float[] r = air ? WitherPoses.MOUTH_R_FLY : WitherPoses.MOUTH_R;
            float[] l = air ? WitherPoses.MOUTH_L_FLY : WitherPoses.MOUTH_L;
            m = modelToWorld(w, head == 1 ? r : l, w.getYRot());
        }
        Vec3 aim = target.getEyePosition().subtract(0, 0.4, 0).subtract(m);
        double sp = w.getRandom().nextGaussian() * 0.04;
        Vec3 dir = aim.normalize().add(sp, sp * 0.5, -sp);
        WitherSkull sk = new WitherSkull(w.level(), w, dir);
        sk.setOwner(w);
        sk.setPos(m.x, m.y, m.z);
        boolean blue =
                w.getRandom().nextFloat()
                        < (w.level().getDifficulty() == Difficulty.HARD ? 0.15f : 0.08f);
        if (blue) sk.setDangerous(true);
        sk.getPersistentData().putBoolean("rtnb_rose", true);
        w.level().addFreshEntity(sk);
        if (!w.isSilent()) w.level().levelEvent(null, 1024, w.blockPosition(), 0);
    }

    private void shoveOut() {
        if (action == WitherData.GRAB_R || action == WitherData.GRAB_L) return;
        WitherHitboxes hb = ((WitherAccess) w).eygarsWither$hitboxes();
        Vec3 fw = forward(w.getYRot());
        AABB zone;
        Vec3 c;
        if (hb != null && hb.core != null) {
            zone = hb.core.deflate(0.25, 0.0, 0.25);
            c = zone.getCenter();
        } else {
            c = w.position().add(fw.scale(-0.4));
            zone = new AABB(c, c).inflate(1.6, 0, 1.6).expandTowards(0, 5.0, 0);
        }
        for (LivingEntity le :
                w.level()
                        .getEntitiesOfClass(
                                LivingEntity.class, zone, e -> e != held && hittable(e))) {
            Vec3 d = le.position().subtract(c);
            double h = Math.sqrt(d.x * d.x + d.z * d.z);
            Vec3 out = h > 0.2 ? new Vec3(d.x / h, 0, d.z / h) : fw;
            out = out.scale(0.5).add(fw.scale(0.8)).normalize();
            le.push(out.x * 0.18, 0.02, out.z * 0.18);
            le.hurtMarked = true;
        }
    }

    static final double HAND_MARGIN = 0.3;

    static final double HOVER_HEIGHT = 4.2;

    private final float[] tuck = new float[2];

    private double floorY = Double.NaN;

    private double handGap = 1;

    private void tuckControl() {
        WitherHitboxes hb = ((WitherAccess) w).eygarsWither$hitboxes();
        boolean flying = state == WitherData.FLY && action != WitherData.LOSE_AIR;
        double rise = Double.NEGATIVE_INFINITY, gap = 1;
        for (int i = 0; i < 2; i++) {
            float want = 0f;
            if (flying && hb != null && !Double.isNaN(hb.handLowY[i])) {
                double low = hb.handLowY[i];
                double g = groundUnder(hb.handLowX[i], hb.handLowZ[i], low, true);
                double below = groundUnder(hb.handLowX[i], hb.handLowZ[i], low, false);
                if (!Double.isNaN(g)) {
                    double deficit = g + HAND_MARGIN - low;
                    want = (float) Mth.clamp(deficit / WitherHitboxes.TUCK_LIFT, 0.0, 1.0);
                    rise = Math.max(rise, deficit - WitherHitboxes.TUCK_LIFT);
                    if (!Double.isNaN(below))
                        gap = Math.min(gap, low + tuck[i] * WitherHitboxes.TUCK_LIFT - below);
                }
            }

            tuck[i] += Mth.clamp(want - tuck[i], -0.05f, 0.11f);
            if (tuck[i] < 0.002f) tuck[i] = 0f;
        }
        if (flying && rise > Double.NEGATIVE_INFINITY) {
            double raw = w.getY() + rise;
            floorY = Double.isNaN(floorY) ? raw : floorY + Mth.clamp(raw - floorY, -0.04, 0.25);
        } else {
            floorY = Double.NaN;
        }
        handGap = gap;
        if (Math.abs(w.getEntityData().get(WitherData.TUCK_R) - tuck[0]) > 1e-3f)
            w.getEntityData().set(WitherData.TUCK_R, tuck[0]);
        if (Math.abs(w.getEntityData().get(WitherData.TUCK_L) - tuck[1]) > 1e-3f)
            w.getEntityData().set(WitherData.TUCK_L, tuck[1]);
    }

    private double groundUnder(double x, double z, double handY, boolean ahead) {
        double best = Double.NaN;
        double ax = flyVel.x * 6, az = flyVel.z * 6;
        for (int k = 0; k < (ahead ? 2 : 1); k++) {
            double px = x + ax * k, pz = z + az * k;
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    double g =
                            groundAt(
                                    w.level(),
                                    px + dx * 0.7,
                                    pz + dz * 0.7,
                                    Math.max(handY, w.getY()) + 3.0);
                    if (!Double.isNaN(g) && (Double.isNaN(best) || g > best)) best = g;
                }
            }
        }
        return best;
    }

    private void tickFly() {
        double ground = groundAt(w.level(), w.getX(), w.getZ(), w.getY() + 1);
        if (Double.isNaN(ground)) ground = w.getY() - 3;
        if (action == WitherData.LOSE_AIR) {
            tickLoseAir();
            return;
        }
        Vec3 want = Vec3.ZERO;
        if (action == WitherData.FLY_CLAW_R || action == WitherData.FLY_CLAW_L) {
            boolean right = action == WitherData.FLY_CLAW_R;
            int t = actionTicks;
            if (t == WitherData.T_CLAW_A - 2) sound(SoundEvents.PLAYER_ATTACK_SWEEP, 4f, 0.4f);

            if (t >= 9 && t <= 17) want = forward(w.getYRot()).scale(0.3);
            if (t >= WitherData.T_CLAW_A && t <= WitherData.T_CLAW_B + 1) {
                Vec3 push =
                        forward(w.getYRot() + (right ? 90 : -90))
                                .scale(1.2)
                                .add(forward(w.getYRot()).scale(0.6))
                                .add(0, 0.4, 0);
                LivingEntity v =
                        sweepHit(
                                right ? WitherPoses.TRACK_FLY_CLAW_R : WitherPoses.TRACK_FLY_CLAW_L,
                                t,
                                2.2,
                                (float) cfg(WitherConfig.CLAW_DAMAGE, 24.0),
                                push);
                if (v != null) v.addEffect(new MobEffectInstance(MobEffects.WITHER, 80, 0), w);
            }
            if (t >= WitherData.T_CLAW) {
                setAction(WitherData.NONE);
                swoopCd = (int) (90 / aggression());
            }
        } else if (target != null) {
            Vec3 to = target.position().subtract(w.position());
            double dist = Math.sqrt(to.x * to.x + to.z * to.z);
            Vec3 dir = dist > 0.01 ? new Vec3(to.x / dist, 0, to.z / dist) : forward(w.getYRot());
            float wantYaw = (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG);
            w.setYRot(Mth.approachDegrees(w.getYRot(), wantYaw, 4.0f));
            float diff = Mth.wrapDegrees(wantYaw - w.getYRot());
            Vec3 goal;
            double max;
            if (swoopCd <= 0) {
                goal =
                        new Vec3(
                                target.getX() - dir.x * 9.3,
                                Math.max(target.getY(), ground) + 1.0,
                                target.getZ() - dir.z * 9.3);
                if (!Double.isNaN(floorY))
                    goal = new Vec3(goal.x, Math.max(goal.y, floorY), goal.z);
                max = 0.42;
                if (w.position().distanceTo(goal) < 1.8 && Math.abs(diff) < 18) {
                    flyClawSide ^= 1;
                    setAction(flyClawSide == 0 ? WitherData.FLY_CLAW_R : WitherData.FLY_CLAW_L);
                }
            } else {
                Vec3 side = new Vec3(-dir.z, 0, dir.x).scale(4.0 * Math.sin(w.tickCount * 0.021));
                goal =
                        new Vec3(
                                target.getX() - dir.x * 12 + side.x,
                                Math.max(target.getY(), ground) + HOVER_HEIGHT,
                                target.getZ() - dir.z * 12 + side.z);
                if (!Double.isNaN(floorY))
                    goal = new Vec3(goal.x, Math.max(goal.y, floorY), goal.z);
                max = 0.27;
            }
            Vec3 d = goal.subtract(w.position());
            double len = d.length();
            want = len < 0.05 ? Vec3.ZERO : d.scale(Math.min(max, len * 0.12) / len);
        } else {
            want =
                    new Vec3(
                            0,
                            Mth.clamp((ground + HOVER_HEIGHT - w.getY()) * 0.08, -0.15, 0.15),
                            0);
        }

        if (!Double.isNaN(floorY) && w.getY() < floorY)
            want =
                    new Vec3(
                            want.x,
                            Math.max(want.y, Math.min(0.3, (floorY - w.getY()) * 0.12 + 0.02)),
                            want.z);

        flyVel = flyVel.add(want.subtract(flyVel).scale(0.07));
        if (w.getY() + flyVel.y < ground + 0.7)
            flyVel = new Vec3(flyVel.x, Math.max(flyVel.y, 0.04), flyVel.z);

        if (handGap < 0)
            flyVel =
                    new Vec3(
                            flyVel.x,
                            Math.max(
                                    flyVel.y,
                                    Math.min(0.22, Math.max(flyVel.y, 0) + 0.04 - handGap * 0.04)),
                            flyVel.z);
        w.setDeltaMovement(Vec3.ZERO);
        w.move(MoverType.SELF, flyVel);
        if ((w.horizontalCollision || w.verticalCollision)
                && breakCd <= 0
                && flyVel.lengthSqr() > 1e-4) {
            breakObstacles(flyVel);
            breakCd = 12;
        }
        tickSkulls();
        if (action == WitherData.NONE) shoveOut();
    }

    private void publishFlyVel() {
        Vector3f now = w.getEntityData().get(WitherData.FLY_VEL);
        Vec3 v = state == WitherData.FLY ? flyVel : Vec3.ZERO;
        if (Math.abs(now.x - v.x) + Math.abs(now.y - v.y) + Math.abs(now.z - v.z) > 2e-4)
            w.getEntityData()
                    .set(WitherData.FLY_VEL, new Vector3f((float) v.x, (float) v.y, (float) v.z));
    }

    private void tickLoseAir() {
        int t = actionTicks;
        if (t == 2) sound(SoundEvents.WITHER_HURT, 6f, 0.5f);
        if (t == WitherData.T_LOSE_POP) {
            setHeads(2);
            sound(SoundEvents.WITHER_BREAK_BLOCK, 6f, 0.6f);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 5f, 0.7f);
            shockwave(w.position(), 9.0, 6f, 1.6);
            Vec3 hp = modelToWorld(w, WitherPoses.MOUTH_L_FLY, w.getYRot());
            level().sendParticles(
                            new ItemParticleOption(
                                    ParticleTypes.ITEM, new ItemStack(Items.WITHER_SKELETON_SKULL)),
                            hp.x,
                            hp.y,
                            hp.z,
                            40,
                            0.5,
                            0.5,
                            0.5,
                            0.25);
            level().sendParticles(
                            ParticleTypes.LARGE_SMOKE, hp.x, hp.y, hp.z, 20, 0.6, 0.6, 0.6, 0.05);
        }
        if (t < WitherData.T_LOSE_POP) {
            flyVel = flyVel.scale(0.9);
        } else {
            flyVel =
                    new Vec3(
                            flyVel.x * 0.94 + w.getRandom().nextGaussian() * 0.035,
                            Math.max(flyVel.y - 0.012, -0.35),
                            flyVel.z * 0.94 + w.getRandom().nextGaussian() * 0.035);
            w.setYRot(w.getYRot() + 2.5f * Mth.sin(t * 0.6f));
        }
        w.setDeltaMovement(Vec3.ZERO);
        w.move(MoverType.SELF, flyVel);
        if (t >= WitherData.T_LOSE) {
            setAction(WitherData.NONE);
            vy = flyVel.y;
            setState(WitherData.FALL);
        }
    }

    private void tickFall() {
        vy = Math.max(vy - 0.08, -2.4);
        flyVel = new Vec3(flyVel.x * 0.96, vy, flyVel.z * 0.96);
        w.setDeltaMovement(Vec3.ZERO);
        w.move(MoverType.SELF, flyVel);
        if (w.onGround() || stateTicks > 200) {
            vy = 0;
            flyVel = Vec3.ZERO;
            setState(WitherData.IDLE);
            setAction(WitherData.CRASH);
            sound(SoundEvents.GENERIC_EXPLODE.value(), 6f, 0.4f);
            sound(SoundEvents.WITHER_BREAK_BLOCK, 5f, 0.5f);
            shockwave(w.position(), 8.0, 14f, 1.3);
            BlockState under =
                    w.level()
                            .getBlockState(BlockPos.containing(w.getX(), w.getY() - 0.3, w.getZ()));
            if (!under.isAir()) {
                for (float[] hand : new float[][] {WitherPoses.HAND_R, WitherPoses.HAND_L}) {
                    Vec3 h = modelToWorld(w, hand, w.getYRot());
                    level().sendParticles(
                                    new BlockParticleOption(ParticleTypes.BLOCK, under),
                                    h.x,
                                    w.getY() + 0.2,
                                    h.z,
                                    45,
                                    1.4,
                                    0.2,
                                    1.4,
                                    0.3);
                }
            }
            level().sendParticles(
                            ParticleTypes.CAMPFIRE_COSY_SMOKE,
                            w.getX(),
                            w.getY() + 0.3,
                            w.getZ(),
                            30,
                            3.0,
                            0.2,
                            3.0,
                            0.02);
        }
    }

    static final double LASER_YAW = 72, LASER_PITCH_DOWN = -62, LASER_PITCH_UP = 28;

    private Vec3 clampAim(Vec3 want) {
        double yaw = Math.toDegrees(Math.atan2(-want.x, want.z));
        double pitch = Math.toDegrees(Math.asin(Mth.clamp(want.y, -1, 1)));
        double dy = Mth.clamp(Mth.wrapDegrees(yaw - w.getYRot()), -LASER_YAW, LASER_YAW);
        pitch = Mth.clamp(pitch, LASER_PITCH_DOWN, LASER_PITCH_UP);
        double cp = Math.cos(Math.toRadians(pitch));
        return forward((float) (w.getYRot() + dy))
                .scale(cp)
                .add(0, Math.sin(Math.toRadians(pitch)), 0)
                .normalize();
    }

    private Vec3 laserNeck() {
        return modelToWorld(w, WitherPoses.LASER_NECK, w.getYRot());
    }

    private Vec3 laserMouth() {
        Vec3 neck = laserNeck();
        float[] m = WitherPoses.LASER_MOUTH, n = WitherPoses.LASER_NECK;
        double h = Math.sqrt((m[0] - n[0]) * (m[0] - n[0]) + (m[2] - n[2]) * (m[2] - n[2])) / 16.0,
                dy = (m[1] - n[1]) / 16.0;
        Vec3 flat = new Vec3(laserAim.x, 0, laserAim.z);
        flat = flat.lengthSqr() < 1e-6 ? forward(w.getYRot()) : flat.normalize();
        return neck.add(flat.scale(h)).add(0, dy, 0);
    }

    private void trackLaser(double degPerTick) {
        if (laserAim == null)
            laserAim = clampAim(forward(w.getYRot()).add(0, -0.25, 0).normalize());
        if (target == null || !valid(target)) return;
        Vec3 want =
                clampAim(
                        target.position()
                                .add(0, target.getBbHeight() * 0.5, 0)
                                .subtract(laserNeck())
                                .normalize());
        double ang = Math.acos(Mth.clamp(laserAim.dot(want), -1, 1));
        if (ang > 1e-4) {
            double k = Math.min(1.0, Math.toRadians(degPerTick) / ang);
            laserAim = clampAim(laserAim.scale(1 - k).add(want.scale(k)).normalize());
        }
    }

    private Beam castBeam() {
        Vec3 mouth = laserMouth();
        Vec3 far = mouth.add(laserAim.scale(64));
        BlockHitResult bh =
                w.level()
                        .clip(
                                new ClipContext(
                                        mouth,
                                        far,
                                        ClipContext.Block.COLLIDER,
                                        ClipContext.Fluid.NONE,
                                        w));
        return new Beam(mouth, bh.getType() == HitResult.Type.MISS ? far : bh.getLocation());
    }

    private void publishBeam(Vec3 to) {
        w.getEntityData()
                .set(
                        WitherData.BEAM,
                        to == null
                                ? new Vector3f(0, WitherData.BEAM_NONE, 0)
                                : new Vector3f((float) to.x, (float) to.y, (float) to.z));
    }

    private void tickLaser(int t) {
        switch (action) {
            case WitherData.LASER_PREP -> {
                if (t == 1) {
                    sound(SoundEvents.WITHER_SPAWN, 4f, 1.6f);
                    sound(SoundEvents.BEACON_ACTIVATE, 6f, 0.5f);
                    beams.clear();
                    exposure.clear();
                    laserAim = null;

                    LivingEntity pl = findTarget();
                    if (pl != null) target = pl;
                }
                if (t == 22) sound(SoundEvents.GENERIC_EXPLODE.value(), 3f, 0.6f);

                if (t < 20 && target != null) {
                    Vec3 to = target.position().subtract(w.position());
                    w.setYRot(
                            Mth.approachDegrees(
                                    w.getYRot(),
                                    (float) (Mth.atan2(-to.x, to.z) * Mth.RAD_TO_DEG),
                                    6f));
                }

                trackLaser(t < WitherData.T_LASER_PREP - 10 ? 5.0 : 0.6);
                publishBeam(castBeam().to);
                if (t % 10 == 0) sound(SoundEvents.BEACON_AMBIENT, 6f, 0.6f + t / 120f);
                if (t == WitherData.T_LASER_PREP - 10)
                    sound(SoundEvents.RESPAWN_ANCHOR_CHARGE, 8f, 1.6f);
                if (t >= WitherData.T_LASER_PREP) {
                    setAction(WitherData.LASER_FIRE);
                    sound(SoundEvents.WARDEN_SONIC_BOOM, 8f, 0.6f);
                }
            }
            case WitherData.LASER_FIRE -> {
                trackLaser(cfg(WitherConfig.LASER_TURN, 0.8));
                Beam now = castBeam();
                publishBeam(now.to);
                beams.addLast(now);

                if (beams.size() > BEAM_DELAY) {
                    Beam b = beams.removeFirst();
                    beamDamage(b);
                    if (t % 4 == 0) {
                        level().sendParticles(
                                        ParticleTypes.EXPLOSION,
                                        b.to.x,
                                        b.to.y + 0.3,
                                        b.to.z,
                                        1,
                                        0.3,
                                        0.1,
                                        0.3,
                                        0);
                        level().sendParticles(
                                        ParticleTypes.SQUID_INK,
                                        b.to.x,
                                        b.to.y + 0.3,
                                        b.to.z,
                                        6,
                                        0.4,
                                        0.2,
                                        0.4,
                                        0.06);
                    }
                }
                if (t % 20 == 1) sound(SoundEvents.BEACON_POWER_SELECT, 8f, 0.4f);
                if (t % 6 == 0) sound(SoundEvents.FIRE_AMBIENT, 6f, 0.4f);
                if (t >= WitherData.T_LASER_FIRE) {
                    beams.clear();
                    exposure.clear();
                    publishBeam(null);
                    setAction(WitherData.LASER_END);
                    sound(SoundEvents.BEACON_DEACTIVATE, 6f, 0.6f);
                    sound(SoundEvents.WITHER_HURT, 5f, 0.5f);
                }
            }
            default -> {
                if (t >= WitherData.T_LASER_END) {
                    setAction(WitherData.NONE);
                    attackCd = 25;
                }
            }
        }
    }

    private final Map<Integer, int[]> exposure = new HashMap<>();

    private void beamDamage(Beam b) {
        float base = (float) cfg(WitherConfig.LASER_DAMAGE, 6.0);
        int interval = WitherConfig.i(WitherConfig.LASER_INTERVAL, 6);
        float ramp = (float) cfg(WitherConfig.LASER_RAMP, 0.35);
        int now = w.tickCount;
        for (LivingEntity le :
                w.level()
                        .getEntitiesOfClass(
                                LivingEntity.class,
                                new AABB(b.from, b.to).inflate(BEAM_RADIUS + 1),
                                this::hittable)) {
            if (segBoxDistFine(b.from, b.to, le.getBoundingBox()) > BEAM_RADIUS) continue;
            Vec3 c = le.position().add(0, le.getBbHeight() * 0.5, 0);
            boolean seen = false;
            for (Vec3 p : new Vec3[] {c, le.getEyePosition()}) {
                if (w.level()
                                .clip(
                                        new ClipContext(
                                                b.from,
                                                p,
                                                ClipContext.Block.COLLIDER,
                                                ClipContext.Fluid.NONE,
                                                w))
                                .getType()
                        == HitResult.Type.MISS) {
                    seen = true;
                    break;
                }
            }
            if (!seen) continue;
            // ex = {hits in a row, last hit tick, last tick seen}. Stepping out of the beam for
            // more than 4 ticks resets the ramp, staying in it makes every hit hurt more.
            int[] ex = exposure.computeIfAbsent(le.getId(), k -> new int[] {0, -1000, -1000});
            if (now - ex[2] > 4) ex[0] = 0;
            ex[2] = now;
            if (now - ex[1] < interval) continue;
            ex[1] = now;
            float dmg = base * (1f + ramp * ex[0]);
            ex[0]++;
            le.invulnerableTime = 0;
            le.hurt(w.damageSources().indirectMagic(w, w), dmg);
            le.addEffect(new MobEffectInstance(MobEffects.WITHER, 60, 0), w);
        }
    }

    static double segBoxDistFine(Vec3 a, Vec3 b, AABB bb) {
        Vec3 c = bb.getCenter();
        Vec3 ab = b.subtract(a);
        double l2 = ab.lengthSqr();
        double k = l2 < 1e-9 ? 0 : Mth.clamp(c.subtract(a).dot(ab) / l2, 0, 1);
        double span = l2 < 1e-9 ? 0 : 2.5 / Math.sqrt(l2);
        return segBoxDist(
                a.add(ab.scale(Math.max(0, k - span))), a.add(ab.scale(Math.min(1, k + span))), bb);
    }

    private LivingEntity sweepHit(float[][] tr, int t, double radius, float dmg, Vec3 push) {
        Vec3 a = track(tr, t - 1), b = track(tr, t);
        LivingEntity first = null;
        for (LivingEntity le :
                w.level()
                        .getEntitiesOfClass(
                                LivingEntity.class,
                                new AABB(a, b).inflate(radius + 2),
                                this::hittable)) {
            if (hitThisAction.contains(le.getId())) continue;
            if (segBoxDist(a, b, le.getBoundingBox()) > radius) continue;
            hitThisAction.add(le.getId());
            le.invulnerableTime = 0;
            le.hurt(w.damageSources().mobAttack(w), dmg);
            if (push.lengthSqr() > 0) {
                le.push(push.x, push.y, push.z);
                le.hurtMarked = true;
            }
            if (first == null) first = le;
        }
        return first;
    }

    static double segBoxDist(Vec3 a, Vec3 b, AABB bb) {
        double best = 1e9;
        for (int i = 0; i <= 8; i++) {
            Vec3 p = a.lerp(b, i / 8.0);
            double dx = Math.max(0, Math.max(bb.minX - p.x, p.x - bb.maxX));
            double dy = Math.max(0, Math.max(bb.minY - p.y, p.y - bb.maxY));
            double dz = Math.max(0, Math.max(bb.minZ - p.z, p.z - bb.maxZ));
            best = Math.min(best, Math.sqrt(dx * dx + dy * dy + dz * dz));
        }
        return best;
    }

    private void shockwave(Vec3 c, double r, float dmg, double kb) {
        for (LivingEntity le :
                w.level()
                        .getEntitiesOfClass(
                                LivingEntity.class,
                                new AABB(c, c).inflate(r, 4, r),
                                this::hittable)) {
            Vec3 d = le.position().subtract(c);
            double h = Math.sqrt(d.x * d.x + d.z * d.z);
            if (h > r || Math.abs(d.y) > 3.5) continue;
            double f = 1.0 - h / r;
            if (dmg > 0) {
                le.invulnerableTime = 0;
                le.hurt(w.damageSources().mobAttack(w), (float) (dmg * (0.4 + 0.6 * f)));
            }
            Vec3 out = h > 0.01 ? new Vec3(d.x / h, 0, d.z / h) : forward(w.getYRot());
            le.setDeltaMovement(
                    le.getDeltaMovement()
                            .add(out.x * kb * (0.5 + f), 0.45 + 0.4 * f, out.z * kb * (0.5 + f)));
            le.hurtMarked = true;
        }
    }

    private void breakObstacles(Vec3 move) {
        if (!w.level().getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) return;
        Vec3 dir = move.normalize();
        AABB box = w.getBoundingBox().move(dir.x * 1.2, 0, dir.z * 1.2).inflate(0.2, 0, 0.2);

        box = new AABB(box.minX, w.getY() + 1.05, box.minZ, box.maxX, box.maxY, box.maxZ);
        breakAround(box, 24);
    }

    private void breakAround(AABB box, int limit) {
        int n = 0;
        for (BlockPos p :
                BlockPos.betweenClosed(
                        Mth.floor(box.minX),
                        Mth.floor(box.minY),
                        Mth.floor(box.minZ),
                        Mth.floor(box.maxX),
                        Mth.floor(box.maxY),
                        Mth.floor(box.maxZ))) {
            BlockState bs = w.level().getBlockState(p);
            if (bs.isAir() || !WitherBoss.canDestroy(bs) || bs.getDestroySpeed(w.level(), p) < 0)
                continue;
            if (!EventHooks.canEntityGrief(w.level(), w)) return;
            w.level().destroyBlock(p.immutable(), true, w);
            if (++n >= limit) break;
        }
        if (n > 0 && !w.isSilent()) w.level().levelEvent(null, 1022, w.blockPosition(), 0);
    }

    public static double groundAt(Level lv, double x, double z, double fromY) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int top = Mth.floor(fromY);
        for (int y = top; y > top - 48 && y > lv.getMinBuildHeight(); y--) {
            mp.set(Mth.floor(x), y, Mth.floor(z));
            BlockState bs = lv.getBlockState(mp);
            if (!bs.isAir() && bs.blocksMotion()) return y + 1.0;
        }
        return Double.NaN;
    }

    public void save(CompoundTag tag) {
        // Old Rtnb* keys on purpose, so Withers saved by Return to New Bosses keep their state.
        tag.putInt("RtnbHeads", heads());
        tag.putInt(
                "RtnbState",
                state == WitherData.DASH_AIR || state == WitherData.FALL ? WitherData.IDLE : state);
        tag.putBoolean("RtnbUlt", ultUsed);
        ListTag l = new ListTag();
        for (BlockPos p : statue) l.add(NbtUtils.writeBlockPos(p));
        tag.put("RtnbStatue", l);
    }

    public void load(CompoundTag tag) {
        if (tag.contains("RtnbHeads")) setHeads(Math.max(1, tag.getInt("RtnbHeads")));
        if (tag.contains("RtnbState")) state = tag.getInt("RtnbState");
        ultUsed = tag.getBoolean("RtnbUlt");
        statue.clear();
        if (tag.contains("RtnbStatue", Tag.TAG_LIST)) {
            ListTag l = tag.getList("RtnbStatue", Tag.TAG_INT_ARRAY);
            for (int i = 0; i < l.size(); i++) {
                int[] a = ((IntArrayTag) l.get(i)).getAsIntArray();
                if (a.length == 3) statue.add(new BlockPos(a[0], a[1], a[2]));
            }
        }
    }

    public void forceAction(int a) {
        if (state == WitherData.BIRTH || state == WitherData.DASH_AIR || state == WitherData.FALL)
            return;
        if (target == null) target = findTarget();
        if (a == WitherData.LASER_PREP && state != WitherData.IDLE) setState(WitherData.IDLE);
        releaseHeld();
        setAction(a);
    }

    public void forceHeads(int n) {
        setHeads(Mth.clamp(n, 1, 3));
    }

    public int state() {
        return state;
    }

    public int action() {
        return action;
    }

    public LivingEntity target() {
        return target;
    }

    public int clientState() {
        return WitherData.id(w.getEntityData().get(WitherData.STATE));
    }
}
