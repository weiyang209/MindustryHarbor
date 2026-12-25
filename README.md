# Mindustry Harbor

在一张有战争迷雾的地图上，怎样让后方新造出的部队及时赶到第二座敌堡？这套长程 Agent 评测把侦察、生产、调兵与防守放在同一条游戏时间线上。一次调度失误可能在几分钟后才显出代价。

[技术报告（PDF，22 页）](MindustryHarbor-Technical-Report.pdf) · [评测题面](eval_tasks/stronghold-mobilization/instruction.md) · [九局轨迹与视频](rollouts/README.md) · [十道训练题](#训练题) · [RL 数据管线](skills/harbor-game-curriculum/) · [公开 Docker 镜像](https://huggingface.co/containers/wei-1-yang/mindustry-harbor) · [镜像使用说明](docker/README.md) · [源码与许可](THIRD_PARTY/README.md)

| 游戏引擎 | 评测框架 | 环境 | 观测 | 判分 |
|---|---|---|---|---|
| Mindustry v160.7 | Harbor 0.31.0 | Docker Linux/amd64 | 受迷雾限制的结构化战报和局部地图 | 独立引擎重放，0～1 连续奖励 |

## 查看实测结果

[九局实测索引](rollouts/README.md) 提供三种模型各三局的脱敏 Harbor 轨迹、逐条操作、完整游戏战报、自动判分和对应 MP4。九局都攻破过东南堡，完整通过 0/9。

| 模型 | 原生客户端 | 三局得分 | 均分 |
|---|---|---|---:|
| GPT-6.3 Astra | Codex | 0.483355 · 0.462217 · 0.463436 | 0.469669 |
| Claude Fable 5.2 | Claude Code | 0.540695 · 0.507283 · 0.488028 | 0.512002 |
| Kimi K3.1 Pro | Kimi Code | 0.471387 · 0.484338 · 0.473373 | 0.476366 |

普通克隆包含全部九段 MP4，视频合计约 776 MiB。只需要运行题包时，可以用下面的命令跳过历史视频与轨迹目录。后续安装步骤相同。

```sh
git clone --filter=blob:none --sparse https://github.com/weiyang209/MindustryHarbor.git
cd MindustryHarbor
git sparse-checkout set docker eval_tasks train_tasks tools replays src skills THIRD_PARTY
```

## 选择运行方式

| 目的 | 入口 | 是否调用模型 |
|---|---|---|
| 验收题包和标准解 | `python tools/oracle.py eval` | 否 |
| 复核九局历史得分和分项 | `python tools/replay.py all --details` | 否 |
| 检查原生客户端与游戏的连接 | `python tools/evaluate.py --profile kimi --smoke` | 否，使用本地测试回复 |
| 用自己的 API 重新评测 | [模型接入与复核说明](RUN_MODELS.md) | 仅显式指定 `--live` 时调用 |

[九局索引](replays/index.json)记录实际模型名、客户端版本、回合数、游戏指令数、分数和校验值。可以不持有原模型的访问权限，直接用游戏引擎复核结果。重新调用模型将产生新的决策和成绩。

## 快速验证

从官方战役中盘开始跑一局标准解。需要 Python 3.12、Git、Docker 和 Compose 插件。首次运行需联网安装依赖、拉取相应的公开镜像。游戏推进与判分期间容器断网。以下命令不调用任何付费模型，无需密钥。

### macOS 与 Linux

```sh
git clone https://github.com/weiyang209/MindustryHarbor.git
cd MindustryHarbor
python3.12 -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
python tools/oracle.py eval
```

### Windows PowerShell

使用支持 Linux 容器的 Docker Desktop，在本机 NTFS 目录下操作。脚本直接调用 Docker CLI。

```powershell
git clone https://github.com/weiyang209/MindustryHarbor.git
Set-Location MindustryHarbor
py -3.12 -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
.\.venv\Scripts\python.exe tools\oracle.py eval
```

成功时会看到 `PASS eval  reward=1.000000` 和本次判分目录。核查 `reward.txt`、`breakdown.json`、`commands`、`frames`、`states` 和 `final` 即可追溯得分。每次运行保留独立的 `jobs/` 目录。Oracle 是随题提供的脚本策略，和模型实测分开统计。

| 命令 | 用途 |
|---|---|
| `python tools/oracle.py --check` | 本地核对 11 份任务的题面、运行时和镜像引用，不启动 Docker |
| `python tools/oracle.py d09` | 单独验收 D09，可将编号换为 d01 至 d10 |
| `python tools/oracle.py all` | 依次验收 Eval 和十道训练题 |
| `python tools/verify_build.py` | 可选，使用 JDK 21 在临时目录重编译源码并逐字节对照 |

脚本依据 [镜像清单](docker/images.json) 生成临时任务目录，固定全部服务的版本。也可在原任务目录直接使用 Harbor 构建环境。以下为已激活虚拟环境后的 macOS 和 Linux 示例。

```sh
export DOCKER_DEFAULT_PLATFORM=linux/amd64
harbor run -p eval_tasks/stronghold-mobilization -a oracle -n 1 -k 1 --max-retries 0
```

如在外接 exFAT 盘上遇到权限错误，请将仓库克隆到支持 Unix 可执行位的目录，例如 APFS 或 ext4。Apple Silicon 需要 Docker 能运行 linux/amd64 容器。

## 评测场景

[晶石要塞 · 战时动员](eval_tasks/stronghold-mobilization/instruction.md) 是一次限时中盘接管。固定存档内，四处军工设施存在缺料或供氢缺口。玩家要在 600 秒游戏时间内恢复生产、扩充二级地面部队、抵御两次突击、攻占两座敌堡。敌人能够重建核心。双堡目标达成后还有 60 秒自动守核验收。

玩家可以用 `game look`、`game view`、`game inspect` 调查战况。查询和模型思考时游戏暂停。每批至多提交 12 条同步指令，每批推进 8 秒，一共最多 75 批。训练题各自规定行动预算。一次 Harbor 试次包含多次游戏交互，模型请求次数与游戏批次分开计算。

| Eval 得分 | 检查依据 |
|---|---|
| 0.07 | 指定军工设施补齐物料、重构厂实际运转 |
| 0.08 | 新增部队数量、出兵时机与持续生产 |
| 0.15 | 两波突击的击退情况与原始核心余血 |
| 0.50 | 两座敌堡的摧毁记录、终局损血与是否重建 |
| 0.20 | 验收期结束时原核仍在，敌堡未重建 |

完整通关按[题面中的达标条件](eval_tasks/stronghold-mobilization/instruction.md#判分与结束)直接得 1.00，部分完成最高 0.99。训练题各有独立的目标与分项奖励。

## 训练题

[训练数据构建技能](skills/harbor-game-curriculum/)展示如何从九局中的具体失误定位考点、设计同一初态下的对照并筛选难度。十张题卡附 109 组可重放的游戏指令。可用 `python -B skills/harbor-game-curriculum/scripts/review.py D01 --replay` 复核改令时间如何影响两座工厂的存活，无需模型密钥。

针对评测轨迹中的失误，保留跨阶段的时间、资源和兵力约束，分别改变需要做出决策的场景。三张地图来自 Mindustry 官方战役，任务对初始军力、工事、物资、触发事件和目标做了定制。下表列出可下达指令的批次上限。

| 任务 | 地图 | 批次 | 关键决策 |
|---|---|---:|---|
| [D01 南北驰援](train_tasks/d01-countermarch/instruction.md) | Stronghold | 34 | 主攻方向改变时，何时从入口撤回两座工厂 |
| [D02 越岭接应](train_tasks/d02-ridge-passage/instruction.md) | Stronghold | 28 | 两支部队如何穿越火力区、会合并带回有效兵力 |
| [D03 远征与轮防](train_tasks/d03-reserve-long/instruction.md) | Peaks | 40 | 限时攻堡时，哪些部队必须留守本部 |
| [D04 七铍抢修与四次防御](train_tasks/d04-routing/instruction.md) | Peaks | 40 | 有限建材下，先修哪条供应链才能及时出兵 |
| [D05 续攻与保全重型机群](train_tasks/d05-contact/instruction.md) | Siege | 40 | 如何在敌方修复前续攻，并保留重型机回防 |
| [D06 双哨合击](train_tasks/d06-pincer/instruction.md) | Stronghold | 32 | 行程和拆哨时间不同的两队何时分别出发 |
| [D07 最后一条空桥](train_tasks/d07-airlift/instruction.md) | Siege | 108 | 一架运输机如何兼顾多仓放行时间、返航和护航 |
| [D08 迷雾辨袭](train_tasks/d08-scout/instruction.md) | Peaks | 28 | 情报不足时如何识别真目标并避免误伤仓库 |
| [D09 空袭与战时配给](train_tasks/d09-counterstrike/instruction.md) | Peaks | 86 | 当前修墙支出是否会挤占第三期动员所需的钨 |
| [D10 无线电静默](train_tasks/d10-signals/instruction.md) | Peaks | 33 | 如何设计早期试探，从信号推断后续袭击路线 |

## 隔离与复核

1. Harbor 在玩家容器中以 `player` 身份执行操作。游戏请求经共享目录里的 Unix 套接字发往引擎，目录对玩家只读。
2. 引擎在独立容器中保存真实指令、状态和战报。玩家无法通过游戏接口上传存档或指定自己的得分。
3. 独立判分容器从固定初态重放指令。指令、战报、状态和终局都必须一致，才能写入 `/logs/verifier/reward.txt`。实现见 [Eval 判分脚本](eval_tasks/stronghold-mobilization/tests/test.sh)。
4. 正式模型评测只应提供题面和玩家接口。请勿将仓库根目录、标准解、其他对局、判分文件或 Docker 套接字挂入玩家容器。公开的标准解供评审验证可行性。

## 代码导航

- [eval_tasks/](eval_tasks/) 和 [train_tasks/](train_tasks/) 提供完整 Harbor 任务。每题都有 `task.toml`、题面、环境、独立测试和标准解。
- [Eval 引擎源码](eval_tasks/stronghold-mobilization/environment/engine/) 与 [训练题引擎源码](src/) 包含观测裁剪、事件推进、指令校验和判分逻辑。每题的玩家客户端在 `environment/Client.java`。
- [docker/](docker/) 记录 Hugging Face 上的 23 个镜像及其内容摘要。只运行一题时使用一个共享玩家镜像和该题的引擎、判分镜像。
- [tools/](tools/) 提供标准解验收、模型评测、指令重放和源码复编译检查。已打包的游戏运行时可直接使用，常规运行不需要安装 Java。
