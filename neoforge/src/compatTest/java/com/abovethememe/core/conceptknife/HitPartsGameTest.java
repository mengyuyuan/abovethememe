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
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.*;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HitPartsGameTest {
    private static final String SWORD="iceandfire:dragonbone_sword_fire";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack sword() {
        var s=new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(SWORD)).orElseThrow());
        s.setDamageValue(7);
        return s;
    }
    private static ItemStack take(GameTestHelper h,Focus f,String path) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+path+"/"))
                .findFirst().orElseThrow(()->new AssertionError("No "+path+" in "+rows.stream().map(r->r.keyId()).toList()));
        var key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(f,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(f,key).isEmpty(),"Missing or duplicate "+path);
        return paper;
    }
    private static ItemStack remove(GameTestHelper h,Focus f) { return take(h,f,"take/on_hit"); }
    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Cannot apply "+ConceptRules.key(paper));
    }
    private static Cow cow(LivingEntity user) {
        var victim=EntityType.COW.create(user.level());
        victim.moveTo(user.getX(),user.getY(),user.getZ()+1,0,0);
        return victim;
    }
    private static void check(GameTestHelper h,Cow v,boolean fire,boolean push,String stage) {
        var motion=v.getDeltaMovement();
        h.assertTrue((fire ? v.getRemainingFireTicks()==100 : !v.isOnFire()) &&
                Math.abs(motion.z-(push ? 1 : 0))<.001 && Math.abs(motion.x)<.001,
                stage+" fire="+v.getRemainingFireTicks()+" movement="+motion);
    }
    private static void original(GameTestHelper h,ServerPlayer p,ItemStack s,boolean fire,boolean push) {
        p.setItemInHand(MAIN_HAND,s);
        var target=cow(p);
        s.hurtEnemy(target,p);
        check(h,target,fire,push,"original");
    }
    private static void borrowed(GameTestHelper h,ServerPlayer p,boolean fire,boolean push) {
        var target=cow(p);
        MiningGrants.hit(p,target);
        check(h,target,fire,push,"borrowed");
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void flameAndForceChangeHandsIndependently(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=sword();
            ConceptRules.write(s).putString("mode","parts_first");
            p.setItemInHand(MAIN_HAND,s);
            var first=cow(p);
            p.attack(first);
            h.assertTrue(first.isOnFire(),"Native attack failed");
            var source=held(p,s);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),take(h,source,"hit_fire/item"));
            original(h,p,s,false,true);
            give(h,ConceptRules.entity(p,q),take(h,source,"hit_push/item"));
            original(h,p,s,false,false);
            p.setItemInHand(MAIN_HAND,stick);
            borrowed(h,p,true,false);
            var second=cow(p);
            p.attack(second);
            h.assertTrue(second.getRemainingFireTicks()==100,"Stick attack failed");
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var east=cow(q);
            east.moveTo(q.getX()+1,q.getY(),q.getZ(),0,0);
            MiningGrants.hit(q,east);
            h.assertTrue(!east.isOnFire() && Math.abs(east.getDeltaMovement().x-1)<.001
                    && Math.abs(east.getDeltaMovement().z)<.001,"Stale angle "+east.getDeltaMovement());
            System.out.println("HIT_SPLIT actual_attack=learned original=push_then_none stick=fire100 friend=east1");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void remainingHitReturnsWithItsHoles(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var s=sword();
            original(h,p,s,true,true);
            var source=held(p,s);
            var fire=take(h,source,"hit_fire/item");
            var friend=ConceptRules.entity(p,q);
            give(h,friend,take(h,source,"on_hit/item"));
            original(h,p,s,false,false);
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            borrowed(h,q,false,true);
            give(h,source,remove(h,friend));
            original(h,p,s,false,true);
            give(h,source,fire);
            h.assertTrue(!ToolRatings.altered(s) && MiningGrants.on(s)==null,"Child pasted instead of restored");
            original(h,p,s,true,true);
            System.out.println("HIT_HOLES child_first=fire parent=push returned=push restored=both");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void cutFromHitPaperAndFromTheFloor(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var s=sword();
            original(h,p,s,true,true);
            var parent=take(h,held(p,s),"on_hit/item");
            var fire=take(h,held(p,parent),"hit_fire/hit/paper");
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            var floor=ConceptRules.block(p,pos.below());
            give(h,floor,parent);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            borrowed(h,p,false,true);
            var push=take(h,floor,"hit_push/hit/on_hit");
            borrowed(h,p,false,false);
            give(h,floor,fire);
            borrowed(h,p,true,false);
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,apple),take(h,floor,"hit_fire/hit/on_hit"));
            give(h,floor,push);
            borrowed(h,p,false,true);
            finish(p,apple);
            h.assertTrue(apple.isEmpty() && p.getRemainingFireTicks()==100,"Meal failed "+p.getRemainingFireTicks());
            System.out.println("HIT_RECUT paper=fire floor=push_then_none_then_fire_then_push apple=fire100");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="hit_parts",timeoutTicks=120)
    public static void hitScopeAndSampleSurviveIsolation(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var s=sword();
            ConceptRules.write(s).putString("mode","scope_isolated");
            var part=ToolRatings.Part.IGNITE;
            h.assertTrue(HitEffects.observed(h.getLevel(),s,part)==null,"Wrong variant");
            original(h,p,s,true,true);
            var saved=new CompoundTag();
            ObservedItemUse.get(h.getLevel()).hits.save(saved);
            var again=new CompoundTag();
            ObservedItemUse.load(saved).hits.save(again);
            h.assertTrue(!saved.isEmpty() && saved.equals(again),"Hit sample lost");
            take(h,held(p,s),"hit_fire/item");
            var primary=cow(p);
            var other=cow(p);
            try {
                HitEffects.call(s,p,primary,true,()->{
                    ToolWorkHooks.ignite(primary,5);
                    ToolWorkHooks.ignite(other,3);
                    throw new IllegalStateException("test");
                });
            } catch (IllegalStateException expected) {
                h.assertTrue("test".equals(expected.getMessage()),"Unexpected exception");
            }
            h.assertTrue(!primary.isOnFire() && other.getRemainingFireTicks()==60,"Wrong victim");
            ToolWorkHooks.ignite(primary,2);
            h.assertTrue(primary.getRemainingFireTicks()==40,"Leaked suppression");
            System.out.println("HIT_SCOPE variant=isolated reload=ok neighbor=60 outside=40");
            h.succeed();
        });
    }
}
