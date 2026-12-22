"""Common mechanics of 26.3. Client and Mixin translations live separately."""
import re

FAB = "com.abovethememe.fabric."
GAME = FAB+"Gameplay."
STORAGE = FAB+"GameStorage"
FACTORY = re.compile(r'new net\.minecraft\.world\.level\.saveddata\.SavedData\.Factory<>\('
                     r'\s*(\w+)::new,\s*\(tag,\s*provider\)\s*->\s*(?:\w+\.)?load\(tag\),\s*null\),\s*([\w"]+)')
effects = {"MOVEMENT_SLOWDOWN":"SLOWNESS","MOVEMENT_SPEED":"SPEED","DAMAGE_BOOST":"STRENGTH",
           "DAMAGE_RESISTANCE":"RESISTANCE","DIG_SPEED":"HASTE","DIG_SLOWDOWN":"MINING_FATIGUE",
           "CONFUSION":"NAUSEA","JUMP":"JUMP_BOOST","HEAL":"INSTANT_HEALTH","HARM":"INSTANT_DAMAGE"}
rules = {"FALL_DAMAGE":"FALL_DAMAGE","FIRE_DAMAGE":"FIRE_DAMAGE","DROWNING_DAMAGE":"DROWNING_DAMAGE",
         "FREEZE_DAMAGE":"FREEZE_DAMAGE","KEEPINVENTORY":"KEEP_INVENTORY","DOMOBSPAWNING":"SPAWN_MOBS",
         "DOFIRETICK":"FIRE_SPREAD_RADIUS_AROUND_PLAYER","RANDOMTICKING":"RANDOM_TICK_SPEED",
         "DO_DAYLIGHT_CYCLE":"ADVANCE_TIME","DOMOBLOOT":"MOB_DROPS","MOBGRIEFING":"MOB_GRIEFING",
         "WEATHER_CYCLE":"ADVANCE_WEATHER","NATURAL_REGENERATION":"NATURAL_HEALTH_REGENERATION"}
rules.update(WATER_SOURCE_CONVERSION="WATER_SOURCE_CONVERSION",LAVA_SOURCE_CONVERSION="LAVA_SOURCE_CONVERSION",
             DAYLIGHT="ADVANCE_TIME",DOINSOMNIA="SPAWN_PHANTOMS",DO_WARDEN_SPAWNING="SPAWN_WARDENS",DOBLOCKDROPS="BLOCK_DROPS")
def replace_enum(s,owner,entries):
    return re.sub(r'\b'+owner+r'\.(\w+)\b',
                  lambda m: owner+'.'+entries.get(m[1],m[1]),s)


def storage(name,s):
    if 'extends SavedData' in s or 'SavedData.Factory' in s:
        s = re.sub(r'extends (?:net\.minecraft\.world\.level\.saveddata\.)?SavedData\b', 'extends '+STORAGE, s)
        s = re.sub(r'(public CompoundTag save\(CompoundTag \w+),\s*net\.minecraft\.core\.HolderLookup\.Provider registries\)',r'\1)',s)
        s = FACTORY.sub(STORAGE+r'.dataType(\2, \1::new, \1::load)',s)
        if name == "BlockMechanicManager":
            s = re.sub(r'new net\.minecraft\.world\.level\.saveddata\.SavedData\.Factory<>\(\(\) -> new BlockSeverSavedData\(dim\),\s*'
                       r'\(tag,registries\) -> BlockSeverSavedData\.load\(dim,tag\), null\),\s*DATA_NAME',
                       STORAGE+'.dataType(DATA_NAME, () -> new BlockSeverSavedData(dim), tag -> BlockSeverSavedData.load(dim, tag))', s)
    return s


