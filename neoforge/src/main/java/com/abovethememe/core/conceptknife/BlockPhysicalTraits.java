package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.network.OpenTraitSeverScreenPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

import javax.annotation.Nullable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;

/** The knife, harvest and falling-block paths share the same physical trait decomposition.
 * Flow's automatic light and collision are parts of the flow, not free extra papers. */
public final class BlockPhysicalTraits {
    private static final int LIQUID = GRAFT_FLOW_WATER | GRAFT_FLOW_LAVA;
    private static final int FLOW = LIQUID | GRAFT_FLOW_FIRE;
    private BlockPhysicalTraits() {}

    public static void installed(ServerLevel level, BlockPos pos, int before, boolean creative) {
        installed(level, pos, before, creative, ItemStack.EMPTY);
    }

    public static void installed(ServerLevel level, BlockPos pos, int before, boolean creative, ItemStack sheet) {
        int added = getGraftMask(level,pos) & ~before & ~(GRAFT_ABILITY | GRAFT_PORTAL_LINK);
        if (added != 0) {
            var data = BlockSeverSavedData.get(level);
            if (creative) data.creative(pos,data.creative(pos) | added);
            if (!sheet.isEmpty()) {
                var source = CutOrigin.read(ConceptRules.data(sheet));
                if (source != null) {
                    int flag = Integer.lowestOneBit(added);
                    if ((added & FLOW) != 0) flag = Integer.lowestOneBit(added & FLOW);
                    data.returns.lend(pos.asLong(), flag, source);
                }
            }
        }
    }

    static Map<Integer,ItemStack> sheets(ServerLevel level, BlockPos pos) {
        GraftEntry ge = getGraft(level,pos);
        if (ge == null || (ge.graftMask() & ~(GRAFT_ABILITY | GRAFT_PORTAL_LINK)) == 0
                || hasFlag(level,pos,BLOCK_FLOW_CLONE)) return Map.of();
        var result = new LinkedHashMap<Integer,ItemStack>();
        collectPhysicalPapers(result,ge,getBlockGravityKind(level,pos),getBlockSoundTrap(level,pos),
                getBlockEdibleData(level,pos),level.getBlockState(pos).getBlock().getName().getString());
        BlockSeverSavedData.get(level).returns.reissue(pos.asLong(), result);
        return result;
    }

    private static String key(int flag, ItemStack paper) {
        // Rebuild on the server to reject requests made before a bite, edit or previous retrieval.
        return "physical:" + flag + ":" + Integer.toHexString(StackData.getOrCreateTag(paper).hashCode());
    }

    private static String label(int flag, GraftEntry ge, ItemStack paper, ServerLevel level, BlockPos pos) {
        return switch (flag) {
            case GRAFT_HARDNESS -> ge.hardness() < 0 ? "不可破坏" : "硬度 " + ge.hardness();
            case GRAFT_LIGHT -> "光照 " + ge.light() + " 级";
            case GRAFT_BLAST -> "防爆抗性";
            case GRAFT_REDSTONE -> "红石供能";
            case GRAFT_NO_COLLISION -> "无碰撞穿透";
            case GRAFT_SOLID_COLLISION -> "实体碰撞";
            case GRAFT_PLANT_GROWTH -> "植物生长";
            case GRAFT_FLOW_WATER -> "水流";
            case GRAFT_FLOW_LAVA -> "岩浆流";
            case GRAFT_FLOW_FIRE -> "火焰蔓延";
            case GRAFT_WATER_CUSHION -> "落水缓冲";
            case GRAFT_BURN -> "灼烧";
            case GRAFT_WATER_EXTINGUISH -> "自动灭火";
            case GRAFT_GRAVITY -> "重力 · " + ("anvil".equals(getBlockGravityKind(level,pos)) ? "铁砧" : "沙砾");
            case GRAFT_BOUNCE -> "弹跳";
            case GRAFT_SLIPPERY -> "冰面滑动";
            case GRAFT_STICKY_HONEY -> "蜂蜜黏附";
            case GRAFT_STICKY_COBWEB -> "蛛网束缚";
            case GRAFT_TRANSPARENT -> "透明透光";
            case GRAFT_OPAQUE -> "不透明遮光";
            case GRAFT_EXPLOSIVE -> "爆炸";
            case GRAFT_CLIMATE_NETHER -> "下界热量";
            case GRAFT_CLIMATE_COLD -> "极寒";
            case GRAFT_SOUND_TRAP -> "声音 · " + getBlockSoundTrap(level,pos);
            case GRAFT_EDIBLE -> {
                var data = getBlockEdibleData(level,pos);
                yield data == null ? "可食用" : "可食用 · 剩 " + data.getInt("bitesLeft") + "/" + data.getInt("maxBites") + " 口";
            }
            default -> paper.getHoverName().getString();
        };
    }

