"""Retarget loader-patched call sites to Mojang's methods, before Loom remaps to intermediary."""
import re

def replace(text, handler, new=""):
    """Find a named injection (multiline At annotations can themselves contain braces)."""
    fn=re.search(r"(?m)^    (?:private|public|protected) [^\n{;=]*\$"+handler+r"\(",text)
    if not fn:
        raise ValueError("No injection "+handler)
    start=text.rfind("\n    @",0,fn.start())
    end=text.index("\n    }",fn.end())+6
    if start<0: raise ValueError(handler)
    return text[:start]+"\n"+(new(text[start+1:end]) if callable(new) else new)+text[end:]

def remap(text):
    return re.sub(r",\s*remap\s*=\s*false","",text)

def adapt(name,t,modern):
    if name=="SurfaceProjectileMixin":
        t=t.replace("Hooks.onProjectileImpact(this,hit)","com.abovethememe.fabric.Impacts.skip(this,hit)")
    if name=="FurnacePartsMixin":
        t=t.replace("@Shadow private boolean burn(","@Shadow private static boolean burn(")
        t=t.replace("int limit, AbstractFurnaceBlockEntity furnace)","int limit)")
        t=t.replace("getMaxStackSize(),(AbstractFurnaceBlockEntity)(Object)this)","getMaxStackSize())")
    if name=="VirtualMachineDirtyMixin":
        t=re.sub(r"    @Shadow\(remap=false\) private CompoundTag customPersistentData;\n","",t)
        t=t.replace("return customPersistentData;","return ((net.minecraft.world.level.block.entity.BlockEntity)(Object)this).oob$tag();")
    if name=="AdhesionMixin":
        t=replace(t,"forward")
        t=remap(t.replace("ordinal=1","ordinal=0"))
        resolver="Lnet/minecraft/world/level/block/piston/PistonStructureResolver;"
        state="Lnet/minecraft/world/level/block/state/BlockState;"
        t=t.replace(state+"isStickyBlock()Z",resolver+"isSticky("+state+")Z")
        t=t.replace(state+"canStickTo("+state+")Z",resolver+"canStickToEachOther("+state+state+")Z")
    if name=="PlayerToolMixin":
        if modern: t=replace(t,"harvestAt")
        t=remap(t).replace('"getDigSpeed"','"getDestroySpeed"').replace("BlockState state, BlockPos pos, Operation<Float>","BlockState state, Operation<Float>").replace("original.call(state,pos)","original.call(state)")
    if name=="PlayerInventoryTickMixin":
        t=remap(t)
        if not modern:
            t=t.replace("onInventoryTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/player/Player;II)V","inventoryTick(Lnet/minecraft/world/level/Level;Lnet/minecraft/world/entity/Entity;IZ)V")
            t=t.replace("Level level, Player player, int slot, int selected","Level level, net.minecraft.world.entity.Entity player, int slot, boolean selected")
            t=t.replace("slot == selected","selected").replace("executeGraftedInventoryTick(level,player","executeGraftedInventoryTick(level,(Player)player")
    if name in ("PlayerHarvestMixin","ClientToolMixin"):
        client=name=="ClientToolMixin"
        method="performUseItemOn" if client else "useItemOn"
        params=("net.minecraft.client.player.LocalPlayer player,net.minecraft.world.InteractionHand hand," if client else
                "ServerPlayer player,Level world,ItemStack stack,net.minecraft.world.InteractionHand hand,")
        t=replace(t,"emptyHand")
        t=replace(t,"afterBlock",f"""
    @ModifyReturnValue(method="{method}",at=@At("RETURN"))
    private InteractionResult above$afterBlock(InteractionResult result,{params}
                                                net.minecraft.world.phys.BlockHitResult hit) {{
        if (result!=InteractionResult.PASS || hand!=net.minecraft.world.InteractionHand.MAIN_HAND
                || player.isSpectator() || !player.getMainHandItem().isEmpty()) return result;
        return BorrowedItemCallbacks.useOn(new UseOnContext(player,hand,hit));
    }}""")
        if not modern:
            check="BorrowedMining.clientStart(owner,pos)" if client else "BlockHarvest.startTool(owner,pos)"
            actor="net.minecraft.client.Minecraft.getInstance().player" if client else "player"
            t=replace(t,"start",f"""
    @org.spongepowered.asm.mixin.injection.Inject(method="destroyBlock",at=@At("HEAD"),cancellable=true)
    private void above$start(BlockPos pos,org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable<Boolean> cir) {{
        var owner={actor};
        if (owner!=null && (Boolean.TRUE.equals(com.abovethememe.core.conceptknife.ConceptItemGrafting.executeGraftedStartBreak(owner.getMainHandItem(),pos,owner))
                || {check})) cir.setReturnValue(false);
    }}""")
        if not client:
            t=replace(t,"remove","""
    @WrapOperation(method="destroyBlock",at=@At(value="INVOKE",
            target="Lnet/minecraft/server/level/ServerLevel;removeBlock(Lnet/minecraft/core/BlockPos;Z)Z"))
    private boolean above$remove(ServerLevel level,BlockPos pos,boolean moving,Operation<Boolean> original) {
        return BlockHarvest.remove(player,pos,()->original.call(level,pos,moving));
    }""")
    if name in ("ItemAbilitySourceMixin","ItemStackMixin"):
        t=replace(t,"firstUse" if name=="ItemAbilitySourceMixin" else "blockSeveredUseFirst")
        if modern:
            t=replace(t,"wear",lambda s:remap(s).replace('Lnet/minecraft/world/entity/LivingEntity;','Lnet/minecraft/server/level/ServerPlayer;')
                    .replace('LivingEntity actor','net.minecraft.server.level.ServerPlayer actor')
                    .replace('LivingEntity owner','net.minecraft.server.level.ServerPlayer owner'))
    if name=="FoodDataMixin":
        if modern: t=remap(t)
        else: t=replace(t,"blockEatItemWhenSevered",lambda s:remap(s).replace("Lnet/minecraft/world/entity/LivingEntity;","").replace("@Nullable LivingEntity entity, ","").replace("isSeveredOwner(entity)","isSeveredOwner(null)"))
    if name=="TntBlockMixin":
        # onPlace/use/projectile and neighborChanged already cover the vanilla ignition sources.
        t=replace(t,"severTntIgnite")
    if name=="ArmorLayerMixin":
        t=t.replace("HumanoidModel;FFFFFF)V","HumanoidModel;)V")
    if name=="HorseArmorMixin" and not modern: t=replace(t,"gallop")
    if name=="MobMixin" and modern: t=replace(t,"animalArmor")
    if name=="HorseAttributesMixin": t=replace(t,"horseEvent")
    if name=="ArmorWearMixin" and not modern:
        t=replace(t,"armorEffect","""
    @WrapMethod(method="canBeAffected")
    private boolean above$armorEffect(net.minecraft.world.effect.MobEffectInstance effect,Operation<Boolean> original) {
        return ArmorInheritance.event((LivingEntity)(Object)this,()->original.call(effect));
    }""")
    if name=="ArrowCostMixin" and not modern:
        t=replace(t,"cost","""
    @com.llamalad7.mixinextras.injector.ModifyExpressionValue(method="releaseUsing",
        at=@At(value="FIELD",target="Lnet/minecraft/world/entity/player/Abilities;instabuild:Z"))
    private boolean above$cost(boolean creative,@Local(argsOnly=true) ItemStack bow) {
        return creative || ArrowRules.free(bow);
    }""")
    if name=="SnowGolemMixin":
        t=replace(t,"severSnowTrail","""
    @WrapOperation(method="aiStep",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/GameRules;getBoolean(Lnet/minecraft/world/level/GameRules$Key;)Z"))
    private boolean above$snow(net.minecraft.world.level.GameRules rules,
            net.minecraft.world.level.GameRules.Key<?> key,Operation<Boolean> original) {
        var golem=(SnowGolem)(Object)this;
        return !NativeMobMechanicEngine.hasSeveredBio(golem,NativeMobMechanicEngine.BIO_SNOW_TRAIL)
            && com.abovethememe.fabric.Hooks.canEntityGrief(golem.level(),golem);
    }""")
    if name=="RedStoneWireBlockMixin":
        t=replace(t,"overrideRedstoneConnection","""
    @WrapOperation(method="getConnectingSide(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;Z)Lnet/minecraft/world/level/block/state/properties/RedstoneSide;",
        at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/RedStoneWireBlock;shouldConnectTo(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/Direction;)Z"))
    private boolean above$connection(BlockState state,Direction direction,Operation<Boolean> original,
                                      BlockGetter level,BlockPos origin,Direction side,boolean above) {
        var pos=origin.relative(side);
        if (BlockMechanicManager.hasGraftFlag(level,pos,BlockMechanicManager.GRAFT_REDSTONE)
                || BlockMechanicManager.isDynamicRedstonePos(level,pos)) return true;
        if (BlockMechanicManager.hasFlag(level,pos,BlockMechanicManager.BLOCK_SPECIAL) && state.isSignalSource()) return false;
        return original.call(state,direction);
    }""")
    if name=="TooltipRenderUtilMixin":
        t=remap(t.replace('IIIIIIIII)V','IIIII)V'))
        t=t.replace("            int backgroundTop, int backgroundBottom, int borderTop, int borderBottom,\n","")
        t=t.replace("if (OobFancyTooltipFrameRenderer.tryRenderCustomFrame(", """var colors=com.abovethememe.fabric.Platform.EVENT_BUS.fire(
                new com.abovethememe.fabric.client.ClientEvents.RenderTooltipEvent.Color(
                    com.abovethememe.client.gui.OobTooltipRenderer.getActiveTooltipStack()));
        if (OobFancyTooltipFrameRenderer.tryRenderCustomFrame(""")
        t=t.replace("z, backgroundTop, backgroundBottom, borderTop, borderBottom","z, colors.backTop, colors.backBottom, colors.borderTop, colors.borderBottom")
    if name=="ItemEntityMixin":
        t=replace(t,"borrowRoot",lambda s:remap(s).replace("Lnet/minecraft/world/entity/item/ItemEntity;Lnet/minecraft/world/damagesource/DamageSource;","Lnet/minecraft/world/entity/item/ItemEntity;"))
    if name in ("EntityMixin","ServerPlayerMixin") and modern:
        t=replace(t,"blockPrisonChangeDim" if name=="EntityMixin" else "blockPrisonPlayerChangeDim",remap)
    if name in ("BoatMixin","LivingEntityMixin","ItemEntityMixin"):
        handler,method={"BoatMixin":("wrapBoatFriction","getGroundFriction"),"ItemEntityMixin":("wrapItemFriction","tick"),
                        "LivingEntityMixin":("wrapBlockFriction","travel")}[name]
        t=replace(t,handler,"""
    @WrapOperation(method="METHOD",at=@At(value="INVOKE",
            target="Lnet/minecraft/world/level/Level;getBlockState(Lnet/minecraft/core/BlockPos;)Lnet/minecraft/world/level/block/state/BlockState;"))
    private net.minecraft.world.level.block.state.BlockState above$rememberGround(net.minecraft.world.level.Level level,
            net.minecraft.core.BlockPos at,Operation<net.minecraft.world.level.block.state.BlockState> original,
            @com.llamalad7.mixinextras.sugar.Share("ground") com.llamalad7.mixinextras.sugar.ref.LocalRef<net.minecraft.core.BlockPos> pos) {
        pos.set(at);
        return original.call(level,at);
    }

    @WrapOperation(method="METHOD",at=@At(value="INVOKE",target="Lnet/minecraft/world/level/block/Block;getFriction()F"))
    private float above$friction(net.minecraft.world.level.block.Block block,Operation<Float> original,
            @com.llamalad7.mixinextras.sugar.Share("ground") com.llamalad7.mixinextras.sugar.ref.LocalRef<net.minecraft.core.BlockPos> pos) {
        var e=(net.minecraft.world.entity.Entity)(Object)this;
        float base=original.call(block);
        if (pos.get()==null) return base;
        return com.abovethememe.core.conceptknife.BlockPhysicsTraitHandler.getEffectiveBlockFriction(
            e.level().getBlockState(pos.get()),e.level(),pos.get(),e,base);
    }""".replace("METHOD",method))
    if name in ("PlayerMixin","LivingEntityMixin","FlightInputMixin"):
        method,handler={"PlayerMixin":("tryToStartFallFlying","conceptElytraStart"),
                         "LivingEntityMixin":("updateFallFlying","wrapCanElytraFly"),
                         "FlightInputMixin":("aiStep","flightInput")}[name]
        if name=="LivingEntityMixin":
            t=replace(t,"wrapElytraFlightTick")
        t=replace(t,handler,"""
    @WrapOperation(method="METHOD",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ItemStack;is(Lnet/minecraft/world/item/Item;)Z"))
    private boolean above$wings(ItemStack chest,net.minecraft.world.item.Item item,Operation<Boolean> op) {
        if (item!=net.minecraft.world.item.Items.ELYTRA) return op.call(chest,item);
        var pilot=(LivingEntity)(Object)this;
        if (com.abovethememe.fabric.Tools.fly(chest)) return true;
        return com.abovethememe.core.conceptknife.FlightInheritance.select(pilot)!=null;
    }
    @WrapOperation(method="METHOD",at=@At(value="INVOKE",target="Lnet/minecraft/world/item/ElytraItem;isFlyEnabled(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean above$borrowed(ItemStack chest,Operation<Boolean> op) {
        if (com.abovethememe.fabric.Tools.fly(chest)) return op.call(chest);
        var pilot=(LivingEntity)(Object)this;
        var loan=com.abovethememe.core.conceptknife.FlightInheritance.select(pilot);
        return loan!=nullADVANCE;
    }""".replace("METHOD",method).replace("ADVANCE"," && loan.tick(pilot.getFallFlyingTicks()+1)" if name=="LivingEntityMixin" else ""))
    if name=="LivingEntityMixin":
        if modern:
            def effects(s):
                s=s.replace("Lnet/neoforged/neoforge/common/Hooks;canMobEffectBeApplied(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/effect/MobEffectInstance;Lnet/minecraft/world/entity/Entity;)",
                            "Lnet/minecraft/world/entity/LivingEntity;canBeAffected(Lnet/minecraft/world/effect/MobEffectInstance;)")
                s=re.sub(r"MobEffectInstance effect,\s*@org.jetbrains.annotations.Nullable Entity source,\s*Operation<Boolean> original",
                         "MobEffectInstance effect, Operation<Boolean> original, MobEffectInstance incoming, Entity source",s)
                return re.sub(r"original\.call\(instance,\s*effect,\s*source\)","original.call(instance,effect)",s)
            t=replace(t,"bypassCanBeAffected",effects)
        t=replace(t,"bypassSeveredEntitySwing","""
    @Inject(method="swing(Lnet/minecraft/world/InteractionHand;Z)V",at=@At("HEAD"),cancellable=true)
    private void above$itemSwing(net.minecraft.world.InteractionHand hand,boolean broadcast,CallbackInfo ci) {
        var user=(LivingEntity)(Object)this;
        var stack=user.getItemInHand(hand);
        if (stack.isEmpty() || ConceptItemGrafting.isInItemPowerProxy()) return;
        if (ConceptItemGrafting.hasGraftedItemPower(stack) && ConceptItemGrafting.executeGraftedEntitySwing(user,stack)) {
            ci.cancel();
            return;
        }
        if (ItemMechanicInspector.isSpecialSevered(stack)) return;
        if (UseEmissions.gesture(stack,user,UseEmissions.Gesture.SWING,null,null,
                ()->stack.getItem() instanceof com.abovethememe.fabric.ItemActions item && item.onEntitySwing(stack,user))) ci.cancel();
    }""")
    if name=="PlayerMixin":
        t=replace(t,"bypassSeveredLeftClickEntity","""
    @Inject(method="attack",at=@At("HEAD"),cancellable=true)
    private void above$attack(Entity target,CallbackInfo ci) {
        var player=(Player)(Object)this;
        var stack=player.getMainHandItem();
        if (Platform.EVENT_BUS.post(new AttackEntityEvent(player,target))
                || !ItemMechanicInspector.isSpecialSevered(stack) && com.abovethememe.fabric.ItemActions.left(stack,player,target)
                || !ConceptItemGrafting.isInItemPowerProxy() && ConceptItemGrafting.hasGraftedItemPower(stack)
                && ConceptItemGrafting.executeGraftedLeftClickEntity(player,target,stack)) ci.cancel();
    }""")
    return t
