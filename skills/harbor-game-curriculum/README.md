# 从对局失误构建长程训练题

[技能入口](SKILL.md) · [九局评测](../../rollouts/README.md) · [能力诊断表](references/capabilities.md) · [训练题](../../train_tasks/) · [验收规程](references/acceptance.md)

一条训练样本要回答一个可检验的问题。以 D01 为例，玩家收到突破预警后，还能等多久才必须调兵？只看击杀数会漏掉关键差别。三组行动都能歼灭首轮 22 名来敌，原厂能否保住取决于改令时刻。

| 第一次改令 | 第 176 秒的北厂 / 南厂生命 | 终局得分 | 复验标识 |
|---|---:|---:|---|
| 保持原部署 | 0 / 0 | 0.59 | `wait` |
| 第 128 秒回撤拦截 | 68 / 852 | 0.65 | `redirect_128s` |
| 第 136 秒回撤拦截 | 0 / 0 | 0.59 | `redirect_136s` |

每个改令分支只改原序列中的一个批次。第 128 秒仍来得及，第 136 秒已太迟。这个结论限于给定部署和路线。保住首轮资产后，还要让参战护卫跨线支援并守住原核。两套完整策略 `exchange` 和 `reserve` 各得 1.00。查看[题面](../../train_tasks/d01-countermarch/instruction.md)、[设计判据](assets/cards/D01.json)和[校准指令](assets/calibration/D01.json)。

## 在仓库根目录复验

使用 Python 3.11 或 3.12。下列脚本只需标准库。第一组命令不需要 Docker、模型或 API 密钥。

```sh
python -B skills/harbor-game-curriculum/scripts/check_rollouts.py
python -B skills/harbor-game-curriculum/scripts/compare_tasks.py
python -B skills/harbor-game-curriculum/scripts/audit_plan.py skills/harbor-game-curriculum/assets/proposal.json
python -B skills/harbor-game-curriculum/scripts/plan_cases.py skills/harbor-game-curriculum/assets/families.json
python -B skills/harbor-game-curriculum/scripts/review.py all
```

