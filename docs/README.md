# EvasionAndParryStunt 开发者文档

本目录面向参与开发或集成本模组的开发者，介绍玩法机制、代码架构、配置项与对外接口。
本目录中的文档不引用任何本地路径或本地文档文件名。

- 环境：Minecraft 1.21.1 / NeoForge 21.1.x / Java 21
- mod id：`evasionandparrystunt`
- 硬依赖：`evasionstuntcore`（P1，提供无敌帧机制、信号与视觉特效框架）

## 文档索引

| 文档 | 内容 |
|---|---|
| [gameplay.md](gameplay.md) | 玩法机制：翻滚、受击转化闪避、弹反、坡道规则、姿态变体、音效与特效 |
| [architecture.md](architecture.md) | 代码架构：包结构、状态机、挂载点、网络协议、客户端预测与服务端驱动、对外 API |
| [configuration.md](configuration.md) | 配置项与默认值、数据标签、调试命令 |
| [compatibility.md](compatibility.md) | 对任意生物（含 Touhou Little Maid 女仆）的支持现状与接入方式 |

## 快速说明

- **翻滚**：单按翻滚键（默认左 Ctrl，默认 `roll_conflict_mode = NONE`）开始动作。
  动作由「判定帧 + 无敌帧」两段组成：判定帧内不干预速度、无动画；无敌帧内无敌并沿速度曲线位移。
- **闪避**：翻滚的判定帧内受到**其他活体**的伤害时，本次翻滚转为 16 tick 全程无敌的闪避，
  触发的那次伤害被取消（闪避优先于弹反）。
- **弹反**：举盾或手持可弹反武器时按弹反键开窗（默认 8 tick）；窗口内被物理伤害命中则取消伤害、
  扣耐久、触发反制（近战怪物眩晕、玩家武器短时禁用、投射物偏转）。
- **任意生物**：核心逻辑与命令已泛化到 `LivingEntity`（见 [compatibility.md](compatibility.md)）；
  玩家与 AI 生物的差异只在输入、客户端预测与潜行碰撞箱几处。
- **动画**：模组本身不渲染玩家/生物的姿态动画，只提供客户端状态接口 `PoseAnimationApi`
  与姿态变体/进度（渲染由模型/动画项目消费）。

## 常用命令

```text
/evasionandparrystunt roll [dodge] [entity]
/evasionandparrystunt parry [entity]
/evasionandparrystunt state [entity]
/evasionandparrystunt config
/evasionandparrystunt curve [preSpeed]
```
