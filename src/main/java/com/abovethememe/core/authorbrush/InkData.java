package com.abovethememe.core.authorbrush;

import net.minecraft.nbt.*;

import java.math.BigDecimal;
import java.util.*;
import java.util.regex.Pattern;

import static com.abovethememe.core.authorbrush.InkSentence.error;

/** Numeric leaves supplied by the current subject. A request can only select a leaf
 * from this snapshot, never construct a path, change a tag type or submit raw NBT. */
final class InkData {
    enum Source { MOB, STACK, MACHINE }
    private static final Pattern KEY=Pattern.compile("[\\p{L}0-9_:/.-]{1,80}");
    private static final Pattern INTERNAL=Pattern.compile(
            ".*(?:uuid|owner|(?<!b)lock|password|access|secur|permission|privilege|command|script|function|loot|recipe|"
            +"inventory|inventories|items|equipment|player|passenger|leash|brain|spawn|dimension|coords|"
            +"network|channel|address|frequency|packet|cache|checksum|capabilit|attribute|modifier|"
            +"target|home|bound|structure|template|abovethememe|oob|forgecaps:abovethememe).*");
    private static final Set<String> SYSTEM=Set.of(
            "canupdate","validate","inv","handler","slots","saveddata","capability","id","count","slot","index","x","y","z","pos","rotation","motion","direction","tilex","tiley","tilez",
            "version","dataversion","datafixerversion","keeppacked","chunk","seed","randomseed",
            "health","maxhealth","absorptionamount","air","deathtime","hurtbytimestamp",
            "hurttime","falldistance","fallflying","onground","portalcooldown","fire",
            "silent","nogravity","invulnerable","glowing","noai","age","forcedage","customnamevisible",
            "persistencerequired","canpickuploot","lefthanded","wasonfire",
            "inlove","lovecause","ticksfrozen","frozenticks","ticksrequiredtofreeze","forgecaps:forge",
            "attributes","activeeffects","effects","tags","dataattachments","abilities","team","rootvehicle",
            "custommodeldata","damage","maxdamage","repaircost","display","blockentitytag","entitytag","enchantments",
            "enchanted","storedenchantments","hideflags","unbreakable","modeldead","deathstage","deadprog");
    private static final Pattern COUNTER=Pattern.compile(
            ".*(?:count|ticks?|time|level|scale|progress|stage|phase|age|size|delay|damage|energy|power|"
            +"capacity|cooldown|colour|color|hunger|fuel|mana|variant|mode|charges?|amount|duration|type|tier|speed)$");
    private static final Set<String> FEATURED=Set.of("variant","ageticks","hunger","white","tusked","hascap",
            "phase","stage","dragonstage","scale","cooktime","burntime","energy","progress","fuel","mana","cooldown","temperature");
    private final Map<String,Leaf> allowed=new LinkedHashMap<>();
    private final Map<String,NumericTag> edits=new LinkedHashMap<>();
    private final CompoundTag original;
    private int inspected;

    InkData(CompoundTag root,Source kind) {
        original=root;
        if (kind==Source.STACK) {
            // 1.20 tags and capability payloads, or 1.21+ component patches.
            nested(root,"tag","",0);
            nested(root,"ForgeCaps","ForgeCaps.",0);
            if (root.get("components") instanceof CompoundTag components) {
                nested(components,"minecraft:custom_data","",0);
                walk(components,"",0,true);
            }
        } else walk(root,"",0,false);
    }

    private void nested(CompoundTag tag,String name,String prefix,int depth) {
        if (tag.get(name) instanceof CompoundTag child) walk(child,prefix,depth,false);
    }

