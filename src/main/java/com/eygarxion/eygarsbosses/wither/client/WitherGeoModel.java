package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.EygarsWither;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

import software.bernie.geckolib.animation.AnimationState;
import software.bernie.geckolib.model.GeoModel;

public class WitherGeoModel extends GeoModel<WitherAnimatable> {
    static final ResourceLocation MODEL = EygarsWither.id("geo/wither.geo.json");
    static final ResourceLocation TEXTURE = EygarsWither.id("textures/entity/wither.png");
    static final ResourceLocation ANIMS = EygarsWither.id("animations/wither.animation.json");

    @Override
    public ResourceLocation getModelResource(WitherAnimatable a) {
        return MODEL;
    }

    @Override
    public ResourceLocation getTextureResource(WitherAnimatable a) {
        return TEXTURE;
    }

    @Override
    public ResourceLocation getAnimationResource(WitherAnimatable a) {
        return ANIMS;
    }

    @Override
    public RenderType getRenderType(WitherAnimatable a, ResourceLocation tex) {
        return RenderType.entityCutout(tex);
    }

    @Override
    public void setCustomAnimations(
            WitherAnimatable animatable, long instanceId, AnimationState<WitherAnimatable> state) {
        WitherProcedural.apply(this, state);
    }
}
