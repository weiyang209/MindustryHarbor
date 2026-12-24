"""Read-only design review for MindustryHarbor, using the current task registers."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import unicodedata

BUILD = "tests/runtime/build.sha256"


def read(path):
    return json.loads(path.read_bytes())


def inventory(root, register=None):
    """Index by full directory name. A promoted card can still have a historical binding."""
    base = root / "candidate_tasks"
    register = register or Path(__file__).resolve().parents[1] / "assets/cards"
    items = {}
    for file in sorted(register.glob("D[0-9]*.json")):
        c = read(file)
        slug = Path(c["task"]).name
        if (c["status"] != "approved" or c["id"] != file.stem or
                c["task"] != "train_tasks/" + slug or slug in items):
            raise ValueError("invalid training registration " + file.name)
        items[slug] = c
    actual = {p.parent.name for p in (root / "train_tasks").glob("*/task.toml")}
    if actual != set(items):
        raise ValueError("training inventory differs from assets/cards")
    if not (base / "index.json").is_file():
        if base.is_dir() and any(base.rglob("task.toml")):
            raise ValueError("candidate tasks require candidate_tasks/index.json")
        return items
    for row in read(base / "index.json"):
        slug, kind = row["id"], row["kind"]
        if slug in items or kind not in ("candidate", "control", "held") or not re.fullmatch("[a-z0-9-]+",slug):
            raise ValueError("invalid candidate " + slug)
        folder = "candidate_tasks/" + ("controls/" if kind=="control" else "") + slug
        if row["path"] != folder or not (root / folder / "task.toml").is_file():
            raise ValueError("invalid candidate path " + slug)
        binding = base / "designs/bound" / (slug + ".json")
        if kind in ("candidate","held") and binding.exists():
            c = read(binding)
            if c["task"] != folder or c["status"] != "candidate":
                raise ValueError("invalid bound card " + slug)
        else:
            # Older candidates lack decision metadata. Include their actual player brief
            # and build, never infer a primary capability from the title.
            brief = (root / folder / "instruction.md").read_text(encoding="utf8")
            build = root / folder / BUILD
            c = dict(task=folder, status="unbound" if kind=="candidate" else "control",
                     brief=brief.strip().split("\n\n")[:3],
                     files={BUILD:hashlib.sha256(build.read_bytes()).hexdigest()} if build.exists() else {})
        if kind == "held": c["status"]="held"
        items[slug] = c
    return items


def normalized(text):
    return ''.join(c for c in unicodedata.normalize("NFKC",text).casefold() if c.isalnum())


def compare(proposal, known):
    """Shared capability, map, evidence or strategy is a review lead, never proof."""
    conflicts, signals = [], []
    for k in ("id","design_id","decision_key"):
        if proposal.get(k) and proposal[k] == known.get(k):
            conflicts.append(k)
    build = proposal.get("files",{}).get(BUILD)
    if build and build == known.get("files",{}).get(BUILD):
        conflicts.append("runtime")
    for k in ("decision","distinctive_test"):
        a, b = (normalized(c.get(k,"")) for c in (proposal,known))
        if a and a == b:
            conflicts.append(k)
        elif a and b and re.sub(r"\d+","",a) == re.sub(r"\d+","",b):
            signals.append(k + "_numeric_change")
    for k in ("primary","lineage","chain","map"):
        if proposal.get(k) and proposal[k] == known.get(k):
            signals.append(k)
    if set(proposal.get("anchors",[])).intersection(known.get("anchors",[])):
        signals.append("anchors")
    if known["status"] in ("unbound","control"):
        signals.append("inspect_brief")
    return dict(conflicts=conflicts, signals=signals)


def report(items, proposal=None):
    rows = []
    for slug, card in items.items():
        row = dict(slug=slug, status=card["status"])
        if "task" in card:
            row["brief_path"] = card["task"] + "/instruction.md"
        for key in ("primary","decision_key","decision","observable","distinctive_test","chain","brief"):
            if card.get(key):
                row[key] = card[key]
        if proposal is not None:
            row.update(compare(proposal, card))
        rows.append(row)
    return rows


def check_new(card, items):
    """Applied to new registrations only. Meaning and evidence require human review."""
    nearest = {name for name, old in items.items() if old["status"] != "control"}
    superseded=set()
    previous=card.get('replaces')
    while previous:
        old=items.get(previous)
        if previous in superseded or not old or old["status"]!="held":
            raise ValueError("missing, cyclic or active replacement "+previous)
        superseded.add(previous)
        previous=old.get("replaces")
    for name, old in items.items():
        conflict = compare(card,old)["conflicts"]
        if name in superseded and card.get("comparison",{}).get("nearest")==card.get("replaces"):
            keys=("id","primary","design_id","lineage","decision_key")
            if all(old.get(k) and old[k]==card.get(k) for k in keys) and set(conflict)<=set(keys):
                continue
        if conflict:
            raise ValueError("already covered by " + name + " (" + ", ".join(conflict) + ")")
    if not nearest:
        return
    note = card.get("comparison")
    if not isinstance(note,dict) or note.get("nearest") not in nearest:
        raise ValueError("comparison.nearest must name a retained task by its full directory name")
    for key in ("old_policy","separating_test"):
        if not isinstance(note.get(key),str) or not note[key].strip():
            raise ValueError("missing comparison." + key)


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--root",type=Path,default=Path.cwd())
    cli.add_argument("--card",type=Path,help="Compare an unregistered design or authored card")
    args=cli.parse_args()
    try:
        current = inventory(args.root)
        print(json.dumps(report(current,read(args.card) if args.card else None),ensure_ascii=False,indent=2))
    except (OSError,ValueError,KeyError,TypeError) as exc:
        cli.error(str(exc))
