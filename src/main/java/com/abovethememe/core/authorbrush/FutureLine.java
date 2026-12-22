package com.abovethememe.core.authorbrush;

import java.util.*;
import java.util.regex.Pattern;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** A player's sentence, shared by the floating words, server and save reader.
 * Names are resolved to IDs when the ink dries. Nothing here dispatches commands. */
public record FutureLine(When when, boolean once, int interval, List<Condition> conditions, List<Change> changes) {
    public enum When {
        OUT("下线","退出游戏","离开世界","登出","离线","退出服务器","离开"),
        IN("上线","回来","重新上线","登录","登陆","进入世界","加入游戏","进入服务器"),
        ATTACK("攻击","打中","击中","打","造成伤害"), HURT("受伤","被攻击","受到伤害","挨打"),
        DEATH("死亡","死去","死","濒死"), KILL("击杀","杀死","打死"), RESPAWN("重生","复活"),
        CHEST("打开箱子","开箱","开箱子","打开宝箱"), CLOSE("关箱","关闭箱子","关上箱子"),
        SLEEP("入睡","睡觉","睡着","上床"), WAKE("醒来","起床","睡醒"),
        JUMP("跳跃","起跳","跳起来","跳"), LAND("落地","着陆","摔落"),
        BREAK("挖掘","挖掉","打破","破坏","挖"), PLACE("放置","放下"), SHOOT("射箭","拉弓射箭","射出箭矢"), CAST("投掷","投出","发射投掷物"),
        USE("使用物品","使用"), EAT("吃东西","进食","吃下","吃掉","吃","喝下"),
        THROW("丢弃","扔出","丢出"), PICK("拾取","捡起","捡到"), CRAFT("合成","制作"),
        SNEAK("潜行","蹲下","按下潜行"), STAND("起身","停止潜行","站起"), RUN("疾跑","冲刺","开始奔跑"),
        WATER("入水","进入水中","跳进水里"), DRY("出水","离开水面"), BURN("着火","起火"),
        DIM("换维度","跨维度","切换维度","进入其他维度"), DAWN("迎来清晨","天亮","日出"), DUSK("入夜","天黑","日落"),
        TRADE("交易","完成交易"), RIDE("骑乘","上车"), DISMOUNT("下车","下马","结束骑乘"),
        MEET("靠近","接近");
        public final String text;
        final Set<String> words=new LinkedHashSet<>();
        When(String text,String... extra) { this.text=text; words.add(text); words.addAll(List.of(extra)); }
        public boolean combat() { return this==ATTACK || this==HURT; }
        public boolean cancellable() { return combat() || this==DEATH || this==BREAK || this==PLACE || this==SHOOT || this==CAST || this==USE; }
        public boolean hasOther() { return combat() || this==DEATH || this==KILL || this==TRADE || this==MEET; }
        public boolean edge() {
            return switch(this) {
                case SLEEP,WAKE,LAND,SNEAK,STAND,RUN,WATER,DRY,BURN,DAWN,DUSK,RIDE,DISMOUNT,MEET -> true;
                default -> false;
            };
        }
    }
    public record Condition(String key,String op,String value) {}
    public record Change(String who,String key,String value) {}
    public static final String SELF="他", AUTHOR="我", OTHER="对方", MOB="最近的生物", PLAYER="最近的玩家";
    public static final List<String> SUBJECTS=List.of(SELF,AUTHOR,OTHER,MOB,PLAYER);
    private static final Pattern START=Pattern.compile("^(下(?:一)?次|每当|每次|以后每次|以后|此后每次|第\\s*([0-9]+)\\s*次|每(?:隔)?\\s*([0-9]+)\\s*次)(.*)$");
    private static final Pattern TEST=Pattern.compile("^(.+?)(<=|>=|!=|=|<|>|≤|≥|不超过|不低于|低于|高于|大于|小于|等于|是)(.+)$");
    private static final Pattern NAME=Pattern.compile("@[\\p{L}0-9_]{1,32}");
    private static final Map<String,When> TRIGGERS;
    static {
        Map<String,When> all=new TreeMap<>(Comparator.comparingInt(String::length).reversed().thenComparing(Comparator.naturalOrder()));
        for (When w:When.values()) for (String word:w.words) all.put(word,w);
        TRIGGERS=Collections.unmodifiableMap(all);
    }
    public static boolean starts(String raw) {
        return START.matcher(raw.strip()).matches();
    }
    public static FutureLine parse(String raw) {
        if (raw.length()>1024 || raw.codePoints().anyMatch(Character::isISOControl)) throw error("未来只写一行，最多 1024 字");
        String text=normal(raw).replace("→",",").replace("=>",",").replace("->",",");
        var first=START.matcher(text);
        if (!first.matches()) throw error("先写下次、每当、第几次或每几次");
        String frequency=first.group(1);
        boolean once=frequency.startsWith("下") || frequency.startsWith("第");
        String count=once?first.group(2):first.group(3);
        int interval=count==null?1:integer(count,1,Integer.MAX_VALUE);
        String body=first.group(4).strip().replaceFirst("^(?:这位玩家|这个玩家|该玩家|玩家|本人|自己|他|她|我)","").strip();
        String verb=null;
        for (String key:TRIGGERS.keySet()) if (body.startsWith(key)) {verb=key;break;}
        if (verb==null) throw error("还认不出这个时机，点「写下未来」选一个动作");
        var when=TRIGGERS.get(verb);
        String after=body.substring(verb.length()).strip();
        int cut=after.indexOf(',');
        String detail="", tail=after;
        if (cut>=0) {detail=after.substring(0,cut).strip();tail=after.substring(cut+1).strip();}
        else {
            int time=after.indexOf('时');
            if (time>=0) { detail=after.substring(0,time);tail=after.substring(time+1).strip(); }
            else if (after.startsWith("我") && when==When.ATTACK) { detail="我";tail=after.substring(1); }
        }
        detail=detail.replaceFirst("(?:的时候|之时|时|之后|后)$","").strip();
        List<Condition> conditions=new ArrayList<>();
        if (!detail.isEmpty()) {
            String key=switch(when) {
                case ATTACK,KILL,HURT,DEATH,TRADE,MEET -> "对方";
                case BREAK,PLACE -> "方块";
                case THROW,PICK,CRAFT,USE,EAT -> "物品";
                case SHOOT,CAST -> "投射物";
                default -> throw error("在「"+when.text+"」后加逗号，再写结果");
            };
            conditions.add(new Condition(key,"=",detail.replaceFirst("^=","").strip()));
        }
        while (tail.startsWith("若") || tail.startsWith("如果") || tail.startsWith("只有")) {
            int sep=tail.indexOf(',');
            if (sep<0) throw error("条件后加逗号，再写结果");
            String list=tail.substring(0,sep).replaceFirst("^(?:若|如果|只有)","").strip();
            for (var clause:list.split("并且|而且|且|同时|&&",-1)) conditions.add(condition(clause.strip()));
            tail=tail.substring(sep+1).strip();
        }
        if (when==When.MEET && conditions.stream().noneMatch(c->c.key().equals("对方")))
            conditions.add(new Condition("对方","=",AUTHOR));
        if (tail.isEmpty()) throw error("再写发生什么，例如「天空下雨」");
        List<Change> changes=new ArrayList<>();
        for (String result:tail.split("[;]|,然后|,再让|,让(?=[他她我对@最])",-1)) {
            var next=action(result.strip());
            if (next.key.equals("替死") && when!=When.DEATH) throw error("替死要写在死亡时");
            if (next.key.equals("取消") && !when.cancellable()) throw error("「"+when.text+"」已经发生，可以续写结果，不能取消");
            if (Set.of("同等伤害","伤害倍率","转移伤害").contains(next.key) && !when.combat()) throw error("这一句要写在攻击或受伤时");
            if (next.key.equals("看向") && next.value.equals(OTHER) && !when.hasOther()) throw error("这次行动没有可以看向的对方");
            if (next.key.equals("改射") && when!=When.SHOOT && when!=When.CAST) throw error("改射要写在射箭或投掷时");
            if (next.key.equals("改成") && when!=When.BREAK && when!=When.PLACE) throw error("改成方块要写在挖掘或放置时");
            if (next.key.equals("填箱") && when!=When.CHEST && when!=When.CLOSE) throw error("填箱要写在开箱或关箱时");
            if (next.who.equals(OTHER) && !when.hasOther()) throw error("这次行动没有对方，改用我、他或最近的生物");
            changes.add(next);
        }
        return new FutureLine(when,once,interval,List.copyOf(conditions),List.copyOf(changes));
    }

