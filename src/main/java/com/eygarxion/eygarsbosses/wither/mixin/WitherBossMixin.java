package com.eygarxion.eygarsbosses.wither.mixin;

import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.ClientHooks;
import com.eygarxion.eygarsbosses.wither.boss.WitherAccess;
import com.eygarxion.eygarsbosses.wither.boss.WitherBrain;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes;
import com.eygarxion.eygarsbosses.wither.boss.WitherPart;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * The new Wither: the vanilla entity is kept (summoning, boss bar, nether star, advancements)
 * but its flying AI is replaced by {@link WitherBrain} and it is much bigger.
 */
@Mixin(WitherBoss.class)
public abstract class WitherBossMixin extends Monster implements WitherAccess {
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
        if (eygarsWither$brain == null) eygarsWither$brain = new WitherBrain((WitherBoss) (Object) this);
        return eygarsWither$brain;
    }

    @Inject(method = "<init>", at = @At("TAIL"))
    private void eygarsWither$init(EntityType<? extends WitherBoss> type, Level level, CallbackInfo ci) {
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
            // separate damageable parts (heads, necks, chest, ribs, spine, arms, hands) that follow the animation;
            // one entity id per part is reserved, like the vanilla dragon does
            eygarsWither$parts = WitherHitboxes.makeParts((WitherBoss) (Object) this);
            this.setId(EntityAccessor.eygarsWither$counter().getAndAdd(eygarsWither$parts.length + 1) + 1);
        }
    }

    @Override
    public void setId(int id) {
        super.setId(id);
        if (eygarsWither$parts != null) for (int i = 0; i < eygarsWither$parts.length; i++) eygarsWither$parts[i].setId(id + i + 1);
    }

    @Override
    public boolean isMultipartEntity() {
        return eygarsWither$parts != null && eygarsWither$on();
    }

    @Override
    public net.neoforged.neoforge.entity.PartEntity<?>[] getParts() {
        return eygarsWither$parts;
    }

    @Override
    public WitherPart[] eygarsWither$parts() {
        return eygarsWither$parts;
    }

    @Override
    public WitherHitboxes eygarsWither$hitboxes() {
        if (eygarsWither$parts == null) return null;
        if (eygarsWither$hitboxes == null) eygarsWither$hitboxes = new WitherHitboxes((WitherBoss) (Object) this);
        return eygarsWither$hitboxes;
    }

    @Unique
    private void eygarsWither$updateHitboxes() {
        WitherHitboxes hb = eygarsWither$hitboxes();
        eygarsWither$hbOk = hb != null && hb.update(eygarsWither$parts, this.entityData.get(WitherData.TUCK_R), this.entityData.get(WitherData.TUCK_L));
    }

    /** the body is hit through its parts only: the big movement box no longer takes arrows or blows */
    @Override
    public boolean isPickable() {
        // (if the hitbox rig could not be loaded the old single box stays hittable)
        if (eygarsWither$on() && eygarsWither$parts != null && eygarsWither$hbOk) return false;
        return super.isPickable();
    }

    /** players walk right up to it: it neither pushes nor is pushed (its attacks still knock you away) */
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
        return this.getBoundingBox().inflate(7, 0, 7).expandTowards(0, 5, 0).expandTowards(0, -10, 0);
    }

    @Inject(method = "defineSynchedData", at = @At("TAIL"))
    private void eygarsWither$defineData(SynchedEntityData.Builder b, CallbackInfo ci) {
        // BIRTH by default: a freshly summoned Wither must never be drawn in its standing pose, not even for one frame
        b.define(WitherData.STATE, WitherData.BIRTH);
        b.define(WitherData.ACTION, WitherData.NONE);
        b.define(WitherData.TARGET, -1);
        b.define(WitherData.HEADS, 3);
        b.define(WitherData.SHOT, 0);
        b.define(WitherData.BEAM, new org.joml.Vector3f(0, WitherData.BEAM_NONE, 0));
        b.define(WitherData.TUCK_R, 0f);
        b.define(WitherData.TUCK_L, 0f);
        b.define(WitherData.FLY_VEL, new org.joml.Vector3f());
    }

    @Inject(method = "aiStep", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$aiStep(CallbackInfo ci) {
        if (!eygarsWither$on()) return;
        WitherBoss self = (WitherBoss) (Object) this;
        if (this.level().isClientSide) {
            this.noCulling = true;
            if (this.lerpSteps > 0) {
                this.lerpPositionAndRotationStep(this.lerpSteps, this.lerpX, this.lerpY, this.lerpZ, this.lerpYRot, this.lerpXRot);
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

    /** vanilla turns the body towards the direction of travel after aiStep; hovering sideways or backwards that
     *  twisted the whole model by up to ~28 deg and snapped back whenever the per-tick step fell under 0.05 blocks
     *  (every few ticks with the 3-tick position packets). The body always faces where the Wither faces. */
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

    /** the Wither armour (projectile immunity) only comes once just one head is left */
    @Inject(method = "isPowered", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$powered(CallbackInfoReturnable<Boolean> cir) {
        if (eygarsWither$on()) cir.setReturnValue(eygarsWither$brain().shielded());
    }

    @Inject(method = "hurt", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$hurt(DamageSource src, float amount, CallbackInfoReturnable<Boolean> cir) {
        if (!eygarsWither$on() || this.level().isClientSide) return;
        if (src.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (eygarsWither$brain().invulnerable()) { cir.setReturnValue(false); return; }
        if (eygarsWither$brain().shielded() && src.getDirectEntity() instanceof Projectile) cir.setReturnValue(false);
    }

    /** a long death (v4): last scream, collapse, still corpse, the bones crumble to ash; at the end the star's energy
     *  bursts (harmless) and the Nether Star item drops where the star was - once */
    @Override
    protected void tickDeath() {
        if (!eygarsWither$on()) { super.tickDeath(); return; }
        ++this.deathTime;
        if (this.level().isClientSide() || this.isRemoved()) return;
        if (this.deathTime == WitherData.T_STAR_BURST && !eygarsWither$dropNow && this.level() instanceof net.minecraft.server.level.ServerLevel sl) {
            eygarsWither$dropNow = true;
            net.minecraft.world.phys.Vec3 at = this.position().add(0, 4.0, 0);
            WitherHitboxes hb = eygarsWither$hitboxes();
            if (hb != null) {
                int core = hb.bone("core");
                net.minecraft.world.phys.Vec3 p = hb.world(core, 0f, 76f, 31f);
                if (p != null) at = p;
            }
            net.minecraft.world.entity.item.ItemEntity star = new net.minecraft.world.entity.item.ItemEntity(sl, at.x, at.y, at.z,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHER_STAR), 0, 0.12, 0);
            star.setExtendedLifetime();
            star.setPickUpDelay(20);
            sl.addFreshEntity(star);
        }
        if (this.deathTime >= WitherData.T_DEATH_TOTAL) {
            this.level().broadcastEntityEvent(this, (byte) 60);
            this.remove(RemovalReason.KILLED);
        }
    }

    /** vanilla drops the star the moment it dies; here the star comes out of the corpse at the end (see tickDeath) */
    @Inject(method = "dropCustomDeathLoot", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$holdStar(net.minecraft.server.level.ServerLevel level, DamageSource src, boolean recentlyHit, CallbackInfo ci) {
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
