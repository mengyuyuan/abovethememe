package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionBook.*;
import static com.abovethememe.core.conceptknife.ActionSettings.BOUND;
import static com.abovethememe.core.conceptknife.ActionSettings.CUSTODY;
import static com.abovethememe.core.conceptknife.ActionSettings.PARASITE;
import static com.abovethememe.core.conceptknife.ActionSettings.PERMANENT;

/** Only terminal item loss changes ownership. Pickups, unloads, meals and manual cuts
 * have separate lifecycles. A waiting action cannot be cast or used as a paper. */
public final class ActionCustody {
    private static final String ANCHOR="abovethememe:original_tool", SOURCE="abovethememe:power_origin";
    private static final int RANGE=8;
    private ActionCustody() {}

    static void identify(ItemStack original,ItemStack paper) {
        var id=UUID.randomUUID();
        WaveCues.transferred(original);
        ConceptRules.write(original).putUUID(ANCHOR,id);
        ConceptRules.write(paper).putUUID(SOURCE,id);
    }
    static void copyOrigin(CompoundTag paper,CompoundTag clean) {
        if (paper.hasUUID(SOURCE)) clean.putUUID(SOURCE,paper.getUUID(SOURCE));
        ItemReturn.copySpecialOrigin(paper,clean);
    }
    static void reissue(CompoundTag entry,ItemStack sheet) {
        if (entry.hasUUID(SOURCE)) ConceptRules.write(sheet).putUUID(SOURCE,entry.getUUID(SOURCE));
        CutOrigin.passOn(sheet,entry.getCompound(CutOrigin.ROOT));
    }
    static boolean legacyMatch(ItemStack stack,CompoundTag paper) {
        var id=anchor(stack);
        return id!=null && paper.hasUUID(SOURCE) && id.equals(paper.getUUID(SOURCE))
                && paper.getString(com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID).startsWith("item_power:")
                && stack.getItem()==ItemPowerActivation.source(paper);
    }
    static void restored(CompoundTag stack) {
        stack.remove(ANCHOR);
    }
    static UUID origin(Action a) { return a.source.hasUUID(SOURCE) ? a.source.getUUID(SOURCE) : null; }
    private static UUID anchor(ItemStack stack) {
        var tag=ConceptRules.data(stack);
        return tag!=null && tag.hasUUID(ANCHOR) ? tag.getUUID(ANCHOR) : null;
    }
    static boolean matches(Action a,ItemStack stack) {
        var id=anchor(stack);
        return id!=null && id.equals(origin(a)) && stack.getItem()==ItemPowerActivation.source(a.source);
    }

    static void clearOrigin(Action a) {
        a.source.remove(SOURCE);
        a.source.remove(CutOrigin.ROOT);
        if (a.settings.custody()==BOUND) a.settings=a.settings.with(CUSTODY,PERMANENT);
    }

    static void status(RuleLayer.Focus f,java.util.List<TraitEntry> rows) {
        var original=anchor(f.stack());
        if (original==null) return;
        var book=ActionRoutes.book(f.level());
        var a=book.fromOrigin(original);
        String state;
        String detail;
        if (a==null) {
            if (!book.spent(original)) return;
            state="已用尽";
            detail="本次能力已经结算。";
        } else {
            state=switch (a.host) {
                case ActionInheritance.WAITING -> "待领 · 指定继承";
                case RETURN -> "待归还原件";
                case REFUND -> "待领 · 回收纸";
                case PAPER -> "仍在特性纸上";
                case BLOCK -> "已转交方块";
                case LIVING -> "已转交生物";
                default -> "已转交物品";
            };
            detail=ActionRoutes.preview(a,f.level().getGameTime());
        }
        rows.add(new TraitEntry(OpenTraitSeverScreenPacket.KIND_RULE,0,"relay:status","[原件] "+state,detail,true));
    }

    public record Loss(UUID ticket,UUID original) {}
    /** Capture before durability code empties the stack. No snapshot for ordinary items. */
    public static Loss watch(ItemStack stack) {
        if (stack.isEmpty()) return null;
        var tag=ConceptRules.data(stack);
        if (tag==null || !tag.hasUUID(ActionRoutes.TICKET) && !tag.hasUUID(ANCHOR)) return null;
        return new Loss(tag.hasUUID(ActionRoutes.TICKET) ? tag.getUUID(ActionRoutes.TICKET) : null,anchor(stack));
    }

    public static void destroyed(Entity carrier,Loss loss) {
        if (loss==null || !(carrier.level() instanceof ServerLevel level)) return;
        var book=ActionRoutes.book(level);
        if (loss.original()!=null) {
            book.broken(loss.original());
            for (var id:book.pending(loss.original())) {
                var a=book.get(id,RETURN);
                if (a!=null) refund(book,id,a,carrier);
            }
        }
        var id=loss.ticket();
        if (id==null) return;
        var a=book.get(id,ITEM);
        if (a==null || a.busy) return;
        Entity owner=carrier instanceof ItemEntity drop ? drop.getOwner() : carrier;
        if (owner instanceof ServerPlayer player) a.recipient=player.getUUID();
        if (ItemPowerActivation.spent(a.source)) {
            book.consume(id);
            return;
        }
        if (a.settings.custody()==PARASITE && migrate(level,carrier,book,id,a)) return;
        if (a.settings.custody()==BOUND && origin(a)!=null && !book.brokenOrigin(origin(a))) {
            book.transfer(id,ITEM,RETURN);
            return;
        }
        refund(book,id,a,carrier);
    }

