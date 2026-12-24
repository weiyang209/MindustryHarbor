"""Check published cards, optionally recompute difficulty with the pinned game engines."""
import argparse
import base64
import hashlib
import json
from pathlib import Path
import re
import subprocess
import tempfile

from audit_runs import action_shape, check, local, sha
from difficulty import assess, validate_contract

ASSETS = Path(__file__).resolve().parents[1] / "assets"
FILES = ["commands", "frames", "states", "final", "breakdown.json"]
# No trajectory or supplied text is evaluated as shell. Commands go to stdin only.
REPLAY = """set -euo pipefail
/opt/hold/launch replay /srv/hold/result > replay.log
cd result
java -Xmx64m -cp /opt/hold/classes Grading states final > breakdown.json
for f in commands frames states final breakdown.json; do base64 -w0 "$f"; echo; done
"""


def read(path):
    return json.loads(path.read_bytes())


def digest(data):
    return hashlib.sha256(data).hexdigest()


def verify_card(root, card, evidence):
    name = card['id']
    task = local(root, card['task'])
    check(card['status'] == 'approved' and task.parent == root / 'train_tasks', name + ' registration')
    for path, expected in card['files'].items():
        check(sha(local(task, path)) == expected, name + ' changed ' + path)
    for sub in ('tests/runtime', 'environment/engine/runtime'):
        base = task / sub
        sums = base / 'build.sha256'
        check(sha(sums) == card['files']['tests/runtime/build.sha256'], name + ' build')
        for line in sums.read_text().splitlines():
            expected, path = line.split('  ', 1)
            check(sha(local(base, path)) == expected, name + ' changed ' + path)
    validate_contract(card)
    cases = {c['id']: c for c in card['cases']}
    check(len(cases) == len(card['cases']) and cases.keys() == evidence.keys(), name + ' incomplete cases')
    roles = {c['role'] for c in cases.values()}
    check({'solution', 'repeat', 'noop', 'near_miss', 'baseline', 'contrast'} <= roles, name + ' controls')
    solutions = [k for k in cases if cases[k]['role'] == 'solution']
    check(len(solutions) >= 2 and len({cases[k]['family'] for k in solutions}) == len(solutions),
          name + ' solution families')
    shapes = set()
    for key, row in evidence.items():
        case = cases[key]
        role = case['role']
        orders = row['commands']
        hashes = row['sha256']
        label = name + '/' + key
        check(re.fullmatch(r'[a-z0-9_-]+', key), label + ' invalid key')
        check(set(hashes) == set(FILES) and all(re.fullmatch('[a-f0-9]{64}', h) for h in hashes.values()),
              label + ' invalid hashes')
        check(digest(encode(orders)) == hashes['commands'], label + ' command digest')
        check(orders and len(orders) <= card['command_budget'] + int(orders[-1] == 'submit'), label + ' budget')
        for idx, cmd in enumerate(orders):
            check(re.fullmatch(r'(?:look|help|(?:inspect|view) [0-9 -]+|step \[.*\])', cmd)
                  or (cmd == 'submit' and idx == len(orders)-1), label + ' action')
        steps = [json.loads(cmd[5:]) for cmd in orders if cmd.startswith('step ')]
        check(len(steps) <= card['steps'], label + ' batches')
        value = case['reward']
        check(0 <= value <= card['partial_cap'] or value == 1, label + ' score range')
        if role == 'solution':
            check(value == 1 and case['difference'].strip(), label + ' strategy')
            shapes.add(json.dumps(action_shape(steps)))
        elif role == 'repeat':
            check(case['of'] in solutions and hashes == evidence[case['of']]['sha256'] and value == 1,
                  label + ' repeat drift')
        elif role == 'noop':
            check(not any(steps) and value == 0, label + ' idle')
        elif role == 'baseline':
            check(value < 1, label + ' shortcut')
        elif role == 'near_miss':
            check(0 < value < 1, label + ' near miss')
        elif role == 'model':
            check(value in card['checks']['pilot']['scores'], label + ' pilot mismatch')
    check(len(shapes) == len(solutions), name + ' duplicate action structures')


def encode(orders):
    return ('\n'.join(orders)+'\n').encode()


