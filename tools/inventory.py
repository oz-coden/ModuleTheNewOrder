from guide import *
from tech_tree import chart,rows,folder
import re,collections
book=chart()
metals=dict(iron='鉄',copper='銅',gold='金',**{i[0]:i[1] for i in (l.split() for l in (project/'tools/metals.tsv').read_text().splitlines())})
ores=list(metals)[:9]
def name(k):
 return vanilla.get(k) or lang.get('item.mtno.'+k) or lang['block.mtno.'+k]
def items(d):return ' ＋ '.join(name(k)+(' ×'+str(n) if n!=1 else '') for k,n in d.items())
def fluids(d):return ' ＋ '.join(dict(steam='水蒸気',distilled_water='蒸留水',oxygen='酸素',hydrogen='水素')[k]+f' {n} mB' for k,n in d.items())
def stats(k):
 return re.search(r'\("'+k+r'",(\d+),(\d+)\)',(project/'core/src/main/java/com/oz_coden/mtno/Kind.java').read_text()).groups()
db={}
order={'crusher','roller','cutter','compressor','assembler','smelter','washer','centrifuge','chemical_reactor','melter','resistive_heater','distiller','electrolyzer'}
service={'electrolyzer','distiller','resistive_heater'}
def add(k,g,do,tip,rate='',stock='',fuel=False):
 gen=g=='発電'
 tier=g not in ['倉庫','設備','配線','携帯']
 key=('t1_' if tier else '')+k
 if tier and not gen:
  p,t=map(int,stats(k))
  rate=f'{p} BE/t'
  if k=='grower':rate+=' · 10〜160秒'
  elif k!='resistive_heater':rate+=f' · {t/20:g}秒'
  if k not in service:stock={'assembler':'内蔵のみ','melter':'固体出力','grower':'コア指定','smelter':'材料指定'}.get(k,'選択品')
 if fuel:stock='燃料補充'
 db[k]=dict(key=key,n=name(key).removeprefix('T1 '),i=icon(key),g=g,do=do,tip=tip,rate=rate,tier=tier,order=k in order,mod=tier and not gen,stock=stock,build=items(book[key]['inputs']) if key in book and book[key]['kind']=='workbench' else '',r=[])
