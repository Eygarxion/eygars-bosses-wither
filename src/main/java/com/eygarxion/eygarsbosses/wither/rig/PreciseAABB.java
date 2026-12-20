package com.eygarxion.eygarsbosses.wither.rig;

import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Optional;

/**
 * Handed to vanilla's projectile / crosshair hit test in place of a boss part's bounding box: same bounds,
 * but {@link #clip} and {@link #contains} test the part's real oriented boxes, so an arrow that only passes
 * through the empty corner of the AABB (beside a slanted wing or neck) misses, as it should.
 */
public final class PreciseAABB extends AABB {
    private final HitShape shape;
    private final double grow;

    public PreciseAABB(AABB box, HitShape shape, double grow) {
        super(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        this.shape = shape;
        this.grow = grow;
    }

    @Override
    public AABB inflate(double v) {
        return new PreciseAABB(super.inflate(v), shape, grow + v);
    }

    @Override
    public Optional<Vec3> clip(Vec3 from, Vec3 to) {
        double t = shape.clip(from, to, grow);
        if (Double.isNaN(t)) return Optional.empty();
        return Optional.of(from.add(to.subtract(from).scale(t)));
    }

    @Override
    public boolean contains(Vec3 p) {
        return shape.contains(p.x, p.y, p.z, grow);
    }

    @Override
    public boolean contains(double x, double y, double z) {
        return shape.contains(x, y, z, grow);
    }
}
