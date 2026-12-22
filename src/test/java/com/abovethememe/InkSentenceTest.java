package com.abovethememe;

import com.abovethememe.core.authorbrush.InkReply;
import com.abovethememe.core.authorbrush.InkSentence;
import com.abovethememe.core.authorbrush.RealityLogEntry;
import com.abovethememe.core.authorbrush.SceneHistory;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static org.junit.jupiter.api.Assertions.*;

class InkSentenceTest {
    @Test void previewFollowsCurrentLifeWithoutInsertingAnUnrequestedMaximum() {
        var draft=read("生命=5000","");
        var preview=bodyFields(draft);
        previewLife(preview,"20","20");
        assertEquals("5000",preview.get("生命上限"));
        assertFalse(draft.containsKey("生命上限"));

        var raised=bodyFields(read("生命上限=60",""));
        previewLife(raised,"20","20");
        assertEquals("60",raised.get("生命"));
        var wounded=bodyFields(read("生命上限=60",""));
        previewLife(wounded,"8","20");
        assertFalse(wounded.containsKey("生命"));
        var lower=bodyFields(read("生命上限=5",""));
        previewLife(lower,"8","20");
        assertEquals("5",lower.get("生命"));
    }

    @Test void laterLifeOrLimitWinsWhenTheTwoNumbersDisagree() {
        var grow=bodyFields(read("最大血量=20；血量=5000",""));
        assertEquals("5000",grow.get("生命上限"));
        assertEquals("5000",grow.get("生命"));
        var shrink=bodyFields(read("生命=5000；生命上限=20",""));
        assertEquals("20",shrink.get("生命"));
        assertEquals("20",shrink.get("生命上限"));
        var both=bodyFields(read("生命=75／120",""));
        assertEquals("75",both.get("生命"));
        assertEquals("120",both.get("生命上限"));
        assertEquals("0",bodyFields(read("生命=0；生命上限=20","")).get("生命"));
        assertThrows(Mistake.class,()->bodyFields(read("生命=1；血量=3","")));
        assertThrows(Mistake.class,()->bodyFields(read("生命=无效；生命上限=10","")));
    }

    @Test void reopeningEitherNumberPreservesTheOtherAndUnrelatedWords() {
        assertEquals(List.of("体型=2","生命=75","生命上限=120","位置=~,~5,~"),
                lifeParts("体型=2；血量改成75/120；位置=~，~5，~"));
        var edits=bodyFields(read("体型=20；跳跃=40；手长=96；实体交互距离=80",""));
        assertEquals("20",edits.get("体型"));
        assertEquals("40",edits.get("跳跃力"));
        assertEquals("96",edits.get("方块交互距离"));
        assertEquals("80",edits.get("实体交互距离"));
    }