def r(k,a,b,m='',ids=''):db[k]['r'].append([a,b,m,ids])
add('crusher','加工','原石から粉を2〜4個作る。金属・砂・石炭も粉砕。','原石のままなら2倍、洗浄後は3倍、遠心分離後は4倍。5倍にするなら精鉱を化学反応機へ回す。')
add('smelter','加工','かまどで焼ける原石・粉・食材・砂などを精錬し、経験値も回収。','直置きでは熱伝導管から4 HU/tを賄えると熱を優先。燃料は不要。通常のかまどレシピを参照し、金属粉・原石は対応するMTNOレシピを優先。溶鉱炉・燻製器専用、固有タグ付きの材料は対象外。経験値は手での回収や流体パイプに対応。金属粉の精錬は0 XP。')
add('roller','加工','14種の金属インゴットを1個ずつ板にする。','鉄線なら鉄板を切断機へ。対応するForgeタグの鉛インゴットなども使える。固有データ付きの品は避ける。')
add('cutter','加工','板を線か棒に加工。小麦から糸を作り、半導体も切り出す。','「ワイヤー」と「棒」を切り替える。糸・ウェハー・ダイ・超伝導線はワイヤー側。糸2本で部品バッグ用、4本で糸の成長コア用の必要数がそろう。')
add('compressor','加工','鉄・金・銅とブルーストーンをブロック化。シリコンや結晶も成形。','機械本体をC1にするには同一の未使用機9台を作業台に並べる。解凍もクラフト。専用の解凍機は未実装。')
add('assembler','加工','3×3の通常クラフト、基礎部品の増産、専用部品の量産。','初期モードは「クラフト 3×3」。並べたら「製作開始」。下2段を空にすると「部品」「筐体」へ切り替え可能。モジュールと工場管理は内蔵レシピのみ。セル・固有データ付きの材料・特殊クラフトには制限がある。')
add('grower','資源','コアに応じて農作物・鉱物・ドロップ品を電力から生産。','コアを装着して繰り返し生産。農作物・鉱物・モブ系は各36種。モジュールでは各行にコアをセット。工場管理では供給元にできる。単発注文は将来の収穫を待たない。')
add('washer','選鉱','水で9種の原石を洗う。蒸留水でウェハーやブルーストーンも洗浄。','倉庫から流体を供給。洗浄済み原石を粉砕すれば3倍、遠心分離すればさらに増産できる。')
add('centrifuge','選鉱','洗浄済み原石から精鉱を作り、別の金属粉も回収。','同じ鉱種の処理20回ごとに副産物1個。精鉱を粉砕すれば4倍、酸化・還元すれば5倍。副産物の保管先も確保する。')
add('chemical_reactor','選鉱','精鉱を酸化・還元して粉5個にする。シリコン精製や蒸気処理にも使用。','1台なら2工程の間で材料を入れ替える。自動化には酸化用と還元用の2台が便利。電解分離機の水素と酸素は原石10個分ずつまとめて作れる。')
add('melter','熱・流体','合金5種の製造、金属14種の再溶融と鋳造。固体と液体を選択。','合金と再溶融は1工程に追加で640 HUが必要。鋳造は電力だけで成形できる。内部タンクは単一種16,000 mB。鋳造で倉庫からの取得を始めるには金属を指定。液体出力はモジュールの行中央の矢印で切り替える。インバーとエレクトラムはT2以上。')
add('resistive_heater','熱・流体','余剰電力を熱に変え、熱量セルへ送る。','熱量セルまたは統合セルを接続。空きがなくなると停止する。T1の熱発電機で電力に戻すと10 BE → 8 HU → 4 BE。','', '熱を備蓄')
add('distiller','熱・流体','水と熱から蒸留水か水蒸気を作る。','蒸留水は電解・精密洗浄、水蒸気は化学反応に使う。モジュールでは左クリックで製品、右クリックで備蓄上限を切り替える。','', '流体を備蓄')
add('electrolyzer','熱・流体','蒸留水を水素と酸素に分ける。','両方が入る場合だけ動く。片方が上限に達したら使い道を確保する。気体も流体セル・統合セルを使用。備蓄上限は製品ごとに8,000／64,000／1,024,000 mB／無制限。','', '流体を備蓄')
for k,inp,p,tip,fuel in [
 ('signal','レッドストーン信号','4','レバーをオンにするだけで発電。T1粉砕機や石炭コア付き成長機1台の定格にちょうど足りる。',0),
 ('combustion','かまど燃料・溶岩','40','石炭1個で16,000 BE。燃料枠、内部の溶岩、倉庫の溶岩、倉庫の溶岩バケツの順に使用。倉庫の溶岩は溶岩バケツを見本にして補充を有効にする。タンク16,000 mB。',1),
 ('solar','空が見える昼間の日光','12','晴れ12、雨6、雷雨3 BE/t。夜は停止。隣の熱交換器で日照に応じた熱を回収でき、満充電でも回収可能。',0),
 ('wind','空が見える高所','4〜32','Y座標を8で割って切り捨て、4〜32に制限。Y=128で16 BE/t、Y=256以上で32 BE/t。夜間も発電。',0),
 ('hydro','水・水入りバケツ','16','1 mBあたり16 BE。内部タンク16,000 mB。ポンプから直接給水するか、無限水源セルを入れた倉庫から補充。',1),
 ('bio','作物・種・葉・腐った肉など','32','コンポスター対応品の多くも燃料になる。成長機の小麦やニンジンを自動搬入できる。火力と同じく実際の発電量に応じて廃熱を回収可能。',1),
 ('thermal','倉庫の熱量（HU）','64','T1は50%変換。Tierごとに5ポイント増加してT7は80%。熱交換器からの回収熱を利用できる。',1),
 ('xp','液体XP','128','1 mBあたり10 BE。内部タンク16,000 mB。精錬機から流体パイプで送れる。1 XPは100 mBで、経験値レベルとは異なる。',1)]:
 key=k+'_generator'
 add(key,'発電',inp+'で発電。',tip,p+' BE/t','',fuel)
 r(key,inp,p+' BE/t','定格上限')
