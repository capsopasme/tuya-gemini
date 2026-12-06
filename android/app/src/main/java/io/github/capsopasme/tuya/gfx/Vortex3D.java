package io.github.capsopasme.tuya.gfx;

import static io.github.capsopasme.tuya.gfx.Art.TAU;
import static io.github.capsopasme.tuya.gfx.Pen.clamp;
import static io.github.capsopasme.tuya.gfx.Pen.lerp;

import android.graphics.Path;
import android.graphics.RadialGradient;

import io.github.capsopasme.tuya.game.Fx;

/**
 * 入魔的 3D 魔气漩涡：一只上宽下窄的“龙卷漏斗”，由许多层斜着看的圆环（椭圆）一层层叠起来，
 * 每层是三块碎铠似的弧板，相邻两层反向旋转；一条螺旋的魔气沿着漏斗盘旋而上；脚下一汪暗红的深潭；
 * 另有一群铠片绕着漏斗公转。圆环的“后半圈”画在小海星身后（暗、细、淡），“前半圈”画在小海星身前（亮、粗），
 * 这样人就是被裹在漏斗里面——层次是靠前后遮挡和近大远小撑出来的，不再是一圈平面的线。
 * 漏斗先从身上长出来，越转越快，临近墨爆时整个收拢、被吸进心口。
 * 性能：整个效果每个半场只有约 10 次 drawPath（所有环 / 弧板 / 铠片各合并成一条路径），路径与画笔全部复用，不分配对象。
 */
final class Vortex3D {
    private Vortex3D() {}

    private static final Path PLATES = new Path(), TRACKS = new Path(), HELIX = new Path(), SHARDS = new Path(), WALL = new Path();
    private static RadialGradient pool;
    private static final int MAXR = 12;
    private static final float[] RING_Y = new float[MAXR], RING_R = new float[MAXR];

    /** 0..1 缓出 */
    private static float easeOut(float u) {
        u = clamp(u, 0, 1);
        return 1 - (1 - u) * (1 - u) * (1 - u);
    }

    private static float smooth(float u) {
        u = clamp(u, 0, 1);
        return u * u * (3 - 2 * u);
    }

    /** 沿椭圆 (cx, cy, rx, ry) 从 a0 起走 span 弧度，只把落在指定半圈（front = 下半圈，朝向镜头；否则上半圈）的部分接进路径 */
    private static void arc(Path path, float cx, float cy, float rx, float ry, float a0, float span, boolean front) {
        int m = Math.max(2, (int) Math.ceil(Math.abs(span) / 0.17f));
        boolean down = false;
        for (int j = 0; j <= m; j++) {
            float a = a0 + span * j / m;
            float s = (float) Math.sin(a);
            boolean in = front ? s >= 0 : s < 0;
            if (in) {
                float px = cx + (float) Math.cos(a) * rx, py = cy + s * ry;
                if (!down) path.moveTo(px, py);
                else path.lineTo(px, py);
                down = true;
            } else down = false;
        }
    }

