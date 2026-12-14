package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.impostor.ImpostorManager;
import com.abovethememe.core.impostor.ImpostorMemory;
import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.registry.ModEntities;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ImpostorMemoryGameTest {
    private static ServerPlayer player(GameTestHelper h,String name) {
        var user = new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),name));
        var at = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4,2,2)));
        user.moveTo(at.x,at.y,at.z,0,0);
        return user;
    }
    private static ImpostorEntity doubleOf(GameTestHelper h,ServerPlayer real) {
        var imp=ModEntities.IMPOSTOR.get().create(h.getLevel());
        var at=Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4,2,6)));
        imp.moveTo(at.x,at.y,at.z,180,0);
        imp.setYHeadRot(180);
        imp.setBehaviorMode(ImpostorEntity.BehaviorMode.MIMIC_PLAYER);
        imp.copyFullAppearanceFrom(real,real.getGameProfile().getName());
        imp.setNoAi(true);
        h.assertTrue(h.getLevel().addFreshEntity(imp),"Failed to add witness");
        return imp;
    }

    @GameTest(template="arena",batch="impostor_memory")
    public static void onlyWitnessedOutfitSurvivesAnUnseenChangeAndReload(GameTestHelper h) {
        var player=player(h,"Traveller");
        var observer=doubleOf(h,player(h,"Stranger"));
        player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.IRON_HELMET));
        var tool=new ItemStack(Items.IRON_PICKAXE);
        StackData.getOrCreateTag(tool).putString("Private","not cosmetic");
        player.setItemSlot(EquipmentSlot.MAINHAND,tool);
        h.assertTrue(!ImpostorMemory.recognized(player),"Unexpected previous sighting");
        ImpostorMemory.observe(observer,player);
        h.assertTrue(ImpostorMemory.recognized(player),"Observer did not see the original outfit");
        player.setItemSlot(EquipmentSlot.HEAD,new ItemStack(Items.DIAMOND_HELMET));
        h.setBlock(4,3,4,Blocks.STONE);
        h.assertFalse(ImpostorMemory.sees(observer,player,24,0.2),"View through solid wall");
        ImpostorMemory.observe(observer,player);
        var imp=doubleOf(h,player);
        h.assertTrue(imp.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                && imp.getMainHandItem().is(Items.IRON_PICKAXE)
                && !(StackData.hasTag(imp.getMainHandItem()) && StackData.getTag(imp.getMainHandItem()).contains("Private")),
                "Unexpected outfit "+imp.getItemBySlot(EquipmentSlot.HEAD)+" / "+StackData.save(imp.getMainHandItem(), new CompoundTag()));
        CompoundTag tag=new CompoundTag();
        imp.addAdditionalSaveData(tag);
        var loaded=ModEntities.IMPOSTOR.get().create(h.getLevel());
        loaded.readAdditionalSaveData(tag);
        h.assertTrue(loaded.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET)
                && player.getUUID().equals(loaded.getMimicProfileUuid()),"Encounter changed on reload");
        observer.discard();
        imp.discard();
        h.succeed();
    }

    @GameTest(template="arena",batch="impostor_memory")
    public static void twoObserversMustPointAtTheSameVisibleSuspect(GameTestHelper h) {
        var one=player(h,"One");
        var two=player(h,"Two");
        var imp=doubleOf(h,player(h,"Moss"));
        var other=doubleOf(h,player(h,"Oak"));
        other.setPos(other.getX()+2,other.getY(),other.getZ());
        ImpostorManager.investigate(one,"伪人");
        ImpostorManager.investigate(one,"Mossy 是假的");
        ImpostorManager.investigate(two,"Moss 是假的");
        ImpostorManager.investigate(two,"Moss 是假的");
        h.assertTrue(!imp.isExposed() && !other.isExposed(),"Keyword, partial name or repeated vote exposed someone");
        h.setBlock(4,3,4,Blocks.STONE);
        ImpostorManager.investigate(one,"Moss 是假的");
        h.assertTrue(!imp.isExposed(),"Accusation went through a wall");
        h.setBlock(4,3,4,Blocks.AIR);
        ImpostorManager.investigate(one,"Moss 是假的");
        h.assertTrue(imp.isExposed() && !other.isExposed(),"Corroboration must expose exactly one double");
        imp.discard();
        other.discard();
        h.succeed();
    }

    @GameTest(template="arena",batch="impostor_memory")
    public static void changedGreetingProducesEvidenceWithoutForcedMutation(GameTestHelper h) {
        var witness=player(h,"Watcher");
        var imp=doubleOf(h,player(h,"Moss"));
        imp.observeGreeting(witness);
        wave(imp,witness,2);
        CompoundTag tag=new CompoundTag();
        imp.addAdditionalSaveData(tag);
        h.assertTrue(tag.getInt("GreetingPulses")==2,"The shared two-pulse signal was not learned");
        imp.readAdditionalSaveData(tag);
        wave(imp,witness,3);
        h.assertTrue(!imp.isExposed() && imp.getMutationMask()==0,"Fixed three-crouch mutation is still active");
        ImpostorManager.investigate(witness,"Moss 是假的");
        h.assertTrue(imp.isExposed(),"A witness couldn't use the outdated greeting as evidence");
        imp.discard();
        h.succeed();
    }

    @GameTest(template="arena",batch="impostor_door",timeoutTicks=120)
    public static void requireTwoCompleteDoorSightings(GameTestHelper h) {
        var subject=player(h,"Moss");
        com.abovethememe.core.impostor.DoorScenarioGameTest.run(h,subject,player(h,"Guard"),player(h,"Guide"),
                doubleOf(h,subject));
    }

    private static void wave(ImpostorEntity imp,ServerPlayer viewer,int times) {
        for(int i=0;i<times;i++) {
            viewer.setShiftKeyDown(true);
            imp.observeGreeting(viewer);
            viewer.setShiftKeyDown(false);
            imp.observeGreeting(viewer);
        }
        for(int k=0;k<15;k++) imp.observeGreeting(viewer);
    }

    @GameTest(template="arena",batch="impostor_memory")
    public static void noCliffGreetingAndNoSecondDouble(GameTestHelper h) {
        var real=player(h,"Walker");
        var imp=doubleOf(h,real);
        real.setXRot(85);
        imp.observeGreeting(real);
        wave(imp,real,3);
        var state=new CompoundTag();
        imp.addAdditionalSaveData(state);
        h.assertTrue(!state.contains("GreetingPulses") && imp.getMutationMask()==0,"Edge sneaking counted as a greeting");
        h.assertTrue(ImpostorManager.chooseIdentity(h.getLevel(),List.of(real))==null,"Identity reused");
        var second=doubleOf(h,real);
        h.assertTrue(!second.isPlayerDisguise() && imp.isPlayerDisguise(),"Duplicate profile on re-entry");
        imp.discard();
        h.assertTrue(ImpostorManager.chooseIdentity(h.getLevel(),List.of(real))==real,"Identity not released");
        second.discard();
        h.succeed();
    }
}
