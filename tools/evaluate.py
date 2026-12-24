"""Run one Harbor trial using a native client or a text-only Chat Completions agent."""

import argparse
import asyncio
import getpass
import json
import os
import re
import sys
import tempfile
import uuid
from pathlib import Path
from urllib.parse import urlsplit

from native.build import PACKAGES, PROFILES, build
from oracle import MANIFEST, ROOT, TASKS, check, prepare

os.environ.update(
    DOCKER_DEFAULT_PLATFORM=MANIFEST["platform"],
    LITELLM_LOCAL_MODEL_COST_MAP="True",
    HARBOR_DISABLE_TELEMETRY="1",
    DO_NOT_TRACK="1",
)


def endpoint(value):
    parsed = urlsplit(value)
    local = parsed.hostname in ("127.0.0.1", "::1", "localhost")
    if (
        not parsed.hostname
        or parsed.username is not None
        or parsed.password is not None
        or parsed.query
        or parsed.fragment
        or "\\" in value
        or any(c.isspace() for c in value)
        or not (parsed.scheme == "https" or (local and parsed.scheme == "http"))
    ):
        raise ValueError("Set BASE_URL to the HTTPS API root including /v1, without credentials or query.")
    return value.rstrip("/")


def positive(value):
    number = int(value)
    if number < 1:
        raise argparse.ArgumentTypeError("Expected a positive integer")
    return number


def parse():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--task", default="eval", type=str.lower, choices=TASKS)
    parser.add_argument("--profile", default="chat", choices=[*PROFILES, "chat"])
    parser.add_argument("--model", help="Model ID. Native profiles use the recorded ID by default.")
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--smoke", action="store_true", help="Scripted local responses. No model calls.")
    mode.add_argument("--live", action="store_true", help="One potentially paid trial with your own key.")
    parser.add_argument(
        "--max-requests", type=positive, help="Cap total upstream attempts, including recovery."
    )
    parser.add_argument(
        "--recoveries",
        type=int,
        choices=[0, 1, 2],
        default=0,
        help="Native only. Total extra attempts after interrupted inference in this trial.",
    )
    parser.add_argument(
        "--history", type=positive, help="Chat only. Rolling history in turns (default 12)."
    )
    parser.add_argument("--jobs-dir", type=Path, default=ROOT / "jobs")
    parser.add_argument("--cache", type=Path, default=Path.home() / ".cache/mindustry-harbor-clients")
    args = parser.parse_args()
    if args.profile == "chat":
        if args.recoveries or (args.live and not args.model):
            parser.error("Chat requires --model for live trials and does not support retries.")
        args.model = args.model or "scripted-fixture"
    else:
        if args.history:
            parser.error("--history applies only to chat.")
        args.model = args.model or PACKAGES[PROFILES[args.profile]]["model"]
    if not re.fullmatch(r"[A-Za-z0-9][A-Za-z0-9_.:/-]{0,149}", args.model):
        parser.error("Invalid model ID.")
    return args


def credentials(args):
    url = os.environ.pop("BASE_URL", "")
    key = os.environ.pop("API_KEY", "")
    # Never inherit a previous provider login as Harbor's CLI authentication.
    for name in tuple(os.environ):
        if name.startswith(
            (
                "OPENAI_",
                "CODEX_",
                "ANTHROPIC_",
                "CLAUDE_",
                "CLAUDECODE",
                "KIMI_",
                "MOONSHOT_",
                "OPENROUTER_",
            )
        ):
            del os.environ[name]
    if args.smoke:
        return "https://fixture.invalid/v1", "local-scripted-test-only"
    url = endpoint(url)
    if not key and sys.stdin.isatty():
        key = getpass.getpass("API key (hidden): ")
    if not key or not key.isascii() or not key.isprintable() or any(c.isspace() for c in key):
        raise ValueError("Set API_KEY or enter your key at the hidden prompt.")
    if key in args.model or key in url:
        raise ValueError("Remove credentials from model and endpoint.")
    return url, key


