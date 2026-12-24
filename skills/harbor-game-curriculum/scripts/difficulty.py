"""Author-only difficulty checks for frozen Stronghold trials. No simulation or API use."""
from collections import defaultdict
import re

# Project screening defaults, not estimates of learning gain or statistical significance.
MIN_GAP_CENTS = 5
MIN_PILOT = 3
SATURATION_PERCENT = 80
SIMPLE_CAP_PERCENT = 80


def require(value, reason):
    if not value:
        raise ValueError('difficulty: '+reason)


def validate_plan(plan):
    for key in ('pressure','shortcut','near_error','harder','easier'):
        require(isinstance(plan,dict) and isinstance(plan.get(key),str) and plan[key].strip(), 'missing '+key)
    require(plan['harder'].strip()!=plan['easier'].strip(),'identical adjustments')


def validate_contract(card):
    validate_plan(card.get('difficulty_plan'))
    d=card.get('difficulty')
    require(isinstance(d,dict),'missing decision contrast')
    roles={r['id']:r['role'] for r in card['cases']}
    baselines=[c for c in card['cases'] if c['role']=='baseline']
    require(len(baselines)>=2 and all(isinstance(t.get('policy'),str) and t['policy'].strip()
            for t in baselines),'describe two active simple policies')
    require(len({t['policy'].strip() for t in baselines})==len(baselines),'duplicate simple policies')
    arms=[d['before'],d['repair']]+([d['later']] if 'later' in d else [])
    require(len(set(arms))==len(arms) and all(roles.get(k)=='contrast' for k in arms),'distinct contrast trials')
    require(set(arms)=={k for k,v in roles.items() if v=='contrast'},'unassigned contrast')
    require(type(d['change_step'])==type(d['check_step'])==int and
            1<=d['change_step']<=d['check_step']<=card['steps'],'invalid window')
    require(isinstance(d['cue'],str) and d['cue'].strip() and '\n' not in d['cue'],'missing public cue')
    if 'later' in d:
        require(isinstance(d.get('later_cue'),str) and d['later_cue'].strip() and
                '\n' not in d['later_cue'],'missing later cue')
    for key in ('entry','target','shared'):
        rules=d[key]
        require(isinstance(rules,list) and (rules or key=='shared'),'missing '+key)
        for r in rules:
            require(isinstance(r['name'],str) and r['name'].strip() and type(r['column'])==int and
                    r['column']>=2 and type(r['min'])==int,'invalid '+key+' condition')
        require(len({r['column'] for r in rules})==len(rules),'repeated column in '+key)
    require(not {r['column'] for r in d['shared']}&{r['column'] for r in d['target']},'shared target')
    keys=d['linked_points']
    require(isinstance(keys,list) and keys and all(isinstance(k,str) and k.strip() for k in keys)
            and len(keys)==len(set(keys)) and 'completion' not in keys,'specify target reward components')
    require(isinstance(d['link_reason'],str) and d['link_reason'].strip(),'explain target reward components')
    return d


def checkpoint(states,step,rules):
    if step not in states:
        return None
    row=states[step]
    require(all(r['column']<len(row)-1 for r in rules),'column missing or digest column')
    return [int(row[r['column']]) for r in rules]


def passed(values,rules):
    return values is not None and all(v>=r['min'] for v,r in zip(values,rules,strict=True))


def compare(before,other,first,last,cue):
    """The scripted alternatives must differ in one batch with identical public history."""
    a,b=before['steps'],other['steps']
    require(min(len(a),len(b))>=last,'incomplete paired actions')
    require(not any(a[len(b):]+b[len(a):]),'different follow-up after termination')
    changes=[i for i,(x,y) in enumerate(zip(a,b),1) if x!=y]
    require(len(changes)==1 and first<=changes[0]<=last,'expected one changed batch')
    step=changes[0]
    def prefix(run):
        frames=(run['verifier']/'frames').read_text()
        req=list(re.finditer(r'^REQUEST \d+ step ',frames,re.M))
        return frames[:req[step-1].start()]
    history=prefix(before)
    require(history==prefix(other),'different public history')
    marker='\nstep='+str(step-1)+'/'
    latest=history.rpartition(marker)
    require(latest[1] and any(cue in line for line in ('step='+str(step-1)+'/'+latest[2]).splitlines()
                              if not line.startswith('REQUEST ')), 'cue unavailable before decision')
    return step


def cohort(rows):
    """Only verified model trials, one model/client/configuration at a time."""
    n=len(rows)
    wins=sum(r['reward']==1 for r in rows)
    eligible=[r for r in rows if r['entered']]
    hits=sum(r['target_met'] for r in eligible)
    saturated=lambda a,b: b>=MIN_PILOT and 100*a>=SATURATION_PERCENT*b
    if saturated(wins,n) or saturated(hits,len(eligible)):
        status='saturated'
    elif n and wins==n:
        status='recheck_clean_pass'
    elif n<MIN_PILOT:
        status='pilot_only'
    elif len(eligible)*2<n:
        status='prerequisite_blocked'
    elif not hits and len({r['reward'] for r in eligible})==1:
        status='flat_failures'
    elif not hits:
        status='challenge'
    else:
        status='mixed'
    return dict(n=n,wins=wins,eligible=len(eligible),hits=hits,status=status,
                scores=[r['reward'] for r in rows])


