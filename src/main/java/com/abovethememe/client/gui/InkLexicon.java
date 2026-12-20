package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.InkSentence;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import com.abovethememe.core.authorbrush.QuillPort;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Resolve the local language on the client. The server only accepts exact aliases and registered IDs. */
final class InkLexicon {
    private final Map<String,InkCatalog> dictionaries=new HashMap<>();
    private final Map<String,String> aliases=new HashMap<>();
    void bind(List<String> words) { InkNames.bind(words,aliases); }
    String original(String key) { return aliases.getOrDefault(key,key); }
    static String key(String phrase) {
        int end=phrase.indexOf('=');
        return end<0?phrase:phrase.substring(0,end);
    }
    static String value(String phrase) {
        int end=phrase.indexOf('=');
        return end<0?"":phrase.substring(end+1);
    }
    private static String domain(String key) {
        if (key.matches("储罐[0-9]+")) return "流体";
        if (key.matches("槽位[0-9]+")) return "物品";
        if (key.endsWith(".附魔")) return "附魔";
        if (key.endsWith(".物品")) return "物品";
        return switch(key) {
            case "物品","掉落","主手","副手","头盔","胸甲","护腿","靴子" -> "物品";
            case "附魔" -> "附魔";
            case "方块","填成","填充" -> "方块";
            case "物种","生物","种族","复活成","复活","投射物" -> "生物";
            case "效果","药水" -> "效果";
            default -> "";
        };
    }
    private static void add(InkCatalog dict,String label,ResourceLocation id) {
        if (id!=null) dict.add(label,id.toString());
    }
    private static InkCatalog load(String domain) {
        var map=new InkCatalog();
        switch(domain) {
            case "物品" -> BuiltInRegistries.ITEM.forEach(i->add(map,Component.translatable(i.getDescriptionId()).getString(),BuiltInRegistries.ITEM.getKey(i)));
            case "方块" -> BuiltInRegistries.BLOCK.forEach(b->add(map,b.getName().getString(),BuiltInRegistries.BLOCK.getKey(b)));
            case "生物" -> BuiltInRegistries.ENTITY_TYPE.forEach(t->add(map,t.getDescription().getString(),BuiltInRegistries.ENTITY_TYPE.getKey(t)));
            case "流体" -> BuiltInRegistries.FLUID.forEach(f->{
                if (f!=net.minecraft.world.level.material.Fluids.EMPTY && f.defaultFluidState().isSource())
                    add(map,fluidName(f),BuiltInRegistries.FLUID.getKey(f));
            });
            case "附魔" -> QuillPort.eachEnchantment((label,id)->add(map,label,id));
            case "效果" -> BuiltInRegistries.MOB_EFFECT.forEach(e->add(map,e.getDisplayName().getString(),BuiltInRegistries.MOB_EFFECT.getKey(e)));
        }
        return map;
    }

    private static String fluidName(net.minecraft.world.level.material.Fluid f) {
        if (f==net.minecraft.world.level.material.Fluids.WATER) return "水";
        if (f==net.minecraft.world.level.material.Fluids.LAVA) return "熔岩";
        var bucket=f.getBucket();
        return bucket==null || bucket==net.minecraft.world.item.Items.AIR?BuiltInRegistries.FLUID.getKey(f).toString():
                Component.translatable(bucket.getDescriptionId()).getString().replaceFirst("桶$","");
    }

    private String resolve(String domain,String name) {
        if (name.indexOf(':')>=0 || name.isBlank() || List.of("无","清除","清空","去掉","原身").contains(name)) return name;
        return dictionaries.computeIfAbsent(domain,InkLexicon::load).resolve(name);
    }

    private static final Pattern LEVEL=Pattern.compile("^(.+?)(?:[\\s,]+(\\d+级?)(?:[\\s,]+(\\d+秒?|永久))?)?$");
    private static final Pattern COUNT=Pattern.compile("^(.*?)((?:\\s*[x×*X]\\s*\\d+)?)$");
    private String resolvePart(String domain,String value) {
        if (domain.equals("效果") || domain.equals("附魔")) {
            String[] values=value.split("[+、]");
            for (int i=0;i<values.length;i++) {
                String text=values[i].strip();
                var dict=dictionaries.computeIfAbsent(domain,InkLexicon::load);
                var m=LEVEL.matcher(text);
                if (dict.contains(text)) values[i]=resolve(domain,text);
                else if (m.matches()) values[i]=resolve(domain,m.group(1))
                        +(m.group(2)==null?"":" "+m.group(2))+(m.group(3)==null?"":" "+m.group(3));
            }
            return String.join("+",values);
        }
        var dict=dictionaries.computeIfAbsent(domain,InkLexicon::load);
        if (dict.contains(value)) return resolve(domain,value);
        var match=COUNT.matcher(value);
        if (!match.matches()) return value;
        String suffix=match.group(2);
        if (!suffix.isEmpty() && !value.contains(":")) suffix=" "+suffix.strip();
        return resolve(domain,match.group(1))+suffix;
    }

