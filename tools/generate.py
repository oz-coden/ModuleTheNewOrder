"""Produce the machine resources from the tracked catalogs and drawing code."""
from pathlib import Path
import subprocess
import sys

root = Path(__file__).resolve().parents[1]
if __name__ == '__main__':
    subprocess.run([sys.executable, '-X', 'utf8', 'tools/resources.py'], cwd=root, check=True)
    subprocess.run(['java', '-Djava.awt.headless=true', '-Dfile.encoding=UTF-8',
                    'tools/Textures.java'], cwd=root, check=True)