def assess(card,records):
    d=validate_contract(card)
    start,end=d['change_step'],d['check_step']
    rows={}
    groups=defaultdict(list)
    for c in card['cases']:
        k=c['id']
        rec=records[k]
        states={int(line.split()[0]):line.split() for line in (rec['verifier']/'states').read_text().splitlines()}
        entry=checkpoint(states,start-1,d['entry'])
        target=checkpoint(states,end,d['target'])
        shared=checkpoint(states,end,d['shared'])
        rows[k]=dict(reward=rec['score'],entered=passed(entry,d['entry']),entry=entry,
                     target_met=passed(target,d['target']),target=target,shared=shared)
        if c['role']=='model':
            key=(c['model'],c['client'],rec['version'],c.get('profile','default'))
            groups[key].append(rows[k])

    before,repair=d['before'],d['repair']
    arm_ids=[before,repair]
    changes={repair:compare(records[before],records[repair],start,start,d['cue'])}
    if 'later' in d:
        k=d['later']
        arm_ids.append(k)
        changes[k]=compare(records[before],records[k],start+1,end,d['later_cue'])
    require(all(rows[k]['entered'] and rows[k]['target'] is not None for k in arm_ids),'decision not reached')
    require(all(passed(rows[k]['shared'],d['shared']) and rows[k]['shared']==rows[before]['shared']
                for k in arm_ids),'unmatched secondary outcome')
    require(all(rows[k]['target_met']==(k==repair) for k in arm_ids),'intervention does not isolate target')

    problems=[]
    def flag(condition,message):
        if condition:
            problems.append(message)
    def role(name):
        return [c['id'] for c in card['cases'] if c['role']==name]
    simple=role('baseline')
    near=role('near_miss')
    require(simple and near and all(any(records[k]['steps']) for k in simple+near),'empty active policy')
    require(len({str(records[k]['structure']) for k in simple})==len(simple),'duplicate simple strategy')
    simple_best=max(rows[k]['reward'] for k in simple)
    cap=round(card['partial_cap']*100)
    require(cap>0,'invalid cap')
    high=lambda k: round(rows[k]['reward']*100)*100>=SIMPLE_CAP_PERCENT*cap
    flag(any(high(k) or rows[k]['target_met'] for k in simple),'easy_shortcut')
    flag(not any(rows[k]['entered'] for k in simple),'baseline_blocked_upstream')
    flag(any(high(k) and not rows[k]['target_met'] for k in near+arm_ids),'high_reward_without_target')
    flag(not any(rows[k]['entered'] for k in near),'near_miss_blocked_upstream')
    partial={round(rows[k]['reward']*100) for k in simple+near+arm_ids if 0<rows[k]['reward']<1}
    flag(len(partial)<2 or max(partial)-min(partial)<MIN_GAP_CENTS,'flat_partial_rewards')
    first,second=(records[k]['points'] for k in (before,repair))
    require(first.keys()==second.keys() and set(d['linked_points'])<=first.keys(),'different reward components')
    delta={p:second[p]-v for p,v in first.items() if second[p]!=v}
    gain=sum(delta.values())
    skill_gain=gain-delta.get('completion',0)
    linked=sum(delta.get(k,0) for k in d['linked_points'])
    flag(min(gain,skill_gain,linked)<MIN_GAP_CENTS,'weak_decision_reward')
    models=[]
    for key,group in sorted(groups.items()):
        m=cohort(group)
        models.append(dict(model=key[0],client=key[1],version=key[2],profile=key[3],**m))
        flag(m['status'] in ('saturated','recheck_clean_pass','prerequisite_blocked','flat_failures'),
             key[0]+' '+m['status'])
    return dict(disposition='hold' if problems else 'review',issues=problems,
                best_simple=simple_best,simple_ids=simple,partial_cents=sorted(partial),change_steps=changes,
                entry_labels=[r['name'] for r in d['entry']],target_labels=[r['name'] for r in d['target']],
                shared_labels=[r['name'] for r in d['shared']],check_step=end,
                delta_cents=delta,non_completion_gain_cents=skill_gain,linked_gain_cents=linked,
                linked_points=d['linked_points'],link_reason=d['link_reason'],rows=rows,models=models,
                calibration='observed' if models else 'offline_only',
                thresholds=dict(min_gap_cents=MIN_GAP_CENTS,min_pilot=MIN_PILOT,
                                saturation_percent=SATURATION_PERCENT,simple_cap_percent=SIMPLE_CAP_PERCENT))


def require_reviewable(report):
    result=report['difficulty']
    require(result['disposition']=='review','hold for rework: '+', '.join(result['issues']))
