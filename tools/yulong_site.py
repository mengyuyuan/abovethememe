"""Author the Yulong field station. Use Python 3.10+, then run tools/YulongAtlas.java."""
from pathlib import Path
from collections import Counter
import gzip
import json
import struct

ROOT = Path(__file__).resolve().parents[1]
NS = "abovethememe:"
ASSETS = ROOT / "src/main/resources/assets/abovethememe"
NAMES = "shell deck strut plinth rib band caution light glass rack seal number mat gate seat bench receiver recorder scanner medic beacon capsule pearl fog jet slab fin seam frost blue sun rim window suite core stone slate ice hatch film return_gate city_gate hall_gate summit_gate lift waymark spine lens stair titanium_stair alloy fascia coffer sill jade cabin brace planter leaf inlay".split()
DIRS = ("north", "east", "south", "west")
PANELS = ("receiver", "recorder", "scanner", "medic")
FACES = DIRS + ("up", "down")


def write(path, data):
    path.parent.mkdir(exist_ok=True, parents=True)
    if isinstance(data, bytes):
        path.write_bytes(data)
    else:
        path.write_text(json.dumps(data, ensure_ascii=False, indent=2) + "\n", encoding="utf8", newline="\n")


def utf(s):
    b = s.encode()
    return struct.pack(">H", len(b)) + b


def nbt(v):
    if isinstance(v, str):
        return 8, utf(v)
    if isinstance(v, int):
        return 3, struct.pack(">i", v)
    if isinstance(v, float):
        return 6, struct.pack(">d", v)
    if isinstance(v, list):
        items = [nbt(e) for e in v]
        tag = items[0][0] if items else 0
        assert all(t == tag for t, _ in items)
        return 9, struct.pack(">Bi", tag, len(items)) + b"".join(b for _, b in items)
    out = bytearray()
    for key, val in v.items():
        tag, payload = nbt(val)
        out.extend(bytes([tag]) + utf(key) + payload)
    return 10, bytes(out) + b"\x00"


def layout():
    # The overworld carries just a maintenance lid. The entire shaft under the
    # road is made of our blocks. No surrounding terrain or built houses in the template.
    shaft={}
    for h in range(3):
        for x in range(3):
            for z in range(3):
                shaft[x,h,z]=("jet" if h==0 else "rib","north")
    shaft[1,2,1]=("blue","north")
    shaft[1,3,1]=("hatch","north")
    return shaft


def structure(blocks, version):
    palette, rows = [], []
    for pos,(kind,facing) in blocks.items():
        props = dict(facing=facing)
        if kind == "hatch":
            props["open"] = "false"
        state = dict(Name=NS+"yulong_"+kind, Properties=props)
        if state not in palette:
            palette.append(state)
        rows.append(dict(pos=list(pos),state=palette.index(state)))
    payload = dict(DataVersion=version,size=[3,4,3],palette=palette,blocks=rows,entities=[])
    return gzip.compress(b"\x0a\x00\x00"+nbt(payload)[1],mtime=0)


def city(base):
    # World geometry is a single, deterministic, chunk-local feature. In particular
    # suppress all vanilla structure sets, terrain carvers, ores and ambient spawns.
    write(base/"dimension/yulong.json",dict(type=NS+"yulong",generator=dict(type="minecraft:flat",
          settings=dict(biome=NS+"yulong",lakes=False,features=True,structure_overrides=[],
          layers=[dict(block=NS+"yulong_stone",height=48)]))))
    write(base/"dimension_type/yulong.json",dict(ultrawarm=False,natural=False,piglin_safe=False,
          respawn_anchor_works=False,bed_works=True,has_raids=False,has_skylight=True,has_ceiling=False,
          coordinate_scale=1.0,ambient_light=.22,fixed_time=12600,logical_height=256,
          effects="minecraft:overworld",infiniburn="#minecraft:infiniburn_overworld",
          min_y=0,height=256,monster_spawn_light_level=0,monster_spawn_block_light_limit=0))
    write(base/"worldgen/biome/yulong.json",dict(has_precipitation=False,temperature=.54,downfall=0,
          effects=dict(fog_color=0x97aecd,water_color=0x429bad,water_fog_color=0x265478,sky_color=0x355789),
          carvers={},spawners={},spawn_costs={},features=[[],[],[],[],[],[],[],[],[],[NS+"yulong"]]))
    write(base/"worldgen/configured_feature/yulong.json",dict(type=NS+"yulong",config={}))
    write(base/"worldgen/placed_feature/yulong.json",dict(feature=NS+"yulong",placement=[]))


