package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionBook.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A paper bundle is a normal routed action. It uses the same tickets, hosts, links,
 * power and ownership rules as a single action. Only the action ledger owns the originals. */
public final class PaperAssembly implements RuleLayer {
    static final String KEY="assembly:action";
    private static final String PARTS="parts", MARK="abovethememe:assembled";

    @Override public String prefix() { return "assembly:"; }
    static boolean assembled(Action a) { return a!=null && KEY.equals(a.key()); }
    static ListTag parts(Action a) { return a.source.getList(PARTS,Tag.TAG_COMPOUND); }
    static void mark(CompoundTag tag,Action a) {
        if (assembled(a)) tag.putBoolean(MARK,true);
    }
    private static void update(CompoundTag source,ListTag parts) {
        source.put(PARTS,parts);
        source.putString(TAG_KEY_ID,KEY);
        source.putString(TAG_DISPLAY_LABEL,ReactionAction.title(parts));
        source.putUUID("revision",UUID.randomUUID());
    }
    private static ItemStack original(CompoundTag tag) {
        var sheet=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        ConceptRules.replace(sheet,tag.copy());
        return sheet;
    }

    public static boolean describe(ItemStack stack,List<Component> tooltip) {
        var tag=ConceptRules.data(stack);
        if (bundle(stack)) {
            tooltip.add(Component.literal(tag.getString(TAG_DISPLAY_LABEL)).withStyle(net.minecraft.ChatFormatting.GOLD));
            for (var line:tag.getString("abovethememe:rule_hint").split("\n"))
                tooltip.add(Component.literal(line).withStyle(net.minecraft.ChatFormatting.AQUA));
            tooltip.add(Component.literal("右键贴给目标 · 持刀可再切其中一项").withStyle(net.minecraft.ChatFormatting.GRAY));
            return true;
        }
        var kind=ReactionAction.kind(tag);
        if (kind!=null && kind.shape) tooltip.add(Component.literal("拿起此纸，右键另一张特性纸组合").withStyle(net.minecraft.ChatFormatting.AQUA));
        if (kind==ReactionAction.Kind.BOLT) tooltip.add(Component.literal("贴给鸡，下蛋时引雷").withStyle(net.minecraft.ChatFormatting.AQUA));
        return false;
    }
    private static boolean bundle(ItemStack stack) {
        var tag=ConceptRules.data(stack);
        return ActionRoutes.routed(stack) && tag!=null && tag.getBoolean(MARK);
    }
    private static boolean paper(ItemStack stack) {
        return !stack.isEmpty() && stack.getItem() instanceof JsonTraitPaperItem
                && !ConceptBladeAttachment.isAttached(stack) && !ConceptItemGrafting.hasAnyGraft(stack);
    }
    private static boolean accepts(ItemStack a,ItemStack b) {
        if (a==b || !paper(a) || !paper(b)) return false;
        var first=ReactionAction.kind(ConceptRules.data(a));
        var second=ReactionAction.kind(ConceptRules.data(b));
        if (bundle(a) || bundle(b)) return (bundle(a) || first!=null) && (bundle(b) || second!=null);
        // Leave ordinary enchantment, direction and paper-on-paper effect grafts alone.
        return first!=null && second!=null && (first.shape || second.shape
                || first!=second && first!=ReactionAction.Kind.EFFECT && second!=ReactionAction.Kind.EFFECT);
    }

    public static boolean inSlot(ItemStack paper,Slot slot,ClickAction click,Player player) {
        if (click!=ClickAction.SECONDARY || !slot.allowModification(player) || !accepts(slot.getItem(),paper)) return false;
        if (player instanceof ServerPlayer sp) {
            if (join(sp,slot.getItem(),paper)) slot.setChanged();
            sp.containerMenu.broadcastChanges();
        }
        return true;
    }
    public static boolean inHand(Player player,InteractionHand hand) {
        if (hand!=InteractionHand.MAIN_HAND || !accepts(player.getOffhandItem(),player.getMainHandItem())) return false;
        if (player instanceof ServerPlayer sp) {
            join(sp,sp.getOffhandItem(),sp.getMainHandItem());
            sp.containerMenu.broadcastChanges();
        }
        return true;
    }

    private static Action loose(ActionBook book,ItemStack stack) {
        if (!bundle(stack) || stack.getCount()!=1) return null;
        var tag=ConceptRules.data(stack);
        if (!tag.hasUUID(ActionRoutes.TICKET)) return null;
        var id=tag.getUUID(ActionRoutes.TICKET);
        Action a=book.get(id,PAPER);
        return assembled(a) && !a.busy && ConceptRules.key(stack).equals("relay:"+id) ? a : null;
    }
    private static boolean append(ListTag all,ItemStack sheet,Action existing) {
        if (existing==null) {
            if (bundle(sheet)) return false;
            all.add(ConceptRules.data(sheet).copy());
        } else for (var tag:parts(existing)) all.add(tag.copy());
        return true;
    }

