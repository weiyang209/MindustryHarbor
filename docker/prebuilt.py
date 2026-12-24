"""Prepare new Harbor task folders that use only the specified prebuilt images."""
import argparse
import hashlib
import json
from pathlib import Path
import re
import shutil
import tempfile
import tomllib


def prepare(src, dest, manifest):
    src, dest = src.resolve(), dest.resolve()
    split = not (src/'requirements.txt').exists() and (src/'submission/requirements.txt').is_file()
    if dest.exists():
        raise FileExistsError(dest)
    if len(manifest['tasks']) != 11 or len(manifest['images']) != 23:
        raise ValueError('The image manifest must include all 11 tasks and 23 images.')
    if manifest['registry'] is None:
        raise ValueError('No published digests yet.')
    dest.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dest.parent) as tmp:
        stage = Path(tmp) / 'prebuilt'
        stage.mkdir(mode=0o755)
        stage.chmod(0o755)
        if stage.stat().st_mode & 0o055 != 0o055:
            raise ValueError('Choose an output directory on APFS or ext4')
        for task, refs in manifest['tasks'].items():
            if not re.fullmatch(r'eval_tasks/stronghold-mobilization|train_tasks/d\d\d-[a-z0-9-]+', task):
                raise ValueError(task)
            folder, out = src / task, stage / task
            if split and task.startswith("eval_tasks/"):
                folder = src / "submission" / task
            for rel, expected in manifest['inputs'][task].items():
                if rel not in ('instruction.md','solution/solve.sh','tests/test.sh','task.toml',
                                'tests/docker-compose.yaml','environment/docker-compose.yaml'):
                    raise ValueError(rel)
                if hashlib.sha256((folder/rel).read_bytes()).hexdigest() != expected:
                    raise ValueError(f'{task}/{rel} differs from the approved image release')

            def image(role):
                tag = refs[role]
                name = manifest['registry'] + '@' + manifest['images'][tag]['registry_digest']
                if not re.fullmatch(r'cr\.hf\.co/[a-z0-9._-]+/[a-z0-9._-]+@sha256:[0-9a-f]{64}', name):
                    raise ValueError(name)
                return name

            out.mkdir(parents=True)
            for f in ('instruction.md', 'solution/solve.sh', 'tests/test.sh'):
                (out/f).parent.mkdir(exist_ok=True)
                shutil.copyfile(folder/f, out/f)
                (out/f).chmod(0o755 if f.endswith('.sh') else 0o644)
            config = (folder/'task.toml').read_text()
            for section, role in [('environment', 'player'), ('verifier.environment', 'verifier')]:
                header = '[' + section + ']\n'
                if config.count(header) != 1:
                    raise ValueError(section)
                config = config.replace(header, header + f'docker_image = "{image(role)}"\n')
            decoded = tomllib.loads(config)
            if decoded['verifier']['environment_mode'] != 'separate' or decoded['agent']['user'] != 'player':
                raise ValueError(task)
            (out/'task.toml').write_text(config)
            for part in ('environment', 'tests'):
                path = part + '/docker-compose.yaml'
                data = (folder/path).read_text()
                data = data.replace('    build:\n      network: none\n', '')
                if part == 'environment':
                    data = re.sub(r'    image: [^\n]+\n', '', data)
                    data = data.replace('    build:\n      context: ./engine\n      network: none\n',
                                        '    image: ' + image('engine') + '\n')
                if ('build:' in data or data.count('network_mode: none') != (2 if part == 'environment' else 1)
                        or (part == 'environment' and '    image: ' + image('engine') not in data)):
                    raise ValueError(path)
                (out/path).parent.mkdir(exist_ok=True)
                (out/path).write_text(data)
        shutil.copyfile((src/'submission' if split else src)/'requirements.txt', stage/'requirements.txt')
        for path in stage.rglob('*'):
            path.chmod(0o755 if path.is_dir() or path.suffix=='.sh' else 0o644)
        stage.rename(dest)
        print(f'Prepared {len(manifest["tasks"])} prebuilt tasks at {dest}')


if __name__ == '__main__':
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('source', type=Path, help='Task root with eval_tasks/ and train_tasks/')
    parser.add_argument('manifest', type=Path)
    parser.add_argument('destination', type=Path, help='New directory on APFS or ext4')
    args = parser.parse_args()
    prepare(args.source, args.destination, json.loads(args.manifest.read_text()))
