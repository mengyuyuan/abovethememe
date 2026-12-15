package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.mixin.NativeButtonAccess;
import com.abovethememe.mixin.NativePlateAccess;
import com.abovethememe.mixin.NativeTargetAccess;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.BasePressurePlateBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.DaylightDetectorBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.ObserverBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.TargetBlock;
import net.minecraft.world.level.block.WeightedPressurePlateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Signal overlays. The host block, its existing power, inventory and scheduled ticks remain intact. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class GraftedRedstone {
    private static final String DATA = "switchData";
    private static final byte DAYLIGHT = 1, OBSERVER = 2, TARGET = 3;
    private static final int REMOTE_TICKS = 600;
    private static final int MAX_REMOTE = 128;
    private static final ThreadLocal<Double> PLATE_OFFSET = new ThreadLocal<>();
    private static final Map<ServerLevel, Map<BlockPos, Remote>> TEMPORARY = new IdentityHashMap<>();
    private record Remote(BlockPos pos, Block host, BlockState source, UUID owner, long until, CompoundTag data) {}

    private GraftedRedstone() {}

    public static boolean supports(BlockState source) {
        return source != null && (source.getBlock() instanceof LeverBlock || source.getBlock() instanceof ButtonBlock
                || source.getBlock() instanceof BasePressurePlateBlock || kind(source) != 0);
    }

    private static byte kind(BlockState source) {
        if (source.getBlock() instanceof DaylightDetectorBlock) return DAYLIGHT;
        if (source.getBlock() instanceof ObserverBlock) return OBSERVER;
        if (source.getBlock() instanceof TargetBlock) return TARGET;
        return 0;
    }

    public static String label(BlockState source) {
        if (!supports(source)) return "";
        if (kind(source) == DAYLIGHT) return source.getValue(DaylightDetectorBlock.INVERTED)
                ? "反相日光探测 · 操作切换" : "日光探测 · 操作反相";
        if (kind(source) == OBSERVER) return "侦测器 · 朝" + facingName(direct(source)) + "侦测 · 背面脉冲";
        if (kind(source) == TARGET) return "标靶 · 越近靶心信号越强";
        if (source.getBlock() instanceof LeverBlock) return "拉杆切换 · 再次操作断电";
        if (source.getBlock() instanceof ButtonBlock button) {
            NativeButtonAccess access = (NativeButtonAccess) button;
            return "按钮脉冲 · " + access.abovethememe$pulseTicks() + " 刻"
                    + (access.abovethememe$buttonType().canButtonBeActivatedByArrows() ? " · 箭矢可触发" : "");
        }
        return source.getBlock() instanceof WeightedPressurePlateBlock ? "测重感应 · 按数量供电" : "压力感应 · 保留原检测规则";
    }

    public static boolean cut(BlockGetter getter, BlockPos pos) {
        return getter != null && BlockEssence.severed(getter, pos, BlockEssence.SWITCH);
    }

    private static Direction direct(BlockState source) {
        if (source.getBlock() instanceof ObserverBlock) return source.getValue(ObserverBlock.FACING);
        if (!source.hasProperty(BlockStateProperties.ATTACH_FACE)) return Direction.UP;
        return switch (source.getValue(BlockStateProperties.ATTACH_FACE)) {
            case FLOOR -> Direction.UP;
            case CEILING -> Direction.DOWN;
            case WALL -> source.getValue(BlockStateProperties.HORIZONTAL_FACING);
        };
    }

    private static String facingName(Direction direction) {
        return switch (direction) {
            case UP -> "上";
            case DOWN -> "下";
            case NORTH -> "北";
            case SOUTH -> "南";
            case EAST -> "东";
            case WEST -> "西";
        };
    }

    /** Never trust serialized output direction or behavior. Rebuild them from the registered block. */
    public static CompoundTag restore(CompoundTag raw, BlockState source) {
        CompoundTag data = new CompoundTag();
        if (!supports(source)) return data;
        byte kind = kind(source);
        data.putByte("kind", kind);
        data.putByte("direction", (byte) direct(source).get3DDataValue());
        data.putByte("power", (byte) Mth.clamp(raw.getByte("power"), 0, 15));
        if (kind == DAYLIGHT) {
            data.putBoolean("inverted", raw.contains("inverted", Tag.TAG_BYTE) ? raw.getBoolean("inverted")
                    : source.getValue(DaylightDetectorBlock.INVERTED));
        } else if (raw.contains("next", Tag.TAG_LONG)) {
            data.putLong("next", raw.getLong("next"));
        }
        return data;
    }

    /** Prepare sensors immediately, before a front-side change or projectile can arrive. */
    public static void installed(ServerLevel level, BlockPos pos, CompoundTag paper) {
        BlockState source = BlockEssence.source(paper);
        if (!supports(source) || !level.isLoaded(pos)) return;
        CompoundTag data = restore(new CompoundTag(), source);
        paper.put(DATA, data);
        refreshShapes(level, pos, true, false);
        if (kind(source) == DAYLIGHT) sampleSky(level, pos, source, data);
    }

    public static void sever(ServerLevel level, BlockPos pos) {
        BlockState source = level.getBlockState(pos);
        if (!supports(source)) return;
        BlockState reset = source;
        if (source.hasProperty(BlockStateProperties.POWERED)) reset = reset.setValue(BlockStateProperties.POWERED, false);
        if (source.hasProperty(BlockStateProperties.POWER)) reset = reset.setValue(BlockStateProperties.POWER, 0);
        if (reset != source) level.setBlockAndUpdate(pos, reset);
        refreshShapes(level, pos, true, false);
        notifyCircuit(level, pos, source);
    }

    // A virtual switch never replaces the host's state. Neighbor power notifications alone
    // cannot turn an existing dust line into a junction or schedule an adjacent observer.
    static void refreshShapes(ServerLevel level, BlockPos pos, boolean connections, boolean powerChanged) {
        if (!level.isLoaded(pos)) return;
        BlockState host = level.getBlockState(pos);
        for (Direction side : Direction.values()) {
            BlockPos next = pos.relative(side);
            if (!level.isLoaded(next)) continue;
            Block block = level.getBlockState(next).getBlock();
            if ((connections && side.getAxis().isHorizontal() && block instanceof RedStoneWireBlock)
                    || (powerChanged && block instanceof ObserverBlock)) {
                level.neighborShapeChanged(side.getOpposite(), host, next, pos, Block.UPDATE_CLIENTS, 64);
            } else if (powerChanged) {
                observed(level, next, side.getOpposite());
            }
        }
    }

    private static void notifyCircuit(ServerLevel level, BlockPos pos, BlockState source) {
        if (!level.isLoaded(pos)) return;
        Block host = level.getBlockState(pos).getBlock();
        if (kind(source) == OBSERVER) {
            Direction facing = direct(source);
            BlockPos output = pos.relative(facing.getOpposite());
            if (level.isLoaded(output)) {
                level.neighborChanged(output, host, pos);
                level.updateNeighborsAtExceptFromFacing(output, host, facing);
            }
            return;
        }
        level.updateNeighborsAt(pos, host);
        if (kind(source) != 0) return;
        BlockPos support = pos.relative(direct(source).getOpposite());
        if (level.isLoaded(support)) level.updateNeighborsAt(support, host);
    }

    /** Call after unlinking the paper so neighboring circuits re-read the host's own output. */
    public static void detached(ServerLevel level, BlockPos pos, CompoundTag paper) {
        if (!level.isLoaded(pos)) return;
        BlockState host = level.getBlockState(pos);
        refreshShapes(level, pos, true, power(paper.getCompound(DATA)) > 0);
        level.updateNeighborsAt(pos, host.getBlock());
        if (paper.contains(DATA, Tag.TAG_COMPOUND)) {
            byte type = paper.getCompound(DATA).getByte("kind");
            if (type == DAYLIGHT || type == TARGET) return;
            Direction facing = Direction.from3DDataValue(paper.getCompound(DATA).getByte("direction"));
            BlockPos support = pos.relative(facing.getOpposite());
            if (level.isLoaded(support)) level.updateNeighborsAt(support, host.getBlock());
        }
    }

    private static int power(CompoundTag data) {
        return Mth.clamp(data.getByte("power"), 0, 15);
    }

    private static int strength(CompoundTag data, Direction face, boolean strong) {
        byte type = data.getByte("kind");
        if (strong && (type == DAYLIGHT || type == TARGET)) return 0;
        if ((strong || type == OBSERVER) && data.getByte("direction") != face.get3DDataValue()) return 0;
        return power(data);
    }

    private static boolean connects(CompoundTag data, Direction side) {
        return data.getByte("kind") != OBSERVER || data.getByte("direction") == side.get3DDataValue();
    }

    public static boolean connected(BlockGetter world, BlockPos pos, Direction side) {
        if (!(world instanceof ServerLevel level)) return false;
        if (CircuitParts.book(level).connected(pos,side) || ActionSites.get(level).surfaces.sensors.wired(pos.asLong())) return true;
        Map<BlockPos, Remote> hosts = TEMPORARY.get(level);
        Remote remote = hosts == null ? null : hosts.get(pos);
        if (remote != null && connects(remote.data, side) && level.isLoaded(pos)
                && level.getBlockState(pos).is(remote.host)) return true;
        CompoundTag paper = BlockEssence.switchPaper(level, pos);
        return paper != null && connects(paper.getCompound(DATA), side);
    }

    public static int signal(BlockGetter world, BlockPos pos, Direction face, boolean strong, int original) {
        if (!(world instanceof ServerLevel level)) return original;
        int amount = original;
        if (amount > 0 && cut(level, pos) && !BlockMechanicManager.hasGraftFlag(level, pos, BlockMechanicManager.GRAFT_REDSTONE)
                && !BlockMechanicManager.isDynamicRedstonePos(level, pos)) amount = 0;
        if (amount >= 15) return amount;
        if (ActionSites.get(level).surfaces.sensors.powered(pos.asLong())) return 15;
        amount=Math.max(amount,CircuitParts.book(level).signal(pos,face));
        CompoundTag paper = BlockEssence.switchPaper(level, pos);
        if (paper != null && paper.contains(DATA, Tag.TAG_COMPOUND)) {
            amount = Math.max(amount, strength(paper.getCompound(DATA), face, strong));
        }
        Map<BlockPos, Remote> hosts = TEMPORARY.get(level);
        Remote remote = hosts == null ? null : hosts.get(pos);
        if (remote != null && level.isLoaded(pos) && level.getBlockState(pos).is(remote.host)) {
            amount = Math.max(amount, strength(remote.data, face, strong));
        }
        return amount;
    }

    private static void change(ServerLevel level, BlockPos pos, BlockState source, CompoundTag data, int power, int delay) {
        int previous = power(data);
        data.putByte("direction", (byte) direct(source).get3DDataValue());
        data.putByte("power", (byte) Mth.clamp(power, 0, 15));
        if (delay > 0) data.putLong("next", level.getGameTime() + delay);
        else data.remove("next");
        if (previous == power) return;
        boolean pressed = power > 0;
        if (kind(source) == 0 && pressed != (previous > 0)) {
            if (source.getBlock() instanceof ButtonBlock button) {
                ((NativeButtonAccess)button).abovethememe$click(null, level, pos, pressed);
            } else if (source.getBlock() instanceof BasePressurePlateBlock plate) {
                var sounds = ((NativePlateAccess)plate).abovethememe$plateSounds();
                level.playSound(null, pos, pressed ? sounds.pressurePlateClickOn() : sounds.pressurePlateClickOff(),
                        SoundSource.BLOCKS, .3f, pressed ? .6f : .5f);
            } else if (source.getBlock() instanceof LeverBlock) {
                level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, .3f, pressed ? .6f : .5f);
            }
            level.gameEvent(null, pressed ? GameEvent.BLOCK_ACTIVATE : GameEvent.BLOCK_DEACTIVATE, pos);
        }
        if (pressed) level.sendParticles(DustParticleOptions.REDSTONE, pos.getX() + .5, pos.getY() + 1.08, pos.getZ() + .5,
                7, .18, .06, .18, 0);
        refreshShapes(level, pos, false, true);
        notifyCircuit(level, pos, source);
    }

    public static AABB plateBounds(AABB original) {
        Double offset = PLATE_OFFSET.get();
        return offset == null ? original : original.move(0, offset, 0);
    }

    private static int measure(ServerLevel level, BlockPos pos, NativePlateAccess plate) {
        var shape = level.getBlockState(pos).getCollisionShape(level, pos);
        double top = shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
        if (top == 1) return plate.abovethememe$measure(level, pos.above());
        Double previous = PLATE_OFFSET.get();
        PLATE_OFFSET.set(top);
        try {
            return plate.abovethememe$measure(level, pos);
        } finally {
            if (previous == null) PLATE_OFFSET.remove();
            else PLATE_OFFSET.set(previous);
        }
    }

    // A full-cube host occludes its own skylight. Sample just above its top face with the
    // original sky-darkening, sun-angle easing and 20-tick update cadence.
    private static boolean sampleSky(ServerLevel level, BlockPos pos, BlockState source, CompoundTag data) {
        int amount = level.getBrightness(LightLayer.SKY, pos.above()) - level.getSkyDarken();
        if (data.getBoolean("inverted")) amount = 15 - amount;
        else if (amount > 0) {
            float angle = level.getSunAngle(1);
            float nearest = angle < Mth.PI ? 0 : Mth.TWO_PI;
            amount = Math.round(amount * Mth.cos(angle + (nearest - angle) * .2f));
        }
        amount = Mth.clamp(amount, 0, 15);
        if (amount == power(data)) return false;
        change(level, pos, source, data, amount, 0);
        return true;
    }

    private static boolean scheduleObservation(ServerLevel level, Direction side, CompoundTag data) {
        if (data.getByte("kind") != OBSERVER || data.getByte("direction") != side.get3DDataValue()
                || power(data) > 0 || data.contains("next")) return false;
        data.putLong("next", level.getGameTime() + 2);
        return true;
    }

    /** Mirrors ObserverBlock.updateShape. No world scans or polling, even for a momentary input. */
    public static void observed(LevelAccessor accessor, BlockPos pos, Direction side) {
        if (!(accessor instanceof ServerLevel level)) return;
        if (level.getServer().isSameThread()) CircuitParts.book(level).observed(level,pos,side);
        if (BlockMechanicManager.hasAnyGraftInLevel(level, BlockMechanicManager.GRAFT_ABILITY)) {
            CompoundTag paper = BlockEssence.switchPaper(level, pos);
            if (paper != null && scheduleObservation(level, side, paper.getCompound(DATA)))
                BlockMechanicManager.BlockSeverSavedData.get(level).setDirty();
        }
        Map<BlockPos, Remote> hosts = TEMPORARY.get(level);
        Remote remote = hosts == null ? null : hosts.get(pos);
        if (remote != null && level.isLoaded(pos) && level.getBlockState(pos).is(remote.host))
            scheduleObservation(level, side, remote.data);
    }

    /** Runs at the block's actual projectile callback, after any Forge impact cancellation. */
    public static void hit(Level world, BlockState host, BlockHitResult hit, Projectile shot) {
        if (!(world instanceof ServerLevel level) || shot.level() != level) return;
        BlockPos pos = hit.getBlockPos();
        CompoundTag paper = BlockEssence.switchPaper(level, pos);
        CompoundTag stored = paper == null ? null : paper.getCompound(DATA);
        Map<BlockPos, Remote> hosts = TEMPORARY.get(level);
        Remote remote = hosts == null ? null : hosts.get(pos);
        boolean installed = stored != null && stored.getByte("kind") == TARGET;
        boolean projected = remote != null && host.is(remote.host) && remote.data.getByte("kind") == TARGET;
        if (!installed && !projected) return;
        int score = NativeTargetAccess.abovethememe$score(hit, hit.getLocation());
        int ticks = shot instanceof AbstractArrow ? 20 : 8;
        if (installed && power(stored) == 0) {
            change(level, pos, BlockEssence.source(paper), stored, score, ticks);
            BlockMechanicManager.BlockSeverSavedData.get(level).setDirty();
        }
        if (projected && power(remote.data) == 0) change(level, pos, remote.source, remote.data, score, ticks);
        if (shot.getOwner() instanceof ServerPlayer player && (!(host.getBlock() instanceof TargetBlock) || cut(level, pos))) {
            player.awardStat(Stats.TARGET_HIT);
            CriteriaTriggers.TARGET_BLOCK_HIT.trigger(player, shot, hit.getLocation(), score);
        }
    }

    private static boolean update(ServerLevel level, BlockPos pos, BlockState source, CompoundTag data, boolean manual) {
        boolean powered = power(data) > 0;
        if (kind(source) == DAYLIGHT) {
            // Vanilla's manual inversion samples even in dimensions lacking the periodic sky ticker.
            if (!manual) return level.getGameTime() % 20 == 0 && level.dimensionType().hasSkyLight()
                    && sampleSky(level, pos, source, data);
            data.putBoolean("inverted", !data.getBoolean("inverted"));
            level.gameEvent(null, GameEvent.BLOCK_CHANGE, pos);
            if (!sampleSky(level, pos, source, data)) refreshShapes(level, pos, false, true);
            return true;
        }
        if (source.getBlock() instanceof LeverBlock) {
            if (!manual) return false;
            change(level, pos, source, data, powered ? 0 : 15, 0);
            return true;
        }
        long now = level.getGameTime(), next = data.getLong("next");
        if (next > now && next - now <= 72000) return false;
        if (kind(source) == OBSERVER || kind(source) == TARGET) {
            if (manual || (!powered && !data.contains("next"))) return false;
            boolean begin = kind(source) == OBSERVER && !powered && next <= now && now - next < 2;
            change(level, pos, source, data, begin ? 15 : 0, begin ? 2 : 0);
            return true;
        }
        if (source.getBlock() instanceof ButtonBlock button) {
            var access = (NativeButtonAccess) button;
            boolean arrow = !manual && access.abovethememe$buttonType().canButtonBeActivatedByArrows()
                    && !level.getEntitiesOfClass(AbstractArrow.class, new AABB(pos).inflate(.1),
                    a -> a.isAlive() && !a.isIgnoringBlockTriggers()).isEmpty();
            boolean press = manual || arrow;
            if (!press && !powered) return false;
            change(level, pos, source, data, press ? 15 : 0, press ? access.abovethememe$pulseTicks() : 0);
            return true;
        }
        if (source.getBlock() instanceof BasePressurePlateBlock block) {
            var plate = (NativePlateAccess)block;
            int pressure;
            int interval;
            try {
                pressure = Mth.clamp(measure(level, pos, plate), 0, 15);
                interval = Mth.clamp(plate.abovethememe$sampleTicks(), 1, 72000);
            } catch (RuntimeException | LinkageError incompatible) {
                // A third-party plate may require a dedicated block entity that the host lacks.
                change(level, pos, source, data, 0, 100);
                AboveTheMemeMod.LOGGER.debug("Cannot sample pressure plate {} at {}", source, pos, incompatible);
                return true;
            }
            if (pressure == 0 && !powered) return false;
            change(level, pos, source, data, pressure, pressure > 0 ? interval : 0);
            return true;
        }
        return false;
    }

    public static void tick(ServerLevel level, BlockPos pos, BlockState source, CompoundTag paper) {
        if (!supports(source) || source.getBlock() instanceof LeverBlock || !level.isLoaded(pos)) return;
        if (!paper.contains(DATA, Tag.TAG_COMPOUND)) installed(level, pos, paper);
        if (update(level, pos, source, paper.getCompound(DATA), false)) {
            BlockMechanicManager.BlockSeverSavedData.get(level).setDirty();
        }
    }

    public static boolean activate(ServerLevel level, Vec3 center, @Nullable LivingEntity actor, BlockState source, CompoundTag paper) {
        if (!(actor instanceof ServerPlayer player) || player.level() != level || player.isSpectator() || !player.isAlive()
                || !player.mayBuild() || !supports(source)) return false;
        BlockPos pos = BlockPos.containing(center);
        if (BlockEssence.switchPaper(level, pos) != paper) return project(level, player, source);
        if (!level.isLoaded(pos) || !level.mayInteract(player, pos)) return false;
        if (!paper.contains(DATA, Tag.TAG_COMPOUND)) installed(level, pos, paper);
        CompoundTag data = paper.getCompound(DATA);
        boolean changed = update(level, pos, source, data, true);
        if (kind(source) == DAYLIGHT) {
            source = source.setValue(DaylightDetectorBlock.INVERTED, data.getBoolean("inverted"));
            BlockEssence.setSource(paper, source);
        }
        ConceptSight.tell(player, Component.literal(label(source) + " · 信号 " + power(data)), true);
        return changed || source.getBlock() instanceof BasePressurePlateBlock || kind(source) != 0;
    }

    /** A held item's switch is a bounded projection on the aimed block. No inventory or block data is copied. */
    private static boolean project(ServerLevel level, ServerPlayer player, BlockState source) {
        Vec3 start = player.getEyePosition();
        var hit = level.clip(new ClipContext(start, start.add(player.getLookAngle().scale(5)),
                ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (hit.getType() != HitResult.Type.BLOCK) return false;
        BlockPos pos = hit.getBlockPos().immutable();
        if (!level.isLoaded(pos) || !level.mayInteract(player, pos)
                || !player.mayUseItemAt(pos, hit.getDirection(), player.getMainHandItem())) return false;
        var interaction = CommonHooks.onRightClickBlock(player, InteractionHand.MAIN_HAND, pos, hit);
        if (interaction.isCanceled() || interaction.getUseBlock() == net.neoforged.neoforge.common.util.TriState.FALSE
                || interaction.getUseItem() == net.neoforged.neoforge.common.util.TriState.FALSE) return false;
        BlockState target = level.getBlockState(pos);
        if (target.isAir() || target.liquid()) return false;
        Map<BlockPos, Remote> hosts = TEMPORARY.computeIfAbsent(level, k -> new HashMap<>());
        Remote prior = hosts.get(pos);
        if (prior != null) {
            if (!prior.owner.equals(player.getUUID()) || prior.source.getBlock() != source.getBlock()
                    || source.getBlock() instanceof ButtonBlock) return false;
            // Shift+G cycles the player's active skills. Three plain casts arm, invert, then remove.
            if (kind(source) == DAYLIGHT && target.is(prior.host)
                    && prior.data.getBoolean("inverted") == prior.source.getValue(DaylightDetectorBlock.INVERTED)) {
                update(level, pos, prior.source, prior.data, true);
                ConceptSight.tell(player, Component.literal(prior.data.getBoolean("inverted")
                        ? "反相日光探测 · 再按撤下" : "日光探测 · 再按撤下"), true);
                return true;
            }
            release(level, hosts, prior);
            ConceptSight.tell(player, Component.literal("临时开关已撤下"), true);
            return true;
        }
        if (hosts.size() >= MAX_REMOTE) return false;
        var remote = new Remote(pos, target.getBlock(), source, player.getUUID(),
                level.getGameTime() + REMOTE_TICKS, restore(new CompoundTag(), source));
        hosts.put(pos, remote);
        refreshShapes(level, pos, true, false);
        if (kind(source) == DAYLIGHT) sampleSky(level, pos, source, remote.data);
        else update(level, pos, source, remote.data, true);
        ConceptSight.tell(player, Component.literal(label(source) + (source.getBlock() instanceof ButtonBlock
                ? "" : kind(source) == DAYLIGHT ? " · 投射 30 秒，再按反相、第三次撤下" : " · 临时投射 30 秒，再按撤下")), true);
        return true;
    }

    private static void release(ServerLevel level, Map<BlockPos, Remote> hosts, Remote remote) {
        if (!hosts.remove(remote.pos, remote)) return;
        if (hosts.isEmpty()) TEMPORARY.remove(level);
        refreshShapes(level, remote.pos, true, false);
        if (power(remote.data) > 0 && level.isLoaded(remote.pos)) {
            change(level, remote.pos, remote.source, remote.data, 0, 0);
        }
    }

    @SubscribeEvent
    public static void remoteTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        Map<BlockPos, Remote> hosts = TEMPORARY.get(level);
        if (hosts == null) return;
        for (Remote remote : List.copyOf(hosts.values())) {
            if (hosts.get(remote.pos) != remote) continue;
            if (level.getGameTime() >= remote.until || !level.isLoaded(remote.pos)
                    || !level.getBlockState(remote.pos).is(remote.host)) {
                release(level, hosts, remote);
                continue;
            }
            if (remote.source.getBlock() instanceof LeverBlock) continue;
            update(level, remote.pos, remote.source, remote.data, false);
            if (remote.source.getBlock() instanceof ButtonBlock && power(remote.data) == 0)
                release(level, hosts, remote);
        }
    }

    @SubscribeEvent
    public static void unloaded(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) TEMPORARY.remove(level);
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) {
        TEMPORARY.keySet().removeIf(level -> level.getServer() == event.getServer());
    }
}
