package com.eygarxion.eygarsbosses.wither.boss;

import com.eygarxion.eygarsbosses.wither.entity.WitherGhoul;
import com.eygarxion.eygarsbosses.wither.registry.ModRegistry;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** Finds three patches of soul sand around the target and pulls a ghoul out of each. */
final class GhoulCall {
    private static final int COUNT = 3;

    private final WitherBoss w;
    private final List<Vec3> spots = new ArrayList<>();
    private LivingEntity prey;

    GhoulCall(WitherBoss w) {
        this.w = w;
    }

    boolean anyLeft() {
        return !w.level()
                .getEntitiesOfClass(
                        WitherGhoul.class,
                        w.getBoundingBox().inflate(96),
                        g -> g.isAlive() && g.belongsTo(w))
                .isEmpty();
    }

    void start(LivingEntity prey, Supplier<WitherArena> arena) {
        this.prey = prey;
        spots.clear();
        ServerLevel lv = (ServerLevel) w.level();
        List<Vec3> sand = new ArrayList<>(), rest = new ArrayList<>();
        for (int dx = -12; dx <= 12; dx++)
            for (int dz = -12; dz <= 12; dz++) {
                int far = dx * dx + dz * dz;
                if (far < 16 || far > 144) continue;
                double x = prey.getBlockX() + dx + 0.5, z = prey.getBlockZ() + dz + 0.5;
                double y = WitherBrain.groundAt(lv, x, z, prey.getY() + 5);
                if (Double.isNaN(y) || Math.abs(y - prey.getY()) > 5) continue;
                Vec3 at = new Vec3(x, y, z);
                if (at.distanceToSqr(w.position()) < 25 || !roomFor(lv, at)) continue;
                boolean soul = WitherArena.soul(lv.getBlockState(BlockPos.containing(at).below()));
                (soul ? sand : rest).add(at);
            }
        for (int i = 0; i < COUNT; i++) {
            Vec3 at = pick(sand);
            if (at == null) {
                // not enough of it around here yet
                at = pick(rest);
                if (at == null) return;
                arena.get().grow(BlockPos.containing(at), 2, 12, true);
            }
            spots.add(at);
        }
    }

    private static boolean roomFor(ServerLevel lv, Vec3 at) {
        AABB box = ModRegistry.WITHER_GHOUL.get().getDimensions().makeBoundingBox(at);
        return lv.noCollision(box.deflate(0.1, 0, 0.1).move(0, 0.55, 0));
    }

    /** The one that leaves the widest gap to the others, seen from the prey. */
    private Vec3 pick(List<Vec3> from) {
        Vec3 best = null;
        double most = 0.7;
        for (Vec3 at : from) {
            double gap = Math.PI;
            for (Vec3 o : spots) gap = Math.min(gap, angle(at, o));
            if (gap < 0.7) continue;
            double score = gap + w.getRandom().nextDouble() * 0.8;
            if (score <= most) continue;
            most = score;
            best = at;
        }
        return best;
    }

    private double angle(Vec3 a, Vec3 b) {
        double x = Math.atan2(a.z - prey.getZ(), a.x - prey.getX());
        double y = Math.atan2(b.z - prey.getZ(), b.x - prey.getX());
        return Math.abs(Mth.wrapDegrees(Math.toDegrees(x - y))) * Mth.DEG_TO_RAD;
    }

    void tick(int t) {
        int dig = WitherData.T_SUMMON_DIG, pull = WitherData.T_SUMMON_PULL;
        if (t == 4) sound(w.position(), SoundEvents.WITHER_AMBIENT, 5f, 0.5f);
        if (t < dig || t > pull) return;
        ServerLevel lv = (ServerLevel) w.level();
        Vec3 fw = WitherBrain.forward(w.getYRot()), side = new Vec3(-fw.z, 0, fw.x);
        double u = (t - dig) / (double) (pull - dig);
        if (t == dig) {
            sound(w.position().add(fw.scale(5)), SoundEvents.WARDEN_DIG, 5f, 0.5f);
            sound(w.position(), SoundEvents.GENERIC_EXPLODE.value(), 2.5f, 0.5f);
        }
        if (t == dig + 5) sound(w.position(), SoundEvents.WITHER_SPAWN, 2.5f, 1.5f);
        for (int i = 0; i < spots.size(); i++) {
            Vec3 to = spots.get(i);
            Vec3 from = w.position().add(fw.scale(5)).add(side.scale(i % 2 == 0 ? 3 : -3));
            // something moves under the ground from the hands to the place
            Vec3 at = from.lerp(to, Math.min(1, u * 1.6));
            double y = WitherBrain.groundAt(lv, at.x, at.z, Math.max(at.y, to.y) + 3);
            if (!Double.isNaN(y)) dirt(lv, new Vec3(at.x, y, at.z), 7, 0.35);
            if (u < 0.6) continue;
            dirt(lv, to, 10, 0.8);
            lv.sendParticles(ParticleTypes.SOUL, to.x, to.y + 0.2, to.z, 2, 0.7, 0.1, 0.7, 0.05);
            if (t % 6 == 0) sound(to, SoundEvents.SOUL_SAND_BREAK, 2.5f, 0.5f);
        }
        if (t < pull) return;
        for (Vec3 at : spots) WitherGhoul.rise(lv, at, w, prey);
        if (!spots.isEmpty()) sound(spots.get(0), SoundEvents.WARDEN_EMERGE, 4f, 0.9f);
        spots.clear();
    }

    private static void dirt(ServerLevel lv, Vec3 at, int n, double wide) {
        BlockState under = lv.getBlockState(BlockPos.containing(at).below());
        if (under.isAir()) return;
        lv.sendParticles(
                new BlockParticleOption(ParticleTypes.BLOCK, under),
                at.x,
                at.y + 0.1,
                at.z,
                n,
                wide,
                0.1,
                wide,
                0.12);
    }

    private void sound(Vec3 at, SoundEvent ev, float vol, float pitch) {
        w.level().playSound(null, at.x, at.y, at.z, ev, SoundSource.HOSTILE, vol, pitch);
    }
}
