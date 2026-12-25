package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

/** Oversized old machine papers are one-use receipts. Keep their payload in the
 * world's machine data, never in a login packet or in the client-side preview. */
public final class PaperCargo implements RuleLayer {
    private static final String KEY = "machine:retrieve";
    private static final String TICKET = "CargoTicket";
    private static final String HOST = "abovethememe:machine_cargo";

    @Override public String prefix() { return KEY; }

    /**
     * Store a complete cut or leave it untouched for the caller's drop/rollback path.
     * Inventory.add reports success when creative mode deletes an overflow stack.
     */
    static boolean storeCut(net.minecraft.world.entity.player.Player player, ItemStack sheet) {
        if (player == null || sheet.isEmpty() || sheet.getCount() > sheet.getMaxStackSize()) return false;
        var inventory = player.getInventory();
        int firstEmpty = -1;
        for (int slot = 0; slot < 36; slot++) {
            var stack = inventory.getItem(slot);
            if (stack.isEmpty()) {
                if (firstEmpty < 0 && !HudConceptHandler.isInventorySlotSevered(player, slot)) firstEmpty = slot;
            } else if (stack.is(sheet.getItem()) && stack.getCount() + sheet.getCount() <= stack.getMaxStackSize()
                    && ItemStack.matches(stack.copyWithCount(1), sheet.copyWithCount(1))
                    && !HudConceptHandler.isInventorySlotSevered(player, slot)) {
                stack.grow(sheet.getCount());
                inventory.setChanged();
                return true;
            }
        }
        if (firstEmpty < 0) return false;
        inventory.setItem(firstEmpty, sheet.copy());
        inventory.setChanged();
        return true;
    }

    public static void prepareMenu(ServerPlayer player, AbstractContainerMenu menu) {
        for (var slot : menu.slots) {
            var stack = slot.getItem();
            if (archive(player.serverLevel(),stack)) slot.setChanged();
        }
        archive(player.serverLevel(),menu.getCarried());
    }

