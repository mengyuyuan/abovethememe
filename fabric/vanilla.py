"""Mojang-mapped vanilla equivalents for calls extended by Forge and NeoForge."""
import re

FAB = "com.abovethememe.fabric."
VAN = FAB+"Vanilla."

# A .class resource on a player's 1.20/1.21 client or server uses intermediary
# names. Loom remaps the method descriptors, but not the string literals that
# the knife's ASM visitor compares. Keep named hooks as well for dev worlds.
def item_hooks(t, modern):
    names = {
        "use": 7836, "useOn": 7884, "interactLivingEntity": 7847,
        "releaseUsing": 7840, "onUseTick": 7852, "finishUsingItem": 7861,
        "hurtEnemy": 7873, "inventoryTick": 7888, "canAttackBlock": 7885,
        "mineBlock": 7879, "getDestroySpeed": 58404 if modern else 7865,
    }
    if not modern:
        t = t.replace('"onBlockStartBreak", null, boolean.class, ItemStack.class, BlockPos.class, Player.class',
                      '"canAttackBlock", null, boolean.class, BlockState.class, Level.class, BlockPos.class, Player.class')
    else:
        t = t.replace('"isCorrectToolForDrops", "m_8096_", boolean.class, BlockState.class',
                      '"isCorrectToolForDrops", "m_8096_", boolean.class, ItemStack.class, BlockState.class')
        names["postHurtEnemy"] = 59978
    names["isCorrectToolForDrops"] = 58405 if modern else 7856
    for method, ident in names.items():
        t, count = re.subn(r'"'+method+r'", (?:"m_\d+_"|null),', '"'+method+'", "method_'+str(ident)+'",', t, count=1)
        if not count:
            raise ValueError("Missing item hook " + method)
    return t

