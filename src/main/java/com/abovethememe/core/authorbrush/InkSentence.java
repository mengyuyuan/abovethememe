package com.abovethememe.core.authorbrush;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The same small language drives the words around a target and the server's executor. */
public final class InkSentence {
    private InkSentence() {}
    public static final String BODY="生灵", OBJECT="实体", SELF="自己", DROP="掉落物", HAND="副手", BLOCK="方块", WORLD="天地", LOG="经过";
    private static final Pattern PAIR=Pattern.compile("^([^=＝：\\s]+?)\\s*(?:=|＝|：|改成|改为|变成|变为|设为|换成|为|\\s+)\\s*(.*)$");
    private static final Pattern AMOUNT=Pattern.compile("^(.+?)\\s*(?:[×xX*]\\s*([0-9]+))$");
    private static final Pattern NUMBER=Pattern.compile("[+-]?(?:\\d+(?:\\.\\d*)?|\\.\\d+)");
    public record Amount(String name,int count) {}
    public static final class Mistake extends IllegalArgumentException {
        public Mistake(String detail) { super(detail); }
    }
    public static Mistake error(String reason) { return new Mistake(reason); }
    public static String normal(String raw) {
        return raw==null?"":raw.strip().replace('＝','=').replace('；',';').replace('，',',')
                .replace('～','~').replace('。','.').replaceFirst("[。.]$","").strip();
    }

    private static final Pattern BREAK=Pattern.compile("[;\\n]|,(?=\\s*[\\p{L}_][\\p{L}_.:0-9-]*\\s*(?:=|：|改成|改为|设为|变成|变为|换成))");

    // Keep triples, effect arguments and namespaced registry IDs intact.
    public static String[] phrases(String text) {
        return BREAK.split(normal(text));
    }

    /** Short inscriptions used on the old marks and when pointing straight at a subject. */
    // Parse only complete clauses. A valid first half cannot consume an unknown second half.
    private static final Pattern GAPS=Pattern.compile("^(?:那面墙|墙|东墙|这面墙|房子)?(?:只塌|只剩|只留|只炸掉|只炸毁)了?\\s*([0-9]{1,4}|[零一二两三四五六七八九]?十[一二三四五六七八九]?|[零一二两三四五六七八九])\\s*格$");
    private static final Pattern SURVIVORS=Pattern.compile("^(铁傀儡及时赶到,)?(?:这)?([1-9][0-9]{0,3}|[一二两三四五六七八九]?十[一二三四五六七八九]?|[一二两三四五六七八九])(?:人|名村民|位村民|位)都活了下来$");
    private static int numeral(String value) {
        if (Character.isDigit(value.charAt(0))) return Integer.parseInt(value);
        String digits="零一二三四五六七八九";
        String n=value.replace('两','二');
        int ten=n.indexOf('十');
        if (ten<0) return digits.indexOf(n);
        return (ten==0?10:10*digits.indexOf(n.charAt(0)))+(ten==n.length()-1?0:digits.indexOf(n.charAt(ten+1)));
    }

