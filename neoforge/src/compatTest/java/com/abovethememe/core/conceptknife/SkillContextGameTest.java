package com.abovethememe.core.conceptknife;

import net.minecraft.world.entity.projectile.Projectile;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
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
    private static Projectile fire(GameTestHelper h, FakePlayer shooter, ItemStack tool, int hold) {
        shooter.setItemInHand(MAIN_HAND,tool);
        tool.use(h.getLevel(),shooter,MAIN_HAND);
        if (hold>0) {
            tool.releaseUsing(h.getLevel(),shooter,tool.getUseDuration(shooter)-hold);
            shooter.stopUsingItem();
        }
        var hits=h.getLevel().getEntitiesOfClass(Projectile.class,shooter.getBoundingBox().inflate(4),
                q->q.getOwner()==shooter && !q.isNoGravity());
        h.assertTrue(hits.size()==1,"Expected one new shot for "+tool+" held "+hold+" ticks, got "+hits.size()+" "+ObservedItemUse.describe(tool));
        var shot=hits.get(0);
        shot.setNoGravity(true);
        shot.setDeltaMovement(0,0,0);
        shot.setPos(shooter.getX(),shooter.getY()+4,shooter.getZ());
        return shot;
    }

    @GameTest(template="arena",batch="skill_context")
     public static void declarationsDoNotAuthorizeAnUnobservedAction(GameTestHelper h) {
         var json=com.google.gson.JsonParser.parseString("""
                 {"item":"test:tool","trigger":"release","schema":1,"version":"v2",
                  "variant":{"mode":"frost"},"hand":"off","hold":20,"cooldown":7,
                  "output":"test:wave","requires":["provider"]}
                 """).getAsJsonObject();
         var action=ToolDeclarations.parse(ResourceLocation.tryParse("test:wave"),json);
         var tag=new CompoundTag();
         tag.putString("mode","wind");
         h.assertTrue(!action.matches(tag),"Variant mismatch");
         tag.putString("mode","frost");
         var demo=observed("test:ring",20);
         demo.putString("SourceVersion","v2");
         demo.putBoolean("Offhand",true);
         demo.putInt("Cooldown",7);
         var notes=java.util.Map.of(ObservedItemUse.Trigger.RELEASE,demo);
         h.assertTrue(action.matches(tag) && action.report(notes,id->"v2").contains("声明差异")
                 && action.report(notes,id->"v3").contains("版本待复核")
                 && action.report(notes,id->id.equals("provider") ? "" : "v2").contains("缺依赖")
                 && action.report(java.util.Map.of(),id->"v2").contains("待实测"),"Unverified declaration was trusted");
         demo.putString("Output","test:wave");
         h.assertTrue(action.report(notes,id->"v2").contains("与实测相符"),"Unable to recheck after repair");
         demo.putString("SourceVersion","v1");
         h.assertTrue(action.report(notes,id->"v2").contains("待实测"),"Verified old observation on new release");
         h.succeed();
     }

     @GameTest(template="arena",batch="skill_context")
     public static void splitSoundAndParticlesRemainPairedAcrossSave(GameTestHelper h) {
         var book=new SkillPairBook(()->{});
         var pair=book.create("observed_strike|test:action;30~1234567812345678~|sample","test");
         String body=pair.key(false), form=pair.key(true);
         h.assertTrue(book.separate(pair) && book.valid(body) && !book.valid(form),"Parent remained usable");
         String audio=pair.trackKey(true),fx=pair.trackKey(false);
         h.assertTrue(book.playTrack(pair.trackParam(true),true,1,60,param->true),"Sound did not start");
         var saved=new SkillPairBook(()->{});
         saved.read(book.write(new CompoundTag()));
         var found=saved.tracks(fx,audio);
         h.assertTrue(found!=null && saved.valid(audio) && saved.valid(fx) && saved.valid(body)
                 && !saved.valid(form) && saved.match(body,form)==null,"Lost split after save");
         h.assertTrue(!saved.playTrack(found.trackParam(true),true,2,60,param->true)
                 && saved.playTrack(found.trackParam(false),false,2,20,param->true),"Cooldown crossed tracks");
         h.assertTrue(saved.reunite(found) && saved.valid(form) && !saved.valid(fx) && !saved.valid(audio)
                 && !saved.consume(found,60) && saved.consume(found,61) && !saved.valid(body),"Reassembly duplicated power");
         h.succeed();
     }

     @GameTest(template="arena",batch="skill_context")
    public static void differentShotsKeepTheirOwnLateImpacts(GameTestHelper h) {
        var a=actor(h);
        var b=actor(h);
        a.getInventory().setItem(8,new ItemStack(Items.ARROW,12));
        b.getInventory().setItem(8,new ItemStack(Items.ARROW,12));
        var bow=new ItemStack(Items.BOW);
        var other=new ItemStack(Items.BOW);
        StackData.getOrCreateTag(bow).putString("mode","trace:light");
        StackData.getOrCreateTag(other).putString("mode","trace:frost");
        var snow=new ItemStack(Items.SNOWBALL,3);
        var left=fire(h,a,bow,7);
        var right=fire(h,b,snow,0);
        var strong=fire(h,a,bow,20);
        var again=fire(h,b,bow.copy(),7);
        var variant=fire(h,b,other,7);
        var cow=h.spawnWithNoFreeWill(EntityType.COW,3,3,3);
        var pig=h.spawnWithNoFreeWill(EntityType.PIG,7,3,3);
        var sheep=h.spawnWithNoFreeWill(EntityType.SHEEP,6,3,7);
        h.spawnWithNoFreeWill(EntityType.CHICKEN,7,3,7);
        // Deliberately reverse the order of arrival. The real damage event comes
        // from the projectile after the shooter has already changed tools.
        h.runAfterDelay(3,()->{
            var sources=h.getLevel().damageSources();
            h.assertTrue(pig.hurt(sources.thrown(right,b),2) && cow.hurt(sources.thrown(strong,a),3)
                    && sheep.hurt(sources.thrown(variant,b),1),"Late damage did not reach its recipient");
            String arrows=ObservedItemUse.describe(bow);
            String frost=ObservedItemUse.describe(other);
            String ball=ObservedItemUse.describe(snow);
            System.out.println("KNIFE_TRACE "+arrows+" / "+frost+" / "+ball);
            h.assertTrue(arrows.contains("实测×2") && arrows.contains("按住 7 刻") && arrows.contains("按住 20 刻")
                    && arrows.contains("minecraft:cow") && arrows.indexOf("minecraft:cow")>arrows.indexOf("按住 20 刻")
                    && !arrows.contains("minecraft:pig") && !arrows.contains("minecraft:sheep") && !arrows.contains("chicken")
                    && arrows.contains("trace:light"),"A/B/A samples or late shot attribution mixed");
            h.assertTrue(ball.contains("minecraft:pig") && !ball.contains("minecraft:cow")
                    && frost.contains("trace:frost") && frost.contains("minecraft:sheep") && !frost.contains("minecraft:cow"),
                    "A second tool or variant inherited the wrong hit");
            for (var shot:java.util.List.of(left,right,strong,again,variant)) shot.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="skill_context")
    public static void notebookPacketPreservesLongDetailsOnlyOnTheSource(GameTestHelper h) {
        var buf=new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
        try {
            String record="测".repeat(255)+"🌀"+"主手蓄力与副手松开 · 下一种用法\n".repeat(74)+"最后一次命中";
            var action=new TraitEntry(KIND_ITEM_SPECIAL,0,"item_power:test:tool","原件",record,false);
            var other=new TraitEntry(KIND_ITEM_SPECIAL,0,"item_power:test:other","其他",record,false);
            var data=new OpenTraitSeverScreenPacket(MODE_OFFHAND_ITEM,0,BlockPos.ZERO,ItemStack.EMPTY,
                    "test","test",0,0,0,0,java.util.List.of(action,other));
            OpenTraitSeverScreenPacket.encode(data,buf);
            var read=OpenTraitSeverScreenPacket.decode(buf);
            h.assertTrue(read.entries().get(0).detail().equals(record)
                    && read.entries().get(1).detail().length()==255 && !buf.isReadable(),"Notebook cut off or budget repeated");
            h.succeed();
        } finally {
            buf.release();
        }
    }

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
        expected.putString("Target","minecraft:cow");
        var wrong=expected.copy();
        wrong.putString("Target","minecraft:chicken");
        h.assertTrue(UseHistory.compare(expected,wrong).isEmpty(),"Matching costs hid a different recipient");
        wrong=expected.copy();
        wrong.putString("Output","ring");
        h.assertTrue(UseHistory.compare(expected,wrong).isEmpty(),"Matching wear and cooldown hid a missing shock");
        wrong=expected.copy();
        wrong.putString("Accompany","minecraft:cow");
        h.assertTrue(!UseHistory.compare(expected,wrong).isEmpty(),"Nearby entity became a required output");
        System.out.println("DRAW_EVIDENCE no_cost=output same_cost=wrong_target_rejected,wrong_result_rejected");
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
