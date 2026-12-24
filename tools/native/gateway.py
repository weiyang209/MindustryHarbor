"""One Harbor CLI per trial. The only inference transport is a host-owned Docker exec pipe."""

import asyncio
import base64
import hashlib
import json
import os
import subprocess
import time
from contextlib import suppress

import httpx

from . import fixture
from .build import PACKAGES, PROFILES

ROUTES = {"codex": "/responses", "claude-code": "/messages", "kimi-code": "/chat/completions"}
TRANSIENT = {408, 425, 429, 500, 502, 503, 504, 529}
LIMIT = 32 * 1024 * 1024


def native_config(args, task, label, base, image):
    from harbor.models.trial.config import AgentConfig

    path = task / "task.toml"
    text = path.read_text()
    if text.count(base) != 1:
        raise ValueError("Expected one player image reference")
    path.write_text(text.replace(base, image))
    compose = task / "environment/docker-compose.yaml"
    text = compose.read_text()
    if text.count("  main:\n") != 1 or text.count("network_mode: none") != 2:
        raise ValueError("Unexpected player compose configuration")
    compose.write_text(
        text.replace("  main:\n", f'  main:\n    labels:\n      mindustry.trial: "{label}"\n')
    )
    agent = PROFILES[args.profile]
    family = PACKAGES[agent]["family"]
    url = "http://127.0.0.1:8241"
    options = {"skip_install": True}
    env = {}
    if agent != "claude-code":
        url += "/v1"
    if agent == "kimi-code":
        os.environ["KIMI_MODEL_API_KEY"] = "relay-local-placeholder"
        env.update(
            KIMI_MODEL_MAX_CONTEXT_SIZE="1048576",
            KIMI_CODE_INFINITE_RETRY="false",
            KIMI_CODE_MODEL_CATALOG_REFRESH_ON_START="false",
        )
    else:
        prefix = family.upper()
        os.environ[prefix + "_API_KEY"] = "relay-local-placeholder"
        os.environ[prefix + "_BASE_URL"] = url
        options["disable_web_search"] = True
    return AgentConfig(
        name=agent, model_name=family + "/" + args.model, base_url=url, kwargs=options, env=env
    )


def validate(agent, model, path, body):
    route = "/v1" + ROUTES[agent]
    if (
        path.split("?")[0] != route
        or body.get("model") != model
        or body.get("stream") is not True
        or not body.get("input" if agent == "codex" else "messages")
        or body.get("background")
        or body.get("web_search_options") is not None
        or body.get("n", 1) != 1
    ):
        raise ValueError("Unexpected model, route or generation request")
    for tool in body.get("tools") or []:
        kind = tool.get("type", "")
        if (agent == "kimi-code" and kind != "function") or kind.startswith(
            ("web_search", "web_fetch", "file_search", "computer_use", "mcp", "code_interpreter")
        ):
            raise ValueError("External tool is not permitted")


class Interrupted(Exception):
    """Only transport failures and incomplete responses can use a recovery."""


def inspect_sse(agent, model, data):
    seen = done = finish = False
    usage = {}
    for line in data.splitlines():
        if not line.startswith(b"data:"):
            continue
        payload = line[5:].strip()
        if payload == b"[DONE]":
            if agent == "kimi-code" and finish:
                done = True
            break
        event = json.loads(payload)
        kind = event.get("type")
        if event.get("error") or kind in ("error", "response.failed", "response.incomplete"):
            raise ValueError("Provider error event")
        item = event.get("response") or event.get("message") or {}
        reported = item.get("model") or event.get("model")
        if reported:
            if reported != model:
                raise ValueError("Model ID mismatch")
            seen = True
        counts = item.get("usage") or event.get("usage") or {}
        usage.update({k: v for k, v in counts.items() if type(v) is int})
        if agent == "kimi-code":
            choices = event.get("choices", [])
            if choices:
                if len(choices) != 1 or choices[0].get("index") != 0 or finish:
                    raise ValueError("Invalid chat completion")
                reason = choices[0].get("finish_reason")
                if reason not in (None, "tool_calls", "stop"):
                    raise ValueError("Incomplete chat completion")
                finish = bool(reason)
        elif kind == ("response.completed" if agent == "codex" else "message_stop"):
            done = True
    if not done:
        raise Interrupted("Missing end of stream")
    if not seen:
        raise ValueError("Missing model ID")
    return usage