    private static Condition condition(String clause) {
        String s=clause.replaceFirst("^(?:他|她|自己)(?:的|正|在)?","").replaceFirst("^(?:是|正值)","");
        if (Set.of("夜晚","晚上","夜间","黑夜","白天","晴天","雨天","下雨","雷暴","潜行","疾跑","水中","着火","空手","满血","在水中").contains(s))
            return new Condition(s.equals("在水中")?"水中":s,"=","");
        var m=TEST.matcher(s);
        if (!m.matches()) throw error("条件可以写「若夜晚且生命<10」或「若手持=铁剑」");
        String key=switch(m.group(1).strip()) {
            case "血量","生命值","生命" -> "生命";
            case "饥饿","饥饿值" -> "饥饿";
            case "等级","经验等级" -> "等级";
            case "高度","Y","y" -> "高度";
            case "伤害","伤害量" -> "伤害";
            case "手持","主手","拿着" -> "手持";
            case "副手","物品","维度","方块","脚下","伤害类型","天气","距离","投射物" -> m.group(1).strip();
            case "对象","目标","对方","攻击者" -> "对方";
            default -> throw error("还不能判断「"+m.group(1)+"」");
        };
        String op=switch(m.group(2)) {
            case "不超过","≤" -> "<="; case "不低于","≥" -> ">=";
            case "低于","小于" -> "<"; case "高于","大于" -> ">";
            case "等于","是" -> "="; default -> m.group(2);
        };
        String value=m.group(3).strip();
        if (Set.of("伤害","生命","饥饿","等级","高度","距离").contains(key)) number(value,-Float.MAX_VALUE,Float.MAX_VALUE);
        else if (!op.equals("=") && !op.equals("!=")) throw error("「"+key+"」请用 = 或 !=");
        return new Condition(key,op,value);
    }

