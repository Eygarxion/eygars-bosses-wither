package com.eygarxion.eygarsbosses.wither.rig;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

public final class Rig {
    private static final Logger LOG = LoggerFactory.getLogger("eygars_wither");
    public final String name;
    public final int n;
    final String[] names;
    final int[] parent;
    final float[] pivot, rot0;
    public final Part[] parts;
    private final Map<String, Anim> anims = new HashMap<>();
    private final Map<String, Integer> index = new HashMap<>();

    public static final class Part {
        public final String name, kind;
        public final int[] bone;
        public final float[] lo, hi;

        Part(String name, String kind, int[] bone, float[] lo, float[] hi) {
            this.name = name;
            this.kind = kind;
            this.bone = bone;
            this.lo = lo;
            this.hi = hi;
        }
    }

    static final class Chan {
        final float[] t, v;
        final boolean[] smooth;

        Chan(float[] t, float[] v, boolean[] smooth) {
            this.t = t;
            this.v = v;
            this.smooth = smooth;
        }

        void eval(double time, float[] out, int off) {
            int k = t.length;
            if (k == 1 || time <= t[0]) {
                System.arraycopy(v, 0, out, off, 3);
                return;
            }
            if (time >= t[k - 1]) {
                System.arraycopy(v, (k - 1) * 3, out, off, 3);
                return;
            }
            int lo = 0, hi = k - 1;
            while (hi - lo > 1) {
                int m = (lo + hi) >>> 1;
                if (t[m] <= time) lo = m;
                else hi = m;
            }
            int i = lo;
            float u = (float) ((time - t[i]) / (t[i + 1] - t[i]));
            boolean cr = smooth[i] || smooth[i + 1];
            for (int a = 0; a < 3; a++) {
                float pa = v[i * 3 + a], pb = v[(i + 1) * 3 + a];
                if (cr) {
                    float p0 = i > 0 ? v[(i - 1) * 3 + a] : pa;
                    float p3 = i + 2 < k ? v[(i + 2) * 3 + a] : pb;
                    float u2 = u * u, u3 = u2 * u;
                    out[off + a] =
                            0.5f
                                    * ((2 * pa)
                                            + (-p0 + pb) * u
                                            + (2 * p0 - 5 * pa + 4 * pb - p3) * u2
                                            + (-p0 + 3 * pa - 3 * pb + p3) * u3);
                } else {
                    out[off + a] = pa + (pb - pa) * u;
                }
            }
        }
    }

    public static final class Anim {
        public final String name;
        public final float length;
        public final boolean loop;
        final Chan[] rot, pos, scl;

        Anim(String name, float length, boolean loop, int n) {
            this.name = name;
            this.length = length;
            this.loop = loop;
            rot = new Chan[n];
            pos = new Chan[n];
            scl = new Chan[n];
        }

        public double time(double t) {
            if (length <= 0) return 0;
            if (loop) {
                double r = t % length;
                return r < 0 ? r + length : r;
            }
            return Math.min(t, length);
        }
    }

    private static final Map<String, Rig> CACHE = new HashMap<>();
    private static final Map<String, Boolean> FAILED = new HashMap<>();

    // In singleplayer the server thread and the render thread both ask for the rig.
    public static synchronized Rig get(String rigName, String animFile) {
        Rig r = CACHE.get(rigName);
        if (r != null || FAILED.containsKey(rigName)) return r;
        long t0 = System.nanoTime();
        try {
            r = new Rig(rigName, animFile);
            CACHE.put(rigName, r);
            LOG.info(
                    "hitbox rig '{}' loaded: {} bones, {} parts, {} animations ({} ms)",
                    rigName,
                    r.n,
                    r.parts.length,
                    r.anims.size(),
                    (System.nanoTime() - t0) / 1_000_000);
        } catch (Exception ex) {
            FAILED.put(rigName, true);
            LOG.error("could not load hitbox rig " + rigName, ex);
        }
        return r;
    }