    String resolveLine(SceneFocus focus,String raw) {
        if (focus.trace()!=null && List.of("复原","恢复","原样","涂掉").contains(raw.strip())) return raw.strip();
        String subject=focus.trace()==null?focus.scope():focus.trace().entry().categoryName();
        if ("ANOMALY".equals(subject) && "恢复原样".equals(InkSentence.normal(raw))) return "涂掉";
        String bare=switch(focus.scope()) {
            case "方块" -> "方块";
            case "实体" -> focus.entity() instanceof net.minecraft.world.entity.decoration.ItemFrame?"物品":"";
            case "副手","掉落物" -> "物品";
            case "经过" -> switch(focus.trace().entry().categoryName()) {
                case "TERRAIN" -> "方块";case "SPAWN" -> "物种"; case "ITEM" -> "物品";case "DEATH" -> "复活";default -> "";
            };
            default -> "";
        };
        String[] fields=InkSentence.phrases(raw);
        for (int i=0;i<fields.length;i++) {
            String s=InkSentence.phrase(subject,fields[i],focus.trace()==null?0:focus.trace().count(),
                    focus.trace()==null?0:focus.trace().saved());
            fields[i]=s;
            if (s.isEmpty()) continue;
            var field=InkSentence.read(s,bare.isEmpty()?"_":bare).entrySet().iterator().next();
            String canonical=original(field.getKey());
            if (!canonical.equals(field.getKey())) {
                fields[i]=canonical+"="+field.getValue();
                continue;
            }
            String domain=domain(field.getKey());
            if (List.of("追逐","归属","转给","目标").contains(field.getKey()) && field.getValue().startsWith("最近的")) {
                fields[i]=field.getKey()+"=最近的"+resolve("生物",field.getValue().substring(3));
                continue;
            }
            if (domain.isBlank()) continue;
            String v=resolvePart(domain,field.getValue());
            fields[i]=field.getKey()+"="+v;
        }
        String prepared=String.join("；",fields);
        if (prepared.length()>1024) throw InkSentence.error("这一行太长，分两次写入");
        return prepared;
    }

    /** Search by a visible term, an item/block/mob name or the registry ID. */
    List<String> filter(List<String> words,String raw,String draft) {
        if (raw.isBlank()) return words;
        String search=raw.strip().toLowerCase(Locale.ROOT);
        // Enter takes the first result, so an exact name must beat e.g. diamond ore.
        var exact=new LinkedHashSet<String>();
        var out=new LinkedHashSet<String>();
        var available=new LinkedHashSet<String>();
        for (String word:words) {
            String field=key(word);
            available.add(field);
            String full=original(field);
            if (field.equalsIgnoreCase(search) || full.equalsIgnoreCase(search) || value(word).equalsIgnoreCase(search)) exact.add(word);
            else if (word.toLowerCase(Locale.ROOT).contains(search) || full.toLowerCase(Locale.ROOT).contains(search)) out.add(word);
        }
        var existing=InkSentence.words(draft);
        String selected=existing.isEmpty()?"":key(existing.get(existing.size()-1));
        List<String> sources=domain(selected).isEmpty()?List.of("物品","方块","物种","填成","复活成","效果","附魔"):List.of(selected);
        for (String field:sources) {
            if (!available.contains(field) && !field.equals(selected)) continue;
            dictionaries.computeIfAbsent(domain(field),InkLexicon::load).suggest(field,search,exact,out);
        }
        exact.addAll(out);
        return List.copyOf(exact);
    }

    String heading(String field,String raw) {
        String full=original(field);
        if (full.contains("数据.")) {
            if (!field.equals(full)) return field;
            String prefix=field.substring(0,field.indexOf("数据."));
            return prefix+field.substring(Math.max(field.lastIndexOf('.'),field.lastIndexOf(':'))+1);
        }
        String id=full.indexOf(':')>0?full:domain(field).isEmpty()?"":raw;
        int colon=id.indexOf(':');
        if (colon<=0 || id.startsWith("minecraft:")) return field;
        if (field.equals(full) && full.indexOf(':')>0) return full.substring(colon+1);
        return field+" · "+id.substring(0,colon);
    }

    private final Map<String,String> enchantmentLabels=new HashMap<>();
    String display(String field,String raw) {
        if (raw.matches("-?[0-9]+[.][0-9]{6,}")) {
            var number=new java.math.BigDecimal(raw);
            return number.round(new java.math.MathContext(6)).stripTrailingZeros().toPlainString();
        }
        if (raw.indexOf(':')<0) return raw;
        int space=raw.indexOf(' ');
        String rest=space<0?"":raw.substring(space);
        var id=ResourceLocation.tryParse(space<0?raw:raw.substring(0,space));
        if (id==null) return raw;
        return switch(domain(field)) {
            case "流体" -> BuiltInRegistries.FLUID.getOptional(id).map(f->fluidName(f)+rest).orElse(raw);
            case "物品" -> BuiltInRegistries.ITEM.getOptional(id).map(i->Component.translatable(i.getDescriptionId()).getString()+rest).orElse(raw);
            case "附魔" -> {
                if (enchantmentLabels.isEmpty()) QuillPort.eachEnchantment((label,key)->enchantmentLabels.put(key.toString(),label));
                yield enchantmentLabels.getOrDefault(id.toString(),id.toString())+rest;
            }
            case "效果" -> BuiltInRegistries.MOB_EFFECT.getOptional(id).map(e->e.getDisplayName().getString()+rest).orElse(raw);
            case "方块" -> BuiltInRegistries.BLOCK.getOptional(id).map(b->b.getName().getString()).orElse(raw);
            case "生物" -> BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(e->e.getDescription().getString()).orElse(raw);
            default -> raw;
        };
    }
}
