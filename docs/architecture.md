# 架构

## 1. 分层与包结构

本模组（P2）是玩法层；**无敌帧机制、信号调度、特效/残影/破风渲染由 P1（`evasionstuntcore`）提供**。
P2 只做：触发、状态机、时长、位移、耐久、反制、姿态状态广播与客户端相机。

| 包 | 职责 |
|---|---|
| `config` | `EpsConfig`：全部玩法数值（TOML common 配置） |
| `state` | `CombatState`（挂载在任意实体上的可变状态）、`StuntMotion`（共享位移状态机）、`ModAttachments`（附件注册，不序列化） |
| `logic` | `RollService`（翻滚/闪避/判定帧/无敌帧/结束/清理/服务端运动驱动）、`ParryService`、`CounterService`、`EquipUtil`（装备/标签规则/耐久）、`RollCurve`（线性速度曲线辅助） |
| `handler` | `ServerHandlers`：事件接线（伤害、tick、死亡、离线、玩家复制、攻击、举盾） |
| `input` | `ClientInputHandler`、`KeyBinds`（玩家按键） |
| `client` | 客户端：`ClientMotionHandler`（本地玩家预测 + 客户端强制潜行姿态）、`ClientPoseAnimations`（姿态状态存储/广播/其他玩家姿态）、`ClientPoseCamera`（左右闪避相机倾斜）、`ClientSetup` |
| `network` | `ModPayloads`（注册/发送）与四个 payload：`roll_request`、`parry_request`、`stunt_motion`、`stunt_pose`（**协议版本 8**） |
| `api` | 对外接口：`CombatApi`、`PoseAnimationHook`/`PoseAnimHooks`、`api.client.*`（`PoseAnimationApi`、`PoseState`、`PoseAction`、`PoseVariant`） |
| `registry` | `evasionandparrystunt:stun` 效果（`StunEffect`）、P2 音效事件（`parry_weapon`、`roll_end`、`dodge_end`） |
| `command` | `StuntCommands` 调试命令 |

P1 侧依赖：`InvulnerabilityApi`（授予/撤销无敌帧）、`StuntApi`（START/SUCCESS/END 信号，触发特效规格与残影）、
`StuntKind`（`ROLL`/`DODGE`/`PARRY`）、`IncomingDamageCancelledEvent`（当前版本 P2 不再监听，保留可用）。

## 2. 状态

`CombatState` 挂在任意实体上（`AttachmentType.builder(CombatState::new)`，不序列化），主要字段：

- 翻滚/闪避：`rolling`、`dodging`、`actionStartTick`、`judgmentEndTick`、`invulnPhase`、
  `actionEndTick`、`rollReadyTick`、`actionDir`、`rollKeyPressedYaw`、`rollAirborne`、
  `startY`、`stepHeightRaised`/`savedStepHeightBase`、
  `motion`（`StuntMotion`，服务端对非玩家使用）。
- 玩家姿态（仅玩家用）：`poseOverridden`、`savedPose`、`savedForcedPose`、`savedSprinting`。
- 弹反：`parryWindowOpen`、`parryWindowEndTick`、`parryReadyTick`、`parryWindowClosedTick`、
  `spamPenalty`、`weaponDisabledUntil`、`pendingCounters`（List<DamageSource>）、
  `pendingDeflections`（Map<projectileId, Vec3>）、`parriedProjectiles`（Map<projectileId, untilTick>）。

## 3. 服务端流程

### 3.1 事件接线（`ServerHandlers`）

| 事件 | 优先级/说明 | 处理 |
|---|---|---|
| `LivingIncomingDamageEvent` | `LOWEST`，接收已取消事件 | 若已取消则返回；先试**判定帧受击转闪避**（其他活体伤害）；再试**弹反**（物理伤害、窗口打开）；弹反成功后 `setCanceled(true)`、扣耐久、登记延迟反制；投射物偏转/免疫 |
| `PlayerTickEvent.Post` | 仅玩家 | 驱动玩家状态机：`RollService.tick`、`ParryService.tick` |
| `EntityTickEvent.Pre` | 服务端、非 `Player` 且实体已有 `CombatState` 附件 | 驱动非玩家状态机（不访问未持有附件的实体，避免为全世界生物创建状态） |
| `ServerTickEvent.Post` | 每 tick 末 | 执行延迟的弹反工作：偏转速度写回、反制（遍历玩家 + `PENDING_NON_PLAYERS` 中本 tick 弹反过的非玩家） |
| `LivingEntityUseItemEvent.Start` | 任意 `LivingEntity`（服务端） | 开始举盾 → 开弹反窗口 |
| `AttackEntityEvent` | 仅玩家 | 攻击方武器被反制禁用时取消攻击 |
| `LivingDeathEvent` | 任意 `LivingEntity` | 清理状态、还原步高/姿态 |
| `PlayerEvent.PlayerLoggedOutEvent` / `Clone` | 玩家 | `RollService.detach`（还原步高/姿态）+ 弹反状态重置 |

