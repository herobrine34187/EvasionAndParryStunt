# 玩法机制

本模组（P2）负责触发、状态机、时长、位移、耐久与反制；无敌帧（i-frames）、信号调度与视觉特效
全部委托给硬依赖 `evasionstuntcore`（P1）。

## 1. 翻滚（Roll）

### 1.1 时间轴

翻滚由两段组成（默认 `roll.judgment_ticks = 4`，`roll.invuln_ticks = 12`）：

| 阶段 | 时长 | 行为 |
|---|---|---|
| 判定帧 | 4 tick | **不干预**实体速度；无动画；**不无敌**；此阶段内受其他活体伤害会转为闪避 |
| 无敌帧 | 12 tick | 授予 P1 无敌帧；播放翻滚动画（姿态状态从这里开始）；按速度曲线位移 |

- 冷却：默认 10 tick，**从动作结束起算**（`roll.cooldown_ticks`）。
- 步高：动作全程（含判定帧）通过原版 `Attributes.STEP_HEIGHT` 属性 +1 格（默认 0.6→1.6），
  因此可以翻过栅栏等 1.5 格高的方块；动作结束/离线/死亡/复制时恢复。
- 潜行碰撞箱：玩家在动作全程（判定帧开始到无敌帧结束）被强制为 `Pose.CROUCHING`
  （碰撞箱 0.6×1.5、眼高 1.27，即视角下沉 0.35）；服务端与客户端都会强制（客户端每 tick 会按潜行键重算姿态，
  仅服务端强制会被客户端下个 tick 覆盖）。非玩家实体没有潜行碰撞箱概念，不做此改动。
- 跳跃：仅在无敌帧/闪避的移动帧内禁用跳跃；其余移动输入（WASD）与 AI 行走照常生效。
- 空中起滚允许，但判定帧内任意一帧不在地面则位移判定为否（原地翻滚）。

### 1.2 速度曲线与位移判定

- 位移在**无敌帧**内生效，沿翻滚开始时锁定的 `actionDir`；竖直速度不动。
- 在判定帧结束（进入无敌帧的那个 tick 结束）采样实体水平速度 `v_j`；
  无敌帧第 `i` 个 tick（`i = 0..T-1`，`T = invuln_ticks = 12`）：
  `v(i) = v_j + extra_speed * (1 - i/(T-1))`，`extra_speed` 默认 0.25。
  即从 `v_j + 0.25` 线性衰减回 `v_j`，斜率 `-extra_speed/(T-1)`，速度下限为 0。
- 位移判定（判定帧全程每个 tick 累积，一旦为否不再恢复）：
  `未在空中 && (方向输入 || 水平速度 > 1e-4)`。
  - 玩家：方向输入 = 按着移动键。
  - AI 实体：方向输入 = `Mob#getNavigation().isInProgress()`（有正在执行的寻路路径）。
  - 因此静止且无移动意图的实体会做**原地**翻滚/闪避，不产生位移。
- 玩家翻滚的位移为客户端预测（本地按曲线逐 tick 设置 `deltaMovement`），AI/其它生物由服务端逐 tick 驱动；
  两者共用同一套 `StuntMotion` 状态机（见架构文档）。

### 1.3 坡道修正（Ramp）

- 判定帧开始时记录实体碰撞箱底部 Y 为 `startY`；动作期间每 tick 取当前 `currY`，`dY = currY - startY`。
- `dY > 0.5`（上升）：斜率 `-delta_k`（减速更快），持续 `delta_t` 个 tick（触发 tick 计入）。
- `dY < -0.5`（下降）：斜率 `+delta_k`（减速更慢/可能回升），持续时间同上。
- 同一方向只记一次，直到 `dY` 的符号发生变化才允许再次触发。
- 默认 `ramp.delta_t = 5`，`ramp.delta_k = 10`，**单位是 格/秒²**（内部 /=400 换算为 格/tick²，即 0.025 格/tick²；
  若按 格/tick² 解释，10 会让速度一 tick 内归零或每 tick 暴涨 10 格/tick）。
