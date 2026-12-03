package io.github.capsopasme.tuya.gfx;

import static io.github.capsopasme.tuya.gfx.Art.deg;
import static io.github.capsopasme.tuya.gfx.Pen.INK;
import static io.github.capsopasme.tuya.gfx.Pen.clamp;
import static io.github.capsopasme.tuya.gfx.Pen.lerp;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Path;
import android.graphics.RadialGradient;

import io.github.capsopasme.tuya.game.C;
import io.github.capsopasme.tuya.game.Hero;

/**
 * 变身药剂的赤焰飞龙（俯视，头朝上往上冲）：蛇一样摆动的长身子 + 一对大蝙蝠翼 + 金色犄角 + 发光的冰蓝眼睛，
 * 嘴里喷着火舌，额头上嵌着一颗金色的星星（小海星变的）。全部是手绘风矢量，坐标单位和游戏一致，原点在主角脚底。
 */
final class DragonArt {
    static final int N = 16; // 脊椎节数
    static final float SEG = 9.5f;
    static final float NECK_Y = -52;
    /** 走到屏幕边缘时另一侧也要画一份的边距（翅膀很宽） */
    static final float EDGE = 150;
    static final float WING_K = 1.3f; // 翅膀整体放大

    private final Pen p;
    private final float[] sx = new float[N], sy = new float[N];
    private final float[] lx = new float[N], ly = new float[N], rx = new float[N], ry = new float[N];
    private final Path body = new Path();
    private final Path spineA = new Path(), spineB = new Path();

    private RadialGradient aura, headGrad, eyeGlow, mouthGlow, starGlow;
    private LinearGradient membrane, hornGrad, tailGrad;

    // 脊椎各节半径与甩尾曲线系数：只算一次，省去每帧 29 次 Math.pow
    private static final float[] SR = new float[N];
    private static final float[] POW14 = new float[N];
    private static final float[] SR_MID = new float[N - 1];

    static {
        for (int i = 0; i < N; i++) {
            SR[i] = radius(i);
            POW14[i] = (float) Math.pow((double) i / (N - 1), 1.4);
        }
        for (int i = 0; i < N - 1; i++) SR_MID[i] = (SR[i] + SR[i + 1]) * 0.5f;
    }

    // 预构建静态 Path（翅膜/筋络/翼骨/爪子/头骨/双侧犄角/腮刺/眉骨/光痕/额星），Skia 直接复用 GPU 细分缓存
    private static Path wingMemPath, wingVeinPath, wingArmPath, wingFingerPath, wingClawPath, legClawsPath;
    private static Path headSubHorns, headMainHorns, headHornRidges, headFrills, headSkull, headScales, headEyeTrails, headBrows, headStar;

    // 一只右翅膀（翼根在原点，向 +x 张开；左翅膀镜像）：肩 -> 肘 -> 腕，腕上四根指骨撑开翼膜
    private static final float[] EL = {30, -16}, WR = {58, -10};
    private static final float[][] TIPS = {{98, -32}, {110, 2}, {95, 34}, {64, 50}};
    private static final float[][] SCALLOP = {{90, -8}, {88, 16}, {74, 32}, {40, 32}};
    private static final float[] ROOT = {6, 42};

