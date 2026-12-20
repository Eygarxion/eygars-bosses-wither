package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.EygarsWither;
import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.util.BossTitle;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * The Wither's own boss bar: frame, scrolling energy fill, a pale "damage trail" that drains after each hit and a
 * throbbing glow when it is close to death. Textures use 2 texels per GUI pixel (480x64 -> 240x32).
 */
public final class BossBarRenderer {
    private BossBarRenderer() {}

    static final ResourceLocation BACK = EygarsWither.id("textures/gui/wither_back.png");
    static final ResourceLocation FRONT = EygarsWither.id("textures/gui/wither_front.png");
    static final ResourceLocation FILL = EygarsWither.id("textures/gui/wither_fill.png");
    static final int NAME_COLOR = 0xD9D4E8, LOW_GLOW = 0x9FD8FF;
    static final int W = 240, H = 32;                            // GUI pixels of the bar block
    static final int TX0 = 22, TX1 = 218, TY0 = 17, TY1 = 23;   // track inside the block (GUI px)

    static final class Lag {
        float shown = 1f, trail = 1f;
        long holdUntil;
    }

    static final Map<UUID, Lag> LAG = new HashMap<>();

    /** the bar belongs to the vanilla Wither (its name is the vanilla translation key) */
    static boolean ours(LerpingBossEvent ev) {
        Component n = BossTitle.unwrap(ev.getName());
        return n.getContents() instanceof TranslatableContents tc && "entity.minecraft.wither".equals(tc.getKey()) && WitherConfig.b(WitherConfig.ENABLED, true);
    }

    public static void onBossProgress(CustomizeGuiOverlayEvent.BossEventProgress e) {
        LerpingBossEvent ev = e.getBossEvent();
        if (!ours(ev)) return;
        e.setCanceled(true);
        GuiGraphics g = e.getGuiGraphics();
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        int sw = g.guiWidth();
        int x = sw / 2 - W / 2;
        int y = e.getY() + 9;              // name line above, then the bar block
        float progress = Mth.clamp(ev.getProgress(), 0f, 1f);
        long now = mc.level != null ? mc.level.getGameTime() : 0;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = now + pt;

        // damage trail: holds for a moment after a hit, then drains down to the real value
        Lag lag = LAG.computeIfAbsent(ev.getId(), k -> new Lag());
        if (progress < lag.shown - 1e-4f) { if (lag.trail < lag.shown) lag.trail = lag.shown; lag.holdUntil = now + 14; }
        if (progress > lag.trail) lag.trail = progress;
        lag.shown = progress;
        if (now > lag.holdUntil) lag.trail = Math.max(progress, lag.trail - 0.006f);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(BACK, x, y, W, H, 0f, 0f, 480, 64, 480, 64);

        int trackW = TX1 - TX0;
        int fillW = Math.round(trackW * progress);
        int trailW = Math.round(trackW * lag.trail);
        boolean low = progress < 0.3f;
        float pulse = low ? 0.5f + 0.5f * Mth.sin(time * 0.35f) : 0f;

        // damage trail: the same energy, washed out pale
        if (trailW > fillW) {
            RenderSystem.setShaderColor(1.0f, 0.82f, 1.0f, 0.75f);
            drawFill(g, x + TX0 + fillW, y + TY0, trailW - fillW, time, fillW);
        }
        // the energy fill, scrolling; throbs brighter when near death
        if (fillW > 0) {
            float b = 1.0f + 0.35f * pulse;
            RenderSystem.setShaderColor(Math.min(1f, 0.95f * b), Math.min(1f, 0.9f * b), 1.0f, 1.0f);
            drawFill(g, x + TX0, y + TY0, fillW, time, 0);
            RenderSystem.setShaderColor(1f, 1f, 1f, 0.9f);
            g.fill(x + TX0 + fillW - 1, y + TY0, x + TX0 + fillW, y + TY1, 0xFFF4DAFF);   // bright leading edge
        }
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        g.blit(FRONT, x, y, W, H, 0f, 0f, 480, 64, 480, 64);
        if (low) {
            int a = (int) (90 * pulse);
            g.fill(x + W / 2 - 10, y + 9, x + W / 2 + 10, y + 13, (a << 24) | LOW_GLOW);
        }
        RenderSystem.disableBlend();

        Component name = ev.getName().copy().withStyle(s -> s.withColor(NAME_COLOR).withBold(true));
        g.drawString(font, name, sw / 2 - font.width(name) / 2, e.getY() - 1, NAME_COLOR, true);
        e.setIncrement(9 + H + 4);
    }

    /** tiles the energy texture over a w x 6 strip, scrolling with time (2 texels per GUI pixel) */
    static void drawFill(GuiGraphics g, int x, int y, int w, float time, int offset) {
        int h = TY1 - TY0;
        float scroll = (time * 1.2f + offset * 2) % 256f;
        int drawn = 0;
        while (drawn < w) {
            float u = (scroll + drawn * 2) % 256f;
            int seg = Math.max(1, Math.min(w - drawn, (int) Math.ceil((256f - u) / 2f)));
            g.blit(FILL, x + drawn, y, seg, h, u, 0f, seg * 2, 12, 256, 12);
            drawn += seg;
        }
    }
}
