"""Build the offline survival route and check the upgrade budget against live recipes."""
import json
from collections import Counter
from pathlib import Path
from html import escape
import tech_tree
from guide import icon, lang, technology, project

book=tech_tree.chart()
# Only one physical machine per type. Carry its grade forward and never compress.
targets={}
for t in range(2,8):
    seen=set()
    def visit(key):
        if key not in book or key in seen:return
        seen.add(key)
        r=book[key]
        if r['tier']:targets[r['kind']]=max(targets.get(r['kind'],1),r['tier'])
        for arg in r['inputs']:visit(arg)
    visit(f'tier_{t}_kit')
    assert max(targets.values())<t
targets['assembler']=7
kits=Counter(t for level in targets.values() for t in range(2,level+1))
assert list(sorted(kits.items()))==list(enumerate([6,5,4,3,1,1],2))
# The route upgrades machines in waves, with no inventory of higher-tier kits.
levels=Counter()
bought=Counter()
for wave in (
    [(2,'assembler compressor melter')],
    [(2,'chemical_reactor washer cutter')],
    [(3,'assembler chemical_reactor washer')],
    [(3,'cutter'),(4,'assembler cutter')],
    [(3,'compressor'),(4,'chemical_reactor compressor'),(5,'assembler chemical_reactor compressor')],
    [(6,'assembler')], [(7,'assembler')]):
    for tier,machines in wave:
        def feasible(k):
            if k not in book:return
            r=book[k]
            assert r['tier']<=max(1,levels[r['kind']]),(tier,k)
            for ingredient in r['inputs']:feasible(ingredient)
        feasible(f'tier_{tier}_kit')
        for machine in machines.split():
            assert max(levels[machine],1)==tier-1
            levels[machine]=tier
            bought[tier]+=1
assert bought==kits and all(levels[k]==v for k,v in targets.items() if v>1)
def title(k):return lang.get('item.mtno.'+k) or lang['block.mtno.'+k]
def link(key,n=1):
    assert key in book,key
    return f'<button class="part" data-key="{key}" data-n="{n}">{icon(key)}{escape(title(key))}'+(f' ×{n}' if n>1 else '')+'</button>'
def chips(keys):return ''.join(link(k) for k in keys.split())
def step(name,desc,keys):return dict(name=name,desc=desc,items=chips(keys))
stages=[]
def stage(t,heading,goal,art,steps,side,keys):
    stages.append(dict(t=t,heading=heading,goal=goal,art=icon(art),steps=steps,side=side,links=chips(keys)))
stage('T1','鉄を2倍にする','原石1個を鉄インゴット2個に変える。','t1_crusher',[
 step('最初の2台分を集める','丸石16個、板材8枚、銅インゴット6個、ブルーストーンダスト1個、火打石1個、レバー2本。ダストはレッドストーン2個とラピスラズリ1個で3個作れる。','bluestone_dust basic_casing basic_gear basic_circuit'),
 step('信号発電機と粉砕機を隣に置く','レバー1本はクラフト、もう1本は発電機の外側に設置してオン。4 BE/tで鉄の原石1個を粉砕すると、定格2秒で鉄粉2個が出る。','t1_signal_generator t1_crusher'),
 step('鉄粉を焼く','最初はかまどでもいい。精錬機を置いたら粉砕機と交互に動かすか、発電機をもう1台追加する。2台同時に4 BE/tを分けると速度は半分。','t1_smelter')],
 '切断機のワイヤーモードで小麦2個を糸2本に。部品バッグはチェストの上下に糸、左右に板材。手動で試す間は自動搬出をオフのままにする。粉砕機だけ搬出をオンにすれば、精錬後の鉄が勝手に鉄線まで進まない。','parts_bag')
