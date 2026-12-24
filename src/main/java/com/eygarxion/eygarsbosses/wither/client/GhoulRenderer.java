package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.EygarsWither;
import com.eygarxion.eygarsbosses.wither.entity.WitherGhoul;

import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;

import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.cache.object.GeoBone;
import software.bernie.geckolib.model.GeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;
import software.bernie.geckolib.renderer.layer.AutoGlowingGeoLayer;

public class GhoulRenderer extends GeoEntityRenderer<WitherGhoul> {
    private static final class Model extends GeoModel<WitherGhoul> {
        static final ResourceLocation GEO = EygarsWither.id("geo/wither_ghoul.geo.json"),
                TEXTURE = EygarsWither.id("textures/entity/wither_ghoul.png"),
                CLIPS = EygarsWither.id("animations/wither_ghoul.animation.json");

        @Override
        public ResourceLocation getModelResource(WitherGhoul g) {
            return GEO;
        }

        @Override
        public ResourceLocation getTextureResource(WitherGhoul g) {
            return TEXTURE;
        }

        @Override
        public ResourceLocation getAnimationResource(WitherGhoul g) {
            return CLIPS;
        }

        @Override
        public void setCustomAnimations(WitherGhoul g, long id, AnimationState<WitherGhoul> s) {
            GeoBone head = getAnimationProcessor().getBone("head");
            if (head == null || g.isDeadOrDying()) return;
            float pt = s.getPartialTick();
            float yaw = Mth.rotLerp(pt, g.yHeadRotO, g.yHeadRot);
            float turn = Mth.wrapDegrees(yaw - Mth.rotLerp(pt, g.yBodyRotO, g.yBodyRot));
            head.setRotY(head.getRotY() - Mth.clamp(turn, -50, 50) * Mth.DEG_TO_RAD);
            float up = Mth.clamp(-g.getViewXRot(pt), -35, 35);
            head.setRotX(head.getRotX() + up * 0.6f * Mth.DEG_TO_RAD);
        }
    }

    public GhoulRenderer(EntityRendererProvider.Context ctx) {
        super(ctx, new Model());
        shadowRadius = 1.4f;
        addRenderLayer(new AutoGlowingGeoLayer<>(this));
    }

    @Override
    protected float getDeathMaxRotation(WitherGhoul g) {
        return 0;
    }

    // no red corpse
    @Override
    public int getPackedOverlay(WitherGhoul g, float u, float pt) {
        return g.isDeadOrDying() ? OverlayTexture.NO_OVERLAY : super.getPackedOverlay(g, u, pt);
    }

    // spines and tail reach outside the hitbox
    @Override
    public boolean shouldRender(WitherGhoul g, Frustum f, double x, double y, double z) {
        return g.shouldRender(x, y, z) && f.isVisible(g.getBoundingBox().inflate(2.5, 1.5, 2.5));
    }
}
