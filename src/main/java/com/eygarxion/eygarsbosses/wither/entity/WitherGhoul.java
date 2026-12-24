package com.eygarxion.eygarsbosses.wither.entity;

import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.registry.ModRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.animation.AnimatableManager;
import software.bernie.geckolib.animation.AnimationController;
import software.bernie.geckolib.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

import java.util.UUID;

/** Claws its way out of soul sand and runs its prey down. Three of them come at once. */
public class WitherGhoul extends Monster implements GeoEntity {
    private static final int EMERGE = 0,
            HUNT = 1,
            CROUCH = 2,
            LEAP = 3,
            LAND = 4,
            SWIPE_R = 5,
            SWIPE_L = 6;
    private static final int[] LENGTH = {36, 0, 11, 40, 10, 18, 18};
    private static final int SWIPE_HIT = 10;
    // claws at arm's length; closer than that it would stand inside whoever it is after
    private static final double REACH = 2.1, STAND = 3.1;

    private static final EntityDataAccessor<Integer> MODE =
            SynchedEntityData.defineId(WitherGhoul.class, EntityDataSerializers.INT);

    private static final String P = "animation.wither_ghoul.";
    private static final RawAnimation RUN = RawAnimation.begin().thenLoop(P + "run"),
            IDLE = RawAnimation.begin().thenLoop(P + "idle"),
            DEATH = RawAnimation.begin().thenPlayAndHold(P + "death");
    private static final RawAnimation[] CLIPS = {
        RawAnimation.begin().thenPlayAndHold(P + "emerge"),
        null,
        RawAnimation.begin().thenPlayAndHold(P + "crouch"),
        RawAnimation.begin().thenLoop(P + "leap"),
        RawAnimation.begin().thenPlayAndHold(P + "land"),
        RawAnimation.begin().thenPlayAndHold(P + "swipe_r"),
        RawAnimation.begin().thenPlayAndHold(P + "swipe_l")
    };
    // blocks per tick at which the feet of the run clip don't slide
    private static final double RUN_PACE = 0.28;

    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private UUID wither;
    private int alone, modeTicks, rest, leapRest = 50;
    private boolean left, struck;

    public WitherGhoul(EntityType<? extends WitherGhoul> type, Level level) {
        super(type, level);
        xpReward = 5;
    }

