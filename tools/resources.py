"""Generate MTNO data, model declarations and translations. Python 3.9+."""
import json
from pathlib import Path
root=Path(__file__).resolve().parents[1]/'src/main/resources'
def put(name,obj):
    file=root/(name+'.json')
    file.parent.mkdir(parents=True,exist_ok=True)
    file.write_text(json.dumps(obj,ensure_ascii=False,indent=2)+'\n',encoding='utf8')

assets="assets/mtno/"
data="data/mtno/"
machines={
 'hydro_generator':('水力発電機','water_bucket'),
 'wind_generator':('風力発電機','feather'),
 'thermal_generator':('熱発電機','heat_conduit'),
 'bio_generator':('バイオ発電機','composter'),
 'xp_generator':('経験値発電機','experience_bottle'),
 'combustion_generator':('火力発電機','blast_furnace'),
 'solar_generator':('太陽光発電機','daylight_detector'),
 'signal_generator':('信号発電機','lever'),
 'crusher':('粉砕機','flint'),
 'smelter':('精錬機','furnace'),
 'roller':('圧延機','iron_ingot'),
 'cutter':('切断機','shears'),
 'compressor':('圧縮機','piston'),
 'assembler':('組立機','crafting_table'),
 'grower':('成長機','flower_pot'),
 'melter':('溶融炉','blast_furnace'),
 'resistive_heater':('熱抵抗器','iron_bars'),
 'washer':('洗浄機','cauldron'),
 'centrifuge':('遠心分離機','basic_gear'),
 'electrolyzer':('電解分離機','lightning_rod'),
 'chemical_reactor':('化学反応機','glass'),
 'distiller':('蒸留機','glass_bottle'),
 'basic_module':('基礎モジュール','controller')}
blocks={k:v[0] for k,v in machines.items() if k in ('basic_module',)}
tiers={f't{n}_'+k:(n,k) for n in range(1,8) for k in machines if k not in ('basic_module',)}
modules={f't{n}_module':n for n in range(2,8)}
blocks.update({k:f'T{n} モジュール' for k,n in modules.items()})
blocks.update(water_pump='無限水源ポンプ',heat_exchanger='熱交換器')
for key,(t,k) in tiers.items():
    blocks[key]=f'T{t} '+machines[k][0]
blocks.update(bluestone_block='ブルーストーンブロック',bluestone_ore='ブルーストーン鉱石',deepslate_bluestone_ore='深層ブルーストーン鉱石')
items=dict(bluestone_dust='ブルーストーンダスト',basic_casing='基礎機械筐体',basic_circuit='基礎回路',basic_gear='基礎歯車')
lines=dict(power_cable='電力ケーブル',item_pipe='アイテムパイプ',fluid_pipe='流体パイプ',heat_conduit='熱伝導管',unified_cable='統合ケーブル')
blocks.update(wireless_relay='無線中継器',controller='基礎コントローラー',drive='セルドライブ',terminal='有線端末',**lines)
growth=[line.split('\t') for line in Path(__file__).with_name('growth.tsv').read_text(encoding='utf8').splitlines()]
spec=[line.split('\t') for line in Path(__file__).with_name('metals.tsv').read_text().splitlines()]
ores=[row for row in spec if len(row)>4]
for key,name,color,tier,low,high,attempts,size,ticks in ores:
    growth.append(['mineral','raw_'+key,name+'の原石',ticks,color])
    for prefix,title in [('',name),('deepslate_','深層岩の'+name)]:blocks[prefix+key+'_ore']=title+'鉱石'
    items['raw_'+key]=name+'の原石'
    put('data/forge/tags/items/raw_materials/'+key,dict(replace=False,values=['mtno:raw_'+key]))
    for section in ['blocks','items']:
        put('data/forge/tags/'+section+'/ores/'+key,dict(replace=False,values=['mtno:'+key+'_ore','mtno:deepslate_'+key+'_ore']))
    put(data+'worldgen/configured_feature/ore_'+key,dict(type='minecraft:ore',config=dict(
        size=int(size),discard_chance_on_air_exposure=0.0,
        targets=[dict(target=dict(predicate_type='minecraft:tag_match',tag='minecraft:'+rock+'_ore_replaceables'),
        state={'Name':'mtno:'+pre+key+'_ore'}) for rock,pre in [('stone',''),('deepslate','deepslate_')]])))
    put(data+'worldgen/placed_feature/ore_'+key,dict(feature='mtno:ore_'+key,placement=[
        dict(type='minecraft:count',count=int(attempts)),dict(type='minecraft:in_square'),
        dict(type='minecraft:height_range',height=dict(type='minecraft:uniform',min_inclusive=dict(absolute=int(low)),max_inclusive=dict(absolute=int(high)))),
        dict(type='minecraft:biome')]))
    put(data+'forge/biome_modifier/add_'+key,dict(type='forge:add_features',biomes='#minecraft:is_overworld',features='mtno:ore_'+key,step='underground_ores'))
for key,name,*_ in spec:
    items[key+'_ingot']=name+'インゴット'
    put('data/forge/tags/items/ingots/'+key,dict(replace=False,values=['mtno:'+key+'_ingot']))
for sub,group,rows in [('items','ingots',spec),('items','raw_materials',ores),('blocks','ores',ores),('items','ores',ores)]:
    put('data/forge/tags/'+sub+'/'+group,dict(replace=False,values=['#forge:'+group+'/'+r[0] for r in rows]))
growth.sort(key=lambda row: ("crop","mineral","mob").index(row[0]))
assert len(growth)==len(set(row[1] for row in growth))==108
assert all(sum(g==family for g,*_ in growth)==36 for family in ("crop","mineral","mob"))
assert all(int(ticks)>0 and int(ticks)%20==0 and len(color)==6 for _,_,_,ticks,color in growth)
metaljava=root.parents[2]/'core/src/main/java/com/oz_coden/mtno/Metal.java'
metaljava.write_text('''package com.oz_coden.mtno;

// Generated from tools/metals.tsv by tools/resources.py.
public enum Metal {
    IRON(0xc6cacf,1,false), COPPER(0xe78d55,1,false), GOLD(0xffcb52,1,false),
'''+',\n'.join(f'    {r[0].upper()}(0x{r[2]},{r[3]},{str(len(r)>4).lower()})' for r in spec)+''';
    public final int color,tier;
    public final boolean ore;
    public final String id;
    Metal(int color,int tier,boolean ore){
        this.color=color;this.tier=tier;this.ore=ore;id=name().toLowerCase(java.util.Locale.ROOT);
    }
    public boolean vanilla(){return ordinal()<3;}
}
''',encoding='utf8')
items.update(parts_bag='部品バッグ',workbench_upgrade='作業台アップグレード')
items['growth_base']='成長基材'
for group,key,title,ticks,color in growth:
    items[key+'_core']=title+'の成長コア'
catalog=root.parents[2]/'core/src/main/java/com/oz_coden/mtno/GrowthCatalog.java'
catalog.write_text("""package com.oz_coden.mtno;

// Generated from tools/growth.tsv by tools/resources.py.
public enum GrowthCatalog {
"""+',\n'.join(f'    {key.upper()}("{key}",{ticks},Family.{group.upper()})' for group,key,title,ticks,color in growth)+""";
    public final String output,key;
    public final int ticks;
    public enum Family { CROP, MINERAL, MOB }
    public final Family family;
    public int baseEnergy(){return ticks*Kind.GROWER.power;}
    GrowthCatalog(String output,int ticks,Family family){
        this.family=family;
        this.output=output;this.ticks=ticks;key=output+"_core";
    }
}
""",encoding='utf8')
items.update(coal_dust='石炭粉',infinite_water_cell="無限水源セル",wireless_terminal='無線端末',integration_core='統合コア',storage_meter='倉庫メーター')
cell_names=dict(item='アイテムセル',power='電力セル',fluid='流体セル',heat='熱量セル',unified='統合セル')
def cell(kind,t,c=0):
    return f't{t}_'+(f'c{c}_' if c else '')+kind+'_cell'
for kind,name in cell_names.items():
    for t in range(1,8):
        for c in range(10):
            items[cell(kind,t,c)]=f'T{t} '+(f'C{c} ' if c else '')+name
