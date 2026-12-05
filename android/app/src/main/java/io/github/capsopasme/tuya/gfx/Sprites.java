package io.github.capsopasme.tuya.gfx;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;

import io.github.capsopasme.tuya.game.C;
import io.github.capsopasme.tuya.game.Entities;
import io.github.capsopasme.tuya.game.Entities.Item;

/**
 * 贴图缓存：不会变形的东西（平台、静止的道具、背景方格）在屏幕尺寸确定后按像素密度画进位图，
 * 再转成 GPU 常驻的硬件位图；之后每帧只是贴一个带纹理的矩形，不再细分圆角、描边和渐变。
 */
final class Sprites {
    private static final class Sp {
        Bitmap b;
        float x0, y0, w, h;
        int bw, bh;
    }

    // 粒子形状：一份白色填色贴图（画的时候用颜色滤镜上色）+ 一份墨线贴图
    static final int SH_STAR = 0, SH_HEART = 1, SH_LEAF = 2, SH_SHARD = 3;
    /** 做贴图时的参考尺寸（Scene 里粒子的 sz 除以它就是缩放倍数） */
    static final float SH_R = 6;
    private final Sp[] shFill = new Sp[4], shInk = new Sp[4];
    private final Matrix sm = new Matrix();
    final Paint tint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    // 按颜色缓存的上色滤镜（粒子颜色都来自几张固定的色表，几十种以内）
    private final int[] tintKey = new int[64];
    private final android.graphics.ColorFilter[] tintVal = new android.graphics.ColorFilter[64];
    private int tintN;

    private android.graphics.ColorFilter tintFor(int rgb) {
        rgb |= 0xff000000;
        for (int i = 0; i < tintN; i++) if (tintKey[i] == rgb) return tintVal[i];
        android.graphics.ColorFilter f = new android.graphics.PorterDuffColorFilter(rgb, android.graphics.PorterDuff.Mode.SRC_IN);
        if (tintN < tintKey.length) {
            tintKey[tintN] = rgb;
            tintVal[tintN++] = f;
        }
        return f;
    }

    // HUD 图标与预烘焙文字（等宽数字彻底消除分数跳动引发的生命图标闪烁，同时省掉每帧文字排版）
    private Sp hudHeart, hudLuck, hudDoom, hudChill, bullet, puffSp, featherW, featherD;
    private final Sp[] scoreDig = new Sp[10];
    private final Sp[] livesTxt = new Sp[C.MAX_LIVES + 1];
    float digitAdv, livesTextW, chillW;
    static final float FEATH_R = 6, PUFF_R = 8;

    private final Sp[] plat = new Sp[4];
    private final Sp[] items = new Sp[4];
    private final Pen pen = new Pen();
    private final RectF dst = new RectF();
    private float k; // 每个单位多少像素

    // 背景方格
    Bitmap gridTile;
    BitmapShader gridShader;
    final Paint gridPaint = new Paint();
    final Matrix gridM = new Matrix();
    int gridN;