    static boolean archive(ServerLevel level, ItemStack stack) {
        if (stack.isEmpty()) return false;
        boolean paper = stack.getItem() instanceof JsonTraitPaperItem;
        var tag = paper ? ConceptRules.data(stack) : ConceptItemGrafting.rawBlockUi(stack);
        if (tag == null || !JsonTraitPaperItem.KIND_BLOCK_UI.equals(tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND))
                || !tag.contains(JsonTraitPaperItem.TAG_UI_BE_NBT) || MachineTransfer.fits(level,stack)) return false;
        var data = store(level);
        String id = UUID.randomUUID().toString();
        data.cargo.put(id,tag.copy());
        data.setDirty();
        if (paper) ConceptRules.replace(stack,ConceptRules.data(receipt(id)));
        else {
            // The host stays usable. Only the backing inventory moves off the wire.
            tag.remove(JsonTraitPaperItem.TAG_UI_BE_NBT);
            tag.putString(HOST,id);
        }
        return true;
    }

    private static BlockUiGraftManager.BlockUiGraftSavedData store(ServerLevel level) {
        return BlockUiGraftManager.BlockUiGraftSavedData.get(level.getServer().overworld());
    }

    static boolean backed(CompoundTag tag) { return tag!=null && tag.contains(HOST); }

    static CompoundTag resolve(ServerLevel level,CompoundTag tag) {
        if (level==null || !backed(tag)) return tag;
        var stored=store(level).cargo.getCompound(tag.getString(HOST));
        return stored.isEmpty() ? null : stored;
    }

    // The container can grow after grafting. Write through to the same record
    // while it is open, including the last update when the player closes it.
    static void update(ServerLevel level, ItemStack host, CompoundTag tag, CompoundTag payload) {
        var live=resolve(level,tag);
        if (live==null || level==null && backed(tag)) return;
        live.put(JsonTraitPaperItem.TAG_UI_BE_NBT,payload.copy());
        if (level==null) return;
        if (live!=tag) store(level).setDirty();
        else if (payload.sizeInBytes()>256*1024) archive(level,host);
    }

    static void advanced(ServerLevel level, ItemStack host, CompoundTag tag) {
        if (backed(ConceptItemGrafting.rawBlockUi(host))) store(level).setDirty();
        else if (tag.sizeInBytes()>256*1024) archive(level,host);
    }

    /** Resolve a large inventory before mounting. A failed placement keeps a usable receipt. */
    static boolean place(ServerLevel level, ServerPlayer player, net.minecraft.core.BlockPos pos,
                         ItemStack paper, CompoundTag tag, boolean consumed) {
        if (!backed(tag)) return BlockUiGraftManager.graftUiPaperOntoBlock(level,player,pos,paper);
        var contents = resolve(level,tag);
        if (contents != null) {
            ConceptRules.replace(paper,contents.copy());
            if (BlockUiGraftManager.graftUiPaperOntoBlock(level,player,pos,paper)) {
                if (consumed) {
                    var data = store(level);
                    data.cargo.remove(tag.getString(HOST));
                    data.setDirty();
                }
                return true;
            }
        }
        ConceptRules.replace(paper,ConceptRules.data(detach(tag)));
        return false;
    }

    static ItemStack detach(CompoundTag tag) { return receipt(tag.getString(HOST)); }

    private static ItemStack receipt(String id) {
        var receipt = ConceptRules.paper(KEY,"封存的容器 · 取回库存","右键原方块还原，或贴给方块、自己或别人，保留里面的东西。");
        ConceptRules.write(receipt).putString(TICKET,id);
        return receipt;
    }

    @Override public boolean apply(Focus f, ItemStack paper, String suffix) {
        if (!suffix.isEmpty() || !f.block() && !(f.target() instanceof ServerPlayer)) return false;
        var data = store(f.level());
        String id = ConceptRules.data(paper).getString(TICKET);
        if (id.isEmpty() || !data.cargo.contains(id)) {
            f.actor().displayClientMessage(Component.literal("此存档中没有待取回的库存。"),true);
            return false;
        }
        var original = paper.copyWithCount(1);
        ConceptRules.replace(original,data.cargo.getCompound(id).copy());
        if (f.target() instanceof ServerPlayer recipient) {
            if (!ConceptKnifeDispatcher.canPlayerConceptAttack(f.actor(),recipient)
                    || PlayerUniversalTraitHandler.applyBlockUiToEntity(f.level(),recipient,original)==null) {
                ConceptRules.missed(f.actor(),original);
                return false;
            }
        } else if (!BlockUiGraftManager.graftUiPaperOntoBlock(f.level(),f.actor(),f.pos(),original,true)) {
            ConceptSight.tell(f.actor(),Component.literal("容器未接上 · 检查目标是否已有库存，取回纸已保留"),true);
            return false;
        }
        data.cargo.remove(id);
        data.setDirty();
        return true;
    }

    // A carried stack can be legal in a slot but too large for a custom screen
    // packet. Only the rendered thumbnail needs to cross this boundary.
    public static ItemStack thumbnail(ItemStack stack) {
        if (stack==null || stack.isEmpty()) return ItemStack.EMPTY;
        var tag=ConceptRules.data(stack);
        if (tag==null || tag.sizeInBytes()<=512*1024) return stack.copy();
        var copy=stack.copy();
        var ui=copy.getItem() instanceof JsonTraitPaperItem ? ConceptRules.data(copy) : ConceptItemGrafting.rawBlockUi(copy);
        if (ui!=null) ui.remove(JsonTraitPaperItem.TAG_UI_BE_NBT);
        var compact=ConceptRules.data(copy);
        return compact==null || compact.sizeInBytes()<=512*1024 ? copy : new ItemStack(stack.getItem(),stack.getCount());
    }

    /** The actual inventory is sent through the open menu, one slot at a time.
     * Large block updates only need the machine state and HUD, never its contents. */
    public static CompoundTag preview(CompoundTag tag) {
        if (tag == null || tag.sizeInBytes() > 512 * 1024) return new CompoundTag();
        return tag.copy();
    }
}