def interaction(name,s,calls):
    if 'InteractionResultHolder' in s:
        s = calls(s, re.compile(r'new InteractionResultHolder<>\('), lambda m,a: a[0])
        # All uses return the same mutable stack. Vanilla now returns only the
        # action result, carrying a replacement stack only if one was produced.
        s = calls(s,re.compile(r'InteractionResultHolder\.(pass|fail|success|consume|sidedSuccess)\s*\('),
                  lambda m,a:'InteractionResult.'+('SUCCESS' if m[1]=='sidedSuccess' else m[1].upper()))
        s = re.sub(r'InteractionResultHolder(?:<ItemStack>)?', 'InteractionResult',s)
        if name in ('ConceptItemGrafting','ItemAbilitySourceMixin','PlayerUniversalTraitHandler',
                    'AbyssalSoilItem','ItemStackMixin'):
            s = re.sub(r'\b(useRes|res|result)\.getResult\(\)',r'\1',s)
            for var,old in (('res','pe.proxy'),('useRes','proxy'),('result','stack')):
                s = s.replace(var+'.getObject()',GAME+'held('+var+', '+old+')')
    if "sidedSuccess" in s:
        s = calls(s,re.compile(r'InteractionResult\.sidedSuccess\('),lambda m,a:'InteractionResult.SUCCESS')
    return s


def common_call(m,a):
    method=m[1]
    if method=="displayClientMessage" and len(a)==2:
        if a[1] in ("true","false"):
            return (".sendOverlayMessage(" if a[1]=="true" else ".sendSystemMessage(")+a[0]+")"
    if method=="setLastHurtByPlayer" and len(a)==1:
        return ".setLastHurtByPlayer("+a[0]+", 100)"
    if method=="drop" and len(a)==2 and a[1] in ("false","true"):
        return f".drop({a[0]}, {a[1]}, net.minecraft.util.Prediction.SERVER_ONLY)"
    if method=="teleportTo" and len(a)==6:
        return ".teleportTo("+", ".join(a[:4]+["java.util.Set.of()"]+a[4:]+["true"])+")"
    if method=="swing" and len(a)==1:
        return ".swing("+a[0]+", net.minecraft.world.item.component.SwingAnimation.DEFAULT, true)"
    if method in ("isOnCooldown","addCooldown") and a:
        return "."+method+"("+", ".join([GAME+"stack("+a[0]+")"]+a[1:])+")"


