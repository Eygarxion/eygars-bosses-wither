package com.eygarxion.eygarsbosses.wither.client;

import com.eygarxion.eygarsbosses.wither.rig.HitShape;
import com.eygarxion.eygarsbosses.wither.rig.HitShapeHolder;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;

/**
 * F3+B for the bosses: instead of vanilla's axis-aligned part boxes, the real (rotated) hit boxes are drawn,
 * coloured by body part: head red, neck orange, body / torso blue, tail purple, legs / arms green, hands lime,
 * wings cyan. Exactly these boxes take arrows and blows.
 */
public final class HitboxDebug {
    private HitboxDebug() {}

    private static final int[][] EDGES = {{0, 1}, {2, 3}, {4, 5}, {6, 7}, {0, 2}, {1, 3}, {4, 6}, {5, 7}, {0, 4}, {1, 5}, {2, 6}, {3, 7}};

    static float[] colour(String kind) {
        return switch (kind) {
            case "head" -> new float[]{1f, 0.15f, 0.15f};
            case "neck" -> new float[]{1f, 0.6f, 0.1f};
            case "body", "torso" -> new float[]{0.25f, 0.45f, 1f};
            case "tail" -> new float[]{0.75f, 0.3f, 1f};
            case "leg", "arm" -> new float[]{0.2f, 0.9f, 0.2f};
            case "hand" -> new float[]{0.7f, 1f, 0.2f};
            case "wing" -> new float[]{0.1f, 0.9f, 0.9f};
            default -> new float[]{1f, 1f, 1f};
        };
    }

    /** call at the start of the boss renderer's render(): the pose stack is at the entity's (interpolated) position */
    public static void draw(Entity e, PoseStack ps, MultiBufferSource buf) {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.getEntityRenderDispatcher().shouldRenderHitBoxes() || mc.showOnlyReducedInfo() || !e.isMultipartEntity()) return;
        PartEntity<?>[] parts = e.getParts();
        if (parts == null) return;
        VertexConsumer vc = buf.getBuffer(RenderType.lines());
        PoseStack.Pose pose = ps.last();
        for (PartEntity<?> p : parts) {
            if (!(p instanceof HitShapeHolder rp)) continue;
            HitShape s = rp.eygarsWither$shape();
            if (!s.active || s.count == 0) continue;
            float[] c = colour(s.kind);
            for (int i = 0; i < s.count; i++) {
                Vec3[] q = new Vec3[8];
                for (int k = 0; k < 8; k++) q[k] = s.corner(i, k).subtract(s.ox, s.oy, s.oz);
                for (int[] ed : EDGES) {
                    Vec3 a = q[ed[0]], b = q[ed[1]];
                    Vec3 n = b.subtract(a);
                    double l = n.length();
                    if (l < 1e-6) continue;
                    float nx = (float) (n.x / l), ny = (float) (n.y / l), nz = (float) (n.z / l);
                    vc.addVertex(pose, (float) a.x, (float) a.y, (float) a.z).setColor(c[0], c[1], c[2], 1f).setNormal(pose, nx, ny, nz);
                    vc.addVertex(pose, (float) b.x, (float) b.y, (float) b.z).setColor(c[0], c[1], c[2], 1f).setNormal(pose, nx, ny, nz);
                }
            }
        }
    }
}
