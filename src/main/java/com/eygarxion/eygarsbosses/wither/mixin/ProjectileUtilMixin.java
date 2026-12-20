package com.eygarxion.eygarsbosses.wither.mixin;

import com.eygarxion.eygarsbosses.wither.rig.HitShape;
import com.eygarxion.eygarsbosses.wither.rig.HitShapeHolder;
import com.eygarxion.eygarsbosses.wither.rig.PreciseAABB;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(ProjectileUtil.class)
public abstract class ProjectileUtilMixin {
    @Unique
    private static AABB eygarsWither$box(Entity e, AABB original) {
        if (e instanceof HitShapeHolder part) {
            HitShape s = part.eygarsWither$shape();
            if (s != null && s.active && s.count > 0) return new PreciseAABB(original, s, 0.0);
        }
        return original;
    }

    // Wrapped rather than redirected: the other Eygar's Bosses mods hook the same call,
    // and two redirects on one call can't be applied together.
    @WrapOperation(
            method =
                    "getEntityHitResult(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;D)Lnet/minecraft/world/phys/EntityHitResult;",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB eygarsWither$pickBox(Entity e, Operation<AABB> original) {
        return eygarsWither$box(e, original.call(e));
    }

    @WrapOperation(
            method =
                    "getEntityHitResult(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;F)Lnet/minecraft/world/phys/EntityHitResult;",
            at =
                    @At(
                            value = "INVOKE",
                            target =
                                    "Lnet/minecraft/world/entity/Entity;getBoundingBox()Lnet/minecraft/world/phys/AABB;"))
    private static AABB eygarsWither$projectileBox(Entity e, Operation<AABB> original) {
        return eygarsWither$box(e, original.call(e));
    }
}