    private static JsonObject read(String path) throws Exception {
        try (InputStream in = Rig.class.getResourceAsStream(path)) {
            if (in == null) throw new IllegalStateException("missing resource " + path);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8))
                    .getAsJsonObject();
        }
    }

    private Rig(String rigName, String animFile) throws Exception {
        this.name = rigName;
        JsonObject rig = read("/assets/eygars_wither/rig/" + rigName + ".rig.json");
        JsonArray bones = rig.getAsJsonArray("bones");
        n = bones.size();
        names = new String[n];
        parent = new int[n];
        pivot = new float[n * 3];
        rot0 = new float[n * 3];
        for (int i = 0; i < n; i++) {
            JsonObject b = bones.get(i).getAsJsonObject();
            names[i] = b.get("n").getAsString();
            parent[i] = b.get("p").getAsInt();
            JsonArray pv = b.getAsJsonArray("pv"), r0 = b.getAsJsonArray("r0");
            for (int a = 0; a < 3; a++) {
                pivot[i * 3 + a] = pv.get(a).getAsFloat();
                rot0[i * 3 + a] = r0.get(a).getAsFloat();
            }
            index.put(names[i], i);
        }
        JsonArray ps = rig.getAsJsonArray("parts");
        parts = new Part[ps.size()];
        for (int i = 0; i < parts.length; i++) {
            JsonObject p = ps.get(i).getAsJsonObject();
            JsonArray bs = p.getAsJsonArray("b");
            int[] bi = new int[bs.size()];
            float[] lo = new float[bs.size() * 3], hi = new float[bs.size() * 3];
            for (int j = 0; j < bi.length; j++) {
                JsonArray e = bs.get(j).getAsJsonArray();
                bi[j] = e.get(0).getAsInt();
                for (int a = 0; a < 3; a++) {
                    lo[j * 3 + a] = e.get(1 + a).getAsFloat();
                    hi[j * 3 + a] = e.get(4 + a).getAsFloat();
                }
            }
            parts[i] = new Part(p.get("n").getAsString(), p.get("k").getAsString(), bi, lo, hi);
        }
        JsonObject all =
                read("/assets/eygars_wither/animations/" + animFile).getAsJsonObject("animations");
        for (Map.Entry<String, JsonElement> en : all.entrySet()) {
            JsonObject a = en.getValue().getAsJsonObject();
            float len = a.has("animation_length") ? a.get("animation_length").getAsFloat() : 0f;
            boolean loop =
                    a.has("loop")
                            && a.get("loop").isJsonPrimitive()
                            && a.get("loop").getAsJsonPrimitive().isBoolean()
                            && a.get("loop").getAsBoolean();
            Anim an = new Anim(en.getKey(), len, loop, n);
            if (a.has("bones")) {
                for (Map.Entry<String, JsonElement> be : a.getAsJsonObject("bones").entrySet()) {
                    Integer bi = index.get(be.getKey());
                    if (bi == null) continue;
                    JsonObject ch = be.getValue().getAsJsonObject();
                    if (ch.has("rotation")) an.rot[bi] = chan(ch.get("rotation"), true);
                    if (ch.has("position")) an.pos[bi] = chan(ch.get("position"), false);
                    if (ch.has("scale")) an.scl[bi] = chan(ch.get("scale"), false);
                }
            }
            anims.put(en.getKey(), an);
        }
    }

    private static float num(JsonElement e) {
        if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isNumber()) return e.getAsFloat();
        try {
            return Float.parseFloat(e.getAsString().trim());
        } catch (Exception ex) {
            return 0f;
        }
    }

    private static float[] vec(JsonElement e) {
        if (e.isJsonArray()) {
            JsonArray a = e.getAsJsonArray();
            return new float[] {num(a.get(0)), num(a.get(1)), num(a.get(2))};
        }
        float f = num(e);
        return new float[] {f, f, f};
    }

    private static Chan chan(JsonElement e, boolean rotation) {
        TreeMap<Float, float[]> keys = new TreeMap<>();
        TreeMap<Float, Boolean> smooth = new TreeMap<>();
        if (e.isJsonArray() || e.isJsonPrimitive()) {
            keys.put(0f, vec(e));
            smooth.put(0f, false);
        } else {
            for (Map.Entry<String, JsonElement> k : e.getAsJsonObject().entrySet()) {
                float t = Float.parseFloat(k.getKey());
                JsonElement v = k.getValue();
                boolean sm = false;
                float[] val;
                if (v.isJsonObject()) {
                    JsonObject o = v.getAsJsonObject();
                    val = vec(o.has("post") ? o.get("post") : o.get("pre"));
                    sm =
                            o.has("lerp_mode")
                                    && "catmullrom".equals(o.get("lerp_mode").getAsString());
                } else {
                    val = vec(v);
                }
                keys.put(t, val);
                smooth.put(t, sm);
            }
        }
        int k = keys.size();
        float[] ts = new float[k], vs = new float[k * 3];
        boolean[] sm = new boolean[k];
        int i = 0;
        for (Map.Entry<Float, float[]> en : keys.entrySet()) {
            ts[i] = en.getKey();
            float[] v = en.getValue();
            if (rotation) {
                vs[i * 3] = (float) Math.toRadians(-v[0]);
                vs[i * 3 + 1] = (float) Math.toRadians(-v[1]);
                vs[i * 3 + 2] = (float) Math.toRadians(v[2]);
            } else {
                vs[i * 3] = v[0];
                vs[i * 3 + 1] = v[1];
                vs[i * 3 + 2] = v[2];
            }
            sm[i] = smooth.get(en.getKey());
            i++;
        }
        return new Chan(ts, vs, sm);
    }

    public Anim anim(String fullName) {
        return anims.get(fullName);
    }

    public float[] rot0() {
        return rot0;
    }

    public String boneName(int i) {
        return names[i];
    }

    public int bone(String n) {
        Integer i = index.get(n);
        return i == null ? -1 : i;
    }

    public Pose newPose() {
        return new Pose(this);
    }

    public static final class Pose {
        public final Rig rig;
        public final float[] rot, pos, scl;

        public final float[] m;

        private final float[] tmp = new float[3];

        Pose(Rig rig) {
            this.rig = rig;
            rot = new float[rig.n * 3];
            pos = new float[rig.n * 3];
            scl = new float[rig.n * 3];
            m = new float[rig.n * 12];
            reset();
        }

        public void reset() {
            System.arraycopy(rig.rot0, 0, rot, 0, rot.length);
            Arrays.fill(pos, 0f);
            Arrays.fill(scl, 1f);
        }

        public void apply(Anim a, double t) {
            if (a == null) return;
            double tt = a.time(t);
            for (int b = 0; b < rig.n; b++) {
                if (a.rot[b] != null) {
                    a.rot[b].eval(tt, tmp, 0);
                    rot[b * 3] = rig.rot0[b * 3] + tmp[0];
                    rot[b * 3 + 1] = rig.rot0[b * 3 + 1] + tmp[1];
                    rot[b * 3 + 2] = rig.rot0[b * 3 + 2] + tmp[2];
                }
                if (a.pos[b] != null) a.pos[b].eval(tt, pos, b * 3);
                if (a.scl[b] != null) a.scl[b].eval(tt, scl, b * 3);
            }
        }

        /** Turns the bones that a moves back toward an earlier pose. */
        public void blend(Anim a, float[] oldRot, float[] oldPos, float w) {
            Quaternionf q = new Quaternionf(), old = new Quaternionf();
            Vector3f e = new Vector3f();
            for (int i = 0; i < rig.n * 3; i += 3) {
                if (a.rot[i / 3] != null) {
                    old.rotationZYX(oldRot[i + 2], oldRot[i + 1], oldRot[i]);
                    q.rotationZYX(rot[i + 2], rot[i + 1], rot[i]).slerp(old, w);
                    q.getEulerAnglesZYX(e);
                    rot[i] = e.x;
                    rot[i + 1] = e.y;
                    rot[i + 2] = e.z;
                }
                if (a.pos[i / 3] != null)
                    for (int k = i; k < i + 3; k++) pos[k] += (oldPos[k] - pos[k]) * w;
            }
        }

        public void addRot(int b, float x, float y, float z) {
            if (b < 0) return;
            rot[b * 3] += x;
            rot[b * 3 + 1] += y;
            rot[b * 3 + 2] += z;
        }

        public void fk() {
            for (int b = 0; b < rig.n; b++) local(b);
        }

        void local(int b) {
            float rx = rot[b * 3], ry = rot[b * 3 + 1], rz = rot[b * 3 + 2];
            float cx = (float) Math.cos(rx),
                    sx = (float) Math.sin(rx),
                    cy = (float) Math.cos(ry),
                    sy = (float) Math.sin(ry),
                    cz = (float) Math.cos(rz),
                    sz = (float) Math.sin(rz);

            float r00 = cz * cy, r01 = cz * sy * sx - sz * cx, r02 = cz * sy * cx + sz * sx;
            float r10 = sz * cy, r11 = sz * sy * sx + cz * cx, r12 = sz * sy * cx - cz * sx;
            float r20 = -sy, r21 = cy * sx, r22 = cy * cx;
            float kx = scl[b * 3], ky = scl[b * 3 + 1], kz = scl[b * 3 + 2];
            r00 *= kx;
            r10 *= kx;
            r20 *= kx;
            r01 *= ky;
            r11 *= ky;
            r21 *= ky;
            r02 *= kz;
            r12 *= kz;
            r22 *= kz;
            float px = rig.pivot[b * 3], py = rig.pivot[b * 3 + 1], pz = rig.pivot[b * 3 + 2];
            float tx = -pos[b * 3] + px - (r00 * px + r01 * py + r02 * pz);
            float ty = pos[b * 3 + 1] + py - (r10 * px + r11 * py + r12 * pz);
            float tz = pos[b * 3 + 2] + pz - (r20 * px + r21 * py + r22 * pz);
            int o = b * 12, p = rig.parent[b];
            if (p < 0) {
                m[o] = r00;
                m[o + 1] = r01;
                m[o + 2] = r02;
                m[o + 3] = tx;
                m[o + 4] = r10;
                m[o + 5] = r11;
                m[o + 6] = r12;
                m[o + 7] = ty;
                m[o + 8] = r20;
                m[o + 9] = r21;
                m[o + 10] = r22;
                m[o + 11] = tz;
            } else {
                int q = p * 12;
                for (int row = 0; row < 3; row++) {
                    float a0 = m[q + row * 4],
                            a1 = m[q + row * 4 + 1],
                            a2 = m[q + row * 4 + 2],
                            a3 = m[q + row * 4 + 3];
                    m[o + row * 4] = a0 * r00 + a1 * r10 + a2 * r20;
                    m[o + row * 4 + 1] = a0 * r01 + a1 * r11 + a2 * r21;
                    m[o + row * 4 + 2] = a0 * r02 + a1 * r12 + a2 * r22;
                    m[o + row * 4 + 3] = a0 * tx + a1 * ty + a2 * tz + a3;
                }
            }
        }

        public void point(int b, float x, float y, float z, float[] out) {
            int o = b * 12;
            out[0] = m[o] * x + m[o + 1] * y + m[o + 2] * z + m[o + 3];
            out[1] = m[o + 4] * x + m[o + 5] * y + m[o + 6] * z + m[o + 7];
            out[2] = m[o + 8] * x + m[o + 9] * y + m[o + 10] * z + m[o + 11];
        }

        public void fromPivot(int b, float x, float y, float z, float[] out) {
            int i = b * 3;
            point(b, rig.pivot[i] + x, rig.pivot[i + 1] + y, rig.pivot[i + 2] + z, out);
        }

        public void pivot(int b, float[] out) {
            point(b, rig.pivot[b * 3], rig.pivot[b * 3 + 1], rig.pivot[b * 3 + 2], out);
        }

        public void dir(int b, float x, float y, float z, float[] out) {
            int o = b * 12;
            out[0] = m[o] * x + m[o + 1] * y + m[o + 2] * z;
            out[1] = m[o + 4] * x + m[o + 5] * y + m[o + 6] * z;
            out[2] = m[o + 8] * x + m[o + 9] * y + m[o + 10] * z;
        }

        public void rot3(int b, float[] out) {
            if (b < 0) {
                out[0] = 1;
                out[1] = 0;
                out[2] = 0;
                out[3] = 0;
                out[4] = 1;
                out[5] = 0;
                out[6] = 0;
                out[7] = 0;
                out[8] = 1;
                return;
            }
            int o = b * 12;
            for (int c = 0; c < 3; c++) {
                float x = m[o + c], y = m[o + 4 + c], z = m[o + 8 + c];
                float l = (float) Math.sqrt(x * x + y * y + z * z);
                if (l < 1e-8f) l = 1;
                out[c * 3] = x / l;
                out[c * 3 + 1] = y / l;
                out[c * 3 + 2] = z / l;
            }
        }

        static void mul(float[] a, float[] b, float[] out) {
            float[] r = new float[9];
            for (int c = 0; c < 3; c++)
                for (int row = 0; row < 3; row++)
                    r[c * 3 + row] =
                            a[row] * b[c * 3]
                                    + a[3 + row] * b[c * 3 + 1]
                                    + a[6 + row] * b[c * 3 + 2];
            System.arraycopy(r, 0, out, 0, 9);
        }

        static void transpose(float[] a, float[] out) {
            float[] r = {a[0], a[3], a[6], a[1], a[4], a[7], a[2], a[5], a[8]};
            System.arraycopy(r, 0, out, 0, 9);
        }

        void localRot(int b, float[] out) {
            float rx = rot[b * 3], ry = rot[b * 3 + 1], rz = rot[b * 3 + 2];
            float cx = (float) Math.cos(rx),
                    sx = (float) Math.sin(rx),
                    cy = (float) Math.cos(ry),
                    sy = (float) Math.sin(ry),
                    cz = (float) Math.cos(rz),
                    sz = (float) Math.sin(rz);
            out[0] = cz * cy;
            out[1] = sz * cy;
            out[2] = -sy;
            out[3] = cz * sy * sx - sz * cx;
            out[4] = sz * sy * sx + cz * cx;
            out[5] = cy * sx;
            out[6] = cz * sy * cx + sz * sx;
            out[7] = sz * sy * cx - cz * sx;
            out[8] = cy * cx;
        }

        void setLocalRot(int b, float[] r) {
            float y = (float) Math.asin(Math.max(-1f, Math.min(1f, -r[2])));
            float x = (float) Math.atan2(r[5], r[8]);
            float z = (float) Math.atan2(r[1], r[0]);
            rot[b * 3] = x;
            rot[b * 3 + 1] = y;
            rot[b * 3 + 2] = z;
        }

        public void rotateModelSpace(int b, float[] q) {
            float[] p = new float[9], pt = new float[9], l = new float[9];
            rot3(rig.parent[b], p);
            transpose(p, pt);
            localRot(b, l);
            float[] r = new float[9];
            mul(pt, q, r);
            mul(r, p, r);
            mul(r, l, r);
            setLocalRot(b, r);
        }

        public static float[] axisAngle(float nx, float ny, float nz, float a) {
            float l = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
            nx /= l;
            ny /= l;
            nz /= l;
            float c = (float) Math.cos(a), s = (float) Math.sin(a), t = 1 - c;
            return new float[] {
                t * nx * nx + c,
                t * nx * ny + s * nz,
                t * nx * nz - s * ny,
                t * nx * ny - s * nz,
                t * ny * ny + c,
                t * ny * nz + s * nx,
                t * nx * nz + s * ny,
                t * ny * nz - s * nx,
                t * nz * nz + c
            };
        }

        public static float[] rotationTo(float[] f, float[] t) {
            float fl = len(f), tl = len(t);
            float fx = f[0] / fl,
                    fy = f[1] / fl,
                    fz = f[2] / fl,
                    tx = t[0] / tl,
                    ty = t[1] / tl,
                    tz = t[2] / tl;
            float vx = fy * tz - fz * ty, vy = fz * tx - fx * tz, vz = fx * ty - fy * tx;
            float vl = (float) Math.sqrt(vx * vx + vy * vy + vz * vz);
            if (vl < 1e-7f) return new float[] {1, 0, 0, 0, 1, 0, 0, 0, 1};
            return axisAngle(vx, vy, vz, (float) Math.atan2(vl, fx * tx + fy * ty + fz * tz));
        }

        static float len(float[] v) {
            return (float) Math.sqrt(v[0] * v[0] + v[1] * v[1] + v[2] * v[2]);
        }

        public void twoBone(int up, int mid, int end, float[] target) {
            float[] H = new float[3], K = new float[3], F = new float[3];
            pivot(up, H);
            pivot(mid, K);
            pivot(end, F);
            float[] endBefore = new float[9];
            rot3(end, endBefore);
            float a = dist(K, H), b = dist(F, K);
            float d = Math.max(Math.abs(a - b) + 1e-3f, Math.min(a + b - 1e-3f, dist(target, H)));
            float[] hk = {K[0] - H[0], K[1] - H[1], K[2] - H[2]},
                    kf = {F[0] - K[0], F[1] - K[1], F[2] - K[2]};
            float nx = hk[1] * kf[2] - hk[2] * kf[1],
                    ny = hk[2] * kf[0] - hk[0] * kf[2],
                    nz = hk[0] * kf[1] - hk[1] * kf[0];
            if (nx * nx + ny * ny + nz * nz < 1e-8f) {
                nx = 1;
                ny = 0;
                nz = 0;
            }
            float[] kh = {H[0] - K[0], H[1] - K[1], H[2] - K[2]};
            float cur = angle(kh, kf);
            float want =
                    (float)
                            Math.acos(
                                    Math.max(
                                            -1f,
                                            Math.min(1f, (a * a + b * b - d * d) / (2 * a * b))));
            float delta = cur - want;
            if (Math.abs(delta) > 1e-4f) {
                rotateModelSpace(mid, axisAngle(nx, ny, nz, delta));
                fk();
            }
            pivot(end, F);
            rotateModelSpace(
                    up,
                    rotationTo(
                            new float[] {F[0] - H[0], F[1] - H[1], F[2] - H[2]},
                            new float[] {target[0] - H[0], target[1] - H[1], target[2] - H[2]}));
            fk();

            float[] mp = new float[9], mpt = new float[9];
            rot3(mid, mp);
            transpose(mp, mpt);
            mul(mpt, endBefore, mp);
            setLocalRot(end, mp);
            fk();
        }

        static float dist(float[] a, float[] b) {
            float x = a[0] - b[0], y = a[1] - b[1], z = a[2] - b[2];
            return (float) Math.sqrt(x * x + y * y + z * z);
        }

        static float angle(float[] a, float[] b) {
            return (float)
                    Math.acos(
                            Math.max(
                                    -1f,
                                    Math.min(
                                            1f,
                                            (a[0] * b[0] + a[1] * b[1] + a[2] * b[2])
                                                    / Math.max(1e-6f, len(a) * len(b)))));
        }

        public boolean finite() {
            for (float f : m) if (!Float.isFinite(f)) return false;
            return true;
        }
    }
}
