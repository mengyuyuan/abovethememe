package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class OrbMealGameTestCases {
    private static final String XP="relation:xp", BACK="relation:recall:xp:";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos at;
    private final ServerPlayer owner;

    OrbMealGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        at=h.absolutePos(new BlockPos(5,4,5));
        owner=person("OrbFeeder",at.west());
        owner.getInventory().setItem(7,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
    }

    private ServerPlayer person(String name,BlockPos pos) {
        var p=OrbRelationGameTest.actor(level,new GameProfile(UUID.randomUUID(),name));
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().mayBuild=true;
        p.setPos(Vec3.atBottomCenterOf(pos));
        return p;
    }

    private boolean linked(Focus focus) {
        return ConceptRules.entries(focus).stream().anyMatch(r->!r.severed() && r.keyId().startsWith(BACK));
    }

    private ItemStack cut(Focus focus,String prefix) {
        var row=ConceptRules.entries(focus).stream().filter(r->!r.severed() && r.keyId().startsWith(prefix))
                .findFirst().orElseThrow(()->new AssertionError("Missing "+prefix+" on "+focus));
        int id=focus.target()==null ? -1 : focus.target().getId();
        var request=new SeverTraitRequestPacket(focus.mode(),id,focus.pos(),row.kind(),row.traitBit(),row.keyId(),0);
        h.assertTrue(ConceptRules.cut(focus,request) && !ConceptRules.cut(focus,request),"Repeated XP endpoint cut");
        var inv=owner.getInventory();
        h.assertTrue(inv.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Expected one relation paper");
        for (int i=0;i<36;i++) if (XP.equals(ConceptRules.key(inv.getItem(i)))) return inv.removeItemNoUpdate(i);
        throw new AssertionError("Wrong paper after XP cut");
    }

    // Only the consumer is east of the probe. A fresh orb between vanilla scans has no cached player.
    private void probe(boolean east) {
        var point=Vec3.atCenterOf(at).add(0,.3,2);
        var orb=new ExperienceOrb(level,point.x,point.y,point.z,13);
        orb.setNoGravity(true);
        orb.setDeltaMovement(Vec3.ZERO);
        orb.tickCount=2;
        h.assertTrue(level.addFreshEntity(orb),"Failed to spawn XP probe");
        try {
            orb.tick();
            var dx=orb.getX()-point.x;
            var dz=orb.getZ()-point.z;
            h.assertTrue(orb.isAlive() && orb.getValue()==13 && (east ? dx>.15 && dz<-.15 : Math.abs(dx)+Math.abs(dz)<.001),
                    "Unexpected meal attraction east="+east+" dx="+dx+" dz="+dz);
        } finally { orb.discard(); }
    }

    private void recover(Focus recipient) {
        probe(true);
        var back=cut(recipient,BACK);
        h.assertTrue(!linked(recipient),"Consumed food left a second XP endpoint");
        probe(false);
        owner.setItemInHand(MAIN_HAND,back);
        back.use(level,owner,MAIN_HAND);
        h.assertTrue(back.isEmpty() && RelationBook.get(level).current(owner.getUUID(),RelationBook.MAGNET)==null,
                "Failed to restore owner's XP relation");
    }

    void feed() {
        var cow=h.spawnWithNoFreeWill(EntityType.COW,7,4,5);
        cow.setPos(Vec3.atBottomCenterOf(at.east(2)));
        var body=ConceptRules.entity(owner,cow);
        var wheat=new ItemStack(Items.WHEAT);
        var item=held(owner,wheat);
        var paper=cut(ConceptRules.self(owner),XP);
        h.assertTrue(ConceptRules.apply(item,paper) && paper.isEmpty() && linked(item),"No XP wheat");
        owner.setItemInHand(MAIN_HAND,wheat);
        cow.setAge(100);
        cow.interact(owner,MAIN_HAND);
        h.assertTrue(wheat.getCount()==1 && !cow.isInLove() && linked(item) && !linked(body),
                "Rejected feed moved XP off the wheat");
        cow.setAge(0);
        h.assertTrue(cow.interact(owner,MAIN_HAND).consumesAction() && wheat.isEmpty() && cow.isInLove()
                && linked(body),"Accepted wheat did not transfer XP to the cow");
        recover(body);
        cow.discard();
        System.out.println("ORB_MEAL_FEED wheat=1 refused=kept accepted=cow xp=13 recut=1");
        h.succeed();
    }

    private void use(ServerPlayer p) {
        p.gameMode.useItemOn(p,level,p.getMainHandItem(),MAIN_HAND,
                new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
    }

    void cake(boolean last) {
        var diner=person("OrbDiner",at.east(2));
        level.addNewPlayer(diner);
        try {
            var block=ConceptRules.block(owner,at);
            var body=ConceptRules.entity(owner,diner);
            level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            var cake=Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES,last ? 6 : 0);
            level.setBlockAndUpdate(at,cake);
            owner.getFoodData().setFoodLevel(4);
            owner.setItemInHand(MAIN_HAND,cut(ConceptRules.self(owner),XP));
            use(owner);
            h.assertTrue(owner.getMainHandItem().isEmpty() && owner.getFoodData().getFoodLevel()==4
                    && level.getBlockState(at)==cake && linked(block),"Hungry owner ate cake instead of attaching XP");
            diner.getFoodData().setFoodLevel(20);
            use(diner);
            h.assertTrue(level.getBlockState(at)==cake && linked(block) && !linked(body),"Full diner took XP");
            diner.getFoodData().setFoodLevel(4);
            if (!last) {
                diner.setItemInHand(MAIN_HAND,new ItemStack(Items.RED_CANDLE));
                use(diner);
                h.assertTrue(level.getBlockState(at).is(Blocks.RED_CANDLE_CAKE) && linked(block)
                        && !linked(body) && diner.getFoodData().getFoodLevel()==4,"Decoration lost or consumed XP");
                diner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            }
            use(diner);
            var state=level.getBlockState(at);
            h.assertTrue((last ? state.isAir() : state.is(Blocks.CAKE) && state.getValue(CakeBlock.BITES)==1)
                    && diner.getFoodData().getFoodLevel()==6 && !linked(block) && linked(body),
                    "Bite did not move XP from the cake to its diner");
            recover(body);
        } finally { level.removePlayerImmediately(diner,Entity.RemovalReason.DISCARDED); }
        System.out.println("ORB_MEAL_"+(last ? "LAST bites=6->air" : "CANDLE red=kept bites=0->1")
                +" full=kept food=4->6 xp=13 diner=other recut=1");
        h.succeed();
    }
}
