"""Verify the released nine-run dataset, without executing any agent output."""
import argparse
import csv
from collections import Counter
import hashlib
import json
from pathlib import Path
import subprocess


def check(ok, label):
    if not ok:
        raise ValueError(label)


def sha(file):
    with file.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def verify(root, decode=False):
    data = root / 'rollouts'
    replays = root / 'replays'
    index = json.loads((replays / 'index.json').read_bytes())
    sums = (data / 'SHA256SUMS').read_text().splitlines()
    files = {path: h for h, path in (line.split('  ', 1) for line in sums)}
    required = ('trajectory.json', 'actions.tsv', 'frames.txt', 'states.txt', 'final.txt',
                'breakdown.json', 'reward.txt', 'replay.mp4')
    check(len(index) == 9 and len(sums) == 72 and set(files) == {
        f'{key}/{path}' for key in index for path in required}, 'inventory')
    totals = Counter()
    for name, row in index.items():
        trial = data / name
        for file in required:
            check(sha(trial / file) == files[f'{name}/{file}'], f'{name}/{file}: SHA-256')
        commands = replays / (name + '.commands')
        for file, path in (('commands', commands), ('frames', trial / 'frames.txt'),
                           ('states', trial / 'states.txt'), ('final', trial / 'final.txt'),
                           ('breakdown.json', trial / 'breakdown.json')):
            check(sha(path) == row['sha256'][file], name + ' replay index: ' + file)
        raw = commands.read_text(encoding='utf8').splitlines()
        with (trial/'actions.tsv').open(encoding='utf8', newline='') as f:
            actions = list(csv.DictReader(f, delimiter='\t'))
        check(len(raw) == len(actions) == row['commands'], name + ' count')
        requests = [line for line in (trial/'frames.txt').read_text(encoding='utf8').splitlines()
                    if line.startswith('REQUEST ')]
        check(requests == [f'REQUEST {i} {cmd}' for i, cmd in enumerate(raw, 1)], name + ' requests')
        for i, action in enumerate(actions, 1):
            check(int(action['request']) == i and action['command'] == raw[i-1], name + ' command')
            check(float(action['video_s']) == 2 * int(action['batch']) <= 150, name + ' time')
        end = dict(x.split('=', 1) for x in (trial/'final.txt').read_text().split()[1:])
        check(end['attack_ticks'] == '36000' and end['guard_ticks'] == '0'
              and end['reward'] == row['reward'] == (trial/'reward.txt').read_text().strip(), name + ' end')
        steps = json.loads((trial/'trajectory.json').read_bytes())['steps']
        check([s['step_id'] for s in steps] == list(range(1, len(steps)+1)), name + ' step sequence')
        calls = Counter(c['tool_call_id'] for s in steps for c in s.get('tool_calls', []))
        results = Counter(r['source_call_id'] for s in steps
                          for r in (s.get('observation') or {}).get('results', []))
        check(calls == results and set(calls.values()) == {1}, name + ' tool results')
        if decode:
            args = ['ffprobe', '-v', 'error', '-count_frames', '-select_streams', 'v:0',
                    '-show_entries', 'stream=width,height,nb_read_frames,duration,avg_frame_rate',
                    '-of', 'json', str(trial/'replay.mp4')]
            out = subprocess.run(args, check=True, capture_output=True)
            check(not out.stderr, name + ' decode errors')
            stream, = json.loads(out.stdout)['streams']
            check((stream['width'], stream['height'], int(stream['nb_read_frames']),
                   float(stream['duration']), stream['avg_frame_rate']) == (1600, 900, 3099, 154.95, '20/1'),
                  name + ' video')
        totals.update(steps=len(steps), tool_calls=len(calls), commands=len(raw))
        print(f'{name}: {len(steps)} ATIF steps, {len(calls)} tool pairs, {len(raw)} commands', flush=True)
    print(dict(totals), 'videos decoded' if decode else 'videos verified by hash')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--root', type=Path, default=Path.cwd())
    parser.add_argument('--decode', action='store_true', help='Also decode all nine videos with ffprobe')
    opts = parser.parse_args()
    verify(opts.root, opts.decode)
