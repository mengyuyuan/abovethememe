package com.abovethememe.core.conceptknife;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;

import java.math.BigDecimal;
import java.math.RoundingMode;

import static com.abovethememe.capability.sever.ISeveredCapability.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** A local reading of the visible fields only. Never flatten a cargo, skin or block-entity tag. */
public record PaperContent(String title, String category, String field, String value, String source,
                           String key, int tone) {
    public static PaperContent read(ItemStack stack) {
        CompoundTag tag=ConceptRules.data(stack);
        if (tag==null || tag.isEmpty()) return blank();
        String kind=plain(tag.getString(TAG_PAPER_KIND));
        int bit=tag.getInt(TAG_TRAIT_BIT);
        int tone=GraftWeave.ink(stack);
        String source=plain(tag.getString(TAG_SOURCE_NAME));
        String key=plain(tag.getString(TAG_KEY_ID));
        String entity=plain(tag.getString(TAG_ENTITY_TYPE));
        String label=plain(tag.getString(TAG_DISPLAY_LABEL));
        String block=plain(tag.getString(TAG_BLOCK_SOURCE_ID));
        String item=plain(tag.getString(TAG_SOURCE_ITEM_ID));
        String effect=plain(tag.getString(TAG_EFFECT_ID));
        String enchant=plain(tag.getString(TAG_ITEM_ENCH_ID));
        if (source.isEmpty()) source=origin(block,item,entity);
        String ref=first(key,effect,enchant,block,item,entity);
        String category=GraftWeave.seal(tone);

        // A player can carry another creature's likeness. The donor and the appearance are independent.
        if (bit==TRAIT_MODEL_TEXTURE && (kind.isEmpty() || KIND_CORE.equals(kind))) {
            String model=entityName(entity);
            String name=model.isEmpty() ? "生物外观" : model+"外观";
            if (model.isEmpty()) model=first(label,source,"未标注");
            return new PaperContent(name,"形貌","化身",model,source,first(entity,key),3);
        }
        if (kind.isEmpty() && bit==0 && ref.isEmpty() && label.isEmpty()) return blank();
        String title=label.isEmpty() ? unbox(plain(stack.getHoverName().getString()))
                : plain(HitStatuses.localTitle(key,label));
        String value="", field="特性";
        int open=Math.max(title.lastIndexOf('('),title.lastIndexOf('（'));
        if (open>0 && (title.endsWith(")") || title.endsWith("）"))) {
            value=title.substring(open+1,title.length()-1).strip();
            title=title.substring(0,open).strip();
            field="参数";
        }
        if (tag.contains(TAG_TARGET_HEIGHT)) {
            field="体型";
            value=number(tag.getFloat(TAG_TARGET_HEIGHT))+" m";
            if (tag.contains(TAG_SCALE_FACTOR)) value+="  ×"+number(tag.getFloat(TAG_SCALE_FACTOR));
        } else if (!effect.isEmpty()) {
            int ticks=tag.getInt(TAG_EFFECT_DUR);
            field="药效";
            value="Lv."+(1L+tag.getInt(TAG_EFFECT_AMP))+"  "+(ticks<0?"∞":number(ticks/20d)+" s");
            title=title.replaceFirst(" Lv\\.\\s*\\d+$","");
        } else if (!enchant.isEmpty()) {
            field="等级";
            value="Lv."+tag.getInt(TAG_ITEM_ENCH_LVL);
        } else if (tag.contains(TAG_ITEM_FOOD_NUTRITION)) {
            field="饱食";
            value="+"+tag.getInt(TAG_ITEM_FOOD_NUTRITION);
        } else if (tag.contains(TAG_MOD_VALUE)) {
            field="数值";
            value=number(tag.getDouble(TAG_MOD_VALUE));
        } else if (bit==TRAIT_ATTRIBUTES && tag.contains(TAG_STEAL_ATK)) {
            field="攻防速";
            value=number(tag.getDouble(TAG_STEAL_ATK))+" / "+number(tag.getDouble(TAG_STEAL_ARMOR))
                    +" / "+number(tag.getDouble(TAG_STEAL_SPEED));
        } else if (bit==TRAIT_BLOCK_LIGHT && tag.contains(TAG_BLOCK_LIGHT)) {
            field="亮度";
            value=String.valueOf(tag.getInt(TAG_BLOCK_LIGHT));
        } else if (bit==TRAIT_BLOCK_HARDNESS && tag.contains(TAG_BLOCK_HARDNESS)) {
            field="硬度";
            float hardness=tag.getFloat(TAG_BLOCK_HARDNESS);
            value=hardness<0 ? "不可破坏" : number(hardness);
        }
        if (title.isEmpty()) title=category;
        if (value.isEmpty()) {
            int split=title.lastIndexOf(" · ");
            if (split>0 && split+3<title.length()) {
                field=split<=3 ? title.substring(0,split) : category;
                value=title.substring(split+3);
            } else {
                value=title;
            }
        }
        return new PaperContent(title,category,field,value,source,first(ref,kind),tone);
    }

    private static PaperContent blank() {
        return new PaperContent("空白特性纸","未刻录","特性","无","","",0);
    }

    private static String origin(String block,String item,String entity) {
        if (block.isEmpty() && item.isEmpty()) return entityName(entity);
        var id=ResourceLocation.tryParse(first(block,item));
        if (id!=null && !block.isEmpty())
            return BuiltInRegistries.BLOCK.getOptional(id).map(b->plain(b.getName().getString())).orElse(block);
        if (id!=null && !item.isEmpty())
            return BuiltInRegistries.ITEM.getOptional(id).map(i->plain(i.getDefaultInstance().getHoverName().getString())).orElse(item);
        return entityName(entity);
    }

    private static String entityName(String entity) {
        if (entity.isEmpty()) return "";
        var id=ResourceLocation.tryParse(entity);
        return id==null ? "" : BuiltInRegistries.ENTITY_TYPE.getOptional(id)
                .map(type->plain(type.getDescription().getString())).orElse(id.getPath());
    }

    private static String first(String... options) {
        for (String s:options) if(!s.isBlank()) return s;
        return "";
    }

    private static String number(double v) {
        if (!Double.isFinite(v)) return "—";
        return BigDecimal.valueOf(v).setScale(3,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString();
    }

    private static String unbox(String text) {
        int open=text.indexOf('[');
        if (open>0 && text.endsWith("]")) text=text.substring(open+1,text.length()-1);
        return text.replaceFirst("^\\[方块UI]\\s*","").strip();
    }

    private static String plain(String text) {
        if (text.length()>192) text=text.substring(0,text.offsetByCodePoints(0,96))+"…";
        return text.replaceAll("§.|[\\p{Cntrl}\\p{Cf}]","").strip();
    }
}