    /**
     * f：x, y = 小海星身体中心，R = 漏斗口（最宽一圈）半径，h = 漏斗高，n = 环数，flat = 椭圆扁度（俯视角），
     * life / max = 生命，a0 = 起始相位，spin = 旋转速度（弧度 / 秒）。front = 只画前半圈（小海星身前）还是后半圈（身后）。
     */
    static void draw(Pen p, Fx f, boolean front, float clock) {
        float al = clamp((float) (f.life / f.max), 0, 1);
        float u = 1 - al;
        int n = Math.max(3, Math.min(MAXR, f.n));
        float cx = (float) f.x, cy = (float) f.y;
        float flat = (float) f.flat, H = (float) f.h, R = (float) f.R;
        // 包络：先从身上长出来（前 28%），临近墨爆（最后 22%）整个收拢；转速越来越快
        float grow = easeOut(u / 0.28f);
        float collapse = smooth((u - 0.78f) / 0.22f);
        float s = grow * (1 - 0.88f * collapse);
        float fade = Math.min(1, u * 7) * (1 - 0.7f * collapse * collapse);
        float t = u * (float) f.max;
        float rot = (float) f.a0 + (float) f.spin * t * (1 + 1.6f * u);
        if (fade <= 0.01f || s <= 0.02f) return;
        float yb = cy + H * 0.46f, yt = cy - H * 0.54f;
        for (int i = 0; i < n; i++) {
            float q = (float) i / (n - 1);
            RING_Y[i] = lerp(yb, yt, q);
            RING_R[i] = R * s * (0.26f + 0.74f * (float) Math.pow(q, 0.85f));
        }
        float dep = front ? 1 : 0.6f; // 近大远小：前半圈粗亮，后半圈细暗
        int cEdge = front ? 0xffff5a74 : 0xff8a1424, cMid = front ? 0xffd02a44 : 0xff5a0a18;

        if (!front) {
            // 脚下的一汪深潭（暗红的径向渐变 + 一圈亮边）
            if (pool == null) pool = Grad.radial(0, 0, 1, new int[]{0xf0140206, 0xd0480a16, 0x80a01a30, 0x00a01a30}, new float[]{0, 0.5f, 0.8f, 1});
            float pr = RING_R[0] * 2.1f + 8, py = RING_Y[0] + 4;
            Grad.placeEllipse(pool, cx, py, pr, pr * flat);
            p.ga = fade;
            p.ovalShader(cx, py, pr, pr * flat, pool, 1);
            p.ovalStroke(cx, py, pr * 0.78f, pr * 0.78f * flat, Pen.rgba(0xff4a62, 0.55f * fade), 1.4f);
            // 漏斗后壁：沿各环左右两端连成的轮廓，压一层暗红的雾，人就像站在漏斗里
            Path w = WALL;
            w.rewind();
            w.moveTo(cx - RING_R[0], RING_Y[0]);
            for (int i = 1; i < n; i++) w.lineTo(cx - RING_R[i], RING_Y[i]);
            // 口沿的上半圈（漏斗口是个椭圆，不是一刀切平）
            float rT = RING_R[n - 1];
            for (int j = 1; j <= 12; j++) {
                float a = (float) Math.PI * (1 + j / 12f);
                w.lineTo(cx + (float) Math.cos(a) * rT, RING_Y[n - 1] + (float) Math.sin(a) * rT * flat);
            }
            for (int i = n - 2; i >= 0; i--) w.lineTo(cx + RING_R[i], RING_Y[i]);
            // 底边的下半圈
            for (int j = 1; j <= 12; j++) {
                float a = (float) Math.PI * (j / 12f);
                w.lineTo(cx + (float) Math.cos(a) * RING_R[0], RING_Y[0] + (float) Math.sin(a) * RING_R[0] * flat);
            }
            w.close();
            p.fill(w, Pen.rgba(0x2a0610, 0.46f * fade));
        }

        // 各环的轨道线 + 三块弧板（相邻环反向转、速度不同）
        Path tr = TRACKS, pl = PLATES;
        tr.rewind();
        pl.rewind();
        for (int i = 0; i < n; i++) {
            float rx = RING_R[i], ry = rx * flat;
            arc(tr, cx, RING_Y[i], rx, ry, 0, TAU, front);
            float dir = (i & 1) == 0 ? 1 : -1;
            float base = rot * dir * (0.8f + 0.12f * i) + i * 1.3f;
            for (int k = 0; k < 3; k++) arc(pl, cx, RING_Y[i], rx, ry, base + k * TAU / 3, 0.68f - 0.03f * i, front);
        }
        p.ga = 1;
        p.stroke(tr, Pen.rgba(0xc02a44, (front ? 0.4f : 0.22f) * fade), 0.9f);
        p.stroke(pl, Pen.rgba(0x16020a, 0.95f * fade), 9f * dep);
        p.stroke(pl, Pen.rgba(cMid, fade), 5.4f * dep);
        p.stroke(pl, Pen.rgba(cEdge, fade), 1.9f * dep);
        if (front) p.stroke(pl, Pen.rgba(0xffd0d8, 0.75f * fade), 0.7f);

        // 螺旋的魔气：从漏斗底一路盘旋到口沿，三条，半径随高度变大——有高度、有前后，是真的“漩涡”
        Path hx = HELIX;
        hx.rewind();
        for (int w = 0; w < 3; w++) {
            boolean down = false;
            for (int j = 0; j <= 26; j++) {
                float q = j / 26f;
                float a = rot * 1.25f + w * TAU / 3 + q * 7.2f;
                float r = R * s * (0.26f + 0.74f * (float) Math.pow(q, 0.85f)) * 1.04f;
                float sn = (float) Math.sin(a);
                boolean in = front ? sn >= 0 : sn < 0;
                if (in) {
                    float px = cx + (float) Math.cos(a) * r, py = lerp(yb, yt, q) + sn * r * flat;
                    if (!down) hx.moveTo(px, py);
                    else hx.lineTo(px, py);
                    down = true;
                } else down = false;
            }
        }
        p.stroke(hx, Pen.rgba(0x16020a, 0.8f * fade), 6.2f * dep);
        p.stroke(hx, Pen.rgba(front ? 0xe0405a : 0x8a1424, 0.95f * fade), 2.6f * dep);
        if (front) p.stroke(hx, Pen.rgba(0xffb0bc, 0.7f * fade), 0.8f);

        // 绕着漏斗公转的铠片：近大远小，后面的暗、前面的亮
        Path sh = SHARDS;
        sh.rewind();
        for (int k = 0; k < 14; k++) {
            float q = (k * 0.37f + 0.1f) % 1;
            float a = rot * (1.6f + (k % 3) * 0.3f) * ((k & 1) == 0 ? 1 : -1) + k * 2.399f;
            float r = R * s * (0.26f + 0.74f * (float) Math.pow(q, 0.85f)) * 1.18f;
            float sn = (float) Math.sin(a);
            if ((sn >= 0) != front) continue;
            float px = cx + (float) Math.cos(a) * r, py = lerp(yb, yt, q) + sn * r * flat;
            float z = 0.75f + 0.5f * (front ? sn : -sn); // 离镜头越近越大
            float sz = (2.4f + (k % 3)) * z * Math.max(0.35f, s);
            float rr = a * 2.1f;
            float ca = (float) Math.cos(rr), sa = (float) Math.sin(rr);
            sh.moveTo(px + ca * sz * 1.7f, py + sa * sz * 1.7f);
            sh.lineTo(px - sa * sz * 0.8f, py + ca * sz * 0.8f);
            sh.lineTo(px - ca * sz * 1.2f, py - sa * sz * 1.2f);
            sh.lineTo(px + sa * sz * 0.8f, py - ca * sz * 0.8f);
            sh.close();
        }
        p.fill(sh, Pen.rgba(front ? 0xff3a52 : 0x7a1020, fade));
        p.stroke(sh, Pen.rgba(0x16020a, fade), 1.1f);
    }
}
