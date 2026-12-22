package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.FutureLine;
import com.abovethememe.core.authorbrush.FutureLine.When;
import com.abovethememe.core.authorbrush.InkSentence;
import net.minecraft.client.Minecraft;

import java.util.*;
import java.util.regex.Pattern;

/** Clickable fragments of a normal editable line, never a hidden client-side program. */
final class FutureQuill {
    static final String PAGE="未来";
    private static final Pattern FREQUENCY=Pattern.compile("^(?:下一?次|每当|每次|以后每次|以后|此后每次|第\\s*\\d+\\s*次|每隔?\\s*\\d+\\s*次)");
    private static final List<String> TIMES=List.of("下次","每当","第3次","每3次");
    static final List<String> TABS=List.of("时机","条件","对象","结果","已写");
    private static final List<String> COMMON=List.of("转身","交换双手","看向我","跳起来","停下","烟花","开花","天气=雨","雷击","效果=夜视 1 30","召唤=鸡",
            "生命=满","体型=2","隐身=开","发光=开","定身=5秒","称号=时间旅人","获得=钻石×1","掉落=苹果",
            "治疗=5","伤害=3","跳跃力=1.2","动量=0 1 0","回到此处","交换位置","石像","替身",
            "敲钟","时间=日出","燃烧=5秒","速度=0.2","寿尽","效果=清除");
    private record Note(int id,String name,String line,String status) {}
    private final Map<String,Note> notes=new LinkedHashMap<>();
    private final List<String> properties;
    private final String present;
    private String frequency="下次",recipient="他";
    private Note edit;
    private When verb;
    String tab="时机",next="",tip="";
    boolean erase;
    FutureQuill(List<String> words,String text) {
        properties=List.copyOf(words);
        present=text;
        if (FutureLine.starts(text)) {
            read(text);
            tab="结果";
        }
    }
    String present() { return FutureLine.starts(present)?"":present; }
    String initial() {return FutureLine.starts(present)?present:"";}
    String count() {return frequency;}
    String person() {return recipient;}
    boolean editingLine() {return edit!=null;}
    String title(String title) {return (edit!=null?edit.name:title)+" · "+(edit==null?"未来":"改写未来");}
    void accept(String message) {
        next="";
        for (String row:message.split("\n")) {
            String[] v=row.split("\t",-1);
            if (row.startsWith("@earlier\t")) next=v[1];
            if (!row.startsWith("@future\t") || v.length<5) continue;
            int id=Integer.parseInt(v[1]);
            notes.put("#"+id,new Note(id,v[2],v[3],v[4]));
        }
    }
    void read(String text) {
        var m=FREQUENCY.matcher(text.strip());
        if (m.find()) frequency=m.group();
        verb=null;
        if (text.isBlank()) {tip="";return;}
        try {
            var rule=FutureLine.parse(text);
            verb=rule.when();
            tip=rule.once()?"只兑现一次":"反复兑现，直到撤回";
            if (rule.interval()>1) tip+=" · 只数符合条件的 "+rule.interval()+" 次";
            if (rule.changes().size()>1) tip+=" · "+rule.changes().size()+" 个结果";
        } catch (InkSentence.Mistake unfinished) {
            String head=text.replace('，',',').split(",",2)[0];
            try {verb=FutureLine.parse(head+"，烟花").when();} catch (InkSentence.Mistake ignored) {}
            tip=unfinished.getMessage();
        }
    }
    String cycle(String text) {
        frequency=TIMES.get((TIMES.indexOf(frequency)+1)%TIMES.size());
        if (text.isBlank()) return "";
        return FREQUENCY.matcher(text).replaceFirst(frequency);
    }
    List<String> words(String search) {
        Set<String> choices=new LinkedHashSet<>();
        switch(tab) {
            case "时机" -> {
                choices.addAll(List.of("下线","上线","攻击","受伤","死亡","打开箱子"));
                for (When t:When.values()) choices.add(t.text);
            }
            case "对象" -> {
                choices.add("他"); choices.add("我");
                if (verb!=null && verb.hasOther()) choices.add("对方");
                choices.add("最近的生物");choices.add("最近的玩家");
                var level=Minecraft.getInstance().level;
                if (level!=null) for (var player:level.players()) choices.add("@"+player.getName().getString());
            }
            case "条件" -> {
                if (verb!=null && verb.hasOther()) {
                    choices.addAll(List.of("对方=我","对方=玩家","对方=僵尸","距离<4"));
                    if (verb.combat()) choices.add("伤害>=3");
                    var level=Minecraft.getInstance().level;
                    if (level!=null) for (var player:level.players()) choices.add("对方=@"+player.getName().getString());
                }
                if (verb==When.BREAK || verb==When.PLACE) choices.add("方块=钻石矿石");
                if (verb==When.CAST || verb==When.SHOOT) choices.add(verb==When.CAST?"投射物=雪球":"投射物=箭");
                if (verb==When.EAT || verb==When.PICK || verb==When.THROW || verb==When.USE || verb==When.CRAFT || verb==When.TRADE)
                    choices.add("物品=苹果");
                choices.addAll(List.of("夜晚","白天","生命<10","手持=铁剑","潜行","雨天","脚下=石头",
                        "维度=下界","着火","水中","疾跑","空手","高度>100","饥饿<6","等级>=10","满血","晴天","无条件"));
            }
            case "已写" -> {
                choices.addAll(notes.keySet());
                if (!next.isBlank()) choices.add("更早的句子");
            }
            default -> {
                if (verb!=null) {
                    switch (verb) {
                        case OUT -> choices.addAll(List.of("石像","替身","开花","敲钟"));
                        case IN -> choices.addAll(List.of("烟花","称号=归来之人","生命=满","敲钟"));
                        case DEATH -> choices.addAll(List.of("替死=最近的生物","取消","开花","石像"));
                        case ATTACK,HURT -> choices.addAll(List.of("同等伤害","取消","伤害倍率=0.5","转移伤害=最近的生物"));
                        case CHEST,CLOSE -> choices.addAll(List.of("填箱=鸡","填箱=生物:羊","填箱=苹果","召唤=鸡"));
                        case SHOOT,CAST -> choices.addAll(List.of("改射=鸡蛋","改射=雪球","改射=末影珍珠","改射=小火球"));
                        case BREAK,PLACE -> choices.addAll(List.of("改成=金块","改成=玻璃","改成=钻石矿石"));
                        case SLEEP -> choices.addAll(List.of("天气=雨","天气=雷暴","时间=午夜"));
                        default -> {}
                    }
                    if (verb.cancellable()) choices.add("取消");
                    if (verb.hasOther()) choices.add("看向=对方");
                }
                choices.addAll(COMMON);
                for (var field:properties)
                    if (field.contains("=") && !field.startsWith("数据.") && !field.contains("\t")) choices.add(field);
            }
        }
        String q=search.strip().toLowerCase(Locale.ROOT);
        return choices.stream().filter(s->q.isEmpty() || (head(s)+" "+detail(s)+" "+hint(s)).toLowerCase(Locale.ROOT).contains(q)).toList();
    }
    String head(String word) {
        if (notes.containsKey(word)) {
            var note=notes.get(word);
            return note.name+(note.status.isBlank()?"":" · "+note.status);
        }
        if (word.equals("石像")) return "留下一尊石像";
        if (word.equals("替身")) return "留下替身";
        if (word.equals("烟花")) return "放烟花";
        return word;
    }
    String detail(String word) {
        if (notes.containsKey(word)) return notes.get(word).line;
        return switch(word) {
            case "交换双手" -> "互换主副手物品"; case "看向我" -> "转向落笔的人";
            case "我" -> "执笔人"; case "他" -> "这一句的主角"; case "对方" -> "当时的另一方";
            case "替身" -> "保留外形"; case "填箱=鸡" -> "空格装入可摆放的鸡"; case "取消" -> "阻止本次行动";
            case "下线" -> "离开世界时"; case "上线" -> "回到世界时"; case "死亡" -> "断气之前";
            case "攻击" -> "打中时"; case "靠近" -> "四格内 · 默认靠近我"; case "同等伤害" -> "承受这一击";
            default -> "";
        };
    }
    String hint(String word) {
        var note=notes.get(word);
        if (note!=null) return note.line+(note.status.isBlank()?"":" · "+note.status);
        if (tab.equals("已写")) return "继续翻阅";
        if (tab.equals("对象")) return "下一段结果写给「"+word+"」";
        if (tab.equals("条件")) return "只在条件成立时计算次数";
        if (tab.equals("时机")) return "「"+frequency+"他"+word+"时，……」";
        return "追加「"+word+"」 · 数字与名称可直接改";
    }
    String choose(String word,String text) {
        erase=false;
        if (notes.containsKey(word)) {
            edit=notes.get(word);tab="结果";recipient="他";
            return edit.line;
        }
        if (tab.equals("对象")) {
            recipient=word;
            tab="结果";return text;
        }
        String[] parts=text.strip().replace('，',',').split(",",2);
        String rest=parts.length==2?parts[1].strip():"";
        String first=parts[0];
        if (tab.equals("时机")) {
            tab="结果";
            return frequency+"他"+word+"时，"+rest.replace(',','，');
        }
        if (first.isEmpty() || !FutureLine.starts(first)) throw InkSentence.error("先点时机，选他会做的事");
        if (tab.equals("条件")) {
            tab="结果";
            String test="";
            if (rest.startsWith("若") && rest.contains(",")) {
                test=rest.substring(1,rest.indexOf(','));
                rest=rest.substring(rest.indexOf(',')+1);
            }
            if (word.equals("无条件")) test="";
            else test=test.isEmpty()?word:test+"且"+word;
            return first+"，"+(test.isEmpty()?"":"若"+test+"，")+rest.replace(',','，');
        }
        String prefix=text.strip();
        boolean global=word.startsWith("天气=") || word.startsWith("时间=") || word.startsWith("填箱=") ||
                word.startsWith("伤害倍率=") || word.startsWith("改射=") || word.startsWith("改成=") || word.equals("取消");
        if (word.startsWith("替死=") || word.startsWith("转移伤害=")) {
            if (!recipient.equals("他")) word=word.substring(0,word.indexOf('=')+1)+recipient;
            global=true;
        }
        String add=(global || recipient.equals("他")?"":"让"+recipient+" ")+head(word);
        return prefix+(prefix.matches(".*[,，;；]$")?"":"；")+add;
    }
    void reset() {edit=null;erase=false;tab="时机";recipient="他";frequency="下次";}
    String submit(String line) {
        if (edit!=null && erase) return "撤回未来="+edit.id;
        FutureLine.parse(line);
        String result=edit==null?line:"改写未来="+edit.id+"|"+line;
        if (result.length()>1024) throw InkSentence.error("这句太长了，请分两句写");
        return result;
    }
}
