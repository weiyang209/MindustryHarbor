"""A host-side Harbor agent for the Mindustry player protocol."""

from __future__ import annotations

import json
import re
import shlex
from contextvars import ContextVar
from dataclasses import dataclass, field
from datetime import UTC, datetime

import httpx
from harbor.agents.base import BaseAgent
from harbor.agents.capabilities import AgentCapabilities
from harbor.models.trajectories import (
    Agent,
    Metrics,
    Observation,
    ObservationResult,
    Step,
    ToolCall,
    Trajectory,
)

SYSTEM = """你是 Mindustry 玩家。用户将提供本局任务和游戏的实际回复。先观察局势，再根据每批回执调整操作。
每轮只输出一个 JSON 对象，不要输出 shell、Markdown、解释或思维过程。一次只能调用一个玩家命令。
{"command":"look"} 获取当前战报。建议首先使用。
{"command":"help"} 获取规则。
{"command":"view","x":100,"y":100} 查看区域。坐标仅示例，按题面选择。
{"command":"inspect","x":100,"y":100} 检查格子。
{"command":"step","orders":[]} 推进一批，把题面要求的指令对象放入 orders 数组，最多 12 条。
{"command":"submit"} 结束操作，余下时间由游戏推进，无法撤回。
可选字段 memo 最多 500 字，用于简短记录已知事实、计划和待办事项。早期回合会移出上下文，注意保留关键信息。
题面的 game 命令由接口代为执行。禁止请求其他工具或引用本地文件。"""


@dataclass(frozen=True)
class Connection:
    url: str = field(repr=False)
    key: str = field(repr=False)
    history: int = 12
    limit: int | None = None
    timeout: int = 180
    transport: httpx.AsyncBaseTransport | None = field(default=None, repr=False)


# Kept out of Harbor's serialized job, task, agent and container configuration.
CONNECTION: ContextVar[Connection] = ContextVar("mindustry_connection")


def decode(content: str) -> tuple[dict, str]:
    """Map one model decision to one ASCII protocol message, never a shell script."""
    action = json.loads(content)
    if not isinstance(action, dict):
        raise TypeError("Expected a JSON object")
    name = action.get("command")
    memo = action.get("memo", "")
    if not isinstance(memo, str) or len(memo) > 500:
        raise ValueError
    fields = action.keys() - {"command", "memo"}
    if name in ("look", "help", "submit") and not fields:
        return action, name
    if name in ("view", "inspect") and fields == {"x", "y"}:
        x, y = action["x"], action["y"]
        if all(type(v) is int and 0 <= v <= 9999 for v in (x, y)):
            return action, f"{name} {x} {y}"
    if name == "step" and fields == {"orders"}:
        orders = action["orders"]
        if isinstance(orders, list) and len(orders) <= 12 and all(isinstance(o, dict) for o in orders):
            msg = "step " + json.dumps(orders, separators=(",", ":"), ensure_ascii=True, allow_nan=False)
            if len(msg) <= 4096 and re.fullmatch(r'step \[[a-z0-9_ "\[\]{},:\-]*\]', msg):
                return action, msg
    raise ValueError


def timestamp() -> str:
    return datetime.now(UTC).isoformat()


def safe_count(value):
    return value if type(value) is int and value >= 0 else None


async def complete(client: httpx.AsyncClient, config: Connection, model: str, messages: list):
    """Only send the task prompt and player-visible history. No endpoint overrides or redirects."""
    try:
        reply = await client.post(
            config.url,
            headers={"Authorization": "Bearer " + config.key},
            json={"model": model, "messages": messages, "stream": False},
        )
    except httpx.HTTPError as exc:
        raise RuntimeError(f"Model connection failed ({type(exc).__name__}). No retry.") from None
    if reply.status_code != 200:
        raise RuntimeError(f"Model endpoint returned HTTP {reply.status_code}. No retry.")
    try:
        data = reply.json()
        content = data["choices"][0]["message"]["content"]
        if not isinstance(content, str) or not content.strip():
            raise ValueError
        usage = data.get("usage") or {}
        metrics = Metrics(
            prompt_tokens=safe_count(usage.get("prompt_tokens")),
            completion_tokens=safe_count(usage.get("completion_tokens")),
        )
        reported = data.get("model")
        if reported is not None and not isinstance(reported, str):
            raise ValueError
    except (AttributeError, ValueError, KeyError, IndexError, TypeError):
        raise RuntimeError("Expected Chat Completions with a nonempty text response.") from None
    if config.key in content or config.key in (reported or ""):
        raise RuntimeError("Refusing to record a response that echoes the API credential.")
    return content, reported, metrics