def pack(new, blocks):
    base = (ROOT / "neoforge" if new else ROOT) / "src/main/resources/data/abovethememe"
    city(base)
    name = "yulong_station"
    key = NS+name
    write(base/("structure" if new else "structures")/(name+".nbt"),structure(blocks,3955 if new else 3465))
    write(base/"worldgen/structure"/(name+".json"),dict(type="minecraft:jigsaw",
          biomes="#minecraft:has_structure/pillager_outpost",step="surface_structures",
          spawn_overrides={},terrain_adaptation="none",start_pool=key,size=1,
          start_height=dict(absolute=-4),project_start_to_heightmap="OCEAN_FLOOR_WG",
          use_expansion_hack=False,max_distance_from_center=32))
    # Anchor each column to the actual top solid block, not the start chunk's height.
    write(base/"worldgen/processor_list/yulong_road.json",dict(processors=[
          dict(processor_type="minecraft:gravity",heightmap="OCEAN_FLOOR_WG",offset=-4)]))
    write(base/"worldgen/template_pool"/(name+".json"),dict(name=key,fallback="minecraft:empty",
          elements=[dict(weight=1,element=dict(element_type="minecraft:single_pool_element",
          location=key, processors=NS+"yulong_road",projection="rigid"))]))
    write(base/"worldgen/structure_set"/(name+".json"),dict(structures=[dict(structure=key,weight=1)],
          placement=dict(type="minecraft:random_spread",spacing=18,separation=8,salt=16579043)))
    for id_ in (name, "photo_studio", "silent_site"):
        write(base/"tags/worldgen/structure/signal"/(id_+".json"),dict(replace=False,values=[NS+id_]))
    for part in NAMES:
        id_ = "yulong_"+part
        if part.endswith("_gate") or part=="film": continue
        write(base/("loot_table" if new else "loot_tables")/"blocks"/(id_+".json"),
              dict(type="minecraft:block",pools=[dict(rolls=1,entries=[dict(type="minecraft:item",name=NS+id_)],
              conditions=[dict(condition="minecraft:survives_explosion")])]))
    chip = NS+"xiaoshi_chip"
    ingredients = [dict(item="minecraft:"+s) for s in ("paper","copper_ingot","redstone")]
    write(base/("recipe" if new else "recipes")/"xiaoshi_chip.json",
          dict(type="minecraft:crafting_shapeless",category="misc",ingredients=ingredients,
          result={("id" if new else "item"):chip,"count":1}))
    write(base/("advancement" if new else "advancements")/"recipes/misc/xiaoshi_chip.json",
          dict(parent="minecraft:recipes/root",criteria=dict(copper=dict(trigger="minecraft:inventory_changed",
          conditions=dict(items=[dict(items=["minecraft:copper_ingot"])]))),rewards=dict(recipes=[chip])))


