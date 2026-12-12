package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockSkillGrafts;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.FluidBody;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.gametest.KnifeBorrowedToolGameTest.Site;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingEvent.LivingTickEvent;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.FluidUtil;
import net.minecraftforge.fluids.capability.wrappers.FluidBucketWrapper;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.function.Consumer;

import static com.abovethememe.capability.sever.ISeveredCapability.TRAIT_BLOCK_SPECIAL;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.LivingLiquefactionHandler.*;
import static com.abovethememe.gametest.KnifeBorrowedToolGameTest.arena;
import static com.abovethememe.item.JsonTraitPaperItem.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_SELF_BORROWED;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_BLOCK;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_SELF;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraftforge.fluids.capability.IFluidHandler.FluidAction.SIMULATE;

/** Compare each carrier with a fresh cow touching the mod's own source block and fluid type. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeFluidBodyGameTest {
    private record Contact(float damage, int fire, int duration, int amplifier) {}

    private record Sample(Site site, String id, BucketItem bucket, FlowingFluid fluid, String effect) {
        String key() { return FluidBody.KEY + id; }

        ItemStack checkPaper(ItemStack stack) {
            var saved = ItemStack.of(stack.serializeNBT());
            var tag = saved.getOrCreateTag();
            site.h().assertTrue(saved.getCount()==1 && saved.getItem() instanceof JsonTraitPaperItem
                            && KIND_BLOCK_TRAIT.equals(tag.getString(TAG_PAPER_KIND)) && key().equals(tag.getString(TAG_KEY_ID)),
                    "Incorrect fluid paper for " + id + " " + tag);
            return saved;
        }

        void replay(ServerPlayer player, SeverTraitRequestPacket request) {
            player.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            ConceptKnifeDispatcher.handleTraitSeverRequest(player,request);
            ConceptKnifeDispatcher.handleTraitSeverRequest(player,request);
            site.h().assertTrue(player.getMainHandItem().is(ModItems.CONCEPT_KNIFE.get()),"Lost knife " + id);
            player.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        }

        ItemStack cutSlot(ItemStack original, String entry) {
            var row = ItemMechanicInspector.collectItemEntries(original).stream()
                    .filter(e -> !e.severed() && e.kind()==KIND_ITEM_SPECIAL && entry.equals(e.keyId())).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing item entry " + entry + " for " + id));
            var player = site.owner();
            var inventory = player.getInventory();
            inventory.setItem(11,original);
            replay(player,new SeverTraitRequestPacket(MODE_CONTAINER_SLOT,100011,BlockPos.ZERO,
                    row.kind(),row.traitBit(),entry,0));
            if (entry.equals(key())) {
                site.h().assertTrue(inventory.countItem(Items.BUCKET)==1 && inventory.countItem(bucket)==0,
                        "Bucket replay or incorrect return " + id);
                inventory.removeItemNoUpdate(inventory.findSlotMatchingItem(new ItemStack(Items.BUCKET)));
            } else {
                var host = inventory.removeItemNoUpdate(11);
                site.h().assertTrue(host.is(Items.STICK) && host.getCount()==1 && !ConceptItemGrafting.hasAnyGraft(host),
                        "Item recovery lost the carrier or retained its fluid " + id);
            }
            return takePaper(player);
        }

        ItemStack takePaper(ServerPlayer player) {
            var inventory = player.getInventory();
            site.h().assertTrue(inventory.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Incorrect refund count " + id);
            for (int i=0;i<inventory.items.size();++i) {
                if (!inventory.getItem(i).is(ModItems.JSON_TRAIT_PAPER.get())) continue;
                var sheet = inventory.removeItemNoUpdate(i);
                site.h().assertTrue(inventory.isEmpty(),"Unexpected extra item " + id);
                return checkPaper(sheet);
            }
            throw new AssertionError("Missing fluid refund " + id);
        }

        ItemStack cutBucket() {
            return cutSlot(new ItemStack(bucket),key());
        }

        void checkPassenger(ItemStack filled) {
            var original = new ItemStack(bucket);
            var recipe = Ingredient.of(bucket);
            site.h().assertTrue(recipe.test(original) && !recipe.test(filled),"Recipe accepted a passenger " + id);
            // BucketItem subclasses may omit the standard capability. Exercise the Forge wrapper itself as well.
            var tank = new FluidBucketWrapper(filled);
            var plain = new FluidBucketWrapper(original).drain(1000,SIMULATE);
            site.h().assertTrue(plain.getFluid()==fluid && plain.getAmount()==1000
                            && FluidUtil.getFluidContained(filled).isEmpty() && tank.drain(1000,SIMULATE).isEmpty()
                            && tank.fill(new FluidStack(fluid,1000),SIMULATE)==0,"Tank accessed a passenger " + id);
            reject(site.h(),filled,key());
        }

        Contact observe(Vec3 pos, Consumer<Mob> action) {
            var cow = site.h().spawnWithNoFreeWill(EntityType.COW,8,4,8);
            try {
                cow.setPos(pos);
                cow.tickCount = 40; // Bile checks the visitor's clock. Greek fire ignites on the -1 to 0 transition.
                cow.setRemainingFireTicks(-1);
                var health = cow.getHealth();
                action.accept(cow);
                var dose = effect==null ? null : cow.getEffect(ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse(effect)));
                return new Contact(health-cow.getHealth(),Math.max(0,cow.getRemainingFireTicks()),
                        dose==null ? 0 : dose.getDuration(),dose==null ? 0 : dose.getAmplifier());
            } finally {
                cow.discard();
            }
        }

        Contact nativeControl() {
            var level = site.level();
            var pos = site.target();
            var state = level.getBlockState(pos);
            var liquid = state.getFluidState();
            site.h().assertTrue(liquid.isSource() && liquid.getType()==fluid
                            && state.is(ForgeRegistries.BLOCKS.getValue(ResourceLocation.tryParse(id))),
                    "Wrong original source " + id + " " + state);
            var expected = observe(Vec3.atBottomCenterOf(pos),cow -> {
                state.entityInside(level,pos,cow);
                liquid.move(cow,Vec3.ZERO,.08D);
            });
            site.h().assertTrue(expected.damage>0 && (effect==null ? expected.fire>0 : expected.duration>0),
                    "No native contact effect " + id + " " + expected);
            return expected;
        }

        ItemStack cutSource() {
            var level = site.level();
            var pos = site.target();
            var row = collectBlockEntries(level,pos).stream()
                    .filter(e -> !e.severed() && e.traitBit()==BLOCK_FLOW && key().equals(e.keyId())).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing world source " + key()));
            site.h().assertTrue(severBlockTrait(level,pos,BLOCK_FLOW,row.keyId(),site.owner()) && level.isEmptyBlock(pos)
                            && !severBlockTrait(level,pos,BLOCK_FLOW,row.keyId(),site.owner()),
                    "Source was not drained exactly once " + id);
            var paper = checkPaper(site.recovered());
            level.setBlockAndUpdate(pos,fluid.getFlowing(4,false).createLegacyBlock());
            var flowing = level.getBlockState(pos);
            site.h().assertTrue(!flowing.getFluidState().isSource() && flowing.getFluidState().getType()==fluid.getFlowing()
                            && collectBlockEntries(level,pos).stream().noneMatch(e -> !e.severed() && key().equals(e.keyId()))
                            && !severBlockTrait(level,pos,BLOCK_FLOW,key(),site.owner())
                            && level.getBlockState(pos)==flowing && site.owner().getInventory().isEmpty(),
                    "Flowing cell was treated as a source " + id);
            level.setBlockAndUpdate(pos,Blocks.AIR.defaultBlockState());
            return paper;
        }

        void body(LivingEntity host, Contact expected) {
            site.h().assertTrue(FluidBody.fluid(host)==fluid && getLiquidForm(host)==LIQUID_MODDED
                            && isActivelyLiquefied(host) && host.getBbHeight()<=.35F,
                    "Lost liquid form " + id + " " + host + " height=" + host.getBbHeight());
            var actual = observe(host.position(),cow -> onLivingTick(new LivingTickEvent(host)));
            site.h().assertTrue(expected.equals(actual) && site.level().getFluidState(host.blockPosition()).isEmpty(),
                    id + " body " + host + " expected " + expected + " got " + actual);
        }

        ItemStack player(Contact expected) {
            var victim = site.miner();
            var level = site.level();
            var target = Vec3.atBottomCenterOf(site.target());
            float height = victim.getBbHeight(), eye = victim.getEyeHeight();
            site.learn(cutBucket());
            body(victim,expected);
            try {
                var filled = ItemStack.of(tryScoopLiquefiedPlayer(level,victim,site.owner()).serializeNBT());
                site.h().assertTrue(filled.is(bucket) && isLiquidPlayerBucket(filled)
                                && PlayerBlockCaptivityManager.isPlayerBucketed(victim) && victim.noPhysics && victim.isInvisible(),
                        "Wrong player bucket " + id + " " + filled);
                checkPassenger(filled);
                var duplicate = filled.copy();
                site.owner().setItemInHand(MAIN_HAND,filled);
                site.h().assertTrue(tryPourLiquefiedPlayer(level,filled,target,site.owner())
                                && !tryPourLiquefiedPlayer(level,duplicate,target,site.owner())
                                && !PlayerBlockCaptivityManager.isPlayerCaptive(victim) && !victim.noPhysics
                                && !victim.isInvisible() && victim.distanceToSqr(target)<.01,
                        "Player release failed or replayed " + id);
                body(victim,expected);
                replay(victim,new SeverTraitRequestPacket(MODE_SELF,victim.getId(),BlockPos.ZERO,
                        KIND_SELF_BORROWED,TRAIT_BLOCK_SPECIAL,"block_sp:"+key(),0));
                site.h().assertTrue(FluidBody.fluid(victim)==null && getLiquidForm(victim)==LIQUID_NONE
                                && !isActivelyLiquefied(victim) && Math.abs(victim.getBbHeight()-height)<.01F
                                && Math.abs(victim.getEyeHeight()-eye)<.01F,"Self-cut did not restore dimensions " + id);
                return takePaper(victim);
            } finally {
                if (PlayerBlockCaptivityManager.isPlayerCaptive(victim))
                    PlayerBlockCaptivityManager.releasePlayer(level.getServer(),victim.getUUID(),level,
                            target.x,target.y,target.z,true,null);
                site.owner().setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            }
        }

        void mob(ItemStack sheet, Contact expected) {
            var pig = site.h().spawnWithNoFreeWill(EntityType.PIG,5,4,5);
            Mob restored = null;
            try {
                site.owner().setItemInHand(MAIN_HAND,sheet);
                site.h().assertTrue(sheet.interactLivingEntity(site.owner(),pig,MAIN_HAND).consumesAction()
                                && sheet.isEmpty(),"Pig rejected source paper " + id);
                body(pig,expected);
                var filled = ItemStack.of(tryScoopLiquefiedMob(site.level(),pig,site.owner()).serializeNBT());
                site.h().assertTrue(pig.isRemoved() && filled.is(bucket) && isLiquidMobBucket(filled),
                        "Wrong mob bucket " + id + " " + filled);
                checkPassenger(filled);
                restored = tryPourLiquefiedMob(site.level(),filled,Vec3.atBottomCenterOf(site.target()),site.owner());
                site.h().assertTrue(restored!=null && restored.getType()==EntityType.PIG,"Lost pig in " + id);
                body(restored,expected);
            } finally {
                pig.discard();
                if (restored!=null) restored.discard();
                site.owner().setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            }
        }

        void itemAndFloor(ItemStack paper, Contact expected) {
            var maker = site.owner();
            maker.getInventory().setItem(11,new ItemStack(Items.STICK));
            maker.inventoryMenu.setCarried(paper);
            maker.inventoryMenu.clicked(11,1,ClickType.PICKUP,maker);
            var stick = ItemStack.of(maker.getInventory().removeItemNoUpdate(11).serializeNBT());
            site.h().assertTrue(paper.isEmpty() && maker.inventoryMenu.getCarried().isEmpty()
                            && stick.is(Items.STICK) && ConceptItemGrafting.hasAnyGraft(stick),
                    "Inventory rejected fluid paper " + id);
            maker.setItemInHand(MAIN_HAND,stick);
            var hit = observe(maker.position().add(0,0,1.5),maker::attack);
            // Melee has its own base damage and invulnerability frames. Compare the native status separately.
            site.h().assertTrue(hit.damage>0 && hit.duration==expected.duration && hit.amplifier==expected.amplifier
                            && hit.fire==expected.fire && maker.getMainHandItem()==stick,
                    id + " melee expected " + expected + " got " + hit);
            maker.setItemInHand(MAIN_HAND,ItemStack.EMPTY);

            var original = site.level().getBlockState(site.floor());
            site.paste(cutSlot(stick,"ungraft:0"));
            var duplicate = cutBucket();
            site.h().assertTrue(!BlockSkillGrafts.install(site.level(),maker,site.floor(),duplicate,true).consumesAction()
                            && duplicate.getCount()==1,"Duplicate floor paper consumed " + id);
            var step = observe(Vec3.atBottomCenterOf(site.floor().above()),
                    cow -> BlockSkillGrafts.contact(new LivingTickEvent(cow)));
            site.h().assertTrue(expected.equals(step) && site.level().getBlockState(site.floor())==original,
                    id + " floor expected " + expected + " got " + step);
            var row = collectBlockEntries(site.level(),site.floor()).stream()
                    .filter(e -> e.traitBit()==BLOCK_RECOVER_ABILITY && !e.severed()).findFirst().orElseThrow();
            replay(maker,new SeverTraitRequestPacket(MODE_BLOCK,-1,site.floor(),row.kind(),row.traitBit(),row.keyId(),0));
            site.h().assertTrue(site.level().getBlockState(site.floor())==original
                            && !hasGraftFlag(site.level(),site.floor(),GRAFT_ABILITY),"Lost floor or retained fluid " + id);
            boat(takePaper(maker),expected);
        }

        void boat(ItemStack paper, Contact expected) {
            var owner = site.owner();
            var boat = EntityType.BOAT.create(site.level());
            boat.setPos(Vec3.atBottomCenterOf(site.floor().above().south()));
            site.h().assertTrue(site.level().addFreshEntity(boat),"Could not spawn boat");
            try {
                owner.setShiftKeyDown(true);
                owner.setItemInHand(MAIN_HAND,paper);
                site.h().assertTrue(owner.interactOn(boat,MAIN_HAND).consumesAction() && paper.isEmpty()
                                && !owner.isPassenger(),"Boat rejected " + id);
                var ride = observe(boat.position(),cow -> {
                    site.h().assertTrue(cow.startRiding(boat,true),"Cow could not board");
                    MinecraftForge.EVENT_BUS.post(new LivingTickEvent(cow));
                    cow.stopRiding();
                });
                site.h().assertTrue(expected.equals(ride),id + " boat expected " + expected + " got " + ride);
                owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                owner.interactOn(boat,MAIN_HAND);
                owner.interactOn(boat,MAIN_HAND);
                site.h().assertTrue(boat.isAlive() && owner.getInventory().countItem(ModItems.JSON_TRAIT_PAPER.get())==1,
                        "Lost or duplicated mounted fluid " + id);
                checkPaper(owner.getInventory().items.stream().filter(i -> i.is(ModItems.JSON_TRAIT_PAPER.get()))
                        .findFirst().orElseThrow());
            } finally {
                owner.setShiftKeyDown(false);
                owner.getInventory().clearContent();
                boat.discard();
            }
        }
    }

    private static void reject(GameTestHelper h, ItemStack stack, String key) {
        var before = stack.copy();
        h.assertTrue(ItemMechanicInspector.collectItemEntries(stack).stream()
                        .noneMatch(e -> !e.severed() && e.keyId().startsWith(FluidBody.KEY))
                        && ItemMechanicInspector.severItemTrait(stack,KIND_ITEM_SPECIAL,0,key).isEmpty()
                        && ItemStack.matches(before,stack),"Invalid or occupied bucket accepted or changed " + stack);
    }

    private static void compare(GameTestHelper h, String id, String bucketId, String effect) {
        var sourceId = ResourceLocation.tryParse(id);
        if (!ModList.get().isLoaded(sourceId.getNamespace())) {
            AboveTheMemeMod.LOGGER.info("PACK_SKIP scenario=fluid_body missing={}",sourceId.getNamespace());
            h.succeed();
            return;
        }
        arena(h,s -> {
            if (!(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(bucketId)) instanceof BucketItem bucket)
                    || !(ForgeRegistries.FLUIDS.getValue(sourceId) instanceof FlowingFluid fluid))
                throw new AssertionError("Missing source or bucket " + id);
            h.assertTrue(bucket.getFluid()==fluid && fluid.getBucket()==bucket && fluid.getSource()==fluid
                            && FluidBody.fluid(new ItemStack(bucket))==fluid,
                    "Wrong bucket or source registration " + id);
            var sample = new Sample(s,id,bucket,fluid,effect);
            try {
                h.assertTrue(bucket.emptyContents(s.owner(),s.level(),s.target(),null,new ItemStack(bucket)),
                        "Original bucket could not place " + id);
                var expected = sample.nativeControl();
                var sourceSheet = sample.cutSource();
                var recovered = sample.player(expected);
                sample.mob(sourceSheet,expected);
                sample.itemAndFloor(recovered,expected);
                AboveTheMemeMod.LOGGER.info("FLUID_BODY_PASS id={} native={} source=1 flowing=0 player=1 mob=1 drain=0 recipe=0 self=1 melee=1 floor=1 boat=1",
                        id,expected);
            } finally {
                clearBlockMask(s.level(),s.target());
                s.level().setBlockAndUpdate(s.target(),Blocks.AIR.defaultBlockState());
            }
        });
    }

    @GameTest(template="arena",batch="knife_fluid_body",timeoutTicks=120)
    public static void sporeBileUsesNativeMovementCallback(GameTestHelper h) {
        compare(h,"spore:bile","spore:bucket_of_bile","spore:biled");
    }

    @GameTest(template="arena",batch="knife_fluid_body",timeoutTicks=120)
    public static void stomachAcidKeepsNativeDecomposition(GameTestHelper h) {
        compare(h,"phayriosisreborn:stomach_acid","phayriosisreborn:stomach_acid_bucket","phayriosisreborn:decomposition");
    }

    @GameTest(template="arena",batch="knife_fluid_body",timeoutTicks=120)
    public static void greekFireKeepsNativeIgnitionAndBucket(GameTestHelper h) {
        compare(h,"locusazzurro_icaruswings:greek_fire","locusazzurro_icaruswings:greek_fire_bucket",null);
    }

    @GameTest(template="arena",batch="knife_fluid_body",timeoutTicks=120)
    public static void invalidBucketsRejectForgedFluidKeysAndPreserveVanillaFlow(GameTestHelper h) {
        for (var item : List.of(Items.BUCKET,Items.MILK_BUCKET,Items.POWDER_SNOW_BUCKET,
                Items.COD_BUCKET,Items.AXOLOTL_BUCKET,Items.WATER_BUCKET,Items.LAVA_BUCKET)) {
            var stack = new ItemStack(item);
            reject(h,stack,FluidBody.KEY+"spore:bile");
            if (item==Items.WATER_BUCKET || item==Items.LAVA_BUCKET) {
                String key = "block_flow:fluid_flow_" + (item==Items.WATER_BUCKET ? "water" : "lava");
                h.assertTrue(ItemMechanicInspector.collectItemEntries(stack).stream()
                                .anyMatch(e -> !e.severed() && key.equals(e.keyId())),"Missing vanilla flow " + key);
            }
        }
        h.succeed();
    }
}