for key,g,desc,tip in [
 ('basic_module','設備','発電・加工・生産の機械をT1で4台、T7で最大16台入れ、内部在庫でつなぐ。','各行で機械・レシピ・コア・カード・停止を設定。内蔵4,096 SUにセルで増設できる。行ごとに上限を設け、内部保管・通常搬出・倉庫直結などを使い分ける。工場管理では共有倉庫で中間品を扱う。生産と配分で速度・重み・優先度・外部補充を調整。単一製品の加工ラインは端末注文専用にできる。状態付き機械、モジュールの入れ子は不可。'),
 ('water_pump','設備','隣接する水源を消費せず水を供給。','水平4面のうち2面に水源を置き、水力発電機に隣接または流体パイプ接続。空バケツでも取水できる。'),
 ('heat_exchanger','設備','火力・バイオ・太陽光発電機の隣で熱を回収。','熱伝導管で熱量セルか統合セルのある倉庫へ送る。複数台を同じ発電機に付けても総量は増えない。入りきらない熱は放散する。'),
 ('controller','倉庫','倉庫の中心。入出庫・製作・工場管理をここから操作。','1ネットワーク1台。ドライブとセルを接続。閲覧と入出庫は無給電で動く。作業台アップグレード用の枠もある。'),
 ('drive','倉庫','16枠にセルを挿して容量と保存対象を決める。','装着セルを同じ圧縮段階の次Tierキットで右クリックすると中身ごと強化。空にする場合は移動先を挿し、元セルをカーソルに持って「中身を移す」。全量入るときだけ移動する。'),
 ('terminal','倉庫','同じ倉庫を別の場所から操作。製作・工場管理も使える。','コントローラーにつながるアイテムパイプまたは統合ケーブルに接続。作業台アップグレードは端末ごとに取り付ける。'),
 ('wireless_terminal','携帯','登録先の倉庫を手元から操作。ディメンション間も対応。','コントローラーに登録して使用。距離制限はないが接続先のチャンクが稼働中であること。作業台アップグレードは登録先のものを使う。'),
 ('wireless_relay','配線','離れた機械に倉庫の4種類の資源を接続。','距離・ディメンションをまたげる。強制ロードはしない。素手で右クリックして接続先を確認。両手を空にしてShift＋右クリックで解除。'),
 ('infinite_water_cell','倉庫','ドライブで普通の水を無限供給し、新しい水の入力を吸収。','既存の水は消えず、外せば元の量に戻る。タグ付きの水、蒸留水、液体XPなどには通常の容量が必要。'),
 ('storage_meter','携帯','4種の使用量と容量、無限水源の有効状態を確認。','手に持ち、コントローラー・有線端末・ドライブ・アイテムパイプ・統合ケーブルを右クリック。チャットに表示。'),
 ('workbench_upgrade','倉庫','在庫画面に取り外せる3×3作業台を追加。','在庫画面右下の枠に挿す。JEIの通常クラフト「＋」で配置し、完成品は手で取る。作業枠、手持ち、倉庫の順で調達。画面を閉じると材料を返す。'),
 ('parts_bag','携帯','スタックできる素材を27枠に収納。','右クリックで開く。固有データ付きの品、セル、バッグの入れ子は対象外。糸は小麦を切断して確保できる。'),
 ('power_cable','配線','発電機の電力を機械・倉庫へ送る。','電力セルで余剰を貯蔵し、不足時に放電できる。'),
 ('item_pipe','配線','アイテムを運び、端末やドライブも接続。','機械の入出力面を設定し、送り側の自動搬出をオンにする。隣接搬送にも面設定を使う。'),
 ('fluid_pipe','配線','水・溶岩・液体XP・溶融金属・工業用流体と気体を扱う。','倉庫と切り離した経路で精錬機から経験値発電機へ送れる。洗浄・蒸留・電解・化学反応の試薬は接続先の倉庫から供給する。'),
 ('heat_conduit','配線','熱交換器の熱を倉庫へ運び、精錬機などに供給。','熱量セルまたは統合セルを装着し、コントローラーまで経路を通す。'),
 ('unified_cable','配線','アイテム・電力・流体・熱の経路を1本にまとめる。','ケーブルのTierと独自の転送速度制限はない。専用線への分岐後は対応する資源だけ流れる。面設定と接続先容量は引き続き有効。')]:
 add(key,g,desc,tip)