- 窗口结束后按原斜率继续减速，直到动作结束或速度为 0。

## 2. 闪避（Dodge）

- 触发条件：翻滚处于**判定帧**内，且来袭伤害的 `DamageSource#getEntity()` 是**其他活体**
  （`LivingEntity` 且不是自己），且事件未被其它来源取消。触发的那次伤害由 P2 取消（**闪避优先于弹反**）。
- 时间轴：默认 `dodge.duration_ticks = 16`，**全程无敌**；动画时长同样 16 tick。
- 速度曲线：在触发 tick 结束时采样水平速度 `v_b`；`v(i) = v_b + extra_speed * (1 - i/(T-1))`，
  `extra_speed` 默认 0.8，`T = 16`；**无总位移上限**。位移判定规则与翻滚一致（判定帧是翻滚的判定帧）。
- 冷却：默认 4 tick（`dodge.cooldown_ticks`，从动作结束起算）。
- 判定帧内没有跳转条件时（未受击），翻滚会正常进入无敌帧阶段。
- 变体判定（`PoseVariant`）：
  - 翻滚有方向且非空中：`FORWARD`（360° 前空翻）；否则 `SIDE`（侧身后复位）。
  - 闪避按「触发时视线 yaw（玩家 `yRot`，生物为头部 yaw `yHeadRot`）与移动方向 yaw」的水平夹角 δ
    分类：`(-45°, 45°)` → `FRONT`；`[45°, 135°]` → `RIGHT`；`(135°, 180°] ∪ [-180°, -135°)` → `BACK`；
    `[-135°, -45°]` → `LEFT`；+45/+135 归右，-45/-135 归左。只看水平夹角。
  - 空中（动作开始时不在空中判定为否则为否）或无位移（`canDisplace = false`）时一律 `SIDE`。
  - 变体在服务端算一次并随姿态包下发。

## 3. 弹反（Parry）

- 开窗方式：
  1. 玩家按下弹反键（右键，客户端上报按下沿）；
  2. 任何 `LivingEntity` 开始举盾（`LivingEntityUseItemEvent.Start`）；
  3. 命令 `/evasionandparrystunt parry [entity]` / API `CombatApi.openParryWindow(entity)`。
- 装备优先级：主手盾 → 副手盾 → 主手可弹反武器。武器规则（配置 `parry_weapons`）：
  `allow_any`（标签或）/ `allow_all`（标签与）/ `deny`（标签拒绝，优先），数据标签
  `#evasionandparrystunt:parry_weapons` 永远视为一条 `allow_any`；默认放行 `#minecraft:swords`。
  - 未破损物品（`unbreakable`）不掉耐久；既无 `unbreakable` 又无 `damage` 组件的物品不能弹反。
  - 非盾牌武器开窗时播放一次原版空挥（`swing`）。
- 窗口：默认 8 tick（`parry.window_ticks`），从开窗那一刻起算；一次按下只开一个窗口，按住不延长。
  - `parry.window_closes_on_success = false`：窗口内多次命中默认都算弹反。
  - 成功弹反不进入冷却；窗口自然到期才计 `parry.cooldown_ticks`。
  - 窗口关闭后 `parry.spam_window_ticks` 内再次开窗会被缩短为 `parry.penalized_window_ticks`。
- 弹反条件：来袭伤害属于数据标签 `#evasionandparrystunt:damage_type/physical`。
- 成功效果：取消本次伤害；触发装备扣 `parry.durability_cost`（默认 2）耐久；发出 P1 的
  `parry` 成功特效；并执行反制（见下）。对投射物额外：立即偏转（反向、保留 `deflect_speed_factor` 的速度、
  随机偏航 `deflect_spread_degrees`），tick 末重新写回速度，且该投射物 `projectile_immunity_ticks`（默认 20）
  内不能再伤害弹反者。
