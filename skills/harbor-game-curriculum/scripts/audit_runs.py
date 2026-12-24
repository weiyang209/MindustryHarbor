"""Offline consistency checks for a Stronghold-style authoring registry and Harbor receipts."""
import argparse
import hashlib
import json
import math
import re
from pathlib import Path
from difficulty import assess

def check(ok, why):
    if not ok:
        raise ValueError(why)

def sha(path):
    return hashlib.sha256(path.read_bytes()).hexdigest()

def local(base, name):
    path=(base/name).resolve()
    check(path.is_relative_to(base.resolve()), 'path outside root')
    return path

def digest_tree(task):
    return {p.relative_to(task).as_posix():sha(p) for p in sorted(task.rglob('*'))
            if p.is_file() and not p.name.startswith('._') and p.name!='.DS_Store'}

def action_shape(steps):
    batches=[]
    for batch in steps:
        ops=sorted((a['op'],tuple(sorted(a.get('units',[]))),a.get('block','')) for a in batch)
        if ops:
            batches.append(ops)
    return batches

def match_orders(v, expected, role):
    """Only an independently verified early loss can consume fewer trailing waits."""
    actual=(v/'commands').read_text().splitlines()
    if actual==expected:
        return
    msg='copied commands differ'
    check(role in ('baseline','contrast') and actual and actual[-1].startswith('step ')
          and len(actual)<len(expected) and actual==expected[:len(actual)]
          and all(x=='step []' for x in expected[len(actual):]),msg)
    end=(v/'final').read_text().strip()
    batches=sum(x.startswith('step ') for x in actual)
    check(end.startswith('END batches='+str(batches)+' ') and ' lost=true success=false ' in end
          and (v/'frames').read_text().splitlines()[-1]==end
          and int((v/'states').read_text().splitlines()[-1].split()[0])==batches
          and float((v/'reward.txt').read_text())==0,msg)


def record(root, item, card, build):
    trial=local(root,item['source'])
    v=trial/'verifier'
    result=json.loads((trial/'result.json').read_bytes())
    label=item['id']
    check(result['reward_valid'] is True and result['exception_info'] is None and
          result['verifier_environment_mode']=='separate',label+' invalid trial')
    engine=(v/'engine-host').read_text().strip()
    verifier=(v/'verifier-host').read_text().strip()
    check(engine and verifier and engine!=verifier,label+' separate verifier')
    check(sha(v/'build.sha256')==build,label+' unexpected scenario')
    expected='commands frames states final build.sha256 engine-host'.split()
    manifest=(v/'manifest').read_text().splitlines()
    check(manifest==[sha(v/x)+'  '+x for x in expected],label+' receipt mismatch')
    check(sha(v/'manifest')==item['manifest_sha256'],label+' unregistered receipt')
    state=(v/'states').read_bytes().splitlines()[0]
    frames=(v/'frames').read_text()
    initial=frames.split('REQUEST ')[0].encode()
    commands=(v/'commands').read_text().splitlines()
    check(initial.startswith(b'OPEN') and state and commands and commands==
          re.findall(r'^REQUEST [0-9]+ (.*)$',frames,re.M),label+' public response mismatch')
    check(len(commands)<=card['command_budget']+int(commands[-1]=='submit'),label+' budget')
    check(all(c=='submit' and i==len(commands)-1 or c.split()[0] in
              ('look','view','inspect','step','help') for i,c in enumerate(commands)),label+' action')
    steps=[json.loads(c[5:]) for c in commands if c.startswith('step ')]
    check(len(steps)<=card['steps'],label+' over step limit')
    final=dict(t.split('=',1) for t in (v/'final').read_text().strip().split()[1:])
    detail=json.loads((v/'breakdown.json').read_bytes())
    score=float((v/'reward.txt').read_text())
    check(0<=score<=1 and math.isfinite(score) and score==item['reward']==float(final['reward'])==
          result['verifier_result']['rewards']['reward']==detail['reward']==sum(detail['points_cents'].values())/100,
          label+' inconsistent reward')
    check(final['success'] in ('true','false') and detail['success'] is (score==1)
          and (final['success']=='true')==(score==1),label+' inconsistent success')
    role=item['role']
    check(role in ('solution','repeat','noop','near_miss','baseline','contrast','model'),label+' unknown role')
    version=None
    if role!='model':
        check(result['agent_info']['name']=='oracle',label+' wrong client')
    else:
        check(result['agent_info']['name']==item['client']!='oracle',label+' wrong model client')
        receipt=json.loads(local(root,item['acceptance']).read_bytes())
        version=receipt['version']
        check(version and result['agent_info']['version']==version and receipt['client']==item['client'],
              label+' wrong model receipt client')
        check(receipt['mode']=='paid' and receipt['build']==build and receipt['model']==item['model']
              and receipt['commands']==sha(v/'commands') and receipt['trajectory']==sha(trial/'agent/trajectory.json')
              and float(receipt['reward'])==score,label+' model receipt')
    if role in ('solution','repeat'):
        check(score==1 and final['lost']=='false' and int(final['batches'])==card['steps'] and
              int(final['guard_ticks'])==card['guard_ticks'],label+' incomplete win')
    if role=='noop':
        check(not any(steps) and score==0,label+' idle progress')
    if role=='near_miss':
        check(0<score<1,label+' missing partial score')
    if role=='baseline':
        check(score<1,label+' easy shortcut')
    if score<1:
        check(score<=card['partial_cap'],label+' failed run above cap')
    # Ignore pure queries, empty waits, order within a move and destination jitter.
    # Human review still needed for semantically equivalent policies.
    if role in ('solution','contrast') or 'orders' in item:
        path=local(root,item['orders'])
        if 'orders_sha256' in item:
            check(sha(path)==item['orders_sha256'],label+' planned orders changed')
        match_orders(v,path.read_text().splitlines(),role)
    return dict(verifier=v,steps=steps,points=detail['points_cents'],version=version,
                initial=hashlib.sha256(state+b'\n'+initial).hexdigest(),structure=action_shape(steps),
                files=tuple(sha(v/x) for x in expected[:5]),trial=result['id'],score=score)

