package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemCallbacks;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Ice and Fire combines two status effects, one distinct impact sound and vanilla durability. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemCombatCallbackGameTest {
    private static final String ID = "iceandfire:hippocampus_slapper";
    private static final String KEY = "item_power:" + ID;

    public static final class Sounds implements AutoCloseable {
        final ServerLevel level;
        int count;

        Sounds(ServerLevel level) {
            this.level = level;
            MinecraftForge.EVENT_BUS.register(this);
        }

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void played(PlayLevelSoundEvent event) {
            if (event.getLevel() == level && !event.isCanceled() && event.getSound()!=null
                    && event.getSound().value() == SoundEvents.GUARDIAN_FLOP) count++;
        }

        @Override public void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private static ServerPlayer user(GameTestHelper h, BlockPos floor) {
        var p = FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"SlapperQA"));
        p.setGameMode(GameType.SURVIVAL);
        stand(p,floor);
        return p;
    }

    private static void stand(LivingEntity actor, BlockPos floor) {
        actor.moveTo(floor.getX()+.5, floor.getY()+1, floor.getZ()+.5, 0, 0);
        actor.setOnGround(true);
    }

    private static ItemStack source(GameTestHelper h, int wear, String marker) {
        var item = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(ID));
        h.assertTrue(ItemCallbacks.hit(item),"Original Ice and Fire hurtEnemy callback missing");
        ItemStack stack = new ItemStack(item);
        stack.setDamageValue(wear);
        stack.getOrCreateTag().putString("test_mark",marker);
        h.assertTrue(stack.isDamageableItem() && stack.getMaxDamage()>wear+3,"Invalid durability control");
        return stack;
    }

    private static ItemStack cut(GameTestHelper h, ItemStack item) {
        var paper = ItemMechanicInspector.severItemTrait(item,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,KEY);
        h.assertTrue(!paper.isEmpty() && ItemMechanicInspector.isSpecialSevered(item),"Failed to sever the original item");
        return paper;
    }

    private static int wear(GameTestHelper h, ItemStack sheet, String marker) {
        var root = sheet.getOrCreateTag();
        var tag = root.getCompound(TAG_SOURCE_ITEM_NBT);
        h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                && ID.equals(root.getString(TAG_SOURCE_ITEM_ID)) && marker.equals(tag.getString("test_mark")),
                "Wrong source, missing original tag or duplicate refund " + root);
        return tag.getInt("Damage");
    }

    private static ItemStack recover(GameTestHelper h, ServerPlayer receiver, LivingEntity donor) {
        h.assertTrue(receiver.getInventory().isEmpty(),"Receiver not empty before taking a skill");
        for (int i=0;i<2;i++) ConceptKnifeDispatcher.severBorrowedTrait(h.getLevel(),receiver,donor,"skill:"+KEY);
        ItemStack paper = receiver.getInventory().removeItemNoUpdate(0);
        h.assertTrue(!paper.isEmpty() && receiver.getInventory().isEmpty(),"Missing or duplicated learned item");
        return ItemStack.of(paper.save(new CompoundTag()));
    }

    private static void learn(GameTestHelper h, ServerPlayer user, ItemStack paper, LivingEntity target) {
        user.setItemInHand(MAIN_HAND,paper);
        var result = target==user ? paper.use(h.getLevel(),user,MAIN_HAND).getResult()
                : paper.interactLivingEntity(user,target,MAIN_HAND);
        h.assertTrue(result.consumesAction() && paper.isEmpty(),"Did not learn exactly one item");
        user.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
    }

    private static void strike(GameTestHelper h, LivingEntity actor, boolean expect, boolean invulnerable, String context) {
        var cow = EntityType.COW.create(h.getLevel());
        cow.setNoAi(true);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(100);
        cow.setHealth(cow.getMaxHealth());
        cow.moveTo(actor.getX(),actor.getY(),actor.getZ()+1.5);
        cow.setInvulnerable(invulnerable);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"Attack control did not spawn");
        var hand = actor.getMainHandItem();
        try (var sound = new Sounds(h.getLevel())) {
            if (actor instanceof ServerPlayer player) player.attack(cow);
            else ((Mob)actor).doHurtTarget(cow);
            var slow = cow.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            var nausea = cow.getEffect(MobEffects.CONFUSION);
            h.assertTrue((cow.getHealth() < cow.getMaxHealth()) != invulnerable,context+" damage control failed");
            boolean doses = expect
                    ? slow!=null && slow.getDuration()==100 && slow.getAmplifier()==2
                    && nausea!=null && nausea.getDuration()==100 && nausea.getAmplifier()==2
                    : slow==null && nausea==null;
            h.assertTrue(doses && sound.count==(expect ? 1 : 0) && actor.getMainHandItem()==hand,
                    context+" slow="+slow+" nausea="+nausea+" impact sounds="+sound.count);
        } finally {
            cow.discard();
        }
    }

    @GameTest(template="arena", batch="knife_item_combat_callback",timeoutTicks=80)
    public static void realItemPlayerAndMobKeepSoundDosesAndWear(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(4,3,4));
        var player = user(h,pos);
        var weapon = source(h,7,"original");
        player.setItemInHand(MAIN_HAND,weapon);
        strike(h,player,true,false,"native");
        h.assertTrue(weapon.getDamageValue()==8,"Native item must lose one durability");
        var paper = cut(h,weapon);
        h.assertTrue(wear(h,paper,"original")==8,"Original damage did not enter the paper");
        strike(h,player,false,false,"severed source");
        h.assertTrue(weapon.getDamageValue()==8,"Severed callback still spent durability");
        player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        learn(h,player,paper,player);
        strike(h,player,false,true,"rejected attack");
        strike(h,player,true,false,"learned player");
        var back = recover(h,player,player);
        h.assertTrue(wear(h,back,"original")==9,"Rejected or successful attack miscounted durability");
        strike(h,player,false,false,"removed player");
        var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE,4,4,4);
        zombie.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        learn(h,player,back,zombie);
        strike(h,zombie,true,false,"learned mob");
        var result = recover(h,player,zombie);
        h.assertTrue(wear(h,result,"original")==10,"Mob did not preserve used durability");
        strike(h,zombie,false,false,"removed mob");
        zombie.discard();
        AboveTheMemeMod.LOGGER.info("ITEM_HIT_LEARNED_PASS source=7->8 player=9 mob=10 slow=100/2 nausea=100/2 sound=1 rejected=0");
        h.succeed();
    }

    @GameTest(template="arena",batch="knife_item_combat_callback",timeoutTicks=80)
    public static void floorAndLearnedSourceDispatchOnlyOnce(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5,3,5));
        var away = pos.west(2);
        level.setBlockAndUpdate(pos,Blocks.OAK_PLANKS.defaultBlockState());
        var owner = user(h,away);
        var player = user(h,pos);
        var paper = cut(h,source(h,13,"floor"));
        var hit = new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
        owner.setShiftKeyDown(true);
        owner.setItemInHand(MAIN_HAND,paper);
        h.assertTrue(paper.getItem().useOn(new UseOnContext(owner,MAIN_HAND,hit)).consumesAction() && paper.isEmpty(),
                "Floor rejected real melee callback");
        owner.setShiftKeyDown(false);
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        var row = collectBlockEntries(level,pos).stream().filter(e -> e.traitBit()==BLOCK_RECOVER_ABILITY
                && e.keyId().startsWith("block_ability:") && !e.severed()).findFirst().orElseThrow();
        strike(h,player,true,false,"floor player");
        stand(player,away);
        strike(h,player,false,false,"departed player");
        var zombie = h.spawnWithNoFreeWill(EntityType.ZOMBIE,5,4,5);
        zombie.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        stand(zombie,pos);
        strike(h,zombie,true,false,"floor mob");
        stand(zombie,away);
        strike(h,zombie,false,false,"departed mob");
        zombie.discard();

        learn(h,player,cut(h,source(h,3,"self")),player);
        stand(player,pos);
        strike(h,player,true,false,"floor and self");
        int ownWear = wear(h,recover(h,owner,player),"self");
        h.assertTrue(severBlockTrait(level,pos,row.traitBit(),row.keyId(),owner)
                && !severBlockTrait(level,pos,row.traitBit(),row.keyId(),owner),"Floor recovered twice");
        int floorWear = wear(h,owner.getInventory().removeItemNoUpdate(0),"floor");
        h.assertTrue((ownWear==4 && floorWear==15 || ownWear==3 && floorWear==16)
                && owner.getInventory().isEmpty(),"Wrong per-source wear "+ownWear+"/"+floorWear);
        strike(h,player,false,false,"removed floor");
        clearBlockMask(level,pos);
        level.removeBlock(pos,false);
        AboveTheMemeMod.LOGGER.info("ITEM_HIT_BLOCK_PASS floor={} self={} overlapSound=1 departed=0 removed=0",floorWear,ownWear);
        h.succeed();
    }
}