metals=dict(copper='銅',iron='鉄',gold='金')
metals.update({r[0]:r[1] for r in spec})
for key in ['iron','copper','gold']+[r[0] for r in ores]:
    for prefix,fmt in [('washed_','洗浄済み{}原石'),('concentrate_','{}精鉱'),('oxide_','酸化{}精鉱')]:
        items[prefix+key]=fmt.format(metals[key])
for k,v in metals.items():
    for form,label in dict(dust='粉',plate='板',rod='の棒',wire='線').items():
        items[k+'_'+form]=v+label
        put('data/forge/tags/items/'+form+'s/'+k,dict(replace=False,values=['mtno:'+k+'_'+form]))
for form in ['dust','plate','rod','wire']:
    put('data/forge/tags/items/'+form+'s',dict(replace=False,values=['#forge:'+form+'s/'+m for m in metals]))
for t in range(1,8):
    for family,label in [('speed','速度'),('efficiency','省電力')]:
        items[f't{t}_{family}_upgrade']=f'T{t} {label}アップグレード'
for t,name in enumerate(['改良','高度','精鋭','究極','量子','特異点'],2):
    items[f'tier_{t}_kit']=f'{name}強化キット T{t}'
def packed(base,c):
    if not c:return base
    if base in tiers:
        t,k=tiers[base]
        return f't{t}_c{c}_{k}'
    return f'c{c}_{base}'
compressible=[*tiers,*(f'tier_{t}_kit' for t in range(2,8))]
compressed={}
for base in compressible:
    table=items if base in items else blocks
    for c in range(1,10):
        key=packed(base,c)
        compressed[key]=(base,c)
        table[key]=f'C{c} '+table[base]
tech=[s.split('|') for s in (root.parents[2]/'core/src/main/resources/mtno/technology.txt').read_text(encoding='utf8').splitlines() if s and not s.startswith('#')]
for row in tech:
    assert row[0] not in items and row[0] not in blocks
    items[row[0]]=row[1]
lang={
      'gui.mtno.plant.supply':('燃料を補充','Supply fuel'),
      'gui.mtno.plant.store':('補充＋容器入庫','Fuel & returns'),
      'gui.mtno.plant.tip':('倉庫から指定した燃料だけを使用','Draw the selected fuel on demand'),
      'gui.mtno.plant.keep':('倉庫に最低 %s 残す','Keep at least %s in storage'),
      'gui.mtno.plant.fixed':('燃料は固定','Fixed input'),
      'gui.mtno.plant.local':('内部タンク','Local tank'),
      'gui.mtno.plant.heat':('倉庫連携でHUを供給','Link a heat cell'),
      'gui.mtno.plant.water':('水源に接続中','Water available'),
      'gui.mtno.plant.dry':('隣接する水源が2個必要','Needs two adjacent water sources'),
      'gui.mtno.plant.recover':('火力・バイオ・太陽光に隣接して熱量を回収','Place by a combustion, bio or solar generator and connect a heat cell'),
      'gui.mtno.plant.cell':('普通の水を無限に供給・吸収。ほかの流体は対象外','Supplies and absorbs plain water in a drive'),
      'gui.mtno.plant.buffer':('水  ∞  供給・吸収中','Water  ∞  source and sink active'),
      'gui.mtno.plant.pump':('水平に隣接する水源2個から取水','Requires two horizontal water sources'),
      'itemGroup.mtno.growth':('MTNO | 資源生成','MTNO | Growth'),
      'gui.mtno.jei.grower':('成長機','Grower'),
      'gui.mtno.jei.core':('コアは消費しません','Reusable growth core'),
      'gui.mtno.grow.insert':('成長コアを装着','Insert core'),
      'gui.mtno.grow.tip':('成長コア用。外すと育成中の進捗をリセット','Growth core. Removing resets growth.'),
      'gui.mtno.grow.crop':('農林産物','Crops and wood'),
      'gui.mtno.grow.mineral':('鉱物・素材','Minerals and materials'),
      'gui.mtno.grow.mob':('生物由来','Mob products'),
      'gui.mtno.grow.energy':('%s • T1 定格 %s BE/個','%s • T1 base %s BE/item'),
      'gui.mtno.grow.info':('成長機 • %s ×1 / %s秒（T1）','Grower • %s ×1 / %ss (T1)'),
      'gui.mtno.grow.rate':('1回 %s tick','%s ticks / cycle'),
      'gui.mtno.grow.lock':('先に成長コアを外してください','Remove the core first'),
      'gui.mtno.grow.fixed':('生産物は装着中のコアで決まります','Determined by the installed core'),
      'itemGroup.mtno.industry':('MTNO | 素材・部品','MTNO | Materials & Parts'),
      'itemGroup.mtno.storage':('MTNO | ストレージ・配線','MTNO | Storage & Cables'),
      'gui.mtno.recovery_fluid':('回収専用・残り %s mB・空になると消滅','Drain only · %s mB · consumed when empty'),
      'gui.mtno.recovery':('回収専用・残り %s 個・空になると消滅','Drain only · %s items · consumed when empty'),
      'gui.mtno.drive.0':('中身を移す','Transfer'),
      'gui.mtno.drive.1':('セルを持つ','Hold a cell'),
      'gui.mtno.drive.2':('移動完了','Transferred'),
      'gui.mtno.drive.3':('移動不可','Cannot fit'),
      'gui.mtno.drive.4':('強化完了','Upgraded'),
      'gui.mtno.drive.5':('キット不一致','Wrong kit'),
      'gui.mtno.drive.6':('右押しで強化','Kit + R-click'),
      'gui.mtno.drive.7':('移動元のセルをカーソルに持ってクリック','Click with a source cell on the cursor.'),
      'gui.mtno.drive.8':('このドライブ内に全量入るときだけ転送','Moves all contents if this drive has room.'),
      'gui.mtno.drive.9':('同圧縮の次Tierキットでセルを右クリックすると強化','Right-click a cell with a matching next-tier kit.'),
      'gui.mtno.cell_lock':('作業台は空セル限定。ドライブで強化可能','Empty for crafting. Upgrade in drive.'),
      'itemGroup.mtno.machines':('MTNO | 機械・強化','MTNO | Machines & Upgrades'),
      'itemGroup.mtno.compressed':('MTNO | 圧縮','MTNO | Compressed')}
for prefix,table in [('block',blocks),('item',items)]:
    for k,v in table.items():
        lang[prefix+'.mtno.'+k]=(v,k.replace('_',' ').title())
for i,pair in enumerate([('材料待ち','Idle'),('加工中','Running'),('出力待ち','Output full'),('電力なし','No power'),('発電中','Generating'),('信号待ち','No signal')]):
    lang['gui.mtno.state.'+str(i)]=pair