    private static void refund(ActionBook book,UUID id,Action a,Entity carrier) {
        if (a.recipient!=null) {
            book.transfer(id,a.host,REFUND);
        } else {
            // Pre-upgrade items can lack both an owner and an installer.
            var next=book.transfer(id,a.host,PAPER);
            carrier.spawnAtLocation(ActionRoutes.sheet(book,next));
        }
    }

    private static boolean fits(ItemStack tool,int filter) {
        if (tool.getCount()!=1 || watch(tool)!=null || ConceptBladeAttachment.isConceptBlade(tool)) return false;
        return switch (filter) {
            case 1 -> tool.is(ItemTags.PICKAXES);
            case 2 -> tool.is(ItemTags.AXES);
            case 3 -> tool.is(ItemTags.SHOVELS);
            default -> tool.is(ItemTags.PICKAXES) || tool.is(ItemTags.AXES) || tool.is(ItemTags.SHOVELS)
                    || tool.is(ItemTags.HOES) || tool.getItem() instanceof net.minecraft.world.item.DiggerItem;
        };
    }

    private static ItemStack candidate(Entity entity,int filter) {
        if (entity instanceof ItemEntity drop) return fits(drop.getItem(),filter) ? drop.getItem() : ItemStack.EMPTY;
        if (entity instanceof LivingEntity holder) {
            for (var stack:holder.getHandSlots()) if (fits(stack,filter)) return stack;
            if (holder instanceof ServerPlayer player)
                for (var stack:player.getInventory().items) if (fits(stack,filter)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static boolean migrate(ServerLevel level,Entity carrier,ActionBook book,UUID id,Action a) {
        int filter=a.settings.filter();
        Entity chosen=carrier;
        ItemStack tool=carrier instanceof LivingEntity ? candidate(carrier,filter) : ItemStack.EMPTY;
        if (tool.isEmpty()) {
            double nearest=RANGE*RANGE;
            for (var entity:level.getEntities(carrier,carrier.getBoundingBox().inflate(RANGE),
                    e->(e instanceof LivingEntity || e instanceof ItemEntity) && e.isAlive() && !e.isSpectator())) {
                double distance=carrier.distanceToSqr(entity);
                if (distance>nearest) continue;
                var stack=candidate(entity,filter);
                if (stack.isEmpty()) continue;
                nearest=distance;
                tool=stack;
                chosen=entity;
            }
        }
        if (tool.isEmpty()) return false;
        // Consume the hop, never the action's remaining wear, supply or cooldown.
        a.settings=a.settings.with(CUSTODY,PERMANENT);
        if (chosen instanceof ServerPlayer player) a.recipient=player.getUUID();
        var next=book.transfer(id,ITEM,ITEM);
        if (chosen instanceof ItemEntity drop) {
            var copy=tool.copy();
            ConceptRules.write(copy).putUUID(ActionRoutes.TICKET,next);
            drop.setItem(copy);
        } else {
            ConceptRules.write(tool).putUUID(ActionRoutes.TICKET,next);
            if (chosen instanceof ServerPlayer player) player.getInventory().setChanged();
        }
        return true;
    }

    /** Scan only while something is outstanding. No chunk tickets or offline player file edits. */
    static void tick(ServerLevel level) {
        if (level.getGameTime()%10!=0 || level.players().isEmpty()) return;
        var book=ActionRoutes.book(level);
        if (!book.waiting()) return;
        for (var player:level.players()) if (player.isAlive()) collect(book,player);
    }

    static void collect(ActionBook book,ServerPlayer player) {
        var inv=player.getInventory();
        for (var id:book.pending(player.getUUID())) {
            if (book.get(id,ActionInheritance.WAITING)!=null) {
                ActionInheritance.deliver(book,player,id);
                continue;
            }
            int slot=inv.getFreeSlot();
            // A later inheritance can still go directly to the player without an inventory slot.
            if (slot<0) continue;
            var next=book.transfer(id,REFUND,PAPER);
            if (next==null) continue;
            inv.setItem(slot,ActionRoutes.sheet(book,next));
            inv.setChanged();
        }
        for (int i=0;book.waiting() && i<inv.getContainerSize();i++)
            if (giveBack(book,inv.getItem(i))) inv.setChanged();
    }

    public static void dropped(ItemEntity drop) {
        if (drop.tickCount%10!=0 || !(drop.level() instanceof ServerLevel level) || anchor(drop.getItem())==null) return;
        var book=ActionRoutes.book(level);
        if (!book.waiting()) return;
        var copy=drop.getItem().copy();
        if (giveBack(book,copy)) drop.setItem(copy);
    }

    private static boolean giveBack(ActionBook book,ItemStack stack) {
        if (stack.getCount()!=1) return false;
        var original=anchor(stack);
        if (original==null) return false;
        for (var id:book.pending(original)) {
            var a=book.get(id,RETURN);
            if (a==null || !matches(a,stack)) continue;
            if (a.supply!=null && !a.supply.loose()) {
                if (ConceptRules.data(stack).hasUUID(ActionRoutes.TICKET)) return false;
                ConceptRules.write(stack).putUUID(ActionRoutes.TICKET,book.transfer(id,RETURN,ITEM));
            } else {
                var paper=ConceptRules.paper(a.key(),a.title(),"");
                ConceptRules.replace(paper,a.source.copy());
                if (!ConceptItemGrafting.graftTraitOntoItem(stack,paper)) return false;
                book.remove(id);
            }
            return true;
        }
        return false;
    }
}
