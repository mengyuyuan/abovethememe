package com.abovethememe.core.authorbrush;

import com.abovethememe.world.AuthorRealityWorldData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** In-world weather and clocks are immediate. Rules retain the normal per-author recall history. */
final class SceneLaws {
    private SceneLaws() {}
    private static final Map<String,String> LAWS=Map.ofEntries(
            Map.entry("lock_time","锁定时间"),Map.entry("lock_weather","锁定天气"),
            Map.entry("global_gravity_scale","重力"),Map.entry("global_damage_scale","伤害倍率"),
            Map.entry("mod_infection_spread","模因传播"),Map.entry("spread_rate","传播倍率"),
            Map.entry("mod_evolution_lock","锁定演化"),Map.entry("mod_terrain_grief","模组破坏地形"),
            Map.entry("mod_ai_aggression","敌意"));
    // Rule names changed in the new clock/registry versions. Always use the name returned by this server.
    private static final Map<String,String> NAMES=Map.ofEntries(
            Map.entry("keepinventory","死亡不掉落"),Map.entry("randomtickspeed","随机刻"),
            Map.entry("dodaylightcycle","昼夜交替"),Map.entry("advancetime","昼夜交替"),
            Map.entry("doweathercycle","天气变化"),Map.entry("advanceweather","天气变化"),
            Map.entry("mobgriefing","生物破坏"),Map.entry("domobspawning","生物生成"),
            Map.entry("spawnmobs","生物生成"),Map.entry("naturalregeneration","自然回血"),
            Map.entry("dofiretick","火焰蔓延"),Map.entry("dofalldamage","摔落伤害"),
            Map.entry("falldamage","摔落伤害"),Map.entry("firedamage","火焰伤害"),
            Map.entry("drowningdamage","溺水伤害"),Map.entry("freezedamage","冰冻伤害"),
            Map.entry("spawnradius","重生半径"),Map.entry("respawnradius","重生半径"),
            Map.entry("domobloot","生物掉落"),Map.entry("mobdrops","生物掉落"),
            Map.entry("dotiledrops","方块掉落"),Map.entry("blockdrops","方块掉落"),
            Map.entry("playerssleepingpercentage","睡眠比例"),Map.entry("showdeathmessages","死亡消息"),
            Map.entry("doinsomnia","幻翼生成"),Map.entry("spawnphantoms","幻翼生成"),
            Map.entry("doimmediaterespawn","立即重生"),Map.entry("immediaterespawn","立即重生"),
            Map.entry("dopatrolspawning","巡逻队生成"),Map.entry("drowningdamageenabled","溺水伤害"),
            Map.entry("maxentitycramming","挤压上限"),Map.entry("reduceddebuginfo","精简调试"));
    private static String normalized(String n) {
        return n.toLowerCase(Locale.ROOT).replaceFirst("^minecraft:","").replace("_","");
    }
    private static String shown(String v) {
        return switch(v) {
            case "true" -> "开";case "false" -> "关";
            case "NONE" -> "无"; case "DAY" -> "白天";case "NIGHT" -> "夜晚";
            case "CLEAR" -> "晴";case "RAIN" -> "雨";case "THUNDER" -> "雷暴";
            case "NORMAL" -> "正常";case "PEACEFUL" -> "和平";case "CHAOS" -> "混乱";
            default -> v;
        };
    }
    static List<String> words(ServerLevel level) {
        var server=level.getServer();
        var sl=server.overworld();
        List<String> out=new ArrayList<>();
        long now=Math.floorMod(sl.getDayTime(),24000L);
        out.add("时间="+String.format(Locale.ROOT,"%02d:%02d",(now/1000+6)%24,(now%1000)*60/1000));
        out.add("天气="+(sl.isThundering()?"雷暴":sl.isRaining()?"雨":"晴"));
        var laws=AuthorRealityWorldData.get(server).exportWorldLawMap();
        for (String k:List.of("global_gravity_scale","global_damage_scale","lock_time","lock_weather"))
            out.add(LAWS.get(k)+"="+shown(laws.get(k)));
        var all=AuthorWorldLawManager.collectAllGameRules(server);
        for (var rule:all) {
            String label=NAMES.get(normalized(rule.name()));
            if (label!=null) out.add(label+"="+shown(rule.value()));
        }
        laws.forEach((k,v)->{
            String word=LAWS.getOrDefault(k,k)+"="+shown(v);
            if (!out.contains(word)) out.add(word);
        });
        for (var rule:all) if (!NAMES.containsKey(normalized(rule.name()))) out.add(rule.name()+"="+shown(rule.value()));
        out.add("撤回=重力");
        return out;
    }

