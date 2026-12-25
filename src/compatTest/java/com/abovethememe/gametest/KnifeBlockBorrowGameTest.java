package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BlockUiGraftManager;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.LivingEnchantments;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.ForgeMod;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Exercise the live Forge callbacks, original equipment and real block loot separately. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeBlockBorrowGameTest {
    private static final String CRYO = "spore:cryogenic_aspect";
    private static final String SPEED = "minecraft:generic.movement_speed";

    private static BlockPos platform(GameTestHelper h) {
        var pos = h.absolutePos(new BlockPos(5,3,5));
        for (var at : List.of(pos,pos.west(2))) {
            h.getLevel().setBlockAndUpdate(at,Blocks.OAK_PLANKS.defaultBlockState());
        }
        return pos;
    }

    private static ServerPlayer player(ServerLevel level, BlockPos pos) {
        var actor = FakePlayerFactory.get(level,new GameProfile(UUID.randomUUID(),"BorrowQA"));
        actor.setGameMode(GameType.SURVIVAL);
        actor.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+2.5,180,0);
        return actor;
    }

    private static void tick(LivingEntity actor) {
        ++actor.tickCount;
        MinecraftForge.EVENT_BUS.post(new LivingEvent.LivingTickEvent(actor));
    }

    private static void stand(LivingEntity actor, BlockPos pos) {
        actor.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,0,0);
        actor.setOnGround(true);
        tick(actor);
    }

    private static BlockHitResult hit(BlockPos pos) {
        return new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
    }

    private static void paste(GameTestHelper h, ServerPlayer p, BlockPos pos, ItemStack paper) {
        String description = String.valueOf(paper.getTag());
        p.setShiftKeyDown(true);
        p.setItemInHand(MAIN_HAND,paper);
        h.assertTrue(paper.getItem().useOn(new UseOnContext(p,MAIN_HAND,hit(pos))).consumesAction()
                && paper.isEmpty(), "Block rejected paper or failed to charge exactly once " + description);
        p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        p.setShiftKeyDown(false);
    }

    private static List<TraitEntry> abilities(ServerLevel level, BlockPos pos) {
        return collectBlockEntries(level,pos).stream().filter(e -> e.traitBit()==BLOCK_RECOVER_ABILITY
                && e.keyId().startsWith("block_ability:") && !e.severed()).toList();
    }

    private static ItemStack take(GameTestHelper h, ServerPlayer p, BlockPos pos, TraitEntry row) {
        h.assertTrue(p.getInventory().isEmpty() && severBlockTrait(h.getLevel(),pos,row.traitBit(),row.keyId(),p)
                && !severBlockTrait(h.getLevel(),pos,row.traitBit(),row.keyId(),p),"Recovery failed or repeated " + row);
        var item = p.getInventory().removeItemNoUpdate(0);
        h.assertTrue(item.getCount()==1 && item.getItem() instanceof JsonTraitPaperItem
                && p.getInventory().isEmpty(),"Recovery must return exactly one paper " + row);
        return ItemStack.of(item.save(new CompoundTag()));
    }

    private static void remove(ServerLevel level, BlockPos pos) {
        BlockUiGraftManager.clearGraft(level,pos);
        clearBlockMask(level,pos);
        level.removeBlock(pos,false);
    }

    private static Mob cow(GameTestHelper h, BlockPos pos) {
        var cow = EntityType.COW.create(h.getLevel());
        cow.setNoAi(true);
        cow.moveTo(pos.getX()+.5,pos.getY()+1,pos.getZ()+2.5);
        h.assertTrue(h.getLevel().addFreshEntity(cow),"No test cow");
        return cow;
    }

    private static int freeze(GameTestHelper h, ServerPlayer p, BlockPos pos) {
        var victim = cow(h,pos);
        h.assertTrue(victim.canFreeze() && victim.getTicksFrozen()==0,"Invalid freeze control");
        p.attack(victim);
        h.assertTrue(victim.getHealth()<victim.getMaxHealth(),"The attack never connected");
        int frozen = victim.getTicksFrozen();
        victim.discard();
        return frozen;
    }

    private static int freeze(GameTestHelper h, Mob mob, BlockPos pos) {
        var victim = cow(h,pos);
        h.assertTrue(mob.doHurtTarget(victim) && mob.getMainHandItem().isEmpty(),"Unarmed mob attack failed");
        int frozen = victim.getTicksFrozen();
        victim.discard();
        return frozen;
    }

    @GameTest(template="arena",batch="knife_block_borrow",timeoutTicks=100)
    public static void originalSporeCallbackFiresOnceWithNativeOverlap(GameTestHelper h) {
        var level = h.getLevel();
        var pos = platform(h);
        var owner = player(level,pos);
        var visitor = player(level,pos);
        Enchantment cryo = ForgeRegistries.ENCHANTMENTS.getValue(ResourceLocation.tryParse(CRYO));
        h.assertTrue(cryo!=null,"Spore's actual enchantment is required");
        var nativeItem = new ItemStack(Items.STICK);
        nativeItem.enchant(cryo,1);
        var original = nativeItem.copy();
        visitor.setItemInHand(MAIN_HAND,nativeItem);
        stand(visitor,pos);
        int control = freeze(h,visitor,pos);
        h.assertTrue(control==300,"Unexpected Spore baseline " + control);
        paste(h,owner,pos,createItemEnchantPaper(CRYO,1,"Spore"));
        var rows = abilities(level,pos);
        h.assertTrue(rows.size()==1,"Missing recoverable Spore enchantment");
        tick(visitor);
        int overlap = freeze(h,visitor,pos);
        h.assertTrue(overlap==control && ItemStack.matches(original,visitor.getMainHandItem()),
                "Native and borrowed enchantment ran twice or changed the item");
        var plain = new ItemStack(Items.STICK);
        var untouched = plain.copy();
        visitor.setItemInHand(MAIN_HAND,plain);
        tick(visitor);
        int borrowed = freeze(h,visitor,pos);
        h.assertTrue(EnchantmentHelper.getEnchantmentLevel(cryo,visitor)==1
                && borrowed==control && ItemStack.matches(plain,untouched),"The platform did not run Spore's actual on-hit behavior");
        stand(visitor,pos.west(2));
        int departed = freeze(h,visitor,pos.west(2));
        h.assertTrue(EnchantmentHelper.getEnchantmentLevel(cryo,visitor)==0
                && departed==0 && ItemStack.matches(plain,untouched),"The effect followed a departing player");
        var mob = h.spawnWithNoFreeWill(EntityType.ZOMBIE,5,4,5);
        mob.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        stand(mob,pos);
        int mounted = freeze(h,mob,pos);
        stand(mob,pos.west(2));
        h.assertTrue(mounted==control && freeze(h,mob,pos.west(2))==0,"Unarmed mobs must borrow only while on the platform");
        stand(visitor,pos);
        var sheet = take(h,owner,pos,rows.get(0));
        tick(visitor);
        int removed = freeze(h,visitor,pos);
        h.assertTrue(CRYO.equals(sheet.getTag().getString(TAG_ITEM_ENCH_ID)) && sheet.getTag().getInt(TAG_ITEM_ENCH_LVL)==1
                && removed==0,"Cutting the enchantment did not remove its callback");
        h.assertTrue(LivingEnchantments.give(mob,sheet,true)!=null && EnchantmentHelper.getEnchantmentLevel(cryo,mob)==1,
                "Cannot learn the recovered Spore enchantment");
        int learned = freeze(h,mob,pos.west(2));
        h.assertTrue(learned==control,"Spore's paper did not transfer the same on-hit behavior to a bare-handed mob");
        mob.discard();
        remove(level,pos);
        AboveTheMemeMod.LOGGER.info("BORROW_CRYO_PASS native={} overlap={} platform={} mob={} learned={} departed={} removed={}",
                control,overlap,borrowed,mounted,learned,departed,removed);
        h.succeed();
    }

    private static void speed(GameTestHelper h, LivingEntity entity, double expected) {
        double actual = entity.getAttributeValue(Attributes.MOVEMENT_SPEED);
        h.assertTrue(Math.abs(actual-expected)<.000001, "Movement modifier " + actual + " expected " + expected);
    }

    @GameTest(template="arena",batch="knife_block_borrow",timeoutTicks=100)
    public static void attributeFollowsPositionAcrossPlayersAndMobs(GameTestHelper h) {
        var level = h.getLevel();
        var pos = platform(h);
        var owner = player(level,pos);
        var visitor = player(level,pos);
        var mob = cow(h,pos);
        var reach = ForgeMod.ENTITY_REACH.get();
        String id = ForgeRegistries.ATTRIBUTES.getKey(reach).toString();
        double baseReach = visitor.getAttributeValue(reach);
        double playerSpeed = visitor.getAttributeValue(Attributes.MOVEMENT_SPEED);
        double mobSpeed = mob.getAttributeValue(Attributes.MOVEMENT_SPEED);
        paste(h,owner,pos,createItemAttrPaper(SPEED,.25,2,"feet","Movement","Boots"));
        var speedRow = abilities(level,pos).get(0);
        paste(h,owner,pos,createModAttributePaper(id,1.375,"Reach","Forge"));
        var rows = abilities(level,pos);
        h.assertTrue(rows.size()==2,"Different attributes collapsed into a single paper");
        var reachRow = rows.stream().filter(r -> !r.keyId().equals(speedRow.keyId())).findFirst().orElseThrow();
        stand(visitor,pos);
        stand(mob,pos);
        for(int i=0;i<8;i++) {
            tick(visitor);
            tick(mob);
        }
        speed(h,visitor,playerSpeed*1.25);
        speed(h,mob,mobSpeed*1.25);
        h.assertTrue(visitor.getAttributeValue(reach)==baseReach+1.375,"Missing or stacked Forge attribute");
        stand(visitor,pos.west(2));
        speed(h,visitor,playerSpeed);
        speed(h,mob,mobSpeed*1.25);
        h.assertTrue(visitor.getAttributeValue(reach)==baseReach,"Forge modifier persisted outside the platform");
        stand(visitor,pos);
        var paper = take(h,owner,pos,speedRow);
        var tag = paper.getTag();
        h.assertTrue(KIND_ITEM_ATTR.equals(tag.getString(TAG_PAPER_KIND)) && SPEED.equals(tag.getString(TAG_KEY_ID))
                && tag.getInt(TAG_ITEM_OP)==2 && tag.getDouble(TAG_MOD_VALUE)==.25
                && "feet".equals(tag.getString(TAG_ITEM_SLOT)),"Operation, amount or slot lost " + tag);
        tick(visitor);
        tick(mob);
        speed(h,visitor,playerSpeed);
        speed(h,mob,mobSpeed);
        h.assertTrue(visitor.getAttributeValue(reach)==baseReach+1.375,"Cutting speed also detached reach");
        paste(h,owner,pos.west(2),paper);
        stand(mob,pos.west(2));
        speed(h,mob,mobSpeed*1.25);
        var mod = take(h,owner,pos,reachRow);
        h.assertTrue(KIND_MOD_ATTR.equals(mod.getTag().getString(TAG_PAPER_KIND))
                && id.equals(mod.getTag().getString(TAG_KEY_ID)) && mod.getTag().getDouble(TAG_MOD_VALUE)==1.375,
                "Forge attribute lost its registry ID or amount");
        tick(visitor);
        h.assertTrue(visitor.getAttributeValue(reach)==baseReach,"Last attribute stuck on the original player");
        remove(level,pos);
        remove(level,pos.west(2));
        tick(mob);
        speed(h,mob,mobSpeed);
        mob.discard();
        h.succeed();
    }

    private static List<ItemStack> collect(ServerLevel level, BlockPos pos) {
        var entities = level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(.75),e -> !e.isRemoved());
        var items = entities.stream().map(e -> ItemStack.of(e.getItem().save(new CompoundTag()))).toList();
        entities.forEach(ItemEntity::discard);
        return items;
    }

    private static ItemStack take(GameTestHelper h, ItemStack carrier, String kind) {
        var rows=ConceptItemGrafting.getGraftedTraitsTag(carrier);
        for (int i=0;i<rows.size();i++) {
            if (kind.equals(rows.getCompound(i).getString("graftKind"))) {
                var sheet=ConceptItemGrafting.ungraftAt(carrier,i,"planks");
                h.assertTrue(sheet.getItem() instanceof JsonTraitPaperItem && sheet.getCount()==1
                        && kind.equals(sheet.getOrCreateTag().getString(TAG_PAPER_KIND)),"Failed to cut " + kind);
                return sheet;
            }
        }
        throw new AssertionError("Missing " + kind + " on " + carrier);
    }

    @GameTest(template="arena",batch="knife_block_borrow",timeoutTicks=100)
    public static void enchantedBlockItemPlacementAndHarvestKeepExactlyOneCopy(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            var level = h.getLevel();
            var pos = platform(h);
            var owner = player(level,pos);
            var visitor = player(level,pos);
            level.removeBlock(pos,false);
            level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            var block = new ItemStack(Items.OAK_PLANKS);
            var enchant = createItemEnchantPaper("minecraft:respiration",3,"Helm");
            var attribute = createItemAttrPaper(SPEED,.125,1,"chest","Speed","Chestplate");
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(block,enchant)
                    && ConceptItemGrafting.graftTraitOntoItem(block,attribute),"Cannot prepare the block item");
            var held = ItemStack.of(block.save(new CompoundTag()));
            owner.setItemInHand(MAIN_HAND,held);
            h.assertTrue(owner.gameMode.useItemOn(owner,level,held,MAIN_HAND,hit(pos.below())).consumesAction()
                    && held.isEmpty() && owner.getInventory().isEmpty() && level.getBlockState(pos).is(Blocks.OAK_PLANKS)
                    && abilities(level,pos).size()==2,"Placement lost or refunded a valid trait");
            double speed = visitor.getAttributeValue(Attributes.MOVEMENT_SPEED);
            stand(visitor,pos);
            h.assertTrue(EnchantmentHelper.getEnchantmentLevel(Enchantments.RESPIRATION,visitor)==3,
                    "No respiration after placing a grafted item");
            speed(h,visitor,speed*1.125);
            h.assertTrue(owner.gameMode.destroyBlock(pos) && level.isEmptyBlock(pos),"Could not remove the platform");
            tick(visitor);
            h.assertTrue(EnchantmentHelper.getEnchantmentLevel(Enchantments.RESPIRATION,visitor)==0,
                    "Respiration stuck after mining");
            speed(h,visitor,speed);
            var loot = collect(level,pos);
            var carrier = loot.stream().filter(s -> s.is(Items.OAK_PLANKS)).findFirst().orElseThrow();
            h.assertTrue(loot.size()==1 && carrier.getCount()==1 && !carrier.isEnchanted()
                    && ConceptItemGrafting.getGraftedTraitsTag(carrier).size()==2 && owner.getInventory().isEmpty()
                    && !hasGraftFlag(level,pos,GRAFT_ABILITY),"Double delivery or stale block " + loot);
            var returnedEnchant = take(h,carrier,KIND_ITEM_ENCH);
            var returnedAttr = take(h,carrier,KIND_ITEM_ATTR);
            h.assertTrue("minecraft:respiration".equals(returnedEnchant.getTag().getString(TAG_ITEM_ENCH_ID))
                    && returnedEnchant.getTag().getInt(TAG_ITEM_ENCH_LVL)==3
                    && returnedAttr.getTag().getInt(TAG_ITEM_OP)==1
                    && returnedAttr.getTag().getDouble(TAG_MOD_VALUE)==.125
                    && "chest".equals(returnedAttr.getTag().getString(TAG_ITEM_SLOT)),
                    "Recovered sheets lost the level, operation or original equipment slot");
            paste(h,owner,pos.west(2),returnedEnchant);
            paste(h,owner,pos.west(2),returnedAttr);
            stand(visitor,pos.west(2));
            h.assertTrue(EnchantmentHelper.getEnchantmentLevel(Enchantments.RESPIRATION,visitor)==3,
                    "Returned enchantment could not be reused");
            speed(h,visitor,speed*1.125);
            remove(level,pos.west(2));
            tick(visitor);
            speed(h,visitor,speed);
            h.succeed();
        });
    }

    private static ItemStack mine(GameTestHelper h, ServerPlayer actor, BlockPos ore, ItemStack tool) {
        var level = h.getLevel();
        level.setBlockAndUpdate(ore,Blocks.STONE.defaultBlockState());
        actor.setItemInHand(MAIN_HAND,tool);
        h.assertTrue(actor.gameMode.destroyBlock(ore) && level.isEmptyBlock(ore),"Stone did not break");
        var drops = collect(level,ore);
        h.assertTrue(drops.size()==1 && drops.get(0).getCount()==1,"Wrong stone loot " + drops);
        return drops.get(0);
    }

    @GameTest(template="arena",batch="knife_block_borrow",timeoutTicks=100)
    public static void borrowedSilkTouchChangesActualDropsWithoutWritingToTheTool(GameTestHelper h) {
        CarrierArena.whenTracking(h,() -> {
            var pos = platform(h);
            var level = h.getLevel();
            var owner = player(level,pos);
            var miner = player(level,pos);
            var ore = pos.south(2);
            stand(miner,pos);
            var control = new ItemStack(Items.DIAMOND_PICKAXE);
            control.enchant(Enchantments.SILK_TOUCH,1);
            var expected = mine(h,miner,ore,control);
            h.assertTrue(expected.is(Items.STONE),"Vanilla control cannot mine stone");
            var tool = new ItemStack(Items.DIAMOND_PICKAXE);
            h.assertTrue(mine(h,miner,ore,tool).is(Items.COBBLESTONE),"Vanilla control unexpectedly silk-touched");
            paste(h,owner,pos,createItemEnchantPaper("minecraft:silk_touch",1,"Control"));
            tick(miner);
            var borrowed = mine(h,miner,ore,tool);
            h.assertTrue(borrowed.is(expected.getItem()) && !tool.isEnchanted() && tool.getDamageValue()==2
                    && miner.getMainHandItem()==tool,"Silk touch must affect real drops without replacing or enchanting the tool");
            stand(miner,pos.west(2));
            h.assertTrue(mine(h,miner,ore,tool).is(Items.COBBLESTONE) && tool.getDamageValue()==3,
                    "Borrowed silk touch leaked to another position");
            remove(level,pos);
            AboveTheMemeMod.LOGGER.info("BORROW_SILK_PASS control=stone plain=cobblestone platform=stone off=cobblestone wear=3");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="knife_block_borrow",timeoutTicks=100)
    public static void passiveSheetsDoNotHijackActiveEffectsOrMachineMenus(GameTestHelper h) {
        var level = h.getLevel();
        var pos = platform(h);
        var actor = player(level,pos);
        paste(h,actor,pos,createItemEnchantPaper("minecraft:respiration",2,"Diver"));
        paste(h,actor,pos,createItemAttrPaper("minecraft:generic.armor",3,0,"feet","Armor","Boots"));
        paste(h,actor,pos,createEffectTraitPaper(ResourceLocation.tryParse("minecraft:speed"),1,347,"Dose"));
        var machine = ItemMechanicInspector.severItemTrait(new ItemStack(Items.CRAFTING_TABLE),
                OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"block_ui");
        paste(h,actor,pos,machine);
        h.assertTrue(abilities(level,pos).size()==3 && BlockUiGraftManager.getServerGraft(level,pos)!=null,
                "Mixed host lost a paper");
        var open = new PlayerInteractEvent.RightClickBlock(actor,MAIN_HAND,pos,hit(pos));
        MinecraftForge.EVENT_BUS.post(open);
        h.assertTrue(open.isCanceled() && actor.containerMenu instanceof CraftingMenu,"Passives stole the crafting table click");
        actor.closeContainer();
        actor.setShiftKeyDown(true);
        var use = new PlayerInteractEvent.RightClickBlock(actor,MAIN_HAND,pos,
                new BlockHitResult(Vec3.atCenterOf(pos),Direction.NORTH,pos,false));
        MinecraftForge.EVENT_BUS.post(use);
        actor.setShiftKeyDown(false);
        var dose = actor.getEffect(MobEffects.MOVEMENT_SPEED);
        h.assertTrue(use.isCanceled() && dose!=null && dose.getDuration()==347 && dose.getAmplifier()==1,
                "The manual action selected a passive instead of the 347 tick dose");
        stand(actor,pos);
        h.assertTrue(EnchantmentHelper.getEnchantmentLevel(Enchantments.RESPIRATION,actor)==2
                && actor.getAttributeValue(Attributes.ARMOR)==3,"Passive effects unavailable on mixed platform");
        remove(level,pos);
        tick(actor);
        h.assertTrue(actor.getAttributeValue(Attributes.ARMOR)==0 && actor.hasEffect(MobEffects.MOVEMENT_SPEED),
                "Cleanup leaked armor or purged the independent timed dose");
        h.succeed();
    }

    private static float hit(GameTestHelper h, Mob actor, BlockPos pos) {
        var victim = cow(h,pos);
        float health = victim.getHealth();
        h.assertTrue(actor.doHurtTarget(victim),"Mob attack missed");
        float damage = health-victim.getHealth();
        victim.discard();
        return damage;
    }

    private static float hurt(GameTestHelper h, Mob victim) {
        float before = victim.getHealth();
        h.assertTrue(victim.hurt(victim.damageSources().generic(),5),"Control hit was ignored");
        return before-victim.getHealth();
    }

    @GameTest(template="arena",batch="knife_block_borrow",timeoutTicks=100)
    public static void learnedEnchantmentDamageMatchesActualEquippedControl(GameTestHelper h) {
        var pos = platform(h);
        var mob = h.spawnWithNoFreeWill(EntityType.ZOMBIE,5,4,5);
        var nativeItem = new ItemStack(Items.STICK);
        nativeItem.enchant(Enchantments.SHARPNESS,3);
        mob.setItemInHand(MAIN_HAND,nativeItem);
        float control = hit(h,mob,pos);
        var plain = new ItemStack(Items.STICK);
        mob.setItemInHand(MAIN_HAND,plain);
        float base = hit(h,mob,pos);
        h.assertTrue(control>base && LivingEnchantments.give(mob,
                createItemEnchantPaper("minecraft:sharpness",3,"Mob"),true)!=null
                && EnchantmentHelper.getEnchantmentLevel(Enchantments.SHARPNESS,mob)==3,"Could not learn sharpness III");
        float learned = hit(h,mob,pos);
        h.assertTrue(Math.abs(control-learned)<.0001 && mob.getMainHandItem()==plain && !plain.isEnchanted(),
                "Learned damage diverges from control " + base + "/" + control + "/" + learned);
        var equipped = cow(h,pos);
        var empty = cow(h,pos);
        var borrower = cow(h,pos);
        var boots = new ItemStack(Items.STICK);
        boots.enchant(Enchantments.ALL_DAMAGE_PROTECTION,4);
        equipped.setItemSlot(EquipmentSlot.FEET,boots);
        h.assertTrue(LivingEnchantments.give(borrower,createItemEnchantPaper("minecraft:protection",4,"Cow"),true)!=null
                && EnchantmentHelper.getEnchantmentLevel(Enchantments.ALL_DAMAGE_PROTECTION,borrower)==4,
                "Could not learn protection IV");
        float nativeHurt = hurt(h,equipped);
        float baseHurt = hurt(h,empty);
        float learnedHurt = hurt(h,borrower);
        h.assertTrue(nativeHurt<baseHurt && Math.abs(nativeHurt-learnedHurt)<.0001
                && borrower.getAttributeValue(Attributes.ARMOR)==0 && borrower.getItemBySlot(EquipmentSlot.FEET).isEmpty(),
                "Protection must apply the damage formula without granting armor " + baseHurt + "/" + nativeHurt + "/" + learnedHurt);
        for(var entity : List.of(mob,equipped,empty,borrower)) entity.discard();
        AboveTheMemeMod.LOGGER.info("BORROW_NATIVE_PASS attack={}/{}/{} hurt={}/{}/{}",base,control,learned,
                baseHurt,nativeHurt,learnedHurt);
        h.succeed();
    }
}