for k,a,b,m in [
 ('bio_generator','小麦・サトウキビ','2,000 BE','各1個'),('bio_generator','ニンジン・ジャガイモ','2,400 BE','各1個'),('bio_generator','腐った肉','3,200 BE','1個'),('bio_generator','葉','600 BE','1個'),('bio_generator','小麦・ビートルート・カボチャ・スイカの種','400 BE','各1個'),
 ('combustion_generator','石炭','16,000 BE','1個'),('combustion_generator','溶岩 1 mB','200 BE','直接注入'),('thermal_generator','2 HU','1 BE','熱変換'),('hydro_generator','水 1 mB','16 BE','給水'),('xp_generator','液体XP 100 mB','1,000 BE','1 XP'),
 ('water_pump','水源2面','水','連続供給'),('heat_exchanger','火力・バイオの実発電 4 BE','1 HU','廃熱'),('heat_exchanger','太陽光の発電可能量 4 BE','1 HU','日照'),
 ('resistive_heater','10 BE','8 HU','毎tick'),('distiller','水 1,000 mB ＋ 640 HU','蒸留水 1,000 mB','蒸留水'),('distiller','水 1,000 mB ＋ 640 HU','水蒸気 1,000 mB','水蒸気'),('electrolyzer','蒸留水 1,000 mB','水素 1,000 mB ＋ 酸素 500 mB','同時生産'),
 ('crusher','ブルーストーンブロック','ブルーストーンダスト ×9','分解'),('compressor','ブルーストーンダスト ×9','ブルーストーンブロック','成形'),('cutter','小麦','糸','ワイヤー'),('assembler','レッドストーンダスト ×2 ＋ ラピスラズリ','ブルーストーンダスト ×3','部品'),('assembler','銅インゴット ＋ 丸石 ×4 ＋ オークの板材 ×4','基礎機械筐体','筐体'),('assembler','板材 ×8','チェスト','3×3の例'),('assembler','石炭 ＋ 棒','松明 ×4','3×3の例'),('assembler','同一機械 ×9','圧縮機械 ×1','3×3の例'),('assembler','圧縮機械 ×1','元の機械 ×9','3×3の例'),
 ('smelter','砂','ガラス','かまどの例'),('smelter','原木','木炭','かまどの例'),('smelter','生の牛肉','ステーキ','かまどの例'),('smelter','経験値付きレシピの1 XP','液体XP 100 mB','副産物'),
 ('workbench_upgrade','空バケツ ＋ 水 1,000 mB','水入りバケツ','材料補完'),('workbench_upgrade','空バケツ ＋ 溶岩 1,000 mB','溶岩入りバケツ','材料補完')]:r(k,a,b,m)
for k,d in book.items():
 kind=d['kind']
 if not d['tier'] or kind=='melter':continue
 a=items(d['inputs'])+(' ＋ '+fluids(d['fluid']) if d.get('fluid') else '')
 m={'cutter':'ワイヤー' if not k.endswith('_rod') else '棒','assembler':'部品'}.get(kind,'')
 if d['tier']>1:m+=f" T{d['tier']}以上"
 if d.get('bench'):m+=f" ／ 手動{d['bench']}個"
 r(kind,a,name(k)+(' ×'+str(d['n']) if d['n']>1 else ''),m,k+' '+' '.join(d['inputs']))
