package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.BorrowedUseAccess;
import com.abovethememe.core.conceptknife.LivingEnchantments;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.item.JsonTraitPaperItem.createItemEnchantPaper;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Compare actual damage, XP pickup and projectile creation with ordinary enchanted gear. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeEnchantmentUseGameTest {
    private static ServerPlayer player(ServerLevel level, BlockPos floor) {
        var actor = PortFixtures.rider(level,new GameProfile(UUID.randomUUID(),"EnchantUseQA"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.getAbilities().instabuild = false;
        actor.getAbilities().mayBuild = true;
        stand(actor,floor);
        return actor;
    }

    private static void tick(ServerPlayer player) {
        ++player.tickCount;
        Port.post(NeoForge.EVENT_BUS, new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(player));
    }

    private static void stand(ServerPlayer player, BlockPos floor) {
        player.moveTo(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5,0,0);
        player.setOnGround(true);
        tick(player);
    }

    private static int burn(GameTestHelper h, ServerPlayer actor) {
        var cow = EntityType.COW.create(h.getLevel());
        cow.setNoAi(true);
        cow.moveTo(actor.getX(),actor.getY(),actor.getZ()+2);
        h.assertTrue(h.getLevel().addFreshEntity(cow) && !cow.isOnFire(),"Invalid fire target");
        actor.attack(cow);
        h.assertTrue(cow.getHealth()<cow.getMaxHealth(),"Player attack missed");
        int result = Math.max(0,cow.getRemainingFireTicks());
        cow.discard();
        return result;
    }

    @GameTest(template="arena",batch="knife_enchantment_use",timeoutTicks=100)
    public static void ridingEnchantedBoatLendsFireAspectUntilDismount(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,3,5));
        for (int i=0;i<3;i++) level.setBlockAndUpdate(pos.north(i),Blocks.OAK_PLANKS.defaultBlockState());
        var owner = player(level,pos.north(2));
        var rider = player(level,pos.north(1));
        var boat = EntityType.BOAT.create(level);
        boat.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5);
        h.assertTrue(level.addFreshEntity(boat),"Cannot create boat");
        var sheet = createItemEnchantPaper("minecraft:fire_aspect",2,"Boat");
        owner.setShiftKeyDown(true);
        owner.setItemInHand(MAIN_HAND,sheet);
        var interact = new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat);
        Port.post(NeoForge.EVENT_BUS, interact);
        h.assertTrue(interact.isCanceled() && sheet.isEmpty(),"Boat did not accept and consume the enchantment");
        owner.setShiftKeyDown(false);

        var nativeItem = new ItemStack(Items.STICK);
        StackData.enchant(nativeItem, Enchantments.FIRE_ASPECT,2);
        rider.setItemInHand(MAIN_HAND,nativeItem);
        int control = burn(h,rider);
        var plain = new ItemStack(Items.STICK);
        StackData.getOrCreateTag(plain).putString("test","preserve");
        var original = plain.copy();
        rider.setItemInHand(MAIN_HAND,plain);
        h.assertTrue(control>0 && burn(h,rider)==0,"Being near the boat must not ignite targets");
        h.assertTrue(rider.startRiding(boat,true),"Cannot mount boat");
        tick(rider);
        int mounted = burn(h,rider);
        h.assertTrue(mounted==control && EnchantmentHelper.getEnchantmentLevel(com.abovethememe.port.Port.enchantments().getHolderOrThrow(Enchantments.FIRE_ASPECT),rider)==2
                && rider.getMainHandItem()==plain && ItemStack.matches(plain,original),
                "Mounted fire duration or equipment differs from control " + mounted + "/" + control);
        rider.stopRiding();
        tick(rider);
        int after = burn(h,rider);
        h.assertTrue(!rider.isPassenger() && after==0 && EnchantmentHelper.getEnchantmentLevel(com.abovethememe.port.Port.enchantments().getHolderOrThrow(Enchantments.FIRE_ASPECT),rider)==0
                && ItemStack.matches(plain,original),"Fire aspect remained after leaving the boat");
        boat.discard();
        AboveTheMemeMod.LOGGER.info("BORROW_BOAT_PASS fireTicks native={} rider={} dismounted={}",control,mounted,after);
        h.succeed();
    }

    private record Repair(int damage, int xp) {}

    private static Repair collect(GameTestHelper h, ServerPlayer actor, ItemStack gear, int value) {
        var orb = new ExperienceOrb(h.getLevel(),actor.getX(),actor.getY(),actor.getZ(),value);
        h.assertTrue(h.getLevel().addFreshEntity(orb),"No XP orb");
        actor.takeXpDelay = 0;
        orb.playerTouch(actor);
        h.assertTrue(orb.isRemoved() && actor.getItemBySlot(EquipmentSlot.FEET)==gear,
                "Orb was not picked up or the original boots were replaced");
        return new Repair(gear.getDamageValue(),actor.totalExperience);
    }

    @GameTest(template="arena",batch="knife_enchantment_use",timeoutTicks=100)
    public static void learnedMendingRepairsTheOriginalBootsAndKeepsLeftoverXp(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,3,5));
        var control = player(level,pos.west(2));
        var actor = player(level,pos);
        var boots = new ItemStack(Items.DIAMOND_BOOTS);
        boots.setDamageValue(10);
        StackData.getOrCreateTag(boots).putString("test","preserve");
        var expected = boots.copy();
        var equipped = boots.copy();
        StackData.enchant(equipped, Enchantments.MENDING,1);
        control.setItemSlot(EquipmentSlot.FEET,equipped);
        actor.setItemSlot(EquipmentSlot.FEET,boots);
        h.assertTrue(LivingEnchantments.give(actor,createItemEnchantPaper("minecraft:mending",1,"Repair"),true)!=null,
                "Cannot learn mending");
        var first = collect(h,control,equipped,4);
        var borrowed = collect(h,actor,boots,4);
        expected.setDamageValue(first.damage());
        h.assertTrue(first.damage()>0 && first.damage()<10 && first.xp()==0 && first.equals(borrowed)
                && ItemStack.matches(expected,boots),"Partial repair mismatch " + first + "/" + borrowed);
        var last = collect(h,control,equipped,4);
        var repaired = collect(h,actor,boots,4);
        expected.setDamageValue(0);
        h.assertTrue(last.damage()==0 && last.xp()>0 && repaired.equals(last) && ItemStack.matches(expected,boots),
                "Mending duplicated or lost XP, or altered the boots' tags " + last + "/" + repaired);
        AboveTheMemeMod.LOGGER.info("BORROW_MENDING_PASS partial={} done={}",borrowed,repaired);
        h.succeed();
    }

    private static void install(GameTestHelper h, ServerPlayer actor, BlockPos pos, String id, int level) {
        var sheet = createItemEnchantPaper(id,level,"Bow");
        actor.setItemInHand(MAIN_HAND,sheet);
        actor.setShiftKeyDown(true);
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
        h.assertTrue(sheet.getItem().useOn(new UseOnContext(actor,MAIN_HAND,hit)).consumesAction()
                && sheet.isEmpty(),"Cannot install " + id);
        actor.setShiftKeyDown(false);
    }

    private record Shot(double damage, int fireTicks) {}

    private static Shot shoot(GameTestHelper h, ServerPlayer actor, ItemStack bow) {
        var level = h.getLevel();
        actor.setItemInHand(MAIN_HAND,bow);
        var ammo = new ItemStack(Items.ARROW,3);
        actor.getInventory().setItem(6,ammo);
        var expected = bow.copy();
        expected.setDamageValue(bow.getDamageValue()+1);
        bow.use(level,actor,MAIN_HAND);
        h.assertTrue(actor.isUsingItem(),"Bow never started drawing");
        // FakePlayer.tick() is empty, so advance the normal LivingEntity use timer explicitly.
        for (int i=0;i<20;++i) ((BorrowedUseAccess)actor).abovethememe$advanceChannel();
        actor.releaseUsingItem();
        var arrows = level.getEntitiesOfClass(AbstractArrow.class,actor.getBoundingBox().inflate(4),
                shot -> !shot.isRemoved() && shot.getOwner()==actor);
        h.assertTrue(arrows.size()==1 && arrows.get(0).isCritArrow() && ammo.getCount()==2
                && actor.getMainHandItem()==bow && ItemStack.matches(expected,bow),
                "Wrong projectile count, charge, ammunition, bow wear or NBT");
        var shot = arrows.get(0);
        // Power is applied on impact in 1.21. Compare the same damage calculation as AbstractArrow.
        var target = EntityType.COW.create(level);
        var damage = EnchantmentHelper.modifyDamage(level, shot.getWeaponItem(), target,
                level.damageSources().arrow(shot, actor), (float)shot.getBaseDamage());
        var result = new Shot(damage,Math.max(0,shot.getRemainingFireTicks()));
        shot.discard();
        return result;
    }

    @GameTest(template="arena",batch="knife_enchantment_use",timeoutTicks=100)
    public static void borrowedPowerAndFlameAffectOnlyArrowsReleasedOnPlatform(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            var level = h.getLevel();
            var pos = h.absolutePos(new BlockPos(5,3,5));
            level.setBlockAndUpdate(pos,Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(pos.west(2),Blocks.OAK_PLANKS.defaultBlockState());
            var actor = player(level,pos);
            var control = new ItemStack(Items.BOW);
            StackData.enchant(control, Enchantments.POWER,3);
            StackData.enchant(control, Enchantments.FLAME,1);
            var expected = shoot(h,actor,control);
            var bow = new ItemStack(Items.BOW);
            StackData.getOrCreateTag(bow).putString("test","preserve");
            var plain = shoot(h,actor,bow);
            h.assertTrue(expected.damage()>plain.damage() && expected.fireTicks()>0 && plain.fireTicks()==0,
                    "Invalid native bow control " + plain + "/" + expected);
            var owner = player(level,pos.west(2));
            install(h,owner,pos,"minecraft:power",3);
            install(h,owner,pos,"minecraft:flame",1);
            tick(actor);
            var borrowed = shoot(h,actor,bow);
            h.assertTrue(expected.equals(borrowed),"Platform did not produce the native arrow " + expected + "/" + borrowed);
            stand(actor,pos.west(2));
            var left = shoot(h,actor,bow);
            h.assertTrue(plain.equals(left) && bow.getDamageValue()==3 && !bow.isEnchanted(),
                    "Borrowed bow effect persisted outside the platform " + left);
            BlockMechanicManager.clearBlockMask(level,pos);
            level.removeBlock(pos,false);
            AboveTheMemeMod.LOGGER.info("BORROW_BOW_PASS native={} platform={} departed={}",expected,borrowed,left);
            h.succeed();
        });
    }
}
