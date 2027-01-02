"""Use the standard MTNO yields for four examples of new-production quotes."""
from guide import icon, project, lang, vanilla
from tech_tree import chart
import json
book=chart()
examples=['iron_wire','motor','logic_circuit','battery_unit']
routes={}
names={}
pics={}
def add(k):
    if k in names:return
    names[k]=vanilla.get(k) or lang['item.mtno.'+k]
    if k not in vanilla:pics[k]=icon(k)
    if k not in book or book[k]['kind']=='workbench':return
    recipe=book[k]
    assert not recipe.get('fluid') and recipe['tier']==1
    routes[k]=recipe
    for feed in recipe['inputs']:add(feed)
for key in examples:add(key)
machines={r['kind'] for r in routes.values()}
for m in sorted(machines):
    pics[m]=icon('t1_'+m)
    names[m]=lang['block.mtno.t1_'+m]
data=dict(examples=examples,names=names,routes=routes,pics=pics)
out=project/'docs/MTNO-alpha.30-Phase11.html'
out.write_text((project/'tools/order_preview.html').read_text(encoding='utf8').replace('__DATA__',json.dumps(data,ensure_ascii=False)),encoding='utf8')