for k,pair in {
    'signal':('レッドストーン信号で 4 BE/t','Redstone signal = 4 BE/t'),
    'bus':('供給 %s / 需要 %s BE/t','Supply %s / Load %s BE/t'),
    'cutter.0':('ワイヤー','Wire'),'cutter.1':('棒','Rod'),
    'assembler.0':('部品','Parts'),'assembler.1':('筐体','Casing'),
    'assembler.2':('クラフト 3×3','Craft 3x3'),'start':('製作開始','Start'),
    'jei.crusher':('粉砕機','Crusher'),'jei.roller':('圧延機','Roller'),
    'jei.cutter':('切断機','Cutter'),'jei.compressor':('圧縮機','Compressor'),
    'jei.assembler':('組立機・部品加工','Assembly parts'),
    'jei.pack':('機械・キットの圧縮','Compression'),
    'jei.unpack':('機械・キットの解凍','Decompression'),
    'jei.refit':('機械のTier強化','Tier upgrade'),
    'jei.grid':('作業台 / 組立機 3×3','Crafting / Assembler 3x3'),
    'jei.up':('作業台 / 機械に使用','Craft / Use on machine'),
    'jei.base':('基礎','Basic'),
    'preview':('完成予定','Preview'),
    'start.tip':('並べたレシピを1バッチ製作','Craft one batch using the current layout'),
    'invalid':('レシピ・材料・出力の空きを確認','Check recipe, ingredients and output'),
    'locked_grid':('下2段を空にしてから切替','Empty the lower two rows first'),
    'kit':('T%s → T%s ・ 通常キット %s 個分','T%s → T%s · %s base kits'),
    'grade':('加工速度 ×%s ・ 最大 %s 台並列','Speed ×%s · Up to %s in parallel'),
    'upgraded':('強化完了  T%s / C%s','Upgraded to T%s / C%s'),
    'wrong_kit':('現在 T%s / C%s。次のTier・同じ圧縮段階が必要','Now T%s / C%s. Use next tier at same compression'),
    'speed':('速度','Speed'),'eco':('省電力','Eco'),
    'dynamic':('自動','Auto'),'fixed':('固定','Fixed'),
    'card.limit':('本体 T%s 以上・同一Tierのみ8枚まで','Requires machine T%s or above / max 8 of one tier'),
    'speed.tip':('速度の有効数。自動では電力に合わせて調整','Active speed cards. Auto adjusts to available power'),
    'eco.tip':('省電力アップグレードの有効数','Active efficiency cards'),
    'cap.tip':('有効数の上限を調整（0～8）','Set active limit (0–8)'),
    'kit_stock':('倉庫強化 %s/%s','Refit %s/%s'),
    'stock.tip':('倉庫から通常キットを%s個消費して強化','Spend %s kits from storage to upgrade'),
    'stock_fail':('倉庫・キット・在庫を確認','Check the network, kits and stock'),
    'switch':('クリックでモードを変更','Click to change mode'),
    'busy':('加工が終わると変更できます','Finish this job to change mode')
}.items():lang['gui.mtno.'+k]=pair
for k,pair in {
    'ports':('アイテム搬送','Item routing'),
    'auto.on':('自動搬出 ON','Auto-eject ON'),
    'auto.off':('自動搬出 OFF','Auto-eject OFF'),
    'auto.active':('出力面から隣の機械や容器へ送ります','Push to adjacent inventories on output sides'),
    'auto.passive':('搬出を停止中。出力面から回収可能','Off. Output sides still allow extraction'),
    'face.tip':('%s（%s） / %s','%s (%s) / %s'),
    'controls':('左で次・右で前','L next / R prev'),
    'no_output':('出力面なし','No output side'),
    'reset':('初期設定に戻す','Reset sides'),
    'reset.tip':('下面を出力、ほかを入力、自動搬出をOFF','Bottom output, others input, auto-eject off'),
}.items():lang['gui.mtno.'+k]=pair
for i,pair in enumerate([('上','Top'),('左','Left'),('正面','Front'),('右','Right'),('下','Down'),('背面','Back')]):
    lang['gui.mtno.face.'+str(i)]=pair
for i,pair in enumerate([('無効','Off'),('入力','In'),('出力','Out'),('両方','I/O')]):
    lang['gui.mtno.port.'+str(i)]=pair
for d,ja in zip(['up','down','north','south','west','east'],['上','下','北','南','西','東']):
    lang['gui.mtno.world.'+d]=(ja,d.title())
