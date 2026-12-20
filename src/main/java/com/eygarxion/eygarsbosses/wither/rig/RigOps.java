package com.eygarxion.eygarsbosses.wither.rig;

public final class RigOps {
    private RigOps() {}

    public static void armTuck(
            Rig.Pose p,
            int arm,
            int fore,
            int hand,
            int[] fingers,
            float k,
            float liftPx,
            float inward,
            float curl) {
        if (k <= 1e-3f || arm < 0 || fore < 0 || hand < 0) return;
        float[] wr = new float[3], sh = new float[3];
        p.pivot(hand, wr);
        p.pivot(arm, sh);
        float[] t = {wr[0] + (sh[0] - wr[0]) * inward * k, wr[1] + liftPx * k, wr[2]};
        float[] r = p.rot.clone();
        p.twoBone(arm, fore, hand, t);
        if (!p.finite()) {
            System.arraycopy(r, 0, p.rot, 0, r.length);
            p.fk();
            return;
        }
        if (fingers != null && curl != 0) {
            for (int f : fingers) p.addRot(f, curl * k, 0, 0);
            p.fk();
        }
    }
}
