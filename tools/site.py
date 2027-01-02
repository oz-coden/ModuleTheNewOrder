"""Build only the public handbook pages and validate their relative links."""
from base64 import b64encode
from html.parser import HTMLParser
from pathlib import Path
from tempfile import TemporaryDirectory
import re
import shutil
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
tools = root / 'tools'
pages = {
    'index.html': ('MTNO ホーム', None),
    'roadmap.html': ('ロードマップ', 'MTNO-Roadmap.html'),
    'guide.html': ('操作ガイド', 'MTNO-alpha.28-Guide.html'),
    'machines.html': ('機械図鑑', 'MTNO-alpha.28-Machines.html'),
    'orders.html': ('数量試算', 'MTNO-alpha.28-Phase11.html'),
}

def picture(match):
    path = root / 'src/main/resources/assets/mtno/textures' / (match[1] + '.png')
    return '<img alt="" src="data:image/png;base64,' + b64encode(path.read_bytes()).decode() + '">'

def render(name, source):
    if source:
        html = (root / 'docs' / source).read_text(encoding='utf8')
    else:
        html = re.sub(r'{{([a-z0-9_/]+)}}', picture, (tools / 'index.html').read_text(encoding='utf8'))
    # Avoid the guide-specific nav/button selectors used by the interactive tools.
    links = []
    for url, (title, _) in pages.items():
        current = ' aria-current="page"' if url == name else ''
        links.append(f'<a href="{url}"{current}>{title}</a>')
    bar = '<div id="mtno-links" role="navigation" aria-label="ガイド一覧">' + ''.join(links) + '</div>'
    style = """<style>
#mtno-links{background:#09121f;display:flex;flex-wrap:wrap;justify-content:center;gap:2px 6px;padding:8px 4px;border-bottom:1px solid #253c53}
#mtno-links a{font:600 14px/1.65 system-ui,sans-serif;color:#bdd3e5;text-decoration:none;padding:5px 9px;border-radius:5px}
#mtno-links a:hover,#mtno-links a:focus-visible{color:white;background:#20364a}
#mtno-links a[aria-current]{color:#8ae6d0;background:#132f37}
</style>"""
    html = html.replace('</style>', '</style>' + style, 1)
    # Two standalone templates rely on an implicit body tag.
    if '<body>' in html:
        return html.replace('<body>', '<body>' + bar, 1)
    return html.replace(style, style + '<body>' + bar, 1)

class Links(HTMLParser):
    def __init__(self, html):
        super().__init__()
        self.ids, self.targets = set(), set()
        self.feed(html)
        self.close()

    def handle_starttag(self, tag, attrs):
        props = dict(attrs)
        if 'id' in props:
            self.ids.add(props['id'])
        if tag == 'a' and 'href' in props:
            self.targets.add(props['href'])

def build():
    for script in ('roadmap.py', 'inventory.py', 'order_preview.py'):
        subprocess.run([sys.executable, '-X', 'utf8', str(tools / script)], cwd=root, check=True)
    output = root / 'build/site'
    output.parent.mkdir(exist_ok=True)
    with TemporaryDirectory(dir=output.parent) as directory:
        parsed = {}
        for name, (_, source) in pages.items():
            html = render(name, source)
            parsed[name] = Links(html)
            (Path(directory) / name).write_text(html, encoding='utf8')
        for name, info in parsed.items():
            if not pages.keys() <= info.targets:
                raise ValueError(f'{name} lacks global navigation')
            for url in info.targets:
                if url.startswith('https://'):
                    continue
                target, _, anchor = url.partition('#')
                dest = parsed.get(target or name)
                if not dest or (anchor and anchor not in dest.ids):
                    raise ValueError(f'{name} has a broken link to {url}')
        if output.exists():
            shutil.rmtree(output)
        shutil.copytree(directory, output)
    print(f'Built {len(parsed)} pages in {output}')

if __name__ == '__main__':
    build()
