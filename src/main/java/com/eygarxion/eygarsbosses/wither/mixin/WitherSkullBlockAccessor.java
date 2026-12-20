package com.eygarxion.eygarsbosses.wither.mixin;

import net.minecraft.world.level.block.WitherSkullBlock;
import net.minecraft.world.level.block.state.pattern.BlockPattern;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(WitherSkullBlock.class)
public interface WitherSkullBlockAccessor {
    @Invoker("getOrCreateWitherFull")
    static BlockPattern eygarsWither$witherFull() {
        throw new AssertionError();
    }
}
