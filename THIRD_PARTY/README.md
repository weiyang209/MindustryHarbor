# 第三方组件与构建来源

## Mindustry

本仓库使用 Anuken 及 Mindustry 贡献者发布的 [Mindustry v160.7 服务端](https://github.com/Anuken/Mindustry/releases/tag/v160.7)。原始服务端来自 [server-release.jar](https://github.com/Anuken/Mindustry/releases/download/v160.7/server-release.jar)。上游 [对应版本源代码和构建文件](https://github.com/Anuken/Mindustry/tree/v160.7) 与 [GPL v3 许可文本](Mindustry-LICENSE.txt) 可供查阅。原作者及第三方的权利和声明予以保留。本项目为独立游戏评测工作。

- 服务端 SHA-256 为 `f7b899a4038b95b14a824d5f8993984f79d73baa3254c385b6538327f9c0befd`。
- 每个 `environment/engine/runtime/` 和 `tests/runtime/` 中的 `server.jar` 均为同一份上游文件。各任务可以单独作为 Harbor 构建上下文。Git 对相同内容共用一个对象。
- 任务使用 Stronghold、Peaks、Siege 战役地图。Eval 通过固定关卡交接文件接管战局，训练题加载官方地形和自定义的初始条件、敌军事件与目标。

### 本项目的适配

在游戏引擎前加载单独编译的类，处理模拟时间、随机数、集合遍历、迷雾与寻路调度。适配由 [Schedule.java](../src/Schedule.java) 在构建时应用到独立输出目录。原始 JAR 保持上游字节。战斗、运输和生产由游戏引擎推进。评测接口与关卡代码见 [Eval 源码](../eval_tasks/stronghold-mobilization/environment/engine/) 和 [训练题源码](../src/)。

使用 JDK 21 和 Python 3.12 在仓库根目录执行 `python tools/verify_build.py`，可在临时目录中重建所有任务的客户端和引擎类、应用调度适配，并与交付的引擎和判分类文件对照。逐字节复编译使用 OpenJDK 21.0.12.1 验证。编译器版本差异可能影响字节码。

## 运行依赖

[Harbor](https://github.com/harbor-framework/harbor) 通过 [requirements.txt](../requirements.txt) 安装。Docker 基础镜像采用 [Eclipse Temurin](https://adoptium.net/temurin/) 21 JRE Jammy。它们分别适用各自的许可。镜像平台与基础镜像摘要见 [镜像说明](../docker/README.md)。
