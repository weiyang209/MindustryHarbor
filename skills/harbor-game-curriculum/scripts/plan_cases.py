"""Build a bounded, reproducible design queue. No game execution or provider calls."""
import argparse
import hashlib
import itertools
import json
from pathlib import Path
from difficulty import validate_plan


def key(value):
    return hashlib.sha256(json.dumps(value, sort_keys=True, separators=(',', ':'),
                                     ensure_ascii=False, allow_nan=False).encode()).hexdigest()


def need(ok, reason):
    if not ok:
        raise ValueError(reason)


def plan(spec, sectors):
    seen, groups, names = set(), {}, set()
    decisions=set()
    jobs, reject = [], []
    need(spec.get('families'), 'empty plan')
    for f in spec['families']:
        name=f['id']
        need(name and name not in names,'duplicate or missing family')
        names.add(name)
        split=f['split']
        need(split in ('train','validation','holdout'),name+' split')
        for field in ('lineage','prefix','map','skill','decision','feedback','measure','opposite','risk'):
            need(isinstance(f[field],str) and f[field].strip(),name+' '+field)
        need(f['map'] in sectors,name+' unprofiled map')
        contract=f['contract']
        validate_plan(contract.get('difficulty_plan'))
        for field in ('primary','decision_key','origin','invariant','new_decision','counterexample','limitation'):
            need(isinstance(contract.get(field),str) and contract[field].strip(),name+' missing '+field)
        need(contract['decision_key'] not in decisions,name+' repeated decision: attach as probe')
        decisions.add(contract['decision_key'])
        need(isinstance(contract['chain'],list) and len(set(contract['chain']))>=3 and
             all(x.strip() for x in contract['chain']),name+' missing decision sequence')
        need(isinstance(contract['anchors'],list) and contract['anchors'],name+' ungrounded')
        for label in ('lineage','prefix'):
            group=(label,f[label])
            need(groups.setdefault(group,split)==split, name+' split leak: '+label)
        need(len(set(f['strategies']))>=2 and all(s.strip() for s in f['strategies']),name+' two strategies required')
        need(f['evidence'] and all(isinstance(x,str) and x.strip() for x in f['evidence']), name+' missing evidence')
        base, axes=f['base'],f['axes']
        need(axes and set(axes)<=set(base),name+' undeclared axis')
        candidate=[({},'parent')]
        for k,a in sorted(axes.items()):
            need(a['reason'].strip() and a['values'] and base[k] not in a['values'],name+' invalid axis '+k)
            candidate.extend(({k:v},'single') for v in a['values'])
        for pair in f.get('interactions',[]):
            need(len(pair)==len(set(pair))==2 and set(pair)<=set(axes),name+' interaction')
            candidate.extend((dict(zip(pair,vs)),'combination') for vs in
                itertools.product(*(axes[k]['values'] for k in pair)))
        need(len(candidate)<=spec['max_per_family'],name+' exceeds explicit design budget')
        for patch,stage in candidate:
            params={**base,**patch}
            fingerprint=key([sectors[f['map']]['msav_sha256'],f['prefix'],params])
            record=dict(id=name+'-'+fingerprint[:12],family=name,phase='design_only',split=split,
                        kind='design' if stage=='parent' else 'probe',decision_key=contract['decision_key'],
                        primary=contract['primary'],anchors=contract['anchors'],
                        stage=stage,map=f['map'],msav=sectors[f['map']]['msav_sha256'],
                        lineage=f['lineage'],prefix=f['prefix'],changes=patch,parameters=params,
                        evidence=f['evidence'],skill=f['skill'],decision=f['decision'],feedback=f['feedback'],
                        strategies=f['strategies'],opposite=f['opposite'],risk=f['risk'],
                        hypotheses=[axes[k]['reason'] for k in patch],measure=f['measure'])
            # A necessary check for declared opening costs only. No income is assumed.
            reason=None
            if fingerprint in seen:
                reason='duplicate start'
            if 'opening_costs' in f:
                costs=f['opening_costs']
                need(len(costs)>=2 and len(costs)==len(f['strategies']), name+' cost rows')
                inputs=set().union(*(c.keys() for c in costs))
                numbers=[params[k] for k in inputs]+[q for c in costs for q in c.values()]
                need(inputs and all(type(n) is int and n>=0 for n in numbers),name+' nonnegative input ledger')
                if sum(all(params[k]>=q for k,q in c.items()) for c in costs)<2:
                    reason='fewer than two declared openings affordable'
                elif f.get('exclusive') and all(params[k]>=sum(c.get(k,0) for c in costs) for k in inputs):
                    reason='all declared openings affordable together'
            if reason:
                reject.append(dict(record,reason=reason))
            else:
                seen.add(fingerprint)
                jobs.append(record)
    return dict(phase='design_only',source_sha256=key(spec),contracts={f['id']:f['contract'] for f in spec['families']},
                candidates=jobs,rejected=reject)


if __name__=='__main__':
    cli=argparse.ArgumentParser(description=__doc__)
    cli.add_argument('spec',type=Path)
    cli.add_argument('--catalog',type=Path,default=Path(__file__).resolve().parents[1]/'references/official-sectors.json')
    opt=cli.parse_args()
    try:
        data=plan(json.loads(opt.spec.read_bytes()),json.loads(opt.catalog.read_bytes())['sectors'])
    except (ValueError,KeyError,TypeError,OSError) as e:
        cli.error(str(e))
    print(json.dumps(data,ensure_ascii=False,indent=2))
