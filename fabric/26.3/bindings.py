"""Fabric API, registration and vanilla registry changes."""
import re

FAB = "com.abovethememe.fabric."
KEYS = FAB+"Registration."
ITEMS = {"CameraItem","FilmItem","Finger","PhotoPaper","XiaoshiChip","ModItems"}
def translate(name,s):
    if name == "EntryRef":
        s = s.replace('value=factory.get();','value=Registration.create(id,factory);')
    if name.endswith("Item") or name in ITEMS:
        s = re.sub(r'new (?:Item\.)?Properties\(\)',KEYS+"item()",s)
    if name.endswith("Block"):
        s = re.sub(r'(?:BlockBehaviour\.)?Properties\.of\(\)',KEYS+"block()",s)
    if name == "ModItems":
        s = s.replace("ModEntities.IMPOSTOR.get(), 0x14141A, 0xE6E6F2, "+KEYS+"item()",
                      KEYS+"item().spawnEgg(ModEntities.IMPOSTOR.get())")
        s = s.replace('ModBlocks.station(type), '+KEYS+'item()', 'ModBlocks.station(type), '+KEYS+'item().useBlockDescriptionPrefix()')
    if name == "ModEntities":
        s = re.sub(r'net\.fabricmc\.fabric\.api\.object\.builder\.v1\.entity\.FabricEntityTypeBuilder\.<(\w+)>create\((MobCategory\.\w+), (\w+)::new\)',
                   r'EntityType.Builder.<\1>of(\3::new, \2)',s)
        s = re.sub(r'\.dimensions\(net\.minecraft\.world\.entity\.EntityDimensions\.scalable\(([^)]+)\)\)',r'.sized(\1)',s)
        s = s.replace('.trackRangeChunks(','.clientTrackingRange(').replace('.trackedUpdateRate(','.updateInterval(')
        s = s.replace('.disableSaving()', '.noSave()').replace('.disableSummon()', '.noSummon()')
        s = s.replace('.build()', '.build('+KEYS+'entity())')
    if name == "ModBlocks":
        s = s.replace("net.minecraft.world.level.levelgen.feature.Feature<?>",
                      "com.mojang.serialization.MapCodec<? extends net.minecraft.world.level.levelgen.feature.Feature>")
        s = s.replace("Registries.FEATURE,", "Registries.FEATURE_TYPE,").replace('com.abovethememe.yulong.YulongCity::new','() -> com.abovethememe.yulong.YulongCity.CODEC')
    if name == "YulongCity":
        s = re.sub(r'import .*?(?:NoneFeatureConfiguration|FeaturePlaceContext);', '', s)
        s = s.replace("extends Feature<NoneFeatureConfiguration>", "implements Feature")
        s = s.replace("public YulongCity() { super(NoneFeatureConfiguration.CODEC); }",'''public static final com.mojang.serialization.MapCodec<YulongCity> CODEC =
            com.mojang.serialization.MapCodec.unit(YulongCity::new);
    @Override public com.mojang.serialization.MapCodec<YulongCity> codec() { return CODEC; }''')
        s = s.replace("FeaturePlaceContext<NoneFeatureConfiguration> context","net.minecraft.world.level.WorldGenLevel level, net.minecraft.world.level.chunk.ChunkGenerator generator, net.minecraft.util.RandomSource random, BlockPos origin")
        s = s.replace('var level=context.level();','').replace('var origin=context.origin();','')
    if name == "ModBlockEntities":
        s = s.replace('BlockEntityType.Builder.of(', 'net.fabricmc.fabric.api.object.builder.v1.block.entity.FabricBlockEntityTypeBuilder.create(').replace('.build(null)', '.build()')
    if name == "ModCreativeTabs":
        s = s.replace('net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup','net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab')
    if name == "ModRecipes":
        s = s.replace('import net.minecraft.world.item.crafting.SimpleCraftingRecipeSerializer;',"""import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.network.codec.StreamCodec;
import com.mojang.serialization.MapCodec;""")
        s = s.replace('new SimpleCraftingRecipeSerializer<>(', 'special(')
        s = s.replace('private ModRecipes()', '''private static <T extends CustomRecipe> RecipeSerializer<T> special(java.util.function.Function<CraftingBookCategory,T> factory) {
        T recipe=factory.apply(CraftingBookCategory.MISC);
        return new RecipeSerializer<>(MapCodec.unit(recipe), StreamCodec.unit(recipe));
    }

    private ModRecipes()''')
    if 'extends CustomRecipe' in s:
        s = s.replace('super(category);','super();').replace("CraftingInput inv, net.minecraft.core.HolderLookup.Provider access","CraftingInput inv")
        s = s.replace('RecipeSerializer<?> getSerializer()', 'RecipeSerializer<? extends CustomRecipe> getSerializer()')
        s = re.sub(r'@Override\s+(public boolean canCraftInDimensions)',r'\1',s)
    if name == "Channel":
        s = s.replace('playC2S()', 'serverboundPlay()').replace('playS2C()', 'clientboundPlay()')
    if name == "CommonInit":
        s = s.replace("ServerWorldEvents.","ServerLevelEvents.").replace("_WORLD_TICK","_LEVEL_TICK")
        s = s.replace("CHUNK_LOAD.register((level,chunk)", "CHUNK_LOAD.register((level,chunk,generated)")
        s = s.replace("AFTER_PLAYER_CHANGE_WORLD","AFTER_PLAYER_CHANGE_LEVEL")
    if name == "Reload":
        s = s[:s.index('@Override public CompletableFuture<Void> reload(')] + '''@Override public CompletableFuture<Void> reload(SharedState state, Executor worker, PreparationBarrier barrier, Executor game) {
        return target.reload(state, worker, barrier, game);
    }
}
'''
    if name == "ItemAttributeModifierEvent":
        s = s.replace('List.copyOf(updated),original.showInTooltip()', 'List.copyOf(updated)')
    if name == "Vanilla":
        s = s.replace("new Vec3(e.x,e.y,e.z)", "e.center()")
    if name == 'AnvilMixin':
        s = s.replace("Inventory inventory,ContainerLevelAccess access)", "Inventory inventory,ContainerLevelAccess access,net.minecraft.world.inventory.ItemCombinerMenuSlotDefinition slots)").replace("super(type,id,inventory,access);","super(type,id,inventory,access,slots);")
    if name == "Events":
        s = s.replace('import net.minecraft.world.entity.projectile.*;', 'import net.minecraft.world.entity.projectile.*;\nimport net.minecraft.world.entity.projectile.throwableitemprojectile.ThrownEnderpearl;')
        s = s.replace('private final List<Entity> targets;', 'private final List<BlockPos> blocks;\n            private final List<Entity> targets;')
        s = s.replace('Explosion blast,List<Entity> targets) { super(l,blast);this.targets=targets;', 'Explosion blast,List<Entity> targets,List<BlockPos> blocks) { super(l,blast);this.targets=targets;this.blocks=blocks;')
        s = s.replace('getExplosion().getToBlow()', 'blocks')
    if name == "ArrowImpactMixin":
        s = s.replace('import net.minecraft.world.entity.projectile.*;', 'import net.minecraft.world.entity.projectile.*;\nimport net.minecraft.world.entity.projectile.arrow.AbstractArrow;')
    if name in ('BlockUseMixin','BlockUseClientMixin'):
        s = s.replace('ItemInteractionResult','InteractionResult').replace("SKIP_DEFAULT_BLOCK_INTERACTION","PASS")
    if name == "Hooks":
        s = s.replace('import net.fabricmc.fabric.api.registry.FuelRegistry;', 'import net.minecraft.core.component.DataComponents;')
        s = s.replace('var fuel=FuelRegistry.INSTANCE.get(stack.getItem());',"""var server=Platform.getCurrentServer();
        var ingredient=stack.get(DataComponents.COOKING_FUEL);
        if (ingredient==null) return fuel(stack,0);
        if (server==null) return fuel(stack,ingredient.burnTime() instanceof net.minecraft.world.level.storage.loot.providers.number.ints.ResolvableInt.Constant c ? c.value() : 0);
        var ctx=new net.minecraft.world.level.storage.loot.LootContext.Builder(
            new net.minecraft.world.level.storage.loot.LootParams.Builder(server.overworld())
                .create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.EMPTY))
                .create(java.util.Optional.empty());
        var fuel=ingredient.burnTime().get(ctx,0);""")
        s = s.replace('fuel==null?0:fuel','fuel').replace('case DEFAULT -> level.getGameRules()', 'case DEFAULT -> !(level instanceof net.minecraft.server.level.ServerLevel sl) || sl.getGameRules()')
    if name == "Tools":
        for tool in ("Axe","Pickaxe","Hoe","Shovel","Sword"):
            s = s.replace("item instanceof "+tool+"Item","stack.is(net.minecraft.tags.ItemTags."+tool.upper()+"S)")
        s = s.replace('stack.getItem() instanceof ElytraItem && ElytraItem.isFlyEnabled(stack)',
                      'net.minecraft.world.entity.LivingEntity.canGlideUsing(stack, net.minecraft.world.entity.EquipmentSlot.CHEST)')
        s = s.replace('!tool.getItem().canAttackBlock(', '!tool.canDestroyBlock(')
    if name == "ToolWork":
        # Use the borrowed transformer on the actual host so wear and events are still attributed to it.
        s = re.sub(r'(Items\.IRON_(?:AXE|HOE|SHOVEL))\.useOn\(context\)',
                   r'\1.components().get(net.minecraft.core.component.DataComponents.BLOCK_TRANSFORMER).value().transformBlock(context)',s)
    if name == "ToolModificationMixin":
        s = s.replace('@Mixin({AxeItem.class, HoeItem.class, ShovelItem.class})','@Mixin(net.minecraft.core.component.BlockTransformer.class)')
        s = s.replace('method="useOn"', 'method="transformBlock"')
        def matches(tool):
            return '(Object)this==Items.IRON_'+tool+'.components().get(net.minecraft.core.component.DataComponents.BLOCK_TRANSFORMER).value()'
        s = s.replace('(Object)this instanceof HoeItem',matches('HOE'))
        s = s.replace('(Object)this instanceof ShovelItem',matches('SHOVEL'))
        s = s.replace('else if (WeatheringCopper.', 'else if (!('+matches('AXE')+')) return;\n        else if (WeatheringCopper.')
    s = re.sub(r'(BuiltInRegistries\.\w+)\.get\(',r'\1.getValue(',s)
    s = s.replace('::writeResourceLocation','::writeIdentifier').replace('::readResourceLocation','::readIdentifier')
    return s
