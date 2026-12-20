package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.InkSentence;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import com.abovethememe.core.authorbrush.QuillPort;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Resolve the local language on the client. The server only accepts exact aliases and registered IDs. */
final class InkLexicon {
    private final Map<String,Map<String,String>> dictionaries=new HashMap<>();
    static String key(String phrase) {
        int end=phrase.indexOf('=');
        return end<0?phrase:phrase.substring(0,end);
    }
    static String value(String phrase) {
        int end=phrase.indexOf('=');
        return end<0?"":phrase.substring(end+1);
    }
    private static String domain(String key) {
        return switch(key) {
            case "物品","掉落","主手","副手","头盔","胸甲","护腿","靴子" -> "物品";
            case "附魔" -> "附魔";
            case "方块","填成","填充" -> "方块";
            case "物种","生物","种族","复活成","复活","投射物" -> "生物";
            case "效果","药水" -> "效果";
            default -> "";
        };
    }
    private static void add(Map<String,String> dict,String label,ResourceLocation id) {
        if (id!=null && !label.isBlank()) dict.merge(label,id.toString(),(a,b)->a.equals(b)?a:"");
    }
    private static Map<String,String> load(String domain) {
        Map<String,String> map=new LinkedHashMap<>();
        switch(domain) {
            case "物品" -> BuiltInRegistries.ITEM.forEach(i->add(map,Component.translatable(i.getDescriptionId()).getString(),BuiltInRegistries.ITEM.getKey(i)));
            case "方块" -> BuiltInRegistries.BLOCK.forEach(b->add(map,b.getName().getString(),BuiltInRegistries.BLOCK.getKey(b)));
            case "生物" -> BuiltInRegistries.ENTITY_TYPE.forEach(t->add(map,t.getDescription().getString(),BuiltInRegistries.ENTITY_TYPE.getKey(t)));
            case "附魔" -> QuillPort.eachEnchantment((label,id)->add(map,label,id));
            case "效果" -> BuiltInRegistries.MOB_EFFECT.forEach(e->add(map,e.getDisplayName().getString(),BuiltInRegistries.MOB_EFFECT.getKey(e)));
        }
        return map;
    }

    private String resolve(String domain,String name) {
        if (name.indexOf(':')>=0 || name.isBlank() || List.of("无","清除","清空","去掉","原身").contains(name)) return name;
        String id=dictionaries.computeIfAbsent(domain,InkLexicon::load).get(name);
        if (id==null) return name;
        if (id.isEmpty()) throw InkSentence.error("有多个「"+name+"」，请写完整的模组ID");
        return id;
    }

    private static final Pattern COUNT=Pattern.compile("^(.*?)((?:\\s*[x×*X]\\s*\\d+)?)$");
    private String resolvePart(String domain,String value) {
        if (domain.equals("效果") || domain.equals("附魔")) {
            String[] values=value.split("[+、]");
            for (int i=0;i<values.length;i++) {
                String[] parts=values[i].strip().split("[\\s,]+",2);
                values[i]=resolve(domain,parts[0])+(parts.length>1?" "+parts[1]:"");
            }
            return String.join("+",values);
        }
        var dict=dictionaries.computeIfAbsent(domain,InkLexicon::load);
        if (dict.containsKey(value)) return resolve(domain,value);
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
        var exact=new java.util.LinkedHashSet<String>();
        var out=new java.util.ArrayList<String>();
        for (String word:words) {
            if (key(word).equalsIgnoreCase(search) || value(word).equalsIgnoreCase(search)) exact.add(word);
            else if (word.toLowerCase(Locale.ROOT).contains(search)) out.add(word);
        }
        var existing=InkSentence.words(draft);
        String selected=existing.isEmpty()?"":key(existing.get(existing.size()-1));
        List<String> sources=domain(selected).isEmpty()?List.of("物品","方块","物种","填成","复活成","效果","附魔"):List.of(selected);
        for (String field:sources) {
            if (words.stream().noneMatch(w->key(w).equals(field))) continue;
            var choices=dictionaries.computeIfAbsent(domain(field),InkLexicon::load);
            choices.forEach((label,id)->{
                if (id.isEmpty()) return;
                if (id.equals(search) || label.equalsIgnoreCase(search)) exact.add(field+"="+label);
                else if (label.toLowerCase(Locale.ROOT).contains(search) || id.contains(search)) out.add(field+"="+label);
            });
        }
        exact.addAll(out);
        return List.copyOf(exact);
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
