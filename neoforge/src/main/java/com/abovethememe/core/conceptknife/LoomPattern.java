package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BannerPatternItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerPattern;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A pattern is a live tag of banner patterns, not a frozen texture or a recipe input.
 * Only a loom's template checks see the borrowed identity. */
public final class LoomPattern {
    private LoomPattern() {}
    public static final String KEY="loom_pattern:";
    static final String CUT="abovethememe:loom_pattern_cut";
    static final String LEARNED="abovethememe:loom_patterns";
    private static final NativeItemSource SOURCE=new NativeItemSource(KEY,s->s.getItem() instanceof BannerPatternItem);
    private static final int LIMIT=64;

    public static boolean cut(ItemStack stack) {
        return stack!=null && StackData.hasTag(stack) && StackData.getTag(stack).getBoolean(CUT);
    }
    public static boolean paper(CompoundTag tag) { return SOURCE.paper(tag); }
    static CompoundTag sanitize(CompoundTag tag) { return SOURCE.sanitize(tag); }
    static boolean matches(CompoundTag row) { return SOURCE.matches(row); }
    public static boolean has(ItemStack host) { return SOURCE.has(host); }
    public static ItemStack preview(ItemStack host) { return SOURCE.preview(host); }
    static boolean supports(CompoundTag tag) {
        return available(SOURCE.proxy(tag).getItem());
    }
    private static boolean available(Item item) {
        return item instanceof BannerPatternItem source && com.abovethememe.port.Port.registries().registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN).getTag(source.getBannerPattern())
                .map(patterns->patterns.size()>0).orElse(false);
    }
    public static Item inLoom(ItemStack stack,Item actual) {
        if (!StackData.hasTag(stack)) return actual;
        if (has(stack)) return preview(stack).getItem();
        return cut(stack) ? Items.AIR : actual;
    }
    static boolean canAttach(ItemStack host,CompoundTag tag) {
        return !has(host) && ConceptItemGrafting.getGraftedTraitsTag(host).size()<64 && supports(tag);
    }
    public static Component name(String id) {
        var key=ResourceLocation.tryParse(id);
        if (key!=null && net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(key).orElse(null) instanceof BannerPatternItem item) {
            var text=item.getDisplayName();
            if (!text.getString().equals(item.getDescriptionId()+".desc")) return text;
        }
        return Component.literal(id);
    }

    static String hint(CompoundTag tag) {
        return !supports(tag) ? "图案或模组未加载 · 可以切回"
                : "将宿主放入织布机的图案槽 · 可反复使用\n切回后恢复宿主自己的图案";
    }
    static void describe(ItemStack stack,List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        if (!(stack.getItem() instanceof BannerPatternItem) || has(stack)) return;
        var id=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        if (id==null || !cut(stack) && (!available(stack.getItem()) || !InheritanceEngine.canTransfer(stack))) return;
        entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0,KEY+id,"[织布图案] "+stack.getHoverName().getString(),
                "转移织布机模板 · 保留原图案、染色和叠层规则\n贴物品后放入图案槽，赋给自己后空槽也能选",
                cut(stack),id.toString()));
    }
    static ItemStack sever(ItemStack donor,String key) {
        if (cut(donor) || has(donor) || !available(donor.getItem())) return ItemStack.EMPTY;
        try {
            var sheet=SOURCE.capture(donor,key,"织布图案");
            if (!sheet.isEmpty()) StackData.getOrCreateTag(donor).putBoolean(CUT,true);
            return sheet;
        } catch (RuntimeException | LinkageError ex) {
            AboveTheMemeMod.LOGGER.warn("Cannot transfer loom pattern {}",key,ex);
            return ItemStack.EMPTY;
        }
    }

    public static ListTag learned(LivingEntity target) {
        return target.getPersistentData().getList(LEARNED,Tag.TAG_COMPOUND);
    }

    static Component learn(LivingEntity target,ItemStack sheet) {
        var clean=sanitize(StackData.getTag(sheet));
        var cap=SeveredCapabilityProvider.get(target).orElse(null);
        if (cap==null || !supports(clean) || ConceptItemGrafting.hasAnyGraft(sheet)) return null;
        var list=learned(target);
        String key=clean.getString(TAG_KEY_ID);
        if (list.size()>=LIMIT || cap.getBorrowedSkillKeys().contains(key)) return null;
        for (int i=0;i<list.size();i++) if (key.equals(list.getCompound(i).getString(TAG_KEY_ID))) return null;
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

    // Resolve only the tag, never construct modded stacks for every nearby entity each tick.
    static void add(CompoundTag tag,Set<Holder<BannerPattern>> patterns) {
        if (!paper(tag) || ItemPowerActivation.spent(tag) || patterns.size()>=LoomSession.MAX) return;
        var id=ResourceLocation.tryParse(tag.getString(TAG_SOURCE_ITEM_ID));
        if (id==null || !tag.getString(TAG_KEY_ID).equals(KEY+id)
                || !(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(id).orElse(null) instanceof BannerPatternItem item)) return;
        com.abovethememe.port.Port.registries().registryOrThrow(net.minecraft.core.registries.Registries.BANNER_PATTERN).getTag(item.getBannerPattern()).ifPresent(entries->{
            for (var pattern:entries) {
                if (patterns.size()>=LoomSession.MAX) break;
                patterns.add(pattern);
            }
        });
    }

    private static void fromBody(LivingEntity target,Set<Holder<BannerPattern>> patterns) {
        if (!target.getPersistentData().contains(LEARNED,Tag.TAG_LIST)) return;
        var tags=learned(target);
        for (int i=0;i<Math.min(LIMIT,tags.size());i++) add(tags.getCompound(i),patterns);
    }

    static List<Holder<BannerPattern>> shared(Player owner) {
        if (!(owner.level() instanceof ServerLevel level) || !owner.isAlive() || owner.isSpectator()) return List.of();
        Set<Holder<BannerPattern>> patterns=new LinkedHashSet<>();
        fromBody(owner,patterns);
        var feet=owner.blockPosition();
        var floor=BlockPos.containing(owner.getX(),owner.getY()-.04,owner.getZ());
        BlockSkillGrafts.patterns(level,feet,patterns);
        if (!feet.equals(floor)) BlockSkillGrafts.patterns(level,floor,patterns);
        if (owner.isPassenger()) EntitySkillGrafts.patterns(owner.getVehicle(),patterns);
        var nearby=level.getEntitiesOfClass(LivingEntity.class,owner.getBoundingBox().inflate(4),
                e->!(e instanceof Player) && e.isAlive() && !e.isSpectator() && e.distanceToSqr(owner)<=16
                        && e.getPersistentData().contains(LEARNED,Tag.TAG_LIST));
        nearby.sort(java.util.Comparator.comparing(LivingEntity::getUUID));
        for (var target:nearby) fromBody(target,patterns);
        return List.copyOf(patterns);
    }
}
