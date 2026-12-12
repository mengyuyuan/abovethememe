package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.AmbientPulsePacket;
import com.abovethememe.network.ModNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.PacketDistributor;
import net.minecraft.world.entity.LivingEntity;
import javax.annotation.Nullable;
import org.objectweb.asm.*;

import java.io.InputStream;

/** Discover the actual client display hook from the class resource. Loading or running client-only
 * code on a dedicated server is never required. Direction, power, colour etc. travel as state. */
public final class BlockAmbience {
    private BlockAmbience() {}
    public static final int[] EMPTY = {};
    private static final String DESC = "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/Level;"
            + "Lnet/minecraft/core/BlockPos;Lnet/minecraft/util/RandomSource;)V";

    private static final ClassValue<Boolean> ANIMATED = new ClassValue<>() {
        @Override protected Boolean computeValue(Class<?> type) {
            if (type == Block.class || !Block.class.isAssignableFrom(type) || type == StairBlock.class
                    || type == EndGatewayBlock.class) return false;
            String name = Type.getInternalName(type);
            try (InputStream file = type.getResourceAsStream("/" + name + ".class")) {
                if (file != null) {
                    ClassReader reader = new ClassReader(file);
                    if (!name.equals(reader.getClassName())) return false;
                    var scan = new Scan();
                    reader.accept(scan, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
                    if (scan.found) return scan.calls && !scan.needsHost;
                }
            } catch (Exception | LinkageError unavailable) {
                return false;
            }
            return get(type.getSuperclass());
        }
    };

    private static final class Scan extends ClassVisitor {
        boolean found, calls, needsHost;
        Scan() { super(Opcodes.ASM9); }
        @Override public MethodVisitor visitMethod(int access,String name,String desc,String signature,String[] exceptions) {
            if (!DESC.equals(desc) || !(name.equals("animateTick") || name.equals("m_214162_"))) return null;
            found = true;
            return new MethodVisitor(Opcodes.ASM9) {
                @Override public void visitMethodInsn(int code,String owner,String method,String desc,boolean itf) {
                    calls = true;
                    if (method.equals("getBlockEntity") || method.equals("m_7702_")
                            || method.equals("setBlock") || method.equals("m_7731_")
                            || method.equals("setBlockAndUpdate") || method.equals("m_46597_")
                            || method.equals("destroyBlock") || method.equals("m_46961_")) needsHost = true;
                }
            };
        }
    }

    public static boolean supports(BlockState state) {
        if (state == null || state.isAir() || !ANIMATED.get(state.getBlock().getClass())) return false;
        if (state.hasProperty(BlockStateProperties.LIT) && !state.getValue(BlockStateProperties.LIT)) return false;
        if ((state.getBlock() instanceof LeverBlock || state.getBlock() instanceof LightningRodBlock
                || state.getBlock() instanceof RepeaterBlock) && !state.getValue(BlockStateProperties.POWERED)) return false;
        if (state.is(Blocks.REDSTONE_WIRE) && state.getValue(BlockStateProperties.POWER) == 0) return false;
        if (state.is(Blocks.RESPAWN_ANCHOR) && state.getValue(RespawnAnchorBlock.CHARGE) == 0) return false;
        return true;
    }

    /** Shared visual lookup for machines in equipment or attached directly to a living entity. */
    @Nullable public static BlockState carriedMachine(net.minecraft.nbt.CompoundTag sheet) {
        if (!JsonTraitPaperItem.KIND_BLOCK_UI.equals(
                sheet.getString(JsonTraitPaperItem.TAG_PAPER_KIND))
                || sheet.getBoolean(BlockUiGraftManager.MUTED)
                || sheet.getBoolean(JsonTraitPaperItem.TAG_UI_REMOTE_LINK)
                || !sheet.getBoolean(JsonTraitPaperItem.TAG_UI_HAS_BE)) return null;
        var raw = sheet.getCompound(JsonTraitPaperItem.TAG_UI_STATE_NBT);
        if (raw.isEmpty()) return null;
        var state = net.minecraft.nbt.NbtUtils.readBlockState(
                net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup(), raw);
        if (!supports(state) || !raw.getString("Name").equals(
                sheet.getString(JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID))) return null;
        return state;
    }

    static String label(BlockState state) {
        Block b = state.getBlock();
        String name = b.getName().getString().replace('|',' ');
        String effect = b instanceof TorchBlock ? "火星与烟迹"
                : b instanceof CampfireBlock ? "火星与噼啪声"
                : b instanceof AbstractFurnaceBlock ? "炉火与烟声"
                : b instanceof NetherPortalBlock ? "传送门微粒与低鸣"
                : b instanceof EnchantmentTableBlock ? "书架符文"
                : b instanceof EnderChestBlock ? "末影微粒"
                : b instanceof CherryLeavesBlock ? "飘落花瓣"
                : b instanceof SporeBlossomBlock ? "孢子飘散" : "环境特效";
        return effect + " · " + name.substring(0,Math.min(name.length(),68));
    }

    static boolean pulse(ServerLevel level, Vec3 origin, BlockState source, @Nullable LivingEntity actor) {
        var pos = BlockPos.containing(origin);
        if (!level.isLoaded(pos) || !supports(source)) return false;
        ModNetwork.CHANNEL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                origin.x,origin.y,origin.z,48,level.dimension())), new AmbientPulsePacket(level.dimension().location(),
                pos,Block.getId(source), actor != null && actor.position().distanceToSqr(origin)<1.0e-6 ? actor.getId() : -1));
        return true;
    }
}
