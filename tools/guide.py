"""Render a standalone field guide from the game assets."""
from pathlib import Path
from base64 import b64encode
import json
project=Path(__file__).resolve().parents[1]
assets=project/'src/main/resources/assets/mtno'
lang=json.loads((assets/'lang/ja_jp.json').read_text(encoding='utf8'))
growth=[line.split('\t') for line in (project/'tools/growth.tsv').read_text().splitlines()]
ores=[r.split() for r in (project/'tools/metals.tsv').read_text().splitlines() if len(r.split())>4]
for row in ores:growth.append(['mineral','raw_'+row[0],row[1]+'の原石',row[8],row[2]])
def machine_id(k):
    return 't1_'+k if k in ('signal_generator','crusher','smelter','roller','cutter','compressor','assembler','grower') else k
def icon(k,on=False):
    k=machine_id(k)
    sub='block' if 'block.mtno.'+k in lang else 'item'
    path=assets/'textures'/sub/(k+('_on' if on else '')+'.png')
    return '<img alt="" src="data:image/png;base64,'+b64encode(path.read_bytes()).decode()+'">'
machines=['signal_generator','crusher','smelter','roller','cutter','compressor','assembler','grower']
def label(k):return lang['block.mtno.'+machine_id(k)]
vanilla=dict(cauldron='大釜',lightning_rod='避雷針',glass_bottle='ガラス瓶',brick='レンガ',iron_bars='鉄格子',water_bucket='水入りバケツ',bucket='バケツ',feather='羽根',experience_bottle='エンチャントの瓶',composter='コンポスター',blast_furnace='溶鉱炉',daylight_detector='日照センサー',flower_pot='植木鉢',wheat_seeds='小麦の種',bone_meal='骨粉',dirt='土',lever='レバー',flint='火打石',furnace='かまど',iron_ingot='鉄インゴット',shears='ハサミ',piston='ピストン',crafting_table='作業台',diamond='ダイヤモンド',ender_pearl='エンダーパール',nether_star='ネザースター',netherite_ingot='ネザライトインゴット',gold_ingot='金インゴット',glass_pane='板ガラス',glass='ガラス',redstone='レッドストーンダスト',sugar='砂糖',chest='チェスト',coal='石炭',copper_ingot='銅インゴット',cobblestone='丸石',planks='板材',lapis_lazuli='ラピスラズリ')
vanilla.update(string='糸',sand='砂',gold_ingot='金インゴット',iron_ingot='鉄インゴット',workbench='作業台')
def technology():
    import tech_tree
    book=tech_tree.chart()
    names=dict(vanilla)
    pics={}
    for key in sorted(set(book)|{i for r in book.values() for i in r['inputs']}):
        if key in vanilla:continue
        names[key]=lang.get('item.mtno.'+key) or lang['block.mtno.'+key]
        pics[key]=icon(key)
    for r in book.values():
        if r['tier']:names[r['kind']]=lang['block.mtno.t1_'+r['kind']].replace('T1 ','')
    names.update(steam='水蒸気',hydrogen='水素',oxygen='酸素',distilled_water='蒸留水')
    groups=dict(mechanics='機械部品',thermal='熱工業',power='電力',electronics='電子部品',chemical='化学',silicon='半導体',virtual='仮想化',spatial='空間制御',quantum='量子',singularity='特異点',base='設備・素材・キット')
    return (project/'tools/technology.html').read_text(encoding='utf8').replace('__TREE_DATA__',json.dumps(dict(book=book,names=names,pics=pics,groups=groups),ensure_ascii=False))