def adapt(name, t, modern):
    if name == "ItemCallbacks": t=item_hooks(t,modern)
    if name in ("BlockAmbience", "ContactBehavior"):
        visitor = "scan" if name == "BlockAmbience" else "audit"
        t = t.replace("reader.accept("+visitor+",", "reader.accept("+FAB+"BlockCallbackNames.inspect("+visitor+"),")
    if name == "BlockUiGraftManager":
        # Reflection on production 1.20.1 / 1.21.1. Keep the parameter checks.
        t = t.replace('"m_6227_"', '"method_9534"')
        for hook, alias in (("useWithoutItem", "method_55766"), ("useItemOn", "method_55765")):
            t = t.replace(f'name.equals("{hook}")', f'(name.equals("{hook}") || name.equals("{alias}"))')
    t=re.sub(r"(?:net\.minecraft\.world\.entity\.player\.)?Player\.PERSISTED_NBT_TAG",'"PlayerPersisted"',t)
    t=t.replace("event.getOrb().value","event.getOrb().getValue()")
    t=t.replace("import "+FAB+"FakePlayers;\n","")
    t=t.replace("FakePlayers.getMinecraft(","net.fabricmc.fabric.api.entity.FakePlayer.get(")
    t=t.replace("FakePlayers.get(","net.fabricmc.fabric.api.entity.FakePlayer.get(")
    t=t.replace("new FakePlayer(level,GATE_USER)","FakePlayer.get(level,GATE_USER)")
    t=t.replace("import "+FAB+"Multipart;\n","")
    t=re.sub(r"(?:com\.abovethememe\.fabric\.)?Multipart<\?>","net.minecraft.world.entity.boss.EnderDragonPart",t)
    t=t.replace("part.getParent()","part.parentMob")
    t=re.sub(r"(\w+)\.isMultipartEntity\(\)",VAN+r"parts(\1)!=null",t)
    t=t.replace("!"+VAN+"parts(e)!=null",VAN+"parts(e)==null")
    t=re.sub(r"(\w+)\.getParts\(\)",VAN+r"parts(\1)",t)
    t=re.sub(r"(\w+)\.isAddedTo(?:Level|World)\(\)",VAN+r"tracked(\1)",t)
    t=t.replace(".getLightEmission(level, pos)",".getLightEmission()")
    t=t.replace("state.isStickyBlock()",VAN+"sticky(state)")
    t=re.sub(r"(level\.getBlockState\(air\)|\w+)\.isBurning\(level,\s*(?:at(?:\.(?:above|below)\(\))?|air)\)",VAN+r"burning(\1)",t)
    t=re.sub(r"((?:\w+\.getExplosion\(\)|exp))\.getPosition\(\)",VAN+r"center(\1)",t)
    if name=="PhotoEvents": t=t.replace("event.getPosition()",VAN+"center(event)")
    t=t.replace(".hasCraftingRemainingItem()",".getItem().hasCraftingRemainingItem()")
    t=t.replace("fuel.getCraftingRemainingItem()","fuel.getRecipeRemainder()")
    t=re.sub(r"(?:\w+\.getItem\(\)|item)\.getFoodProperties\((\w+),\s*\w+\)",r"\1.getFoodProperties(null)",t)
    food=".get(net.minecraft.core.component.DataComponents.FOOD)" if modern else ".getItem().getFoodProperties()"
    t=re.sub(r"\.getFoodProperties\(\w+\)",food,t)
    if modern:
        t=t.replace("stack.getAllEnchantments(Port.enchantments().asLookup())","stack.getEnchantments()")
        t=t.replace("stack.getEnchantmentLevel(Port.enchantments().wrapAsHolder(ench))",
                    "stack.getEnchantments().getLevel(Port.enchantments().wrapAsHolder(ench))")
    else:
        t=re.sub(r"(\w+)\.deserializeNBT\((result|slot\.result\(\))\.serializeNBT\(\)\)",FAB+r"StackAccess.copy(\1,\2)",t)
        t=re.sub(r"\b((?:item|stack|view|one|original|target|returned|proxy|granted|copy)(?:\.copyWithCount\(1\))?)\.serializeNBT\(\)",
                 r"\1.save(new net.minecraft.nbt.CompoundTag())",t)
        t=re.sub(r"(\w+)\.getAllEnchantments\(\)",r"net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantments(\1)",t)
        t=re.sub(r"(\w+)\.getEnchantmentLevel\(([^()]+)\)",r"net.minecraft.world.item.enchantment.EnchantmentHelper.getItemEnchantmentLevel(\2,\1)",t)
    for key,field in {"getOriginalImage":"originalImage","getGuiLeft":"leftPos","getGuiTop":"topPos",
                      "getSlotUnderMouse":"hoveredSlot","getXSize":"imageWidth","getYSize":"imageHeight"}.items():
        t=t.replace("."+key+"()","."+field)
    t=re.sub(r"(\bkm|ClientSetup\.KEY_OPEN_DISSECT_PANEL)\.getKey\(\)",r"\1.key",t)
    t=re.sub(r"^\s*&& km\.getKey(?:ConflictContext|Modifier)\(\).*?$","",t,flags=re.M)
    t=re.sub(r"(VanillaGuiOverlay\.\w+)\.type\(\)",r"\1",t)
    if name=="PhotoClient":
        t=t.replace("import "+FAB+"Events.*;","import "+FAB+"Events.*;\nimport "+FAB+"client.ClientEvents.*;")
    t=t.replace("!level.captureBlockSnapshots && !level.restoringBlockSnapshots","!PlacementSnapshots.active(level)")
    t=t.replace(FAB+"Events.ItemAttributeModifierEvent",FAB+"ItemAttributeModifierEvent")
    t=t.replace(FAB+"IShapedRecipe","net.minecraft.world.item.crafting.ShapedRecipe")
    t=t.replace("IShapedRecipe<?>","ShapedRecipe").replace("shape.getRecipeWidth()","shape.getWidth()").replace("shape.getRecipeHeight()","shape.getHeight()")
    t=t.replace("Hooks.getMobGriefingEvent(","Hooks.canEntityGrief(")
    t=t.replace("\n                || Hooks.onAnimalTame(animal,owner)","")
    t=re.sub(r"(new ItemStack\(stack\.getItem\(\)\)|\w+)\.getBurnTime\(RecipeType\.SMELTING\)",FAB+r"Hooks.getBurnTime(\1,RecipeType.SMELTING)",t)
    t=t.replace("source.getItem().canPerformAction(source,",FAB+"Tools.nativeUse(source,")
    t=re.sub(r"(p\.get(?:Main|Off)handItem\(\)|stack|tool)\.canPerformAction\((.*?)\)",FAB+r"Tools.supports(\1,\2)",t,flags=re.I)
    t=re.sub(r"(\w+)\.canElytraFly\(owner\)",FAB+r"Tools.fly(\1)",t)
    t=re.sub(r"(\w+)\.onBlockStartBreak\((\w+),\s*player\)",FAB+r"Tools.startBreak(\1,\2,player)",t)
    t=re.sub(r"(?:pe\.)?\w+\.onItemUseFirst\((\w+)\)",FAB+r"Tools.first(\1)",t)
    t=re.sub(r"item\.onEntitySwing\(user(?:,hand)?\)","{ user.swing(hand,true); return true; }",t)
    if not modern:
        for k in ["Entity","Block"]:
            t=re.sub(r"(\w+)\.get"+k+r"Reach\(\)",r"\1.getAttributeValue("+FAB+"GameAttributes."+k.upper()+"_REACH.get())",t)
    t=t.replace(".getExploder()",".getDirectSourceEntity()")
    t=t.replace("bucket.getFluid()","bucket.content")
    t=t.replace("state.getFluidState().getType().getFluidType().getTemperature() >= 1000","state.getFluidState().is(net.minecraft.tags.FluidTags.LAVA)")
    t=t.replace("f.getFluidType().getDescription()","f.defaultFluidState().createLegacyBlock().getBlock().getName()")
    return extensions(name,ports(name,t,modern),modern)

