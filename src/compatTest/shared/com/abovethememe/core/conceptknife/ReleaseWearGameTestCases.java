package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.SpectralArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Observe the cost of actual releases, including the break boundary. */
final class ReleaseWearGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer owner;

    ReleaseWearGameTestCases(GameTestHelper h) {
        this.h=h;
        owner=wet(h,h.absolutePos(new BlockPos(4,4,3)));
    }

    private void flip(Focus f,boolean reverse) {
        String prefix=DirectionRules.EDIT+"wear:"+(reverse ? 0 : 1)+":direct/";
        var rows=ConceptRules.entries(f).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Expected one wear direction "+prefix);
        String request=rows.get(0).keyId()+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(f,request) && !ActionRoutes.configure(f,request),
                "Bad wear edit or stale request accepted "+request);
    }

    private void release(ItemStack stack,int ticks,int wear) {
        owner.setItemInHand(MAIN_HAND,stack);
        owner.setDeltaMovement(Vec3.ZERO);
        int before=stack.getDamageValue();
        stack.use(h.getLevel(),owner,MAIN_HAND);
        h.assertTrue(owner.getUseItem()==stack,"Cannot charge "+stack);
        owner.setOnGround(false);
        stack.releaseUsing(h.getLevel(),owner,duration(stack,owner)-ticks);
        owner.stopUsingItem();
        h.assertTrue(!stack.isEmpty() && owner.getMainHandItem()==stack && stack.getDamageValue()==before+wear,
                "Release "+ticks+"t expected damage "+(before+wear)+" got "+stack+" damage "+stack.getDamageValue());
    }

    private void shoot(ItemStack bow,int ticks,int wear) {
        int count=owner.getOffhandItem().getCount();
        release(bow,ticks,wear);
        h.assertTrue(owner.getOffhandItem().is(Items.SPECTRAL_ARROW)
                && owner.getOffhandItem().getCount()==count-(owner.getAbilities().instabuild ? 0 : 1),
                "Spectral arrow consumption changed");
        var arrows=h.getLevel().getEntitiesOfClass(AbstractArrow.class,owner.getBoundingBox().inflate(3),
                a->!a.isRemoved() && a.getOwner()==owner);
        try {
            h.assertTrue(arrows.size()==1 && arrows.get(0) instanceof SpectralArrow
                    && arrows.get(0).getDeltaMovement().z>1,"Wrong shot "+arrows);
        } finally { arrows.forEach(AbstractArrow::discard); }
    }

    private void usePick(ServerPlayer friend,ItemStack pick,int wear) {
        friend.setItemInHand(MAIN_HAND,pick);
        int before=pick.getDamageValue();
        pick.use(h.getLevel(),friend,MAIN_HAND);
        h.assertTrue(!pick.isEmpty() && pick.getDamageValue()==before+wear,
                "Transferred wear expected "+(before+wear)+" got "+pick.getDamageValue());
    }

    void bow() {
        var bow=new ItemStack(Items.BOW);
        ConceptRules.write(bow).putString("mode","wear_"+owner.getStringUUID());
        owner.setItemInHand(OFF_HAND,new ItemStack(Items.SPECTRAL_ARROW,16));
        var from=held(owner,bow);
        shoot(bow,12,1);
        shoot(bow,18,1);
        String at="/minecraft:bow@12"+ReleaseSamples.mode(UseEmissions.key(bow,Part.RELEASE_WEAR));
        var paper=take(h,from,"release_wear/item",at);
        String ticket=ConceptRules.key(paper);
        shoot(bow,12,0);
        shoot(bow,18,1);
        bow.setDamageValue(bow.getMaxDamage()-1);
        shoot(bow,12,0);

        var friend=player(h,owner.blockPosition().east(3));
        var pick=new ItemStack(Items.DIAMOND_PICKAXE);
        give(h,held(owner,pick),reload(paper));
        pick=reload(pick);
        usePick(friend,pick,1);
        friend.setGameMode(GameType.CREATIVE);
        usePick(friend,pick,0);
        friend.setGameMode(GameType.SURVIVAL);
        flip(held(owner,pick),true);
        usePick(friend,pick,-1);
        usePick(friend,pick,0);
        var back=take(h,held(owner,pick),"take/release_wear","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(pick)==null,"Lost wear ticket");
        pick.setDamageValue(4);
        usePick(friend,pick,0);
        give(h,from,reload(back));
        shoot(bow,12,-1);
        shoot(bow,18,1);
        bow.setDamageValue(1);
        shoot(bow,12,-1);
        shoot(bow,12,0);

        var again=take(h,from,"release_wear/item",at);
        flip(held(owner,again),false);
        give(h,from,reload(again));
        shoot(bow,12,1);
        owner.setGameMode(GameType.CREATIVE);
        shoot(bow,12,0);
        h.assertTrue(!ToolRatings.altered(bow),"Lingering bow wear exception");
        System.out.println("WEAR_RELEASE_BOW minecraft:bow draw12=1/0/-1/1 draw18=1 last=kept spectral=11 ammo=10 pick=1/-1/0 creative=free");
        h.succeed();
    }

    void tideRush() {
        var fork=tide(3,"wear_"+owner.getStringUUID());
        var from=held(owner,fork);
        owner.setXRot(-30);
        release(fork,8,0);
        expect(h,owner,Vec3.ZERO,"Aborted Riptide");
        h.assertTrue(HitEffects.slots(h.getLevel(),fork,Part.RELEASE_WEAR).isEmpty(),"Aborted release learned wear");
        release(fork,12,1);
        var impulse=owner.getDeltaMovement();
        h.assertTrue(impulse.y>.5 && impulse.z>1,"Missing Riptide impulse "+impulse);
        String id="/iceandfire:tide_trident";
        var paper=take(h,from,"release_wear/item",id);
        release(fork,12,0);
        expect(h,owner,impulse,"Riptide without wear");
        flip(held(owner,paper),true);
        give(h,from,reload(paper));
        release(fork,12,-1);
        expect(h,owner,impulse,"Repairing Riptide");
        var back=take(h,from,"release_wear/item",id);
        flip(held(owner,back),false);
        give(h,from,reload(back));
        release(fork,12,1);
        expect(h,owner,impulse,"Restored Riptide");
        h.assertTrue(!ToolRatings.altered(fork),"Lingering trident wear exception");
        System.out.println("WEAR_RELEASE_TIDE iceandfire:tide_trident aborted=0 wear=1/0/-1/1 impulse="+impulse);
        h.succeed();
    }
}
