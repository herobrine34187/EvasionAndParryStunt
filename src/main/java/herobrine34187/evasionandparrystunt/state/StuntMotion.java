package herobrine34187.evasionandparrystunt.state;

/**
 * Shared roll/dodge motion state machine: judgment frames, moving frames, speed curve and ramp rule.
 * 翻滚/闪避位移的共享状态机：判定帧、移动帧、速度曲线与坡道规则。
 *
 * <p>Used twice with identical math: on the client for the local player ({@code ClientMotionHandler},
 * client-predicted) and on the server for non-player entities ({@code RollService}, server-authoritative).
 * 两处共用同一份数学：客户端本地玩家（{@code ClientMotionHandler}，客户端预测）与非玩家实体的服务端
 * （{@code RollService}，服务端权威）。
 *
 * <p>Extracted 2026-12-14 (round 9) from {@code ClientMotionHandler} so AI entities get the same curve.
 * <p>2026-12-14 从 {@code ClientMotionHandler} 抽出（第 9 轮），让 AI 实体共用同一曲线。
 */
public final class StuntMotion {
    private boolean active;
    private float dirX;
    private float dirZ;
    /** Judgment frames left; they leave the entity's velocity alone. / 剩余判定帧数；期间不干预速度。 */
    private int judgmentRemaining;
    /** Moving frames left; the curve runs during them. / 剩余移动帧数；曲线在此期间运行。 */
    private int movingRemaining;
    /** Total moving frames, used to derive the base slope. / 移动帧总数，用于推导基础斜率。 */
    private int movingTotal;
    private float extraSpeed;
    private int deltaTTicks;
    /** deltaK already converted to blocks/tick^2. / 已换算成 格/tick² 的 deltaK。 */
    private double deltaKPerTick;
    /** Collision-box bottom Y at the action start (ramp reference). / 动作开始时的碰撞箱底 Y（坡道参考）。 */
    private double startY;
    /** Displacement verdict built over the judgment frames. / 判定帧全程累积的位移判定。 */
    private boolean canDisplace;
    /** Ticks left in the current ramp window. / 当前坡道窗口剩余刻数。 */
    private int rampTicksLeft;
    /** -1 when climbing (slope - deltaK), +1 when descending (slope + deltaK). / 上升为 -1（斜率 - deltaK），下降为 +1（斜率 + deltaK）。 */
    private int rampSign;
    /** Last direction that triggered a ramp event (0 none, +1 up, -1 down). / 最近一次触发坡道事件的方向（0 无，+1 上，-1 下）。 */
    private int rampRecordedDir;
    /** Sign of (currY - startY) on the previous action tick. / 上一动作 tick 的 (currY - startY) 符号。 */
    private int rampLastDeltaSign;
    private boolean movingStarted;
    private float speed;
    private float slope;

    /**
     * Begin (or upgrade) the motion. {@code keepState} keeps startY / displacement verdict / ramp state of a
     * running motion (a dodge upgrading the interrupted roll's judgment phase).
     * 开始（或升级）位移。{@code keepState} 保留进行中位移的 startY / 位移判定 / 坡道状态
     * （闪避升级被打断的翻滚判定帧时用）。
     */
    public void begin(int judgmentTicks, int movingTicks, float dirX, float dirZ, float extraSpeed,
                      int deltaT, double deltaKPerTick, boolean keepState, double currentY) {
        boolean keep = keepState && active;
        if (!keep) {
            startY = currentY;
            canDisplace = true;
            rampTicksLeft = 0;
            rampSign = 0;
            rampRecordedDir = 0;
            rampLastDeltaSign = 0;
            movingStarted = false;
            speed = 0.0F;
            slope = 0.0F;
        }
        this.dirX = dirX;
        this.dirZ = dirZ;
        if (dirX * dirX + dirZ * dirZ <= 1.0E-12F) {
            canDisplace = false;
        }
        judgmentRemaining = Math.max(0, judgmentTicks);
        movingRemaining = Math.max(1, movingTicks);
        movingTotal = movingRemaining;
        this.extraSpeed = Math.max(0.0F, extraSpeed);
        deltaTTicks = Math.max(1, deltaT);
        this.deltaKPerTick = Math.max(0.0D, deltaKPerTick);
        active = true;
    }

    /** Clear everything. / 清空全部状态。 */
    public void reset() {
        active = false;
        judgmentRemaining = 0;
        movingRemaining = 0;
        movingStarted = false;
        canDisplace = false;
        rampTicksLeft = 0;
        rampRecordedDir = 0;
        rampLastDeltaSign = 0;
        speed = 0.0F;
        slope = 0.0F;
    }

    public boolean isActive() {
        return active;
    }

    /** True while the jump must be locked (moving frames only). / 是否需要锁跳跃（仅移动帧）。 */
    public boolean isJumpLocked() {
        return active && judgmentRemaining <= 0 && movingRemaining > 0;
    }

