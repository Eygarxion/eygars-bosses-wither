package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.boss.WitherAccess;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

public final class BossHitboxFrame {
    private BossHitboxFrame() {}

    public static void onFrame(RenderFrameEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.isPaused()) return;
        float pt = Math.max(1e-4f, e.getPartialTick().getGameTimeDeltaPartialTick(true));
        for (Entity en : mc.level.entitiesForRendering()) {
            if (en instanceof WitherBoss w && w instanceof WitherAccess a) {
                WitherHitboxes hb = a.eygarsWither$hitboxes();
                if (hb != null && a.eygarsWither$parts() != null)
                    hb.update(
                            a.eygarsWither$parts(),
                            w.getEntityData().get(WitherData.TUCK_R),
                            w.getEntityData().get(WitherData.TUCK_L),
                            pt);
            }
        }
    }
}
