package com.eygarxion.eygarsbosses.wither.mixin;

import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import java.util.concurrent.atomic.AtomicInteger;

/** the global entity id counter: multipart bosses reserve one id per part, like the vanilla dragon does */
@Mixin(Entity.class)
public interface EntityAccessor {
    @Accessor("ENTITY_COUNTER")
    static AtomicInteger eygarsWither$counter() {
        throw new AssertionError();
    }
}
