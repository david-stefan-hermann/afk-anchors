#!/usr/bin/env python3
"""Proposals for the guide book's item texture and the mod icon: python3 tools/make_proposals.py

Writes art/proposals/book_1..10.png (16 x 16, as the item uses them), icon_5.png (128 x 128, flat pixel art; icons
1 to 4 come from `java tools/MakeLogo.java proposals`) and overview.png (the ten books enlarged). Icon 1 is the one in
use. The chosen book moves into make_textures.py.
"""
import io
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'art/proposals'
JAR = Path.home() / '.gradle/caches/fabric-loom/26.3/minecraft-client.jar'

TIDE, TIDE_BRIGHT, TIDE_DARK = (0x3F, 0xC9, 0xC2), (0x8E, 0xF2, 0xEA), (0x17, 0x7A, 0x78)
LEATHER_NIGHT = (0x1A, 0x22, 0x2E)
MAIN_RED = 0x65
COLOURS = {'T': TIDE, 'B': TIDE_BRIGHT, 'D': TIDE_DARK}

jar = zipfile.ZipFile(JAR)


def book(leather):
    image = Image.open(io.BytesIO(jar.read('assets/minecraft/textures/item/book.png'))).convert('RGBA')
    pixels = []
    for r, g, b, a in image.getdata():
        if a and max(r, g, b) - min(r, g, b) >= 16:  # the leather; the pages are grey
            f = r / MAIN_RED
            r, g, b = (min(255, round(c * f)) for c in leather)
        pixels.append((r, g, b, a))
    image.putdata(pixels)
    return image


def is_leather(image, x, y):
    r, g, b, a = image.getpixel((x, y))
    return a and max(r, g, b) - min(r, g, b) >= 16


PLAIN = Image.open(io.BytesIO(jar.read('assets/minecraft/textures/item/book.png'))).convert('RGBA')  # brown leather


def draw(image, rows):
    """The mark onto the cover; pixels that fall on the pages or outside the book stay as they are."""
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch in COLOURS and is_leather(PLAIN, x, y):
                image.putpixel((x, y), (*COLOURS[ch], 255))
    return image


# The book lies as in vanilla's texture: its spine is the upper left edge, its pages show along the two lower edges.
# Read on the cover, "up" runs up and to the right (2, -1 in pixels) and "right" runs down and to the right (1.6, 1).
# Ten abstract anchors in teal on the night-blue cover: a bow at the foot and a shank rising from its middle. Drafts
# 1 to 7 and 10 run along the cover's diagonal, from its bottom corner to its top corner, so the anchor stands upright
# on screen while lying on the cover; drafts 8 and 9 run along the spine.
ANCHORS = [
    # a thin bow, the shank rising from its middle towards the top corner
    ['', '', '.........B', '........T', '........T', '.......T', '..T....T....T', '...TT..T..TT', '.....TTTTT'],
    # as 1, the bow's tips lit
    ['', '', '.........B', '........T', '........T', '.......T', '..B....T....B', '...TT..T..TT', '.....TTTTT'],
    # smaller
    ['', '', '', '........B', '........T', '.......T', '...T...T...T', '....TT.T.TT', '......TTT'],
    # the bow two steps thick
    ['', '', '.........B', '........T', '........T', '..T....T....T', '..TT...T...TT', '...TTT.T.TTT', '.....TTTTT'],
    # solid as on the scroll: a full crescent and a two-pixel shank
    ['', '', '........BB', '........TT', '.......TT', '..T....TT...T', '..TT...TT..TT', '...TTTTTTTTT', '.....TTTTT'],
    # a round U bow
    ['', '', '.........B', '.........T', '........T', '...B....T...B', '...T...T....T', '....T..T...T', '.....TTTTTT'],
    # a wide crescent with lit tips and a two-pixel shank
    ['', '', '', '........B', '........T', '..B....TT....B', '..TT...TT...TT', '...TTTTTTTTTT', '.....TTTTTT'],
    # laid along the cover's spine instead of its diagonal
    ['', '', '', '............B', '....B.....TT', '...T....TT', '...T..TT', '....TT...B', '......TTT'],
    # as 8, a thick bow with a shadow
    ['', '', '', '............B', '....B.....TT', '...T....TT', '...TT.TT', '....TTT..B', '.....TTTTT', '......DDD'],
    # as 2, with a short stock
    ['', '', '.........B', '........T', '.......TTT', '........T', '..B....T....B', '...TT..T..TT', '.....TTTTT'],
]
books = [draw(book(LEATHER_NIGHT), rows) for rows in ANCHORS]
OUT.mkdir(parents=True, exist_ok=True)
for old in OUT.glob('book_*.png'):
    old.unlink()
