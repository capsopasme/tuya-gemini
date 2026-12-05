package io.github.capsopasme.tuya.gfx;

import android.graphics.Path;

/**
 * 闪电：两点之间的锯齿折线（中段抖得最厉害、两端钉住），外加一根小分叉。
 * 形状由种子 + 量化时间（每秒换 36 次）的哈希决定，不用随机数、不分配对象；三遍描边：血色外光 → 红 → 白芯。
 */
final class Bolt {
    private Bolt() {}

    private static final int MAXN = 14;
    private static final float[] PX = new float[MAXN + 1], PY = new float[MAXN + 1];
    private static final Path PATH = new Path();

    /** 0..1 的哈希噪声 */
    static float hash(float a, float b) {
        // 先把参数折回一个小范围：动画时间一直在涨，直接取 sin 会丢精度
        float s = (float) Math.sin((a * 12.9898f + b * 78.233f) % 6283.1853f) * 43758.547f;
        return s - (float) Math.floor(s);
    }

    /**
     * (x0, y0) → (x1, y1)。w = 粗细，al = 透明度，seed = 形状种子，clock = 动画时间（秒），
     * glow / mid / core = 三层颜色（0xRRGGBB）
     */
    static void draw(Pen p, float x0, float y0, float x1, float y1, float w, float al, float seed, float clock,
                     int glow, int mid, int core) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 2 || al <= 0.01f) return;
        int n = Math.max(3, Math.min(MAXN, (int) (len / 16)));
        float nx = -dy / len, ny = dx / len;
        float q = (float) Math.floor(clock * 36);
        float amp = Math.min(26, len * 0.13f);
        Path path = PATH;
        path.rewind();
        for (int i = 0; i <= n; i++) {
            float u = (float) i / n;
            float off = 0;
            if (i > 0 && i < n) {
                float env = (float) Math.sin(u * Math.PI);
                off = (hash(seed + i, q) - 0.5f) * 2 * amp * (0.35f + 0.65f * env);
            }
            float px = x0 + dx * u + nx * off, py = y0 + dy * u + ny * off;
            PX[i] = px;
            PY[i] = py;
            if (i == 0) path.moveTo(px, py);
            else path.lineTo(px, py);
        }
        // 分叉：从中段某个折点斜着劈出去一小截
        if (n >= 4) {
            int k = 1 + (int) (hash(seed, 7.1f) * (n - 2));
            float side = hash(seed + 3, q) < 0.5f ? -1 : 1;
            float bl = len * (0.18f + 0.14f * hash(seed + 5, q));
            float bx = PX[k], by = PY[k];
            path.moveTo(bx, by);
            float ux = dx / len, uy = dy / len;
            for (int j = 1; j <= 3; j++) {
                float t = j / 3f;
                float jit = (hash(seed + 11 + j, q) - 0.5f) * bl * 0.35f;
                path.lineTo(bx + (ux * 0.6f + nx * side * 0.8f) * bl * t + nx * jit, by + (uy * 0.6f + ny * side * 0.8f) * bl * t + ny * jit);
            }
        }
        p.stroke(path, Pen.rgba(glow, 0.32f * al), w * 4.2f);
        p.stroke(path, Pen.rgba(mid, 0.9f * al), w * 1.6f);
        p.stroke(path, Pen.rgba(core, al), w * 0.6f);
    }

    /** 血铠配色 */
    static final int GLOW = 0x9a0c20, MID = 0xd02a44, CORE = 0xffe8ec;

    static void blood(Pen p, float x0, float y0, float x1, float y1, float w, float al, float seed, float clock) {
        draw(p, x0, y0, x1, y1, w, al, seed, clock, GLOW, MID, CORE);
    }

    // ---------- 水墨雷电 ----------
    // 墨色的闪电剪影：粗细随笔锋起伏、边缘毛糙的一笔“泼墨”，外面洇开一圈淡墨，里面一条细细的白热芯；
    // 沿途溅出墨点和飞白，落点炸开一朵墨花（泼溅的射线 + 一圈圈散开的墨环）。形状只由种子决定（不随时间乱跳），
    // 亮一下之后像墨干了一样慢慢淡去，白芯先灭。
    private static final int NI = 13;
    private static final float[] TX = new float[NI + 1], TY = new float[NI + 1];
    private static final float[] BXS = new float[8], BYS = new float[8];
    private static final Path INKP = new Path(), WASH = new Path();
    private static final int INK_BLACK = 0x14040a;

    /** 沿折线 (xs, ys)[0..n] 画一笔锥形的墨：w0 起笔、w1 收笔，两侧边缘各自毛糙 */
    private static void brush(Pen p, float[] xs, float[] ys, int n, float w0, float w1, float seed, int argb) {
        Path path = INKP;
        path.rewind();
        for (int side = 0; side < 2; side++) {
            for (int j = 0; j <= n; j++) {
                int i = side == 0 ? j : n - j;
                int a = Math.max(0, i - 1), b = Math.min(n, i + 1);
                float dx = xs[b] - xs[a], dy = ys[b] - ys[a];
                float l = (float) Math.sqrt(dx * dx + dy * dy);
                if (l < 0.001f) l = 1;
                float nx = -dy / l, ny = dx / l;
                float t = (float) i / n;
                float wi = (w0 + (w1 - w0) * (float) Math.pow(t, 1.35f)) * (0.82f + 0.36f * hash(seed + i * 3.1f, 2.2f));
                float k = (0.8f + 0.4f * hash(seed + i * 1.7f, side == 0 ? 1.1f : 9.9f)) * wi * (side == 0 ? 0.5f : -0.5f);
                float px = xs[i] + nx * k, py = ys[i] + ny * k;
                if (side == 0 && j == 0) path.moveTo(px, py);
                else path.lineTo(px, py);
            }
        }
        path.close();
        p.fill(path, argb);
    }

    private static void polyline(Path path, float[] xs, float[] ys, int n) {
        path.rewind();
        path.moveTo(xs[0], ys[0]);
        for (int i = 1; i <= n; i++) path.lineTo(xs[i], ys[i]);
    }

    /**
     * (x0, y0) → (x1, y1)：w = 主干最粗的地方，age = 劈下来之后过了多少秒，seed = 形状种子。
     * 约 0.78 秒的一生：0 ~ 0.1 秒墨色最浓、白芯噼啪闪；之后墨色渐渐干掉。
     */
    static void ink(Pen p, float x0, float y0, float x1, float y1, float w, float age, float seed) {
        float vis = age < 0.1f ? 1 : (float) Math.pow(Math.max(0, 1 - (age - 0.1f) / 0.68f), 1.4f);
        if (vis <= 0.01f) return;
        float core = age < 0.3f ? 0.55f + 0.45f * hash(seed, (float) Math.floor(age * 45)) : Math.max(0, 1 - (age - 0.3f) / 0.2f);
        float dx = x1 - x0, dy = y1 - y0;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 20) return;
        float ux = dx / len, uy = dy / len, nx = -uy, ny = ux;
        // 主干：大幅度的折线，起笔处粗、落点处收成一根针
        float amp = Math.min(60, len * 0.2f);
        for (int i = 0; i <= NI; i++) {
            float t = (float) i / NI;
            float env = (float) Math.pow(Math.sin(Math.PI * t), 0.7f);
            float off = i == 0 || i == NI ? 0 : (hash(seed + i, 0.37f) - 0.5f) * 2 * amp * (0.25f + 0.75f * env)
                    + (float) Math.sin(t * 4.2f + seed) * len * 0.035f * env;
            TX[i] = x0 + dx * t + nx * off;
            TY[i] = y0 + dy * t + ny * off;
        }
        // 洇开的淡墨
        polyline(WASH, TX, TY, NI);
        p.stroke(WASH, Pen.rgba(0x5a0a18, 0.08f * vis), w * 6);
        p.stroke(WASH, Pen.rgba(0x2a0610, 0.14f * vis), w * 3);
        brush(p, TX, TY, NI, w * 1.7f, w * 0.14f, seed, Pen.rgba(INK_BLACK, 0.97f * vis));
        // 分叉：从主干的三处斜着劈出去，更细，同样一笔墨
        for (int b = 0; b < 3; b++) {
            int k = (int) (NI * (0.2f + 0.24f * b));
            float side = (b + (int) seed) % 2 == 0 ? -1 : 1;
            float ang = side * (0.45f + 0.5f * hash(seed + b, 3.3f));
            float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
            float bdx = ux * ca - uy * sa, bdy = ux * sa + uy * ca;
            float bl = len * (0.2f + 0.16f * hash(seed + b * 2, 5.5f));
            float bnx = -bdy, bny = bdx;
            for (int j = 0; j <= 6; j++) {
                float t = j / 6f;
                float off = j == 0 ? 0 : (hash(seed + 20 + b * 7 + j, 1.9f) - 0.5f) * bl * 0.34f;
                BXS[j] = TX[k] + bdx * bl * t + bnx * off;
                BYS[j] = TY[k] + bdy * bl * t + bny * off;
            }
            brush(p, BXS, BYS, 6, w * 0.8f, w * 0.06f, seed + b * 13, Pen.rgba(INK_BLACK, 0.93f * vis));
            if (core > 0.02f) {
                polyline(WASH, BXS, BYS, 6);
                p.stroke(WASH, Pen.rgba(0xfff4f6, 0.85f * core * vis), w * 0.12f);
            }
        }
        // 白热的芯：一条细线从头贯到尾，带一层血红的边
        if (core > 0.02f) {
            polyline(WASH, TX, TY, NI);
            p.stroke(WASH, Pen.rgba(0xff3a55, 0.55f * core * vis), w * 0.5f);
            p.stroke(WASH, Pen.rgba(0xfff4f6, core * vis), w * 0.2f);
        }
        // 飞白 / 泼溅：沿着主干甩出去的墨点和墨线
        for (int j = 0; j < 16; j++) {
            float t = 0.04f + 0.92f * hash(seed + j, 7.7f);
            int i = Math.min(NI - 1, (int) (t * NI));
            float f = t * NI - i;
            float px = TX[i] + (TX[i + 1] - TX[i]) * f, py = TY[i] + (TY[i + 1] - TY[i]) * f;
            float sd = hash(seed + j, 8.8f) < 0.5f ? -1 : 1;
            float dist = w * (1.1f + 3.2f * hash(seed + j, 6.6f));
            float qx = px + nx * sd * dist, qy = py + ny * sd * dist;
            float r = 0.7f + 2.6f * hash(seed + j, 4.4f) * (1 - t * 0.5f);
            p.circle(qx, qy, r, Pen.rgba(INK_BLACK, 0.85f * vis));
            if (j % 4 == 0) p.line(px + nx * sd * w * 0.5f, py + ny * sd * w * 0.5f, qx, qy, Pen.rgba(INK_BLACK, 0.8f * vis), Math.max(1, r * 0.8f));
        }
        // 落点：墨花
        float e = Math.min(1, age / 0.16f);
        e = 1 - (1 - e) * (1 - e);
        float R = 7 + 15 * e;
        blotGlow(p, x1, y1, R * 1.9f, 0.7f * vis);
        Path blot = INKP;
        blot.rewind();
        for (int j = 0; j < 12; j++) {
            float a = j * 6.2831853f / 12;
            float r = R * (0.55f + 0.75f * hash(seed + j, 2.7f));
            float px = x1 + (float) Math.cos(a) * r, py = y1 + (float) Math.sin(a) * r * 0.78f;
            if (j == 0) blot.moveTo(px, py);
            else blot.lineTo(px, py);
        }
        blot.close();
        p.fill(blot, Pen.rgba(INK_BLACK, 0.95f * vis));
        for (int j = 0; j < 9; j++) {
            float a = j * 6.2831853f / 9 + hash(seed + j, 1.3f) * 0.5f;
            float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
            float l = (14 + 40 * hash(seed + j, 3.1f)) * e;
            float r0 = R * 0.6f;
            p.line(x1 + ca * r0, y1 + sa * r0 * 0.8f, x1 + ca * (r0 + l), y1 + sa * (r0 + l) * 0.8f, Pen.rgba(INK_BLACK, 0.92f * vis), 2.6f * (1 - e * 0.4f));
            p.circle(x1 + ca * (r0 + l * 1.18f), y1 + sa * (r0 + l * 1.18f) * 0.8f, 1.4f + 2.2f * hash(seed + j, 9.1f), Pen.rgba(INK_BLACK, 0.9f * vis));
        }
        // 一圈圈散开的墨环（暗红 + 墨黑）
        float rr = 14 + 130 * (float) Math.sqrt(Math.min(1, age / 0.5f));
        float ra = Math.max(0, 1 - age / 0.5f);
        if (ra > 0.01f) {
            p.ovalStroke(x1, y1 + 3, rr, rr * 0.32f, Pen.rgba(INK_BLACK, 0.8f * ra), 4 * ra + 0.6f);
            p.ovalStroke(x1, y1 + 3, rr * 0.72f, rr * 0.72f * 0.32f, Pen.rgba(0xb01c30, 0.7f * ra), 2.2f * ra + 0.4f);
        }
    }

    private static android.graphics.RadialGradient blotG;

    /** 落点的一大团淡墨晕（缓存的径向渐变） */
    private static void blotGlow(Pen p, float x, float y, float r, float alpha) {
        if (blotG == null) blotG = Grad.radial(0, 0, 1, new int[]{0xdd14040a, 0x8814040a, 0x00440a14}, new float[]{0, 0.5f, 1});
        Grad.place(blotG, x, y, r, r);
        p.circleShader(x, y, r, blotG, alpha);
    }
}
