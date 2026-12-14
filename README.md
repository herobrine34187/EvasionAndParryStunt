# EvasionAndParryStunt (P2)

`evasionandparrystunt` — 建立在 **EvasionStuntCore（P1）** 之上的玩法模组：翻滚、受击转化闪避、弹反。
Minecraft **1.21.1** / NeoForge **21.1.x** / Java **21**。

> 需求与决策见 `..\DodgeTimeWarp\docs\doc3-evasionandparrystunt.md`（数值以该文档 §0 为准），
> 构建/冒烟记录见 `..\DodgeTimeWarp\docs\doc7-p2-verification.md`。

## 玩法数值（默认）

| 动作 | 时长 | 无敌 | 位移 | 冷却 |
|---|---|---|---|---|
| 翻滚 | 10 tick | 前 8 tick | 3.5 格，匀速 | 10 tick（从动作结束起算） |
| 受击转化闪避 | 16 tick | 全程 16 tick | 速度曲线 0.4→0.1 格/tick（≈4 格，软上限 10 格） | 4 tick |
| 弹反 | 窗口 8 tick | — | — | 成功无冷却；自然到期 4 tick |

- 翻滚键：**左 Ctrl（6 tick 内双击）**；单击仍归原版疾跑。
- 弹反键：**鼠标右键**，只在**举盾那一瞬间**开一个 8 tick 窗口（只狼式）；窗口内的物理伤害被取消并扣 2 耐久。
  窗口内多次命中默认都算弹反（`parry.window_closes_on_success=false`）。
- **武器也能弹反**：优先 `主手盾 → 副手盾 → 主手武器`；标签黑白名单在 `parry_weapons.*`
  （`allow_any` 或 / `allow_all` 与 / `deny` 拒绝），默认放行 `#minecraft:swords`。
  `unbreakable` 物品不掉耐久；既无 `unbreakable` 又无 `damage` 组件的物品不能弹反。
- 武器弹反：**按下弹反键（开窗）时**就播原版**空挥**动画，没挡到也会挥；**不做额外视场角缩放**
  （P1 `parry_default` 在弹反成功时的 FOV 冲击保持不变）。
- 举盾**没有特效**；只有弹反成功才播 P1 的 `parry_default`（crit + 大环 + FOV）。
- 翻滚前 6 tick 内被打中（伤害被 P1 无敌帧取消）→ 本次翻滚转为闪避，播放 P1 的 `dodge` 特效；
  该 6 tick 从**第一次按下翻滚键**开始计。
- 弹反弹射物：箭会被偏转并被挪出碰撞箱，且 20 tick 内无法再伤害弹反者。
- 所有窗口/时长/速度都在配置里（`/evasionandparrystunt config` 可核对当前生效值）。

## 构建

硬前置：**EvasionStuntCore（P1）**。P1 必须先构建（P2 直接引用 P1 的 `build/libs/*.jar`）。

```powershell
& 'C:\Program Files\Gradle\gradle-9.5.1\bin\gradle.bat' build --profile --console=plain   # 在 ..\EvasionStuntCore
& 'C:\Program Files\Gradle\gradle-9.5.1\bin\gradle.bat' build --profile --console=plain   # 在本目录
```

产物：`build/libs/evasionandparrystunt-0.1.0.jar`（**运行时必须同时装 P1**）。
开发环境运行（`runClient` / `runServer` / `runData`）已自动把 P1 放到 classpath。

## 配置

`config/evasionandparrystunt-common.toml`：`roll.*` / `dodge.*` / `parry.*` / `parry_counters.*` / `input.*`
（每个键都有中英双语注释；所有判定窗口与动作长度都在这里，改完保存即生效）。

## 数据包可改

- `data/evasionandparrystunt/tags/damage_type/physical.json` — 哪些伤害算"物理"（弹反可取消）。
- `data/evasionandparrystunt/tags/item/parry_weapons.json` — 哪些主手物品算"武器"。
- 特效沿用 P1 的 `data/evasionstuntcore/effects/*.json`（`roll_default` / `dodge_default` / `parry_guard` / `parry_default`）。

## 调试命令

```text
/evasionandparrystunt roll [dodge] [target]
/evasionandparrystunt parry
/evasionandparrystunt state
/evasionandparrystunt config
/evasionandparrystunt curve [ticks] [initialSpeed] [endSpeed]
```

## 音效（均可在 `sounds.json` 里换音色，不必重编译）

| 时刻 | 事件 id | 默认音频 |
|---|---|---|
| 翻滚开始 | `evasionstuntcore:roll`（P1） | 高处落地 |
| 翻滚结束 / 闪避无敌结束 | `evasionandparrystunt:roll_end`（P2） | 中高度落地 |
| 闪避开始 | `evasionstuntcore:dodge`（P1） | 横扫 |
| 弹反：盾牌 / 木剑 | `evasionstuntcore:parry`（P1） | 原版盾牌格挡 |
| 弹反：其它武器 | `evasionandparrystunt:parry_weapon`（P2） | 原版铁砧落地 |

"木剑"由数据标签 `#evasionandparrystunt:shield_sound_parry_items` 决定（默认 `minecraft:wooden_sword`）；
盾牌永远走盾牌音。**P2 与 P1 的 jar 必须同时更新**（P2 引用 P1 的新音效 id 与新事件）。

## 动画接口（GeckoLib / 玩家模型替换）

客户端注册一次即可拿到翻滚/闪避的状态与进度，**其它玩家的动作也会广播过来**：

```java
PoseAnimationApi.register(new PoseAnimationApi.Listener() { ... });   // 开始/结束
PoseState state = PoseAnimationApi.activeState(player);               // 当前动作 + 变体
float p = PoseAnimationApi.progress(player, partialTick);             // 0..1
```

变体 `state.variant()`：`FORWARD`（360° 前空翻，有方向翻滚）/ `SIDE`（原地、空中、侧身后复位）/
`FRONT` / `RIGHT` / `BACK` / `LEFT`（闪避四向，按"面向 vs 移动方向"夹角由**服务端**判定）。
动作期间 P2 自己会把碰撞箱换成团身尺寸（0.6×1.5，视角 −0.35 格）并做侧身/滑铲相机，接入方不要再动这两块。

完整契约（时序、延迟、闪避替换翻滚、1.20.1 模型项目移植清单）见
`..\DodgeTimeWarp\docs\doc8-animation-interface.md`；**翻滚 / 闪避姿态规格**（关键帧、翻转角、团身曲线、
四种闪避姿态）见 `..\DodgeTimeWarp\docs\doc9-roll-animation-spec.md`。

玩家模型姿态动画**没有实现**（P2 只提供状态与时间）。服务端逻辑侧另有
`api/PoseAnimationHook` + `api/PoseAnimHooks`（`onRollStart` / `onRollTick` / `onDodgeConverted` / `onActionEnd`），
给脚本、统计等非渲染用途使用；渲染请用上面的客户端接口。