stage('T1','部品を量産する','鉄板・銅線・棒を揃え、電子基板を量産する。','circuit_board',[
 step('圧延機と切断機を置く','他Modの鉛も材質別Forgeタグがあれば圧延できる。インゴット1個を板1枚に。切断機では板1枚から線4本または棒2本。切り替えは加工を始める前に行う。','t1_roller t1_cutter copper_wire iron_rod'),
 step('組立機を「部品」にする','左下で「クラフト 3×3」から切り替える。基礎回路は4個から6個、基礎歯車は2個から4個に増える。筐体を作る場合は「筐体」とオークの板材を使う。','t1_assembler basic_gear basic_circuit'),
 step('銅板と銅線から電子基板を作る','銅板1枚・銅線2本・ガラス1個。金線で演算回路、錫板で記憶素子へ進む。金・錫・銀・亜鉛・ニッケル・鉛・アルミニウムの原料も見つけたら確保。','circuit_board logic_circuit memory_element')],
 '採掘を減らすなら成長機へ。中央に成長基材、上下左右に同じ資源を置く。鉄の原石4個で作ったコアは消耗せず、T1で20秒ごとに原石1個。','t1_grower growth_base')
stage('T1','倉庫を工場の中心にする','端末で鉄を出し入れし、熱量を貯める。','controller',[
 step('倉庫を開通させる','コントローラーはネットワークに1台。ドライブにアイテムセルを挿して本体から入出庫。作業場に有線端末を追加できる。作業台アップグレードは右下で着脱。JEIの＋は「在庫」で材料を配置、「製作」で隣接する組立機に発注。基礎回路は在庫で4個、発注で6個。粉砕・圧延・切断・圧縮も「製作」から各機械に個別発注できる。対象機械の倉庫連携でモードをShift＋左クリックすると端末注文専用。注文失敗時は品か右下の[?]で不足を確認。','controller drive terminal t1_item_cell workbench_upgrade'),
 step('熱・電力・流体を保存する','専用セルをドライブに追加。水力発電機の注文には空バケツと水1,000 mBも使える。空の同格4種と統合コアで統合セルにもできる。別のセルをドライブに挿し、移動元をカーソルに持って「中身を移す」。Tier強化はキットでセルを右クリック。','t1_heat_cell t1_power_cell t1_fluid_cell t1_unified_cell'),
 step('熱抵抗器に給電する','コントローラーから統合ケーブルを延ばし、発電機・熱抵抗器・溶融炉をそれぞれ線に接続。T1熱抵抗器は定格10 BE/tで8 HU/t。熱量を640 HU以上貯める。','integration_core unified_cable t1_resistive_heater')],
 '拠点の常用電源は火力がおすすめ。T1で40 BE/t。石炭コア付き成長機から自動搬出し、電力セルを挿して最初だけ信号発電で起動する。','t1_combustion_generator t1_grower')
stage('T2','青銅で最初の強化','組立機・圧縮機・溶融炉をT2にする。','bronze_ingot',[
 step('青銅を4個作る','溶融炉の「合金」「インゴット」を選ぶ。銅インゴット3個＋錫インゴット1個で青銅4個。T1の1工程は160 BEと640 HU。','t1_melter bronze_ingot'),
 step('T2キットをまず3個作る','1個につき青銅1個・鉄インゴット2個・基礎回路2個・銅線2本・鉄板2枚。設置した機械にキットを持って右クリック。組立機、圧縮機、溶融炉を順に強化。','tier_2_kit t1_compressor'),
 step('合金を作り分ける','鋼鉄と真鍮はT1から。T2溶融炉でインバーとエレクトラムを作れる。先ほどの青銅の残りは変速機用の板に回せる。','steel_ingot brass_ingot invar_ingot electrum_ingot')],
 'C0のままで進むのが楽。機械の圧縮は同じ品9台を作業台に並べる。C1の強化には通常キット9個分が必要。圧縮しても必要Tierは下がらない。','')
