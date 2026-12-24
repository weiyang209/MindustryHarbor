"""Read official Erekir maps with the project's unmodified-sector probe, offline."""
import argparse
import hashlib
import json
import re
import shutil
import subprocess
import tempfile
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

SERVER = 'f7b899a4038b95b14a824d5f8993984f79d73baa3254c385b6538327f9c0befd'
DEFAULT = 'stronghold intersect atlas marsh siege crossroads ravine crevice peaks basin karst'.split()

def profile(data):
    lines = data.splitlines()
    meta, = [s.split() for s in lines if s.startswith('MAP ')]
    w, h = map(int, meta[2:4])
    rows = [s[2:] for s in lines if s.startswith('G ')]
    if len(rows) != h or any(len(s) != w for s in rows):
        raise ValueError('Incomplete terrain report')
    blocks = Counter()
    cores = Counter()
    for row in lines:
        if row.startswith('B '):
            _, _, _, block, team, _ = row.split()
            blocks[block] += 1
            if block.startswith('core-'):
                cores[team] += 1
    return dict(size=[w,h], limits=list(map(int,meta[5:])) if meta[4]=='true' else None,
                terrain=dict(sorted(Counter(''.join(rows)).items())), cores=dict(cores),
                buildings=sum(blocks.values()), blocks=dict(sorted(blocks.items())))

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('--repo', type=Path, default=Path.cwd())
    p.add_argument('--javac', default='javac')
    p.add_argument('names', nargs='*', default=DEFAULT)
    args=p.parse_args()
    jar=args.repo/'eval_tasks/stronghold-mobilization/tests/runtime/server.jar'
    if hashlib.sha256(jar.read_bytes()).hexdigest()!=SERVER:
        p.error('Expected project v160.7 server.jar. Review other builds separately.')
    probe=Path(__file__).with_name('SectorScan.java')
    result=dict(build='160.7', server_sha256=SERVER, probe_sha256=hashlib.sha256(probe.read_bytes()).hexdigest(), sectors={})
    with ZipFile(jar) as z, tempfile.TemporaryDirectory() as td:
        folder=Path(td)
        shutil.copyfile(jar,folder/'server.jar')
        subprocess.run([args.javac,'-proc:none','--release','21','-cp',str(jar),'-d',td,str(probe)],check=True)
        for f in [folder,*folder.iterdir()]:
            f.chmod(0o755 if f.is_dir() else 0o644)
        for name in args.names:
            if not re.fullmatch(r'[a-z][a-z0-9-]*',name):
                p.error('Invalid sector name')
            path='maps/erekir/'+name+'.msav'
            digest=hashlib.sha256(z.read(path)).hexdigest()
            command=['docker','run','--rm','--platform=linux/amd64','--pull=never','--network=none',
                     '--cap-drop=ALL','--read-only','--user=15002:15002','--security-opt=no-new-privileges',
                     '--memory=1g','-v',td+':/app:ro','--tmpfs','/tmp','-w','/tmp',
                     'eclipse-temurin:21-jre-jammy','java','-XX:ActiveProcessorCount=2','-Duser.home=/tmp',
                     '-Xmx680m','-cp','/app:/app/server.jar','SectorScan',name]
            data=subprocess.check_output(command,timeout=120,text=True)
            row=profile(data)
            result['sectors'][name]=dict(msav_sha256=digest,**row)
    print(json.dumps(result,ensure_ascii=False,indent=2))

if __name__=='__main__':
    main()
