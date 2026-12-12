package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.BorrowedUseAccess;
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
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_SOURCE_ITEM_NBT;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Compare the actual Cataclysm callback, not a hardcoded emission count, energy cost or damage. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class KnifeHeldPowerGameTest {
    private static final String ID = "cataclysm:laser_gatling";
    private static final ResourceLocation BEAM = ResourceLocation.tryParse("cataclysm:laser_beam");

    private static ItemStack original() {
        var item = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(ID)));
        item.setDamageValue(7);
        return item;
    }

    private static ItemStack cut(GameTestHelper h) {
        var item = original();
        var sheet = ItemMechanicInspector.severItemTrait(item, OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL, 0, "item_power:" + ID);
        h.assertTrue(!sheet.isEmpty() && ItemMechanicInspector.isSpecialSevered(item), "Cannot detach Cataclysm use");
        return sheet;
    }

    private static ServerPlayer actor(GameTestHelper h, int x) {
        ServerLevel level = h.getLevel();
        var player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "HeldPowerQA"));
        var pos = h.absolutePos(new BlockPos(x, 3, 5));
        player.moveTo(pos.getX() + .5, pos.getY(), pos.getZ() - 1.5, 0, -30);
        player.getInventory().clearContent();
        player.getAbilities().instabuild = false;
        player.getAbilities().mayBuild = true;
        return player;
    }

    private record Shot(long tick, float damage) {}

    private static final class Trace {
        final ServerLevel level;
        final long start;
        final List<ServerPlayer> vanilla;
        final Map<UUID, List<Shot>> samples = new HashMap<>();
        final List<Projectile> shots = new ArrayList<>();
        long last;
        Trace(ServerLevel level, ServerPlayer... vanilla) {
            this.level = level;
            this.start = last = level.getGameTime();
            this.vanilla = List.of(vanilla);
        }
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void emitted(EntityJoinLevelEvent event) throws ReflectiveOperationException {
            if (event.getLevel() != level || !(event.getEntity() instanceof Projectile beam)
                    || !BEAM.equals(ForgeRegistries.ENTITY_TYPES.getKey(beam.getType())) || beam.getOwner() == null) return;
            var owner = beam.getOwner();
            String key = NativeMobMechanicEngine.TAG_ALLIED_OWNER;
            UUID id = owner instanceof ArmorStand && owner.getPersistentData().hasUUID(key)
                    ? owner.getPersistentData().getUUID(key) : owner.getUUID();
            float damage = ((Number) beam.getClass().getMethod("getDamage").invoke(beam)).floatValue();
            samples.computeIfAbsent(id, ignored -> new ArrayList<>()).add(new Shot(level.getGameTime() - start, damage));
            shots.add(beam);
        }
        @SubscribeEvent(priority = EventPriority.LOWEST)
        public void driveReference(TickEvent.LevelTickEvent event) {
            if (event.level != level || event.phase != TickEvent.Phase.END || level.getGameTime() <= last) return;
            last = level.getGameTime();
            if (last - start > 75) { close(); return; }
            // These test actors are not registered in the world. Advance just their normal living item use.
            for (var ref : vanilla) if (ref.isUsingItem()) ((BorrowedUseAccess) ref).abovethememe$advanceChannel();
            shots.forEach(Projectile::discard);
            shots.clear();
        }
        List<Shot> of(UUID key) { return samples.getOrDefault(key, List.of()); }
        void close() { MinecraftForge.EVENT_BUS.unregister(this); }
    }

    private static CompoundTag state(ItemStack host) {
        return ConceptItemGrafting.getGraftedTraitsTag(host).getCompound(0).getCompound("paperTag").getCompound(TAG_SOURCE_ITEM_NBT);
    }

    private static String spec(net.minecraft.world.entity.LivingEntity user) {
        return NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(s -> s.startsWith("item_power_cast|" + ID)).findFirst().orElseThrow();
    }

    @GameTest(template = "arena", batch = "knife_held_power_player", timeoutTicks = 100)
    public static void originalAndGraftedUsesHaveTheSameTimeline(GameTestHelper h) {
        var level = h.getLevel();
        var source = actor(h, 3);
        var direct = actor(h, 5);
        var player = actor(h, 7);
        var equipped = actor(h, 9);
        var sourceItem = original();
        var stick = new ItemStack(Items.STICK);
        var second = new ItemStack(Items.PAPER);
        var book = new ItemStack(Items.BOOK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, cut(h))
                && ConceptItemGrafting.graftTraitOntoItem(second, cut(h))
                && JsonTraitPaperItem.applyPaperPermanentlyToEntity(level, player, cut(h)) != null, "Transfer failed");
        source.setItemInHand(MAIN_HAND, sourceItem);
        direct.setItemInHand(MAIN_HAND, stick);
        equipped.setItemInHand(MAIN_HAND, second);
        player.setItemInHand(MAIN_HAND, book);
        var personal = spec(player);
        var hand = spec(equipped);
        var trace = new Trace(level, source, direct);
        MinecraftForge.EVENT_BUS.register(trace);
        sourceItem.use(level, source, MAIN_HAND);
        stick.use(level, direct, MAIN_HAND);
        h.assertTrue(source.getUseItem() == sourceItem && direct.getUseItem() == stick, "Held right click did not begin");
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, personal)
                && NativeMobMechanicEngine.castSkillSpec(level, equipped, hand), "G did not start the real callback");
        second.use(level, equipped, MAIN_HAND);
        h.assertTrue(!equipped.isUsingItem() && equipped.getMainHandItem() == second && player.getMainHandItem() == book,
                "Second input took over the real hand");
        h.runAfterDelay(10, () -> {
            source.releaseUsingItem();
            direct.releaseUsingItem();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, player, personal)
                    && NativeMobMechanicEngine.castSkillSpec(level, equipped, hand), "G did not release during cooldown");
        });
        h.runAfterDelay(16, () -> {
            trace.close();
            var expected = trace.of(source.getUUID());
            h.assertTrue(expected.size() > 1 && expected.get(0).damage > 0, "Original sustained callback did not fire");
            for (var owner : List.of(direct, player, equipped)) {
                var actual = trace.of(owner.getUUID());
                h.assertTrue(actual.equals(expected), "Expected " + expected + " but got " + actual);
                h.assertTrue(!owner.isUsingItem() && !owner.getPersistentData().contains(DynamicModBehaviorSniffer.TAG_OBS_PROJ),
                        "Lingering use state or newly relearned shot");
            }
            CompoundTag saved = player.getPersistentData().getList(PlayerUniversalTraitHandler.TAG_PLAYER_ITEM_POWERS,
                    Tag.TAG_COMPOUND).getCompound(0).getCompound("itemNbt");
            for (var tag : List.of(saved, state(stick), state(second))) {
                h.assertTrue(tag.getInt("Damage") == sourceItem.getDamageValue() && !tag.getBoolean("Charged"),
                        "Real release state mismatch " + tag + " vs " + sourceItem.getTag());
            }
            h.assertTrue(player.getMainHandItem() == book && equipped.getMainHandItem() == second
                    && !DynamicModBehaviorSniffer.isConceptKnifeCastInProgress(), "Hand or recording guard leaked");
            h.succeed();
        });
    }

    private static List<Projectile> arrows(ServerPlayer owner) {
        return owner.level().getEntitiesOfClass(Projectile.class, owner.getBoundingBox().inflate(4),
                shot -> shot.getOwner() == owner && shot.getClass().getSimpleName().equals("EntityDragonArrow"));
    }

    @GameTest(template = "arena", batch = "knife_held_power_release", timeoutTicks = 80)
    public static void originalDragonBowOnlySpendsAmmoOnRelease(GameTestHelper h) {
        var level = h.getLevel();
        var source = actor(h, 4);
        var user = actor(h, 8);
        String bowId = "iceandfire:dragonbone_bow";
        var bow = new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(bowId)));
        var ammo = ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse("iceandfire:dragonbone_arrow"));
        var sheet = ItemMechanicInspector.severItemTrait(bow.copy(), OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,
                0, "item_power:" + bowId);
        var stick = new ItemStack(Items.STICK);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick, sheet), "Dragon bow transfer failed");
        source.setItemInHand(MAIN_HAND, bow);
        user.setItemInHand(MAIN_HAND, stick);
        source.getInventory().setItem(6, new ItemStack(ammo, 3));
        user.getInventory().setItem(6, new ItemStack(ammo, 3));
        var skill = NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(s -> s.startsWith("item_power_cast|" + bowId + ";MAINHAND|")).findFirst().orElseThrow();
        var trace = new Trace(level, source);
        MinecraftForge.EVENT_BUS.register(trace);
        bow.use(level, source, MAIN_HAND);
        h.assertTrue(source.isUsingItem() && NativeMobMechanicEngine.castSkillSpec(level, user, skill),
                "Dragon bow charge failed");
        h.runAfterDelay(12, () -> {
            trace.close();
            h.assertTrue(arrows(source).isEmpty() && arrows(user).isEmpty()
                    && user.getInventory().getItem(6).getCount() == 3, "Premature emission or charge cost");
            source.releaseUsingItem();
            h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level, user, skill), "Second G failed to release");
            var original = arrows(source);
            var grafted = arrows(user);
            h.assertTrue(original.size() == 1 && grafted.size() == 1, "Expected a single native dragon arrow per user");
            h.assertTrue(Math.abs(original.get(0).getDeltaMovement().length() - grafted.get(0).getDeltaMovement().length()) < .12
                    && source.getInventory().getItem(6).getCount() == user.getInventory().getItem(6).getCount()
                    && user.getInventory().getItem(6).getCount() == 2 && user.getMainHandItem() == stick
                    && state(stick).getInt("Damage") == bow.getDamageValue(), "Different charge, ammunition or durability");
            original.forEach(Projectile::discard);
            grafted.forEach(Projectile::discard);
        });
        h.runAfterDelay(16, () -> {
            h.assertTrue(arrows(user).isEmpty() && user.getInventory().getItem(6).getCount() == 2,
                    "A second projectile escaped after release");
            h.succeed();
        });
    }

    @GameTest(template = "arena", batch = "knife_held_power_carriers", timeoutTicks = 100)
    public static void movingCarrierAndEquipmentInterruptButBlockFinishes(GameTestHelper h) {
        var level = h.getLevel();
        var source = actor(h, 3);
        var mason = actor(h, 6);
        var rider = actor(h, 9);
        var pos = h.absolutePos(new BlockPos(6, 3, 5));
        var hit = new BlockHitResult(Vec3.atCenterOf(pos).add(0, .5, 0), Direction.UP, pos, false);
        var cart = h.spawn(EntityType.MINECART, 9, 3, 5);
        cart.setNoGravity(true);
        var pig = h.spawnWithNoFreeWill(EntityType.PIG, 5, 3, 8);
        var helmet = new ItemStack(Items.LEATHER_HELMET);
        h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(helmet, cut(h)), "Cannot graft the helmet");
        pig.setItemSlot(EquipmentSlot.HEAD, helmet);
        level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
        mason.setShiftKeyDown(true);
        rider.setShiftKeyDown(true);
        var blockPaper = cut(h);
        mason.setItemInHand(MAIN_HAND, blockPaper);
        blockPaper.getItem().useOn(new UseOnContext(mason, MAIN_HAND, hit));
        var cartPaper = cut(h);
        rider.setItemInHand(MAIN_HAND, cartPaper);
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteractSpecific(rider, MAIN_HAND, cart, Vec3.ZERO));
        h.assertTrue(blockPaper.isEmpty() && cartPaper.isEmpty(), "Block or mobile host refused the paper");
        mason.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        rider.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        var ref = original();
        source.setItemInHand(MAIN_HAND, ref);
        var trace = new Trace(level, source);
        MinecraftForge.EVENT_BUS.register(trace);
        ref.use(level, source, MAIN_HAND);
        h.assertTrue(NativeMobMechanicEngine.castSkillFromHost(level, pig, null, spec(pig)), "Pig cannot use its helmet");
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(mason, MAIN_HAND, pos, hit));
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteractSpecific(rider, MAIN_HAND, cart, Vec3.ZERO));
        List<Shot> beforeRemoval = new ArrayList<>();
        h.runAfterDelay(5, () -> cart.setPos(cart.position().add(.5, 0, 0)));
        h.runAfterDelay(10, () -> {
            beforeRemoval.addAll(trace.of(source.getUUID()));
            pig.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            cart.discard();
        });
        h.runAfterDelay(41, source::releaseUsingItem);
        h.runAfterDelay(48, () -> {
            trace.close();
            try {
                var expected = trace.of(source.getUUID());
                h.assertTrue(beforeRemoval.size() > 1 && expected.size() > beforeRemoval.size(), "Missing original sample");
                h.assertTrue(trace.of(pig.getUUID()).equals(beforeRemoval), "Emissions after unequip " + trace.of(pig.getUUID()));
                h.assertTrue(trace.of(rider.getUUID()).equals(beforeRemoval), "Wrong cart emissions " + trace.of(rider.getUUID()));
                h.assertTrue(trace.of(mason.getUUID()).equals(expected), "Block timeline " + trace.of(mason.getUUID()) + " vs " + expected);
                var row = collectBlockEntries(level, pos).stream().filter(e -> e.traitBit() == BLOCK_RECOVER_ABILITY)
                        .findFirst().orElseThrow();
                h.assertTrue(severBlockTrait(level, pos, row.traitBit(), row.keyId(), mason), "Cannot recover used power");
                var saved = mason.getMainHandItem().getOrCreateTag().getCompound(TAG_SOURCE_ITEM_NBT);
                h.assertTrue(saved.getInt("Damage") == ref.getDamageValue() && !saved.getBoolean("Charged"),
                        "Block did not retain real durability/release " + saved);
            } finally {
                clearBlockMask(level, pos);
                level.removeBlock(pos, false);
            }
            h.succeed();
        });
    }
}