    private static void initPaths() {
        if (headStar != null) return;
        Path m = new Path();
        m.moveTo(0, 0);
        m.lineTo(EL[0], EL[1]);
        m.lineTo(WR[0], WR[1]);
        m.lineTo(TIPS[0][0], TIPS[0][1]);
        for (int i = 1; i < 4; i++) m.quadTo(SCALLOP[i - 1][0], SCALLOP[i - 1][1], TIPS[i][0], TIPS[i][1]);
        m.quadTo(SCALLOP[3][0], SCALLOP[3][1], ROOT[0], ROOT[1]);
        m.close();
        wingMemPath = m;

        Path v = new Path();
        for (int i = 0; i < 4; i++) {
            v.moveTo(lerp(WR[0], TIPS[i][0], 0.3f), lerp(WR[1], TIPS[i][1], 0.3f));
            v.quadTo(lerp(WR[0], SCALLOP[i][0], 0.7f), lerp(WR[1], SCALLOP[i][1], 0.7f) + 6,
                    lerp(ROOT[0], SCALLOP[Math.min(3, i)][0], 0.6f), lerp(ROOT[1], SCALLOP[Math.min(3, i)][1], 0.6f));
        }
        wingVeinPath = v;

        Path ab = new Path();
        ab.moveTo(0, 0);
        ab.lineTo(EL[0], EL[1]);
        ab.lineTo(WR[0], WR[1]);
        wingArmPath = ab;

        Path fb = new Path();
        for (int i = 0; i < 4; i++) {
            fb.moveTo(WR[0], WR[1]);
            fb.lineTo(TIPS[i][0], TIPS[i][1]);
        }
        wingFingerPath = fb;

        Path wc = new Path();
        wc.moveTo(WR[0] - 2, WR[1] - 1);
        wc.quadTo(WR[0] + 2, WR[1] - 10, WR[0] + 8, WR[1] - 14);
        wc.quadTo(WR[0] + 5, WR[1] - 6, WR[0] + 3, WR[1] + 1);
        wc.close();
        wingClawPath = wc;

        Path lc = new Path();
        for (int j = -1; j <= 1; j++) {
            lc.moveTo(j * 2.6f - 1.2f, 10);
            lc.lineTo(j * 2.6f + 1.2f, 10);
            lc.lineTo(j * 3.4f, 15.5f);
            lc.close();
        }
        legClawsPath = lc;

        Path sh = new Path(), mh = new Path(), rg = new Path(), fr = new Path(), tr = new Path(), br = new Path();
        for (int s = -1; s <= 1; s += 2) {
            sh.moveTo(s * 13, -4);
            sh.cubicTo(s * 20, 2, s * 25, 10, s * 25, 20);
            sh.cubicTo(s * 21, 12, s * 16, 6, s * 10, 2);
            sh.close();

            mh.moveTo(s * 4, -15);
            mh.cubicTo(s * 16, -20, s * 33, -3, s * 34, 32);
            mh.cubicTo(s * 26, 10, s * 18, 0, s * 10, -5);
            mh.close();

            rg.moveTo(s * 13, -14);
            rg.quadTo(s * 15, -11, s * 14, -6);
            rg.moveTo(s * 19, -10);
            rg.quadTo(s * 22, -6, s * 19, -1);
            rg.moveTo(s * 24, -4);
            rg.quadTo(s * 27, 1, s * 24, 5);
            rg.moveTo(s * 28, 4);
            rg.quadTo(s * 31, 9, s * 28, 12);

            fr.moveTo(s * 13, -14);
            fr.lineTo(s * 25, -15);
            fr.lineTo(s * 15, -10);
            fr.lineTo(s * 25, -7);
            fr.lineTo(s * 15, -5);
            fr.lineTo(s * 22, 0);
            fr.lineTo(s * 12, -1);
            fr.close();

            float ex = s * 8.2f, ey = -18;
            tr.moveTo(ex + s * 3, ey + 0.5f);
            tr.quadTo(ex + s * 10, ey + 3, ex + s * 16, ey + 9);

            br.moveTo(s * 15.5f, -14);
            br.lineTo(s * 9.5f, -21.5f);
            br.lineTo(s * 2.5f, -25.5f);
            br.lineTo(s * 8, -19.8f);
            br.close();
        }
        headSubHorns = sh;
        headMainHorns = mh;
        headHornRidges = rg;
        headFrills = fr;
        headEyeTrails = tr;
        headBrows = br;

        Path sk = new Path();
        sk.moveTo(0, 7);
        sk.quadTo(-9, 8, -12, 3);
        sk.lineTo(-15, -7);
        sk.quadTo(-15.5f, -13, -11, -18);
        sk.lineTo(-7, -31);
        sk.quadTo(-6, -41, -3, -44.5f);
        sk.quadTo(0, -46.5f, 3, -44.5f);
        sk.quadTo(6, -41, 7, -31);
        sk.lineTo(11, -18);
        sk.quadTo(15.5f, -13, 15, -7);
        sk.lineTo(12, 3);
        sk.quadTo(9, 8, 0, 7);
        sk.close();
        headSkull = sk;

        Path sc = new Path();
        for (int j = 0; j < 4; j++) {
            float yy = -36 + j * 5.5f;
            float w = 2.6f + j * 0.6f;
            sc.moveTo(-w, yy);
            sc.lineTo(0, yy + 2.4f);
            sc.lineTo(w, yy);
        }
        headScales = sc;

        Path stp = new Path();
        Pen.star(stp, 0, -8, 4.6f);
        headStar = stp;
    }

