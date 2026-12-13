package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.core.anomaly.AnomalyRules;
import com.abovethememe.core.anomaly.Loan;
import com.abovethememe.core.authorbrush.StoryDirectorScheduler;
import com.abovethememe.core.authorbrush.StoryScriptCompiler;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.impostor.Counterfeit;
import com.abovethememe.core.impostor.ImpostorRoute;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AnomalyLawGameTest {
    @GameTest(template="arena",batch="laws_script",timeoutTicks=100)
    public static void threeManuscriptsSurviveSaveAndCanBeLifted(GameTestHelper h) {
        var p=actor(h);
        var sl=h.getLevel();
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        var rule=AnomalyRules.get(sl);
        var original=rule.save(new CompoundTag(),com.abovethememe.port.Port.registries());
        var cow=h.spawnWithNoFreeWill(EntityType.COW,5,2,5);
        var horse=h.spawnWithNoFreeWill(EntityType.HORSE,6,2,6);
        String[] names={"马騳骉迁徙律","苦闷寻根律","善良代偿律"};
        String[] keys={"Horse","Roots","Gift"};
        try {
            for (String line:new String[]{"马騳骉只迁往伤过马的生物","苦闷马铃薯只能在无人注视的农田里重生","善良之剑的最后一次奉献由世界承担"}) {
                var beats=StoryScriptCompiler.compile(line);
                h.assertTrue(beats.size()==1 && beats.get(0).actions().get(0).kind()==StoryScriptCompiler.ActionKind.ANOMALY_RULE,line);
                StoryDirectorScheduler.enqueueStory(p,line);
            }
            var saved=AnomalyRules.load(rule.save(new CompoundTag(),com.abovethememe.port.Port.registries())).save(new CompoundTag(),com.abovethememe.port.Port.registries());
            for (String key:keys) h.assertTrue(saved.getBoolean(key),"Missing law "+key);
            h.assertFalse(AnomalyRules.beforeHorseTransfer(sl,horse,cow),"Innocent marked");
            horse.hurt(sl.damageSources().mobAttack(cow),1);
            h.assertTrue(AnomalyRules.beforeHorseTransfer(sl,horse,cow),"Real horse hit not registered");
            h.assertTrue(AnomalyRules.spareLastGift(sl,cow),"Final gift not intercepted");
            for (String name:names) StoryDirectorScheduler.enqueueStory(p,"撤销"+name);
            for (String key:keys) h.assertFalse(rule.save(new CompoundTag(),com.abovethememe.port.Port.registries()).getBoolean(key),"Stuck law "+key);
        } finally {
            for (int i=0;i<3;i++) AnomalyRules.write(p,names[i],original.getBoolean(keys[i]));
            cow.discard();
            horse.discard();
        }
        h.succeed();
    }

    @GameTest(template="arena",batch="laws_mask",timeoutTicks=100)
    public static void badgeCanCarryABorrowedFace(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=actor(h);
            var sl=h.getLevel();
            var a=h.spawnWithNoFreeWill(EntityType.COW,4,2,5);
            var b=h.spawnWithNoFreeWill(EntityType.PIG,5,2,5);
            var box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
            ContainmentBoxItem.sealImpostor(box,5);
            p.setItemInHand(InteractionHand.OFF_HAND,box);
            try {
                var paper=take(h,ConceptRules.item(p,MODE_OFFHAND_ITEM,box),"anomaly:impostor");
                h.assertFalse(ConceptRules.apply(ConceptRules.entity(p,a),paper),"Unmarked mob took the badge's mask");
                for (var host:java.util.List.of(a,b)) MadubiaoCapabilityProvider.get(host).orElseThrow().setHasBadge(true);
                h.assertTrue(ConceptRules.apply(ConceptRules.entity(p,a),paper),"Badge refused mask");
                Loan.migrate(sl,a,b);
                h.assertFalse(a.getPersistentData().getBoolean(Loan.VEIL),"Duplicate face on previous host");
                h.assertTrue(b.getPersistentData().getBoolean(Loan.VEIL),"Mask did not travel");
                var back=take(h,ConceptRules.entity(p,b),"anomaly:impostor");
                h.assertTrue(ConceptRules.apply(ConceptRules.item(p,MODE_OFFHAND_ITEM,box),back),"Mask failed return");
            } finally { Loan.recall(sl,box); a.discard(); b.discard(); }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="laws_witness",timeoutTicks=100)
    public static void witnessedSprayAndAccusationLeaveRelativeFootprints(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var sl=h.getLevel();
            var p=actor(h);
            var imp=ModEntities.IMPOSTOR.get().create(sl);
            imp.setNoAi(true);
            imp.setMimicIdentity(UUID.randomUUID(),"Moss",new ItemStack(Items.TORCH));
            for (int z=3;z<9;z++) sl.setBlockAndUpdate(h.absolutePos(new BlockPos(4,1,z)),Blocks.STONE.defaultBlockState());
            imp.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4,2,7))));
            sl.addFreshEntity(imp);
            try {
                p.setYRot(0);
                p.setXRot(0);
                imp.setYRot(180);
                imp.setXRot(0);
                ImpostorRoute.tick(sl,imp,null);
                imp.moveTo(imp.position().add(0,0,-1));
                ImpostorRoute.tick(sl,imp,null);
                Counterfeit.witness(sl,p);
                imp.oldHabitWitnessedBy(p);
                imp.hearDoubt(p,true);
                h.assertTrue(imp.isExposed(),"Witness failed to expose impostor");
                var box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
                ContainmentBoxItem.sealImpostor(box,1);
                Counterfeit.archive(p,box);
                var note=StackData.getTag(StackData.load(StackData.serializeNBT(box))).getCompound("abovethememe:casebook");
                var steps=note.getLongArray("Steps");
                h.assertTrue(note.getBoolean("Spray") && note.getString("Mask").equals("Moss"),"Missing evidence");
                h.assertTrue(steps.length==2 && steps[0]==0 && BlockPos.of(steps[1]).getZ()==1,"Expected relative trace");
                ContainmentBoxItem.clearSeal(box);
                h.assertFalse(StackData.getTag(box).contains("abovethememe:casebook"),"Recording leaked to next seal");
            } finally { imp.discard(); }
            h.succeed();
        });
    }
}
