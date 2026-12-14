# 生物 / 模组兼容性

## 1. 现状概述

核心玩法逻辑（翻滚、受击转化闪避、弹反窗口、装备与耐久、反制、无敌帧、特效广播、残影渲染）已对
**任意 `LivingEntity`** 生效；玩家与 AI 生物的差异只在“怎么触发”和“玩家专有表现”两处。

| 能力 | 玩家 | 任意 `LivingEntity`（生物） |
|---|---|---|
| 翻滚状态机 / 无敌帧 / 速度曲线 / 坡道 / 步高 +1 | ✅ | ✅（服务端驱动） |
| 受击转闪避（伤害来自其他活体） | ✅ | ✅ |
| 弹反窗口 / 装备判定 / 耐久 / 反制 / 投射物偏转 | ✅ | ✅ |
| 命令 `/evasionandparrystunt roll\|parry\|state [entity]` | ✅ | ✅ |
| API：`CombatApi.startRoll` / `openParryWindow` | ✅ | ✅ |
| P1 特效（`emitStart` / `emitSuccess` / `emitEnd`） | ✅ | ✅（广播给追踪该实体的玩家） |
| 残影渲染 | ✅ 玩家模型快照 | ✅ 通过实体自己的 `EntityRenderer` 半透明绘制 |
| 姿态状态包 `stunt_pose` 广播 | ✅ | ✅（动画状态同样下发，供动画模组消费） |
| 潜行碰撞箱（0.6×1.5，全程） | ✅ 服务端+客户端强制 `Pose.CROUCHING` | ❌（原版生物没有“潜行姿态改变碰撞箱”的机制） |
| 屏幕相机倾斜 / 本地预测 / 跳跃锁 | ✅ | 不需要（服务端驱动；AI 无按键） |
| 动作结束恢复疾跑 / 姿态 | ✅ | 不适用 |

## 2. 生物如何触发

1. **命令**：`/evasionandparrystunt roll [dodge] <entity>`、`/evasionandparrystunt parry <entity>`。
   翻滚方向取目标的**视线方向**（`getViewVector(1.0F)`，生物为头部朝向 `yHeadRot`，不是躯干 yaw）；
   闪避变体分类用的触发 yaw 同样是视线 yaw（`getViewYRot(1.0F)`）。
2. **API**（推荐给 AI 行为、脚本、其它模组）：
   ```java
   // Server side. dir is a horizontal world-space direction (not normalized required).
   // yawAtTrigger is the look yaw used for dodge variant classification; pass the head yaw.
   CombatApi.startRoll(livingEntity, livingEntity.getViewVector(1.0F), livingEntity.getViewYRot(1.0F));
   CombatApi.openParryWindow(livingEntity);   // still requires a shield / parry weapon
   ```
   `startRoll(LivingEntity, Vec3)` 默认用 `getViewYRot(1.0F)` 作为 `yawAtTrigger`。
   API 不做 AI 判断、不中止 AI 行走，AI 行为自行决定何时触发（见 §3 的限制）。
3. **原版事件**：任意 `LivingEntity` 开始使用物品（`LivingEntityUseItemEvent.Start`，例如举盾）会自动开弹反窗口；
   受到物理伤害时按窗口判定弹反；受到其他活体伤害时在翻滚判定帧内转闪避。

### 位移判定与“移动意图”

翻滚/闪避的位移判定对每个判定帧 tick 评估：`未在空中 && (方向输入 || 水平速度 > 1e-4)`。
- 玩家：方向输入 = 按着移动键。
- AI 生物：方向输入 = `Mob#getNavigation().isInProgress()`（有正在执行的寻路路径）。
- 因此**参考速度为 0 且没有移动意图**的生物（静止不动、无寻路路径）会做**原地**翻滚/闪避（`SIDE` 变体），
  **不产生位移**；正在行走或仍有水平速度时会正常位移，并按“当前水平速度 + extra_speed → 当前水平速度”
  的曲线衰减，AI 自己的行走输入保持生效（不会被打断或清空）。