    /** Translations shared by the paper, speech-like input and server preview. Names
     * are matched to the already selected subject, never used for a fuzzy world search. */
    public static String meaning(String subject,String raw,String who) {
        String t=normal(raw);
        if (t.contains("=") || t.contains("；") || t.contains(";")) return t;
        if (subject.equals("EXPLOSION")) {
            var holes=GAPS.matcher(t);
            if (holes.matches()) return "保留="+numeral(holes.group(1));
            return switch(t) {
                case "下一声爆炸,会把这条街修好","下一声爆炸会把这条街修好","下一次爆炸会修好这条街" -> "下次爆炸修街";
                case "只修墙","只补墙","把墙补好","墙没有倒","墙没塌" -> "只补缺口";
                case "只救人","他们都活了下来" -> "只救回遇难者";
                case "墙没有倒,人也活了下来","墙没倒,人也没事","修墙救人" -> "修墙并救人";
                case "苦力怕只打了个喷嚏","它只是打了个喷嚏" -> "它只打了个喷嚏";
                default -> t;
            };
        }
        if (subject.equals("DAMAGE") || subject.equals("TARGET")) {
            String clause=t.replaceFirst("^(?:那|这)(?:一)?(?:支)?箭","");
            if (!who.isBlank() && clause.startsWith("擦过"+who)) clause="擦过"+clause.substring(2+who.length());
            return switch(clause) {
                case "擦过","擦身而过","没有射中","射偏了" -> "擦过";
                case "擦过,敲响了钟","擦过,敲响了那口钟","擦身而过,敲响了钟","敲响了钟","射向了钟","射中了钟" -> "敲响钟";
                case "治好了他的伤","治好了她的伤","治好了它的伤","治好了我","反而治好了伤" -> "治疗=10000";
                case "只受了一半的伤","伤害减半" -> "减半";
                case "井底还有一格水","所幸井底还有一格水","他掉进了井里,所幸井底还有一格水","落在了水里" -> "井底多了一格水";
                default -> t;
            };
        }
        if (subject.equals("STORY")) {
            return switch(t) {
                case "村民原谅了我","他原谅了我","原谅他","原谅我","原谅了这一次" -> "原谅这一次";
                default -> t;
            };
        }
        if (subject.equals("DEATH")) {
            var survivors=SURVIVORS.matcher(t);
            if (survivors.matches()) return (survivors.group(1)==null?"合救村民=":"铁傀儡及时赶到=")+numeral(survivors.group(2));
            String clause=!who.isBlank() && t.startsWith(who)?t.substring(who.length()):t;
            return switch(clause) {
                case "活了下来","躲过了这一劫","没有死","踉跄着走完了最后两步","踉跄着走完了回家的最后两步","走完了回家的最后两步" -> "躲过了";
                case "在原地长出一棵树","这里长出了一棵树" -> "原地长出一棵树";
                case "每逢天亮,这里就开一朵花","此后每逢天亮,这里就开一朵花","每天清晨,这里都会开一朵花" -> "每天清晨开一朵花";
                case "回到了现场" -> "回到现场";
                default -> t;
            };
        }
        if (subject.equals("此刻")) return switch(t) {
            case "这支箭折返","原路返回","回到发射者" -> "折返";
            case "敲响钟","转向那口钟","飞向钟","射向钟","这一箭敲响了钟" -> "转向钟";
            case "只打了个喷嚏","苦力怕打了个喷嚏","苦力怕只打了个喷嚏" -> "打了个喷嚏";
            case "引信熄灭","掐灭引信" -> "熄灭";
            case "变成烟花","绽成烟花" -> "绽成焰火";
            case "放弃追赶","放弃追逐","停止追逐" -> "追逐=无";
            case "轻轻落地","平安落地" -> "轻轻落下";
            default -> t;
        };
        return t;
    }

    public static String phrase(String subject,String raw,int count,int saved) {
        String text=raw.strip();
        if (text.contains("=") || text.contains("：")) return text;
        if ("EXPLOSION".equals(subject)) return switch(text) {
            case "一格不留","恢复原样","复原","恢复" -> "保留=0";
            case "留下一半","减半" -> "保留="+saved/2;
            case "只留一格" -> "保留=1";
            default -> text;
        };
        if ("DAMAGE".equals(subject)) return switch(text) {
            case "毫发无伤","没有受伤" -> "伤害=0";
            case "减半" -> "伤害="+decimal(count/20.0);
            case "反而痊愈","痊愈" -> "治疗=10000";
            default -> text;
        };
        if ("DEATH".equals(subject) && List.of("活了下来","复活","存活","没有死").contains(text)) return "复活=原身";
        if ("TERRAIN".equals(subject) && text.equals("恢复原样")) return "复原";
        if (WORLD.equals(subject) || List.of("ENV","WORLD_LAW","LAW_OVERRIDE","STORY").contains(subject)) {
            return switch(text) {
                case "下雨","雨天","雨" -> "天气=雨";
                case "放晴","雨停了","晴天","晴" -> "天气=晴";
                case "雷暴","雷雨" -> "天气=雷暴";
                default -> text;
            };
        }
        if (BODY.equals(subject) || SELF.equals(subject) || "ENTITY".equals(subject) || "TARGET".equals(subject)) {
            if (text.matches("^(?:把(?:它|他|她|自己))?(?:变成|变为|换成).+"))
                return "物种="+text.replaceFirst("^(?:把(?:它|他|她|自己))?(?:变成|变为|换成)","").strip();
            return switch(text) {
                case "满血","痊愈" -> "生命=满";
                case "定身","冻结" -> "定身=开";
                case "解冻","解除定身" -> "定身=关";
                case "发光","隐身","无敌","静音" -> text+"=开";
                case "现身" -> "隐身=关";
                case "熄灭" -> "燃烧=0";
                case "放弃追赶","停止追逐" -> "追逐=无";
                case "成为友军","友军" -> "身份=友军";
                default -> text;
            };
        }
        return text;
    }

