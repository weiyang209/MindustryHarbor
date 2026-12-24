# 晶石要塞 · 九局实测

[评测题面](../eval_tasks/stronghold-mobilization/instruction.md) · [复核或重新评测](../RUN_MODELS.md) · [原始游戏指令](../replays/) · [文件校验值](SHA256SUMS)

同一初态、同一规则，每个模型独立运行三局。九局都攻破过东南堡，均未完成双堡与守核验收。Astra 均分 0.469669，Fable 均分 0.512002，Kimi 均分 0.476366。

## 逐局查看

点击 MP4 链接后，可在 GitHub 文件页选择 **Download raw file** 下载。克隆仓库也会得到全部九段视频。下载后可用本地播放器查看。

| 对局 | 得分 | 模型响应 | ATIF Agent 步 | 游戏指令 | 轨迹与判分 | 视频 |
|---|---:|---:|---:|---:|---|---|
| astra-01 | 0.483355 | 48 | 48 | 114 | [ATIF](astra-01/trajectory.json) · [时间轴](astra-01/actions.tsv) · [分项](astra-01/breakdown.json) | [MP4 · 76.1 MiB](astra-01/replay.mp4) |
| astra-02 | 0.462217 | 46 | 46 | 103 | [ATIF](astra-02/trajectory.json) · [时间轴](astra-02/actions.tsv) · [分项](astra-02/breakdown.json) | [MP4 · 84.2 MiB](astra-02/replay.mp4) |
| astra-03 | 0.463436 | 37 | 37 | 117 | [ATIF](astra-03/trajectory.json) · [时间轴](astra-03/actions.tsv) · [分项](astra-03/breakdown.json) | [MP4 · 72.1 MiB](astra-03/replay.mp4) |
| fable-01 | 0.540695 | 138 | 137 | 367 | [ATIF](fable-01/trajectory.json) · [时间轴](fable-01/actions.tsv) · [分项](fable-01/breakdown.json) | [MP4 · 96.1 MiB](fable-01/replay.mp4) |
| fable-02 | 0.507283 | 151 | 150 | 284 | [ATIF](fable-02/trajectory.json) · [时间轴](fable-02/actions.tsv) · [分项](fable-02/breakdown.json) | [MP4 · 90.0 MiB](fable-02/replay.mp4) |
| fable-03 | 0.488028 | 141 | 140 | 481 | [ATIF](fable-03/trajectory.json) · [时间轴](fable-03/actions.tsv) · [分项](fable-03/breakdown.json) | [MP4 · 91.2 MiB](fable-03/replay.mp4) |
| kimi31-pro-01 | 0.471387 | 101 | 101 | 194 | [ATIF](kimi31-pro-01/trajectory.json) · [时间轴](kimi31-pro-01/actions.tsv) · [分项](kimi31-pro-01/breakdown.json) | [MP4 · 94.2 MiB](kimi31-pro-01/replay.mp4) |
| kimi31-pro-02 | 0.484338 | 98 | 98 | 136 | [ATIF](kimi31-pro-02/trajectory.json) · [时间轴](kimi31-pro-02/actions.tsv) · [分项](kimi31-pro-02/breakdown.json) | [MP4 · 88.1 MiB](kimi31-pro-02/replay.mp4) |
| kimi31-pro-03 | 0.473373 | 105 | 105 | 226 | [ATIF](kimi31-pro-03/trajectory.json) · [时间轴](kimi31-pro-03/actions.tsv) · [分项](kimi31-pro-03/breakdown.json) | [MP4 · 83.7 MiB](kimi31-pro-03/replay.mp4) |

模型响应数按推理服务返回的完整响应统计。ATIF Agent 步按 Harbor 记录的代理步骤统计，客户端可在上下文压缩等操作时产生额外请求。一次工具调用也可以发出多条游戏指令。游戏仅在提交动作批次或结束操作时推进。

## 如何对照轨迹和画面

以 [Kimi 第 1 局](kimi31-pro-01/) 为例，打开 `actions.tsv` 找到游戏指令编号 `request`、所在批次 `batch` 和对应的视频秒数 `video_s`。在 `frames.txt` 中搜索同一条 `REQUEST` 即可看到游戏回复。用 `trajectory.json` 对照模型收到的工具回显。`states.txt`、`final.txt`、`breakdown.json`、`reward.txt` 分别记录过程状态、终局、奖励分项和总分。

视频从经过校验的游戏场景流离线渲染。每段 1600 × 900，20 帧/秒，共 3099 帧，时长 154.95 秒。以 4 倍速呈现 600 秒游戏进程，包含开局和终局停留。模型思考和网络等待期间游戏暂停，这些等待时间不计入视频。取景为评审视角，包含批次、指令、交战和核心状态。模型的实际输入为受迷雾限制的结构化战报。八段保留验收成片原始字节，`fable-03` 为适应单文件大小限制重新编码，帧数、时长和分辨率保持不变。

## 公开范围

`trajectory.json` 是从对应试次的 Harbor ATIF v1.7 逐步导出的脱敏副本。保留原始步骤顺序、题面、可见回复、工具调用与返回、各步可用的 token 计数。会话和工具调用标识已重新编号，客户端系统上下文、内部推理字段、环境元数据、绝对时间与本地路径已移除或替换。涉及嵌套客户端会话的工具回显共 25 条，Fable 第 2 局 15 条、第 3 局 10 条，均在原位置标注。原生客户端私有会话文件不在公开目录中。

全部 2022 条游戏指令及对应的游戏战报可独立复核。请从仓库根目录运行以下命令，重放程序只将游戏指令送进隔离引擎，无需执行轨迹中的 Shell 文本。

```sh
python tools/replay.py all --details
```

检查下载文件完整性可在 `rollouts/` 目录中运行 `shasum -a 256 -c SHA256SUMS` 或 `sha256sum -c SHA256SUMS`。
