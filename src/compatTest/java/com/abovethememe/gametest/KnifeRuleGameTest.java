package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.EntityTeleportEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeRuleGameTest {
    @GameTest(template="arena", batch="knife_boss")
    public static void bossAndMinion(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> KnifeBossGameTestCases.bossAndMinion(h));
    }

    @GameTest(template="arena", batch="knife_boss")
    public static void bossPrecisionAndThaw(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> KnifeBossGameTestCases.precisionAndThaw(h));
    }

    @GameTest(template="arena", batch="knife_storm")
    public static void distantStormAndSegment(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> KnifeBossGameTestCases.storm(h));
    }

    @GameTest(template="arena", batch="knife_storm")
    public static void stormFightersAndCataclysm(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> KnifeBossGameTestCases.fighters(h));
    }

    static ServerPlayer actor(GameTestHelper h) {
        var sp=new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"RuleCutter"));
        sp.setGameMode(GameType.SURVIVAL);
        sp.moveTo(Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4,2,4))));
        sp.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        return sp;
    }

    static ItemStack take(GameTestHelper h,RuleLayer.Focus focus,String key) {
        var user=focus.actor();
        h.assertTrue(ConceptRules.entries(focus).stream().anyMatch(e->e.keyId().equals(key)),"Missing row "+key);
        int index=focus.target()==null?-1:focus.target().getId();
        var request=new SeverTraitRequestPacket(focus.mode(),index,focus.pos(),KIND_RULE,0,key,0);
        ConceptKnifeDispatcher.handleTraitSeverRequest(user,request);
        for (int i=1;i<36;i++) {
            var item=user.getInventory().getItem(i);
            if (item.getItem() instanceof JsonTraitPaperItem)
                return ItemStack.of(user.getInventory().removeItemNoUpdate(i).serializeNBT());
        }
        throw new AssertionError("Server refused "+key);
    }

    @GameTest(template="arena",batch="rule_process",timeoutTicks=80)
    public static void graftsLeadSelfAndTargetMenus(GameTestHelper h) {
        var offer=new TraitEntry(KIND_RULE,0,"process:landing","","",false);
        var sample=new TraitEntry(KIND_NATIVE_ACTIVE_SKILL,0,"observed_strike|example:type|a","","",false);
        var locked=new TraitEntry(KIND_SELF_BORROWED,0,"locked:irreversible","","",true);
        var body=new TraitEntry(KIND_RULE,0,"gate:body","","",false);
        var item=new TraitEntry(KIND_SELF_BORROWED,0,"block_sp:example","","",false);
        for (int mode : new int[]{MODE_SELF,MODE_ENTITY}) {
            var skill=mode==MODE_SELF ? new TraitEntry(KIND_SELF_BORROWED,0,"active_skill:test","","",false)
                    : new TraitEntry(KIND_NATIVE_ACTIVE_SKILL,0,"transfer_skill|test","","",false);
            var rows=new java.util.ArrayList<>(java.util.List.of(offer,locked,sample,body,item,skill));
            TraitOrder.sort(mode,rows,null);
            h.assertTrue(rows.equals(java.util.List.of(body,item,skill,offer,locked,sample)),"Grafts buried or reordered");
            TraitOrder.sort(mode,rows,r->r==sample);
            h.assertTrue(rows.equals(java.util.List.of(body,item,skill,sample,offer,locked)),"Skill sample displaced a graft");
            var block=new java.util.ArrayList<>(java.util.List.of(offer,item));
            TraitOrder.sort(MODE_BLOCK,block,null);
            h.assertTrue(block.equals(java.util.List.of(item,offer)),"Attached block property must precede native offers");
        }
        h.succeed();
    }

    @GameTest(template="arena",batch="rule_process",timeoutTicks=100)
    public static void creativeCutKeepsSurvivalBuilding(GameTestHelper h) {
        var p=actor(h);
        var cap=SeveredCapabilityProvider.get(p).orElseThrow();
        p.setGameMode(GameType.CREATIVE);
        var card=HudConceptHandler.severHudTrait(h.getLevel(),p,cap,HudConceptHandler.KEY_HUD_GAMEMODE);
        h.assertTrue(!card.isEmpty() && HudConceptHandler.isGameModeSevered(p)
                && p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL,"Creative did not fall back to survival");
        HudConceptHandler.onPlayerTickHud(new net.minecraftforge.event.TickEvent.PlayerTickEvent(net.minecraftforge.event.TickEvent.Phase.END,p));
        var a=p.getAbilities();
        h.assertTrue(p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && a.mayBuild && !a.mayfly
                && !a.instabuild && !a.invulnerable,"Survival abilities changed on tick");
        var hit=new net.minecraftforge.event.level.BlockEvent.BreakEvent(h.getLevel(),p.blockPosition().below(),Blocks.DIRT.defaultBlockState(),p);
        HudConceptHandler.onModeSeveredBreakBlock(hit);
        h.assertFalse(hit.isCanceled(),"Survival mining was blocked");
        p.setItemInHand(InteractionHand.MAIN_HAND,card);
        card.use(h.getLevel(),p,InteractionHand.MAIN_HAND);
        h.assertTrue(card.isEmpty() && !HudConceptHandler.isGameModeSevered(p) && p.isCreative()
                && a.mayfly && a.instabuild,"Original creative core did not restore creative");

        // Old worlds recorded the forced adventure transition and the cut, but no source flag.
        p.setGameMode(GameType.ADVENTURE);
        cap.addSeveredKey(HudConceptHandler.KEY_HUD_GAMEMODE);
        HudConceptHandler.enforceModeCut(p);
        h.assertTrue(p.gameMode.getGameModeForPlayer()==GameType.SURVIVAL && p.mayBuild(),"Legacy creative cut stayed in adventure");
        h.succeed();
    }

    @GameTest(template="arena",batch="rule_process",timeoutTicks=100)
    public static void pauseAndResumeOneRealDeath(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var actor=actor(h);
            var target=h.spawnWithNoFreeWill(EntityType.PIG,6,2,4);
            var focus=ConceptRules.entity(actor,target);
            var paper=take(h,focus,"process:death");
            var stale=paper.copy();
            target.hurt(actor.damageSources().playerAttack(actor),100);
            h.assertTrue(target.isAlive() && target.getHealth()==1,"Death was not suspended");
            target.tick();
            h.assertTrue(target.deathTime==0 && target.isAlive(),"Suspended death advanced");
            actor.getInventory().setItem(1,paper);
            var handle=take(h,focus,"process:recover");
            h.assertTrue(!handle.getTag().getUUID("id").equals(stale.getTag().getUUID("id"))
                    && actor.getInventory().getItem(2).isEmpty(),"Reissuing a handle left an obsolete copy");
            h.assertFalse(ConceptRules.apply(focus,stale),"Old handle replayed");
            h.assertTrue(ConceptRules.apply(focus,handle) && handle.isEmpty() && target.isDeadOrDying(),"Did not commit death once");
            target.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="rule_process",timeoutTicks=100)
    public static void resumeArrivalOnceAndKeepDestination(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var actor=actor(h);
            var target=h.spawnWithNoFreeWill(EntityType.PIG,5,2,4);
            var focus=ConceptRules.entity(actor,target);
            var paper=take(h,focus,"process:arrival");
            var old=target.position();
            var dest=old.add(3,0,0);
            var command=new EntityTeleportEvent.TeleportCommand(target,dest.x,dest.y,dest.z);
            MinecraftForge.EVENT_BUS.post(command);
            h.assertTrue(command.isCanceled() && target.position().equals(old),"Arrival was not detached");
            var stale=paper.copy();
            h.assertTrue(ConceptRules.apply(focus,paper) && target.position().distanceToSqr(dest)<.01,"Did not reach stored arrival");
            h.assertFalse(ConceptRules.apply(focus,stale),"Could repeat a completed arrival");
            target.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="rule_process",timeoutTicks=100)
    public static void stopAtSurfaceAndResume(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var actor=actor(h);
            var subject=h.spawnWithNoFreeWill(EntityType.PIG,6,3,4);
            var surface=subject.blockPosition().below();
            h.getLevel().setBlockAndUpdate(surface,Blocks.STONE.defaultBlockState());
            var focus=ConceptRules.entity(actor,subject);
            var paper=take(h,focus,"process:landing");
            subject.setPos(surface.getX()+.5,surface.getY()+1.7,surface.getZ()+.5);
            subject.setOnGround(false);
            subject.fallDistance=6f;
            subject.setDeltaMovement(0,-.8,0);
            for (int i=0;i<4;i++) ProcessCuts.tick(new LivingEvent.LivingTickEvent(subject));
            h.assertTrue(Math.abs(subject.getY()-surface.getY()-1.12)<.01 && subject.fallDistance==0,"Did not stop above impact");
            h.assertTrue(ConceptRules.apply(focus,paper),"Could not resume fall");
            var tick=new LivingEvent.LivingTickEvent(subject);
            ProcessCuts.tick(tick);
            h.assertFalse(tick.isCanceled(),"Released subject still frozen");
            subject.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="rule_process",timeoutTicks=100)
    public static void rainLosesTimeAndKeepsItsEdge(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var actor=actor(h);
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(6,2,4));
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            var focus=ConceptRules.block(actor,pos);
            var rain=ConceptRules.paper("process:rain","rain","rain");
            rain.getTag().putInt("time",100);
            var edge=take(h,ConceptRules.self(actor),"blade:edge");
            h.assertTrue(ConceptRules.apply(ConceptRules.item(actor,MODE_CONTAINER_SLOT,rain),edge),"Cannot give rain the knife edge");
            h.assertTrue(ConceptRules.apply(focus,rain),"Could not start shower");
            var pig=h.spawnWithNoFreeWill(EntityType.PIG,6,3,4);
            pig.setRemainingFireTicks(80);
            ProcessFields.get(level).advance(level);
            h.assertFalse(pig.isOnFire(),"No actual rain contact");
            var returned=take(h,focus,"blade:drops");
            h.assertTrue(ConceptRules.apply(ConceptRules.item(actor,MODE_CONTAINER_SLOT,actor.getMainHandItem()),returned),"Cannot recover edge from shower");
            var rest=take(h,focus,"process:rain");
            h.assertTrue(rest.getTag().getInt("time")==95 && !rest.getTag().getBoolean("blade"),"Duration or blade was reset");
            pig.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="rule_process",timeoutTicks=100)
    public static void bladeIsReversibleAndReverseCutTouchesOnlyCaster(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var user=actor(h);
            var knife=user.getMainHandItem();
            var other=h.spawnWithNoFreeWill(EntityType.PIG,6,2,4);
            var sheet=take(h,ConceptRules.self(user),"blade:direction");
            var cap=SeveredCapabilityProvider.get(user).orElseThrow();
            ConceptKnifeDispatcher.handleEntityLeftClick(user,other);
            h.assertTrue(cap.getSeveredJsonMask()!=0 && other.getHealth()==other.getMaxHealth(),"Reverse cut affected the wrong side");
            h.assertFalse(ConceptRules.apply(ConceptRules.item(user,MODE_CONTAINER_SLOT,new ItemStack(ModItems.CONCEPT_KNIFE.get())),sheet),"Could duplicate a blade");
            h.assertTrue(ConceptRules.apply(ConceptRules.item(user,MODE_CONTAINER_SLOT,knife),sheet) && !BladeRules.altered(knife),"Cannot repair direction");
            user.getInventory().setItem(1,ItemStack.EMPTY);
            var eyes=take(h,ConceptRules.self(user),"blade:read");
            h.assertTrue(BladeRules.blind(user) && ConceptRules.apply(ConceptRules.self(user),eyes),"Gaze failed");
            var back=take(h,ConceptRules.self(user),"blade:eyes");
            h.assertTrue(ConceptRules.apply(ConceptRules.item(user,MODE_CONTAINER_SLOT,knife),back) && !BladeRules.blind(user),"Gaze could not return");
            take(h,ConceptRules.self(user),"blade:identity");
            h.assertFalse(ConceptBladeAttachment.isConceptBlade(knife),"Identity still active");
            for (int i=0;i<1200;i++) BladeRules.tickIdentity(knife);
            h.assertTrue(ConceptBladeAttachment.isConceptBlade(knife),"Identity failed to recover");
            other.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="rule_channels",timeoutTicks=120)
    public static void splitFireBreathDoesNotFreezeOrHurtWithCues(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var user=actor(h);
            var skill=JsonTraitPaperItem.createNativeSkillPaper("dragon_breath|iceandfire:fire_dragon|Fire","fire_dragon");
            user.setItemInHand(InteractionHand.OFF_HAND,skill);
            if (!net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(
                    net.minecraft.resources.ResourceLocation.tryParse("iceandfire:fire_dragon"))) {
                var focus=ConceptRules.item(user,MODE_OFFHAND_ITEM,skill);
                h.assertTrue(ConceptRules.entries(focus).stream().noneMatch(r->r.keyId().startsWith("channel:")),
                        "Split exposed without the original dependency");
                var source=h.spawnWithNoFreeWill(EntityType.PIG,4,2,5);
                var target=h.spawnWithNoFreeWill(EntityType.COW,4,2,9);
                float hp=target.getHealth();
                for (String key:java.util.List.of(ConceptRules.key(skill),
                        "skill_effect|dragon_breath/iceandfire:fire_dragon|Fire",
                        "skill_cues|dragon_breath/iceandfire:fire_dragon|Fire")) {
                    var old=JsonTraitPaperItem.createNativeSkillPaper(key,"fire_dragon");
                    h.assertTrue(SkillAssessment.describe(key).contains("继续观察")
                            && !NativeMobMechanicEngine.castSkillFromHost(h.getLevel(),source,target,key)
                            && !NativeMobMechanicEngine.castSkillSpec(h.getLevel(),user,key)
                            && JsonTraitPaperItem.applyPaperPermanentlyToEntity(h.getLevel(),target,old)==null
                            && !ConceptItemGrafting.canGraft(new ItemStack(Items.STICK),old)
                            && !BlockSkillGrafts.supports(old.getTag())
                            && ConceptRules.key(old).equals(key) && old.getCount()==1,"Inactive sheet escaped: "+key);
                }
                h.assertTrue(target.getHealth()==hp && !target.isOnFire()
                        && !user.getPersistentData().contains(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN),"Phantom cast");
                System.out.println("SKILL_PROOF absent=iceandfire:fire_dragon retained=3 split=0 damage=0 cooldown=0");
                h.succeed();
                return;
            }
            var fx=take(h,ConceptRules.item(user,MODE_OFFHAND_ITEM,skill),"channel:cues");
            var source=h.spawnWithNoFreeWill(EntityType.PIG,4,2,5);
            var target=h.spawnWithNoFreeWill(EntityType.COW,4,2,9);
            var level=h.getLevel();
            float hp=target.getHealth();
            h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,source,target,ConceptRules.key(fx)),"Cannot cast breath cues");
            h.assertTrue(target.getHealth()==hp && !target.isOnFire(),"Visuals already caused damage");
            h.runAfterDelay(19,()->{
                h.assertTrue(target.getHealth()==hp && !target.isOnFire(),"Delayed cues damaged the target");
                source.discard();
                var caster=h.spawnWithNoFreeWill(EntityType.PIG,4,2,5);
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level,caster,target,ConceptRules.key(skill)),"Cannot cast separated damage");
                h.assertTrue(target.getHealth()<hp && target.isOnFire() && target.getTicksFrozen()==0,"Wrong dragon element or no effect");
                caster.discard();
                target.discard();
                h.succeed();
            });
        });
    }

    @GameTest(template="arena",batch="rule_building",timeoutTicks=100)
    public static void growBuildingWithRealMaterials(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var actor=actor(h);
            var level=h.getLevel();
            level.addNewPlayer(actor);
            try {
                var pos=h.absolutePos(new BlockPos(7,2,4));
                var sapling=pos.south(2);
                level.setBlockAndUpdate(sapling.below(),Blocks.DIRT.defaultBlockState());
                level.setBlockAndUpdate(sapling,Blocks.OAK_SAPLING.defaultBlockState().setValue(SaplingBlock.STAGE,1));
                var sheet=take(h,ConceptRules.block(actor,sapling),"process:growth");
                h.assertTrue(level.getBlockState(sapling).getValue(SaplingBlock.STAGE)==0,"No growth removed");
                level.setBlockAndUpdate(pos,Blocks.BRICKS.defaultBlockState());
                level.setBlockAndUpdate(pos.east(),Blocks.BRICKS.defaultBlockState());
                actor.getInventory().setItem(3,new ItemStack(Items.BRICKS,3));
                h.assertTrue(ConceptRules.apply(ConceptRules.block(actor,pos),sheet),"No growth graft");
                var data=ProcessFields.get(level);
                for (int i=0;i<16;i++) data.advance(level);
                h.assertTrue(level.getBlockState(pos.above(2)).is(Blocks.BRICKS)
                        && level.getBlockState(pos.east().above()).is(Blocks.BRICKS)
                        && level.isEmptyBlock(pos.east().above(2))
                        && actor.getInventory().countItem(Items.BRICKS)==0,"Incorrect cost or disconnected new layer");
                h.succeed();
            } finally {
                level.removePlayerImmediately(actor,net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
            }
        });
    }
}
