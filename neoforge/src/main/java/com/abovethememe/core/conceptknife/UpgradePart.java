package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Upgrade identity is scoped to the machine or recipe that accepts it. */
public final class UpgradePart {
    private UpgradePart() {}
    public static final String KEY="upgrade_part:";
    static final String CUT="abovethememe:upgrade_part_cut";
    static final String LEARNED="abovethememe:upgrade_parts";
    private static final NativeItemSource SOURCE=new NativeItemSource(KEY,s->!s.isEmpty());

    private enum Receiver { FURNACE, WAND, SMITH }
    private static final ClassValue<Receiver> RECEIVERS=new ClassValue<>() {
        protected Receiver computeValue(Class<?> type) {
            if (inherits(type,"ironfurnaces.items.augments.ItemAugment")) return Receiver.FURNACE;
            if (inherits(type,"thetadev.constructionwand.api.IWandUpgrade")) return Receiver.WAND;
            return Receiver.SMITH;
        }
        private boolean inherits(Class<?> type,String contract) {
            if (type==null) return false;
            if (contract.equals(type.getName())) return true;
            for (Class<?> face:type.getInterfaces()) if (inherits(face,contract)) return true;
            return inherits(type.getSuperclass(),contract);
        }
    };

    public static boolean wand(ItemStack item) {
        return !item.isEmpty() && RECEIVERS.get(item.getItem().getClass())==Receiver.WAND;
    }

