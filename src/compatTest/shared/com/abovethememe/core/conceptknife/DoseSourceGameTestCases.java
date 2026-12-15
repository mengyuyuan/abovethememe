package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;

import static com.abovethememe.item.JsonTraitPaperItem.TAG_EFFECT_DUR;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** A periodic projection has one recoverable source, even after a stale menu request. */
final class DoseSourceGameTestCases {
    private static final String ID="minecraft:regeneration";
    private final GameTestHelper h;
    private final ServerPlayer owner;
    private final Cow cow;

    DoseSourceGameTestCases(GameTestHelper h) {
        this.h=h;
        owner=ActionRouteGameTest.player(h,h.absolutePos(new BlockPos(4,4,2)));
        cow=h.spawn(EntityType.COW,new BlockPos(4,4,5));
        cow.setNoAi(true);
    }

    private ItemStack paste(int duration) {
        var paper=JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse(ID),0,duration,"DoseSource");
        ((JsonTraitPaperItem)paper.getItem()).interactLivingEntity(paper,owner,cow,MAIN_HAND);
        return paper;
    }

    private void menu(boolean temporary) {
        var rows=ConceptKnifeDispatcher.describeTarget(owner,cow).entries();
        h.assertTrue(rows.stream().filter(e->e.kind()==KIND_SELF_BORROWED && e.keyId().equals("eff:"+ID)).count()==1,
                "Permanent entry lost or duplicated");
        h.assertTrue(rows.stream().filter(e->e.kind()==KIND_ACTIVE_EFFECT && e.keyId().equals(ID)).count()==(temporary ? 1 : 0),
                "Incorrect active effect entries");
    }

    private void cutActive() {
        ConceptKnifeDispatcher.handleTraitSeverRequest(owner,new SeverTraitRequestPacket(MODE_ENTITY,
                cow.getId(),cow.blockPosition(),SeverTraitRequestPacket.ACTION_ACTIVE_EFFECT,0,ID,0));
    }

    private void cutSource() {
        ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(),owner,cow,"eff:"+ID);
    }

    private void returned(int duration) {
        var inv=owner.getInventory();
        h.assertTrue(inv.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Expected exactly one paper");
        for (int i=0;i<inv.getContainerSize();i++) {
            var stack=inv.getItem(i);
            if (!stack.is(ModItems.JSON_TRAIT_PAPER.get())) continue;
            h.assertTrue(ConceptRules.data(stack).getInt(TAG_EFFECT_DUR)==duration,"Wrong duration");
            inv.removeItemNoUpdate(i);
            return;
        }
        h.fail("No paper found");
    }

    void unique() {
        h.assertTrue(paste(173).isEmpty(),"First paper unused");
        var duplicate=paste(217);
        h.assertTrue(duplicate.getCount()==1 && ConceptRules.data(duplicate).getInt(TAG_EFFECT_DUR)==217,
                "Duplicate consumed or overwritten");
        menu(false);
        cutActive();
        h.assertTrue(cow.hasEffect(MobEffects.REGENERATION) && owner.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==0,
                "First active cut created a second paper");
        cow.removeEffect(MobEffects.REGENERATION);
        h.runAfterDelay(25,()->{
            h.assertTrue(cow.hasEffect(MobEffects.REGENERATION),"Passive failed to renew");
            menu(false);
            cutActive();
            h.assertTrue(cow.hasEffect(MobEffects.REGENERATION),"Stale cut removed renewal");
            cutSource();
            cutSource();
            returned(173);
            h.assertTrue(!cow.hasEffect(MobEffects.REGENERATION),"Residual effect after recovery");
            System.out.println("DOSE_SOURCE_UNIQUE spent=1 retained=217 first=0 renewed=0 returned=173");
            h.succeed();
        });
    }

    void independent() {
        h.assertTrue(paste(173).isEmpty(),"First paper unused");
        cow.removeEffect(MobEffects.REGENERATION);
        // An independent instance, even with the exact same hidden flags.
        cow.addEffect(new MobEffectInstance(MobEffects.REGENERATION,91,0,true,false,false));
        menu(true);
        cutActive();
        returned(91);
        cow.addEffect(new MobEffectInstance(MobEffects.REGENERATION,97,0,false,true,true));
        menu(true);
        cutSource();
        returned(173);
        var other=cow.getEffect(MobEffects.REGENERATION);
        h.assertTrue(other!=null && other.getDuration()==97 && other.isVisible(),"Lost independent dose");

        // Old saves have only the permanent amplifier and an unmarked renewal.
        cow.removeEffect(MobEffects.REGENERATION);
        var cap=SeveredCapabilityProvider.get(cow).orElse(null);
        cap.putBorrowedPermanentEffect(ID,0);
        cow.addEffect(new MobEffectInstance(MobEffects.REGENERATION,81,0,true,false,false));
        menu(false);
        cutActive();
        cutSource();
        returned(400);
        h.assertTrue(!cow.hasEffect(MobEffects.REGENERATION),"Old renewal not cleared");
        System.out.println("DOSE_SOURCE_INDEPENDENT hidden=91 visible=97 original=173 legacy=400");
        h.succeed();
    }
}