    public static Map<String,String> read(String raw, String bareField) {
        var result=new LinkedHashMap<String,String>();
        for (String phrase:phrases(raw)) {
            String s=phrase.strip();
            if (s.isBlank()) continue;
            Matcher m=PAIR.matcher(s);
            String key=bareField,value=s;
            int separator=s.indexOf('=');
            if (separator>0) {
                key=s.substring(0,separator).strip();
                value=s.substring(separator+1).strip();
            } else if (!bareField.isBlank() && s.matches(".*\\s+[xX×*]\\s*[0-9]+") && !s.matches(".*[=：].*") && !s.contains("变成") && !s.contains("改成")) {
                value=s;
            } else if (m.matches()) {
                key=m.group(1);
                value=m.group(2).strip();
            } else if (s.startsWith("改成") || s.startsWith("改为") || s.startsWith("变成") || s.startsWith("换成")) {
                value=s.substring(2).strip();
            }
            if (key.isBlank()) throw error("请写明要改的词，例如「生命=20」");
            if (value.isEmpty()) throw error("「"+key+"」后面还缺少新的值");
            if (result.putIfAbsent(key,value)!=null) throw error("「"+key+"」写了两遍，请保留一个值");
        }
        if (result.isEmpty()) throw error("写下你要改成的样子");
        return result;
    }

    private static String bodyKey(String key) {
        return switch(key) {
            case "生命值","血量","血","hp","HP","当前生命","当前生命值","当前血量","Health","health" -> "生命";
            case "大小","缩放","身高倍率","体型倍率","体型大小" -> "体型";
            case "跳跃","跳跃强度","跳跃力度" -> "跳跃力";
            case "方块距离","方块交互范围","方块触及距离" -> "方块交互距离";
            case "实体距离","实体交互范围","实体触及距离" -> "实体交互距离";
            case "触及距离","交互范围","手长" -> "交互距离";
            case "血量上限","最大生命","最大生命值","生命值上限","血上限","最大血量" -> "生命上限";
            case "移动速度","移速" -> "速度"; case "攻击","伤害" -> "攻击力";
            case "防御","防御力" -> "护甲"; case "名称","称号" -> "名字";
            case "坐标","传送" -> "位置"; case "目标","攻击目标" -> "追逐";
            case "种类","生物","种族" -> "物种"; case "角色" -> "身份";
            case "药水","状态效果" -> "效果"; case "ai","智能" -> "AI";
            case "饱食度" -> "饥饿"; case "着火" -> "燃烧";
            default -> key;
        };
    }

    /** Resolve linked terms in writing order. A later edit can raise life or lower its ceiling. */
    public static Map<String,String> bodyFields(Map<String,String> fields) {
        var input=new LinkedHashMap<String,String>();
        boolean lifeLast=false;
        for (var pair:fields.entrySet()) {
            String key=bodyKey(pair.getKey());
            String value=pair.getValue();
            if (key.equals("生命")) {
                value=value.replace('／','/');
                lifeLast=input.containsKey("生命上限");
            }
            if (input.putIfAbsent(key,value)!=null) throw error("「"+key+"」写了两遍");
        }
        String reach=input.remove("交互距离");
        if (reach!=null) {
            input.putIfAbsent("方块交互距离",reach);
            input.putIfAbsent("实体交互距离",reach);
        }
        String hp=input.get("生命");
        if (hp==null) return input;
        int slash=hp.indexOf('/');
        if (slash>=0) {
            if (input.putIfAbsent("生命上限",hp.substring(slash+1).strip())!=null) throw error("「生命上限」写了两遍");
            hp=hp.substring(0,slash).strip();
            input.put("生命",hp);
        }
        String limit=input.get("生命上限");
        if (limit!=null && !isFull(hp)) {
            double cap=number(limit,0,Float.MAX_VALUE);
            if (cap>0 && number(hp,0,Float.MAX_VALUE)>cap) {
                if (lifeLast) input.put("生命上限",hp);
                else input.put("生命",limit);
            }
        }
        return input;
    }

    /** Reopen one number in a combined life term without losing the other or adding a duplicate key. */
    public static List<String> lifeParts(String draft) {
        List<String> parts=words(draft);
        for (var cursor=parts.listIterator();cursor.hasNext();) {
            String part=cursor.next();
            var match=PAIR.matcher(part);
            if (!match.matches()) continue;
            String key=bodyKey(match.group(1));
            if (!key.equals("生命") && !key.equals("生命上限")) continue;
            String value=match.group(2).strip().replace('／','/');
            int slash=value.indexOf('/');
            if (key.equals("生命") && slash>=0) {
                cursor.set("生命="+value.substring(0,slash).strip());
                cursor.add("生命上限="+value.substring(slash+1).strip());
            } else cursor.set(key+"="+value);
        }
        return parts;
    }

    static boolean isFull(String health) {
        return "满".equals(health) || "回满".equals(health);
    }

    /** Fill in the other half of the life pair for display only. Never append implied edits to a packet. */
    public static void previewLife(Map<String,String> edits,String current,String maximum) {
        String hp=edits.get("生命"), limit=edits.get("生命上限");
        if (hp==null && limit==null) return;
        String ceiling=limit==null?maximum:limit;
        double cap=number(ceiling,0,Float.MAX_VALUE);
        if (isFull(hp) || (hp==null && (current.equals(maximum) || number(current,0,Float.MAX_VALUE)>cap))) {
            edits.put("生命",ceiling);
        } else if (hp!=null && number(hp,0,Float.MAX_VALUE)>cap) {
            edits.put("生命上限",hp);
        }
    }