    private void walk(CompoundTag tag,String prefix,int depth,boolean components) {
        if (depth>5 || prefix.length()>145 || allowed.size()>=128) return;
        for (String key:new TreeSet<>(tag.getAllKeys())) {
            if (allowed.size()>=128 || ++inspected>1024) return;
            if (!KEY.matcher(key).matches() || key.startsWith("minecraft:") || key.startsWith("!")) continue;
            String lower=key.toLowerCase(Locale.ROOT).replace("_","").replace("-","");
            if (SYSTEM.contains(lower) || INTERNAL.matcher(lower).matches() || lower.startsWith("forge:") ||
                    key.endsWith("Id") || key.endsWith("ID") || lower.endsWith("pos") || lower.matches(".*(?:pos|position|coord|origin|area|tile|center)[xyz]$")) continue;
            if (components && key.indexOf(':')<1) continue;
            Tag value=tag.get(key);
            String name=prefix+key.replace(".","..");
            if (value instanceof CompoundTag child) {
                if (child.contains("id") || child.contains("UUID") || child.contains("Slot")) continue;
                walk(child,name+".",depth+1,false);
            } else if (value instanceof NumericTag n && Double.isFinite(n.getAsDouble())) {
                var field="数据."+name;
                var leaf=new Leaf(tag,key,n,n instanceof ByteTag && !COUNTER.matcher(lower).matches()
                        && (n.getAsDouble()==0 || n.getAsDouble()==1));
                // Two components serialising to the same spelling must not shadow each other.
                if (allowed.containsKey(field)) allowed.put(field,null);
                else allowed.put(field,leaf);
            }
        }
    }

    private record Leaf(CompoundTag parent,String key,NumericTag number,boolean toggle) {
        String text() {
            if (toggle) return number.getAsNumber().intValue()==0?"关":"开";
            return new BigDecimal(number.getAsNumber().toString()).stripTrailingZeros().toPlainString();
        }
        NumericTag parse(String value) {
            try {
                if (toggle && !value.matches("[+-]?[0-9]+"))
                    return ByteTag.valueOf(InkSentence.flag(value));
                if (!value.matches("[+-]?(?:[0-9]+(?:[.][0-9]*)?|[.][0-9]+)")) throw new NumberFormatException();
                var decimal=new BigDecimal(value);
                if (number instanceof ByteTag) return ByteTag.valueOf(decimal.byteValueExact());
                if (number instanceof ShortTag) return ShortTag.valueOf(decimal.shortValueExact());
                if (number instanceof IntTag) return IntTag.valueOf(decimal.intValueExact());
                if (number instanceof LongTag) return LongTag.valueOf(decimal.longValueExact());
                if (number instanceof FloatTag && Float.isFinite(decimal.floatValue())) return FloatTag.valueOf(decimal.floatValue());
                if (number instanceof DoubleTag && Double.isFinite(decimal.doubleValue())) return DoubleTag.valueOf(decimal.doubleValue());
            } catch (NumberFormatException | ArithmeticException ignored) {}
            throw error("「"+key+"」超出原来的数值类型，原值为 "+text());
        }
    }

    void words(List<String> words) {
        allowed.entrySet().stream().filter(e->e.getValue()!=null)
                .sorted(Comparator.comparingInt(e->{
                    String name=e.getKey().substring("数据.".length());
                    if (name.startsWith("ForgeCaps.") || name.startsWith("ForgeData.")) return 2;
                    return FEATURED.contains(name.toLowerCase(Locale.ROOT))?0:1;
                })).forEach(e->words.add(e.getKey()+"="+e.getValue().text()));
    }
    static boolean requested(Map<String,String> fields) {
        return fields.keySet().stream().anyMatch(k->k.startsWith("数据."));
    }

    void take(Map<String,String> fields) {
        var it=fields.entrySet().iterator();
        while (it.hasNext()) {
            var pair=it.next();
            String key=pair.getKey();
            if (!key.startsWith("数据.")) continue;
            Leaf leaf=allowed.get(key);
            if (leaf==null) throw error("这里没有可改写的「"+key+"」，请重新寻词");
            edits.put(key,leaf.parse(pair.getValue()));
            it.remove();
        }
    }

    CompoundTag save() {
        edits.forEach((name,value)->{
            Leaf leaf=allowed.get(name);
            leaf.parent().put(leaf.key(),value);
        });
        return original;
    }

    void verify(InkData after) {
        edits.forEach((name,value)->{
            Leaf actual=after.allowed.get(name);
            if (actual==null || !value.equals(actual.number()))
                throw error("模组没有保留「"+name+"」"+(actual==null?"":"，回读值为 "+actual.text()));
        });
    }
}
