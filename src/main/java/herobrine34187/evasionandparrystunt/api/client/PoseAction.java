package herobrine34187.evasionandparrystunt.api.client;

/**
 * The two player-model actions P2 can drive.
 * P2 能驱动玩家模型的两类动作。
 *
 * <p>Created 2026-12-14.
 * <p>2026-12-14 创建。
 */
public enum PoseAction {
    /** A normal roll (10 ticks by default). / 普通翻滚（默认 10 tick）。 */
    ROLL,
    /** The roll that was upgraded into a dodge by a hit. / 被击中后升级成的闪避。 */
    DODGE
}
