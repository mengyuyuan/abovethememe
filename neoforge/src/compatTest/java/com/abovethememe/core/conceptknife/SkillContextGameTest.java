package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ConceptDirectory.Group;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

import com.abovethememe.item.JsonTraitPaperItem;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import com.abovethememe.port.StackData;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SkillContextGameTest {
    @GameTest(template="arena",batch="skill_context")
    public static void conceptDirectoryOnlyFiltersExistingRows(GameTestHelper h) {
        var display=new TraitEntry(KIND_RULE,0,"part:display","", "",false);
        var smoke=new TraitEntry(KIND_RULE,0,"part:display/1","", "",false);
        var action=new TraitEntry(KIND_ITEM_SPECIAL,0,"item_power:test:piston","掉落概率", "",false);
        var mystery=new TraitEntry(KIND_RULE,0,"unmapped:future","", "",false);
        var installed=new TraitEntry(KIND_RULE,0,"gate:body","", "",false);
        var all=java.util.List.of(display,smoke,action,mystery,installed);
        var groups=new ConceptDirectory(all);
        h.assertTrue(Group.values().length==34 && groups.count(null)==5 && groups.count(Group.FX)==2
                && groups.count(Group.SOUND)==1 && groups.includes(display,Group.SOUND)
                && groups.includes(display,Group.FX) && !groups.includes(smoke,Group.SOUND),"Shared row or child duplicated");
        h.assertTrue(groups.includes(mystery,Group.UNKNOWN) && !groups.available().contains(Group.REDSTONE)
                && !groups.includes(action,Group.CHANCE) && groups.matches(installed,"#21"),"Display name or mod ID created a false ability");
        var shown=new java.util.ArrayList<>(all);
        TraitOrder.sort(MODE_SELF,shown,null);
        h.assertTrue(shown.equals(java.util.List.of(display,smoke,installed,action,mystery))
                && all.equals(java.util.List.of(display,smoke,action,mystery,installed)),"A filter reordered the source");
        h.succeed();
    }

    private static CompoundTag observed(String type,int hold) {
        var tag=new CompoundTag();
        tag.putInt("Hold",hold);
        tag.putString("Output",type);
        return tag;
    }

    @GameTest(template="arena",batch="skill_context")
    public static void repeatGestureKeepsBothResults(GameTestHelper h) {
        var first=observed("ring",2);
        first.putInt("Samples",1); // pre-directory record
        var longer=observed("shock",20);
        UseHistory.merge(first,longer);
        var shortAgain=observed("ring",2);
        UseHistory.merge(longer.copy(),shortAgain);
        var choices=UseHistory.examples(shortAgain.copy());
        h.assertTrue(choices.size()==2 && choices.get(0).getInt("Samples")==2
                && choices.get(1).getInt("Samples")==1 && choices.get(1).getInt("Hold")==20,
                "Light, full, light overwrote usage history");
        h.assertTrue(!UseHistory.compare(shortAgain,observed("shock",20)).isEmpty()
                && UseHistory.compare(shortAgain,observed("ring",20)).isEmpty(),"Free tool output mismatch");
        var expected=observed("shock",20);
        expected.putInt("Wear",1);
        expected.putInt("Cooldown",25);
        var wrong=expected.copy();
        wrong.putString("Output","ring");
        h.assertTrue(UseHistory.compare(expected,wrong).isEmpty(),"Matching wear and cooldown hid a missing shock");
        wrong=expected.copy();
        wrong.putString("Accompany","minecraft:cow");
        h.assertTrue(!UseHistory.compare(expected,wrong).isEmpty(),"Nearby entity became a required output");
        h.succeed();
    }

    private static FakePlayer actor(GameTestHelper h) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"ContextQA"));
        p.setGameMode(GameType.SURVIVAL);
        var pos=h.absolutePos(new BlockPos(5,3,5));
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        return p;
    }

    @GameTest(template="arena",batch="skill_context")
    public static void unavailableItemKeepsTheExactSheet(GameTestHelper h) {
        var actor=actor(h);
        var id=ResourceLocation.tryParse("missing_context:past_source");
        var state=new CompoundTag();
        state.putInt("charge",17);
        var paper=JsonTraitPaperItem.createItemSpecialPaper("item_power:"+id,"Old","Saved",id,state);
        var data=StackData.getTag(paper);
        data.putLong("power_ready",h.getLevel().getGameTime()+31);
        var saved=data.copy();
        var old=StackData.load(StackData.serializeNBT(paper));
        actor.setItemInHand(MAIN_HAND,old);
        old.use(h.getLevel(),actor,MAIN_HAND);
        var mob=h.spawnWithNoFreeWill(EntityType.PIG,3,2,5);
        h.assertTrue(old.getCount()==1 && saved.equals(StackData.getTag(old)) && actor.getMainHandItem()==old
                && !SkillAssessment.available(saved) && !BlockSkillGrafts.supports(saved)
                && !ConceptItemGrafting.graftTraitOntoItem(new ItemStack(Items.STICK),old)
                && JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(),mob,old)==null
                && !ItemPowerActivation.sanitize(saved).isEmpty() && saved.equals(StackData.getTag(old)),
                "Missing item consumed a paper, rewrote charge or produced a fallback");
        System.out.println("SKILL_PROOF missingItem=retained custom=17 cooldown=retained granted=0");
        h.succeed();
    }

    @GameTest(template="arena",batch="skill_context")
    public static void legalMealOnlyActsOnFinishAndOnItsEater(GameTestHelper h) {
        var diner=actor(h);
        var other=actor(h);
        diner.getFoodData().setFoodLevel(12);
        var paper=JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:poison"),0,100,"Self");
        var apple=new ItemStack(Items.APPLE);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(apple,paper),"Self effect rejected");
        diner.setItemInHand(MAIN_HAND,apple);
        apple.use(h.getLevel(),diner,MAIN_HAND);
        diner.stopUsingItem();
        h.assertTrue(!diner.hasEffect(MobEffects.POISON) && apple.getCount()==1,"Interrupted meal paid out");
        apple.use(h.getLevel(),diner,MAIN_HAND);
        var result=apple.finishUsingItem(h.getLevel(),diner);
        h.assertTrue(result.isEmpty() && diner.hasEffect(MobEffects.POISON) && !other.hasEffect(MobEffects.POISON),
                "A finished meal missed the eater or guessed a bystander");
        System.out.println("SKILL_PROOF food=poison cancel=0 finish=1 bystander=0");
        h.succeed();
    }
}
