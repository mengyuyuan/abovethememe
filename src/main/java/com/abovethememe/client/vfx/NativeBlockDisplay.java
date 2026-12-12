package com.abovethememe.client.vfx;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.network.AmbientPulsePacket;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.entity.HumanoidArm;
import javax.annotation.Nullable;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;

/** Invoke display hooks only on the rendering client. The carrier's actual block, model and
 * inventory never change. There is no repeated network traffic for passive effects. */
@Mod.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = Dist.CLIENT)
public final class NativeBlockDisplay {
    private NativeBlockDisplay() {}
    private static final Long2ObjectOpenHashMap<BlockState[]> HOSTS = new Long2ObjectOpenHashMap<>();
    private static final Set<BlockState> FAILED = Collections.newSetFromMap(new IdentityHashMap<>());
    private static final RandomSource RANDOM = RandomSource.create();
    private record Pulse(BlockPos pos, BlockState source, int entityId, long expires) {}
    private static final ArrayDeque<Pulse> ACTIVE = new ArrayDeque<>();
    private static long lastTick = Long.MIN_VALUE;

    public static void clear() {
        HOSTS.clear();
        FAILED.clear();
        ACTIVE.clear();
        lastTick = Long.MIN_VALUE;
    }

    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) clear();
    }

    public static void forget(int x, int z) {
        HOSTS.keySet().removeIf((long key) -> BlockPos.getX(key) >> 4 == x && BlockPos.getZ(key) >> 4 == z);
        ACTIVE.removeIf(p -> p.pos.getX() >> 4 == x && p.pos.getZ() >> 4 == z);
    }

    public static void update(BlockPos pos,int[] ids) {
        if (ids.length == 0) {
            HOSTS.remove(pos.asLong());
            return;
        }
        var states = Arrays.stream(ids).distinct().mapToObj(Block::stateById)
                .filter(BlockAmbience::supports).toArray(BlockState[]::new);
        if (states.length == 0) HOSTS.remove(pos.asLong());
        else HOSTS.put(pos.asLong(),states);
    }

    /** Same sampling site as vanilla. Only selected positions incur a lookup, even for large bases. */
    public static void sample(Level level, BlockPos pos) {
        var machine = BlockUiGraftManager.clientMachineDisplay(pos);
        if (machine != null) display(level,pos,machine,null,null);
        if (HOSTS.isEmpty()) return;
        var states = HOSTS.get(pos.asLong());
        if (states != null) for (var state : states) {
            if (state != machine) display(level,pos,state,null,null);
        }
    }

    public static void pulse(AmbientPulsePacket packet) {
        Level level = Minecraft.getInstance().level;
        if (level == null || !level.dimension().location().equals(packet.dimension()) || !level.isLoaded(packet.pos())) return;
        var state = Block.stateById(packet.state());
        if (!BlockAmbience.supports(state)) return;
        ACTIVE.removeIf(p -> p.pos.equals(packet.pos()) && p.source == state);
        if (ACTIVE.size() >= 32) ACTIVE.removeFirst();
        ACTIVE.addLast(new Pulse(packet.pos(),state,packet.entityId(),level.getGameTime()+40));
        display(level,packet.pos(),state,level.getEntity(packet.entityId()),null);
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.isPaused()) return;
        long now = mc.level.getGameTime();
        if (lastTick == now) return;
        lastTick = now;
        for (var it = ACTIVE.iterator(); it.hasNext();) {
            var pulse = it.next();
            if (now >= pulse.expires || !mc.level.isLoaded(pulse.pos)) it.remove();
            else if ((pulse.expires-now)%3 == 0) {
                Entity caster = mc.level.getEntity(pulse.entityId);
                if (pulse.entityId!=-1 && caster==null) it.remove();
                else display(mc.level,pulse.pos,pulse.source,caster,null);
            }
        }
        if (now % 5 != 0) return;
        int remaining = 96;
        for (Entity entity : mc.level.entitiesForRendering()) {
            if (entity.isRemoved() || entity.isSpectator() || entity.isInvisibleTo(mc.player)
                    || entity.distanceToSqr(mc.player)>24*24) continue;
            if (entity instanceof LivingEntity living) {
                for (ItemStack stack : living.getAllSlots()) {
                    remaining -= equipped(entity,stack,remaining);
                    if (remaining <= 0) return;
                }
            } else if (entity instanceof ItemEntity item) remaining -= equipped(entity,item.getItem(),remaining);
            else if (entity instanceof ItemFrame frame) remaining -= equipped(entity,frame.getItem(),remaining);
            if (remaining <= 0) return;
        }
    }

    private static int equipped(Entity wearer,ItemStack stack,int budget) {
        if (!stack.hasTag() || !ConceptItemGrafting.hasAnyGraft(stack)) return 0;
        int used = 0;
        var entries = ConceptItemGrafting.getGraftedTraitsTag(stack);
        for (int i=0; i<Math.min(64,entries.size()) && used < budget; ++i) {
            var sheet = entries.getCompound(i).getCompound("paperTag");
            BlockState state = BlockEssence.family(sheet) == BlockEssence.AMBIENT
                    ? BlockEssence.source(sheet) : BlockAmbience.carriedMachine(sheet);
            if (BlockAmbience.supports(state)) {
                display(wearer.level(),wearer.blockPosition(),state,wearer,stack);
                used++;
            }
        }
        return used;
    }

    // Applies only during a borrowed callback. Leave direction, velocity, colour and particle
    // type intact. A native emitter inside a solid carrier must reach its visible surface.
    private record Anchor(BlockPos pos, Vec3 delta, double top, boolean nearCamera) {}
    @Nullable private static Anchor emitting;

    @Nullable public static Vec3 relocate(double x,double y,double z) {
        Anchor a = emitting;
        if (a == null || !Minecraft.getInstance().isSameThread()) return null;
        double height = y - a.pos.getY();
        if (a.top > 0 && height >= 0 && height < a.top + .015)
            y = a.pos.getY() + a.top + .02 + .08 * height;
        Vec3 out = a.delta.add(x,y,z);
        if (a.nearCamera && out.distanceToSqr(Minecraft.getInstance().gameRenderer.getMainCamera().getPosition()) < .32)
            return Vec3.ZERO;
        return out;
    }

    private static Anchor anchor(Level level, BlockPos pos, @Nullable Entity wearer, @Nullable ItemStack stack) {
        if (wearer == null) {
            var shape = level.getBlockState(pos).getCollisionShape(level,pos);
            return new Anchor(pos,Vec3.ZERO,shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y),false);
        }
        Minecraft mc = Minecraft.getInstance();
        boolean first = wearer == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson();
        Vec3 center = wearer.position().add(0,wearer.getBbHeight()*.54,0);
        if (wearer instanceof LivingEntity user) {
            boolean hand = stack == user.getMainHandItem() || stack == user.getOffhandItem();
            double side = (user.getMainArm()==HumanoidArm.RIGHT ? 1 : -1) * (stack==user.getOffhandItem() ? -1 : 1);
            double yaw = Math.toRadians(user.getYRot());
            Vec3 forward = new Vec3(-Math.sin(yaw),0,Math.cos(yaw));
            Vec3 right = new Vec3(-Math.cos(yaw),0,-Math.sin(yaw));
            if (first) {
                // Keep clouds away from the near plane even when the player looks down.
                center = user.getEyePosition().add(forward.scale(stack==null ? 1.75 : .95))
                        .add(right.scale(hand ? side*.76 : side*.98)).add(0,stack==null ? -.87 : -.71,0);
            } else if (hand) {
                center = center.add(forward.scale(.28)).add(right.scale(side*.43));
            }
        }
        return new Anchor(pos,center.subtract(Vec3.atCenterOf(pos)),0,first);
    }

    private static void display(Level level,BlockPos pos,BlockState source,@Nullable Entity wearer,@Nullable ItemStack stack) {
        if (emitting != null || FAILED.contains(source) || !level.isClientSide || !level.isLoaded(pos)) return;
        try {
            emitting = anchor(level,pos,wearer,stack);
            source.getBlock().animateTick(source,level,pos.immutable(),RANDOM);
        } catch (RuntimeException | LinkageError incompatible) {
            FAILED.add(source);
            AboveTheMemeMod.LOGGER.warn("Cannot replay {} on this carrier, skipping until next world",source,incompatible);
        } finally {
            emitting = null;
        }
    }
}