    static boolean join(ServerPlayer actor,ItemStack base,ItemStack added) {
        if (!actor.isAlive() || actor.isSpectator() || !accepts(base,added)) return false;
        var book=ActionRoutes.book(actor.serverLevel());
        Action left=loose(book,base),right=loose(book,added);
        if (left!=null && right!=null && (left==right || right.supply!=null || right.settings.bits()!=0)) {
            actor.displayClientMessage(Component.literal("这张组合纸还连着其他接法，请先取回要拼入的那一项。"),true);
            return false;
        }
        var tags=new ListTag();
        if (!append(tags,base,left) || !append(tags,added,right)) return false;
        if (!ReactionAction.compatible(tags)) {
            actor.displayClientMessage(Component.literal("尚缺动作，或同一项已接入。两张纸都已保留。"),true);
            return false;
        }
        // Turn a held process into a detached one-shot breath only after validating the whole join.
        for (int i=0;i<tags.size();i++) {
            var tag=tags.getCompound(i);
            if (!"process:death".equals(tag.getString(TAG_KEY_ID))) continue;
            var detached=ProcessCuts.releaseDeath(actor,tag);
            if (detached.isEmpty()) {
                actor.displayClientMessage(Component.literal("等原生物被截在最后一息，再在它身边拼纸。"),true);
                return false;
            }
            tags.set(i,ConceptRules.data(detached).copy());
        }
        var retained=left!=null ? base : right!=null ? added : null;
        var source=new CompoundTag();
        update(source,tags);
        UUID id;
        if (retained==null) id=book.put(source,new ActionSettings(0),PAPER);
        else {
            var keep=left!=null ? left : right;
            update(keep.source,tags);
            id=book.transfer(ConceptRules.data(retained).getUUID(ActionRoutes.TICKET),PAPER,PAPER);
            if (left!=null && right!=null) book.remove(ConceptRules.data(added).getUUID(ActionRoutes.TICKET));
        }
        var result=ActionRoutes.sheet(book,id);
        added.shrink(1);
        if (base.getCount()==1) ConceptRules.replace(base,ConceptRules.data(result).copy());
        else {
            base.shrink(1);
            ConceptKnifeDispatcher.giveOrDrop(actor.serverLevel(),actor,actor,result);
        }
        actor.getInventory().setChanged();
        return true;
    }

    /** Channeling is already an extractable enchantment. A chicken supplies the event. */
    public static boolean channel(ItemStack paper,Player player,LivingEntity target) {
        if (!(target instanceof Chicken) || ReactionAction.kind(ConceptRules.data(paper))!=ReactionAction.Kind.BOLT
                || !paper(paper)) return false;
        if (player instanceof ServerPlayer sp) {
            var f=ConceptRules.entity(sp,target);
            if (ActionRoutes.ticket(f)!=null || !target.isAlive() || sp.isSpectator()) return false;
            var tags=new ListTag();
            tags.add(ConceptRules.data(paper).copy());
            var source=new CompoundTag();
            update(source,tags);
            var book=ActionRoutes.book(f.level());
            var id=book.put(source,new ActionSettings(0),PAPER);
            if (!ActionRoutes.bind(book,id,PAPER,target)) { book.remove(id); return false; }
            paper.shrink(1);
            sp.getInventory().setChanged();
        }
        return true;
    }

    private static String key(Action a,int index) { return a.source.getUUID("revision")+"/"+index; }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        var id=ActionRoutes.ticket(f);
        if (id==null) return;
        var a=ActionRoutes.book(f.level()).get(id,ActionRoutes.host(f));
        if (!assembled(a) || a.busy) return;
        var tags=parts(a);
        for (int i=0;i<tags.size();i++) {
            String name=ReactionAction.name(tags.getCompound(i));
            row(rows,key(a,i),"[再切] "+name,tags.size()==1 ? "取回最后一张原纸，断开此动作。"
                    : "只取回这一张。其余部分留在原处。\n"+a.title());
        }
    }
    @Override public ItemStack cut(Focus f,String key) {
        var book=ActionRoutes.book(f.level());
        var id=ActionRoutes.ticket(f);
        var a=book.get(id,ActionRoutes.host(f));
        if (!assembled(a) || a.busy || f.item() && f.stack().getCount()!=1) return ItemStack.EMPTY;
        var tags=parts(a);
        for (int i=0;i<tags.size();i++) {
            if (!key.equals(key(a,i))) continue;
            var result=original(tags.getCompound(i));
            if (tags.size()==1) {
                if (a.host.equals(PAPER)) {
                    book.remove(id);
                    f.stack().shrink(1);
                    return result;
                }
                var whole=new ActionRoutes().cut(f,"take/"+id);
                if (whole.isEmpty()) return ItemStack.EMPTY;
                book.remove(ConceptRules.data(whole).getUUID(ActionRoutes.TICKET));
            } else {
                tags.remove(i);
                if (a.host.equals(PAPER) && tags.size()==1 && a.supply==null && a.settings.bits()==0) {
                    ConceptRules.replace(f.stack(),tags.getCompound(0).copy());
                    book.remove(id);
                } else {
                    update(a.source,tags);
                    if (a.host.equals(PAPER)) {
                        var next=book.transfer(id,PAPER,PAPER);
                        ConceptRules.replace(f.stack(),ConceptRules.data(ActionRoutes.sheet(book,next)).copy());
                    }
                    if (a.host.equals(LIVING)) ActionRoutes.sync((LivingEntity)f.target(),id,a);
                    book.dirty();
                }
            }
            return result;
        }
        return ItemStack.EMPTY;
    }

    static void unpack(Focus f,Action a) {
        var tags=parts(a);
        ConceptRules.replace(f.stack(),tags.getCompound(0).copy());
        for (int i=1;i<tags.size();i++) ConceptKnifeDispatcher.giveOrDrop(f.level(),f.actor(),f.actor(),original(tags.getCompound(i)));
    }

    static void spent(Action a) {
        if (parts(a).isEmpty()) a.source.putBoolean(ItemPowerActivation.SPENT,true);
        else update(a.source,parts(a));
    }
}
