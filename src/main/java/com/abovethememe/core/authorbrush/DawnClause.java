package com.abovethememe.core.authorbrush;

import java.util.regex.Pattern;

/** A conditional is indivisible. Never feed its trailing verb to the imperative parser. */
public record DawnClause(int strikes, String subject, String problem) {
    public static final String SAMPLE="这座钟响过三次以后，院子里下一位倒下的人，等到天亮再死。";
    private static final Pattern FORM=Pattern.compile(
            "这(?:座|口)钟响(?:过|了)?([一二两三四五六七八九1-9])(?:次|声)(?:以|之)?后，?"
            +"院(?:子|落)(?:里|内)(?:的)?下(?:一位|一只|一个)倒下的(普通生物|生物|玩家|人)，?"
            +"等(?:到)?(?:天亮|日出)再死[。！]?");
    private static final Pattern CONDITIONAL=Pattern.compile(
            "(?:[这那一]?[口座]?钟(?:声|响|敲)|敲响.*钟|院[子落].*(?:死|倒下)|(?:天亮|日出).*死|倒下的.+再死|从未存在过死亡)");
    private static String compact(String text) {
        return text.replaceAll("\\s+","").replace(',','，').replace('.','。');
    }
    public static DawnClause read(String text) {
        if (text==null) return null;
        String line=compact(text);
        if (!CONDITIONAL.matcher(line).find()) return null;
        var m=FORM.matcher(line);
        if (!m.matches()) return new DawnClause(0,"","仅作旁白 · 未识别整句条件，请按钟声范例修订");
        char c=m.group(1).charAt(0);
        int n=Character.isDigit(c)?c-'0':"〇一二三四五六七八九".indexOf(c=='两'?'二':c);
        String who=m.group(2);
        return new DawnClause(n,who,who.endsWith("生物")?"":"「"+who+"」可能指玩家，禁止代选。请改为普通生物");
    }
    public String revise() {
        return "这座钟响过"+"〇一二三四五六七八九".charAt(strikes)+"次以后，院子里下一位倒下的普通生物，等到天亮再死。";
    }
}