`onIncomingDamage` 的判定顺序（闪避优先于弹反）：
已取消 → 返回；`tryConvertOnJudgmentDamage(player, source)` 成功则取消伤害并返回；
否则 `ParryService.tryParry(player, source, entity)` 成功则取消伤害并返回。

### 3.2 翻滚/闪避状态机（`RollService`）

1. `requestRoll(actor, dir, yaw)`：校验（未在动作、冷却、存活、非乘客/旁观/睡眠）；
   记录 `actionDir`（水平归一化）、`rollKeyPressedYaw`、`rollAirborne`、`startY`；
   `judgmentEndTick = now + judgment_ticks`、`actionEndTick = judgmentEndTick + invuln_ticks`；
   `motion.begin(judgment, invuln, ...)`；`raiseStepHeight`；玩家则 `enterTuckPose`（强制潜行姿态）；
   玩家还下发 `stunt_motion`（judgment 数、invuln 数、方向、extra、ramp 参数）；触发 `PoseAnimHooks.fireRollStart`。
   **判定帧内不授无敌、不发姿态/动画/特效**。
2. `tick(actor)`（每服务端 tick）：
   - 非玩家先 `tickServerMotion`（把 `StuntMotion` 推进一 tick，成功返回速度则写入 `deltaMovement`；
     判定帧期间模型只评估位移条件、返回 NaN 不改速度）；
   - 判定帧结束（`now >= judgmentEndTick` 且未转闪避）：`startInvulnPhase`：
     授无敌帧（剩余 tick 数）、发 P1 `emitStart`（特效/音效）、计算变体（`FORWARD` 或 `SIDE`，
     无位移判定为否时也取 `SIDE`）、广播 `stunt_pose`（时长 = 剩余无敌帧）；
   - `now >= actionEndTick`：`endAction`（还原步高/姿态/强制姿态、清状态、设冷却、
     给玩家发 STOP 与玩家姿态结束包、播结束音、`StuntApi.emitEnd`、`PoseAnimHooks.fireActionEnd`）。
3. `convertToDodge(actor)`：判定帧内调用；置 `dodging`/`invulnPhase`、`actionEndTick = now + duration`、
   授全程无敌、`emitStart(DODGE)`、`emitSuccess(DODGE, 0)`（单个定格残影，采样窗口 0）、
   升级 `motion`（保留判定帧的 startY/位移判定/坡道状态）、给玩家发 `converted` 运动包、
   计算闪避变体并广播 `stunt_pose`。
4. 玩家翻滚位移为客户端预测；非玩家为服务端驱动（见 §4）。

## 4. 位移：共享状态机与两端驱动

`state/StuntMotion` 是可实例化的纯状态机（无 MC 依赖）：

- `begin(judgmentTicks, movingTicks, dirX, dirZ, extraSpeed, deltaT, deltaKPerTick, keepState, currentY)`；
- `tick(currY, onGround, directionInput, horizontalSpeed)`：推进一 tick，返回本 tick 速度或 `NaN`（不干预）。
  - 判定帧：评估位移条件（`!onGround → 否`；`!directionInput && speed <= 1e-4 → 否`），返回 `NaN`；
  - 移动帧：首帧采样速度 `speed = horizontalSpeed + extraSpeed`，`slope = -extraSpeed/(T-1)`；
    后续 `speed = max(0, speed + slope + rampAdj)`；坡道窗口内 `rampAdj = ±deltaKPerTick`；
  - 内部维护 `rampTicksLeft`、`rampSign`、`rampRecordedDir`、`rampLastDeltaSign`（坡道规则见玩法文档）；
- `reset()`、`isActive()`、`isJumpLocked()`、`isMovingPhase()`、`canDisplace()`、`dirX()/dirZ()`。

驱动方式：

| 端 | 对象 | 谁 tick | 说明 |
|---|---|---|---|
| 客户端 | 本地玩家 | `ClientMotionHandler.onPlayerTickPre`（`PlayerTickEvent.Pre`） | 收到 `stunt_motion` 后 `begin`；每 tick 取速度并设置水平 `deltaMovement`（保留 vy）；`MovementInputUpdateEvent` 只在移动帧锁 `jumping`；移动结束/STOP 恢复；同时客户端强制本地玩家潜行碰撞箱（`setForcedPose(CROUCHING)` + `refreshDimensions`，保存/恢复原 forced pose） |
| 服务端 | 非玩家实体 | `RollService.tickServerMotion`（由 `EntityTickEvent.Pre` 驱动） | 同样 `StuntMotion`；`directionInput` = `hasMovementIntent(actor)`（`Mob.getNavigation().isInProgress()`）；不动 AI 行走输入；仅设置水平 `deltaMovement` |
| 服务端 | 玩家 | 仅维护状态机（`CombatState.motion`），不驱动速度 | 玩家速度由本地客户端预测 |

