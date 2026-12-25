"""Materialize the matching gameplay sources and the client/common listener index.
No upstream source or project is edited. This script uses only the Python standard library.
"""
from pathlib import Path
import json
import re
import sys
import os
import vanilla
import injections

ROOT = Path(__file__).resolve().parent
VERSION = sys.argv[1]
if VERSION not in ("1.20.1", "1.21.1"):
    raise SystemExit("Expected the Minecraft version")
MODERN = VERSION == "1.21.1"
MC = ROOT / VERSION
GEN = MC / "build/generated"
JAVA = GEN / "source"
RES = GEN / "resources"
BASE = ROOT.parent / "src/main"
NEO = ROOT.parent / "neoforge/src/main"
SRC = NEO if MODERN else BASE
PACKAGE = "com/abovethememe/"
FAB = "com.abovethememe.fabric."
GENERATED = set()
INDEX = {True: set(), False: set()}
# Only integrations whose target is an FML class or a Forge-added method. Their vanilla
# counterparts are handled at the callsite in the Fabric mixin set.
FOREIGN = {
    "IndexedMaterialMixin", "FastBenchMaterialMixin",
    "ForgeSurfaceReachMixin","ForgeHealthRowsMixin","ArmorEventMixin","CaptiveBucketMixin","ItemToolActionMixin","MachineForgeHopperMixin",
    "MachineInventoryMixin","PlacementSurfaceMixin","RuleMaskMixin","RuleStackMixin",
    "CurioProviderMixin","CurioEventsMixin","CurioHooksMixin","CurioItemProviderMixin",
    "CuriosToolExperienceMixin","CurioQueriesMixin","CurioUtilityMixin",
}
if not MODERN:
    FOREIGN.add("ToolExperienceMixin")

def read(path):
    return path.read_text(encoding="utf-8-sig")

def write(path, data):
    GENERATED.add(path)
    b = data.encode("utf-8")
    if path.is_file() and path.read_bytes() == b:
        return
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_bytes(b)

def strip_method(text, signature):
    """Remove a loader-only method including its annotation, matching nested braces."""
    while True:
        match = re.search(signature, text)
        if not match:
            return text
        start = text.index("{",match.end())
        depth = 0
        for i in range(start,len(text)):
            depth += int(text[i] == "{")-int(text[i] == "}")
            if not depth:
                text = text[:match.start()] + text[i+1:]
                break
        else:
            raise ValueError(signature)

def index(text, path):
    pattern=r"@(?:[\w.]+\.)?EventBusSubscriber\s*\(([^)]*)\)"
    package=path[:-5].replace("/",".")
    for m in re.finditer(pattern,text):
        cls=re.search(r"\bclass\s+(\w+)",text[m.end():])
        if not cls:
            raise ValueError(path)
        name=cls[1]
        if package.split(".")[-1] != name:
            name=package+"$"+name
        else:
            name=package
        INDEX["Dist.CLIENT" in m[1]].add(name)
    return re.sub(pattern,"",text)

