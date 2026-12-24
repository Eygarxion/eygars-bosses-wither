package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.ClientHooks;
import com.eygarxion.eygarsbosses.wither.registry.ModRegistry;
import com.eygarxion.eygarsbosses.wither.rig.AnimObserver;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.common.NeoForge;

public final class ClientInit {
    private ClientInit() {}

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new);
        modBus.addListener(ClientInit::renderers);
        NeoForge.EVENT_BUS.addListener(CameraShake::onClientTick);
        NeoForge.EVENT_BUS.addListener(CameraShake::onCamera);
        NeoForge.EVENT_BUS.addListener(BossBarRenderer::onBossProgress);
        NeoForge.EVENT_BUS.addListener(BossHitboxFrame::onFrame);
        NeoForge.EVENT_BUS.addListener(ClientInit::dropGone);
        NeoForge.EVENT_BUS.addListener(ClientInit::onLogout);
        ClientHooks.witherTick = WitherClientFx::tick;
        AnimObserver.client = AnimObserverImpl::read;
    }

    private static void renderers(EntityRenderersEvent.RegisterRenderers e) {
        e.registerEntityRenderer(EntityType.WITHER, WitherRenderer::new);
        e.registerEntityRenderer(ModRegistry.WITHER_MIASMA.get(), NoopRenderer::new);
        e.registerEntityRenderer(ModRegistry.WITHER_GHOUL.get(), GhoulRenderer::new);
    }

    // Forget state of Withers that are no longer around.
    private static void dropGone(ClientTickEvent.Post e) {
        Level lv = Minecraft.getInstance().level;
        if (lv == null) return;
        WitherClientFx.TRACK.keySet().removeIf(id -> lv.getEntity(id) == null);
        WitherProcedural.BEAM.keySet().removeIf(id -> lv.getEntity(id) == null);
        WitherProcedural.SMOOTH.keySet().removeIf(id -> lv.getEntity(id) == null);
        WitherProcedural.MOUTH.keySet().removeIf(id -> lv.getEntity(id) == null);
        WitherProcedural.STAR.keySet().removeIf(id -> lv.getEntity(id) == null);
        WitherProcedural.LIE.keySet().removeIf(id -> lv.getEntity(id) == null);
    }

    // Entity ids start over in the next world, so per-entity state must not outlive this one.
    private static void onLogout(ClientPlayerNetworkEvent.LoggingOut e) {
        WitherClientFx.TRACK.clear();
        WitherProcedural.BEAM.clear();
        WitherProcedural.SMOOTH.clear();
        WitherProcedural.MOUTH.clear();
        WitherProcedural.STAR.clear();
        WitherProcedural.LIE.clear();
        AnimObserverImpl.DRAWN.clear();
        BossBarRenderer.LAG.clear();
        CameraShake.RINGS.clear();
    }
}
