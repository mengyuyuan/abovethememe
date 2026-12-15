package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.phys.BlockHitResult;

/** Only the public tool operation moves. Run the standard useOn with the
 * actual recipient in the context, inside the loader's placement transaction. */
public final class ToolWork {
    private static final ThreadLocal<ItemStack> ACTIVE=new ThreadLocal<>();

    private ToolWork() {}

    static boolean nativeAction(ItemStack stack,Part part) {
        if (stack.isEmpty()) return false;
        try {
            // Ask the item's own hook. Asking the stack would offer installed actions a second time.
            return ToolWorkHooks.supports(stack.copy(),part.name);
        } catch (RuntimeException | LinkageError incompatible) { return false; }
    }

    private static boolean grants(CompoundTag data,Part part) {
        if (data==null || part==null) return false;
        for (var key:data.getAllKeys())
            if (key.startsWith(part.prefix) && ItemPowerActivation.source(data.getCompound(key))!=null) return true;
        return false;
    }

    private static boolean actions(CompoundTag data) {
        if (data==null) return false;
        for (var key:data.getAllKeys()) {
            var part=Part.parse(key);
            if (part!=null && part.action() && ItemPowerActivation.source(data.getCompound(key))!=null) return true;
        }
        return false;
    }

    public static boolean installed(ItemStack host) { return actions(MiningGrants.on(host)); }

    /** Null leaves existing native and whole-tool behavior untouched. */
    public static Boolean override(ItemStack host,String name) {
        var part=Part.action(name);
        if (grants(MiningGrants.on(host),part)) return true;
        if (part!=null && part.missing(host)) return false;
        if (ACTIVE.get()==host && (part!=null || "shovel_douse".equals(name))) return false;
        return null;
    }

    // Blocks and other listeners can override getToolModifiedState before the
    // loader's usual canPerformAction check. Exclude unrelated branches here too.
    static boolean deny(ItemStack host,String name) {
        return Boolean.FALSE.equals(override(host,name));
    }

    public static boolean blocked(ItemStack host) {
        return ItemMechanicInspector.isSpecialSevered(host) || PlacementPower.cut(host);
    }

    public static InteractionResult held(UseOnContext context) {
        var host=context.getItemInHand();
        var grants=MiningGrants.on(host);
        var player=context.getPlayer();
        if (grants==null || player==null || player.isSpectator() || ACTIVE.get()!=null
                || host.getItem() instanceof BlockItem && player.isShiftKeyDown() && !blocked(host))
            return InteractionResult.PASS;
        // One native callback per family, even if more than one branch was transferred.
        // A usable native axe/hoe/shovel already reads its extra actions from the stack.
        boolean disabled=blocked(host);
        // A borrowed axe or hoe runs inside the host's useOn callback.
        // Keep its sounds and effects off the host's native recording.
        var outer=UseEmissions.suspend();
        ACTIVE.set(host);
        try {
            if ((disabled || !(host.getItem() instanceof AxeItem))
                    && (grants(grants,Part.STRIP) || grants(grants,Part.SCRAPE) || grants(grants,Part.WAX))) {
                var result=Items.IRON_AXE.useOn(context);
                if (result!=InteractionResult.PASS) return result;
            }
            if ((disabled || !(host.getItem() instanceof ShovelItem)) && grants(grants,Part.PATH)
                    // In 1.20 the douse branch does not query a ToolAction.
                    && !(context.getLevel().getBlockState(context.getClickedPos()).getBlock() instanceof CampfireBlock)) {
                var result=Items.IRON_SHOVEL.useOn(context);
                if (result!=InteractionResult.PASS) return result;
            }
            if ((disabled || !(host.getItem() instanceof HoeItem)) && grants(grants,Part.TILL))
                return Items.IRON_HOE.useOn(context);
            return InteractionResult.PASS;
        } finally {
            ACTIVE.remove();
            UseEmissions.resume(outer);
        }
    }

    public static boolean available(Player player) {
        return ACTIVE.get()==null && actions(MiningGrants.active(player));
    }

    /** A personal or borrowed operation only runs after the hand and block pass.
     * It must never wear an unrelated held item or insert a tool into an empty slot. */
    static InteractionResult borrowed(UseOnContext context) {
        var player=context.getPlayer();
        if (ACTIVE.get()!=null || player==null || context.getHand()!=InteractionHand.MAIN_HAND
                || BorrowedEquipment.current(player,player.getInventory().selected)!=null) return InteractionResult.PASS;
        var grants=MiningGrants.active(player);
        if (!actions(grants)) return InteractionResult.PASS;
        var view=MiningGrants.actionView(grants);
        var hit=new BlockHitResult(context.getClickLocation(),context.getClickedFace(),context.getClickedPos(),context.isInside());
        try (var equipment=BorrowedEquipment.open(player,player.getInventory().selected,view)) {
            return view.useOn(new UseOnContext(player,InteractionHand.MAIN_HAND,hit));
        }
    }
}
