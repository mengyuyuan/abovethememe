package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemGestureGameTest {
    private static final String TROLL = "iceandfire:troll_weapon_axe";
    private static final String SYRINGE = "spore:syringe_gun";
    private static final String CROSSBOW = "spore:infected_crossbow";

    private static final class Actor extends FakePlayer {
        Actor(ServerLevel level, BlockPos floor) {
            super(level,new GameProfile(UUID.randomUUID(),"GestureQA"));
            setGameMode(GameType.SURVIVAL);
            stand(this,floor);
        }

        void prepareAttack(boolean charged, boolean midAnimation) {
            attackStrengthTicker = charged ? 100 : 0;
            attackAnim = midAnimation ? .5f : 0;
        }
    }

    private static void stand(LivingEntity actor, BlockPos pos) {
        actor.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
        actor.setOnGround(true);
    }

    private static ItemStack source(String id) {
        return new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id)));
    }

    private static ItemStack cut(GameTestHelper h, String id, ItemStack item) {
        var paper = ItemMechanicInspector.severItemTrait(item,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"item_power:"+id);
        h.assertTrue(!paper.isEmpty() && ItemMechanicInspector.isSpecialSevered(item),"Cannot sever "+id);
        return paper;
    }

    private static void grant(GameTestHelper h, Actor user, ItemStack sheet, LivingEntity holder) {
        user.setItemInHand(MAIN_HAND,sheet);
        var result = user==holder ? sheet.use(h.getLevel(),user,MAIN_HAND).getResult()
                : sheet.interactLivingEntity(user,holder,MAIN_HAND);
        h.assertTrue(result.consumesAction() && sheet.isEmpty(),"Failed to learn item gesture");
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
    }

    private static ItemStack recover(GameTestHelper h, Actor owner, LivingEntity target, String id) {
        ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(),owner,target,"skill:item_power:"+id);
        var paper = owner.getInventory().removeItemNoUpdate(0);
        h.assertTrue(!paper.isEmpty() && owner.getInventory().isEmpty(),"Gesture could not be recovered");
        return paper;
    }

    private static void paste(GameTestHelper h, Actor actor, BlockPos floor, ItemStack paper) {
        h.getLevel().setBlockAndUpdate(floor,Blocks.OAK_PLANKS.defaultBlockState());
        actor.setItemInHand(MAIN_HAND,paper);
        actor.setShiftKeyDown(true);
        var face = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()),Direction.UP,floor,false);
        h.assertTrue(paper.getItem().useOn(new UseOnContext(actor,MAIN_HAND,face)).consumesAction()
                && paper.isEmpty(),"Gesture installation failed");
        actor.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        actor.setShiftKeyDown(false);
    }

    private static void clean(GameTestHelper h, BlockPos floor) {
        clearBlockMask(h.getLevel(),floor);
        h.getLevel().removeBlock(floor,false);
    }

    private static void attack(GameTestHelper h, Actor actor, boolean charged, boolean animating,
                               boolean expectedHit, String label) {
        var cow = EntityType.COW.create(h.getLevel());
        cow.setNoAi(true);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        cow.setHealth(cow.getMaxHealth());
        cow.moveTo(actor.getX(),actor.getY(),actor.getZ()+1.5);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"No target");
        try {
            actor.prepareAttack(charged,animating);
            h.assertTrue((actor.getAttackStrengthScale(0) >= .95f)==charged,"Wrong attack charge");
            var hand = actor.getMainHandItem();
            actor.attack(cow);
            h.assertTrue((cow.getHealth()<cow.getMaxHealth())==expectedHit && actor.getMainHandItem()==hand,
                    label+" charge="+charged+" animating="+animating+" health="+cow.getHealth());
        } finally {
            cow.discard();
        }
    }

    private static void checkGate(GameTestHelper h, Actor actor, String label) {
        attack(h,actor,false,false,false,label);
        attack(h,actor,true,true,false,label);
        attack(h,actor,true,false,true,label);
    }

    @GameTest(template="arena",batch="knife_item_gesture",timeoutTicks=80)
    public static void leftClickHonorsOriginalChargeAndAnimationBeforeDamage(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(4,3,4));
        var actor = new Actor(h.getLevel(),pos);
        var axe = source(TROLL);
        // Ice and Fire also declares onEntitySwing(LivingEntity, ItemStack). That reversed
        // overload never overrides Forge's actual onEntitySwing(ItemStack, LivingEntity).
        h.assertTrue(ItemCallbacks.leftClick(axe.getItem()) && !ItemCallbacks.swing(axe.getItem()),
                "Troll overload was incorrectly registered as a swing");
        actor.setItemInHand(MAIN_HAND,axe);
        checkGate(h,actor,"native");
        var sheet = cut(h,TROLL,axe);
        attack(h,actor,false,false,true,"severed");
        grant(h,actor,sheet,actor);
        checkGate(h,actor,"learned");
        var back = recover(h,actor,actor,TROLL);
        attack(h,actor,false,false,true,"cut back");
        paste(h,actor,pos,back);
        checkGate(h,actor,"floor");
        stand(actor,pos.west(2));
        attack(h,actor,false,false,true,"left floor");
        clean(h,pos);
        AboveTheMemeMod.LOGGER.info("ITEM_LEFT_GATE_PASS low=false animating=false charged=true departed=true");
        h.succeed();
    }

    private static void swing(GameTestHelper h, LivingEntity owner, boolean main, boolean allowed, String label) {
        owner.swinging = false;
        owner.swingTime = 0;
        var hand = main ? MAIN_HAND : OFF_HAND;
        var original = owner.getItemInHand(hand);
        owner.swing(hand);
        h.assertTrue(owner.swinging==allowed && owner.getItemInHand(hand)==original,
                label+" "+hand+" expected swing="+allowed);
    }

    @GameTest(template="arena",batch="knife_item_gesture",timeoutTicks=80)
    public static void originalSwingCancellationOnBarePlayersAndMobs(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(5,3,5));
        var actor = new Actor(h.getLevel(),pos);
        var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE,5,4,5);
        zombie.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var syringe = source(SYRINGE);
        h.assertTrue(ItemCallbacks.swing(syringe.getItem()),"Missing Spore swing");
        actor.setItemInHand(MAIN_HAND,syringe);
        swing(h,actor,true,false,"native player");
        swing(h,actor,false,true,"native offhand");
        zombie.setItemInHand(MAIN_HAND,syringe.copy());
        swing(h,zombie,true,false,"native mob");
        zombie.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var paper = cut(h,SYRINGE,syringe);
        swing(h,actor,true,true,"severed source");
        grant(h,actor,paper,actor);
        swing(h,actor,true,false,"learned player");
        swing(h,actor,false,true,"learned offhand");
        var back = recover(h,actor,actor,SYRINGE);
        grant(h,actor,back,zombie);
        swing(h,zombie,true,false,"learned mob");
        var restored = recover(h,actor,zombie,SYRINGE);
        swing(h,zombie,true,true,"removed mob");
        paste(h,actor,pos,restored);
        stand(zombie,pos);
        swing(h,zombie,true,false,"floor mob");
        swing(h,actor,true,false,"floor player");
        stand(zombie,pos.west(2));
        stand(actor,pos.west(2));
        swing(h,zombie,true,true,"departed mob");
        swing(h,actor,true,true,"departed player");
        zombie.discard();
        clean(h,pos);
        AboveTheMemeMod.LOGGER.info("ITEM_SWING_PASS player=false mob=false floor=false offhand=true departed=true");
        h.succeed();
    }

    private static void cooldown(GameTestHelper h, Actor actor, boolean worn, String label) {
        var item = source(CROSSBOW).getItem();
        var timers = actor.getCooldowns();
        h.assertTrue(!timers.isOnCooldown(item),"Cooldown began before swing "+label);
        swing(h,actor,true,true,label);
        int duration = 0;
        while (timers.isOnCooldown(item) && duration < 100) {
            timers.tick();
            duration++;
        }
        h.assertTrue(duration==(worn ? 60 : 0),label+" cooldown="+duration);
    }

    @GameTest(template="arena",batch="knife_item_gesture",timeoutTicks=80)
    public static void wornItemSwingPreservesSourceThresholdAndCooldown(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(5,3,5));
        var p = new Actor(h.getLevel(),pos);
        var bow = source(CROSSBOW);
        h.assertTrue(ItemCallbacks.swing(bow.getItem()) && bow.getMaxDamage()>11,"Missing damageable Spore source");
        p.setItemInHand(MAIN_HAND,bow);
        bow.setDamageValue(bow.getMaxDamage()-11);
        cooldown(h,p,false,"native 11");
        bow.setDamageValue(bow.getMaxDamage()-10);
        cooldown(h,p,true,"native 10");
        int damage = bow.getDamageValue();
        var paper = cut(h,CROSSBOW,bow);
        cooldown(h,p,false,"severed");
        grant(h,p,paper,p);
        cooldown(h,p,true,"learned 10");
        var back = recover(h,p,p,CROSSBOW);
        h.assertTrue(back.getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT).getInt("Damage")==damage
                && back.getOrCreateTag().getLong("power_ready")==h.getLevel().getGameTime()+60,
                "Returning the source did not preserve damage and cooldown");
        paste(h,p,pos,back);
        cooldown(h,p,true,"floor 10");
        stand(p,pos.west(2));
        cooldown(h,p,false,"departed");
        clean(h,pos);
        AboveTheMemeMod.LOGGER.info("ITEM_SWING_COOLDOWN_PASS durability11=0 durability10=60 learned=60 floor=60 departed=0");
        h.succeed();
    }
}
