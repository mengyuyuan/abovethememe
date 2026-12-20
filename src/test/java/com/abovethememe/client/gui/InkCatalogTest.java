package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.InkSentence;
import org.junit.jupiter.api.Test;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class InkCatalogTest {
    @Test void homonymsKeepBothKeysAndNamespacedSearchPicksOnlyOne() {
        var index=new InkCatalog();
        index.add("铜锭","minecraft:copper_ingot");
        index.add("铜锭","foundry:copper_ingot");
        index.add("铜合金","foundry:alloy");
        index.add(null,"unknown:alloy");
        var exact=new LinkedHashSet<String>();
        var other=new LinkedHashSet<String>();
        index.suggest("物品","铜锭",exact,other);
        assertEquals(Set.of("物品=minecraft:copper_ingot","物品=foundry:copper_ingot"),exact);
        assertThrows(InkSentence.Mistake.class,()->index.resolve("铜锭"));
        exact.clear();
        index.suggest("主手","@foundry 铜",exact,other);
        assertEquals(Set.of("主手=foundry:copper_ingot","主手=foundry:alloy"),other);
        index.suggest("槽位3","unknown:alloy",exact,other);
        assertTrue(exact.contains("槽位3=unknown:alloy"));
    }
    @Test void mapsOnlyUnambiguousLabelsBackToRealFields() {
        var words=new ArrayList<>(List.of("数据.CookTime=6","数据.one.Mana=9","数据.two.Mana=8",
                "胸甲.数据.Charge=40","数据.Variant=1","变种=2","数据.White=开","属性=1"));
        var names=new HashMap<String,String>();
        InkNames.bind(words,names);
        assertEquals(Map.of("烹饪进度","数据.CookTime","胸甲.充能","胸甲.数据.Charge","白化","数据.White"),names);
        assertTrue(words.containsAll(List.of("烹饪进度=6","胸甲.充能=40","白化=开","数据.Variant=1","数据.one.Mana=9")));
        InkNames.bind(new ArrayList<>(),names);
        assertTrue(names.isEmpty());
    }
}
