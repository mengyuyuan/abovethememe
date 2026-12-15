package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ObservedItemUse.Trigger;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Controlled callbacks for identical paths in different phases of the very same tool. */
final class ContactGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer p,q;
    private final ItemStack tool;
    private final BlockPos site;

    ContactGameTestCases(GameTestHelper h,String name) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(3,4,2));
        site=pos.south(2);
        p=player(h,pos);
        q=player(h,pos.east(4));
        tool=HeldPulseGameTest.donor();
        ConceptRules.write(tool).putString("mode","contact_"+name);
        p.setItemInHand(MAIN_HAND,tool);
    }

    private void cast(Trigger which,Runnable effect) {
        try (var ignored=AbilitySource.enter(p,tool,-1)) {
            if (which==Trigger.USE) UseEmissions.invoke(tool,p,false,true,()->{ effect.run(); return true; });
            else {
                var result=UseEmissions.interact(tool,p,which,which==Trigger.ENTITY ? q : null,siteFor(which),true,()->{
                    effect.run();
                    return InteractionResult.PASS;
                });
                h.assertTrue(result==InteractionResult.PASS,"Replaced PASS");
            }
        }
    }

    private BlockPos siteFor(Trigger which) { return which==Trigger.ENTITY ? null : site; }

    private void heal(Trigger which,int value,boolean enabled) {
        p.setHealth(4);
        cast(which,()->p.heal(value));
        h.assertTrue(p.getHealth()==(enabled ? 4+value : 4),"Wrong healing in "+which+" got "+p.getHealth());
    }

    void split() {
        var triggers=new Trigger[]{Trigger.USE,Trigger.FIRST,Trigger.BLOCK,Trigger.ENTITY};
        var names=new String[]{"","@first","@block","@entity"};
        var papers=new ItemStack[4];
        var source=held(p,tool);
        for (int i=0;i<4;i++) heal(triggers[i],i+1,true);
        for (int i=0;i<4;i++) {
            papers[i]=reload(take(h,source,"use_heal/item","user/heal"+names[i]));
            for (int j=0;j<4;j++) heal(triggers[j],j+1,j>i);
        }
        for (int i=0;i<4;i++) {
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),papers[i]);
            stick=reload(stick);
            q.setItemInHand(MAIN_HAND,stick);
            q.setHealth(4);
            stick.use(h.getLevel(),q,MAIN_HAND);
            h.assertTrue(q.getHealth()==5+i,"Wrong transferred value "+names[i]);
            give(h,source,reload(take(h,held(p,stick),"take/use_heal","")));
            for (int j=0;j<4;j++) heal(triggers[j],j+1,j<=i);
        }
        h.assertTrue(!ToolRatings.altered(tool),"Holes left");
        UseEmissions.interact(tool,p,Trigger.FIRST,null,site,true,()->{
            p.setDeltaMovement(0,3,0);
            return InteractionResult.FAIL;
        });
        cast(Trigger.BLOCK,()->cast(Trigger.ENTITY,()->p.setDeltaMovement(.4,0,0)));
        h.assertTrue(HitEffects.slots(h.getLevel(),tool,Part.USE_MOTION).isEmpty(),"Rejected or nested learning");
        System.out.println("CONTACT_SPLIT heal=use,first,block,entity independent=4 reload=paper,stick PASS=yes FAIL=ignored nested=ignored");
        h.succeed();
    }

    void motion() {
        Runnable move=()->{
            q.move(MoverType.SELF,new Vec3(0,.25,0));
            q.setDeltaMovement(0,.75,0);
            p.setDeltaMovement(0,.125,0);
        };
        double y=q.getY();
        cast(Trigger.ENTITY,move);
        h.assertTrue(q.getY()==y+.25 && q.getDeltaMovement().y==.75,"No initial motion");
        var source=held(p,tool);
        var velocity=take(h,source,"use_motion/item","target/y@entity");
        var step=take(h,source,"use_motion/item","target_step/y@entity");
        q.setDeltaMovement(Vec3.ZERO);
        p.setDeltaMovement(Vec3.ZERO);
        cast(Trigger.ENTITY,move);
        h.assertTrue(q.getY()==y+.25 && q.getDeltaMovement().y==0 && p.getDeltaMovement().y==.125,"Motion isolation");
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(q.getX(),q.getEyeY()-cow.getEyeHeight(),q.getZ()+3,0,0);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"No movement target");
        try {
            double start=cow.getY();
            for (var paper:new ItemStack[]{velocity,step}) {
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),reload(paper));
                q.setItemInHand(MAIN_HAND,stick);
                stick.use(h.getLevel(),q,MAIN_HAND);
                give(h,source,take(h,held(p,stick),"take/use_motion",""));
            }
            h.assertTrue(cow.getY()==start+.25 && cow.getDeltaMovement().y==.75
                    && q.getY()==y+.25 && q.getDeltaMovement().y==0,"Wrong actor for movement "+cow.getDeltaMovement()+" y="+(cow.getY()-start));
        } finally { cow.discard(); }
        cast(Trigger.ENTITY,move);
        h.assertTrue(q.getY()==y+.5 && q.getDeltaMovement().y==.75,"Motion return");
        System.out.println("CONTACT_MOTION target_velocity=.75 target_step=.25 separate_user=.125 transfer=aimed_cow restored=yes");
        h.succeed();
    }

    private AbstractArrow shoot(Trigger trigger,boolean mining) {
        var shot=EntityType.ARROW.create(h.getLevel());
        shot.setOwner(p);
        shot.setPos(Vec3.atCenterOf(site));
        shot.setDeltaMovement(0,0,1);
        if (mining) {
            var stage=trigger==Trigger.FIRST ? UseEmissions.Gesture.CHECK : UseEmissions.Gesture.MINE;
            h.assertTrue(UseEmissions.gesture(tool,p,stage,null,site,()->h.getLevel().addFreshEntity(shot)),"Launch denied "+stage);
        } else cast(trigger,()->h.assertTrue(h.getLevel().addFreshEntity(shot),"Launch denied "+trigger));
        return shot;
    }

    private void impact(AbstractArrow shot,boolean fire) {
        var cow=EntityType.COW.create(h.getLevel());
        try {
            FlightImpact.tick(shot,()->{
                FlightImpact.hit(shot,cow);
                ToolWorkHooks.ignite(cow,4);
            });
            h.assertTrue(Math.max(0,cow.getRemainingFireTicks())==(fire ? 80 : 0),"Contact impact fire="+cow.getRemainingFireTicks());
        } finally { shot.discard(); cow.discard(); }
    }

    void flight() { flight(false); }

    void flight(boolean mining) {
        var stage=mining ? "mine" : "block";
        impact(shoot(Trigger.FIRST,mining),true);
        impact(shoot(Trigger.BLOCK,mining),true);
        var source=held(p,tool);
        String mode=ReleaseSamples.mode(ObservedItemUse.heldKey(tool));
        var paper=take(h,source,"shot_fire/item","target/fire@shot/"+stage+"/minecraft:arrow"+mode);
        impact(shoot(Trigger.FIRST,mining),true);
        impact(shoot(Trigger.BLOCK,mining),false);
        var launcher=take(h,source,"use_shot/item","minecraft:arrow@"+stage);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(launcher));
        q.setItemInHand(MAIN_HAND,stick);
        var level=h.getLevel();
        var dest=q.blockPosition().above().south(2);
        level.setBlockAndUpdate(dest,net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        for (int i=0;i<2;i++) {
            stick.use(level,q,MAIN_HAND);
            var found=level.getEntitiesOfClass(AbstractArrow.class,q.getBoundingBox().inflate(34),a->!a.isRemoved() && a.getOwner()==q);
            h.assertTrue(found.size()==1 && found.get(0).position().distanceToSqr(Vec3.atCenterOf(dest))<1e-6,
                    "Expected transferred arrow at "+dest+" got "+found.stream().map(a->a.position()).toList());
            impact(found.get(0),i==1);
            if (i==0) give(h,source,reload(paper));
        }
        give(h,source,take(h,held(p,stick),"take/use_shot",""));
        impact(shoot(Trigger.BLOCK,mining),true);
        System.out.println((mining ? "GESTURE_FLIGHT check=fire mine=cut" : "CONTACT_FLIGHT first=fire block=cut")+" launcher=stick new_owner=yes aimed_block=center impact_return=live");
        h.succeed();
    }
}