    private static boolean accepted(ItemStack stack) {
        if (stack.isEmpty()) return false;
        if (RECEIVERS.get(stack.getItem().getClass())!=Receiver.SMITH) return true;
        var server=net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server==null || !server.isSameThread()) return false;
        // Honor the current datapacks, including tag-based templates and plain items.
        for (var recipe:server.getRecipeManager().getAllRecipesFor(net.minecraft.world.item.crafting.RecipeType.SMITHING)) {
            try {
                if (recipe.value().isTemplateIngredient(stack)) return true;
            } catch (RuntimeException | LinkageError ignored) { /* unsupported recipe */ }
        }
        return false;
    }

    public static boolean cut(ItemStack stack) {
        return stack!=null && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(CUT);
    }
    public static boolean has(ItemStack stack) { return SOURCE.has(stack); }
    public static boolean paper(CompoundTag tag) { return SOURCE.paper(tag); }
    static boolean matches(CompoundTag row) { return SOURCE.matches(row); }
    static CompoundTag sanitize(CompoundTag tag) { return SOURCE.sanitize(tag); }
    public static ItemStack proxy(CompoundTag tag) { return SOURCE.proxy(tag); }

    public static ItemStack effective(ItemStack physical) {
        if (physical==null || physical.isEmpty() || !StackData.hasTag(physical)) return physical;
        var row=SOURCE.row(physical);
        if (row!=null) return physical.getCount()==1 && matches(row) ? proxy(row.getCompound("paperTag")) : ItemStack.EMPTY;
        return cut(physical) ? ItemStack.EMPTY : physical;
    }

    /** Consume just the installed component, leaving all unrelated traits on the returned carrier. */
    public static ItemStack remainder(ItemStack host) {
        if (!has(host) || host.getCount()!=1 || effective(host).isEmpty()) return ItemStack.EMPTY;
        var copy=host.copy();
        ConceptItemGrafting.discardConsumedPower(copy,SOURCE.row(copy));
        if (StackData.getTag(copy)!=null && StackData.getTag(copy).isEmpty()) StackData.setTag(copy, null);
        return has(copy) ? ItemStack.EMPTY : copy;
    }

    static boolean canAttach(ItemStack target,CompoundTag tag) {
        if (target.getCount()!=1 || has(target) || ConceptItemGrafting.getGraftedTraitsTag(target).size()>=64) return false;
        var part=proxy(tag);
        var server=net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return !part.isEmpty() && (server==null || !server.isSameThread() || accepted(part));
    }
    private static String use(ItemStack part) {
        return switch(RECEIVERS.get(part.getItem().getClass())) {
            case FURNACE -> "铁炉升级槽 · 卸下返还带组件的物品";
            case WAND -> "与建筑之杖合成 · 消耗核心，返还宿主";
            case SMITH -> "锻造台模板槽 · 消耗模板，返还宿主";
        };
    }
    /** Vanilla and several mods give every template the same display name.
     * On the client, ask the original item for its localized upgrade subtitle. */
    public static Component name(ItemStack part) {
        if (part.isEmpty()) return Component.literal("来源未加载");
        var normal=part.getHoverName();
        if (RECEIVERS.get(part.getItem().getClass())!=Receiver.SMITH) return normal;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(part.getItem());
        if (id==null || !id.getPath().contains("template")) return normal;
        try {
            var lines=new java.util.ArrayList<Component>();
            part.getItem().appendHoverText(part,null,lines,net.minecraft.world.item.TooltipFlag.Default.NORMAL);
            if (!lines.isEmpty()) {
                String title=lines.get(0).getString().strip();
                if (!title.isEmpty() && title.length()<=80 && !title.equals(normal.getString()))
                    return Component.literal(title);
            }
        } catch (RuntimeException | LinkageError ignored) { /* mod may require a client world */ }
        return normal.copy().append(" · "+id.getPath());
    }

    public static String hint(CompoundTag data) {
        var source=proxy(data);
        return source.isEmpty() ? "来源未加载 · 可以切回" : use(source)+"\n副手概念刀，主手单件物品，潜行右键移植";
    }

    static void describe(ItemStack stack,List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        if (has(stack) || !cut(stack) && (!canCut(stack) || !accepted(stack))) return;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id==null) return;
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,KEY+id,
                "[升级组件] "+stack.getHoverName().getString(),use(stack),cut(stack),id.toString()));
    }
    private static boolean canCut(ItemStack stack) {
        return !cut(stack) && !has(stack) && !ConceptItemGrafting.hasAnyGraft(stack)
                && !ConceptBladeAttachment.isAttached(stack) && !ItemMechanicInspector.hasAnySeveredModification(stack)
                && InheritanceEngine.canTransfer(stack);
    }
    static ItemStack sever(ItemStack donor,String key) {
        if (donor.getCount()!=1 || !canCut(donor) || !accepted(donor)) return ItemStack.EMPTY;
        try {
            var sheet=SOURCE.capture(donor,key,"升级组件");
            if (sheet.isEmpty() || proxy(StackData.getTag(sheet)).isEmpty()) return ItemStack.EMPTY;
            StackData.getOrCreateTag(donor).putBoolean(CUT,true);
            return sheet;
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.warn("Cannot transfer upgrade part {}",key,ex);
            return ItemStack.EMPTY;
        }
    }

    static ListTag learned(LivingEntity target) {
        return target.getPersistentData().getList(LEARNED,Tag.TAG_COMPOUND);
    }
    static Component learn(LivingEntity target,ItemStack sheet) {
        var clean=sanitize(StackData.getTag(sheet));
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || !accepted(proxy(clean)) || ConceptItemGrafting.hasAnyGraft(sheet)) return null;
        var list=learned(target);
        String key=clean.getString(TAG_KEY_ID);
        if (list.size()>=32 || cap.getBorrowedSkillKeys().contains(key)) return null;
        list.add(clean);
        target.getPersistentData().put(LEARNED,list);
        cap.addBorrowedSkillKey(key);
        SeveredCapabilityProvider.syncToPersistentData(target,cap);
        ConceptKnifeDispatcher.syncSever(target);
        return Component.literal(clean.getString(TAG_DISPLAY_LABEL));
    }

    public static ItemStack take(LivingEntity target,String key) {
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || !cap.getBorrowedSkillKeys().contains(key)) return ItemStack.EMPTY;
        var list=learned(target);
        for (int i=0;i<list.size();i++) {
            var tag=list.getCompound(i);
            if (!key.equals(tag.getString(TAG_KEY_ID))) continue;
            var clean=sanitize(tag);
            if (clean.isEmpty()) return ItemStack.EMPTY;
            var paper=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
            StackData.setTag(paper, clean);
            list.remove(i);
            if (list.isEmpty()) target.getPersistentData().remove(LEARNED);
            cap.removeBorrowedSkillKey(key);
            SeveredCapabilityProvider.syncToPersistentData(target,cap);
            ConceptKnifeDispatcher.syncSever(target);
            return paper;
        }
        return ItemStack.EMPTY;
    }
}
