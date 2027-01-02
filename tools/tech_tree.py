"""Validate a fresh survival start and supply the field guide with production data.
Assumes renewable access to vanilla workbench ingredients and mined base metals.
This is reachability, not a timing or energy simulation.
"""
from pathlib import Path
from collections import Counter
from itertools import permutations
import json
root=Path(__file__).resolve().parents[1]/'src/main/resources'
folder=root/'data/mtno/recipes'
rows=[s.split('|') for s in (root.parents[2]/'core/src/main/resources/mtno/technology.txt').read_text(encoding='utf8').splitlines() if s and not s.startswith('#')]
def ingredients(s):
    return {k.partition(':')[0]:int(k.partition(':')[2] or 1) for k in s.split()}
def read(f):
    return json.loads(f.read_text(encoding='utf8'))
def ingredient_key(entry):
    name=entry.get('item') or entry['tag']
    domain,key=name.split(':')
    if domain!='forge':return key
    group,metal=key.split('/')
    return 'raw_'+metal if group=='raw_materials' else metal+'_'+group[:-1]
def manual(r):
    args=[r['key'][k] for k in ''.join(r['pattern']) if k!=' '] if 'pattern' in r else r['ingredients']
    return dict(Counter(ingredient_key(x) for x in args))
def chart():
    book={}
    for f in [*sorted(folder.glob('*.json')),folder/'storage/unify/t1_unified_cell.json']:
        r=read(f)
        if 'crafting_' not in r['type'] or f.stem.startswith(('expedition_','bluestone_from')):continue
        book[f.stem]=dict(kind='workbench',n=r['result']['count'],inputs=manual(r),tier=0)
    for k,ja,group,icon,manual_count,kind,t,n,fluid,cost in rows:
        assert k not in book or (book[k]['n']==int(manual_count) and book[k]['inputs']==ingredients(cost))
        book[k]=dict(kind=kind,n=int(n),inputs=ingredients(cost),tier=int(t),group=group,bench=int(manual_count))
        if fluid!='-':book[k]['fluid']=ingredients(fluid)
    for key,n in [('basic_gear',4),('basic_circuit',6)]:
        r=book[key];r.update(kind='assembler',bench=r['n'],n=n,tier=1)
    for k,n,parts in [('bronze',4,'copper_ingot:3 tin_ingot'),('brass',4,'copper_ingot:3 zinc_ingot'),('steel',1,'iron_ingot coal_dust'),('invar',3,'iron_ingot:2 nickel_ingot'),('electrum',2,'gold_ingot silver_ingot')]:
        book[k+'_ingot']=dict(kind='melter',tier=2 if k in ('invar','electrum') else 1,n=n,inputs=ingredients(parts))
    for metal in ['copper','iron','gold','nickel','zinc','silver','tin','lead','aluminum','bronze','brass','steel','invar','electrum']:
        for suffix,feed,kind,n in [('wire','plate','cutter',4),('rod','plate','cutter',2),('plate','ingot','roller',1),('dust','ingot','crusher',1)]:
            book[metal+'_'+suffix]=dict(kind=kind,n=n,tier=1,inputs={metal+'_'+feed:1})
    book['coal_dust']=dict(kind='crusher',tier=1,n=1,inputs={'coal':1})
    return book
def validate():
    book=chart()
    # Every dedicated parts-mode recipe must be distinguishable before the last input arrives.
    groups={}
    for k,r in book.items():
        if 'group' in r or k in ('basic_circuit','basic_gear'):
            groups.setdefault(r['kind'],{})[k]=set(r['inputs'])
    groups['assembler']['bluestone_dust']={'redstone','lapis_lazuli'}
    for group in groups.values():
        for a,b in permutations(group,2):
            assert not group[a]<=group[b],(a,b)
    parts={row[0] for row in rows}
    assert len(parts)==len(rows)
    seen=set()
    def visit(k,path=()):
        assert k not in path,path+(k,)
        if k in seen:return
        if k in book:
            for arg in book[k]['inputs']:visit(arg,path+(k,))
        seen.add(k)
    for key in book:
        if key not in parts:visit(key)
    assert parts<=seen,('No use',parts-seen)
    def reach(cap):
        have=set('coal iron_ingot copper_ingot gold_ingot sand redstone lapis_lazuli planks cobblestone glass glass_pane glass_bottle brick chest bucket iron_bars flint furnace blast_furnace lever shears piston crafting_table flower_pot wheat_seeds dirt bone_meal cauldron lightning_rod composter water_bucket sugar feather string'.split())
        for metal in 'tin silver lead nickel zinc aluminum'.split():
            assert read(folder/('raw_'+metal+'_smelting.json'))['result']=='mtno:'+metal+'_ingot'
            have.add(metal+'_ingot')
        while True:
            prev=len(have)
            for k,r in book.items():
                if not r['inputs'].keys()<=have:continue
                if r['kind']=='workbench' or r.get('bench',0)>0:
                    have.add(k);continue
                if 't'+str(r['tier'])+'_'+r['kind'] not in have or 't1_signal_generator' not in have:continue
                if r['kind']=='melter' and 'HU' not in have:continue
                if not r.get('fluid',{}).keys()<=have:continue
                have.add(k)
            if {'controller','drive','t1_heat_cell','t1_resistive_heater','t1_signal_generator'}<=have:have.add('HU')
            if {'controller','drive','t1_fluid_cell','water_pump','fluid_pipe'}<=have:have.add('water')
            if {'water','HU','t1_distiller'}<=have:have.update(('steam','distilled_water'))
            if {'distilled_water','t1_electrolyzer'}<=have:have.update(('hydrogen','oxygen'))
            for t in range(2,cap+1):
                kit=f'tier_{t}_kit'
                if kit not in have:continue
                for machine in ['assembler','compressor','cutter','washer','chemical_reactor','melter','crusher','roller']:
                    old=f't{t-1}_{machine}'
                    if old in have:
                        r=read(folder/'grade/refit'/(old+'_0.json'))
                        assert set(manual(r))=={old,kit} and r['result']['item']==f'mtno:t{t}_{machine}'
                        have.add(f't{t}_{machine}')
            if len(have)==prev:return have
    for cap in range(1,8):
        have=reach(cap)
        for t in range(2,8):
            assert (f'tier_{t}_kit' in have)==(t<=cap+1),(cap,t,sorted(book.keys()-have))
        print('T%d maximum machines, reachable parts %d/%d, kits through T%d'%(cap,len(parts&have),len(parts),min(7,cap+1)))
    assert parts<=have and {'t7_assembler','t7_crusher','wireless_terminal','basic_module'}<=have
    assert not have.intersection({'nether_star','ender_pearl','netherite_ingot','diamond'})
    print('No missing uses, cycles or ambiguous feed sets in the component paths')
if __name__=='__main__':validate()
