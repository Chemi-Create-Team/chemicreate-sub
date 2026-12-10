#!/usr/bin/env python3
"""Fluorite sources: native Create haunting and mixing recipes and their Ponder structure."""
import json
import generate_petrochemical_ponder as ponder
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
A = ROOT / 'src/main/resources/assets/create_refinery_n_reactors'
R = ROOT / 'src/main/resources/data/create_refinery_n_reactors/recipe'
NS = 'create_refinery_n_reactors:'


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n')


def recipes():
    write(R / 'haunting/calcite_from_diorite.json', {
        'type': 'create:haunting', 'ingredients': [{'item': 'minecraft:diorite'}],
        'results': [{'id': 'minecraft:calcite'}]})
    write(R / 'mixing/fluorite_from_bone_meal.json', {
        'type': 'create:mixing', 'ingredients': [{'item': 'minecraft:bone_meal'}, {'item': 'minecraft:gravel'},
            {'type': 'neoforge:single', 'fluid': 'minecraft:water', 'amount': 250}],
        'results': [{'id': NS + 'fluorite'}]})


def structures():
    previous = ponder.OUT
    ponder.OUT = A / 'ponder/plant'
    sources = ponder.Structure(9, 7)
    sources.block(0, 2, 2, 'create:creative_motor', facing='east')
    sources.block(1, 2, 2, 'create:encased_fan', facing='east')
    sources.block(2, 1, 2, 'minecraft:stone')
    sources.block(2, 2, 2, 'minecraft:soul_campfire', lit='true', waterlogged='false')
    sources.block(4, 1, 2, 'create:depot')
    sources.block(5, 2, 6, 'create:basin')
    sources.block(5, 4, 6, 'create:mechanical_mixer')
    sources.block(5, 5, 6, 'create:creative_motor', facing='down')
    sources.block(6, 2, 6, 'create:fluid_pipe', east='true', west='true', north='false', south='false', up='false', down='false', waterlogged='false')
    sources.pump(7, 2, 6, 'west')
    sources.block(7, 2, 7, 'create:creative_motor', facing='north')
    sources.block(8, 2, 6, 'create:fluid_tank', bottom='true', top='true', shape='plain')
    sources.save('fluorite_sources')
    ponder.OUT = previous


def languages():
    lessons = {
        'fluorite_sources': {
            'title': ('Make fluorite with fans or mixing', '送風か混合で蛍石を作る', '用风扇或搅拌制取萤石'),
            'haunt': ('Blow a fan through soul fire or a soul campfire onto diorite: one diorite becomes one calcite. Crush the calcite to get fluorite at 50%.', '魂の炎か魂の焚き火を通した風を閃緑岩に当てます。閃緑岩1個から方解石1個になり、方解石を粉砕すると50%で蛍石が出ます。', '将风扇气流穿过灵魂火或灵魂营火吹向闪长岩，1个闪长岩变成1个方解石。粉碎方解石有50%的概率得到萤石。'),
            'mix': ('Alternatively, put one bone meal and one gravel into a Basin under a mechanical mixer.', '別の製法では、メカニカルミキサーの下の鉢へ骨粉1個と砂利1個を入れます。', '另一种方法是在机械搅拌器下的工作盆中加入1个骨粉和1个砂砾。'),
            'water': ('Pipe in 250 mB of water and mix without heating to obtain one fluorite.', '水250 mBを配管で入れ、加熱せずに混ぜると蛍石1個ができます。', '用管道输入250 mB水，无需加热，搅拌即可获得1个萤石。'),
        },
    }
    for index, lang in enumerate(('en_us', 'ja_jp', 'zh_cn')):
        path = A / f'lang/{lang}.json'
        data = json.loads(path.read_text())
        for name, captions in lessons.items():
            for key, words in captions.items():data[f'create_refinery_n_reactors.ponder.shared.{name}.{key}'] = words[index]
            data[f'create_refinery_n_reactors.ponder.{name}.header'] = captions['title'][index]
        write(path, data)


if __name__ == '__main__':
    recipes()
    structures()
    languages()
