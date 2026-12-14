# 配置与调试

## 1. 配置文件

运行时生成 `config/evasionandparrystunt-common.toml`（COMMON）。每个键都有中英双语注释；
修改保存后生效（部分需重新进入世界/重启）。`/evasionandparrystunt config` 可打印当前生效值。

### `[roll]`

| 键 | 默认 | 范围 | 说明 |
|---|---|---|---|
| `enabled` | `true` | | 是否启用翻滚 |
| `judgment_ticks` | `4` | 1..100 | 判定帧时长（不干预速度、无动画、受击可转闪避） |
| `invuln_ticks` | `12` | 1..100 | 无敌帧时长（动画 + 速度曲线 + 无敌） |
| `cooldown_ticks` | `10` | 0..400 | 冷却，从动作结束起算 |
| `extra_speed` | `0.25` | 0..8 | 速度曲线附加量（格/tick）：无敌帧首 tick = 判定帧结束速度 + extra |

### `[dodge]`

| 键 | 默认 | 范围 | 说明 |
|---|---|---|---|
| `enabled` | `true` | | 是否启用受击转化闪避 |
| `duration_ticks` | `16` | 1..100 | 闪避时长（全程无敌） |
| `extra_speed` | `0.8` | 0..8 | 闪避速度曲线附加量（触发前速度 + extra，线性衰减回触发前速度；无总位移上限） |
| `cooldown_ticks` | `4` | 0..400 | 闪避冷却 |

### `[ramp]`

| 键 | 默认 | 范围 | 说明 |
|---|---|---|---|
| `delta_t` | `5` | 1..12 | 斜率修正持续 tick（含触发 tick） |
| `delta_k` | `10.0` | 0..10000 | 斜率修正量，单位 **格/秒²**（内部除以 400 换为 格/tick²，默认即 0.025 格/tick²）；上升为 `斜率 - delta_k`，下降为 `斜率 + delta_k` |

### `[parry]`

| 键 | 默认 | 范围 | 说明 |
|---|---|---|---|
| `enabled` | `true` | | 是否启用弹反 |
| `window_ticks` | `8` | 1..100 | 窗口时长（从开窗起算） |
| `window_closes_on_success` | `false` | | 成功是否立即关窗；默认不关，窗口内多次命中都算 |
| `cooldown_ticks` | `4` | 0..400 | 窗口自然到期后的冷却（成功无冷却） |
| `spam_window_ticks` | `4` | 1..40 | 关窗后该刻数内再按视为乱按 |
| `penalized_window_ticks` | `4` | 1..100 | 乱按时下一次窗口的时长 |
| `durability_cost` | `2` | 0..100 | 弹反成功扣装备耐久 |
| `projectile_immunity_ticks` | `20` | 0..200 | 被弹反投射物对该弹反者的免疫时长 |

### `[parry_weapons]`

标签规则（仅主手武器；主手盾/副手盾优先）。数据标签 `#evasionandparrystunt:parry_weapons` 永远算一条 `allow_any`。

| 键 | 默认 | 说明 |
|---|---|---|
| `allow_any` | `["minecraft:swords"]` | 物品拥有其中任意一个标签即放行（或） |
| `allow_all` | `[]` | 物品必须拥有全部标签（与）；空列表关闭此路径 |
| `deny` | `[]` | 拥有其中任意一个标签即拒绝（优先于放行） |

`unbreakable` 物品不掉耐久；既无 `unbreakable` 又无 `damage` 组件的物品不能弹反。

### `[parry_counters]`

| 键 | 默认 | 范围 | 说明 |
|---|---|---|---|
| `stun_ticks` | `20` | 1..200 | 近战怪物被眩晕时长 |
| `weapon_disable_ticks` | `10` | 1..200 | 攻击玩家武器被禁用时长 |
| `deflect_speed_factor` | `0.6` | 0..5 | 偏转后保留速度比例（方向反向） |
| `deflect_spread_degrees` | `20.0` | 0..180 | 偏转附加随机偏航（±度） |

### `[input]`

| 键 | 默认 | 说明 |
|---|---|---|
| `roll_conflict_mode` | `"NONE"` | `NONE`=单按触发，`DOUBLE_TAP`=仅双击触发，`DISABLED`=关闭 |
| `double_tap_window_ticks` | `6` | 双击两次按下之间允许的最大刻数（仅 `DOUBLE_TAP` 模式） |

## 2. 数据标签

- `data/evasionandparrystunt/tags/damage_type/physical.json`：哪些伤害可被弹反取消（默认近战/弹射物等物理伤害）。
- `data/evasionandparrystunt/tags/item/parry_weapons.json`：可弹反主手武器（默认 `#minecraft:swords`），等价于配置 `allow_any`。
- `data/evasionandparrystunt/tags/item/shield_sound_parry_items.json`：哪些非盾牌物品弹反时使用盾牌音（默认 `minecraft:wooden_sword`）。

## 3. 调试命令

需要权限等级 2。`entity` 参数接受任意实体，非活体时报错。

```text
/evasionandparrystunt roll [dodge] [entity]   强制翻滚（可立即转闪避）——方向取目标视线方向
/evasionandparrystunt parry [entity]          强制开弹反窗口（仍需可用弹反装备）
/evasionandparrystunt state [entity]          打印动作/弹反/冷却/步高/无敌等状态
/evasionandparrystunt config                  打印当前生效的 roll/dodge/ramp/parry/counters/input 数值
/evasionandparrystunt curve [preSpeed]        按给定动作前水平速度打印翻滚与闪避速度曲线
```

## 4. 内置默认资源

- 状态效果：`evasionandparrystunt:stun`（女仆/怪物被弹反眩晕时可被 `/effect` 看到）。
- 音效事件：`evasionandparrystunt:parry_weapon`、`evasionandparrystunt:roll_end`、`evasionandparrystunt:dodge_end`；
  翻滚开始/闪避开始/盾与木剑弹反使用 P1 的 `evasionstuntcore:roll`、`evasionstuntcore:dodge`、`evasionstuntcore:parry`。
- 特效规格在 P1：`evasionstuntcore:effects` 下的 `roll_default`、`dodge_default`、`dodge_success`、`parry_default`、`parry_guard`。
