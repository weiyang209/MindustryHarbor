"""Review the nine historical game command streams without calling a provider."""

import argparse
import hashlib
import json
import subprocess

from oracle import MANIFEST, ROOT, TASKS

REPLAYS = ROOT / "replays"
INDEX = json.loads((REPLAYS / "index.json").read_bytes())
# Run only the independent engine and grader. Only commands are sent into Docker.
SCRIPT = r"""set -euo pipefail
/opt/hold/launch replay /srv/hold/result > replay.log
cd result
java -Xmx64m -cp /opt/hold/classes Grading states final > breakdown.json
sha256sum commands frames states final breakdown.json
cat breakdown.json
"""


def replay(name, details=False):
    record = INDEX[name]
    data = (REPLAYS / f"{name}.commands").read_bytes()
    if hashlib.sha256(data).hexdigest() != record["sha256"]["commands"]:
        raise ValueError(f"Modified input for {name}")
    ref = MANIFEST["tasks"][TASKS["eval"]]["verifier"]
    image = MANIFEST["registry"] + "@" + MANIFEST["images"][ref]["registry_digest"]
    print(f"Replaying {name}  ({record['commands']} commands)", flush=True)
    result = subprocess.run(
        [
            "docker",
            "run",
            "--platform",
            MANIFEST["platform"],
            "--rm",
            "-i",
            "--user",
            "keeper",
            "--network",
            "none",
            "--memory",
            "2g",
            "--cpus",
            "2",
            "--security-opt",
            "no-new-privileges=true",
            image,
            "bash",
            "-c",
            SCRIPT,
        ],
        input=data,
        check=True,
        stdout=subprocess.PIPE,
    )
    lines = result.stdout.decode("utf-8").splitlines()
    hashes = {path: digest for digest, path in (row.split() for row in lines[:5])}
    if hashes != record["sha256"]:
        raise RuntimeError(f"{name}: engine output differs from recorded evidence")
    grade = json.loads("\n".join(lines[5:]))
    score = grade["reward"]
    if f"{score:.6f}" != record["reward"]:
        raise RuntimeError(f"{name}: reward mismatch")
    if details:
        print(json.dumps({"sha256": hashes, "grade": grade}, indent=2))
    print(f"PASS {name}  reward={score:.6f}  5/5 SHA-256", flush=True)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("run", choices=[*INDEX, "all"])
    parser.add_argument(
        "--details", action="store_true", help="Show recomputed hashes and reward components."
    )
    args = parser.parse_args()
    arg = args.run
    for label in INDEX if arg == "all" else [arg]:
        replay(label, args.details)