def audit(root, card):
    task=local(root,card['task'])
    files=digest_tree(task)
    check(files==card['files'],'frozen task files changed')
    build=files['tests/runtime/build.sha256']
    check(build==files['environment/engine/runtime/build.sha256'],'runtime mismatch')
    check(0<card['partial_cap']<1 and card['steps']>0 and card['command_budget']>=card['steps'],'limits')
    for field in ('ability','lineage','decision','observable','failure','holdout','review'):
        check(card[field].strip(),field+' missing')
    for path in card['sources']:
        check(local(root,path).is_file(),path+' missing')
    check(card['sources'],'missing evidence')
    cases=card['cases']
    met={i['id']:record(root,i,card,build) for i in cases}
    check(len(met)==len(cases)==len({x['trial'] for x in met.values()}),'duplicates')
    trajectories=[json.loads(local(root,c['acceptance']).read_bytes())['trajectory']
                  for c in cases if c['role']=='model']
    check(len(trajectories)==len(set(trajectories)),'duplicate model trajectory')
    check(len({x['initial'] for x in met.values()})==1,'different reset')
    roles={c['role'] for c in cases}
    check({'solution','repeat','near_miss','noop','baseline'}<=roles,'missing controls')
    wins={c['id']:c for c in cases if c['role']=='solution'}
    check(len(wins)>=2 and len({c['family'].strip() for c in wins.values()})==len(wins),'strategy families')
    sig=set()
    for n,w in wins.items():
        check(w['family'].strip() and w['difference'].strip(),n+' missing strategy review')
        sig.add(json.dumps(met[n]['structure']))
    check(len(sig)==len(wins),'solution changes only coordinates, labels, waits or queries')
    for c in cases:
        if c['role']=='repeat':
            check(c['of'] in wins and met[c['id']]['files']==met[c['of']]['files'],'nondeterministic replay')
    probe_path=local(root,card['negative_tests'])
    check(sha(probe_path)==card['probe_sha256'],'negative tests changed')
    probes=json.loads(probe_path.read_bytes())
    check(probes['test_sha256']==files['tests/test.sh'] and probes['runtime_sha256']==build,'wrong verifier or runtime')
    check(probes['valid_idle']==dict(exit=0,mismatches=[],rewards=['0.000000']),'missing positive control')
    for name,bad in [('forged_frames',['frames']),('forged_state_and_final',['states','final']),('extra_file',[])]:
        probe=probes[name]
        check(probe['exit'] == (2 if bad else 1) and probe['mismatches']==bad and not probe['rewards'],name+' unverified')
    return dict(id=card['id'],build=build,policies=list(wins),scores={n:x['score'] for n,x in met.items()},
                difficulty=assess(card,met))

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('card',type=Path)
    parser.add_argument('--repo',type=Path,default=Path.cwd())
    opt=parser.parse_args()
    try:
        report=audit(opt.repo,json.loads(opt.card.read_bytes()))
    except (ValueError,TypeError,IndexError,KeyError,OSError) as e:
        parser.error(str(e))
    print('Offline evidence checks only. No model, simulator or training run.')
    print(json.dumps(report,indent=2))
