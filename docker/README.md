# Mindustry Harbor 镜像

[Hugging Face 公开仓库](https://huggingface.co/containers/wei-1-yang/mindustry-harbor) 提供 1 道 Eval 与 10 道训练题的运行环境。下载公开镜像无需 HF 账号、模型 API 密钥或 Docker Hub 登录。使用 Linux 容器，平台为 `linux/amd64`。Apple Silicon 需要 Docker Desktop 支持运行该平台。主机需要 Python 3.12、Docker 和 Compose 插件。

## 交付验收

仓库共有 23 个标签。用未登录身份读取了全部镜像清单，下载并校验了全部 87 个不同的配置和层对象，合计 308,208,208 字节。只拉取 Eval 三个组件约为 118 MB。请指定标签或摘要，仓库没有 `latest` 标签。

- 11 道题都在本地预构建镜像上通过了 Harbor 0.31.0 的 Oracle 检验，独立判分均为 1.000000。
- 使用公开镜像摘要生成的 11 个任务通过了 `harbor lint --select ALL`。其中 Eval 在不带登录信息的 Docker 配置下另跑一次，结果为 1.000000。指令、战报、状态、终局、分项和总分与本地构建结果逐字节相同。
- 以上是标准解验收。模型评测结果和对应轨迹另列。

## 查看镜像

先下载 Eval 对应的三个组件。下方 Docker 命令也可在 PowerShell 中执行。

```sh
docker pull --platform linux/amd64 cr.hf.co/wei-1-yang/mindustry-harbor:player-v1
docker pull --platform linux/amd64 cr.hf.co/wei-1-yang/mindustry-harbor:eval-engine-v1
docker pull --platform linux/amd64 cr.hf.co/wei-1-yang/mindustry-harbor:eval-verifier-v1
```

| 角色 | 数量 | 标签 | 作用 |
|---|---:|---|---|
| 玩家 | 1 | `player-v1` | Harbor 以 player 用户执行游戏命令，玩家只挂载只读通信目录 |
| 引擎 | 11 | `eval-engine-v1`、`d01-engine-v1` 至 `d10-engine-v1` | 加载该题固定关卡，在 Mindustry 中推进战斗、生产和建设 |
| 判分 | 11 | `eval-verifier-v1`、`d01-verifier-v1` 至 `d10-verifier-v1` | 在独立容器重放并比对状态，输出奖励 |

下载镜像只需执行一次。每局只启动该题需要的服务。引擎与判分镜像按题配对，角色的隔离、通信和收集顺序由任务仓库中的 Harbor 配置负责。单独执行 `docker run` 无法代替完整评测。游戏容器运行时关闭网络，主机首次拉取镜像时需要连接 HF。

## 用预构建镜像验收

下列命令在 Harbor Tasks 发布仓库根目录执行。发布仓库应包含 `eval_tasks/`、`train_tasks/`、`docker/` 和 `requirements.txt`。镜像仓库可单独下载，实际评测还要用到任务定义。使用 [images.json](images.json) 中的内容摘要固定镜像，避免同名标签以后变化。无需事先执行上面的三个 pull 命令。

```sh
python3.12 -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
python docker/prebuilt.py . docker/images.json ./hf-tasks
export DOCKER_DEFAULT_PLATFORM=linux/amd64
harbor run -p hf-tasks/eval_tasks/stronghold-mobilization -a oracle -n 1 -k 1 --no-force-build --max-retries 0
harbor run -p hf-tasks/train_tasks/d09-counterstrike -a oracle -n 1 -k 1 --no-force-build --max-retries 0
```

`hf-tasks` 是新目录，建议放在 APFS 或 ext4 等保留 Unix 权限的文件系统上。生成脚本只改变新副本的镜像引用和构建配置，保留原题、角色、超时、断网限制和判分逻辑。可以用其他训练题目录替换第二条命令中的路径。Oracle 使用随题标准解，不调用模型。成功标志为试次结果无异常、`reward_valid=true`、独立判分输出 `1.000000`。不得把标准解、评分器、宿主机目录或 Docker 套接字挂给待测模型。

## 组件来源

游戏服务端使用 [Mindustry v160.7](https://github.com/Anuken/Mindustry/releases/tag/v160.7) 的原始 `server-release.jar`，可查阅[对应源码](https://github.com/Anuken/Mindustry/tree/v160.7)和[许可证](https://github.com/Anuken/Mindustry/blob/v160.7/LICENSE)。项目另行加载调度、观测、指令和判分适配。Java 基础镜像为 Eclipse Temurin 21 JRE Jammy。

| 组件 | SHA-256 |
|---|---|
| Mindustry 服务端 | `f7b899a4038b95b14a824d5f8993984f79d73baa3254c385b6538327f9c0befd` |
| Temurin 基础镜像 linux/amd64 | `48841ca9a17ccf207f8dcdb68fb35032e1994620c3a2458868ffbcd5afe9c3ba` |
