package com.eygarxion.eygarsbosses.wither.mixin;

import com.eygarxion.eygarsbosses.wither.ClientHooks;
import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.boss.WitherAccess;
import com.eygarxion.eygarsbosses.wither.boss.WitherBrain;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes;
import com.eygarxion.eygarsbosses.wither.boss.WitherPart;

import net.minecraft.core.Holder;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.attributes.RangedAttribute;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(WitherBoss.class)
public abstract class WitherBossMixin extends Monster implements WitherAccess {
    static {
        WitherData.STATE = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
        WitherData.ACTION = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
        WitherData.TARGET = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
        WitherData.HEADS = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
        WitherData.SHOT = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
        WitherData.BEAM =
                SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.VECTOR3);
        WitherData.TUCK_R =
                SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.FLOAT);
        WitherData.FLY_VEL =
                SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.VECTOR3);
        WitherData.TUCK_L =
                SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.FLOAT);
        WitherData.HELD = SynchedEntityData.defineId(WitherBoss.class, EntityDataSerializers.INT);
    }

    @Unique private WitherBrain eygarsWither$brain;
    @Unique private boolean eygarsWither$dropNow;
    @Unique private WitherPart[] eygarsWither$parts;
    @Unique private WitherHitboxes eygarsWither$hitboxes;
    @Unique private boolean eygarsWither$hbOk;

    protected WitherBossMixin(EntityType<? extends Monster> type, Level level) {
        super(type, level);
    }

    @Unique
    private static boolean eygarsWither$on() {
        return WitherConfig.b(WitherConfig.ENABLED, true);
    }

    @Override
    public WitherBrain eygarsWither$brain() {
        if (eygarsWither$brain == null)
            eygarsWither$brain = new WitherBrain((WitherBoss) (Object) this);
        return eygarsWither$brain;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void eygarsWither$init(
            EntityType<? extends WitherBoss> type, Level level, CallbackInfo ci) {
        if (!eygarsWither$on()) return;
        AttributeInstance hp = this.getAttribute(Attributes.MAX_HEALTH);
        if (hp != null) hp.setBaseValue(WitherConfig.d(WitherConfig.MAX_HEALTH, 768.0));
        AttributeInstance kb = this.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if (kb != null) kb.setBaseValue(1.0);
        AttributeInstance step = this.getAttribute(Attributes.STEP_HEIGHT);
        if (step != null) step.setBaseValue(2.6);
        this.setHealth(this.getMaxHealth());
        this.refreshDimensions();
        if (WitherConfig.b(WitherConfig.ANIMATED_HITBOXES, true)) {
            eygarsWither$parts = WitherHitboxes.makeParts((WitherBoss) (Object) this);
            this.setId(
                    EntityAccessor.eygarsWither$counter().getAndAdd(eygarsWither$parts.length + 1)
                            + 1);
        }
    }

    // The attribute stops at 1024, the maxHealth option goes higher. Modifiers of other mods
    // count the same way as in AttributeInstance.
    @Override
    public double getAttributeValue(Holder<Attribute> attribute) {
        AttributeInstance hp =
                eygarsWither$on() && attribute.equals(Attributes.MAX_HEALTH)
                        ? this.getAttribute(attribute)
                        : null;
        if (hp == null
                || !(attribute.value() instanceof RangedAttribute range)
                || hp.getBaseValue() <= range.getMaxValue())
            return super.getAttributeValue(attribute);
        double flat = hp.getBaseValue(), share = 1, total = 1;
        for (AttributeModifier m : hp.getModifiers()) {
            switch (m.operation()) {
                case ADD_VALUE -> flat += m.amount();
                case ADD_MULTIPLIED_BASE -> share += m.amount();
                case ADD_MULTIPLIED_TOTAL -> total *= 1 + m.amount();
            }
        }
        return Math.max(range.getMinValue(), flat * share * total);
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (eygarsWither$parts != null)
            for (int i = 0; i < eygarsWither$parts.length; i++)
                eygarsWither$parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() {
        return eygarsWither$parts != null && eygarsWither$on();
    }

    @Override
    public PartEntity<?>[] getParts() {
        return eygarsWither$parts;
    }

    @Override
    public WitherPart[] eygarsWither$parts() {
        return eygarsWither$parts;
    }

    @Override
    public WitherHitboxes eygarsWither$hitboxes() {
        if (eygarsWither$parts == null) return null;
        if (eygarsWither$hitboxes == null)
            eygarsWither$hitboxes = new WitherHitboxes((WitherBoss) (Object) this);
        return eygarsWither$hitboxes;
    }

    @Unique
    private void eygarsWither$updateHitboxes() {
        WitherHitboxes hb = eygarsWither$hitboxes();
        eygarsWither$hbOk =
                hb != null
                        && hb.update(
                                eygarsWither$parts,
                                this.entityData.get(WitherData.TUCK_R),
                                this.entityData.get(WitherData.TUCK_L));
    }

    @Override
    public boolean isPickable() {
        if (eygarsWither$on() && eygarsWither$parts != null && eygarsWither$hbOk) return false;
        return super.isPickable();
    }

    @Override
    public boolean isPushable() {
        if (eygarsWither$on()) return false;
        return super.isPushable();
    }

    @Override
    protected EntityDimensions getDefaultDimensions(Pose pose) {
        if (!eygarsWither$on()) return super.getDefaultDimensions(pose);
        return EntityDimensions.scalable(4.4f, 5.6f).withEyeHeight(5.0f);
    }

    @Override
    public AABB getBoundingBoxForCulling() {
        if (!eygarsWither$on()) return super.getBoundingBoxForCulling();
        return this.getBoundingBox()
                .inflate(7, 0, 7)
                .expandTowards(0, 5, 0)
                .expandTowards(0, -10, 0);
    }

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void eygarsWither$defineData(SynchedEntityData.Builder b, CallbackInfo ci) {
        b.define(WitherData.STATE, WitherData.BIRTH);
        b.define(WitherData.ACTION, WitherData.NONE);
        b.define(WitherData.TARGET, -1);
        b.define(WitherData.HEADS, 3);
        b.define(WitherData.SHOT, 0);
        b.define(WitherData.BEAM, new Vector3f(0, WitherData.BEAM_NONE, 0));
        b.define(WitherData.TUCK_R, 0f);
        b.define(WitherData.TUCK_L, 0f);
        b.define(WitherData.FLY_VEL, new Vector3f());
        b.define(WitherData.HELD, -1);
    }

    @Inject(method = "aiStep", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$aiStep(CallbackInfo ci) {
        if (!eygarsWither$on()) return;
        WitherBoss self = (WitherBoss) (Object) this;
        if (this.level().isClientSide) {
            this.noCulling = true;
            if (this.lerpSteps > 0) {
                this.lerpPositionAndRotationStep(
                        this.lerpSteps,
                        this.lerpX,
                        this.lerpY,
                        this.lerpZ,
                        this.lerpYRot,
                        this.lerpXRot);
                --this.lerpSteps;
            }
            this.yBodyRot = this.getYRot();
            this.yHeadRot = this.getYRot();
            eygarsWither$updateHitboxes();
            if (ClientHooks.witherTick != null) ClientHooks.witherTick.accept(self);
        } else {
            eygarsWither$brain().serverTick();
            eygarsWither$updateHitboxes();
        }
        ci.cancel();
    }

    @Override
    protected float tickHeadTurn(float yRot, float amount) {
        if (!eygarsWither$on()) return super.tickHeadTurn(yRot, amount);
        this.yBodyRot = this.getYRot();
        return amount;
    }

    @Inject(method = "customServerAiStep", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$customAi(CallbackInfo ci) {
        if (eygarsWither$on()) ci.cancel();
    }

    @Inject(method = "isPowered", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$powered(CallbackInfoReturnable<Boolean> cir) {
        if (eygarsWither$on()) cir.setReturnValue(eygarsWither$brain().shielded());
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$hurt(
            DamageSource src, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!eygarsWither$on() || this.level().isClientSide) return;
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (eygarsWither$brain().invulnerable()) {
            cir.setReturnValue(false);
            return;
        }
        if (eygarsWither$brain().shielded() && src.getDirectEntity() instanceof Projectile)
            cir.setReturnValue(false);
    }

    @Override
    protected void tickDeath() {
        if (!eygarsWither$on()) {
            super.tickDeath();
            return;
        }
        ++this.deathTime;
        if (this.level().isClientSide() || this.isRemoved()) return;
        if (this.deathTime == WitherData.T_STAR_BURST
                && !eygarsWither$dropNow
                && this.level() instanceof ServerLevel sl
                && sl.getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) {
            eygarsWither$dropNow = true;
            Vec3 at = this.position().add(0, 4.0, 0);
            WitherHitboxes hb = eygarsWither$hitboxes();
            if (hb != null) {
                int core = hb.bone("core");
                Vec3 p = hb.world(core, 0f, 76f, 31f);
                if (p != null) at = p;
            }
            // Vanilla drop is cancelled in dropCustomDeathLoot, so the star comes out of the chest.
            ItemEntity star =
                    new ItemEntity(
                            sl, at.x, at.y, at.z, new ItemStack(Items.NETHER_STAR), 0, 0.12, 0);
            star.setExtendedLifetime();
            star.setPickUpDelay(20);
            sl.addFreshEntity(star);
        }
        if (this.deathTime >= WitherData.T_DEATH_TOTAL) {
            this.level().broadcastEntityEvent(this, (byte) 60);
            this.remove(RemovalReason.KILLED);
        }
    }

    @Inject(method = "dropCustomDeathLoot", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$holdStar(
            ServerLevel level, DamageSource src, boolean recentlyHit, CallbackInfo ci) {
        if (eygarsWither$on()) ci.cancel();
    }

    @Inject(method = "addAdditionalSaveData", at = @At("TAIL"))
    private void eygarsWither$save(CompoundTag tag, CallbackInfo ci) {
        eygarsWither$brain().save(tag);
    }

    @Inject(method = "readAdditionalSaveData", at = @At("TAIL"))
    private void eygarsWither$load(CompoundTag tag, CallbackInfo ci) {
        eygarsWither$brain().load(tag);
    }
}
