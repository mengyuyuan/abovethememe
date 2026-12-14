package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import com.abovethememe.core.conceptknife.HitMediaGameTest.HitMediaWitness;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;


import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HitMotionGameTest {
    private static final String GUST="iceandfire:amphithere_gust";
    private static final String BLOCK="minecraft:item.shield.block";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:"+name)).orElseThrow());
    }
    private static Cow cow(ServerPlayer p) {
        var result=EntityType.COW.create(p.level());
        result.moveTo(p.getX(),p.getY(),p.getZ()+1,0,0);
        return result;
    }
    private static ItemStack take(GameTestHelper h,Focus f,String path,String id) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/")
                && r.keyId().endsWith(id)).findFirst().orElseThrow(()->new AssertionError(
                        "Missing "+path+" "+id+" from "+rows.stream().map(r->r.keyId()).toList()));
        String key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(f,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(f,key).isEmpty(),"Duplicate "+key);
        return paper;
    }
    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot apply "+ConceptRules.key(paper));
    }

    private static final String Y="target/y",XZ="target/xz";
    private static ItemStack blade() { return tool("amphithere_macuahuitl"); }
    private static ItemStack cutAxis(GameTestHelper h,Focus f,String slot) {
        return take(h,f,"hit_motion","/"+slot);
    }
    private static void check(GameTestHelper h,Vec3 actual,double x,double y,double z,String stage) {
        h.assertTrue(actual.distanceToSqr(new Vec3(x,y,z))<1e-6,stage+" "+actual);
    }
    private static Cow nativeHit(ServerPlayer p,ItemStack s) {
        p.setItemInHand(MAIN_HAND,s);
        p.setYRot(0);
        var v=cow(p);
        s.hurtEnemy(v,p);
        return v;
    }

    @GameTest(template="arena",batch="hit_motion",timeoutTicks=140)
    public static void takeOnlyUpwardOrHorizontalMovement(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=blade();
            var src=held(p,s);
            try (var probe=new HitMediaWitness(p)) {
                var first=nativeHit(p,s);
                check(h,first.getDeltaMovement(),0,.8,.6,"native");
                probe.expect(h,20,GUST,BLOCK);
                var y=cutAxis(h,src,Y);
                var one=cow(p);
                one.setDeltaMovement(0,-.22,0);
                s.hurtEnemy(one,p);
                check(h,one.getDeltaMovement(),0,-.22,.6,"only forward");
                probe.expect(h,20,GUST,BLOCK);
                var xz=cutAxis(h,src,XZ);
                check(h,nativeHit(p,s).getDeltaMovement(),0,0,0,"original missing both");
                probe.expect(h,20,GUST,BLOCK);
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),xz);
                stick=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(stick));
                q.setItemInHand(MAIN_HAND,stick);
                q.setYRot(-90);
                var east=cow(q);
                east.setDeltaMovement(0,-.35,0);
                MiningGrants.hit(q,east);
                check(h,east.getDeltaMovement(),.6,-.35,0,"rotated");
                q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                var friend=ConceptRules.entity(p,q);
                give(h,friend,y);
                var v=cow(q);
                v.setDeltaMovement(.15,0,-.27);
                MiningGrants.hit(q,v);
                check(h,v.getDeltaMovement(),.15,.8,-.27,"vertical only");
                probe.expect(h,0);
                give(h,src,take(h,friend,"take/hit_motion",""));
                check(h,nativeHit(p,s).getDeltaMovement(),0,.8,0,"returned y");
                give(h,src,take(h,held(p,stick),"take/hit_motion",""));
                check(h,nativeHit(p,s).getDeltaMovement(),0,.8,.6,"restored");
                h.assertTrue(!ToolRatings.altered(s) && MiningGrants.on(s)==null,"Left motion holes");
                System.out.println("MOTION_AXES vertical=0.8 east=0.6 fall=-0.35 original=media_only restored=both");
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_motion",timeoutTicks=140)
    public static void realDamageThenStandingAndEatenMotion(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=blade();
            ConceptRules.write(s).putString("mode","motion_five");
            p.setItemInHand(MAIN_HAND,s);
            var learned=cow(p);
            p.attack(learned);
            h.assertTrue(Math.abs(learned.getDeltaMovement().y-.8)<.001,"Did not learn real attack");
            var src=held(p,s);
            var friend=ConceptRules.entity(p,q);
            give(h,friend,cutAxis(h,src,Y));
            var ordinary=cow(p);
            p.attack(ordinary);
            h.assertTrue(ordinary.getHealth()<ordinary.getMaxHealth() &&
                    ordinary.getDeltaMovement().y<.5,"Cut removed base damage or kept launch");
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var v=cow(q);
            v.setOnGround(true);
            q.attack(v);
            h.assertTrue(Math.abs(v.getDeltaMovement().y-.8)<.001,"Base knockback overwrote launch "+v.getDeltaMovement());
            var mob=EntityType.ZOMBIE.create(h.getLevel());
            mob.moveTo(p.getX(),p.getY(),p.getZ()+3,0,0);
            var carrier=ConceptRules.entity(p,mob);
            give(h,carrier,take(h,friend,"take/hit_motion",""));
            var animal=cow(p);
            animal.setOnGround(true);
            animal.hurt(mob.damageSources().mobAttack(mob),2);
            h.assertTrue(Math.abs(animal.getDeltaMovement().y-.8)<.001,"Mob launch lost");
            var stick=new ItemStack(Items.STICK);
            var hand=held(p,stick);
            give(h,hand,take(h,carrier,"take/hit_motion",""));
            p.setItemInHand(MAIN_HAND,stick);
            var struck=cow(p);
            p.attack(struck);
            h.assertTrue(Math.abs(struck.getDeltaMovement().y-.8)<.001,"Held launch lost");
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            var floor=ConceptRules.block(p,pos.below());
            give(h,floor,take(h,hand,"take/hit_motion",""));
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var stood=cow(p);
            p.attack(stood);
            h.assertTrue(Math.abs(stood.getDeltaMovement().y-.8)<.001,"Floor launch lost");
            var away=cow(q);
            q.attack(away);
            h.assertTrue(away.getDeltaMovement().y<.5,"Former carrier kept launch");
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,apple),take(h,floor,"take/hit_motion",""));
            p.setDeltaMovement(.2,-.1,.3);
            finish(p,apple);
            check(h,p.getDeltaMovement(),.2,.8,.3,"eater");
            h.assertTrue(apple.isEmpty() && p.hurtMarked && p.hasImpulse,"Missing eater impulse");
            System.out.println("MOTION_FIVE attack=real grounded=0.8 player>mob>stick>brick>apple eater=0.2,0.8,0.3");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_motion",timeoutTicks=140)
    public static void directPushIsNotVanillaKnockback(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var normal=tool("dragonbone_sword_fire");
            ConceptRules.write(normal).putString("mode","only_knockback");
            nativeHit(p,normal);
            h.assertTrue(HitEffects.slots(h.getLevel(),normal,ToolRatings.Part.MOTION).isEmpty(),
                    "Doubled knockback as raw movement");
            var s=blade();
            ConceptRules.write(s).putString("mode","motion_roles");
            p.setItemInHand(MAIN_HAND,s);
            var v=cow(p);
            var neighbor=cow(p);
            HitEffects.call(s,p,v,true,()->{
                p.addDeltaMovement(new Vec3(0,.25,0));
                v.push(.3,.15,0);
                neighbor.push(0,1,0);
                return true;
            });
            var slots=HitEffects.slots(h.getLevel(),s,ToolRatings.Part.MOTION);
            h.assertTrue(slots.equals(java.util.Set.of("user/y",Y,XZ)),"Bad motion list "+slots);
            var src=held(p,s);
            var jump=cutAxis(h,src,"user/y");
            var push=cutAxis(h,src,Y);
            v.setDeltaMovement(0,-.1,0);
            p.setDeltaMovement(Vec3.ZERO);
            HitEffects.call(s,p,v,true,()->{
                p.addDeltaMovement(new Vec3(0,.25,0));
                v.push(.3,.15,0);
                neighbor.push(0,1,0);
                return true;
            });
            check(h,p.getDeltaMovement(),0,0,0,"self suppressed");
            check(h,v.getDeltaMovement(),.3,-.1,0,"target suppressed");
            check(h,neighbor.getDeltaMovement(),0,2,0,"neighbor");
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            give(h,ConceptRules.self(p),jump);
            give(h,ConceptRules.self(p),push);
            p.setDeltaMovement(0,.5,0);
            v.setDeltaMovement(0,.4,0);
            MiningGrants.hit(p,v);
            check(h,p.getDeltaMovement(),0,.75,0,"self additive");
            check(h,v.getDeltaMovement(),0,.55,0,"target additive");
            System.out.println("MOTION_ROLES push=add self=0.75 target=0.55 neighbor=2 knockback=not_duplicated");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_motion",timeoutTicks=140)
    public static void takeFromHitPaperAndPlayerThenReturn(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=blade();
            nativeHit(p,s);
            var src=held(p,s);
            var parent=take(h,src,"on_hit/item","");
            var y=cutAxis(h,held(p,parent),Y);
            var self=ConceptRules.self(p);
            give(h,self,parent);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var v=cow(p);
            MiningGrants.hit(p,v);
            check(h,v.getDeltaMovement(),0,0,.6,"remaining parent");
            var xz=cutAxis(h,self,XZ);
            give(h,src,take(h,self,"take/on_hit",""));
            check(h,nativeHit(p,s).getDeltaMovement(),0,0,0,"returned parent");
            give(h,src,xz);
            give(h,self,y);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            try (var probe=new HitMediaWitness(p)) {
                var viewer=probe.viewer;
                viewer.setDeltaMovement(.31,-.5,0);
                MiningGrants.hit(p,viewer);
                var packet=new ClientboundSetEntityMotionPacket(viewer);
                h.assertTrue(viewer.hurtMarked && Math.abs(packet.getYa()-.8)<.001,"Player velocity packet");
                check(h,viewer.getDeltaMovement(),.31,.8,0,"player launch");
            }
            give(h,src,take(h,self,"take/hit_motion",""));
            check(h,nativeHit(p,s).getDeltaMovement(),0,.8,.6,"returned both");
            System.out.println("MOTION_PARENT paper=y player=xz restored=both player_packet_y=0.8");
            h.succeed();
        });
    }
}