    DragonArt(Pen p) {
        this.p = p;
    }

    void prewarm() {
        initPaths();
    }

    private static float radius(int i) {
        if (i < 3) return lerp(7.5f, 11.5f, i / 3f);
        float u = (i - 3f) / (N - 4f);
        return lerp(11.5f, 2.2f, (float) Math.pow(u, 0.85));
    }

    private static float easeOutBack(float u) {
        float c1 = 1.9f, c3 = c1 + 1;
        float v = u - 1;
        return 1 + c3 * v * v * v + c1 * v * v;
    }

    /** 沿脊椎构造一条平滑闭合丝带路径（替代原本 92 个重叠圆，减少 ~50× 路径顶点与细分耗时） */
    private void buildBodyRibbon() {
        float ux0 = 0, uy0 = 1, uxN = 0, uyN = 1;
        for (int i = 0; i < N; i++) {
            float tx = i == 0 ? sx[1] - sx[0] : i == N - 1 ? sx[N - 1] - sx[N - 2] : sx[i + 1] - sx[i - 1];
            float ty = (i == 0 || i == N - 1) ? SEG : 2 * SEG;
            float inv = 1f / (float) Math.sqrt(tx * tx + ty * ty);
            float ux = tx * inv, uy = ty * inv;
            if (i == 0) {
                ux0 = ux;
                uy0 = uy;
            } else if (i == N - 1) {
                uxN = ux;
                uyN = uy;
            }
            float nx = uy * SR[i], ny = -ux * SR[i];
            rx[i] = sx[i] + nx;
            ry[i] = sy[i] + ny;
            lx[i] = sx[i] - nx;
            ly[i] = sy[i] - ny;
        }
        body.rewind();
        float k0 = SR[0] * (4f / 3f);
        float kN = SR[N - 1] * (4f / 3f);
        body.moveTo(lx[0], ly[0]);
        body.cubicTo(lx[0] - ux0 * k0, ly[0] - uy0 * k0, rx[0] - ux0 * k0, ry[0] - uy0 * k0, rx[0], ry[0]);
        for (int i = 1; i < N - 1; i++) body.quadTo(rx[i], ry[i], (rx[i] + rx[i + 1]) * 0.5f, (ry[i] + ry[i + 1]) * 0.5f);
        body.lineTo(rx[N - 1], ry[N - 1]);
        body.cubicTo(rx[N - 1] + uxN * kN, ry[N - 1] + uyN * kN, lx[N - 1] + uxN * kN, ly[N - 1] + uyN * kN, lx[N - 1], ly[N - 1]);
        for (int i = N - 2; i > 0; i--) body.quadTo(lx[i], ly[i], (lx[i] + lx[i - 1]) * 0.5f, (ly[i] + ly[i - 1]) * 0.5f);
        body.lineTo(lx[0], ly[0]);
        body.close();
    }