lang['fluid_type.mtno.liquid_xp']=lang['fluid.mtno.liquid_xp']=('液体経験値','Liquid XP')
for k,pair in {
    'state.7':('循環停止','Loop blocked'),'state.8':('停止中','Paused'),
    'module.cells':('セル %s/%s','Cells %s/%s'),
    'module.route.0':('自動選別','Auto filter'),'module.route.5':('内部保管','Hold'),
    **{'module.route.'+str(i):('出力 '+str(i),'Output '+str(i)) for i in range(1,5)},
    'module.pause':('停止','Pause'),'module.run':('再開','Run'),
    'module.take':('取出','Take'),'module.cancel':('取消','Cancel'),
    'module.empty':('機械を左枠へ','Insert a machine'),
    'sample.rejected':('この見本は今の設定には使えません','Sample unavailable for this selection'),
    'module.recipe':('左右で選択・見本をクリック／JEIからドロップ','Cycle, click with a sample or drop from JEI'),
    'module.locked':('加工中。変更には完了か取消が必要','Busy. Finish or cancel to edit'),
    'module.port':('完成品を自動選別・指定行・内部保管の順で変更','Cycle final products, selected row, or hold'),
    'module.stop':('新規加工を停止・再開。加工中の分は続行','Pause or resume new jobs. Active jobs continue'),
    'module.withdraw':('内部在庫を出力枠に1スタック移動','Move one stack of stock to the empty output'),
    'module.abort':('全工程を取り消して材料を落とし、停止','Cancel all jobs, drop materials and pause'),
    'module.stats':('電力 %s/%s BE/t・未回収XP %s mB','Power %s/%s BE/t • Stored XP %s mB'),
    'message.complex':('探索上限','Plan too large'),
    'state.12':('上空を確認','Check sky'),'state.9':('日照待ち','No sun'),'state.10':('燃料待ち','No fuel'),'state.11':('需要待ち','Standby'),
    'packed':('状態保存済み・元のワールドで設置','Packed · place in original world'),
    'invalid_pack':('保存データが無効、または使用済みです','Missing or already placed'),
    'state.6':('加工中（熱）','Using heat'),
    'order.2':('取消','Cancel'),'order.3':('回収','Collect'),
    'order.tip':('機械の前に材料か完成品を落とします','Drop the reserved materials or completed goods'),
    'search':('名前・ID','Name / ID'),'stock':('在庫','Stock'),'craft':('製作','Craft'),
    'disconnected':('未接続','Offline'),'conflict':('制御器が複数','Conflict'),
    'no_drive':('ドライブなし','No drive'),'online':('接続中','Online'),
    'empty':('該当なし','No matches'),
    'meter.0':('品','Item'),'meter.1':('BE','BE'),'meter.2':('mB','mB'),'meter.3':('HU','HU'),
    'bench.slot':('作業台アップグレード • ここで装着・取り外し','Workbench upgrade • Insert or remove here'),
    'order.source':('端末・制御器','Terminal input'),
    'order.only':('注文を優先受付','Order priority'),
    'order.blocked':('外部搬入なし','No item input'),
    'order.shortcut':('左で切替・Shift＋左で端末注文専用・右で工場管理','Cycle • Shift-click for orders only • Right-click for factory'),
    'orderTab':('製作へ %s/%s','Craft %s/%s'),
    'order.help':('製作 • 倉庫の材料で対象設備に1回分を発注','Craft • Order one craft from storage'),
    'order.connect':('給電した対象設備を倉庫かアイテム配線に隣接','Power the required machine beside storage or an item line'),
    'order.mode':('入出力は空に。倉庫連携ONでも待機中なら受注可','Clear input and output slots. Idle linked machines can accept orders.'),
    'order.jei':('JEIの＋ • 在庫で手動配置、製作で発注（Shiftで8回）','JEI + • Stock fills the grid. Craft orders one or Shift for eight.'),
    'jei.bench':('作業台アップグレードを装着するか、製作タブで発注','Install a workbench upgrade or order from the Craft tab'),
    'jei.manual':('在庫タブの手動作業台で作成','Use the workbench in the Stock tab'),
    'message.bench':('作業台・手元確認','Check workbench'),
    'message.placed':('材料を配置','Grid filled'),
    'available':('空き組立機 %s/%s','Idle %s/%s'),
    'liquid_xp':('XP %s mB','XP %s mB'),
    'xp_in':('預ける1','Store 1'),'xp_out':('引出1','Take 1'),'convert':('BE → HU','BE → HU'),
    'batch_hint':('Shift で8回','Shift for 8'),
    'store_hint':('Shift で入庫','Shift to store'),
    'craft.tip':('1回 %s 個・Shiftで8回・中間素材も自動製作','%s per craft • Shift ×8 • Auto-craft components'),
    'take.tip':('在庫 %s 個・左で1スタック・右で1個','%s stored • Left for stack, right for one'),
    'xp.tip':('100 mB で 1 XP。流体パイプで回収できます','100 mB = 1 XP. Connect a fluid pipe to drain.'),
    'message.network':('接続を確認','Check network'),
    'message.recipe':('対象外のレシピ','Invalid recipe'),
    'process.tip':('必要設備 %s 以上 ｜ %s','Requires %s or higher | %s'),
    'message.worker':('対象Tierに空きなし','No eligible machine'),
    'message.assembler':('組立機に空きなし','No idle assembler'),
    'need.target':('%s  %s回分','%s • %s runs'),
    'need.bench':('作業枠・手持ち・倉庫で不足','Missing from grid, inventory and storage'),
    'need.stock':('直接材料の不足（補完前）','Direct gaps before subcrafts'),
    'need.item':('・%s ×%s','- %s ×%s'),
    'need.alternative':('・%s など ×%s','- %s or equivalent ×%s'),
    'need.fluid':('・%s 用の流体 あと%s mB','- %s needs %s mB more fluid'),
    'need.bucket':('・充填用の空バケツ ×%s','- Empty buckets for filling ×%s'),
    'need.absent':('%s 以上を倉庫に接続','Connect %s or higher to storage'),
    'need.tier':('Tier不足　%s 以上が必要','Tier too low • Requires %s or higher'),
    'need.busy':('%s 以上の空きなし','No available %s or higher'),
    'need.check':('入出力・稼働中の注文・信号・配線を確認','Check slots, jobs, signal and network'),
    'need.path':('補完候補　%s に %s が必要','Possible route • %s needs %s'),
    'need.space':('倉庫の空きがあと%s個分必要','Free %s more item spaces'),
    'need.hint':('[?] %s','[?] %s'),
    'message.missing':('材料不足・循環','Missing / cycle'),
    'message.full':('収納できません','Cannot store'),
    'message.ordered':('製作開始 %s工程','%s crafts queued'),
    'message.inventory':('持ち物が満杯','Inventory full'),
    'message.changed':('在庫が変化','Stock updated'),
    'message.heat':('電力・空き不足','Need BE / space'),
    'message.xp':('経験値不足','Not enough XP'),
}.items():lang['gui.mtno.'+k]=pair
for k,v in {
    'factory.clear':('加工を終了し、入出力と内部在庫を空にしてください','Finish work and empty the ports and internal stock first'),
    'radio.location':('%s  %s, %s, %s','%s  %s, %s, %s'),
    'radio.paired':('倉庫を登録　%s','Paired with %s'),
    'radio.linked':('中継先　%s','Linked to %s'),
    'radio.lost':('接続待ち　%s','Waiting for %s'),
    'radio.unlinked':('中継先を解除しました','Relay disconnected'),
    'radio.unbound':('コントローラーを Shift＋右クリックして登録','Sneak-use on a controller to pair'),
    'radio.offline':('倉庫が未読込か、コントローラーが交換されています','Storage unloaded or controller replaced'),
    'radio.setup':('登録済みの無線端末で Shift＋右クリック','Sneak-use a paired terminal here'),
    'radio.how':('右クリックで開く / Shift＋右で中継器に接続','Use to open / sneak-use on relay to link'),
    'radio.toggle':('左手に見本を持ち、空中で Shift＋右で補充設定（空手で解除）','Sneak-use in air with offhand sample to restock, empty to clear'),
    'radio.refill':('自動補充　%s × %s','Restock %s × %s'),
    'radio.off':('自動補充を解除しました','Restock disabled'),
    'radio.invalid':('見本はスタックできる通常アイテムを指定してください','Use a stackable item without capabilities'),
    'factory.title':('工場管理','Factory'),'factory.back':('倉庫へ','Storage'),
    'factory.owner':('工場管理中','Managed'),'factory.open':('端末で目標設定','Set at terminal'),
    'factory.all':('全品','All'),'factory.goals':('目標','Goals'),
    'factory.empty':('対象なし','No products'),
    'factory.hint.pick':('機械を登録','Add a worker'),
    'factory.hint.set':('倉庫連携を開く','Open Stock link'),
    'factory.hint.mode':('モードを右押し','Right-click mode'),
    'factory.hint.recipe':('レシピを選択','Select recipe'),
    'factory.hint.wire':('倉庫に接続','Link to storage'),
    'factory.hint.select':('左の品を選択','Pick a product'),
    'factory.target':('目標数','Target'),
    'factory.save':('保存','Save'),'factory.remove':('削除','Delete'),
    'factory.p0':('優先 低','Low'),'factory.p1':('優先 中','Normal'),'factory.p2':('優先 高','High'),
    'factory.stock':('%s / %s','%s / %s'),'factory.running':('稼働 %s / %s','Active %s / %s'),
    'factory.flow':('10秒 +%s −%s','10s +%s -%s'),
    'factory.totals':('直近10秒　納品 %s 個 / 材料使用 %s 個','Last 10s: delivered %s / used %s'),
    'factory.providers':('対応工程 %s 件','Providers: %s'),
    'factory.reason':('関連する品目　%s','Related item: %s'),
    'factory.power':('管理対象の消費電力（10秒平均）','Managed power (10s average)'),
    'factory.hover':('品にカーソル','Hover for details'),
    'factory.pending':('手配済 %s','Pending %s'),
    'factory.idle':('目標なし','No target'),
    'factory.READY':('目標到達','In stock'),'factory.RUNNING':('加工中','Working'),
    'factory.WAITING':('工程待ち','Waiting'),'factory.MISSING':('材料・設備不足','Missing input'),
    'factory.CYCLE':('循環を検出','Recipe loop'),'factory.FULL':('空き待ち','Storage full'),
    'factory.SIGNAL':('信号待ち','Signal off'),'factory.PAUSED':('一時停止','Paused'),
    'factory.POWER':('電力不足','No power'),'factory.NETWORK':('接続を確認','Check network'),
    'factory.BUSY':('空き機械待ち','Workers busy'),'factory.LIMIT':('計画上限','Plan too large'),
    'message.saved':('保存しました','Saved'),'message.shift':('Shiftで削除','Shift to delete'),
    'message.limit':('目標は256件まで','Max 256 goals'),'message.amount':('正の整数を入力','Positive integer'),
    'limit.title':('容量設定','Buffer limits'),
    'limit.0':('自動','Auto'),'limit.1':('指定','Set'),'limit.2':('無限','Open'),
    'limit.route2':('倉庫直結','Direct'),'limit.route3':('内部保管','Internal'),'limit.route4':('通常搬出','Output'),
    'limit.hold':('全体設定','Default'),'limit.send':('余剰→倉庫','Overflow'),
    'limit.amount':('内部在庫 %s / %s SU','Stock %s / %s SU'),
    'limit.pending':('加工中・納品待ち %s 個','In progress or waiting: %s'),
    'limit.wait':('上限・空き・倉庫の接続を確認','Check limit, space and storage'),
    'limit.mode':('自動配分 → 指定 → 上限なし','Auto share / Manual / No limit'),
    'limit.spill':('行別出力を切替。直結は出力枠を使わず倉庫に納品','Cycle delivery. Direct bypasses the output slot.'),
    'limit.adjust':('半分・2倍 / Shift または右で ±1','Half / double • Shift or right for ±1'),
    'cards':('行別強化','Upgrades'),'link':('倉庫連携','Storage'),
    'pinned':('固定中','Locked'),'free':('選択可','Free'),
    'tab.tip':('右パネルを切り替え','Switch panel'),
    'card.tip.0':('この行を一時停止・再開','Pause or resume this lane'),
    'card.tip.1':('速度カードの自動調整・固定','Auto or fixed speed cards'),
    'card.tip.2':('この行のレシピ変更をロック','Lock this recipe'),
    'bulk.goal':('目標 %s','Goal %s'),'bulk.keep':('残す %s','Keep %s'),
    'bulk.step':('変更単位 %s','Step %s'),
    'bulk.off':('連携を停止','Disable link'),'bulk.abort':('取消・回収','Cancel & recover'),
    'bulk.row.tip':('補充する材料の参照行を変更','Cycle the input recipe lane'),
    'bulk.recipe.tip':('左右で選択・見本をクリック／JEIからドロップ','Cycle, click with a sample or drop from JEI'),
    'bulk.mode.tip':('左で切替・右で工場管理（空の機械で設定）','Cycle mode / right-click for factory on idle device'),
    'bulk.gate.tip':('常時・信号あり・信号なし','Always / signal high / low'),
    'bulk.goal.tip':('完成品上限 %s（0は無制限）','Output limit %s (0 = unlimited)'),
    'bulk.keep.tip':('各原料を最低 %s 個残す','Keep %s of each input'),
    'bulk.step.tip':('左で10倍、右で1/10','Left ×10, right ÷10'),
    'bulk.abort.tip':('連携を停止し、直結加工の品を回収','Stop and recover direct work'),
}.items():lang['gui.mtno.'+k]=v
for key,values in {
    'mode':[('連携 OFF','Offline'),('倉庫直結加工','Direct process'),('材料を補充','Supply inputs'),('完成品を入庫','Store output'),('補充＋入庫','Supply & store'),('工場管理','Factory'),('端末注文専用','Orders only')],
    'gate':[('常時稼働','Always'),('信号 ON で稼働','Signal high'),('信号 OFF で稼働','Signal low')],
    'state':[('待機中','Idle'),('連携中','Linked'),('接続を確認','Check link'),('目標到達','At target'),('材料待ち','Need input'),('空き待ち','Storage full'),('信号待ち','Wait signal'),('循環を検出','Cycle blocked'),('直結加工中','Processing'),('未選択','No recipe'),('モード不一致','Check mode'),('注文処理中','Processing'),('注文待ち','Awaiting order')],
}.items():
    for i,pair in enumerate(values):lang[f'gui.mtno.bulk.{key}.{i}']=pair