非玩家碰撞箱：不修改（`Pose` 只对玩家改变尺寸）；步高对任意 `LivingEntity` 生效。
客户端其他被追踪玩家：`ClientPoseAnimations` 在姿态状态开始/结束（或超时清理）时强制/恢复潜行姿态，
保证旁观客户端看到的玩家碰撞箱与眼高一致。

## 5. 客户端姿态与广播

- `StuntPosePayload`（S2C）：`entityId`、`actionOrdinal`（0=ROLL, 1=DODGE, 2=END）、`variantOrdinal`、
  `durationTicks`、`dirX`、`dirZ`、`converted`。通过 `PacketDistributor.sendToPlayersTrackingEntityAndSelf(entity, payload)`
  发给所有能看到该实体的玩家（含本人）。
- 翻滚姿态包在**无敌帧开始**时发送（判定帧无动画）；闪避姿态包在转换时发送；结束时发送 `ACTION_END`。
- 客户端 `ClientPoseAnimations` 按实体 id 存 `PoseState`，超时（`durationTicks` 后）自动清理并触发 `onEnd`；
  向 `PoseAnimationApi` 监听器分发 `onStart/onEnd`。若闪避替换进行中的翻滚，先 `onEnd(ROLL)` 再 `onStart(DODGE)`。
- `ClientPoseCamera`：`ViewportEvent.ComputeCameraAngles` 里按当前 `PoseState.variant()`：
  `LEFT`/`RIGHT` 给屏幕倾斜 `±8°`（`CLOCKWISE_SIGN = -1` 抵消 `Camera` 的 `-roll`），`sin(π·p)` 包络；
  `SIDE` 不再有相机偏移。

## 6. 网络协议（版本 8）

| payload | 方向 | 字段 |
|---|---|---|
| `roll_request` | C2S | `dirX`, `dirZ`, `firstPressYaw` |
| `parry_request` | C2S | 无字段（按下沿） |
| `stunt_motion` | S2C | `mode`(0 start / 1 stop), `judgmentTicks`, `movingTicks`, `dirX`, `dirZ`, `extraSpeed`, `deltaT`, `deltaKPerTick`, `keepState` |
| `stunt_pose` | S2C（广播到追踪者+本人） | `entityId`, `actionOrdinal`, `variantOrdinal`, `durationTicks`, `dirX`, `dirZ`, `converted` |

- `mods` 与网络注册在 `ModPayloads.register`，协议版本 `"8"`。
- 客户端运动包只发给本地玩家自己（`PacketDistributor.sendToPlayer`）；AI 生物不接收运动包（服务端驱动）。
- `firstPressYaw` 是第一次按下翻滚键时的 yaw，用于闪避变体分类；`keepState` 表示闪避升级保留判定帧状态。

## 7. 对外 API

- `api.CombatApi`（服务端）：
  - `isActionActive(LivingEntity)`、`isDodging(LivingEntity)`、`isParryWindowOpen(LivingEntity)`；
  - `startRoll(LivingEntity entity, Vec3 dir)` / `startRoll(LivingEntity entity, Vec3 dir, float yawAtTrigger)`；
  - `openParryWindow(LivingEntity entity)`。
- `api.PoseAnimationHook` + `api.PoseAnimHooks`（服务端逻辑钩子）：
  `onRollStart(LivingEntity, Vec3, int)`、`onRollTick(LivingEntity, int, int)`、`onDodgeConverted(LivingEntity, Vec3, int)`、
  `onActionEnd(LivingEntity)`；`PoseAnimHooks.register(hook)`，调用带 try/catch 兜底。
- `api.client.PoseAnimationApi`（客户端动画接口）：
  - `register(Listener)`（`onStart(PoseState)` / `onEnd(PoseState)`）；
  - `activeState(Entity)`、`progress(Entity, partialTick)`；
  - `PoseState(entityId, action, variant, startTick, durationTicks, dirX, dirZ, converted)`，
    方法 `progress(currentTick, partialTick)`、`expired(currentTick)`、`direction()`、`hasDirection()`；
  - `PoseAction`：`ROLL`/`DODGE`；`PoseVariant`：`FORWARD`/`SIDE`/`FRONT`/`RIGHT`/`BACK`/`LEFT`（`byOrdinal` 越界回退 `FORWARD`）。

## 8. 构建与依赖

- 依赖硬前置 `evasionstuntcore`：构建时引用同级 P1 项目的构建产物（`*.jar`，排除 sources/javadoc），
  必须先构建 P1；运行时同时安装 P1。
- 数据包资源：`data/evasionandparrystunt/tags/damage_type/physical.json`、
  `tags/item/parry_weapons.json`、`tags/item/shield_sound_parry_items.json`；
  特效规格位于 P1 的 `data/evasionstuntcore/effects/*.json`；P2 声音重定向在 `assets/evasionandparrystunt/sounds.json`。
