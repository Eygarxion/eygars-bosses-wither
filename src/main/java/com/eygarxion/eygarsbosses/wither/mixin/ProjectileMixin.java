package com.eygarxion.eygarsbosses.wither.mixin;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.entity.PartEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** a boss's own projectiles (wither skulls fired from inside its heads, fireballs) never hit its own body parts */
@Mixin(Projectile.class)
public abstract class ProjectileMixin {
    @Inject(method = "canHitEntity", at = @At("HEAD"), cancellable = true)
    private void eygarsWither$notOwnParts(Entity target, CallbackInfoReturnable<Boolean> cir) {
        if (target instanceof PartEntity<?> part) {
            Entity owner = ((Projectile) (Object) this).getOwner();
            if (owner != null && part.getParent() == owner) cir.setReturnValue(false);
        }
    }
}
