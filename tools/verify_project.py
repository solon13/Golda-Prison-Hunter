"""Offline sanity checks for the Golda: Prison & Hunter source project."""
from pathlib import Path
import json, struct, gzip

ROOT = Path(__file__).resolve().parents[1]
required = [
    ROOT / 'src/main/java/ru/golda/GoldaMod.java',
    ROOT / 'src/main/resources/fabric.mod.json',
    ROOT / 'src/main/resources/data/golda_prison/structure/prison.nbt',
    ROOT / 'src/main/resources/assets/golda_prison_hunter/textures/entity/navalny.png',
]
missing = [str(p.relative_to(ROOT)) for p in required if not p.is_file()]
if missing:
    raise SystemExit('Missing required files: ' + ', '.join(missing))
for p in (ROOT / 'src/main/resources').rglob('*.json'):
    with p.open(encoding='utf-8') as f:
        json.load(f)
png = ROOT / 'src/main/resources/assets/golda_prison_hunter/textures/entity/navalny.png'
with png.open('rb') as f:
    header = f.read(24)
if header[:8] != b'\x89PNG\r\n\x1a\n':
    raise SystemExit('navalny.png is not a PNG')
w, h = struct.unpack('>II', header[16:24])
if (w, h) != (64, 64):
    raise SystemExit(f'Expected 64x64 skin, got {w}x{h}')
nbt_path = ROOT / 'src/main/resources/data/golda_prison/structure/prison.nbt'
raw = nbt_path.read_bytes()
nbt = gzip.decompress(raw) if raw[:2] == b'\x1f\x8b' else raw
if not nbt or nbt[0] != 10:
    raise SystemExit('Structure NBT does not begin with a compound tag')
print('PASS: required source files exist')
print('PASS: all resource JSON files parse')
print('PASS: user skin is a 64x64 PNG')
print('PASS: structure NBT has a compound root')
print('NOTE: these checks do not compile or launch the Minecraft mod')