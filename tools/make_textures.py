#!/usr/bin/env python3
"""The mod's textures, made from vanilla's: python3 tools/make_textures.py [--preview]

Writes into src/main/resources/assets/afkanchors/textures/:
- block/chunk_anchor_*, greater_chunk_anchor_*, grand_chunk_anchor_*: the lodestone in the AFK anchor's colours with
  a glowing mark for its size (see MARK_DRAFT), block/anchor_bottom: their underside
- block/afk_anchor_*: the respawn anchor turned teal, a standing figure in amber on the front that glints while the
  statue is awake (afk_anchor_front_awake, animated)
- item/overview_scroll: a banner pattern's roll in black with a teal anchor in its panel; item/guide_book: vanilla's
  book in teal leather with an anchor lying on the cover
With --preview also run/texture-preview/textures.png (every texture at 8x, side by side) and round3.png (the chunk
anchor mark drafts).
"""
import colorsys
import io
import sys
import zipfile
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / 'src/main/resources/assets/afkanchors/textures'
JAR = Path.home() / '.gradle/caches/fabric-loom/26.3/minecraft-client.jar'

TIDE, TIDE_BRIGHT, TIDE_DARK = (0x3F, 0xC9, 0xC2), (0x8E, 0xF2, 0xEA), (0x17, 0x7A, 0x78)  # the mod's teal
AMBER, AMBER_DARK = (0xF2, 0xC2, 0x3B), (0xB0, 0x7A, 0x1C)  # the statue's colour: awake
BLACK, BLACK_LIGHT = (0x0E, 0x0E, 0x12), (0x3A, 0x3A, 0x44)  # the scroll
BOOK_LEATHER = (0x1A, 0x22, 0x2E)  # night blue
MAIN_RED = 0x65  # make-book-texture.py: the red of the vanilla cover's main brown

jar = zipfile.ZipFile(JAR)
written = []


def vanilla(path):
    return Image.open(io.BytesIO(jar.read(f'assets/minecraft/textures/{path}.png'))).convert('RGBA')


def save(image, path):
    file = OUT / f'{path}.png'
    file.parent.mkdir(parents=True, exist_ok=True)
    image.save(file)
    written.append((path, image))


def lum(r, g, b):
    return (0.299 * r + 0.587 * g + 0.114 * b) / 255


def mix(a, b, t):
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


def recolour(image, low, high, gamma=1.0):
    """Every pixel's brightness, from the image's darkest to its lightest, mapped onto low..high."""
    values = [lum(r, g, b) for r, g, b, a in image.getdata() if a]
    lo, hi = min(values), max(values)
    out = Image.new('RGBA', image.size)
    out.putdata([(*mix(low, high, ((lum(r, g, b) - lo) / max(hi - lo, 1e-6)) ** gamma), a) if a else (0, 0, 0, 0)
                 for r, g, b, a in image.getdata()])
    return out


def hue(image, target, saturation=1.0, value=1.0):
    out = Image.new('RGBA', image.size)
    pixels = []
    for r, g, b, a in image.getdata():
        h, s, v = colorsys.rgb_to_hsv(r / 255, g / 255, b / 255)
        r2, g2, b2 = colorsys.hsv_to_rgb(target, min(1, s * saturation), min(1, v * value))
        pixels.append((round(r2 * 255), round(g2 * 255), round(b2 * 255), a))
    out.putdata(pixels)
    return out


def put(image, points, colour):
    for x, y in points:
        image.putpixel((x, y), (*colour, 255))


# ---------------------------------------------------------------- AFK anchor

TEAL_HUE = colorsys.rgb_to_hsv(*(c / 255 for c in TIDE))[0]
save(hue(vanilla('block/respawn_anchor_top_off'), TEAL_HUE, 0.9, 0.9), 'block/afk_anchor_top')
save(hue(vanilla('block/respawn_anchor_bottom'), TEAL_HUE, 0.9, 0.9), 'block/afk_anchor_bottom')
side = hue(vanilla('block/respawn_anchor_side0'), TEAL_HUE, 0.9, 0.9)
save(side, 'block/afk_anchor_side')
front = side.copy()
# a standing figure, as players draw themselves: head, body, arms, legs
put(front, [(7, 3), (8, 3), (7, 4), (8, 4)], AMBER)
put(front, [(6, 5), (7, 5), (8, 5), (9, 5), (7, 6), (8, 6), (7, 7), (8, 7), (7, 8), (8, 8)], AMBER)
put(front, [(5, 6), (10, 6), (5, 7), (10, 7)], AMBER_DARK)
put(front, [(6, 9), (9, 9), (6, 10), (9, 10), (6, 11), (9, 11)], AMBER_DARK)
save(front, 'block/afk_anchor_front')
# awake: the figure glints, one pixel at a time, fading in and out (interpolated animation)
GLINT = (0xFF, 0xF4, 0xC8)
GLINTS = [None, (7, 3), None, None, (9, 5), None, None, (6, 10), None, (8, 7), None, None]
frames = Image.new('RGBA', (16, 16 * len(GLINTS)))
for i, spot in enumerate(GLINTS):
    frame = front.copy()
    if spot:
        put(frame, [spot], GLINT)
    frames.paste(frame, (0, 16 * i))
