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
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BossBarRenderer {
    private BossBarRenderer() {}

    static final ResourceLocation BACK = EygarsWither.id("textures/gui/wither_back.png");
    static final ResourceLocation FRONT = EygarsWither.id("textures/gui/wither_front.png");
    static final ResourceLocation FILL = EygarsWither.id("textures/gui/wither_fill.png");
    static final int NAME_COLOR = 0xD9D4E8, LOW_GLOW = 0x9FD8FF;
    static final int W = 240, H = 32;
    static final int TX0 = 22, TX1 = 218, TY0 = 17, TY1 = 23;

    static final class Lag {
        float shown = 1f, trail = 1f;
        long holdUntil;
        double last;
    }

    static final Map<UUID, Lag> LAG = new HashMap<>();

    static boolean ours(LerpingBossEvent ev) {
        return WitherConfig.b(WitherConfig.ENABLED, true)
                && (names(ev.getName()) || names(BossTitle.unwrap(ev.getName())));
    }

    // A renamed boss has a plain text name, the hover event of the name still tells the type.
    private static boolean names(Component c) {
        if (c.getContents() instanceof TranslatableContents tc
                && "entity.minecraft.wither".equals(tc.getKey())) return true;
        HoverEvent hover = c.getStyle().getHoverEvent();
        var info = hover == null ? null : hover.getValue(HoverEvent.Action.SHOW_ENTITY);
        return info != null && info.type == EntityType.WITHER;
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
        int y = e.getY() + 9;
        float progress = Mth.clamp(ev.getProgress(), 0f, 1f);
        long now = mc.level != null ? mc.level.getGameTime() : 0;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        float time = now + pt;

        Lag lag = LAG.computeIfAbsent(ev.getId(), k -> new Lag());
        if (progress < lag.shown - 1e-4f) {
            if (lag.trail < lag.shown) lag.trail = lag.shown;
            lag.holdUntil = now + 14;
        }
        if (progress > lag.trail) lag.trail = progress;
        lag.shown = progress;
        // 0.006 is one frame at 60 fps.
        float step = Mth.clamp((float) (now + (double) pt - lag.last) * 3f, 0f, 12f);
        lag.last = now + (double) pt;
        if (now > lag.holdUntil) lag.trail = Math.max(progress, lag.trail - 0.006f * step);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        g.blit(BACK, x, y, W, H, 0f, 0f, 480, 64, 480, 64);

        int trackW = TX1 - TX0;
        int fillW = Math.round(trackW * progress);
        int trailW = Math.round(trackW * lag.trail);
        boolean low = progress < 0.3f;
        float pulse = low ? 0.5f + 0.5f * Mth.sin(time * 0.35f) : 0f;

        if (trailW > fillW) {
            RenderSystem.setShaderColor(1.0f, 0.82f, 1.0f, 0.75f);
            drawFill(g, x + TX0 + fillW, y + TY0, trailW - fillW, time, fillW);
        }

        if (fillW > 0) {
            float b = 1.0f + 0.35f * pulse;
            RenderSystem.setShaderColor(
                    Math.min(1f, 0.95f * b), Math.min(1f, 0.9f * b), 1.0f, 1.0f);
            drawFill(g, x + TX0, y + TY0, fillW, time, 0);
            RenderSystem.setShaderColor(1f, 1f, 1f, 0.9f);
            g.fill(x + TX0 + fillW - 1, y + TY0, x + TX0 + fillW, y + TY1, 0xFFF4DAFF);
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