def convert_loader(m):
    name=m[1]
    simple=name.rsplit(".",1)[-1]
    # Keep versions of config/registry abstractions that share the same data model.
    names={
        "Dist":"Platform.Dist","FMLEnvironment":"Platform","DistExecutor":"Platform",
        "ModList":"Platform","FMLPaths":"Platform.Paths","ServerLifecycleHooks":"Platform",
        "ForgeConfigSpec":"Settings","ModConfigSpec":"Settings",
        "ForgeRegistries":"GameRegistries","DeferredRegister":"RegistryBatch",
        "RegistryObject":"EntryRef","DeferredHolder":"RegistryBatch.HolderRef",
        "ForgeSpawnEggItem":"SpawnEggItem","DeferredSpawnEggItem":"SpawnEggItem",
        "IEventBus":"Bus","Event":"Bus.Event","EventPriority":"Bus.Priority","SubscribeEvent":"Bus.Listen",
        "MinecraftForge":"Platform","NeoForge":"Platform","TriState":"Bus.TriState",
        "SimpleChannel":"Channel","NetworkEvent":"Channel","NetworkDirection":"Channel",
        "PacketDistributor":"Delivery","AttachmentType":"Memory.Slot",
        "ForgeMod":"GameAttributes","NeoForgeMod":"GameAttributes",
        "FakePlayer":"FakePlayer","FakePlayerFactory":"FakePlayers",
        "PartEntity":"Multipart","Tags":"GameTags",
        "ForgeHooks":"Hooks","CommonHooks":"Hooks","ForgeEventFactory":"Hooks","EventHooks":"Hooks",
        "ForgeCapabilities":"Ports","Capabilities":"Ports",
        "ToolAction":"Tools.Action","ItemAbility":"Tools.Action","ToolActions":"Tools","ItemAbilities":"Tools",
    }
    if simple=="SpawnEggItem" or simple in ("ForgeSpawnEggItem","DeferredSpawnEggItem"):
        return "net.minecraft.world.item.SpawnEggItem"
    if simple=="FakePlayer":
        return "net.fabricmc.fabric.api.entity.FakePlayer"
    if simple=="*":
        return FAB+"Events.*"
    if simple in names:
        return FAB+names[simple]
    if name.startswith("client.event.") or simple=="FMLClientSetupEvent":
        return FAB+"client.ClientEvents."+simple
    if name.startswith("event.") or simple.endswith("Event"):
        return FAB+"Events."+simple
    return FAB+simple

# A type-level rename is also needed for simple names used after an import statement.
RENAMES={
    "DistExecutor":"Platform","FMLEnvironment":"Platform","FMLPaths":"Paths","ModList":"Platform",
    "ForgeConfigSpec":"Settings","ModConfigSpec":"Settings",
    "ForgeRegistries":"GameRegistries","DeferredRegister":"RegistryBatch","DeferredHolder":"HolderRef",
    "RegistryObject":"EntryRef","IEventBus":"Bus","EventPriority":"Priority","SubscribeEvent":"Listen",
    "ServerLifecycleHooks":"Platform","ForgeSpawnEggItem":"SpawnEggItem","DeferredSpawnEggItem":"SpawnEggItem",
    "MinecraftForge":"Platform","NeoForge":"Platform","AttachmentType":"Slot",
    "ForgeMod":"GameAttributes","NeoForgeMod":"GameAttributes",
    "ForgeHooks":"Hooks","CommonHooks":"Hooks","ForgeEventFactory":"Hooks","EventHooks":"Hooks",
    "PacketDistributor":"Delivery","PartEntity":"Multipart","FakePlayerFactory":"FakePlayers",
    "NetworkEvent":"Channel","NetworkDirection":"Channel","SimpleChannel":"Channel",
    "ToolAction":"Action","ItemAbility":"Action","ToolActions":"Tools","ItemAbilities":"Tools",
    "ForgeCapabilities":"Ports","Capabilities":"Ports",
}
LOADER = re.compile(r"\bnet\.(?:minecraftforge|neoforged(?:\.neoforge)?)\.((?:[a-z]\w*\.)+(?:[A-Z]\w*|\*))")
RENAME = re.compile(r"\b(?:"+"|".join(RENAMES)+r")\b")

