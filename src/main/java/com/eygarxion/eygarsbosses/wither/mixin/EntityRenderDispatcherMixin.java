package com.eygarxion.eygarsbosses.wither.mixin;

import com.eygarxion.eygarsbosses.wither.rig.HitShapeHolder;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** F3+B: vanilla's coarse boxes around the boss parts are skipped, HitboxDebug draws the real ones. */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherMixin {
    @WrapOperation(method = "renderHitbox", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/entity/Entity;isMultipartEntity()Z"))
    private static boolean eygarsWither$skipPartBoxes(Entity e, Operation<Boolean> original) {
        if (!original.call(e)) return false;
        var parts = e.getParts();
        return !(parts != null && parts.length > 0 && parts[0] instanceof HitShapeHolder);
    }
}