    /** The preview and the server use the same set of block columns, including hollow outlines. */
    public record Area(int radius,int height,String shape) {
        public static Area take(Map<String,String> remaining) {
            String radius=remaining.remove("范围");
            if (radius==null) radius=remaining.remove("半径");
            int r=radius==null?0:integer(radius,0,16);
            int h=remaining.containsKey("高度")?integer(remaining.remove("高度"),-32,32):1;
            String shape=remaining.containsKey("轮廓")?remaining.remove("轮廓"):"方形";
            if (!List.of("方形","方框","圆盘","圆柱","圆环","圆筒").contains(shape))
                throw error("轮廓可写方形、方框、圆盘、圆环");
            if (h==0) throw error("高度向上写正数，向下写负数");
            Area result=new Area(r,h,shape);
            if (result.volume()>4096) throw error("一次最多改写 4096 格，请缩小范围或高度");
            return result;
        }
        public boolean contains(int x,int z) {
            int max=Math.max(Math.abs(x),Math.abs(z));
            if (max>radius) return false;
            return switch (shape) {
                case "方框" -> max==radius;
                case "圆盘","圆柱" -> Math.hypot(x,z)<=radius+.5;
                case "圆环","圆筒" -> Math.abs(Math.hypot(x,z)-radius)<=.5;
                default -> true;
            };
        }
        public int volume() {
            int n=0;
            for (int z=-radius;z<=radius;z++) for (int x=-radius;x<=radius;x++) if (contains(x,z)) n++;
            return n*Math.abs(height);
        }
    }

    public static boolean flag(String raw) {
        return switch (raw.strip().toLowerCase(Locale.ROOT)) {
            case "是","开","开启","允许","有","启用","打开","真","true","on","1","yes" -> true;
            case "否","关","关闭","禁止","无","禁用","取消","假","false","off","0","no" -> false;
            default -> throw error("「"+raw+"」无法判断，请写开或关");
        };
    }
    public static double number(String raw,double low,double high) {
        String v=raw.strip();
        if (!NUMBER.matcher(v).matches()) throw error("「"+raw+"」应为数字");
        double n=Double.parseDouble(v);
        if (!Double.isFinite(n) || n<low || n>high) throw error("数值范围为 "+decimal(low)+" 至 "+decimal(high));
        return n;
    }
    public static int integer(String raw,int low,int high) {
        double n=number(raw,low,high);
        if (n!=Math.rint(n)) throw error("这里需要整数");
        return (int)n;
    }
    public static String decimal(double n) { return n==(long)n ? Long.toString((long)n) : java.math.BigDecimal.valueOf(n).stripTrailingZeros().toPlainString(); }
    public static Amount amount(String text,int fallback,int max) {
        String raw=normal(text);
        if (raw.contains(":") && !raw.contains(" ") && !raw.contains("*") && !raw.contains("×")) return new Amount(raw,fallback);
        Matcher m=AMOUNT.matcher(raw);
        return m.matches()?new Amount(m.group(1).strip(),integer(m.group(2),1,max)):new Amount(raw,fallback);
    }
    public static int time(String value) {
        return switch (value) {
            case "日出","黎明","清晨" -> 0;
            case "白天","早上","早晨" -> 1000;
            case "正午","中午" -> 6000;
            case "傍晚","日落","黄昏" -> 12000;
            case "夜晚","晚上","入夜" -> 13000;
            case "午夜","子夜" -> 18000;
            default -> {
                if (value.matches("\\d{1,2}[:：]\\d{2}")) {
                    String[] t=value.split("[:：]");
                    int hours=integer(t[0],0,23),minutes=integer(t[1],0,59);
                    yield Math.floorMod((hours-6)*1000+Math.round(minutes*1000/60f),24000);
                }
                yield integer(value,0,23999);
            }
        };
    }

    public static String[] coords(String raw) {
        String[] axes=raw.replaceAll("[()（）]","").strip().split("[,，\\s]+");
        if (axes.length!=3) throw error("位置写成「~ ~5 ~」或「120 64 -35」");
        return axes;
    }
    public static double offset(String axis,double current) {
        if ("~".equals(axis)) return current;
        boolean relative=axis.startsWith("~");
        return (relative?current:0)+number(relative?axis.substring(1):axis,-30000000,30000000);
    }
    public static List<String> words(String raw) {
        List<String> out=new ArrayList<>();
        for (String word:phrases(raw)) if (!word.isBlank()) out.add(word.strip());
        return out;
    }
}