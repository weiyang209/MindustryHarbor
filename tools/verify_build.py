"""Recompile game adapters in a temporary directory and compare both packaged runtimes."""
from __future__ import annotations

import hashlib
import os
from pathlib import Path
import shutil
import subprocess
import tempfile

ROOT = Path(__file__).resolve().parents[1]
JAR_SHA = "f7b899a4038b95b14a824d5f8993984f79d73baa3254c385b6538327f9c0befd"
ASM = "java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED"


def digest(path: Path) -> str:
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def classes(root: Path) -> dict[str, str]:
    return {p.relative_to(root).as_posix(): digest(p) for p in root.rglob("*.class")}


def tool(name: str) -> str:
    home = os.environ.get("JAVA_HOME")
    exe = name + (".exe" if os.name == "nt" else "")
    result = shutil.which(str(Path(home) / "bin" / exe) if home else exe)
    if not result:
        raise SystemExit("Install JDK 21 and set JAVA_HOME or PATH.")
    return result


def rebuild(task: Path, scratch: Path) -> None:
    engine = task / "environment" / "engine"
    jar = engine / "runtime" / "server.jar"
    if digest(jar) != JAR_SHA:
        raise RuntimeError(f"{task.name}: unexpected Mindustry server")
    src = engine if task.parent.name == "eval_tasks" else ROOT / "src" / task.name
    output = scratch / task.name
    output.mkdir()
    subprocess.run([tool("javac"), "-proc:none", "--release", "21", "-encoding", "UTF-8",
                    "-cp", jar, "-d", output, *sorted(src.glob("*.java")),
                    task / "environment" / "Client.java"], check=True)
    subprocess.run([tool("java"), "--add-exports", ASM, "-cp", scratch, "Schedule",
                    jar, output], check=True)
    built = classes(output)
    if digest(output / "Client.class") != digest(task / "environment/client/Client.class"):
        raise RuntimeError(f"{task.name}: player client mismatch")
    for dest in (engine / "runtime", task / "tests/runtime"):
        supplied = classes(dest / "classes")
        diff = sorted(k for k in built.keys() | supplied.keys() if built.get(k) != supplied.get(k))
        if diff:
            raise RuntimeError(f"{task.name}: class differences: {diff}")
        if digest(dest / "server.jar") != JAR_SHA:
            raise RuntimeError(f"{task.name}: verifier JAR mismatch")
    print(f"{task.name}  {len(built)} classes, both runtimes and player match", flush=True)


def main() -> None:
    tasks = sorted(ROOT.glob("eval_tasks/*/task.toml")) + sorted(ROOT.glob("train_tasks/*/task.toml"))
    if len(tasks) != 11:
        raise ValueError("Expected 11 Harbor tasks")
    with tempfile.TemporaryDirectory() as tmp:
        work = Path(tmp)
        subprocess.run([tool("javac"), "-proc:none", "--add-exports", ASM, "-d", work,
                        ROOT / "src/Schedule.java"], check=True)
        for config in tasks:
            rebuild(config.parent, work)


if __name__ == "__main__":
    main()
