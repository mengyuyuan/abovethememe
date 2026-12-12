package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.UUID;
import java.util.function.Consumer;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_ID;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Work through the actual tool inspection, paper, survival harvest and recovery paths. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeBorrowedToolGameTest {
    private static final String PICK = "minecraft:diamond_pickaxe";

    private static Item item(String id) {
        var found = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id));
        if (found == null || found == Items.AIR) throw new AssertionError("Missing original tool or drop " + id);
        return found;
    }

    static ItemStack tool(String id, int damage) {
        var stack = new ItemStack(item(id));
        stack.setDamageValue(damage);
        stack.getOrCreateTag().putInt("test_marker",1000 + damage);
        return stack;
    }

    private static ServerPlayer player(ServerLevel level, BlockPos floor) {
        var actor = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"MiningQA"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.moveTo(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5,0,0);
        actor.setOnGround(true);
        return actor;
    }

    record Site(GameTestHelper h, ServerLevel level, BlockPos floor, BlockPos target,
                        ServerPlayer owner, ServerPlayer miner) {
        void stand(BlockPos at) {
            miner.moveTo(at.getX()+.5, at.getY()+1, at.getZ()+.5,0,0);
            miner.setOnGround(true);
            tick();
        }

        void tick() {
            ++miner.tickCount;
            MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(miner));
        }

        ItemStack cut(ItemStack original, String key) {
            var entry = ItemMechanicInspector.collectItemEntries(original).stream()
                    .filter(e -> !e.severed() && e.keyId().equals(key)).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing cutting entry " + key));
            var sheet = ItemMechanicInspector.severItemTrait(original,entry.kind(),entry.traitBit(),key);
            h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                    && ItemMechanicInspector.severItemTrait(original,entry.kind(),entry.traitBit(),key).isEmpty(),
                    "Failed to cut exactly one paper for " + key);
            return ItemStack.of(sheet.save(new CompoundTag()));
        }

        ItemStack cut(ItemStack original) {
            return cut(original,"item_power:" + ForgeRegistries.ITEMS.getKey(original.getItem()));
        }

        void paste(ItemStack paper) {
            var hit = new BlockHitResult(Vec3.atBottomCenterOf(floor.above()),Direction.UP,floor,false);
            owner.setShiftKeyDown(true);
            owner.setItemInHand(MAIN_HAND,paper);
            h.assertTrue(paper.getItem().useOn(new UseOnContext(owner,MAIN_HAND,hit)).consumesAction()
                            && paper.isEmpty(),"Platform rejected a tool or enchantment");
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.setShiftKeyDown(false);
        }

        TraitEntry row(String id) {
            return collectBlockEntries(level,floor).stream().filter(e -> !e.severed()
                    && e.traitBit()==BLOCK_RECOVER_ABILITY && id.equals(e.sourceItem())).findFirst()
                    .orElseThrow(() -> new AssertionError("Missing installed tool " + id));
        }

        void learn(ItemStack paper) {
            miner.setItemInHand(MAIN_HAND,paper);
            h.assertTrue(paper.use(level,miner,MAIN_HAND).getResult().consumesAction() && paper.isEmpty(),
                    "Could not learn tool from one paper");
            miner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            tick();
        }

        ItemStack recovered() {
            var sheet = owner.getInventory().removeItemNoUpdate(0);
            h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1 && owner.getInventory().isEmpty(),
                    "Missing or duplicated tool " + sheet);
            return ItemStack.of(sheet.save(new CompoundTag()));
        }

        ItemStack take(String id) {
            var entry = row(id);
            h.assertTrue(severBlockTrait(level,floor,entry.traitBit(),entry.keyId(),owner)
                            && !severBlockTrait(level,floor,entry.traitBit(),entry.keyId(),owner),
                    "Could not take exactly one " + id);
            return recovered();
        }

        ItemStack unlearn(String id) {
            for (int i=0;i<2;i++) ConceptKnifeDispatcher.severBorrowedTrait(level,owner,miner,"skill:item_power:" + id);
            return recovered();
        }

        CompoundTag wear(ItemStack paper, String id, int start, int end) {
            var root = paper.getOrCreateTag();
            var state = root.getCompound(TAG_SOURCE_ITEM_NBT);
            h.assertTrue(id.equals(root.getString(TAG_SOURCE_ITEM_ID)) && state.getInt("test_marker")==1000+start
                            && state.getInt("Damage")==end, "Expected " + id + " wear " + start + " -> " + end + " got " + root);
            return state;
        }

        float check(Block block, boolean harvest) {
            var state = block.defaultBlockState();
            level.setBlockAndUpdate(target,state);
            float speed = miner.getDigSpeed(state,target);
            boolean canDrop = miner.hasCorrectToolForDrops(state);
            boolean forge = state.canHarvestBlock(level,target,miner);
            h.assertTrue(canDrop==harvest && forge==harvest,
                    "Incorrect tier on " + block + " player=" + canDrop + " forge=" + forge + " speed=" + speed);
            return speed;
        }

        void drops(Item expected) {
            var entities = level.getEntitiesOfClass(ItemEntity.class,new AABB(target).inflate(.75),e -> !e.isRemoved());
            var loot = entities.stream().map(ItemEntity::getItem).toList();
            entities.forEach(ItemEntity::discard);
            h.assertTrue(expected==Items.AIR ? loot.isEmpty()
                    : loot.size()==1 && loot.get(0).is(expected) && loot.get(0).getCount()==1,
                    "Expected " + expected + " got " + loot);
        }

        void checkOreEvent(boolean expected, String where) {
            level.setBlockAndUpdate(target,Blocks.DIAMOND_ORE.defaultBlockState());
            int experience = new BlockEvent.BreakEvent(level,target,level.getBlockState(target),miner).getExpToDrop();
            h.assertTrue((experience>0)==expected,where + " initial break event XP=" + experience);
        }

        void mineOre(Item drop, boolean expectedExperience, String stage) {
            // Curios can also award XP for a previous failed harvest. Count only this removal.
            var area = new AABB(target).inflate(1);
            level.getEntitiesOfClass(ExperienceOrb.class,area).forEach(ExperienceOrb::discard);
            checkOreEvent(expectedExperience,stage);
            mine(Blocks.DIAMOND_ORE,drop);
            var orbs = level.getEntitiesOfClass(ExperienceOrb.class,area,e -> !e.isRemoved());
            h.assertTrue(!orbs.isEmpty()==expectedExperience,stage + " expected XP=" + expectedExperience);
            orbs.forEach(ExperienceOrb::discard);
        }

        void mine(Block block, Item expected) {
            level.setBlockAndUpdate(target,block.defaultBlockState());
            h.assertTrue(miner.gameMode.destroyBlock(target) && level.isEmptyBlock(target),"Mining failed for " + block);
            drops(expected);
        }
    }

    static void arena(GameTestHelper h, Consumer<Site> scenario) {
        CarrierArena.whenTracking(h,() -> {
            var level = h.getLevel();
            var floor = h.absolutePos(new BlockPos(5,3,5));
            var target = floor.above().south(2);
            level.setBlockAndUpdate(floor,Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(floor.west(2),Blocks.STONE.defaultBlockState());
            try {
                scenario.accept(new Site(h,level,floor,target,player(level,floor.west(2)),player(level,floor)));
            } finally {
                clearBlockMask(level,floor);
                level.removeBlock(floor,false);
                level.removeBlock(floor.west(2),false);
                level.removeBlock(target,false);
            }
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void platformCombinesPickaxeAndSilkTouchForRealDrops(GameTestHelper h) {
        arena(h,s -> {
            var second = new ItemStack(Items.IRON_PICKAXE);
            second.enchant(Enchantments.SILK_TOUCH,1);
            s.miner.setItemInHand(MAIN_HAND,second);
            s.mineOre(Items.DIAMOND_ORE,false,"native silk touch");
            var pick = tool(PICK,8);
            s.miner.setItemInHand(MAIN_HAND,pick);
            float nativeSpeed = s.check(Blocks.DIAMOND_ORE,true);
            s.mineOre(Items.DIAMOND,true,"native pick");
            h.assertTrue(nativeSpeed>1 && pick.getDamageValue()==9,"Native control failed");
            var power = s.cut(pick);
            h.assertTrue(s.check(Blocks.DIAMOND_ORE,false)==1,"Donor retained its mining speed");
            s.mine(Blocks.DIAMOND_ORE,Items.AIR);
            h.assertTrue(pick.getDamageValue()==9,"Severed pickaxe paid wear");
            var stick = new ItemStack(Items.STICK);
            s.miner.setItemInHand(MAIN_HAND,stick);
            s.paste(power);
            s.tick();
            h.assertTrue(s.check(Blocks.DIAMOND_ORE,true)==nativeSpeed,"Platform changed mining speed");
            s.mineOre(Items.DIAMOND,true,"borrowed pick");

            s.paste(s.cut(second,"minecraft:silk_touch"));
            s.tick();
            s.mineOre(Items.DIAMOND_ORE,false,"borrowed silk touch");
            s.stand(s.floor.west(2));
            h.assertTrue(s.check(Blocks.DIAMOND_ORE,false)==1,"Speed followed player off platform");
            s.mine(Blocks.DIAMOND_ORE,Items.AIR);
            s.stand(s.floor);
            s.wear(s.take(PICK),PICK,8,11);
            s.tick();
            s.check(Blocks.DIAMOND_ORE,false);
            s.mine(Blocks.DIAMOND_ORE,Items.AIR);
            h.assertTrue(s.miner.getMainHandItem()==stick && ItemStack.matches(stick,new ItemStack(Items.STICK)),
                    "Platform replaced or modified the actual stick");
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_SILK_PASS speed={} stick=diamond silk=ore xp=on/off wear=8->11 off=none",nativeSpeed);
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void emptyHandLearnsToolAndPaysOnceBeforePlatform(GameTestHelper h) {
        arena(h,s -> {
            s.paste(s.cut(tool(PICK,33)));
            s.learn(s.cut(tool(PICK,5)));
            s.check(Blocks.OBSIDIAN,true);
            s.mine(Blocks.OBSIDIAN,Items.OBSIDIAN);
            s.wear(s.unlearn(PICK),PICK,5,6);
            s.tick();
            s.mine(Blocks.OBSIDIAN,Items.OBSIDIAN);
            s.wear(s.take(PICK),PICK,33,34);
            s.tick();
            s.check(Blocks.OBSIDIAN,false);
            s.mine(Blocks.OBSIDIAN,Items.AIR);
            h.assertTrue(s.miner.getInventory().isEmpty(),"A temporary tool escaped into the miner's inventory");
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_LEARN_PASS empty=obsidian self=5->6 floor=33->34 removed=none");
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void lowTierRetainsSpeedButCannotHarvestObsidian(GameTestHelper h) {
        arena(h,s -> {
            String id = "minecraft:wooden_pickaxe";
            var donor = tool(id,3);
            s.miner.setItemInHand(MAIN_HAND,donor);
            float speed = s.check(Blocks.OBSIDIAN,false);
            s.mine(Blocks.OBSIDIAN,Items.AIR);
            h.assertTrue(speed>1 && donor.getDamageValue()==4,"Unexpected wooden pickaxe control");
            s.learn(s.cut(donor));
            h.assertTrue(s.check(Blocks.OBSIDIAN,false)==speed,"Wrong borrowed wooden pickaxe speed");
            s.mine(Blocks.OBSIDIAN,Items.AIR);
            s.wear(s.unlearn(id),id,3,5);
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_TIER_PASS wood={} obsidian=none wear=3->5",speed);
        });
    }

    public static final class CancelBreak {
        private final Site site;
        private int calls;
        CancelBreak(Site site) { this.site = site; }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void onBreak(BlockEvent.BreakEvent event) {
            if (event.getPlayer()==site.miner && site.target.equals(event.getPos())) {
                ++calls;
                event.setCanceled(true);
            }
        }
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void cancellationKeepsLastUseAndFinalDropConsumesTool(GameTestHelper h) {
        arena(h,s -> {
            s.paste(s.cut(tool(PICK,new ItemStack(Items.DIAMOND_PICKAXE).getMaxDamage()-1)));
            s.tick();
            var entry = s.row(PICK);
            s.check(Blocks.OBSIDIAN,true);
            var veto = new CancelBreak(s);
            MinecraftForge.EVENT_BUS.register(veto);
            try {
                h.assertTrue(!s.miner.gameMode.destroyBlock(s.target) && veto.calls==1
                        && s.level.getBlockState(s.target).is(Blocks.OBSIDIAN),"Late veto lost block");
                s.drops(Items.AIR);
            } finally {
                MinecraftForge.EVENT_BUS.unregister(veto);
            }
            s.mine(Blocks.OBSIDIAN,Items.OBSIDIAN);
            s.tick();
            s.check(Blocks.OBSIDIAN,false);
            s.mine(Blocks.OBSIDIAN,Items.AIR);
            h.assertTrue(!hasGraftFlag(s.level,s.floor,GRAFT_ABILITY)
                    && !severBlockTrait(s.level,s.floor,entry.traitBit(),entry.keyId(),s.owner)
                    && s.owner.getInventory().isEmpty() && s.miner.getInventory().isEmpty(),
                    "Spent tool was retained or refunded");
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_LAST_PASS veto=kept last=obsidian next=none refund=none");
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void pickaxeAndShearsUseMatchingToolForLootAndWear(GameTestHelper h) {
        arena(h,s -> {
            String shears = "minecraft:shears";
            s.paste(s.cut(tool(PICK,15)));
            s.paste(s.cut(tool(shears,28)));
            s.tick();
            float leaves = s.check(Blocks.OAK_LEAVES,true);
            float ore = s.check(Blocks.DIAMOND_ORE,true);
            h.assertTrue(leaves==new ItemStack(Items.SHEARS).getDestroySpeed(Blocks.OAK_LEAVES.defaultBlockState())
                    && ore==new ItemStack(Items.DIAMOND_PICKAXE).getDestroySpeed(Blocks.DIAMOND_ORE.defaultBlockState()),
                    "Failed to select a tool by block: leaves=" + leaves + " ore=" + ore);
            s.mine(Blocks.OAK_LEAVES,Items.OAK_LEAVES);
            s.mine(Blocks.DIAMOND_ORE,Items.DIAMOND);
            s.mine(Blocks.OAK_LEAVES,Items.OAK_LEAVES);
            s.wear(s.take(shears),shears,28,30);
            s.wear(s.take(PICK),PICK,15,16);
            h.assertTrue(s.miner.getInventory().isEmpty(),"Duplicate tools after mining");
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_PAIR_PASS leaves={} ore={} shears=28->30 pick=15->16",leaves,ore);
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void boatLoansDragonboneMiningOnlyToPassenger(GameTestHelper h) {
        arena(h,s -> {
            String id = "iceandfire:dragonbone_pickaxe";
            var pick = tool(id,12);
            s.miner.setItemInHand(MAIN_HAND,pick);
            float speed = s.check(Blocks.STONE,true);
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(speed>1 && pick.getDamageValue()==13,"No dragonbone pickaxe control");
            var paper = s.cut(pick);
            var carrot = new ItemStack(Items.CARROT);
            s.miner.setItemInHand(MAIN_HAND,carrot);
            var boat = EntityType.BOAT.create(s.level);
            boat.moveTo(s.floor.getX()+.5,s.floor.getY()+1,s.floor.getZ()+.5);
            h.assertTrue(s.level.addFreshEntity(boat),"No test boat");
            try {
                s.owner.setShiftKeyDown(true);
                s.owner.setItemInHand(MAIN_HAND,paper);
                var action = new PlayerInteractEvent.EntityInteract(s.owner,MAIN_HAND,boat);
                MinecraftForge.EVENT_BUS.post(action);
                h.assertTrue(action.isCanceled() && paper.isEmpty(),"Boat rejected dragonbone tool");
                s.tick();
                s.check(Blocks.STONE,false);
                h.assertTrue(s.miner.startRiding(boat,true),"Cannot board test boat");
                s.miner.setOnGround(true); // Same condition as the control, no airborne speed penalty.
                s.tick();
                h.assertTrue(s.check(Blocks.STONE,true)==speed,"Mounted mining speed changed");
                s.mine(Blocks.STONE,Items.COBBLESTONE);
                s.miner.stopRiding();
                s.stand(s.floor.west(2));
                s.check(Blocks.STONE,false);
                s.mine(Blocks.STONE,Items.AIR);
                s.owner.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(s.owner,MAIN_HAND,boat));
                s.wear(s.owner.getInventory().removeItemNoUpdate(1),id,12,14);
                h.assertTrue(s.miner.getMainHandItem()==carrot && !carrot.hasTag(),"Passenger lost real item");
            } finally {
                s.miner.stopRiding();
                boat.discard();
            }
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_BOAT_PASS dragonbone={} passenger=cobblestone dismounted=none wear=12->14",speed);
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void sculkSweeperVetoStopsTheActualBreak(GameTestHelper h) {
        arena(h,s -> {
            String id = "sculkhorde:sculk_sweeper_sword";
            var sword = tool(id,0);
            s.miner.setItemInHand(MAIN_HAND,sword);
            s.level.setBlockAndUpdate(s.target,Blocks.DIRT.defaultBlockState());
            h.assertTrue(!s.miner.gameMode.destroyBlock(s.target) && s.level.getBlockState(s.target).is(Blocks.DIRT),
                    "Sculk Sweeper control did not veto mining");
            s.drops(Items.AIR);
            var paper = s.cut(sword);
            s.mine(Blocks.DIRT,Items.DIRT);
            var stick = new ItemStack(Items.STICK);
            s.miner.setItemInHand(MAIN_HAND,stick);
            s.paste(paper);
            s.tick();
            s.level.setBlockAndUpdate(s.target,Blocks.DIRT.defaultBlockState());
            h.assertTrue(!s.miner.gameMode.destroyBlock(s.target) && s.level.getBlockState(s.target).is(Blocks.DIRT)
                    && s.miner.getMainHandItem()==stick,"Borrowed veto missing or changed hand");
            s.drops(Items.AIR);
            s.wear(s.take(id),id,0,0);
            s.tick();
            s.mine(Blocks.DIRT,Items.DIRT);
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_VETO_PASS sculk_sweeper=cancel severed=break stand=cancel removed=break");
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void blazeAxeKeepsSmeltModeAndReplacesLootOnlyOnce(GameTestHelper h) {
        arena(h,s -> {
            String id = "avaritia:blaze_axe";
            var coal = item("avaritia:refined_coal");
            var axe = tool(id,0);
            axe.getOrCreateTagElement("mode").putBoolean("smelt",true);
            s.miner.setItemInHand(MAIN_HAND,axe);
            s.mine(Blocks.OAK_LOG,coal);
            var paper = s.cut(axe);
            s.mine(Blocks.OAK_LOG,Items.OAK_LOG);
            s.learn(paper);
            s.mine(Blocks.OAK_LOG,coal);
            var tag = s.wear(s.unlearn(id),id,0,0);
            h.assertTrue(tag.getCompound("mode").getBoolean("smelt") && s.miner.getInventory().isEmpty(),
                    "Lost smelt mode or gave away the virtual axe");
            s.mine(Blocks.OAK_LOG,Items.OAK_LOG);
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_SMELT_PASS blaze_axe=refined_coal severed=oak_log learned=refined_coal removed=oak_log");
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void ferrisciteKeepsMiningStreakAndDynamicSpeedAcrossCarriers(GameTestHelper h) {
        arena(h,s -> {
            String id = "sculkhorde:ferriscite_pickaxe";
            var control = tool(id,0);
            s.miner.setItemInHand(MAIN_HAND,control);
            s.miner.getInventory().tick();
            float start = s.check(Blocks.STONE,true);
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            float first = s.check(Blocks.STONE,true);
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            float second = s.check(Blocks.STONE,true);
            var state = control.getOrCreateTag().copy();
            h.assertTrue(second>first && first>start && state.getInt("blocks_broken")==2 && control.getDamageValue()==3,
                    "Unexpected Ferriscite controls " + state);
            s.miner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            s.paste(s.cut(tool(id,0)));
            s.tick(); // This mod initializes its two counters in inventoryTick.
            h.assertTrue(s.check(Blocks.STONE,true)==start,"Wrong initial Ferriscite speed");
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(s.check(Blocks.STONE,true)==first,"First mining streak did not affect speed");
            var paper = s.take(id);
            s.wear(paper,id,0,2);
            s.learn(paper);
            h.assertTrue(s.check(Blocks.STONE,true)==first,"Transfer reset the streak");
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(s.check(Blocks.STONE,true)==second,"Learned tool ignored dynamic speed");
            var back = s.wear(s.unlearn(id),id,0,3);
            h.assertTrue(back.getInt("blocks_broken")==2 && !back.getString("last_block_broken").isEmpty()
                    && back.getString("last_block_broken").equals(state.getString("last_block_broken")),
                    "Lost Ferriscite block history " + back);
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_STREAK_PASS ferriscite={} -> {} -> {} wear=0->2->3 blocks=2",start,first,second);
        });
    }

    @GameTest(template="arena",batch="knife_borrowed_tools",timeoutTicks=100)
    public static void consciousPickaxeReadsRealToolWearThroughBorrowedHand(GameTestHelper h) {
        arena(h,s -> {
            String id = "phayriosisreborn:conscious_pickaxe";
            var fracture = ForgeRegistries.MOB_EFFECTS.getValue(ResourceLocation.tryParse("phayriosisreborn:fractured"));
            var control = tool(id,0);
            s.miner.setItemInHand(MAIN_HAND,control);
            h.assertTrue(fracture!=null && s.miner.addEffect(new MobEffectInstance(fracture,100)),"No fracture control");
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(!s.miner.hasEffect(fracture) && control.getDamageValue()==1,"No original cure");
            var stick = new ItemStack(Items.STICK);
            s.miner.setItemInHand(MAIN_HAND,stick);
            s.paste(s.cut(control));
            s.tick();
            h.assertTrue(s.miner.addEffect(new MobEffectInstance(fracture,100)),"No fracture for borrowed control");
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(!s.miner.hasEffect(fracture),"Callback did not see the virtual pickaxe in the main hand");
            s.wear(s.take(id),id,0,2);
            int damage = control.getMaxDamage()/2;
            s.paste(s.cut(tool(id,damage)));
            s.tick();
            h.assertTrue(s.miner.addEffect(new MobEffectInstance(fracture,100)),"No fracture for worn control");
            s.mine(Blocks.STONE,Items.COBBLESTONE);
            h.assertTrue(s.miner.hasEffect(fracture) && s.miner.getMainHandItem()==stick && !stick.hasTag(),
                    "Worn source cured the effect or changed the real hand");
            s.wear(s.take(id),id,damage,damage+1);
            s.miner.removeEffect(fracture);
            AboveTheMemeMod.LOGGER.info("BORROW_TOOL_CURE_PASS conscious_pickaxe=fresh_cure worn_no_cure real=stick");
        });
    }
}