for key,name in metals.items():
    for prefix in ['fluid_type','fluid']:
        lang[prefix+'.mtno.molten_'+key]=('溶融'+name,'Molten '+key.title())
    lang['gui.mtno.metal.'+key]=(name,key.title())
for key,ja,en in [('jei.melter','溶融炉','Melter'),('forge.0','合金','Alloy'),('forge.1','再溶融','Remelt'),('forge.2','鋳造','Cast'),
 ('form.0','インゴット','Ingot'),('form.1','板','Plate'),('form.2','棒','Rod'),('form.3','線','Wire'),('form.4','液体','Fluid'),
 ('state.13','熱量不足','Need heat'),('state.14','Tier不足','Tier too low'),('state.15','熱の空き待ち','Heat full'),
 ('heater','熱抵抗器','Heater'),('hu_tip','熱量セルへ接続','Connect heat cell'),('mold','型を変更','Select mold'),
 ('metal','倉庫から鋳造する金属を選択','Choose metal for casting from storage'),('heat_mode','合金・再溶融・鋳造を切替','Alloy / remelt / cast'),
 ('fluid_out','液体出力 → 倉庫','Fluid to storage'),('molten','溶融タンク','Molten tank'),('thermal_help','熱抵抗器で加熱','Use heater'),
 ('heater_on','加熱 ON','Heater ON'),('heater_off','加熱 OFF','Heater OFF'),('heater_tip','加熱の開始・停止','Toggle heater'),
 ('lava','溶岩バケツ指定で倉庫の溶岩も使用','Select lava bucket to draw stored lava')]:
    lang['gui.mtno.'+key]=(ja,en)
for key,name in dict(distilled_water='蒸留水',hydrogen='水素',oxygen='酸素',steam='水蒸気').items():
    for prefix in ['fluid_type','fluid']:lang[prefix+'.mtno.'+key]=(name,key.replace('_',' ').title())
for key in ['washer','centrifuge','electrolyzer','chemical_reactor','distiller']:
    lang['gui.mtno.jei.'+key]=(machines[key][0],key.replace('_',' ').title())
for k,a,b in [
 ('state.16','流体不足','Need fluid'),('state.17','備蓄完了','Stocked'),('state.18','副産物待ち','Byproduct full'),
 ('state.19','倉庫未接続','No storage'),('residue.0','通常出力','Output'),('residue.1','倉庫入庫','To storage'),
 ('residue.2','余剰破棄','Void excess'),('residue.3','全量破棄','Void all'),
 ('side_help','左で副産物設定、右で取り出し','Left: route byproducts. Right: collect'),
 ('flux','流体・気体','Fluids & gases'),('distill','蒸留水','Distilled'),('steam','水蒸気','Steam'),
 ('split','電解','Split'),('stop','停止','Off'),('stock_cap','備蓄上限','Stock limit'),
 ('feed','流体待ち','Need fluid'),('gas','気体','Gas'),('fluid','液体','Liquid'),
 ('aux','倉庫の流体セルと自動連携','Uses linked fluid storage'),('byproduct','副産物','Byproduct'),
 ('residue_tip','20回ごとに副産物1個','1 byproduct per 20 cycles')]:
    lang['gui.mtno.'+k]=(a,b)
# Named goals teach the dependency tree without imposing player-specific locks.
milestones=[
('bluestone_dust',None,'青い工業の始まり','ブルーストーンを採掘するか、レッドストーン2個とラピスラズリ1個を加工する','Blue beginnings','Mine bluestone or mix two redstone dust with one lapis lazuli.'),
('t1_signal_generator','bluestone_dust','信号を電力に','信号発電機を作り、別のレバーで給電する','Signal power','Craft a signal generator. Power it with a second lever.'),
('t1_crusher','t1_signal_generator','一粒で二度','粉砕機を入手する。原石を粉砕すると粉が2個できる','Double yield','Obtain a crusher. Crush raw metals into two dust.'),
('t1_roller','t1_crusher','薄く延ばす','圧延機を入手して銅板や鉄板を作れるようにする','Sheet metal','Obtain a roller to turn ingots into plates.'),
('t1_cutter','t1_roller','線と棒','切断機を入手する。板から線4本か棒2本を作れる','Wire and rods','Obtain a cutter. A plate yields four wires or two rods.'),
('motor','t1_cutter','回転の時代','鉄の棒と銅線、レッドストーンからモーターを組む','In motion','Assemble a motor from an iron rod, copper wire and redstone.'),
('circuit_board','t1_cutter','配線の土台','銅板と銅線、ガラスから電子基板を作る','Circuit boards','Combine copper plate, wire and glass.'),
('t1_grower','circuit_board','工場に芽吹く','成長機を作る。成長基材と素材4個でコアを用意する','Factory farming','Obtain a grower. Combine four sample items with a growth base.'),
('controller','circuit_board','共有倉庫','演算回路でコントローラーを組む。ドライブにセルを挿して接続する','Shared storage','Craft a controller and connect a drive with cells.'),
('basic_module','controller','仮想工場','基礎モジュールを作る。機械を4台まで格納できる','Virtual factory','Build a basic module for up to four machines.'),
('integration_core','controller','配線を束ねる','制御回路と金線、ブルーストーンから統合コアを作る','One network','Build an integration core for unified cables and cells.'),
('t1_melter','controller','熱を蓄える','溶融炉を入手する。熱量セルと熱抵抗器を同じ倉庫へ接続する','Heat storage','Obtain a melter. Connect a heat cell and a resistive heater.'),
('bronze_ingot','t1_melter','最初の合金','溶融炉で銅3個と錫1個から青銅を作る','First alloy','Alloy three copper and one tin in a melter.'),
('tier_2_kit','bronze_ingot','T2 改良','青銅を使ってT2キットを作る。まず溶融炉を強化すると合金が増える','T2 Improved','Craft a bronze kit. Upgrade the melter to unlock more alloys.'),
('resonant_crystal','tier_2_kit','共鳴する結晶','T2圧縮機で共鳴粉末2個を圧縮する','Resonance','Compress two resonant dust in a T2 compressor.'),
('wireless_relay','resonant_crystal','配線の向こうへ','T2組立機でエンダー合金とアンテナを作り、無線中継器を組む','Beyond cables','Make ender alloy and an antenna in a T2 assembler, then craft a wireless relay.'),
('tier_3_kit','resonant_crystal','T3 高度','共鳴結晶と変速機でT3キットを組む','T3 Advanced','Craft a kit with a resonant crystal and gearboxes.'),
('t1_distiller','tier_2_kit','水の精製','蒸留機を作り、水と熱から蒸留水か水蒸気を生産する','Distillation','Obtain a distiller for distilled water and steam.'),
('t1_electrolyzer','t1_distiller','二つの気体','電解分離機を作る。水素と酸素の両方が入る空きを用意する','Two gases','Obtain an electrolyzer. Leave room for both hydrogen and oxygen.'),
('pure_silicon','t1_electrolyzer','砂からシリコンへ','T2化学反応機で工業シリコンを酸化してから還元する','Silicon from sand','Oxidize and reduce industrial silicon in a T2 reactor.'),
('wafer','pure_silicon','一枚ずつ','単結晶シリコンをT2切断機のワイヤーモードで切る','Wafer slicing','Slice a silicon boule in a T2 cutter in wire mode.'),
('processor','wafer','集積の力','洗浄、回路形成、切断を経て、半導体ダイからプロセッサを組む','Integrated logic','Wash, pattern and dice wafers to produce a processor.'),
('virtual_core','processor','工場が計算する','T3組立機で演算筐体、演算ユニット、ブルーストーン合金をまとめる','Virtualization','Combine a server frame, compute unit and blue alloy in a T3 assembler.'),
('tier_4_kit','virtual_core','T4 精鋭','仮想化コアを使ってT4キットを組む','T4 Elite','Craft a kit with a virtual core.'),
('spatial_core','tier_4_kit','空間の制御','T4組立機で場発生器と仮想化コア、エンダー合金を組み合わせる','Spatial control','Build a spatial core in a T4 assembler.'),
('tier_5_kit','spatial_core','T5 究極','空間制御コアを使ってT5キットを組む','T5 Ultimate','Craft a kit with a spatial core.'),
('quantum_core','tier_5_kit','量子回路','量子プロセッサと超伝導磁石、空間制御コアから量子コアを組む','Quantum computing','Combine a quantum chip, magnet and spatial core.'),
('tier_6_kit','quantum_core','T6 量子','量子コアを使ってT6キットを組む','T6 Quantum','Craft a kit with a quantum core.'),
('singularity_core','tier_6_kit','封じ込め','T6組立機で量子コアを封じ込めリングとネザライト合金で包む','Containment','Enclose a quantum core in a T6 assembler.'),
('tier_7_kit','singularity_core','T7 特異点','特異点コアを使って最後の強化キットを組む','T7 Singularity','Craft the final kit with a singularity core.')]
for key,parent,title,text,en,desc in milestones:
    path='progress.mtno.'+key
    lang[path]=(title,en)
    lang[path+'.description']=(text,desc)
    display=dict(icon=dict(item='mtno:'+key),title=dict(translate=path),description=dict(translate=path+'.description'),
        frame='goal' if key.endswith('_kit') else 'task',show_toast=True,announce_to_chat=False,hidden=False)
    progress=dict(display=display,criteria={'obtain':dict(trigger='minecraft:inventory_changed',conditions=dict(items=[dict(items=['mtno:'+key])]))})
    if parent:progress['parent']='mtno:progress/'+parent
    else:display['background']='minecraft:textures/block/deepslate.png'
    put(data+'advancements/progress/'+key,progress)