- 反制（对攻击方，延迟到服务端 tick 末执行，避免被原版受击后续覆盖）：
  - 近战怪物 → 施加 `evasionandparrystunt:stun`（默认 20 tick，停止寻路并清目标）；
  - 玩家近战 → 禁用其主手武器（默认 10 tick，物品冷却 + 状态拦截）；
  - 投射物 → 偏转写回（见上）。

## 4. 姿态、相机与动画接口（P2 提供的部分）

- P2 **不实现**玩家/生物模型动画；通过 `S2C stunt_pose` 把动作（`ROLL`/`DODGE`）、变体、时长、
  方向、是否由翻滚转化广播给追踪该实体的所有客户端（含本人）。
- 相机：`SIDE` 不再有偏航跟随（已移除）；`LEFT`/`RIGHT` 闪避给予第一人称屏幕倾斜 ±8°
  （以屏幕顺时针为正，左闪避 +8°、右闪避 -8°），`sin(π·progress)` 包络，动作结束回 0。
- 碰撞箱/眼高：见翻滚章节（仅玩家，潜行尺寸 0.6×1.5、眼高 1.27）。
- 客户端接口（`PoseAnimationApi`）：注册监听器、按实体查询当前 `PoseState` 与进度（0..1），
  见架构文档的 API 小节。

## 5. 音效与特效（默认）

音效事件与默认音源（可在资源包 `sounds.json` 中替换，不需重新编译）：

| 时刻 | 事件 id | 默认原版音源 |
|---|---|---|
| 翻滚无敌帧开头 | `evasionstuntcore:roll`（P1） | `minecraft:entity.generic.small_fall`（低处摔落） |
| 翻滚无敌帧结束 | `evasionandparrystunt:roll_end` | `minecraft:entity.generic.big_fall`（高处摔落） |
| 闪避开始 | `evasionstuntcore:dodge`（P1） | `minecraft:entity.player.attack.sweep`（横扫） |
| 闪避结束 | `evasionandparrystunt:dodge_end` | `minecraft:entity.generic.small_fall`（低处摔落） |
| 弹反：盾牌 / 木剑 | `evasionstuntcore:parry`（P1） | `minecraft:item.shield.block` |
| 弹反：其它武器 | `evasionandparrystunt:parry_weapon` | `minecraft:block.anvil.land` |

- 弹反时走盾牌音的物品由数据标签 `#evasionandparrystunt:shield_sound_parry_items` 决定（默认 `minecraft:wooden_sword`）。
- P1 效果规格（`data/evasionstuntcore/effects/`）：
  - 翻滚：屏幕层（前 6 帧，`fadeTicks 6`）+ 低处摔落音（不带粒子）；
  - 闪避：开头破风粒子 + 横扫音 + 破风环 + 全程屏幕层（`fadeTicks 16`），
    成功时（`dodge` 的 `success` 相位）留下 1 个定格残影，`fadeTicks = 10`；
  - 弹反：成功时 P1 的 `parry` 成功规格（含 FOV 冲击）。
- 翻滚/闪避的 `emitStart` 均在无敌帧/闪避开始时触发（判定帧无特效）；显式 `emitEnd` 在动作结束时触发。

## 6. 输入（玩家）

- 翻滚键默认左 Ctrl；`input.roll_conflict_mode` 默认 `NONE`（单按触发）；
  `DOUBLE_TAP`（双击、`double_tap_window_ticks` 默认 6）与 `DISABLED` 可选。
  单按 + 左 Ctrl 时原版疾跑与本模组翻滚会同时触发（已放弃 Ctrl 兼容判断）；
  翻滚期间只锁跳跃，动作结束会恢复动作前的疾跑状态。
- 弹反键：鼠标右键的**按下沿**，客户端仅在持有可弹反装备或未瞄准方块/实体时上报。