for metal,trace in zip(ores,'nickel gold silver iron silver lead iron copper tin'.split()):
 raw=metals[metal]+'の原石'
 washed,con,ox,dust=[name(x) for x in ['washed_'+metal,'concentrate_'+metal,'oxide_'+metal,metal+'_dust']]
 if metal in ores[:3]:
  r('compressor',name(metal+'_ingot')+' ×9',metals[metal]+'ブロック','成形')
  r('smelter',raw,name(metal+'_ingot'),'かまどの例')
 for a,n in [(raw,2),(washed,3),(con,4)]:r('crusher',a,dust+f' ×{n}',f'{n}倍',metal)
 r('washer',raw+' ＋ 水 250 mB',washed,'洗浄',metal)
 r('centrifuge',washed,con+' ＋ 20回ごとに'+name(trace+'_dust')+' ×1','分離',metal)
 r('chemical_reactor',con+' ＋ 酸素 50 mB',ox,'酸化',metal)
 r('chemical_reactor',ox+' ＋ 水素 100 mB',dust+' ×5','還元',metal)
for f in sorted(folder.glob('*.json')):
 d=json.loads(f.read_text())
 if d['type']!='minecraft:smelting':continue
 i=d['ingredient']['item'].split(':')[1];o=d['result'].split(':')[1]
 r('smelter',name(i),name(o),f"同梱 ／ {d['experience']:g} XP",i+' '+o)
for metal,v in metals.items():
 bar=name(metal+'_ingot')
 def out(n,fluid=True):
  return ' ／ '.join(name(metal+'_'+s)+' ×'+str(n*c) for s,c in [('ingot',1),('plate',1),('rod',2),('wire',4)])+(f' ／ 溶融{v} {144*n} mB' if fluid else '')
 t=' T2以上' if metal in ('invar','electrum') else ''
 if metal not in ores:
  recipe=book[metal+'_ingot']
  r('melter',items(recipe['inputs'])+' ＋ 640 HU',out(recipe['n']),'合金'+t,metal)
 r('melter',f'（{bar} または {name(metal+"_dust")}）＋ 640 HU',out(1),'再溶融'+t,metal)
 r('melter',f'溶融{v} 144 mB',out(1,False),'鋳造'+t,metal)
for f,k,n,t,c in growth:
 r('grower',name(k+'_core'),n,dict(crop='農作物',mineral='鉱物',mob='モブ')[f]+f' · {int(t)//20}秒 · {int(t)*4:,} BE',k+'_core')
print([(i,len(v['r'])) for i,v in db.items()])
for k,desc in [('item','アイテム1,024個'),('power','電力32,768 BE'),('fluid','水・溶岩・液体XP・溶融金属・気体など計1,024,000 mB'),('heat','熱量32,768 HU'),('unified','4種の資源で4,096 SUを共有')]:
 key='t1_'+k+'_cell'
 add(key,'倉庫',desc+'。','1 SUあたりアイテム1個・32 BE・1,000 mB・32 HUのいずれか。Tierごとに容量2倍、圧縮ごとに9倍。セルの作業台での統合・強化・圧縮・解凍には空セルを使う。')
 db[key]['n']=db[key]['n'].removeprefix('T1 ')
 db[key]['rate']='4,096 SU' if k=='unified' else '1,024 SU'
assert set(re.findall(r'\("([a-z_]+)",\d+,\d+\)',(project/'core/src/main/java/com/oz_coden/mtno/Kind.java').read_text()))=={k for k,d in db.items() if d['tier']}|{'basic_module'}
assert len(growth)==len(set(u[1] for u in growth))==108
assert all(any(k in s[3].split() and ja in s[1] for s in db[station]['r']) for k,ja,_,_,_,station,*_ in rows)
for i,v in db.items():
 v['goal']=v['mod'] and i not in service
 if v['tier']:assert v['build']
 if v['g']=='発電':
  v['mod']=True
  v['tip']+=' モジュール内では本体位置の環境条件と共有在庫を使用。液体・熱は外部倉庫から取得し、容器の戻る燃料や熱交換器への放熱には非対応。'
 if v['key']=='basic_module':
  v['rate']='4～16行 · 4,096 SU'
  v['order']=True
  v['stock']='全行補充'
 if v['key']=='drive':v['rate']='16枠'
html=(project/'tools/inventory.html').read_text().replace('@@DATA@@',json.dumps(list(db.values()),ensure_ascii=False)).replace('@@logo@@',icon('t1_assembler',True))
(project/'docs/MTNO-alpha.30-Machines.html').write_text(html)
