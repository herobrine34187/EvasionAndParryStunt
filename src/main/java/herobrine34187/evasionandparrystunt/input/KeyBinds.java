package herobrine34187.evasionandparrystunt.input;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;

/**
 * Key mapping of the roll. The default is Left Ctrl, which is also vanilla sprint, so the roll only
 * fires on a double tap (see {@link ClientInputHandler}).
 * 翻滚键位。默认左 Ctrl，与原版疾跑同键，因此只双击触发（见 {@link ClientInputHandler}）。
 *
 * <p>Created 2026-12-10.
 * <p>2026-12-10 创建。
 */
public final class KeyBinds {
    /** Registered for the controls screen; the actual press detection polls this mapping. / 注册到控制界面，实际按下检测轮询该映射。 */
    public static final KeyMapping ROLL = new KeyMapping(
            "key.evasionandparrystunt.roll",
            InputConstants.Type.KEYSYM,
            InputConstants.KEY_LCONTROL,
            "key.categories.gameplay");

    private KeyBinds() {
    }

    public static void register(RegisterKeyMappingsEvent event) {
        event.register(ROLL);
    }
}
