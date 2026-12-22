package com.eygarxion.eygarsbosses.wither.mixin;

import com.eygarxion.eygarsbosses.wither.WitherConfig;
import com.eygarxion.eygarsbosses.wither.boss.WitherAccess;
import com.eygarxion.eygarsbosses.wither.boss.WitherArena;
import com.eygarxion.eygarsbosses.wither.boss.WitherBrain;

import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WitherSkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.pattern.BlockInWorld;
import net.minecraft.world.level.block.state.pattern.BlockPattern;
import net.minecraft.world.phys.AABB;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

@Mixin(WitherSkullBlock.class)
public abstract class WitherSkullBlockMixin {
    @Inject(
            method =
                    "checkSpawn(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/entity/SkullBlockEntity;)V",
            at = @At("HEAD"),
            cancellable = true)
    private static void eygarsWither$checkSpawn(
            Level level, BlockPos pos, SkullBlockEntity sbe, CallbackInfo ci) {
        if (level.isClientSide || !WitherConfig.b(WitherConfig.ENABLED, true)) return;
        BlockState st = sbe.getBlockState();
        if (!(st.is(Blocks.WITHER_SKELETON_SKULL) || st.is(Blocks.WITHER_SKELETON_WALL_SKULL)))
            return;
        if (pos.getY() < level.getMinBuildHeight() || level.getDifficulty() == Difficulty.PEACEFUL)
            return;
        BlockPattern.BlockPatternMatch m =
                WitherSkullBlockAccessor.eygarsWither$witherFull().find(level, pos);
        if (m == null) return;
        ci.cancel();
        List<BlockPos> statue = new ArrayList<>();
        for (int i = 0; i < m.getWidth(); i++)
            for (int j = 0; j < m.getHeight(); j++) {
                BlockInWorld b = m.getBlock(i, j, 0);
                if (!b.getState().isAir()) statue.add(b.getPos().immutable());
            }
        for (BlockPos p : statue) if (WitherBrain.inBirth(level, p)) return;
        BlockPos base = m.getBlock(1, 2, 0).getPos();
        ServerLevel sl = (ServerLevel) level;
        // The birth grows an arena around the statue. Refuse to summon if there is no room
        // for it, rather than carving into whatever is nearby.
        if (!WitherArena.enoughSpace(sl, base, new HashSet<>(statue))) {
            for (ServerPlayer p :
                    sl.getEntitiesOfClass(ServerPlayer.class, new AABB(base).inflate(40))) {
                p.displayClientMessage(
                        Component.translatable("message.eygars_wither.wither_space")
                                .withStyle(ChatFormatting.DARK_PURPLE),
                        false);
                p.displayClientMessage(
                        Component.translatable("message.eygars_wither.wither_space_short")
                                .withStyle(ChatFormatting.DARK_PURPLE),
                        true);
            }
            level.playSound(
                    null, base, SoundEvents.WITHER_AMBIENT, SoundSource.HOSTILE, 1.0f, 0.4f);
            return;
        }
        WitherBoss wither = EntityType.WITHER.create(level);
        if (wither == null) return;

        int minX = Integer.MAX_VALUE,
                maxX = Integer.MIN_VALUE,
                minZ = Integer.MAX_VALUE,
                maxZ = Integer.MIN_VALUE;
        for (BlockPos sp : statue) {
            minX = Math.min(minX, sp.getX());
            maxX = Math.max(maxX, sp.getX());
            minZ = Math.min(minZ, sp.getZ());
            maxZ = Math.max(maxZ, sp.getZ());
        }
        boolean wideX = (maxX - minX) >= (maxZ - minZ);
        Player near =
                level.getNearestPlayer(
                        base.getX() + 0.5, base.getY(), base.getZ() + 0.5, 64, false);
        float yaw;
        if (wideX) yaw = near != null && near.getZ() < base.getZ() + 0.5 ? 180.0f : 0.0f;
        else yaw = near != null && near.getX() > base.getX() + 0.5 ? -90.0f : 90.0f;
        wither.moveTo(base.getX() + 0.5, base.getY(), base.getZ() + 0.5, yaw, 0.0f);
        wither.yBodyRot = yaw;
        ((WitherAccess) wither).eygarsWither$brain().beginBirth(statue);
        wither.makeInvulnerable();
        for (ServerPlayer p :
                level.getEntitiesOfClass(
                        ServerPlayer.class, wither.getBoundingBox().inflate(50.0))) {
            CriteriaTriggers.SUMMONED_ENTITY.trigger(p, wither);
        }
        level.addFreshEntity(wither);
    }
}
