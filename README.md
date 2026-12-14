# EvasionAndParryStunt

`evasionandparrystunt` —— 建立在 **EvasionStuntCore（`evasionstuntcore`）** 之上的玩法模组：
翻滚、受击转化闪避、弹反，以及面向其它生物（女仆等 `LivingEntity`）的初步兼容。

- Minecraft **1.21.1**
- NeoForge **21.1.x**
- Java **21**

> `evasionstuntcore` 是硬依赖：它提供无敌帧机制、信号调度、特效/残影/破风渲染；
> 本模组只做触发、状态机、时长、位移、耐久、反制与姿态状态广播。运行时两个模组必须同时安装。

## 文档

开发者文档位于 [`docs/`](docs/)：

- [`docs/gameplay.md`](docs/gameplay.md) —— 玩法机制：翻滚（判定帧 + 无敌帧）、闪避转化、弹反、速度曲线与坡道、
  姿态变体、音效与特效
- [`docs/architecture.md`](docs/architecture.md) —— 代码架构：状态机、事件接线、网络协议、客户端预测与服务端驱动、对外 API
- [`docs/configuration.md`](docs/configuration.md) —— 配置项与默认值、数据标签、调试命令
- [`docs/compatibility.md`](docs/compatibility.md) —— 对任意生物（含 Touhou Little Maid 女仆）的支持现状与接入方式

## 玩法数值（默认）

| 动作 | 判定 | 无敌/时长 | 位移 | 冷却 |
|---|---|---|---|---|
| 翻滚 | 前 4 tick（不干预速度、无动画、可被受击转会闪避） | 12 tick | 速度曲线 `v_j + 0.25 → v_j`（线性；`v_j` 为判定帧结束时的水平速度） | 10 tick（动作结束起算） |
| 受击转化闪避 | —（由翻滚判定帧内受击触发） | 16 tick（全程） | 速度曲线 `v_b + 0.8 → v_b`（线性；无总位移上限） | 4 tick（动作结束起算） |
| 弹反 | 窗口 8 tick | — | — | 成功无冷却；窗口自然到期 4 tick |

- 位移判定（每个判定帧 tick）：`未在空中 && (按着方向键/有移动意图 || 水平速度 > 1e-4)`；
  AI 生物的“移动意图” = 寻路进行中（`Mob.getNavigation().isInProgress()`）。
  静止且无移动意图 → 原地侧身翻滚/闪避，不产生位移。
- 玩家翻滚全程强制潜行碰撞箱（0.6×1.5、眼高 1.27，服务端与客户端都强制）；步高全程 +1 格。
- 翻滚时只锁跳跃，其余移动输入保留；AI 生物在翻滚期间也保留自己的行走输入。
- 翻滚键默认左 Ctrl（`input.roll_conflict_mode = NONE`，单按触发；可选 `DOUBLE_TAP` / `DISABLED`）。
- 弹反：举盾或用可弹反武器按弹反键开窗；默认放行 `#minecraft:swords`，盾牌优先，标签与配置规则见
  [`docs/configuration.md`](docs/configuration.md)。弹反成功取消伤害、扣耐久、触发反制
  （近战怪物眩晕、玩家武器短时禁用、投射物偏转）。
- 所有时长/速度/窗口/标签规则均可配置或数据包修改；`/evasionandparrystunt config` 可核对生效值。

## 构建

依赖硬前置 **EvasionStuntCore**（先构建它；本模组构建时读取其构建产物，运行/开发环境会自动加入 classpath）。

```powershell
# 在 EvasionStuntCore 项目目录
gradle build --profile --console=plain
# 在 EvasionAndParryStunt 项目目录
gradle build --profile --console=plain
```

产物：`build/libs/evasionandparrystunt-<version>.jar`。开发任务：`runClient` / `runServer` / `runData`。

## 命令

```text
/evasionandparrystunt roll [dodge] [entity]
/evasionandparrystunt parry [entity]
/evasionandparrystunt state [entity]
/evasionandparrystunt config
/evasionandparrystunt curve [preSpeed]
```

`entity` 可为任意实体；非活体时报错。权限等级 2。

## 对外接口（概览）

- 服务端 API：`CombatApi.startRoll(LivingEntity, Vec3[, yawAtTrigger])`、`CombatApi.openParryWindow(LivingEntity)`、
  `CombatApi.isActionActive/isDodging/isParryWindowOpen(LivingEntity)`。
- 服务端逻辑钩子：`PoseAnimHooks.register(...)`（动作开始 / 每 tick / 闪避转换 / 结束）。
- 客户端动画接口：`PoseAnimationApi.register(listener)`、`PoseAnimationApi.activeState(entity)`、
  `PoseAnimationApi.progress(entity, partialTick)`；变体 `FORWARD` / `SIDE` / `FRONT` / `RIGHT` / `BACK` / `LEFT`。
  动作期间玩家碰撞箱/眼高与相机倾角由本模组处理，接入方不要再改动。
- 本模组**不渲染**姿态动画，只广播状态（动作、变体、时长、方向、是否由翻滚转化）。

## 其它生物与女仆

翻滚/闪避/弹反的核心逻辑、命令与 API 已对任意 `LivingEntity` 生效，包括：服务端速度曲线驱动、
判定帧受击转闪避、弹反窗口/耐久/反制/投射物偏转、P1 特效广播、残影（通过实体自己的渲染器半透明绘制）。
**女仆 AI（何时翻滚、何时弹反）尚未实现**，接入点与注意事项见 [`docs/compatibility.md`](docs/compatibility.md)。

## 数据包可改

- `data/evasionandparrystunt/tags/damage_type/physical.json` —— 哪些伤害算“物理”（可被弹反取消）
- `data/evasionandparrystunt/tags/item/parry_weapons.json` —— 哪些主手物品算“可弹反武器”
- `data/evasionandparrystunt/tags/item/shield_sound_parry_items.json` —— 哪些非盾牌物品用盾牌弹反音
- 特效规格位于 P1 的 `data/evasionstuntcore/effects/`（`roll_default` / `dodge_default` / `dodge_success` / `parry_default` / `parry_guard`）

## 音效（可在资源包 `sounds.json` 替换，不必重新编译）

| 时刻 | 事件 id | 默认原版音源 |
|---|---|---|
| 翻滚无敌帧开头 | `evasionstuntcore:roll` | `minecraft:entity.generic.small_fall` |
| 翻滚结束 / 闪避无敌结束 | `evasionandparrystunt:roll_end` / `evasionandparrystunt:dodge_end` | `minecraft:entity.generic.big_fall` / `minecraft:entity.generic.small_fall` |
| 闪避开始 | `evasionstuntcore:dodge` | `minecraft:entity.player.attack.sweep` |
| 弹反（盾牌 / 木剑） | `evasionstuntcore:parry` | `minecraft:item.shield.block` |
| 弹反（其它武器） | `evasionandparrystunt:parry_weapon` | `minecraft:block.anvil.land` |