    void rebuild(float k) {
        if (Math.abs(k - this.k) < 1e-4f && plat[0] != null) return;
        this.k = k;
        for (int t = 0; t < 4; t++) {
            final int type = t;
            plat[t] = make(-2, -2, (float) C.PLAT_W + 4, (float) C.PLAT_H + 4, () -> Art.platShape(pen, type, (float) C.PLAT_W, (float) C.PLAT_H));
        }
        for (int t = 0; t < 4; t++) {
            final Item it = new Item(t, 0);
            float[] box = Art.ITEM_BOX[t];
            items[t] = make(box[0], box[1], box[2], box[3], () -> Art.item(pen, it, 0, 0, 0));
        }
        for (int t = 0; t < 4; t++) {
            final int kind = t;
            float m = SH_R * 2.6f;
            shFill[t] = makeMip(-m, -m, 2 * m, 2 * m, () -> shapePath(kind, true));
            shInk[t] = makeMip(-m, -m, 2 * m, 2 * m, () -> shapePath(kind, false));
        }
        hudHeart = make(-10, -11, 20, 21, () -> Art.lifeIcon(pen, 0, 0, 7.5f));
        hudLuck = make(-15, -20, 30, 34, () -> Art.luckFruit(pen, 9));
        hudDoom = make(-15, -21, 30, 30, () -> Art.doomShroom(pen, 0));
        bullet = make(-7, -7, 14, 14, () -> pen.circleInk(0, 0, 4.6f, 0xfffffdf0, 1.7f));
        // 等宽分数字体贴图（0..9 取最大字宽统一排版，分数怎么涨宽度都绝不抖动）
        float maxDw = 0;
        for (int d = 0; d < 10; d++) maxDw = Math.max(maxDw, pen.measure(Integer.toString(d), 24, Pen.BOLD));
        digitAdv = (float) Math.ceil(maxDw * 2f) * 0.5f;
        for (int d = 0; d < 10; d++) {
            final String ds = Integer.toString(d);
            scoreDig[d] = make(-1, -15, digitAdv + 2, 30, () -> pen.text(ds, digitAdv * 0.5f, 0, 24, 0xff3d3d34, Paint.Align.CENTER, Pen.BOLD));
        }
        // 生命数字“× 1”..“× 9”统一宽度贴图
        float maxLw = 0;
        for (int n = 1; n <= C.MAX_LIVES; n++) maxLw = Math.max(maxLw, pen.measure("× " + n, 16, Pen.BOLD));
        livesTextW = (float) Math.ceil(maxLw);
        for (int n = 1; n <= C.MAX_LIVES; n++) {
            final String ls = "× " + n;
            livesTxt[n] = make(-1, -11, livesTextW + 3, 22, () -> pen.text(ls, 0, 0, 16, 0xffd8385e, Paint.Align.LEFT, Pen.BOLD));
        }
        // “畅快”顶栏标签贴图
        chillW = pen.measure("畅快", 13, Pen.BOLD) + 12;
        hudChill = make(-2, -12, chillW + 4, 24, () -> {
            pen.rr(0, -10, chillW, 20, 10, 0xe6ffc446);
            pen.rrStroke(0, -10, chillW, 20, 10, 0xcc965f14, 1.4f);
            pen.text("畅快", chillW / 2, 1, 13, 0xff6a3f0c, Paint.Align.CENTER, Pen.BOLD);
        });
        // 粒子贴图：尘土泡、白/暗羽毛（mipmap，避免大爆发时逐个 save/rotate/oval/stroke）
        float pm = PUFF_R + 3;
        puffSp = makeMip(-pm, -pm, 2 * pm, 2 * pm, () -> {
            pen.circle(0, 0, PUFF_R, 0xfffffdf3);
            pen.circleStroke(0, 0, PUFF_R, 0x8c5f6e64, 1.3f);
        });
        float fw = FEATH_R * 2.8f, fh = FEATH_R * 1.4f;
        featherW = makeMip(-fw, -fh, 2 * fw, 2 * fh, () -> {
            pen.ovalInk(0, 0, FEATH_R * 1.9f, FEATH_R * 0.75f, 0xfffffdf2, 1.2f);
            pen.line(-FEATH_R * 2.4f, 0, FEATH_R * 1.5f, 0, 0xe6c8a03c, 1);
        });
        featherD = makeMip(-fw, -fh, 2 * fw, 2 * fh, () -> {
            pen.ovalFill(0, 0, FEATH_R * 1.9f, FEATH_R * 0.75f, 0xff2a1242);
            pen.ovalStroke(0, 0, FEATH_R * 1.9f, FEATH_R * 0.75f, 0xd9c896ff, 1.2f);
            pen.line(-FEATH_R * 2.4f, 0, FEATH_R * 1.5f, 0, 0xcc82f0ff, 1);
        });
        // 方格：一个格子做成整数像素的小贴图平铺，一条线压在格子边界上（上下左右各一半）
        int n = Math.max(4, Math.round(20 * k));
        gridN = n;
        Bitmap tile = Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888);
        Canvas tc = new Canvas(tile);
        tc.drawColor(0xfff7f4e1);
        Paint lp = new Paint();
        lp.setColor(0xffc5dcd8);
        float lw = Math.max(1.3f, 0.5f * k);
        tc.drawRect(0, 0, n, lw / 2, lp);
        tc.drawRect(0, n - lw / 2, n, n, lp);
        tc.drawRect(0, 0, lw / 2, n, lp);
        tc.drawRect(n - lw / 2, 0, n, n, lp);
        gridTile = hw(tile);
        gridShader = new BitmapShader(gridTile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT);
        gridPaint.setShader(gridShader);
    }

    /** 一个格子多少个单位（整数像素取整后略有偏差，肉眼看不出） */
    float cell() {
        return gridN / k;
    }

    private static Bitmap hw(Bitmap b) {
        try {
            Bitmap h = b.copy(Bitmap.Config.HARDWARE, false);
            if (h != null) {
                b.recycle();
                return h;
            }
        } catch (RuntimeException ignored) {
        }
        b.prepareToDraw();
        return b;
    }

    private Sp make(float x0, float y0, float w, float h, Runnable draw) {
        Sp s = make0(x0, y0, w, h, draw);
        s.b = hw(s.b);
        return s;
    }

    private Sp make0(float x0, float y0, float w, float h, Runnable draw) {
        int bw = Math.max(1, (int) Math.ceil(w * k)), bh = Math.max(1, (int) Math.ceil(h * k));
        Bitmap b = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(b);
        c.scale(bw / w, bh / h);
        c.translate(-x0, -y0);
        pen.c = c;
        pen.ga = 1;
        draw.run();
        Sp s = new Sp();
        s.b = b;
        s.bw = bw;
        s.bh = bh;
        s.x0 = x0;
        s.y0 = y0;
        s.w = w;
        s.h = h;
        return s;
    }

    /** 粒子形状：fill=true 只画填色区域（白色），false 只画墨线 */
    private void shapePath(int kind, boolean fill) {
        android.graphics.Path path = pen.begin();
        float R = SH_R;
        float lw;
        if (kind == SH_STAR) {
            Pen.star(path, 0, 0, R * 1.5f);
            lw = 1.3f;
        } else if (kind == SH_HEART) {
            Art.heart(path, 0, 0, R * 1.25f);
            lw = 1.2f;
        } else if (kind == SH_LEAF) {
            Art.heart(path, 0, 0, R);
            path.moveTo(0, R);
            path.lineTo(0, R * 1.8f);
            lw = 1.1f;
        } else {
            path.moveTo(0, -R * 1.6f);
            path.lineTo(R * 0.8f, R * 0.4f);
            path.lineTo(-R * 0.5f, R * 1.1f);
            path.close();
            lw = 1;
        }
        if (fill) pen.fill(path, 0xffffffff);
        else pen.stroke(path, Pen.INK, lw);
    }

    /** 普通 RGBA 贴图 + mipmap（粒子经常缩得很小，用 mipmap 采样才不闪），启动时上传一次 GPU */
    private Sp makeMip(float x0, float y0, float w, float h, Runnable draw) {
        Sp s = make0(x0, y0, w, h, draw);
        s.b.setHasMipMap(true);
        s.b.prepareToDraw();
        return s;
    }

    /**
     * 粒子：中心 (x, y)，scale 倍（相对 SH_R），转 rotDeg 度。fill = 填色（含透明度），ink = 墨线的透明度（墨色固定，只看最高 8 位，0 = 不画）
     */
    void shape(Canvas c, int kind, float x, float y, float scale, float rotDeg, int fill, int ink) {
        Sp f = shFill[kind];
        sm.setScale(f.w / f.bw * scale, f.h / f.bh * scale);
        sm.postTranslate(f.x0 * scale, f.y0 * scale);
        if (rotDeg != 0) sm.postRotate(rotDeg);
        sm.postTranslate(x, y);
        if ((fill >>> 24) != 0) {
            tint.setColorFilter(tintFor(fill));
            tint.setAlpha(fill >>> 24);
            c.drawBitmap(f.b, sm, tint);
        }
        if ((ink >>> 24) != 0) {
            tint.setColorFilter(null);
            tint.setAlpha(ink >>> 24);
            c.drawBitmap(shInk[kind].b, sm, tint);
        }
    }

    /** 飘落羽毛贴图：一次 drawBitmap 完成，无需 save/restore/oval/line */
    void feather(Canvas c, boolean dark, float x, float y, float r, float rotDeg, float alpha, Paint p) {
        Sp s = dark ? featherD : featherW;
        float sc = r / FEATH_R;
        sm.setScale(s.w / s.bw * sc, s.h / s.bh * sc);
        sm.postTranslate(s.x0 * sc, s.y0 * sc);
        if (rotDeg != 0) sm.postRotate(rotDeg);
        sm.postTranslate(x, y);
        p.setAlpha(Pen.clamp255(alpha));
        c.drawBitmap(s.b, sm, p);
    }

    void puff(Canvas c, float x, float y, float r, float alpha, Paint p) {
        p.setAlpha(Pen.clamp255(alpha));
        blitScaled(c, puffSp, x, y, r / PUFF_R, p);
    }

    void bullet(Canvas c, float x, float y, Paint p) {
        blit(c, bullet, x, y, p);
    }

    /** 等宽数字分数贴图：逐位按固定步进 digitAdv 贴出，完全无闪烁、无文字排版 */
    void score(Canvas c, char[] buf, int len, float x, float cy, Paint p) {
        p.setAlpha(255);
        for (int i = 0; i < len; i++) {
            int d = buf[i] - '0';
            if (d >= 0 && d <= 9) blit(c, scoreDig[d], x + i * digitAdv, cy, p);
        }
    }

    void hudLivesText(Canvas c, int n, float x, float cy, Paint p) {
        if (n >= 1 && n <= C.MAX_LIVES) {
            p.setAlpha(255);
            blit(c, livesTxt[n], x, cy, p);
        }
    }

    void hudChill(Canvas c, float x, float cy, Paint p) {
        p.setAlpha(255);
        blit(c, hudChill, x, cy, p);
    }

    /** HUD 图标：中心 (x, y)，缩放 scale，透明度由画笔决定 */
    void hudHeart(Canvas c, float x, float y, float scale, Paint p) {
        blitScaled(c, hudHeart, x, y, scale, p);
    }

    void hudLuck(Canvas c, float x, float y, float scale, Paint p) {
        blitScaled(c, hudLuck, x, y, scale, p);
    }

    void hudDoom(Canvas c, float x, float y, float scale, Paint p) {
        blitScaled(c, hudDoom, x, y, scale, p);
    }

    private void blitScaled(Canvas c, Sp s, float x, float y, float k, Paint p) {
        dst.set(x + s.x0 * k, y + s.y0 * k, x + (s.x0 + s.w) * k, y + (s.y0 + s.h) * k);
        c.drawBitmap(s.b, null, dst, p);
    }

    private void blit(Canvas c, Sp s, float x, float y, Paint p) {
        dst.set(x + s.x0, y + s.y0, x + s.x0 + s.w, y + s.y0 + s.h);
        c.drawBitmap(s.b, null, dst, p);
    }

    /** 平台：(x, y) 是平台左上角 */
    void platform(Canvas c, int type, float x, float y, Paint p) {
        blit(c, plat[type], x, y, p);
    }

    /** 静止的道具：(x, y) 是道具锚点 */
    boolean item(Canvas c, int type, float x, float y, Paint p) {
        if (type > Entities.I_JET) return false;
        blit(c, items[type], x, y, p);
        return true;
    }
}