1. `check_rollouts.py` 核验九局的 72 个文件、ATIF 步序与工具返回、指令、视频定位及终局时钟。加 `--decode` 后调用本机 ffprobe 解码统计帧数。九段视频按游戏时间播放，查询、推理与网络等待不推进游戏。公开范围见[脱敏说明](../../rollouts/README.md#公开范围)。
2. `compare_tasks.py` 列出保留的决策。加 `--card skills/harbor-game-curriculum/assets/cards/D02.json` 可检查已知重复，D02 应命中自身。没有命中时仍需测试旧策略能否直接迁移。
3. `audit_plan.py` 检查[提案例子](assets/proposal.json)的证据引用、前置条件、动作与奖励预算。`plan_cases.py` 读取[设计族](assets/families.json)和[官方地图索引](references/official-sectors.json)，输出 23 项待审设计和 2 项拒绝记录。参数组合只用于校准。
4. `review.py all` 逐题检查实际运行文件、题卡、命令摘要、解法差异和控制组。正式题的 109 组指令包括多解、重复、空操作、简单策略、近失误、干预及每题一次 Kimi 试跑。只有加 `--replay` 才会重新执行引擎。

### 用真实引擎复验

需要 Docker 和 linux/amd64 支持。首次运行会拉取[按摘要固定的镜像](../../docker/README.md)。每次只向断网容器的标准输入发送游戏指令。运行期间无需模型服务。

```sh
python -B skills/harbor-game-curriculum/scripts/review.py D01 --replay --case redirect_128s
python -B skills/harbor-game-curriculum/scripts/review.py D01 --replay
python -B skills/harbor-game-curriculum/scripts/review.py all --replay
```

第一条只核一组指令。第二条重放 D01 的全部 11 组，逐一比对指令、公开战报、状态、终局和分项的 SHA-256。随后检查同一开局、同前缀、改令前可见线索、目标与非目标状态及去掉通关奖励的分差。第三条按顺序覆盖十题，耗时较长。启动新的 Harbor 标准解试次可另运行 `python tools/oracle.py d01`。

## 十题对应的决策

每个题号链接到决策、干预时点和判定规则。**Kimi 每题只实测一局**。主考点按指定检查批次判断。未进入表示先修条件未满足，不能据此断言主能力失效。下表分数用于检查训练信号，尚无训练后实验。

| 题卡 | 主要判断 | 地图 | 批次上限 | Kimi | 主考点 | 指令 |
|---|---|---|---:|---:|---|---|
| [D01](assets/cards/D01.json) | C05 预判突破与拦截时机 | Stronghold | 34 | 0.59 | 未达成 | [11 组](assets/calibration/D01.json) |
| [D02](assets/cards/D02.json) | C04 穿越火力区与接应 | Stronghold | 28 | 0.25 | 未达成 | [11 组](assets/calibration/D02.json) |
| [D03](assets/cards/D03.json) | C12 远征与多次轮防间的预备队 | Peaks | 40 | 0.18 | 未达成 | [12 组](assets/calibration/D03.json) |
| [D04](assets/cards/D04.json) | C02 区分供料缺口与冗余线路 | Peaks | 40 | 0.78 | 达成 | [11 组](assets/calibration/D04.json) |
| [D05](assets/cards/D05.json) | C13 续攻与保存重型机群 | Siege | 40 | 0.77 | 达成 | [11 组](assets/calibration/D05.json) |
| [D06](assets/cards/D06.json) | C06 错峰出发与同步破哨 | Stronghold | 32 | 0.18 | 未进入 | [10 组](assets/calibration/D06.json) |
| [D07](assets/cards/D07.json) | C01 多趟运输的期限与返航 | Siege | 108 | 0.17 | 达成 | [10 组](assets/calibration/D07.json) |
| [D08](assets/cards/D08.json) | C08 主动识别目标与避免误伤 | Peaks | 28 | 0.34 | 达成 | [10 组](assets/calibration/D08.json) |
| [D09](assets/cards/D09.json) | C03 多期陆空配给与机会成本 | Peaks | 86 | 0.20 | 未达成 | [13 组](assets/calibration/D09.json) |
| [D10](assets/cards/D10.json) | C10 试探信号与提前部署 | Peaks | 33 | 0.78 | 达成 | [10 组](assets/calibration/D10.json) |

## 扩展题库

- **从第一处可纠正的决定入手。** 在[对局实例](references/cases.md)中找到当时可见的信息和至少一种竞争解释。区分模型发出的命令、引擎受理、单位到场和实际命中。录像只供复盘。
- **保留要学的关系。** 写清看见什么、何时需要选、什么回执应触发调整，以及后续哪个战果能区分策略。按[机制与场景](references/design.md)选择母题变体、重构战役或[其他官图](references/sectors.md)。变化只增加压力时，归为同源变体。
- **校验独立性与难度。** 用[独立题边界](references/boundary.md)和[批量设计](references/scaling.md)审阅最近题目的旧策略。固定前缀和后续动作，只改一个可执行批次。让同一路线在相反条件下暴露代价。检查简单策略、先修阻塞和密集分差，见[难度标准](references/difficulty.md)。
- **实现并验收。** 作者编写关卡、玩家指令与独立判分，使用真实引擎验证至少两个不同策略、确定性重放、失败部分分和防篡改。按[实测后筛选](references/screening.md)分开记录主考点和最终胜负。新构建不得沿用旧分数。每个谱系放入同一数据划分。

## 数据边界

公开题卡的 `checks` 来自冻结回执。`gain_cents` 为单批修正带来的非通关分差，`linked_cents` 只统计与本题主考点直接关联的分项。`pilot` 保留同一构建的模型统计。校准文件仅含游戏命令与五项摘要，无客户端会话、密钥或开发机路径。重放可验证行动后果，无法独立证明行动由哪个模型产生。

`audit_runs.py` 和 `screen_pilots.py` 供持有完整 Harbor 作业、负例回执和原始试跑的作者使用。它们还检查独立容器、原始会话与回执的关联。公开题卡不含本机作业索引，请用 `review.py` 复验。技能、校准答案与角色外的判分状态均不得挂载到玩家容器。
