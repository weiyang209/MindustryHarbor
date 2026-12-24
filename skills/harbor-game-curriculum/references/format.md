# 提案 JSON 的可选交换格式

使用 UTF-8。此处描述静态设计，不是 Harbor 的运行配置。静态检查器不假设特定游戏规则，也不连接引擎。

- 根对象包含 `phase` 取 `proposal`、正整数 `expected_count`、`evidence` 数组和 `tasks` 数组。
- 证据项字段为 `id`、`grade`、`source`、`window`、`observation`、`limit`。其中 `grade` 可为 `controlled` 条件对照、`observed` 实测现象或 `hypothesis` 待证假设。`source` 记录审阅者可以复查的相对路径或引用。
- 题卡基础字段为 `id`、`title`、`skill`、`evidence` 证据 ID 列表、`prerequisites` 先修题 ID 列表、`start`、`visible`、`decision` 和 `win`。开局不得已经满足胜利条件。
- `budget` 包含 `steps`、`seconds_per_step`、`commands`、`guard_seconds`。本格式用于一批推进消耗一条命令且有固定步长的游戏。若采用其他时钟，应同时调整字段和对应校验。
- `partial` 为得分项数组，每项含正数 `weight` 与 `condition`。支持纯二元题使用空数组。此格式约定成功得 1 分，其余得分由非负分项组成，上界严格小于 1。`fail_rule` 给出死亡、提交或失败时是否还有部分分。若另有计分协议，优先服从原协议。
- `strategies` 给出一种或多种待验证的策略。`near_miss`、`noop`、`abuse` 分别说明近失误、空操作与投机方式的预期表现。`axes` 为变体因子列表，`holdout` 写出留出逻辑，`telemetry` 写出待核验事件和需新增的观测或判分能力。
- 审核器只核对字段、引用、依赖图、部分分上界、简单重复与预算自洽。它无法判定自然语言描述能否实现，无法识别所有语义重复，也不会替代引擎复验。