stage('T2','水と気体を流す','工業シリコン2個をウェハー16枚に変える。','wafer',[
 step('水と熱を供給する','ポンプの横2面に水源を置き、蒸留機と同じ流体ラインで倉庫へつなぐ。熱量セルにも接続する。水1,000 mBと640 HUで蒸留水1,000 mB。','water_pump fluid_pipe t1_distiller'),
 step('水素と酸素を同時に作る','電解分離機に蒸留水1,000 mBを供給。水素1,000 mBと酸素500 mBの両方に空きを作る。初期上限は各8,000 mB。片方が満杯になると両方止まる。','t1_electrolyzer t1_fluid_cell'),
 step('残りの3台をT2に上げる','化学反応機・洗浄機・切断機にT2キットを各1個。砂を粉砕し、シリカ粉末2個と石炭粉1個で混合粉2個。T2圧縮機で工業シリコン1個にする。これを2回。','t1_chemical_reactor t1_washer silica silicon_mix silicon'),
 step('酸化・還元・結晶化・切断を通す','工業シリコン2個に酸素計200 mB、次に水素計400 mBを使う。高純度シリコン2個を圧縮し、単結晶1個を切断するとウェハー16枚。','oxidized_silicon pure_silicon silicon_boule wafer')],
 '先に無線化してもOK。共鳴結晶とエレクトラムからエンダー合金を作る。無線端末でコントローラー、次に中継器をShift＋右クリック。接続先のチャンクは読み込みが必要。無限水源セルもこの段階で作れる。','resonant_crystal antenna wireless_terminal wireless_relay infinite_water_cell')
stage('T3','半導体と仮想化','プロセッサと高純度ブルーストーンを合流させる。','virtual_core',[
 step('T3キットをまず3個作る','共鳴粉末をT2で組み立て、2個ずつ圧縮して共鳴結晶を作る。鋼鉄・真鍮・変速機などと組み合わせてキットを作り、組立機・化学反応機・洗浄機をT3へ。','resonant_dust resonant_crystal gearbox tier_3_kit'),
 step('ウェハー4枚をプロセッサとメモリに振り分ける','洗浄に蒸留水計500 mB。洗浄済み4枚にフォトマスク1個と金線1本を合わせ、回路形成済み4枚を切断するとダイ16個。全部をプロセッサにせずメモリチップ用に残す。','clean_wafer photomask patterned_wafer die processor memory_chip'),
 step('水蒸気に切り替えて合金を作る','蒸留機の製品を水蒸気にする。ダスト1個を水蒸気250 mBで処理し、蒸留水125 mBで洗浄。高純度品2個を鋼鉄・銀と組み立てる。蒸留水の補充も忘れずに。','steam_treated_dust pure_bluestone blue_alloy'),
 step('仮想化コアを作る','T3組立機で演算筐体・演算ユニット・ブルーストーン合金を合わせる。コアは2個出るので、1個は空間制御コア用に取っておく。','data_bus compute_unit server_frame virtual_core')],
 '工場管理の練習なら、基礎モジュールAに鉄原石の成長機、粉砕機、精錬機、圧延機。Bに切断機。両方を同じ倉庫の「工場管理」に参加させ、鉄線32本を目標にする。8本取り出して補充されれば成功。','basic_module iron_wire')
stage('T4','空間制御に進む','組立機と切断機で空間・量子系の共通部品を作る。','spatial_core',[
 step('組立機と切断機をT4へ','切断機はT2なので追加のT3キット1個を先に使う。T4キットはまず2個。仮想化コアを使い切ったら同じレシピで補充する。','tier_3_kit tier_4_kit'),
 step('位相コイルから空間制御コアへ','エンダー合金とエレクトラム線、高純度ブルーストーンで位相コイルを作る。場発生器・仮想化コア・エンダー合金を合わせ、空間制御コア2個を得る。','phase_coil field_emitter spatial_core'),
 step('超伝導線を先に備蓄する','超伝導合金1個から線4本。遮蔽板と冷却ユニットを加えて磁石を作る。線はT6・T7キット本体でも使うので全部磁石にはしない。','superconductor super_wire shielding magnet')],
 '圧縮より先に量産したいのはウェハー、金線、エレクトラム線。工場管理の目標は小さく始め、上流の在庫と流体の空きを見ながら増やす。','wafer gold_wire electrum_wire')
