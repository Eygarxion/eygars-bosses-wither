package com.eygarxion.eygarsbosses.wither.registry;

import com.eygarxion.eygarsbosses.wither.EygarsWither;
import com.eygarxion.eygarsbosses.wither.entity.WitherGhoul;
import com.eygarxion.eygarsbosses.wither.entity.WitherMiasma;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModRegistry {
    private ModRegistry() {}

    public static final DeferredRegister<EntityType<?>> ENTITIES =
            DeferredRegister.create(Registries.ENTITY_TYPE, EygarsWither.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<WitherMiasma>> WITHER_MIASMA =
            ENTITIES.register(
                    "wither_miasma",
                    () ->
                            EntityType.Builder.<WitherMiasma>of(WitherMiasma::new, MobCategory.MISC)
                                    .sized(1.0f, 0.5f)
                                    .fireImmune()
                                    .clientTrackingRange(10)
                                    .updateInterval(10)
                                    .build("wither_miasma"));

    public static final DeferredHolder<EntityType<?>, EntityType<WitherGhoul>> WITHER_GHOUL =
            ENTITIES.register(
                    "wither_ghoul",
                    () ->
                            EntityType.Builder.of(WitherGhoul::new, MobCategory.MONSTER)
                                    .sized(1.9f, 3.0f)
                                    .eyeHeight(2.6f)
                                    .fireImmune()
                                    .immuneTo(
                                            Blocks.WITHER_ROSE,
                                            Blocks.SOUL_FIRE,
                                            Blocks.SWEET_BERRY_BUSH)
                                    .clientTrackingRange(8)
                                    .build("wither_ghoul"));

    public static void register(IEventBus modBus) {
        ENTITIES.addAlias(EygarsWither.legacyId("wither_miasma"), EygarsWither.id("wither_miasma"));
        ENTITIES.register(modBus);
        modBus.addListener(
                (EntityAttributeCreationEvent e) ->
                        e.put(WITHER_GHOUL.get(), WitherGhoul.attributes().build()));
    }
}