save(frames, 'block/afk_anchor_front_awake')
(OUT / 'block/afk_anchor_front_awake.png.mcmeta').write_text(
    '{\n  "animation": {\n    "frametime": 4,\n    "interpolate": true\n  }\n}\n')

# ---------------------------------------------------------------- chunk anchors
# The lodestone in the AFK anchor's stone (colour draft 1 of round 2), with a glowing mark for its size on top and on
# the sides. Three mark drafts are on the table (--preview draws them all); MARK_DRAFT is the one in use.

AFK_STONE = [(0x00, 0x01, 0x01), (0x03, 0x0A, 0x0A), (0x13, 0x1E, 0x1D), (0x27, 0x3C, 0x3B), (0x3E, 0x72, 0x70)]
GLOW_DARK, GLOW, GLOW_BRIGHT = (0x0C, 0x6C, 0x67), (0x14, 0x9A, 0x93), (0x1B, 0xCD, 0xC4)  # the AFK anchor's cracks


def stone(face):
    return recolour(vanilla(f'block/lodestone_{face}'), AFK_STONE[1], AFK_STONE[4])


def pip(image, x, y):
    """A 2 x 2 light, lit from the top left."""
    put(image, [(x, y)], GLOW_BRIGHT)
    put(image, [(x + 1, y), (x, y + 1)], GLOW)
    put(image, [(x + 1, y + 1)], GLOW_DARK)


def ring(image, lo, hi, colour):
    put(image, [(i, lo) for i in range(lo, hi + 1)] + [(i, hi) for i in range(lo, hi + 1)]
        + [(lo, i) for i in range(lo, hi + 1)] + [(hi, i) for i in range(lo, hi + 1)], colour)