stage('T5','量子部品を揃える','量子コアを作り、耐火合金を確保する。','quantum_core',[
 step('組立機・化学反応機・圧縮機をT5へ','化学反応機はT3から、圧縮機はT2から。追加でT3キット1個・T4キット2個を使い、3台すべてにT5キットを使う。','tier_3_kit tier_4_kit tier_5_kit'),
 step('量子ドットを作る','T5化学反応機へ共鳴結晶1個と水蒸気500 mB。出力4個で量子プロセッサ2個分。量子プロセッサと超伝導磁石、空間制御コアで量子コアを作る。','quantum_dot quantum_chip quantum_core'),
 step('石炭粉を固めて耐火合金にする','T5圧縮機で石炭粉8個を高密度炭素1個に。インバー2個・金インゴット1個と組み立てて耐火合金4個。','dense_carbon refractory_alloy')],
 '探索で短縮する場合はネザースター1個と高純度ブルーストーン2個で量子ドット32個。通常の工業ルートならネザースターは不要。','')
stage('T6','特異点コアを組む','T6組立機で最終部品を作る。','singularity_core',[
 step('組立機だけをT6へ','T6キット1個を使用。これで全77種類の中間部品が製造範囲に入る。量子ドットは2種類の合金にも使う。','tier_6_kit quantum_dot'),
 step('量子合金とネザライト合金を作り分ける','量子合金は量子ドット・超伝導合金・エンダー合金。ネザライト合金は耐火合金・ブルーストーン合金・量子ドット。どちらもT6組立機の「部品」で作る。','quantum_alloy netherite_alloy'),
 step('封じ込めリングと特異点コアを作る','リングはT7キットの左右下にも2個必要。量子コアもキット用に2個残す。特異点コア1工程には量子コア1個・リング1個・ネザライト合金2個が必要。','containment_ring singularity_core')],
 '最終合金を溶融炉に入れても加工できない。量子合金とネザライト合金は組立機専用の複合材。','')
stage('T7','最初のT7を動かす','T7組立機で部品を1工程作り、工場を完成させる。','t7_assembler',[
 step('T7キットを作る','上段は量子合金・量子コア・ネザライト合金。中段は超伝導線・特異点コア・超伝導線。下段は封じ込めリング・量子コア・封じ込めリング。','tier_7_kit'),
 step('T6組立機にキットを使って試運転する','「部品」で基礎回路を作る。無圧縮・カードなしの定格は64倍速、消費電力倍率32倍。1工程が短いと材料投入と搬出のほうが先に詰まる。','basic_circuit t1_power_cell')],
 'この先は自由。鉄の原石1個から鉄粉5個を得るラインや、4台の成長機からの並列入庫に挑戦。C9は同格のC0機械387,420,489台分で、T7到達には不要。','t1_washer t1_centrifuge t1_chemical_reactor')
matrix=''.join(f'<span>{icon("t"+str(t)+"_"+k)}{title("t1_"+k).replace("T1 ","")} <b>T{t}</b></span>' for k,t in sorted(targets.items(),key=lambda kv:-kv[1]) if t>1)
budget=''.join(link(f'tier_{t}_kit',v) for t,v in sorted(kits.items()))
template=(project/'tools/roadmap.html').read_text(encoding='utf8')
tree=technology().split('<h3>初めての工場')[0].replace("show('tier_4_kit');","show('t1_signal_generator');")
html=template.replace('__STAGES__',json.dumps(stages,ensure_ascii=False)).replace('__MATRIX__',matrix).replace('__BUDGET__',budget).replace('__TREE__',tree).replace('__BLUE__',icon('bluestone_dust'))
(project/'docs/MTNO-Roadmap.html').write_text(html,encoding='utf8')
print(len(stages),'stages,',sum(len(s['steps']) for s in stages),'tasks,',len(book),'recipes, kits:',kits)
