# 模型评测与历史成绩复核

完成 [安装步骤](README.md#快速验证) 后，在已激活的 Python 3.12 虚拟环境中从仓库根目录运行。需要 Harbor 0.31.0、Docker Compose 和 Linux amd64 容器。Windows 可将下文的 `python` 换为 `.\.venv\Scripts\python.exe`。使用本机 Docker 引擎，脚本不依赖特定 WSL 发行版。

## 先复核已有成绩

```sh
python tools/replay.py kimi31-pro-01 --details
python tools/replay.py all
```

这个步骤无需模型账号。复核脚本将原局的玩家指令送入断网的 Eval 判分镜像。镜像重新载入固定初态，用真实 Mindustry 引擎逐条执行，再计算分项与总分。脚本只向容器传入指令，预期分数和哈希留在主机端。每局出现 `PASS` 表示指令、战报、状态、终局和分项 JSON 的 SHA-256 全部匹配，总分也与记录一致。`--details` 可查看重新计算的分项和哈希。

| 原生客户端 | 第 1 局 | 第 2 局 | 第 3 局 | 均分 |
|---|---:|---:|---:|---:|
| Codex · Astra | 0.483355 | 0.462217 | 0.463436 | 0.469669 |
| Claude Code · Fable | 0.540695 | 0.507283 | 0.488028 | 0.512002 |
| Kimi Code · Kimi | 0.471387 | 0.484338 | 0.473373 | 0.476366 |

[索引](replays/index.json) 中的 `turns` 是完整模型响应数，`commands` 包括观察、操作和提交。一次响应可以发出多条玩家指令。只有 `step` 推进一批游戏时间，`submit` 将剩余时间交给引擎。九局均未完整通关。每组只有三局，均分只描述这批结果。

`replays/*.commands` 是从原局独立判分回执中提取的游戏输入，只能复核这些动作导致的结果。[逐局材料](rollouts/README.md)提供脱敏后的 Harbor 轨迹、游戏回执和评审视角视频。原生客户端私有会话仅本地保留。要验证标准解可行性，另运行 `python tools/oracle.py eval`。

## 检查客户端和游戏

下列命令均不向任何模型发送请求。首次运行原生模式需要联网下载 CLI、Python 运行时和相应镜像。客户端来自 [锁定的包清单](tools/native/clients.json)，会核对 SHA-512 或 SHA-256。缓存默认在用户主目录的 `.cache/mindustry-harbor-clients`，可用 `--cache` 指定目录。每个原生客户端在本机单独构建玩家镜像，构建时不会复制仓库、答案、历史指令或凭据。建议预留数 GB 的 Docker 空间。

```sh
python tools/test_evaluate.py
python tools/evaluate.py --profile astra --smoke
python tools/evaluate.py --profile fable --smoke
python tools/evaluate.py --profile kimi --smoke
python tools/evaluate.py --profile chat --smoke
```

选择需要的客户端即可。`--smoke` 用本地编写的回复驱动真实客户端或通用适配器，检查观察、空操作、结算和独立判分。看到 `PASS SMOKE` 即为通过。空操作策略可能得 0 分。这个测试不验证上游账号权限或在线服务可用性。

## 使用自己的模型账号

下面的 `--live` 命令每条启动一局，可能产生费用。先选择一个支持目标协议、模型和工具调用的服务。只需要配置自己的 API 根地址与密钥，不能借用原实验的配额。

| `--profile` | 原生客户端 | 默认模型 ID | 追加到 BASE_URL 的请求路径 |
|---|---|---|---|
| `astra` | Codex 0.179.0 | `gpt-6.3-astra` | `/responses`，流式 |
| `fable` | Claude Code 2.1.355 | `claude-fable-5-2` | `/messages`，流式 |
| `kimi` | Kimi Code 2.10.2 | `kimi-k3.1-pro` | `/chat/completions`，流式 |
| `chat` | 通用文本适配器 | 通过 `--model` 指定 | `/chat/completions`，非流式 |

**先配置地址。** 将示例地址替换成服务商给出的 API 根地址，通常以 `/v1` 结尾。地址里不要附带密钥、查询参数或表格中的请求路径。外部服务需使用 HTTPS，本机回环地址可用 HTTP。切换服务商时同步更换地址和密钥。

macOS 或 Linux

```sh
export BASE_URL='https://your-provider.example/v1'
```

Windows PowerShell

```powershell
$env:BASE_URL = 'https://your-provider.example/v1'
```

**再启动一局。** 默认在终端隐藏输入密钥，也可由自己的密钥管理器注入 `API_KEY` 环境变量。不要将密钥写入代码、命令行参数或仓库。以下命令任选其一，每一行都会单独发起付费请求。

```sh
python tools/evaluate.py --task eval --profile astra --live --recoveries 2
python tools/evaluate.py --task eval --profile fable --live --recoveries 2
python tools/evaluate.py --task eval --profile kimi --live --recoveries 2
```

- 上面三条与原九局使用相同的 Harbor 原生客户端、版本、模型 ID、题面、初始局面和判分逻辑。每个模型独立运行三次即可按原分组采样。每次启动只跑一局，使用新的游戏和会话。线上采样、模型后端、延迟和工具行为都可能变化，新一局无需也无法保证复现原局的逐步决策。
- Eval 采用 90 分钟 Agent 墙钟预算，游戏内最多 75 批，每批 8 秒。观察和模型思考时游戏暂停。独立判分时间另计。模型请求次数、生成 token 与游戏批次分别统计。Kimi 的上下文配置为 1,048,576，服务端可能另有限制。
- 原实验没有固定请求数上限。要控制本次请求数，可加 `--max-requests 20`，含恢复产生的请求。请求数不能保证费用上限。预算耗尽且尚未结束的局按未完成处理。金额限制请在服务商处配置。
- 默认不自动重试。`--recoveries 2` 允许整局合计最多两次额外尝试，只重发传输中断或临时上游故障时尚未交给客户端的请求。恢复可能另行计费。不会重放已执行的游戏动作，也不会自动补开新局。进程退出后无法用此选项重启原会话。
- 原生模式要求响应中的模型 ID 与请求一致。服务不支持相应协议或模型时应切换到具有权限的服务。也可通过 `--model` 显式选择同协议的其他模型，结果应作为新实验单列。
- 原实验在私有隔离环境中通过本地套接字转发推理。公开入口改用 Docker 标准输入输出管道，玩家运行时改用锁定的独立 Python 3.12 构建。原生客户端连接容器内的回环地址，只有主机进程向指定服务提交请求。游戏和判分容器保持断网。无需自行挂载仓库或 Docker 套接字。

## 新模型与训练题

```sh
python tools/evaluate.py --task d09 --profile kimi --live
python tools/evaluate.py --task eval --profile chat --model YOUR_MODEL_ID --live
```

`--task` 支持 `eval`、`d01` 至 `d10`。通用模式只要求模型返回一个 JSON 玩家动作。例如 `{"command":"look"}`、`{"command":"step","orders":[]}`。适配器固定执行玩家接口，每轮保留题面和最近 12 轮交互，可用 `--history` 调整。连续两次输出无效格式会停止。通用模式没有原生客户端的 Shell、脚本和上下文管理能力，分数应与原生评测分开报告。

## 结果与排错

每次运行打印独立的 `jobs/<试次名>/`。目录可用 `--jobs-dir` 更换。

| 路径 | 用途 |
|---|---|
| `verified.json` | 启动器核验成功后才生成。仅将 `mode=live` 且 `model_run=true` 的记录纳入新模型统计 |
| `result.json`、`trial.log`、`exception.txt` | Harbor 的判分结果、运行日志和异常。失败试次即使存在自动结算分也不要计入 |
| `agent/trajectory.json` | Harbor 统一轨迹 |
| `agent/sessions/` 或 `agent/.kimi-code/` | 原生客户端生成的会话材料，随客户端而异 |
| `gateway.jsonl` | 原生模式的请求摘要、已完成轮次、模型回显、用量和恢复记录 |
| `agent/interactions.jsonl` | 通用模式的响应、指令和游戏回执 |
| `verifier/` | 指令、战报、状态、终局、得分分项和总分 |

若 `--smoke` 成功而 `--live` 失败，先检查地址、模型权限、流式响应格式和模型回显。若连 `--smoke` 都无法运行，先执行 `python tools/oracle.py --check` 并检查 Docker 的 amd64 支持与磁盘。轨迹和日志可能包含终端输出或环境信息，已默认忽略整个 `jobs/` 目录。分享前单独审查并脱敏。