def mark(image, size, style):
    """size 1, 3 or 5 chunks a side; every mark is centred (columns x and 15 - x mirror each other)."""
    if style == 'A':  # a grid of lights: one, 3 x 3, and 5 x 5 as a checkerboard of light and dark
        if size == 1:
            pip(image, 7, 7)
        elif size == 3:
            for x in (4, 7, 10):
                for y in (4, 7, 10):
                    pip(image, x, y)
        else:
            for i in range(5):
                for j in range(5):
                    x, y = 3 + 2 * i, 3 + 2 * j
                    if (i + j) % 2 == 0:
                        pip(image, x, y)
                    else:
                        put(image, [(x, y), (x + 1, y), (x, y + 1), (x + 1, y + 1)], GLOW_DARK)
    elif style == 'B':  # rings around a light: one ring more for each step in size
        pip(image, 7, 7)
        for k in range((size - 1) // 2 + 1):
            ring(image, 5 - 2 * k, 10 + 2 * k, GLOW if k == 0 else GLOW_DARK if k == 2 else GLOW)
    else:  # 'C' pips as on a die: one, three in a row, five
        spots = {1: [(7, 7)], 3: [(3, 7), (7, 7), (11, 7)], 5: [(3, 3), (11, 3), (7, 7), (3, 11), (11, 11)]}[size]
        for x, y in spots:
            pip(image, x, y)
    return image


MARK_DRAFT = 'C'  # chosen in round 3: pips as on a die
for name, size in (('chunk_anchor', 1), ('greater_chunk_anchor', 3), ('grand_chunk_anchor', 5)):
    save(mark(stone('top'), size, MARK_DRAFT), f'block/{name}_top')
    save(mark(stone('side'), size, MARK_DRAFT), f'block/{name}_side')
save(recolour(vanilla('block/lodestone_side'), AFK_STONE[1], (0x2A, 0x45, 0x44)), 'block/anchor_bottom')

# ---------------------------------------------------------------- items

# the scroll: a banner pattern's roll in black paper, the panel cleared and an anchor drawn into it in teal
scroll = vanilla('item/globe_banner_pattern')
panel = scroll.getpixel((4, 7))
for y in range(7, 13):
    for x in range(5, 11):
        scroll.putpixel((x, y), panel)
rods = [(x, y) for y in range(16) for x in range(16) if scroll.getpixel((x, y))[3] and lum(*scroll.getpixel((x, y))[:3]) < 0.35]
wood = {at: scroll.getpixel(at) for at in rods}
scroll = recolour(scroll, BLACK, BLACK_LIGHT, 0.8)
for at, colour in wood.items():
    scroll.putpixel(at, colour)
SCROLL_ANCHOR = [
    '..BB..',
    '.TTTT.',
    '..TT..',
    'T.TT.T',
    'TTTTTT',
    '.TTTT.',
]
for y, row in enumerate(SCROLL_ANCHOR):
    for x, ch in enumerate(row):
        if ch != '.':
            scroll.putpixel((5 + x, 7 + y), (*{'T': TIDE, 'B': TIDE_BRIGHT}[ch], 255))
save(scroll, 'item/overview_scroll')

book = vanilla('item/book')
pixels = []
for r, g, b, a in book.getdata():
    if a and max(r, g, b) - min(r, g, b) >= 16:  # the leather; the pages are grey
        f = r / MAIN_RED
        r, g, b = (min(255, round(c * f)) for c in BOOK_LEATHER)
    pixels.append((r, g, b, a))
book.putdata(pixels)
# the user's anchor (art/proposals/mine_1.png, variant 2 with a longer shank): it lies on the cover, the bow at the
# front corner, the shank rising towards the top corner; F and M blend it into the leather, C evens the leather
BOOK_ANCHOR = [
    '................',
    '................',
    '................',
    '................',
    '........C.TB....',
    '....F...TTM.....',
    '..CFB.TTM.......',
    '....TTM.........',
    '.....TTBF.......',
    '......FF........',
]
BOOK_INK = {'T': TIDE, 'B': TIDE_BRIGHT, 'M': (0x11, 0x52, 0x4F), 'F': (0x0B, 0x31, 0x2F), 'C': BOOK_LEATHER}
for y, row in enumerate(BOOK_ANCHOR):
    for x, ch in enumerate(row):
        if ch != '.':
            book.putpixel((x, y), (*BOOK_INK[ch], 255))
save(book, 'item/guide_book')

if '--preview' in sys.argv:
    scale, pad = 8, 8
    sheet = Image.new('RGBA', (len(written) * (16 * scale + pad) + pad, 16 * scale + 2 * pad), (0x30, 0x30, 0x30, 255))
    for i, (_, img) in enumerate(written):
        sheet.alpha_composite(img.crop((0, 0, 16, 16)).resize((16 * scale, 16 * scale), Image.NEAREST), (pad + i * (16 * scale + pad), pad))
    target = ROOT / 'run/texture-preview/textures.png'
    target.parent.mkdir(parents=True, exist_ok=True)
    sheet.save(target)
    print('preview', target)
    # round 3: the three mark drafts, each row: top and side of the 1 x 1, 3 x 3, 5 x 5 anchor, then all three tops in a slot
    from PIL import ImageDraw
    cell = 16 * 6 + pad
    board = Image.new('RGBA', (pad + 20 + 6 * cell + 3 * 36, pad + 3 * cell), (0x30, 0x30, 0x30, 255))
    pen = ImageDraw.Draw(board)
    for r, style in enumerate('ABC'):
        y = pad + r * cell
        pen.text((pad, y + 40), style, fill=(255, 255, 255, 255))
        for i, size in enumerate((1, 3, 5)):
            for f, face in enumerate(('top', 'side')):
                board.alpha_composite(mark(stone(face), size, style).resize((96, 96), Image.NEAREST), (pad + 20 + (2 * i + f) * cell, y))
            board.alpha_composite(mark(stone('top'), size, style).resize((32, 32), Image.NEAREST), (pad + 20 + 6 * cell + i * 36, y + 32))
    board.save(ROOT / 'run/texture-preview/round3.png')
    print('preview', ROOT / 'run/texture-preview/round3.png')
print('\n'.join(path for path, _ in written))
