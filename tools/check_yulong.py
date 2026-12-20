"""Verify every Yulong block, dimension, network class and asset in the four playable jars."""
from zipfile import ZipFile
import gzip
import json

from yulong_site import NAMES, ROOT, NS, layout, structure

ASSETS = "assets/abovethememe/"
DATA = "data/abovethememe/"
JAVA = "com/abovethememe/"


def check(path):
    modern = "MC1.21.1-" in path.name
    with ZipFile(path) as jar:
        assert jar.testzip() is None, path
        files = set(jar.namelist())
        for n in files:
            assert not n.endswith(("DistrictGameTest.class", "StationJourney.class",
                                   "PhotoWorldsMixin.class", "world_preset/flat.json")), n

        def load(name):
            assert name in files, name
            return json.loads(jar.read(name))

        def model(name):
            data = load(ASSETS+"models/"+name+".json")
            for texture in data["textures"].values():
                assert texture.startswith(NS), texture
                key = ASSETS+"textures/"+texture[len(NS):]+".png"
                assert key in files and jar.read(key).startswith(b"\x89PNG\r\n\x1a\n"), key
            for part in data["elements"]:
                for face in part["faces"].values():
                    assert face["texture"][1:] in data["textures"], name

        texts = [load(ASSETS+"lang/"+lang+".json") for lang in ("zh_cn", "en_us")]
        assert len(NAMES)==len(set(NAMES))
        for part in NAMES:
            block = "yulong_"+part
            states = load(ASSETS+"blockstates/"+block+".json")["variants"]
            assert len(states) == (8 if part in ("gate", "hatch","stair","titanium_stair") else 4), block
            if part in ("stair","titanium_stair"):
                for i,facing in enumerate(("north","east","south","west")):
                    for half in ("top","bottom"):
                        variant=states["facing="+facing+",half="+half]
                        assert variant["y"]==i*90
                        assert variant["model"]==NS+"block/"+block+("_top" if half=="top" else "")
            for m in {state["model"] for state in states.values()}:
                assert m.startswith(NS), m
                model(m[len(NS):])
            assert all(lang.get("block.abovethememe."+block) for lang in texts), block
            assert load(ASSETS+"models/item/"+block+".json")["parent"] == NS+"block/"+block
            if not part.endswith("_gate") and part != "film":
                load(DATA+("loot_table/" if modern else "loot_tables/")+"blocks/"+block+".json")
        model("item/xiaoshi_chip")
        shader = ASSETS+"shaders/core/yulong_optics"
        program = load(shader+".json")
        assert program["attributes"] == ["Position", "UV0", "Color", "Normal"]
        assert program["vertex"] == program["fragment"] == NS+"yulong_optics"
        assert {entry["name"] for entry in program["uniforms"]} >= {"Eye","Clock","ModelViewMat","ProjMat"}
        for ext in (".vsh", ".fsh"):
            assert b"void main()" in jar.read(shader+ext)
        assert b"yulong_optics" in jar.read(JAVA+"client/ClientSetup.class")
        for name in ("entity/yulong_d017", "entity/yulong_city", "entity/yulong_lab", "misc/yulong_beam"):
            assert ASSETS+"textures/"+name+".png" in files, name
        assert not any("/sounds/xiaoshi" in n for n in files)
        assert jar.read(ASSETS+"sounds/yulong_gate.ogg").startswith(b"OggS")
        for name in ("dimension", "dimension_type", "worldgen/biome", "worldgen/configured_feature",
                     "worldgen/placed_feature"):
            load(DATA+name+"/yulong.json")
        for name in ("structure", "template_pool", "structure_set"):
            load(DATA+"worldgen/"+name+"/yulong_station.json")
        for name in ("yulong_station", "photo_studio", "silent_site"):
            load(DATA+"tags/worldgen/structure/signal/"+name+".json")
        load(DATA+"worldgen/processor_list/yulong_road.json")
        load(DATA+("recipe/" if modern else "recipes/")+"xiaoshi_chip.json")
        nbt = DATA+("structure/" if modern else "structures/")+"yulong_station.nbt"
        expected = gzip.decompress(structure(layout(), 3955 if modern else 3465))
        assert gzip.decompress(jar.read(nbt)) == expected and b"minecraft:" not in expected
        for name in ("yulong/Transit", "yulong/YulongCity", "yulong/StationWitness", "yulong/StationEvents$Attributes", "yulong/StationBlock$Step",
                     "network/XiaoshiPacket$Call", "network/XiaoshiPacket$Reply", "client/yulong/YulongProjection",
                     "client/yulong/YulongOptics",
                     "client/yulong/DispatchScreen", "client/yulong/StationDisplay"):
            assert JAVA+name+".class" in files, name
        if "Fabric-" in path.name:
            assert "fabric-gametest" not in load("fabric.mod.json")["entrypoints"]
            assert b"yulong.StationEvents$Attributes" in jar.read("abovethememe.common.listeners")
            assert b"yulong.StationDisplay" in jar.read("abovethememe.client.listeners")
        print(path.name, "OK", len(NAMES), "modules")


if __name__ == "__main__":
    with (ROOT/"gradle.properties").open(encoding="utf8") as source:
        version = next(s.split("=", 1)[1].strip() for s in source if s.startswith("mod_version="))
    for base in (ROOT, ROOT/"neoforge", ROOT/"fabric/1.20.1", ROOT/"fabric/1.21.1"):
        jars = list((base/"build/libs").glob("abovethememe-MC*-"+version+".jar"))
        assert len(jars) == 1, (base, jars)
        check(jars[0])
