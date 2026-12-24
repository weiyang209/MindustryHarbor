"""Build an isolated player with one pinned CLI. No keys or project files in the context."""

import base64
import hashlib
import json
import shutil
import subprocess
import tarfile
import tempfile
import urllib.request
from pathlib import Path, PurePosixPath

HERE = Path(__file__).resolve().parent
PACKAGES = json.loads((HERE / "clients.json").read_bytes())
PROFILES = {"astra": "codex", "fable": "claude-code", "kimi": "kimi-code"}


def get_package(name, cache):
    info = PACKAGES[name]
    file = cache / (info["binary"] + ".tgz")
    if "sha512" in info:
        algorithm, digest = "sha512", base64.b64decode(info["sha512"], validate=True)
    else:
        algorithm, digest = "sha256", bytes.fromhex(info["sha256"])

    def check(path):
        with path.open("rb") as f:
            if hashlib.file_digest(f, algorithm).digest() != digest:
                raise ValueError(f"Wrong checksum for {file.name}. Remove the corrupted cache file.")

    if not file.exists():
        print(f"Fetching {name} {info['version']}", flush=True)
        with tempfile.TemporaryDirectory(dir=cache) as tmp:
            part = Path(tmp) / file.name
            with urllib.request.urlopen(info["url"], timeout=120) as src, part.open("xb") as out:
                shutil.copyfileobj(src, out)
            check(part)
            part.replace(file)
    check(file)
    return file


def extract(name, archive, dest):
    with tarfile.open(archive, "r:gz") as tar:
        for member in tar:
            if not member.isfile():
                continue
            path = PurePosixPath(member.name)
            if name == "kimi-code":
                if path.parts[0] != "package" or ".." in path.parts or "\\" in member.name:
                    raise ValueError("Unexpected npm file path")
                file = dest.joinpath(*path.parts)
            elif path.name in (PACKAGES[name]["binary"], "rg", "codex-code-mode-host", "bwrap"):
                file = dest / path.name
            else:
                continue
            file.parent.mkdir(parents=True, exist_ok=True)
            with tar.extractfile(member) as src, file.open("xb") as out:
                shutil.copyfileobj(src, out)
            file.chmod(0o755 if member.mode & 0o111 else 0o644)


def build(profile, base, platform, cache):
    agent = PROFILES[profile]
    package = PACKAGES[agent]
    cache.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="mindustry-player-") as folder:
        context = Path(folder)
        for name in ("bridge.py", "Dockerfile"):
            shutil.copyfile(HERE / name, context / name)
        shutil.copyfile(get_package("python", cache), context / "python.tgz")
        dest = context / "clients"
        dest.mkdir()
        extract(agent, get_package(agent, cache), dest)
        if agent == "kimi-code":
            extract("node", get_package("node", cache), dest)
            if not (dest / "package/dist/main.mjs").is_file():
                raise ValueError("Missing Kimi launcher")
            (dest / "kimi").write_bytes(
                b'#!/bin/sh\nexec /opt/clients/node /opt/clients/package/dist/main.mjs "$@"\n'
            )
        if not (dest / package["binary"]).is_file():
            raise ValueError("Missing CLI executable")
        tag = f"mindustry-local:{profile}-{package['version']}"
        subprocess.run(
            [
                "docker",
                "build",
                "--platform",
                platform,
                "--network",
                "none",
                "--build-arg",
                "PLAYER=" + base,
                "--build-arg",
                "CLIENT=" + package["binary"],
                "--tag",
                tag,
                str(context),
            ],
            check=True,
        )
        return tag
