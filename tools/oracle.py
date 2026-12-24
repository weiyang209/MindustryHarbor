"""Check the release or run an offline, scripted Harbor Oracle. No model API."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / "docker"))
from prebuilt import prepare

MANIFEST = json.loads((ROOT / "docker/images.json").read_text(encoding="utf-8"))
TASKS = {("eval" if name.startswith("eval_tasks/") else Path(name).name[:3]): name
         for name in MANIFEST["tasks"]}


def sha(path: Path) -> str:
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def check(keys: list[str]) -> None:
    """Verify the supplied local files against the published runtime checksums."""
    for key in keys:
        name = TASKS[key]
        task = ROOT / name
        for role, rel in (("engine", "environment/engine/runtime"), ("verifier", "tests/runtime")):
            runtime = task / rel
            image = MANIFEST["tasks"][name][role]
            expected = MANIFEST["images"][image]["runtime_manifest_sha256"]
            sums = runtime / "build.sha256"
            if sha(sums) != expected:
                raise ValueError(f"{name}: {role} manifest differs from the release")
            for line in sums.read_text(encoding="ascii").splitlines():
                digest, path = line.split("  ", 1)
                if sha(runtime / path) != digest:
                    raise ValueError(f"{name}: check failed for {role}/{path}")
            if sha(runtime / "classes/Client.class") != sha(task / "environment/client/Client.class"):
                raise ValueError(f"{name}: player and server clients differ")
        print(f"OK  {name}", flush=True)


def run(key: str, task: Path, output: Path) -> None:
    harbor = shutil.which("harbor") or shutil.which("harbor", path=str(Path(sys.executable).parent))
    if not harbor:
        raise SystemExit("Activate the environment with harbor==0.31.0 first.")
    env = dict(os.environ, DOCKER_DEFAULT_PLATFORM=MANIFEST["platform"])
    job = output / key
    subprocess.run([harbor, "run", "-p", str(task), "-a", "oracle", "-n", "1", "-k", "1",
                    "--no-force-build", "--max-retries", "0", "-o", str(job)], check=True, env=env)
    results = list(job.glob("*/*/result.json"))
    if len(results) != 1:
        raise RuntimeError(f"Expected one Harbor trial in {job}")
    trial = results[0]
    value = json.loads(trial.read_bytes())
    if (value.get("exception_info") is not None or value.get("reward_valid") is not True or
            value.get("verifier_environment_mode") != "separate" or
            value.get("verifier_result") != {"rewards": {"reward": 1.0}}):
        raise RuntimeError(f"Oracle did not pass. See {trial}")
    evidence = trial.parent / "verifier"
    if (evidence / "reward.txt").read_text().strip() != "1.000000":
        raise RuntimeError(f"Unexpected reward file in {evidence}")
    if (evidence / "engine-host").read_bytes() == (evidence / "verifier-host").read_bytes():
        raise RuntimeError(f"Expected separate engine and verifier in {evidence}")
    print(f"PASS {key}  reward=1.000000  {evidence}", flush=True)


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("task", nargs="?", default="eval", type=str.lower, choices=[*TASKS, "all"])
    parser.add_argument("--check", action="store_true", help="Check all packaged files. No Docker needed.")
    parser.add_argument("--jobs-dir", type=Path, default=Path.cwd() / "jobs")
    args = parser.parse_args()
    keys = list(TASKS) if args.check or args.task == "all" else [args.task]
    with tempfile.TemporaryDirectory(prefix="mindustry-") as temp:
        stage = Path(temp) / "tasks"
        prepare(ROOT, stage, MANIFEST)
        check(keys)
        if not args.check:
            output = args.jobs_dir.expanduser().resolve() / f"oracle-{time.time_ns()}"
            output.mkdir(parents=True)
            for key in keys:
                run(key, stage / TASKS[key], output)


if __name__ == "__main__":
    main()