    @Test void readsOneStrokeWithoutEatingCoordinatesOrRegistryIds() {
        var fields=read("生命上限＝60；生命改成45，发光=开；位置=~，~5，~；other:fire_resistance=2.5。","名字");
        assertEquals(List.of("生命上限","生命","发光","位置","other:fire_resistance"),List.copyOf(fields.keySet()));
        assertEquals("45",fields.get("生命"));
        assertTrue(flag(fields.get("发光")));
        assertArrayEquals(new String[]{"~","~5","~"},coords(fields.get("位置")));
        assertEquals(48.5,offset("~5",43.5));
        assertEquals(2.5,number(fields.get("other:fire_resistance"),0,5));
    }
    @Test void registryNamesAreNotCounts() {
        assertEquals(new Amount("example:fox2",1),amount("example:fox2",1,8));
        assertEquals(new Amount("minecraft:cow",3),amount("minecraft:cow x3",1,8));
        assertEquals(new Amount("羊",3),amount(read("羊 ×3","物种").get("物种"),1,8));
        assertEquals("玻璃",read("变成玻璃","方块").get("方块"));
        assertEquals("stone",read("方块 stone","").get("方块"));
        assertEquals("锋利 5+耐久 3",read("附魔=锋利 5+耐久 3","物品").get("附魔"));
    }
    @Test void shortPhrasesUseThePointedSubject() {
        assertEquals("物种=牛",phrase(BODY,"把它变成牛",0,0));
        assertEquals("名字=变成牛",phrase(BODY,"名字=变成牛",0,0));
        assertEquals("伤害=1.75",phrase("DAMAGE","减半",35,0));
        assertEquals("保留=2",phrase("EXPLOSION","留下一半",0,5));
        assertEquals("复活=原身",phrase("DEATH","活了下来",0,0));
        assertEquals("身份=友军",phrase("TARGET","成为友军",0,0));
        assertEquals("天气=雨",phrase(WORLD,"下雨",0,0));
        assertEquals("下雨",phrase(HAND,"下雨",0,0));
        assertEquals("位置=~ ~2 ~",phrase(BODY,"位置=~ ~2 ~",0,0));
        assertEquals("雷暴",read("时间=17:30，天气改成雷暴","时间").get("天气"));
        assertEquals("此处为家",read("名字=此处为家","").get("名字"));
        assertEquals(2,words("位置=~，~5，~，名字=小明").size());
    }
    @Test void noBadNumericFallbacksOrSilentDuplicates() {
        for (String value:List.of("NaN","-Infinity","两只","3.5","999999999999999999999"))
            assertThrows(InkSentence.Mistake.class,()->integer(value,0,100));
        assertThrows(InkSentence.Mistake.class,()->read("生命=10；生命=8","名字"));
        assertThrows(InkSentence.Mistake.class,()->read("生命=20；速度=","名字"));
        assertThrows(InkSentence.Mistake.class,()->read("；；","方块"));
        assertThrows(InkSentence.Mistake.class,()->flag("也许"));
        assertThrows(InkSentence.Mistake.class,()->amount("绵羊 ×0",1,8));
        assertThrows(InkSentence.Mistake.class,()->coords("5 9"));
    }
    @Test void previewAndPlacementShareHollowAndDownwardBounds() {
        var fields=read("填充=玻璃；范围=2；高度=-2；轮廓=圆环","方块");
        Area ring=Area.take(fields);
        assertFalse(ring.contains(0,0));
        assertFalse(ring.contains(2,2));
        assertTrue(ring.contains(2,1));
        assertEquals(24,ring.volume());
        assertEquals(-2,ring.height());
        assertEquals(List.of("填充"),List.copyOf(fields.keySet()));
        assertEquals(25,Area.take(read("范围=2","")).volume());
        assertEquals(4096,Area.take(read("范围=16；轮廓=方框；高度=32","")).volume());
        assertThrows(InkSentence.Mistake.class,()->Area.take(read("范围=16；高度=32","")));
        assertThrows(InkSentence.Mistake.class,()->Area.take(read("高度=0","")));
    }
    @Test void realClocksAndTicks() {
        assertEquals(0,time("06:00"));
        assertEquals(18000,time("00：00"));
        assertEquals(11500,time("17:30"));
        assertEquals(12000,time("黄昏"));
        assertEquals(3999,time("3999"));
        assertThrows(InkSentence.Mistake.class,()->time("24:00"));
        assertThrows(InkSentence.Mistake.class,()->time("12:60"));
    }
    @Test void replyIsPrivateAndCorrelated() {
        var reply=new InkReply(18,true,"已改写","生命=8\nAI=开\n朝向=north\tnorth|east|west|south");
        var buffer=new FriendlyByteBuf(Unpooled.buffer());
        try {
            InkReply.encode(reply,buffer);
            assertEquals(reply,InkReply.decode(buffer));
            assertFalse(buffer.isReadable());
        } finally {buffer.release();}
    }
    @Test void rewriteTheWholeSentenceOrLeaveTheDraftAlone() {
        assertEquals("转向钟",meaning("此刻","这一箭敲响了钟。",""));
        assertEquals("敲响钟",meaning("DAMAGE","那一箭擦过末者，敲响了钟。","末者"));
        assertEquals("擦过",meaning("DAMAGE","这一支箭擦过末者。","末者"));
        assertEquals("减半",meaning("DAMAGE","伤害减半","末者"));
        assertEquals("井底多了一格水",meaning("DAMAGE","他掉进了井里，所幸井底还有一格水。",""));
        assertEquals("躲过了",meaning("DEATH","末者踉跄着走完了最后两步。","末者"));
        assertEquals("保留=2",meaning("EXPLOSION","东墙只塌了两格。",""));
        assertEquals("下次爆炸修街",meaning("EXPLOSION","下一声爆炸，会把这条街修好。",""));
        assertEquals("合救村民=3",meaning("DEATH","这三位都活了下来。",""));
        assertEquals("铁傀儡及时赶到=3",meaning("DEATH","铁傀儡及时赶到，三人都活了下来。",""));
        assertEquals("每天清晨开一朵花",meaning("DEATH","此后每逢天亮，这里就开一朵花。",""));
        assertEquals("原谅这一次",meaning("STORY","村民原谅了我。",""));
        assertEquals("保留=16",meaning("EXPLOSION","只留十六格。",""));
        assertEquals("保留=28",meaning("EXPLOSION","墙只剩二十八格",""));
        assertEquals("修墙并救人",meaning("EXPLOSION","墙没有倒，人也活了下来。",""));
        for (String draft:List.of("那一箭擦过墨尾，敲响了钟","那一箭擦过末者，摔碎了碗，敲响了钟",
                "那一箭擦过末者，敲响了钟；伤害=4","转给=攻击者；伤害=3"))
            assertEquals(normal(draft),meaning("DAMAGE",draft,"末者"));
        assertEquals("只剩两格,把他变成羊",meaning("EXPLOSION","只剩两格，把他变成羊",""));
        assertEquals("打了个喷嚏",meaning("此刻","苦力怕只打了个喷嚏。",""));
        assertEquals("它只打了个喷嚏",meaning("EXPLOSION","苦力怕只打了个喷嚏。",""));
    }
    @Test void mergedEventsInvalidateOpenDrafts() {
        var first=new RealityLogEntry.ClientView(7,"SPAWN","12:30:00","cow x1",false,false);
        var later=new RealityLogEntry.ClientView(7,"SPAWN","12:30:00","cow x3",false,false);
        assertNotEquals(SceneHistory.stamp(first),SceneHistory.stamp(later));
    }
}
