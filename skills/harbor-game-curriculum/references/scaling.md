# 批量生产与留出

所有命令默认从 MindustryHarbor 根目录执行。技能装在别处时修改脚本路径。每项保留父状态、来源、玩家接口版本、信号和能力标签、所有候选参数、拒绝理由和复现入口。选择阶段和认证阶段分开。

```sh
S=skills/harbor-game-curriculum
python3 -B "$S/scripts/audit_plan.py" "$S/assets/proposal.json"
python3 -B "$S/scripts/plan_cases.py" "$S/assets/families.json"
python3 -B "$S/scripts/review.py" all
```

## 当前项目入口

运行 `python3 -B skills/harbor-game-curriculum/scripts/check_rollouts.py` 复核九局数据。设计、实装、引擎验证和人工审批分开记录。候选参数不会自动改写题目。项目使用方式见[管线说明](../README.md)。

## 先查上一批，再开新题

在项目根目录执行。第一条读取审批登记和候选索引。第二条用 D02 原题卡演示重复检测，应命中自身。实际使用时换成未登记的设计草稿。两条都只读本地文件。

```sh
python3 -B skills/harbor-game-curriculum/scripts/compare_tasks.py
python3 -B skills/harbor-game-curriculum/scripts/compare_tasks.py --card skills/harbor-game-curriculum/assets/cards/D02.json
```

- `approved` 与 `candidate` 分别指已批准和已绑定的待审题。按完整目录名匹配，已晋级任务留下的历史绑定不重复计数。`unbound` 展示缺少结构化题卡的早期候选，必须读题面。另列 `control` 防止把已有对照包装成新题。查看生成的候选队列，批内也按[相同标准](boundary.md)互查。
- `conflicts` 标出编号、设计来源标识、决策键、相同的决策或区分判据、运行时摘要等明确冲突。已收录家族仍可生成同源练习。`signals` 提醒复核同图、同能力、同证据、同决策链或数字替换。不能按命中数打新颖性分，也不能把没有提示当成通过。脚本无法可靠判断同义改写。
- 草案审阅后再绑定实现。保留同批其他设计的比较记录。只做变体时写明父题、改动及复验结果，不占独立题编号。

## 先设计后生成

在 contract 中填写 [difficulty_plan](difficulty.md)，用同一套条件审阅同族的每个实装变体。静态参数、题面长度或敌军数量都不能给候选贴上已验收的难度标签。

每个族必须写 contract。primary 对应[能力表](capabilities.md)的编号，decision_key 标识需要解决的判断，anchors 指向已核查局号或干预。origin 说明来自何种重构，invariant 写保留不变的关系，new_decision 写相对最近题目的增量，chain 描述决策、反馈和后续代价，counterexample 给反例，limitation 限定结论。单一参数试验与组合参数试验都标成 probe。先通过[独立题边界](boundary.md)的人工审阅，才能手工落实完整关卡。

以 [families.json](../assets/families.json) 为例。给每个族一个稳定 id、父谱系 lineage、交接前缀标识 prefix、地图、集合 split、证据和能力。描述发令前能看到什么 feedback、行动取舍 decision、反向条件 opposite、训练验收 measure、混淆风险 risk、至少两条开局策略 strategies。示例中的设计族均属于 train，设计队列可保留已经实装的来源，如 passage 对应 D02。实际进度查当前登记，不可宣称有留出实测。

- base 为完整的设计参数。axes 每项列可替换值和变动理由。每次先出母例与单因素，再只展开 interactions 中指定的二元组合，用 max_per_family 限总量。物料账本 opening_costs 与策略顺序一致，每个字段对应 base 中的某种独立库存。exclusive 要求不能同时支付全部开局。示例第三族的统一预算单位只是演示，不可代替铍、硅、钨各自的库存与实际配送。
- 构造具体任务前，将 prefix 换成真实前缀摘要，lineage 覆盖同图相近通道、起始存档、干预分支、坐标镜像和复用的动作片段。先分组再筛选。尽量保留整张官图、未见故障组合及对立策略用于验证。算法限制相同谱系或前缀跨集，人工还要检查相似布局与行为重复。改名字不等于独立。未见地图评测不得使用训练图。
- 参数语义必须有引擎映射。每个字段追溯到建图器、交接命令或关卡配置，核对清单哈希与公开战报实际发生预期变化。改动检查候选的合法地形、施工权限、材料表、攻击单位路径、敌袭实际接敌时刻与终局。若同一引擎状态可由多个参数得到，只留一个。
- 输出 `design_only`。脚本仅筛除同起点重复和明显不合适的开局库存，同时检查分组。它不判断有解，不生成 Harbor 目录。首先用单因素确定主因，再处理交互项。将拒绝的参数连同原因保存，禁止以已生成候选数充抵训练题数。

## 落地与复用

- 母题保持冻结。以 [D01](../assets/cards/D01.json) 为例，先比较两种完整解，再用 wait、redirect_128s、redirect_136s 的命令复验第一轮的纠偏时点。其他地图需适配加载器和判分。
- 将通过的实例冻结成独立 Harbor 目录，提供 instruction.md、task.toml、environment、solution、tests。玩家只拿题面与合法接口。将对照、原生回执、研究脚本和生成器放在玩家不可访问的位置。原生会话不得直接转成模仿或偏好数据。新介入样本只作为设计者策略。
- 容器必须通过真实游戏 API 推进。构建摘要应包含地图、引擎、规则、初态与判分依赖。每局使用独立实例和干净目录。缓存命中需核对完整策略、输入和构建版本。复核时另起一局，不能复用相同日志当重跑。
- 依次完成[逐题验收](acceptance.md)。若两个满分脚本共享关键策略，先找另一条路线、资源优先级、时序或部队分配，再调整非关键约束，保留原干预证据。对照题、随机种子和坐标偏移只计变体。
- 运行授权内的强基线后再调整训练采样比例。优先选择存在改进空间且奖励能区分错法的实例，保留少量基础纠错和难综合题，观察训练曲线再改配比。长期全零、稳定满分和高度重复的家族分别做诊断、回归测试或降采样。
