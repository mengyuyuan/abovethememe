package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.RedstoneTorchBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.ComparatorMode;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Native components stay in the world. Only a selected step of their decision
 * changes, and already scheduled ticks keep their original deadline. */
public final class CircuitParts implements RuleLayer {
    static final String PREFIX="circuit:";
    enum Part {
        DELAY("delay","中继延时","贴给活塞延后收回，贴给推拉墙延后回拉或单独的推出。普通方块延后传递强度。"),
        LOCK("lock","侧面锁定","两侧有指向本格的中继器或比较器供电时，保持之前的输出。"),
        COMPARE("compare","比较","背面强度不低于侧面时原样输出，否则断电。"),
        SUBTRACT("subtract","作差","背面强度减去两侧较强的信号，最低为零。"),
        INVERT("invert","火把反相","背面断电时输出 15，通电时输出 0。"),
        EYE("eye","观察面","只看背面相邻方块的更新，等两刻再发两刻脉冲。"),
        PULSE("pulse","短脉冲","背面从无电变为有电，或宿主打开时，发出两刻脉冲。持续通电不连发。");

        final String key,title,hint;
        Part(String key,String title,String hint) { this.key=key; this.title=title; this.hint=hint; }
        static Part read(String key) {
            for (var part:values()) if (part.key.equals(key)) return part;
            return null;
        }
        boolean nativeTo(BlockState state) {
            return switch (this) {
                case DELAY,LOCK -> state.is(Blocks.REPEATER);
                case COMPARE,SUBTRACT -> state.is(Blocks.COMPARATOR) &&
                        (state.getValue(ComparatorBlock.MODE)==ComparatorMode.SUBTRACT)==(this==SUBTRACT);
                case INVERT -> state.is(Blocks.REDSTONE_TORCH) || state.is(Blocks.REDSTONE_WALL_TORCH);
                case EYE,PULSE -> state.is(Blocks.OBSERVER);
            };
        }
        int ticks(BlockState state) { return this==DELAY ? state.getValue(RepeaterBlock.DELAY)*2 : 0; }
        String title(int ticks) { return title+(this==DELAY ? " · "+ticks+" 游戏刻" : ""); }
        String detail() { return hint+"贴普通方块时，点中的面输出，背面输入。"; }
        String portable() {
            return switch (this) {
                case DELAY -> "随身发动时，活塞、推拉墙和中继器借用延时，其他方块等到时间发两刻脉冲。";
                case PULSE -> "随身发动时，立即从目标面发出两刻脉冲。";
                default -> hint+"瞄准面输出。持续信号可转移到另一格。";
            };
        }
    }

    record Sheet(Part part,int ticks,UUID id) {
        String key() { return part.key+"/"+ticks+"/"+id; }
        ItemStack paper() { return ConceptRules.paper(PREFIX+key(),"[红石] "+part.title(ticks),part.detail()); }
        static Sheet read(String key) {
            String[] f=key.split("/",-1);
            if (f.length!=3) return null;
            try {
                var part=Part.read(f[0]);
                int ticks=Integer.parseInt(f[1]);
                if (part==null || (part==Part.DELAY ? ticks<2 || ticks>8 || ticks%2!=0 : ticks!=0)) return null;
                return new Sheet(part,ticks,UUID.fromString(f[2]));
            } catch (IllegalArgumentException bad) { return null; }
        }
    }
    @Override public String prefix() { return PREFIX; }

    static CircuitBook book(ServerLevel level) {
        return BlockMechanicManager.BlockSeverSavedData.get(level).pistons.circuits;
    }
    static String side(Direction face) {
        return switch (face) {
            case EAST -> "东"; case WEST -> "西"; case UP -> "上"; case DOWN -> "下";
            case SOUTH -> "南"; case NORTH -> "北";
        };
    }
    static String source(Part part,BlockState state) { return "source/"+part.key+"/"+part.ticks(state); }
    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (!f.block()) {
            SignalGrants.list(f,rows);
            return;
        }
        if (!f.level().hasChunkAt(f.pos())) return;
        var state=f.level().getBlockState(f.pos());
        var book=book(f.level());
        book.describe(f.pos(),rows);
        for (var part:Part.values()) if (part.nativeTo(state)) {
            boolean missing=book.missing(f.pos(),part);
            rows.add(new TraitEntry(KIND_RULE,0,PREFIX+source(part,state),
                    "[红石] "+part.title(part.ticks(state)),part.detail(),missing));
        }
    }
    @Override public ItemStack cut(Focus f,String key) {
        if (!f.block()) {
            var sheet=key.startsWith("take/") ? Sheet.read(key.substring(5)) : null;
            return sheet!=null && SignalGrants.edit(f,sheet,false) ? sheet.paper() : ItemStack.EMPTY;
        }
        if (!f.level().hasChunkAt(f.pos())) return ItemStack.EMPTY;
        return book(f.level()).cut(f.level(),f.pos(),key);
    }
    @Override public boolean apply(Focus f,ItemStack stack,String key) {
        var sheet=Sheet.read(key);
        if (sheet==null) return false;
        if (!f.block()) return SignalGrants.edit(f,sheet,true);
        var face=f.face()==null ? f.actor().getDirection().getOpposite() : f.face();
        return book(f.level()).give(f.level(),f.pos(),face,sheet);
    }

    public static boolean unlocked(LevelReader world,BlockPos pos) {
        return world instanceof ServerLevel level && book(level).missing(pos,Part.LOCK);
    }
    public static int delay(Level world,BlockPos pos,int original) {
        return world instanceof ServerLevel level ? book(level).delay(pos,original) : original;
    }
    public static int sideInput(Level world,BlockPos pos,BlockState state,int input) {
        if (!(world instanceof ServerLevel level) || input==0) return input;
        var mode=state.getValue(ComparatorBlock.MODE);
        return book(level).missing(pos,mode==ComparatorMode.SUBTRACT ? Part.SUBTRACT : Part.COMPARE) ? 0 : input;
    }
    public static boolean torch(Level world,BlockPos pos,boolean input) {
        return world instanceof ServerLevel level && book(level).missing(pos,Part.INVERT) ? !input : input;
    }
    public static boolean observerCut(ServerLevel level,BlockPos pos) {
        var book=book(level);
        return book.missing(pos,Part.EYE) || book.missing(pos,Part.PULSE);
    }
    public static boolean defer(Level world,BlockPos pos,Block host,int action,int data) {
        return action!=0 && world instanceof ServerLevel level && book(level).defer(level,pos,host,action,data);
    }
    static void reevaluate(ServerLevel level,BlockPos pos,BlockState state) {
        if (state.is(Blocks.REPEATER)) {
            boolean lock=Blocks.REPEATER instanceof RepeaterBlock repeater && repeater.isLocked(level,pos,state);
            if (lock!=state.getValue(RepeaterBlock.LOCKED))
                level.setBlock(pos,state.setValue(RepeaterBlock.LOCKED,lock),Block.UPDATE_CLIENTS);
        }
        if (state.getBlock() instanceof RedstoneTorchBlock || state.is(Blocks.COMPARATOR))
            level.scheduleTick(pos,state.getBlock(),2);
        else if (state.is(Blocks.REPEATER))
            level.neighborChanged(pos,state.getBlock(),pos);
    }
}
