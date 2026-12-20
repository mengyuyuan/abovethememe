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