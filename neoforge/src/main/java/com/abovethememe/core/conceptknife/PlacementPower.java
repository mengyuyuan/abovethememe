package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.FrogspawnBlock;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A single native placement, separate from the block's UI, food, inventory and custom callbacks. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class PlacementPower {
    private PlacementPower() {}
    static final String KEY = "placement:";
    static final String CUT = "abovethememe:severed_placement";
    static final String REMOVED = "placement_removed";
    private static final String CAPS = "source_item_caps";
    private static final ThreadLocal<Player> PLACING = new ThreadLocal<>();
    private static final ThreadLocal<ItemStack> SURFACE = new ThreadLocal<>();
    private static final java.util.Set<String> WARNED = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static boolean placing() { return PLACING.get()!=null; }

    public static boolean cut(ItemStack stack) {
        return stack.getItem() instanceof BlockItem && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(CUT);
    }

    static boolean paper(CompoundTag tag) {
        return tag != null && KIND_ITEM_SPECIAL.equals(tag.getString(TAG_PAPER_KIND))
                && tag.getString(TAG_KEY_ID).startsWith(KEY);
    }

    static boolean available(CompoundTag tag) {
        String id = tag.getString(TAG_SOURCE_ITEM_ID);
        return paper(tag) && !ItemPowerActivation.spent(tag) && tag.getString(TAG_KEY_ID).equals(KEY+id)
                && blockItem(id)!=null;
    }

    static boolean descriptorMatches(CompoundTag entry) {
        var tag = entry.getCompound("paperTag");
        String key = entry.getString("keyId");
        if (!key.startsWith(KEY) && !paper(tag)) return true;
        return paper(tag) && KIND_ITEM_SPECIAL.equals(entry.getString("graftKind"))
                && key.equals(tag.getString(TAG_KEY_ID)) && !ItemPowerActivation.sanitize(tag).isEmpty();
    }

    private static BlockItem blockItem(String id) {
        if (id.length()>160 || id.indexOf(':')<=0) return null;
        ResourceLocation key = ResourceLocation.tryParse(id);
        return key!=null && net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null) instanceof BlockItem item ? item : null;
    }

    static ItemStack sever(ItemStack donor, String requested) {
        if (!(donor.getItem() instanceof BlockItem) || donor.getCount()!=1 || cut(donor)) return ItemStack.EMPTY;
        var id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(donor.getItem());
        if (id==null || !requested.equals(KEY+id) || !InheritanceEngine.canTransfer(donor)) return ItemStack.EMPTY;
        try {
            // A third-party display name may initialize its stack. Operate on a copy until committed.
            var one = donor.copy();
            var caps = StackData.serializeNBT(one).getCompound("ForgeCaps");
            if (!ItemPowerActivation.portable(caps)) return ItemStack.EMPTY;
            String name = one.getHoverName().getString();
            var sheet = JsonTraitPaperItem.createItemSpecialPaper(requested,name+" · 原生放置",name,id,StackData.getTag(one));
            var tag = StackData.getOrCreateTag(sheet);
            if (!caps.isEmpty()) tag.put(CAPS,caps.copy());
            int removed = BlockMechanicManager.placementLosses(StackData.getTag(one));
            if (removed!=0) tag.putInt(REMOVED,removed);
            if (IngredientPower.cut(one)) tag.putBoolean(IngredientPower.CUT,true);
            if (ItemPowerActivation.sanitize(tag).isEmpty()) return ItemStack.EMPTY;
            StackData.getOrCreateTag(donor).putBoolean(CUT,true);
            return sheet;
        } catch (RuntimeException | LinkageError unsupported) {
            warn(id.toString(),unsupported);
            return ItemStack.EMPTY;
        }
    }

    static void copyLosses(CompoundTag from, CompoundTag to) {
        int removed = from.getInt(REMOVED) & BlockMechanicManager.ALL_DROPPABLE_SEVER_BITS;
        if (removed!=0) to.putInt(REMOVED,removed);
        if (from.getBoolean(IngredientPower.CUT)) to.putBoolean(IngredientPower.CUT,true);
    }

    // Surface plants and spawn clusters take an air-use route before calling
    // BlockItem.useOn directly. Keep the source mod's ray cast and placement checks.
    private static boolean surfaceItem(BlockItem item) {
        return item instanceof PlaceOnWaterBlockItem
                || item!=null && item.getBlock() instanceof FrogspawnBlock && ItemCallbacks.use(item);
    }

    public static boolean surfaceCall(UseOnContext context) {
        return SURFACE.get()!=null && SURFACE.get()==context.getItemInHand() && PLACING.get()==context.getPlayer();
    }

    private static BlockHitResult surfaceHit(Player player) {
        var eye = player.getEyePosition();
        var end = eye.add(player.getViewVector(1).scale(player.blockInteractionRange()));
        var hit = player.level().clip(new ClipContext(eye,end,ClipContext.Block.OUTLINE,ClipContext.Fluid.SOURCE_ONLY,player));
        return hit.getType()==HitResult.Type.BLOCK && player.level().getFluidState(hit.getBlockPos()).isSource() ? hit : null;
    }

    public static InteractionResult useSurface(ItemStack host, Player user, InteractionHand hand) {
        if (!InheritanceEngine.tagged(host) || placing() || ConceptItemGrafting.isInItemPowerProxy())
            return InteractionResult.PASS;
        var entries = ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0; i<Math.min(64,entries.size()); ++i) {
            var entry = entries.getCompound(i);
            if (!entry.getString("keyId").startsWith(KEY)) continue;
            var sheet = entry.getCompound("paperTag");
            if (!surfaceItem(blockItem(sheet.getString(TAG_SOURCE_ITEM_ID)))) return InteractionResult.PASS;
            var hit = surfaceHit(user);
            if (hit==null) return InteractionResult.PASS;
            return held(host,new UseOnContext(user,hand,hit));
        }
        return InteractionResult.PASS;
    }

    /** Called by ItemStack.useOn after the clicked block and Forge have had first refusal. */
    public static InteractionResult held(ItemStack host, UseOnContext context) {
        if (!InheritanceEngine.tagged(host) || PLACING.get()!=null || ConceptItemGrafting.isInItemPowerProxy())
            return InteractionResult.PASS;
        var player = context.getPlayer();
        if (player==null || player.getItemInHand(context.getHand())!=host) return InteractionResult.PASS;
        // A block carrier can itself be placed. Its unused sheets then follow
        // BlockPlacement.commit and can be lent to someone standing on it.
        if (host.getItem() instanceof BlockItem && player.isShiftKeyDown() && !cut(host)) return InteractionResult.PASS;
        var entries = ConceptItemGrafting.getGraftedTraitsTag(host);
        for (int i=0; i<Math.min(64,entries.size()); ++i) {
            var entry = entries.getCompound(i);
            if (!entry.getString("keyId").startsWith(KEY)) continue;
            var sheet = entry.getCompound("paperTag");
            if (!descriptorMatches(entry) || !available(sheet)) return InteractionResult.FAIL;
            var hit = new BlockHitResult(context.getClickLocation(),context.getClickedFace(),
                    context.getClickedPos(),context.isInside());
            var result = place(player,context.getHand(),hit,sheet,false);
            if (ItemPowerActivation.spent(sheet)) ConceptItemGrafting.discardConsumedPower(host,entry);
            return result;
        }
        return InteractionResult.PASS;
    }

    static InteractionResult place(Player user, InteractionHand hand, BlockHitResult hit, CompoundTag state, boolean learned) {
        var level = user.level();
        String id = state.getString(learned ? "itemId" : TAG_SOURCE_ITEM_ID);
        var source = blockItem(id);
        boolean surface = surfaceItem(source);
        if (surface) {
            hit = surfaceHit(user);
            if (hit==null) return InteractionResult.FAIL;
        }
        if (source==null || ItemPowerActivation.spent(state) || PLACING.get()!=null
                || !state.getString(TAG_KEY_ID).equals(KEY+id) || user.isSpectator() || !user.isAlive()
                || !source.isEnabled(level.enabledFeatures()) || user.getCooldowns().isOnCooldown(source)
                || !level.isLoaded(hit.getBlockPos()) || !level.mayInteract(user,hit.getBlockPos())
                || !level.getWorldBorder().isWithinBounds(hit.getBlockPos())) return InteractionResult.FAIL;
        var entry = InheritanceEngine.sourceEntry(state,learned);
        if (!ItemPowerActivation.portable(entry.getCompound("itemNbt"))
                || !ItemPowerActivation.portable(entry.getCompound(CAPS))
                || !ItemPowerActivation.enterCallback(state)) return InteractionResult.FAIL;
        PLACING.set(user);
        try {
            ItemStack proxy = PlayerUniversalTraitHandler.createProxyFromEntry(entry);
            if (!proxy.is(source) || proxy.getCount()!=1) return InteractionResult.FAIL;
            int lost = state.getInt(REMOVED) & BlockMechanicManager.ALL_DROPPABLE_SEVER_BITS;
            if (lost!=0) StackData.getOrCreateTag(proxy).putInt(BlockMechanicManager.SEVERED_MASK,lost);
            // Severing placement leaves the material on the original unit, or on its own paper.
            if (state.getBoolean(IngredientPower.CUT) || IngredientPower.nativeMaterial(proxy))
                StackData.getOrCreateTag(proxy).putBoolean(IngredientPower.CUT,true);
            int slot = hand==InteractionHand.MAIN_HAND ? user.getInventory().selected : 40;
            ItemStack remainder = ItemStack.EMPTY;
            InteractionResult action;
            try (var equipment = BorrowedEquipment.open(user,slot,proxy)) {
                var context = new UseOnContext(user,hand,hit);
                if (context.getItemInHand()!=proxy) return InteractionResult.FAIL;
                // Use the stack so Forge handles adventure predicates, placement snapshots,
                // multi-block rollback and modded post-placement initialization.
                if (surface) SURFACE.set(proxy);
                action = surface && level.isClientSide ? source.use(level,user,hand).getResult()
                        // The soil's native secondary action scatters it into entities.
                        // It succeeds without changing a block and must still spend the borrowed unit.
                        : source instanceof com.abovethememe.item.AbyssalSoilItem && user.isShiftKeyDown()
                                ? proxy.useOn(context) : PlacementSnapshots.invoke(proxy,context);
                if (action==InteractionResult.FAIL) return action;
                boolean used = proxy.isEmpty() || equipment.result().isEmpty() || !equipment.result().is(source);
                if (!action.consumesAction() && !used) return InteractionResult.FAIL;
                if (!level.isClientSide && !user.getAbilities().instabuild) {
                    state.putBoolean(ItemPowerActivation.SPENT,true);
                    if (!equipment.result().isEmpty() && !equipment.result().is(source)) remainder = equipment.result().copy();
                }
            }
            if (!remainder.isEmpty()) user.getInventory().placeItemBackInInventory(remainder);
            return action.consumesAction() ? action : InteractionResult.sidedSuccess(level.isClientSide);
        } catch (RuntimeException | LinkageError unsupported) {
            warn(id,unsupported);
            return InteractionResult.FAIL;
        } finally {
            SURFACE.remove();
            PLACING.remove();
            ItemPowerActivation.leaveCallback();
        }
    }

    // The clicked face can redirect a placement (scaffolding) or change several positions
    // (doors, beds). Apply the same protection checks to every actual Forge snapshot.
    @SubscribeEvent(priority=EventPriority.HIGHEST)
    public static void checkPlacement(BlockEvent.EntityPlaceEvent event) {
        Player user = PLACING.get();
        if (user==null || event.getEntity()!=user || !(event.getLevel() instanceof ServerLevel level)) return;
        if (event instanceof BlockEvent.EntityMultiPlaceEvent multi) {
            for (var snapshot : multi.getReplacedBlockSnapshots()) {
                if (!allowed(level,user,snapshot.getPos())) { event.setCanceled(true); return; }
            }
        } else if (!allowed(level,user,event.getPos())) event.setCanceled(true);
    }

    private static boolean allowed(ServerLevel level, Player player, BlockPos pos) {
        return level.isLoaded(pos) && !level.isOutsideBuildHeight(pos)
                && level.getWorldBorder().isWithinBounds(pos) && level.mayInteract(player,pos);
    }

    private static void warn(String id, Throwable error) {
        if (WARNED.add(id)) AboveTheMemeMod.LOGGER.warn("Cannot transfer placement of {}",id,error);
    }
}
