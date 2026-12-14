package herobrine34187.evasionandparrystunt.api.client;

/**
 * Which pose variant the animation integration should play.
 * 动画接入方应当播放的姿态变体。
 *
 * <p>Classification is done on the <b>server</b> (it knows the player's exact yaw at the start), so every
 * client sees the same variant even though their copy of the player rotation may be a tick behind.
 * 分类在**服务端**完成（它知道动作开始瞬间的精确朝向），因此所有客户端看到的变体一致，
 * 不会因为各自手里的玩家朝向晚一拍而分叉。
 *
 * <p>Dodge directions follow the user's rule (clockwise positive, angle between facing and movement):
 * -45°..45° front, 45°..135° right, 135°..225° back, -135°..-45° left.
 * 闪避方向按用户规则（顺时针为正，取"面向与移动方向"夹角）：-45°..45° 前，45°..135° 右，
 * 135°..225° 后，-135°..-45° 左。
 *
 * <p>Added 2026-12-14.
 * <p>2026-12-14 新增。
 */
public enum PoseVariant {
    /** Roll with a movement direction: 360° forward somersault. / 有方向的翻滚：360° 前空翻。 */
    FORWARD,
    /** Stationary or airborne roll/dodge: turn the torso 90° (right shoulder back), camera follows 45°. */
    /** 原地/空中翻滚或闪避：躯干侧转 90°（右肩向后），视角跟随 45°。 */
    SIDE,
    /** Dodge while moving towards the facing direction: 45° forward lean, sprint legs one cycle. / 前闪避。 */
    FRONT,
    /** Dodge to the player's right: mirrored slide. / 右闪避。 */
    RIGHT,
    /** Dodge backwards: like FRONT but the model spins 360° clockwise. / 后闪避。 */
    BACK,
    /** Dodge to the player's left: slide, torso tilted ~30°, left hand parallel to ground. / 左闪避。 */
    LEFT;

    public static PoseVariant byOrdinal(int ordinal) {
        PoseVariant[] values = values();
        return ordinal >= 0 && ordinal < values.length ? values[ordinal] : FORWARD;
    }
}
