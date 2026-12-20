package com.abovethememe.core.authorbrush;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static com.abovethememe.core.authorbrush.InkData.Source.*;

/** The same inspection and write path is used for the live scene and the author's chronicle.
 * A failing optional port must not take away the ordinary words from the subject. */
final class SceneCompat {
    private SceneCompat() {}
    static boolean external(String namespace) {
        return !namespace.equals("minecraft") && !namespace.equals("abovethememe");
    }

    static void inspect(List<String> words,Supplier<List<String>> part) {
        try { words.addAll(part.get()); }
        catch (RuntimeException | LinkageError ex) {
            com.abovethememe.AboveTheMemeMod.LOGGER.debug("Cannot read optional brush fields",ex);
        }
    }
    private static boolean editable(Entity entity) {
        return !(entity instanceof Player) && external(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getNamespace());
    }
    private static CompoundTag snapshot(Entity entity) {
        CompoundTag full=new CompoundTag();
        entity.saveWithoutId(full);
        return full;
    }
    private static void load(Entity entity,CompoundTag full) {
        entity.load(full);
        entity.refreshDimensions();
    }
    static void entityWords(Entity entity,List<String> words) {
        if (editable(entity)) inspect(words,()->dataWords(snapshot(entity),MOB));
    }

    static Runnable entityEdit(Entity entity,Map<String,String> fields) {
        if (!InkData.requested(fields)) return ()->{};
        if (!editable(entity)) throw error("这里可以改写实际属性和装备，不能直接改写角色存档");
        var before=snapshot(entity);
        var plan=new InkData(before.copy(),MOB);
        plan.take(fields);
        return ()->{
            try {
                load(entity,plan.save());
                plan.verify(new InkData(snapshot(entity),MOB));
            } catch (RuntimeException | LinkageError failure) {
                load(entity,before);
                if (failure instanceof Mistake mistake) throw mistake;
                throw error("生物拒绝了这组数据，已还原这一笔");
            }
        };
    }

    static List<String> dataWords(CompoundTag tag,InkData.Source source) {
        var words=new ArrayList<String>();
        new InkData(tag,source).words(words);
        return words;
    }
    static void stackWords(ItemStack stack,List<String> words) {
        if (stack.isEmpty()) return;
        inspect(words,()->powerWords(battery(stack)));
        inspect(words,()->dataWords(QuillPort.stackData(stack),STACK));
    }
    static ItemStack revise(ItemStack stack,Map<String,String> remaining) {
        if (InkData.requested(remaining)) {
            var plan=new InkData(QuillPort.stackData(stack).copy(),STACK);
            plan.take(remaining);
            var read=QuillPort.stackFrom(stack,plan.save());
            if (!read.is(stack.getItem()) || read.getCount()!=stack.getCount())
                throw error("模组未能读回这件物品");
            plan.verify(new InkData(QuillPort.stackData(read),STACK));
            stack=read;
        }
        String energy=remaining.remove("储能");
        if (energy!=null) {
            int expected=charge(battery(stack),energy);
            var again=battery(stack);
            if (again==null || again.stored()!=expected) throw error("物品没有保存这次充放电");
        }
        return stack;
    }

    // Do not keep capability references across requests, slot replacements or block entity loads.
    record Battery(IntSupplier read,int capacity,BiFunction<Integer,Boolean,Integer> in,
                   BiFunction<Integer,Boolean,Integer> out) {
        int stored() { return read.getAsInt(); }
    }
    private static Battery battery(ItemStack stack) {
        var cell=QuillPort.battery(stack);
        return cell==null || cell.getMaxEnergyStored()<=0?null:
                new Battery(cell::getEnergyStored,cell.getMaxEnergyStored(),cell::receiveEnergy,cell::extractEnergy);
    }
    static final Direction[] SIDES={null,Direction.UP,Direction.DOWN,Direction.NORTH,Direction.SOUTH,Direction.EAST,Direction.WEST};
    static Battery battery(BlockEntity be) { return battery(be,null); }
    static Battery battery(BlockEntity be,String desired) {
        for (Direction face:SIDES) {
            var cell=QuillPort.battery(be,face);
            if (cell==null || cell.getMaxEnergyStored()<=0 || !cell.canReceive() && !cell.canExtract()) continue;
            var port=new Battery(cell::getEnergyStored,cell.getMaxEnergyStored(),cell::receiveEnergy,cell::extractEnergy);
            if (desired==null) return port;
            int now=port.stored(),target=chargeTarget(port,desired);
            if (target==now) return port;
            // A null-side view can expose the gauge but accept no writes. Ask the sided views too.
            if (target>now && cell.canReceive() && cell.receiveEnergy(target-now,true)>0 ||
                    target<now && cell.canExtract() && cell.extractEnergy(now-target,true)>0) return port;
        }
        return null;
    }
    static List<String> powerWords(Battery cell) {
        return cell==null?List.of():List.of("储能="+cell.stored(),"储能=满","储能=清空");
    }
    private static int chargeTarget(Battery cell,String value) {
        return switch(value) {
            case "满","充满","回满" -> cell.capacity();
            case "无","清空","放空" -> 0;
            default -> value.endsWith("%")?(int)Math.round(cell.capacity()*(number(value.substring(0,value.length()-1),0,100)/100.0))
                    :integer(value,0,cell.capacity());
        };
    }
    static int charge(Battery cell,String value) {
        if (cell==null) throw error("没有能完成这次充放电的接口，请检查机器的输入输出面");
        int target=chargeTarget(cell,value);
        int now=cell.stored();
        if (now<0 || now>cell.capacity()) throw error("储能接口返回了无效读数");
        var transfer=target>now?cell.in():cell.out();
        // Respect rate-limited ports. Bound work if a third-party handler reports tiny transfers.
        for (int calls=0;now!=target && calls<1024;calls++) {
            int need=Math.abs(target-now);
            int accepted=transfer.apply(need,true);
            if (accepted<=0 || accepted>need || accepted*(long)(1024-calls)<need) break;
            int moved=transfer.apply(accepted,false);
            int after=cell.stored();
            if (moved<=0 || moved>accepted || after!=now+(target>now?moved:-moved)) break;
            now=after;
        }
        if (now!=target) throw error("模组限制了充放电，试试更小的改变量");
        return target;
    }
}