## 3. 已知限制

- 生物没有潜行碰撞箱（`Pose` 不改变生物尺寸），翻滚时不会有 1.5 格的碰撞箱缩小；步高 +1 仍生效。
- 生物没有客户端预测：位移完全由服务端在实体 tick 前（`EntityTickEvent.Pre`）写入水平 `deltaMovement`，
  网络延迟/服务端 tick 率低时位移会在客户端呈现为瞬移式更新。
- 动画：本模组不渲染动画，只广播 `stunt_pose` 状态（动作、变体、时长、方向、是否转换）；动画渲染由
  消费 `PoseAnimationApi` 的独立动画/模型项目提供。
- 残影：非玩家残影通过实体自己的 `EntityRenderer` 绘制（半透明 + 染色 + 淡出）；若某个第三方渲染器
  使用与 `entityTranslucent` 不同的顶点格式，那部分（如物品层、文字层）会按其原渲染类型绘制，不参与淡出。
- 僵尸/骷髅等持盾生物的原版 AI 不会主动“举盾弹反”；在没有 AI 模块前，生物弹反只能由命令/API 开窗，
  或等待其原版使用物品的行为触发。

## 4. Touhou Little Maid（TLM）女仆接入说明

当前版本已完成的兼容性只到“**能被命令/API 正确驱动并完成全部动作语义**”（见 §1/§2），
**女仆 AI 何时翻滚、何时弹反尚未实现**（规划为独立模块）。后续接入时 TLM 的公开扩展点如下
（均为 TLM 自身 API，不需要修改 TLM 源码）：

- 入口：`@LittleMaidExtension` 标注的类实现 `ILittleMaid`（由 TLM 在加载期发现），
  在 `addMaidTask(TaskManager)` 中注册自定义 `IMaidTask`，或通过 `addExtraMaidBrain(ExtraMaidBrainManager)`
  注册 `IExtraMaidBrain`（`getCoreBehaviors()` / `getPanicBehaviors()` 返回行为列表）。
- 自定义任务：`IMaidTask#createBrainTasks(EntityMaid)` 返回 `List<Pair<Integer, BehaviorControl<? super EntityMaid>>>`；
  行为里在合适时机调用 `CombatApi.startRoll(maid, maid.getViewVector(1.0F), maid.getViewYRot(1.0F))`
  （例如被近战攻击、看到投射物、冲刺闪避）或 `CombatApi.openParryWindow(maid)`（例如举盾/持武器防御时）。
- 女仆实体是 `EntityMaid`（继承 `TamableAnimal`，拥有 `Brain<EntityMaid>`、`MaidMoveControl`、
  `MaidPathNavigation`）；`startRoll` 不打断寻路，因此可在行为中先决定撤退方向再触发翻滚。
- 注意 TLM 的 `EntityMaid#hurt` 覆盖了伤害入口：若要实现“受击时自动闪避/弹反”，应在 TLM 的
  `hurt`/受伤行为层或 NeoForge 伤害事件里结合 `CombatApi.isParryWindowOpen` / 判定帧状态触发，
  具体方案待 AI 模块设计时验证。

## 5. 给其它模组的接入清单

1. 构建依赖：将 `evasionstuntcore` 与本模组加入开发环境（运行时必须同时安装两者）。
2. 触发动作：服务端调用 `CombatApi.startRoll(entity, dir, yaw)` / `CombatApi.openParryWindow(entity)`。
3. 查询状态：`CombatApi.isActionActive/isDodging/isParryWindowOpen(LivingEntity)`。
4. 动画渲染：客户端注册 `PoseAnimationApi.register(listener)`，并用 `PoseAnimationApi.activeState/progress`
   驱动模型；不要自行修改翻滚/闪避期间的碰撞箱与相机（玩家已由本模组处理）。
5. 逻辑钩子：服务端可选 `PoseAnimHooks.register(...)` 监听动作开始/每 tick/闪避转换/动作结束（统计、成就、脚本）。
