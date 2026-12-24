"""Join existing local pilot receipts to a frozen review. Never launches a model."""
import argparse
import re
import json
from pathlib import Path
from audit_runs import audit, check, local, sha
from difficulty import require_reviewable

def read(path):
    return json.loads(path.read_bytes())

def join(root, card):
    """Find exact-engine trials, then audit commands, model, initial state and score together."""
    build=card['files']['tests/runtime/build.sha256']
    extra=[]
    existing={local(root,x['acceptance']).resolve() for x in card['cases'] if x['role']=='model'}
    for path in sorted((root/'rollouts').glob('*/*/accepted.json')):
        a=read(path)
        if a.get('mode')!='paid' or a.get('build')!=build or path.resolve() in existing:
            continue
        check(path.resolve().is_relative_to(root.resolve()),'outside pilot receipt')
        trials=[f.parent.parent for f in (path.parent/'jobs').glob('*/*/agent/trajectory.json')
                if sha(f)==a['trajectory']]
        check(len(trials)==1,'missing or duplicate pilot job: '+path.parent.name)
        t=trials[0]
        extra.append(dict(id='pilot-'+a['trajectory'][:16],role='model',source=t.relative_to(root).as_posix(),
                          acceptance=path.relative_to(root).as_posix(),client=a['client'],model=a['model'],
                          manifest_sha256=sha(t/'verifier/manifest'),reward=float(a['reward'])))
    return dict(card,cases=[*card['cases'],*extra])

def sent_batches(frames):
    """Count public successful tungsten transfers, excluding attempts and queries."""
    sent={}
    step=0
    lines=iter(frames.splitlines())
    for line in lines:
        if not re.match(r'^REQUEST [0-9]+ step ',line):
            continue
        step+=1
        response=next(lines,'')
        if response.startswith('orders '):
            amount=sum(map(int,re.findall(r'\bsent_(\d+)\b',response)))
            if amount>0:
                sent[step]=amount
    return sent

def interpretation(reward,entered,target):
    if reward==1:
        return 'inspect_clean_pass'
    if target:
        return 'inspect_later_loss'
    if not entered:
        return 'separate_prerequisite'
    return 'inspect_target_failure'

def screen(root,card):
    reviewed=join(root,card)
    report=audit(root,reviewed)
    d=report['difficulty']
    pilots=[]
    transfers={}
    for item in reviewed['cases']:
        v=local(root,item['source'])/'verifier'
        sent=sent_batches((v/'frames').read_text())
        if sent:
            transfers[item['id']]=dict(by_batch=sent,total=sum(sent.values()),last=max(sent))
        if item['role']!='model':
            continue
        steps=[json.loads(x[5:]) for x in (v/'commands').read_text().splitlines() if x.startswith('step ')]
        row=d['rows'][item['id']]
        pilots.append(dict(model=item['model'],reward=item['reward'],active=sum(bool(s) for s in steps),
            batches=len(steps),maximum=card['steps'],acceptance=item['acceptance'],
            entered=row['entered'],target=row['target_met'],case=item['id'],
            follow_up=interpretation(item['reward'],row['entered'],row['target_met'])))
    issues=list(d['issues'])
    index=root/'candidate_tasks/index.json'
    if index.exists():
        for entry in read(index):
            if entry['path']==card['task'] and entry['kind']=='held':
                issues.append('held: '+entry.get('reason','pending redesign'))
    return dict(id=card['id'],task=card['task'],build=report['build'],pilots=pilots,
                checkpoint=d['check_step'],target_labels=d['target_labels'],
                disposition='hold' if issues else d['disposition'],issues=issues,calibration=d['calibration'],
                replacement_untested=bool(card.get('replaces') and not pilots),transfers=transfers)

def require_screen(root,card):
    joined=join(root,card)
    require_reviewable(audit(root,joined))
    return joined

if __name__=='__main__':
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument('reviews',nargs='+',type=Path)
    p.add_argument('--repo',type=Path,default=Path.cwd())
    args=p.parse_args()
    rows=[screen(args.repo.resolve(),read(c)) for c in args.reviews]
    print(json.dumps(rows,ensure_ascii=False,indent=2))
    raise SystemExit(int(any(row['disposition']=='hold' for row in rows)))
