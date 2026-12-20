package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.WitherConfig;

import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

public final class CameraShake {
    private CameraShake() {}

    static final List<Ring> RINGS = new ArrayList<>();
    static final Vector3f RING_DUST = new Vector3f(0.72f, 0.28f, 1.0f);
    static float shake;

    record Ring(Vec3 c, double maxR, int life, int[] age) {}

    static void add(float strength) {
        shake = Math.max(shake, strength);
    }

    static void ring(Vec3 centre, double radius, int life) {
        RINGS.add(new Ring(centre, radius, life, new int[1]));
    }

    static BlockState groundBlock(Level lv, Vec3 p) {
        BlockState bs = lv.getBlockState(BlockPos.containing(p.x, p.y - 0.5, p.z));
        return bs.isAir() ? Blocks.END_STONE.defaultBlockState() : bs;
    }

    public static void onClientTick(ClientTickEvent.Post e) {
        shake *= 0.86f;
        if (shake < 0.002f) shake = 0;
        Level lv = Minecraft.getInstance().level;
        if (lv == null) {
            RINGS.clear();
            return;
        }
        Iterator<Ring> it = RINGS.iterator();
        while (it.hasNext()) {
            Ring ring = it.next();
            int age = ++ring.age()[0];
            double rr = ring.maxR() * (age / (double) ring.life());
            int pts = (int) (16 + rr * 6);
            BlockState bs = groundBlock(lv, ring.c());
            for (int i = 0; i < pts; i++) {
                double a = i * Math.PI * 2 / pts + age * 0.1;
                double x = ring.c().x + Math.cos(a) * rr, z = ring.c().z + Math.sin(a) * rr;
                double gy = groundAt(lv, x, z, ring.c().y + 3);
                if (Double.isNaN(gy)) continue;
                lv.addParticle(
                        new BlockParticleOption(ParticleTypes.BLOCK, bs),
                        x,
                        gy + 0.15,
                        z,
                        Math.cos(a) * 0.2,
                        0.2,
                        Math.sin(a) * 0.2);
                if (i % 2 == 0)
                    lv.addParticle(
                            new DustParticleOptions(RING_DUST, 2.0f), x, gy + 0.4, z, 0, 0.02, 0);
                if (i % 4 == 0)
                    lv.addParticle(
                            ParticleTypes.CLOUD,
                            x,
                            gy + 0.3,
                            z,
                            Math.cos(a) * 0.15,
                            0.02,
                            Math.sin(a) * 0.15);
            }
            if (age >= ring.life()) it.remove();
        }
    }

    static double groundAt(Level level, double x, double z, double y0) {
        BlockPos.MutableBlockPos mp = new BlockPos.MutableBlockPos();
        int top = Mth.floor(y0);
        for (int y = top; y > top - 64 && y > level.getMinBuildHeight(); y--) {
            mp.set(Mth.floor(x), y, Mth.floor(z));
            BlockState st = level.getBlockState(mp);
            if (st.isAir()) continue;
            var shape = st.getCollisionShape(level, mp);
            if (!shape.isEmpty()) return y + shape.max(Direction.Axis.Y);
        }
        return Double.NaN;
    }

    public static void onCamera(ViewportEvent.ComputeCameraAngles e) {
        float k = shake * (float) WitherConfig.cd(WitherConfig.CAMERA_SHAKE, 1.0);
        if (k <= 0) return;
        double t =
                (Minecraft.getInstance().level != null
                                ? Minecraft.getInstance().level.getGameTime()
                                : 0)
                        + e.getPartialTick();
        float amp = k * 3.2f;
        e.setYaw(e.getYaw() + (float) (Math.sin(t * 2.9) + Math.sin(t * 5.3) * 0.5) * amp);
        e.setPitch(e.getPitch() + (float) (Math.cos(t * 3.4) + Math.sin(t * 7.1) * 0.4) * amp);
        e.setRoll(e.getRoll() + (float) Math.sin(t * 4.1) * amp * 0.6f);
    }
}
