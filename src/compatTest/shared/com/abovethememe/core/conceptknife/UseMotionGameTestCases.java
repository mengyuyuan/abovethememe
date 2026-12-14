package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class UseMotionGameTestCases {
    private static final ToolRatings RULE=new ToolRatings();
    private static final Vec3 BASE=new Vec3(.17,.28,-.21);

    static ItemStack tool(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(name)).orElseThrow());
    }

    static ItemStack take(GameTestHelper h,Focus f,String path,String suffix) {
        var items=ConceptRules.entries(f);
        var matches=items.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/")
                && r.keyId().endsWith(suffix)).map(r->r.keyId().substring(ToolRatings.PREFIX.length())).toList();
        h.assertTrue(matches.size()==1,"Missing "+path+" "+suffix+" in "+items.stream().map(r->r.keyId()).toList());
        var key=matches.get(0);
        var paper=RULE.cut(f,key);
        h.assertTrue(!paper.isEmpty() && RULE.cut(f,key).isEmpty(),"Duplicate "+key);
        return paper;
    }

    static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Failed to give "+ConceptRules.key(paper));
    }

    static void expect(GameTestHelper h,LivingEntity actor,Vec3 velocity,String stage) {
        h.assertTrue(actor.getDeltaMovement().distanceToSqr(velocity)<1e-8,
                stage+" expected "+velocity+" got "+actor.getDeltaMovement());
    }

    static ItemStack tide(int enchant,String mode) {
        var tool=tool("iceandfire:tide_trident");
        ConceptRules.write(tool).putString("mode",mode);
        if (enchant>0) riptide(tool,enchant);
        return tool;
    }

    private static void launch(GameTestHelper h,ServerPlayer p,ItemStack trident,boolean ground,int ticks) {
        p.setItemInHand(MAIN_HAND,trident);
        p.setYRot(0);
        p.setXRot(-30);
        p.setDeltaMovement(Vec3.ZERO);
        trident.use(h.getLevel(),p,MAIN_HAND);
        h.assertTrue(p.isUsingItem(),"Cannot charge "+trident);
        p.setOnGround(ground);
        trident.releaseUsing(p.level(),p,duration(trident,p)-ticks);
        p.stopUsingItem();
    }

    static void five(GameTestHelper h) {
        var level=h.getLevel();
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=wet(h,pos);
        var q=player(h,pos.east(2));
        var trident=tide(3,"flight");
        launch(h,p,trident,false,8);
        h.assertTrue(HitEffects.slots(level,trident,Part.RELEASE_MOTION).isEmpty(),"Aborted release learned");
        launch(h,p,trident,false,12);
        var initial=p.getDeltaMovement();
        h.assertTrue(initial.y>.5 && initial.z>1 && trident.getDamageValue()==1,"No Riptide "+initial);
        h.assertTrue(HitEffects.slots(level,tide(0,"flight"),Part.RELEASE_MOTION).isEmpty()
                && HitEffects.slots(level,tide(1,"flight"),Part.RELEASE_MOTION).isEmpty()
                && HitEffects.slots(level,tide(3,"alternate"),Part.RELEASE_MOTION).isEmpty(),"Cross-variant sample");
        var from=held(p,trident);
        var dash=take(h,from,"release_motion/item","/user/xz");
        launch(h,p,trident,false,18);
        expect(h,p,new Vec3(0,initial.y,0),"Lost uncut lift");
        var stick=reload(new ItemStack(Items.STICK));
        give(h,held(p,stick),dash);
        stick=reload(stick);
        q.setYRot(-90);
        q.setDeltaMovement(BASE);
        q.setItemInHand(MAIN_HAND,stick);
        stick.use(level,q,MAIN_HAND);
        var turned=BASE.add(initial.z,0,0);
        expect(h,q,turned,"Transferred relative impulse");
        h.assertTrue(q.hurtMarked && HitEffects.slots(level,stick,Part.USE_MOTION).isEmpty(),"Velocity sync or replay learning");
        var player=ConceptRules.entity(p,q);
        give(h,player,take(h,held(p,stick),"take/release_motion",""));
        q.setDeltaMovement(BASE);
        stick.use(level,q,MAIN_HAND);
        expect(h,q,BASE,"Old stick fired");
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(q).stream().filter(UseGrants::skill)
                .findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,q,skill),"No body skill");
        expect(h,q,turned,"Body");
        var hen=EntityType.CHICKEN.create(level);
        hen.moveTo(p.getX(),p.getY(),p.getZ()+1,90,0);
        var bird=ConceptRules.entity(p,hen);
        give(h,bird,take(h,player,"take/release_motion",""));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,q,skill),"Stale selector");
        hen.setDeltaMovement(BASE);
        ActionRoutes.natural(hen,false);
        expect(h,hen,BASE.add(-initial.z,0,0),"Chicken");
        level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(p,pos);
        give(h,floor,take(h,bird,"take/release_motion",""));
        q.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,-90,0);
        q.setDeltaMovement(Vec3.ZERO);
        q.move(MoverType.SELF,new Vec3(0,-.1,0));
        h.assertTrue(Math.abs(q.getDeltaMovement().x-initial.z)<1e-4,"No push on actual step "+q.getDeltaMovement());
        ActionSites.stepped(level,pos,q);
        h.assertTrue(Math.abs(q.getDeltaMovement().x-initial.z)<1e-4,"Repeated floor boost");
        give(h,from,take(h,floor,"take/release_motion",""));
        launch(h,p,trident,false,12);
        expect(h,p,initial,"Return");
        var vertical=take(h,from,"release_motion/item","/user/y");
        launch(h,p,trident,false,12);
        expect(h,p,new Vec3(0,0,initial.z),"Cut y");
        var apple=new ItemStack(Items.APPLE);
        give(h,held(p,apple),vertical);
        q.setDeltaMovement(BASE);
        q.setItemInHand(MAIN_HAND,apple);
        q.getFoodData().setFoodLevel(8);
        apple.use(level,q,MAIN_HAND);
        q.stopUsingItem();
        expect(h,q,BASE,"Half bite");
        finish(q,apple);
        expect(h,q,BASE.add(0,initial.y,0),"Lift on finish");
        h.assertTrue(apple.isEmpty() && trident.getDamageValue()==4,"Wrong consumption or wear");
        System.out.println("DASH_FIVE tideIII="+initial+" abort=0 bare=0 lower=0 alternate=0 stick=turned selector=1 chicken=1 actual_step=1/0 apple=0/1 wear=4");
        h.succeed();
    }

    static void grounded(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=wet(h,pos);
        var q=player(h,pos.east(2));
        var fork=tide(2,"ground");
        var from=held(p,fork);
        var before=p.getY();
        launch(h,p,fork,true,15);
        double delta=p.getY()-before;
        var impulse=p.getDeltaMovement();
        h.assertTrue(delta>1 && delta<1.3,"No ground step "+delta);
        var step=take(h,from,"release_motion/item","/step/y");
        var lifted=p.getY();
        launch(h,p,fork,true,15);
        h.assertTrue(Math.abs(p.getY()-lifted)<1e-6,"Cut step still ran");
        expect(h,p,impulse,"Step cut touched momentum");
        var bone=new ItemStack(Items.BONE);
        give(h,held(p,bone),step);
        q.setItemInHand(MAIN_HAND,bone);
        q.setDeltaMovement(BASE);
        double base=q.getY();
        bone.use(q.level(),q,MAIN_HAND);
        h.assertTrue(Math.abs(q.getY()-base-delta)<1e-6,"Lost step "+q.getY());
        expect(h,q,BASE,"Direct step changed velocity");
        q.moveTo(q.getX(),base,q.getZ(),0,0);
        h.getLevel().setBlockAndUpdate(q.blockPosition().above(2),Blocks.STONE.defaultBlockState());
        bone.use(q.level(),q,MAIN_HAND);
        var stopped=q.getY()-base;
        h.assertTrue(stopped>=0 && stopped<.3,"Passed through ceiling "+stopped);
        give(h,from,take(h,held(p,bone),"take/release_motion",""));
        launch(h,p,fork,true,15);
        h.assertTrue(Math.abs(p.getY()-lifted-delta)<1e-6 && !ToolRatings.altered(fork),"Ground step did not return");
        System.out.println("DASH_STEP ground="+delta+" ceiling="+stopped+" separate=1/0/1");
        h.succeed();
    }

    private static void perform(ServerPlayer p,ServerPlayer q,ItemStack stack,int elapsed,double forward) {
        int remain=elapsed<0 ? -1 : duration(stack,p)-elapsed;
        p.setDeltaMovement(Vec3.ZERO);
        q.setDeltaMovement(Vec3.ZERO);
        try (var source=AbilitySource.enter(p,stack,remain)) {
            UseEmissions.invoke(stack,p,elapsed>=0,true,()->{
                if (elapsed<0) p.setDeltaMovement(new Vec3(0,.75,forward));
                else p.push(0,.75,forward);
                q.push(.3,.4,.5);
                return true;
            });
        }
    }

    static void phases(GameTestHelper h) {
        var pos=h.absolutePos(new BlockPos(5,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(2));
        var stack=new ItemStack(Items.BOW);
        ConceptRules.write(stack).putString("mode","phases");
        p.setItemInHand(MAIN_HAND,stack);
        var src=held(p,stack);
        perform(p,q,stack,-1,3);
        perform(p,q,stack,5,1);
        perform(p,q,stack,9,2);
        var suffix="@5"+ReleaseSamples.mode(UseEmissions.key(stack,Part.RELEASE_MOTION));
        var first=take(h,src,"release_motion/item","/user/xz"+suffix);
        h.assertTrue(RULE.cut(src,"release_motion/item/minecraft:bow/user/xz").isEmpty(),"Overlapping cut");
        perform(p,q,stack,5,1);
        expect(h,p,new Vec3(0,.75,0),"5 tick release");
        expect(h,q,new Vec3(.3,.4,.5),"Other participant");
        perform(p,q,stack,9,2);
        expect(h,p,new Vec3(0,.75,2),"9 tick release");
        perform(p,q,stack,-1,3);
        expect(h,p,new Vec3(0,.75,3),"Press intact");
        p.setDeltaMovement(Vec3.ZERO);
        UseEmissions.predict(stack,p,duration(stack,p)-5,()->{p.push(.1,.22,.3);return true;});
        expect(h,p,new Vec3(0,.22,0),"Predicted push");
        var press=take(h,src,"use_motion/item","/user/xz");
        perform(p,q,stack,-1,3);
        expect(h,p,new Vec3(0,.75,0),"Press after cut");
        var bone=new ItemStack(Items.BONE);
        var book=new ItemStack(Items.BOOK);
        give(h,held(p,bone),press);
        give(h,held(p,book),first);
        q.setDeltaMovement(BASE);
        q.setItemInHand(MAIN_HAND,bone);
        bone.use(q.level(),q,MAIN_HAND);
        expect(h,q,new Vec3(0,BASE.y,3),"Set from press");
        q.setDeltaMovement(BASE);
        q.setItemInHand(MAIN_HAND,book);
        book.use(q.level(),q,MAIN_HAND);
        expect(h,q,BASE.add(0,0,1),"Impulse from 5 tick release");
        give(h,src,take(h,held(p,bone),"take/use_motion",""));
        give(h,src,take(h,held(p,book),"take/release_motion",""));
        perform(p,q,stack,5,1);
        expect(h,p,new Vec3(0,.75,1),"Restored 5");
        perform(p,q,stack,-1,3);
        expect(h,p,new Vec3(0,.75,3),"Restored press");
        System.out.println("DASH_PHASE controlled press=set release=add 5t=1/0/1 9t=2 bystander=ok prediction_guard=ok");
        h.succeed();
    }
}
