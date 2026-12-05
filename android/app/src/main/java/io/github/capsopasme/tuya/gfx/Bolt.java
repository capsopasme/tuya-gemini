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
}