    void draw(Hero d, float x, float y) {
        initPaths();
        Canvas c = p.c;
        float t = (float) d.t;
        float st = (float) d.stateT;
        float left = (float) (C.DRAGON_T - d.stateT);
        float bank = clamp((float) d.vx / 450f, -1, 1);
        // 变身：从一团火里“蹦”出来（先放大过头再回弹）
        float k = st < 0.34f ? Math.max(0.05f, easeOutBack(st / 0.34f)) : 1;

        // 脊椎：每一节在上一节下面，左右做行波摆动，越往尾巴摆得越大；左右飞时身子甩向另一边
        float wave = left < 1 ? lerp(4.5f, 7, clamp(left, 0, 1)) : 7;
        for (int i = 0; i < N; i++) {
            sx[i] = (float) Math.sin(t * wave - i * 0.55f) * (1.5f + i * 0.95f) - bank * POW14[i] * 30;
            sy[i] = NECK_Y + i * SEG;
        }

        c.save();
        c.translate(x, y);
        if (k != 1) c.scale(k, k, 0, -30);
        float ga0 = p.ga;

        // 背后的火焰光晕
        if (aura == null)
            aura = Grad.radial(0, 0, 1, new int[]{0x8cff7a2a, 0x40ff3a10, 0x00ff3a10}, new float[]{0, 0.5f, 1});
        float ar = 100 + (float) Math.sin(t * 6) * 6;
        Grad.place(aura, 0, -20, ar, ar);
        p.circleShader(0, -20, ar, aura, 1);

        // 翅膀：扇动时俯视看翼展一伸一缩、翼尖前后扫
        float flapSpeed = left < 1 ? lerp(5, 9.5f, clamp(left, 0, 1)) : 9.5f;
        float ph = t * flapSpeed;
        for (int s = -1; s <= 1; s += 2) wing(s, sx[2] + s * SR[2] * 0.6f, sy[2], ph, t);

        // 四只爪子收在身子下面
        legs(3, 1f);
        legs(9, 0.75f);

        // 身体：一条平滑丝带先描 4.8px 墨边（向外扩 2.4px），再画尾鳍，再填暗红并沿脊椎叠四层高亮条带
        buildBodyRibbon();
        tail(t, true);
        p.stroke(body, INK, 4.8f);
        tail(t, false);
        p.fill(body, 0xff7d0f1d);
        band(1.45f, 0, 0xffbf1f2c);
        band(0.95f, 0, 0xffe8382f);
        band(0.45f, -0.22f, 0xffff7048);
        band(0.16f, -0.32f, 0xccffb48a);

        // 背上的鳞片（V 字）和一排金色背刺（按奇偶合批为 2 条路径，4 次 drawPath 替代 24 次）
        Path sc = p.begin();
        for (int i = 1; i < N - 2; i++) {
            float r = SR[i];
            float cx = sx[i], cy = sy[i] + SEG * 0.5f;
            sc.moveTo(cx - r * 0.7f, cy - r * 0.2f);
            sc.lineTo(cx, cy + r * 0.32f);
            sc.lineTo(cx + r * 0.7f, cy - r * 0.2f);
        }
        p.stroke(sc, 0x8c4a0610, 1.3f);
        spineA.rewind();
        spineB.rewind();
        for (int i = 1; i < N - 3; i++) {
            float r = SR[i] * 0.48f;
            float cx = sx[i], cy = sy[i];
            Path sp = i % 2 == 0 ? spineA : spineB;
            sp.moveTo(cx - r * 0.5f, cy - r * 0.35f);
            sp.lineTo(cx + r * 0.5f, cy - r * 0.35f);
            sp.lineTo(lerp(cx, sx[i + 1], 0.4f), cy + r * 1.3f);
            sp.close();
        }
        p.fillInk(spineA, 0xfff7d27a, 1.2f);
        p.fillInk(spineB, 0xffffe9a8, 1.2f);

        // 头
        float hx = sx[0], hy = sy[0];
        float ang = (float) Math.atan2(sx[0] - sx[1], SEG) + bank * 0.18f;
        c.save();
        c.translate(hx, hy);
        c.rotate(deg(ang));
        c.scale(1.12f, 1.12f);
        head(t);
        c.restore();

        p.ga = ga0;
        c.restore();
    }

    /** 沿脊椎画一条宽度跟着身体粗细走的条带（w = 相对半径的宽度，off = 向左偏移，模拟左上方来的光） */
    private void band(float w, float off, int col) {
        Canvas c = p.c;
        p.stroke.setColor(p.mul(col, 1));
        for (int i = 0; i < N - 1; i++) {
            float r = SR_MID[i];
            p.stroke.setStrokeWidth(Math.max(0.6f, r * w));
            float o = off * r;
            c.drawLine(sx[i] + o, sy[i], sx[i + 1] + o, sy[i + 1], p.stroke);
        }
    }

    private static final float[][] TAIL = {{0, -4}, {9, 4}, {5, 12}, {0, 24}, {-5, 12}, {-9, 4}};

