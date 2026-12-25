package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.block.MinedEntityBlock;
import com.abovethememe.block.MinedEntityBlockEntity;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.SyncBlockSeverPacket;
import com.abovethememe.util.LivingEntityJumpAccessor;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.Container;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.piston.PistonHeadBlock;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.TransparentBlock;
import net.minecraft.world.level.block.AbstractFurnaceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.StainedGlassPaneBlock;
import net.minecraft.world.level.block.AnvilBlock;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.BeaconBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BeehiveBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CactusBlock;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.ConduitBlock;
import net.minecraft.world.level.block.CraftingTableBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.DispenserBlock;
import net.minecraft.world.level.block.DropperBlock;
import net.minecraft.world.level.block.EnchantingTableBlock;
import net.minecraft.world.level.block.EndGatewayBlock;
import net.minecraft.world.level.block.EndPortalBlock;
import net.minecraft.world.level.block.EnderChestBlock;
import net.minecraft.world.level.block.GrindstoneBlock;
import net.minecraft.world.level.block.HoneyBlock;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.IceBlock;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.LoomBlock;
import net.minecraft.world.level.block.MagmaBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.NoteBlock;
import net.minecraft.world.level.block.PumpkinBlock;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.ScaffoldingBlock;
import net.minecraft.world.level.block.ShulkerBoxBlock;
import net.minecraft.world.level.block.SlimeBlock;
import net.minecraft.world.level.block.SoulSandBlock;
import net.minecraft.world.level.block.SpongeBlock;
import net.minecraft.world.level.block.StonecutterBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TntBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WebBlock;
import net.minecraft.world.level.block.WetSpongeBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.LecternBlockEntity;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.Direction;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.BonemealEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ChunkWatchEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.PacketDistributor;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BlockMechanicManager {

    public static final int BLOCK_HARDNESS = 1 << 0;
    public static final int BLOCK_COLLISION = 1 << 1;
    public static final int BLOCK_LIGHT = 1 << 2;
    public static final int BLOCK_BLAST = 1 << 3;
    public static final int BLOCK_SPECIAL = 1 << 4;
    public static final int BLOCK_SPAWNER = 1 << 5;
    public static final int BLOCK_FLUID = 1 << 6;
    public static final int BLOCK_UI = 1 << 7;
    public static final int BLOCK_UNBLOCK_ENTITY = 1 << 8;
    public static final int BLOCK_FLOW = 1 << 9;
    public static final int BLOCK_FLOW_CLONE = 1 << 10;
    public static final int BLOCK_WATER_CUSHION = 1 << 11;
    public static final int BLOCK_WATER_EXTINGUISH = 1 << 12;
    public static final int BLOCK_BURN = 1 << 13;
    public static final int BLOCK_LAVA_DESTROY_ITEMS = 1 << 14;
    public static final int BLOCK_GRAVITY = 1 << 15;
    public static final int BLOCK_BOUNCE = 1 << 16;
    public static final int BLOCK_SLIPPERY = 1 << 17;
    public static final int BLOCK_STICKY = 1 << 18;
    public static final int BLOCK_OPACITY = 1 << 19;
    public static final int BLOCK_TRANSPARENCY = 1 << 20;
    public static final int BLOCK_EXPLOSIVE = 1 << 21;
    public static final int BLOCK_PORTAL = 1 << 22;
    public static final int BLOCK_SOUND_EMIT = 1 << 23;
    public static final int BLOCK_RESPAWN_ANCHOR = 1 << 24;
    public static final int BLOCK_CLIMATE = 1 << 25;
    public static final int BLOCK_NO_COLLISION = 1 << 26;
    public static final int BLOCK_SILENCE = 1 << 27;
    /** Panel action, never persisted as a severed property of the underlying block. */
    public static final int BLOCK_RECOVER_ABILITY = 0;
    /** Menu action only. This value must never be stored in the 32-bit physical mask. */
    public static final int BLOCK_MATERIAL = -2;

    // Block-to-block grafting flags
    public static final int GRAFT_HARDNESS = 1 << 0;
    public static final int GRAFT_LIGHT = 1 << 1;
    public static final int GRAFT_BLAST = 1 << 2;
    public static final int GRAFT_REDSTONE = 1 << 3;
    public static final int GRAFT_NO_COLLISION = 1 << 4;
    public static final int GRAFT_PLANT_GROWTH = 1 << 5;
    public static final int GRAFT_FLOW_WATER = 1 << 6;
    public static final int GRAFT_FLOW_LAVA = 1 << 7;
    public static final int GRAFT_FLOW_FIRE = 1 << 8;
    public static final int GRAFT_WATER_CUSHION = 1 << 9;
    public static final int GRAFT_BURN = 1 << 10;
    public static final int GRAFT_WATER_EXTINGUISH = 1 << 11;
    public static final int GRAFT_GRAVITY = 1 << 12;
    public static final int GRAFT_BOUNCE = 1 << 13;
    public static final int GRAFT_SLIPPERY = 1 << 14;
    public static final int GRAFT_STICKY_HONEY = 1 << 15;
    public static final int GRAFT_STICKY_COBWEB = 1 << 16;
    public static final int GRAFT_TRANSPARENT = 1 << 17;
    public static final int GRAFT_OPAQUE = 1 << 18;
    public static final int GRAFT_EXPLOSIVE = 1 << 19;
    public static final int GRAFT_CLIMATE_NETHER = 1 << 20;
    public static final int GRAFT_CLIMATE_COLD = 1 << 21;
    public static final int GRAFT_SOUND_TRAP = 1 << 22;
    public static final int GRAFT_PORTAL_LINK = 1 << 23;
    public static final int GRAFT_SOLID_COLLISION = 1 << 24;
    public static final int GRAFT_EDIBLE = 1 << 25;
    public static final int GRAFT_ABILITY = 1 << 26;
    public static final int GRAFT_LAST_BREATH = 1 << 30;
    public static final int GRAFT_MINING_EXCEPTION = 1 << 31;
    private static final int GRAFT_BITS = 32;

    public record GraftEntry(int graftMask, float hardness, int light, String cropBlockId, int flowLevel) {
        public GraftEntry(int graftMask, float hardness, int light) {
            this(graftMask, hardness, light, "", (graftMask & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) != 0 ? 8 : 0);
        }

        public GraftEntry(int graftMask, float hardness, int light, String cropBlockId) {
            this(graftMask, hardness, light, cropBlockId, (graftMask & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) != 0 ? 8 : 0);
        }
    }

    private static final String DATA_NAME = "abovethememe_block_sever";

    private record DimLightState(ResourceKey<Level> dim, long packedPos, int lightLevel) {
    }

    private record DimPosState(ResourceKey<Level> dim, long packedPos) {
    }

    // Fast runtime lookup caches; dimension-keyed on server to eliminate cross-dimension leaks
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, Integer>> SERVER_POS_MASK = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, Integer> CLIENT_POS_MASK = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, GraftEntry>> SERVER_GRAFT_MAP = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<Long, GraftEntry> CLIENT_GRAFT_MAP = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, ConcurrentHashMap<UUID, Integer>>> DYNAMIC_LIGHT_POS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, Set<UUID>>> DYNAMIC_REDSTONE_POS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, Integer>> FLOW_REMAINING_STEPS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, Long>> FLOW_SOURCE_OF_CLONE = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, Set<Long>> PENDING_FREEZE_CHECKS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, Integer>> DIRECT_REDSTONE_POS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, String>> SERVER_GRAVITY_KIND = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, String>> SERVER_SOUND_TRAP = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, CompoundTag>> SERVER_EDIBLE_DATA = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, int[]> SERVER_GRAFT_FLAG_COUNTS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<ResourceKey<Level>, AtomicInteger> SERVER_SILENCE_COUNTS = new ConcurrentHashMap<>();
    private static volatile int CLIENT_SILENCE_COUNT = 0;
    private static final int[] CLIENT_GRAFT_FLAG_COUNTS = new int[GRAFT_BITS];
    static final int ALL_DROPPABLE_SEVER_BITS = BLOCK_SPECIAL | BLOCK_LIGHT | BLOCK_BLAST
            | BLOCK_GRAVITY | BLOCK_BOUNCE | BLOCK_SLIPPERY | BLOCK_STICKY | BLOCK_HARDNESS | BLOCK_COLLISION
            | BLOCK_NO_COLLISION | BLOCK_SOUND_EMIT | BLOCK_RESPAWN_ANCHOR | BLOCK_SILENCE | BLOCK_CLIMATE
            | BLOCK_OPACITY | BLOCK_TRANSPARENCY | BLOCK_EXPLOSIVE | BLOCK_UI | BlockEssence.MASK;
    static final String SEVERED_MASK = "abovethememe:removed_block_rules";

    private static final ConcurrentHashMap<ResourceKey<Level>, ConcurrentHashMap<Long, Set<Long>>> SERVER_CHUNK_INDEX = new ConcurrentHashMap<>();
    private static final Direction[] HORIZONTAL_DIRS = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};
    @Nullable
    private static final Class<?> CLIENT_RENDER_REGION_CLASS = resolveClientRenderRegionClass();

    @Nullable
    private static Class<?> resolveClientRenderRegionClass() {
        if (!FMLEnvironment.dist.isClient()) {
            return null;
        }
        try {
            return Class.forName("net.minecraft.client.renderer.chunk.RenderChunkRegion", false, BlockMechanicManager.class.getClassLoader());
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static void adjustFlagCounts(int[] counts, int oldMask, int newMask) {
        int diff = oldMask ^ newMask;
        while (diff != 0) {
            int bit = Integer.numberOfTrailingZeros(diff);
            if (bit < counts.length) {
                if ((newMask & (1 << bit)) != 0) {
                    counts[bit]++;
                } else {
                    counts[bit] = Math.max(0, counts[bit] - 1);
                }
            }
            diff &= (diff - 1);
        }
    }

    private static void updateServerChunkIndex(ResourceKey<Level> dim, long packedPos, int mask, @Nullable GraftEntry ge) {
        boolean present = mask != 0 || (ge != null && ge.graftMask() != 0);
        BlockPos bp = BlockPos.of(packedPos);
        long chunkKey = ChunkPos.asLong(bp);
        if (present) {
            SERVER_CHUNK_INDEX
                    .computeIfAbsent(dim, d -> new ConcurrentHashMap<>())
                    .computeIfAbsent(chunkKey, c -> ConcurrentHashMap.newKeySet())
                    .add(packedPos);
        } else {
            ConcurrentHashMap<Long, Set<Long>> dimIdx = SERVER_CHUNK_INDEX.get(dim);
            if (dimIdx != null) {
                Set<Long> set = dimIdx.get(chunkKey);
                if (set != null) {
                    set.remove(packedPos);
                    if (set.isEmpty()) {
                        dimIdx.remove(chunkKey, set);
                    }
                }
                if (dimIdx.isEmpty()) {
                    SERVER_CHUNK_INDEX.remove(dim, dimIdx);
                }
            }
        }
    }

    public static String getBlockGravityKind(ServerLevel level, BlockPos pos) {
        ConcurrentHashMap<Long, String> m = SERVER_GRAVITY_KIND.get(level.dimension());
        return m != null ? m.getOrDefault(pos.asLong(), "") : "";
    }

    public static void setBlockGravityKind(ServerLevel level, BlockPos pos, String kind) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        if (kind == null || kind.isEmpty()) {
            SERVER_GRAVITY_KIND.computeIfPresent(level.dimension(), (d, m) -> {
                m.remove(pos.asLong());
                return m.isEmpty() ? null : m;
            });
            data.setGravityKind(pos.asLong(), "");
        } else {
            SERVER_GRAVITY_KIND.computeIfAbsent(level.dimension(), d -> new ConcurrentHashMap<>()).put(pos.asLong(), kind);
            data.setGravityKind(pos.asLong(), kind);
        }
    }

    public static String getBlockSoundTrap(ServerLevel level, BlockPos pos) {
        ConcurrentHashMap<Long, String> m = SERVER_SOUND_TRAP.get(level.dimension());
        return m != null ? m.getOrDefault(pos.asLong(), "") : "";
    }

    public static void setBlockSoundTrap(ServerLevel level, BlockPos pos, String soundId) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        if (soundId == null || soundId.isEmpty()) {
            SERVER_SOUND_TRAP.computeIfPresent(level.dimension(), (d, m) -> {
                m.remove(pos.asLong());
                return m.isEmpty() ? null : m;
            });
            data.setSoundTrap(pos.asLong(), "");
        } else {
            SERVER_SOUND_TRAP.computeIfAbsent(level.dimension(), d -> new ConcurrentHashMap<>()).put(pos.asLong(), soundId);
            data.setSoundTrap(pos.asLong(), soundId);
        }
    }

    @Nullable
    public static CompoundTag getBlockEdibleData(ServerLevel level, BlockPos pos) {
        ConcurrentHashMap<Long, CompoundTag> m = SERVER_EDIBLE_DATA.get(level.dimension());
        CompoundTag found = m != null ? m.get(pos.asLong()) : null;
        if (found != null) {
            return found;
        }
        CompoundTag saved = BlockSeverSavedData.get(level).edibleData.get(pos.asLong());
        if (saved != null) {
            SERVER_EDIBLE_DATA.computeIfAbsent(level.dimension(), d -> new ConcurrentHashMap<>())
                    .put(pos.asLong(), saved.copy());
        }
        return saved;
    }

    public static void setBlockEdibleData(ServerLevel level, BlockPos pos, @Nullable CompoundTag foodTag) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        if (foodTag == null || foodTag.isEmpty()) {
            SERVER_EDIBLE_DATA.computeIfPresent(level.dimension(), (d, m) -> {
                m.remove(pos.asLong());
                return m.isEmpty() ? null : m;
            });
            data.setEdibleData(pos.asLong(), null);
        } else {
            CompoundTag copy = foodTag.copy();
            SERVER_EDIBLE_DATA.computeIfAbsent(level.dimension(), d -> new ConcurrentHashMap<>()).put(pos.asLong(), copy);
            data.setEdibleData(pos.asLong(), copy);
        }
    }

    public static boolean consumeGraftedEdibleBite(ServerLevel sl, ServerPlayer player, BlockPos pos) {
        if (!sl.isLoaded(pos) || !hasGraftFlag(sl, pos, GRAFT_EDIBLE)) {
            return false;
        }
        CompoundTag data = getBlockEdibleData(sl, pos);
        if (data == null) {
            data = new CompoundTag();
            data.putInt("nutrition", 2);
            data.putFloat("saturation", 0.2f);
            data.putInt("bitesLeft", 7);
            data.putInt("maxBites", 7);
        }
        int nutrition = Math.max(1, data.getInt("nutrition"));
        float saturation = FoodEffectTransfer.saturation(data,"saturation");
        int bitesLeft = Math.max(1, data.getInt("bitesLeft"));
        int maxBites = Math.max(bitesLeft, data.getInt("maxBites"));

        player.getFoodData().eat(nutrition, saturation);
        FoodEffectTransfer.applyIngredients(player,data.getList("effects",Tag.TAG_COMPOUND));
        FoodBlockEffects.applyBite(sl,pos,player);

        BlockState state = sl.getBlockState(pos);
        sl.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state),
                pos.getX() + 0.5, pos.getY() + 0.65, pos.getZ() + 0.5,
                14, 0.25, 0.22, 0.25, 0.06);
        sl.playSound(null, pos, SoundEvents.GENERIC_EAT, SoundSource.PLAYERS, 0.9f, 0.95f + sl.random.nextFloat() * 0.15f);

        int nextBites = bitesLeft - 1;
        String bName = state.getBlock().getName().getString();
        if (nextBites <= 0) {
            clearBlockMask(sl, pos);
            sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
            sl.playSound(null, pos, SoundEvents.PLAYER_BURP, SoundSource.PLAYERS, 0.85f, 1.0f);
            if (ConceptSight.canSee(player)) {
                player.displayClientMessage(Component.literal("✦ 已将「" + bName + "」彻底吃光！").withStyle(ChatFormatting.GOLD), true);
            }
        } else {
            CompoundTag updated = data.copy();
            updated.putInt("bitesLeft", nextBites);
            setBlockEdibleData(sl, pos, updated);
            if (ConceptSight.canSee(player)) {
                player.displayClientMessage(Component.literal("✦ 啃了一口「" + bName + "」(+饱食 " + nutrition + " · 剩余 " + nextBites + "/" + maxBites + " 口)")
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
        return true;
    }

    public static Map<Long, GraftEntry> getServerGraftsCopy(ServerLevel level) {
        ConcurrentHashMap<Long, GraftEntry> m = SERVER_GRAFT_MAP.get(level.dimension());
        return m == null ? Collections.emptyMap() : new java.util.HashMap<>(m);
    }

    public static Map<Long, GraftEntry> getServerGraftsView(ServerLevel level) {
        ConcurrentHashMap<Long, GraftEntry> m = SERVER_GRAFT_MAP.get(level.dimension());
        return m == null ? Collections.emptyMap() : m;
    }

    public static boolean hasAnyMaskOrGraft(ServerLevel level, BlockPos pos) {
        ConcurrentHashMap<Long, Integer> mm = SERVER_POS_MASK.get(level.dimension());
        if (mm != null && mm.getOrDefault(pos.asLong(), 0) != 0) {
            return true;
        }
        ConcurrentHashMap<Long, GraftEntry> gm = SERVER_GRAFT_MAP.get(level.dimension());
        return gm != null && gm.containsKey(pos.asLong());
    }

    public static Map<Long, Integer> getServerMasksCopy(ServerLevel level) {
        ConcurrentHashMap<Long, Integer> m = SERVER_POS_MASK.get(level.dimension());
        return m == null ? Collections.emptyMap() : new java.util.HashMap<>(m);
    }

    static void clearFlowSteps(ServerLevel level, BlockPos pos) {
        var map = FLOW_REMAINING_STEPS.get(level.dimension());
        if (map != null) map.remove(pos.asLong());
        BlockSeverSavedData.get(level).setFlowStep(pos.asLong(),0);
    }

    public static void seedFlowSteps(ServerLevel level, BlockPos pos, int steps) {
        if (steps <= 0) {
            return;
        }
        FLOW_REMAINING_STEPS.computeIfAbsent(level.dimension(), d -> new ConcurrentHashMap<>()).put(pos.asLong(), steps);
        BlockSeverSavedData.get(level).setFlowStep(pos.asLong(), steps);
    }
    private static final Map<LivingEntity, DimLightState> ENTITY_LAST_LIGHT = Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final Map<LivingEntity, DimPosState> ENTITY_LAST_REDSTONE = Collections.synchronizedMap(new java.util.WeakHashMap<>());

    private BlockMechanicManager() {
    }

    private static boolean hasServerData(@Nullable ResourceKey<Level> dim) {
        if (dim == null) {
            return !SERVER_POS_MASK.isEmpty() || !SERVER_GRAFT_MAP.isEmpty();
        }
        Map<Long, Integer> m = SERVER_POS_MASK.get(dim);
        Map<Long, GraftEntry> g = SERVER_GRAFT_MAP.get(dim);
        return (m != null && !m.isEmpty()) || (g != null && !g.isEmpty());
    }

    public static final class BlockSeverSavedData extends SavedData {
        private final ResourceKey<Level> dimension;
        private final Map<Long, Integer> masks = new ConcurrentHashMap<>();
        private final Map<Long, GraftEntry> grafts = new ConcurrentHashMap<>();
        private final Map<Long, Long> flowSources = new ConcurrentHashMap<>();
        private final Map<Long, Integer> flowSteps = new ConcurrentHashMap<>();
        private final Map<Long, String> gravityKinds = new ConcurrentHashMap<>();
        private final Map<Long, String> soundTraps = new ConcurrentHashMap<>();
        private final Map<Long, CompoundTag> edibleData = new ConcurrentHashMap<>();
        final BlockReturn.Book returns = new BlockReturn.Book();
        final PistonParts.Book pistons=new PistonParts.Book();
        final BlockSkillGrafts abilities = new BlockSkillGrafts(this);
        private final Map<Long,Integer> creativeTraits = new ConcurrentHashMap<>();

        void shift(ServerLevel level, BlockPos from, BlockPos to) {
            pistons.shift(level,from,to);
            int mask=getMask(from);
            var graft=getGraft(from);
            if (mask==0 && graft==null) return;
            if (mask!=0) {
                returns.move(from.asLong(), to.asLong());
                setMask(from,0);
                setMask(to,mask);
            }
            if (graft!=null) {
                abilities.shift(from,to);
                PistonTransit.shift(returns.loans,from,to);
                PistonTransit.shift(creativeTraits,from,to);
                setGraft(from,null);
                setGraft(to,graft);
                PistonTransit.shift(gravityKinds,from,to);
                PistonTransit.shift(soundTraps,from,to);
                PistonTransit.shift(edibleData,from,to);
                PistonTransit.shift(flowSteps,from,to);
                PistonTransit.shift(flowSources,from,to);
                PistonTransit.shift(SERVER_GRAVITY_KIND.get(dimension),from,to);
                PistonTransit.shift(SERVER_SOUND_TRAP.get(dimension),from,to);
                PistonTransit.shift(SERVER_EDIBLE_DATA.get(dimension),from,to);
                PistonTransit.shift(FLOW_REMAINING_STEPS.get(dimension),from,to);
                var clones=FLOW_SOURCE_OF_CLONE.get(dimension);
                PistonTransit.shift(clones,from,to);
                if (!flowSources.isEmpty()) {
                    long oldKey=from.asLong(), newKey=to.asLong();
                    flowSources.replaceAll((k,v)->v==oldKey ? newKey : v);
                    if (clones!=null) clones.replaceAll((k,v)->v==oldKey ? newKey : v);
                }
            }
            syncBlockEntryToClients(level,from,0,null);
            syncBlockEntryToClients(level,to,mask,graft);
        }

        int creative(BlockPos pos) {
            return creativeTraits.getOrDefault(pos.asLong(),0);
        }

        void creative(BlockPos pos, int flags) {
            if (flags == 0) creativeTraits.remove(pos.asLong());
            else creativeTraits.put(pos.asLong(),flags);
            setDirty();
        }

        private BlockSeverSavedData(ResourceKey<Level> dimension) {
            this.dimension = dimension;
        }

        public static BlockSeverSavedData get(ServerLevel level) {
            ResourceKey<Level> dim = level.dimension();
            return level.getDataStorage().computeIfAbsent(
                    new net.minecraft.world.level.saveddata.SavedData.Factory<>(() -> new BlockSeverSavedData(dim),
                            (tag,registries) -> BlockSeverSavedData.load(dim,tag)),
                    DATA_NAME
            );
        }

        public static BlockSeverSavedData load(ResourceKey<Level> dim, CompoundTag tag) {
            BlockSeverSavedData data = new BlockSeverSavedData(dim);
            data.pistons.load(tag);
            ConcurrentHashMap<Long, Integer> maskCache = new ConcurrentHashMap<>();
            int silenceCount = 0;
            ListTag list = tag.getList("entries", Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i);
                long p = e.getLong("p");
                int m = e.getInt("m");
                if (m != 0) {
                    data.returns.load(p, m, e);
                    data.masks.put(p, m);
                    maskCache.put(p, m);
                    if ((m & BLOCK_SILENCE) != 0) {
                        silenceCount++;
                    }
                }
            }
            if (!maskCache.isEmpty()) {
                SERVER_POS_MASK.put(dim, maskCache);
            } else {
                SERVER_POS_MASK.remove(dim);
            }
            if (silenceCount > 0) {
                SERVER_SILENCE_COUNTS.put(dim, new AtomicInteger(silenceCount));
            } else {
                SERVER_SILENCE_COUNTS.remove(dim);
            }

            ConcurrentHashMap<Long, GraftEntry> graftCache = new ConcurrentHashMap<>();
            int[] dimFlagCounts = new int[GRAFT_BITS];
            ListTag gList = tag.getList("grafts", Tag.TAG_COMPOUND);
            for (int i = 0; i < gList.size(); i++) {
                CompoundTag e = gList.getCompound(i);
                long p = e.getLong("p");
                int gm = e.getInt("gm");
                if ((gm & GRAFT_ABILITY) != 0 && !data.abilities.load(p, e.getCompound("abilities"))) {
                    gm &= ~GRAFT_ABILITY;
                }
                float h = e.contains("h") ? e.getFloat("h") : 1.5f;
                int l = e.getInt("l");
                String cropId = e.getString("crop");
                int fl = e.contains("fl") ? e.getInt("fl")
                        : ((gm & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) != 0 ? 8 : 0);
                if (gm != 0) {
                    GraftEntry ge = new GraftEntry(gm, h, l, cropId, fl);
                    data.grafts.put(p, ge);
                    data.returns.loadLoans(p, e);
                    int creative = e.getInt("creativeTraits") & gm;
                    if (creative != 0) data.creativeTraits.put(p,creative);
                    graftCache.put(p, ge);
                    adjustFlagCounts(dimFlagCounts, 0, gm);
                }
            }
            if (!graftCache.isEmpty()) {
                SERVER_GRAFT_MAP.put(dim, graftCache);
                SERVER_GRAFT_FLAG_COUNTS.put(dim, dimFlagCounts);
            } else {
                SERVER_GRAFT_MAP.remove(dim);
                SERVER_GRAFT_FLAG_COUNTS.remove(dim);
            }
            SERVER_CHUNK_INDEX.remove(dim);
            for (long p : maskCache.keySet()) {
                updateServerChunkIndex(dim, p, 1, null);
            }
            for (long p : graftCache.keySet()) {
                updateServerChunkIndex(dim, p, 1, null);
            }

            ConcurrentHashMap<Long, Long> fsCache = new ConcurrentHashMap<>();
            ListTag fsList = tag.getList("flowSources", Tag.TAG_COMPOUND);
            for (int i = 0; i < fsList.size(); i++) {
                CompoundTag e = fsList.getCompound(i);
                long p = e.getLong("p");
                long s = e.getLong("s");
                data.flowSources.put(p, s);
                fsCache.put(p, s);
            }
            if (!fsCache.isEmpty()) {
                FLOW_SOURCE_OF_CLONE.put(dim, fsCache);
            } else {
                FLOW_SOURCE_OF_CLONE.remove(dim);
            }

            ConcurrentHashMap<Long, Integer> stepCache = new ConcurrentHashMap<>();
            ListTag stepList = tag.getList("flowSteps", Tag.TAG_COMPOUND);
            for (int i = 0; i < stepList.size(); i++) {
                CompoundTag e = stepList.getCompound(i);
                long p = e.getLong("p");
                int st = e.getInt("st");
                if (st > 0) {
                    data.flowSteps.put(p, st);
                    stepCache.put(p, st);
                }
            }
            if (!stepCache.isEmpty()) {
                FLOW_REMAINING_STEPS.put(dim, stepCache);
            } else {
                FLOW_REMAINING_STEPS.remove(dim);
            }
            ConcurrentHashMap<Long, String> gkCache = new ConcurrentHashMap<>();
            ListTag gkList = tag.getList("gravityKinds", Tag.TAG_COMPOUND);
            for (int i = 0; i < gkList.size(); i++) {
                CompoundTag e = gkList.getCompound(i);
                long p = e.getLong("p");
                String v = e.getString("v");
                if (!v.isEmpty()) {
                    data.gravityKinds.put(p, v);
                    gkCache.put(p, v);
                }
            }
            if (!gkCache.isEmpty()) {
                SERVER_GRAVITY_KIND.put(dim, gkCache);
            } else {
                SERVER_GRAVITY_KIND.remove(dim);
            }

            ConcurrentHashMap<Long, String> stCache = new ConcurrentHashMap<>();
            ListTag stList = tag.getList("soundTraps", Tag.TAG_COMPOUND);
            for (int i = 0; i < stList.size(); i++) {
                CompoundTag e = stList.getCompound(i);
                long p = e.getLong("p");
                String v = e.getString("v");
                if (!v.isEmpty()) {
                    data.soundTraps.put(p, v);
                    stCache.put(p, v);
                }
            }
            if (!stCache.isEmpty()) {
                SERVER_SOUND_TRAP.put(dim, stCache);
            } else {
                SERVER_SOUND_TRAP.remove(dim);
            }

            ConcurrentHashMap<Long, CompoundTag> edCache = new ConcurrentHashMap<>();
            ListTag edList = tag.getList("edibleData", Tag.TAG_COMPOUND);
            for (int i = 0; i < edList.size(); i++) {
                CompoundTag e = edList.getCompound(i);
                long p = e.getLong("p");
                CompoundTag d = e.getCompound("d");
                if (!d.isEmpty()) {
                    CompoundTag copy = d.copy();
                    data.edibleData.put(p, copy);
                    edCache.put(p, copy);
                }
            }
            if (!edCache.isEmpty()) {
                SERVER_EDIBLE_DATA.put(dim, edCache);
            } else {
                SERVER_EDIBLE_DATA.remove(dim);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, net.minecraft.core.HolderLookup.Provider registries) {
            ListTag list = new ListTag();
            for (Map.Entry<Long, Integer> entry : masks.entrySet()) {
                if (entry.getValue() != 0) {
                    CompoundTag e = new CompoundTag();
                    e.putLong("p", entry.getKey());
                    returns.save(entry.getKey(), e);
                    e.putInt("m", entry.getValue());
                    list.add(e);
                }
            }
            tag.put("entries", list);

            ListTag gList = new ListTag();
            for (Map.Entry<Long, GraftEntry> entry : grafts.entrySet()) {
                GraftEntry ge = entry.getValue();
                if (ge != null && ge.graftMask() != 0) {
                    CompoundTag e = new CompoundTag();
                    e.putLong("p", entry.getKey());
                    e.putInt("gm", ge.graftMask());
                    returns.saveLoans(entry.getKey(), e);
                    int creative = creativeTraits.getOrDefault(entry.getKey(),0) & ge.graftMask();
                    if (creative != 0) e.putInt("creativeTraits",creative);
                    if ((ge.graftMask() & GRAFT_ABILITY) != 0) {
                        abilities.save(entry.getKey(), e);
                    }
                    e.putFloat("h", ge.hardness());
                    e.putInt("l", ge.light());
                    if (ge.cropBlockId() != null && !ge.cropBlockId().isEmpty()) {
                        e.putString("crop", ge.cropBlockId());
                    }
                    if (ge.flowLevel() > 0) {
                        e.putInt("fl", ge.flowLevel());
                    }
                    gList.add(e);
                }
            }
            tag.put("grafts", gList);

            ListTag fsList = new ListTag();
            for (Map.Entry<Long, Long> entry : flowSources.entrySet()) {
                CompoundTag e = new CompoundTag();
                e.putLong("p", entry.getKey());
                e.putLong("s", entry.getValue());
                fsList.add(e);
            }
            tag.put("flowSources", fsList);

            ListTag stepList = new ListTag();
            for (Map.Entry<Long, Integer> entry : flowSteps.entrySet()) {
                if (entry.getValue() > 0) {
                    CompoundTag e = new CompoundTag();
                    e.putLong("p", entry.getKey());
                    e.putInt("st", entry.getValue());
                    stepList.add(e);
                }
            }
            tag.put("flowSteps", stepList);

            ListTag gkList = new ListTag();
            for (Map.Entry<Long, String> entry : gravityKinds.entrySet()) {
                if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                    CompoundTag e = new CompoundTag();
                    e.putLong("p", entry.getKey());
                    e.putString("v", entry.getValue());
                    gkList.add(e);
                }
            }
            tag.put("gravityKinds", gkList);

            ListTag stList = new ListTag();
            for (Map.Entry<Long, String> entry : soundTraps.entrySet()) {
                if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                    CompoundTag e = new CompoundTag();
                    e.putLong("p", entry.getKey());
                    e.putString("v", entry.getValue());
                    stList.add(e);
                }
            }
            tag.put("soundTraps", stList);

            ListTag edList = new ListTag();
            for (Map.Entry<Long, CompoundTag> entry : edibleData.entrySet()) {
                if (entry.getValue() != null && !entry.getValue().isEmpty()) {
                    CompoundTag e = new CompoundTag();
                    e.putLong("p", entry.getKey());
                    e.put("d", entry.getValue().copy());
                    edList.add(e);
                }
            }
            pistons.save(tag);
            tag.put("edibleData", edList);
            return tag;
        }

        public void setGravityKind(long pos, String kind) {
            if (kind == null || kind.isEmpty()) {
                if (gravityKinds.remove(pos) != null) {
                    setDirty();
                }
            } else {
                gravityKinds.put(pos, kind);
                setDirty();
            }
        }

        public void setSoundTrap(long pos, String soundId) {
            if (soundId == null || soundId.isEmpty()) {
                if (soundTraps.remove(pos) != null) {
                    setDirty();
                }
            } else {
                soundTraps.put(pos, soundId);
                setDirty();
            }
        }

        public void setEdibleData(long pos, @Nullable CompoundTag foodTag) {
            if (foodTag == null || foodTag.isEmpty()) {
                if (edibleData.remove(pos) != null) {
                    setDirty();
                }
            } else {
                edibleData.put(pos, foodTag.copy());
                setDirty();
            }
        }

        public void setFlowSource(long clonePos, @Nullable Long sourcePos) {
            if (sourcePos == null) {
                if (flowSources.remove(clonePos) != null) {
                    setDirty();
                }
            } else {
                flowSources.put(clonePos, sourcePos);
                setDirty();
            }
        }

        public void setFlowStep(long pos, int steps) {
            if (steps <= 0) {
                if (flowSteps.remove(pos) != null) {
                    setDirty();
                }
            } else {
                flowSteps.put(pos, steps);
                setDirty();
            }
        }

        public int getMask(BlockPos pos) {
            return masks.getOrDefault(pos.asLong(), 0);
        }

        public void setMask(BlockPos pos, int mask) {
            long key = pos.asLong();
            int prevMask = masks.getOrDefault(key, 0);
            if ((prevMask & ~mask) != 0) returns.retain(key, mask);
            if (((prevMask ^ mask) & BLOCK_SILENCE) != 0) {
                AtomicInteger counter = SERVER_SILENCE_COUNTS.computeIfAbsent(dimension, d -> new AtomicInteger(0));
                if ((mask & BLOCK_SILENCE) != 0) {
                    counter.incrementAndGet();
                } else if (counter.decrementAndGet() <= 0) {
                    counter.set(0);
                    SERVER_SILENCE_COUNTS.remove(dimension, counter);
                }
            }
            if (mask == 0) {
                masks.remove(key);
                ConcurrentHashMap<Long, Integer> cache = SERVER_POS_MASK.get(dimension);
                if (cache != null) {
                    cache.remove(key);
                    if (cache.isEmpty()) {
                        SERVER_POS_MASK.remove(dimension, cache);
                    }
                }
            } else {
                masks.put(key, mask);
                SERVER_POS_MASK.computeIfAbsent(dimension, d -> new ConcurrentHashMap<>()).put(key, mask);
            }
            updateServerChunkIndex(dimension, key, mask, grafts.get(key));
            setDirty();
        }

        @Nullable
        public GraftEntry getGraft(BlockPos pos) {
            return grafts.get(pos.asLong());
        }

        public void setGraft(BlockPos pos, @Nullable GraftEntry entry) {
            long key = pos.asLong();
            GraftEntry prev = grafts.get(key);
            int oldMask = prev != null ? prev.graftMask() : 0;
            int newMask = entry != null ? entry.graftMask() : 0;
            if ((oldMask & ~newMask) != 0) {
                returns.prune(key, newMask);
                creativeTraits.computeIfPresent(key,(k,mask) -> (mask & newMask) == 0 ? null : mask & newMask);
            }
            if ((oldMask & GRAFT_ABILITY) != 0 && (newMask & GRAFT_ABILITY) == 0) {
                abilities.remove(pos);
            }
            if (oldMask != newMask) {
                int[] counts = SERVER_GRAFT_FLAG_COUNTS.computeIfAbsent(dimension, d -> new int[GRAFT_BITS]);
                synchronized (counts) {
                    adjustFlagCounts(counts, oldMask, newMask);
                }
            }
            if (entry == null || newMask == 0) {
                grafts.remove(key);
                ConcurrentHashMap<Long, GraftEntry> cache = SERVER_GRAFT_MAP.get(dimension);
                if (cache != null) {
                    cache.remove(key);
                    if (cache.isEmpty()) {
                        SERVER_GRAFT_MAP.remove(dimension, cache);
                    }
                }
            } else {
                grafts.put(key, entry);
                SERVER_GRAFT_MAP.computeIfAbsent(dimension, d -> new ConcurrentHashMap<>()).put(key, entry);
            }
            updateServerChunkIndex(dimension, key, masks.getOrDefault(key, 0), entry);
            setDirty();
        }
    }

    private static boolean isClientLookupContext(@Nullable BlockGetter getter) {
        if (getter instanceof net.minecraft.server.level.WorldGenRegion) {
            return false;
        }
        if (getter instanceof Level lvl) {
            return lvl.isClientSide;
        }
        if (FMLEnvironment.dist.isClient()) {
            if (CLIENT_RENDER_REGION_CLASS != null && CLIENT_RENDER_REGION_CLASS.isInstance(getter)) {
                return true;
            }
            if (getter != null) {
                String cn = getter.getClass().getName();
                if (cn.contains("WorldSlice") || cn.contains("Sodium") || cn.contains("Embeddium")) {
                    return true;
                }
            }
            String tn = Thread.currentThread().getName();
            return tn.contains("Render") || tn.contains("Chunk Builder") || tn.contains("Sodium") || tn.contains("Embeddium");
        }
        return false;
    }

    private static @Nullable BlockGetter unwrapServerLevel(@Nullable BlockGetter getter) {
        if (getter instanceof net.minecraft.server.level.WorldGenRegion wgr) {
            return wgr.getLevel();
        }
        if (getter instanceof net.minecraft.world.level.chunk.LevelChunk lc && lc.getLevel() instanceof ServerLevel csl) {
            return csl;
        }
        return getter;
    }

    public static int getMask(@Nullable BlockGetter getter, @Nullable BlockPos pos) {
        if (pos == null || (SERVER_POS_MASK.isEmpty() && CLIENT_POS_MASK.isEmpty())) {
            return 0;
        }
        getter = unwrapServerLevel(getter);
        if (getter instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, Integer> dimMap = SERVER_POS_MASK.get(sl.dimension());
            return dimMap == null || dimMap.isEmpty() ? 0 : dimMap.getOrDefault(pos.asLong(), 0);
        }
        if (isClientLookupContext(getter)) {
            return CLIENT_POS_MASK.isEmpty() ? 0 : CLIENT_POS_MASK.getOrDefault(pos.asLong(), 0);
        }
        if ((getter == null || (!(getter instanceof Level) && SERVER_POS_MASK.size() == 1)) && !SERVER_POS_MASK.isEmpty()) {
            long k = pos.asLong();
            for (ConcurrentHashMap<Long, Integer> dimMap : SERVER_POS_MASK.values()) {
                int m = dimMap.getOrDefault(k, 0);
                if (m != 0) {
                    return m;
                }
            }
        }
        return 0;
    }

    public static boolean hasFlag(@Nullable BlockGetter getter, @Nullable BlockPos pos, int flag) {
        return (getMask(getter, pos) & flag) != 0;
    }

    public static boolean hasFlagInBox(@Nullable Level level, AABB box, int flag) {
        if (level == null || box == null) {
            return false;
        }
        if (level instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, Integer> dimMap = SERVER_POS_MASK.get(sl.dimension());
            if (dimMap == null || dimMap.isEmpty()) {
                return false;
            }
            BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
            BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                if ((dimMap.getOrDefault(p.asLong(), 0) & flag) != 0) {
                    return true;
                }
            }
            return false;
        }
        if (level.isClientSide && !CLIENT_POS_MASK.isEmpty()) {
            BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
            BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                if ((CLIENT_POS_MASK.getOrDefault(p.asLong(), 0) & flag) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean hasGraftFlagInBox(@Nullable Level level, AABB box, int graftFlag) {
        if (level == null || box == null) {
            return false;
        }
        if (level instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, GraftEntry> dimMap = SERVER_GRAFT_MAP.get(sl.dimension());
            if (dimMap == null || dimMap.isEmpty()) {
                return false;
            }
            BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
            BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                GraftEntry ge = dimMap.get(p.asLong());
                if (ge != null && (ge.graftMask() & graftFlag) != 0) {
                    return true;
                }
            }
            return false;
        }
        if (level.isClientSide && !CLIENT_GRAFT_MAP.isEmpty()) {
            BlockPos min = BlockPos.containing(box.minX, box.minY, box.minZ);
            BlockPos max = BlockPos.containing(box.maxX, box.maxY, box.maxZ);
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                GraftEntry ge = CLIENT_GRAFT_MAP.get(p.asLong());
                if (ge != null && (ge.graftMask() & graftFlag) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean hasAnyFlagByPackedPos(long packedPos, int flag) {
        return hasAnyFlagByPackedPos(null, packedPos, flag);
    }

    public static boolean hasAnyFlagByPackedPos(@Nullable BlockGetter level, long packedPos, int flag) {
        level = unwrapServerLevel(level);
        if (level instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, Integer> dimMap = SERVER_POS_MASK.get(sl.dimension());
            return dimMap != null && (dimMap.getOrDefault(packedPos, 0) & flag) != 0;
        }
        if (isClientLookupContext(level)) {
            int c = CLIENT_POS_MASK.isEmpty() ? 0 : CLIENT_POS_MASK.getOrDefault(packedPos, 0);
            return (c & flag) != 0;
        }
        if ((level == null || (!(level instanceof Level) && SERVER_POS_MASK.size() == 1)) && !SERVER_POS_MASK.isEmpty()) {
            for (ConcurrentHashMap<Long, Integer> dimMap : SERVER_POS_MASK.values()) {
                if ((dimMap.getOrDefault(packedPos, 0) & flag) != 0) {
                    return true;
                }
            }
        }
        return false;
    }

    public static boolean hasAnySeveredSilence(@Nullable Level level) {
        if (level == null) {
            return false;
        }
        if (level instanceof ServerLevel sl) {
            AtomicInteger c = SERVER_SILENCE_COUNTS.get(sl.dimension());
            return c != null && c.get() > 0;
        }
        return level.isClientSide && CLIENT_SILENCE_COUNT > 0;
    }

    public static void clearClientCaches() {
        BlockSurfaces.CLIENT.clear();
        CLIENT_POS_MASK.clear();
        CLIENT_SILENCE_COUNT = 0;
        CLIENT_GRAFT_MAP.clear();
        synchronized (CLIENT_GRAFT_FLAG_COUNTS) {
            java.util.Arrays.fill(CLIENT_GRAFT_FLAG_COUNTS, 0);
        }
    }

    public static void clearClientChunkCache(int chunkX, int chunkZ) {
        BlockSurfaces.forget(chunkX,chunkZ);
        var maskIt = CLIENT_POS_MASK.entrySet().iterator();
        while (maskIt.hasNext()) {
            var e = maskIt.next();
            long k = e.getKey();
            if ((BlockPos.getX(k) >> 4) == chunkX && (BlockPos.getZ(k) >> 4) == chunkZ) {
                if ((e.getValue() & BLOCK_SILENCE) != 0 && CLIENT_SILENCE_COUNT > 0) {
                    CLIENT_SILENCE_COUNT--;
                }
                maskIt.remove();
            }
        }
        java.util.Iterator<Map.Entry<Long, GraftEntry>> it = CLIENT_GRAFT_MAP.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Long, GraftEntry> e = it.next();
            long k = e.getKey();
            if ((BlockPos.getX(k) >> 4) == chunkX && (BlockPos.getZ(k) >> 4) == chunkZ) {
                GraftEntry old = e.getValue();
                it.remove();
                if (old != null && old.graftMask() != 0) {
                    synchronized (CLIENT_GRAFT_FLAG_COUNTS) {
                        adjustFlagCounts(CLIENT_GRAFT_FLAG_COUNTS, old.graftMask(), 0);
                    }
                }
            }
        }
    }

    public static void updateClientCache(BlockPos pos, int mask) {
        Integer prev = mask == 0 ? CLIENT_POS_MASK.remove(pos.asLong()) : CLIENT_POS_MASK.put(pos.asLong(), mask);
        int oldMask = prev != null ? prev : 0;
        if (((oldMask ^ mask) & BLOCK_SILENCE) != 0) {
            if ((mask & BLOCK_SILENCE) != 0) {
                CLIENT_SILENCE_COUNT++;
            } else {
                CLIENT_SILENCE_COUNT = Math.max(0, CLIENT_SILENCE_COUNT - 1);
            }
        }
    }

    public static void updateClientGraftCache(BlockPos pos, int graftMask, float hardness, int light, String cropBlockId) {
        updateClientGraftCache(pos, graftMask, hardness, light, cropBlockId,
                (graftMask & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) != 0 ? 8 : 0);
    }

    public static void updateClientGraftCache(BlockPos pos, int graftMask, float hardness, int light, String cropBlockId, int flowLevel) {
        long packed = pos.asLong();
        GraftEntry prev = CLIENT_GRAFT_MAP.get(packed);
        int oldMask = prev != null ? prev.graftMask() : 0;
        if (oldMask != graftMask) {
            synchronized (CLIENT_GRAFT_FLAG_COUNTS) {
                adjustFlagCounts(CLIENT_GRAFT_FLAG_COUNTS, oldMask, graftMask);
            }
        }
        if (graftMask == 0) {
            CLIENT_GRAFT_MAP.remove(packed);
        } else {
            CLIENT_GRAFT_MAP.put(packed, new GraftEntry(graftMask, hardness, light,
                    cropBlockId == null ? "" : cropBlockId, Math.max(0, Math.min(8, flowLevel))));
        }
    }

    public static int getClientFlowLevel(@Nullable BlockPos pos) {
        GraftEntry ge = getClientGraft(pos);
        return ge != null ? ge.flowLevel() : 0;
    }

    public static int getFlowLevel(@Nullable BlockGetter getter, @Nullable BlockPos pos) {
        GraftEntry ge = getGraft(getter, pos);
        return ge != null ? ge.flowLevel() : 0;
    }

    public static float getFluidVisualHeight(@Nullable BlockGetter level, @Nullable BlockPos pos) {
        if (pos == null) {
            return 1.0f;
        }
        GraftEntry ge = getGraft(level, pos);
        if (ge == null || (ge.graftMask() & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) == 0) {
            return 1.0f;
        }
        if (level != null && hasGraftFlag(level, pos.above(), GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) {
            return 1.0f;
        }
        int lvl = Mth.clamp(ge.flowLevel() > 0 ? ge.flowLevel() : 8, 1, 8);
        return Mth.clamp(0.06f + lvl * 0.1025f, 0.14f, 0.88f);
    }

    public static Vec3 computeFlowVector(@Nullable BlockGetter level, BlockPos pos, int flowFlag) {
        GraftEntry self = getGraft(level, pos);
        if (self == null || (self.graftMask() & flowFlag) == 0) {
            return Vec3.ZERO;
        }
        int myLvl = Mth.clamp(self.flowLevel() > 0 ? self.flowLevel() : 8, 1, 8);
        double fx = 0.0;
        double fz = 0.0;
        for (Direction d : HORIZONTAL_DIRS) {
            BlockPos nb = pos.relative(d);
            GraftEntry nge = getGraft(level, nb);
            if (nge != null && (nge.graftMask() & flowFlag) != 0) {
                int nbLvl = Mth.clamp(nge.flowLevel() > 0 ? nge.flowLevel() : 8, 1, 8);
                if (nbLvl < myLvl) {
                    fx += d.getStepX() * (myLvl - nbLvl);
                    fz += d.getStepZ() * (myLvl - nbLvl);
                } else if (nbLvl > myLvl) {
                    fx -= d.getStepX() * (nbLvl - myLvl);
                    fz -= d.getStepZ() * (nbLvl - myLvl);
                }
            } else if (level != null
                    && level.getBlockState(nb).getCollisionShape(level, nb).isEmpty()
                    && level.getBlockState(nb.below()).getCollisionShape(level, nb.below()).isEmpty()) {
                fx += d.getStepX() * 2.0;
                fz += d.getStepZ() * 2.0;
            }
        }
        double fy = (level != null && hasGraftFlag(level, pos.below(), flowFlag)) ? -0.10 : 0.0;
        double lenSq = fx * fx + fz * fz;
        if (lenSq > 1e-6) {
            double len = Math.sqrt(lenSq);
            return new Vec3(fx / len, fy, fz / len);
        }
        return new Vec3(0.0, fy, 0.0);
    }

    public static Map<Long, GraftEntry> getClientGraftsView() {
        return java.util.Collections.unmodifiableMap(CLIENT_GRAFT_MAP);
    }

    public static Map<Long, Integer> getClientMasksView() {
        return java.util.Collections.unmodifiableMap(CLIENT_POS_MASK);
    }

    @Nullable
    public static GraftEntry getClientGraft(@Nullable BlockPos pos) {
        return pos != null ? CLIENT_GRAFT_MAP.get(pos.asLong()) : null;
    }

    @Nullable
    public static GraftEntry getGraft(@Nullable BlockGetter getter, @Nullable BlockPos pos) {
        if (pos == null || (SERVER_GRAFT_MAP.isEmpty() && CLIENT_GRAFT_MAP.isEmpty())) {
            return null;
        }
        getter = unwrapServerLevel(getter);
        if (getter instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, GraftEntry> dimMap = SERVER_GRAFT_MAP.get(sl.dimension());
            return dimMap == null || dimMap.isEmpty() ? null : dimMap.get(pos.asLong());
        }
        if (isClientLookupContext(getter)) {
            return CLIENT_GRAFT_MAP.isEmpty() ? null : CLIENT_GRAFT_MAP.get(pos.asLong());
        }
        if ((getter == null || (!(getter instanceof Level) && SERVER_GRAFT_MAP.size() == 1)) && !SERVER_GRAFT_MAP.isEmpty()) {
            long k = pos.asLong();
            for (ConcurrentHashMap<Long, GraftEntry> dimMap : SERVER_GRAFT_MAP.values()) {
                GraftEntry ge = dimMap.get(k);
                if (ge != null) {
                    return ge;
                }
            }
        }
        return null;
    }

    public static int getGraftMask(@Nullable BlockGetter getter, @Nullable BlockPos pos) {
        GraftEntry ge = getGraft(getter, pos);
        return ge != null ? ge.graftMask() : 0;
    }

    public static boolean hasGraftFlag(@Nullable BlockGetter getter, @Nullable BlockPos pos, int graftFlag) {
        return (getGraftMask(getter, pos) & graftFlag) != 0;
    }

    public static boolean hasAnyGraftInLevel(@Nullable Level level, int graftFlag) {
        if (level == null || graftFlag == 0) {
            return false;
        }
        if (level instanceof ServerLevel sl) {
            int[] counts = SERVER_GRAFT_FLAG_COUNTS.get(sl.dimension());
            if (counts == null) {
                return false;
            }
            int bits = graftFlag;
            while (bits != 0) {
                int bit = Integer.numberOfTrailingZeros(bits);
                if (bit < counts.length && counts[bit] > 0) {
                    return true;
                }
                bits &= (bits - 1);
            }
            return false;
        }
        if (level.isClientSide && !CLIENT_GRAFT_MAP.isEmpty()) {
            int bits = graftFlag;
            while (bits != 0) {
                int bit = Integer.numberOfTrailingZeros(bits);
                if (bit < CLIENT_GRAFT_FLAG_COUNTS.length && CLIENT_GRAFT_FLAG_COUNTS[bit] > 0) {
                    return true;
                }
                bits &= (bits - 1);
            }
        }
        return false;
    }

    public static float getGraftedHardness(@Nullable BlockGetter getter, @Nullable BlockPos pos) {
        GraftEntry ge = getGraft(getter, pos);
        return ge != null ? ge.hardness() : 1.5f;
    }

    public static int getGraftedLightByPackedPos(long packedPos) {
        return getGraftedLightByPackedPos(null, packedPos);
    }

    public static int getGraftedLightByPackedPos(@Nullable BlockGetter level, long packedPos) {
        level = unwrapServerLevel(level);
        if (level instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, GraftEntry> dimMap = SERVER_GRAFT_MAP.get(sl.dimension());
            GraftEntry ge = dimMap != null ? dimMap.get(packedPos) : null;
            return (ge != null && (ge.graftMask() & GRAFT_LIGHT) != 0) ? ge.light() : 0;
        }
        if (isClientLookupContext(level)) {
            GraftEntry cge = CLIENT_GRAFT_MAP.isEmpty() ? null : CLIENT_GRAFT_MAP.get(packedPos);
            return (cge != null && (cge.graftMask() & GRAFT_LIGHT) != 0) ? cge.light() : 0;
        }
        if ((level == null || (!(level instanceof Level) && SERVER_GRAFT_MAP.size() == 1)) && !SERVER_GRAFT_MAP.isEmpty()) {
            for (ConcurrentHashMap<Long, GraftEntry> dimMap : SERVER_GRAFT_MAP.values()) {
                GraftEntry ge = dimMap.get(packedPos);
                if (ge != null && (ge.graftMask() & GRAFT_LIGHT) != 0) {
                    return ge.light();
                }
            }
        }
        return 0;
    }

    private static void updateBlockLightAndSky(ServerLevel level, BlockPos pos) {
        if (level.isInWorldBounds(pos) && level.isLoaded(pos)) {
            var chunk = level.getChunkAt(pos);
            // Replacement light engines can omit the vanilla sky height map.
            var sky = chunk.getSkyLightSources();
            if (sky != null) sky.update(level, pos.getX() & 15, pos.getY(), pos.getZ() & 15);
        }
        level.getChunkSource().getLightEngine().checkBlock(pos);
    }

    static void syncBlockEntryToClients(ServerLevel level, BlockPos pos, int mask, @Nullable GraftEntry ge) {
        int gm = ge != null ? ge.graftMask() : 0;
        float gh = ge != null ? ge.hardness() : 1.5f;
        int gl = ge != null ? ge.light() : 0;
        String gc = ge != null ? ge.cropBlockId() : "";
        int fl = ge != null ? ge.flowLevel() : 0;
        SyncBlockSeverPacket pkt = new SyncBlockSeverPacket(pos, mask, gm, gh, gl, gc, fl,
                level.dimension().location().toString()).withAmbience(level);
        if (level.isLoaded(pos)) {
            PacketDistributor.sendToPlayersTrackingChunk(level,new net.minecraft.world.level.ChunkPos(pos),ModNetwork.CHANNEL.wrap(pkt));
        } else {
            PacketDistributor.sendToPlayersInDimension(level,ModNetwork.CHANNEL.wrap( pkt));
        }
    }

    public static void applyBlockGraft(ServerLevel level, BlockPos pos, int graftFlag, float hardness, int light) {
        applyBlockGraft(level, pos, graftFlag, hardness, light, "", -1);
    }

    public static void applyBlockGraft(ServerLevel level, BlockPos pos, int graftFlag, float hardness, int light, String cropBlockId) {
        applyBlockGraft(level, pos, graftFlag, hardness, light, cropBlockId, -1);
    }

    public static void applyBlockGraft(ServerLevel level, BlockPos pos, int graftFlag, float hardness, int light, String cropBlockId, int explicitFlowLevel) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        GraftEntry prev = data.getGraft(pos);
        int nextMask = (prev != null ? prev.graftMask() : 0) | graftFlag;
        if ((graftFlag & GRAFT_TRANSPARENT) != 0) nextMask &= ~GRAFT_OPAQUE;
        if ((graftFlag & GRAFT_OPAQUE) != 0) nextMask &= ~GRAFT_TRANSPARENT;
        if ((graftFlag & GRAFT_NO_COLLISION) != 0) nextMask &= ~GRAFT_SOLID_COLLISION;
        if ((graftFlag & GRAFT_SOLID_COLLISION) != 0) nextMask &= ~GRAFT_NO_COLLISION;
        float nextHardness = (graftFlag & GRAFT_HARDNESS) != 0 ? hardness : (prev != null ? prev.hardness() : 1.5f);
        int nextLight = (graftFlag & GRAFT_LIGHT) != 0 ? light : (prev != null ? prev.light() : 0);
        String nextCrop = (graftFlag & GRAFT_PLANT_GROWTH) != 0 && cropBlockId != null && !cropBlockId.isEmpty()
                ? cropBlockId : (prev != null ? prev.cropBlockId() : "");
        int nextFlow = explicitFlowLevel >= 0 ? Math.max(0, Math.min(8, explicitFlowLevel))
                : (prev != null && prev.flowLevel() > 0 ? prev.flowLevel()
                : ((nextMask & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) != 0 ? 8 : 0));
        GraftEntry next = new GraftEntry(nextMask, nextHardness, nextLight, nextCrop, nextFlow);
        data.setGraft(pos, next);
        syncBlockEntryToClients(level, pos, data.getMask(pos), next);
        updateBlockLightAndSky(level, pos);
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, 3);
        if ((graftFlag & GRAFT_REDSTONE) != 0) {
            level.updateNeighborsAt(pos, state.getBlock());
        }
    }

    public static void clearSpecificGraftFlag(ServerLevel level, BlockPos pos, int flagToClear) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        GraftEntry prev = data.getGraft(pos);
        if (prev == null || (prev.graftMask() & flagToClear) == 0) {
            return;
        }
        int nextMask = prev.graftMask() & ~flagToClear;
        GraftEntry next = nextMask == 0 ? null : new GraftEntry(nextMask, prev.hardness(), prev.light(), prev.cropBlockId(), prev.flowLevel());
        data.setGraft(pos, next);
        syncBlockEntryToClients(level, pos, data.getMask(pos), next);
        if (level.isLoaded(pos)) {
            updateBlockLightAndSky(level, pos);
            BlockState state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    public static void updateFlowLevel(ServerLevel level, BlockPos pos, int flowLevel) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        GraftEntry prev = data.getGraft(pos);
        if (prev == null) {
            return;
        }
        int clamped = Math.max(0, Math.min(8, flowLevel));
        if (prev.flowLevel() == clamped) {
            return;
        }
        GraftEntry next = new GraftEntry(prev.graftMask(), prev.hardness(), prev.light(), prev.cropBlockId(), clamped);
        data.setGraft(pos, next);
        syncBlockEntryToClients(level, pos, data.getMask(pos), next);
    }

    public static int getDynamicLightByPackedPos(long packedPos) {
        return getDynamicLightByPackedPos(null, packedPos);
    }

    public static int getDynamicLightByPackedPos(@Nullable BlockGetter level, long packedPos) {
        if (DYNAMIC_LIGHT_POS.isEmpty()) {
            return 0;
        }
        if (level instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, ConcurrentHashMap<UUID, Integer>> dimMap = DYNAMIC_LIGHT_POS.get(sl.dimension());
            ConcurrentHashMap<UUID, Integer> holders = dimMap != null ? dimMap.get(packedPos) : null;
            int best = 0;
            if (holders != null && !holders.isEmpty()) {
                for (int lv : holders.values()) {
                    if (lv > best) {
                        best = lv;
                    }
                }
            }
            return best;
        }
        if (isClientLookupContext(level)) {
            return 0;
        }
        int best = 0;
        for (ConcurrentHashMap<Long, ConcurrentHashMap<UUID, Integer>> dimMap : DYNAMIC_LIGHT_POS.values()) {
            ConcurrentHashMap<UUID, Integer> holders = dimMap.get(packedPos);
            if (holders != null && !holders.isEmpty()) {
                for (int lv : holders.values()) {
                    if (lv > best) {
                        best = lv;
                    }
                }
            }
        }
        return best;
    }

    public static boolean isDynamicRedstonePos(@Nullable BlockPos pos) {
        return isDynamicRedstonePos(null, pos);
    }

    public static boolean isDynamicRedstonePos(@Nullable BlockGetter getter, @Nullable BlockPos pos) {
        if (pos == null) {
            return false;
        }
        long key = pos.asLong();
        if (!DIRECT_REDSTONE_POS.isEmpty()) {
            if (getter instanceof ServerLevel sl) {
                ConcurrentHashMap<Long, Integer> dMap = DIRECT_REDSTONE_POS.get(sl.dimension());
                if (dMap != null && dMap.containsKey(key)) {
                    return true;
                }
            } else if (!isClientLookupContext(getter)) {
                for (ConcurrentHashMap<Long, Integer> dMap : DIRECT_REDSTONE_POS.values()) {
                    if (dMap.containsKey(key)) {
                        return true;
                    }
                }
            }
        }
        if (DYNAMIC_REDSTONE_POS.isEmpty()) {
            return false;
        }
        if (getter instanceof ServerLevel sl) {
            ConcurrentHashMap<Long, Set<UUID>> dimMap = DYNAMIC_REDSTONE_POS.get(sl.dimension());
            Set<UUID> holders = dimMap != null ? dimMap.get(key) : null;
            return holders != null && !holders.isEmpty();
        }
        if (isClientLookupContext(getter)) {
            return false;
        }
        for (ConcurrentHashMap<Long, Set<UUID>> dimMap : DYNAMIC_REDSTONE_POS.values()) {
            Set<UUID> holders = dimMap.get(key);
            if (holders != null && !holders.isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public static void setDynamicRedstonePos(ServerLevel level, BlockPos pos, boolean active) {
        long key = pos.asLong();
        ResourceKey<Level> dim = level.dimension();
        if (active) {
            ConcurrentHashMap<Long, Integer> dMap = DIRECT_REDSTONE_POS.computeIfAbsent(dim, d -> new ConcurrentHashMap<>());
            if (dMap.put(key, 15) == null) {
                level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
            }
        } else {
            ConcurrentHashMap<Long, Integer> dMap = DIRECT_REDSTONE_POS.get(dim);
            if (dMap != null && dMap.remove(key) != null) {
                if (dMap.isEmpty()) {
                    DIRECT_REDSTONE_POS.remove(dim, dMap);
                }
                level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
            }
        }
    }

    private static void removeEntityDynamicLightAt(ServerLevel currentLevel, ResourceKey<Level> prevDim, long prevPacked, UUID entityId) {
        ConcurrentHashMap<Long, ConcurrentHashMap<UUID, Integer>> dimMap = DYNAMIC_LIGHT_POS.get(prevDim);
        if (dimMap != null) {
            ConcurrentHashMap<UUID, Integer> holders = dimMap.get(prevPacked);
            if (holders != null && holders.remove(entityId) != null) {
                if (holders.isEmpty()) {
                    dimMap.remove(prevPacked, holders);
                }
                if (dimMap.isEmpty()) {
                    DYNAMIC_LIGHT_POS.remove(prevDim, dimMap);
                }
                ServerLevel targetLevel = prevDim.equals(currentLevel.dimension())
                        ? currentLevel
                        : (currentLevel.getServer() != null ? currentLevel.getServer().getLevel(prevDim) : null);
                if (targetLevel != null) {
                    targetLevel.getChunkSource().getLightEngine().checkBlock(BlockPos.of(prevPacked));
                }
            }
        }
    }

    private static void setEntityDynamicRedstoneAt(ServerLevel currentLevel, ResourceKey<Level> dim, long packed, UUID entityId, boolean active) {
        if (active) {
            ConcurrentHashMap<Long, Set<UUID>> dimMap = DYNAMIC_REDSTONE_POS.computeIfAbsent(dim, d -> new ConcurrentHashMap<>());
            Set<UUID> holders = dimMap.computeIfAbsent(packed, p -> ConcurrentHashMap.newKeySet());
            boolean wasEmpty = holders.isEmpty();
            holders.add(entityId);
            if (wasEmpty) {
                BlockPos bp = BlockPos.of(packed);
                if (currentLevel.isLoaded(bp)) {
                    currentLevel.updateNeighborsAt(bp, currentLevel.getBlockState(bp).getBlock());
                }
            }
        } else {
            ConcurrentHashMap<Long, Set<UUID>> dimMap = DYNAMIC_REDSTONE_POS.get(dim);
            if (dimMap != null) {
                Set<UUID> holders = dimMap.get(packed);
                if (holders != null && holders.remove(entityId) && holders.isEmpty()) {
                    dimMap.remove(packed, holders);
                    if (dimMap.isEmpty()) {
                        DYNAMIC_REDSTONE_POS.remove(dim, dimMap);
                    }
                    ServerLevel targetLevel = dim.equals(currentLevel.dimension())
                            ? currentLevel
                            : (currentLevel.getServer() != null ? currentLevel.getServer().getLevel(dim) : null);
                    if (targetLevel != null) {
                        BlockPos bp = BlockPos.of(packed);
                        if (targetLevel.isLoaded(bp)) {
                            targetLevel.updateNeighborsAt(bp, targetLevel.getBlockState(bp).getBlock());
                        }
                    }
                }
            }
        }
    }

    public static void updateEntityDynamicLight(ServerLevel level, LivingEntity entity, int lightLevel) {
        DimLightState prev = ENTITY_LAST_LIGHT.get(entity);
        ResourceKey<Level> dim = level.dimension();
        long cur = entity.blockPosition().asLong();
        UUID id = entity.getUUID();
        if (lightLevel <= 0 || !entity.isAlive()) {
            if (prev != null) {
                ENTITY_LAST_LIGHT.remove(entity);
                removeEntityDynamicLightAt(level, prev.dim(), prev.packedPos(), id);
            }
            return;
        }
        if (prev != null && prev.dim().equals(dim) && prev.packedPos() == cur && prev.lightLevel() == lightLevel) {
            return;
        }
        if (prev != null && (!prev.dim().equals(dim) || prev.packedPos() != cur)) {
            removeEntityDynamicLightAt(level, prev.dim(), prev.packedPos(), id);
        }
        ENTITY_LAST_LIGHT.put(entity, new DimLightState(dim, cur, lightLevel));
        DYNAMIC_LIGHT_POS.computeIfAbsent(dim, d -> new ConcurrentHashMap<>())
                .computeIfAbsent(cur, p -> new ConcurrentHashMap<>())
                .put(id, lightLevel);
        level.getChunkSource().getLightEngine().checkBlock(BlockPos.of(cur));
    }

    public static void updateEntityDynamicRedstone(ServerLevel level, LivingEntity entity, boolean active) {
        // A pulse powers the dust itself. The mobile source must not leak through its off state.
        if (entity.getVehicle() instanceof com.abovethememe.entity.WirePulseEntity) active=false;
        DimPosState prev = ENTITY_LAST_REDSTONE.get(entity);
        ResourceKey<Level> dim = level.dimension();
        long cur = entity.blockPosition().asLong();
        UUID id = entity.getUUID();
        if (!active || !entity.isAlive()) {
            if (prev != null) {
                ENTITY_LAST_REDSTONE.remove(entity);
                setEntityDynamicRedstoneAt(level, prev.dim(), prev.packedPos(), id, false);
            }
            return;
        }
        if (prev != null && prev.dim().equals(dim) && prev.packedPos() == cur) {
            return;
        }
        if (prev != null) {
            setEntityDynamicRedstoneAt(level, prev.dim(), prev.packedPos(), id, false);
        }
        ENTITY_LAST_REDSTONE.put(entity, new DimPosState(dim, cur));
        setEntityDynamicRedstoneAt(level, dim, cur, id, true);
    }

    @Nullable
    public static BlockPos getBedPartnerPos(BlockState state, BlockPos pos) {
        if (state.getBlock() instanceof BedBlock && state.hasProperty(BedBlock.PART)) {
            return pos.relative(BedBlock.getConnectedDirection(state));
        }
        return null;
    }

    public static void setBlockFlag(ServerLevel level, BlockPos pos, int flag) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        int next = data.getMask(pos) | flag;
        data.setMask(pos, next);
        syncBlockEntryToClients(level, pos, next, data.getGraft(pos));
        updateBlockLightAndSky(level, pos);
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, 3);
    }

    public static void clearSpecificBlockFlag(ServerLevel level, BlockPos pos, int flagToClear) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        int prev = data.getMask(pos);
        if ((prev & flagToClear) == 0) {
            return;
        }
        int next = prev & ~flagToClear;
        data.setMask(pos, next);
        syncBlockEntryToClients(level, pos, next, data.getGraft(pos));
        if ((flagToClear & BLOCK_UI) != 0) MachineAutomation.changed(level,pos);
        if (level.isLoaded(pos)) {
            updateBlockLightAndSky(level, pos);
            BlockState state = level.getBlockState(pos);
            level.sendBlockUpdated(pos, state, state, 3);
        }
    }

    public static void setBlockMaskAndGraft(ServerLevel level, BlockPos pos, int addMaskFlags, int addGraftFlags,
                                            float hardness, int light, @Nullable String cropBlockId, int explicitFlowLevel) {
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        int nextMask = data.getMask(pos) | addMaskFlags;
        if (addMaskFlags != 0) {
            data.setMask(pos, nextMask);
        }
        GraftEntry prev = data.getGraft(pos);
        int nextGraftMask = (prev != null ? prev.graftMask() : 0) | addGraftFlags;
        float nextHardness = (addGraftFlags & GRAFT_HARDNESS) != 0 ? hardness : (prev != null ? prev.hardness() : 1.5f);
        int nextLight = (addGraftFlags & GRAFT_LIGHT) != 0 ? light : (prev != null ? prev.light() : 0);
        String nextCrop = (addGraftFlags & GRAFT_PLANT_GROWTH) != 0 && cropBlockId != null && !cropBlockId.isEmpty()
                ? cropBlockId : (prev != null ? prev.cropBlockId() : "");
        int nextFlow = explicitFlowLevel >= 0 ? Math.max(0, Math.min(8, explicitFlowLevel))
                : (prev != null && prev.flowLevel() > 0 ? prev.flowLevel()
                : ((nextGraftMask & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) != 0 ? 8 : 0));
        GraftEntry nextGraft = nextGraftMask != 0 ? new GraftEntry(nextGraftMask, nextHardness, nextLight, nextCrop, nextFlow) : prev;
        if (nextGraft != null) {
            data.setGraft(pos, nextGraft);
        }
        syncBlockEntryToClients(level, pos, nextMask, nextGraft);
        updateBlockLightAndSky(level, pos);
        BlockState state = level.getBlockState(pos);
        level.sendBlockUpdated(pos, state, state, 3);
        if ((addGraftFlags & GRAFT_REDSTONE) != 0) {
            level.updateNeighborsAt(pos, state.getBlock());
        }
    }

    public static void clearBlockMask(ServerLevel level, BlockPos pos) {
        clearBlockMask(level, pos, false);
    }

    static void clearBlockMask(ServerLevel level, BlockPos pos, boolean keepAbilityUntilRemoved) {
        BlockPos partner = getBedPartnerPos(level.getBlockState(pos), pos);
        clearBlockMaskSingle(level, pos, keepAbilityUntilRemoved);
        if (partner != null && !partner.equals(pos)) clearBlockMaskSingle(level, partner, false);
    }

    static void clearBlockMaskSingle(ServerLevel level, BlockPos pos, boolean keepAbilityUntilRemoved) {
        long packed = pos.asLong();
        ConcurrentHashMap<Long, Long> fsMap = FLOW_SOURCE_OF_CLONE.get(level.dimension());
        if (fsMap != null) {
            fsMap.remove(packed);
        }
        ConcurrentHashMap<Long, Integer> stepMap = FLOW_REMAINING_STEPS.get(level.dimension());
        if (stepMap != null) {
            stepMap.remove(packed);
        }
        BlockSeverSavedData data = BlockSeverSavedData.get(level);
        data.setFlowSource(packed, null);
        data.setFlowStep(packed, 0);
        setBlockGravityKind(level, pos, "");
        setBlockSoundTrap(level, pos, "");
        setBlockEdibleData(level, pos, null);
        WorldConceptSavedData.onBlockRemovedOrCleared(level, pos);
        WorldConceptHandler.clearClimateCooldown(level, packed);
        boolean hadMask = data.getMask(pos) != 0;
        boolean hadGraft = data.getGraft(pos) != null;
        if (hadMask || hadGraft) {
            data.setMask(pos, 0);
            // The break event may still be cancelled. Only an actual replacement can refund a cake.
            int keep = keepAbilityUntilRemoved ? GRAFT_ABILITY : 0;
            if (hadGraft) keep |= data.getGraft(pos).graftMask() & (GRAFT_LAST_BREATH | GRAFT_MINING_EXCEPTION);
            GraftEntry retained = keep != 0 ? new GraftEntry(keep, 1.5f, 0) : null;
            data.setGraft(pos, retained);
            syncBlockEntryToClients(level, pos, 0, retained);
            updateBlockLightAndSky(level, pos);
            level.updateNeighborsAt(pos, level.getBlockState(pos).getBlock());
        }
    }

    // A mounted virtual inventory belongs to the machine, never to the underlying host.
    private static @Nullable BlockEntity physicalEntity(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).hasBlockEntity() ? level.getChunkAt(pos).getBlockEntity(pos) : null;
    }

    public static String detectBlockSpecialKind(ServerLevel level, BlockPos pos, BlockState state) {
        BlockEntity be = physicalEntity(level,pos);
        if (be != null) {
            var energyOpt = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK);
            if (energyOpt.isPresent()) {
                return "energy_gen";
            }
        }
        Block block = state.getBlock();
        if (block instanceof CampfireBlock) {
            return state.hasProperty(CampfireBlock.LIT) && state.getValue(CampfireBlock.LIT) ? "magma" : "";
        }
        if (be instanceof Container && !(block instanceof AbstractFurnaceBlock)
                && !(block instanceof HopperBlock) && !(block instanceof DispenserBlock)) {
            return "chest";
        }
        return detectBlockSpecialKindFromBlock(block);
    }

    public static String detectBlockSpecialKindFromBlock(Block block) {
        if (block == null || block == Blocks.AIR) {
            return "";
        }
        BlockState state = block.defaultBlockState();
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
        String path = id != null ? id.getPath().toLowerCase(Locale.ROOT) : "";

        if (block instanceof net.minecraft.world.level.block.LiquidBlock || block instanceof BaseFireBlock) {
            return "";
        }
        if (block instanceof CakeBlock || block instanceof SweetBerryBushBlock
                || block instanceof BeehiveBlock || block == Blocks.MELON
                || block instanceof PumpkinBlock
                || path.contains("cake") || path.contains("pie") || path.contains("cheese")
                || path.contains("berry") || path.contains("melon")) {
            return "edible_block";
        }
        if (block instanceof CropBlock || block instanceof SaplingBlock || block instanceof SugarCaneBlock
                || block instanceof CactusBlock || block instanceof BambooStalkBlock || block instanceof NetherWartBlock
                || block instanceof CocoaBlock || block instanceof MushroomBlock
                || block instanceof SweetBerryBushBlock || block instanceof net.minecraft.world.level.block.StemBlock
                || block instanceof BushBlock
                || block instanceof net.minecraft.world.level.block.TallGrassBlock
                || block instanceof net.minecraft.world.level.block.FlowerBlock
                || block instanceof net.minecraft.world.level.block.DoublePlantBlock
                || (block instanceof BonemealableBlock
                && !(block instanceof net.minecraft.world.level.block.GrassBlock)
                && !(block instanceof net.minecraft.world.level.block.NyliumBlock))) {
            return "plant_growth";
        }
        if (block instanceof TntBlock || block instanceof RespawnAnchorBlock || path.contains("tnt")) {
            return "tnt";
        }
        if (block instanceof EnderChestBlock || path.contains("ender_chest")) {
            return "ender_chest";
        }
        if (block instanceof ChestBlock || block instanceof BarrelBlock || block instanceof ShulkerBoxBlock) {
            return "chest";
        }
        if (block instanceof CraftingTableBlock) {
            return "crafting_table";
        }
        if (block instanceof AnvilBlock) {
            return "anvil";
        }
        if (block instanceof StonecutterBlock) {
            return "stonecutter";
        }
        if (block instanceof EnchantingTableBlock) {
            return "enchanting_table";
        }
        if (block instanceof GrindstoneBlock) {
            return "grindstone";
        }
        if (block instanceof LoomBlock) {
            return "loom";
        }
        if (block instanceof AbstractFurnaceBlock) {
            return "furnace";
        }
        if (block instanceof HopperBlock) {
            return "hopper";
        }
        if (block instanceof DispenserBlock || block instanceof DropperBlock) {
            return "dispenser";
        }
        if (block instanceof BedBlock) {
            return "bed";
        }
        if (block instanceof SpongeBlock) {
            return "sponge";
        }
        if (block instanceof BeaconBlock || block instanceof ConduitBlock) {
            return "beacon";
        }
        if (block instanceof NoteBlock || block instanceof JukeboxBlock) {
            return "note_block";
        }
        if (block instanceof BellBlock) {
            return "bell";
        }
        if (block instanceof NetherPortalBlock || block instanceof EndPortalBlock || block instanceof EndGatewayBlock) {
            return "portal";
        }
        if (state.isSignalSource()
                || block instanceof net.minecraft.world.level.block.PoweredBlock
                || block instanceof net.minecraft.world.level.block.RedstoneTorchBlock
                || block instanceof net.minecraft.world.level.block.LeverBlock
                || block instanceof net.minecraft.world.level.block.ButtonBlock
                || block instanceof net.minecraft.world.level.block.PressurePlateBlock
                || block instanceof net.minecraft.world.level.block.WeightedPressurePlateBlock
                || block instanceof net.minecraft.world.level.block.DaylightDetectorBlock
                || block instanceof net.minecraft.world.level.block.ObserverBlock
                || block instanceof net.minecraft.world.level.block.TargetBlock
                || block instanceof net.minecraft.world.level.block.SculkSensorBlock
                || block instanceof net.minecraft.world.level.block.TripWireHookBlock
                || block instanceof net.minecraft.world.level.block.LecternBlock
                || block instanceof net.minecraft.world.level.block.TrappedChestBlock
                || block instanceof LightningRodBlock
                || path.contains("redstone") || path.contains("repeater") || path.contains("comparator")) {
            return "redstone";
        }
        if (block instanceof LightningRodBlock
                || path.contains("generator") || path.contains("solar")
                || path.contains("reactor") || path.contains("energy")) {
            return "energy_gen";
        }
        if (block instanceof IceBlock || state.is(BlockTags.ICE) || "ice".equals(path) || path.endsWith("_ice")) {
            return "ice";
        }
        if (block instanceof HoneyBlock) {
            return "honey";
        }
        if (block instanceof SlimeBlock || path.contains("slime")) {
            return "slime";
        }
        if (block instanceof WebBlock || path.contains("cobweb")) {
            return "cobweb";
        }
        if (block instanceof LadderBlock || block instanceof VineBlock || block instanceof ScaffoldingBlock) {
            return "ladder";
        }
        if (block instanceof SoulSandBlock || state.is(Blocks.SOUL_SOIL)) {
            return "soul_sand";
        }
        if (block instanceof MagmaBlock || block instanceof CampfireBlock) {
            return "magma";
        }
        return "";
    }

    public static List<OpenTraitSeverScreenPacket.TraitEntry> collectBlockEntries(ServerLevel level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        FluidState fluid = level.getFluidState(pos);
        int mask = BlockSeverSavedData.get(level).getMask(pos);
        List<OpenTraitSeverScreenPacket.TraitEntry> entries = new ArrayList<>();
        if (hasGraftFlag(level, pos, GRAFT_ABILITY)) {
            BlockSeverSavedData.get(level).abilities.describe(level, pos, entries);
        }
        var mounted = BlockUiGraftManager.getServerGraft(level,pos);
        if (mounted != null) entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_RECOVER_ABILITY, "machine:" + mounted.mountId,
                "[取回机器] " + mounted.sourceDisplayName,
                mounted.returnable ? "连同库存、配方进度与朝向一起切回纸上。生存模式挖下宿主也能取回整机。"
                        : "创造模式安装。卸下时只返还内容物，不返还机器纸。", false));
        IngredientPower.describeBlock(level,pos,entries);
        BlockPhysicalTraits.describe(level,pos,entries);
        BlockEssence.append(entries, state, mask, level, pos);

        MinedEntityBlockEntity minedBe = (physicalEntity(level,pos) instanceof MinedEntityBlockEntity me) ? me : null;
        if (minedBe != null) {
            boolean isMobStatue = !"minecraft:player".equals(minedBe.getEntityType()) && !minedBe.getEntityType().isEmpty();
            boolean isLivePlayer = !isMobStatue && PlayerBlockCaptivityManager.isLiveCapturedPlayerBlock(level, minedBe);
            if (isMobStatue || isLivePlayer) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_UNBLOCK_ENTITY, "unblock_entity",
                        isLivePlayer
                                ? "[方块化特性] 解除玩家「" + minedBe.getEntityName() + "」的方块形态"
                                : "[方块化特性] 解除「" + minedBe.getEntityName() + "」的方块形态",
                        isLivePlayer
                                ? "切掉他的『方块特性』，回收材质硬度纸并立即释放玩家恢复人形！"
                                : "切掉它的『方块特性』，回收材质硬度纸并立即将其恢复为活体生物！",
                        false
                ));
            } else {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_UNBLOCK_ENTITY, "unblock_player",
                        "[方块化特性] 剥离「" + minedBe.getEntityName() + "」的材质硬度",
                        "切下雕像的材质硬度概念纸（" + minedBe.getMimicBlockId() + "）",
                        (mask & BLOCK_UNBLOCK_ENTITY) != 0
                ));
            }
        }

        var nativeFluid=FluidBody.source(fluid.getType());
        if (nativeFluid!=null) {
            if (fluid.isSource() && state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock
                    && !state.hasBlockEntity() && (mask & BLOCK_FLOW_CLONE)==0) {
                String key=FluidBody.key(nativeFluid);
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT,BLOCK_FLOW,key,
                        "[流体化身] "+FluidBody.name(key),"抽走这一格源液\n"+FluidBody.hint(key),false));
            }
        } else if (!fluid.isEmpty() && (fluid.is(FluidTags.WATER) || fluid.is(FluidTags.LAVA))) {
            boolean isLava = fluid.is(FluidTags.LAVA);
            String flowKey = isLava ? "fluid_flow_lava" : "fluid_flow_water";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_FLOW, flowKey,
                    isLava ? "[流体法则] 岩浆的可流动性 (Lava Fluidity)" : "[流体法则] 水的可流动性 (Water Fluidity)",
                    isLava ? "切下即令岩浆凝固静止不再流淌；贴给生物使其物理化作可舀起熔岩，潜行右键方块可令方块流淌！"
                            : "切下即令水流凝固静止不再流淌；贴给生物使其物理液化可水桶舀起，潜行右键方块可令方块流淌！",
                    (mask & BLOCK_FLOW) != 0
            ));
            if (isLava) {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_BURN, "lava_burn",
                        "[流体法则] 岩浆高温灼伤性 (Lava Burn)",
                        "切下后泡在岩浆中不再掉血着火！潜行右键贴给水或普通方块可使其变成滚烫灼人的开水池/炽热块！",
                        (mask & BLOCK_BURN) != 0
                ));
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_LAVA_DESTROY_ITEMS, "lava_destroy_items",
                        "[流体法则] 岩浆烧毁掉落物 (Lava Incineration)",
                        "切下后物品掉进此岩浆不再被烧毁！可赋予物品防火耐岩浆特性",
                        (mask & BLOCK_LAVA_DESTROY_ITEMS) != 0
                ));
            } else {
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_WATER_CUSHION, "water_cushion",
                        "[流体法则] 落水免摔缓冲 (Water Cushion)",
                        "切下后高空落入此水不再重置摔落伤害（会直接摔伤）！贴给实体方块或自己可落地免摔！",
                        (mask & BLOCK_WATER_CUSHION) != 0
                ));
                entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                        OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_WATER_EXTINGUISH, "water_extinguish",
                        "[流体法则] 水的灭火性 (Water Extinguish)",
                        "切下后跳入此水无法熄灭身上火焰；贴给任意方块可作自动灭火淋浴块！",
                        (mask & BLOCK_WATER_EXTINGUISH) != 0
                ));
            }
            String bio = isLava ? NativeMobMechanicEngine.BIO_LAVA_WALK : NativeMobMechanicEngine.BIO_WATER_WALK;
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_FLUID, bio,
                    NativeMobMechanicEngine.describeBioPassiveTitle(bio),
                    NativeMobMechanicEngine.describeBioPassiveDetail(bio),
                    (mask & BLOCK_FLUID) != 0
            ));
        }

        if (state.getBlock() instanceof BaseFireBlock) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_FLOW, "fluid_flow_fire",
                    "[火焰法则] 火的可流动性与蔓延 (Fire Fluidity)",
                    "切下即令火焰静止凝固、不蔓延不熄灭；潜行右键贴给任意方块可令方块向四周蔓延烈焰！",
                    (mask & BLOCK_FLOW) != 0
            ));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_BURN, "fire_burn",
                    "[火焰法则] 火焰点燃灼伤性 (Cold Fire)",
                    "切下后火焰变成不烫人不引燃的『冷火』；潜行右键贴给水或普通方块可使其变得炽热烫人！",
                    (mask & BLOCK_BURN) != 0
            ));
        }

        if (physicalEntity(level,pos) instanceof SpawnerBlockEntity spawner) {
            CompoundTag spTag = spawner.saveWithoutMetadata(com.abovethememe.port.Port.registries());
            String mobId = "minecraft:zombie";
            if (spTag.contains("SpawnData", Tag.TAG_COMPOUND)) {
                CompoundTag entityTag = spTag.getCompound("SpawnData").getCompound("entity");
                if (entityTag.contains("id")) {
                    mobId = entityTag.getString("id");
                }
            }
            String shortName = mobId.contains(":") ? mobId.substring(mobId.indexOf(':') + 1) : mobId;
            String skillSpec = "summon_ally|" + mobId + "|刷怪笼召唤:" + shortName;
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_SPAWNER, skillSpec,
                    "[刷怪笼核心] 夺取刷怪机制 (" + mobId + ")",
                    "废除该刷怪笼，自己贴用按 G 随时召唤友方「" + shortName + "」",
                    (mask & BLOCK_SPAWNER) != 0
            ));
        }

        if (BlockUiGraftManager.hasUiOrInteractiveFunction(level, pos, state) || (mask & BLOCK_UI) != 0) {
            boolean linked = MachineWait.attached(level.getBlockEntity(pos));
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_UI, "ui_graft",
                    "[方块UI/交互核心] 机器、库存与界面",
                    linked ? "请先把整张等待纸接回原漏斗，或从酿造台取回后段。"
                            : "潜行右键安装。已有交互的方块，空手潜行右键顶面打开。",
                    linked || (mask & BLOCK_UI) != 0
            ));
        }

        BlockState effectiveState = minedBe != null ? EntityBlockMiningHandler.resolveMimicState(minedBe.getMimicBlockId()) : state;
        float hardness = effectiveState.getBlock().defaultDestroyTime();
        if (fluid.isEmpty() || minedBe != null || (mask & BLOCK_HARDNESS) != 0) {
            String hardDesc = hardness < 0
                    ? "基岩级不可破坏 → 贴身免死破；其他硬度贴用可被工具挖出自身形状方块！"
                    : String.format(Locale.ROOT, "真实硬度 %.1f → 贴身可按工具速率被挖掘并掉落实体形状方块", hardness);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_HARDNESS, "hardness",
                    "[方块机制] 硬度与抗性 (Hardness)", hardDesc,
                    (mask & BLOCK_HARDNESS) != 0
            ));
        }

        boolean hasColl = !state.getCollisionShape(level, pos).isEmpty();
        boolean customCollision = hasGraftFlag(level,pos,GRAFT_SOLID_COLLISION | GRAFT_NO_COLLISION);
        if (!customCollision && ((mask & BLOCK_COLLISION) != 0 || ((mask & BLOCK_NO_COLLISION) == 0 && hasColl))) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_COLLISION, "collision",
                    "[方块机制] 实体碰撞体 (Solid Collision)",
                    "切下使原方块失去碰撞体变虚化可穿行；得到的「实体碰撞体」纸贴给水/花/草等无碰撞方块可将其固化为实心方块，贴身获抗击退护甲！",
                    (mask & BLOCK_COLLISION) != 0
            ));
        } else if (!customCollision && ((mask & BLOCK_NO_COLLISION) != 0 || ((mask & BLOCK_COLLISION) == 0 && !state.isAir() && !hasColl))) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_NO_COLLISION, "no_collision",
                    "[方块机制] 无碰撞穿透性 (No-Collision / Phase)",
                    "切下使该无碰撞方块当场固化为实心方块；得到的「无碰撞穿透性」纸贴给墙体做穿墙暗门，贴身获潜行穿墙相位！",
                    (mask & BLOCK_NO_COLLISION) != 0
            ));
        }

        int light = effectiveState.getLightEmission(level, pos);
        if (light > 0 || (mask & BLOCK_LIGHT) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_LIGHT, "light",
                    "[方块机制] 光照亮度 (" + Math.max(0, light) + ")", "切下熄灭光源；贴身变人形光源，或潜行右键贴给任意方块永久发光！",
                    (mask & BLOCK_LIGHT) != 0
            ));
        }

        float blastRes = effectiveState.getBlock().getExplosionResistance();
        if (((fluid.isEmpty() || minedBe != null) && (blastRes >= 6.0f || hardness < 0)) || (mask & BLOCK_BLAST) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_BLAST, "blast",
                    "[方块机制] 防爆抗性 (" + String.format(Locale.ROOT, "%.0f", blastRes) + ")", "切下可被 TNT 炸毁；贴身免爆，或贴给任意方块防爆！",
                    (mask & BLOCK_BLAST) != 0
            ));
        }

        String specialKind = detectBlockSpecialKind(level, pos, state);
        if ((!specialKind.isEmpty() || (mask & BLOCK_SPECIAL) != 0) && !BlockEssence.replacesAlias(state,specialKind)) {
            String spKind = specialKind.isEmpty() ? "special" : specialKind;
            String spTitle = JsonTraitPaperItem.shortBlockSpecialTitle(spKind);
            if (spTitle == null || spTitle.isEmpty()) {
                spTitle = spKind;
            }
            String spDesc = describeBlockSpecialDetail(spKind);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_SPECIAL, spKind,
                    "[方块机制] " + spTitle, spDesc,
                    (mask & BLOCK_SPECIAL) != 0
            ));
        }

        Block blk = state.getBlock();
        ResourceLocation blkId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(blk);
        String blkPath = blkId != null ? blkId.getPath().toLowerCase(Locale.ROOT) : "";

        // #1 Physical Gravity (FallingBlock / Anvil)
        if (blk instanceof net.minecraft.world.level.block.FallingBlock || (mask & BLOCK_GRAVITY) != 0) {
            String gKey = blk instanceof AnvilBlock ? "gravity:anvil" : "gravity:sand";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_GRAVITY, gKey,
                    blk instanceof AnvilBlock
                            ? "[物理特性 #1] 重压重力下落（铁砧）"
                            : "[物理特性 #1] 物理重力下落（沙砾）",
                    blk instanceof AnvilBlock
                            ? "切下后铁砧悬空不坠落；潜行右键贴给任意方块令其化身下砸重锤铁砧！"
                            : "切下后沙子/砂砾悬空不坠落；潜行右键贴给石头/箱子等方块使其直接受重力垮塌坠落！",
                    (mask & BLOCK_GRAVITY) != 0
            ));
        }

        // #2 Elastic Bounce (SlimeBlock)
        if (blk instanceof SlimeBlock || (mask & BLOCK_BOUNCE) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_BOUNCE, "bounce_slime",
                    "[物理特性 #2] 史莱姆弹性回弹 (Bounce)",
                    "切下后史莱姆块不再弹人且正常摔伤；贴给方块高弹起飞，贴给生物打一拳变弹力球！",
                    (mask & BLOCK_BOUNCE) != 0
            ));
        }

        // #3 Slippery Friction (Ice / BlueIce)
        if (blk instanceof IceBlock || state.is(BlockTags.ICE) || blkPath.equals("ice")
                || blkPath.endsWith("_ice") || blkPath.startsWith("ice_") || (mask & BLOCK_SLIPPERY) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_SLIPPERY, "slippery_ice",
                    "[物理特性 #3] 极低摩擦超滑冰面 (Slippery)",
                    "切下后冰面摩擦力变回普通泥土不再打滑；贴给任意道路或生物获得永久溜冰漂移！",
                    (mask & BLOCK_SLIPPERY) != 0
            ));
        }

        // #3 Sticky Adhesion (HoneyBlock / WebBlock)
        if ((blk instanceof HoneyBlock || blk instanceof WebBlock || (mask & BLOCK_STICKY) != 0)
                && !BlockEssence.replacesAlias(state,"sticky_cobweb")) {
            String stKey = blk instanceof HoneyBlock ? "sticky_honey" : "sticky_cobweb";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_STICKY, stKey,
                    blk instanceof HoneyBlock ? "[物理特性 #3] 蜂蜜贴壁粘滞 (Sticky Honey)" : "[物理特性 #3] 蛛网粘滞缠绕 (Sticky Web)",
                    "切下后失去减速/贴壁效果；潜行右键贴给任意方块使其带粘滞陷阱效果！",
                    (mask & BLOCK_STICKY) != 0
            ));
        }

        // #4 Opacity / Transparency
        boolean isGlassLikeTransparent = blk instanceof TransparentBlock || blk instanceof StainedGlassPaneBlock
                || blk instanceof IronBarsBlock || state.is(Tags.Blocks.GLASS_BLOCKS)
                || (!state.isSolidRender(level, pos) && state.isCollisionShapeFullBlock(level, pos));
        if ((mask & BLOCK_OPACITY) != 0 || ((mask & BLOCK_TRANSPARENCY) == 0 && fluid.isEmpty() && state.isSolidRender(level, pos))) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_OPACITY, "block_opacity",
                    "[光学特性 #4] 不透明遮光性 (Opacity)",
                    "切下后该方块失去不透明性变透明透视窗；得到的「不透明遮光性」纸可贴给玻璃等透明块变不透明，或令隐身生物显形！",
                    (mask & BLOCK_OPACITY) != 0
            ));
        } else if ((mask & BLOCK_TRANSPARENCY) != 0
                || ((mask & BLOCK_OPACITY) == 0 && fluid.isEmpty() && !(blk instanceof BaseFireBlock) && isGlassLikeTransparent)) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_TRANSPARENCY, "block_transparency",
                    "[光学特性 #4] 透明透光性 (Transparency)",
                    "切下后玻璃失去透光性变纯白不透明板；得到的「透明透光性」纸可贴给石头/方块变透明透视窗，或贴给生物获得透明之躯！",
                    (mask & BLOCK_TRANSPARENCY) != 0
            ));
        }

        // #5 Explosive Trigger (TNT / Bed / RespawnAnchor)
        if (blk instanceof TntBlock || blk instanceof BedBlock || blk instanceof RespawnAnchorBlock || (mask & BLOCK_EXPLOSIVE) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_EXPLOSIVE, "block_explosive",
                    "[爆破特性 #5] 引爆爆炸法则 (Explosive)",
                    "切下使 TNT 变哑弹、下界床可安睡；潜行右键贴给门/箱子/普通方块，踩踏或互动瞬间引爆！",
                    (mask & BLOCK_EXPLOSIVE) != 0
            ));
        }

        // #8 Paired Portals (NetherPortal / EndPortal / EndGateway)
        if (blk instanceof NetherPortalBlock || blk instanceof EndPortalBlock || blk instanceof EndGatewayBlock || (mask & BLOCK_PORTAL) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_PORTAL, "portal_pair",
                    "[空间法则 #8] 空间折叠任意门对 (Paired Portal)",
                    "切下封闭原传送门；依次潜行右键两块普通方块 A 与 B，即成双向穿梭任意门！",
                    (mask & BLOCK_PORTAL) != 0
            ));
        }

        // #12 Respawn Point Anchor (Bed / RespawnAnchor)
        if (blk instanceof BedBlock || blk instanceof RespawnAnchorBlock || (mask & BLOCK_RESPAWN_ANCHOR) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_RESPAWN_ANCHOR, "respawn_bind",
                    "[复活法则 #12] 活体生物重生锚绑定 (Respawn Anchor)",
                    "切下使该床/锚无法绑定重生点；手持纸张对任意动物/怪物右键，死亡将在它身边复活！",
                    (mask & BLOCK_RESPAWN_ANCHOR) != 0
            ));
        }

        // #13 Sound Emission (NoteBlock / Jukebox / Bell / Sculk Sensor/Shrieker)
        if (!(blk instanceof JukeboxBlock) && (blk instanceof NoteBlock || blk instanceof BellBlock
                || blk instanceof net.minecraft.world.level.block.SculkSensorBlock
                || blk instanceof net.minecraft.world.level.block.SculkShriekerBlock
                || (mask & BLOCK_SOUND_EMIT) != 0)) {
            String sndId = "minecraft:block.note_block.harp";
            if (blk instanceof BellBlock) {
                sndId = "minecraft:block.bell.use";
            } else if (blk instanceof net.minecraft.world.level.block.SculkShriekerBlock) {
                sndId = "minecraft:block.sculk_shrieker.shriek";
            } else if (blk instanceof net.minecraft.world.level.block.SculkSensorBlock) {
                ResourceLocation sculkSnd = net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.getKey(SoundEvents.SCULK_CLICKING);
                sndId = sculkSnd != null ? sculkSnd.toString() : "minecraft:block.sculk_sensor.clicking";
            } else if (blk instanceof NoteBlock && state.hasProperty(NoteBlock.INSTRUMENT)) {
                sndId = state.getValue(NoteBlock.INSTRUMENT).getSoundEvent().unwrapKey()
                        .map(k -> k.location().toString())
                        .orElse("minecraft:block.note_block.harp");
            }
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_SOUND_EMIT, "sound:" + sndId,
                    "[声学法则 #13] 声音发声源 (Sound Emission)",
                    "切下单次声音并静音，互动或踩踏时播放。需要保留音高、振动或共鸣时，请选方块原生特性。两种方式只能选一种。",
                    (mask & (BLOCK_SOUND_EMIT | BlockEssence.MUSIC)) != 0
                            || blk instanceof NoteBlock && BlockInstrumentPower.muted(level,pos,state)
            ));
        }

        // #13 Wool Silence Absorption
        if (state.is(BlockTags.WOOL) || state.is(BlockTags.WOOL_CARPETS) || state.is(Blocks.MOSS_CARPET)
                || (mask & BLOCK_SILENCE) != 0) {
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_SILENCE, "wool_silence",
                    "[声学法则 #13] 寂静消音法则 (Silent Steps)",
                    "切下后羊毛失去吸音能力；得到的「寂静消音法则」纸贴给自己或队友，即可在监守者/幽匿传感器前无声潜行！",
                    (mask & BLOCK_SILENCE) != 0
            ));
        }

        // #9 Climate Carrier Blocks (Magma/Netherrack -> Nether Heat, BlueIce/Snow -> Arctic Cold)
        if (blk instanceof MagmaBlock || state.is(Blocks.NETHERRACK) || blk instanceof SoulSandBlock
                || state.is(Blocks.BLUE_ICE) || state.is(Blocks.PACKED_ICE) || state.is(Blocks.SNOW_BLOCK)
                || state.is(Blocks.POWDER_SNOW) || (mask & BLOCK_CLIMATE) != 0) {
            boolean hot = (blk instanceof MagmaBlock || state.is(Blocks.NETHERRACK) || blk instanceof SoulSandBlock);
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(
                    OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT, BLOCK_CLIMATE, hot ? "climate_nether" : "climate_cold",
                    hot ? "[气候法则 #9] 下界炽热蒸发气候 (Nether Heat)" : "[气候法则 #9] 极寒暴雪冻冰气候 (Arctic Cold)",
                    hot ? "贴给主世界方块/生物，使周围水汽蒸发、下界床可随时引爆！"
                            : "贴给沙漠/草地或生物，令半径内水源冻成冰块并持续降雪！",
                    (mask & BLOCK_CLIMATE) != 0
            ));
        }

        return entries;
    }

    public static boolean severBlockTrait(ServerLevel level, BlockPos pos, int blockFlag, String specialKind, @Nullable ServerPlayer receiver) {
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) return false;
        if (blockFlag==BLOCK_FLOW && (FluidBody.matches(specialKind)
                || FluidBody.source(state.getFluidState().getType())!=null))
            return FluidBody.extract(level,pos,specialKind,receiver);
        if (blockFlag == BLOCK_MATERIAL)
            return specialKind!=null && specialKind.startsWith(IngredientPower.KEY)
                    && IngredientPower.severBlock(level,pos,specialKind,receiver);
        if (blockFlag == BLOCK_RECOVER_ABILITY) {
            if (specialKind != null && specialKind.startsWith("physical:"))
                return BlockPhysicalTraits.recover(level,pos,specialKind,receiver);
            if (receiver != null && specialKind != null && specialKind.startsWith("machine:"))
                return BlockUiGraftManager.recoverMachine(level,pos,specialKind,receiver);
            return specialKind != null && specialKind.startsWith("block_ability:")
                    && BlockSeverSavedData.get(level).abilities.recover(level,pos,specialKind,receiver);
        }
        if ((blockFlag == BLOCK_COLLISION || blockFlag == BLOCK_NO_COLLISION)
                && hasGraftFlag(level,pos,GRAFT_SOLID_COLLISION | GRAFT_NO_COLLISION)) return false;
        if (blockFlag == BLOCK_SOUND_EMIT && (state.getBlock() instanceof JukeboxBlock
                || hasFlag(level,pos,BlockEssence.MUSIC)
                || state.getBlock() instanceof NoteBlock && BlockInstrumentPower.muted(level,pos,state))) return false;
        if ((blockFlag & BlockEssence.MASK) != 0) {
            return BlockEssence.cut(level, pos, blockFlag, specialKind, receiver);
        }
        if (blockFlag == BLOCK_SPECIAL && BlockEssence.replacesAlias(state, detectBlockSpecialKind(level,pos,state))
                || blockFlag == BLOCK_STICKY && BlockEssence.replacesAlias(state,"cobweb")) return false;
        int existing = BlockSeverSavedData.get(level).getMask(pos);
        if (blockFlag == BLOCK_UNBLOCK_ENTITY) {
            if (!(physicalEntity(level,pos) instanceof MinedEntityBlockEntity me)) {
                return false;
            }
            boolean isMobStatue = !"minecraft:player".equals(me.getEntityType()) && !me.getEntityType().isEmpty();
            boolean isLivePlayer = !isMobStatue && PlayerBlockCaptivityManager.isLiveCapturedPlayerBlock(level, me);
            if (!isMobStatue && !isLivePlayer && (existing & BLOCK_UNBLOCK_ENTITY) != 0) {
                return false;
            }
            if (isMobStatue || isLivePlayer) {
                boolean released = MinedEntityBlock.tryReleaseEntity(level, pos, me, receiver);
                if (!released) {
                    return false;
                }
                clearBlockMask(level, pos);
            } else {
                setBlockFlag(level, pos, BLOCK_UNBLOCK_ENTITY | BLOCK_HARDNESS);
            }
            BlockState mimic = EntityBlockMiningHandler.resolveMimicState(me.getMimicBlockId());
            String mimicName = mimic.getBlock().getName().getString();
            ItemStack recoveredPaper = JsonTraitPaperItem.createBlockTraitPaper(
                    ISeveredCapability.TRAIT_BLOCK_HARDNESS, "", mimicName,
                    me.getMimicBlockId(), mimic.getBlock().defaultDestroyTime(), 0);
            if (receiver != null) {
                if (!PaperCargo.storeCut(receiver, recoveredPaper)) {
                    level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, recoveredPaper));
                }
            } else {
                level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, recoveredPaper));
            }
            ConceptSight.sound(level, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.9f, 1.5f);
            return true;
        }
        if ((existing & blockFlag) != 0) {
            return false;
        }
        BlockReturn.Cut cut = new BlockReturn.Cut();
        int affectedCount = 1;
        if ((blockFlag & (BLOCK_FLOW | BLOCK_BURN | BLOCK_WATER_CUSHION | BLOCK_WATER_EXTINGUISH | BLOCK_LAVA_DESTROY_ITEMS | BLOCK_FLUID)) != 0
                && (!level.getFluidState(pos).isEmpty() || state.getBlock() instanceof BaseFireBlock)) {
            affectedCount = propagateConnectedFluidFlag(level, pos, state, cut, blockFlag);
        } else if (blockFlag == BLOCK_PORTAL && (state.getBlock() instanceof NetherPortalBlock
                || state.getBlock() instanceof EndPortalBlock
                || state.getBlock() instanceof EndGatewayBlock)) {
            affectedCount = propagateConnectedPortalFlag(level, pos, state, cut, blockFlag);
        } else {
            int extraFlags = 0;
            String spCheck = (blockFlag == BLOCK_SPECIAL)
                    ? ((specialKind != null && !specialKind.isEmpty()) ? specialKind : detectBlockSpecialKind(level, pos, state))
                    : "";
            if ("slime".equals(spCheck)) {
                extraFlags = BLOCK_BOUNCE;
            } else if ("ice".equals(spCheck)) {
                extraFlags = BLOCK_SLIPPERY;
            } else if ("honey".equals(spCheck) || "cobweb".equals(spCheck)) {
                extraFlags = BLOCK_STICKY;
            } else if ("tnt".equals(spCheck)) {
                extraFlags = BLOCK_EXPLOSIVE;
            }
            if ("portal".equals(spCheck) && (state.getBlock() instanceof NetherPortalBlock
                    || state.getBlock() instanceof EndPortalBlock || state.getBlock() instanceof EndGatewayBlock)) {
                affectedCount = propagateConnectedPortalFlag(level, pos, state, cut, blockFlag | BLOCK_PORTAL);
            } else {
                if (blockFlag != BLOCK_UI) cut.apply(level, pos, blockFlag | extraFlags);
                BlockPos partner = getBedPartnerPos(state, pos);
                if (partner != null && !partner.equals(pos) && level.getBlockState(partner).getBlock() instanceof BedBlock) {
                    cut.apply(level, partner, blockFlag | extraFlags);
                    affectedCount = 2;
                }
            }
        }

        String blockName = state.getBlock().getName().getString();
        ItemStack paper;
        if (blockFlag == BLOCK_FLOW) {
            String flowKey = (specialKind != null && !specialKind.isEmpty()) ? specialKind
                    : (level.getFluidState(pos).is(FluidTags.LAVA) ? "fluid_flow_lava"
                    : (!level.getFluidState(pos).isEmpty() ? "fluid_flow_water" : "fluid_flow_fire"));
            paper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, flowKey, blockName);
        } else if (blockFlag == BLOCK_WATER_CUSHION) {
            paper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "water_cushion", blockName);
        } else if (blockFlag == BLOCK_WATER_EXTINGUISH) {
            paper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "water_extinguish", blockName);
        } else if (blockFlag == BLOCK_BURN) {
            String burnKey = (specialKind != null && !specialKind.isEmpty()) ? specialKind
                    : (level.getFluidState(pos).is(FluidTags.LAVA) ? "lava_burn" : "fire_burn");
            paper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, burnKey, blockName);
        } else if (blockFlag == BLOCK_LAVA_DESTROY_ITEMS) {
            paper = JsonTraitPaperItem.createBlockTraitPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "lava_destroy_items", blockName);
        } else if (blockFlag == BLOCK_FLUID) {
            String bio = (specialKind != null && !specialKind.isEmpty()) ? specialKind
                    : (level.getFluidState(pos).is(FluidTags.LAVA) ? NativeMobMechanicEngine.BIO_LAVA_WALK : NativeMobMechanicEngine.BIO_WATER_WALK);
            paper = JsonTraitPaperItem.createBioPassivePaper(bio, blockName);
        } else if (blockFlag == BLOCK_GRAVITY) {
            String gk = (specialKind != null && !specialKind.isEmpty()) ? specialKind
                    : (state.getBlock() instanceof AnvilBlock ? "gravity:anvil" : "gravity:sand");
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_PHYSICS, gk,
                    "gravity:anvil".equals(gk) ? "重压重力下落（铁砧）" : "物理重力下落（沙砾）", blockName);
        } else if (blockFlag == BLOCK_BOUNCE) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "bounce_slime",
                    "史莱姆弹性回弹 (Bounce)", blockName);
        } else if (blockFlag == BLOCK_SLIPPERY) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "slippery_ice",
                    "极低摩擦超滑冰面 (Slippery)", blockName);
        } else if (blockFlag == BLOCK_STICKY) {
            String sk = (specialKind != null && !specialKind.isEmpty()) ? specialKind
                    : (state.getBlock() instanceof HoneyBlock ? "sticky_honey" : "sticky_cobweb");
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, sk,
                    "sticky_honey".equals(sk) ? "蜂蜜贴壁粘滞 (Sticky Honey)" : "蛛网粘滞缠绕 (Sticky Web)", blockName);
        } else if (blockFlag == BLOCK_OPACITY) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_opaque",
                    "不透明遮光性 (Opacity)", blockName);
        } else if (blockFlag == BLOCK_TRANSPARENCY) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_transparent",
                    "透明透光性 (Transparency)", blockName);
        } else if (blockFlag == BLOCK_EXPLOSIVE) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_explosive",
                    "引爆爆炸法则 (Explosive)", blockName);
        } else if (blockFlag == BLOCK_PORTAL) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "portal_pair",
                    "空间折叠任意门对 (Paired Portal)", blockName);
        } else if (blockFlag == BLOCK_RESPAWN_ANCHOR) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, "respawn_bind",
                    "活体生物重生锚绑定 (Respawn Anchor)", blockName);
        } else if (blockFlag == BLOCK_SOUND_EMIT) {
            String snd = (specialKind != null && specialKind.startsWith("sound:"))
                    ? specialKind.substring(6) : "minecraft:block.note_block.harp";
            paper = JsonTraitPaperItem.createSoundConceptPaper(snd, blockName);
        } else if (blockFlag == BLOCK_COLLISION) {
            clearSpecificGraftFlag(level, pos, GRAFT_SOLID_COLLISION);
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL,
                    "block_solid_collision", "实体碰撞体 (Solid Collision)", blockName);
        } else if (blockFlag == BLOCK_NO_COLLISION) {
            clearSpecificGraftFlag(level, pos, GRAFT_NO_COLLISION);
            ResourceLocation bId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock());
            String blockIdStr = bId != null ? bId.toString() : "minecraft:water";
            paper = JsonTraitPaperItem.createBlockTraitPaper(
                    ISeveredCapability.TRAIT_BLOCK_PHASE, "", blockName, blockIdStr, state.getBlock().defaultDestroyTime(), 0);
        } else if (blockFlag == BLOCK_SILENCE) {
            paper = JsonTraitPaperItem.createGenericConceptPaper(
                    ISeveredCapability.TRAIT_PHYSICS, EntityConceptRulesHandler.BIO_SILENT_FOOTSTEPS,
                    "寂静消音法则 (Silent Steps)", blockName);
        } else if (blockFlag == BLOCK_CLIMATE) {
            String ck = (specialKind != null && !specialKind.isEmpty()) ? specialKind : "climate_cold";
            paper = JsonTraitPaperItem.createGenericConceptPaper(ISeveredCapability.TRAIT_BLOCK_SPECIAL, ck,
                    "climate_nether".equals(ck) ? "下界炽热蒸发气候 (Nether Heat)" : "极寒暴雪冻冰气候 (Arctic Cold)", blockName);
        } else if (blockFlag == BLOCK_SPAWNER) {
            if (physicalEntity(level,pos) instanceof SpawnerBlockEntity spawner) {
                spawner.setEntityId(EntityType.AREA_EFFECT_CLOUD, level.random);
                spawner.setChanged();
                level.sendBlockUpdated(pos, state, state, 3);
            }
            String spec = (specialKind != null && !specialKind.isEmpty()) ? specialKind
                    : "summon_ally|minecraft:zombie|刷怪笼召唤:zombie";
            paper = JsonTraitPaperItem.createNativeSkillPaper(spec, blockName);
        } else if (blockFlag == BLOCK_UI) {
            paper = MachineTransfer.cut(level,pos,state,blockName,existing,cut, sheet -> {
                if (PaperCargo.storeCut(receiver, sheet)) return true;
                return level.addFreshEntity(new ItemEntity(level, pos.getX()+0.5, pos.getY()+1.0, pos.getZ()+0.5, sheet.copy()));
            });
            if (paper.isEmpty()) {
                if (receiver != null) receiver.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "未能完整交付特性纸，已取消切割。请检查容器容量、物品和能量接口。"),true);
                return false;
            }
        } else {
            BlockState effectiveState = state;
            if (blockFlag == BLOCK_HARDNESS && state.getBlock() instanceof MinedEntityBlock
                    && physicalEntity(level,pos) instanceof MinedEntityBlockEntity me) {
                BlockState mimic = EntityBlockMiningHandler.resolveMimicState(me.getMimicBlockId());
                if (!mimic.isAir()) {
                    effectiveState = mimic;
                }
            }
            int playerTraitBit = mapBlockFlagToTraitBit(blockFlag);
            String resolvedKey = blockFlag == BLOCK_SPECIAL
                    ? (specialKind != null && !specialKind.isEmpty() ? specialKind : detectBlockSpecialKind(level, pos, effectiveState))
                    : "";
            ResourceLocation bId = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(effectiveState.getBlock());
            String blockIdStr = bId != null ? bId.toString() : "minecraft:stone";
            float rawHardness = effectiveState.getBlock().defaultDestroyTime();
            String effectiveBlockName = effectiveState == state ? blockName : effectiveState.getBlock().getName().getString();
            int feRate = 0;
            int storedFe = 0;
            if ("energy_gen".equals(resolvedKey)) {
                BlockEntity be = physicalEntity(level,pos);
                feRate = 80;
                if (be != null) {
                    var opt = Port.getCapability(be, net.neoforged.neoforge.capabilities.Capabilities.EnergyStorage.BLOCK);
                    if (opt.isPresent()) {
                        var storage = opt.orElseThrow(IllegalStateException::new);
                        if (storage.getEnergyStored() > 0) {
                            storedFe = Math.min(200_000, storage.getEnergyStored());
                        }
                        if (storage.canExtract() && storage.getEnergyStored() > 0) {
                            int extracted = storage.extractEnergy(Math.min(2000, storedFe), false);
                            if (extracted > 0) {
                                feRate = Math.min(2000, Math.max(20, extracted));
                            }
                        }
                    }
                }
            }
            paper = JsonTraitPaperItem.createBlockTraitPaper(playerTraitBit, resolvedKey, effectiveBlockName, blockIdStr, rawHardness, feRate);
            if ("energy_gen".equals(resolvedKey) && storedFe > 0) {
                StackData.getOrCreateTag(paper).putInt("stored_fe", storedFe);
            }
            if ("beacon".equals(resolvedKey)
                    && physicalEntity(level,pos) instanceof net.minecraft.world.level.block.entity.BeaconBlockEntity beaconBe) {
                CompoundTag bTag = beaconBe.saveWithoutMetadata(com.abovethememe.port.Port.registries());
                CompoundTag pTag = StackData.getOrCreateTag(paper);
                pTag.putInt("beacon_levels", bTag.getInt("Levels"));
                pTag.putInt("beacon_primary", bTag.getInt("Primary"));
                pTag.putInt("beacon_secondary", bTag.getInt("Secondary"));
            }
            if (blockFlag == BLOCK_LIGHT) {
                int realLight = Math.max(1, state.getLightEmission(level, pos));
                StackData.getOrCreateTag(paper).putInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT, realLight);
            }
        }
        if (blockFlag != BLOCK_UI) cut.stamp(level, pos, state, blockFlag, paper);
        if (receiver != null) com.abovethememe.yulong.FieldLog.cut(receiver);
        if (blockFlag != BLOCK_UI && receiver != null) {
            if (!PaperCargo.storeCut(receiver, paper)) {
                level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, paper));
            }
            if (affectedCount > 1) {
                ConceptSight.tell(receiver, net.minecraft.network.chat.Component.literal(
                        "✦ 已对相连 " + affectedCount + " 格「" + blockName + "」切除「"
                                + paper.getHoverName().getString() + "」！")
                        .withStyle(net.minecraft.ChatFormatting.AQUA), true);
            }
        } else if (blockFlag != BLOCK_UI) {
            level.addFreshEntity(new ItemEntity(level, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, paper));
        }

        ConceptSight.particles(level, ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                16, 0.35, 0.35, 0.35, 0.08);
        ConceptSight.sound(level, pos, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 0.9f, 1.5f);
        return true;
    }

    public static int mapBlockFlagToTraitBit(int blockFlag) {
        return switch (blockFlag) {
            case BLOCK_HARDNESS -> ISeveredCapability.TRAIT_BLOCK_HARDNESS;
            case BLOCK_COLLISION -> ISeveredCapability.TRAIT_BLOCK_PHASE;
            case BLOCK_LIGHT -> ISeveredCapability.TRAIT_BLOCK_LIGHT;
            case BLOCK_BLAST -> ISeveredCapability.TRAIT_BLOCK_BLAST;
            default -> ISeveredCapability.TRAIT_BLOCK_SPECIAL;
        };
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onBreakSpeed(PlayerEvent.BreakSpeed event) {
        event.getPosition().ifPresent(pos -> {
            if (hasFlag(event.getEntity().level(), pos, BLOCK_HARDNESS)) {
                event.setNewSpeed(24.0f);
            }
        });
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            BlockPos pos = event.getPos();
            if (hasFlag(sl, pos, BLOCK_FLOW_CLONE)) {
                event.setCanceled(true);
                clearBlockMask(sl, pos);
                sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                return;
            }
        }
    }

    static void writeSevered(CompoundTag t, int m) {
        int extra = m & (BLOCK_HARDNESS | BLOCK_COLLISION | BLOCK_NO_COLLISION | BLOCK_SOUND_EMIT
                | BLOCK_RESPAWN_ANCHOR | BLOCK_SILENCE | BLOCK_CLIMATE);
        if (extra != 0) t.putInt(SEVERED_MASK, extra);
        if ((m & BlockEssence.MASK) != 0) t.putInt(BlockEssence.LOST, m & BlockEssence.MASK);
        if ((m & BLOCK_SPECIAL) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_SPECIAL, true);
        if ((m & BLOCK_LIGHT) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_LIGHT, true);
        if ((m & BLOCK_BLAST) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_BLAST, true);
        if ((m & BLOCK_GRAVITY) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_GRAVITY, true);
        if ((m & BLOCK_BOUNCE) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_BOUNCE, true);
        if ((m & BLOCK_SLIPPERY) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_SLIPPERY, true);
        if ((m & BLOCK_STICKY) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_STICKY, true);
        if ((m & BLOCK_OPACITY) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_OPACITY, true);
        if ((m & BLOCK_TRANSPARENCY) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_TRANSPARENCY, true);
        if ((m & BLOCK_EXPLOSIVE) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_EXPLOSIVE, true);
        if ((m & BLOCK_UI) != 0) t.putBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_UI, true);
    }

    static void collectPhysicalPapers(Map<Integer,ItemStack> papers, GraftEntry ge,
                                                     @Nullable String gravityKind,
                                                     @Nullable String soundTrap,
                                                     @Nullable CompoundTag edibleData,
                                                     String blockName) {
        int gm = ge.graftMask();
        if ((gm & GRAFT_HARDNESS) != 0) {
            ItemStack p = JsonTraitPaperItem.createBlockTraitPaper(
                    ISeveredCapability.TRAIT_BLOCK_HARDNESS, "", blockName, "", ge.hardness(), 0);
            papers.put(GRAFT_HARDNESS,p);
        }
        int expectedFlowLight = (gm & GRAFT_FLOW_FIRE) != 0 ? 14 : ((gm & GRAFT_FLOW_LAVA) != 0 ? 12 : 0);
        if ((gm & GRAFT_LIGHT) != 0 && (expectedFlowLight == 0 || (ge.light() > 0 && ge.light() != expectedFlowLight))) {
            ItemStack p = JsonTraitPaperItem.createBlockTraitPaper(
                    ISeveredCapability.TRAIT_BLOCK_LIGHT, "", blockName, "", 1.5f, 0);
            StackData.getOrCreateTag(p).putInt(JsonTraitPaperItem.TAG_BLOCK_LIGHT, Mth.clamp(ge.light() > 0 ? ge.light() : 15, 1, 15));
            papers.put(GRAFT_LIGHT,p);
        }
        if ((gm & GRAFT_BLAST) != 0) {
            addBlockTraitPaper(papers, GRAFT_BLAST, ISeveredCapability.TRAIT_BLOCK_BLAST, "", blockName, "");
        }
        if ((gm & GRAFT_REDSTONE) != 0) {
            addBlockTraitPaper(papers, GRAFT_REDSTONE, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "redstone", blockName, "");
        }
        if ((gm & GRAFT_SOLID_COLLISION) != 0) {
            addBlockTraitPaper(papers, GRAFT_SOLID_COLLISION, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_solid_collision", blockName, "");
        } else if ((gm & GRAFT_NO_COLLISION) != 0 && (gm & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) == 0) {
            addBlockTraitPaper(papers, GRAFT_NO_COLLISION, ISeveredCapability.TRAIT_BLOCK_PHASE, "", blockName, "");
        }
        if ((gm & GRAFT_PLANT_GROWTH) != 0) {
            addBlockTraitPaper(papers, GRAFT_PLANT_GROWTH, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "plant_growth", blockName, ge.cropBlockId());
        }
        if ((gm & GRAFT_FLOW_WATER) != 0) {
            addBlockTraitPaper(papers, GRAFT_FLOW_WATER, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_water", blockName, "");
        }
        if ((gm & GRAFT_FLOW_LAVA) != 0) {
            addBlockTraitPaper(papers, GRAFT_FLOW_LAVA, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_lava", blockName, "");
        }
        if ((gm & GRAFT_FLOW_FIRE) != 0) {
            addBlockTraitPaper(papers, GRAFT_FLOW_FIRE, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fluid_flow_fire", blockName, "");
        }
        if ((gm & GRAFT_WATER_CUSHION) != 0) {
            addBlockTraitPaper(papers, GRAFT_WATER_CUSHION, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "water_cushion", blockName, "");
        }
        if ((gm & GRAFT_BURN) != 0) {
            addBlockTraitPaper(papers, GRAFT_BURN, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "fire_burn", blockName, "");
        }
        if ((gm & GRAFT_WATER_EXTINGUISH) != 0) {
            addBlockTraitPaper(papers, GRAFT_WATER_EXTINGUISH, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "water_extinguish", blockName, "");
        }
        if ((gm & GRAFT_GRAVITY) != 0) {
            String gk = (gravityKind != null && !gravityKind.isEmpty()) ? gravityKind : "sand";
            addBlockTraitPaper(papers, GRAFT_GRAVITY, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "gravity:" + gk, blockName, "");
        }
        if ((gm & GRAFT_BOUNCE) != 0) {
            addBlockTraitPaper(papers, GRAFT_BOUNCE, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "bounce_slime", blockName, "");
        }
        if ((gm & GRAFT_SLIPPERY) != 0) {
            addBlockTraitPaper(papers, GRAFT_SLIPPERY, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "slippery_ice", blockName, "");
        }
        if ((gm & GRAFT_STICKY_HONEY) != 0) {
            addBlockTraitPaper(papers, GRAFT_STICKY_HONEY, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "sticky_honey", blockName, "");
        }
        if ((gm & GRAFT_STICKY_COBWEB) != 0) {
            addBlockTraitPaper(papers, GRAFT_STICKY_COBWEB, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "sticky_cobweb", blockName, "");
        }
        if ((gm & GRAFT_TRANSPARENT) != 0) {
            addBlockTraitPaper(papers, GRAFT_TRANSPARENT, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_transparent", blockName, "");
        }
        if ((gm & GRAFT_OPAQUE) != 0) {
            addBlockTraitPaper(papers, GRAFT_OPAQUE, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_opaque", blockName, "");
        }
        if ((gm & GRAFT_EXPLOSIVE) != 0) {
            addBlockTraitPaper(papers, GRAFT_EXPLOSIVE, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "block_explosive", blockName, "");
        }
        if ((gm & GRAFT_CLIMATE_NETHER) != 0) {
            addBlockTraitPaper(papers, GRAFT_CLIMATE_NETHER, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "climate_nether", blockName, "");
        }
        if ((gm & GRAFT_CLIMATE_COLD) != 0) {
            addBlockTraitPaper(papers, GRAFT_CLIMATE_COLD, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "climate_cold", blockName, "");
        }
        if ((gm & GRAFT_SOUND_TRAP) != 0) {
            String snd = (soundTrap != null && !soundTrap.isEmpty()) ? soundTrap : "minecraft:block.note_block.harp";
            addBlockTraitPaper(papers, GRAFT_SOUND_TRAP, ISeveredCapability.TRAIT_BLOCK_SPECIAL, "sound:" + snd, blockName, "");
        }
        if ((gm & GRAFT_EDIBLE) != 0) {
            if (edibleData != null && edibleData.contains("nutrition")) {
                ItemStack p = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
                CompoundTag pTag = StackData.getOrCreateTag(p);
                pTag.putString(JsonTraitPaperItem.TAG_PAPER_KIND, JsonTraitPaperItem.KIND_ITEM_FOOD);
                pTag.putInt(JsonTraitPaperItem.TAG_ITEM_FOOD_NUTRITION, Math.max(1, edibleData.getInt("nutrition")));
                pTag.putFloat(JsonTraitPaperItem.TAG_ITEM_FOOD_SAT, FoodEffectTransfer.saturation(edibleData,"saturation"));
                if (edibleData.contains("bitesLeft")) {
                    pTag.putInt("edibleBitesLeft", Math.max(1, edibleData.getInt("bitesLeft")));
                }
                if (edibleData.contains("maxBites")) {
                    pTag.putInt("edibleMaxBites", Math.max(1, edibleData.getInt("maxBites")));
                }
                if (edibleData.contains("effects", Tag.TAG_LIST)) {
                    pTag.put(JsonTraitPaperItem.TAG_ITEM_FOOD_EFFECTS, edibleData.getList("effects", Tag.TAG_COMPOUND).copy());
                }
                papers.put(GRAFT_EDIBLE,p);
            } else {
                ItemStack p = JsonTraitPaperItem.createBlockTraitPaper(
                        ISeveredCapability.TRAIT_BLOCK_SPECIAL, "edible_block", blockName, "", 1.5f, 0);
                if (edibleData != null) {
                    CompoundTag pTag = StackData.getOrCreateTag(p);
                    if (edibleData.contains("bitesLeft")) {
                        pTag.putInt("edibleBitesLeft", Math.max(1, edibleData.getInt("bitesLeft")));
                    }
                    if (edibleData.contains("maxBites")) {
                        pTag.putInt("edibleMaxBites", Math.max(1, edibleData.getInt("maxBites")));
                    }
                }
                papers.put(GRAFT_EDIBLE,p);
            }
        }
    }

    private static void addBlockTraitPaper(Map<Integer,ItemStack> papers, int flag, int traitBit, String specialKind,
                                             String blockName, @Nullable String sourceBlockId) {
        ItemStack p = JsonTraitPaperItem.createBlockTraitPaper(
                traitBit, specialKind, blockName, sourceBlockId != null ? sourceBlockId : "", 1.5f, 0);
        papers.put(flag,p);
    }

    private record PrePlaceSnapshot(ResourceKey<Level> dim, long posLong, net.minecraft.world.InteractionHand hand,
                                    ItemStack stack, long gameTime) {}
    private static final Map<UUID, PrePlaceSnapshot> PRE_PLACE_SNAPSHOTS = new ConcurrentHashMap<>();

    @SubscribeEvent
    public static void onPlacementPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        PRE_PLACE_SNAPSHOTS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onRightClickBlockPrePlaceSnapshot(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        Player player = event.getEntity();
        if (event.getLevel() instanceof ServerLevel sl && player != null) {
            ItemStack st = event.getItemStack();
            if (!st.isEmpty() && st.getItem() instanceof net.minecraft.world.item.BlockItem) {
                net.minecraft.core.Direction face = event.getFace();
                BlockPos targetPos = face != null ? event.getPos().relative(face) : event.getPos();
                PRE_PLACE_SNAPSHOTS.put(player.getUUID(), new PrePlaceSnapshot(
                        sl.dimension(), targetPos.asLong(), event.getHand(), st.copyWithCount(1), sl.getGameTime()));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onBlockPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            BlockPos pos = event.getPos();
            // Growth uses plain inventory material, never the tagged block held in either hand.
            if (ProcessFields.placing(sl,pos,event.getEntity())) return;
            if (BlockPlacement.capture(event)) {
                if (event.getEntity() != null) PRE_PLACE_SNAPSHOTS.remove(event.getEntity().getUUID());
                return;
            }
            ItemStack sourceStack = ItemStack.EMPTY;
            Player placer = event.getEntity() instanceof Player p ? p : null;
            if (placer != null) {
                Block placedBlock = event.getPlacedBlock().getBlock();
                PrePlaceSnapshot snap = PRE_PLACE_SNAPSHOTS.remove(placer.getUUID());
                if (snap != null && snap.dim().equals(sl.dimension())
                        && snap.gameTime() == sl.getGameTime()
                        && BlockPos.of(snap.posLong()).distManhattan(pos) <= 1
                        && ItemStack.isSameItemSameComponents(snap.stack(), placer.getItemInHand(snap.hand()))
                        && snap.stack().getItem() instanceof net.minecraft.world.item.BlockItem snapBi
                        && snapBi.getBlock() == placedBlock) {
                    sourceStack = snap.stack();
                } else {
                    ItemStack main = placer.getMainHandItem();
                    ItemStack off = placer.getOffhandItem();
                    if (main.getItem() instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() == placedBlock) {
                        sourceStack = main;
                    } else if (off.getItem() instanceof net.minecraft.world.item.BlockItem bi && bi.getBlock() == placedBlock) {
                        sourceStack = off;
                    }
                }
            }
            // Some mod placers post a standalone event. They own item consumption and refunds.
            installPlaced(sl,pos,placer,sourceStack,event.getBlockSnapshot().getState()
                    .is(event.getPlacedBlock().getBlock()),false);
        }
    }

    static int placementLosses(@Nullable CompoundTag tag) {
        int transferMask = 0;
        if (tag != null) {
            transferMask |= tag.getInt(SEVERED_MASK) & ALL_DROPPABLE_SEVER_BITS;
            transferMask |= tag.getInt(BlockEssence.LOST) & BlockEssence.MASK;
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_SPECIAL)
                    || tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_SPECIAL)) {
                transferMask |= BLOCK_SPECIAL;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_LIGHT)) {
                transferMask |= BLOCK_LIGHT;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_BLAST)) {
                transferMask |= BLOCK_BLAST;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_GRAVITY)) {
                transferMask |= BLOCK_GRAVITY;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_BOUNCE)) {
                transferMask |= BLOCK_BOUNCE;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_SLIPPERY)) {
                transferMask |= BLOCK_SLIPPERY;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_STICKY)) {
                transferMask |= BLOCK_STICKY;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_OPACITY)) {
                transferMask |= BLOCK_OPACITY;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_TRANSPARENCY)) {
                transferMask |= BLOCK_TRANSPARENCY;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_EXPLOSIVE)) {
                transferMask |= BLOCK_EXPLOSIVE;
            }
            if (tag.getBoolean(ItemMechanicInspector.TAG_SEVERED_BLOCK_UI)) {
                transferMask |= BLOCK_UI;
            }
        }
        return transferMask;
    }

    static void installPlaced(ServerLevel sl, BlockPos pos, @Nullable Player placer, ItemStack sourceStack,
                              boolean merging, boolean refund) {
        int transferMask = placementLosses(!sourceStack.isEmpty() ? StackData.getTag(sourceStack) : null);
        if (!merging) clearBlockMask(sl, pos);
        if (transferMask != 0) {
            setBlockFlag(sl, pos, transferMask);
            ItemReturn.placed(sl, pos, sourceStack, transferMask);
        }
        if (!sourceStack.isEmpty() && StackData.hasTag(sourceStack)) {
            if (IngredientPower.cut(sourceStack)) BlockSkillGrafts.markIngredientCut(sl,pos);
            ListTag graftedList = ConceptItemGrafting.getGraftedTraitsTag(sourceStack);
            for (int i = 0; i < graftedList.size(); i++) {
                CompoundTag desc = graftedList.getCompound(i);
                if (!PlacementPower.descriptorMatches(desc) || !IngredientPower.descriptorMatches(desc) || !ArmorShell.matches(desc)
                        || !NativeMeal.matches(desc) || !LoomPattern.matches(desc) || !UpgradePart.matches(desc) || !MountArmor.matches(desc)) continue;
                CompoundTag pTag = desc.getCompound("paperTag");
                String pKind = pTag.contains(JsonTraitPaperItem.TAG_PAPER_KIND)
                        ? pTag.getString(JsonTraitPaperItem.TAG_PAPER_KIND) : desc.getString("graftKind");
                int pTraitBit = pTag.contains(JsonTraitPaperItem.TAG_TRAIT_BIT)
                        ? pTag.getInt(JsonTraitPaperItem.TAG_TRAIT_BIT) : desc.getInt("traitBit");
                String pKeyId = pTag.contains(JsonTraitPaperItem.TAG_KEY_ID)
                        ? pTag.getString(JsonTraitPaperItem.TAG_KEY_ID) : desc.getString("keyId");
                ItemStack paperProxy = new ItemStack(com.abovethememe.registry.ModItems.JSON_TRAIT_PAPER.get());
                if (!pTag.isEmpty()) {
                    StackData.setTag(paperProxy, pTag.copy());
                } else {
                    CompoundTag fallbackTag = new CompoundTag();
                    fallbackTag.putString(JsonTraitPaperItem.TAG_PAPER_KIND, pKind);
                    fallbackTag.putInt(JsonTraitPaperItem.TAG_TRAIT_BIT, pTraitBit);
                    fallbackTag.putString(JsonTraitPaperItem.TAG_KEY_ID, pKeyId);
                    StackData.setTag(paperProxy, fallbackTag);
                    pTag = fallbackTag;
                }
                if (ItemPowerActivation.spent(pTag) || ItemPowerActivation.inUse(pTag)) continue;
                boolean installed;
                if (pTag.contains(ConceptRules.MOUNT)) {
                    installed = placer instanceof ServerPlayer sp && ConceptRules.remount(sp,pos,paperProxy);
                } else if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(pKind)) {
                    installed = placer instanceof ServerPlayer sp
                            && PaperCargo.place(sl,sp,pos,paperProxy,pTag,refund);
                } else {
                    installed = JsonTraitPaperItem.isBlockGraftableTrait(pKind,pTraitBit,pKeyId)
                            && JsonTraitPaperItem.applyBlockGraftFromPaperSilent(sl,placer,pos,paperProxy,pTraitBit,pKeyId,pTag);
                }
                if (!installed && refund && placer instanceof ServerPlayer sp) {
                    if (!PaperCargo.storeCut(sp, paperProxy)) Block.popResource(sl,pos,paperProxy);
                    ConceptSight.tell(sp, Component.literal("此方块无法接收该特性，已退回原纸。"),true);
                }
            }
            for (ItemStack paper : ItemEnchantments.placementPapers(sourceStack)) {
                if (!BlockSkillGrafts.install(sl,placer,pos,paper,false).consumesAction()
                        && refund && placer instanceof ServerPlayer sp && !PaperCargo.storeCut(sp, paper))
                    Block.popResource(sl,pos,paper);
            }
            if (hasGraftFlag(sl, pos, GRAFT_GRAVITY)) {
                BlockPhysicsTraitHandler.tryTriggerGraftedGravityAt(sl, pos);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onExplosionDetonate(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel sl)
                || !hasServerData(sl.dimension())
                || !event.getExplosion().interactsWithBlocks()) {
            return;
        }
        var center = event.getExplosion().center();
        BlockSeverSavedData data = BlockSeverSavedData.get(sl);
        List<BlockPos> affected = event.getAffectedBlocks();
        int maxR = 0;
        for (BlockPos bp : affected) {
            int dx = Math.abs(bp.getX() - Mth.floor(center.x));
            int dy = Math.abs(bp.getY() - Mth.floor(center.y));
            int dz = Math.abs(bp.getZ() - Mth.floor(center.z));
            maxR = Math.max(maxR, Math.max(dx, Math.max(dy, dz)));
        }
        int blastR = maxR > 0 ? Math.min(6, maxR) : 4;
        BlockPos min = BlockPos.containing(center.x - blastR, center.y - blastR, center.z - blastR);
        BlockPos max = BlockPos.containing(center.x + blastR, center.y + blastR, center.z + blastR);
        affected.removeIf(p -> (data.getGraft(p) != null && (data.getGraft(p).graftMask() & GRAFT_BLAST) != 0));
        if (blastR > 0) {
            for (BlockPos p : BlockPos.betweenClosed(min, max)) {
                GraftEntry ge = data.getGraft(p);
                if (ge != null && (ge.graftMask() & GRAFT_BLAST) != 0) {
                    continue;
                }
                if ((data.getMask(p) & BLOCK_BLAST) != 0 && !sl.getBlockState(p).isAir()) {
                    BlockPos imm = p.immutable();
                    if (!affected.contains(imm)) {
                        affected.add(imm);
                    }
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onExplosionDetonatePostClaims(ExplosionEvent.Detonate event) {
        if (!(event.getLevel() instanceof ServerLevel sl)
                || !hasServerData(sl.dimension())
                || !event.getExplosion().interactsWithBlocks()) {
            return;
        }
        BlockSeverSavedData data = BlockSeverSavedData.get(sl);
        List<BlockPos> affected = event.getAffectedBlocks();
        // Prevent explosion drops on temporary flow-clone blocks & stop dud TNT chain ignition after claim plugins filter
        List<BlockPos> flowClones = new ArrayList<>();
        List<BlockPos> dudTnts = new ArrayList<>();
        affected.removeIf(p -> {
            if ((data.getMask(p) & BLOCK_FLOW_CLONE) != 0) {
                flowClones.add(p);
                return true;
            }
            if ((data.getMask(p) & BLOCK_EXPLOSIVE) != 0 && sl.getBlockState(p).getBlock() instanceof TntBlock) {
                dudTnts.add(p);
                return true;
            }
            return false;
        });
        for (BlockPos clonePos : flowClones) {
            clearBlockMask(sl, clonePos);
            sl.setBlock(clonePos, Blocks.AIR.defaultBlockState(), 3);
        }
        for (BlockPos dudPos : dudTnts) {
            clearBlockMask(sl, dudPos);
            sl.setBlock(dudPos, Blocks.AIR.defaultBlockState(), 3);
            sl.sendParticles(ParticleTypes.SMOKE, dudPos.getX() + 0.5, dudPos.getY() + 0.5, dudPos.getZ() + 0.5, 6, 0.2, 0.2, 0.2, 0.02);
        }
        for (BlockPos destroyed : affected) {
            if (data.getMask(destroyed) != 0 || data.getGraft(destroyed) != null) {
                clearBlockMask(sl, destroyed);
            }
        }
    }

    @SubscribeEvent
    public static void onServerLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        PistonSurfaces.flush(sl);
        ActionCustody.tick(sl);
        ActionSites.flush(sl);
        GroundAction.tick(sl);
        Set<Long> freezeQueue = PENDING_FREEZE_CHECKS.remove(sl.dimension());
        if (freezeQueue != null && !freezeQueue.isEmpty()) {
            for (Long pLong : freezeQueue) {
                BlockPos checkPos = BlockPos.of(pLong);
                if (sl.isLoaded(checkPos) && (!sl.getFluidState(checkPos).isEmpty() || sl.getBlockState(checkPos).getBlock() instanceof BaseFireBlock)) {
                    setBlockFlag(sl, checkPos, BLOCK_FLOW);
                }
            }
        }
        if (!hasServerData(sl.dimension())) {
            return;
        }
        long gameTime = sl.getGameTime();
        BlockSeverSavedData data = BlockSeverSavedData.get(sl);
        data.abilities.tick(sl, gameTime);
        if (hasAnyGraftInLevel(sl, GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) {
            tickEntityFlowCurrents(sl, data, gameTime);
        }
        boolean checkAir = (gameTime % 40L == 0L);
        boolean tickWaterFlow = (gameTime % 5L == 0L);
        boolean tickLavaFlow = (gameTime % 20L == 0L);
        boolean tickEffects = (gameTime % 12L == 0L);
        boolean tickPlants = (gameTime % 100L == 0L);
        if (!checkAir && !tickWaterFlow && !tickLavaFlow && !tickEffects && !tickPlants) {
            return;
        }
        if (checkAir) {
            final int fluidOnlyFlags = BLOCK_FLOW | BLOCK_FLUID | BLOCK_BURN
                    | BLOCK_WATER_CUSHION | BLOCK_WATER_EXTINGUISH | BLOCK_LAVA_DESTROY_ITEMS;
            java.util.Set<Long> keys = new java.util.HashSet<>(data.masks.keySet());
            keys.addAll(data.grafts.keySet());
            List<BlockPos> toClear = new ArrayList<>();
            List<BlockPos> staleFluidPos = new ArrayList<>();
            for (Long key : keys) {
                BlockPos pos = BlockPos.of(key);
                if (!sl.isLoaded(pos)) {
                    continue;
                }
                BlockState st = sl.getBlockState(pos);
                if (st.is(Blocks.MOVING_PISTON)) continue;
                if (st.isAir()) {
                    toClear.add(pos);
                } else if ((data.getMask(pos) & fluidOnlyFlags) != 0
                        && sl.getFluidState(pos).isEmpty()
                        && !(st.getBlock() instanceof BaseFireBlock)) {
                    staleFluidPos.add(pos);
                }
            }
            for (BlockPos pos : toClear) {
                clearBlockMask(sl, pos);
            }
            for (BlockPos pos : staleFluidPos) {
                int cleaned = data.getMask(pos) & ~(fluidOnlyFlags | BLOCK_BURN);
                if (cleaned == 0 && data.getGraft(pos) == null) {
                    clearBlockMask(sl, pos);
                } else {
                    data.setMask(pos, cleaned);
                    syncBlockEntryToClients(sl, pos, cleaned, data.getGraft(pos));
                }
            }
        }
        if (tickEffects && !data.masks.isEmpty()) {
            emitSeveredFluidParticles(sl, data);
        }
        if ((tickWaterFlow || tickLavaFlow || tickEffects) && !data.grafts.isEmpty()) {
            tickGraftedFluidBlocks(sl, data, gameTime, tickWaterFlow, tickLavaFlow, tickEffects);
        }
        if (tickPlants && !data.grafts.isEmpty()) {
            boolean dropFruit = (gameTime % 200L == 0L);
            for (Map.Entry<Long, GraftEntry> e : data.grafts.entrySet()) {
                GraftEntry ge = e.getValue();
                if (ge == null || (ge.graftMask() & GRAFT_PLANT_GROWTH) == 0) {
                    continue;
                }
                BlockPos pos = BlockPos.of(e.getKey());
                if (!sl.isLoaded(pos) || PistonTransit.moving(sl,pos) || sl.getBlockState(pos).isAir()) {
                    continue;
                }
                int boosted = 0;
                for (BlockPos tp : BlockPos.betweenClosed(pos.offset(-2, -1, -2), pos.offset(2, 2, 2))) {
                    BlockState ts = sl.getBlockState(tp);
                    if (ts.getBlock() instanceof BonemealableBlock bonemealable
                            && bonemealable.isValidBonemealTarget(sl, tp, ts)) {
                        bonemealable.performBonemeal(sl, sl.random, tp, ts);
                        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                tp.getX() + 0.5, tp.getY() + 0.5, tp.getZ() + 0.5,
                                4, 0.25, 0.25, 0.25, 0.02);
                        boosted++;
                        if (boosted >= 2) {
                            break;
                        }
                    }
                }
                if (dropFruit && !ge.cropBlockId().isEmpty() && sl.getBlockState(pos.above()).isAir()
                        && sl.getEntitiesOfClass(ItemEntity.class, new AABB(pos.above()).inflate(1.5)).size() < 8) {
                    ItemStack fruit = EntityBlockMiningHandler.resolveCropDrop(sl, ge.cropBlockId());
                    if (!fruit.isEmpty()) {
                        sl.addFreshEntity(new ItemEntity(sl,
                                pos.getX() + 0.5, pos.getY() + 1.08, pos.getZ() + 0.5, fruit));
                        sl.sendParticles(ParticleTypes.HAPPY_VILLAGER,
                                pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5,
                                6, 0.25, 0.2, 0.25, 0.02);
                    }
                }
            }
        }
    }

    private static void tickEntityFlowCurrents(ServerLevel sl, BlockSeverSavedData data, long gameTime) {
        java.util.HashSet<Integer> pushedIds = new java.util.HashSet<>();
        boolean splashSoundTick = (gameTime % 40L == 0L);
        for (Map.Entry<Long, GraftEntry> e : data.grafts.entrySet()) {
            GraftEntry ge = e.getValue();
            if (ge == null || (ge.graftMask() & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)) == 0) {
                continue;
            }
            BlockPos pos = BlockPos.of(e.getKey());
            if (!sl.isLoaded(pos)) {
                continue;
            }
            boolean isLava = (ge.graftMask() & GRAFT_FLOW_LAVA) != 0;
            int flowFlag = isLava ? GRAFT_FLOW_LAVA : GRAFT_FLOW_WATER;
            double surfaceY = pos.getY() + getFluidVisualHeight(sl, pos);
            AABB cellBox = new AABB(pos.getX(), pos.getY(), pos.getZ(),
                    pos.getX() + 1.0, surfaceY + 0.12, pos.getZ() + 1.0);
            List<Entity> inside = sl.getEntitiesOfClass(Entity.class, cellBox,
                    ent -> ent.isAlive() && (ent instanceof LivingEntity || ent instanceof ItemEntity));
            if (inside.isEmpty()) {
                continue;
            }
            Vec3 flowVec = computeFlowVector(sl, pos, flowFlag);
            double pushAccel = isLava ? 0.016 : 0.036;
            for (Entity ent : inside) {
                if (!pushedIds.add(ent.getId())) {
                    continue;
                }
                ent.fallDistance = 0.0f;
                if (!isLava && ent.isOnFire()) {
                    ent.clearFire();
                } else if (isLava && !ent.fireImmune()) {
                    ent.igniteForSeconds(4);
                }
                Vec3 v = ent.getDeltaMovement();
                double drag = ent instanceof Player ? 0.90 : 0.86;
                double vx = v.x * drag + flowVec.x * pushAccel;
                double vz = v.z * drag + flowVec.z * pushAccel;
                double vy = v.y;
                if (!isLava) {
                    if (ent instanceof LivingEntity le && ((LivingEntityJumpAccessor) le).abovethememe$isJumping()) {
                        vy = Math.max(vy, 0.24);
                    } else if (ent instanceof ItemEntity) {
                        vy = ent.getY() < surfaceY - 0.15 ? Math.min(0.14, vy + 0.06) : Math.max(-0.04, vy * 0.75);
                    } else if (ent.getY() < surfaceY - 0.35 && vy < 0.06) {
                        vy = Math.min(0.08, vy + 0.045);
                    }
                    if (flowVec.y < 0.0 && !(ent instanceof LivingEntity le && ((LivingEntityJumpAccessor) le).abovethememe$isJumping())) {
                        vy = Math.min(vy, -0.10);
                    }
                }
                ent.setDeltaMovement(Mth.clamp(vx, -0.45, 0.45), vy, Mth.clamp(vz, -0.45, 0.45));
                ent.hurtMarked = true;
            }
            if (!isLava && splashSoundTick && sl.random.nextFloat() < 0.35f) {
                sl.playSound(null, pos, SoundEvents.WATER_AMBIENT, SoundSource.AMBIENT, 0.35f, 1.15f);
            }
        }
    }

    private static void tickGraftedFluidBlocks(ServerLevel sl, BlockSeverSavedData data, long gameTime,
                                               boolean tickWaterFlow, boolean tickLavaFlow, boolean tickEffects) {
        ConcurrentHashMap<Long, Integer> stepMap = FLOW_REMAINING_STEPS.computeIfAbsent(sl.dimension(), d -> new ConcurrentHashMap<>());
        ConcurrentHashMap<Long, Long> cloneSourceMap = FLOW_SOURCE_OF_CLONE.computeIfAbsent(sl.dimension(), d -> new ConcurrentHashMap<>());
        Direction[] horiz = new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST};
        Map<Long, Integer> rootCloneCounts = new java.util.HashMap<>();
        for (Long rootPacked : cloneSourceMap.values()) {
            rootCloneCounts.merge(rootPacked, 1, Integer::sum);
        }

        for (Map.Entry<Long, GraftEntry> e : new ArrayList<>(data.grafts.entrySet())) {
            GraftEntry ge = e.getValue();
            if (ge == null) {
                continue;
            }
            int gm = ge.graftMask();
            if ((gm & (GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA | GRAFT_FLOW_FIRE | GRAFT_BURN | GRAFT_WATER_EXTINGUISH)) == 0) {
                continue;
            }
            BlockPos pos = BlockPos.of(e.getKey());
            if (!sl.isLoaded(pos)) {
                continue;
            }
            BlockState srcState = sl.getBlockState(pos);
            if (srcState.is(Blocks.MOVING_PISTON)) continue;
            if (srcState.isAir()) {
                continue;
            }

            if (tickEffects && (gm & GRAFT_WATER_EXTINGUISH) != 0) {
                for (LivingEntity ent : sl.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.35))) {
                    if (ent.isOnFire()) {
                        ent.clearFire();
                        sl.sendParticles(ParticleTypes.SPLASH, ent.getX(), ent.getY() + 0.5, ent.getZ(), 6, 0.2, 0.2, 0.2, 0.05);
                    }
                }
            }

            if (tickEffects && (gm & GRAFT_BURN) != 0) {
                boolean isWaterHost = !sl.getFluidState(pos).isEmpty();
                if (isWaterHost) {
                    sl.sendParticles(ParticleTypes.BUBBLE_POP, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 2, 0.3, 0.08, 0.3, 0.02);
                    sl.sendParticles(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.0, pos.getZ() + 0.5, 1, 0.25, 0.05, 0.25, 0.01);
                } else {
                    sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 2, 0.25, 0.15, 0.25, 0.01);
                }
                boolean lavaBurn = (gm & GRAFT_FLOW_LAVA) != 0 || sl.getFluidState(pos).is(FluidTags.LAVA);
                for (LivingEntity ent : sl.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.22))) {
                    ent.igniteForSeconds(4);
                    if (tickLavaFlow) {
                        if (lavaBurn) {
                            ent.hurt(sl.damageSources().lava(), 3.0f);
                        } else {
                            ent.hurt(sl.damageSources().inFire(), 1.0f);
                        }
                    }
                }
            }

            if ((gm & GRAFT_FLOW_WATER) != 0) {
                if (tickWaterFlow && sl.random.nextFloat() < 0.30f) {
                    double sy = pos.getY() + getFluidVisualHeight(sl, pos);
                    sl.sendParticles(ParticleTypes.FALLING_WATER, pos.getX() + 0.5, sy, pos.getZ() + 0.5, 1, 0.32, 0.04, 0.32, 0.01);
                }
                if (tickWaterFlow) {
                    stepFluidBlockCell(sl, data, stepMap, cloneSourceMap, rootCloneCounts, pos, srcState, ge, false, horiz);
                }
            }

            if ((gm & GRAFT_FLOW_LAVA) != 0) {
                if (tickLavaFlow) {
                    double sy = pos.getY() + getFluidVisualHeight(sl, pos);
                    sl.sendParticles(ParticleTypes.DRIPPING_LAVA, pos.getX() + 0.5, sy, pos.getZ() + 0.5, 1, 0.28, 0.04, 0.28, 0.0);
                    stepFluidBlockCell(sl, data, stepMap, cloneSourceMap, rootCloneCounts, pos, srcState, ge, true, horiz);
                }
            }

            if (tickLavaFlow && (gm & GRAFT_FLOW_FIRE) != 0) {
                sl.sendParticles(ParticleTypes.FLAME, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 3, 0.35, 0.25, 0.35, 0.02);
                for (LivingEntity ent : sl.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(0.75))) {
                    ent.igniteForSeconds(4);
                }
                if (sl.getGameRules().getBoolean(GameRules.RULE_DOFIRETICK) && sl.random.nextFloat() < 0.45f) {
                    BlockPos[] fireSpots = new BlockPos[]{
                            pos.above(), pos.north(), pos.south(), pos.east(), pos.west()
                    };
                    BlockPos pick = fireSpots[sl.random.nextInt(fireSpots.length)];
                    if (sl.isLoaded(pick) && sl.getBlockState(pick).isAir()
                            && Blocks.FIRE.defaultBlockState().canSurvive(sl, pick)) {
                        sl.setBlock(pick, Blocks.FIRE.defaultBlockState(), 3);
                    }
                }
            }
        }
    }

    private static void stepFluidBlockCell(ServerLevel sl, BlockSeverSavedData data,
                                           ConcurrentHashMap<Long, Integer> stepMap,
                                           ConcurrentHashMap<Long, Long> cloneSourceMap,
                                           Map<Long, Integer> rootCloneCounts,
                                           BlockPos pos, BlockState srcState, GraftEntry ge,
                                           boolean isLava, Direction[] horiz) {
        int flowFlag = isLava ? GRAFT_FLOW_LAVA : GRAFT_FLOW_WATER;
        int curLevel = Mth.clamp(ge.flowLevel() > 0 ? ge.flowLevel() : 8, 1, 8);
        boolean isClone = (data.getMask(pos) & BLOCK_FLOW_CLONE) != 0;
        long rootPacked = cloneSourceMap.getOrDefault(pos.asLong(), pos.asLong());

        // Cool neighboring vanilla lava if water-liquefied block touches it
        if (!isLava) {
            for (Direction d : Direction.values()) {
                BlockPos adj = pos.relative(d);
                if (sl.isLoaded(adj) && sl.getFluidState(adj).is(FluidTags.LAVA)) {
                    boolean isSrcLava = sl.getFluidState(adj).isSource();
                    sl.setBlock(adj, isSrcLava ? Blocks.OBSIDIAN.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState(), 3);
                    sl.playSound(null, adj, SoundEvents.LAVA_EXTINGUISH, SoundSource.BLOCKS, 0.65f, 1.0f);
                    sl.sendParticles(ParticleTypes.LARGE_SMOKE, adj.getX() + 0.5, adj.getY() + 0.85, adj.getZ() + 0.5, 6, 0.2, 0.1, 0.2, 0.02);
                }
            }
        }

        // 1. Real fluid drainage check for clones
        if (isClone) {
            BlockPos rootPos = BlockPos.of(rootPacked);
            boolean rootAlive = !sl.isLoaded(rootPos)
                    || (!sl.getBlockState(rootPos).isAir() && hasGraftFlag(sl, rootPos, flowFlag));
            int supportedLevel = 0;
            if (rootAlive) {
                GraftEntry aboveGraft = data.getGraft(pos.above());
                if (aboveGraft != null && (aboveGraft.graftMask() & flowFlag) != 0 && !sl.getBlockState(pos.above()).isAir()) {
                    supportedLevel = 8;
                } else {
                    int dropStep = isLava ? 2 : 1;
                    for (Direction d : horiz) {
                        BlockPos nb = pos.relative(d);
                        if (!sl.isLoaded(nb)) {
                            continue;
                        }
                        GraftEntry nbGraft = data.getGraft(nb);
                        if (nbGraft != null && (nbGraft.graftMask() & flowFlag) != 0 && !sl.getBlockState(nb).isAir()) {
                            int nbLvl = Mth.clamp(nbGraft.flowLevel() > 0 ? nbGraft.flowLevel() : 8, 1, 8);
                            int candidate = nbLvl - dropStep;
                            if (candidate > supportedLevel) {
                                supportedLevel = candidate;
                            }
                        }
                    }
                }
            }
            if (!rootAlive || supportedLevel <= 0) {
                // Fast clean waterfall drain when source died above, progressive drain for horizontal recede
                int drainStep = (!rootAlive && (curLevel >= 8 || pos.getX() == rootPos.getX() && pos.getZ() == rootPos.getZ()))
                        ? curLevel : (isLava ? 2 : 3);
                int nextLvl = curLevel - drainStep;
                if (nextLvl <= 0) {
                    clearBlockMask(sl, pos);
                    sl.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
                    sl.sendParticles(isLava ? ParticleTypes.LAVA : ParticleTypes.SPLASH,
                            pos.getX() + 0.5, pos.getY() + 0.4, pos.getZ() + 0.5, 4, 0.2, 0.1, 0.2, 0.02);
                    return;
                }
                updateFlowLevel(sl, pos, nextLvl);
                return;
            }
            if (supportedLevel < curLevel) {
                updateFlowLevel(sl, pos, supportedLevel);
                curLevel = supportedLevel;
            }
        }

        if (!canCloneFlowBlock(sl, pos, srcState)) {
            return;
        }
        int currentClones = rootCloneCounts.getOrDefault(rootPacked, 0);
        if (currentClones >= 64) {
            return;
        }

        int graftMask = isLava ? (GRAFT_FLOW_LAVA | GRAFT_LIGHT | GRAFT_NO_COLLISION) : (GRAFT_FLOW_WATER | GRAFT_NO_COLLISION);
        int light = isLava ? 15 : 0;

        // 2. Waterfall downward flow first
        BlockPos below = pos.below();
        if (below.getY() > sl.getMinBuildHeight() && sl.isLoaded(below)) {
            if (canFlowInto(sl, below, srcState)) {
                spreadFlowCloneCell(sl, data, stepMap, cloneSourceMap, pos, below, srcState, graftMask, light, 8);
                rootCloneCounts.put(rootPacked, currentClones + 1);
                sl.sendParticles(isLava ? ParticleTypes.LAVA : ParticleTypes.SPLASH,
                        below.getX() + 0.5, below.getY() + 0.8, below.getZ() + 0.5, 3, 0.25, 0.1, 0.25, 0.02);
                return;
            } else if (hasGraftFlag(sl, below, flowFlag)) {
                GraftEntry belowGraft = data.getGraft(below);
                if (belowGraft != null && belowGraft.flowLevel() < 8) {
                    updateFlowLevel(sl, below, 8);
                }
                return;
            }
        }

        // 3. Horizontal downhill-seeking spreading
        int stepDrop = isLava ? 2 : 1;
        int nextLevel = curLevel - stepDrop;
        if (nextLevel <= 0) {
            return;
        }

        int bestDropDist = Integer.MAX_VALUE;
        int[] dirDropDist = new int[4];
        for (int i = 0; i < horiz.length; i++) {
            dirDropDist[i] = findHorizontalDropDistance(sl, pos, horiz[i], srcState, flowFlag, isLava ? 3 : 4);
            if (dirDropDist[i] < bestDropDist) {
                bestDropDist = dirDropDist[i];
            }
        }

        for (int i = 0; i < horiz.length; i++) {
            if (bestDropDist < Integer.MAX_VALUE && dirDropDist[i] > bestDropDist) {
                continue;
            }
            BlockPos cand = pos.relative(horiz[i]);
            if (!sl.isLoaded(cand)) {
                continue;
            }
            if (canFlowInto(sl, cand, srcState)) {
                if (currentClones >= 64) {
                    break;
                }
                spreadFlowCloneCell(sl, data, stepMap, cloneSourceMap, pos, cand, srcState, graftMask, light, nextLevel);
                currentClones++;
                rootCloneCounts.put(rootPacked, currentClones);
            } else if ((data.getMask(cand) & BLOCK_FLOW_CLONE) != 0 && hasGraftFlag(sl, cand, flowFlag)) {
                GraftEntry nbGraft = data.getGraft(cand);
                if (nbGraft != null && nbGraft.flowLevel() < nextLevel) {
                    updateFlowLevel(sl, cand, nextLevel);
                }
            }
        }
    }

    private static int findHorizontalDropDistance(ServerLevel sl, BlockPos origin, Direction dir, BlockState srcState, int flowFlag, int maxDist) {
        BlockPos cur = origin;
        for (int dist = 1; dist <= maxDist; dist++) {
            cur = cur.relative(dir);
            if (!sl.isLoaded(cur)) {
                break;
            }
            if (!canFlowInto(sl, cur, srcState) && !hasGraftFlag(sl, cur, flowFlag)) {
                break;
            }
            BlockPos under = cur.below();
            if (sl.isLoaded(under) && (canFlowInto(sl, under, srcState) || hasGraftFlag(sl, under, flowFlag))) {
                return dist;
            }
        }
        return Integer.MAX_VALUE;
    }

    private static boolean canFlowInto(ServerLevel sl, BlockPos target, BlockState srcState) {
        BlockState st = sl.getBlockState(target);
        if (st.isAir()) {
            return srcState.canSurvive(sl, target);
        }
        return st.canBeReplaced()
                && st.getFluidState().isEmpty()
                && !st.hasBlockEntity()
                && !hasGraftFlag(sl, target, GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA)
                && srcState.canSurvive(sl, target);
    }

    private static int propagateConnectedPortalFlag(ServerLevel level, BlockPos origin, BlockState originState, BlockReturn.Cut cut, int blockFlag) {
        Block targetBlock = originState.getBlock();
        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        java.util.HashSet<Long> visited = new java.util.HashSet<>();
        queue.add(origin);
        visited.add(origin.asLong());
        int count = 0;
        while (!queue.isEmpty() && count < 128) {
            BlockPos cur = queue.poll();
            cut.apply(level, cur, blockFlag);
            count++;
            for (Direction d : Direction.values()) {
                BlockPos nb = cur.relative(d);
                if (Math.abs(nb.getX() - origin.getX()) > 12
                        || Math.abs(nb.getY() - origin.getY()) > 12
                        || Math.abs(nb.getZ() - origin.getZ()) > 12
                        || !visited.add(nb.asLong())
                        || !level.isLoaded(nb)) {
                    continue;
                }
                if (level.getBlockState(nb).getBlock() == targetBlock) {
                    queue.add(nb);
                }
            }
        }
        return Math.max(1, count);
    }

    private static int propagateConnectedFluidFlag(ServerLevel level, BlockPos origin, BlockState originState, BlockReturn.Cut cut, int blockFlag) {
        boolean isLava = level.getFluidState(origin).is(FluidTags.LAVA);
        boolean isWater = !isLava && !level.getFluidState(origin).isEmpty();
        boolean isFire = !isLava && !isWater && originState.getBlock() instanceof BaseFireBlock;

        java.util.ArrayDeque<BlockPos> queue = new java.util.ArrayDeque<>();
        java.util.HashSet<Long> visited = new java.util.HashSet<>();
        queue.add(origin);
        visited.add(origin.asLong());

        int count = 0;
        while (!queue.isEmpty() && count < 64) {
            BlockPos cur = queue.poll();
            if (!level.isLoaded(cur)) {
                continue;
            }
            cut.apply(level, cur, blockFlag);
            emitFluidFlagBurst(level, cur, blockFlag);
            count++;

            for (Direction d : Direction.values()) {
                BlockPos nb = cur.relative(d);
                if (visited.size() >= 64
                        || Math.abs(nb.getX() - origin.getX()) > 8
                        || Math.abs(nb.getY() - origin.getY()) > 4
                        || Math.abs(nb.getZ() - origin.getZ()) > 8
                        || !visited.add(nb.asLong())
                        || !level.isLoaded(nb)) {
                    continue;
                }
                FluidState nfs = level.getFluidState(nb);
                boolean match = (isLava && nfs.is(FluidTags.LAVA))
                        || (isWater && nfs.is(FluidTags.WATER))
                        || (isFire && level.getBlockState(nb).getBlock() instanceof BaseFireBlock);
                if (match) {
                    queue.add(nb);
                }
            }
        }
        return count;
    }

    private static void emitFluidFlagBurst(ServerLevel sl, BlockPos pos, int blockFlag) {
        if ((blockFlag & BLOCK_FLOW) != 0) {
            ConceptSight.particles(sl, ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 4, 0.25, 0.15, 0.25, 0.01);
        } else if ((blockFlag & BLOCK_BURN) != 0) {
            ConceptSight.particles(sl, ParticleTypes.SNOWFLAKE, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 6, 0.3, 0.15, 0.3, 0.02);
        } else if ((blockFlag & (BLOCK_WATER_CUSHION | BLOCK_WATER_EXTINGUISH)) != 0) {
            ConceptSight.particles(sl, ParticleTypes.SPLASH, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.05);
        } else if ((blockFlag & BLOCK_LAVA_DESTROY_ITEMS) != 0) {
            ConceptSight.particles(sl, ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 5, 0.25, 0.15, 0.25, 0.04);
        }
    }

    private static void emitSeveredFluidParticles(ServerLevel sl, BlockSeverSavedData data) {
        int emitted = 0;
        for (Map.Entry<Long, Integer> e : data.masks.entrySet()) {
            int m = e.getValue();
            if ((m & (BLOCK_FLOW | BLOCK_BURN | BLOCK_WATER_CUSHION | BLOCK_WATER_EXTINGUISH | BLOCK_LAVA_DESTROY_ITEMS)) == 0) {
                continue;
            }
            if (++emitted > 128) {
                break;
            }
            BlockPos pos = BlockPos.of(e.getKey());
            if (!sl.isLoaded(pos)) {
                continue;
            }
            if ((m & BLOCK_BURN) != 0) {
                ConceptSight.particles(sl, ParticleTypes.SNOWFLAKE, pos.getX() + 0.5, pos.getY() + 0.92, pos.getZ() + 0.5, 1, 0.28, 0.08, 0.28, 0.01);
            }
            if ((m & BLOCK_FLOW) != 0) {
                ConceptSight.particles(sl, ParticleTypes.END_ROD, pos.getX() + 0.5, pos.getY() + 0.85, pos.getZ() + 0.5, 1, 0.28, 0.08, 0.28, 0.005);
            }
            if ((m & BLOCK_WATER_EXTINGUISH) != 0) {
                ConceptSight.particles(sl, ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 1, 0.25, 0.05, 0.25, 0.01);
            }
            if ((m & BLOCK_WATER_CUSHION) != 0) {
                ConceptSight.particles(sl, ParticleTypes.CRIT, pos.getX() + 0.5, pos.getY() + 0.95, pos.getZ() + 0.5, 1, 0.25, 0.04, 0.25, 0.01);
            }
            if ((m & BLOCK_LAVA_DESTROY_ITEMS) != 0) {
                ConceptSight.particles(sl, ParticleTypes.ENCHANT, pos.getX() + 0.5, pos.getY() + 0.9, pos.getZ() + 0.5, 1, 0.28, 0.08, 0.28, 0.02);
            }
        }
    }

    private static void spreadFlowCloneCell(ServerLevel sl, BlockSeverSavedData data,
                                            ConcurrentHashMap<Long, Integer> stepMap,
                                            ConcurrentHashMap<Long, Long> cloneSourceMap,
                                            BlockPos parentPos, BlockPos target, BlockState srcState,
                                            int graftMask, int lightLevel, int cellFlowLevel) {
        if (!sl.isLoaded(target)) {
            return;
        }
        long rootSource = cloneSourceMap.getOrDefault(parentPos.asLong(), parentPos.asLong());
        sl.setBlock(target, srcState, 3);
        setBlockMaskAndGraft(sl, target, BLOCK_FLOW_CLONE, graftMask, 1.5f, lightLevel, "", cellFlowLevel);
        cloneSourceMap.put(target.asLong(), rootSource);
        data.setFlowSource(target.asLong(), rootSource);
        int nextStep = Math.max(0, cellFlowLevel - 1);
        stepMap.put(target.asLong(), nextStep);
        data.setFlowStep(target.asLong(), nextStep);
    }

    public static boolean canCloneFlowBlock(ServerLevel sl, BlockPos pos, BlockState state) {
        return !state.isAir()
                && state.getFluidState().isEmpty()
                && state.getRenderShape() == RenderShape.MODEL
                && state.getDestroySpeed(sl, pos) >= 0.0f
                && !state.hasBlockEntity()
                && state.isCollisionShapeFullBlock(sl, pos)
                && !state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
                && !state.hasProperty(BlockStateProperties.BED_PART)
                && !(state.getBlock() instanceof PistonHeadBlock)
                && !(state.getBlock() instanceof net.minecraft.world.level.block.FallingBlock);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingFall(LivingFallEvent event) {
        PistonDrive.landed(event.getEntity());
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide) {
            return;
        }
        BlockPos at = entity.blockPosition();
        BlockPos below = at.below();
        boolean cushioned = hasGraftFlag(entity.level(), at, GRAFT_WATER_CUSHION)
                || hasGraftFlag(entity.level(), below, GRAFT_WATER_CUSHION)
                || ModMechanicSeverHandler.hasActiveBlockSpecial(entity, "water_cushion");
        if (cushioned) {
            event.setDamageMultiplier(0.0f);
            event.setCanceled(true);
            if (entity.level() instanceof ServerLevel sl && event.getDistance() > 3.5f) {
                sl.sendParticles(ParticleTypes.SPLASH, entity.getX(), entity.getY() + 0.2, entity.getZ(),
                        16, 0.35, 0.1, 0.35, 0.08);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onHotFloorHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide || SERVER_POS_MASK.isEmpty()) {
            return;
        }
        BlockPos below = victim.blockPosition().below();
        BlockPos at = victim.blockPosition();
        if ((event.getSource().is(DamageTypes.IN_FIRE) || event.getSource().is(DamageTypes.ON_FIRE) || event.getSource().is(DamageTypes.LAVA))
                && (hasFlagInBox(victim.level(), victim.getBoundingBox().inflate(0.14), BLOCK_BURN | BLOCK_CLIMATE)
                || hasFlag(victim.level(), below, BLOCK_BURN | BLOCK_CLIMATE))) {
            victim.clearFire();
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_FREEZING)
                && (hasFlagInBox(victim.level(), victim.getBoundingBox().inflate(0.14), BLOCK_CLIMATE)
                || hasFlag(victim.level(), below, BLOCK_CLIMATE)
                || hasFlag(victim.level(), at, BLOCK_CLIMATE))) {
            victim.setTicksFrozen(0);
            event.setAmount(0.0f);
            event.setCanceled(true);
            return;
        }
        if (event.getSource().is(DamageTypes.HOT_FLOOR) || event.getSource().is(DamageTypes.CACTUS)
                || event.getSource().is(DamageTypes.SWEET_BERRY_BUSH)) {
            if (hasFlagInBox(victim.level(), victim.getBoundingBox().inflate(0.14), BLOCK_SPECIAL | BLOCK_CLIMATE | BLOCK_BURN)
                    || hasFlag(victim.level(), below, BLOCK_SPECIAL | BLOCK_CLIMATE | BLOCK_BURN)) {
                event.setAmount(0.0f);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickBlockSeveredFlow(PlayerInteractEvent.RightClickBlock event) {
        if (event.getLevel() instanceof ServerLevel sl && ItemMechanicInspector.isFlowSevered(event.getItemStack())) {
            Set<Long> q = PENDING_FREEZE_CHECKS.computeIfAbsent(sl.dimension(), d -> ConcurrentHashMap.newKeySet());
            BlockPos pos = event.getPos();
            q.add(pos.asLong());
            net.minecraft.core.Direction face = event.getFace();
            if (face != null) {
                q.add(pos.relative(face).asLong());
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onRightClickItemSeveredFlow(PlayerInteractEvent.RightClickItem event) {
        if (event.getLevel() instanceof ServerLevel sl && ItemMechanicInspector.isFlowSevered(event.getItemStack())) {
            var player = event.getEntity();
            Vec3 eye = player.getEyePosition();
            Vec3 look = player.getLookAngle();
            BlockHitResult hit = sl.clip(new net.minecraft.world.level.ClipContext(
                    eye, eye.add(look.scale(6.0)),
                    net.minecraft.world.level.ClipContext.Block.OUTLINE,
                    net.minecraft.world.level.ClipContext.Fluid.NONE, player));
            if (hit.getType() == HitResult.Type.BLOCK) {
                Set<Long> q = PENDING_FREEZE_CHECKS.computeIfAbsent(sl.dimension(), d -> ConcurrentHashMap.newKeySet());
                q.add(hit.getBlockPos().asLong());
                q.add(hit.getBlockPos().relative(hit.getDirection()).asLong());
            }
        }
    }

    @SubscribeEvent
    public static void onCropGrow(net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre event) {
        if (event.getLevel() instanceof ServerLevel sl && hasFlag(sl, event.getPos(), BLOCK_SPECIAL)) {
            event.setResult(net.neoforged.neoforge.event.level.block.CropGrowEvent.Pre.Result.DO_NOT_GROW);
        }
    }

    @SubscribeEvent
    public static void onBonemealSevered(BonemealEvent event) {
        if (event.getLevel() instanceof ServerLevel sl && hasFlag(sl, event.getPos(), BLOCK_SPECIAL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onSaplingGrowTree(net.neoforged.neoforge.event.level.BlockGrowFeatureEvent event) {
        if (event.getLevel() instanceof ServerLevel sl && hasFlag(sl, event.getPos(), BLOCK_SPECIAL)) {
            event.setCanceled(true);
        }
    }

    public static String describeBlockSpecialDetail(String spKind) {
        if (FluidBody.matches(spKind)) return FluidBody.hint(spKind);
        return switch (spKind == null ? "" : spKind) {
            case "energy_gen" -> "剥离产电；贴身变人形移动发电机（为附近机器与身上充能装备真实供电）";
            case "plant_growth" -> "贴身获得光合作用+骨粉直接催熟结出对应作物！";
            case "edible_block" -> "潜行右键世界方块或贴身变可食用蛋糕体（按G或空手右键啃食切片，最多 7 份有限次数）";
            case "tnt" -> "贴身遇火或踩红石原地引爆";
            case "chest" -> "贴身多出真实独立 27 格随身箱子（按G或他人右键打开！）";
            case "ender_chest" -> "按G或他人右键打开随身个人末影箱";
            case "crafting_table" -> "按G随时打开便携 3x3 工作台";
            case "anvil" -> "按G便携铁砧修装备，高空落地还能砸伤脚下敌人！";
            case "stonecutter" -> "按G随时打开便携切石机";
            case "enchanting_table" -> "按G随时打开便携附魔台";
            case "grindstone" -> "按G随时打开便携砂轮祛魔修装备";
            case "loom" -> "按G随时打开便携织布机";
            case "furnace" -> "随身自动熔炼背包矿石与生肉";
            case "hopper" -> "人形真空漏斗自动吸取周围掉落物进包";
            case "dispenser" -> "按G调用原版发射器/投掷器逻辑发射或投掷副手/背包物品";
            case "bed" -> "主世界按G设重生点；非自然维度潜行按G于脚下触发「刻意的游戏设计」床爆炸（有冷却）";
            case "sponge" -> "走过水面瞬间真实吸干周围大范围水体！";
            case "beacon" -> "向周围 16 格友军施加信标急迫+再生（潮涌核心则对水/雨中玩家施加潮涌能量）";
            case "note_block" -> "按G根据脚下方块音色与俯仰角演奏原版音符盒音阶";
            case "bell" -> "按G敲响钟声；若32格内存在袭击者则触发共鸣并高亮48格内袭击者";
            case "portal" -> "按G按来源传送门执行原版跨维传送（下界传送门往返主世界<->下界；末地传送门往返主世界<->末地）";
            case "redstone" -> "空主手右键红石线，化身电流。沿线移动，跳跃键通断，潜行还原。\n在外随身供电，贴给方块持续输出 15 级信号。";
            case "ice" -> "真实冰霜行者冻水成冰 + 冰面滑行 + 近战冻结敌人！";
            case "slime" -> "真实落地弹性回弹免摔伤（潜行停弹）";
            case "honey" -> "真实蜂蜜贴墙缓降 + 粘滞减速近身敌人";
            case "cobweb" -> "自身无视蛛网阻滞 + 攻击用蛛网死死困住敌人！";
            case "ladder" -> "自身贴任意实心墙直接攀爬（潜行挂壁悬停！）";
            case "soul_sand" -> "水下化身真实喷射气泡柱高速上浮！";
            case "magma" -> "免疫热伤 + 近战灼伤反击攻击者";
            case "fluid_flow_water" -> "物理液化·水：生物/玩家扁平化为流动水滩（钻1格缝隙/下坡流淌/免疫摔伤/灭火润土），空手桶可舀起生物；贴方块则源头流动！";
            case "fluid_flow_lava" -> "物理液化·岩浆：生物/玩家扁平化为熔岩流体（钻1格缝隙/粘稠流淌/遇水凝结黑曜石硬壳），岩浆桶可舀起；贴方块则熔岩流淌！";
            case "fluid_flow_fire" -> "物理液化·烈焰：生物/玩家化作扁平贴地流动火舌（钻缝隙/免疫摔伤/灼烧近身）；贴方块则蔓延烈焰！";
            case "water_cushion" -> "贴身或贴给方块获得真正免摔伤缓冲（落上去绝不掉摔落伤害）！";
            case "water_extinguish" -> "贴给任意方块自动扑灭接触者身上的火焰！";
            case "lava_burn", "fire_burn" -> "贴给水池造就烫人开水池，或贴给普通方块踩上去持续灼烧掉血！";
            case "lava_destroy_items" -> "切自岩浆的高温焚毁规则：也可作为防火耐岩浆护身！";
            default -> "剥离方块交互或功能法则";
        };
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onSeveredBlockInteract(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND
                && ConceptBladeAttachment.isConceptBlade(event.getEntity().getMainHandItem())) {
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        BlockPos pos = event.getPos();
        if (hasFlag(sl, pos, BLOCK_UI) && !BlockUiGraftManager.isInRemoteProxy()) {
            if (event.getEntity().isShiftKeyDown() && event.getItemStack().getItem() instanceof JsonTraitPaperItem) {
                event.setUseBlock(net.neoforged.neoforge.common.util.TriState.FALSE);
                return;
            }
            if (event.getHand() == net.minecraft.world.InteractionHand.MAIN_HAND && event.getEntity().isShiftKeyDown()
                    && event.getItemStack().isEmpty() && BlockUiGraftManager.getServerGraft(sl,pos) != null) return;
            event.setCanceled(true);
            return;
        }
        if (!hasFlag(sl, pos, BLOCK_SPECIAL)) {
            return;
        }
        String kind = detectBlockSpecialKind(sl, pos, sl.getBlockState(pos));
        if ("tnt".equals(kind)) {
            if (event.getItemStack().is(net.minecraft.world.item.Items.FLINT_AND_STEEL)
                    || event.getItemStack().is(net.minecraft.world.item.Items.FIRE_CHARGE)) {
                event.setCanceled(true);
            }
            return;
        }
        if ("edible_block".equals(kind) || "chest".equals(kind) || "ender_chest".equals(kind)
                || "crafting_table".equals(kind) || "anvil".equals(kind) || "stonecutter".equals(kind)
                || "enchanting_table".equals(kind) || "grindstone".equals(kind) || "loom".equals(kind)
                || "furnace".equals(kind) || "hopper".equals(kind) || "dispenser".equals(kind)
                || "bed".equals(kind) || "beacon".equals(kind)
                || "note_block".equals(kind) && !(sl.getBlockState(pos).getBlock() instanceof JukeboxBlock)
                || "bell".equals(kind) || sl.getBlockState(pos).getBlock() instanceof CampfireBlock) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncAllToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncAllToPlayer(sp);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer sp) {
            syncAllToPlayer(sp);
        }
    }

    private static void syncAllToPlayer(ServerPlayer sp) {
        ModNetwork.sendToPlayer(sp, SyncBlockSeverPacket.clearAll());
        ServerLevel sl = sp.serverLevel();
        BlockSeverSavedData data = BlockSeverSavedData.get(sl);
        int viewDist = Math.max(4, sp.server.getPlayerList().getViewDistance() + 1);
        ChunkPos playerChunk = sp.chunkPosition();
        java.util.Set<Long> allPos = new java.util.HashSet<>(data.masks.keySet());
        allPos.addAll(data.grafts.keySet());
        allPos.addAll(data.pistons.sites.surfaces.positions());
        for (Long key : allPos) {
            BlockPos pos = BlockPos.of(key);
            if (Math.abs((pos.getX() >> 4) - playerChunk.x) > viewDist
                    || Math.abs((pos.getZ() >> 4) - playerChunk.z) > viewDist
                    || !sl.isLoaded(pos)) {
                continue;
            }
            int m = data.masks.getOrDefault(key, 0);
            GraftEntry ge = data.grafts.get(key);
            if (m != 0 || ge != null || BlockSurfaces.view(sl,pos)!=null) {
                ModNetwork.sendToPlayer(sp, new SyncBlockSeverPacket(
                        pos, m,
                        ge != null ? ge.graftMask() : 0,
                        ge != null ? ge.hardness() : 1.5f,
                        ge != null ? ge.light() : 0,
                        ge != null ? ge.cropBlockId() : "",
                        ge != null ? ge.flowLevel() : 0,
                        sl.dimension().location().toString()
                ).withAmbience(sl));
            }
        }
    }

    @SubscribeEvent
    public static void onChunkUnWatch(ChunkWatchEvent.UnWatch event) {
        ServerLevel sl = event.getLevel();
        ConcurrentHashMap<Long, Set<Long>> dimIdx = SERVER_CHUNK_INDEX.get(sl.dimension());
        if (dimIdx != null && dimIdx.containsKey(event.getPos().toLong())
                || !ActionSites.get(sl).surfaces.inChunk(event.getPos().toLong()).isEmpty()) {
            ModNetwork.sendToPlayer(event.getPlayer(),
                    SyncBlockSeverPacket.clearChunk(event.getPos(), sl.dimension().location().toString()));
        }
    }

    @SubscribeEvent
    public static void onChunkWatch(ChunkWatchEvent.Watch event) {
        ServerLevel sl = event.getLevel();
        ConcurrentHashMap<Long, Set<Long>> dimIdx = SERVER_CHUNK_INDEX.get(sl.dimension());
        long chunk=event.getPos().toLong();
        Set<Long> positions = dimIdx==null ? null : dimIdx.get(chunk);
        var painted=ActionSites.get(sl).surfaces.inChunk(chunk);
        if (!painted.isEmpty()) {
            var union=new java.util.HashSet<>(painted);
            if (positions!=null) union.addAll(positions);
            positions=union;
        }
        if (positions==null || positions.isEmpty()) return;
        BlockSeverSavedData data = BlockSeverSavedData.get(sl);
        ServerPlayer sp = event.getPlayer();
        for (long packed : positions) {
            BlockPos pos = BlockPos.of(packed);
            int m = data.getMask(pos);
            GraftEntry ge = data.getGraft(pos);
            if (m != 0 || ge != null || BlockSurfaces.view(sl,pos)!=null) {
                ModNetwork.sendToPlayer(sp, new SyncBlockSeverPacket(
                        pos, m,
                        ge != null ? ge.graftMask() : 0,
                        ge != null ? ge.hardness() : 1.5f,
                        ge != null ? ge.light() : 0,
                        ge != null ? ge.cropBlockId() : "",
                        ge != null ? ge.flowLevel() : 0,
                        sl.dimension().location().toString()
                ).withAmbience(sl));
            }
        }
    }

    @SubscribeEvent
    public static void onLevelLoad(LevelEvent.Load event) {
        if (event.getLevel() instanceof ServerLevel sl) {
            BlockSeverSavedData.get(sl);
        }
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof Level lvl && lvl.isClientSide) {
            clearClientCaches();
        } else if (event.getLevel() instanceof ServerLevel sl) {
            ResourceKey<Level> dim = sl.dimension();
            SERVER_POS_MASK.remove(dim);
            SERVER_GRAFT_MAP.remove(dim);
            SERVER_GRAFT_FLAG_COUNTS.remove(dim);
            SERVER_SILENCE_COUNTS.remove(dim);
            SERVER_CHUNK_INDEX.remove(dim);
            DYNAMIC_LIGHT_POS.remove(dim);
            DYNAMIC_REDSTONE_POS.remove(dim);
            FLOW_REMAINING_STEPS.remove(dim);
            FLOW_SOURCE_OF_CLONE.remove(dim);
            PENDING_FREEZE_CHECKS.remove(dim);
            DIRECT_REDSTONE_POS.remove(dim);
            SERVER_GRAVITY_KIND.remove(dim);
            SERVER_SOUND_TRAP.remove(dim);
            SERVER_EDIBLE_DATA.remove(dim);
            PRE_PLACE_SNAPSHOTS.values().removeIf(s -> s.dim().equals(dim));
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        clearServerRuntimeCaches();
    }

    private static void clearServerRuntimeCaches() {
        SERVER_POS_MASK.clear();
        SERVER_GRAFT_MAP.clear();
        SERVER_GRAFT_FLAG_COUNTS.clear();
        SERVER_SILENCE_COUNTS.clear();
        SERVER_CHUNK_INDEX.clear();
        DYNAMIC_LIGHT_POS.clear();
        DYNAMIC_REDSTONE_POS.clear();
        FLOW_REMAINING_STEPS.clear();
        FLOW_SOURCE_OF_CLONE.clear();
        PENDING_FREEZE_CHECKS.clear();
        DIRECT_REDSTONE_POS.clear();
        SERVER_GRAVITY_KIND.clear();
        SERVER_SOUND_TRAP.clear();
        SERVER_EDIBLE_DATA.clear();
        PRE_PLACE_SNAPSHOTS.clear();
        ENTITY_LAST_LIGHT.clear();
        ENTITY_LAST_REDSTONE.clear();
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
    public static class ClientCleanup {
        @SubscribeEvent
        public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
            clearClientCaches();
        }
    }
}
