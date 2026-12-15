"""Regenerate the two original surface sites for Forge 1.20.1 and NeoForge 1.21.1."""
from pathlib import Path
import gzip
import json
import struct

ROOT = Path(__file__).resolve().parents[1]


def utf(s):
    b = s.encode()
    return struct.pack(">H",len(b)) + b


def nbt(value):
    if isinstance(value,str):
        return 8,utf(value)
    if isinstance(value,int):
        return 3,struct.pack(">i",value)
    if isinstance(value,list):
        children = [nbt(child) for child in value]
        return 9,struct.pack(">Bi",children[0][0] if children else 0,len(children)) + b"".join(b for _,b in children)
    out = bytearray()
    for name,child in value.items():
        tag,payload = nbt(child)
        out.extend(bytes([tag]) + utf(name) + payload)
    return 10,bytes(out)+b"\x00"


def structure(studio,version):
    blocks = {}
    def put(x,y,z,block,props=None,tag=None):
        state = dict(Name="minecraft:"+block)
        if props:
            state["Properties"] = props
        blocks[x,y,z] = state,tag

    # Street faces south. Stone footings, a skylight and a covered porch.
    for x in range(11):
        for z in range(11):
            outer = x in (0,10) or z in (0,10)
            put(x,0,z,"cobblestone" if outer else "deepslate_tiles")
            put(x,1,z,("spruce_planks" if studio else "polished_andesite") if not outer else "stone_bricks")
            if not outer:
                for y in range(2,6):
                    put(x,y,z,"air")
                for y in range(2,6):
                    if x in (1,9) or z in (1,9):
                        if z==9 and x in (4,5,6) and y<5:
                            continue
                        if not studio and z==1 and 3<=x<=5 and y>=3:
                            continue
                        wall = "white_terracotta" if studio else "cracked_stone_bricks"
                        if x in (1,9) and z in (1,9):
                            wall = "dark_oak_log" if studio else "polished_basalt"
                        elif y in (3,4) and (x in (1,9) and z in (3,4,6,7) or z==9 and x in (3,7)):
                            wall = "light_gray_stained_glass" if studio else "iron_bars"
                        put(x,y,z,wall)
            if studio or not (2<=x<=5 and z<=5):
                put(x,6,z,("dark_oak_slab" if studio else "deepslate_tile_slab") if outer else
                    ("glass" if 4<=x<=6 and 4<=z<=6 else "dark_oak_planks" if studio else "deepslate_tiles"))
    for x in (3,7):
        put(x,5,7,"lantern" if studio else "soul_lantern",{"hanging":"true"})
        put(x,5,2,"lantern" if studio else "chain",{"hanging":"true"} if studio else None)
    if studio:
        for x in range(3,8):
            for y in range(2,6):
                put(x,y,2,"cyan_terracotta" if 3<x<7 else "red_wool")
        for z in range(3,8):
            for x in range(4,7):
                put(x,2,z,"red_carpet")
        put(5,2,3,"spruce_stairs",{"facing":"north"})
        put(3,2,3,"flower_pot")
        put(7,2,3,"potted_fern")
        for z in range(3,7):
            put(2,2,z,"bookshelf")
        put(2,3,5,"potted_poppy")
        put(7,2,7,"cartography_table")
        put(8,2,7,"bookshelf")
        put(8,3,7,"candle",{"candles":"3","lit":"true"})
        put(2,2,7,"spruce_planks")
        put(2,3,7,"barrel",{"facing":"south"},dict(id="minecraft:barrel",
            CustomName=json.dumps({"text":"留影馆 · 未领的合影"},ensure_ascii=False),LootTable="abovethememe:chests/photo_studio"))
    else:
        for x,z in [(3,3),(6,3),(7,6),(4,7),(2,8)]:
            put(x,2,z,"deepslate_tile_slab")
        for x,z in [(3,2),(8,6),(8,7),(6,2)]:
            put(x,2,z,"cobweb")
        for x in range(3,8):
            for z in range(3,8):
                if x in (3,7) or z in (3,7):
                    put(x,1,z,"chiseled_deepslate")
        put(5,2,5,"lodestone")
        put(5,3,5,"barrel",{"facing":"up"},dict(id="minecraft:barrel",
            CustomName=json.dumps({"text":"失效收容台 · 唯一静默点"},ensure_ascii=False),LootTable="abovethememe:chests/silent_site"))
        for x in (4,6):
            put(x,2,5,"polished_blackstone_brick_stairs",{"facing":"east" if x==4 else "west"})
            put(x,2,2,"iron_bars")
            put(x,3,2,"iron_bars")
        put(2,2,6,"chiseled_stone_bricks")
        put(8,2,4,"crying_obsidian")
    palette,rows = [],[]
    for pos,(state,tag) in blocks.items():
        if state not in palette:
            palette.append(state)
        row = dict(pos=list(pos),state=palette.index(state))
        if tag:
            row["nbt"]=tag
        rows.append(row)
    payload=dict(DataVersion=version,size=[11,7,11],palette=palette,blocks=rows,entities=[])
    return gzip.compress(b"\x0a\x00\x00"+nbt(payload)[1],mtime=0)


def write(file,data):
    file.parent.mkdir(parents=True,exist_ok=True)
    if isinstance(data,bytes):
        file.write_bytes(data)
    else:
        file.write_text(json.dumps(data,ensure_ascii=False,indent=2)+"\n",encoding="utf8")


for neo in (False,True):
    base = (ROOT/"neoforge" if neo else ROOT)/"src/main/resources/data/abovethememe"
    for studio in (True,False):
        name = "photo_studio" if studio else "silent_site"
        key = "abovethememe:"+name
        write(base/("structure" if neo else "structures")/(name+".nbt"),structure(studio,3955 if neo else 3465))
        write(base/"worldgen/structure"/(name+".json"),dict(type="minecraft:jigsaw",biomes="#minecraft:has_structure/pillager_outpost",
            step="surface_structures",spawn_overrides={},terrain_adaptation="beard_thin",start_pool=key,size=1,
            start_height=dict(absolute=-1),project_start_to_heightmap="WORLD_SURFACE_WG",use_expansion_hack=False,max_distance_from_center=32))
        write(base/"worldgen/template_pool"/(name+".json"),dict(name=key,fallback="minecraft:empty",
            elements=[dict(weight=1,element=dict(element_type="minecraft:single_pool_element",location=key,
            processors="minecraft:empty",projection="rigid"))]))
        write(base/"worldgen/structure_set"/(name+".json"),dict(structures=[dict(structure=key,weight=1)],
            placement=dict(type="minecraft:random_spread",spacing=28 if studio else 32,separation=12,
            salt=16579033 if studio else 16579039)))
        items = ["abovethememe:memory_camera","abovethememe:living_photo","minecraft:item_frame","minecraft:paper"] if studio else [
            "abovethememe:nietzsche_finger","abovethememe:containment_box","minecraft:bone","minecraft:string"]
        write(base/("loot_table" if neo else "loot_tables")/"chests"/(name+".json"),dict(type="minecraft:chest",
            pools=[dict(rolls=1,entries=[dict(type="minecraft:item",name=item)]) for item in items]))
