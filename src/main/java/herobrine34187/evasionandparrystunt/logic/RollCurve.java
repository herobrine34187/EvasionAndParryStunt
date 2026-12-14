package herobrine34187.evasionandparrystunt.logic;

/**
 * Linear-decay speed helpers. The live motion is computed tick by tick on the client
 * (see {@code ClientMotionHandler}); these helpers are only used by the debug {@code curve} command.
 * 线性衰减速度工具。实际位移由客户端逐 tick 计算（见 {@code ClientMotionHandler}），
 * 本类只给调试命令 {@code curve} 使用。
 *
 * <p>Reworked 2026-12-14 (round 6): the roll no longer has a fixed total distance / uniform speed, and the
 * dodge has no soft cap any more (the user removed the total-distance cap). A curve is always
 * "start at v0, end at vEnd, linear over T ticks".
 * <p>2026-12-14 重做（第 6 轮）：翻滚不再有固定总位移/匀速，闪避也取消了总位移软上限（用户要求）。
 * 曲线统一为"从 v0 开始、线性变化到 vEnd、共 T tick"。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class RollCurve {
    private RollCurve() {
    }

    /**
     * Linear speed change: {@code v(i) = v0 + (vEnd - v0) * i / (T - 1)} for i = 0..T-1, clamped to >= 0.
     * 线性速度变化：{@code v(i) = v0 + (vEnd - v0) * i / (T - 1)}（i = 0..T-1），不小于 0。
     */
    public static float[] linearDecaySpeeds(double initialSpeed, double endSpeed, int ticks) {
        int n = Math.max(1, ticks);
        double v0 = Math.max(0.0D, initialSpeed);
        double vEnd = Math.max(0.0D, endSpeed);
        float[] steps = new float[n];
        for (int i = 0; i < n; i++) {
            double v = n == 1 ? v0 : v0 + (vEnd - v0) * (double) i / (double) (n - 1);
            steps[i] = (float) Math.max(0.0D, v);
        }
        return steps;
    }

    /** Total distance implied by a linear curve. / 线性曲线对应的总位移。 */
    public static double linearDecayTotal(double initialSpeed, double endSpeed, int ticks) {
        int n = Math.max(1, ticks);
        double v0 = Math.max(0.0D, initialSpeed);
        double vEnd = Math.max(0.0D, endSpeed);
        return n == 1 ? v0 : n * (v0 + vEnd) / 2.0D;
    }
}