def recipe_book():
    def name(k):
        return vanilla.get(k) or lang.get('item.mtno.'+k) or lang['block.mtno.'+k]
    def part(d):
        from tech_tree import ingredient_key
        return ingredient_key(d)
    def pics(k):
        if not k:return '<div></div>'
        pic=icon(k) if k not in vanilla else ''
        return f'<div>{pic}<span>{name(k)}</span></div>'
    directory=project/'src/main/resources/data/mtno/recipes'
    rows=[]
    for p in sorted(directory.glob('*.json')):
        data=json.loads(p.read_text())
        if not data['type'].startswith('minecraft:crafting_'):continue
        output=data['result']['item'].split(':')[1]
        if 'pattern' in data:
            cells=[part(data['key'][v]) if v!=' ' else None for v in ''.join(data['pattern']).center(9)]
            info='配置指定'
        else:
            cells=[part(i) for i in data['ingredients']]
            cells=[None]*((9-len(cells))//2)+cells+[None]*((10-len(cells))//2)
            info='配置自由'
        names=' '.join(k for k in cells if k)
        grid=''.join(pics(k) for k in cells)
        title=name(output)
        order=0 if 'kit' in output or 'upgrade' in output else 1 if output.startswith('basic') else 2
        result=f'<div class="entry" data-id="{output} {names}"><b>{icon(output)} {title} ×{data["result"]["count"]}</b><div class="rgrid">{grid}</div><small>{info}　·　mtno:{output}</small></div>'
        rows.append((order,output,result))
    return ''.join(row[2] for row in sorted(rows))
def tier_strip():
    return ''.join('<div>'+icon('t'+str(i)+'_crusher')+'<b>T'+str(i)+'</b><small>'+s+'</small></div>' for i,s in enumerate(['基礎','改良','高度','精鋭','究極','量子','特異点'],1))
def compressed_rows():
    bases=[f't{t}_{k}' for k in machines+['combustion_generator','solar_generator','hydro_generator','wind_generator','thermal_generator','bio_generator','xp_generator','melter','resistive_heater','washer','centrifuge','electrolyzer','chemical_reactor','distiller'] for t in range(1,8)]+[f'tier_{t}_kit' for t in range(2,8)]
    rows=[]
    for k in bases:
        title=lang.get('item.mtno.'+k) or lang['block.mtno.'+k]
        keys=[(k[:3]+f'c{n}_'+k[3:] if k[0]=='t' and k[1].isdigit() else f'c{n}_'+k) for n in range(1,10)]
        rows.append([title,[[key,icon(key)] for key in keys]])
    return json.dumps(rows,ensure_ascii=False)
def cell_rows():
    rows=[]
    for t in range(1,8):
        for c in range(10):
            prefix=f't{t}_'+(f'c{c}_' if c else '')
            keys=[prefix+kind+'_cell' for kind in ('item','power','fluid','heat','unified')]
            rows.append([[k,icon(k)] for k in keys])
    return json.dumps(rows,ensure_ascii=False)
sheet='''<!DOCTYPE html>
<html lang="ja"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>MTNO · 技術ツリーと半導体工場</title>
<style>
*{box-sizing:border-box}body{margin:0;background:#0d171f;color:#ecf3f7;font:15px/1.75 system-ui,"Yu Gothic",sans-serif}
main{max-width:960px;padding:0 24px 46px;margin:auto}header{display:flex;align-items:center;gap:15px;padding:24px 0;border-bottom:1px solid #344653}
header b{font-size:19px;letter-spacing:.6px}header small{margin-left:auto;text-align:right}img{image-rendering:pixelated;display:inline-block;width:48px;height:48px;vertical-align:middle}
small,.sub{color:#a6bdca}p{margin:8px 0;color:#c4d6e1}h1,h2,h3{line-height:1.4;margin:0 0 10px;letter-spacing:.02em}h1{font-size:clamp(27px,4vw,42px)}
h2{font-size:21px;margin-top:32px}h2 span,.eyebrow{color:#6de2d1;font:600 13px monospace;letter-spacing:2px;margin-right:10px}
.eyebrow{margin:30px 0 10px}code{font:14px/1.6 ui-monospace,monospace;background:#122a35;color:#84f1e3;border-radius:5px;display:inline-block;padding:3px 8px;overflow-wrap:anywhere;max-width:100%}
.line{display:grid;grid-template-columns:repeat(5,1fr);border:1px solid #34505c;border-radius:12px;margin:18px 0 12px;padding:20px 10px 12px;background:linear-gradient(125deg,#203846,#152633)}
.step{display:grid;place-items:center;gap:5px;position:relative}.step img{width:clamp(35px,8vw,72px);height:auto}.step:nth-child(-n+4):after{content:"›";font:27px monospace;color:#638494;position:absolute;right:-5px;top:20%}
.step b{font-size:clamp(11px,2vw,16px)}.step small{font:12px monospace}
.result{display:flex;align-items:center;justify-content:center;gap:12px;grid-column:1/-1;border-top:1px solid #3d5562;margin:16px 5px 0;padding-top:12px;font-weight:600;color:#b0fae9}
.result img{width:26px;height:26px}.result em{font-style:normal;color:#a7c0d0;font-size:13px;font-weight:400}
.note{border-left:3px solid #eeb663;padding:7px 15px;color:#e5d6bb;background:#272a2b;margin:12px 0}
.parts,.pair{display:grid;grid-template-columns:repeat(3,1fr);gap:10px;margin-top:12px}
.card,article{background:#162633;padding:14px;border:1px solid #2c424f;border-radius:10px;text-align:center}.card img{width:32px;height:32px;margin-right:6px}
.grid{display:grid;grid-template-columns:repeat(3,1fr);gap:3px;max-width:205px;margin:14px auto 4px}
.grid div{display:flex;align-items:center;justify-content:center;aspect-ratio:1.26;background:#223c4b;border-radius:3px;font-weight:600;font-size:14px;color:#e3f4f9}
.grid .empty{background:#10202b}.grid .core{background:#864e35}.grid .blue{background:#1a5089}.grid .plank{background:#705431}.grid .special{color:#ffe099;border:1px solid #ba9858}
.grid img{margin:0;width:30px;height:30px}.pair{grid-template-columns:1fr 2.25fr;align-items:center}
article{padding:17px;min-height:230px}article p{font-size:13px}
table{border-collapse:collapse;width:100%;font-size:14px}td,th{text-align:left;border-bottom:1px solid #2c424f;padding:7px 8px;font-weight:400}th{color:#98b6c7;font-size:12px}
td img{width:26px;height:26px;margin-right:9px}td:first-child{font-weight:600;white-space:nowrap}footer{border-top:1px solid #344653;margin-top:30px;padding-top:12px;font-size:12px;color:#94adbd}
@media(max-width:680px){main{padding:0 13px 28px}body{font-size:14px}header{gap:7px;padding:16px 0}header b{font-size:14px}header img{width:32px;height:32px}header small{font-size:10px}.line{padding:14px 3px 10px}
.step small{font-size:10px}.step:nth-child(-n+4):after{font-size:17px;right:-2px}.result{gap:6px;font-size:13px;flex-wrap:wrap}.result em{font-size:11px}
.parts,.pair{grid-template-columns:1fr}.card,article{display:flex;align-items:center;justify-content:space-around;gap:10px;min-height:0;font-size:14px;padding:10px}
.card img{width:22px;height:22px}.grid{width:47%;margin:0;max-width:165px}
.grid div{font-size:12px}.grid img{width:22px;height:22px}td,th{font-size:12px;padding:8px 3px}td img{width:18px;height:18px;margin-right:4px}
article p{max-width:130px;text-align:left}h2{font-size:18px}}
.routing{display:grid;grid-template-columns:250px 1fr;align-items:center;gap:26px;margin:24px 0}.demo{padding:12px;border:1px solid #526f80;background:#152534;text-align:center}.demo>b{display:block;background:#24465e;margin:-12px -12px 10px;padding:5px}
.demo button{font:inherit;cursor:pointer;display:block;background:#334658;color:#effaff;border:0;width:100%;padding:4px 0}
.demo button:hover,.demo button:focus-visible{filter:brightness(1.35);outline:1px solid white}.demo #auto[aria-pressed=true]{background:#186557;color:#9af2dd}
#faces{display:grid;grid-template-columns:repeat(3,1fr);gap:6px;margin:10px 0}#faces button{border-top:2px solid var(--accent);line-height:1.45;font-size:14px}#faces strong{color:var(--accent);display:block}#faces button:first-child{grid-area:1/2}#faces button:nth-child(2){grid-area:2/1}#faces button:nth-child(3){grid-area:2/2}#faces button:nth-child(4){grid-area:2/3}#faces button:nth-child(5){grid-area:3/2}#faces button:last-child{grid-area:3/1}
#faces .p0{--accent:#acbac6;background:#253443}#faces .p1{--accent:#75caff;background:#153f5b}#faces .p2{--accent:#ffbc6a;background:#553d27}#faces .p3{--accent:#9ef1c2;background:#194c44}
#detail{background:#12313b;color:#a5f1dd;padding:8px 12px;border-radius:5px}
.ores{display:flex;gap:16px;flex-wrap:wrap;margin:14px 0}.ores img{max-width:10%;height:auto}
@media(max-width:680px){.routing{grid-template-columns:1fr;gap:16px}.demo{width:255px;justify-self:center}.ores{gap:10px}}
nav{display:flex;gap:8px;flex-wrap:wrap;margin:18px 0}nav a{color:#9ef4e4;text-decoration:none;border:1px solid #3d696e;padding:4px 11px;border-radius:6px;background:#122935}
nav a:hover{background:#204450}li{padding:4px 0;color:#d1e1eb}ol,ul{padding-left:1.4em}li::marker{color:#71e4d3;font-weight:600}
.calculator{display:grid;grid-template-columns:1.5fr 1fr;gap:24px;align-items:center;background:#152a38;border:1px solid #345562;border-radius:12px;padding:19px;margin:18px 0}
.calculator select{height:36px;line-height:20px;font-family:inherit;appearance:none;padding-right:8px;font-size:14px;max-width:100%;color:#e3f7ff;background:#253f50;border:1px solid #597780;border-radius:6px;padding:5px}
.quantity{display:flex;gap:12px;align-items:center;margin-top:9px}.quantity input{flex:1;accent-color:#70e4c1}.quantity strong{width:54px;text-align:right}
.readout{background:#0c1d27;padding:14px 18px;display:grid;gap:6px;border-radius:8px}.readout strong{font:600 30px monospace;color:#b1ec77}.readout b{font-size:14px}
.bar{height:5px;background:#274354}.bar i{display:block;height:5px;background:#b1ec77}.step small{font-family:inherit}
@media(max-width:680px){.calculator{grid-template-columns:1fr;padding:12px;gap:12px}.step small{font-size:9px}td:first-child{white-space:normal}td{overflow-wrap:anywhere}table{table-layout:fixed}nav a{font-size:12px;padding:3px 6px}.step b{font-size:10px}.step:nth-child(-n+4):after{right:-3px}}
.rintro,.rackdemo{border:1px solid #365365;border-radius:12px;background:#172a38;padding:14px;margin:16px 0}.rintro{display:flex;align-items:center;gap:20px}.rintro img{width:70px;height:70px}.rintro p{margin:2px 0}.rackdemo>div{display:grid;align-items:center;grid-template-columns:40px 1.1fr 1.2fr 36px 1.3fr;padding:9px 0;gap:8px;border-bottom:1px solid #304755}.rackdemo>div:last-child{border:none}.rackdemo img{width:32px;height:32px;margin-right:12px}.rackdemo span{color:#71dcc9;font:600 15px monospace}.rackdemo div div:last-child{color:#b1f4d9}
@media(max-width:620px){.rackdemo{padding:6px;font-size:11px}.rackdemo>div{grid-template-columns:1fr 1fr 12px 1fr;gap:3px}.rackdemo>div span:first-child,.rackdemo div div img{display:none}.rackdemo b img{width:19px;height:19px;margin-right:3px}.rintro{gap:10px;padding:10px}.rintro img{width:42px;height:42px}.quantity input{min-width:35px;width:100px}.quantity strong{width:38px}}
.choice{display:flex;gap:14px;flex-wrap:wrap}.choice label{cursor:pointer;font-size:14px}.choice input{accent-color:#76efc6;vertical-align:middle;margin-right:6px}.oreintro{display:flex;align-items:center;flex-wrap:wrap;gap:12px 20px;padding:16px 0;border-bottom:1px solid #344653}.oreintro p{flex:1 1 300px;margin:0}.oreintro figure{margin:0;text-align:center;font-size:12px;color:#a6bdca}.oreintro figure img{width:64px;height:64px;margin:0 3px 6px;background:#818181}.oreintro img+img{background:#404148;margin-left:6px}.oreintro b{color:#6de2d1}.boot,.p4how,.lab,.cardrow{display:flex;align-items:center;gap:22px;padding:20px;border:1px solid #344d5e;background:#132736;border-radius:12px;margin:16px 0}.bootart{display:flex;gap:6px}.boot b,.p4how b,.lab b{color:#8de9d3}.bench{display:grid;grid-template-columns:repeat(3,42px);gap:3px}.bench span{display:grid;place-items:center;background:#704d30;aspect-ratio:1;border:1px solid #a87a49;font-size:13px}.bench span:empty{background:#09151c;border-color:#324c5c}.sliders,.labresult{flex:1;min-width:0;width:100%}.sliders label{display:flex;gap:9px;align-items:center;margin-top:9px}.sliders input{accent-color:#64e6cd;min-width:0}.sliders input[type=range]{flex:1}.sliders output{min-width:45px;text-align:right;color:#9af3d1;font-weight:bold}.labresult{padding:15px;background:#0b1924;border-radius:10px}.labresult strong{display:block;font-size:clamp(19px,3vw,28px);color:#b6f37f}.labresult p{font-size:14px}.kitstrip{display:grid;gap:6px;grid-template-columns:repeat(auto-fit,minmax(122px,1fr))}.kitstrip>div{display:grid;justify-items:center;background:#1a3244;padding:12px 0;border-radius:6px}.kitstrip b{font-size:14px;margin-top:4px}.kitstrip small{font-size:12px}.cardrow{margin:8px 0;gap:14px;padding:14px}.cardrow p{margin:3px 0;font-size:14px}
@media(max-width:680px){.boot,.p4how,.lab{flex-direction:column;gap:12px;padding:14px}.sliders label{font-size:14px}.labresult{padding:12px}.cardrow{align-items:start}}
.tier7,.comp7{display:flex;align-items:center;justify-content:space-around;gap:6px;margin:19px 0}.tier7>div{text-align:center}.tier7 b,.tier7 small{display:block}.tier7 img{width:clamp(28px,7vw,64px);height:auto}.comp7{flex-wrap:wrap;gap:16px;padding:20px;background:#142a39;border-radius:10px}.rules7{flex:1 1 300px}.rules7 p{margin-bottom:0}.rules7 b,summary{color:#82efdc}.nine7,.rgrid{display:grid;grid-template-columns:repeat(3,1fr);gap:3px}.nine7 img{width:36px;height:36px;background:#244256;padding:2px}.to7{color:#91eac7;font-size:26px}kbd{color:#efffff;border:1px solid #577786;padding:1px 6px;border-radius:4px}details{margin:12px 0;padding:12px;background:#122433;border:1px solid #284759;border-radius:10px}summary{font-weight:bold;cursor:pointer}#find7{background:#081821;color:white;font:inherit;margin:15px 0;padding:8px 12px;width:100%;border:1px solid #426078;border-radius:5px}#entries{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(240px,100%),1fr));gap:10px}.entry{padding:10px;background:#1a3345;border-radius:6px;text-align:center}.entry b img{width:28px;height:28px}.entry b{font-size:13px}.rgrid{margin:8px 0}.rgrid>div{background:#0e202e;min-height:68px;display:flex;flex-direction:column;justify-content:center;align-items:center;font-size:11px;line-height:1.2;padding:2px;overflow-wrap:anywhere}.rgrid div:empty{background:#142938}.rgrid img{width:24px;height:24px;margin-bottom:2px}.entry small{font-size:11px}@media(max-width:480px){.comp7{padding:13px}.nine7 img{width:31px;height:31px}.tier7{gap:2px}.tier7 small{font-size:11px}}
.selector8{padding:14px;background:#122433;border-radius:10px}.selector8 select{appearance:none;cursor:pointer;height:36px;line-height:20px;font-size:14px;font-family:inherit;color:#d4effc;background:#203c51;max-width:100%;padding:6px;border:1px solid #58738c;border-radius:6px}
#strip8{display:grid;grid-template-columns:repeat(9,minmax(0,1fr));gap:4px;margin:16px 0}#strip8 button{background:#203747;color:#e8ebfa;border:1px solid transparent;padding:5px 0;border-radius:4px;font-size:13px;cursor:pointer}#strip8 img{display:block;width:90%;max-width:64px;height:auto;margin:0 auto 4px}#strip8 button[aria-pressed=true]{border-color:#82efdc;color:#82efdc;background:#13434a}#give8{overflow-wrap:anywhere;user-select:all}@media(max-width:480px){.selector8{padding:8px}#strip8{gap:1px}#strip8 button{font-size:11px}}
.net9,#cells9{display:flex;gap:6px;margin:15px 0;justify-content:space-evenly;text-align:center;font-size:13px;flex-wrap:wrap}.net9 div{flex:1 0 76px}.net9 img,#cells9 img{width:clamp(34px,9vw,64px);height:auto;display:block;margin:auto}.cap9{background:#142b39;border:1px solid #315164;padding:14px;border-radius:12px;overflow-wrap:anywhere}.cap9 label{display:inline-flex;align-items:center;gap:8px;margin:6px}.cap9 input{accent-color:#74efd9}#cells9 button{flex:1;min-width:0;cursor:pointer;background:#203747;color:#f6ffff;border:1px solid transparent;border-radius:6px;padding:6px 0}#cells9 button[aria-pressed=true]{background:#13434a;border-color:#81f2dc}.cap9 strong{color:#81f2dc;font-size:19px}#units9{color:#c6d9e2;font-size:14px}#cmd9,#bulk9 code{user-select:all;overflow-wrap:anywhere}
.rack10,.calc10{padding:10px 18px;border:1px solid #355765;border-radius:12px;background:#142834;margin:15px 0}
.rack10>div,.calc10>div{display:flex;align-items:center;gap:12px;padding:8px 0}
.rack10>div+div,.calc10>div:last-child{border-top:1px solid #2b4556}
.rack10>div>b{flex:1}.rack10 span{color:#afeadd;min-width:85px;font-weight:600}
.rack10 span img,.calc10 img{width:28px;height:28px}.rack10>div>img{width:38px;height:38px}
.calc10 label{display:grid;grid-template-columns:48px 72px 1fr;align-items:center;padding:10px 0}
.calc10 output,.calc10>div:last-child{color:#7fead5;font-weight:bold}
.calc10 input{accent-color:#60dfc8;width:100%;min-width:0}
@media(max-width:520px){.rack10,.calc10{padding:8px 10px}.rack10>div,.calc10>div{gap:5px;font-size:13px}.rack10 span{min-width:49px}.rack10 span img{width:20px;height:20px}.rack10>div>img{width:28px;height:28px}.calc10>div:first-child{display:grid}}
.steps11,.growth11,.route11{display:grid;gap:12px;margin:12px 0}
.steps11{grid-template-columns:repeat(3,1fr)}.steps11 section,.growth11,.route11>div{padding:15px;border:1px solid #385363;border-radius:12px;background:#162936;min-width:0}
.steps11 b{display:block;color:#a6f2ce;margin-top:9px}.steps11 p{font-size:14px;line-height:1.6;margin-bottom:0}
.growth11{grid-template-columns:1.25fr 1fr;gap:20px}
.pick11,.view11{min-width:0}#filters11,#cores11{display:grid;gap:5px;grid-template-columns:repeat(3,minmax(0,1fr))}
#filters11{margin-bottom:9px}#cores11 button,#filters11 button{font-size:12px;line-height:1.3;background:#203b4c;color:#bfd5df;border:1px solid #365264;padding:7px 1px;border-radius:7px;cursor:pointer;overflow-wrap:anywhere}
#cores11 button[hidden]{display:none}#cores11 img{display:block;width:28px;height:28px;margin:auto auto 3px}
#cores11 button[aria-pressed=true],#filters11 button[aria-pressed=true]{background:#144a40;color:#a1ffe0;border-color:#63d8ac}
#cores11 button:hover,#filters11 button:hover{border-color:#ffd080}
#chosen11{display:flex;align-items:center;gap:9px;color:#b3f6c9;font-size:20px;font-weight:700}
#cost11{font-size:13px}.tune11 label{display:grid;grid-template-columns:54px minmax(0,1fr) 20px;gap:9px;align-items:center;margin:9px 0}
.tune11 input{width:100%;accent-color:#7ce4b9}.tune11 output{color:#8eefbf;text-align:right}
.rate11{background:#0e202c;padding:12px 15px;border-radius:10px;margin:15px 0;overflow-wrap:anywhere}
#per11{font-size:clamp(18px,2.1vw,24px);color:#80efbd;font-weight:700;font-variant-numeric:tabular-nums}
#watt11{color:#f7c573}#cmd11{font-size:12px}
.route11{grid-template-columns:repeat(4,1fr)}.route11>div{text-align:center}.route11 b,.route11 small{display:block}
@media(max-width:760px){.steps11,.growth11{grid-template-columns:1fr}.steps11 section{display:flex;gap:14px;align-items:center}.steps11 b{margin-top:0}.route11{grid-template-columns:repeat(2,1fr)}.growth11{padding:10px}.route11>div{padding:10px 4px}.route11 small{font-size:11px}.steps11 img{flex-shrink:0}}
#example12{padding:18px;background:#122630;border:1px solid #385363;border-radius:12px;margin:18px 0}
.controls12{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:15px;color:#bfd1dd;font-size:14px}
.controls12 select{display:block;appearance:none;cursor:pointer;height:40px;line-height:20px;width:100%;background:#203b4c;color:#ecf3f7;border:1px solid #496879;border-radius:6px;padding:8px 4px;margin-top:4px;font-family:inherit;font-size:14px;background-image:linear-gradient(45deg,transparent 50%,#83dccf 50%),linear-gradient(135deg,#83dccf 50%,transparent 50%);background-position:calc(100% - 16px) 17px,calc(100% - 11px) 17px;background-size:5px 5px;background-repeat:no-repeat;padding:6px 26px 6px 10px}
.controls12 b{display:block;font-size:23px;font-variant-numeric:tabular-nums;color:#6de2d1}
.controls12 div:nth-child(2) b{color:#8bbcff}.controls12 div:nth-child(3) b{color:#b7c7d0}
#bar12{display:flex;height:12px;border-radius:4px;overflow:hidden;margin:20px 0 10px}#bar12 i{background:#6de2d1}#bar12 i+i{background:#8bbcff}#bar12 i:last-child{background:#516775}
#example12 small{display:block;border-top:1px solid #385363;padding-top:10px;margin-top:12px}
@media(max-width:680px){.controls12{grid-template-columns:1fr;gap:8px}.controls12 div{display:flex;justify-content:space-between;align-items:center}.controls12 b{font-size:19px}#example12{padding:12px}}
#factory13{background:#122533;border:1px solid #3c5869;border-radius:14px;margin:18px 0 24px;padding:18px}
.head13{display:flex;justify-content:space-between;align-items:center;flex-wrap:wrap;gap:4px}
.inputs13,.flow13{display:grid;grid-template-columns:repeat(3,minmax(0,1fr));gap:10px;margin:15px 0}
.inputs13 label{color:#bed4df;font-size:14px}
.inputs13 input{display:block;appearance:none;background:#0b1922;color:#e0faf5;border:1px solid #436075;border-radius:6px;font:600 18px monospace;padding:6px 9px;width:100%;height:38px;margin-top:4px;min-width:0}
.flow13{grid-template-columns:repeat(5,minmax(0,1fr))}
.flow13>div{display:grid;justify-items:center;gap:2px;color:#94ebdd;min-width:0;border-radius:9px;background:#1b3445;padding:13px 2px}
.flow13>div:last-child{background:#154440}.flow13 b{font-size:19px;overflow-wrap:anywhere;max-width:100%}
#result13{color:#a3efdc;border-top:1px solid #345260;padding-top:10px;font-weight:600}
@media(max-width:620px){#factory13{padding:12px}.inputs13,.flow13{grid-template-columns:1fr;gap:6px}.inputs13 label{display:grid;grid-template-columns:108px 1fr;align-items:center}.flow13>div{grid-template-columns:34px 1fr auto;justify-items:start;align-items:center;padding:8px 10px}.flow13 img{width:28px;height:28px}.flow13 b{font-size:14px}}
#radio14{margin:18px 0;border:1px solid #3c5869;border-radius:14px;padding:17px;background:#122533}
.map14{display:grid;grid-template-columns:1fr 90px 1fr;align-items:center;gap:12px;margin:12px 0 18px}
.map14 section,.map14 aside{min-width:0;text-align:center}.map14 section{padding:12px 5px;background:#1b3445;border-radius:9px}
.map14 section b,.map14 section small{display:block}.map14 section img{margin:9px 3px;width:clamp(34px,5vw,55px);height:auto}
#route14{color:#78e8dc;font-size:13px}.air14{border-top:2px dashed currentColor;margin:11px 4px}
#radio14.offline14 #route14{color:#f0a080}#radio14.offline14 section:last-child img{opacity:.48}
#toggle14{display:grid;grid-template-columns:repeat(3,1fr);gap:7px}
#toggle14 button{cursor:pointer;border-radius:7px;border:1px solid #4b6171;background:#243a4d;color:#cedee6;font:inherit;font-size:14px;padding:8px 4px}
#toggle14 button[aria-pressed="true"]{color:#92f5df;border-color:#348472;background:#16483f}
#hint14{color:#d4edea;padding:6px 0;margin-bottom:0;min-height:45px}
@media(max-width:640px){#radio14{padding:10px}.map14{grid-template-columns:1fr;gap:6px}.map14 section{padding:10px 3px}.air14{display:inline-block;width:30px;vertical-align:middle;margin:0 12px}#route14{padding:3px}#toggle14{grid-template-columns:1fr}#toggle14 button{padding:6px 3px}}
</style></head><body><main>
<header>'''+icon('bluestone_dust')+'''<b>ModuleTheNewOrder</b><small>1.20.1 · Forge 47.3.0<br>0.1.0-alpha.30</small></header>
<div class="eyebrow">MODULES　/　TECHNOLOGY　·　T1 – T7　·　C0 – C9</div>
<h1>端末からの製作と技術ツリー</h1>
<p>Minecraft Java 版 1.20.1、Forge 47.3.0、Java 17 用です。新しい試験環境でゲームとサーバーを終了し、両方の <code>mods</code> 内の旧版を <code>mtno-1.20.1-0.1.0-alpha.30.jar</code> に入れ替えます。</p>
<nav><a href="#modules30">モジュールの設計</a><a href="#limits29">統合セル上限</a><a href="#orders29">流体と自動経路</a><a href="#orders27">数量と注文一覧</a><a href="#phase108">端末からの製作</a><a href="#phase107">倉庫と素材互換</a><a href="#phase105">技術ツリー</a><a href="#phase104">5倍化</a><a href="#phase10">溶融炉</a><a href="#phase97">JEIとセル</a><a href="#phase96">電力と成長</a><a href="#phase95">水源と発電</a><a href="#new15">機械の回収</a><a href="#power15">発電量</a><a href="#wireless">無線接続</a><a href="#factory">工場管理</a><a href="#buffers">容量設定</a><a href="#growth">成長機</a><a href="#lab">コア図鑑</a><a href="#lanes">行別強化</a><a href="#link10">倉庫連携</a><a href="#unified">統合倉庫</a><a href="#upgrade">3×3クラフト</a><a href="#scale">強化と圧縮</a><a href="#plan">中間素材の自動製作</a><a href="#module">基礎モジュール</a><a href="#xp">液体XP</a><a href="#store">倉庫と注文</a><a href="#wire">配管とセル</a><a href="#industry">基礎工業</a></nav>
<div class="note"><b>新規ワールド用</b>　専用セルの容量が従来の4分の1になりました。旧版ワールドの移行には対応していません。クライアントとサーバーの版をそろえてください。</div>
<h2 id="modules30">モジュールを1台の設備にまとめる</h2>
<p>試験用の機材は <code>/function mtno:modules</code> で取得できます。基礎モジュールに次のTierの強化キットを使うと、4枠から2枠ずつ増え、T7で16枠になります。右下の矢印で4行ずつ切り替えます。内部在庫は全ページ共通で4,096 SU。追加セルは2枚です。</p>
<div class="steps">
<section>'''+icon('t1_roller',True)+'''<div><b>1　まずは鉄線を作る</b><p>粉砕機・精錬機・圧延機・切断機を入れます。外からは鉄の原石と電力を供給します。鉄粉、鉄インゴット、鉄板は内部に残り、鉄線だけが出てきます。出力欄から先へは自動搬出か倉庫連携を有効にします。</p></div></section>
<section>'''+icon('t1_cutter',True)+'''<div><b>2　生産と配分を開く</b><p>左のレシピにカーソルを合わせると、材料・製品の定格量を毎秒で確認できます。右の BE/t は加工の最大需要と発電の実出力です。T1の粉砕機は毎秒1個の鉄粉を作り、精錬機は毎秒0.5個使います。自動調整で粉砕機を50%に絞れます。</p></div></section>
<section>'''+icon('t1_combustion_generator',True)+'''<div><b>3　燃料を自給する</b><p>成長機に石炭コアを挿し、同じモジュールに火力発電機を入れます。最初に外部から給電します。成長機が作った石炭を内部で燃やし、余った電力を外の機械や電力セルに送れます。信号発電は本体への信号、風力・太陽光は本体の位置と空の状態を使います。内部発電機の液体・熱は外部倉庫から供給します。バケツなどの容器が戻る燃料と、内部発電機の廃熱回収は対象外です。</p></div></section>
</div>
<table><thead><tr><th>設定</th><th>使い方</th></tr></thead><tbody>
<tr><td>速度上限</td><td>左で上げ、右で下げます。自動調整は全ページのアイテム加工を1～100%の範囲で調整します。燃料・流体・熱や電力不足は計算外です。100%で全行をリセットします。</td></tr>
<tr><td>×1～8 ／ P0～3</td><td>Pが大きい行に先に配ります。同じ優先度で材料を取り合う行は、×2と×1なら2対1を目安に分けます。個数や処理中の行により差が出ます。</td></tr>
<tr><td>A ／ ＋</td><td>Aでは内部で作れる中間素材を外から受け付けません。＋にした行の材料は外からも補充できます。倉庫からの搬入で目標0なら全ページを見ます。火力には石炭、バイオには小麦を補充します。</td></tr>
<tr><td>端末注文専用</td><td>在庫と仕掛品を空にし、倉庫連携のモードを Shift＋左クリック。端末の自動経路で鉄線10本を注文すると、原石2個から8本ずつ2回加工し、16本を納品します。加工電力は外から供給します。</td></tr>
</tbody></table>
<div class="note">注文専用では、中間品を過不足なく使い切れる単一製品のアイテム加工を1工程にまとめます。同じ製品を作る複数行、成長、発電、化学処理、溶融、流体・熱、副産物、＋指定は通常運転を使います。既存の工場管理は各行が共有倉庫を使います。モジュール本体は圧縮・入れ子不可。圧縮機械は格納できます。</div>
<h2 id="limits29">統合セルが電力で埋まるのを防ぐ</h2>
<p>コントローラーまたは端末の「在庫」で右側の容量メーターを表示し、<b>統合セル上限</b> を押します。作業台を表示中なら、先にメーターに切り替えます。＋／−で5ポイント、Shiftを押しながらで25ポイントずつ変わり、すぐに倉庫全体に反映されます。</p>
<p>電力（BE）の−をShift付きで3回押すと100%から25%になります。T1統合セル1枚なら上限は32,768 BEで、残りの3,072 SUをほかの資源で共有できます。専用の電力セルがあれば、その容量は別枠です。</p>
<div class="note"><b>上限と予約の違い</b>　アイテム、電力、流体（気体・液体経験値を含む）、熱量の上限はそれぞれ独立しています。合計が100%を超えても設定可能です。0%ではその種類の統合セルへの入庫を停止し、100%で解除します。設定変更やセルの差し替えで上限を超えても取り出せます。注文の納品や取消時の返却も入庫なので、必要に応じて上限を上げるか専用セルを増やしてください。ドライブ内での手動のセル移し替えには適用されません。</div>
<h2 id="orders29">流体と自動経路で発注する</h2>
<p>「製作」で名前を検索します。<b>A</b> は自動経路、<b>1B</b> は流体・気体、数字だけのものは固定レシピの1回分です。Aは1個、1Bは1バケツ分から見積もり、Shift＋クリックで初期値を8倍にします。注文数は新しく作る量です。</p>
<section>'''+icon('t1_electrolyzer',True)+'''<div><b>酸素を250 mBだけ指定してみる</b><p>統合ケーブルでコントローラー、ドライブ、電解分離機を接続し、給電します。電解分離機を発注専用にしてから、流体セルに蒸留水1,000 mBを入れます。「製作」で酸素を選び、右の B を押して mB に変更。250 と入力して再計算します。空のバケツは不要です。</p><p>電解分離1回で酸素500 mBと水素1,000 mBができます。余った酸素250 mBも含め、合計1,500 mBを納品します。単位を B に戻すには1,000の倍数を入力します。上限は512 Bかつ512工程です。</p></div></section>
<h3>鉄粉5個と50個を比べる</h3>
<p>洗浄機、遠心分離機、化学反応機、蒸留機、電解分離機、熱抵抗器を接続し、アイテムセルと流体セルを用意します。試薬と中間品の在庫がないときの例です。電力は別途供給します。</p>
<table><thead><tr><th>鉄粉</th><th>鉄の原石</th><th>水</th><th>熱</th><th>余る酸素 / 水素</th></tr></thead><tbody>
<tr><td>5個</td><td>1個</td><td>1,250 mB</td><td>640 HU</td><td>450 / 900 mB</td></tr>
<tr><td>50個</td><td>10個</td><td>3,500 mB</td><td>640 HU</td><td>0 / 0 mB</td></tr></tbody></table>
<p>洗浄に原石1個あたり250 mB、蒸留に1,000 mBを使います。どちらも電解分離は1回です。熱は在庫を優先し、不足分だけ熱抵抗器で作ります。接続設備や材料が不足する場合は低い倍率の経路も探すので、予約前に使用量を確認してください。遠心分離の副産物は各機械の端数に応じて完了時に確定します。</p>
<div class="note"><b>モードと空き容量</b>　蒸留機・電解分離機・熱抵抗器では本体のモード欄、ほかの機械では倉庫連携のモード欄をShift＋左クリックして発注専用にします。専用機では注文に合わせて処理を切り替えます。通常機は切断の種類、蒸留の設定、溶融炉のモードや型を合わせてください。統合セルが余剰電力で埋まったら、流体セルを追加すると保留中の気体を受け取れます。途中で取り消す場合は、加工済みの熱や流体も収納できるようにしてください。</div>
<h2 id="orders27">数量を指定して機械を連携させる</h2>
<div class="note"><b>注文一覧で停滞の原因を調べる</b>
<p>注文の行にカーソルを合わせます。「稼働」は機械に割り当て済みの工程数で、電力待ちも含みます。「設備待ち」は材料が揃った工程です。次に必要な機械の最低Tier、接続、入出力の空きを確認してください。「前工程待ち」は中間品ができると順に解除されます。</p>
<p>たとえば鉄板128枚から鉄線512本を発注した場合、C1切断機1台なら最初は稼働9、設備待ち119、前工程待ち0。最初の9工程が完了して次の9工程が完了する前に取り消すと、鉄板119枚と鉄線36本が戻ります。</p></div>
<section>'''+icon('t1_roller',True)+icon('t1_cutter',True)+'''<div><b>鉄線10本を新しく作る</b><p>基礎コントローラーにアイテムセル入りのドライブを接続。圧延機と切断機をそれぞれ倉庫に接続して給電し、鉄インゴット3個を預けます。機械は直置きで入出力を空にします。</p></div></section>
<ol><li>「製作」で鉄線を選択。固定レシピを選ぶと通常クリックは1回分、Shift＋クリックは8回分の初期値です。JEIの作業台カテゴリの「＋」も製作画面からは見積もりを開きます。</li>
<li>右の個数を <b>10</b> にして「再計算」またはEnter。鉄板の在庫がなければ圧延3回と切断3回、計6工程。T1・カードなしで計240 BE、納品は12本、余りは2本です。既存の鉄線6本があれば納品後は18本になります。</li>
<li>必要素材・工程・最低Tierを確認して「予約して発注」。行にカーソルを合わせると全文、ホイールまたは矢印で続きが見られます。見積もりだけでは材料を消費しません。確定時に必要な材料や経路が変わったら再計算します。</li>
<li>「注文一覧」の分数は完了工程数と総工程数です。各行にカーソルを合わせると状態・加工中の機械・予約品を確認できます。取り消すときは対象の行を選んでからShiftを押しながら「取消」をクリックします。</li></ol>
<div class="note"><b>予約と返却</b>　確定時に材料を共有倉庫から取り分けます。未完了の注文は最大16件。1件につき新規生産1〜512個、合計512工程まで。入出力に空きができた機械から順に動きます。完成品と余りは一緒に納品。取り消すと、未加工分とすでに作った中間品が倉庫に戻ります。電力は戻りません。満杯なら納品・返却待ちになるので、容量を増やしてください。</div>
<p>工程ごとに、有線・無線で接続した直置きの13機種と注文専用のモジュールを使用。複数台と圧縮機械に分担できます。モジュール内部の機械、成長機の将来の生産、別の注文の未納品分は単発注文の対象外です。水・溶岩バケツの材料補完は利用できます。成長機やモジュールを含む自動補充には「工場管理」を使います。</p>
<h2 id="phase108">材料を持ち歩かずに製作する</h2>
<section>'''+icon('assembler')+'''<div><b>まず、給電した組立機を倉庫の隣に置く</b><p>基礎コントローラー・ドライブ・端末・アイテムパイプ・統合ケーブルのどれかに単体の組立機を隣接させます。ドライブにはアイテムセルか統合セルを挿し、組立機の入出力を空にします。コントローラーや端末の「製作」で空き台数を確認できます。</p></div></section>
<table><thead><tr><th>画面</th><th>JEIの作業台レシピで「＋」を押すと</th><th>Shiftを併用</th></tr></thead><tbody>
<tr><td>在庫</td><td>右下の専用枠に作業台アップグレードを装着。カーソルを空にして、作業枠・手持ち・倉庫から材料を3×3に配置。完成品は自分で取ります。</td><td>入るだけ配置</td></tr>
<tr><td>製作</td><td>見積もりを開きます。作業台アップグレードは不要。発注すると中間素材の余りと完成品は倉庫に戻ります。</td><td>8回分を見積もり</td></tr>
</tbody></table>
<p>JEIがない場合は「製作」で品名を検索してクリックします。「工場管理」からは右上の「製作へ」で移動します。</p>
<h3>作れない原因を確認する</h3>
<p>製作では見積もり欄に不足品や必要設備が表示されます。作業台での手動配置に失敗したときは右下の <b>[?]</b> にカーソルを合わせます。</p>
<div class="note"><b>例　基礎回路を8回注文</b>　必要なのは銅インゴット16個とブルーストーンダスト8個。倉庫に銅3個しかないときは、銅13個とダスト8個が不足と表示されます。</div>
<p>不足は自動補完前の直接材料を数えたものです。代替素材の選び方で配分が変わる場合があります。補完中に行き止まりになったときは試した材料候補を表示します。機械の未接続・Tier不足・空きなし・倉庫の空き不足も確認できます。</p>
<h3>作業台と発注で何個できる？</h3>
<table><thead><tr><th>品名</th><th>手動・在庫の作業台</th><th>製作から1回</th><th>製作でShift＋クリック</th></tr></thead>
<tbody><tr><td>基礎回路</td><td>4個</td><td>6個</td><td>48個</td></tr><tr><td>基礎歯車</td><td>2個</td><td>4個</td><td>32個</td></tr><tr><td>モーター</td><td>2個</td><td>3個</td><td>24個</td></tr></tbody></table>
<p>JEIの通常クラフト表示は手動の個数です。「製作」からの注文は組立機の出力を使います。中間部品にも適用され、例えば演算回路を製作するために基礎回路を6個作り、2個使えば残り4個を納品します。</p>
<h3>鉄インゴットを鉄線4本にする</h3>
<p>「製作」の一覧で鉄線を選びます。鉄板があれば先に使い、不足分だけ圧延機で補います。</p>
<p>粉砕機・圧縮機・組立機も同じ手順です。専用加工の項目にカーソルを合わせて最低Tierと材料を確認してください。</p>
<div class="note"><b>端末注文専用</b>　対応機械の「倉庫連携」でモード欄をShift＋左クリック。材料の外部搬入を止め、注文を優先して引き受けます。同じ操作で解除できます。空きがなければ連携OFFの機械、次に連携中の待機機が担当します。工場の仕事は完了まで待ちます。すべて稼働中なら空きを待ちます。</div>
<h3>水力発電機を注文する例</h3>
<p>材料の水入りバケツが足りなくても、倉庫に空バケツ1個と水1,000 mBがあれば補充できます。無限水源セルや溶岩も対応します。レシピが空バケツを返せば、同じ注文の次の工程に使えます。製作途中で取り消すと、有限の流体は回収専用セルとして戻ります。</p>
<h2 id="phase107">倉庫と素材互換</h2>
<div class="note"><b>他Modの鉛が手元にある場合</b>　鉛インゴットは圧延機に直接投入できます。対応するForgeタグは <code>forge:ingots/lead</code> です。鉛の原石は粉砕機へ、鉛粉は精錬機へ。精錬機はMTNOの金属レシピを優先します。すでに倉庫にある素材を統一するには、カーソルを空にして在庫をShift＋右クリックします。最大1スタックのIDを変更します。固有データのある品は変換しません。</div>
<section>'''+icon('parts_bag')+'''<div><b>部品バッグ</b><p>切断機を「ワイヤー」にして小麦2個を糸2本に。チェストの上下に糸、左右に板材。右クリックで開くと27枠使えます。セルや個別データ付きの品を除く、スタック可能な素材用です。</p></div></section>
<section>'''+icon('workbench_upgrade')+'''<div><b>作業台アップグレード</b><p>作業台の上下に基礎歯車、左右に基礎回路。手に持ってコントローラーまたは有線端末を右クリックします。右側で3×3の手動クラフトができ、右下の専用枠から外せます。取り外し時と画面を閉じたときは材料を返却します。無線端末では接続先のコントローラーに取り付けます。</p></div></section>
<h3>ドライブでセルを強化・移動する</h3>
<ol><li><b>直接強化</b>　中身入りのセルをドライブに挿します。次のTierの同圧縮キットをカーソルに持ち、セルを右クリック。中身を保ったままキットを1個使います。</li>
<li><b>統合の準備</b>　移動先のセルを同じドライブに挿します。移動元のセルをカーソルに取り、「中身を移す」を押します。専用セルを優先し、残りを統合セルへ移します。全量が入らなければ何も移しません。無限水源セルは対象外です。回収専用セルは空になると消滅します。</li>
<li><b>統合</b>　無記名の空セル4種を同じTier・圧縮段階で1枚ずつ揃え、統合コアとクラフトします。倉庫に退避用の余裕がない場合は、使い回せる予備セルを用意します。</li></ol>
<h3>在庫を広げてバケツに汲む</h3>
<p>コントローラーでも直接入出庫できます。有線端末は作業場ごとに増設できます。「拡大」で36枠を60枠に、「詳細」で元に戻します。上部で名前順・数量順・元の順を切り替えられます。</p>
<p>「混合」で流体と気体も検索できます。空バケツ1個をカーソルに持ち、在庫の水か溶岩を左クリックすると1,000 mBを汲めます。カーソルが空なら倉庫の空バケツを使います。太陽光発電機の横か下に熱交換器を設置すると、晴れた昼のT1で3 HU/tを回収できます。</p>
'''+technology()+'''<h2 id="phase104">鉄の原石1個から鉄粉5個を作る</h2>
<p>チートを有効にした新規ワールドで空き30枠を用意し、<code>/function mtno:phase104</code> を実行します。配管を組まずに、基礎モジュール2台で給水から還元までを試せます。</p>
<div class="steps11">
<section>'''+icon('drive')+'''<div><b>1　倉庫と電源をつなぐ</b><p>コントローラーの隣にドライブを置き、電力・熱量・流体・アイテム・無限水源の5枚を挿します。端末、モジュール2台、T1 C2 信号発電機を同じ統合ケーブルに接続。発電機のレバーをオンにします。</p></div></section>
<section>'''+icon('t1_distiller',True)+'''<div><b>2　モジュールAで水素と酸素を作る</b><p>熱抵抗器、蒸留機、電解分離機を上から順に入れ、4行目は空けます。蒸留機は初期設定の「蒸留水」を使います。端末の「流体・気体」で水素と酸素が増えれば準備完了です。</p></div></section>
<section>'''+icon('t1_chemical_reactor',True)+'''<div><b>3　モジュールBで鉄を加工する</b><p>上から洗浄機、遠心分離機、化学反応機、化学反応機の順です。手を空にし、4行目のレシピを左クリックで1回送ります。3行目が鉄精鉱の酸化、4行目が酸化鉄精鉱の還元になっているのを確認。2行目の「通常出力」を「倉庫入庫」に切り替え、Bの入力に鉄の原石を1個入れます。</p></div></section>
</div>
<div class="note"><b>倉庫から自動発注する場合</b>　Bの入出力と内部在庫を空にし、右上の見出しを2回押します。「倉庫連携」のモードを右クリックで「工場管理」にして、倉庫に原石を入れ、端末で鉄粉の目標を5個に設定します。Aはそのまま備蓄を続けます。</div>
<h3>どこまで加工するか選ぶ</h3>
<table><thead><tr><th>倍率</th><th>原石1個からの加工順</th><th>追加資源</th></tr></thead><tbody>
<tr><td>2倍</td><td>粉砕</td><td>なし</td></tr>
<tr><td>3倍</td><td>洗浄 → 粉砕</td><td>水 250 mB</td></tr>
<tr><td>4倍</td><td>洗浄 → 遠心分離 → 粉砕</td><td>水 250 mB</td></tr>
<tr><td>5倍</td><td>洗浄 → 遠心分離 → 酸化 → 還元</td><td>水 250、酸素 50、水素 100 mB</td></tr>
</tbody></table>
<p>すべて粉の個数です。鉄・銅・金・錫・鉛・銀・ニッケル・亜鉛・アルミニウムの原石に対応。粉を精錬すると同数のインゴットになり、インゴットを粉砕しても増えません。</p>
<h3>5倍ラインの必要量</h3>
<div class="note"><label>投入する同種の原石　<input id="feed20" style="max-width:100%" type="number" min="1" max="387420489" value="40"></label><p id="total20" aria-live="polite"></p><small>在庫・端数ゼロ、遠心分離機1台、必要な分だけ蒸留・電解する場合。原石10個未満の端数も1回分の蒸留が必要です。実際の設備は備蓄上限まで先に作ります。</small></div>
<script>
(()=>{const box=document.getElementById('feed20'),fmt=n=>n.toLocaleString('ja-JP');
function update(){
const n=Math.min(387420489,Math.max(1,Math.floor(Number(box.value)||1))),cycles=Math.ceil(n/10);
document.getElementById('total20').textContent='粉 '+fmt(n*5)+' 個 ／ 副産物 '+fmt(Math.floor(n/20))+' 個。洗浄・蒸留用の水は合計 '+fmt(n*250+cycles*1000)+' mB。蒸留と電解は各 '+fmt(cycles)+' 回、必要な熱は '+fmt(640*cycles)+' HU。反応で水素 '+fmt(n*100)+' mB、酸素 '+fmt(n*50)+' mB を消費。';
}box.addEventListener('input',update);update()})();
</script>
<h3>副産物と停止条件</h3>
<p>遠心分離機は同じ種類を20個処理するごとに副産物の粉を1個作ります。端数は機械・原石ごとに保存します。鉄→ニッケル、銅→金、金→銀、錫→鉄、鉛→銀、銀→鉛、ニッケル→鉄、亜鉛→銅、アルミニウム→錫です。</p>
<p>単体機の副産物ボタンまたはモジュールの行内の設定を左クリックで「通常出力」「倉庫入庫」「余剰破棄」「全量破棄」の順に変更します。右クリックで保留中の粉を回収できます。通常出力では主産物を取り出して空きを作ります。余剰破棄は倉庫に接続中のみ、入りきらない分を捨てます。</p>
<p>蒸留機は水1,000 mBと640 HUから蒸留水1,000 mBを作ります。モジュールの蒸留機の行を左クリックすると水蒸気に切り替わります。水蒸気はT3以上の化学反応機でブルーストーンを処理する工程などに使います。電解分離機は蒸留水1,000 mBから水素1,000 mBと酸素500 mBを同時に作ります。</p>
<p>蒸留機の行は右クリック、電解分離機の行は左右どちらのクリックでも備蓄上限を変更できます。初期値は各出力8,000 mB。64,000、1,024,000、無制限の順です。どちらか一方でも全量が入らない場合は電解を待機します。流体は単体機でも倉庫の流体セルか統合セルを使います。工場管理の目標はアイテムで指定します。</p>
<p>モジュールの溶融炉は行の中央の矢印で固体出力と液体出力を切り替えます。鋳造はレシピを逆送りすると探しやすく、溶融金属144 mBからインゴット1個、板1枚、棒2本、線4本のいずれかを作れます。倉庫連携やモジュールで処理中にキャンセルした流体は回収専用セルとして返ります。ドライブに挿して使い切ると消えます。</p>
<h2 id="phase10">最初の青銅を作る</h2>
<p>チートを有効にした新規ワールドで、空き29枠を用意して <code>/function mtno:phase10</code> を実行します。試験用の機材と全6種の新金属が手に入ります。</p>
<div class="steps11">
<section>'''+icon('drive')+'''<div><b>1　熱の保管先を作る</b><p>コントローラーの隣にドライブを置き、熱量・電力・流体セルを挿します。統合ケーブルを延ばし、火力発電機・熱抵抗器・溶融炉をそれぞれケーブルに隣接させます。</p></div></section>
<section>'''+icon('t1_resistive_heater',True)+'''<div><b>2　電気と熱を供給する</b><p>火力発電機に石炭を入れるか、溶岩バケツを使います。熱抵抗器が毎tick 10 BEを8 HUに変換します。熱量セルが満杯になると自動で止まります。</p></div></section>
<section>'''+icon('t1_melter',True)+'''<div><b>3　合金を作る</b><p>溶融炉の左ボタンを「合金」、右を「インゴット」にして銅インゴット3個と錫インゴット1個を投入。T1定格なら4秒で青銅4個ができます。</p></div></section>
</div>
<p>サバイバルでの組み方は<a href="#book">作業台のレシピ</a>で確認できます。熱抵抗器の中央は鉄格子。溶融炉の中央は溶鉱炉で、上の左右にレンガを1個ずつ加えます。どちらも基礎モジュールに格納できます。</p>
<h3>液体のまま倉庫に預ける</h3>
<ol><li>溶融炉の完成品を取り出し、「再溶融」「液体」にして鉄インゴットを1個入れます。「合金」でも出力を「液体」にできます。</li>
<li>溶融鉄144 mBが流体セルか統合セルへ移ります。接続がないときや倉庫が満杯のときは内部タンクに残ります。容量は16,000 mB、同時に入る金属は1種類です。</li>
<li>同じ配線に2台目をつなぎ、「鋳造」「線」を指定。左下の「↓」を押して鉄を選ぶと倉庫から144 mBずつ取り寄せ、鉄線4本に加工します。「—」にすると自動取得を止めます。投入済みの液体はそのまま使います。</li></ol>
<div class="note"><b>144 mBで鋳造できる量</b>　インゴット1個、板1枚、棒2本、線4本のいずれか。合金と再溶融はT1で1回160 BE＋640 HU、鋳造は160 BEです。熱量が足りないときは供給分だけ進みます。型アイテムは不要です。</div>
<h3>合金5種と強化キット</h3>
<p>石炭粉は石炭を粉砕して作ります。それ以外の材料はインゴットです。表の個数はインゴットで受け取った場合の値です。</p>
<table><thead><tr><th>完成品</th><th>材料</th><th>溶融炉</th></tr></thead><tbody>
'''+''.join('<tr><td>'+icon(k+'_ingot')+' '+name+'</td><td>'+cost+'</td><td>'+tier+'</td></tr>' for k,name,cost,tier in [('bronze','青銅 ×4','銅3 ＋ 錫1','T1'),('brass','真鍮 ×4','銅3 ＋ 亜鉛1','T1'),('steel','鋼鉄 ×1','鉄1 ＋ 石炭粉1','T1'),('invar','インバー ×3','鉄2 ＋ ニッケル1','T2'),('electrum','エレクトラム ×2','金1 ＋ 銀1','T2')])+'''
</tbody></table>
<p>強化キットは<a href="#phase105">技術ツリー</a>で必要材料を、<a href="#book">作業台一覧</a>で配置を確認できます。</p>
<h3>新鉱石を探す</h3>
<p>オーバーワールドで鉱脈の中心が選ばれる高さです。鉱脈は範囲の外まで広がることがあります。原石はかまどで焼くか、粉砕機で粉2個にしてから精錬します。原石4個と成長基材があれば、<a href="#lab">成長コア</a>で自給できます。</p>
<table><tr><th>鉱石</th><th>高さ Y</th><th>コア1回</th></tr>'''+''.join('<tr><td>'+icon(r[0]+'_ore')+' '+r[1]+'</td><td>'+r[4]+' ～ '+r[5]+'</td><td>'+str(int(r[8])//20)+'秒</td></tr>' for r in ores)+'''</table>
<h3>溶岩を直接燃やす</h3>
<p>火力発電機に溶岩バケツを使うか、外部の流体搬送で注入します。倉庫から使う場合は「倉庫連携」の見本を溶岩バケツに変え、補充を有効にします。燃料スロットが空ならタンク内の溶岩を優先し、次に倉庫の液体を使います。T1では1 mBで200 BE、バケツ1杯で200,000 BEです。</p>
<h2 id="phase97">JEIから見本を指定する</h2>
<p>Forge版JEIを導入すると、アイテム一覧から設定したい品をドラッグできます。チートを有効にした新規ワールドで空き21枠を用意し、<code>/function mtno:phase97</code> を実行すると、機材と比較用のセルが手に入ります。</p>
<div class="steps11">
<section>'''+icon('basic_module')+'''<div><b>1　モジュールの行</b><p>左の機械枠に精錬機を設置し、JEIで砂を検索。砂を左ボタンでドラッグし、精錬機の右にあるレシピ行で離します。砂 → ガラスに切り替われば設定完了です。</p></div></section>
<section>'''+icon('t1_cutter')+'''<div><b>2　単体機の倉庫連携</b><p>切断機の右上の見出しから「倉庫連携」を開きます。上段のレシピ欄へ鉄の棒または鉄線をドロップして、同じ鉄板から作る製品を選び分けます。</p></div></section>
<section>'''+icon('t1_bio_generator')+'''<div><b>3　発電用の燃料</b><p>火力なら木炭、バイオならニンジンを「倉庫連携」の上段にドロップ。倉庫から取り出す燃料を指定します。自動で取り出すには補充も有効にしてください。</p></div></section>
</div>
<p>設定だけが変わります。材料や燃料は別途用意します。複数の候補に合う場合は先頭を選びます。精錬機には焼く前の品を指定してください。処理中の行、ロックした行、固有タグ付きの見本、成長コアの実物枠は対象外です。JEIを入れずに手持ちの見本や左右クリックでも選べます。</p>
<h2>専用セル4枚をまとめる</h2>
<p>T1の専用セルは各1,024 SU。アイテム・電力・流体・熱量の各1枚と統合コアを組み合わせると、4,096 SUを自由に配分できます。統合セルを電力だけに使うと131,072 BEを保管できます。</p>
<p>試験用のドライブにはまず電力セルだけを挿し、T1火力発電機で石炭を3個以上燃やします。ほかの負荷がないと約41秒で32,768 BEに達します。セルを取り替えるときはフィルターや他の発電機の動作も確認してください。<a href="#unified">種類ごとの容量を計算する</a></p>
<h2 id="phase96">信号発電から石炭の自給まで</h2>
<p>チートを有効にした新規ワールドで空き29枠を用意し、<code>/function mtno:phase96</code> を実行します。時間の目安は20 TPS、C0、カードなし、定格給電時です。</p>
<div class="steps11">
<section>'''+icon('t1_crusher',True)+'''<div><b>1　まずはレバー1個</b><p>信号発電機にレバーを付けてオンにし、隣のT1粉砕機へ鉄の原石1個を入れます。4 BE/tで2秒後に鉄粉2個。精錬機も同時に使うなら信号発電機をもう1台追加します。</p></div></section>
<section>'''+icon('t1_grower',True)+'''<div><b>2　石炭を育てる</b><p>石炭コアを装着したT1成長機へ4 BE/tを供給します。10秒で石炭1個を生産し、800 BEを使います。ほかの素材の時間は成長コア図鑑で確認できます。</p></div></section>
<section>'''+icon('t1_combustion_generator',True)+'''<div><b>3　火力に切り替える</b><p>成長機の出力面を火力の入力面に向け、自動搬出をオンにします。発電が始まったらレバーを切ります。石炭1個で40 BE/tを20秒間供給できるので、成長機を動かしながら他の加工にも使えます。</p></div></section>
</div>
<h2>強化と蓄電の目安</h2>
<p>速度と省電力は各8枚まで。本体以下のTierを使い、同じ枠には同じTierを重ねます。カード1枚と次Tierのキット1個で強化できます。モジュールでは各行の機械のTierが上限です。以下の計算機では本体と同じTierのカードを使います。</p>
<table><thead><tr><th>Tier</th><th>粉砕機の電力</th><th>速度8枚の効果</th><th>電力セル1枚</th></tr></thead><tbody>
<tr><td>T1</td><td>4 BE/t</td><td>約1.22倍</td><td>32,768 BE</td></tr>
<tr><td>T4</td><td>23 BE/t</td><td>約2.21倍</td><td>262,144 BE</td></tr>
<tr><td>T7</td><td>128 BE/t</td><td>4倍</td><td>2,097,152 BE</td></tr>
</tbody></table>
<p>電力欄はカードなし。速度欄は同じTierの未強化機との比較です。発電と加工の電力倍率は共通で、どのTierでも同格の火力1台で粉砕機10台を動かせます。</p>
<h2 id="phase95">まずは倉庫で水力発電</h2>
<p>チートを有効にした新規ワールドで <code>/function mtno:phase95</code> を実行します。試験セットには空き29枠が必要です。全発電機を直置きして使えます。</p>
<div class="steps11">
<section>'''+icon('drive')+'''<div><b>1　ドライブ</b><p>コントローラーの隣に置き、無限水源セルと電力セルを挿します。流体セルは不要です。</p></div></section>
<section>'''+icon('t1_hydro_generator',True)+'''<div><b>2　水力発電機</b><p>コントローラーの別の面に置きます。右上の「アイテム搬送」を押し、倉庫連携で「連携 OFF」を「燃料を補充」に切り替えます。</p></div></section>
<section>'''+icon('storage_meter')+'''<div><b>3　確認</b><p>コントローラーに倉庫メーターを使います。無負荷で電力セルが満杯になるまで、毎秒320 BEずつ増えます。</p></div></section>
</div>
<div class="note"><b>水だけを無制限に入出力</b>　無限水源セルが有効な間は、新たに入る普通の水をすべて吸収します。先に貯めていた水は保存され、セルを外すと以前の量から再開します。液体XP・タグ付きの水・他の流体は通常の容量を使います。</div>
<h3>ポンプとセルの使い分け</h3>
<div class="steps11">
<section>'''+icon('water_pump')+'''<div><b>無限水源ポンプ</b><p>ポンプの東西など同じ高さで隣接する2面に水源を置きます。水力発電機を直接隣に置くか、コントローラーにつながない専用の流体パイプを使います。空バケツでも取水できます。</p></div></section>
<section>'''+icon('infinite_water_cell')+'''<div><b>無限水源セル</b><p>ポンプ2個、空のT1流体セル、統合コア、共鳴結晶で作成。ドライブに挿せば、現地の水源もポンプも不要です。</p></div></section>
<section>'''+icon('heat_exchanger')+'''<div><b>熱交換器</b><p>火力・バイオの隣、または太陽光の横か下に設置。熱伝導管でコントローラーにつなぎ、熱量セルを入れると、火力・バイオは実発電4 BE、太陽光は日照による発電可能量4 BEごとに1 HUを回収します。回収できない分は放散します。</p></div></section>
</div>
<h3>燃料を倉庫から受け取る</h3>
<p>発電機をコントローラーに直接、または統合ケーブル経由で接続します。火力・バイオ・水力は右上の見出しから、熱・経験値は最初の画面で倉庫連携を設定できます。初期値はOFFです。倉庫連携を切っても購入済みの燃料や手元の材料は使えます。</p>
<p>火力は石炭、バイオは小麦が初期設定です。燃料の絵を左右クリックして切り替えます。別の燃料を指定するには、名前やタグのない見本をカーソルに持って絵をクリックします。倉庫から取り出す燃料だけを指定します。見本は減りません。空バケツも倉庫に戻すときは「補充＋容器入庫」を選びます。</p>
<p>「残す」は燃料の個数、流体のmB、熱のHUで指定します。信号条件は倉庫とのやり取りに適用されます。まずは火力に石炭2個を用意し、「残す 1」にすると1個だけを使って発電できます。</p>
<div class="steps11">
<section>'''+icon('t1_wind_generator',True)+'''<div><b>風力　羽根</b><p>空が見える場所で昼夜発電。Y64で8、Y128で16、Y256以上で32 BE/t。最低4 BE/tです。</p></div></section>
<section>'''+icon('t1_bio_generator',True)+'''<div><b>バイオ　コンポスター</b><p>小麦・サトウキビは2,000 BE、ニンジン・ジャガイモは2,400 BE、腐った肉は3,200 BE。コンポスト可能な有機物にも対応します。</p></div></section>
<section>'''+icon('t1_thermal_generator',True)+'''<div><b>熱　熱伝導管</b><p>倉庫のHUを電力に戻します。変換効率はT1で50%、Tierごとに5ポイント増え、T7で80%です。</p></div></section>
<section>'''+icon('t1_hydro_generator',True)+'''<div><b>水力　水入りバケツ</b><p>水1 mBが16 BE。水入りバケツ1杯なら16,000 BEです。内部タンクは16,000 mBです。</p></div></section>
<section>'''+icon('t1_xp_generator',True)+'''<div><b>経験値　エンチャントの瓶</b><p>液体XP 100 mBで1,000 BE。倉庫の液体XPや、精錬機から専用の流体パイプで取り出した分を使います。</p></div></section>
</div>
<h2 id="new15">工場を移す・4行を直送する</h2>
<p><code>/function mtno:phase8</code> で材料を入手します。コントローラーにセル入りドライブと基礎モジュールを隣接させ、モジュールにC2信号発電機をつないでレバーをオンにします。</p>
<div class="steps11">
<section>'''+icon('t1_c1_grower')+'''<div><b>1　育てる</b><p>成長機を4台入れ、各行に小麦、ニンジン、ジャガイモ、石炭のコアを1つずつ装着します。</p></div></section>
<section>'''+icon('drive')+'''<div><b>2　倉庫直結</b><p>右上の見出しを3回押して「容量設定」へ。各行で「全体設定」を2回押すと、次から出力枠を通さず納品します。</p></div></section>
<section>'''+icon('basic_module')+'''<div><b>3　引っ越し</b><p>サバイバルでツルハシを使い基礎モジュールを回収。倉庫の隣に再設置すると、中の機械・コア・進捗も復元します。</p></div></section>
</div>
<p>行別設定は「全体設定 → 余剰→倉庫 → 倉庫直結 → 内部保管 → 通常搬出」の順です。倉庫直結は面の自動搬出がOFFでも動きます。倉庫に届かない場合は製品を保持して待機します。以前の出力枠に残った品は回収してください。工場管理の注文は従来どおり倉庫へ納品されます。</p>
<div class="note"><b>同じワールドで再設置</b>　状態付きの本体は保存先を示す1回限りの識別子を持ちます。持ち運び中は停止し、スタック・圧縮・解凍・作業台強化・モジュールへの直接格納はできません。設置中にキットで強化してください。クリエイティブ破壊や外部装置による破壊、倉庫設備は対象外です。バックアップはワールド全体を保存します。</div>
<h2 id="power15">基本の発電と出力計算</h2>
<p><code>/function mtno:phase9</code> で発電機を入手。作業台の共通レシピの中央に、火力は溶鉱炉、太陽光は日照センサー、信号はレバーを置きます。</p>
<div class="steps11">
<section>'''+icon('t1_combustion_generator',True)+'''<div><b>火力</b><p>かまど燃料を左枠へ。燃料の残量は中央の％で確認できます。返却容器は右枠へ。需要も蓄電の空きもなければ燃焼を止めます。</p></div></section>
<section>'''+icon('t1_solar_generator',True)+'''<div><b>太陽光</b><p>空が見える昼間に発電。雨は半分、雷雨は4分の1。夜間や遮光時は停止します。</p></div></section>
<section>'''+icon('signal_generator',True)+'''<div><b>信号</b><p>レバーで起動。信号発電機も次TierのキットでT7まで強化できます。</p></div></section>
</div>
<div id="sim15" class="selector8">
<b>発電量の試算　晴天・定格運転</b><p><label>風力の高度 <input id="height15" type="range" min="-64" max="319" value="128"> Y<output id="y15">128</output></label></p>
<p><label>Tier <input id="tier15" type="range" min="1" max="7" value="1"> <output id="t15">1</output></label>　<label>圧縮 <input id="comp15" type="range" min="0" max="9" value="0"> C<output id="c15">0</output></label></p>
<div id="result15" aria-live="polite" style="overflow-wrap:anywhere"></div>
</div>
<script>(()=>{const el=id=>document.getElementById(id+'15');function draw(){const t=+el('tier').value,c=+el('comp').value,m=[0,1,1.75,3.25,5.75,10,18,32][t]*9**c;el('t').textContent=t;el('c').textContent=c;const y=+el('height').value;el('y').textContent=y;el('result').innerHTML=[['信号',4],['太陽光',12],['風力',Math.min(32,Math.max(4,Math.floor(y/8)))],['水力',16],['バイオ',32],['火力',40],['熱',64],['経験値',128]].map(([k,v])=>k+'　'+Math.floor(m*v).toLocaleString('ja-JP')+' BE/t').join('<br>')+'<br>石炭1個　'+(1600*(10+2*(t-1))).toLocaleString('ja-JP')+' BE<br>熱変換効率　'+(45+5*t)+'%'}el('sim').oninput=draw;draw()})();</script>
<h3>石炭を自給してレバーを切る</h3>
<p>信号発電機、成長機、火力発電機、コントローラー、電力セル入りドライブを順に並べます。成長機に石炭コアを装着。火力側の面を「出力」にし、自動搬出をオンにします。火力側の受け口は「入力」です。</p>
<p>信号発電機で最初の石炭を作り、火力発電が始まったらレバーをオフに。T1で石炭1個を作る費用は800 BE、発電量は16,000 BEです。発電機はワールドに設置し、周囲のチャンクが稼働中の場所で使います。</p>
<h2 id="wireless">倉庫と工場を離して置く</h2>
<p><code>/function mtno:phase75</code> で試験用の部品がそろいます。無線端末と無線中継器は「ストレージ・配線」タブの末尾にあります。無線に距離制限はありません。地上とネザーの間でも、両側のチャンクが読み込まれて稼働していれば使えます。</p>
<div class="steps11">
<section>'''+icon('controller')+'''<div><b>01　倉庫を用意</b><p>コントローラーの隣にドライブを置き、アイテムセルを入れます。コントローラーに隣接させた信号発電機をレバーでオンにします。</p></div></section>
<section>'''+icon('wireless_terminal')+'''<div><b>02　端末を登録</b><p>無線端末を持ち、コントローラーをShift＋右クリック。空中で右クリックすると、在庫・製作・工場管理が開きます。中継器は持ち歩く必要がありません。</p></div></section>
<section>'''+icon('wireless_relay')+'''<div><b>03　工場を接続</b><p>離れた場所で機械の隣に無線中継器を置き、登録済みの端末で中継器をShift＋右クリック。機械の「倉庫連携」で処理方法を指定します。</p></div></section>
</div>
<div id="radio14">
<div class="head13"><b>接続条件を試す</b><small>地上の倉庫からネザーの粉砕機へ</small></div>
<div class="map14">
<section><b>地上　倉庫側</b>'''+icon('signal_generator')+icon('controller')+icon('drive')+'''<small>発電機・コントローラー・ドライブ</small></section>
<aside id="route14"><span id="state14">接続中</span><div class="air14"></div><span id="power14">BE 供給</span></aside>
<section><b>ネザー　工場側</b>'''+icon('wireless_relay')+icon('crusher')+'''<small>無線中継器・粉砕機</small></section>
</div>
<div id="toggle14">
<button id="load14" aria-pressed="true">倉庫チャンク稼働中</button>
<button id="link14" aria-pressed="true">中継先を登録済み</button>
<button id="gen14" aria-pressed="true">発電機 ON</button>
</div>
<p id="hint14" aria-live="polite"></p>
<small>例では鉄の原石8個を入庫し、粉砕機を工場管理に設定済みとします。鉄粉の目標は12個で、予備電力はありません。</small>
</div>
<script>
(()=>{
 const el=k=>document.getElementById(k+"14");
 const flags=[true,true,true],keys=["load","link","gen"];
 const words=[["倉庫が未読込","倉庫チャンク稼働中"],["中継先が未登録","中継先を登録済み"],["発電機 OFF","発電機 ON"]];
 function render(){
  const [loaded,paired,power]=flags,ok=loaded&&paired;
  keys.forEach((key,i)=>{el(key).setAttribute("aria-pressed",String(flags[i]));el(key).textContent=words[i][+flags[i]];});
  el("radio").classList.toggle("offline14",!ok);
  el("state").textContent=ok?"接続中":"切断中";
  el("power").textContent=ok&&power?"BE 供給":"給電なし";
  el("hint").textContent=!loaded?"倉庫側のチャンクが稼働するまで、端末と中継器は接続を待ちます。":!paired?"端末から倉庫は開けます。端末で中継器をShift＋右クリックしてください。":!power?"倉庫は利用できます。発電を再開するまで粉砕機は電力待ちです。":"原石6個を粉砕して鉄粉12個を倉庫へ納品します。原石は2個残ります。";
 }
 keys.forEach((key,i)=>el(key).onclick=()=>{flags[i]=!flags[i];render()});render();
})();
</script>
<h3>持ち物を自動補充する</h3>
<p>登録済みの端末をメインハンド、松明などの見本をオフハンドに持ち、空中でShift＋右クリックします。端末をインベントリに入れておくと約1秒ごとに、持ち物とオフハンドの合計が1スタックになるまで倉庫から補充します。見本は消費しません。解除するときはオフハンドを空にして同じ操作をします。</p>
<p>対象は端末1台につき1品目。名前などの固有データも照合します。セル、スタックできない品、独自のForge能力を保存する品は対象外です。持ち物の空きや倉庫の在庫が足りない場合は入る分だけを補充します。</p>
<details><summary>製法・再接続・取り扱い</summary>
<p>作業台で配置自由。無線端末1台は有線端末・統合コア・共鳴アンテナ・高密度記憶素子を各1個。無線中継器2台は基礎機械筐体・統合ケーブル・統合コア・共鳴アンテナを各1個使います。</p>
<p>中継器を右クリックして接続先を確認できます。空手でShift＋右クリックすると切断されます。コントローラーを置き直したときは、同じ位置でも端末と中継器を登録し直します。別の倉庫に端末を登録すると自動補充設定は解除されます。</p>
<p>中継器はアイテム・電力・流体・熱を扱います。自動加工には「倉庫連携」や「工場管理」の設定が必要です。無線機能はチャンクを強制ロードしません。複数のコントローラーを同じ倉庫網に接続すると競合します。端末を譲ると登録先の倉庫を操作できるので取り扱いに注意してください。</p>
</details>
<h2 id="factory">鉄線を32本、常に倉庫に置く</h2>
<p>試験用の一式は <code>/function mtno:phase7</code> で入手できます。コントローラーか有線端末を開き、上部の「工場管理」から目標数を登録します。画面を閉じても、必要な区画が読み込まれている間は補充が続きます。</p>
<div class="steps11">
<section>'''+icon('controller')+'''<div><b>01　倉庫と電源</b><p>モジュールA、コントローラー、ドライブ、モジュールBの順に横一列に並べます。ドライブにアイテムセルを入れ、両端の各モジュールにはC4信号発電機とオンのレバーを付けます。</p></div></section>
<section>'''+icon('basic_module',True)+'''<div><b>02　工程の登録</b><p>空の両モジュールで右上の見出しを2回押し、「倉庫連携」のモードを右クリックして「工場管理」にします。Aには成長機、粉砕機、精錬機、圧延機を順に入れ、Bには切断機を入れます。</p></div></section>
<section>'''+icon('iron_wire')+'''<div><b>03　目標の保存</b><p>Aの成長機に鉄の原石のコアを取り付けます。各行を鉄のレシピに合わせ、端末の「工場管理」で鉄線を選択。目標数に32を入力して「保存」を押します。完成後に8本取り出してみましょう。</p></div></section>
</div>
<div id="factory13">
<div class="head13"><b>発注量を試算する</b><small>鉄線 4本 / 鉄板 1枚</small></div>
<div class="inputs13">
<label>目標の鉄線<input id="goal13" type="number" min="1" max="1000000000" value="32"></label>
<label>倉庫の鉄線<input id="stock13" type="number" min="0" max="1000000000" value="0"></label>
<label>加工中の鉄線<input id="busy13" type="number" min="0" max="1000000000" value="0"></label>
</div>
<div class="flow13" aria-live="polite">
<div>'''+icon("raw_iron_core")+'''<small>原石</small><b id="raw13"></b></div>
<div>'''+icon("iron_dust")+'''<small>鉄粉</small><b id="dust13"></b></div>
<div>'''+icon("smelter")+'''<small>インゴット</small><b id="ingot13"></b></div>
<div>'''+icon("iron_plate")+'''<small>鉄板</small><b id="plate13"></b></div>
<div>'''+icon("iron_wire")+'''<small>追加の鉄線</small><b id="wire13"></b></div>
</div>
<p id="result13"></p><small>ほかの注文や中間在庫がなく、十分な倉庫容量がある場合の必要総数です。鉄粉は2個、鉄線は4本ずつ作ります。1回分に満たない不足は切り上げ、余った分も倉庫に残します。</small>
</div>
<script>
(()=>{
 const get=k=>document.getElementById(k+"13");
 const n=k=>Math.min(1e9,Math.max(0,Math.floor(Number(get(k).value)||0)));
 function render(){
  const have=n("stock")+n("busy"),goal=Math.max(1,n("goal")),need=Math.max(0,goal-have);
  const plates=Math.ceil(need/4),raw=Math.ceil(plates/2);
  ["raw","dust","ingot","plate","wire"].forEach((k,i)=>get(k).textContent=[raw,raw*2,plates,plates,plates*4][i].toLocaleString("ja-JP"));
  get("result").textContent="不足 "+need.toLocaleString("ja-JP")+" 本　 /　納品後 "+(have+plates*4).toLocaleString("ja-JP")+" 本";
 }
 get("factory").addEventListener("input",render);render();
})();
</script>
<h3>管理画面の読み方</h3>
<p>「全品」には管理対象の機械が作れる品と登録済みの目標が並びます。「目標」は登録済みの品だけに絞り込みます。アイコンの上線は金が未達、緑が達成、灰色が一時停止です。品目にカーソルを合わせると、現在数、手配済み数、対応工程数、関連する材料が分かります。</p>
<p>目標は品目ごとに高・中・低の3段階。同じ優先度では登録順に材料を確保します。数字を編集して保存するかEnterキーで確定し、ボタンで優先度と一時停止を切り替えます。Shift＋削除で登録を解除します。停止や削除後も、すでに着手した分は完成して納品されます。</p>
<p>「10秒」は管理対象の工程が直近約10秒に倉庫へ納品した数（＋）と材料として確保した数（−）です。下段は稼働中の工程数と管理対象の平均消費電力です。集計はゲーム内時間に基づき、再読込でリセットされます。</p>
<details><summary>機械の設定と停止原因</summary>
<p>単体機械では「倉庫連携」のレシピ欄をクリックしてレシピを指定できます。見本を持っての指定にも対応します。成長機は装着コア、モジュールは各行のレシピを使います。組立機は内蔵の部品レシピが対象です。</p>
<p>工場管理は中間素材も共有倉庫に預けます。モジュール内のセルで加工を続ける場合は通常の連携設定を使ってください。切り替え前に既存の加工を終了し、入出力と内部在庫を空にします。切断時は元のコントローラー位置に再接続してください。</p>
<p>「材料・設備不足」は関連品を倉庫に入れるか対応設備を追加します。「循環を検出」は鉄粉とインゴットの相互変換などを確認します。「空き待ち」は倉庫を増設し、「信号待ち」「電力不足」は機械の信号設定と給電を確認します。コントローラーは1ネットワークに1台です。</p>
</details>
<h2 id="buffers">鉄板ラインの容量を配分する</h2>
<p><code>/function mtno:phase65</code> で試験用の部品を入手します。C4信号発電機を基礎モジュールの隣に置き、発電機にレバーを付けてオンにします。上から次の順で機械を入れ、1行目に鉄の原石のコアを装着してください。</p>
<div class="route11">
<div>'''+icon('t1_c4_grower')+'''<b>1　C4 成長機</b><small>鉄の原石</small></div>
<div>'''+icon('crusher')+'''<b>2　粉砕機</b><small>鉄粉 ×2</small></div>
<div>'''+icon('smelter')+'''<b>3　精錬機</b><small>鉄インゴット</small></div>
<div>'''+icon('roller')+'''<b>4　圧延機</b><small>鉄板 → 出力欄</small></div>
</div>
<p>右上の「アイテム搬送」から見出しを3回押すと「容量設定」が開きます。初期設定は自動です。内蔵4,096 SUを4行で分けると、各品目の上限は1,024 SU。成長機が先に動いても、粉砕機や精錬機の出力が入ります。</p>
<div id="example12">
<h3>最初の収穫を試算する</h3>
<div class="controls12">
<label>追加のT1アイテムセル<select id="cells12"><option value="0">なし</option><option value="1">1枚</option><option value="2">2枚</option><option value="4">4枚</option></select></label>
<label>1行目の上限<select id="mode12"><option value="0">自動配分</option><option value="512">指定　512 SU</option><option value="1024">指定　1,024 SU</option><option value="-1">無限（制限解除）</option></select></label>
<label>1行目の余剰分<select id="send12"><option value="0">上限で停止</option><option value="4096">倉庫へ · 空き4,096</option><option value="262144">倉庫へ · 空き十分</option></select></label>
</div>
<div id="bar12" aria-hidden="true"><i></i><i></i><i></i></div>
<div class="controls12" aria-live="polite"><div>内部に保管<b id="local12"></b></div><div>倉庫へ搬出<b id="remote12"></b></div><div>生産を見送る<b id="skip12"></b></div></div>
<small>空の4行ラインで、T1 C4 成長機の最大6,561個を試算。原石1個から鉄粉2個に増えるため、粉砕用に最低1 SUを空けます。倉庫の空きは納品まで変わらないものとします。</small>
</div>
<script>
(()=>{
 const el=id=>document.getElementById(id+"12");
 function preview(){
  const total=4096+1024*Number(el("cells").value),mode=Number(el("mode").value);
  const local=Math.min(6561,total-1,mode<0?total:mode||total/4);
  const remote=Math.min(6561-local,Number(el("send").value));
  [local,remote,6561-local-remote].forEach((n,i)=>{
    el(["local","remote","skip"][i]).textContent=n.toLocaleString("ja-JP")+" 個";
    el("bar").children[i].style.width=(100*n/6561)+"%";
  });
 }
 el("example").addEventListener("change",preview);preview();
})();
</script>
<p><b>上限を調整する</b>　行番号の隣で「自動 → 指定 → 無限」を切り替えます。指定は1,024 SUから始まり、− と ＋ で半分・2倍、右クリックかShift＋クリックで1 SUずつ変更できます。無限でも実際のセル容量は変わりません。ゲージにカーソルを置くと在庫数と加工中・納品待ちの数を確認できます。</p>
<p><b>余剰を倉庫へ送る</b>　コントローラーとセル入りドライブを接続し、対象の行を「全体設定」から「余剰→倉庫」に切り替えます。倉庫連携の「完成品を入庫」を使うときは、設定した信号条件や目標在庫数も適用されます。倉庫が途中で切れたら、元の位置にコントローラーを戻してください。未納品分から再開します。</p>
<details><summary>上限を変えても進まないとき</summary><p>同じ品目を作る行では在庫と予約を共有します。自動配分はレシピのある行を数え、一時停止中の行も含めます。上限を下げても在庫は消えません。レシピ1回分の完成品が入る上限を設定し、出力欄や内部の余分な在庫を回収してください。倉庫への余剰搬出でも空きを作れます。</p></details>
<h2 id="growth">最初の収穫まで</h2>
<div class="steps11">
<section>'''+icon('t1_grower',True)+'''<div><b>01　成長機</b><p>共通レシピの中央に植木鉢、上の左右に電子基板を置きます。信号発電機に隣接させ、レバーを入れます。</p></div></section>
<section>'''+icon('growth_base')+'''<div><b>02　成長基材 ×4</b><p>小麦の種、土、骨粉、ブルーストーンダストを各1個。作業台で配置自由です。</p></div></section>
<section>'''+icon('raw_iron_core')+'''<div><b>03　鉄の原石の成長コア</b><p>中央に基材1個、上下左右に鉄の原石を各1個。コアを成長機の左枠に入れると、T1なら20秒ごとに原石が1個できます。</p></div></section>
</div>
<p>試験用の一式は <code>/function mtno:phase6</code> で入手できます。コアは繰り返し使えます。空・満杯・停電のときは生産しません。コアを交換すると進捗はリセットされます。</p>
<h2 id="lab">成長コア図鑑　<span>108 CORES</span></h2>
<p>コアを選ぶと、作り方と倉庫直結時の理論生産量が変わります。すべてのコアをT1から使えます。初回は見本を4個集めてください。</p>
<div class="note"><b>成長基材の自給例</b>　成長機4台に小麦の種、土、骨、ブルーストーンダストのコアを装着します。骨を骨粉に加工し、4種類の材料を1個ずつ組み合わせると成長基材が4個できます。</div>
<p>火打石は粉砕機、エンチャントの瓶は経験値発電機の材料です。ネザースターや完成した中間部品を直接作るコアはありません。</p>
<div class="growth11">
<div class="pick11">
<input id="search11" type="search" aria-label="成長コアを全分類から検索" placeholder="名前・IDで全分類を検索" style="width:100%;min-width:0;padding:10px;background:#0d1c26;border:1px solid #497281;color:white;border-radius:7px">
<small id="found11" aria-live="polite"></small><div id="filters11"><button data-f="mineral" aria-pressed="true">鉱物・素材</button><button data-f="crop" aria-pressed="false">農林産物</button><button data-f="mob" aria-pressed="false">生物由来</button></div>
<div id="cores11">'''+''.join(f'<button data-f="{group}" data-k="{k}" data-time="{ticks}" aria-pressed="{str(k=="raw_iron").lower()}" title="{title} · {int(ticks)//20}秒" {"hidden" if group!="mineral" else ""}>{icon(k+"_core")}<span>{title}</span></button>' for group,k,title,ticks,color in growth)+'''</div>
</div>
<section class="view11">
<div id="chosen11"></div>
<p id="cost11"></p>
<div class="tune11">'''+''.join(f'<label>{name}<input id="{k}11" type="range" min="{a}" max="{b}" value="{a}"><output id="{k}Val11">{a}</output></label>' for k,name,a,b in [('tier','Tier',1,7),('pack','圧縮',0,9),('speed','速度',0,8),('eco','省電力',0,8)])+'''</div>
<div class="rate11" aria-live="polite"><small>毎分の生産数</small><div id="per11"></div><div id="watt11"></div><small id="parallel11"></small></div>
<code id="cmd11"></code>
</section>
</div>
<small>20 TPS、定格給電、倉庫の空き十分、目標0での長期平均です。個数は小数第2位、電力は小数第3位まで。通常出力では1スタックの空き、モジュールでは内部容量により並列数が制限されます。</small>
<script>
(()=>{
const el=id=>document.getElementById(id+'11'),rows=Array.from(el('cores').children);
let selected=rows.find(b=>b.dataset.k==='raw_iron');
const fmt=(n,d=2)=>n.toLocaleString('ja-JP',{maximumFractionDigits:d});
const q=x=>Math.round(x*16777216)/16777216;
function draw(){
const [t,c,s,e]=['tier','pack','speed','eco'].map(k=>{const n=+el(k).value;el(k+'Val').value=n;return n});
const lanes=9**c,ticks=+selected.dataset.time,rate=2**(t-1)*q(2**(s*t/28)),power=4*[0,1,1.75,3.25,5.75,10,18,32][t]*lanes*q(2**(s*t/28))*q(2**((s-2*e)*t/112));
const name=selected.textContent;
el('chosen').replaceChildren(selected.firstElementChild.cloneNode(),document.createTextNode(name));
el('cost').textContent='成長基材1個 ＋ '+name+'4個　·　T1で'+ticks/20+'秒・'+fmt(ticks*4)+' BE';
el('per').textContent=fmt(lanes*1200*rate/ticks)+' 個';
el('watt').textContent=fmt(power,3)+' BE/t';
el('parallel').textContent=fmt(lanes)+' 並列　·　'+fmt(ticks/rate,3)+' tick / 回';
el('cmd').textContent='/give @s mtno:'+selected.dataset.k+'_core';
}
function choose(b){
selected=b;
for(const x of rows)x.setAttribute('aria-pressed',x===b);
draw();
}
for(const b of rows)b.onclick=()=>choose(b);
let family='mineral';
function filter(){
 const term=el('search').value.trim().toLowerCase().replace(/^mtno:/,'');
 for(const t of el('filters').children)t.setAttribute('aria-pressed',!term&&family===t.dataset.f);
 for(const b of rows)b.hidden=term?!(b.textContent+' '+b.dataset.k+'_core').toLowerCase().includes(term):b.dataset.f!==family;
 const matches=rows.filter(b=>!b.hidden);
 el('found').textContent=(term?'全分類':'選択中の分類')+' ・ '+matches.length+' 件';
 document.querySelector('.view11').hidden=matches.length===0;
 if(matches.length)choose(matches.includes(selected)?selected:matches[0]);
}
for(const tab of el('filters').children)tab.onclick=()=>{
 family=tab.dataset.f;el('search').value='';filter();
};
el('search').oninput=filter;
filter();
for(const slider of document.querySelectorAll('.tune11 input'))slider.oninput=draw;
draw();
})();
</script>
<h2>鉄板を作り続ける4行</h2>
<div class="route11">'''+''.join('<div>'+icon(k,True)+'<b>'+str(i)+'　'+n+'</b><small>'+out+'</small></div>' for i,(k,n,out) in enumerate([('grower','成長機','原石 ×1'),('crusher','粉砕機','鉄粉 ×2'),('smelter','精錬機','インゴット ×2'),('roller','圧延機','鉄板 ×2')],1))+'''</div>
<p>基礎モジュールに上の順で機械を入れ、1行目の緑枠に鉄の原石の成長コアを挿します。2行目以降を鉄のレシピ、出力を自動選別にします。C3信号発電機で給電すると、完成した鉄板だけが出力に出ます。各行の数量は原石1個分の合計です。</p>
<p>右上から「倉庫連携」に切り替え、「完成品を入庫」にすると、モジュールの鉄板を接続中の倉庫へ送れます。成長コアを外すには、必要に応じて「行別強化」でロックを解除します。成長機を取り外す前にコアを取り出してください。</p>
<div class="note"><b>一定数を維持する例</b>　単体の成長機でエンダーパールのコアを装着し、倉庫連携で目標を100に設定してから「倉庫直結加工」を選びます。倉庫から取り出した分だけ再び生産します。既存の出力欄の品は手で回収してください。連携をOFFにすると通常出力に戻ります。生産自体を止めるときはコアを抜きます。</div>
<h2 id="lanes">4行を個別に強化する</h2>
<p>試験用の一式は <code>/function mtno:phase55</code> で入手できます。基礎モジュールを開き、右上の見出しを押すと、アイテム搬送 → 行別強化 → 倉庫連携 → 容量設定の順に切り替わります。</p>
<div class="rack10">
<div>'''+icon('basic_module',True)+'''<div><b>基礎モジュール</b><br><small>行別強化の設定例</small></div></div>
'''+''.join('<div>'+icon(k)+'<b>'+str(i)+'　'+name+'</b><span>'+icon('t1_speed_upgrade')+' × '+str(s)+'</span><span>'+icon('t1_efficiency_upgrade')+' × '+str(e)+'</span></div>' for i,(k,name,s,e) in enumerate([('t1_c1_crusher','粉砕',0,4),('smelter','精錬',8,8),('roller','圧延',6,4),('cutter','切断',6,4)],1))+'''
</div>
<p>左が速度、右が省電力。各行にそれぞれ8枚まで入ります。上の例では、原石1個から鉄粉が2個できるため、後段の精錬を優先しています。カードは行に残り、機械を差し替えても使えます。モジュールを撤去するとカードも回収できます。</p>
<p>「自動」は電力の余裕に合わせて速度カードの有効枚数を調整します。「固定」は装着枚数を維持し、電力不足に応じて減速します。行の一時停止は進捗を保持し、ロックはレシピの誤変更を防ぎます。Shift＋カーソル移動でも4行の材料を確認できます。</p>
<h2 id="link10">倉庫から必要な分だけ加工する</h2>
<p>統合ケーブルで制御器、ドライブ、端末、粉砕機をつなぎ、ドライブに統合セルを入れます。粉砕機に信号発電機を隣接させ、レバーで起動します。信号条件も試すときは、発電機から加工機まで統合ケーブルを1本挟んでください。</p>
<ol><li>鉄の原石を倉庫へ128個入れ、粉砕機の入力と出力を空にします。</li><li>右上を押して「倉庫連携」を表示します。上段を左右クリックして鉄の原石 → 鉄粉2個を選択します。原石の見本をカーソルに持ってクリックしても指定できます。</li><li>目標100、残す30に設定します。「変更単位」を左クリックすると10倍、右クリックすると1/10になります。目標は10²で1回、残す数は10¹で3回加算すると簡単です。</li><li>「連携 OFF」を押して「倉庫直結加工」にします。鉄粉100個が倉庫に並び、原石は78個残ります。鉄粉を取り出すと不足分を再び加工します。</li></ol>
<div class="calc10">
<div><b>鉄粉の補充を試す</b><small>鉄の原石128個・鉄粉0個から開始</small></div>
<label>目標 <output id="goalText10"></output><input type="range" id="goal10" value="100" min="0" max="256"></label>
<label>残す <output id="keepText10"></output><input type="range" id="keep10" value="30" min="0" max="128"></label>
<div aria-live="polite">'''+icon('iron_dust')+'''<b id="result10"></b></div>
</div>
<script>
(()=>{
const el=id=>document.getElementById(id+'10');
function show(){
const goal=+el('goal').value,keep=+el('keep').value;
const batches=Math.min(128-keep,Math.floor((goal||256)/2));
el('goalText').value=goal||'無制限';el('keepText').value=keep;
el('result').textContent='鉄粉 '+(2*batches)+' 個　／　原石 残り '+(128-batches)+' 個';
}
for(const key of ['goal','keep'])el(key).addEventListener('input',show);
show();
})();
</script>
<p>目標0は無制限です。直結加工は1回分の完成品が目標に収まる範囲で予約します。目標が奇数で鉄粉が1個だけ足りない場合は待機します。加工中に倉庫が外れたり満杯になったりしても、納品まで完成品を保持します。「取消・回収」で加工前の材料か加工済みの製品を足元に戻せます。</p>
<details><summary>モジュールと通常機械の補充・入庫・信号条件</summary>
<p>「材料を補充」は倉庫から入力欄へ、「完成品を入庫」は出力欄から倉庫へ移します。「補充＋入庫」は両方を行います。基礎モジュールでは上段の #1～#4 で補充元のレシピを選びます。原石から鉄線までの4工程なら、#1 に粉砕を設定し、出力は自動選別、目標はまず0にすると全工程を試せます。</p>
<p>補充の目標は選んだレシピの製品、入庫の上限は実際の出力品ごとに判定します。多段ラインの最終製品から所要数を逆算する機能はありません。厳密な単一製品の補充には通常機械の「倉庫直結加工」を使います。切断機などで材料補充を使う場合は本体のモードも合わせます。</p>
<p>信号条件は常時・ON・OFFの3段階です。直結では加工、補充と入庫では倉庫との移動を制御します。投入済み材料の通常加工や従来の自動搬出は独立しています。倉庫連携だけで搬出したい場合は自動搬出をOFFにします。今回の条件設定はアイテム用です。</p>
</details>
<h2 id="unified">統合ケーブルと統合セル</h2>
<div class="net9">'''+''.join('<div>'+icon(k)+'<b>'+name+'</b></div>' for k,name in [('controller','制御器'),('unified_cable','統合配線'),('drive','ドライブ'),('terminal','端末'),('t1_unified_cell','統合セル'),('storage_meter','メーター')])+'''</div>
<p>チートを有効にしたワールドで空き18枠を用意し、<code>/function mtno:phase5</code> を実行します。</p>
<ol><li>コントローラーの隣に統合ケーブルを数本つなぎます。コントローラーの別の面にドライブと端末を置き、ドライブにT1統合セルを1枚挿します。</li>
<li>信号発電機と精錬機をそれぞれケーブルに隣接させます。発電機のレバーをオンにして、端末にアイテムを預けます。水入りバケツをケーブルに使うと、同じセルに水も入ります。</li>
<li>熱抵抗器を追加で接続すれば電力を熱に変換できます。砂を精錬機に入れると熱を優先して消費し、液体XPが倉庫に戻ります。ガラスも入庫するには、ケーブル側を出力面に設定して自動搬出をオンにします。</li>
<li>倉庫メーターを持って統合ケーブルか制御器を右クリックすると、各資源の残高と現在の上限がチャットに出ます。</li></ol>
<p>1 SUをアイテム1個、32 BE、1,000 mB、32 HUのいずれかに使えます。統合セルの容量は4種で共有します。例えばT1統合セルで鉄100個と水1,000 mBを保管すると、残りは3,995 SUです。専用セルに空きがあればそちらから先に入ります。</p>
<div class="cap9">
<label>Tier <input id="tier9" type="range" min="1" max="7" value="1"></label>
<label>圧縮 <input id="pack9" type="range" min="0" max="9" value="0"></label>
<div id="cells9"></div><strong id="total9"></strong><br><span id="units9"></span>
<p>アイコンを選ぶと容量と入手コマンドが切り替わります。</p><code id="cmd9"></code>
</div>
<script>
(()=>{
const rows='''+cell_rows()+''',get=id=>document.getElementById(id);
let pick=4;
function render(){
 const t=+get('tier9').value,c=+get('pack9').value,options=rows[(t-1)*10+c];
 const su=(pick===4?4096n:1024n)*2n**BigInt(t-1)*9n**BigInt(c);
 get('total9').textContent='T'+t+' C'+c+'　'+su.toLocaleString('en-US')+' SU';
 const fmt=n=>n.toLocaleString('en-US');
 const values=[fmt(su)+' 個',fmt(su*32n)+' BE',fmt(su*1000n)+' mB',fmt(su*32n)+' HU'];
 get('units9').textContent=pick===4?'単一資源の上限　'+values.join(' ／ '):values[pick];
 get('cells9').innerHTML=options.map(([key,img],i)=>'<button type="button" aria-pressed="'+(i===pick)+'">'+img+['品','電力','流体','熱','統合'][i]+'</button>').join('');
 Array.from(get('cells9').children).forEach((b,i)=>b.onclick=()=>{pick=i;render()});
 get('cmd9').textContent='/give @s mtno:'+options[pick][0];
}
get('tier9').oninput=get('pack9').oninput=render;render();
})();
</script>
<table><thead><tr><th>作るもの</th><th>作業台での製作方法</th></tr></thead><tbody>
<tr><td>統合コア ×4</td><td>中央に制御回路、上下にブルーストーンダスト、左右に金線。</td></tr>
<tr><td>統合ケーブル ×4</td><td>アイテムパイプ・電力ケーブル・流体パイプ・熱伝導管を各1本と統合コア1個。</td></tr>
<tr><td>統合セル</td><td>同じTier・圧縮段階の専用セル4種を各1枚と統合コア1個。容量は同格の専用セル4枚分。</td></tr>
<tr><td>セルの強化</td><td>同じ圧縮段階の次Tierキット。作業台では空セルのみ。ドライブでは中身を保持。</td></tr>
<tr><td>圧縮・解凍</td><td>同一の空セル9枚を3×3で圧縮。圧縮した空セル1枚で1段下の9枚に戻ります。</td></tr>
<tr><td>倉庫メーター</td><td>板ガラス、統合コア、センサー各1個。</td></tr>
</tbody></table>
<p>セルを材料にできるのは中身も名前もないときだけです。ドライブに入ったセルを取り出しても記録は残ります。モジュールの拡張枠でも統合セル内のアイテムを使えます。ほかの資源はそのまま保持されます。</p>
<details id="bulk9"><summary>試験用ワールドでC9の一括粉砕を試す</summary>
<p>チート有効時のコマンドです。3行目は鉄の原石387,420,489個が入ったテスト用のセルを生成します。</p>
<p><code>/give @s mtno:t1_c9_signal_generator</code></p>
<p><code>/give @s mtno:t1_c9_crusher</code></p>
<p><code>/give @s mtno:t7_c9_unified_cell{MTNO:{ITEM:{Used:387420489L,Entries:[{Key:{id:"minecraft:raw_iron",Count:1b},Amount:387420489L}]}}}</code></p>
<p><code>/give @s mtno:basic_module</code></p>
<p>C9信号発電機に基礎モジュールを隣接させます。モジュール左側の先頭枠にT1 C9粉砕機、右下の拡張枠に上の統合セルを入れ、鉄の原石のレシピが選ばれていることを確認します。ほかの機械を外してレバーで発電機を起動すると、定格40 tickで鉄粉774,840,978個ができます。内蔵在庫、拡張セルと出力欄の合計です。拡張セルだけをドライブに移すとその分を端末で確認できます。</p>
</details>
<div class="tier7">'''+tier_strip()+'''</div>
<h2>クリエイティブの5タブ</h2>
<p><b>素材・部品</b> に鉱石と部品があります。<b>ストレージ・配線</b> に倉庫設備、ケーブル、セルがあります。先頭5行に設備・部品と未圧縮セル、その下は1行ごとにC1～C9です。<b>機械・強化</b> の先頭は基礎モジュール。その後にT1～T7の加工機と発電機、強化キットとカードが並びます。</p>
<p><b>資源生成</b> に成長コア108種類と成長基材があります。<b>圧縮</b> は1行に同じ機種とTierが並び、左端がC1、右端がC9です。枠色と下の目盛りがTier、金色の数字が圧縮段階を示します。側面と上面では帯の長さでも判別できます。</p>
<div class="selector8">
<label for="row8">圧縮タブの行を選択 ▼</label> <select id="row8"></select>
<div id="strip8"></div>
<code id="give8" aria-live="polite"></code>
</div>
<script>
(()=>{
const rows='''+compressed_rows()+''';
const select=document.querySelector('#row8'),strip=document.querySelector('#strip8');
let column=0;
rows.forEach(([name],i)=>select.add(new Option((i+1)+'　'+name,i)));
function render(){
  const cells=rows[+select.value][1];
  strip.innerHTML=cells.map(([key,img],i)=>'<button type="button" title="mtno:'+key+'" aria-pressed="'+(column===i)+'">'+img+'C'+(i+1)+'</button>').join('');
  const show=()=>{document.querySelector('#give8').textContent='/give @s mtno:'+cells[column][0]};
  Array.from(strip.children).forEach((button,i)=>button.onclick=()=>{
    strip.children[column].setAttribute('aria-pressed','false');
    column=i;button.setAttribute('aria-pressed','true');show();
  });show();
}
select.value='1';select.onchange=render;render();
})();
</script>
<p>上で圧縮段階を選ぶと入手コマンドが表示されます。通常のT1粉砕機は <code>mtno:t1_crusher</code>、C1は <code>mtno:t1_c1_crusher</code> です。</p>
<section class="comp7">
<div class="nine7">'''+icon('t1_crusher')*9+'''</div><div class="to7">→</div><div>'''+icon('t1_c1_crusher')+'''<b> C1</b></div>
<div class="rules7"><b>同じ機械を9マスに1台ずつ</b><p>作業台か組立機の3×3で圧縮。1枠に9台を重ねると圧縮できません。圧縮した機械を1台だけ置くと元の9台に戻ります。キットも同じ方法です。端末では完成品の名前で検索して圧縮・解凍・強化を注文できます。作業台では金床で付けた名前などは引き継がれません。</p></div></section>
<p>JEIを使う場合は Forge 1.20.1 用のJEIをクライアントに追加します。アイテムにカーソルを合わせ、初期設定で <kbd>R</kbd> は作り方、<kbd>U</kbd> は用途。例えばT1粉砕機に <kbd>U</kbd> で圧縮と強化を探せます。精錬機はかまど、組立機は作業台のレシピも参照します。</p>
<details id="book"><summary>作業台の通常レシピ 108件　／　材料と配置を見る</summary>
<input id="find7" type="search" placeholder="完成品・材料名・IDで検索　例　銅線" aria-label="作業台レシピを検索">
<div id="entries">'''+recipe_book()+'''</div><p id="miss7" hidden>該当なし。鉄板や銅線の加工は下の機械加工表を参照してください。</p>
</details>
<details><summary>鉱石・金属の機械加工を見る</summary><p>銅・鉄・金に共通です。例として銅インゴット1個を圧延機で銅板にし、切断機をワイヤーモードにすると銅線4本になります。</p>
<table><thead><tr><th>機械</th><th>投入</th><th>出力</th></tr></thead><tbody>
<tr><td>粉砕機</td><td>原石1個 / インゴット1個</td><td>粉2個 / 粉1個</td></tr>
<tr><td>精錬機・かまど・溶鉱炉</td><td>粉1個</td><td>インゴット1個</td></tr>
<tr><td>圧延機</td><td>インゴット1個</td><td>板1枚</td></tr>
<tr><td>切断機</td><td>板1枚</td><td>線4本 / 棒2本</td></tr>
<tr><td>圧縮機</td><td>インゴット9個</td><td>金属ブロック1個</td></tr>
<tr><td>圧縮機</td><td>ブルーストーンダスト9個</td><td>ブロック1個</td></tr>
<tr><td>粉砕機</td><td>ブルーストーンブロック1個</td><td>ダスト9個</td></tr>
</tbody></table></details>
<script>
document.querySelector('#find7').addEventListener('input',e=>{
let count=0;
const needle=e.target.value.toLowerCase().trim().replace(/^mtno:/,'');
for(const node of document.querySelectorAll('.entry')){
 node.hidden=!(node.dataset.id+' '+node.textContent).toLowerCase().includes(needle);
 if(!node.hidden)count++;
}
document.getElementById('miss7').hidden=count>0;
});
</script>
<section id="upgrade">
<div class="boot"><div class="bootart">'''+icon('signal_generator',True)+icon('assembler',True)+icon('crusher',True)+'''</div><div><b>試験用ワールドで始める</b><p>空き16枠を用意し、コマンドを実行。C2信号発電機を置き、レバーを取り付けてオンにします。隣接する機械に324 BE/tを供給できます。</p><code>/function mtno:phase4</code></div></div>
<h2><span>01</span>組立機でチェストを作る</h2>
<div class="p4how"><div class="bench" aria-label="中央を空けて周囲8マスに板材を配置">'''+''.join('<span>'+('板材' if i!=4 else '')+'</span>' for i in range(9))+'''</div><div>
<b>クラフト 3×3　→　完成予定　→　製作開始</b>
<p>発電機の隣に組立機を設置。中央を空け、周囲8マスに板材を入れて「製作開始」を押すと、T1では1秒でチェストが1個できます。材料を置くだけでは消費しません。</p>
<p>旧版の組立機はモードボタンから3×3に切り替えます。「部品」「筐体」へ戻す前に下2段を空けてください。端末からの注文は入出力欄が空ならどのモードでも受けられます。</p></div></div>
<p>通常の定形・不定形レシピとMTNOの強化・圧縮・解凍に対応。固有情報のある材料や特殊レシピには制限があります。返却容器があるときは1回ずつ製作します。</p>
<h2 id="scale"><span>02</span>粉砕機9台を1台にまとめる</h2>
<p>作業台の9マスに同じ粉砕機を1台ずつ置くとC1になります。T2キットも9個でC1に圧縮し、設置したC1粉砕機に使います。鉄の原石を9個入れると、63 BE/tの供給で1秒後に鉄粉18個ができます。</p>
<div class="lab" id="powerLab">
<div class="sliders"><b>粉砕機の能力を比較</b>
<label>Tier<input id="level4" type="range" min="1" max="7" value="2"><output id="vlevel4"></output></label>
<label>圧縮<input id="pack4" type="range" min="0" max="9" value="1"><output id="vpack4"></output></label>
<label>速度<input id="speed4" type="range" min="0" max="8" value="0"><output id="vspeed4"></output></label>
<label>省電力<input id="eco4" type="range" min="0" max="8" value="0"><output id="veco4"></output></label>
<label>供給率<input id="share4" type="range" min="0" max="100" value="100"><output id="vshare4"></output></label>
<label class="toggle4"><input type="checkbox" id="auto4" checked>速度を自動調整</label></div>
<div class="labresult" aria-live="polite"><small>全台稼働時の理論値</small><strong id="batch4"></strong><p id="speedout4"></p><div class="bar"><i id="bar4"></i></div><p id="energy4"></p><p id="cost4"></p><small>材料と出力に空きがある場合の連続換算。実際はスタック数、内部在庫、搬送、tickで制限されます。</small></div></div>
<script>
(()=>{
const el=k=>document.getElementById(k), num=x=>x.toLocaleString('ja-JP',{maximumFractionDigits:3});
const quant=x=>Math.round(x*16777216)/16777216;
function update(){
 const [t,c,s,e,p]=['level4','pack4','speed4','eco4','share4'].map((id,i)=>{
   const x=+el(id).value;el('v'+id).textContent=['T','C','','',''][i]+x+(i==4?'%':'');return x;});
 const n=9**c, speed=k=>2**(t-1)*quant(2**(k*t/28)), cost=k=>4*[0,1,1.75,3.25,5.75,10,18,32][t]/2**(t-1)*quant(2**((k-2*e)*t/112));
 const demand=speed(s)*cost(s),budget=demand*p/100;
 let k=s;
 if(el('auto4').checked)while(k>0&&budget<=speed(k-1)*cost(k))k--;
 const rate=Math.min(speed(k),budget/cost(k));
 el('batch4').textContent=num(n)+' 台並列';
 el('speedout4').textContent='実効 '+num(rate)+'倍速 ・ 速度 '+k+' 枚有効';
 el('bar4').style.width=(100*rate/speed(s))+'%';
 el('energy4').textContent='要求 '+num(n*demand)+' BE/t　消費 '+num(n*rate*cost(k))+' BE/t';
 el('cost4').textContent='原石1個あたり '+num(40*cost(k))+' BE ・ '+(rate?num(2/rate)+' 秒相当':'停止');
}
el('powerLab').addEventListener('input',update);update();
})();
</script>
<p>圧縮はC9まで。圧縮した機械やキットを1個だけ作業台に置くと、1段階下の9個に戻ります。信号発電機は圧縮で発電量が増えます。基礎モジュールの4枠には強化・圧縮済みの加工機も装着できます。</p>
<p>圧縮機械に次のTierの通常キットをメインハンドで使うと「倉庫強化」が表示されます。機械に隣接する倉庫設備・アイテムパイプから1つの倉庫に接続し、表示される必要数を確認して押します。手持ちの見本は残ります。</p>
<h2><span>03</span>強化キットとアップグレード</h2>
<div class="kitstrip">'''+''.join('<div>'+icon('tier_'+str(i)+'_kit')+'<b>T'+str(i)+'　'+name+'</b><small>'+material+'</small></div>' for i,(name,material) in enumerate(zip(['改良','高度','精鋭','究極','量子','特異点'],['鉄インゴット','共鳴結晶','仮想化コア','空間制御コア','量子コア','特異点コア']),2))+'''</div>
<p>キットの中央に上記の材料を1個置きます。周囲の部品は<a href="#book">レシピ一覧</a>に掲載しています。キットを設置済み機械に使うか、作業台・組立機で機械と組み合わせます。T1から1段階ずつ強化します。</p>
<div class="cardrow">'''+icon('t1_speed_upgrade')+'''<div><b>速度　最大8枚</b><p>中央に基礎回路、上下に金線、左右に砂糖。自動では割当電力に応じて速度が最も高くなる枚数を選びます。</p></div></div>
<div class="cardrow">'''+icon('t1_efficiency_upgrade')+'''<div><b>省電力　最大8枚</b><p>中央に基礎回路、上下に銅線、左右にブルーストーンダスト。T7で同格の両方8枚を有効にすると速度4倍、1回あたりの消費は約71%です。</p></div></div>
<p>専用枠は加工機GUIの右下。＋と−で有効数の上限を変更します。通常採掘ではカードも機械の中に保持します。機械アイテムにはTierと圧縮段階が残ります。</p>
</section>
<p class="note">試験用ワールドで空き19枠を用意し、<code>/function mtno:phase3</code> を実行します。以下の2つの実験に使う機材が揃います。サバイバルではレシピ本を使ってください。</p>
<h2 id="plan"><span>01</span>棒がなくても、松明を注文する</h2>
<p>信号発電機・組立機・基礎コントローラー・セルドライブを隙間なく並べ、レバーで発電します。ドライブにアイテムセルを挿し、コントローラーを開いて原木1個と石炭8個を Shift＋クリックで預けます。組立機の入出力欄は空にしておきます。</p>
<p>「製作」で <code>torch</code> を検索し、通常の松明をクリックして数量を確認し、発注します。1回なら松明4本と余りの棒3本・板材2枚、最初から Shift＋クリックで8回注文すれば松明32本が倉庫に戻ります。どちらも「在庫」で受け取れます。</p>
<div class="calculator" id="torch"><div><b>松明の製作シミュレーター</b>
<p>石炭と原木は十分にあるものとして、すでにある棒と板材の数を変えてみてください。</p>
<div class="choice"><label><input name="order" type="radio" value="1" checked>1回・松明4本</label><label><input name="order" id="order" type="radio" value="8">8回・松明32本</label></div>
<label class="quantity">棒<input type="range" min="0" max="8" value="0" id="sticks"><strong id="ns"></strong></label>
<label class="quantity">板材<input type="range" min="0" max="4" value="0" id="boards"><strong id="nb"></strong></label></div>
<div class="readout" role="status"><small id="cost"></small><strong id="elapsed"></strong><b id="steps"></b><small id="left"></small></div></div>
<script>
function planTorch(){
 const el=id=>document.getElementById(id), value=id=>Number(el(id).value);
 const n=el('order').checked?8:1,s=value('sticks'),p=value('boards');
 const stickJobs=Math.ceil(Math.max(0,n-s)/4),logJobs=Math.ceil(Math.max(0,2*stickJobs-p)/4);
 el('ns').textContent=s+'本';el('nb').textContent=p+'枚';
 el('cost').textContent='石炭 '+n+'個・原木 '+logJobs+'個を使用';
 const total=n+stickJobs+logJobs;
 el('elapsed').textContent=total+' 秒';
 el('steps').textContent='板材 '+logJobs+'回 ＋ 棒 '+stickJobs+'回 ＋ 松明 '+n+'回';
 el('left').textContent='終了後の在庫　板材 '+(p+4*logJobs-stickJobs*2)+'枚・棒 '+(s+4*stickJobs-n)+'本 ／ 定格 '+(40*total)+' BE';
}
document.querySelector('#torch').oninput=planTorch;
document.querySelector('#order').onchange=planTorch;planTorch();
</script>
<p>通常の3×3以内の定形・不定形レシピと対象の13機種と注文専用モジュールから経路を探します。循環する経路やセルを使うレシピは除外します。</p>
<p>T1組立機は1工程につき1秒、40 BEです。原木から松明を8回分作ると、板材1回・棒2回・松明8回の計11工程で440 BEかかります。待機時間や並列数によって所要時間は変わります。</p>
<h2 id="module"><span>02</span>鉄の原石1個を鉄線8本に変える</h2>
<div class="rintro">'''+icon('basic_module',True)+'''<div><b>基礎モジュール　T1</b><p>上の両隅に機械フレーム、上に演算回路、左右に基礎歯車、下に基礎機械筐体、中央に基礎コントローラーを置いてクラフトします。基礎モジュールの稼働に外部倉庫は不要です。</p></div></div>
<p>信号発電機に隣接させるか、電力ケーブルで接続します。右クリックで開いて、次の4台を左側の機械枠に1台ずつ入れます。新規装着時は鉄の加工が選ばれます。</p>
<div class="rackdemo">'''
for i,(k,cost,result,output) in enumerate([('crusher','鉄の原石 ×1','iron_dust','鉄粉 ×2'),('smelter','鉄粉 ×1',None,'鉄インゴット ×1'),('roller','鉄インゴット ×1','iron_plate','鉄板 ×1'),('cutter','鉄板 ×1','iron_wire','鉄線 ×4')]):
    sheet+=f'<div><span>0{i+1}</span><b>{icon(k,True)}{label(k)}</b><div>{cost}</div><span>→</span><div>{icon(result) if result else ""}{output}</div></div>'
sheet+='''
</div>
<p>左下の入力欄に鉄の原石を1個入れます。4台は内部在庫を共有するため、行の間の配線は不要です。1台の発電機でも動きます。4台が同時に動くときに必要な電力は合計12 BE/tで、信号発電機3台分です。</p>
<table><thead><tr><th>操作</th><th>動作</th></tr></thead><tbody>
<tr><td>行の左／右クリック</td><td>レシピを順／逆に切り替えます。切断機なら鉄線の次が鉄の棒です。加工中は変更できません。</td></tr>
<tr><td>見本を持って行を押す</td><td>材料や製品に対応するレシピを選びます。精錬機では焼きたい材料を持ちます。見本は消費しません。</td></tr>
<tr><td>自動選別</td><td>ほかの行の材料になる中間品は内部に残し、完成品を右の出力欄に出します。再度押すと出力する行を指定し、さらに進めると内部保管になります。</td></tr>
<tr><td>停止・再開</td><td>新しい加工を止めます。進行中の加工が終わると機械を抜き差しできます。</td></tr>
<tr><td>取出・取消</td><td>「取出」は内部在庫の1種類を空の出力欄に移動します。「取消」は仕掛かり中の材料を落とし、全行を停止します。完成済みなら完成品を返します。</td></tr>
<tr><td>右下の2枠</td><td>アイテムセルと統合セルで、基本4,096個の内部在庫を拡張します。取り外したセルにはそのセルに入っていた品が残ります。</td></tr>
</tbody></table>
<p>機械枠には粉砕機・精錬機・圧延機・切断機・圧縮機・組立機・成長機・溶融炉・熱抵抗器・洗浄機・遠心分離機・蒸留機・電解分離機・化学反応機・発電機を装着できます。組立機の内部レシピは基礎部品用です。レシピの組み合わせが循環すると新規加工を停止します。モジュールの中に別のモジュールを入れることはできません。</p>
<div class="note">初期状態では、製品は右の出力欄で止まります。チェストや倉庫に送る場合は、右の面設定で出力面を選び、自動搬出をONにします。精錬機で発生する液体XPはモジュールの外側に流体パイプをつないで回収できます。</div>
<div class="eyebrow">PHASE 02　/　WIRED STORAGE</div>
<h2 id="xp"><span>01</span>精錬機から流体パイプで回収する</h2>
<p>試験用ワールドでチートが有効なら、空き21枠を用意して <code>/function mtno:phase2</code> を実行します。下の5ブロックをこの順で、面が接するように並べます。</p>'''
def row(names,notes,foot):
    text='<div class="line">'
    for name,detail in zip(names,notes):
        art=icon(name,name in machines)
        title=dict(controller='制御器',signal_generator='発電機',drive='ドライブ',fluid_pipe='流体管').get(name,label(name))
        text+=f'<div class="step">{art}<b>{title}</b><small>{detail}</small></div>'
    return text+'<div class="result">'+foot+'</div></div>'
sheet+=row(['signal_generator','smelter','fluid_pipe','controller','drive'],
           ['4 BE/t','砂 ×10','100 mB','端末内蔵','流体セル'],
           'ガラス 10個 <em>＋</em> 液体XP 100 mB <em>＝</em> 1 XP')
sheet+='''
<ol>
<li>信号発電機にレバーを付けてオンにします。制御器は「基礎コントローラー」、流体管は「流体パイプ」です。</li>
<li>セルドライブに<b>流体セル</b>を入れて、精錬機の一番左の枠に砂を10個入れます。アイテムの自動搬出はOFFのままで構いません。</li>
<li>約20秒後、ガラスは精錬機に、経験値は流体セルに残ります。空の手で基礎コントローラーを右クリックし、<b>「引出1」</b>で1 XPを受け取ります。「預ける1」で戻せます。</li>
</ol>
<div class="calculator"><div><b>液体XPの計算</b><p>通常のかまどレシピを使い、定格で1個2秒。レシピが付与する経験値を100倍すると mB になります。</p>
<div class="choice"><label><input type="radio" name="food" value="10" checked>砂</label><label><input type="radio" name="food" value="35" id="food">ジャガイモ</label><label><input type="radio" name="food" value="100">金の原石</label><label><input type="radio" name="food" value="0">鉄粉</label></div>
<label class="quantity"><input type="range" id="n" min="1" max="64" value="10"><strong id="qty"></strong></label></div>
<div class="readout" role="status"><small>流体セルへの入庫量</small><strong id="mb"></strong><div class="bar"><i id="meter"></i></div><b id="withdraw"></b><small id="seconds"></small></div></div>
<script>
const byId=id=>document.getElementById(id);
function recalc(){
 const n=Number(byId('n').value),mb=n*Number(document.querySelector('input[name=food]:checked').value);
 byId('qty').textContent=n+' 個';
 byId('mb').textContent=mb.toLocaleString('ja-JP')+' mB';
 byId('meter').style.width=(mb===0?0:mb%100||100)+'%';
 byId('withdraw').textContent=Math.floor(mb/100)+' XPを引き出し、残り '+(mb%100)+' mB';
 byId('seconds').textContent='定格で '+(2*n)+' 秒　/　'+(160*n).toLocaleString('ja-JP')+' BE';
}
document.querySelectorAll('input[name=food]').forEach(i=>i.onchange=recalc);byId('n').oninput=recalc;recalc();
</script>
<p>液体XP 100 mB は経験値1ポイントです。レベルとは単位が違います。100 mB未満でもセルに残り、次の精錬分と合算されます。上の計算は標準のレシピを使った例です。</p>
<div class="note">パイプがないときやセルが満杯のときは、精錬機の「XP」に未回収量が残ります。完成品を手で取ると残額が経験値オーブになります。1 XP未満の端数は確率で丸めます。配管へ送った分が再びオーブになることはありません。ホッパーでの搬出ではオーブは出ません。</div>
<p>流体パイプだけを精錬機に接続して、Forgeの流体ハンドラーから液体XPを吸い出すこともできます。コントローラーに接続したパイプは、倉庫の流体を公開します。液体XPのIDは <code>mtno:liquid_xp</code> です。</p>
<h2 id="store"><span>02</span>端末から基礎回路を注文する</h2>
<p>上の構成を使う場合は、制御器の空いている面に組立機、組立機の隣に2台目の発電機を置きます。下は倉庫だけを試すときの別の配置例です。1つのネットワークに制御器は1台です。</p>'''
sheet+=row(['signal_generator','assembler','controller','drive','terminal'],
           ['4 BE/t','2 BE/t','注文受付','アイテムセル','検索・入出庫'],
           '銅 2個 <em>＋</em> ダスト 1個 <em>→</em>'+icon('basic_circuit')+'基礎回路 6個')
sheet+='''
<ol>
<li>セルドライブに<b>アイテムセル</b>を挿し、発電機のレバーをオンにします。組立機の入力枠と出力枠はすべて空にしておきます。</li>
<li>制御器か有線端末を開き、銅インゴット16個とブルーストーンダスト8個をそれぞれ Shift＋クリックで預けます。</li>
<li>「製作」で <code>basic_circuit</code> を検索し、基礎回路をShift＋クリック。48個の見積もりを確認して「予約して発注」を押します。</li>
</ol>
<table><thead><tr><th>やりたいこと</th><th>端末での操作</th></tr></thead><tbody>
<tr><td>入庫</td><td>手持ちの品を Shift＋クリック。カーソルに持って一覧をクリックしても入庫できます。</td></tr>
<tr><td>取り出し</td><td>「在庫」の品を左クリックで最大1スタック、右クリックで1個。手持ちに空きが必要です。</td></tr>
<tr><td>絞り込み</td><td>表示名かIDを入力。ホイールまたは左右のボタンでページを切り替えます。</td></tr>
<tr><td>注文</td><td>「製作」で材料を確認してクリック。＊は同じタグなどに複数の候補があります。専用加工は表示された機械、セルは手動の作業台を使います。</td></tr>
<tr><td>取り消し</td><td>「注文一覧」で対象の行を選び、Shift＋取消。未使用材料と加工済みの品は倉庫に戻ります。満杯なら返却を待つのでセルを追加してください。</td></tr>
</tbody></table>
<p>自動クラフトは最大3×3の通常の定形・不定形レシピに対応します。不足する中間素材も自動製作できます。名前・耐久値・エンチャントなど固有データの異なる品は分けて保管し、自動クラフトの材料には使いません。セルはドライブから取り外しても中身を保持します。</p>
<h2 id="wire"><span>03</span>専用配管とT1セルを作る</h2>
<p>配管は作業台の横一列で各12本。セルは上にブルーストーンダスト、下に基礎回路（アイテム用は記憶素子、電力用は蓄電ユニット）、左右に銅板、中央に表の専用材料を置きます。銅板は圧延機で銅インゴットを加工します。セルドライブ1台に16個まで装着できます。</p>
<table><thead><tr><th>配管</th><th>左・中央・右</th><th>セルの中央</th><th>容量</th></tr></thead><tbody>'''
for kind,line,form,mat,cap in [('item','item_pipe','丸石・ガラス・丸石','チェスト','1,024個'),('fluid','fluid_pipe','銅・ガラス・銅','ガラス','1,024,000 mB'),('power','power_cable','銅・銅・銅','レッドストーン','32,768 BE'),('heat','heat_conduit','銅・石炭・銅','石炭','32,768 HU')]:
    sheet+=f'<tr><td>{icon(line)}{label(line)}</td><td>{form}</td><td>{icon("t1_"+kind+"_cell")}{mat}</td><td>{cap}</td></tr>'
sheet+='''</tbody></table>
<p>制御器・ドライブ・有線端末は、下の機械と同じ枠組みで、中央に順にブルーストーンブロック・チェスト・板ガラスを置きます。</p>
<ul>
<li><b>アイテム</b>　倉庫設備は隣接またはアイテムパイプでつながります。組立機もそのいずれかに接続します。発送側の機械で出力面を指定して自動搬出をONにします。倉庫につないだ配管はセルへの入庫を優先し、満杯なら送り元に残します。単独の配管なら受け取り可能な機械やチェストへ送れます。</li>
<li><b>流体</b>　同じ流体セルに水、溶岩、液体XP、溶融金属を保管できます。水入りバケツはコントローラーか接続した流体パイプに使用します。空のバケツで水を取り出すときは、最初に取り出せる流体が水である必要があります。</li>
<li><b>電力</b>　機械同士と制御器は隣接または電力ケーブルで電力を共有します。電力セルは余剰分を蓄え、不足時に自動放電します。倉庫の閲覧・入出庫は停電中も可能です。</li>
<li><b>熱</b>　熱抵抗器を配線につなぎ、熱量セルか統合セルに蓄えます。精錬機も貯まった熱を利用できます。</li>
<div class="eyebrow" id="industry">PHASE 01　/　BASIC INDUSTRY</div>
<h2>鉄の原石から、鉄線を8本。</h2>
<h2><span>01</span>まずは5台を並べる</h2>
<p>チート有効なら、空き9枠を用意して <code>/function mtno:starter</code> を実行。クリエイティブタブからも選べます。下の順で隙間を空けずに置き、発電機の外側にレバーを付けてオンにします。</p>
<div class="line">'''
for k,power in zip(machines,['+4','4','4','2','2']):
    sheet+=f'<div class="step">{icon(k,True)}<b>{label(k)}</b><small>{power} BE/t</small></div>'
sheet+='''<div class="result"><em>鉄の原石 1個　→</em>'''+icon('iron_wire')+'''鉄線 8本<em>または</em>'''+icon('iron_rod')+'''鉄の棒 4本</div></div>
<h2><span>02</span>欲しい製品のところで止める</h2>
<p>自動搬出は初期状態で <b>OFF</b>。電力だけを共有できます。粉砕機に鉄インゴットを入れると鉄粉1個、鉄の原石を入れると鉄粉2個が残ります。alpha.2で設定した面と自動搬出はそのまま引き継ぎます。</p>
<div class="routing"><div class="demo">
<b>アイテム搬送</b>
<button id="auto" aria-pressed="false">自動搬出 OFF</button>
<div id="faces"><button>上</button><button>左</button><button>正面</button><button>右</button><button>下</button><button>背面</button></div>
<button id="reset">初期設定に戻す</button>
</div><div><h3>押して試せる設定例</h3>
<p>すべての機械がこちらを向き、右隣に次の機械がある場合です。右を1回押して「出力」にし、「自動搬出」をONにします。受け手の左面は「入力」のままでOKです。</p>
<div id="detail" role="status"></div>
<p>加工機の右側のパネルで、左クリックは次の設定、右クリックまたは Shift＋左クリックは逆順です。左右は機械の正面を見たときの向きです。ゲームではカーソルを合わせると方角も出ます。</p>
<small>この例はブラウザー内で動作します。ゲーム内の設定は変わりません。</small>
</div></div>
<script>
const ui=[...document.querySelectorAll('#faces button')], modes=['無効','入力','出力','両方'];
let active,ports;
const faceNames=ui.map(b=>b.textContent), key=document.querySelector('#auto');
function update(){
  key.textContent='自動搬出 '+(active?'ON':'OFF');
  key.setAttribute('aria-pressed',active);
  ui.forEach((b,i)=>{b.className='p'+ports[i];b.innerHTML=faceNames[i]+'<strong>'+modes[ports[i]]+'</strong>';});
  const faces=faceNames.filter((f,i)=>ports[i]&2);
  document.querySelector('#detail').textContent=(!active?'自動搬出は停止中です。':faces.length?'自動搬出先の候補は'+faces.join('・')+'です。':'出力面がありません。')+
   (active&&(ports[3]&2)?'右隣の入力面に送れます。':'右隣には送りません。');
}
function reset(){active=false;ports=[1,1,1,1,2,1];update()}
ui.forEach((b,i)=>{
  b.onclick=e=>{ports[i]=(ports[i]+(e.shiftKey?3:1))%4;update()};
  b.oncontextmenu=e=>{e.preventDefault();ports[i]=(ports[i]+3)%4;update()};
});
key.onclick=()=>{active=!active;update()};
document.querySelector('#reset').onclick=reset;
reset();
</script>
<table><thead><tr><th>欲しい製品</th><th>次の機械に向けた出力面と自動搬出ONが必要な機械</th></tr></thead><tbody>
<tr><td>鉄粉</td><td>なし</td></tr><tr><td>鉄インゴット</td><td>粉砕機</td></tr>
<tr><td>鉄板</td><td>粉砕機・精錬機</td></tr><tr><td>鉄線または棒</td><td>粉砕機・精錬機・圧延機</td></tr></tbody></table>
<p>最後の機械はOFFのままにします。「両方」は同じ面から材料を受け取り、完成品を取り出せます。「無効」はその面のアイテム搬送を止めます。下面に容器があるときは、不要な出力面を「無効」にしてください。複数の出力先があると、順番に送り先を切り替えます。</p>
<p>空の手で粉砕機を右クリックして原石を入れます。棒が欲しいときは投入前に切断機の「ワイヤー」を押して切り替えます。製品を変える前に出力欄を空けてください。</p>
<p>発電機1台でも順に進みます。複数台が同時に動くと供給量に応じて減速し、供給が半分なら全台が半速。発電機を合計3台にしてそれぞれ信号を入れると、このラインの最大需要12 BE/tを賄えます。</p>
<div class="note">初期設定ではホッパーは上・横から投入、下から回収。自動搬出OFFでも出力面からの回収は可能です。レバーを投入用ホッパーの真横に置くと、信号でホッパーが止まります。</div>
<h2><span>03</span>サバイバルで部品を作る</h2>
<div class="oreintro"><figure>'''+icon('bluestone_ore')+icon('deepslate_bluestone_ore')+'''<figcaption>鉱粒の配色例（単色背景）</figcaption></figure><p><b>alpha.5　ブルーストーン鉱石</b><br>石と深層岩の地肌に青い鉱粒が重なります。鉱脈サイズは7から8へ。生成は従来どおり Y=-56～32 で1チャンク8回試行します。外観は既存の鉱石にも、サイズ変更は新たに生成する地形に適用されます。</p></div>
<div class="ores">'''+''.join(icon(k) for k in ['bluestone_block','bluestone_ore','deepslate_bluestone_ore','bluestone_dust','iron_dust','copper_dust','gold_dust'])+'''</div>
<p>レッドストーンダスト2個とラピスラズリ1個を自由に並べて、ブルーストーンダスト3個を作ります。新規生成地のブルーストーン鉱石からも入手できます。入手するとレシピ本に部品と機械が追加されます。</p>
<div class="parts">'''
def craft(k):
    data=json.loads((project/f'src/main/resources/data/mtno/recipes/{machine_id(k)}.json').read_text())
    cells=''.join(data['pattern']).center(9)
    words={'S':('丸石',''),'W':('板材','plank'),'C':('銅','core'),'D':('青石','blue'),' ':('','empty'),'G':(icon('basic_gear'),''),'H':(icon('basic_casing'),''),'X':('専用','special')}
    if k in machines:words['C']=(icon('basic_circuit'),'')
    return '<div class="grid">'+''.join(f'<div class="{words[t][1]}">{words[t][0]}</div>' for t in cells)+'</div>'
for k,num in [('basic_casing',1),('basic_gear',2),('basic_circuit',4)]:
    sheet+=f'<div class="card"><b>{icon(k)}{lang["item.mtno."+k]} ×{num}</b>{craft(k)}</div>'
sheet+='''</div><p><small>「銅」は銅インゴット、「青石」はブルーストーンダスト。筐体には任意の板材を使用できます。</small></p>
<h2><span>04</span>中央の材料で機械が決まる</h2>
<div class="pair"><article>'''+craft('crusher')+'''<p>回路は上、筐体は下。歯車2個で専用材料を挟みます。</p></article>
<table><thead><tr><th>機械</th><th>専用材料</th><th>定格時の働き</th></tr></thead><tbody>'''
for k,part,desc in zip(machines,['レバー','火打石','かまど','鉄インゴット','ハサミ','ピストン','作業台','植木鉢と電子基板2枚'],['信号で発電','原石1→粉2 · 2秒','かまどレシピ · 2秒','インゴット1→板1 · 1秒','板1→線4か棒2 · 1秒','素材9→ブロック1 · 2秒','基礎部品の組立 · 1秒','成長コアから1個 · 10〜160秒']):
    sheet+=f'<tr><td>{icon(k)}{label(k)}</td><td>{part}</td><td>{desc}</td></tr>'
sheet+='''</tbody></table></div>
<p>鉄・銅・金を含む金属14種の加工に対応。組立機は「部品」でダスト・回路・歯車や各種中間部品、「筐体」で基礎機械筐体を作ります。組立機で筐体を作るときはオークの板材を使います。</p>
<div class="note">信号発電機1台と粉砕機1台を作るなら、丸石16個、板材8枚、銅インゴット6個、ブルーストーンダスト1個、火打石1個、レバー2本を用意。レバーはクラフト用と発電用に1本ずつ使います。</div>
<footer>MTNO　/　基礎工業　·　20 tick/s 換算　·　機械本体の圧縮には同一品9台を作業台に並べます。</footer></main></body></html>'''
(project/'docs').mkdir(exist_ok=True)
(project/'docs/MTNO-alpha.30-Guide.html').write_text(sheet,encoding='utf8')
