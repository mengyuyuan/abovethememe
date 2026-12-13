package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.EntityConceptRulesHandler;
import com.abovethememe.core.conceptknife.RelationCuts;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Exercise the same sever packets, paper routing, live vanilla entities and menus as a connected player. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeRelationGameTest {
    private static final String BATCH="knife_relations";

    private static final class Scene {
        final GameTestHelper h;
        final ServerLevel level;
        final ServerPlayer actor;
        final BlockPos center;

        Scene(GameTestHelper h) {
            this.h=h;
            level=h.getLevel();
            center=h.absolutePos(new BlockPos(5,4,5));
            actor=player(0);
        }

        ServerPlayer player(int offset) {
            var p = PortFixtures.rider(level, new GameProfile(UUID.randomUUID(), "LinkQA" + offset));
            p.setGameMode(GameType.SURVIVAL);
            p.setPos(Vec3.atBottomCenterOf(center.east(offset)));
            p.getAbilities().mayBuild=true;
            return p;
        }

        ItemStack cut(Focus focus,String start) {
            actor.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            var row=ConceptRules.entries(focus).stream().filter(r->r.keyId().startsWith("relation:"+start))
                    .findFirst().orElseThrow(()->new AssertionError("No relation row for "+start));
            int id=focus.target()==null?-1:focus.target().getId();
            var request=new SeverTraitRequestPacket(focus.mode(),id,focus.pos(),row.kind(),row.traitBit(),row.keyId(),0);
            ConceptKnifeDispatcher.handleTraitSeverRequest(actor,request);
            ConceptKnifeDispatcher.handleTraitSeverRequest(actor,request);
            actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var inv=actor.getInventory();
            h.assertTrue(inv.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Missing or duplicate relation "+start);
            for (int i=0;i<inv.items.size();i++) {
                if (ConceptRules.key(inv.getItem(i)).startsWith("relation:"))
                    return StackData.load(StackData.serializeNBT(inv.removeItemNoUpdate(i)));
            }
            throw new AssertionError("Wrong sheet for "+start);
        }

        void give(ItemStack sheet,LivingEntity end) {
            actor.setItemInHand(MAIN_HAND,sheet);
            var event=new PlayerInteractEvent.EntityInteractSpecific(actor,MAIN_HAND,end,Vec3.ZERO);
            Port.post(NeoForge.EVENT_BUS, event);
            h.assertTrue(event.isCanceled() && event.getCancellationResult().consumesAction() && sheet.isEmpty(),
                    "Failed to graft onto "+end+" with "+ConceptRules.key(sheet));
            actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        }

        void attach(ItemStack sheet,BlockPos dest) {
            actor.setItemInHand(MAIN_HAND,sheet);
            var hit=new BlockHitResult(Vec3.atCenterOf(dest),Direction.UP,dest,false);
            var click=CommonHooks.onRightClickBlock(actor,MAIN_HAND,dest,hit);
            h.assertTrue(click.isCanceled() && click.getCancellationResult().consumesAction() && sheet.isEmpty()
                    && actor.getMainHandItem().isEmpty() && actor.containerMenu==actor.inventoryMenu,
                    "Paper must be consumed exactly once before the vanilla chest menu opens");
            actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        }
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void movePetThroughCowAndBack(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            var wolf=h.spawnWithNoFreeWill(EntityType.WOLF,6,4,5);
            var cow=h.spawnWithNoFreeWill(EntityType.COW,7,4,5);
            var other=s.player(2);
            wolf.tame(s.actor);
            h.assertTrue(ConceptRules.entries(ConceptRules.entity(other,wolf)).stream()
                    .noneMatch(r->r.keyId().equals("relation:pet")),"Another player can cut my pet");
            var sheet=s.cut(ConceptRules.entity(s.actor,wolf),"pet");
            h.assertTrue(!wolf.isTame() && wolf.getOwnerUUID()==null,"Donor retained owner");
            var duplicate=sheet.copy();
            h.assertTrue(!ConceptRules.apply(ConceptRules.entity(other,cow),sheet),"Stolen sheet was usable");
            s.give(sheet,cow);
            h.assertTrue(!ConceptRules.apply(ConceptRules.entity(s.actor,wolf),duplicate),"Spent sheet adopted a second animal");
            s.actor.setShiftKeyDown(true);
            var sit=new PlayerInteractEvent.EntityInteract(s.actor,MAIN_HAND,cow);
            Port.post(NeoForge.EVENT_BUS, sit);
            h.assertTrue(sit.isCanceled() && sit.getCancellationResult().consumesAction(),"Cow did not accept owner command");
            s.actor.setShiftKeyDown(false);
            s.give(s.cut(ConceptRules.entity(s.actor,cow),"pet"),wolf);
            // FakePlayer is not in the dimension's player lookup by default.
            // Exercise both the saved UUID and the vanilla resolved owner.
            s.level.addNewPlayer(s.actor);
            try {
                h.assertTrue(s.actor.getUUID().equals(wolf.getOwnerUUID()) && wolf.isOwnedBy(s.actor) && wolf.isTame(),
                        "Owner was not restored to wolf");
            } finally {
                s.level.removePlayerImmediately(s.actor,Entity.RemovalReason.DISCARDED);
            }
            wolf.discard();
            cow.discard();
            h.succeed();
        });
    }

    private static final class Boxes {
        final Scene s;
        final BlockPos a,b,c;
        final Container first,second,third;

        Boxes(Scene s) {
            this.s=s;
            var state=Blocks.CHEST.defaultBlockState().setValue(ChestBlock.TYPE,ChestType.LEFT);
            a=s.center.west(3);
            b=a.relative(ChestBlock.getConnectedDirection(state));
            c=s.center.east(5);
            s.level.setBlock(a,state,18);
            s.level.setBlock(b,state.setValue(ChestBlock.TYPE,ChestType.RIGHT),18);
            s.level.setBlock(c,Blocks.CHEST.defaultBlockState(),18);
            first=(Container)s.level.getBlockEntity(a);
            second=(Container)s.level.getBlockEntity(b);
            third=(Container)s.level.getBlockEntity(c);
            first.setItem(0,new ItemStack(Items.EMERALD,7));
            second.setItem(2,new ItemStack(Items.DIAMOND,3));
            third.setItem(5,new ItemStack(Items.IRON_INGOT,4));
        }

        ItemStack sever() {
            var sheet=s.cut(ConceptRules.block(s.actor,a),"chest");
            s.h.assertTrue(s.level.getBlockState(a).getValue(ChestBlock.TYPE)==ChestType.SINGLE
                    && s.level.getBlockState(b).getValue(ChestBlock.TYPE)==ChestType.SINGLE,
                    "Physical double chest did not split");
            return sheet;
        }

        ChestMenu menu() {
            s.h.assertTrue(s.actor.containerMenu instanceof ChestMenu menu && menu.getRowCount()==6
                    && menu.stillValid(s.actor),"No live 54-slot chest");
            return (ChestMenu)s.actor.containerMenu;
        }

        void close() {
            s.actor.closeContainer();
            for (BlockPos at : new BlockPos[]{a,b,c}) {
                if (s.level.getBlockEntity(at) instanceof Container inventory) inventory.clearContent();
                s.level.removeBlock(at,false);
            }
        }
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void remoteChestUsesRealSlotsAndRejectsReplacement(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            Boxes boxes=new Boxes(s);
            try {
                var sheet=boxes.sever();
                var copy=sheet.copy();
                s.actor.setPos(Vec3.atBottomCenterOf(boxes.c.south()));
                s.attach(sheet,boxes.c);
                h.assertTrue(!ConceptRules.apply(ConceptRules.block(s.actor,boxes.b),copy),"Stale sheet rewired link");
                var hit=new BlockHitResult(Vec3.atCenterOf(boxes.c),Direction.UP,boxes.c,false);
                h.assertTrue(CommonHooks.onRightClickBlock(s.actor,MAIN_HAND,boxes.c,hit).isCanceled(),"Remote access not intercepted");
                var menu=boxes.menu();
                Container slots=menu.getContainer();
                h.assertTrue(slots.countItem(Items.EMERALD)==7 && slots.countItem(Items.IRON_INGOT)==4
                        && slots.countItem(Items.DIAMOND)==0 && boxes.second.countItem(Items.DIAMOND)==3,
                        "Wrong inventories after transfer");
                int src=slots.getItem(0).is(Items.EMERALD)?0:27;
                menu.quickMoveStack(s.actor,src);
                h.assertTrue(boxes.first.countItem(Items.EMERALD)==0 && s.actor.getInventory().countItem(Items.EMERALD)==7,
                        "Shift-click copied instead of moving items");
                s.level.removeBlock(boxes.a,false);
                s.level.setBlockAndUpdate(boxes.a,Blocks.CHEST.defaultBlockState());
                h.assertTrue(!menu.stillValid(s.actor),"New chest at an old coordinate was silently entrusted");
                s.actor.closeContainer();
                CommonHooks.onRightClickBlock(s.actor,MAIN_HAND,boxes.c,hit);
                h.assertTrue(s.actor.containerMenu==s.actor.inventoryMenu,"Reopened stale link");
            } finally {
                boxes.close();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void livingChestEndAndVanillaReassembly(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            Boxes boxes=new Boxes(s);
            var cow=h.spawnWithNoFreeWill(EntityType.COW,7,4,5);
            try {
                s.give(boxes.sever(),cow);
                var click=new PlayerInteractEvent.EntityInteract(s.actor,MAIN_HAND,cow);
                Port.post(NeoForge.EVENT_BUS, click);
                h.assertTrue(click.isCanceled(),"Mobile end did not open");
                var menu=boxes.menu();
                h.assertTrue(menu.getContainer().countItem(Items.DIAMOND)==3
                        && menu.getContainer().countItem(Items.EMERALD)==7,"Mobile chest uses wrong slots");
                s.actor.closeContainer();
                s.attach(s.cut(ConceptRules.entity(s.actor,cow),"chest:"),boxes.b);
                var full=ChestBlock.getContainer((ChestBlock)Blocks.CHEST,s.level.getBlockState(boxes.a),s.level,boxes.a,false);
                h.assertTrue(full!=null && full.getContainerSize()==54 && full.countItem(Items.DIAMOND)==3
                        && full.countItem(Items.EMERALD)==7,"Vanilla chest could not be restored");
            } finally {
                cow.discard();
                boxes.close();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void moveBedRelationWithoutDamagingBed(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            BlockPos bed=s.center.north(2);
            s.level.setBlock(bed,Blocks.RED_BED.defaultBlockState(),18);
            s.actor.setRespawnPosition(s.level.dimension(),bed,23f,false,false);
            var sheet=s.cut(ConceptRules.self(s.actor),"spawn");
            h.assertTrue(s.actor.getRespawnPosition()==null && s.level.getBlockState(bed).is(Blocks.RED_BED),
                    "Did not sever only the individual player's spawn");
            var pig=h.spawnWithNoFreeWill(EntityType.PIG,6,4,5);
            s.give(sheet,pig);
            pig.setPos(Vec3.atBottomCenterOf(s.center.east(4)));
            EntityConceptRulesHandler.onPlayerRespawnToLivingAnchor(new PlayerEvent.PlayerRespawnEvent(s.actor,false));
            h.assertTrue(s.actor.distanceToSqr(pig)<4 && SeveredCapabilityProvider.get(s.actor).orElseThrow()
                    .getRespawnAnchorEntityUuid().equals(pig.getUUID()),"Resurrection did not follow moved pig");
            pig.discard();
            s.level.removeBlock(bed,false);
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void droppedAppleAttractsRealOrbAndCanBeRecalled(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            var sheet=s.cut(ConceptRules.self(s.actor),"xp");
            var apple=new ItemStack(Items.APPLE);
            s.actor.getInventory().setItem(3,apple);
            var slot=new Slot(s.actor.getInventory(),3,0,0);
            h.assertTrue(sheet.overrideStackedOnOther(slot,ClickAction.SECONDARY,s.actor) && sheet.isEmpty(),
                    "Inventory item endpoint failed");
            Vec3 point=s.actor.position().add(3,.2,0);
            var drop=new ItemEntity(s.level,point.x,point.y,point.z,s.actor.getInventory().removeItemNoUpdate(3));
            drop.setDeltaMovement(Vec3.ZERO);
            var orb=new ExperienceOrb(s.level,point.x-2,point.y,point.z,17);
            orb.setDeltaMovement(Vec3.ZERO);
            h.assertTrue(s.level.addFreshEntity(drop) && s.level.addFreshEntity(orb),"Drop/orb spawn failed");
            drop.tick();
            orb.tick();
            h.assertTrue(orb.getX()>point.x-1.75 && orb.getValue()==17 && RelationCuts.orbTarget(orb,s.actor)==null,
                    "No acceleration to a dropped apple or XP value changed");
            var recover=s.cut(ConceptRules.self(s.actor),"recall:xp");
            s.actor.setItemInHand(MAIN_HAND,recover);
            recover.use(s.level,s.actor,MAIN_HAND);
            orb.setDeltaMovement(Vec3.ZERO);
            drop.tick();
            h.assertTrue(recover.isEmpty() && orb.getDeltaMovement().equals(Vec3.ZERO)
                    && RelationCuts.orbTarget(orb,s.actor)==s.actor,"Recall left the original apple active");
            drop.discard();
            orb.discard();
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void rewireFishingHookToConsentingPlayer(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            var receiver=s.player(3);
            var rod=new ItemStack(Items.FISHING_ROD);
            s.actor.setItemInHand(OFF_HAND,rod);
            var hook=new FishingHook(s.actor,s.level,0,0);
            h.assertTrue(s.level.addFreshEntity(hook) && s.actor.fishing==hook,"Initial cast failed");
            var sheet=s.cut(ConceptRules.self(s.actor),"line:");
            h.assertTrue(s.actor.fishing==null && hook.isRemoved(),"Original line remained connected");
            // FishingHook syncs the hooked-in entity by numeric ID, not a direct reference.
            s.level.addNewPlayer(receiver);
            try {
                h.assertTrue(s.level.getEntity(receiver.getId())==receiver,"Receiver is not tracked in this dimension");
                h.assertTrue(!ConceptRules.apply(ConceptRules.entity(s.actor,receiver),sheet),"Player connected without opt-in");
                receiver.setShiftKeyDown(true);
                s.give(sheet,receiver);
                h.assertTrue(s.actor.fishing!=null && s.actor.fishing.getHookedIn()==receiver,"No real hooked-in player");
                receiver.setDeltaMovement(Vec3.ZERO);
                int wear=s.actor.fishing.retrieve(rod);
                h.assertTrue(wear==5 && receiver.getDeltaMovement().x<-.2 && s.actor.fishing==null,"Vanilla reel failed");
            } finally {
                if (s.actor.fishing!=null) s.actor.fishing.discard();
                s.level.removePlayerImmediately(receiver,Entity.RemovalReason.DISCARDED);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void reattributeRealArrowWithoutChangingPickup(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            Scene s=new Scene(h);
            var archer=h.spawnWithNoFreeWill(EntityType.SKELETON,3,4,5);
            var victim=h.spawnWithNoFreeWill(EntityType.COW,8,4,5);
            var arrow=new Arrow(s.level,s.actor,new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW),null);
            arrow.setPos(s.actor.getX(),s.actor.getY()+.7,s.actor.getZ());
            arrow.setDeltaMovement(1,0,0);
            arrow.pickup=AbstractArrow.Pickup.CREATIVE_ONLY;
            h.assertTrue(s.level.addFreshEntity(arrow),"Could not launch arrow");
            var sheet=s.cut(ConceptRules.self(s.actor),"shot:");
            h.assertTrue(arrow.getOwner()==null && arrow.getPersistentData().contains("abovethememe:loose_shot") && arrow.getDeltaMovement().equals(Vec3.ZERO),
                    "Original owner retained or arrow still moving");
            s.give(sheet,archer);
            h.assertTrue(arrow.getOwner()==archer && !arrow.getPersistentData().contains("abovethememe:loose_shot") && arrow.getDeltaMovement().x==1
                    && arrow.pickup==AbstractArrow.Pickup.CREATIVE_ONLY,"Wrong arrow owner, motion or pickup");
            for (int i=0;i<5 && arrow.isAlive();i++) arrow.tick();
            h.assertTrue(victim.getLastHurtByMob()==archer,"Actual hit did not credit new archer");
            archer.discard();
            victim.discard();
            arrow.discard();
            h.succeed();
        });
    }
}
