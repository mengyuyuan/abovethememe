package com.abovethememe.client.gui;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.util.*;

/** UI vocabulary only. Each label is resolved back to the exact key sent for this subject. */
final class InkNames {
    private InkNames() {}
    private static final Map<String,String> DATA=Map.ofEntries(
            Map.entry("ageticks","成长刻"),Map.entry("agingdisabled","停止生长"),Map.entry("hunger","饱食度"),
            Map.entry("variant","变种"),Map.entry("gender","性别"),Map.entry("firebreathing","吐息"),
            Map.entry("flying","飞行"),Map.entry("hovering","悬停"),Map.entry("tackle","冲撞"),
            Map.entry("phase","阶段"),Map.entry("bossphase","首领阶段"),Map.entry("stage","阶段"),
            Map.entry("dragonstage","龙阶"),Map.entry("evolution","进化"),Map.entry("kills","击杀数"),
            Map.entry("white","白化"),Map.entry("tusked","长牙"),Map.entry("chested","携带箱子"),
            Map.entry("hascap","头罩"),Map.entry("blobfishscale","体型倍率"),Map.entry("scale","缩放"),
            Map.entry("slimed","黏液覆盖"),Map.entry("depressurized","减压"),Map.entry("sitting","坐下"),
            Map.entry("sleeping","睡眠"),Map.entry("standing","站立"),Map.entry("forcedtosit","强制坐下"),
            Map.entry("chargetime","蓄力时间"),Map.entry("chargecooldown","冲锋冷却"),Map.entry("cooldown","冷却"),
            Map.entry("frozen","冰冻"),Map.entry("isfrozen","冰冻"),Map.entry("frozenticks","冰冻刻"),
            Map.entry("saddled","配鞍"),Map.entry("power","功率"),Map.entry("energy","能量"),
            Map.entry("energystored","剩余能量"),Map.entry("mana","魔力"),Map.entry("charge","充能"),
            Map.entry("burntime","剩余燃烧时间"),Map.entry("cooktime","烹饪进度"),Map.entry("cookingtimespent","烹饪进度"),
            Map.entry("cooktimetotal","烹饪总时长"),Map.entry("cookingtotaltime","烹饪总时长"),
            Map.entry("fuel","燃料"),Map.entry("progress","工作进度"),Map.entry("temperature","温度"),
            Map.entry("ticksrequired","所需刻数"),Map.entry("ticks","计时"),Map.entry("active","运行中"),
            Map.entry("enabled","启用"),Map.entry("autosplit","自动分配"),Map.entry("amount","存量"));

    static String label(String key) {
        int at=key.startsWith("数据.")?0:key.indexOf(".数据.")+1;
        if (key.startsWith("数据.",at)) {
            String leaf=key.substring(Math.max(key.lastIndexOf('.'),key.lastIndexOf(':'))+1);
            String normalized=leaf.replace("_","").toLowerCase(Locale.ROOT);
            String word=DATA.get(normalized);
            if (word==null) {
                if (normalized.endsWith("sitting")) word="坐姿";
                else if (normalized.endsWith("sleeping")) word="睡眠";
                else if (normalized.endsWith("cooldown")) word="冷却";
            }
            return word==null?key:key.substring(0,at)+word;
        }
        if (key.indexOf(':')>0) {
            var id=ResourceLocation.tryParse(key);
            if (id!=null) {
                var type=BuiltInRegistries.ATTRIBUTE.getOptional(id).orElse(null);
                if (type!=null) {
                    String label=Component.translatable(type.getDescriptionId()).getString();
                    if (!label.equals(type.getDescriptionId()) && label.matches("[\\p{L}0-9_-]+")) return label;
                }
            }
        }
        return key;
    }
    static void bind(List<String> words,Map<String,String> exact) {
        exact.clear();
        Set<String> keys=new HashSet<>();
        for (String line:words) keys.add(InkLexicon.key(line));
        for (String key:keys) {
            String label=label(key);
            if (!keys.contains(label)) exact.merge(label,key,(a,b)->"");
        }
        exact.values().removeIf(String::isEmpty);
        var display=new HashMap<String,String>();
        exact.forEach((alias,key)->display.put(key,alias));
        words.replaceAll(line->{
            String key=InkLexicon.key(line);
            return display.getOrDefault(key,key)+line.substring(key.length());
        });
    }
}
