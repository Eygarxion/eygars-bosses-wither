package com.eygarxion.eygarsbosses.wither;

import com.eygarxion.eygarsbosses.wither.boss.WitherBrain;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes;
import com.eygarxion.eygarsbosses.wither.client.ClientInit;
import com.eygarxion.eygarsbosses.wither.registry.ModRegistry;
import com.eygarxion.eygarsbosses.wither.rig.Rig;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;

import org.slf4j.Logger;

import java.util.concurrent.CompletableFuture;

@Mod(EygarsWither.MODID)
public final class EygarsWither {
    public static final String MODID = "eygars_wither";

    public static final String LEGACY_NAMESPACE = "returntonewbosses";

    public static final Logger LOG = LogUtils.getLogger();

    public EygarsWither(IEventBus modBus, ModContainer container) {
        WitherData.init();

        modBus.addListener(
                (FMLCommonSetupEvent e) ->
                        CompletableFuture.runAsync(
                                () -> Rig.get(WitherHitboxes.RIG, WitherHitboxes.ANIM_FILE)));
        ModRegistry.register(modBus);
        container.registerConfig(ModConfig.Type.COMMON, WitherConfig.COMMON_SPEC);
        container.registerConfig(ModConfig.Type.CLIENT, WitherConfig.CLIENT_SPEC);
        NeoForge.EVENT_BUS.addListener(WitherCommands::register);
        NeoForge.EVENT_BUS.addListener(WitherBrain::onBreak);
        NeoForge.EVENT_BUS.addListener(WitherBrain::onPiston);
        NeoForge.EVENT_BUS.addListener(WitherBrain::onExplosion);
        NeoForge.EVENT_BUS.addListener(WitherBrain::onDrops);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            ClientInit.init(modBus, container);
        }
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(MODID, path);
    }

    public static ResourceLocation legacyId(String path) {
        return ResourceLocation.fromNamespaceAndPath(LEGACY_NAMESPACE, path);
    }
}
