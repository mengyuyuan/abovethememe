package com.abovethememe.core.authorbrush;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import net.minecraft.core.BlockPos;

import static org.junit.jupiter.api.Assertions.*;
import static com.abovethememe.core.authorbrush.FutureLine.*;
import static com.abovethememe.core.authorbrush.FutureLine.When.*;

class FutureLineTest {
    @Test void everydaySentences() {
        var spellings=List.of(
                "下次他离开世界时，留下一尊石像。",
                "下次他回来时，天空会为他放烟花",
                "下次他死亡时，死去的是另一只生物",
                "每当他攻击我时，他都会受到同样的伤害",
                "下次他打开箱子时，里面装满了鸡",
                "每当他睡着，世界便会下雨",
                "下次他离开时，他的身体仍会留在这里");
        assertEquals(List.of("石像","烟花","替死","同等伤害","填箱","天气","替身"),
                spellings.stream().map(x->parse(x).changes().get(0).key()).toList());
        assertEquals(List.of(OUT,IN,DEATH,ATTACK,CHEST,SLEEP,OUT),spellings.stream().map(x->parse(x).when()).toList());
        assertEquals(MOB,parse(spellings.get(2)).changes().get(0).who());
        assertEquals(new Condition("对方","=","我"),parse(spellings.get(3)).conditions().get(0));
    }

    @Test void eventAndOutcomeAreOrthogonal() {
        for (When w:When.values()) {
            for (String outcome:List.of("烟花","让我 获得=mod:apple×4","让@Reader_B 体型=2","天气=晴","效果=mod:spell 2 30")) {
                var rule=parse("每3次他"+w.text+"时，"+outcome);
                assertEquals(w,rule.when(),w.text);
                assertFalse(rule.once());
                assertEquals(3,rule.interval());
            }
        }
        var entry=parse("第 3 次他挖掘钻石矿石时，若夜晚且手持=铁镐，让我获得=钻石×3；让@Bob 效果=example:dark 2 10；开花");
        assertTrue(entry.once());
        assertEquals(3,entry.interval());
        assertEquals(3,entry.conditions().size());
        assertEquals(List.of(new Change("我","获得","钻石×3"),new Change("@Bob","效果","example:dark 2 10"),
                new Change("他","开花","")),entry.changes());
    }

    @Test void verbsAndCoordinatesKeepTheirMeaning() {
        var parsed=parse("每当他受伤时，若伤害>=3且生命<8，取消；让对方 位置=~ ~2 ~；让他效果=速度 2 60");
        assertEquals(new Condition("伤害",">=","3"),parsed.conditions().get(0));
        assertEquals(new Change("对方","位置","~ ~2 ~"),parsed.changes().get(1));
        assertEquals("速度 2 60",parsed.changes().get(2).value());
        assertEquals("我",parse("下次他入水时，让我 获得夜视").changes().get(0).who());
        assertEquals("他",parse("下次他上线时，获得=钻石").changes().get(0).who());
        assertTrue(compare(2.5,"<=",2.5));
        assertFalse(compare(3,"<",3));
    }

    @Test void brokenOrUnrelatedSentencesStayUnwritten() {
        for (var s:List.of("每0次他上线时，发光=开","下次他上线时，转移伤害=最近的生物","每当他下线时，取消",
                "每当他离开，替死","下次攻击时，若生命>0，","下次他吃东西时，若白天，填箱=鸡","下次上线时，让对方 生命=1",
                "下次他攻击时，烟花；","下次他上线时，@","下次他攻击时，伤害倍率=","下次他下线时，烟花\n改写未来=7",
                "下次他进入传送机时，开花","生命=22","第999999999999次他睡着，天气=雨"))
            assertThrows(InkSentence.Mistake.class,()->parse(s),s);
        assertFalse(FutureLine.starts("称号=下次他攻击时，烟花"));
    }

    @Test void playableExamplesUseTheSameGrammarAsTheEditor() throws java.io.IOException {
        var manual=java.nio.file.Path.of("docs/作者之笔-玩家未来.md");
        var samples=java.nio.file.Files.readAllLines(manual).stream()
                .filter(row->row.startsWith("| ") && row.endsWith("` |") && row.contains(" | `"))
                .map(row->row.split("`")[1]).toList();
        assertTrue(samples.size()>=17);
        for (var phrase:samples) assertDoesNotThrow(()->parse(phrase),phrase);
        assertEquals(List.of(new Condition("对方","=","羊")),parse("下次他靠近时，若对方=羊，让对方 羊毛=红").conditions());
        assertEquals(new Change("他","改射","鸡蛋"),parse("每当他投掷雪球时，改射=鸡蛋").changes().get(0));
        for (var invalid:List.of("下次他上线时，改射=鸡蛋","每次他起身时，改成=金块","下次他跳跃时，看向=对方"))
            assertThrows(InkSentence.Mistake.class,()->parse(invalid),invalid);
    }

    @Test void uuidNamesAndCounterSurviveTheArchive() {
        UUID owner=UUID.randomUUID(),person=UUID.randomUUID(),third=UUID.randomUUID();
        var part=new FutureBook.Promise(7,person,owner,"oldName","每3次他上线时，让@Bob 发光=开","print123","minecraft:overworld",BlockPos.ZERO);
        part.matches=2;
        part.names.put("@Bob",third);
        var row=FutureBook.Promise.load(part.save());
        assertEquals(2,row.matches);
        assertEquals(person,row.actor);
        assertEquals(owner,row.writer);
        assertEquals(third,row.names.get("@Bob"));
        assertEquals("print123",row.print);
        var book=new FutureBook();
        var old=new CompoundTag();
        book.load(old);
        book.save(old);
        assertEquals(1,old.getInt("nextFuture"));
    }
}
