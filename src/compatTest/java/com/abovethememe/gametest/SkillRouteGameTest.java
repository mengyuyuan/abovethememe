package com.abovethememe.gametest;

import com.abovethememe.core.conceptknife.*;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Direction;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SkillRouteGameTest {
    private static final String FIRE="dragon_breath|iceandfire:fire_dragon|Fire";

    public static final class Probe {
        private int count;
        @SubscribeEvent public void fire(LivingEvent event) {
            if (event.getClass().getName().equals("com.github.alexthe666.iceandfire.api.event.DragonFireEvent")) count++;
        }
        void check(GameTestHelper h, Mob dragon, int expect) {
            count=0;
            try {
                dragon.getClass().getMethod("stimulateFire",double.class,double.class,double.class,int.class)
                        .invoke(dragon,dragon.getX(),dragon.getY()+2,dragon.getZ()+3,0);
            } catch (ReflectiveOperationException e) {throw new AssertionError(e);}
            h.assertTrue(count==expect,"Wrong native callback count "+count+" expected "+expect);
        }
    }

    private static ItemStack take(GameTestHelper h, ServerPlayer hand, String key) {
        for (int i=1;i<36;i++) {
            var stack=hand.getInventory().getItem(i);
            if (!stack.isEmpty() && key.equals(ConceptRules.key(stack)))
                return ItemStack.of(hand.getInventory().removeItemNoUpdate(i).save(new CompoundTag()));
        }
        throw new AssertionError("Missing return "+key);
    }

    @GameTest(template="arena",batch="skill_native_dragon",timeoutTicks=100)
    public static void actualDragonCallbackAndReturn(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var level=h.getLevel();
            var hand=KnifeRuleGameTest.actor(h);
            var probe=new Probe();
            MinecraftForge.EVENT_BUS.register(probe);
            try {
                for (String element:List.of("fire","ice","lightning")) {
                    var id=ResourceLocation.tryParse("iceandfire:"+element+"_dragon");
                    var dragon=(Mob)ForgeRegistries.ENTITY_TYPES.getValue(id).create(level);
                    dragon.moveTo(hand.getX(),135,hand.getZ());
                    var cap=SeveredCapabilityProvider.get(dragon).orElseThrow();
                    var key=NativeMobMechanicEngine.detectNativeActiveSkill(dragon);
                    h.assertTrue(key.startsWith("dragon_breath|"+id+"|") && SkillAssessment.describe(key).contains("实测部分可用"),
                            "Incorrect source "+key);
                    probe.check(h,dragon,1);
                    h.assertTrue(ModMechanicInspector.severNativeActiveSkill(level,dragon,cap,key,hand),"Cannot cut "+key);
                    var paper=take(h,hand,key);
                    probe.check(h,dragon,0);
                    h.assertTrue(!ModMechanicInspector.severNativeActiveSkill(level,dragon,cap,key,hand),"Cut twice");
                    hand.setItemInHand(InteractionHand.OFF_HAND,paper);
                    paper.use(level,hand,InteractionHand.OFF_HAND);
                    h.assertTrue(paper.isEmpty() && NativeMobMechanicEngine.collectAllAvailableActiveSkills(hand).contains(key),"Cannot learn "+key);
                    var victim=h.spawnWithNoFreeWill(EntityType.RAVAGER,4,2,9);
                    victim.setNoGravity(true);
                    hand.setYRot(0);
                    hand.setXRot(0);
                    float hp=victim.getHealth();
                    NativeMobMechanicEngine.castActiveSkill(hand,false);
                    float loss=hp-victim.getHealth();
                    long cd=hand.getPersistentData().getLong(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN)-level.getGameTime();
                    h.assertTrue(cd==20 && loss>0 && !NativeMobMechanicEngine.castSkillSpec(level,hand,key),
                            "Player G failed "+key+" damage="+loss+" cd="+cd);
                    victim.discard();
                    ConceptKnifeDispatcher.severBorrowedTrait(level,hand,hand,"active_skill:"+key);
                    var back=take(h,hand,key);
                    h.assertTrue(!NativeMobMechanicEngine.collectAllAvailableActiveSkills(hand).contains(key)
                            && JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,dragon,back)!=null
                            && cap.getBorrowedActiveSkills().isEmpty(),"Original not restored");
                    probe.check(h,dragon,1);
                    System.out.println("SKILL_PROOF dragon="+id+" nativeCallbacks=1/0/1 playerG="+loss+" cd="+cd+" second=0");
                    dragon.discard();
                    hand.getPersistentData().remove(NativeMobMechanicEngine.TAG_SKILL_COOLDOWN);
                }
            } finally { MinecraftForge.EVENT_BUS.unregister(probe); }
            h.succeed();
        });
    }

    private static void tick(Mob carrier) {
        carrier.tickCount=40+Math.floorMod(-carrier.getId(),10);
        NativeMobMechanicEngine.onLivingTickBioPassivesAndAllies(new LivingEvent.LivingTickEvent(carrier));
    }

    @GameTest(template="arena",batch="skill_directed_mob",timeoutTicks=100)
    public static void noAutomaticAttackOrEatingWithoutDirection(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var level=h.getLevel();
            var paper=JsonTraitPaperItem.createNativeSkillPaper(FIRE,"Fire");
            h.assertTrue(!ConceptItemGrafting.graftTraitOntoItem(new ItemStack(Items.APPLE),paper)
                    && paper.getCount()==1 && ConceptRules.key(paper).equals(FIRE),"Food claimed an aimed attack");
            var host=h.spawnWithNoFreeWill(EntityType.WOLF,4,2,5);
            var owner=KnifeRuleGameTest.actor(h);
            host.tame(owner);
            var target=h.spawnWithNoFreeWill(EntityType.RAVAGER,4,2,9);
            float hp=target.getHealth();
            h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,host,paper)!=null
                    && JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,host,paper)==null,"Duplicate grant");
            tick(host);
            h.assertTrue(target.getHealth()==hp && !target.isOnFire(),"Host guessed a target");
            host.setTarget(target);
            tick(host);
            h.assertTrue(target.getHealth()<hp && target.isOnFire() && owner.getUUID().equals(host.getOwnerUUID())
                    && host.getPersistentData().getLong("abovethememe:mob_skill_cd")==level.getGameTime()+60,
                    "Aimed host did not fire or changed owner");
            System.out.println("SKILL_PROOF wolf=0/1 owner=kept cooldown=60 apple=refused paper=1");
            host.discard();
            target.discard();
            h.succeed();
        });
    }

    private static CompoundTag saved(GameTestHelper h,BlockPos at) {
        var state=BlockMechanicManager.BlockSeverSavedData.get(h.getLevel()).save(new CompoundTag());
        for (var entry:state.getList("grafts",10))
            if (entry instanceof CompoundTag tag && tag.getLong("p")==at.asLong()) return tag.getCompound("abilities");
        return new CompoundTag();
    }

    @GameTest(template="arena",batch="skill_directed_block",timeoutTicks=100)
    public static void risingEdgeReplaysOneDirectedCueOnly(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var level=h.getLevel();
            var owner=KnifeRuleGameTest.actor(h);
            owner.getAbilities().mayBuild=true;
            var at=h.absolutePos(new BlockPos(4,3,5));
            var wire=at.west();
            level.removeBlock(wire,false);
            level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            var skill=JsonTraitPaperItem.createNativeSkillPaper(FIRE,"Fire");
            owner.setItemInHand(InteractionHand.OFF_HAND,skill);
            var cue=KnifeRuleGameTest.take(h,ConceptRules.item(owner,OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,skill),"channel:cues");
            h.assertTrue(!BlockSkillGrafts.install(level,owner,at,cue,true).consumesAction() && cue.getCount()==1,
                    "A block with no declared direction guessed an aim");
            level.setBlockAndUpdate(at,Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING,Direction.SOUTH));
            h.assertTrue(!BlockSkillGrafts.install(level,owner,at,skill,true).consumesAction() && skill.getCount()==1,
                    "Unverified resource context permitted real effects");
            var victim=h.spawnWithNoFreeWill(EntityType.COW,4,2,9);
            victim.setNoGravity(true);
            float hp=victim.getHealth();
            h.assertTrue(BlockSkillGrafts.install(level,owner,at,cue,true).consumesAction() && cue.isEmpty()
                    && saved(h,at).getLong("ready")==0,"Directed cue rejected");
            level.setBlockAndUpdate(wire,Blocks.REDSTONE_BLOCK.defaultBlockState());
            h.runAfterDelay(4,()->{
                var record=saved(h,at);
                long ready=record.getLong("ready");
                h.assertTrue(record.getBoolean("powered") && ready>=level.getGameTime()+15,"No successful rising edge");
                h.runAfterDelay(22,()->{
                    h.assertTrue(saved(h,at).getLong("ready")==ready && !victim.isOnFire() && victim.getHealth()==hp,
                            "High signal refired or cue damaged victim");
                    System.out.println("SKILL_PROOF barrel=cue/1 held=0 damage=0 stone=refused real=refused");
                    h.succeed();
                });
            });
        });
    }
}
