package com.eygarxion.eygarsbosses.wither.rig;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The exact shape of one hitbox part: a few oriented boxes (parallelepipeds, world space) that follow the
 * bones. The entity's AABB only encloses them; arrows and the crosshair are tested against these boxes.
 */
public final class HitShape {
    /** per box: corner c0 (3), edges ex, ey, ez (9), inverse edge matrix (9), edge lengths (3) = 24 doubles */
    static final int STRIDE = 24;
    double[] d = new double[STRIDE * 4];
    public int count;
    public boolean active;
    /** kind from the rig ("head", "wing", ...) for the debug view */
    public String kind = "";
    /** the boss position the boxes were built for (the debug view draws them relative to it) */
    public double ox, oy, oz;

    public void clear() { count = 0; }

    /** adds a box from its corner and three edge vectors; degenerate boxes (scaled to nothing) are skipped */
    public void add(double cx, double cy, double cz, double ax, double ay, double az, double bx, double by, double bz, double qx, double qy, double qz) {
        double det = ax * (by * qz - bz * qy) - bx * (ay * qz - az * qy) + qx * (ay * bz - az * by);
        if (Math.abs(det) < 1e-9) return;
        if (d.length < (count + 1) * STRIDE) d = java.util.Arrays.copyOf(d, d.length * 2);
        int o = count * STRIDE;
        d[o] = cx; d[o + 1] = cy; d[o + 2] = cz;
        d[o + 3] = ax; d[o + 4] = ay; d[o + 5] = az;
        d[o + 6] = bx; d[o + 7] = by; d[o + 8] = bz;
        d[o + 9] = qx; d[o + 10] = qy; d[o + 11] = qz;
        // inverse of the column matrix [a b q]: rows are (b x q, q x a, a x b) / det
        double id = 1.0 / det;
        d[o + 12] = (by * qz - bz * qy) * id; d[o + 13] = (bz * qx - bx * qz) * id; d[o + 14] = (bx * qy - by * qx) * id;
        d[o + 15] = (qy * az - qz * ay) * id; d[o + 16] = (qz * ax - qx * az) * id; d[o + 17] = (qx * ay - qy * ax) * id;
        d[o + 18] = (ay * bz - az * by) * id; d[o + 19] = (az * bx - ax * bz) * id; d[o + 20] = (ax * by - ay * bx) * id;
        d[o + 21] = Math.sqrt(ax * ax + ay * ay + az * az);
        d[o + 22] = Math.sqrt(bx * bx + by * by + bz * bz);
        d[o + 23] = Math.sqrt(qx * qx + qy * qy + qz * qz);
        count++;
    }

    /** the AABB around every box (null when there is none) */
    public AABB bounds() {
        if (count == 0) return null;
        double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
        for (int i = 0; i < count; i++) {
            int o = i * STRIDE;
            for (int c = 0; c < 8; c++) {
                double x = d[o], y = d[o + 1], z = d[o + 2];
                if ((c & 1) != 0) { x += d[o + 3]; y += d[o + 4]; z += d[o + 5]; }
                if ((c & 2) != 0) { x += d[o + 6]; y += d[o + 7]; z += d[o + 8]; }
                if ((c & 4) != 0) { x += d[o + 9]; y += d[o + 10]; z += d[o + 11]; }
                x0 = Math.min(x0, x); y0 = Math.min(y0, y); z0 = Math.min(z0, z);
                x1 = Math.max(x1, x); y1 = Math.max(y1, y); z1 = Math.max(z1, z);
            }
        }
        return new AABB(x0, y0, z0, x1, y1, z1);
    }

    /** box i's corner c (bit 0 = +ex, bit 1 = +ey, bit 2 = +ez) for drawing */
    public Vec3 corner(int i, int c) {
        int o = i * STRIDE;
        double x = d[o], y = d[o + 1], z = d[o + 2];
        if ((c & 1) != 0) { x += d[o + 3]; y += d[o + 4]; z += d[o + 5]; }
        if ((c & 2) != 0) { x += d[o + 6]; y += d[o + 7]; z += d[o + 8]; }
        if ((c & 4) != 0) { x += d[o + 9]; y += d[o + 10]; z += d[o + 11]; }
        return new Vec3(x, y, z);
    }

    private double[] local(int o, double x, double y, double z, double[] out) {
        x -= d[o]; y -= d[o + 1]; z -= d[o + 2];
        out[0] = d[o + 12] * x + d[o + 13] * y + d[o + 14] * z;
        out[1] = d[o + 15] * x + d[o + 16] * y + d[o + 17] * z;
        out[2] = d[o + 18] * x + d[o + 19] * y + d[o + 20] * z;
        return out;
    }

    /** nearest hit of the segment from -> to (as a fraction 0..1), boxes grown by `grow` blocks; NaN if none */
    public double clip(Vec3 from, Vec3 to, double grow) {
        double best = Double.NaN;
        double[] a = new double[3], b = new double[3];
        for (int i = 0; i < count; i++) {
            int o = i * STRIDE;
            local(o, from.x, from.y, from.z, a);
            local(o, to.x, to.y, to.z, b);
            double t0 = 0, t1 = 1;
            boolean miss = false;
            for (int ax = 0; ax < 3 && !miss; ax++) {
                double g = grow / Math.max(1e-6, d[o + 21 + ax]);
                double lo = -g, hi = 1 + g, p = a[ax], dv = b[ax] - a[ax];
                if (Math.abs(dv) < 1e-12) {
                    if (p < lo || p > hi) miss = true;
                } else {
                    double u0 = (lo - p) / dv, u1 = (hi - p) / dv;
                    if (u0 > u1) { double s = u0; u0 = u1; u1 = s; }
                    t0 = Math.max(t0, u0); t1 = Math.min(t1, u1);
                    if (t0 > t1) miss = true;
                }
            }
            if (!miss && (Double.isNaN(best) || t0 < best)) best = t0;
        }
        return best;
    }

    public boolean contains(double x, double y, double z, double grow) {
        double[] a = new double[3];
        for (int i = 0; i < count; i++) {
            int o = i * STRIDE;
            local(o, x, y, z, a);
            boolean in = true;
            for (int ax = 0; ax < 3 && in; ax++) {
                double g = grow / Math.max(1e-6, d[o + 21 + ax]);
                if (a[ax] < -g || a[ax] > 1 + g) in = false;
            }
            if (in) return true;
        }
        return false;
    }
}
