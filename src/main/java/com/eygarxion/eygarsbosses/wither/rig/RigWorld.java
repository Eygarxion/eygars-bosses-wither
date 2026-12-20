package com.eygarxion.eygarsbosses.wither.rig;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** model space (Blockbench px, facing -Z) -> world, exactly like the renderers: Ry(180 - yaw), px * k */
public final class RigWorld {
    public double ox, oy, oz, k, c, s;

    public RigWorld set(double x, double y, double z, float yaw, double pxToBlocks) {
        ox = x; oy = y; oz = z; k = pxToBlocks;
        double th = Math.toRadians(180.0 - yaw);
        c = Math.cos(th); s = Math.sin(th);
        return this;
    }

    public double wx(double x, double z) { return ox + (x * c + z * s) * k; }
    public double wy(double y) { return oy + y * k; }
    public double wz(double x, double z) { return oz + (-x * s + z * c) * k; }

    public Vec3 world(float[] p) { return new Vec3(wx(p[0], p[2]), wy(p[1]), wz(p[0], p[2])); }

    /** world -> model px */
    public void model(double x, double y, double z, float[] out) {
        double dx = (x - ox) / k, dz = (z - oz) / k;
        // inverse of [c s; -s c] is [c -s; s c]
        out[0] = (float) (dx * c - dz * s);
        out[1] = (float) ((y - oy) / k);
        out[2] = (float) (dx * s + dz * c);
    }

    /** rebuilds a part's shape from the pose; returns its bounds (null if it has no box left) */
    public AABB fill(Rig.Pose pose, Rig.Part part, HitShape shape) {
        shape.clear();
        float[] p0 = new float[3], px = new float[3], py = new float[3], pz = new float[3];
        for (int j = 0; j < part.bone.length; j++) {
            int b = part.bone[j];
            float x0 = part.lo[j * 3], y0 = part.lo[j * 3 + 1], z0 = part.lo[j * 3 + 2];
            float x1 = part.hi[j * 3], y1 = part.hi[j * 3 + 1], z1 = part.hi[j * 3 + 2];
            pose.point(b, x0, y0, z0, p0);
            pose.point(b, x1, y0, z0, px);
            pose.point(b, x0, y1, z0, py);
            pose.point(b, x0, y0, z1, pz);
            double cx = wx(p0[0], p0[2]), cy = wy(p0[1]), cz = wz(p0[0], p0[2]);
            shape.add(cx, cy, cz,
                    wx(px[0], px[2]) - cx, wy(px[1]) - cy, wz(px[0], px[2]) - cz,
                    wx(py[0], py[2]) - cx, wy(py[1]) - cy, wz(py[0], py[2]) - cz,
                    wx(pz[0], pz[2]) - cx, wy(pz[1]) - cy, wz(pz[0], pz[2]) - cz);
        }
        return shape.bounds();
    }
}