def model(kind):
    # Ordinary faces are culled against neighbours. Special furniture uses
    # individually mapped panels instead of scaled block textures.
    textures = {}
    parts = []
    def box(start,end,skin, *, sides=None,full=True,cull=False):
        faces = {}
        for side in FACES:
            tile = (sides or {}).get(side,skin)
            if tile is None:
                continue
            textures[tile] = NS+"block/yulong_"+tile
            face = dict(texture="#"+tile)
            if full:
                face["uv"]=[0,0,16,16]
            if cull:
                face["cullface"]=side
            faces[side]=face
        parts.append({"from":start,"to":end,"faces":faces})

    if kind == "gate":
        box([0,0,6],[16,16,10],"strut",sides=dict(north=kind,south=kind),full=False)
    elif kind == "gate_open":
        # No posts in the middle of the open doorway. Empty baked model.
        textures["strut"]=NS+"block/yulong_strut"
    elif kind == "hatch_open":
        box([0,0,0],[16,2,16],"jet",sides=dict(up="film"))
        box([0,14,14],[16,30,16],"hatch",sides=dict(west="jet",east="jet"))
        for x in (0,15):
            box([x,2,0],[x+1,16,16],"jet",sides=dict(up="blue"))
        for z in (0,15):
            box([1,2,z],[15,16,z+1],"rib",sides=dict(up="blue"))
        box([1,10,1],[15,10.2,15],None,sides=dict(up="film"))
    elif kind == "hatch":
        box([0,0,0],[16,16,16],"jet",sides=dict(up="hatch"),cull=True)
    elif kind == "film":
        box([0,0,0],[16,1,16],None,sides=dict(up="film",down="film"))
    elif kind.endswith("_gate"):
        box([0,0,7.85],[16,16,8.15],None,sides=dict(north=kind,south=kind))
    elif kind in ("stair","stair_top","titanium_stair","titanium_stair_top"):
        skin="alloy" if kind.startswith("titanium") else "pearl"
        top=kind.endswith("_top")
        box([0,8 if top else 0,0],[16,16 if top else 8,16],skin,full=False)
        box([0,0 if top else 8,8],[16,8 if top else 16,16],skin,full=False,
            sides={"up" if top else "down":None})
    elif kind=="brace":
        box([2,0,3],[14,16,13],"alloy",full=False)
        for x in (0,11):
            box([x,0,1],[x+5,16,15],"pearl",full=False)
        for z in (2,13):
            box([6,0,z],[10,16,z+1],"jade",full=False)
    elif kind=="coffer":
        box([0,8,0],[16,16,16],"alloy",sides=dict(down="frost"),full=False)
        parts[-1]["shade"]=False
        for x in (0,13):
            box([x,3,0],[x+3,8,16],"pearl",full=False)
        for z in (0,7,14):
            box([3,6,z],[13,8,z+2],"alloy",full=False)
    elif kind=="planter":
        box([1,0,1],[15,3,15],"alloy",full=False)
        box([0,3,0],[16,14,16],"pearl",sides=dict(up="planter"),full=False)
        for z in (0,14):
            box([0,14,z],[16,16,z+2],"jade",full=False)
        for x in (0,14):
            box([x,14,2],[x+2,16,14],"jade",full=False)
    elif kind=="fascia":
        box([0,0,0],[16,16,16],"fascia",sides=dict(up="pearl",down="alloy"),cull=True)
    elif kind=="sill":
        box([0,0,0],[16,16,16],"sill",sides=dict(up="alloy",down="sun"),cull=True)
    elif kind=="inlay":
        box([0,0,0],[16,16,16],"alloy",sides=dict(up="inlay"),cull=True)
    elif kind in ("slab","fin"):
        v=0 if kind=="slab" else 8
        box([0,v,0],[16,v+8,16],"pearl",full=False)
    elif kind=="lens":
        box([2,5,2],[14,11,14],"fog",sides=dict(up="pearl",down="frost"))
        box([1,6,1],[15,9,15],"blue")
        box([3,4,3],[13,5,13],"frost")
    elif kind in ("lift","core","waymark"):
        box([0,0,0],[16,16,16],"jet",sides=dict(up=kind),cull=True)
    elif kind=="seam":
        box([0,0,0],[16,16,16],"seam",sides=dict(up="line",down="line"),cull=True)
    elif kind=="rim":
        box([0,0,0],[16,16,16],"rim",sides=dict(up="rim",down="frost"),cull=True)
    elif kind == "seat":
        box([2,0,4],[14,1.5,14],"strut",full=False)
        box([4,1.5,10],[12,5,14],"plinth",full=False)
        box([1,5,1],[15,8,15],"seat",sides=dict(up="deck"),full=False)
        box([1,2,14],[15,5,15],"band")
    elif kind == "bench":
        box([1,0,3],[15,1,15],"strut",full=False)
        box([3,1,10],[13,11,14],"plinth")
        box([4,5,9],[12,6,10],"band")
        box([0,11,0],[16,13,16],"bench",sides=dict(up="shell"),full=False)
    elif kind == "capsule":
        box([1,0,0],[15,2,16],"plinth",full=False)
        box([0,2,0],[16,5,16],"capsule",sides=dict(up="seat"),full=False)
        for v in (0,14):
            box([v,5,0],[v+2,8,16],"shell",sides=dict(up="band"),full=False)
        box([2,5,12],[14,7,16],"deck",full=False)
    elif kind == "beacon":
        box([3,0,3],[13,3,13],"strut",full=False)
        box([4,3,4],[12,14,12],"beacon")
        box([3,14,3],[13,16,13],"strut",sides=dict(up="light"),full=False)
    elif kind in PANELS:
        box([1,0,2],[15,2,15],"plinth",full=False)
        box([3,2,4],[13,10,13],"rib",sides=dict(north="console"))
        box([1,10,1],[15,15,15],"strut",sides=dict(north="console"),full=False)
        box([2,15,2],[14,16,14],"strut",sides=dict(up=kind))
        box([4,5,3],[12,13,4],"strut",sides=dict(north=kind))
        for v in (1,14):
            box([v,3,5],[v+1,10,12],"shell",full=False)
        for v in (2,12):
            box([v,11,0.875],[v+2,14,1],"plinth",sides=dict(north=kind+"_line"))
        box([5,13,0.875],[11,14,1],"plinth",sides=dict(north=kind+"_line"))
    elif kind=="chip":
        box([2,2,7],[14,14,9],"chip",sides=dict(east="strut",west="strut",up="strut",down="strut"))
        box([5,5,6],[11,11,7],"core")
    elif kind in ("seal","number","rack"):
        box([0,0,0],[16,16,16],"strut",sides=dict(north=kind),cull=True)
    elif kind=="mat":
        box([0,0,0],[16,16,16],"strut",sides=dict(up=kind),cull=True)
    else:
        box([0,0,0],[16,16,16],kind,cull=True)
    textures["particle"]=textures.get(kind,next(iter(textures.values())))
    display = dict(gui=dict(rotation=[25,225,0],scale=[.62]*3),
            ground=dict(translation=[0,3,0],scale=[.28]*3),
            thirdperson_righthand=dict(rotation=[75,45,0],translation=[0,2.5,0],scale=[.37]*3),
            thirdperson_lefthand=dict(rotation=[75,45,0],translation=[0,2.5,0],scale=[.37]*3),
            firstperson_righthand=dict(rotation=[0,45,0],scale=[.40]*3),
            firstperson_lefthand=dict(rotation=[0,225,0],scale=[.40]*3))
    if kind=="chip":
        display["gui"]=dict(rotation=[12,203,-8],scale=[1.13]*3)
        for hand in ("right","left"):
            display["firstperson_"+hand+"hand"]=dict(rotation=[-8,205,6],scale=[.55]*3)
    out = dict(textures=textures,elements=parts,display=display)
    if kind in ("sun","frost","blue","rim","sill") or kind.endswith("_gate"):
        for part in parts:
            part["shade"]=False
    if kind in ("gate","gate_open","glass","hatch_open","film") or kind.endswith("_gate"):
        out.update(render_type="minecraft:cutout",ambientocclusion=False)
    return out


def assets():
    for part in NAMES:
        id_ = "yulong_"+part
        variants = {}
        name = NS+"block/"+id_
        for i,f in enumerate(DIRS):
            state = "facing="+f
            if part in ("gate","hatch"):
                variants[state+",open=true"]=dict(model=name+"_open",y=i*90)
                state+=",open=false"
            if part in ("stair","titanium_stair"):
                variants[state+",half=top"]=dict(model=name+"_top",y=i*90)
                state+=",half=bottom"
            variants[state]=dict(model=name,y=i*90)
        write(ASSETS/"blockstates"/(id_+".json"),dict(variants=variants))
        write(ASSETS/"models/block"/(id_+".json"),model(part))
        write(ASSETS/"models/item"/(id_+".json"),dict(parent=name))
    for part in ("gate_open","hatch_open","stair_top","titanium_stair_top"):
        write(ASSETS/"models/block"/("yulong_"+part+".json"),model(part))
    write(ASSETS/"models/item/xiaoshi_chip.json",model("chip"))


if __name__ == "__main__":
    data = layout()
    for current in (False,True):
        pack(current,data)
    assets()
    count = Counter(v[0] for v in data.values() if v)
    print(sum(count.values()),"subsurface modules /",len(NAMES),"designs in the city kit")