for key,ja,en in [
 ('sort0','名前順','Name'),('sort1','数量順','Count'),('sort2','元の順','Stored'),
 ('items','品のみ','Items'),('mixed','混合','All'),('wide','拡大','Wide'),('detail','詳細','Side'),
 ('wide.hint','在庫表示 15×4','Stock 15 x 4'),('wide.unit','流体・気体は mB','Fluid units: mB'),
 ('bench','作業台へ','Workbench'),('meters','容量表示へ','Storage meters'),
 ('bench.hint','JEI ＋ で材料配置','JEI + fills grid'),
 ('bag.tip','27枠 • 個別データのないスタック可能な素材用','27 slots for stackable supplies without custom data'),
 ('fill.tip','左クリックで1,000 mBと空バケツ1個を使用','Click to fill one empty bucket with 1,000 mB'),
 ('unify.tip','Shift＋右クリックで1スタックを標準素材に変換','Shift + right click to unify one stack'),
 ('message.unified','標準素材に変換','Unified'),
 ('message.same','変換対象外','Not convertible'),
 ('message.bucket','空バケツ1個が必要','Need empty bucket'),
 ('message.lowFluid','1,000 mB 必要','Need 1,000 mB')]:
    lang['gui.mtno.'+key]=(ja,en)
for key,jp,en in [
 ('auto','自動経路 • 最大倍率を優先','Auto route • highest ore yield first'),
 ('autoTip','指定は新規1個、Shiftで8個','Order 1 new item, Shift for 8'),
 ('fluidTip','1 B = 1,000 mB • Shiftで8 B','1 B = 1,000 mB • Shift for 8 B'),
 ('unitTip','単位ボタンで B / mB を切替','Click the unit to switch B / mB'),
 ('summaryMB','指定%s → %s mB（余り%s）','Need %s → %s mB (+%s)'),
 ('heat','熱量','Heat'),('hu','%s %s HU','%s %s HU'),
 ('shortage','不足　%s','Missing: %s'),('needHeater','熱量または熱抵抗器が必要','Supply heat or a resistive heater'),
 ('trace','副産物は分離完了時に確定','Trace output depends on separator residue'),
 ('deliver','納品予定','To be deposited'),
 ('only','発注専用','Orders only'),('onlyTip','Shift＋クリックで発注専用を切替','Shift-click to toggle orders only'),
 ('quote','見積もり','Quote'),('list','注文一覧','Orders'),('update','再計算','Update'),('qty','生産個数','Quantity'),
 ('pick','左の製品を選択','Select a product'),('input','個数を入力し再計算','Edit qty & update'),('help','Shift で8回分','Shift for 8 runs'),
 ('queue','注文 %s / 16','Jobs %s / 16'),('choose','注文を選択','Select an order'),('cancel','Shift＋取消','Shift + Cancel'),
 ('confirm','予約して発注','Reserve & order'),('preview','見積もりを確認','Review quote'),('limit','上限 512個または512 B・512工程','Max 512 items or buckets / 512 steps'),
 ('queued','設備待ち','Waiting for worker'),('running','加工中','Running'),('deposit','納品待ち・空きを確認','Waiting for output space'),
 ('refund','返却待ち・空きを確認','Waiting for refund space'),('power','電力待ち','No power'),('held','予約・加工済み','Held materials and products'),
 ('counts','稼働 %s・設備待ち %s・前工程待ち %s','Assigned %s / Ready %s / Blocked %s'),
 ('next','次に必要な設備　%s 以上','Next required worker: %s or higher'),
 ('summary','指定%s → %s個（余り%s）','Need %s → %s (+%s)'),('worker','%s  %s%%  %s','%s  %s%%  %s'),
 ('item','%s ×%s','%s ×%s'),('fluid','%s %s mB','%s %s mB'),('stage','%s → %s','%s → %s'),
 ('total','%s工程・T1換算 %s BE','%s steps / %s BE at T1'),('claim','予約する材料','Materials to reserve'),('route','工程と最低Tier','Steps and min. tier')]:
    lang['gui.mtno.jobs.'+key]=(jp,en)
lang['gui.mtno.shared.limits']=('統合セル上限','Shared limits')
lang['gui.mtno.shared.scope']=('倉庫全体の統合セルに対する上限。専用セルは対象外。','Limits apply to unified cells across this network.')
lang['gui.mtno.shared.steps']=('±5%、Shiftで±25%。100%で制限なし。','±5%, Shift for ±25%. 100% disables the limit.')
lang['gui.mtno.shared.keep']=('上限を下げても既存の在庫は保持します。','Existing stock stays intact. Dedicated cells are exempt.')
for key,jp,en in [
 ('message.queued','予約完了','Order queued'),('message.returned','返却処理','Returning items'),('message.queueFull','注文上限16件','Queue full (16)'),
 ('order.help','製作 • 製品を選んで数量と必要な材料を確認','Craft • select a product for an estimate'),
 ('order.jei','JEIの＋ • 在庫は配置、製作は見積もり（Shiftで8回分）','JEI + • place in Stock, quote in Craft (Shift for 8 runs)'),
 ('craft.tip','1回 %s 個・クリックで見積もり・Shiftで8回分','%s per batch • click for quote, Shift for 8 batches')]:
    lang['gui.mtno.'+key]=(jp,en)
for key,jp,en in [
 ('flow','生産と配分','Flow'),('balance','自動調整','Balance'),('in','搬入','In'),('out','搬出','Out'),('local','内部','Internal'),
 ('help0','速度上限 • 左で+5%、右で−5%','Speed cap • left +5%, right −5%'),
 ('help1','配分比 1〜8 • 同じ優先度で材料を分配','Weight 1–8 • split shared inputs at equal priority'),
 ('help2','優先度 0〜3 • 大きいほど先に配分','Priority 0–3 • higher goes first'),
 ('help3','A 自動 • + 中間素材も外から補充可','A Auto • + allow external intermediates'),
 ('help4','内部で使う素材の搬入を切り替え','Toggle external intermediate supply'),
 ('help5','全ページの加工速度を自動調整 / 100%に戻す','Balance all item rows / reset all caps')]:
    lang['gui.mtno.rack.'+key]=(jp,en)
