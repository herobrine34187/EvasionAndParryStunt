package herobrine34187.evasionandparrystunt.logic;

/**
 * Per-tick horizontal speed plans, computed on the server and replayed by the client.
 * 逐 tick 的水平速度方案：服务端计算，客户端重放。
 *
 * <p>The server is the only authority for the shape of the curve; the client never invents steps.
 * <p>曲线形状只有服务端权威决定，客户端绝不自行生成步长。
 *
 * <p>Created 2026-12-10; the dodge switched from a displacement curve to a VELOCITY curve the same
 * day (user decision: speed decreases linearly with time, total distance is only soft-limited by the
 * curve and the action length).
 * <p>2026-12-10 创建；同日按用户决定把闪避从"位移曲线"改为"速度曲线"
 * （速度随时间均匀减少，总位移只由速度曲线与动作时长软限制）。
 */
public final class RollCurve {
    private RollCurve() {
    }

    /**
     * Uniform motion: the whole distance is spread evenly over the action (roll: 3.5 blocks / 10 ticks).
     * 匀速：整段距离均摊到整个动作（翻滚：3.5 格 / 10 tick）。
     */
    public static float[] uniformSteps(double totalDistance, int ticks) {
        int n = Math.max(1, ticks);
        float[] steps = new float[n];
        float per = (float) (Math.max(0.0D, totalDistance) / n);
        for (int i = 0; i < n; i++) {
            steps[i] = per;
        }
        return steps;
    }

    /**
     * Velocity curve with a constant negative slope: {@code v(t) = v0 + (vEnd - v0) * (t - 1) / (T - 1)}
     * for {@code t = 1..T}, so the per-tick step of tick t is simply v(t) in blocks.
     * The total distance is therefore {@code T * (v0 + vEnd) / 2}; it is NOT configured directly,
     * only soft-capped by {@code maxTotalDistance} (the safety valve requested by the user: never more
     * than 10 blocks per dodge).
     * <p>斜率恒为负的速度曲线：{@code v(t) = v0 + (vEnd - v0) * (t - 1) / (T - 1)}（t=1..T），
     * 第 t 个 tick 的步长就是 v(t) 格。总位移因此是 {@code T*(v0+vEnd)/2}，不再直接配置，
     * 只由 {@code maxTotalDistance} 软限制（用户要求的安全阀：一次闪避不超过 10 格）。
     *
     * <p>Initial speed must stay "safe": vanilla teleport-rejects only when the squared movement
     * exceeds {@code 100} ({@code ServerGamePacketListenerImpl#handleMovePlayer}), i.e. ~10 blocks per
     * tick, so the default 0.4 blocks/tick is 20+ times below the limit.
     * <p>初速度必须"安全"：原版只在移动距离平方超过 {@code 100} 时才判定"moved too quickly"
     * （{@code ServerGamePacketListenerImpl#handleMovePlayer}），即约 10 格/tick；
     * 因此默认 0.4 格/tick 离上限还有 20 倍余量。
     */
    public static float[] linearDecaySpeeds(double initialSpeed, double endSpeed, int ticks, double maxTotalDistance) {
        int n = Math.max(1, ticks);
        double v0 = Math.max(0.0D, initialSpeed);
        double vEnd = Math.max(0.0D, endSpeed);
        float[] steps = new float[n];
        double total = 0.0D;
        for (int i = 0; i < n; i++) {
            double v = n == 1 ? v0 : v0 + (vEnd - v0) * (double) i / (double) (n - 1);
            steps[i] = (float) v;
            total += steps[i];
        }
        double cap = maxTotalDistance;
        if (cap > 0.0D && total > cap) {
            float scale = (float) (cap / total);
            for (int i = 0; i < n; i++) {
                steps[i] *= scale;
            }
        }
        return steps;
    }

    /** Total distance implied by a linear-decay speed curve before the soft cap. / 软限制前的线性衰减总位移。 */
    public static double linearDecayTotal(double initialSpeed, double endSpeed, int ticks) {
        int n = Math.max(1, ticks);
        double v0 = Math.max(0.0D, initialSpeed);
        double vEnd = Math.max(0.0D, endSpeed);
        return n == 1 ? v0 : n * (v0 + vEnd) / 2.0D;
    }

    /** All-zero steps: the action runs but nothing moves (stationary or airborne roll). */
    /** 全零步长：动作照常进行但不位移（原地翻滚或空中翻滚）。 */
    public static float[] stationarySteps(int ticks) {
        return new float[Math.max(1, ticks)];
    }
}
