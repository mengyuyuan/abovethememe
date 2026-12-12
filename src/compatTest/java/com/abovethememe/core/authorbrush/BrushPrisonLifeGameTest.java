package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.RelativeMovement;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.event.entity.EntityTravelToDimensionEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.EnumSet;
import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushPrisonLifeGameTest {
    @GameTest(template = "arena", batch = "brush_prison_persistence", timeoutTicks = 80)
    public static void prisonPersistsAcrossUnloadAndRelog(GameTestHelper h) {
        var level = h.getLevel();
        var server = level.getServer();
        var prisoner = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "BrushPrisonQA"));
        var center = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3)));
        var mob = h.spawnWithNoFreeWill(EntityType.COW, 6, 2, 6);
        try {
            prisoner.moveTo(center.x, center.y, center.z, 0, 0);
            h.assertTrue(VoidPrisonManager.imprison(level, null, prisoner, 21), "Player prison must be created");
            var travel = new EntityTravelToDimensionEvent(prisoner, Level.NETHER);
            MinecraftForge.EVENT_BUS.post(travel);
            h.assertTrue(travel.isCanceled(), "Forge dimension travel must be blocked before transfer");
            h.assertTrue(!prisoner.teleportTo(level, 0, 0, 0,
                    EnumSet.of(RelativeMovement.X, RelativeMovement.Y, RelativeMovement.Z), 0, 0),
                    "Relative packet flags do not turn an absolute destination into a displacement");
            VoidPrisonManager.onPlayerLoggedOut(new PlayerEvent.PlayerLoggedOutEvent(prisoner));
            var disk = new VoidPrisonManager.PrisonSavedData().save(new CompoundTag());
            VoidPrisonManager.clearRuntime();
            VoidPrisonManager.PrisonSavedData.load(disk);
            prisoner.setPos(center.x + 70, center.y + 14, center.z);
            VoidPrisonManager.onPlayerLoggedIn(new PlayerEvent.PlayerLoggedInEvent(prisoner));
            h.assertTrue(VoidPrisonManager.isEntityInsidePrison(prisoner.getUUID(), prisoner),
                    "Relog after a save/load must recall the same prisoner");
            VoidPrisonManager.imprison(level, null, mob, 22);
            mob.remove(Entity.RemovalReason.UNLOADED_TO_CHUNK);
            VoidPrisonManager.tickPrisons(server);
            h.assertTrue(VoidPrisonManager.isImprisoned(mob.getUUID()), "Unloading a chunk is not a permanent death");
        } finally {
            VoidPrisonManager.release(server, prisoner.getUUID());
            VoidPrisonManager.release(server, mob.getUUID());
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "brush_life_batches", timeoutTicks = 80)
    public static void oneLifeCastHandlesMultipleBatchesWithoutEquipmentDuplication(GameTestHelper h) {
        var level = h.getLevel();
        var pos = h.absolutePos(new BlockPos(3, 2, 3));
        var center = Vec3.atBottomCenterOf(pos);
        var box = new AABB(pos).inflate(4);
        CalligraphyDeathLedger.clearRuntime();
        try {
            for (int i = 0; i < 33; ++i) {
                var cow = EntityType.COW.create(level);
                cow.moveTo(center.x, center.y, center.z, 0, 0);
                cow.setCustomName(Component.literal("BatchLife"));
                cow.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.DIAMOND));
                CalligraphyDeathLedger.recordDeath(level, cow, System.currentTimeMillis());
                cow.discard();
            }
            h.assertTrue(AuthorElementalSpellManager.beginElementalEffect(level, null, null,
                    AuthorCalligraphySpell.LIFE, UUID.randomUUID(), null, center, pos, 818L, null), "Life cast failed");
            for (int tick = 1; tick <= 100; tick++) {
                AuthorElementalSpellManager.tickServer(level.getServer());
                if (tick == 16 || tick == 36) {
                    var batch = level.getEntitiesOfClass(LivingEntity.class, box, e -> "BatchLife".equals(e.getName().getString()));
                    h.assertTrue(batch.size() == (tick == 16 ? 32 : 33), "Reconstruction must launch 32 per wave");
                    h.assertTrue(batch.stream().allMatch(e -> e.getMainHandItem().isEmpty()),
                            "Reconstruction must not duplicate dropped equipment");
                }
            }
        } finally {
            for (var e : level.getEntitiesOfClass(LivingEntity.class, box, e -> "BatchLife".equals(e.getName().getString()))) e.discard();
            CalligraphyDeathLedger.clearRuntime();
        }
        h.succeed();
    }

    @GameTest(template = "arena", batch = "brush_life_persistence", timeoutTicks = 80)
    public static void lifePreservesCrowdsModEntitiesAndPendingRecords(GameTestHelper h) {
        var level = h.getLevel();
        var center = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(3, 2, 3)));
        var type = ForgeRegistries.ENTITY_TYPES.getValue(ResourceLocation.tryParse("spore:spitter"));
        var modded = (LivingEntity) type.create(level);
        modded.setCustomName(Component.literal("RealSporeLife"));
        modded.moveTo(center.x + 36, center.y, center.z, 0, 0);
        long now = System.currentTimeMillis();
        var retry = EntityType.COW.create(level);
        retry.moveTo(center.x, center.y, center.z, 0, 0);
        CalligraphyDeathLedger.clearRuntime();
        try {
            CalligraphyDeathLedger.recordDeath(level, modded, now);
            modded.discard();
            CalligraphyDeathLedger.recordDeath(level, retry, now);
            for (int i = 0; i < 32; i++) {
                var cow = EntityType.COW.create(level);
                cow.moveTo(center.x, center.y, center.z, 0, 0);
                CalligraphyDeathLedger.recordDeath(level, cow, now);
                CalligraphyDeathLedger.recordDeath(level, cow, now);
                cow.discard();
            }
            var first = CalligraphyDeathLedger.consumeEligibleDeaths(level, center, 36, now, 32);
            var rest = CalligraphyDeathLedger.consumeEligibleDeaths(level, center, 36, now, 32);
            h.assertTrue(first.size() == 32 && rest.size() == 2,
                    "Co-located deaths must be deduplicated by victim, not by species or distance");
            h.assertTrue(CalligraphyDeathLedger.consumeEligibleDeaths(level, center, 36, now, 32).isEmpty(),
                    "An active reconstruction may not be queued twice");
            var snapshot = new CalligraphyDeathLedger.LedgerSavedData().save(new CompoundTag());
            CalligraphyDeathLedger.LedgerSavedData.load(snapshot);
            var all = CalligraphyDeathLedger.consumeEligibleDeaths(level, center, 36, now, 512);
            h.assertTrue(all.size() == 34, "A server restart during animation must preserve all pending deaths");
            var revived = CalligraphyDeathLedger.reconstructEntity(level, all.get(0));
            h.assertTrue(revived != null && revived.isAlive() && revived.getType() == type
                    && "RealSporeLife".equals(revived.getName().getString()),
                    "Real Spore entity must reconstruct at the inclusive 36-block boundary with its own NBT");
            revived.discard();
            h.assertTrue(CalligraphyDeathLedger.reconstructEntity(level, all.get(0)) == null,
                    "A completed reconstruction is single-use");
            h.assertTrue(level.addFreshEntity(retry), "Simulate an independent third-party resurrection");
            h.assertTrue(CalligraphyDeathLedger.reconstructEntity(level, all.get(1)) == null,
                    "A source that is already alive must not be duplicated");
            retry.discard();
            var eligible = CalligraphyDeathLedger.consumeEligibleDeaths(level, center, 36, now, 512);
            h.assertTrue(eligible.size() == 1 && eligible.get(0).recordId().equals(all.get(1).recordId()),
                    "A failed reconstruction must release its claim without losing the death");
        } finally {
            retry.discard();
            CalligraphyDeathLedger.clearRuntime();
        }
        h.succeed();
    }
}
