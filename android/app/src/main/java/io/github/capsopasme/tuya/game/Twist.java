package io.github.capsopasme.tuya.game;

/**
 * 蝴蝶扭转（B-Twist）的肢体几何：身体在空中横躺下来（头朝行进方向、双腿在后、双臂一前一后伸向纵深），
 * 然后整个人绕竖直轴转一整圈。游戏逻辑（尾迹粒子要跟着肢尖）和画面（HeroArt.acro，2D / 3D / 残影共用）共用这一份。
 * 单位：ARM_LEN（手臂长）。x 向右，z 朝向镜头，俯仰让近处的肢体在屏幕上略低、远处略高，有“绕着转”的立体感。
 */
public final class Twist {
    private Twist() {}

    /** 肢体序号：0 头，1 左臂，2 右臂，3 左腿，4 右腿；横躺时每条肢体的 {x, z}（x 沿身体方向，z 伸向纵深） */
    private static final float[][] DIR = {{1.0f, 0f}, {0.18f, -1.0f}, {0.18f, 1.0f}, {-0.92f, -0.3f}, {-0.92f, 0.3f}};
    public static final float PITCH = 0.46f;
    /** 手臂长（和 gfx 里的 ARM_LEN 一致，模型单位） */
    public static final double ARM = 24;

    /** 把第 i 条肢体在偏航 yaw、朝向 dir（±1）时投影到屏幕：out = {dx, dy, 深度（正 = 靠近镜头）}，单位 ARM_LEN */
    public static void project(int i, double yaw, int dir, float[] out) {
        float cy = (float) Math.cos(yaw), sy = (float) Math.sin(yaw);
        float x = DIR[i][0] * dir, z = DIR[i][1];
        float xr = x * cy + z * sy;
        float zr = -x * sy + z * cy;
        out[0] = xr;
        out[1] = zr * PITCH;
        out[2] = zr;
    }
}
