package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import com.abovethememe.core.conceptknife.UpgradePart;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.function.Function;
import java.util.function.IntSupplier;

import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_KEY_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** One survival template travels through four different hosts, with no spare copies. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeUpgradeRelayGameTest {
    private static final String ID="minecraft:netherite_upgrade_smithing_template";
    private static final String KEY=UpgradePart.KEY+ID;
    private static final Item TEMPLATE=Items.NETHERITE_UPGRADE_SMITHING_TEMPLATE;

    private static int learned(LivingEntity target) {
        var entries=target.getPersistentData().getList("abovethememe:upgrade_parts", Tag.TAG_COMPOUND);
        var exposed=SeveredCapabilityProvider.get(target)
                .map(cap -> cap.getBorrowedSkillKeys().contains(KEY)).orElse(false);
        if (exposed!=!entries.isEmpty()) return -1;
        return entries.size();
    }

    private static void equip(ServerPlayer player, ItemStack receiver) {
        player.setShiftKeyDown(true);
        player.setItemInHand(OFF_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        player.setItemInHand(MAIN_HAND,receiver);
    }

    private static void clear(ServerPlayer player) {
        player.setShiftKeyDown(false);
        player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        player.setItemInHand(OFF_HAND,ItemStack.EMPTY);
    }

    private static ItemStack relay(Site s, String stage, ServerPlayer actor, Item receiver,
                                   Function<ServerPlayer, PlayerInteractEvent> action, IntSupplier remaining,
                                   boolean ownerOnly) {
        var h=s.h();
        h.assertTrue(remaining.getAsInt()==1,stage+" missing installed part");
        if (ownerOnly) {
            var stranger=s.miner();
            h.assertTrue(!stranger.hasPermissions(2) && !stranger.getUUID().equals(actor.getUUID()),
                    "Ownership check requires a distinct non-operator");
            var original=new ItemStack(Items.AMETHYST_SHARD);
            equip(stranger,original.copy());
            MinecraftForge.EVENT_BUS.post(action.apply(stranger));
            h.assertTrue(remaining.getAsInt()==1 && ItemStack.matches(original,stranger.getMainHandItem()),
                    stage+" foreign player could take the component");
            clear(stranger);
            h.assertTrue(stranger.getInventory().isEmpty(),stage+" foreign player obtained an extra drop");
        }

        var pair=new ItemStack(Items.STICK,2);
        equip(actor,pair.copy());
        MinecraftForge.EVENT_BUS.post(action.apply(actor));
        h.assertTrue(ItemStack.matches(pair,actor.getMainHandItem()) && remaining.getAsInt()==1,
                stage+" a stacked receiver consumed or copied the component");

        var host=new ItemStack(receiver);
        host.getOrCreateTag().putString("host_marker",stage);
        actor.setItemInHand(MAIN_HAND,host);
        var event=action.apply(actor);
        MinecraftForge.EVENT_BUS.post(event);
        var grafted=ItemStack.of(actor.getMainHandItem().serializeNBT());
        var effective=UpgradePart.effective(grafted);
        h.assertTrue(event.isCanceled() && remaining.getAsInt()==0 && grafted.is(receiver)
                        && grafted.getCount()==1 && UpgradePart.has(grafted)
                        && stage.equals(grafted.getOrCreateTag().getString("host_marker"))
                        && effective.is(TEMPLATE) && effective.getCount()==1
                        && effective.getOrCreateTag().getInt("relay_origin")==48
                        && actor.getOffhandItem().is(ModItems.CONCEPT_KNIFE.get()),
                stage+" did not move the original template to exactly one physical receiver");

        MinecraftForge.EVENT_BUS.post(action.apply(actor));
        h.assertTrue(ItemStack.matches(grafted,actor.getMainHandItem()),stage+" changed the receiver on repeat");
        var fresh=new ItemStack(Items.FLINT);
        actor.setItemInHand(MAIN_HAND,fresh.copy());
        MinecraftForge.EVENT_BUS.post(action.apply(actor));
        h.assertTrue(remaining.getAsInt()==0 && ItemStack.matches(fresh,actor.getMainHandItem()),
                stage+" copied the component to a second receiver");
        clear(actor);
        h.assertTrue(actor.getInventory().isEmpty(),stage+" unexpectedly returned a paper or donor");

        var sheet=s.cut(grafted,"ungraft:0");
        h.assertTrue(grafted.is(receiver) && !UpgradePart.has(grafted)
                        && KEY.equals(sheet.getOrCreateTag().getString(TAG_KEY_ID))
                        && sheet.getTag().getCompound(TAG_SOURCE_ITEM_NBT).getInt("relay_origin")==48,
                stage+" did not return the original template paper");
        return sheet;
    }

    @GameTest(template="arena",batch="knife_upgrade_relay",timeoutTicks=140)
    public static void oneTemplateMovesAcrossPlayerCowBlockAndBoat(GameTestHelper h) {
        arena(h,s -> {
            var donor=new ItemStack(TEMPLATE);
            donor.getOrCreateTag().putInt("relay_origin",48);
            s.learn(s.cut(donor,KEY));
            h.assertTrue(UpgradePart.cut(donor) && UpgradePart.effective(donor).isEmpty(),
                    "The extracted template still works");
            var paper=relay(s,"self",s.miner(),Items.APPLE,
                    actor -> new PlayerInteractEvent.RightClickItem(actor,MAIN_HAND),
                    () -> learned(s.miner()),false);

            var cow=h.spawnWithNoFreeWill(EntityType.COW,4,4,5);
            var owner=s.owner();
            try {
                owner.setItemInHand(MAIN_HAND,paper);
                h.assertTrue(paper.interactLivingEntity(owner,cow,MAIN_HAND).consumesAction() && paper.isEmpty(),
                        "Cow rejected the returned paper");
                paper=relay(s,"cow",owner,Items.IRON_INGOT,
                        actor -> new PlayerInteractEvent.EntityInteract(actor,MAIN_HAND,cow),
                        () -> learned(cow),false);
            } finally {
                cow.discard();
            }

            s.paste(paper);
            var floor=s.floor();
            var state=s.level().getBlockState(floor);
            var hit=new BlockHitResult(Vec3.atBottomCenterOf(floor.above()),Direction.UP,floor,false);
            paper=relay(s,"block",owner,Items.OAK_PLANKS,
                    actor -> new PlayerInteractEvent.RightClickBlock(actor,MAIN_HAND,floor,hit),
                    () -> (int)BlockMechanicManager.collectBlockEntries(s.level(),floor).stream()
                            .filter(e -> !e.severed() && e.traitBit()==BlockMechanicManager.BLOCK_RECOVER_ABILITY
                                    && ID.equals(e.sourceItem())).count(),true);
            h.assertTrue(s.level().getBlockState(floor)==state,"Moving a component replaced the block");

            var boat=EntityType.BOAT.create(s.level());
            boat.moveTo(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5);
            h.assertTrue(s.level().addFreshEntity(boat),"Test boat failed to spawn");
            try {
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND,paper);
                var install=new PlayerInteractEvent.EntityInteract(owner,MAIN_HAND,boat);
                MinecraftForge.EVENT_BUS.post(install);
                h.assertTrue(install.isCanceled() && paper.isEmpty(),"Boat rejected the returned paper");
                var returned=relay(s,"boat",owner,Items.BOOK,
                        actor -> new PlayerInteractEvent.EntityInteract(actor,MAIN_HAND,boat),
                        () -> boat.getPersistentData().getCompound("abovethememe:mounted_abilities")
                                .getList("papers",Tag.TAG_COMPOUND).size(),true);
                h.assertTrue(boat.isAlive() && !owner.isPassenger() && returned.getCount()==1,
                        "Boat was replaced, mounted or yielded extra papers");
                AboveTheMemeMod.LOGGER.info("UPGRADE_RELAY_PASS template=1 self=1 cow=1 block=1 boat=1 denied=2 duplicates=0");
            } finally {
                boat.discard();
            }
        });
    }
}
