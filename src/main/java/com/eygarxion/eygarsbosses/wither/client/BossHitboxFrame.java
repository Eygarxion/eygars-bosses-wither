package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.boss.WitherAccess;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.eygarxion.eygarsbosses.wither.boss.WitherHitboxes;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.RenderFrameEvent;

/**
 * At the start of every frame (before the crosshair is resolved and before anything is drawn) the boss hitboxes are
 * rebuilt for that frame: interpolated position and animation time. So what you aim at, what F3+B shows and the
 * model on screen are the same moment.
 */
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
                    hb.update(a.eygarsWither$parts(), w.getEntityData().get(WitherData.TUCK_R), w.getEntityData().get(WitherData.TUCK_L), pt);
            }
        }
    }
}
