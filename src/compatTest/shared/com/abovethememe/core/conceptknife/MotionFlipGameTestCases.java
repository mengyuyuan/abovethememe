package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Keep velocity replacement, additive impulse and direct travel distinct. */
final class MotionFlipGameTestCases {
    private static final Vec3 BASE=new Vec3(.17,.28,-.21);
    private final GameTestHelper h;
    private final ServerPlayer owner,friend;

    MotionFlipGameTestCases(GameTestHelper h) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(4,4,3));
        owner=wet(h,pos);
        friend=player(h,pos.east(3));
        friend.setYRot(-90);
    }

    private void flip(Focus f,boolean reverse) {
        String prefix=DirectionRules.EDIT+"motion:"+(reverse ? 0 : 1)+":direct/";
        var rows=ConceptRules.entries(f).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Expected one motion direction "+prefix);
        String request=rows.get(0).keyId()+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(f,request) && !ActionRoutes.configure(f,request),
                "Bad direction edit or stale request accepted "+request);
    }

    private void nativeHit(ItemStack blade,HitMediaWitness viewer,double y,double z) {
        owner.setItemInHand(MAIN_HAND,blade);
        var cow=EntityType.COW.create(h.getLevel());
        cow.moveTo(owner.getX(),owner.getY(),owner.getZ()+1,0,0);
        blade.hurtEnemy(cow,owner);
        expect(h,cow,new Vec3(0,y,z),"Ice and Fire hit");
        viewer.expect(h,20,"iceandfire:amphithere_gust","minecraft:item.shield.block");
    }

    private void transferred(Vec3 expected) {
        var cow=EntityType.COW.create(h.getLevel());
        cow.setDeltaMovement(BASE);
        MiningGrants.hit(friend,cow);
        expect(h,cow,expected,"Transferred velocity");
    }

    void blade() {
        var blade=tool("iceandfire:amphithere_macuahuitl");
        ConceptRules.write(blade).putString("mode","flip_"+owner.getStringUUID());
        var from=held(owner,blade);
        try (var viewer=new HitMediaWitness(owner)) {
            nativeHit(blade,viewer,.8,.6);
            var lift=take(h,from,"hit_motion/item","/target/y");
            nativeHit(blade,viewer,0,.6);
            flip(held(owner,lift),true);
            var body=ConceptRules.entity(owner,friend);
            friend.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            give(h,body,reload(lift));
            transferred(new Vec3(BASE.x,-.8,BASE.z));
            var slam=take(h,body,"take/hit_motion","");
            transferred(BASE);
            give(h,from,reload(slam));
            nativeHit(blade,viewer,-.8,.6);

            var dash=take(h,from,"hit_motion/item","/target/xz");
            String ticket=ConceptRules.key(dash);
            nativeHit(blade,viewer,-.8,0);
            var stick=new ItemStack(Items.STICK);
            give(h,held(owner,stick),dash);
            stick=reload(stick);
            friend.setItemInHand(MAIN_HAND,stick);
            transferred(new Vec3(.6,BASE.y,0));
            flip(held(owner,stick),true);
            transferred(new Vec3(-.6,BASE.y,0));
            var back=take(h,held(owner,stick),"take/hit_motion","");
            h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(stick)==null,"Lost launch ticket");
            transferred(BASE);
            give(h,from,reload(back));
            nativeHit(blade,viewer,-.8,-.6);

            for (String axis:new String[]{"y","xz"}) {
                var paper=take(h,from,"hit_motion/item","/target/"+axis);
                flip(held(owner,paper),false);
                give(h,from,reload(paper));
                nativeHit(blade,viewer,.8,axis.equals("y") ? -.6 : .6);
            }
        }
        h.assertTrue(!ToolRatings.altered(blade),"Lingering blade direction");
        System.out.println("MOTION_FLIP_BLADE iceandfire:amphithere_macuahuitl y=.8/0/-.8/.8 xz=.6/0/-.6/.6 friend=east/west sounds=2 clouds=20");
        h.succeed();
    }

    private ItemStack fork() {
        var fork=new ItemStack(Items.TRIDENT);
        ConceptRules.write(fork).putString("mode","flip_"+owner.getStringUUID());
        riptide(fork,3);
        return fork;
    }

    private Vec3 launch(ItemStack fork,int ticks,boolean grounded) {
        owner.setItemInHand(MAIN_HAND,fork);
        owner.setXRot(-30);
        owner.setDeltaMovement(BASE);
        int before=fork.getDamageValue();
        fork.use(h.getLevel(),owner,MAIN_HAND);
        h.assertTrue(owner.isUsingItem(),"Riptide did not start");
        owner.setOnGround(grounded);
        fork.releaseUsing(h.getLevel(),owner,duration(fork,owner)-ticks);
        owner.stopUsingItem();
        h.assertTrue(fork.getDamageValue()==before+1,"Unexpected Riptide cost");
        return owner.getDeltaMovement().subtract(BASE);
    }

    private void useStick(ItemStack stick,Vec3 delta) {
        friend.setItemInHand(MAIN_HAND,stick);
        friend.setDeltaMovement(BASE);
        stick.use(h.getLevel(),friend,MAIN_HAND);
        expect(h,friend,BASE.add(delta),"Rotated impulse");
    }

    void rush() {
        var fork=fork();
        var from=held(owner,fork);
        Vec3 kick=launch(fork,12,false);
        h.assertTrue(kick.y>.5 && kick.z>1,"Missing Riptide impulse "+kick);
        launch(fork,18,false);
        String at="/user/xz@12"+ReleaseSamples.mode(UseEmissions.key(fork,Part.RELEASE_MOTION));
        var dash=take(h,from,"release_motion/item",at);
        launch(fork,12,false);
        expect(h,owner,BASE.add(0,kick.y,0),"Retained height");
        var stick=new ItemStack(Items.STICK);
        flip(held(owner,dash),true);
        give(h,held(owner,stick),reload(dash));
        stick=reload(stick);
        useStick(stick,new Vec3(-kick.z,0,0));
        give(h,from,take(h,held(owner,stick),"take/release_motion",""));
        useStick(stick,Vec3.ZERO);
        launch(fork,12,false);
        Vec3 back=BASE.add(0,kick.y,-kick.z);
        expect(h,owner,back,"12 ticks");
        owner.setDeltaMovement(BASE);
        UseEmissions.predict(fork,owner,duration(fork,owner)-12,()->{
            owner.push(0,kick.y,kick.z);
            return true;
        });
        expect(h,owner,back,"Release prediction");
        launch(fork,18,false);
        expect(h,owner,BASE.add(kick),"18 ticks");
        var reversed=take(h,from,"release_motion/item",at);
        flip(held(owner,reversed),false);
        give(h,from,reload(reversed));
        launch(fork,12,false);
        expect(h,owner,BASE.add(kick),"Riptide restored");
        h.assertTrue(!ToolRatings.altered(fork),"Lingering Riptide exception");
        System.out.println("MOTION_FLIP_RUSH minecraft:trident kick="+kick+" xz12=+/0/-/+ xz18=+ y=kept prediction=matched stick=west/0 wear=6");
        h.succeed();
    }

    void step() {
        var fork=fork();
        var from=held(owner,fork);
        double start=owner.getY();
        var kick=launch(fork,15,true);
        double dy=owner.getY()-start;
        h.assertTrue(dy>1 && dy<1.3,"Missing ground lift "+dy);
        var step=take(h,from,"release_motion/item","/step/y");
        flip(held(owner,step),true);
        var bone=new ItemStack(Items.BONE);
        give(h,held(owner,bone),step);
        double base=friend.getY();
        useStick(bone,Vec3.ZERO);
        h.assertTrue(Math.abs(friend.getY()-base+dy)<1e-6,"Inverted step did not descend");
        friend.moveTo(friend.getX(),base,friend.getZ(),0,0);
        h.getLevel().setBlockAndUpdate(friend.blockPosition().below(),Blocks.STONE.defaultBlockState());
        friend.setItemInHand(MAIN_HAND,bone);
        friend.setDeltaMovement(Vec3.ZERO);
        bone.use(h.getLevel(),friend,MAIN_HAND);
        h.assertTrue(Math.abs(friend.getY()-base)<1e-6,"Descended through floor");
        give(h,from,take(h,held(owner,bone),"take/release_motion",""));
        launch(fork,15,true);
        h.assertTrue(Math.abs(owner.getY()-start)<1e-6,"Original did not descend after return");
        expect(h,owner,BASE.add(kick),"Inverted step affected impulse");
        var back=take(h,from,"release_motion/item","/step/y");
        flip(held(owner,back),false);
        give(h,from,back);
        launch(fork,15,true);
        h.assertTrue(Math.abs(owner.getY()-start-dy)<1e-6 && !ToolRatings.altered(fork),"Step not restored");
        System.out.println("MOTION_FLIP_STEP minecraft:trident dy="+dy+" direction=+/-/+ floor=blocked impulse=kept");
        h.succeed();
    }
}
