"""Materialize selected existing gameplay checks against the Fabric port."""
import re

SUITES = {
    "KnifeDeathMeal", "KnifePortableUi", "DayunPursuit", "BrushWater", "BrushRebirth",
    "ImpostorBlade", "KnifeTraitParts", "FoldBridge", "KnifeFoodConsumption", "EggBond", "AimuTattoo",
    "PlayerTraitRespawn"
}

def collect(root, source, modern):
    paths=source/"compatTest/java"
    tests={p.stem[:-8]:p for p in paths.rglob("*GameTest.java")}
    for name in sorted(SUITES):
        java=tests[name]
        s=prepare(java.read_text(encoding="utf-8-sig"),modern)
        if name=="PlayerTraitRespawn":
            # FakePlayer.get caches by profile. A real respawn must use a distinct
            # ServerPlayer, even when the UUID is unchanged.
            info=",net.minecraft.server.level.ClientInformation.createDefault()" if modern else ""
            s=s.replace("var player = FakePlayer.get(h.getLevel(), profile);",
                        "var player = new ServerPlayer(h.getLevel().getServer(),h.getLevel(),profile"+info+");\n"
                        "        player.connection=FakePlayer.get(h.getLevel(),profile).connection;")
        if name=="KnifeDeathMeal":
            # The original assertion observes the bucket, bowl and untouched totem
            # in hand after die. Fabric's player would dump them on the ground.
            s=s.replace("        @Override public void die(DamageSource source) {",
                        "        @Override protected void dropEquipment() {}\n        @Override public void die(DamageSource source) {")
        if name=="KnifePortableUi" and not modern:
            # The Fabric-provided fake is unable to open any menu.
            s=s.replace("var p = FakePlayer.get(h.getLevel(),", "var p = new ServerPlayer(h.getLevel().getServer(),h.getLevel(),")
            s=s.replace("        p.setGameMode(", "        p.connection = FakePlayer.get(h.getLevel(),p.getGameProfile()).connection;\n        p.setGameMode(")
        yield java.relative_to(paths).as_posix(),s
    prefix="com/abovethememe/gametest/"
    # GameTestServer places batches at random offsets. A template can straddle
    # four chunks. Ticket each corner while waiting for its first entity tick.
    arena=(root/"compatTest/java"/prefix/"CarrierArena.java").read_text(encoding="utf-8-sig")
    ticket="""                helper.getLevel().getChunkSource().addRegionTicket(
                        net.minecraft.server.level.TicketType.POST_TELEPORT,new net.minecraft.world.level.ChunkPos(pos),2,pos.hashCode());
"""
    yield prefix+"CarrierArena.java",arena.replace("                if (helper.getTick()",ticket+"                if (helper.getTick()")
    respawn="com/abovethememe/core/conceptknife/PlayerTraitRespawnGameTestCases.java"
    yield respawn,(root/"compatTest/shared"/respawn).read_text(encoding="utf-8-sig")
    # These two helpers send the same real sever packet as the original tests.
    s=tests["KnifeRule"].read_text(encoding="utf-8-sig")
    methods=re.findall(r"\n    static (?:ServerPlayer actor|ItemStack take)\(GameTestHelper.*?\n    \}",s,re.S)
    assert len(methods)==2
    s=s[:s.index("public final class KnifeRuleGameTest")]+ "public final class KnifeRuleGameTest {"+"".join(methods)+"\n}\n"
    yield prefix+"KnifeRuleGameTest.java",prepare(s,modern)
    if modern:
        s=(paths/prefix/"PortFixtures.java").read_text(encoding="utf-8-sig")
        yield prefix+"PortFixtures.java",prepare(s[:s.index("    static java.util.Optional")]+"}\n",modern)
    key="com/abovethememe/photo/LivingPhotoGameTest.java"
    photo=(root/"photoTest/java"/key).read_text(encoding="utf-8-sig")
    # This scenario takes a photo, follows the pig out of view, resumes a saved
    # take, exports, imports and seeks in a map with no extra mods installed.
    start=photo.rindex("    @GameTest(",0,photo.index("public static void followPigBeyondLens("))
    end=photo.index("    @GameTest(",start+10)
    case=photo[:photo.index("    private static Photo inkFilm")]+photo[start:end]+"}\n"
    case=case.replace('template="arena"','template="arena",batch="fabric_photo"')
    case=case.replace("net.minecraftforge.common.util.FakePlayer","net.fabricmc.fabric.api.entity.FakePlayer")
    yield key,prepare(case,modern)

def prepare(s,modern):
    s=re.sub(r"^import .*gametest\.(?:PrefixGameTestTemplate|GameTestHolder|\*);\n|^@(?:GameTestHolder|PrefixGameTestTemplate).*\n","",s,flags=re.M)
    s=re.sub(r'template\s*=\s*"arena"',r'template="abovethememe:arena"',s)
    s=re.sub(r'import net\.(?:neoforged|minecraftforge)\..*\.FakePlayerFactory;', 'import net.fabricmc.fabric.api.entity.FakePlayer;',s)
    s=s.replace('new FakePlayer(', 'FakePlayer.get(').replace('FakePlayerFactory.get(', 'FakePlayer.get(')
    s=s.replace('NeoForge.EVENT_BUS.post(', 'NeoForge.EVENT_BUS.fire(')
    s=s.replace('@Override public io.netty.channel.Channel channel()', 'public io.netty.channel.Channel channel()')
    s=s.replace('.serializeNBT()', '.save(new net.minecraft.nbt.CompoundTag())')
    s=re.sub(r'new net.neoforged.[\w.]+\.DamageContainer\((.+?)\)\)\);',r'\1));',s)
    return s
