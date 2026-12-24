"""No external HTTP, real credentials, or Docker required."""

import asyncio
import base64
import json
import os
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch

import httpx
from evaluate import credentials, endpoint
from mindustry_api import Connection, complete, decode
from native import fixture
from native.build import PACKAGES, PROFILES
from native.gateway import ROUTES, Interrupted, Relay, inspect_sse, validate


class Safety(unittest.TestCase):
    def test_endpoint(self):
        for url in [
            "",
            "http://example.org",
            "https://key@example.org",
            "https://host/?key=x",
            "ftp://localhost/a",
            "https://example.org/#secret",
            "https://example.org/\n",
        ]:
            with self.assertRaises(ValueError):
                endpoint(url)
        self.assertEqual(endpoint("https://example.org/v1/"), "https://example.org/v1")
        self.assertEqual(endpoint("http://127.0.0.1:8080/v1"), "http://127.0.0.1:8080/v1")

    def test_smoke_drops_credentials(self):
        with patch.dict(
            os.environ,
            API_KEY="sentinel",
            BASE_URL="https://example.org/v1",
            ANTHROPIC_API_KEY="sentinel",
            OPENAI_API_KEY="sentinel",
            KIMI_MODEL_API_KEY="sentinel",
        ):
            args = SimpleNamespace(smoke=True)
            self.assertNotIn("sentinel", credentials(args))
            for name in (
                "API_KEY",
                "BASE_URL",
                "ANTHROPIC_API_KEY",
                "OPENAI_API_KEY",
                "KIMI_MODEL_API_KEY",
            ):
                self.assertNotIn(name, os.environ)

    def test_actions(self):
        for action in [
            {"command": "look; echo bad"},
            {"command": "step", "orders": [1]},
            {"command": "view", "x": True, "y": 1},
            {"command": "look", "file": "x"},
            {"command": "step", "orders": [{}] * 13},
            {"command": "step", "orders": [{"op": "x'"}]},
        ]:
            with self.assertRaises(ValueError):
                decode(json.dumps(action))
        self.assertEqual(decode('{"command":"step","orders":[]}')[1], "step []")

    def test_disallow_other_model_route_and_tools(self):
        req = {"stream": True, "model": "test", "input": ["hello"]}
        for path, changes in [
            ("/v1/chat/completions", {}),
            ("/v1/responses", {"stream": False}),
            ("/v1/responses", {"model": "different"}),
            ("/v1/responses", {"tools": [{"type": "web_search"}]}),
        ]:
            with self.assertRaises(ValueError):
                validate("codex", "test", path, {**req, **changes})
        with self.assertRaises(Interrupted):
            inspect_sse("codex", "test", b'data: {"model":"test"}\n\n')
        with self.assertRaises(ValueError):
            inspect_sse("codex", "test", b'data: {"model":"other","type":"response.completed"}\n\n')


class Transport(unittest.IsolatedAsyncioTestCase):
    async def test_chat_no_redirect_or_credential_echo(self):
        cfg = Connection("https://model.invalid/v1/chat/completions", "sentinel")
        for reply in [
            httpx.Response(302, headers={"location": "https://other.invalid"}),
            httpx.Response(200, json={"choices": [{"message": {"content": cfg.key}}]}),
        ]:
            async with httpx.AsyncClient(
                transport=httpx.MockTransport(lambda _, reply=reply: reply)
            ) as client:
                with self.assertRaises(RuntimeError) as failed:
                    await complete(client, cfg, "chat", [])
                self.assertNotIn(cfg.key, str(failed.exception))

    async def test_streaming_all_profiles(self):
        for profile, agent in PROFILES.items():
            with self.subTest(profile=profile):
                await self._exercise_profile(profile, agent)

    async def _exercise_profile(self, profile, agent):
        with tempfile.TemporaryDirectory() as tmp:
            model = PACKAGES[agent]["model"]
            args = SimpleNamespace(profile=profile, model=model, max_requests=2, recoveries=1, smoke=False)
            relay = Relay(args, "https://example.invalid/v1", "sentinel", Path(tmp))
            raw = json.dumps(
                {"model": model, "stream": True, "input" if agent == "codex" else "messages": ["hello"]}
            ).encode()
            msg = {
                "path": "/v1" + ROUTES[agent],
                "body": base64.b64encode(raw).decode(),
                "beta": None,
                "version": None,
                "authorization": "never-forward",
            }
            calls = []

            def mock(req):
                calls.append(req.content)
                self.assertEqual(req.url.path, msg["path"])
                self.assertEqual(req.content, raw)
                self.assertNotIn("never-forward", str(req.headers))
                auth = req.headers.get("x-api-key") or req.headers["authorization"]
                self.assertEqual(auth, "sentinel" if agent == "claude-code" else "Bearer sentinel")
                if len(calls) == 1:
                    return httpx.Response(503)
                return httpx.Response(
                    200,
                    headers={"Content-Type": "text/event-stream"},
                    content=fixture.stream(agent, json.loads(raw), 3),
                )

            async with httpx.AsyncClient(transport=httpx.MockTransport(mock)) as client:
                with patch.object(asyncio, "sleep"):
                    await relay.exchange(client, msg)
                with self.assertRaises(RuntimeError):
                    await relay.exchange(client, msg)
            self.assertEqual((len(calls), relay.turns, relay.recoveries), (2, 1, 1))
            self.assertNotIn("sentinel", (Path(tmp) / "gateway.jsonl").read_text())


if __name__ == "__main__":
    unittest.main()
