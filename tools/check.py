"""Validate the packaged Minecraft resource graph and mod metadata."""
from pathlib import Path
import struct, sys, json, zipfile, zlib
from tech_tree import ingredient_key

with zipfile.ZipFile(sys.argv[1]) as jar:
    names = set(jar.namelist())
    assert jar.testzip() is None
    assert all(not s.startswith(('com/oz_coden/mtno/probe/', 'net/', 'data/probe/')) for s in names)
    assert 'META-INF/mods.toml' in names and 'com/oz_coden/mtno/forge/MTNO.class' in names
    assert not any(s.endswith(('eula.txt','server.properties')) for s in names)
    project=Path(__file__).resolve().parents[1]
    core=project/'core/src/main'
    assert jar.read('mtno/technology.txt')==(core/'resources/mtno/technology.txt').read_bytes()
    assert jar.read('META-INF/mods.toml')==(project/'src/main/resources/META-INF/mods.toml').read_bytes()
    for src in (core/'java').rglob('*.java'):
        name=src.relative_to(core/'java').with_suffix('.class').as_posix()
        assert name in names,name
    for name in names:
        if name.startswith('com/oz_coden/mtno/') and name.endswith('.class') and '/forge/' not in name:
            data=jar.read(name)
            for ref in (b'net/minecraft',b'com/mojang/',b'mezz/jei/',b'com/oz_coden/mtno/forge/'):
                assert ref not in data,(name,ref)
    def read(s):
        return json.loads(jar.read(s))
    js = {s:read(s) for s in names if s.endswith(('.json','.mcmeta'))}
    assert js['pack.mcmeta']['pack']['pack_format']==15
    for s in names:
        if s.endswith('.class'):
            assert struct.unpack('>H',jar.read(s)[6:8])==(61,),s
        if s.endswith('.png'):
            raw=jar.read(s)
            assert raw[:8]==b'\x89PNG\r\n\x1a\n' and struct.unpack('>II',raw[16:24])==(16,16),s
            i=8
            while i<len(raw):
                size=int.from_bytes(raw[i:i+4],'big')
                end=i+size+8
                assert zlib.crc32(raw[i+4:end])==int.from_bytes(raw[end:end+4],'big')
                i=end+4
            assert i==len(raw)
    base='assets/mtno/'
    lang=js[base+'lang/ja_jp.json']
    assert lang.keys()==js[base+'lang/en_us.json'].keys()
    def has(key,kind):
        if key.startswith('mtno:'):
            assert base+kind+'/'+key[5:]+('.png' if kind=='textures' else '.json') in names,key
    for s,obj in js.items():
        if '/blockstates/' in s:
            for part in obj.get('multipart',[]):
                has(part['apply']['model'],'models')
            for v in obj.get('variants',{}).values():
                has(v['model'],'models')
            k=Path(s).stem
            assert 'block.mtno.'+k in lang
            assert 'data/mtno/loot_tables/blocks/'+k+'.json' in names
        if '/models/' in s:
            has(obj['parent'],'models')
            for k in obj.get('textures',{}).values():has(k,'textures')
    for k in lang:
        if k.startswith(('block.mtno.','item.mtno.')):
            assert base+'models/item/'+k.split('.')[-1]+'.json' in names,k
    assert js['data/mtno/worldgen/configured_feature/ore_bluestone.json']['config']['size']==8
    placement=js['data/mtno/worldgen/placed_feature/ore_bluestone.json']['placement']
    rules={rule['type']:rule for rule in placement}
    assert rules['minecraft:count']['count']==8
    height=rules['minecraft:height_range']['height']
    assert [height[k]['absolute'] for k in ('min_inclusive','max_inclusive')]==[-56,32]
    for ore,rock in [('bluestone_ore','stone'),('deepslate_bluestone_ore','deepslate')]:
        model=js[base+'models/block/'+ore+'.json']
        assert model['render_type']=='minecraft:cutout_mipped'
        textures=model['textures']
        assert textures['side']==textures['particle']=='minecraft:block/'+rock
        assert textures['end']=='minecraft:block/'+('deepslate_top' if rock=='deepslate' else rock)
        assert textures['ore']=='mtno:block/'+ore
        ground,overlay=model['elements']
        for direction in ['up','down','west','east','north','south']:
            for layer,texture in [(ground,'#end' if direction in ('up','down') else '#side'),(overlay,'#ore')]:
                face=layer['faces'][direction]
                assert face['cullface']==direction and face['texture']==texture
                assert face['uv']==[0,0,16,16]
    recipes=[s for s in js if s.startswith('data/mtno/recipes/')]
    assert len(recipes)==5482
    assert {k for k in lang if k.startswith('itemGroup.mtno.')}=={'itemGroup.mtno.'+n for n in ('industry','storage','machines','growth','compressed')}
    assert sum(k.startswith(('item.mtno.','block.mtno.')) for k in lang)==2294
    cell_ids={k[10:] for k in lang if k.startswith('item.mtno.') and k.endswith('_cell')}
    assert len(cell_ids)==351
    for group,count in [('pack',315),('unpack',315),('upgrade',300),('unify',70)]:
        subset=[s for s in recipes if s.startswith('data/mtno/recipes/storage/'+group+'/')]
        assert len(subset)==count
        for path in subset:
            r=js[path]
            assert r['result']['item'][5:] in cell_ids
            assert r['result']['count']==(9 if group=='unpack' else 1)
            for e in [*r.get('ingredients',[]),*r.get('key',{}).values()]:
                key=e['item'][5:]
                assert base+'models/item/'+key+'.json' in names
                if key in cell_ids:assert e['type']=='forge:nbt'
    assert len(js[base+'blockstates/unified_cable.json']['multipart'])==7
    assert 'data/mtno/functions/phase75.mcfunction' in names
    for name,n in [('wireless_terminal',1),('wireless_relay',2)]:
        assert js[f'data/mtno/recipes/{name}.json']['result']=={'item':'mtno:'+name,'count':n}
    assert 'data/mtno/functions/phase5.mcfunction' in names
    assert "data/mtno/functions/phase55.mcfunction" in names
    for group,count in [('pack',1440),('unpack',1440),('refit',1320)]:
        subset=[s for s in recipes if s.startswith('data/mtno/recipes/grade/'+group+'/')]
        assert len(subset)==count
        for path in subset:
            recipe=js[path]
            assert recipe['type']=='minecraft:crafting_'+('shaped' if group=='pack' else 'shapeless')
            for entry in [recipe['result'],*recipe.get('ingredients',[]),*recipe.get('key',{}).values()]:
                assert entry['item'].startswith('mtno:') and base+'models/item/'+entry['item'][5:]+'.json' in names
    for kind in ['crusher','smelter','roller','cutter','compressor','assembler','grower','combustion_generator','solar_generator','signal_generator','hydro_generator', 'wind_generator', 'thermal_generator', 'bio_generator', 'xp_generator','melter','resistive_heater','washer','centrifuge','electrolyzer','chemical_reactor','distiller']:
        for t in range(1,8):
            prefix=f't{t}_' if t else ''
            for c in range(1,10):
                k=prefix+f'c{c}_'+kind
                state=js[base+'blockstates/'+k+'.json']
                assert len(state['variants'])==8
                for suffix in ['','_on']:
                    tex=js[base+'models/block/'+k+suffix+'.json']['textures']
                    assert tex['front']=='mtno:block/'+k+suffix
                    assert tex['side']==f'mtno:block/{prefix}c{c}_side'
                    assert tex['top']==f'mtno:block/{prefix}c{c}_top'
                drop=js['data/mtno/loot_tables/blocks/'+k+'.json']['pools'][0]['entries'][0]
                assert drop==dict(type='minecraft:item',name='mtno:'+k)
            assert len({jar.read(base+f'textures/block/{prefix}c{c}_{kind}.png') for c in range(1,10)})==9
    assert 'data/mtno/functions/phase4.mcfunction' in names
    assert "data/mtno/functions/phase6.mcfunction" in names
    assert "data/mtno/functions/phase65.mcfunction" in names
    assert "data/mtno/functions/phase7.mcfunction" in names
    cores=[s for s in recipes if s.startswith('data/mtno/recipes/growth/')]
    assert len(cores)==108
    for path in cores:
        k=Path(path).stem
        r=js[path]
        assert r['result']['item']=='mtno:'+k+'_core' and ingredient_key(r['key']['S'])==k
        assert r['key']['B']['item']=='mtno:growth_base' and r['pattern']==[' S ','SBS',' S ']
    assert not any(f.startswith('mezz/') for f in names)
    assert b'Lmezz/jei/api/JeiPlugin;' in jar.read('com/oz_coden/mtno/forge/MtnoJei.class')
    prefix='com/oz_coden/mtno/forge/'
    assert b'addGhostIngredientHandler' in jar.read(prefix+'MtnoJei.class')
    assert b'addRecipeTransferHandler' in jar.read(prefix+'MtnoJei.class')
    assert b'IRecipeTransferHandler' in jar.read(prefix+'JeiCrafting.class')
    assert b'getTargetsTyped' in jar.read(prefix+'JeiSamples.class')
    assert b'IGhostIngredientHandler$Target' in jar.read(prefix+'JeiSamples$Drop.class')
    for f in names:
        if f.endswith('.class') and not f.startswith(prefix+'MtnoJei') and f not in {prefix+'JeiSamples.class',prefix+'JeiSamples$Drop.class',prefix+'JeiCrafting.class'}:
            data=jar.read(f)
            assert b'mezz/jei/' not in data and b'/JeiSamples' not in data and b'/JeiCrafting' not in data,f
    kit=jar.read('data/mtno/functions/phase97.mcfunction').decode().splitlines()
    assert len(kit)==21
    for line in kit:
        key=line.split()[2]
        if key.startswith('mtno:'):assert base+'models/item/'+key[5:]+'.json' in names,key
    for kind in ['crusher','smelter','roller','cutter','compressor','assembler','grower','signal_generator','combustion_generator','solar_generator','hydro_generator', 'wind_generator', 'thermal_generator', 'bio_generator', 'xp_generator','melter','resistive_heater','washer','centrifuge','electrolyzer','chemical_reactor','distiller']:
        assert base+'blockstates/'+kind+'.json' not in names
        assert js['data/mtno/recipes/t1_'+kind+'.json']['result']['item']=='mtno:t1_'+kind
        front=set()
        for t in range(1,8):
            k=f't{t}_{kind}'
            assert len(js[base+'blockstates/'+k+'.json']['variants'])==8
            front.add(jar.read(base+'textures/block/'+k+'.png'))
            assert js['data/mtno/loot_tables/blocks/'+k+'.json']['pools'][0]['entries'][0]['name']=='mtno:'+k
        assert len(front)==7
    for f in names:
        if f.endswith('.mcfunction'):
            for line in jar.read(f).decode().splitlines():
                if line.startswith('give @s mtno:'):
                    key=line.split()[2].split('{')[0][5:]
                    assert base+'models/item/'+key+'.json' in names,key
    assert 'data/mtno/functions/starter.mcfunction' in names
    assert 'data/mtno/functions/phase2.mcfunction' in names
    assert 'data/mtno/functions/phase3.mcfunction' in names
    assert len(jar.read('data/mtno/functions/phase10.mcfunction').splitlines())==29
    new_metals='tin lead nickel silver aluminum zinc'.split()
    for key in new_metals:
        assert js[f'data/mtno/forge/biome_modifier/add_{key}.json']['features']=='mtno:ore_'+key
        assert js[f'data/mtno/worldgen/placed_feature/ore_{key}.json']['feature']=='mtno:ore_'+key
        targets=js[f'data/mtno/worldgen/configured_feature/ore_{key}.json']['config']['targets']
        assert {t['state']['Name'] for t in targets}=={f'mtno:{key}_ore',f'mtno:deepslate_{key}_ore'}
        for part in (key+'_ore','deepslate_'+key+'_ore','raw_'+key):
            for method in ('smelting','blasting'):
                recipe=js[f'data/mtno/recipes/{part}_{method}.json']
                assert recipe['ingredient']['item']=='mtno:'+part and recipe['result']=='mtno:'+key+'_ingot'
    for key in new_metals+'iron gold copper bronze brass steel invar electrum'.split():
        assert 'fluid_type.mtno.molten_'+key in lang
    for t,pair in enumerate(('bronze_ingot iron_ingot','steel_ingot brass_ingot','invar_ingot electrum_ingot','blue_alloy ender_alloy','lead_plate superconductor','quantum_alloy netherite_alloy'),2):
        r=js[f'data/mtno/recipes/tier_{t}_kit.json']
        assert r['pattern']==['ACB','WXW','PCP']
        assert [ingredient_key(r['key'][n]) for n in 'AB']==pair.split()
    print(len(js),'JSON resources,',len(recipes),'recipes,',sum(s.endswith('.png') for s in names),'textures. Passed.')
