package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;

import java.util.List;

import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Players learn a recipe identity. A cast stamps one real input, never a second
 * transferable power. RecipeProjection still owns matching and remainders. */
final class PlayerMaterials {
    static final String LEARNED="abovethememe:learned_materials";
    private static final String STAMP="abovethememe:recipe_imprint";
    private static final String CAST="material_imprint|";

    private PlayerMaterials() {}

    static boolean skill(String spec) { return spec!=null && spec.startsWith(CAST); }

    private static String spec(CompoundTag tag) {
        String id=tag.getString(TAG_SOURCE_ITEM_ID);
        String name=tag.getString(TAG_SOURCE_NAME).replace('|',' ');
        return CAST+id+"|配方印记 · "+(name.isEmpty() ? id : name);
    }

    static Component learn(LivingEntity living,ItemStack paper) {
        if (!(living instanceof ServerPlayer player) || ConceptItemGrafting.hasAnyGraft(paper)) return null;
        var tag=IngredientPower.sanitize(ConceptRules.data(paper));
        var cap=SeveredCapabilityProvider.get(player).orElse(null);
        if (cap==null || tag.isEmpty() || !IngredientPower.available(tag)) return null;
        var known=player.getPersistentData().getCompound(LEARNED);
        String id=tag.getString(TAG_SOURCE_ITEM_ID);
        String spec=spec(tag);
        if (known.contains(id) || cap.getBorrowedActiveSkills().contains(spec)) return null;
        String slot=spec.length()>243 ? ModMechanicInspector.transferKey(spec) : "active_skill:"+spec;
        EntityReturn.lend(cap,slot,ConceptRules.data(paper));
        known.put(id,tag);
        player.getPersistentData().put(LEARNED,known);
        cap.addBorrowedActiveSkill(spec);
        SeveredCapabilityProvider.syncToPersistentData(player,cap);
        ConceptKnifeDispatcher.syncSever(player);
        return Component.literal(tag.getString(TAG_DISPLAY_LABEL)+" · V 选择，G 印在手中一件物品上");
    }

    private static CompoundTag stored(LivingEntity player,String key) {
        if (!skill(key)) return new CompoundTag();
        int end=key.indexOf('|',CAST.length());
        if (end<0) return new CompoundTag();
        var known=player.getPersistentData().getCompound(LEARNED);
        String id=key.substring(CAST.length(),end);
        var tag=IngredientPower.sanitize(known.getCompound(id));
        if (!id.equals(tag.getString(TAG_SOURCE_ITEM_ID)) || !key.equals(spec(tag))) return new CompoundTag();
        return tag;
    }

    /** The dispatcher consumes the matching skill only after finding its original descriptor. */
    static ItemStack take(LivingEntity player,String key) {
        var tag=stored(player,key);
        if (tag.isEmpty()) return ItemStack.EMPTY;
        var result=new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
        ConceptRules.replace(result,tag);
        var data=player.getPersistentData();
        var known=data.getCompound(LEARNED);
        known.remove(tag.getString(TAG_SOURCE_ITEM_ID));
        if (known.isEmpty()) data.remove(LEARNED);
        return result;
    }

    static boolean cast(ServerPlayer player,String key) {
        var cap=SeveredCapabilityProvider.get(player).orElse(null);
        if (cap==null || !cap.getBorrowedActiveSkills().contains(key)) return false;
        var tag=stored(player,key);
        if (tag.isEmpty()) return false;
        var held=player.getMainHandItem();
        if (held.isEmpty() || held.getItem() instanceof JsonTraitPaperItem) {
            ConceptSight.tell(player,Component.literal("主手拿一件用来合成的物品"),true);
            return false;
        }
        var old=imprint(held);
        var unit=held.copyWithCount(1);
        if (old!=null && tag.getString(TAG_KEY_ID).equals(old.getString("keyId"))) {
            ConceptRules.clear(unit,STAMP);
        } else {
            if (!IngredientPower.available(tag) || !IngredientPower.canAttach(unit,tag)) return false;
            var row=new CompoundTag();
            row.putString("graftKind",KIND_ITEM_SPECIAL);
            row.putString("keyId",tag.getString(TAG_KEY_ID));
            row.put("paperTag",tag);
            ConceptRules.write(unit).put(STAMP,row);
            if (!MachineTransfer.fits(player.serverLevel(),unit)) return false;
        }
        if (held.getCount()==1) player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,unit);
        else {
            held.shrink(1);
            ConceptKnifeDispatcher.giveOrDrop(player.serverLevel(),player,player,unit);
        }
        player.getInventory().setChanged();
        player.containerMenu.broadcastChanges();
        ConceptSight.tell(player,Component.literal(imprint(unit)==null ? "已擦去配方印记"
                : unit.getHoverName().getString()+" → "+tag.getString(TAG_SOURCE_NAME)),true);
        return true;
    }

    static CompoundTag imprint(ItemStack stack) {
        var data=ConceptRules.data(stack);
        return data!=null && data.contains(STAMP) ? data.getCompound(STAMP) : null;
    }

    static void describe(ItemStack stack,List<Component> lines) {
        var mark=imprint(stack);
        if (mark!=null) lines.add(Component.literal("配方印记 · "+mark.getCompound("paperTag").getString(TAG_SOURCE_NAME))
                .withStyle(ChatFormatting.LIGHT_PURPLE));
    }
}