    /** True while the curve drives the velocity (moving frames). / 是否处于曲线驱动速度的移动帧。 */
    public boolean isMovingPhase() {
        return active && judgmentRemaining <= 0 && movingRemaining > 0;
    }

    public float dirX() {
        return dirX;
    }

    public float dirZ() {
        return dirZ;
    }

    /** Whether the displacement verdict currently allows moving. / 当前位移判定是否允许移动。 */
    public boolean canDisplace() {
        return canDisplace;
    }

    public double startY() {
        return startY;
    }

    public float currentSpeed() {
        return speed;
    }

    /**
     * Advance one tick.
     * 推进一个 tick。
     *
     * @param currY          collision-box bottom Y / 碰撞箱底 Y
     * @param onGround       whether the entity stands on the ground / 是否在地面
     * @param directionInput whether a movement direction is held (AI: whether the trigger supplied a direction) / 是否按着方向键（AI：触发时是否给了方向）
     * @param horizontalSpeed current horizontal speed (blocks/tick) / 当前水平速度（格/tick）
     * @return the speed to apply to the velocity this tick, or {@link Float#NaN} when this tick must not change velocity
     *         本 tick 要写入的速度；{@code NaN} 表示本 tick 不干预速度
     */
    public float tick(double currY, boolean onGround, boolean directionInput, double horizontalSpeed) {
        if (!active) {
            return Float.NaN;
        }
        updateRamp(currY);

        if (judgmentRemaining > 0) {
            evaluateDisplace(onGround, directionInput, horizontalSpeed);
            judgmentRemaining--;
            countdownRamp();
            return Float.NaN;
        }
        if (movingRemaining <= 0) {
            active = false;
            return Float.NaN;
        }
        float result = Float.NaN;
        if (canDisplace) {
            if (!movingStarted) {
                movingStarted = true;
                speed = (float) (horizontalSpeed + extraSpeed);
                slope = movingTotal > 1 ? -(extraSpeed / (float) (movingTotal - 1)) : 0.0F;
            } else {
                float adjustment = rampTicksLeft > 0 ? (rampSign * (float) deltaKPerTick) : 0.0F;
                speed = Math.max(0.0F, speed + slope + adjustment);
            }
            result = speed;
        }
        movingRemaining--;
        countdownRamp();
        if (movingRemaining <= 0 && judgmentRemaining <= 0) {
            active = false;
        }
        return result;
    }

    /**
     * Judgment-frame displacement condition (user 2026-12-14 round 6): not airborne AND (direction key held OR
     * still moving); released keys keep the condition true while the speed is above 0. Once false it stays false.
     * 判定帧位移条件（用户 2026-12-14 第 6 轮）：未腾空 且（按着方向键 或 速率仍大于 0）；松开方向键但仍在移动则继续成立。
     * 一旦为否就不再恢复。公开给转换 tick 的额外评估（第 11 轮）。
     */
    public void evaluateDisplace(boolean onGround, boolean directionInput, double horizontalSpeed) {
        if (!onGround) {
            canDisplace = false;
            return;
        }
        if (!directionInput && horizontalSpeed <= 1.0E-4D) {
            canDisplace = false;
        }
    }

    /**
     * Ramp rule (user 2026-12-14 round 6): dY = currY - startY. dY &gt; 0.5 -&gt; slope - deltaK for deltaT ticks
     * (trigger tick included); dY &lt; -0.5 -&gt; slope + deltaK for deltaT ticks. Each direction is recorded once
     * until dY changes sign.
     * 坡道规则（用户 2026-12-14 第 6 轮）：dY = currY - startY。dY &gt; 0.5 → 斜率 - deltaK，持续 deltaT 个 tick
     * （含触发 tick）；dY &lt; -0.5 → 斜率 + deltaK，持续 deltaT 个 tick。同一方向只记一次，直到 dY 变号。
     */
    private void updateRamp(double currY) {
        double dY = currY - startY;
        int sign = dY > 0.0D ? 1 : (dY < 0.0D ? -1 : 0);
        if (sign != rampLastDeltaSign) {
            rampRecordedDir = 0;
        }
        rampLastDeltaSign = sign;
        if (dY > 0.5D && rampRecordedDir != 1) {
            rampRecordedDir = 1;
            rampTicksLeft = deltaTTicks;
            rampSign = -1;
        } else if (dY < -0.5D && rampRecordedDir != -1) {
            rampRecordedDir = -1;
            rampTicksLeft = deltaTTicks;
            rampSign = 1;
        }
    }

    private void countdownRamp() {
        if (rampTicksLeft > 0) {
            rampTicksLeft--;
        }
    }

    /** True when a ramp window is currently active (for debug logging). / 当前是否处于坡道窗口（调试用）。 */
    public boolean rampActive() {
        return rampTicksLeft > 0;
    }
}