    /** 尾巴尖：一片火焰形状的尾鳍。ink = true 时只描墨边（在身体的墨边之前画），否则填色 */
    private void tail(float t, boolean ink) {
        Canvas c = p.c;
        float x = sx[N - 1], y = sy[N - 1];
        float a = (float) Math.atan2(sx[N - 2] - sx[N - 1], SEG);
        float fl = 1 + 0.12f * (float) Math.sin(t * 23);
        c.save();
        c.translate(x, y);
        c.rotate(deg(a));
        Path lp = p.begin();
        for (int i = 0; i < TAIL.length; i++) {
            float py = TAIL[i][1] * (i == 3 ? fl : 1);
            if (i == 0) lp.moveTo(TAIL[i][0], py);
            else lp.lineTo(TAIL[i][0], py);
        }
        lp.close();
        if (ink) {
            p.stroke(lp, INK, 4.8f);
        } else {
            if (tailGrad == null) tailGrad = Grad.linear(0, -6, 0, 24, new int[]{0xffffe36a, 0xffff8a2a, 0xffd0242e}, null);
            p.fillShader(lp, tailGrad, 1);
            lp = p.begin();
            lp.moveTo(0, 0);
            lp.lineTo(3, 8);
            lp.lineTo(0, 17 * fl);
            lp.lineTo(-3, 8);
            lp.close();
            p.fill(lp, 0xccfff6c8);
        }
        c.restore();
    }

    private void legs(int i, float k) {
        Canvas c = p.c;
        for (int s = -1; s <= 1; s += 2) {
            float x = sx[i] + s * (SR[i] + 2), y = sy[i] + 4;
            c.save();
            c.translate(x, y);
            c.rotate(deg(s * -0.55f));
            c.scale(k, k);
            p.ovalInk(0, 4, 4.2f, 7.5f, 0xffa3192a, 1.6f);
            p.fillInk(legClawsPath, 0xfffff0cc, 1.1f);
            c.restore();
        }
    }

    private void wing(int s, float x, float y, float ph, float t) {
        Canvas c = p.c;
        float cosPh = (float) Math.cos(ph), sinPh = (float) Math.sin(ph);
        float span = 0.74f + 0.26f * cosPh;
        float sweep = 0.2f * sinPh - 0.08f;
        c.save();
        c.translate(x, y);
        c.scale(s * span * WING_K, WING_K * (1 + 0.06f * sinPh));
        c.rotate(deg(sweep));
        if (membrane == null)
            membrane = Grad.linear(0, 0, 110, 0, new int[]{0xf2701020, 0xeec4282a, 0xe6ff6a2a, 0xd9ffb04a}, new float[]{0, 0.35f, 0.75f, 1});
        // 翅膀往下扇（迎着光）的时候亮一点
        p.fillShader(wingMemPath, membrane, 0.88f + 0.12f * cosPh);
        p.stroke(wingMemPath, INK, 2.2f);
        // 翼膜上淡淡的筋络
        p.stroke(wingVeinPath, 0x40ffd27a, 1.2f);
        // 骨头：肩肘腕粗、指骨细
        p.stroke(wingArmPath, INK, 5.2f);
        p.stroke(wingArmPath, 0xff5a0a14, 2.6f);
        p.stroke(wingFingerPath, INK, 3.4f);
        p.stroke(wingFingerPath, 0xff6e0c18, 1.5f);
        // 腕上的爪子
        p.fillInk(wingClawPath, 0xfffff0cc, 1.3f);
        // 翼尖的小火苗
        for (int i = 0; i < 4; i++) {
            float fl = 0.6f + 0.4f * (float) Math.sin(t * 19 + i * 1.9f + s);
            p.circle(TIPS[i][0], TIPS[i][1], 2.2f + 1.6f * fl, Pen.rgba(0xffc23a, 0.85f));
            p.circle(TIPS[i][0], TIPS[i][1], 1.2f + 0.8f * fl, 0xfffff2b0);
        }
        c.restore();
    }

