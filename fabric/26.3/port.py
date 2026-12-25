"""Build 26.3 from exactly the same gameplay inputs as the 1.21.1 Fabric target.

Keep both intermediate trees in this project's build directory. Files in src/main/java
are 26.3-native implementations and take precedence over translated files.
"""
import json
import os
import re
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
FABRIC = HERE.parent
ROOT = FABRIC.parent
OUT = HERE / "build/generated"
BASE = HERE / "build/shared"
SRC = HERE / "src/main"
OLD = FABRIC / "1.21.1/src/main"
PACKAGE = "com/abovethememe/"
sys.path.insert(0, str(FABRIC))
sys.argv[1:] = ["1.21.1"]
import prepare as shared
import testing
import scenes
import actors
import rendering
import graphics
import shaders
import resources26
import screens
import interaction
import amend
import gear
import entities
import gameplay, bindings, persistence, items, levels

read = shared.read
written = set()
def write(path, content):
    written.add(path)
    data = content.encode("utf-8") if isinstance(content, str) else content
    if path.exists() and path.read_bytes() == data:
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(data)


# Relocate imports, fully-qualified names and JVM descriptors. Relocate short
# names in code only when the simple class name itself changed.
moves = json.loads(read(HERE / "relocations.json"))
short = {k.split(".")[-1]: v.split(".")[-1] for k,v in moves.items()
         if k.split(".")[-1] != v.split(".")[-1]}
moves.update({k.replace(".", "/"):v.replace(".", "/") for k,v in moves.items()})
qualified = re.compile(r"(?:net[./](?:minecraft|fabricmc)|com[./]mojang)(?:[./][a-z][a-z0-9_]*)+[./][A-Z][A-Za-z0-9_]*")
simple = re.compile(r"\b(" + "|".join(short) + r")\b")


def relocate(s):
    s = qualified.sub(lambda m:moves.get(m[0],m[0]), s)
    return simple.sub(lambda m:short[m[0]],s)


# Parse only invocations being translated. Nested calls, argument strings,
# arrays and comments must survive e.g. tag.getInt(prefix + map.get(k)).
token = re.compile(r"""//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|[()[\]{},]""", re.S)
def arguments(s, start):
    args = []
    depth = 0
    pos = start
    for t in token.finditer(s,start):
        if t[0] in ("(", "[", "{"):
            depth += 1
        elif t[0] in (")", "]", "}"):
            if not depth:
                last = s[pos:t.start()].strip()
                if last or args:
                    args.append(last)
                return args, t.end()
            depth -= 1
        elif t[0] == "," and depth == 0:
            args.append(s[pos:t.start()].strip())
            pos = t.end()
    return [],start


def calls(s,pattern,translate):
    # Work from the right so changes to nested expressions are visible.
    for m in reversed(list(pattern.finditer(s))):
        args,end = arguments(s,m.end())
        if end == m.end():
            continue
        new = translate(m,args)
        if new is not None:
            s = s[:m.start()] + new + s[end:]
    return s


defaults = {"Int":"0","Float":"0f","Double":"0d","Long":"0L","Boolean":"false",
            "String":'""',"Short":"(short)0","Byte":"(byte)0"}
nbt_calls = re.compile(r"\.(get(?:Int|Float|Double|Long|Boolean|String|Short|Byte|UUID|List|(?:Byte|Int|Long)Array)|hasUUID|putUUID|contains)\s*\(")
def nbt(m,args):
    name = m[1]
    if len(args) == 1:
        a = args[0]
        if name[3:] in defaults:
            return "." + name + "Or(" + a + ", " + defaults[name[3:]] + ")"
        if name.endswith("Array"):
            return f".{name}({a}).orElseGet(() -> new {name[3:-5].lower()}[0])"
        if name in ("getUUID","hasUUID"):
            return f".read({a}, net.minecraft.core.UUIDUtil.CODEC)" + (".isPresent()" if name=="hasUUID" else ".orElseThrow()")
        if name == "getList":
            return f".getListOrEmpty({a})"
    if len(args) == 2:
        a,b = args
        if name == "putUUID":
            return f".store({a}, net.minecraft.core.UUIDUtil.CODEC, {b})"
        if name == "getList":
            return f".oob$list({a}, {b})"
        if name == "contains":
            return f".oob$contains({a}, {b})"