class Relay:
    def __init__(self, args, url, key, output):
        self.args, self.url, self.key, self.output = args, url, key, output
        self.agent = PROFILES[args.profile]
        self.attempts = self.recoveries = self.turns = 0
        self.failure = self.proc = self.worker = None

    def record(self, event, **metadata):
        line = dict(
            time_ns=time.time_ns(),
            event=event,
            turn=self.turns,
            attempts=self.attempts,
            recoveries=self.recoveries,
            **metadata,
        )
        with (self.output / "gateway.jsonl").open("a", encoding="utf-8") as file:
            file.write(json.dumps(line) + "\n")

    async def start(self, event):
        ids = (
            await asyncio.to_thread(
                subprocess.check_output,
                [
                    "docker",
                    "ps",
                    "--no-trunc",
                    "-q",
                    "--filter",
                    "label=mindustry.trial=" + self.output.name,
                ],
                text=True,
                timeout=30,
            )
        ).split()
        if len(ids) != 1:
            raise RuntimeError("Expected exactly one isolated player container")
        self.proc = await asyncio.create_subprocess_exec(
            "docker",
            "exec",
            "-i",
            "-u",
            "player",
            ids[0],
            "python3",
            "-IB",
            "/opt/bridge.py",
            stdin=asyncio.subprocess.PIPE,
            stdout=asyncio.subprocess.PIPE,
            limit=2 * LIMIT,
        )
        if await asyncio.wait_for(self.proc.stdout.readline(), 30) != b"READY\n":
            raise RuntimeError("Local inference pipe did not start")
        self.record(
            "start",
            profile=self.args.profile,
            model=self.args.model,
            smoke=self.args.smoke,
            version=PACKAGES[self.agent]["version"],
            request_limit=self.args.max_requests,
        )
        self.worker = asyncio.create_task(self.serve())

    async def stop(self, event):
        if self.worker:
            self.worker.cancel()
            with suppress(asyncio.CancelledError):
                await self.worker
            self.worker = None
        if self.proc:
            self.proc.stdin.close()
            if self.proc.returncode is None:
                with suppress(ProcessLookupError):
                    self.proc.terminate()
            with suppress(asyncio.TimeoutError):
                await asyncio.wait_for(self.proc.wait(), 5)
            self.proc = None

    def check(self):
        if self.failure or not self.turns or (self.args.smoke and self.turns != 3):
            raise RuntimeError("Native agent incomplete. See gateway.jsonl. Do not count the score.")

    async def upstream(self, client, msg, raw):
        # Never use an endpoint, key or general-purpose forwarding header from a container.
        url = self.url + ROUTES[self.agent]
        headers = {"Content-Type": "application/json", "Accept": "text/event-stream"}
        if self.agent == "claude-code":
            if msg["path"].endswith("?beta=true"):
                url += "?beta=true"
            headers["x-api-key"] = self.key
            headers["anthropic-version"] = msg["version"] or "2023-06-01"
            if msg["beta"]:
                headers["anthropic-beta"] = msg["beta"]
        else:
            headers["Authorization"] = "Bearer " + self.key
        async with client.stream("POST", url, content=raw, headers=headers) as response:
            if response.status_code != 200:
                self.record("http", status=response.status_code)
                if response.status_code in TRANSIENT:
                    raise Interrupted
                raise ValueError("Provider request failed")
            if not response.headers.get("content-type", "").lower().startswith("text/event-stream"):
                raise ValueError("Expected SSE")
            buf = bytearray()
            async for chunk in response.aiter_bytes():
                if len(buf) + len(chunk) > LIMIT:
                    raise ValueError("Response too large")
                buf.extend(chunk)
            if self.key.encode() in buf:
                raise ValueError("Credential echo")
            return bytes(buf).rstrip(b"\r\n") + b"\n\n"

    async def exchange(self, client, msg):
        raw = base64.b64decode(msg["body"], validate=True)
        if len(raw) > LIMIT:
            raise ValueError("Request too large")
        body = json.loads(raw)
        validate(self.agent, self.args.model, msg["path"], body)
        digest = hashlib.sha256(raw).hexdigest()
        while True:
            if self.args.max_requests and self.attempts >= self.args.max_requests:
                raise RuntimeError("Request budget exhausted")
            self.attempts += 1
            self.record("fixture" if self.args.smoke else "send", request_sha256=digest)
            try:
                if self.args.smoke:
                    if (self.turns == 1 and b"isolation verified" not in raw) or (
                        self.turns == 2 and b"action sent" not in raw
                    ):
                        raise ValueError("CLI did not report successful tool execution")
                    data = fixture.stream(self.agent, body, self.turns + 1)
                else:
                    data = await self.upstream(client, msg, raw)
                usage = inspect_sse(self.agent, self.args.model, data)
            except (httpx.TransportError, Interrupted) as exc:
                if self.args.smoke or self.recoveries >= self.args.recoveries:
                    raise
                self.recoveries += 1
                self.record("recover", reason=type(exc).__name__)
                await asyncio.sleep((4, 12)[self.recoveries - 1])
                continue
            self.turns += 1
            self.record("completed", observed_model=self.args.model, usage=usage)
            print(f"{self.agent}  turn {self.turns}", flush=True)
            return data

    async def serve(self):
        async with httpx.AsyncClient(timeout=180, trust_env=False, follow_redirects=False) as client:
            while line := await self.proc.stdout.readline():
                try:
                    if self.failure:
                        self.proc.stdin.write(b"FAIL\n")
                        await self.proc.stdin.drain()
                        continue
                    task = asyncio.create_task(self.exchange(client, json.loads(line)))
                    try:
                        while not task.done():
                            await asyncio.wait([task], timeout=10)
                            if not task.done():
                                self.proc.stdin.write(b"WAIT\n")
                                await self.proc.stdin.drain()
                        response = await task
                    finally:
                        if not task.done():
                            task.cancel()
                            with suppress(asyncio.CancelledError):
                                await task
                    self.proc.stdin.write(base64.b64encode(response) + b"\n")
                # Fail closed at the container boundary. Never serialize provider exceptions.
                except Exception as exc:  # noqa: BLE001
                    self.failure = type(exc).__name__
                    self.record("failed", reason=self.failure)
                    self.proc.stdin.write(b"FAIL\n")
                await self.proc.stdin.drain()