    public static AttributeSupplier.Builder attributes() {
        return Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40)
                .add(Attributes.ATTACK_DAMAGE, 8)
                .add(Attributes.ARMOR, 4)
                .add(Attributes.MOVEMENT_SPEED, 0.355)
                .add(Attributes.STEP_HEIGHT, 1.1)
                .add(Attributes.KNOCKBACK_RESISTANCE, 0.7)
                .add(Attributes.SAFE_FALL_DISTANCE, 12)
                .add(Attributes.FOLLOW_RANGE, 64);
    }

    public static void rise(ServerLevel lv, Vec3 at, WitherBoss w, LivingEntity prey) {
        WitherGhoul g = ModRegistry.WITHER_GHOUL.get().create(lv);
        if (g == null) return;
        g.wither = w.getUUID();
        g.getAttribute(Attributes.MAX_HEALTH)
                .setBaseValue(WitherConfig.d(WitherConfig.GHOUL_HEALTH, 40));
        g.getAttribute(Attributes.ATTACK_DAMAGE)
                .setBaseValue(WitherConfig.d(WitherConfig.GHOUL_DAMAGE, 8));
        g.setHealth(g.getMaxHealth());
        float yaw = yawTo(at, prey.position());
        g.moveTo(at.x, at.y, at.z, yaw, 0);
        g.yBodyRot = g.yHeadRot = yaw;
        g.setTarget(prey instanceof WitherBoss ? null : prey);
        g.setPersistenceRequired();
        lv.addFreshEntity(g);
    }

    private static float yawTo(Vec3 from, Vec3 to) {
        return (float) (Mth.atan2(to.z - from.z, to.x - from.x) * Mth.RAD_TO_DEG) - 90;
    }

    public boolean belongsTo(WitherBoss w) {
        return w.getUUID().equals(wither);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b);
        b.define(MODE, EMERGE);
    }

    private int mode() {
        return entityData.get(MODE);
    }

    private void setMode(int m) {
        entityData.set(MODE, m);
        modeTicks = 0;
        struck = false;
    }

    @Override
    protected void registerGoals() {}

    @Override
    protected void customServerAiStep() {
        super.customServerAiStep();
        ServerLevel lv = (ServerLevel) level();
        if (tickCount % 10 == 0 && orphaned(lv)) {
            crumble(lv);
            discard();
            return;
        }
        if (getTarget() == null || !canAttack(getTarget()) || tickCount % 60 == 0) {
            Player near =
                    lv.getNearestPlayer(getX(), getY(), getZ(), 48, e -> canAttack((Player) e));
            if (near != null || getTarget() != null && !canAttack(getTarget())) setTarget(near);
        }
        LivingEntity t = getTarget();
        int m = mode();
        modeTicks++;
        if (rest > 0) rest--;
        if (leapRest > 0) leapRest--;
        switch (m) {
            case EMERGE -> emerge(lv, t);
            case CROUCH -> {
                getNavigation().stop();
                if (t != null) face(t, 14);
                if (modeTicks >= LENGTH[CROUCH]) leap(t);
            }
            case LEAP -> {
                if (t != null && getBoundingBox().inflate(0.5).intersects(t.getBoundingBox()))
                    strike(t, 1.2f);
                if (onGround() && modeTicks > 3 || modeTicks > LENGTH[LEAP]) {
                    playSound(SoundEvents.RAVAGER_STEP, 1.6f, 0.7f);
                    setMode(LAND);
                }
            }
            case LAND -> {
                if (modeTicks >= LENGTH[LAND]) setMode(HUNT);
            }
            case SWIPE_R, SWIPE_L -> swipe(t);
            default -> hunt(t);
        }
    }

    /** They belong to the fight: no Wither, no ghouls. Stragglers fall apart too. */
    private boolean orphaned(ServerLevel lv) {
        if (wither == null) return false;
        Entity w = lv.getEntity(wither);
        boolean near = w instanceof WitherBoss b && b.isAlive() && distanceToSqr(b) < 72 * 72;
        alone = near ? 0 : alone + 1;
        return w instanceof WitherBoss b && b.isDeadOrDying() || alone > 12;
    }

    private void emerge(ServerLevel lv, LivingEntity t) {
        getNavigation().stop();
        if (t != null && modeTicks > 20) face(t, 8);
        if (modeTicks % 2 == 0 && modeTicks < 26) dust(lv, 9, 0.7);
        if (modeTicks % 7 == 1 && modeTicks < 26)
            playSound(SoundEvents.SOUL_SAND_BREAK, 2f, 0.5f + random.nextFloat() * 0.2f);
        if (modeTicks == 24) playSound(SoundEvents.WITHER_SKELETON_AMBIENT, 2.5f, 0.55f);
        if (modeTicks >= LENGTH[EMERGE]) setMode(HUNT);
    }

    private void hunt(LivingEntity t) {
        if (t == null) {
            getNavigation().stop();
            return;
        }
        double d = position().subtract(t.position()).horizontalDistance();
        face(t, 10);
        if (rest <= 0 && inReach(t)) {
            left = !left;
            setMode(left ? SWIPE_L : SWIPE_R);
            return;
        }
        if (leapRest <= 0 && onGround() && d > 5.5 && d < 11 && hasLineOfSight(t)) {
            setMode(CROUCH);
            playSound(SoundEvents.WITHER_SKELETON_HURT, 1.5f, 0.5f);
            return;
        }
        if (tickCount % 4 != 0) return;
        Vec3 to = besides(t);
        if (to.distanceToSqr(position()) < 0.4) getNavigation().stop();
        else if (!getNavigation().moveTo(to.x, to.y, to.z, 1)) getNavigation().moveTo(t, 1);
    }

    /** A place next to the prey that no other ghoul is after, so they close in from all sides. */
    private Vec3 besides(LivingEntity t) {
        double a = Math.atan2(getZ() - t.getZ(), getX() - t.getX()), turn = 0;
        for (WitherGhoul o :
                level().getEntitiesOfClass(WitherGhoul.class, t.getBoundingBox().inflate(14))) {
            if (o == this || !o.isAlive()) continue;
            double b = Math.atan2(o.getZ() - t.getZ(), o.getX() - t.getX());
            double off = Mth.wrapDegrees(Math.toDegrees(a - b)) * Mth.DEG_TO_RAD;
            if (Math.abs(off) < 1.8) turn += Math.copySign(1.8 - Math.abs(off), off) * 0.5;
        }
        a += Mth.clamp(turn, -0.9, 0.9);
        return t.position().add(Math.cos(a) * STAND, 0, Math.sin(a) * STAND);
    }

    private boolean inReach(LivingEntity t) {
        return getBoundingBox().inflate(REACH, 0.8, REACH).intersects(t.getBoundingBox());
    }

    private void face(LivingEntity t, float turn) {
        getLookControl().setLookAt(t, 30, 30);
        setYRot(Mth.approachDegrees(getYRot(), yawTo(position(), t.position()), turn));
        yBodyRot = getYRot();
    }

    private void swipe(LivingEntity t) {
        if (t != null && modeTicks < SWIPE_HIT) {
            face(t, 12);
            if (!inReach(t)) getNavigation().moveTo(t, 0.8);
            else getNavigation().stop();
        }
        if (modeTicks == SWIPE_HIT - 2) playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f, 0.6f);
        if (modeTicks == SWIPE_HIT) {
            getNavigation().stop();
            Vec3 look = Vec3.directionFromRotation(0, getYRot());
            for (LivingEntity e :
                    level().getEntitiesOfClass(
                                    LivingEntity.class,
                                    getBoundingBox().inflate(REACH + 0.5, 0.8, REACH + 0.5),
                                    e -> e == t || e instanceof Player && canAttack(e))) {
                Vec3 to = e.position().subtract(position()).multiply(1, 0, 1).normalize();
                if (to.dot(look) > 0.2) strike(e, 1);
            }
        }
        if (modeTicks >= LENGTH[mode()]) {
            setMode(HUNT);
            rest = 8 + random.nextInt(10);
        }
    }

    private void leap(LivingEntity t) {
        setMode(LEAP);
        leapRest = 110 + random.nextInt(60);
        if (t == null) return;
        Vec3 d = t.position().add(t.getDeltaMovement().multiply(6, 0, 6)).subtract(position());
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        double time = Mth.clamp(flat / 0.8, 8, 15);
        // 0.09 and 0.08 are what drag and gravity take away every tick
        double push = 0.09 / (1 - Math.pow(0.91, time));
        double up = Mth.clamp(d.y / time + 0.042 * time, 0.35, 1.1);
        setDeltaMovement(d.x * push, up, d.z * push);
        hasImpulse = true;
        playSound(SoundEvents.PHANTOM_SWOOP, 2f, 0.6f);
    }

    private void strike(LivingEntity e, float power) {
        if (struck && mode() == LEAP) return;
        struck = true;
        float dmg = (float) getAttributeValue(Attributes.ATTACK_DAMAGE) * power;
        if (!e.hurt(damageSources().mobAttack(this), dmg)) return;
        e.addEffect(new MobEffectInstance(MobEffects.WITHER, 70, 0), this);
        e.knockback(0.5 * power, getX() - e.getX(), getZ() - e.getZ());
        playSound(SoundEvents.PLAYER_ATTACK_STRONG, 1.2f, 0.6f);
    }

    private void dust(ServerLevel lv, int n, double wide) {
        BlockState under = lv.getBlockState(BlockPos.containing(getX(), getY() - 0.2, getZ()));
        if (!under.isAir())
            lv.sendParticles(
                    new BlockParticleOption(ParticleTypes.BLOCK, under),
                    getX(),
                    getY() + 0.2,
                    getZ(),
                    n,
                    wide,
                    0.2,
                    wide,
                    0.15);
    }

    private void crumble(ServerLevel lv) {
        lv.sendParticles(
                ParticleTypes.LARGE_SMOKE, getX(), getY() + 1, getZ(), 24, 0.9, 0.7, 0.9, 0.02);
        lv.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1, getZ(), 8, 0.6, 0.6, 0.6, 0.05);
        lv.playSound(
                null, blockPosition(), SoundEvents.BONE_BLOCK_BREAK, SoundSource.HOSTILE, 2f, 0.5f);
    }

    @Override
    public boolean canAttack(LivingEntity e) {
        if (e instanceof WitherBoss || e instanceof WitherGhoul) return false;
        return super.canAttack(e) && distanceToSqr(e) < 64 * 64;
    }

    @Override
    public boolean isInvulnerableTo(DamageSource src) {
        return src.getEntity() instanceof WitherBoss
                || src.getEntity() instanceof WitherGhoul
                || mode() == EMERGE && modeTicks < 14
                || super.isInvulnerableTo(src);
    }

    @Override
    public boolean canBeAffected(MobEffectInstance effect) {
        return !effect.is(MobEffects.WITHER) && super.canBeAffected(effect);
    }

    @Override
    public boolean isPushable() {
        return mode() != EMERGE && super.isPushable();
    }

    @Override
    protected void tickDeath() {
        if (++deathTime < 30 || level().isClientSide) return;
        crumble((ServerLevel) level());
        remove(RemovalReason.KILLED);
    }

    // soul sand holds everybody else back
    @Override
    protected float getBlockSpeedFactor() {
        return 1;
    }

    @Override
    public void aiStep() {
        super.aiStep();
        if (level().isClientSide && isAlive() && random.nextInt(9) == 0)
            level().addParticle(
                            ParticleTypes.SOUL,
                            getRandomX(0.4),
                            getY() + 1.6,
                            getRandomZ(0.4),
                            0,
                            0.02,
                            0);
    }

    @Override
    public void addAdditionalSaveData(CompoundTag tag) {
        super.addAdditionalSaveData(tag);
        if (wither != null) tag.putUUID("Wither", wither);
    }

    @Override
    public void readAdditionalSaveData(CompoundTag tag) {
        super.readAdditionalSaveData(tag);
        if (tag.hasUUID("Wither")) wither = tag.getUUID("Wither");
        setMode(HUNT);
    }

    @Override
    protected SoundEvent getAmbientSound() {
        return SoundEvents.WITHER_SKELETON_AMBIENT;
    }

    @Override
    protected SoundEvent getHurtSound(DamageSource src) {
        return SoundEvents.WITHER_SKELETON_HURT;
    }

    @Override
    protected SoundEvent getDeathSound() {
        return SoundEvents.WITHER_SKELETON_DEATH;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState bs) {
        playSound(SoundEvents.WITHER_SKELETON_STEP, 0.7f, 0.6f);
    }

    @Override
    public float getVoicePitch() {
        return 0.55f + random.nextFloat() * 0.15f;
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controllers) {
        controllers.add(
                new AnimationController<>(
                        this,
                        "move",
                        3,
                        s -> {
                            if (isDeadOrDying()) return s.setAndContinue(DEATH);
                            RawAnimation c = CLIPS[mode()];
                            s.getController().setAnimationSpeed(1);
                            if (c != null) return s.setAndContinue(c);
                            double pace = Math.hypot(getX() - xo, getZ() - zo);
                            if (pace < 0.03) return s.setAndContinue(IDLE);
                            s.getController()
                                    .setAnimationSpeed(Mth.clamp(pace / RUN_PACE, 0.5, 1.6));
                            return s.setAndContinue(RUN);
                        }));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