def adapt(path, t):
    t=t.replace("javax.annotation.Nullable","org.jetbrains.annotations.Nullable")
    if MODERN:
        t=t.replace("ModEffects.MINDLESS","net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.wrapAsHolder(ModEffects.MINDLESS.get())")
    else:
        t=re.sub(r"(?:net\.minecraft\.resources\.)?ResourceLocation\.(?:fromNamespaceAndPath|parse|withDefaultNamespace)\(", "new net.minecraft.resources.ResourceLocation(",t)
        t=t.replace("ResourceLocation::parse","ResourceLocation::new")
    name=Path(path).stem
    if name.endswith("CapabilityEvents") and not MODERN:
        t=strip_method(t,r"@SubscribeEvent\s+public static void \w+\s*\(AttachCapabilitiesEvent")
        t=re.sub(r"@Mod\.EventBusSubscriber\([^\n]*Bus\.MOD\)\s*public static class ModBusEvents\s*\{.*?\n    \}","",t,flags=re.S)
        t=re.sub(r"^import .*(?:RegisterCapabilitiesEvent|AttachCapabilitiesEvent);\n","",t,flags=re.M)
        t=re.sub(r"^\s*[\w.()]+\.(?:reviveCaps|invalidateCaps)\(\);","",t,flags=re.M)
    if "EventBusSubscriber" in t:
        t=index(t,path)
    t=re.sub(r"^import net\.(?:minecraftforge|neoforged)\.fml\.common\.(?:Mod|EventBusSubscriber);\n","",t,flags=re.M)
    if name=="ModEntities":
        # Fabric's builder does not require vanilla DataFixer entries for mod entities.
        t=re.sub(r"EntityType\.Builder\.(?:<\w+>)?of\((\w+)::new, (MobCategory\.\w+)\)",
                 r"net.fabricmc.fabric.api.object.builder.v1.entity.FabricEntityTypeBuilder.<\1>create(\2, \1::new)",t)
        t=re.sub(r"\.sized\(([^)]+)\)",r".dimensions(net.minecraft.world.entity.EntityDimensions.scalable(\1))",t)
        t=t.replace(".clientTrackingRange(", ".trackRangeChunks(").replace(".updateInterval(", ".trackedUpdateRate(")
        t=t.replace(".noSave()",".disableSaving()").replace(".noSummon()",".disableSummon()")
        t=re.sub(r'\.build\("\w+"\)',".build()",t)
    if name=="ModNetwork":
        t=re.sub(r"^import net\.minecraftforge\.network\.NetworkRegistry;\n","",t,flags=re.M)
        t=re.sub(r"NetworkRegistry\.newSimpleChannel\(.*?\n    \);","new Channel();",t,flags=re.S)
        t=t.replace("net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event","")
        t=t.replace('CHANNEL.init(event, "21.1." + PROTOCOL_VERSION);',"")
        t=t.replace("CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), packet);","CHANNEL.send(player, packet);")
        t=t.replace("CHANNEL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> entity), packet);","CHANNEL.track(entity,packet);")
    if name in ("FilmItem","MinedEntityBlockItem"):
        t=strip_method(t,r"@Override\s+public void initializeClient\(")
        t=re.sub(r"^import .*?(?:IClientItemExtensions|BlockEntityWithoutLevelRenderer);\n","",t,flags=re.M)
    if name=="IngredientMatchMixin":
        t=re.sub(r"^import net\.(?:minecraftforge|neoforged).*?Ingredient;\n","",t,flags=re.M)
        t=re.sub(r"@Mixin\(value=\{Ingredient\.class,.*?\)","@Mixin(Ingredient.class)",t,flags=re.S)
        t=t.replace(",remap=false","")
    if name=="BlockRenderDispatcherMixin":
        t=strip_method(t,r'@Inject\(\s*method = "renderBatched[^"]+ModelData;')
    if name=="GraftedBlockWorldRenderer":
        t=strip_method(t,r"public static ModelData modelData\(")
    if name=="EntityMixin" and MODERN:
        t=strip_method(t,r'@org\.spongepowered\.asm\.mixin\.injection\.ModifyVariable\(method="load",at=@At\("HEAD"\),argsOnly=true\)')
    if name.endswith("CapabilityProvider"):
        t=t.replace("com.abovethememe.port.Attachments","com.abovethememe.fabric.Memory")
        t=t.replace("Attachments.register(","Memory.register(")
        t=t.replace("entity.getData(TYPE)","entity.oob$memory().get(TYPE.get(), true)")
        t=t.replace("entity.getExistingDataOrNull(TYPE)","entity.oob$memory().get(TYPE.get(), false)")
    if name=="ModCreativeTabs":
        t=t.replace("CreativeModeTab.builder()","net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup.builder()")
        t=t.replace(".withSearchBar()","")
    if name=="ModItems":
        t=t.replace("(ModEntities.IMPOSTOR,","(ModEntities.IMPOSTOR.get(),")
    if path.startswith(PACKAGE+"registry/"):
        t=t.replace("modEventBus","bus")
    t=t.replace("getPersistentData()","oob$tag()")
    t=t.replace("getModInfo().getVersion().toString()", "getMetadata().getVersion().getFriendlyString()")
    if name=="PhotoPort":
        # Look up the other mod's selection in Fabric's own component containers.
        t=t.replace('"ForgeCaps","neoforge:attachments","NeoForgeData","ForgeData"', '"cardinal_components","fabric:attachments"')
    t=t.replace('"NeoForgeData"', '"abovethememe:data"').replace('"ForgeData"', '"abovethememe:data"')
    t=t.replace('"neoforge:attachments"', '"abovethememe:traits"').replace('"ForgeCaps"', '"abovethememe:traits"')
    if MODERN and ("import com.abovethememe.port.*;" in t or "import com.abovethememe.port.Channel;" in t):
        t=t.replace("import com.abovethememe.port.Channel;", "import com.abovethememe.fabric.Channel;")
        t=t.replace("import com.abovethememe.port.*;", "import com.abovethememe.port.*;\nimport com.abovethememe.fabric.Channel;")
    t=LOADER.sub(convert_loader,t)
    t=RENAME.sub(lambda m: RENAMES[m[0]],t)
    if MODERN:
        # Normalize equivalent event signatures once. Phase-specific callbacks only run
        # on their own phase (the legacy branches retain their original phase guards).
        for src,dst in {
            "LivingIncomingDamageEvent":"LivingAttackEvent",
            "LivingDamageEvent.Pre":"LivingDamageEvent",
            "FinalizeSpawnEvent":"MobSpawnEvent.FinalizeSpawn",
            "MobDespawnEvent":"MobSpawnEvent.AllowDespawn",
            "BlockGrowFeatureEvent":"SaplingGrowTreeEvent",
            "CanPlayerSleepEvent":"PlayerSleepInBedEvent",
            "ItemEntityPickupEvent.Pre":"EntityItemPickupEvent",
            "CropGrowEvent.Pre":"BlockEvent.CropGrowEvent.Pre",
        }.items():
            for root in ("MobSpawnEvent","BlockEvent","ItemEntityPickupEvent"):
                if dst.startswith(root+".") and "import "+FAB+"Events."+src+";" in t:
                    t=t.replace("import "+FAB+"Events."+src+";","import "+FAB+"Events."+root+";")
            t=re.sub(r"(?<![\w])"+re.escape(src)+r"\b",lambda m:dst,t)
        t=t.replace(FAB+"Events.CropGrowEvent;",FAB+"Events.BlockEvent;")
        t=t.replace(FAB+"Events.ItemEntityPickupEvent;",FAB+"Events.ItemEntityPickupEvent;\nimport "+FAB+"Events.EntityItemPickupEvent;")
        t=t.replace("Result.DO_NOT_APPLY","Result.DENY").replace("Result.DO_NOT_GROW","Result.DENY")
        for a,b in [("FALSE","DENY"),("TRUE","ALLOW"),("DEFAULT","DEFAULT")]:
            t=t.replace(FAB+"Bus.TriState."+a,FAB+"Bus.Event.Result."+b)
            t=re.sub(r"(?<!\.)\bTriState\."+a+r"\b",FAB+"Bus.Event.Result."+b,t)
        for tick,phase in [("ClientTickEvent","Post"),("LevelTickEvent","Post"),("PlayerTickEvent","Post"),("ServerTickEvent","Post"),("RenderFrameEvent","Pre")]:
            new="RenderTickEvent" if tick=="RenderFrameEvent" else tick
            t=re.sub(r"import com\.abovethememe\.fabric\.(?:client\.ClientEvents|Events)\."+tick+r";",
                     "import "+FAB+"Events.TickEvent."+new+";",t)
            t=re.sub(r"com\.abovethememe\.fabric\.(?:client\.ClientEvents|Events)\."+tick+r"\."+phase,
                     FAB+"Events.TickEvent."+new,t)
            t=t.replace(tick+"."+phase,new)
            if tick+"." in t and new!=tick: t=t.replace(tick+".",new+".")
    t=re.sub(r"RegistryBatch.create\((GameRegistries\.\w+),",r"RegistryBatch.create(\1.registry(),",t)
    if "import com.abovethememe.fabric.GameTags;" in t:
        t=re.sub(r"(?<![\w.])Tags\.","GameTags.",t)
    if name=="ClientSetup":
        t=re.sub(r"new ShaderInstance\(event\.getResourceProvider\(\),\s*(.*?),\s*(DefaultVertexFormat\.\w+)\),",
                 r"\1, \2,",t)
    if name=="DesktopShareClientCommand":
        t=t.replace("net.minecraft.commands.Commands;", "net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;").replace("Commands.literal(","ClientCommandManager.literal(")
    if MODERN:
        t=t.replace("RenderGuiLayerEvent","RenderGuiOverlayEvent")
        t=t.replace(".getPartialTick().getGameTimeDeltaPartialTick(false)",".getPartialTick()")
        t=t.replace(FAB+"Events.ICancellableEvent", FAB+"Bus.Event")
        t=re.sub(r"\b(?:net\.minecraft\.world\.level\.saveddata\.)?SavedData\.Factory<>\(", "net.minecraft.world.level.saveddata.SavedData.Factory<>(",t)
        # NeoForge's two-argument convenience overload has no vanilla DataFix type.
        start=0
        while (begin:=t.find("SavedData.Factory<>(",start))>=0:
            depth,commas=1,0
            for i in range(begin+len("SavedData.Factory<>("),len(t)):
                depth+=int(t[i]=="(")-int(t[i]==")")
                if depth==1 and t[i]==",": commas+=1
                if depth==0:
                    if commas==1: t=t[:i]+", null"+t[i:]
                    start=i+1
                    break
            else: raise ValueError(path)
    t=vanilla.adapt(name,t,MODERN)
    return injections.adapt(name,t,MODERN) if path.startswith(PACKAGE+"mixin/") else t

