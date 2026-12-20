package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.EygarsWither;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;

/**
 * The dying Wither's skin, repainted on the CPU while the corpse falls apart (ordinary cut-out
 * rendering, no special shader): every texel has a precomputed turn (wither_dissolve_order.png,
 * from wgen/dissolve_tex.py: claws and crowns first, a crack network before the plates, the rib cage last).
 * Ahead of the front the bone chars dark; on the front it glows white-blue to deep violet (the energy leaking
 * out); behind it nothing is left. The Nether Star's texels never go - they whiten instead.
 */
public final class WitherDissolveTexture {
    private static final ResourceLocation ID = EygarsWither.id("dynamic/wither_dissolve");
    private static final ResourceLocation SKIN = EygarsWither.id("textures/entity/wither.png");
    private static final ResourceLocation ORDER = EygarsWither.id("textures/entity/wither_dissolve_order.png");
    private static final int STEPS = 118;

    private static int w, h;
    private static int[] skin;        // ABGR
    private static byte[] order;
    private static DynamicTexture tex;
    private static int lastStep = -1;
    private static boolean failed;

    private WitherDissolveTexture() {}

    private static NativeImage read(ResourceLocation id) throws Exception {
        try (InputStream in = Minecraft.getInstance().getResourceManager().open(id)) {
            return NativeImage.read(in);
        }
    }

    private static boolean ensure() {
        if (tex != null) return true;
        if (failed) return false;
        try (NativeImage s = read(SKIN); NativeImage o = read(ORDER)) {
            w = s.getWidth(); h = s.getHeight();
            if (o.getWidth() != w || o.getHeight() != h) throw new IllegalStateException("dissolve order map does not match the skin");
            skin = new int[w * h]; order = new byte[w * h];
            for (int y = 0; y < h; y++)
                for (int x = 0; x < w; x++) {
                    skin[y * w + x] = s.getPixelRGBA(x, y);
                    order[y * w + x] = (byte) (o.getPixelRGBA(x, y) & 0xFF);
                }
            tex = new DynamicTexture(new NativeImage(w, h, false));
            Minecraft.getInstance().getTextureManager().register(ID, tex);
            lastStep = -1;
            return true;
        } catch (Exception ex) {
            failed = true;
            EygarsWither.LOG.warn("wither dissolve textures could not be loaded", ex);
            return false;
        }
    }

    public static void reset() { failed = false; lastStep = -1; }

    /** texture at dissolve progress p (0..1), or null when unavailable; repainted at most once per step */
    public static ResourceLocation at(float p) {
        if (!ensure()) return null;
        int step = Math.max(0, Math.min(STEPS, (int) (p * STEPS)));
        if (step != lastStep) {
            lastStep = step;
            paint(step / (float) STEPS);
            tex.upload();
        }
        return ID;
    }

    private static int abgr(int r, int g, int b, int a) { return (a << 24) | (b << 16) | (g << 8) | r; }

    private static void paint(float p) {
        NativeImage img = tex.getPixels();
        if (img == null) return;
        float a = p * 262f, rim = 12f;
        float ch = 1f - 0.45f * Math.min(1f, p * 1.6f);
        float white = Math.min(1f, p * 0.8f);
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                int c = skin[i];
                int o = order[i] & 0xFF;
                int out;
                if ((c >>> 24) == 0 || o == 0) {
                    out = 0;
                } else if (o == 255) {                       // the star: never goes, burns ever whiter
                    int r = c & 0xFF, g = (c >> 8) & 0xFF, b = (c >> 16) & 0xFF;
                    out = abgr(r + (int) ((255 - r) * white), g + (int) ((255 - g) * white), b + (int) ((255 - b) * white), 255);
                } else if (o > a + rim) {                    // not reached yet: charring bone
                    out = (c & 0xFF000000) | ((int) (((c >> 16) & 0xFF) * ch) << 16) | ((int) (((c >> 8) & 0xFF) * ch) << 8) | (int) ((c & 0xFF) * ch);
                } else if (o > a) {                          // the cracking front
                    float k = (o - a) / rim;
                    out = abgr((int) (230 - 140 * k), (int) (245 - 185 * k), (int) (255 - 115 * k), 255);
                } else {
                    out = 0;                                 // gone to ash
                }
                img.setPixelRGBA(x, y, out);
            }
        }
    }
}
