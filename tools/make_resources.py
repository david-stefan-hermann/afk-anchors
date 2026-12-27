#!/usr/bin/env python3
"""The mod's JSON resources: python3 tools/make_resources.py

Block states, block and item models, loot tables, recipes with their unlocks and tags. The language files are
written by hand (src/main/resources/assets/afkanchors/lang).
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / 'src/main/resources'
NS = 'afkanchors'
ROT = {'north': 0, 'east': 90, 'south': 180, 'west': 270}
CHUNK_ANCHORS = ['chunk_anchor', 'greater_chunk_anchor', 'grand_chunk_anchor']


def write(path, data):
    file = RES / path
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps(data, indent=2, ensure_ascii=False) + '\n', encoding='utf-8')


def tex(name):
    return f'{NS}:block/{name}'


def block_item(name):
    write(f'assets/{NS}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'{NS}:block/{name}'}})


def loot(name):
    write(f'data/{NS}/loot_table/blocks/{name}.json', {
        'type': 'minecraft:block', 'random_sequence': f'{NS}:blocks/{name}',
        'pools': [{'rolls': 1, 'bonus_rolls': 0, 'condition': {'type': 'minecraft:survives_explosion'},
                   'entries': [{'type': 'minecraft:item', 'name': f'{NS}:{name}'}]}]})


# ---------------------------------------------------------------- chunk anchors: a block with its own top and sides

for name in CHUNK_ANCHORS:
    write(f'assets/{NS}/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_bottom_top',
        'textures': {'top': tex(f'{name}_top'), 'side': tex(f'{name}_side'), 'bottom': tex('anchor_bottom')}})
    write(f'assets/{NS}/blockstates/{name}.json', {'variants': {'': {'model': f'{NS}:block/{name}'}}})
    block_item(name)
    loot(name)

# ---------------------------------------------------------------- AFK anchor: faces the way the statue looks

for model, front in (('afk_anchor', 'afk_anchor_front'), ('afk_anchor_awake', 'afk_anchor_front_awake')):
    write(f'assets/{NS}/models/block/{model}.json', {
        'parent': 'minecraft:block/orientable_with_bottom',
        'textures': {'top': tex('afk_anchor_top'), 'front': tex(front), 'side': tex('afk_anchor_side'),
                     'bottom': tex('afk_anchor_bottom')}})
# awake: the figure on the face glints
write(f'assets/{NS}/blockstates/afk_anchor.json', {'variants': {
    f'awake={str(awake).lower()},facing={f}': {'model': f'{NS}:block/afk_anchor' + ('_awake' if awake else ''), **({'y': r} if r else {})}
    for awake in (False, True) for f, r in ROT.items()}})
block_item('afk_anchor')
loot('afk_anchor')

# ---------------------------------------------------------------- items

for name in ['overview_scroll', 'guide_book']:
    write(f'assets/{NS}/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {'layer0': f'{NS}:item/{name}'}})
    write(f'assets/{NS}/items/{name}.json', {'model': {'type': 'minecraft:model', 'model': f'{NS}:item/{name}'}})

# ---------------------------------------------------------------- tags

write('data/minecraft/tags/block/mineable/pickaxe.json', {'values': [f'{NS}:{n}' for n in CHUNK_ANCHORS + ['afk_anchor']]})
write('data/minecraft/tags/block/needs_iron_tool.json', {'values': [f'{NS}:{n}' for n in CHUNK_ANCHORS + ['afk_anchor']]})

# ---------------------------------------------------------------- recipes and their unlocks


def unlock(recipe, items):
    criteria = {'has_the_recipe': {'trigger': 'minecraft:recipe_unlocked', 'conditions': {'recipes': f'{NS}:{recipe}'}}}
    for item in items:
        criteria[f'has_{item.split(":")[1]}'] = {'trigger': 'minecraft:inventory_changed',
                                                 'conditions': {'items': [{'items': item}]}}
    write(f'data/{NS}/advancement/recipes/misc/{recipe}.json', {
        'parent': 'minecraft:recipes/root', 'criteria': criteria,
        'requirements': [list(criteria)], 'rewards': {'recipes': [f'{NS}:{recipe}']}})


def shaped(name, pattern, key, unlocks):
    write(f'data/{NS}/recipe/{name}.json', {
        'type': 'minecraft:crafting_shaped', 'category': 'misc', 'pattern': pattern, 'key': key,
        'result': {'id': f'{NS}:{name}'}})
    unlock(name, unlocks)


def shapeless(name, ingredients, unlocks):
    write(f'data/{NS}/recipe/{name}.json', {
        'type': 'minecraft:crafting_shapeless', 'category': 'misc', 'ingredients': ingredients,
        'result': {'id': f'{NS}:{name}'}})
    unlock(name, unlocks)


shaped('chunk_anchor', ['IAI', 'AEA', 'IRI'],
       {'I': 'minecraft:iron_ingot', 'A': 'minecraft:amethyst_shard', 'E': 'minecraft:ender_pearl', 'R': 'minecraft:redstone_block'},
       ['minecraft:ender_pearl', 'minecraft:amethyst_shard'])
shaped('greater_chunk_anchor', ['AEA', 'ECE', 'AEA'],
       {'A': 'minecraft:amethyst_block', 'E': 'minecraft:ender_pearl', 'C': f'{NS}:chunk_anchor'},
       [f'{NS}:chunk_anchor'])
shaped('grand_chunk_anchor', ['DYD', 'YGY', 'DYD'],
       {'D': 'minecraft:diamond', 'Y': 'minecraft:ender_eye', 'G': f'{NS}:greater_chunk_anchor'},
       [f'{NS}:greater_chunk_anchor'])
shaped('afk_anchor', ['ACA', 'ESE', 'OOO'],
       {'A': 'minecraft:amethyst_shard', 'C': 'minecraft:clock', 'E': 'minecraft:ender_pearl', 'S': 'minecraft:armor_stand',
        'O': 'minecraft:obsidian'},
       ['minecraft:armor_stand', 'minecraft:ender_pearl'])
shapeless('overview_scroll', ['minecraft:paper', 'minecraft:ink_sac', 'minecraft:ender_eye'], ['minecraft:ender_eye'])
shapeless('guide_book', ['minecraft:book', 'minecraft:amethyst_shard'], ['minecraft:book', 'minecraft:amethyst_shard'])
print('resources written')
