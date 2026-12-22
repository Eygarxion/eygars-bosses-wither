package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.EygarsWither;
import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.boss.WitherData;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.WitherBossRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;

import software.bernie.geckolib.cache.object.BakedGeoModel;
import software.bernie.geckolib.renderer.GeoReplacedEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;
import software.bernie.geckolib.renderer.layer.GeoRenderLayer;
import software.bernie.geckolib.util.Color;

public class WitherRenderer extends GeoReplacedEntityRenderer<WitherBoss, WitherAnimatable> {
    static final ResourceLocation ARMOR =
            ResourceLocation.withDefaultNamespace("textures/entity/wither/wither_armor.png");
    private final WitherBossRenderer vanilla;

    public WitherRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new WitherGeoModel(), WitherAnimatable.INSTANCE);
        addRenderLayer(
                new AutoGlowingGeoLayer<>(this) {
                    @Override
                    public void render(
                            PoseStack ps,
                            WitherAnimatable a,
                            BakedGeoModel model,
                            RenderType type,
                            MultiBufferSource buf,
                            VertexConsumer vc,
                            float pt,
                            int light,
                            int overlay) {
                        WitherBoss e = WitherRenderer.this.getCurrentEntity();
                        if (e != null && e.deathTime > WitherData.T_DEATH_ANIM) return;
                        super.render(ps, a, model, type, buf, vc, pt, light, overlay);
                    }
                });
        addRenderLayer(new ShieldLayer(this));
        this.shadowRadius = 3.0f;
        this.vanilla = new WitherBossRenderer(ctx);
    }

    @Override
    protected float getDeathMaxRotation(WitherAnimatable animatable) {
        return 0f;
    }

    @Override
    public boolean shouldRender(WitherBoss e, Frustum frustum, double x, double y, double z) {
        if (!WitherConfig.b(WitherConfig.ENABLED, true))
            return vanilla.shouldRender(e, frustum, x, y, z);
        // The laser reaches far outside the body, keep drawing while it runs.
        if (e.getEntityData().get(WitherData.BEAM).y > WitherData.BEAM_NONE + 1) return true;
        return frustum.isVisible(e.getBoundingBox().inflate(8, 4, 8).expandTowards(0, -10, 0));
    }

    @Override
    public void render(
            WitherBoss e, float yaw, float pt, PoseStack ps, MultiBufferSource buf, int light) {
        if (!WitherConfig.b(WitherConfig.ENABLED, true)) {
            vanilla.render(e, yaw, pt, ps, buf, light);
            return;
        }
        AnimObserverImpl.drawn(e);
        HitboxDebug.draw(e, ps, buf);
        int st = WitherData.id(e.getEntityData().get(WitherData.STATE));
        int act = WitherData.id(e.getEntityData().get(WitherData.ACTION));
        if (st == WitherData.BIRTH && e.deathTime <= 0) {
            int bt = WitherData.T_BIRTH - e.getInvulnerableTicks();

            this.shadowRadius = bt < 135 ? 0f : 3.0f * Mth.clamp((bt - 135) / 30f, 0f, 1f);
            if (bt < 14 || e.tickCount < 8) return;
        } else {
            this.shadowRadius = 3.0f;
        }
        super.render(e, yaw, pt, ps, buf, light);
        starGlow(e, pt, ps, buf);

        Vec3[] m = WitherProcedural.MOUTH.get(e.getId());
        Vec3 beam = WitherProcedural.BEAM.get(e.getId());
        if (m != null
                && beam != null
                && e.deathTime <= 0
                && (act == WitherData.LASER_FIRE || act == WitherData.LASER_PREP)) {
            Vec3 pos = e.getPosition(pt);
            Vec3 d = beam.subtract(m[0]);
            float len = (float) d.length();
            if (len > 0.3f) {
                d = d.scale(1.0 / len);
                float t = e.tickCount + pt;
                ps.pushPose();
                ps.translate(m[0].x - pos.x, m[0].y - pos.y, m[0].z - pos.z);
                ps.mulPose(Axis.YP.rotation((float) Math.atan2(d.x, d.z)));
                ps.mulPose(Axis.XP.rotation((float) Math.asin(-d.y)));
                VertexConsumer vc = buf.getBuffer(RenderType.lightning());
                Matrix4f mat = ps.last().pose();
                if (act == WitherData.LASER_FIRE) {
                    float fl = 1f + 0.08f * Mth.sin(t * 2.7f);
                    tube(mat, vc, 0.5f, 1.25f * fl, len, 70, 16, 110, 120);
                    tube(mat, vc, 0.35f, 0.8f * fl, len, 175, 90, 255, 170);
                    tube(mat, vc, 0.2f, 0.4f, len, 255, 255, 255, 235);
                } else {
                    WitherClientFx.Track trk = WitherClientFx.TRACK.get(e.getId());
                    int at = trk == null ? 0 : trk.at;
                    if (at >= WitherData.T_LASER_PREP - 10) {
                        float blink = 0.5f + 0.5f * Mth.sin(t * 2.4f);
                        tube(mat, vc, 0.12f, 0.3f, len, 255, 170, 255, (int) (120 + 110 * blink));
                        tube(mat, vc, 0.04f, 0.1f, len, 255, 255, 255, 220);
                    } else {
                        float blink = 0.6f + 0.4f * Mth.sin(t * 0.7f);
                        tube(mat, vc, 0.04f, 0.08f, len, 190, 110, 255, (int) (120 * blink));
                    }
                }
                ps.popPose();
            }
        }
    }

    private static void tube(
            Matrix4f m,
            VertexConsumer vc,
            float r0,
            float r1,
            float len,
            int r,
            int g,
            int b,
            int a) {
        int sides = 10;
        for (int i = 0; i < sides; i++) {
            float t0 = Mth.TWO_PI * i / sides, t1 = Mth.TWO_PI * (i + 1) / sides;
            float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
            vc.addVertex(m, r0 * c0, r0 * s0, 0).setColor(r, g, b, a);
            vc.addVertex(m, r0 * c1, r0 * s1, 0).setColor(r, g, b, a);
            vc.addVertex(m, r1 * c1, r1 * s1, len).setColor(r, g, b, a);
            vc.addVertex(m, r1 * c0, r1 * s0, len).setColor(r, g, b, a);
            vc.addVertex(m, r1 * c0, r1 * s0, len).setColor(r, g, b, a);
            vc.addVertex(m, r1 * c1, r1 * s1, len).setColor(r, g, b, a);
            vc.addVertex(m, r0 * c1, r0 * s1, 0).setColor(r, g, b, a);
            vc.addVertex(m, r0 * c0, r0 * s0, 0).setColor(r, g, b, a);
        }
    }

    @Override
    public ResourceLocation getTextureLocation(WitherAnimatable a) {
        WitherBoss e = this.currentEntity;
        if (e != null && e.deathTime > WitherData.T_DEATH_ANIM) {
            ResourceLocation t = WitherDissolveTexture.at(WitherProcedural.dissolveProgress(e, 0f));
            if (t != null) return t;
        }
        return super.getTextureLocation(a);
    }

    static final ResourceLocation GLOW = EygarsWither.id("textures/entity/star_glow.png");
    static final ResourceLocation FLARE = EygarsWither.id("textures/entity/star_flare.png");

    private void starGlow(WitherBoss e, float pt, PoseStack ps, MultiBufferSource buf) {
        float[] s = WitherProcedural.STAR.get(e.getId());
        Vec3 pos = e.getPosition(pt);
        if (s != null && s[3] > 0.01f) {
            float in = s[3], pu = s[4];
            Vec3 off = new Vec3(s[0] - pos.x, s[1] - pos.y, s[2] - pos.z);
            VertexConsumer vc = buf.getBuffer(RenderType.eyes(GLOW));
            billboard(
                    ps,
                    vc,
                    off,
                    1.25f * (0.9f + 0.25f * pu) * (0.8f + 0.2f * in),
                    1f,
                    1f,
                    1f,
                    Math.min(1f, 0.55f + 0.25f * in));
            billboard(
                    ps,
                    vc,
                    off,
                    3.6f * (0.85f + 0.3f * pu) * (0.75f + 0.25f * in),
                    0.55f,
                    0.75f,
                    1f,
                    Math.min(1f, 0.16f * in + 0.10f * pu));
        }
        int bt = e.deathTime - WitherData.T_STAR_BURST;
        if (bt >= 0 && bt < 12 && s != null) {
            float k = (bt + pt) / 12f;
            Vec3 off = new Vec3(s[0] - pos.x, s[1] - pos.y, s[2] - pos.z);
            VertexConsumer vc = buf.getBuffer(RenderType.eyes(FLARE));
            billboard(ps, vc, off, 2f + 12f * k, 1f, 0.97f, 0.92f, (1f - k) * (1f - k));
            billboard(
                    ps,
                    buf.getBuffer(RenderType.eyes(GLOW)),
                    off,
                    3f + 8f * k,
                    0.7f,
                    0.85f,
                    1f,
                    (1f - k) * 0.8f);
        }
    }

    private void billboard(
            PoseStack ps,
            VertexConsumer vc,
            Vec3 c,
            float size,
            float r,
            float g,
            float b,
            float a) {
        ps.pushPose();
        ps.translate(c.x, c.y, c.z);
        ps.mulPose(this.entityRenderDispatcher.cameraOrientation());
        Matrix4f m = ps.last().pose();
        PoseStack.Pose pose = ps.last();
        float h = size * 0.5f;
        int cr = (int) (r * a * 255),
                cg = (int) (g * a * 255),
                cb = (int) (b * a * 255),
                ca = (int) (a * 255);
        vc.addVertex(m, -h, -h, 0)
                .setColor(cr, cg, cb, ca)
                .setUv(0, 1)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(pose, 0, 1, 0);
        vc.addVertex(m, h, -h, 0)
                .setColor(cr, cg, cb, ca)
                .setUv(1, 1)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(pose, 0, 1, 0);
        vc.addVertex(m, h, h, 0)
                .setColor(cr, cg, cb, ca)
                .setUv(1, 0)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(pose, 0, 1, 0);
        vc.addVertex(m, -h, h, 0)
                .setColor(cr, cg, cb, ca)
                .setUv(0, 0)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(0xF000F0)
                .setNormal(pose, 0, 1, 0);
        ps.popPose();
    }

    @Override
    public boolean shouldShowName(WitherBoss e) {
        return false;
    }

    @Override
    public int getPackedOverlay(WitherAnimatable a, float u, float pt) {
        WitherBoss e = this.currentEntity;
        boolean flash = e != null && e.deathTime <= 0 && e.hurtTime > 0;
        return OverlayTexture.pack(OverlayTexture.u(u), OverlayTexture.v(flash));
    }

    @Override
    public Color getRenderColor(WitherAnimatable a, float pt, int light) {
        WitherBoss e = this.currentEntity;
        if (e == null || e.deathTime <= WitherData.T_DEATH_IMPACT)
            return super.getRenderColor(a, pt, light);
        float k =
                Mth.clamp(
                        (e.deathTime + pt - WitherData.T_DEATH_IMPACT)
                                / (float) (WitherData.T_DEATH_ANIM - WitherData.T_DEATH_IMPACT),
                        0f,
                        1f);
        return Color.ofRGBA(1f - 0.45f * k, 1f - 0.35f * k, 1f - 0.5f * k, 1f);
    }

    static final class ShieldLayer extends GeoRenderLayer<WitherAnimatable> {
        private final WitherRenderer r;

        ShieldLayer(WitherRenderer r) {
            super(r);
            this.r = r;
        }

        @Override
        public void render(
                PoseStack ps,
                WitherAnimatable a,
                BakedGeoModel model,
                RenderType type,
                MultiBufferSource buf,
                VertexConsumer vc,
                float pt,
                int light,
                int overlay) {
            WitherBoss w = r.getCurrentEntity();
            if (w == null || w.deathTime > 0 || w.getEntityData().get(WitherData.HEADS) > 1) return;
            float t = w.tickCount + pt;
            RenderType rt =
                    RenderType.energySwirl(
                            ARMOR, Mth.cos(t * 0.02f) * 3.0f % 1.0f, t * 0.01f % 1.0f);
            ps.pushPose();
            ps.scale(1.035f, 1.02f, 1.035f);
            r.reRender(
                    model,
                    ps,
                    buf,
                    a,
                    rt,
                    buf.getBuffer(rt),
                    pt,
                    light,
                    OverlayTexture.NO_OVERLAY,
                    0xFF808080);
            ps.popPose();
        }
    }
}
