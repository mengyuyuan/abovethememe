"""Entity, inventory, interaction and registry changes following the equipment refactor."""
import re


def translate(name,s,calls):
    if name == 'RecipeProjection':
        s = s.replace('rows.getCompound(r).getString("keyId")', 'rows.getCompoundOrEmpty(r).getStringOr("keyId", "")')
    if name == 'MaterialRecipe':
        # 26.3 dropped the old grid-wide getRecipesFor lookup.
        s = s[:s.index('    /** Mods also query all matches')] + s[s.index('    private CraftingInput project('):]
        s = s.replace('manager.getAllRecipesFor(RecipeType.CRAFTING)', 'manager.recipes.byType(RecipeType.CRAFTING)')
        s=s.replace(', net.minecraft.core.HolderLookup.Provider access)', ')').replace('project(grid), access)', 'project(grid))')
        s=s.replace('getGroup()', 'group()').replace('RecipeSerializer<?> getSerializer()', 'RecipeSerializer<? extends CraftingRecipe> getSerializer()')
        s=s[:s.index('    @Override public boolean canCraftInDimensions')] + '    @Override public PlacementInfo placementInfo() { return source.placementInfo(); }\n}\n'
    if name == 'KindnessLootDispenser':
        s = s.replace('key == null ? null : key.identifier();', 'key == null ? null : key.map(net.minecraft.resources.ResourceKey::identifier).orElse(null);')
    if name in ("PhotoVillagerMixin","MobDisplay","PhotoMob","ImpostorRoute"):
        s = re.sub(r'^(package .+;)',r'\1\nimport net.minecraft.world.entity.npc.villager.*;',s,flags=re.M)
    if name in ("InnerVoice","PhotoCues","ImpostorManager"):
        s = re.sub(r'^(package .+;)',r'\1\nimport net.minecraft.world.entity.animal.sheep.Sheep;\nimport net.minecraft.world.entity.animal.cow.Cow;',s,flags=re.M)
    s = s.replace('net.minecraft.Util.', 'net.minecraft.util.Util.')
    s = s.replace('.getDefaultLootTable().identifier()', '.getDefaultLootTable().map(net.minecraft.resources.ResourceKey::identifier).orElse(net.minecraft.resources.Identifier.withDefaultNamespace("empty"))')
    s = s.replace('.getHolder(ResourceKey.create(Registries.DAMAGE_TYPE,','.get(ResourceKey.create(Registries.DAMAGE_TYPE,')
    if name == 'StoryDirectorScheduler':
        s = s.replace('reg.getTag(StructureTags.', 'reg.get(StructureTags.').replace('reg.getHolder(BuiltinStructures.', 'reg.get(BuiltinStructures.')
    if name in ('AvatarSource','AvatarPack','ToolDeclarations'):
        s = s.replace('.asString().orElse("")','.getAsString()')
    if name in ('EntityMixin','ServerPlayerMixin','GateLedger'):
        s = s.replace('transition.pos()', 'transition.position()').replace('result.pos()', 'result.position()')
    if name in ('AuthorCalligraphyManager','BrushImprint'):
        s = re.sub(r'actor\.swing\(([\w.]+), true\)',r'actor.swing(\1, actor.getItemInHand(\1).getInteractAnimation(), true)',s)
    s = re.sub(r'ItemCallbacks\.swing\((\w+), net.minecraft.world.item.component.SwingAnimation.DEFAULT, true\)',r'ItemCallbacks.swing(\1)',s)
    if name=='FrameHistory':
        s=s.replace("e.swingingArm==","e.getCurrentSwing()!=null && e.getCurrentSwing().hand()==")
    if name=='Viewer':
        s=re.sub(r' *actor\.swingingArm=row\.[^;]+;\n','',s)
    if name in ('EggFrame','DayunHunt','FrameHistory'):
        s = s.replace('.swinging;', '.isSwinging();').replace('.swinging &&','.isSwinging() &&').replace('.swinging)', '.isSwinging())').replace('e.attackAnim)', 'e.getSwingAnimation(1f))')
    if name in ('ImpostorEntity','ImpostorManager'):
        s = s.replace('.getChunkSource().broadcast(', '.getChunkSource().sendToTrackingPlayers(')
    if name in ('ItemPowerActivation','PlayerMeleeSkill'):
        s = s.replace(' moveTo(', ' snapTo(')
    if name in ('HorseFeedingMixin','MountProfile'):
        s = re.sub(r'horse\.isBodyArmorItem\((host|horse\.getBodyArmorItem\(\))\)',r'horse.isEquippableInSlot(\1,net.minecraft.world.entity.EquipmentSlot.BODY)',s)
    if name in ('ActionCustody','EggBond','NativeMealUse','MadubiaoManager','KindnessLootDispenser'):
        s = re.sub(r'(\b\w+)\.spawnAtLocation\(',r'\1.spawnAtLocation((net.minecraft.server.level.ServerLevel)\1.level(), ',s)
    if name in ('ConceptKnifeDispatcher','ModMechanicSeverHandler','UseImpact'):
        s = re.sub(r'\b(target|who)\.isInvulnerableTo\(source\)',r'(\1.level() instanceof net.minecraft.server.level.ServerLevel hitWorld && \1.isInvulnerableTo(hitWorld,source))',s)
    if name in ('PlayerUniversalTraitHandler','EntityBlockMiningHandler'):
        s = s.replace('sl.getRecipeManager()', 'sl.recipeAccess()')
    if name == 'AuthorRollbackManager':
        s = s.replace('Clearable.tryClear(existingBe);','if (existingBe instanceof Clearable clearable) clearable.clearContent();')
    return s