def replay(root, card, case, sample, tmp):
    manifest = read(root / 'docker/images.json')
    ref = manifest['tasks'][card['task']]['verifier']
    meta = manifest['images'][ref]
    check(meta['runtime_manifest_sha256'] == card['files']['tests/runtime/build.sha256'], 'image build')
    image = manifest['registry'] + '@' + meta['registry_digest']
    cmd = ['docker', 'run', '--platform', manifest['platform'], '--rm', '-i', '--user', 'keeper',
           '--network', 'none', '--memory', '2g', '--cpus', '2', '--security-opt',
           'no-new-privileges=true', image, 'bash', '-c', REPLAY]
    out = subprocess.run(cmd, input=encode(sample['commands']), stdout=subprocess.PIPE, stderr=subprocess.PIPE, check=True)
    files = dict(zip(FILES, (base64.b64decode(s, validate=True) for s in out.stdout.splitlines()), strict=True))
    key = case['id']
    check({k: digest(v) for k, v in files.items()} == sample['sha256'], key + ' replay mismatch')
    grade = json.loads(files['breakdown.json'])
    value = grade['reward']
    check(value == case['reward'] == sum(grade['points_cents'].values()) / 100, key + ' score')
    check(grade['success'] is (value == 1), key + ' completion')
    if value == 1:
        end = dict(x.split('=', 1) for x in files['final'].decode().split()[1:])
        check(int(end['guard_ticks']) == card['guard_ticks'] and int(end['batches']) == card['steps'],
              key + ' incomplete win')
    folder = tmp / key
    folder.mkdir()
    for k in ('frames', 'states'):
        (folder / k).write_bytes(files[k])
    steps = [json.loads(s[5:]) for s in sample['commands'] if s.startswith('step ')]
    print(f"  {key}  {value:.2f}  5/5 SHA-256", flush=True)
    return dict(verifier=folder, steps=steps, structure=action_shape(steps), version=case.get('version'),
                initial=files['states'].splitlines()[0]+b'\n'+files['frames'].split(b'REQUEST ', 1)[0],
                score=value, points=grade['points_cents'])


def review(root, name, execute, one):
    card = read(ASSETS / 'cards' / (name+'.json'))
    evidence = read(ASSETS / 'calibration' / (name+'.json'))
    check(name == card['id'], 'wrong card')
    verify_card(root, card, evidence)
    expected = card['checks']
    print(f"{name}  {card['primary']}  {len(evidence)} cases  {card['decision']}", flush=True)
    if not execute:
        return
    check(one is None or one in evidence, 'unknown case')
    with tempfile.TemporaryDirectory() as temp:
        runs = {c['id']: replay(root, card, c, evidence[c['id']], Path(temp))
                for c in card['cases'] if one is None or one == c['id']}
        if one is not None:
            return
        check(len({r['initial'] for r in runs.values()}) == 1, name + ' different reset')
        result = assess(card, runs)
        check(result['disposition'] == 'review', name + ' hold: ' + ', '.join(result['issues']))
        current = dict(peak_simple=result['best_simple'], gain_cents=result['non_completion_gain_cents'],
                       linked_cents=result['linked_gain_cents'], pilot=result['models'][0])
        check(current == expected and len(result['models']) == 1, name + ' calibration drift')
        print(json.dumps(current, ensure_ascii=False), flush=True)


if __name__ == '__main__':
    p = argparse.ArgumentParser(description=__doc__)
    names = sorted(path.stem for path in (ASSETS / 'cards').glob('D[0-9][0-9].json'))
    p.add_argument('task', type=str.upper, choices=['ALL', *names])
    p.add_argument('--root', type=Path, default=Path.cwd())
    p.add_argument('--replay', action='store_true', help='Run the pinned verifier images in Docker')
    p.add_argument('--case', help='Replay one case only, without the cross-case difficulty test')
    a = p.parse_args()
    if a.case and (a.task == 'ALL' or not a.replay):
        p.error('--case needs one task with --replay')
    print('Game replay' if a.replay else 'Static checks only. Use --replay for independent engine verification.')
    for task_id in (names if a.task == 'ALL' else [a.task]):
        review(a.root.resolve(), task_id, a.replay, a.case)