for i,locale in enumerate(['ja_jp','en_us']):
    put(assets+'lang/'+locale,{k:v[i] for k,v in lang.items()})
for k in items:
    put(assets+'models/item/'+k,dict(parent='minecraft:item/generated',textures=dict(layer0='mtno:item/'+k)))
for k in blocks:
    model='mtno:block/'+k
    put(assets+'models/item/'+k,dict(parent=model))
    variants={}
    if k in machines or k in tiers or k in compressed or k in modules:
        plain,c=compressed.get(k,(k,0))
        skin=(f't{tiers[plain][0]}_' if plain in tiers else '')+(f'c{c}_' if c else '')
        if k in modules:skin=f't{modules[k]}_'
        for state,suffix in [('true','_on'),('false','')]:
            put(assets+'models/block/'+k+suffix,dict(parent='minecraft:block/orientable',textures={
                'top':'mtno:block/'+skin+'top','side':'mtno:block/'+skin+'side','front':('mtno:block/basic_module' if k in modules else model)+suffix}))
            for i,d in enumerate(('north','east','south','west')):
                variants['facing='+d+',lit='+state]=dict(model=model+suffix,y=i*90)
    elif k.endswith('_ore'):
        # Both layers share one face plane and culling order. Render the opaque
        # host first and the masked grains second. No base pixels ship in MTNO.
        deep=k.startswith('deepslate_')
        side='minecraft:block/'+('deepslate' if deep else 'stone')
        end='minecraft:block/deepslate_top' if deep else side
        directions=('down','up','north','south','west','east')
        def surface(mask):
            faces={}
            for d in directions:
                texture='#ore' if mask else '#end' if d in ('up','down') else '#side'
                faces[d]=dict(texture=texture,cullface=d,uv=[0,0,16,16])
            return {'from':[0,0,0],'to':[16,16,16],'faces':faces}
        put(assets+'models/block/'+k,dict(parent='minecraft:block/block',render_type='minecraft:cutout_mipped',
                textures=dict(particle=side,side=side,end=end,ore=model),elements=[surface(False),surface(True)]))
        variants['']=dict(model=model)
    elif k in lines:
        dirs=('west','east','down','up','north','south')
        def segment(suffix,lo,hi):
            element={'from':lo,'to':hi,'faces':{d:{'texture':'#all'} for d in dirs}}
            put(assets+'models/block/'+k+suffix,dict(parent='minecraft:block/block',
                textures=dict(particle=model,all=model),elements=[element]))
        segment('',[5]*3,[11]*3)
        parts=[dict(apply=dict(model=model))]
        for i,d in enumerate(dirs):
            a=i//2
            lo,hi=[5]*3,[11]*3
            lo[a],hi[a]=(11,16) if i%2 else (0,5)
            segment('_'+d,lo,hi)
            parts.append(dict(when={d:'true'},apply=dict(model=model+'_'+d)))
        segment('_inventory',[5,5,0],[11,11,16])
        put(assets+'models/item/'+k,dict(parent=model+'_inventory'))
        put(assets+'blockstates/'+k,dict(multipart=parts))
    else:
        put(assets+'models/block/'+k,dict(parent='minecraft:block/cube_all',textures={'all':model}))
        variants['']=dict(model=model)
    if variants:put(assets+'blockstates/'+k,dict(variants=variants))
    drop=dict(type='minecraft:item',name='mtno:'+k)
    pool=dict(rolls=1,entries=[drop])
    if k.endswith('_ore'):
        drop['conditions']=[dict(condition='minecraft:match_tool',predicate={'enchantments':[dict(enchantment='minecraft:silk_touch',levels={'min':1})]})]
        dust=dict(type='minecraft:item',name='mtno:bluestone_dust',functions=[
           dict(function='minecraft:set_count',count=dict(type='minecraft:uniform',min=4,max=5)),
           dict(function='minecraft:apply_bonus',enchantment='minecraft:fortune',formula='minecraft:uniform_bonus_count',parameters=dict(bonusMultiplier=1)),
           dict(function='minecraft:explosion_decay')])
        if not k.endswith('bluestone_ore'):
            dust['name']='mtno:raw_'+k.removeprefix('deepslate_')[:-4]
            dust['functions']=[dict(function='minecraft:apply_bonus',enchantment='minecraft:fortune',formula='minecraft:ore_drops'),dict(function='minecraft:explosion_decay')]
        pool['entries']=[dict(type='minecraft:alternatives',children=[drop,dust])]
    else:pool['conditions']=[dict(condition='minecraft:survives_explosion')]
    put(data+'loot_tables/blocks/'+k,dict(type='minecraft:block',pools=[pool]))
for tag,entries in [('mineable/pickaxe',blocks),('needs_stone_tool',blocks)]:
    put('data/minecraft/tags/blocks/'+tag,dict(replace=False,values=['mtno:'+k for k in entries]))
put(data+'worldgen/configured_feature/ore_bluestone',dict(type='minecraft:ore',config=dict(
    size=8,discard_chance_on_air_exposure=0.0,
    targets=[dict(target=dict(predicate_type='minecraft:tag_match',tag='minecraft:'+rock+'_ore_replaceables'),
        state={'Name':'mtno:'+prefix+'bluestone_ore'}) for rock,prefix in [('stone',''),('deepslate','deepslate_')]])))
put(data+'worldgen/placed_feature/ore_bluestone',dict(feature='mtno:ore_bluestone',placement=[
    dict(type='minecraft:count',count=8),dict(type='minecraft:in_square'),
    dict(type='minecraft:height_range',height=dict(type='minecraft:uniform',min_inclusive=dict(absolute=-56),max_inclusive=dict(absolute=32))),
    dict(type='minecraft:biome')]))
put(data+'forge/biome_modifier/add_bluestone',dict(type='forge:add_features',biomes='#minecraft:is_overworld',features='mtno:ore_bluestone',step='underground_ores'))
# Ingredient tags only. Recipe outputs and tiered devices retain exact identities.
material_tags={k+'_'+form:'forge:'+form+'s/'+k for k in metals for form in ('ingot','dust','plate','rod','wire')}
material_tags.update({'raw_'+k:'forge:raw_materials/'+k for k in ['iron','copper','gold']+[r[0] for r in ores]})
material_tags['coal_dust']='forge:dusts/coal'
put('data/forge/tags/items/dusts/coal',dict(replace=False,values=['mtno:coal_dust']))
recipes=[]
def ref(s):
    return {'tag':s[1:]} if s.startswith('#') else {'item':('mtno:' if s in items or s in blocks else 'minecraft:')+s}
def craft(name,pattern,keys=None,count=1,out=None):
    recipe=dict(category='misc',result=dict(**ref(out or name),count=count))
    if keys:
        recipe.update(type='minecraft:crafting_shaped',pattern=pattern,key={k:ref(v) for k,v in keys.items()})
    else:recipe.update(type='minecraft:crafting_shapeless',ingredients=list(map(ref,pattern)))
    # Strict stack tags prevent standard crafting from consuming a non-empty cell.
    for ingredient in [*recipe.get('ingredients',[]),*recipe.get('key',{}).values()]:
        key=ingredient.get('item','').split(':')[-1]
        if key in material_tags:
            ingredient.clear()
            ingredient['tag']=material_tags[key]
        if ingredient.get('item','').endswith('_cell') or ingredient.get('item','')[5:] in (*tiers,*compressed,'signal_generator','basic_module'):ingredient['type']='forge:nbt'
    put(data+'recipes/'+name,recipe)
    recipes.append('mtno:'+name)
craft('bluestone_dust',['redstone','redstone','lapis_lazuli'],count=3)
craft('bluestone_block',['DDD']*3,dict(D='bluestone_dust'))
craft('bluestone_from_block',['bluestone_block'],count=9,out='bluestone_dust')
craft('parts_bag',[' S ','PCP',' S '],dict(S='string',P='#minecraft:planks',C='chest'))
craft('workbench_upgrade',[' G ','BCB',' G '],dict(G='basic_gear',B='basic_circuit',C='crafting_table'))
craft('growth_base',['wheat_seeds','dirt','bone_meal','bluestone_dust'],count=4)
for group,key,title,ticks,color in growth:
    craft('growth/'+key,[' S ','SBS',' S '],dict(S=key,B='growth_base'),out=key+'_core')