def ports(name,t,modern):
    t=re.sub(r"import com\.abovethememe\.fabric\.(?:LazyOptional|Capability|BlockCapability|IItemHandlerModifiable|FluidType);\n","",t)
    t=t.replace("FluidType.BUCKET_VOLUME","1000")
    if name=="Port":
        t=t.replace("event instanceof ICancellableEvent c && c.isCanceled()","event.isCanceled()")
        t=re.sub(r"    public static <T> Optional<T> getCapability\(.*?(?=    public static CompoundTag saveWithId)","",t,flags=re.S)
        t=re.sub(r"    public static void (?:invalidate|revive)Caps\(BlockEntity e\).*?\n","",t)
    if name in ("BorrowedCurioLayers","CurioQueries","CurioApiBridge"):
        t=t.replace("LazyOptional<?>","java.util.Optional<?>").replace(".resolve()","")
        t=t.replace(FAB+"EntityCapability<?,?>","Object").replace("Capability<?>","Object")
        if name=="CurioQueries":
            t=re.sub(r"    // Curios builds this handler.*?(?=    public static Iterable<ItemStack> equipped)",
                "    private static IItemHandler inventory(LivingEntity owner) {\n        return "+FAB+"Accessories.equipped(owner);\n    }\n\n",t,flags=re.S)
    t=t.replace("java.util.Optional.ofNullable(st.getCapability("+FAB+"Ports.EnergyStorage.ITEM))",FAB+"Ports.energy(st)")
    t=t.replace("st.getCapability(Ports.ENERGY)",FAB+"Ports.energy(st)")
    t=t.replace("level.getCapability(Ports.EnergyStorage.BLOCK,pos,face)","Ports.ENERGY.find(machine,face)")
    t=t.replace("Port.getCapability(",FAB+"Ports.get(")
    for k,n in {"EnergyStorage":"ENERGY","FluidHandler":"FLUID_HANDLER","ItemHandler":"ITEM_HANDLER"}.items():
        t=t.replace("Ports."+k+".BLOCK","Ports."+n)
    t=re.sub(r"(\w+)\.getCapability\((Ports\.\w+(?:,\s*\w+)?)\)(?:\.resolve\(\))?",FAB+r"Ports.get(\1,\2)",t)
    t=re.sub(r"if \(handler instanceof IItemHandlerModifiable modHandler\) \{.*?\} else \{","{",t,flags=re.S)
    # Native transfer lookups are stateless: no detached capability objects to revive.
    if name=="MachineAutomation":
        t=t.replace("level.invalidateCapabilities(pos);","level.updateNeighborsAt(pos,level.getBlockState(pos).getBlock());")
        t=re.sub(r"be\.invalidateCap(?:s|abilities)\(\);(?:\s*be\.reviveCaps\(\);)?","be.setChanged();",t)
    if name=="MachineTransfer":
        t=re.sub(r"try \{\s*(if \(!canMovePorts\(be,trial\)\) return ItemStack\.EMPTY;)\s*\} finally \{[^{}]*\}",r"\1",t)
        t=re.sub(r"try \{ (reset = [^{};]+;) \}\s*finally \{[^{}]*\}",r"\1",t)
    if name=="PortableMachineTicker":
        t=re.sub(r"(?:Port\.invalidateCaps\(machine\)|machine\.invalidateCaps\(\));","machine.setRemoved();",t)
    return t