    public static boolean compare(double a,String op,double b) {
        return switch(op) {
            case "<" -> a<b; case "<=" -> a<=b; case ">" -> a>b; case ">=" -> a>=b;
            case "=" -> a==b; case "!=" -> a!=b; default -> false;
        };
    }
    public static boolean named(String s) { return NAME.matcher(s).matches(); }
    private static Change action(String raw) {
        String text=raw.replaceFirst("^(?:就|便|将|则|再)?(?:让|使|给)?","").strip();
        String who=SELF;
        if (text.startsWith("@")) {
            var match=NAME.matcher(text);
            if (!match.lookingAt()) throw error("点名写成「让@名字 发光=开」");
            who=match.group();text=text.substring(who.length()).strip();
        } else {
            for (var subject:List.of(MOB,PLAYER,"附近的生物","附近的玩家","执笔人","对方","自己","本人","目标","他","她","我")) {
                if (!text.startsWith(subject)) continue;
                who=switch(subject) {
                    case "我","执笔人" -> AUTHOR; case "对方","目标" -> OTHER;
                    case "附近的生物","最近的生物" -> MOB; case "附近的玩家","最近的玩家" -> PLAYER;
                    default -> SELF;
                };
                text=text.substring(subject.length()).strip();break;
            }
        }
        text=text.replaceFirst("^(?:的|都会|也会|将会|会|便会|就会|也|被|原地|在原地|天空会|天空|世界便会)","").strip();
        String line=switch(text) {
            case "留下一尊石像","留下石像","留下一座石像","化作石像","石像","变成石像" -> "石像";
            case "留下替身","留下分身","留下一具替身","身体仍会留在这里","留下身体","替身","留下一个替身" -> "替身";
            case "烟花","放烟花","绽放烟花","燃放烟花","绽成焰火","为他放烟花" -> "烟花";
            case "雷击","被雷劈","雷劈","落雷","降下闪电" -> "雷击";
            case "开花","长出一朵花","开一朵花" -> "开花";
            case "敲钟","敲响钟" -> "敲钟";
            case "死亡","死去","寿尽" -> "寿尽";
            case "转身","转过身","回头" -> "转身";
            case "停下","停下脚步","停住" -> "动量=0 0 0";
            case "跳起来","跃起","原地跳起" -> "动量=0 0.65 0";
            case "交换双手","互换双手","主副手互换" -> "交换双手";
            case "回到此处","回到这里","回到原处" -> "回到此处";
            case "交换位置","与我交换位置","和我交换位置" -> "交换位置";
            case "回满血","恢复生命","生命回满","恢复满血","满血" -> "生命=满";
            case "饱餐","吃饱" -> "饥饿=20";
            case "获得夜视","获得夜视效果" -> "效果=夜视 1 30";
            case "晴天","放晴","天晴" -> "天气=晴";
            case "下雨","降雨" -> "天气=雨";
            case "雷暴","雷雨" -> "天气=雷暴";
            case "天亮","变成白天" -> "时间=日出";
            case "天黑","变成黑夜" -> "时间=午夜";
            case "取消","免疫","躲过了","免死","阻止","取消这次行动" -> "取消";
            case "伤害减半","减半" -> "伤害倍率=0.5";
            case "伤害翻倍","双倍伤害" -> "伤害倍率=2";
            case "同等伤害","承受同等伤害","受到同样的伤害","受到同等伤害","反弹伤害","受到相同的伤害" -> "同等伤害";
            case "死去的是另一只生物","另一只生物替死","附近生物替死","替死" -> "替死="+MOB;
            case "里面装满了鸡","里面装满鸡","装满鸡","装满了鸡","箱子里装满了鸡" -> "填箱=鸡";
            default -> text.replaceFirst("^召唤(?![=])","召唤=").replaceFirst("^获得(?![=])","获得=")
                    .replaceFirst("^(?:射出的箭变成|改为射出|改射)=?","改射=")
                    .replaceFirst("^(?:方块变成|改成)=?","改成=")
                    .replaceFirst("^(?:看向|望向)=?","看向=");
        };
        int eq=line.indexOf('=');
        String key=eq<0?line:line.substring(0,eq).strip();
        String value=eq<0?"":line.substring(eq+1).strip();
        if (key.isBlank() || eq>=0 && value.isBlank()) throw error("把这一句结果写完");
        if (Set.of("改射","改成","填箱","取消","伤害倍率","天气","时间").contains(key) && !SELF.equals(who))
            throw error("这个结果直接改写事件，不需要另写对象");
        if (Set.of("替死","转移伤害","看向").contains(key)) {
            if (!SUBJECTS.contains(value) && !named(value)) throw error("目标写我、他、对方、最近的生物、最近的玩家或 @名字");
            if (!key.equals("看向")) who=value;
        }
        return new Change(who,key,value);
    }
}
