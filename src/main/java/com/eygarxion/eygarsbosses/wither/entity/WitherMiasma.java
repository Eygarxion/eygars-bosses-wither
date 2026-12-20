package com.eygarxion.eygarsbosses.wither.entity;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;

import org.joml.Vector3f;

public class WitherMiasma extends Entity {
    private static final EntityDataAccessor<Float> RADIUS =
            SynchedEntityData.defineId(WitherMiasma.class, EntityDataSerializers.FLOAT);
    private static final DustParticleOptions BLACK =
            new DustParticleOptions(new Vector3f(0.03f, 0.03f, 0.04f), 3.5f);
    private static final DustParticleOptions SOOT =
            new DustParticleOptions(new Vector3f(0.10f, 0.09f, 0.11f), 2.5f);
    private int life = 240;
    private float targetRadius = 2.5f;

    public WitherMiasma(EntityType<? extends WitherMiasma> type, Level level) {
        super(type, level);
        this.noPhysics = true;
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder b) {
        b.define(RADIUS, 2.5f);
    }

    public float radius() {
        return this.entityData.get(RADIUS);
    }

    public void setLife(int ticks) {
        this.life = ticks;
    }

    public void growTo(float r) {
        this.targetRadius = Math.max(this.targetRadius, r);
    }

    @Override
    public void tick() {
        super.tick();
        float r = radius();
        if (this.level().isClientSide) {
            RandomSource rnd = this.random;
            int n = Math.min(36, 4 + (int) (r * 2.2f));
            for (int i = 0; i < n; i++) {
                double a = rnd.nextDouble() * Math.PI * 2, d = Math.sqrt(rnd.nextDouble()) * r;
                double x = this.getX() + Math.cos(a) * d, z = this.getZ() + Math.sin(a) * d;
                double y = this.getY() + rnd.nextDouble() * 0.9;
                int k = rnd.nextInt(10);
                if (k < 4) this.level().addParticle(BLACK, x, y, z, 0, 0.01, 0);
                else if (k < 7)
                    this.level()
                            .addParticle(
                                    ParticleTypes.LARGE_SMOKE,
                                    x,
                                    y,
                                    z,
                                    rnd.nextGaussian() * 0.01,
                                    0.012,
                                    rnd.nextGaussian() * 0.01);
                else if (k < 9) this.level().addParticle(SOOT, x, y + 0.6, z, 0, 0.005, 0);
                else this.level().addParticle(ParticleTypes.SQUID_INK, x, y, z, 0, 0.02, 0);
            }
            return;
        }

        if (r < targetRadius) r = Math.min(targetRadius, r + 0.6f);
        if (life < 40) r = Math.max(0.5f, r - targetRadius / 40f);
        this.entityData.set(RADIUS, r);
        if (--life <= 0) {
            this.discard();
            return;
        }
        if (this.tickCount % 10 == 0) {
            AABB box =
                    new AABB(
                            this.getX() - r,
                            this.getY() - 0.5,
                            this.getZ() - r,
                            this.getX() + r,
                            this.getY() + 2.6,
                            this.getZ() + r);
            for (LivingEntity le : this.level().getEntitiesOfClass(LivingEntity.class, box)) {
                if (le instanceof WitherBoss || le.getType().is(EntityTypeTags.UNDEAD)) continue;
                double dx = le.getX() - this.getX(), dz = le.getZ() - this.getZ();
                if (dx * dx + dz * dz > r * r) continue;
                le.addEffect(new MobEffectInstance(MobEffects.WITHER, 100, 1), this);
                le.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false), this);
            }
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean hurt(DamageSource s, float a) {
        return false;
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {
        life = tag.getInt("Life");
        targetRadius = tag.getFloat("Radius");
        this.entityData.set(RADIUS, Mth.clamp(targetRadius, 0.5f, 40f));
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {
        tag.putInt("Life", life);
        tag.putFloat("Radius", targetRadius);
    }
}