def extensions(name,t,modern):
    t=re.sub(r"import com\.abovethememe\.fabric\.(?:ModelData|NetworkHooks);\n","",t)
    t=t.replace(", ModelData.EMPTY, null)",")").replace("getParticleIcon(ModelData.EMPTY)","getParticleIcon()")
    t=t.replace("var data=model.getModelData(world,pos,state,GraftedBlockWorldRenderer.modelData(pos));","")
    t=t.replace("getQuads(state,side,random,data,null)","getQuads(state,side,random)")
    t=t.replace(",quad.hasAmbientOcclusion()", "")
    t=t.replace("mc.getItemColors()","mc.itemColors")
    t=t.replace("km.isActiveAndMatches(pressedKey)","km.key.equals(pressedKey)")
    t=t.replace("RenderLivingEvent.Pre<?,?>","RenderLivingEvent.Pre")
    t=t.replace(".getSlotIndex()",".getContainerSlot()")
    t=t.replace("NetworkHooks.openScreen(sp, mp, pos)","sp.openMenu(mp)").replace("sp.openMenu(mp, pos)","sp.openMenu(mp)")
    t=t.replace(".getSoundType(level,block,imp)",".getSoundType()")
    t=t.replace("bolt.getDamage()",FAB+"Vanilla.lightning(bolt)")
    t=t.replace('bolt.setDamage(row.getFloat("damage"))','bolt.oob$tag().putFloat("abovethememe:lightning_damage",row.getFloat("damage"))')
    t=t.replace("sl.getBlockState(p.below()).isFlammable(sl, p.below(), Direction.UP)","((net.minecraft.world.level.block.FireBlock)net.minecraft.world.level.block.Blocks.FIRE).canBurn(sl.getBlockState(p.below()))")
    t=re.sub(r"com\.abovethememe\.fabric\.I(?:Forge)?Shearable","net.minecraft.world.entity.Shearable",t)
    t=t.replace("item.canWalkOnPowderedSnow(stack,owner)","stack.is(net.minecraft.world.item.Items.LEATHER_BOOTS)")
    t=t.replace("item.makesPiglinsNeutral(stack,owner)","stack.is(net.minecraft.world.item.Items.GOLDEN_HELMET) || stack.is(net.minecraft.world.item.Items.GOLDEN_CHESTPLATE) || stack.is(net.minecraft.world.item.Items.GOLDEN_LEGGINGS) || stack.is(net.minecraft.world.item.Items.GOLDEN_BOOTS)")
    t=t.replace("item.isEnderMask(stack,(Player)owner,enderman)","stack.is(net.minecraft.world.item.Items.CARVED_PUMPKIN)")
    t=t.replace("stack.getItem().onLeftClickEntity(stack,user,target)",FAB+"ItemActions.left(stack,user,target)")
    if name in ("BitterPotatoItem","BitterPotatoAshItem","KindnessSwordItem","ConceptKnifeItem","MadubiaoBadgeItem","AuthorBrushItem","ContainmentBoxItem","PhotoPaper"):
        t=re.sub(r"(class "+name+r" extends \w+) \{",r"\1 implements "+FAB+"ItemActions {",t)
    t=t.replace("wings.elytraFlightTick(owner,elapsed)",FAB+"Tools.fly(wings)")
    if name=="WirePulseEntity":
        t=t.replace("@Override public boolean shouldRiderSit", "public boolean shouldRiderSit")
        t=re.sub(r"@Override public void onRemovedFrom(?:World|Level)\(\) \{\s*disconnect\(\);\s*super\.onRemovedFrom(?:World|Level)\(\);",
                 "@Override public void remove(net.minecraft.world.entity.Entity.RemovalReason reason) {\n        disconnect();\n        super.remove(reason);",t)
    if name.startswith("MinedEntityBlock"):
        t=re.sub(r"@Override\s+(public [\w.]+ (?:getRenderBoundingBox|getExplosionResistance|getSoundType|getLightEmission)\()",r"\1",t)
        t=t.replace("super.getExplosionResistance(state, level, pos, explosion)","super.getExplosionResistance()")
        t=t.replace("mimic.getExplosionResistance(level, pos, explosion)","mimic.getBlock().getExplosionResistance()")
        t=t.replace("mimic.getSoundType(level, pos, entity)","mimic.getSoundType()")
        t=t.replace("super.getSoundType(state, level, pos, entity)","state.getSoundType()")
    if name=="FluidBody":
        t=t.replace("state.move(target,Vec3.ZERO,0.08D);","target.setDeltaMovement(target.getDeltaMovement().add(state.getFlow(level,pos).scale(.014)));")
    if name=="FilmItemRenderer":
        t=t.replace("final class FilmItemRenderer","public final class FilmItemRenderer")
        t=t.replace("    static FilmItemRenderer instance()", "    public static FilmItemRenderer instance()")
    if name=="RightClickScreen":
        t=t.replace("    private boolean sent;","    private boolean sent;\n    private Screen parent;")
        t=t.replace("if (mc.screen instanceof RightClickScreen) mc.popGuiLayer();\n        mc.pushGuiLayer(new RightClickScreen(preview));","""var next=new RightClickScreen(preview);
        next.parent=mc.screen instanceof RightClickScreen previous?previous.parent:mc.screen;
        // Keep the original inventory attached while this short decision is open.
        mc.screen=null;
        mc.setScreen(next);""")
        t=t.replace("minecraft.popGuiLayer();","minecraft.setScreen(parent);")
    if name=="ItemMechanicInspector":
        t=re.sub(r"\.getItem\(\)\.getMaxStackSize\(\w+\)",".getItem().getDefaultMaxStackSize()" if modern else ".getItem().getMaxStackSize()",t)
        t=t.replace("stack.getItem().getAttributeModifiers(slot, stack)","stack.getItem().getDefaultAttributeModifiers(slot)")
    if name=="PhotoClient":
        t=t.replace("import "+FAB+"Events.*;", "import "+FAB+"Events.*;\nimport "+FAB+"Events.TickEvent.ClientTickEvent;")
    if name=="PhotoEvents":
        t=t.replace("e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk","(Object)e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk chunk")
    if name=="Port":
        t=t.replace("public static boolean post(Bus bus, Event event)","public static boolean post("+FAB+"Bus bus, "+FAB+"Bus.Event event)")
    if name=="ToolWorkHooks": t=t.replace("entry.isBound() ? entry.value()","entry.isPresent() ? entry.get()")
    if name=="ProjectileInheritance": t=t.replace("weapon.getEnchantmentLevel(","weapon.getEnchantments().getLevel(")
    if modern:
        t=t.replace("getBlockSnapshot().getState()","getBlockSnapshot().getReplacedBlock()")
        t=t.replace("snapshot.getState().is(state.getBlock())","snapshot.getReplacedBlock().is(state.getBlock())")
        t=t.replace("snapshot.restore(2)","snapshot.restore(true,false)")
    else:
        t=t.replace("sp.changeDimension(destLevel, destLevel.getPortalForcer());","sp.changeDimension(destLevel);")
        t=re.sub(r"(\w+)\.changeDimension\((\w+), new ITeleporter\(\)","ITeleporter.change("+r"\1, \2, new ITeleporter()",t)
        t=t.replace("Lnet/minecraftforge/common/util/ITeleporter;","")
        t=re.sub(r"\s*com\.abovethememe\.fabric\.ITeleporter teleporter,\n","\n",t)
        t=re.sub(r'(method = "changeDimension[^"]+",\s*at = @At\("HEAD"\), cancellable = true), remap = false, require = 0',r"\1",t)
        t=t.replace("stack.equals(other.stack, true)","net.minecraft.world.item.ItemStack.matches(stack,other.stack)")
        t=t.replace("SoundEvents.RESPAWN_ANCHOR_DEPLETE.get()","SoundEvents.RESPAWN_ANCHOR_DEPLETE.value()")
        if name=="WorldSurface": t=t.replace("1f,lights,OverlayTexture","lights,OverlayTexture")
        t=t.replace("codexBox.setHeight(","codexBox.height=(")
        t=t.replace("GameEvent ge = event.getVanillaEvent()","var ge = event.getVanillaEvent()")
        t=t.replace("!"+FAB+"BrewingRecipeRegistry.getOutput(be.getItem(i),ingredient).isEmpty()",
                    "net.minecraft.world.item.alchemy.PotionBrewing.hasMix(be.getItem(i),ingredient)")
        t=re.sub(r"(\w+)\.canReach(?:Raw)?\((?!\))",FAB+r"GameAttributes.canReach(\1,",t)
        t=t.replace(" && shot.canUpdate()","")
        t=re.sub(r"^\s*(?:else )?shot.canUpdate\((?:true|false)\);\n","\n",t,flags=re.M)

        if name=="ItemGraftTick":
            t=re.sub(r"            // (?:The )?.*?onArmorTick.*?(?=\n        \}\n        return forgeTick)","            return forgeTick(level,player,proxy,armor,selectedSlot);",t,flags=re.S)
            t=t.replace("proxy.onInventoryTick(level,player,slot,selectedSlot);","proxy.inventoryTick(level,player,slot,slot==selectedSlot);")
    return t