def prepare():
    # In intermediary, the typed recipe overloads can have a different name on
    # each implementing class. Remap them independently, including @At selectors.
    recipe_targets = {"StackCopyMixin": ("BookCloningRecipe", "MapCloningRecipe")}
    if MODERN:
        recipe_targets["SmithingTemplateMixin"] = ("SmithingTransformRecipe", "SmithingTrimRecipe")
    files={p.relative_to(SRC/"java").as_posix():p for p in (SRC/"java").rglob("*.java")}
    if MODERN:
        for key in read(NEO.parent.parent/"shared-sources.txt").splitlines():
            if key:
                assert key not in files
                files[key]=BASE/"java"/key
    else:
        for p in (NEO/"java"/PACKAGE/"capability").rglob("*CapabilityProvider.java"):
            files[p.relative_to(NEO/"java").as_posix()]=p
    for key,p in sorted(files.items()):
        if (MC/"src/main/java"/key).exists() or (ROOT/"shared/java"/key).exists():
            continue
        if key in (PACKAGE+"AboveTheMemeMod.java", PACKAGE+"port/Channel.java", PACKAGE+"port/Attachments.java"):
            continue
        if key.startswith(PACKAGE+"mixin/") and p.stem in FOREIGN:
            continue
        text = adapt(key,read(p))
        if p.stem in recipe_targets:
            for target in recipe_targets[p.stem]:
                name = target + "Mixin"
                single = re.sub(r"@Mixin\(\{[^}]+\}\)", f"@Mixin({target}.class)", text)
                assert single != text
                write((JAVA/key).with_name(name+".java"),single.replace(p.stem,name))
        else:
            write(JAVA/key,text)
    if os.environ.get("FABRIC_ABOVE_TESTS")=="1":
        for base in (BASE.parent/"compatTest/shared",SRC.parent/"compatTest/java"):
            for java in (base/PACKAGE/"core/longji").glob("*.java"):
                key=java.relative_to(base).as_posix()
                t=re.sub(r"^import .*gametest\.(?:PrefixGameTestTemplate|GameTestHolder);\n|^@(?:GameTestHolder|PrefixGameTestTemplate).*\n","",read(java),flags=re.M)
                t=t.replace('template="arena"','template="abovethememe:arena"')
                t=t.replace("new FakePlayer(","FakePlayer.get(")
                t=t.replace("NeoForge.EVENT_BUS.post(","NeoForge.EVENT_BUS.fire(")
                if not MODERN and java.stem=="DragonSpineGameTest":
                    # Fabric's FakePlayer hard-codes startRiding=false. Use only its
                    # no-op connection, as the 1.21.1 integration suite does.
                    t=t.replace("FakePlayer.get(","rider(").replace("FakePlayer actor","net.minecraft.server.level.ServerPlayer actor")
                    t=t.rstrip()[:-1]+"""
    private static net.minecraft.server.level.ServerPlayer rider(net.minecraft.server.level.ServerLevel level,GameProfile profile) {
        var rider=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,profile);
        rider.connection=FakePlayer.get(level,profile).connection;
        return rider;
    }
}
"""
                write(JAVA/key,adapt(key,t))
        for java in (ROOT/"tests").rglob("*.java"):
            write(JAVA/java.relative_to(ROOT/"tests"),read(java))
    if os.environ.get("FABRIC_ABOVE_FEATURES")=="1":
        import cases
        names=[]
        for key,source in cases.collect(BASE.parent,SRC.parent,MODERN):
            write(JAVA/key,adapt(key,source))
            if "@GameTest(" in source: names.append(key[:-5].replace("/","."))
        write(GEN/"feature-tests.txt","\n".join(names)+"\n")
    if os.environ.get("FABRIC_ABOVE_CLIENT")=="1":
        for java in (ROOT/"clientTest").rglob("*.java"):
            text=read(java).replace("/*screen*/",",mc.screen" if MODERN else "")
            text=text.replace("/*kind*/","ServerData.Type.LAN" if MODERN else "true")
            text=text.replace("/*transfer*/",",null" if MODERN else "")
            write(JAVA/java.relative_to(ROOT/"clientTest"),text)
    mix=json.loads(read(SRC/"resources/abovethememe.mixins.json"))
    mix.pop("refmap",None)
    mix["plugin"]=FAB+"OptionalTargets"
    for side in ["mixins","client"]:
        mix[side]=[s for s in mix[side] if s.rsplit(".",1)[-1] not in FOREIGN]
    for original, targets in recipe_targets.items():
        index = mix["mixins"].index(original)
        mix["mixins"][index:index+1] = [t + "Mixin" for t in targets]
    write(RES/"abovethememe.mixins.json",json.dumps(mix,indent=2)+"\n")
    extra=json.loads(read(ROOT/"mixins.json"))
    if os.environ.get("FABRIC_ABOVE_FEATURES")=="1":
        extra["mixins"].append("PhotoWorldsMixin")
    for base in (ROOT/"shared/java",MC/"src/main/java"):
        folder=base/PACKAGE/"fabric/mixin"
        for java in sorted(folder.rglob("*Mixin.java")):
            key=java.relative_to(folder).with_suffix("").as_posix().replace("/",".")
            extra["client" if key.startswith("client.") else "mixins"].append(key)
    write(RES/"abovethememe.fabric.mixins.json",json.dumps(extra,indent=2)+"\n")
    for client,types in INDEX.items():
        suffix="client" if client else "common"
        write(RES/("abovethememe."+suffix+".listeners"),"\n".join(sorted(types))+"\n")
    for directory in [JAVA,RES]:
        for p in directory.rglob("*"):
            if p.is_file() and p not in GENERATED:
                p.unlink()
    print("Fabric", VERSION, len(GENERATED)-4, "gameplay sources,",len(INDEX[False]),
          "common and",len(INDEX[True]),"client handler groups")

if __name__=="__main__":
    prepare()