craft('basic_casing',['SWS','WCW','SWS'],dict(S='cobblestone',W='#minecraft:planks',C='copper_ingot'))
craft('basic_circuit',['CDC'],dict(C='copper_ingot',D='bluestone_dust'),4)
craft('basic_gear',[' S ','SCS',' S '],dict(C='copper_ingot',S='cobblestone'),2)
# Same-sided gear slots keep the original workbench layout. Corner components
# express each device's specialisation. Early metalworking remains accessible.
def device(name,center,corner=None,circuit='basic_circuit',gear='basic_gear',casing='basic_casing'):
    keys=dict(C=circuit,G=gear,X=center,H=casing)
    if corner:keys['P']=corner
    craft(name,['PCP' if corner else ' C ','GXG',' H '],keys)
special={
    'combustion_generator':('iron_plate',),
    'hydro_generator':('motor',),
    'wind_generator':('rotor','circuit_board','motor'),
    'solar_generator':('photodiode','circuit_board','silver_wire'),
    'bio_generator':('filter_mesh','circuit_board'),
    'thermal_generator':('exchanger_unit','power_regulator'),
    'xp_generator':('memory_element','logic_circuit'),
    'grower':('circuit_board',),
    'basic_module':('machine_frame','logic_circuit'),
    'melter':('brick',),
    'washer':('filter_mesh','circuit_board','pump_unit'),
    'centrifuge':('bronze_plate','logic_circuit','bearing'),
    'electrolyzer':('brass_plate','power_regulator','electrode'),
    'chemical_reactor':('steel_plate','control_circuit','reaction_vessel'),
    'distiller':('aluminum_plate','logic_circuit','heat_pipe')
}
for k,(_,center) in machines.items():
    device(k if k in blocks else 't1_'+k,center,*special.get(k,()))
for row in tech:
    if int(row[4]):
        parts=[]
        for term in row[9].split():
            key,_,n=term.partition(':')
            parts.extend([key]*int(n or 1))
        assert 1<=len(parts)<=9
        craft(row[0],parts,count=int(row[4]))
for metal in metals:
    for name,time in [('blasting',100),('smelting',200)]:
        rid=metal+'_ingot_from_'+name
        put(data+'recipes/'+rid,dict(type='minecraft:'+name,category='misc',ingredient=ref(metal+'_dust'),
                    result=ref(metal+'_ingot')['item'],experience=0.0,cookingtime=time))
        if 'raw_'+metal in items:
            for form in ['raw_'+metal,metal+'_ore','deepslate_'+metal+'_ore']:
                put(data+'recipes/'+form+'_'+name,dict(type='minecraft:'+name,category='misc',ingredient=ref(form),result='mtno:'+metal+'_ingot',experience=0.5,cookingtime=time))
        recipes.append('mtno:'+rid)
device('controller','bluestone_block',circuit='logic_circuit')
device('drive','chest',circuit='memory_element')
device('terminal','glass_pane',circuit='circuit_board')
for k,part in dict(item_cell='chest',power_cell='redstone',fluid_cell='glass',heat_cell='coal').items():
    craft('t1_'+k,[' B ','IXI',' C '],dict(B='bluestone_dust',I='copper_plate',X=part,C={'item_cell':'memory_element','power_cell':'battery_unit','fluid_cell':'basic_circuit','heat_cell':'basic_circuit'}[k]))
craft('integration_core',[' B ','WCW',' B '],dict(B='bluestone_dust',W='gold_wire',C='control_circuit'),4)
craft('wireless_terminal',['terminal','integration_core','antenna','dense_memory'])
craft('wireless_relay',['basic_casing','unified_cable','integration_core','antenna'],count=2)
craft('water_pump',['fluid_pipe','bucket','basic_casing','pump_unit'])
craft('heat_exchanger',['heat_conduit','heat_conduit','copper_plate','basic_casing'])
craft('infinite_water_cell',['water_pump','water_pump','t1_fluid_cell','integration_core','resonant_crystal'])
craft('storage_meter',['glass_pane','integration_core','sensor'])
craft('unified_cable',['item_pipe','power_cable','fluid_pipe','heat_conduit','integration_core'],count=4)
craft('power_cable',['CCC'],dict(C='copper_ingot'),12)
craft('item_pipe',['SGS'],dict(S='cobblestone',G='glass'),12)
craft('fluid_pipe',['CGC'],dict(C='copper_ingot',G='glass'),12)
craft('heat_conduit',['CXC'],dict(C='copper_ingot',X='coal'),12)
craft('t1_speed_upgrade',[' W ','SCS',' W '],dict(W='gold_wire',S='sugar',C='basic_circuit'))
craft('t1_efficiency_upgrade',[' W ','SCS',' W '],dict(W='copper_wire',S='bluestone_dust',C='basic_circuit'))
for t in range(2,8):
    for family in ('speed','efficiency'):
        craft(f't{t}_{family}_upgrade',[f't{t-1}_{family}_upgrade',f'tier_{t}_kit'])
# Both upper corners, centre, circuit, wire and lower plates.
kits=[
 ('bronze_ingot','iron_ingot','iron_ingot','basic_circuit','copper_wire','iron_plate'),
 ('steel_ingot','brass_ingot','resonant_crystal','logic_circuit','gold_wire','gearbox'),
 ('invar_ingot','electrum_ingot','virtual_core','processor','electrum_wire','reinforced_casing'),
 ('blue_alloy','ender_alloy','spatial_core','compute_unit','silver_wire','thermal_casing'),
 ('lead_plate','superconductor','quantum_core','quantum_chip','super_wire','shielding'),
 ('quantum_alloy','netherite_alloy','singularity_core','quantum_core','super_wire','containment_ring')]
for t,(a,b,x,c,w,p) in enumerate(kits,2):
    craft(f'tier_{t}_kit',['ACB','WXW','PCP'],dict(A=a,B=b,P=p,C=c,W=w,X=x))
# Exploration trades expensive upstream materials for larger batches.
# The core still requires the previous tier's machines.
for out,rare,base,n in [('resonant_dust','ender_pearl','bluestone_dust',8),
                         ('quantum_dot','nether_star','pure_bluestone',32),
                         ('netherite_alloy','netherite_ingot','refractory_alloy',16)]:
    craft('expedition_'+out,[rare,base,base],count=n,out=out)
for key,materials,ids in [('start',['minecraft:redstone','minecraft:lapis_lazuli'],recipes[:1]),
                         ('industry',['mtno:bluestone_dust','mtno:bluestone_block'],recipes)]:
    put(data+'advancements/recipes/'+key,dict(parent='minecraft:recipes/root',criteria={
       'has_material':dict(trigger='minecraft:inventory_changed',conditions=dict(items=[dict(items=materials)]))},rewards=dict(recipes=ids)))

# Expose exact variants to standard crafting, JEI and the terminal.
for base in compressible:
    for c in range(10):
        here=packed(base,c)
        suffix=f'{base}_{c}'
        if c<9:
            higher=packed(base,c+1)
            craft('grade/pack/'+suffix,['AAA']*3,dict(A=here),out=higher)
            craft('grade/unpack/'+suffix,[higher],count=9,out=here)
        if base in tiers:
            t,kind=tiers[base]
            if t<7:
                craft('grade/refit/'+suffix,[here,packed(f'tier_{t+1}_kit',c)],out=packed(f't{t+1}_{kind}',c))

for t in range(1,8):
    for c in range(10):
        craft('storage/unify/'+cell('unified',t,c),
              [cell(kind,t,c) for kind in cell_names if kind!='unified']+['integration_core'],out=cell('unified',t,c))
        for kind in cell_names:
            here=cell(kind,t,c)
            if c<9:
                higher=cell(kind,t,c+1)
                craft('storage/pack/'+here,['AAA']*3,dict(A=here),out=higher)
                craft('storage/unpack/'+higher,[higher],count=9,out=here)
            if t<7:
                craft('storage/upgrade/'+here,[here,packed(f'tier_{t+1}_kit',c)],out=cell(kind,t+1,c))
