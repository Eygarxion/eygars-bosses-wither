package com.eygarxion.eygarsbosses.wither.mixin;

import com.eygarxion.eygarsbosses.wither.WitherConfig;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.projectile.WitherSkull;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.event.EventHooks;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(WitherSkull.class)
public abstract class WitherSkullMixin {
    // After the explosion of the skull, which would break the rose again.
    @Inject(method = "onHit", at = @At("TAIL"))
    private void eygarsWither$rose(HitResult hit, CallbackInfo ci) {
        WitherSkull self = (WitherSkull) (Object) this;
        if (self.level().isClientSide || !self.getPersistentData().getBoolean("rtnb_rose")) return;
        self.getPersistentData().remove("rtnb_rose");
        if (self.getRandom().nextFloat() >= WitherConfig.d(WitherConfig.ROSE_CHANCE, 0.05)) return;
        if (!EventHooks.canEntityGrief(self.level(), self.getOwner())) return;
        BlockPos p =
                hit instanceof BlockHitResult bh
                        ? bh.getBlockPos().relative(bh.getDirection())
                        : BlockPos.containing(hit.getLocation());
        for (int i = 0; i < 4; i++) {
            BlockState here = self.level().getBlockState(p);
            BlockState below = self.level().getBlockState(p.below());
            if (here.isAir() && !below.isAir()) {
                BlockState rose = Blocks.WITHER_ROSE.defaultBlockState();
                if (rose.canSurvive(self.level(), p)) self.level().setBlock(p, rose, 3);
                return;
            }
            p = here.isAir() ? p.below() : p.above();
        }
    }
}