    private void head(float t) {
        Canvas c = p.c;
        // 嘴里的火舌（先画，压在头下面）
        float L = 20 + 7 * (float) Math.sin(t * 37) + 4 * (float) Math.sin(t * 23 + 1);
        if (mouthGlow == null) mouthGlow = Grad.radial(0, 0, 1, new int[]{0xccffb04a, 0x00ff6a2a}, null);
        Grad.place(mouthGlow, 0, -50, 26, 26);
        p.circleShader(0, -50, 26, mouthGlow, 1);
        flame(-43, L, 5.5f, 0.55f, 0xf2ff5a1e);
        flame(-43, L * 0.8f, 3.6f, 0.45f, 0xffffc23a);
        flame(-43, L * 0.5f, 1.7f, 0.3f, 0xfffff8e0);

        // 胡须：从鼻子两边往后飘，像中国龙
        for (int s = -1; s <= 1; s += 2) {
            Path w = p.begin();
            w.moveTo(s * 6, -36);
            for (int j = 1; j <= 10; j++) {
                float q = j / 10f;
                float wx = s * (7 + q * 20 + (float) Math.sin(t * 6 - q * 4 + s) * 5 * q);
                float wy = -36 + q * 50;
                w.lineTo(wx, wy);
            }
            p.stroke(w, INK, 2.6f);
            p.stroke(w, 0xffffd36a, 1.3f);
        }

        // 犄角与腮刺：双侧合并为预构建静态路径，一次提交双侧
        if (hornGrad == null) hornGrad = Grad.linear(0, -14, 0, 30, 0xfffff6dc, 0xffc98a2a);
        p.fillInk(headSubHorns, 0xffe6c27a, 1.4f);
        p.fillShader(headMainHorns, hornGrad, 1);
        p.stroke(headMainHorns, INK, 1.7f);
        p.stroke(headHornRidges, 0x99825020, 1.1f);
        p.fillInk(headFrills, 0xff9a1626, 1.3f);

        // 头骨：棱角分明的长吻
        if (headGrad == null)
            headGrad = Grad.conical(-3, -22, 2, 0, -16, 28, new int[]{0xffff7a50, 0xffd8262f, 0xff7a0e1c}, new float[]{0, 0.5f, 1});
        p.fillShader(headSkull, headGrad, 1);
        p.stroke(headSkull, INK, 2.4f);
        // 鼻梁高光和鳞
        p.line(0, -40, 0, -14, 0x55ffc8a0, 2.6f);
        p.stroke(headScales, 0x8c4a0610, 1.1f);
        // 鼻孔冒火星
        for (int s = -1; s <= 1; s += 2) {
            p.ovalFill(s * 2.8f, -39.5f, 1.2f, 1.9f, 0xff2a0408);
            p.circle(s * 2.8f, -40, 0.9f, Pen.rgba(0xffb04a, 0.6f + 0.4f * (float) Math.sin(t * 30 + s)));
        }

        // 发光的冰蓝竖瞳，往外拖出光痕
        if (eyeGlow == null) eyeGlow = Grad.radial(0, 0, 1, new int[]{0xcc9ef8ff, 0x007df0ff}, null);
        float pulse = 0.8f + 0.2f * (float) Math.sin(t * 9);
        for (int s = -1; s <= 1; s += 2) {
            float ex = s * 8.2f, ey = -18;
            Grad.place(eyeGlow, ex, ey, 12, 12);
            p.circleShader(ex, ey, 12, eyeGlow, pulse);
        }
        p.stroke(headEyeTrails, Pen.rgba(0x9ef8ff, 0.55f * pulse), 2.4f);
        p.stroke(headEyeTrails, Pen.rgba(0xffffff, 0.5f * pulse), 0.9f);
        for (int s = -1; s <= 1; s += 2) {
            c.save();
            c.translate(s * 8.2f, -18);
            c.rotate(deg(s * -0.42f));
            p.ovalFill(0, 0, 5.6f, 2.3f, INK);
            p.ovalFill(0, 0, 4.7f, 1.45f, 0xffd8fbff);
            p.ovalFill(0, 0, 0.65f, 1.35f, 0xff06323e);
            c.restore();
        }
        // 压低的眉骨：一块暗红的骨板盖住眼睛上沿
        p.fillInk(headBrows, 0xff5a0a14, 1.2f);
        // 额头上的金色星星：小海星的印记
        if (starGlow == null) starGlow = Grad.radial(0, 0, 1, new int[]{0xccfff0a0, 0x00ffd04a}, null);
        Grad.place(starGlow, 0, -8, 9, 9);
        p.circleShader(0, -8, 9, starGlow, 0.7f + 0.3f * (float) Math.sin(t * 5));
        p.fillInk(headStar, 0xffffd93b, 1.2f);
    }

    /** 一条往上喷的火舌：底边中心在 (0, y0)，长 L，底宽 2w */
    private void flame(float y0, float L, float w, float bulge, int col) {
        Path f = p.begin();
        f.moveTo(-w, y0);
        f.quadTo(-w * 1.45f, y0 - L * bulge, 0, y0 - L);
        f.quadTo(w * 1.45f, y0 - L * bulge, w, y0);
        f.close();
        p.fill(f, col);
    }
}
