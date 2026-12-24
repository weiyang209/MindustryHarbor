"""Read-only static checks for a game RL curriculum proposal. Python 3.9+."""
import json
import math
import sys
from pathlib import Path


def check(ok, message):
    if not ok:
        raise ValueError(message)


def string(s):
    return isinstance(s,str) and bool(s.strip())


def fields(row, keys, label):
    check(isinstance(row,dict),f'{label} must be an object')
    for key in keys.split():
        check(string(row.get(key)),f'{label} missing text for {key}')


def many(items, label, empty=False):
    check(isinstance(items,list) and (empty or items) and all(map(string,items)),f'bad list in {label}')
    check(len({k.strip().casefold() for k in items})==len(items),f'duplicates in {label}')


def validate(data):
    check(isinstance(data,dict) and data.get('phase')=='proposal','expected a proposal')
    n=data.get('expected_count')
    tasks=data.get('tasks')
    check(type(n) is int and n>0 and isinstance(tasks,list) and len(tasks)==n,'task count')
    sources=data.get('evidence')
    check(isinstance(sources,list) and sources,'missing evidence')
    ids=set()
    for s in sources:
        fields(s,'id grade source window observation limit','evidence')
        check(s['grade'] in ('controlled','observed','hypothesis'),'unknown evidence grade')
        check(s['id'] not in ids,'duplicate evidence')
        ids.add(s['id'])
    graph={}
    signatures=set()
    for t in tasks:
        fields(t,'id title skill start visible decision win fail_rule near_miss noop abuse holdout telemetry','task')
        key=t['id']
        check(key not in graph,'duplicate task')
        signature=tuple(''.join(t[k].lower().split()) for k in ('start','win'))
        check(signature not in signatures,key+' repeated start and win')
        signatures.add(signature)
        for k in ('evidence','prerequisites','strategies','axes'):
            many(t.get(k),key+' '+k,k=='prerequisites')
        check(set(t['evidence'])<=ids,key+' unknown evidence')
        check(any(s['id'] in t['evidence'] and s['grade']!='hypothesis' for s in sources),
              key+' lacks a measured anchor')
        graph[key]=t['prerequisites']
        budget=t.get('budget')
        check(isinstance(budget,dict),key+' missing budget')
        for k in ('steps','seconds_per_step','commands','guard_seconds'):
            check(type(budget.get(k)) is int and budget[k]>=(0 if k=='guard_seconds' else 1),key+' invalid '+k)
        check(budget['steps']<=budget['commands'],key+' command budget below step count')
        parts=t.get('partial')
        check(isinstance(parts,list),key+' partial must be an array')
        weights=[]
        for p in parts:
            fields(p,'condition',key)
            w=p.get('weight')
            check(type(w) in (float,int) and math.isfinite(w) and 0<w<1,key+' invalid partial weight')
            weights.append(w)
        many([p['condition'] for p in parts],key+' scoring items',True)
        check(math.fsum(weights)<1,key+' unsuccessful trial can reach one')
    order=[]
    while len(order)<n:
        ready=[t for t,parents in graph.items() if t not in order and set(parents)<=set(order)]
        check(bool(ready),'unknown or circular prerequisite')
        order.extend(ready)
    return order


if __name__=='__main__':
    if len(sys.argv)!=2:
        sys.exit('usage: python -B audit_plan.py plan.json')
    try:
        order=validate(json.loads(Path(sys.argv[1]).read_bytes()))
    except (OSError,ValueError,OverflowError) as err:
        sys.exit(str(err))
    print('Static checks only. No engine run. Valid prerequisite order:',*order)