def adapt(path,s):
    name = path.stem
    s = relocate(s)
    s = s.replace(".location()", ".identifier()").replace("ResourceKey::location","ResourceKey::identifier")
    s = s.replace(".serverLevel()",".level()")
    if "nbt" in s or "CompoundTag" in s or "ListTag" in s or ".oob$tag()" in s or "StackData" in s or ".hasUUID(" in s or ".putUUID(" in s or name in {"EggCord","PowerLinks","RightClickChoices","SeatTransfer","DispatchScreen","FilmItemRenderer","PhotoFade"}:
        s = calls(s,nbt_calls,nbt)
        s = s.replace(".getCompound(", ".getCompoundOrEmpty(").replace(".getAllKeys()",".keySet()")
        s = s.replace("net.minecraft.nbt.Tag.TAG_ANY_NUMERIC", "99").replace("Tag.TAG_ANY_NUMERIC", "99")
    s = re.sub(r"\.isClientSide\b(?!\s*\()", ".isClientSide()", s)
    if name == "ThreadGlass":
        s = s.replace("dst.take(limit,", "dst.take(g,limit,")
        s = s.replace("g.blit(layer.image,x,y,w,h,u*layer.width,v*layer.height,a,b,layer.width,layer.height);",
                      "g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED,layer.image,x,y,u*layer.width,v*layer.height,w,h,a,b,layer.width,layer.height,-1);")
    if name == "HudMotionMixin":
        s = s.replace("gui.Gui;", "gui.Hud;").replace("@Mixin(Gui.class)", "@Mixin(Hud.class)")
        s = s.replace('"renderPlayerHealth"', '"extractPlayerHealth"')
        s = s.replace('"renderSelectedItemName"','"extractSelectedItemName"')
        s = s.replace('"renderSlot"', '"extractSlot"').replace('"renderHeart"', '"extractHeart"')
    s = gameplay.translate(name,s,calls)
    s = persistence.translate(name,s,calls)
    s = bindings.translate(name,s)
    s = items.translate(name,s,calls)
    s = levels.translate(name,s,calls)
    s = entities.translate(name,s,calls)
    s = gear.translate(name,s,calls)
    s = interaction.translate(name,s,calls)
    s = screens.translate(name,s,calls)
    s = graphics.translate(name,s,calls)
    s = rendering.translate(name,s,calls)
    s = actors.translate(name,s,calls)
    s = scenes.translate(name,s,calls)
    return testing.translate(name,s,calls)


def generate():
    shared.GEN, shared.JAVA, shared.RES = BASE, BASE/"source", BASE/"resources"
    shared.prepare()
    files = {}
    for folder in (shared.JAVA,FABRIC/"shared/java",OLD/"java"):
        for p in folder.rglob("*.java"):
            key = p.relative_to(folder)
            if key in files:
                raise ValueError(f"duplicate shared source {key}")
            files[key] = p
    for key,p in sorted(files.items()):
        if not (SRC/"java"/key).is_file():
            base = adapt(key,read(p)).rstrip()+"\n"
            write(OUT/"source"/key,amend.apply(key,base))
    shaders.generate(sys.modules[__name__])
    resources26.generate(sys.modules[__name__])
    for p in shared.RES.iterdir():
        s = read(p)
        if p.suffix == ".json":
            cfg = json.loads(s)
            cfg["compatibilityLevel"] = "JAVA_25"
            if "client.FlightInputMixin" in cfg.get("client", ()):
                cfg["client"].remove("client.FlightInputMixin")
                cfg["mixins"].append("client.FlightInputMixin")
            if p.name == "abovethememe.mixins.json":
                cfg["client"].extend(["client.PhotoFeatureDrawMixin","client.PhotoVertexDrawMixin"])
            if p.name == "abovethememe.fabric.mixins.json":
                cfg["mixins"].extend(["TagTypesMixin","ConsumableMixin","SplashImpactMixin","LightViewMixin","SkyEntryMixin","RecipeMapMixin","RecipeRemaindersMixin","SmithingInputMixin"])
                cfg["client"].extend(["client.ActorStateMixin","client.FoldFeatureMixin","client.GuiPassMixin","client.FinalFrameMixin","client.LoadingMixin","client.StudioWeatherMixin","client.StudioRainMixin","client.FaceViewMixin","client.SectionViewMixin","client.ScreenChangeMixin","client.CameraFovMixin","client.PhotoScrollMixin","client.PhotoStripMixin","client.PhotoFrameMixin","client.ShadowViewMixin"])
            s = json.dumps(cfg,indent=2)+"\n"
        write(OUT/"resources"/p.name,s)
    if os.environ.get("FABRIC_ABOVE_FEATURES") == "1":
        write(OUT/"feature-tests.txt", read(BASE/"feature-tests.txt"))
    for p in OUT.rglob("*"):
        if p.is_file() and p not in written:
            p.unlink()
    print("Fabric 26.3:", len(files), "shared files,",len(list((SRC/"java").rglob("*.java"))),"native files")


if __name__ == "__main__":
    generate()
