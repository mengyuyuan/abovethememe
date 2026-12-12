package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Real callbacks, including a third-party PASS that consumes one item and emits eight entities. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemObservationGameTest {
    private static final String BATCH="knife_observed_items";
    private static final String STAFF="iceandfire:lich_staff";
    private static final String BUNDLE="iceandfire:stymphalian_feather_bundle";
    private static final String TIDE="iceandfire:tide_trident";

    private static ServerPlayer player(GameTestHelper h) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"WitnessQA"));
        var pos=h.absolutePos(new BlockPos(5,4,5));
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        p.getInventory().clearContent();
        p.getAbilities().mayBuild=true;
        p.getAbilities().instabuild=false;
        return p;
    }

    private static ItemStack fresh(String id) {
        var item=ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (item==null || item==Items.AIR) throw new AssertionError("Missing "+id);
        var stack=new ItemStack(item);
        // Isolate from other tests demonstrating the same registered item.
        stack.getOrCreateTag().putString("mode","test_"+UUID.randomUUID());
        return stack;
    }

    private static String detail(ItemStack sample) {
        String id="item_power:"+ForgeRegistries.ITEMS.getKey(sample.getItem());
        return ItemMechanicInspector.collectItemEntries(sample).stream().filter(row->id.equals(row.keyId()))
                .findFirst().orElseThrow(()->new AssertionError("Missing power row: "+id)).detail();
    }

    private static List<Projectile> shots(ServerPlayer p) {
        return p.serverLevel().getEntitiesOfClass(Projectile.class,p.getBoundingBox().inflate(6),shot->shot.getOwner()==p);
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=90)
    public static void realOffhandAndPassAreEvidenceButGraftsNeverTeachTheHost(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=player(h);
            var staff=fresh(STAFF);
            p.setShiftKeyDown(true);
            p.setItemInHand(OFF_HAND,staff);
            staff.use(h.getLevel(),p,OFF_HAND);
            p.stopUsingItem();
            var real=shots(p);
            String text=detail(staff);
            h.assertTrue(real.size()==1 && text.contains("副手潜行右键") && text.contains("冷却 4 刻")
                    && text.contains("耐久 -1") && text.contains(ForgeRegistries.ENTITY_TYPES.getKey(real.get(0).getType()).toString()),
                    "Original staff observation incomplete: "+text);
            h.assertTrue(!detail(fresh(STAFF)).contains("实测"),"Action leaked across modes");
            real.forEach(Projectile::discard);
            p.setShiftKeyDown(false);
            p.getCooldowns().removeCooldown(staff.getItem());
            var paper=ItemMechanicInspector.severItemTrait(staff,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"item_power:"+STAFF);
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(!paper.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(stick,paper),"Could not graft observed staff");
            p.setItemInHand(MAIN_HAND,stick);
            stick.use(h.getLevel(),p,MAIN_HAND);
            h.assertTrue(shots(p).size()==1 && detail(staff).equals(text),"Proxy became a new demonstration");
            shots(p).forEach(Projectile::discard);
            p.stopUsingItem();

            var feathers=fresh(BUNDLE);
            var next=feathers.copy();
            p.setItemInHand(MAIN_HAND,feathers);
            var result=feathers.use(h.getLevel(),p,MAIN_HAND);
            var volley=shots(p);
            String bundle=detail(next);
            h.assertTrue(!result.getResult().consumesAction() && feathers.isEmpty() && volley.size()==8
                    && bundle.contains("×8") && bundle.contains("冷却 15 刻") && bundle.contains("消耗 1 件"),
                    "No evidence for the mod's post-launch PASS: "+bundle);
            volley.forEach(Projectile::discard);
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=90)
    public static void transferOutstandingCooldownButNeverApplyAnObservedTimerToAnIdleCutter(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var creator=player(h);
            var receiver=player(h);
            var original=fresh(STAFF);
            var spare=original.copy();
            creator.setItemInHand(OFF_HAND,original);
            original.use(h.getLevel(),creator,OFF_HAND);
            creator.stopUsingItem();
            shots(creator).forEach(Projectile::discard);
            creator.getCooldowns().tick();
            creator.getCooldowns().tick();
            h.assertTrue(creator.getCooldowns().isOnCooldown(original.getItem()) && detail(spare).contains("冷却 4 刻"),
                    "A full four-tick observation and a different live timer are both required");
            int action=OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
            String key="item_power:"+STAFF;
            var noTimer=ItemMechanicInspector.severItemTrait(receiver,spare,action,0,key);
            h.assertTrue(!noTimer.isEmpty() && !noTimer.getOrCreateTag().contains("power_ready"),
                    "Another player's observation imposed a cooldown on an idle cutter");
            creator.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            ConceptKnifeDispatcher.handleTraitSeverRequest(creator,new SeverTraitRequestPacket(
                    OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM,-1,BlockPos.ZERO,action,0,key,0));
            var paper=creator.getInventory().items.stream().filter(i->i.is(ModItems.JSON_TRAIT_PAPER.get()))
                    .findFirst().orElseThrow();
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(paper.getOrCreateTag().getLong("power_ready")==h.getLevel().getGameTime()+2
                    && ConceptItemGrafting.graftTraitOntoItem(stick,paper),"Missing the actual two remaining ticks");
            receiver.setItemInHand(MAIN_HAND,stick);
            stick.use(h.getLevel(),receiver,MAIN_HAND);
            h.assertTrue(shots(receiver).isEmpty(),"Receiver bypassed the source cooldown");
            h.runAfterDelay(3,()->{
                stick.use(h.getLevel(),receiver,MAIN_HAND);
                h.assertTrue(shots(receiver).size()==1,"Transfer replayed the whole timer or permanently blocked casting");
                shots(receiver).forEach(Projectile::discard);
                receiver.stopUsingItem();
                h.succeed();
            });
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=90)
    public static void nativeUseOnAndLivingTargetIncludeCostAndIgnoreFailures(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=player(h);
            var stone=p.blockPosition().south(2);
            var level=h.getLevel();
            level.setBlockAndUpdate(stone,Blocks.STONE.defaultBlockState());
            var flint=fresh("minecraft:flint_and_steel");
            p.setItemInHand(MAIN_HAND,flint);
            var hit=new BlockHitResult(Vec3.atCenterOf(stone).add(0,.5,0),Direction.UP,stone,false);
            flint.useOn(new UseOnContext(p,MAIN_HAND,hit));
            String block=detail(flint);
            h.assertTrue(level.getBlockState(stone.above()).is(Blocks.FIRE) && block.contains("对方块 → minecraft:stone")
                    && block.contains("耐久 -1"),"No block/durability evidence: "+block);
            level.removeBlock(stone.above(),false);
            level.removeBlock(stone,false);
            var cow=h.spawnWithNoFreeWill(EntityType.COW,6,4,5);
            var tag=fresh("minecraft:name_tag");
            p.setItemInHand(MAIN_HAND,tag);
            tag.interactLivingEntity(p,cow,MAIN_HAND);
            h.assertTrue(!detail(tag).contains("实测"),"Rejected name tag counted as successful");
            tag.setHoverName(Component.literal("Never save this private label"));
            var blank=tag.copy();
            tag.interactLivingEntity(p,cow,MAIN_HAND);
            String record=detail(blank).split("\\n")[0];
            h.assertTrue(tag.isEmpty() && cow.hasCustomName() && record.contains("对生物 → minecraft:cow")
                    && record.contains("消耗 1 件") && !record.contains("private label"),"Wrong living target: "+record);
            cow.discard();
            h.succeed();
        });
    }

    public static final class Watch {
        private final LivingEntity caster;
        private final long start;
        private final List<Long> ticks=new ArrayList<>();
        private final List<AbstractArrow> shots=new ArrayList<>();

        Watch(LivingEntity caster) { this.caster=caster; start=caster.level().getGameTime(); }

        @SubscribeEvent
        public void added(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof AbstractArrow shot && shot.getOwner()==caster
                    && shot.getClass().getSimpleName().equals("EntityTideTrident")) {
                ticks.add(caster.level().getGameTime()-start);
                shots.add(shot);
            }
        }
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void observedTideTridentDurationDrivesActualLivingCarrier(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var p=player(h);
            var source=fresh(TIDE);
            var sameMode=source.copy();
            p.setItemInHand(MAIN_HAND,source);
            source.use(h.getLevel(),p,MAIN_HAND);
            source.releaseUsing(h.getLevel(),p,source.getUseDuration()-12);
            p.stopUsingItem();
            var nativeShots=shots(p);
            String evidence=detail(sameMode);
            h.assertTrue(nativeShots.size()==1 && evidence.contains("松手（按住 12 刻）"),"No charge observation: "+evidence);
            nativeShots.forEach(Projectile::discard);

            var paper=ItemMechanicInspector.severItemTrait(sameMode,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"item_power:"+TIDE);
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(!paper.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(stick,paper),"Cannot transfer demonstrated trident");
            var pig=h.spawnWithNoFreeWill(EntityType.PIG,3,4,5);
            var target=h.spawnWithNoFreeWill(EntityType.HUSK,9,4,5);
            pig.setItemSlot(EquipmentSlot.MAINHAND,stick);
            String action=NativeMobMechanicEngine.collectAllAvailableActiveSkills(pig).stream()
                    .filter(s->s.startsWith("item_power_cast|"+TIDE+";MAINHAND|")).findFirst().orElseThrow();
            var watch=new Watch(pig);
            MinecraftForge.EVENT_BUS.register(watch);
            try {
                h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(h.getLevel(),pig,target,action),
                        "Living carrier could not start the registered item");
            } catch (Throwable error) {
                MinecraftForge.EVENT_BUS.unregister(watch);
                throw error;
            }
            h.runAfterDelay(18,()->{
                MinecraftForge.EVENT_BUS.unregister(watch);
                h.assertTrue(watch.ticks.equals(List.of(13L)) && watch.shots.get(0).pickup==AbstractArrow.Pickup.DISALLOWED,
                        "Expected one release immediately after 12 use ticks, no free pickups, got "+watch.ticks);
                h.assertTrue(detail(sameMode).equals(evidence),"Proxy contaminated the original observation");
                watch.shots.forEach(Projectile::discard);
                pig.discard();
                target.discard();
                h.succeed();
            });
        });
    }
}
