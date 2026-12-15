package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import javax.annotation.Nullable;

/**
 * A dig has many predictions, at most one start, and at most one survival mine callback.
 * Probing uses isolated stacks. Only a newly resolved, still installed source matching the
 * selected paper by identity can receive a mutating callback.
 */
public final class BorrowedMining {
    private final Player player;
    private final BlockState state;
    private final ItemStack hand;
    private ItemStack selected = ItemStack.EMPTY;
    private CompoundTag paper;
    private BlockPos at;
    private boolean starting, invoked;
    private ItemStack loot;

    private BorrowedMining(Player player, BlockState state) {
        this.player = player;
        this.state = state;
        this.hand = player.getMainHandItem();
    }

    static @Nullable BorrowedMining find(Player player, BlockState state) {
        if (player.level() == null || state.isAir() || player.isSpectator()
                || BorrowedEquipment.current(player,player.getInventory().selected) != null
                || ConceptItemGrafting.isInItemPowerProxy()) return null;
        var query = new BorrowedMining(player,state);
        BorrowedItemCallbacks.tool(player,query);
        return query.selected.isEmpty() ? null : query;
    }

    /** Vanilla reads both Inventory.items[selected] and getMainHandItem in getDigSpeed.
     * Only the read-only calculations see the tool and the hand's extra enchantments. */
    public static @Nullable BorrowedEquipment view(Player player, BlockState state) {
        return view(player,state,true);
    }

    private static @Nullable BorrowedEquipment view(Player player,BlockState state,boolean ratings) {
        if (BorrowedEquipment.current(player,player.getInventory().selected)!=null
                || ConceptItemGrafting.isInItemPowerProxy()) return null;
        var hand=player.getMainHandItem();
        var query=find(player,state);
        var proxy=query!=null ? query.selected : ConceptItemGrafting.hasGraftedItemPower(hand)
                ? ConceptItemGrafting.graftedTool(hand,state) : ItemStack.EMPTY;
        if (!proxy.isEmpty()) proxy=EnchantmentInheritance.combine(proxy,hand);
        if (ratings && !player.isSpectator()) proxy=MiningGrants.view(player,hand,proxy);
        return proxy.isEmpty() ? null : BorrowedEquipment.open(player,player.getInventory().selected,proxy);
    }

    public static ItemStack experience(Player player, BlockState state, ItemStack hand) {
        if (player == null || state == null) return hand;
        try (var view = view(player,state,false)) {
            return EnchantmentInheritance.tool(player,view == null ? hand : view.result(),false);
        }
    }

    boolean probing() { return at == null; }
    boolean accepts(CompoundTag candidate) { return probing() || candidate == paper; }

    void consider(@Nullable CompoundTag candidate, ItemStack stack) {
        if (stack.isEmpty() || stack.isDamageableItem() && stack.getDamageValue() >= stack.getMaxDamage()) return;
        if (!ConceptItemGrafting.betterTool(stack,selected.isEmpty() ? hand : selected,state)) return;
        selected = stack;
        paper = candidate;
    }

    boolean start(BlockPos pos) {
        if (!ItemCallbacks.startBreak(selected.getItem())) return false;
        at = pos;
        starting = true;
        if (player.level().isClientSide) {
            try (var equipment = BorrowedEquipment.open(player,player.getInventory().selected,selected)) {
                return invoke(selected);
            } catch (RuntimeException | LinkageError incompatible) {
                AboveTheMemeMod.LOGGER.warn("Cannot predict borrowed tool start for {}",selected.getItem(),incompatible);
                return false;
            }
        }
        return BorrowedItemCallbacks.tool(player,this);
    }

    public static boolean clientStart(Player player, BlockPos pos) {
        var tool = find(player,player.level().getBlockState(pos));
        return tool != null && tool.start(pos);
    }

    boolean mine(BlockPos pos, BlockState original) {
        if (state != original || player.getMainHandItem() != hand) return false;
        at = pos;
        starting = false;
        invoked = false;
        BorrowedItemCallbacks.tool(player,this);
        return invoked;
    }

    boolean invoke(ItemStack stack) {
        if (!stack.is(selected.getItem())) return false;
        if (starting) return !UseEmissions.gesture(stack,player,UseEmissions.Gesture.CHECK,null,at,
                    ()->stack.getItem().canAttackBlock(player.level().getBlockState(at),player.level(),at,player));
        invoked = true;
        loot = EnchantmentInheritance.combine(stack.copy(),hand);
        ToolCargo.mine(stack,player.level(),state,at,player);
        return false;
    }

    ItemStack lootTool() { return loot; }
}