for i, image in enumerate(books, 1):
    image.save(OUT / f'book_{i}.png')

# icon 5: flat pixel art, 32 x 32 at 4x: a round stone badge with a teal rim and the anchor in its middle
ICON = [
    '..........DDDDDDDDDDDD..........',
    '.......DDDTTTTTTTTTTTTDDD.......',
    '.....DDTTSSSSSSSSSSSSSSTTDD.....',
    '....DTTSSSSSSSSSSSSSSSSSSTTD....',
    '...DTSSSSSSSSSSSSSSSSSSSSSSTD...',
    '..DTSSSSSSSSSSBBBBSSSSSSSSSSTD..',
    '..DTSSSSSSSSSBBSSBBSSSSSSSSSTD..',
    '.DTSSSSSSSSSSBBSSBBSSSSSSSSSSTD.',
    '.DTSSSSSSSSSSSBBBBSSSSSSSSSSSTD.',
    'DTSSSSSSSSSSSSSTTSSSSSSSSSSSSSTD',
    'DTSSSSSSSSTTTTTTTTTTTTSSSSSSSSTD',
    'DTSSSSSSSSTTTTTTTTTTTTSSSSSSSSTD',
    'DTSSSSSSSSSSSSSTTSSSSSSSSSSSSSTD',
    'DTSSSSSSSSSSSSSTTSSSSSSSSSSSSSTD',
    'DTSSSSSSSSSSSSSTTSSSSSSSSSSSSSTD',
    'DTSSSBSSSSSSSSSTTSSSSSSSSSBSSSTD',
    'DTSSBBSSSSSSSSSTTSSSSSSSSSBBSSTD',
    'DTSSTTSSSSSSSSSTTSSSSSSSSSTTSSTD',
    'DTSSTTTSSSSSSSSTTSSSSSSSSTTTSSTD',
    'DTSSSTTTSSSSSSSTTSSSSSSSTTTSSSTD',
    'DTSSSSTTTSSSSSSTTSSSSSSTTTSSSSTD',
    'DTSSSSSTTTTSSSSTTSSSSTTTTSSSSSTD',
    '.DTSSSSSSTTTTTTTTTTTTTTSSSSSSTD.',
    '.DTSSSSSSSSTTTTTTTTTTSSSSSSSSTD.',
    '..DTSSSSSSSSSSSDDSSSSSSSSSSSTD..',
    '..DTSSSSSSSSSSSSSSSSSSSSSSSSTD..',
    '...DTSSSSSSSSSSSSSSSSSSSSSSTD...',
    '....DTTSSSSSSSSSSSSSSSSSSTTD....',
    '.....DDTTSSSSSSSSSSSSSSTTDD.....',
    '.......DDDTTTTTTTTTTTTDDD.......',
    '..........DDDDDDDDDDDD..........',
    '................................',
]
STONE, STONE_LIGHT = (0x13, 0x1E, 0x1D), (0x1C, 0x2B, 0x2A)
icon = Image.new('RGBA', (32, 32))
for y, row in enumerate(ICON):
    for x, ch in enumerate(row):
        if ch == 'S':
            icon.putpixel((x, y), (*(STONE_LIGHT if (x // 4 + y // 4) % 2 else STONE), 255))
        elif ch in COLOURS:
            icon.putpixel((x, y), (*COLOURS[ch], 255))
icon.resize((128, 128), Image.NEAREST).save(OUT / 'icon_5.png')

# the overview: the ten books at 8x in two rows
pad = 16
sheet = Image.new('RGBA', (pad + 5 * (128 + pad), 2 * (128 + pad) + pad), (0x30, 0x30, 0x30, 255))
for i, image in enumerate(books):
    sheet.alpha_composite(image.resize((128, 128), Image.NEAREST), (pad + i % 5 * (128 + pad), pad + i // 5 * (128 + pad)))
sheet.save(OUT / 'overview.png')
print('proposals in', OUT)