class ChatAgent(BaseAgent):
    capabilities = AgentCapabilities(atif=True)

    @staticmethod
    def name():
        return "mindustry-chat"

    def version(self):
        return "1.0.0"

    async def setup(self, environment):
        pass

    async def run(self, instruction, environment, context):
        cfg = CONNECTION.get()
        model = self.model_name
        if not model:
            raise ValueError("A model name is required.")
        self.logs_dir.mkdir(exist_ok=True, parents=True)
        turns = self.logs_dir / "interactions.jsonl"
        transcript = self.logs_dir / "trajectory.json"
        prefix = [{"role": "system", "content": SYSTEM}, {"role": "user", "content": instruction}]
        history = []
        steps = [
            Step(step_id=i, source=m["role"], message=m["content"], timestamp=timestamp())
            for i, m in enumerate(prefix, 1)
        ]
        info = Agent(name=self.name(), version=self.version(), model_name=model)
        context.metadata = {"history_turns": cfg.history, "requests": 0, "complete": False}
        bad = 0

        def event(**record):
            with turns.open("a", encoding="utf-8") as f:
                f.write(json.dumps({"at": timestamp(), **record}, ensure_ascii=False) + "\n")

        async with httpx.AsyncClient(
            timeout=cfg.timeout, transport=cfg.transport, follow_redirects=False, trust_env=False
        ) as client:
            try:
                while True:
                    turn = context.metadata["requests"] + 1
                    if cfg.limit is not None and turn > cfg.limit:
                        raise RuntimeError(
                            "Request budget reached before terminal state. Incomplete trial."
                        )
                    context.metadata["requests"] = turn
                    event(event="request", turn=turn, model=model, first_turn=max(1, turn - cfg.history))
                    content, reported, metrics = await complete(client, cfg, model, prefix + history)
                    event(
                        event="response",
                        turn=turn,
                        reported_model=reported,
                        content=content,
                        usage=metrics.model_dump(exclude_none=True),
                    )
                    for name, n in (
                        ("n_input_tokens", metrics.prompt_tokens),
                        ("n_output_tokens", metrics.completion_tokens),
                    ):
                        if n is not None:
                            setattr(context, name, (getattr(context, name) or 0) + n)
                    try:
                        action, command = decode(content)
                    except (ValueError, TypeError, RecursionError):
                        bad += 1
                        command = None
                        action = {}
                        observation = "格式错误，命令没有执行。请按系统提示仅返回一个合法的 JSON 对象。"
                    else:
                        bad = 0
                        # One quoted argument to a fixed executable. Never execute free-form model text.
                        result = await environment.exec(
                            command="/usr/local/bin/game " + shlex.quote(command),
                            user="player",
                            timeout_sec=480,
                        )
                        if result.return_code or not result.stdout:
                            raise RuntimeError("Player command failed or returned no observation.")
                        observation = result.stdout
                    event(event="observation", turn=turn, command=command, content=observation)
                    call_id = f"turn-{turn}"
                    steps.append(
                        Step(
                            step_id=len(steps) + 1,
                            timestamp=timestamp(),
                            source="agent",
                            model_name=reported or model,
                            message=content,
                            metrics=metrics,
                            tool_calls=[
                                ToolCall(tool_call_id=call_id, function_name="game", arguments=action)
                            ]
                            if command
                            else None,
                            observation=Observation(
                                results=[
                                    ObservationResult(
                                        source_call_id=call_id if command else None, content=observation
                                    )
                                ]
                            ),
                        )
                    )
                    history.extend(
                        [
                            {"role": "assistant", "content": content},
                            {"role": "user", "content": observation},
                        ]
                    )
                    history = history[-2 * cfg.history :]
                    print(f"Turn {turn}  {action.get('command', 'invalid JSON')}", flush=True)
                    if bad >= 2:
                        raise RuntimeError("Two consecutive invalid decisions. Incomplete trial.")
                    if command and observation.strip().splitlines()[-1].startswith("END "):
                        context.metadata["complete"] = True
                        break
            finally:
                event(event="end", **context.metadata)
                trajectory = Trajectory(
                    session_id=str(self.context_id or self.session_id or "trial"),
                    agent=info,
                    steps=steps,
                    extra=context.metadata,
                )
                transcript.write_text(
                    json.dumps(trajectory.to_json_dict(), ensure_ascii=False, indent=2) + "\n",
                    encoding="utf-8",
                )