CALLS = re.compile(r'\.(displayClientMessage|setLastHurtByPlayer|drop|teleportTo|swing|isOnCooldown|addCooldown)\(')
def translate(name,s,calls):
    if name=='BrushArrowMixin':
        s=s.replace('@Shadow protected boolean inGround;', '@Shadow protected abstract boolean isInGround();')
        s=s.replace('return inGround;', 'return isInGround();')
    if name=='InkVillage':
        s=s.replace('BuiltInRegistries.VILLAGER_PROFESSION.getKey(v.getVillagerData().getProfession())',
                    'v.getVillagerData().profession().unwrapKey().map(k->k.identifier().toString()).orElse("")')
        s=s.replace('v.getVillagerData().getLevel()','v.getVillagerData().level()')
        s=s.replace('offer.getResult().getDescriptionId()', 'offer.getResult().getItem().getDescriptionId()')
    if name=='BrushBlastMixin':
        s=s.replace('finalizeExplosion','interactWithBlocks').replace('boolean particles','java.util.List<BlockPos> particles')
    if name in ('BlastSourceAccess','BrushBlastMixin'):
        s=s.replace('import net.minecraft.world.level.Explosion;', 'import net.minecraft.world.level.ServerExplosion;')
        s=s.replace('@Mixin(Explosion.class)', '@Mixin(ServerExplosion.class)')
    if name=='BrushWoundMixin':
        s=s.replace('above$measureWound(DamageSource','above$measureWound(ServerLevel level,DamageSource')
        s=s.replace('next.call(source,amount)', 'next.call(level,source,amount)')
    if "IntArrayList" in s:
        s = re.sub(r'\b(points|out|ticks)\.getIntOr\(((?:\w+\.size\(\)|[\wi])(?:[+-]\d+)?), 0\)',r'\1.getInt(\2)',s)
    s = re.sub(r'\b(\w+)\.getMaxBuildHeight\(\)', r'(\1.getMaxY() + 1)',s)
    s = re.sub(r'\.create\((sl|level|mc\.level|holder\.level\(\))\)',r'.create(\1, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED)',s)
    s = calls(s, re.compile(r'(?<!nav)(?<!Navigation\(\))(?<!navigation)\.moveTo\('),
              lambda m,a: '.snapTo('+', '.join(a)+')' if len(a) in (1,3,5) else None)
    s=s.replace("EggBond.visibleMouths(e.getServer()","EggBond.visibleMouths(e.level().getServer()")
    s = storage(name,s)
    s = interaction(name,s,calls)
    s = calls(s,CALLS,common_call)
    for old,new in [
        ('.hurtMarked','.syncVelocity'),('.hasImpulse','.syncPosition'),
        ('.setInvulnerable(','.setPermanentlyInvulnerable('),
        ('.getMinBuildHeight()', '.getMinY()'),('.getMaxBuildHeight()', '.getMaxY() + 1'),
        ('.getInventory().items','.getInventory().getNonEquipmentItems()'),
        ('.getInventory().getSelected()', '.getInventory().getSelectedItem()'),
        ('.getGameProfile().getName()', '.getGameProfile().name()'),
        ('.getGameProfile().getId()', '.getGameProfile().id()'),
        ('.readResourceLocation()', '.readIdentifier()'),('.writeResourceLocation(','.writeIdentifier('),
        ('.registryOrThrow(','.lookupOrThrow('),('.getHolderOrThrow(','.getOrThrow('),
        ('.getAsString()', '.asString().orElse("")'),
        ('.isInstantenous()', '.isInstantaneous()'),
        ('.isInWaterRainOrBubble()', '.isInWaterOrRain()'),('.isInWaterOrBubble()', '.isInWater()'),
        ('.changeDimension(','.teleport('),
        ('.getDayTime()', '.getOverworldClockTime()'),
        ('.isDay()', '.isBrightOutside()'),('.isNight()', '.isDarkOutside()'),
        ('.setWeatherParameters(','.getServer().setWeatherParameters('),
        ('ChunkPos.asLong(', 'ChunkPos.pack('),('ChunkPos::toLong','ChunkPos::pack'),('.toLong()', '.pack()'),
        ('getServer().getServer().setWeatherParameters(', 'getServer().setWeatherParameters('),
        ('.getType().is(','.getType().builtInRegistryHolder().is('),
        ('.isPvpAllowed()', '.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.PVP)'),
    ]:
        s=s.replace(old,new)
    s = re.sub(r'\b(\w+)\.setDayTime\(',GAME+r'setTime(\1, ',s)
    # The old living hit cooldown was split from Entity's general invulnerability timer.
    s = s.replace('.invulnerableTime','.damageCooldownTime')
    s = re.sub(r'\.getInventory\(\)\.selected\s*=(?!=)\s*([^;]+);',r'.getInventory().setSelectedSlot(\1);',s)
    s = re.sub(r'\.getInventory\(\)\.selected\b','.getInventory().getSelectedSlot()',s)
    s = re.sub(r'\b(sp|p|actor|player|deadPlayer|frame|newSp|recipient|target|host)\.getServer\(\)',r'\1.level().getServer()',s)
    s = re.sub(r'\b(g\.above\$pet\(\)|\w+)\.getOwnerUUID\(\)',GAME+r'owner(\1)',s)
    s = re.sub(r'\b(n|num)\.getAsDouble\(\)',r'\1.doubleValue()',s)
    if name == 'InkData':
        s = s.replace('.getAsNumber()', '.box()')
    s = re.sub(r'\b(ticks|back|shape\.damage|frozenF|curField)\.get(Int|Float|Boolean)Or\((\w+), (?:0f?|false)\)',r'\1.get\2(\3)',s)
    s = re.sub(r'\b(mc|Minecraft\.getInstance\(\)|minecraft)\.screen\b',r'\1.gui.screen()',s)
    s = re.sub(r'\b(mc|Minecraft\.getInstance\(\)|minecraft)\.setScreen\(',r'\1.gui.setScreen(',s)
    if 'MobEffects.' in s:
        s = replace_enum(s,'MobEffects',effects)
    if 'GameRules.' in s:
        s = replace_enum(s,'GameRules',{'RULE_'+k:v for k,v in rules.items()})
        s = re.sub(r'\.get(?:Boolean|Int)(?:Or)?\((GameRules\.\w+)(?:, (?:0|false))?\)',r'.get(\1)',s)
        s = re.sub(r'(\b(?:[\w.()]*?getGameRules\(\)|gr)\.get\(GameRules\.FIRE_SPREAD_RADIUS_AROUND_PLAYER\))',r'(\1 != 0)',s)
    return s