def chat_config(args, url, key):
    import httpx
    from harbor.models.trial.config import AgentConfig
    from mindustry_api import CONNECTION, Connection

    script = iter([{"command": "look"}, {"command": "step", "orders": []}, {"command": "submit"}])

    def fixture(request):
        return httpx.Response(
            200,
            json={
                "model": "scripted-fixture",
                "choices": [{"message": {"content": json.dumps(next(script))}}],
            },
        )

    CONNECTION.set(
        Connection(
            url=url + "/chat/completions",
            key=key,
            history=args.history or 12,
            limit=args.max_requests,
            transport=httpx.MockTransport(fixture) if args.smoke else None,
        )
    )
    return AgentConfig(
        import_path="mindustry_api:ChatAgent", model_name=args.model, skip_model_parsing=True
    )


async def run(args, url, key, task, output):
    from harbor.models.trial.config import TaskConfig, TrialConfig
    from harbor.trial.hooks import TrialEvent
    from harbor.trial.trial import Trial

    relay = None
    if args.profile == "chat":
        agent = chat_config(args, url, key)
    else:
        from native.gateway import Relay, native_config

        base = MANIFEST["registry"] + "@" + MANIFEST["images"]["player-v1"]["registry_digest"]
        image = build(args.profile, base, MANIFEST["platform"], args.cache.expanduser())
        agent = native_config(args, task, output.name, base, image)
        relay = Relay(args, url, key, output)
    trial = await Trial.create(
        TrialConfig(
            task=TaskConfig(path=task), agent=agent, trials_dir=output.parent, trial_name=output.name
        )
    )
    if relay:
        trial.add_hook(TrialEvent.AGENT_START, relay.start)
        trial.add_hook(TrialEvent.AGENT_END, relay.stop)
    try:
        result = await trial.run()
    finally:
        if relay:
            await relay.stop(None)
    if (
        result.exception_info
        or not result.reward_valid
        or result.verifier_environment_mode != "separate"
        or result.verifier_result is None
    ):
        raise RuntimeError("Harbor trial failed. Do not count this result.")
    if relay:
        relay.check()
        if result.agent_info.version != PACKAGES[PROFILES[args.profile]]["version"]:
            raise RuntimeError("Harbor did not detect the pinned CLI version.")
    elif not result.agent_result.metadata.get("complete"):
        raise RuntimeError("Agent did not finish the game.")
    transcript = output / "agent/trajectory.json"
    if not transcript.is_file() or not json.loads(transcript.read_bytes()).get("steps"):
        raise RuntimeError("Missing Harbor agent trajectory.")
    evidence = output / "verifier"
    score = float((evidence / "reward.txt").read_text())
    if (
        result.verifier_result.rewards != {"reward": score}
        or not 0 <= score <= 1
        or (evidence / "engine-host").read_bytes() == (evidence / "verifier-host").read_bytes()
    ):
        raise RuntimeError("Independent verification failed.")
    if args.smoke and (evidence / "commands").read_bytes().splitlines()[:2] != [b"look", b"step []"]:
        raise RuntimeError("The scripted actions did not reach the game.")
    record = {
        "mode": "smoke" if args.smoke else "live",
        "profile": args.profile,
        "model": args.model,
        "task": args.task,
        "max_requests": args.max_requests,
        "recoveries": args.recoveries,
        "reward": score,
        "model_run": not args.smoke,
    }
    (output / "verified.json").write_text(json.dumps(record, indent=2) + "\n")
    print("PASS", "SMOKE (no model)" if args.smoke else "LIVE", args.profile, f"reward={score:.6f}", output)


def main():
    args = parse()
    url, key = credentials(args)
    if os.name == "posix":
        os.umask(0o077)
    with tempfile.TemporaryDirectory(prefix="mindustry-run-") as folder:
        stage = Path(folder) / "tasks"
        prepare(ROOT, stage, MANIFEST)
        check([args.task])
        mode = "smoke" if args.smoke else "live"
        name = f"{mode}-{args.task}-{args.profile}-{uuid.uuid4().hex[:12]}"
        output = args.jobs_dir.expanduser().resolve() / name
        print("Trial", output, flush=True)
        asyncio.run(run(args, url, key, stage / TASKS[args.task], output))


if __name__ == "__main__":
    main()
