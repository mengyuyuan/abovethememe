package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.DynamicModBehaviorSniffer;
import com.abovethememe.core.conceptknife.ItemMechanicInspector;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.core.conceptknife.PlayerUniversalTraitHandler;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Exercise the real Ice and Fire item classes without linking a test to their runtime implementation. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeItemPowerGameTest {
    private static final String STAFF = "iceandfire:lich_staff";
    private static final String BUNDLE = "iceandfire:stymphalian_feather_bundle";
    private static final String SKULL = "EntityDreadLichSkull";
    private static final String FEATHER = "EntityStymphalianFeather";

    private static ItemStack source(String id) {
        ItemStack stack = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id)));
        if (stack.isDamageableItem()) stack.setDamageValue(12);
        stack.getOrCreateTag().putInt("energy", 247);
        return stack;
    }

    private static ItemStack cut(GameTestHelper h, String id) {
        ItemStack raw = source(id);
        ItemStack paper = ItemMechanicInspector.severItemTrait(raw, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0, "item_power:" + id);
        h.assertTrue(!paper.isEmpty() && ItemMechanicInspector.isSpecialSevered(raw)
                && ItemMechanicInspector.severItemTrait(raw, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0, "item_power:" + id).isEmpty(), "Power must detach from " + id + " only once");
        return paper;
    }

    private static ServerPlayer actor(GameTestHelper h, BlockPos pos) {
        var player = FakePlayerFactory.get(h.getLevel(), new GameProfile(UUID.randomUUID(), "ItemPowerQA"));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5, 0, 0);
        player.getInventory().clearContent();
        player.getInventory().setItem(6, new ItemStack(Items.DIAMOND, 7));
        player.getAbilities().instabuild = false;
        player.getAbilities().mayBuild = true;
        player.setShiftKeyDown(true);
        return player;
    }

    private static List<Projectile> shots(GameTestHelper h, BlockPos pos, String type) {
        return h.getLevel().getEntitiesOfClass(Projectile.class, new AABB(pos).inflate(6),
                p -> p.getClass().getSimpleName().equals(type));
    }

    private static void verifyState(GameTestHelper h, CompoundTag paper) {
        CompoundTag nbt = paper.getCompound(TAG_SOURCE_ITEM_NBT);
        h.assertTrue(nbt.getInt("Damage") == 13 && nbt.getInt("energy") == 247,
                "Expected the original staff to lose one durability and retain custom state, got " + nbt);
    }

    @GameTest(template = "arena", batch = "knife_item_power_block", timeoutTicks = 80)
    public static void realLichStaffFromBlock(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> realLichStaffFromBlockReady(h));
    }

    private static void realLichStaffFromBlockReady(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos pos = h.absolutePos(new BlockPos(5, 2, 5));
        var player = actor(h, pos);
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        try {
            ItemStack paper = cut(h, STAFF);
            player.setItemInHand(MAIN_HAND, paper);
            h.assertTrue(paper.getItem().useOn(new UseOnContext(player, MAIN_HAND, hit)).consumesAction()
                    && paper.isEmpty(), "Block refused the staff's own paper");
            player.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(player, MAIN_HAND, pos, hit));
            var fired = shots(h, pos, SKULL);
            h.assertTrue(fired.size() == 1 && fired.get(0).getOwner() instanceof ArmorStand stand
                    && player.getUUID().equals(stand.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)),
                    "Expected exactly one real lich skull attributed to the block emitter");
            fired.forEach(Projectile::discard);
            var entry = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY)
                    .findFirst().orElseThrow();
            h.assertTrue(severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), player)
                    && !severBlockTrait(level, pos, entry.traitBit(), entry.keyId(), player), "Duplicate recovery");
            var recovered = player.getInventory().getItem(0);
            h.assertTrue(recovered.getItem() instanceof JsonTraitPaperItem
                    && player.getInventory().getItem(6).getCount() == 7, "Wrong paper or player inventory changed");
            verifyState(h, recovered.getOrCreateTag());
            var equipment = new ItemStack(Items.STICK);
            h.assertTrue(recovered.getOrCreateTag().getLong("power_ready") == level.getGameTime() + 4
                    && ConceptItemGrafting.graftTraitOntoItem(equipment, recovered), "Lost original four-tick cooldown");
            player.setItemInHand(MAIN_HAND, equipment);
            equipment.use(level, player, MAIN_HAND);
            h.assertTrue(shots(h, pos, SKULL).isEmpty(), "Moving a hot staff power reset its cooldown");
        } finally {
            player.getInventory().clearContent();
            clearBlockMask(level, pos);
            level.removeBlock(pos, false);
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_item_power_gear", timeoutTicks = 80)
    public static void equippedStaffNeedsTheAttachedPower(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> equippedStaffNeedsTheAttachedPowerReady(h));
    }

    private static void equippedStaffNeedsTheAttachedPowerReady(GameTestHelper h) {
        var level = h.getLevel();
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, 4, 2, 5);
        var target = h.spawnWithNoFreeWill(EntityType.HUSK, 9, 2, 5);
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, cut(h, STAFF)), "Cannot graft staff to stick");
        pig.setItemSlot(EquipmentSlot.MAINHAND, stick);
        String spec = NativeMobMechanicEngine.collectAllAvailableActiveSkills(pig).stream()
                .filter(s -> s.startsWith("item_power_cast|" + STAFF + ";MAINHAND|")).findFirst().orElseThrow();
        h.assertTrue(!pig.getPersistentData().contains(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS)
                && NativeMobMechanicEngine.castSkillFromHost(level, pig, target, spec), "Equipped callback failed");
        var fired = shots(h, pig.blockPosition(), SKULL);
        h.assertTrue(fired.size() == 1 && fired.get(0).getOwner() == pig
                && !pig.getPersistentData().contains(DynamicModBehaviorSniffer.TAG_OBS_PROJ)
                && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress(), "Wrong source or learned borrowed attack");
        fired.forEach(Projectile::discard);
        verifyState(h, ConceptItemGrafting.getGraftedTraitsTag(stick).getCompound(0).getCompound("paperTag"));
        pig.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        var empty = h.spawnWithNoFreeWill(EntityType.PIG, 4, 2, 4);
        h.assertTrue(!NativeMobMechanicEngine.collectAllAvailableActiveSkills(pig).contains(spec)
                && !NativeMobMechanicEngine.castSkillFromHost(level, empty, target, spec)
                && !NativeMobMechanicEngine.castSkillFromHost(level, empty, target, "item_power_cast|" + STAFF + "|Staff"),
                "A registry id or stale equipment skill granted free access");
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_item_power_cart", timeoutTicks = 80)
    public static void oneBundleOneVolleyFromCartAndStick(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> oneBundleOneVolleyFromCartAndStickReady(h));
    }

    private static void oneBundleOneVolleyFromCartAndStickReady(GameTestHelper h) {
        var level = h.getLevel();
        var cart = h.spawn(EntityType.MINECART, 5, 2, 5);
        var pos = cart.blockPosition();
        var player = actor(h, pos);
        try {
            ItemStack paper = cut(h, BUNDLE);
            player.setItemInHand(MAIN_HAND, paper);
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteractSpecific(player, MAIN_HAND, cart, Vec3.ZERO));
            h.assertTrue(paper.isEmpty(), "Minecart refused the feather bundle");
            player.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteractSpecific(player, MAIN_HAND, cart, Vec3.ZERO));
            var volley = shots(h, pos, FEATHER);
            h.assertTrue(volley.size() == 8 && volley.stream().allMatch(p -> p.getOwner() instanceof ArmorStand)
                    && !cart.getPersistentData().contains("abovethememe:mounted_abilities"),
                    "A spent bundle must fire its original eight feathers and leave nothing recoverable");
            volley.forEach(Projectile::discard);

            var stick = new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, cut(h, BUNDLE)), "Cannot graft bundle");
            player.setShiftKeyDown(false);
            player.setItemInHand(MAIN_HAND, stick);
            stick.use(level, player, MAIN_HAND);
            var second = shots(h, pos, FEATHER);
            h.assertTrue(second.size() == 8 && second.stream().allMatch(p -> p.getOwner() == player)
                    && player.getMainHandItem() == stick && !stick.isEmpty()
                    && ConceptItemGrafting.getGraftedTraitsTag(stick).isEmpty()
                    && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress(), "Spent bundle or temporary hand leaked");
            second.forEach(Projectile::discard);
            stick.use(level, player, MAIN_HAND);
            h.assertTrue(shots(h, pos, FEATHER).isEmpty() && player.getInventory().getItem(6).getCount() == 7,
                    "One-use source was replayable or touched unrelated inventory");
        } finally {
            player.getInventory().clearContent();
            cart.discard();
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_item_power_legacy", timeoutTicks = 80)
    public static void activeSkillPaperCarriesItsStateIntoThePlayer(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> activeSkillPaperCarriesItsStateIntoThePlayerReady(h));
    }

    private static void activeSkillPaperCarriesItsStateIntoThePlayerReady(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(5, 2, 5));
        var player = actor(h, pos);
        var spec = "item_power_cast|" + STAFF + "|Lich";
        var paper = JsonTraitPaperItem.createNativeSkillPaper(spec, "Lich");
        paper.getOrCreateTag().put(TAG_SOURCE_ITEM_NBT, source(STAFF).getOrCreateTag().copy());
        var hand = new ItemStack(Items.BOOK);
        player.setItemInHand(MAIN_HAND, hand);
        try {
            h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, paper) != null
                    && NativeMobMechanicEngine.castSkillSpec(level, player, spec), "Native item ability paper is inert");
            h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, paper) == null,
                    "Unexpected overwrite of already used power");
            var entry = player.getPersistentData().getList(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS,
                    net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0);
            var volley = shots(h, pos, SKULL);
            h.assertTrue(volley.size() == 1 && volley.get(0).getOwner() == player
                    && player.getMainHandItem() == hand && entry.getCompound("itemNbt").getInt("Damage") == 13
                    && entry.getLong("power_ready") == level.getGameTime() + 4,
                    "Native skill volley=" + volley.size() + " hand=" + (player.getMainHandItem() == hand)
                            + " damage=" + entry.getCompound("itemNbt").getInt("Damage")
                            + " cooldown=" + (entry.getLong("power_ready") - level.getGameTime()));
            volley.forEach(Projectile::discard);
        } finally {
            player.getInventory().clearContent();
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "knife_item_power_bound", timeoutTicks = 80)
    public static void rejectedContainerKeepsOriginalAbility(GameTestHelper h) {
        var stack = source(STAFF);
        var storage = new CompoundTag();
        storage.put("payload", new ItemStack(Items.DIAMOND).serializeNBT());
        stack.getOrCreateTag().put("custom", storage);
        h.assertTrue(ItemMechanicInspector.severItemTrait(stack,
                OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "item_power:" + STAFF).isEmpty()
                && !ItemMechanicInspector.isSpecialSevered(stack), "Nested inventory must be rejected before severing");
        h.succeed();
    }
}