    static void describe(ServerLevel level, BlockPos pos, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        var sheets = sheets(level,pos);
        if (sheets.isEmpty()) return;
        var ge = getGraft(level,pos);
        int creative = BlockSeverSavedData.get(level).creative(pos);
        sheets.forEach((flag,paper) -> {
            boolean repair = BlockReturn.oldOptics(level, pos, flag, paper) != 0;
            String detail = repair ? "旧版留下的同名光学特性。切开这一项即可还原方块自身的透光或遮光。"
                    : (creative & flag) != 0 ? "创造模式印记，切下只会清除。"
                    : flag == GRAFT_EDIBLE ? "保留剩余口数、营养和食物自带的效果。另贴的效果可单独取回。"
                    : (flag & FLOW) != 0 ? "取回流动性及其附带的光照或穿透能力。"
                    : "单独取回这项特性，其他能力和机器仍留在原处。";
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT,
                    BLOCK_RECOVER_ABILITY,key(flag,paper),(repair ? "[可还原] " : "[已赋予] ") + label(flag,ge,paper,level,pos),detail,false));
        });
    }

    static boolean recover(ServerLevel level, BlockPos pos, String key, @Nullable ServerPlayer receiver) {
        for (var entry : sheets(level,pos).entrySet()) {
            int flag = entry.getKey();
            ItemStack paper = entry.getValue();
            if (!key.equals(key(flag,paper))) continue;
            var data = BlockSeverSavedData.get(level);
            int repair = BlockReturn.oldOptics(level, pos, flag, paper);
            boolean refund = repair == 0 && (data.creative(pos) & flag) == 0;
            var ge = getGraft(level,pos);
            int remaining = ge.graftMask() & ~flag;
            int remove = flag;
            if ((flag & LIQUID) != 0 && (remaining & LIQUID) == 0) {
                remove |= GRAFT_NO_COLLISION;
                clearFlowSteps(level,pos);
                updateFlowLevel(level,pos,0);
            }
            int light = (remaining & GRAFT_FLOW_FIRE) != 0 ? 14 : (remaining & GRAFT_FLOW_LAVA) != 0 ? 12 : 0;
            boolean bundledLight = (flag == GRAFT_FLOW_LAVA && ge.light() == 12)
                    || (flag == GRAFT_FLOW_FIRE && ge.light() == 14);
            if (bundledLight) remove |= GRAFT_LIGHT;
            if (flag == GRAFT_GRAVITY) setBlockGravityKind(level,pos,"");
            if (flag == GRAFT_SOUND_TRAP) setBlockSoundTrap(level,pos,"");
            if (flag == GRAFT_EDIBLE) setBlockEdibleData(level,pos,null);
            clearSpecificGraftFlag(level,pos,remove);
            if (repair != 0) clearSpecificBlockFlag(level, pos, repair);
            if ((remove & GRAFT_LIGHT) != 0 && light > 0) applyBlockGraft(level,pos,GRAFT_LIGHT,1.5f,light);
            if (flag == GRAFT_REDSTONE) level.updateNeighborsAt(pos,level.getBlockState(pos).getBlock());
            if (refund && (receiver == null || !receiver.getInventory().add(paper))) Block.popResource(level,pos,paper);
            ConceptSight.sound(level, pos, SoundEvents.BOOK_PAGE_TURN,SoundSource.BLOCKS,0.8f,1.2f);
            return true;
        }
        return false;
    }
}
