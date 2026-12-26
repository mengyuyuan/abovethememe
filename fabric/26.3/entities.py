"""Entity types, movement, tickets and vanilla data-driven sound variants."""
import re
MODERN = 'com.abovethememe.fabric.ModernTypes.'
GAME = 'com.abovethememe.fabric.Gameplay.'
def mobs(m):
    owner=m[1]
    key=m[2]
    if key in ('CODEC','STREAM_CODEC','NO_UPDATE_INTERVAL','B','TYPE','M'):return m[0]
    if key in ('BOAT','CHEST_BOAT'): key='OAK_'+key
    return (owner if owner.startswith("net.") else (
        'net.minecraft.world.entity.EntityType' if owner=='EntityType' else
        'net.minecraft.world.level.block.entity.BlockEntityType'))+'s.'+key


def animal(m):
    animal=m[1].lower()
    family = 'feline' if animal=='cat' else animal
    sound=m[2].lower()
    return ('SoundEvents.'+m[1]+'_SOUNDS.get(net.minecraft.world.entity.animal.'+
            family+'.'+animal.title()+'SoundVariants.SoundSet.CLASSIC).'+
            ('' if animal=='cow' else 'adultSounds().')+sound+'Sound().value()')


def translate(name,s,calls):
    # Persisted concept papers, photographs and cross-loader exchanges all use Name/Properties.
    s = re.sub(r'\b(?:net\.minecraft\.nbt\.)?NbtUtils\.(readBlockState|writeBlockState)\(',GAME+r'\1(',s)
    # Riding now requires a serializable type. Keep the actual vehicle transient for chunk and player saves.
    if name == 'ModEntities':
        s = re.sub(r'(\b(?:SPINE_CARRIAGE|SPINE_PROJECTION|WIRE_PULSE)\s*=[^;]*?)\.noSave\(\)', r'\1',s)
    if name in ('DragonCarriage','WirePulseEntity','SpineProjection'):
        s = s[:s.rfind('}')] + """
    @Override public boolean shouldBeSaved() { return false; }
    @Override public boolean saveAsPassenger(net.minecraft.world.level.storage.ValueOutput output) { return false; }
}
"""
    if name == 'AboveTheMemeMod':
        s = s.replace('ModBlocks.register(bus);', 'ModernTypes.register();\n        ModBlocks.register(bus);')
    if name in ('SpineProjection','DayunFlatEntity'):
        s = s.replace('EntityDataAccessor<Vector3f>', 'EntityDataAccessor<org.joml.Vector3fc>')
    s = s.replace('EntityDataSerializers.COMPOUND_TAG', MODERN+'SLICE').replace('EntityDataSerializers.OPTIONAL_UUID',MODERN+'TARGET')
    if 'TicketType' in s:
        if name in ('CarrierArena','InchDriveTest'):
            # Keep the test structure active across chunk boundaries.
            s = s.replace("TicketType.PORTAL",MODERN+"LENS")
        s = re.sub(r'((?:net\.minecraft\.server\.level\.)?TicketType)<(?:UUID|ChunkPos)>\s+(\w+)\s*=\s*(?:net\.minecraft\.server\.level\.)?TicketType.create\([^;]+;',
                   r'\1 \2 = '+MODERN+r'\2;',s)
        s = s.replace("TicketType.POST_TELEPORT",MODERN+"ARRIVAL")
        s = calls(s,re.compile(r'\.(add|remove)RegionTicket\('),lambda m,a:'.'+m[1]+'TicketWithRadius('+', '.join(a[:3])+')')
    if "EntityType." in s:
        s = re.sub(r'\b((?:net\.minecraft\.world\.entity\.)?EntityType|(?:net\.minecraft\.world\.level\.block\.entity\.)?BlockEntityType)\.([A-Z][A-Z0-9_]+)\b',mobs,s)
    if "SoundEvents." in s:
        s = re.sub(r'\bSoundEvents\.(COW|PIG|CHICKEN|CAT|WOLF)_(AMBIENT|HURT|GROWL|HISS)\b',animal,s)
        s = re.sub(r'\bSoundEvents\.(GENERIC_EAT|HORSE_SADDLE)(?!\.)\b',r'SoundEvents.\1.value()',s)
        s = s.replace('SoundEvents.WOLF_HOWL', 'net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.withDefaultNamespace("entity.wolf.howl"))')
    if "DustParticleOptions" in s:
        s = calls(s,re.compile(r'new (?:net\.minecraft\.core\.particles\.)?DustParticleOptions\('),
                  lambda m,a:m[0]+GAME+'rgb('+a[0]+'), '+a[1]+')' if len(a)==2 else None)
    s = re.sub(r'(Items|Blocks)\.([A-Z_]+)_(WOOL|TERRACOTTA)\b',r'\1.\3.pick(net.minecraft.world.item.DyeColor.\2)',s)
    s = s.replace('PushReaction.PUSH_ONLY','PushReaction.PUSH').replace('PushReaction.DESTROY','PushReaction.POPPED').replace('PushReaction.BLOCK','PushReaction.IMMOVEABLE')
    s = s.replace('noCollission()', 'noCollision()')
    s = s.replace('canInteractWithBlock(', 'isWithinBlockInteractionRange(').replace('canInteractWithEntity(', 'isWithinEntityInteractionRange(')
    s = s.replace('.hasPermissions(4)', '.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_OWNER)')
    s = s.replace('Port.enchantments().get(', 'Port.enchantments().getValue(')
    s = s.replace('.getLootTable().identifier()', '.getLootTable().map(net.minecraft.resources.ResourceKey::identifier).orElse(net.minecraft.resources.Identifier.withDefaultNamespace("empty"))')
    s = s.replace("line.identifier()", "line.location()").replace("entry.identifier()", "entry.location()")
    s = s.replace("mapVillagerProfessionToVariant(@Nullable VillagerProfession prof)", "mapVillagerProfessionToVariant(@Nullable net.minecraft.resources.ResourceKey<VillagerProfession> prof)")
    s = s.replace('.applyInstantenousEffect(', '.applyInstantaneousEffect(')
    s = s.replace('.absMoveTo(', '.snapTo(')
    s = s.replace('import net.minecraft.world.entity.FlyingMob;', '')
    s = re.sub(r'\b(\w+) instanceof (?:FlyingMob|net\.minecraft\.world\.entity\.animal\.FlyingAnimal)\b', GAME+r'flies(\1)',s)
    s = re.sub(r'\b(\w+)\.get(Hand|Armor)Slots\(\)',lambda m:GAME+m[2].lower()+'('+m[1]+')',s)
    if name not in ('BorrowedItemCallbacks','ItemCallbacks') and '.hurt(' in s:
        s = re.sub(r'(?<!super)\.hurt\((?!\s*\))','.hurtOrSimulate(',s)
    if name in ('ConceptKnifeDispatcher','NativeMealUse','PlacementPower','RightClickBinding','UseGrants','PlacementCommitMixin'):
        s = re.sub(r'(?<!event)\.getResult\(\)', '',s)
    s = re.sub(r'\b(?:net\.minecraft\.nbt\.)?NbtUtils.createUUID\(', GAME+'uuidTag(',s)
    s = re.sub(r'\b(?:net\.minecraft\.nbt\.)?NbtUtils.loadUUID\(', GAME+'uuid(',s)
    s = re.sub(r'\b(nt|n|num)\.getAsFloat\(\)',r'\1.floatValue()',s)
    s = s.replace("BlockPos.withinManhattan(", "BlockPos.withinClippedManhattan(")
    s = s.replace("net.minecraft.world.item.alchemy.PotionContents.getColor(actor.getActiveEffects())","net.minecraft.world.item.alchemy.PotionContents.getColorOptional(actor.getActiveEffects()).orElse(0)")
    s = re.sub(r'\.isSingleplayerOwner\((\w+\.getGameProfile\(\))\)',r'.isSingleplayerOwner(new net.minecraft.server.players.NameAndId(\1))',s)
    if name in ('OtherImpactMixin','SpineCombat','PropHistory'):
        s = re.sub(r'^(package .*?;)',r'''\1
import net.minecraft.world.entity.projectile.arrow.*;
import net.minecraft.world.entity.projectile.throwableitemprojectile.*;
import net.minecraft.world.entity.projectile.hurtingprojectile.*;''',s,flags=re.M)
    return s
