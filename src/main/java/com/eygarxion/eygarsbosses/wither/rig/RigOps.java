package com.eygarxion.eygarsbosses.wither.rig;

/** procedural pose changes shared by the server (hitboxes) and the client (drawing) */
public final class RigOps {
    private RigOps() {}

    /**
     * Draws an arm up: the wrist is lifted `liftPx` * k (and pulled in towards the shoulder by `inward` * k),
     * the elbow bends to get it there (two-bone IK, the bend stays in the arm's own plane), the palm keeps
     * its angle and the fingers curl a little. k = 0 leaves the pose untouched.
     */
    public static void armTuck(Rig.Pose p, int arm, int fore, int hand, int[] fingers, float k, float liftPx, float inward, float curl) {
        if (k <= 1e-3f || arm < 0 || fore < 0 || hand < 0) return;
        float[] wr = new float[3], sh = new float[3];
        p.pivot(hand, wr);
        p.pivot(arm, sh);
        float[] t = {wr[0] + (sh[0] - wr[0]) * inward * k, wr[1] + liftPx * k, wr[2]};
        float[] r = p.rot.clone();
        p.twoBone(arm, fore, hand, t);
        if (!p.finite()) { System.arraycopy(r, 0, p.rot, 0, r.length); p.fk(); return; }
        if (fingers != null && curl != 0) {
            for (int f : fingers) p.addRot(f, curl * k, 0, 0);
            p.fk();
        }
    }
}