    private static String weather(String text,boolean lock) {
        String v=text.toUpperCase(Locale.ROOT);
        if (lock && List.of("NONE","无","取消","关","解锁").contains(v)) return "NONE";
        return switch(v) {
            case "晴","晴朗","晴天","晴空","CLEAR","SUN" -> "CLEAR";
            case "雨","下雨","雨天","RAIN" -> "RAIN";
            case "雷雨","雷暴","THUNDER","STORM" -> "THUNDER";
            default -> throw error("天气可写晴、雨、雷暴");
        };
    }
    private static String value(String key,String val,Map<String,Boolean> types) {
        if (key.startsWith("mod_spawn:") && key.substring(10).matches("[a-z0-9_.-]+")) return String.valueOf(flag(val));
        if (types.containsKey(key)) {
            if (types.get(key)) return String.valueOf(flag(val));
            return switch(normalized(key.substring(9))) {
                case "randomtickspeed" -> String.valueOf(integer(val,0,4096));
                case "spawnradius","respawnradius" -> String.valueOf(integer(val,0,1024));
                default -> String.valueOf(integer(val,Integer.MIN_VALUE,Integer.MAX_VALUE));
            };
        }
        return switch(key) {
            case "global_gravity_scale" -> decimal(number(val,0.05,4));
            case "global_damage_scale" -> decimal(number(val,0,10));
            case "spread_rate" -> decimal(number(val,0,5));
            case "mod_infection_spread","mod_terrain_grief","mod_evolution_lock" -> String.valueOf(flag(val));
            case "lock_weather" -> weather(val,true);
            case "lock_time" -> switch(val.toUpperCase(Locale.ROOT)) {
                case "DAY","白天","白昼","正午" -> "DAY"; case "NIGHT","夜晚","午夜","黑夜" -> "NIGHT";
                case "NONE","无","取消","关","解锁" -> "NONE";default -> throw error("时间可锁定为白天、夜晚，也可写无");
            };
            case "mod_ai_aggression" -> switch(val.toUpperCase(Locale.ROOT)) {
                case "NORMAL","正常","原样" -> "NORMAL";case "PEACEFUL","和平" -> "PEACEFUL";
                case "CHAOS","混乱" -> "CHAOS";default -> throw error("敌意可写正常、和平、混乱");
            };
            default -> throw error("没有「"+key+"」这条法则");
        };
    }

    static String write(ServerPlayer writer,Map<String,String> fields) {
        var server=writer.serverLevel().getServer();
        var data=AuthorRealityWorldData.get(server);
        var sl=server.overworld();
        var rules=new LinkedHashMap<String,Boolean>();
        var names=new LinkedHashMap<String,String>();
        LAWS.forEach((k,v)->names.put(v,k));
        names.put("重力倍率","global_gravity_scale");
        names.put("global_gravity","global_gravity_scale");
        for (var r:AuthorWorldLawManager.collectAllGameRules(server)) {
            String id="gamerule:"+r.name().toLowerCase(Locale.ROOT);
            rules.put(id,r.isBoolean());
            names.put(id.substring(9),id);
            String label=NAMES.get(normalized(r.name()));
            if (label!=null) names.put(label,id);
        }
        if (fields.containsKey("撤回")) {
            if (fields.size()!=1) throw error("撤回法则时请单独落笔");
            String raw=fields.get("撤回").toLowerCase(Locale.ROOT);
            String key=names.getOrDefault(raw,raw);
            var plan=data.authoredLaws.recall(writer,AuthoredLaws.RECALL+" "+key,true);
            if (!plan.ready()) throw error(plan.note());
            return "撤回了 "+raw;
        }
        Map<String,String> pending=new LinkedHashMap<>();
        Integer clock=null;
        String rain=null;
        for (var field:fields.entrySet()) {
            String raw=field.getKey().toLowerCase(Locale.ROOT),val=field.getValue();
            if ("时间".equals(raw) || "时刻".equals(raw)) {clock=time(val);continue;}
            if ("天气".equals(raw)) {rain=weather(val,false);continue;}
            String key=names.getOrDefault(raw,raw);
            if (pending.putIfAbsent(key,value(key,val,rules))!=null) throw error("同一条法则写了两遍");
        }
        if (clock!=null) {
            if (!"NONE".equals(pending.getOrDefault("lock_time","NONE"))) throw error("时刻与锁定时间请选一种");
            if (data.getLockTime()!=AuthorRealityWorldData.TimeLock.NONE) pending.put("lock_time","NONE");
        }
        if (rain!=null) {
            if (!"NONE".equals(pending.getOrDefault("lock_weather","NONE"))) throw error("天气与锁定天气请选一种");
            if (data.getLockWeather()!=AuthorRealityWorldData.WeatherLock.NONE) pending.put("lock_weather","NONE");
        }
        pending.forEach((key,v)->{
            if (!AuthoredLaws.apply(server,writer,key,v)) throw error("世界没有接纳「"+key+"」");
        });
        if (clock!=null) sl.setDayTime(Math.floorDiv(sl.getDayTime(),24000L)*24000L+clock);
        if (rain!=null) {
            boolean wet=!"CLEAR".equals(rain),thunder="THUNDER".equals(rain);
            sl.setWeatherParameters(wet?0:6000,wet?6000:0,wet,thunder);
            sl.setRainLevel(wet?1f:0f);
            sl.setThunderLevel(thunder?1f:0f);
        }
        WorldCodexFileSync.markDirty();
        ExternalRealityLogWatcher.markDirty();
        return "天地已改写 "+fields.size()+" 处";
    }
}
