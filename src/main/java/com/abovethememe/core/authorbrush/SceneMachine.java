package com.abovethememe.core.authorbrush;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.IntFunction;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static com.abovethememe.core.authorbrush.SceneCompat.*;
import static com.abovethememe.core.authorbrush.InkData.Source.MACHINE;

/** Never infer an inventory from NBT. Use the exposed slots, including the Fabric Transfer bridge. */
final class SceneMachine {
    private SceneMachine() {}
    private record Slots(int size,IntFunction<ItemStack> get,BiConsumer<Integer,ItemStack> put) {}
    private record Edit(int index,ItemStack before,ItemStack after) {}

    private static Slots slots(BlockEntity be) {
        if (be instanceof Container inv && inv.getContainerSize()>0)
            return new Slots(inv.getContainerSize(),inv::getItem,(i,stack)->{
                if (!stack.isEmpty() && (!inv.canPlaceItem(i,stack) || stack.getCount()>inv.getMaxStackSize()))
                    throw error("槽位"+(i+1)+"不能放入这件物品");
                inv.setItem(i,stack.copy());
            });
        for (Direction side:SIDES) {
            var handler=QuillPort.slots(be,side);
            if (handler==null || handler.getSlots()==0) continue;
            return new Slots(handler.getSlots(),handler::getStackInSlot,(i,stack)->
                    changeSlot(be,handler.getSlots(),i,handler.getStackInSlot(i).copy(),stack));
        }
        return null;
    }

    // A null-side capability can be read-only, and many machines have separate input/output faces.
    // Only use a different face when the slot layout and the actual contents match the shown view.
    private static void changeSlot(BlockEntity be,int count,int index,ItemStack before,ItemStack after) {
        if (!before.isEmpty()) {
            boolean removed=false;
            for (Direction side:SIDES) {
                var port=QuillPort.slots(be,side);
                if (port==null || port.getSlots()!=count || !QuillPort.identical(port.getStackInSlot(index),before)
                        || !QuillPort.identical(port.extractItem(index,before.getCount(),true),before)) continue;
                removed=QuillPort.identical(port.extractItem(index,before.getCount(),false),before);
                break;
            }
            if (!removed) throw error("机器不允许取出槽位"+(index+1)+"的内容");
        }
        if (after.isEmpty()) return;
        for (Direction side:SIDES) {
            var port=QuillPort.slots(be,side);
            if (port==null || port.getSlots()!=count || !port.getStackInSlot(index).isEmpty()
                    || !port.insertItem(index,after.copy(),true).isEmpty()) continue;
            if (port.insertItem(index,after.copy(),false).isEmpty()) return;
            break;
        }
        throw error("机器不接受槽位"+(index+1)+"的改写");
    }
    private static boolean machineFields(BlockEntity be) {
        var id=BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
        return id!=null && external(id.getNamespace()) || be instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
    }
    private static boolean unopened(CompoundTag raw) {
        return raw.contains("LootTable") || raw.contains("loot_table");
    }
    static void words(BlockEntity be,List<String> words) {
        if (be==null || be.isRemoved()) return;
        inspect(words,()->powerWords(battery(be)));
        inspect(words,()->SceneTanks.words(be));
        inspect(words,()->{
            var raw=QuillPort.machineData(be);
            if (raw==null || unopened(raw)) return List.of();
            var list=new ArrayList<String>();
            if (machineFields(be)) list.addAll(dataWords(raw,MACHINE));
            var view=slots(be);
            if (view!=null) for (int i=0;i<Math.min(view.size(),64);i++) {
                String name="槽位"+(i+1);
                var stack=view.get().apply(i);
                list.add(name+"="+(stack.isEmpty()?"无":BuiltInRegistries.ITEM.getKey(stack.getItem())+" ×"+stack.getCount()));
                SceneMatter.nestedWords(list,name,stack);
            }
            return list;
        });
    }

    static Map<String,String> take(Map<String,String> fields) {
        var specific=new LinkedHashMap<String,String>();
        fields.entrySet().removeIf(e->{
            String k=e.getKey();
            if (!k.startsWith("数据.") && !k.startsWith("槽位") && !k.startsWith("储罐") && !k.equals("储能")) return false;
            specific.put(k,e.getValue());
            return true;
        });
        return specific;
    }
    private static List<Edit> edits(ServerPlayer author,BlockEntity be,Map<String,String> fields) {
        var out=new ArrayList<Edit>();
        if (fields.isEmpty()) return out;
        var view=slots(be);
        if (view==null) throw error("这台机器没有开放物品槽位");
        while (!fields.isEmpty()) {
            String slot=fields.keySet().iterator().next().split("[.]",2)[0];
            int index=integer(slot.substring(2),1,view.size())-1;
            if (!slot.equals("槽位"+(index+1))) throw error("槽位从 1 开始编号，如「槽位1=钻石」");
            var details=SceneMatter.takeNested(fields,slot);
            var before=view.get().apply(index).copy();
            var after=SceneMatter.contents(author,before,fields.remove(slot),details);
            if (!QuillPort.identical(before,after)) out.add(new Edit(index,before,after));
        }
        return out;
    }

    private record Plan(BlockEntity be,BlockState state,BlockState desired,InkData data,String power,Map<String,String> tanks,List<Edit> items) {
        void apply(ServerLevel level) {
            var pos=be.getBlockPos();
            if (level.getBlockEntity(pos)!=be) throw error("这台机器已被替换");
            if (!state.equals(desired)) {
                level.setBlock(pos,desired,3);
                if (!level.getBlockState(pos).equals(desired) || level.getBlockEntity(pos)!=be)
                    throw error("机器切换了结构，无法保存这次修改");
            }
            if (data!=null) QuillPort.loadMachine(be,data.save());
            int expected=power==null?-1:charge(battery(be,power),power);
            tanks.forEach((name,value)->SceneTanks.apply(be,name,value));
            for (var edit:items) {
                var view=slots(be);
                if (view==null || !QuillPort.identical(view.get().apply(edit.index()),edit.before()))
                    throw error("机器的槽位已经发生变化");
                view.put().accept(edit.index(),edit.after());
            }
            if (data!=null) {
                var written=QuillPort.machineData(be);
                if (written==null) throw error("无法核对机器数据");
                data.verify(new InkData(written,MACHINE));
            }
            if (power!=null) {
                var cell=battery(be,power);
                if (cell==null || cell.stored()!=expected) throw error("机器没有保留写入的储能");
            }
            if (!items.isEmpty()) {
                var actual=slots(be);
                for (var edit:items) if (actual==null ||
                        !QuillPort.identical(actual.get().apply(edit.index()),edit.after()))
                    throw error("机器没有保留槽位"+(edit.index()+1)+"的内容");
            }
            notifyWorld(level,be);
        }
    }

    private static void notifyWorld(ServerLevel level,BlockEntity be) {
        be.setChanged();
        var state=be.getBlockState();
        level.sendBlockUpdated(be.getBlockPos(),state,state,3);
        level.updateNeighbourForOutputSignal(be.getBlockPos(),state.getBlock());
    }

    static int apply(ServerPlayer author,ServerLevel level,BlockPos center,Map<BlockPos,BlockState> targets,
                     Map<String,String> specific) {
        var history=new LinkedHashMap<BlockPos,AuthorRollbackManager.BlockChangeRecord>();
        var plans=new ArrayList<Plan>();
        targets.forEach((pos,desired)->{
            var state=level.getBlockState(pos);
            var be=com.abovethememe.photo.BlockSnapshots.find(level,pos);
            if (be==null || be.isRemoved() || state.getBlock()!=desired.getBlock())
                throw error("请对准要改写的机器，先放好它再改内部数据");
            var before=AuthorRollbackManager.createSnapshotRecord(level,pos,state,"执笔");
            if (before==null) throw error("无法保存原机器，这一笔未写入");
            var raw=before.oldBeTag();
            if (raw==null || unopened(raw)) throw error("先打开容器，让里面的物品生成");
            var fields=new LinkedHashMap<>(specific);
            InkData data=null;
            if (InkData.requested(fields)) {
                if (!machineFields(be)) throw error("这个方块没有公开的机器数值");
                data=new InkData(raw.copy(),MACHINE);
                data.take(fields);
            }
            var power=fields.remove("储能");
            var tanks=SceneTanks.take(fields);
            var items=edits(author,be,fields);
            history.put(pos,before);
            plans.add(new Plan(be,state,desired,data,power,tanks,items));
        });
        AuthorRollbackManager.withSuppressedHistory(()->{
            int started=0;
            try {
                for (var plan:plans) {
                    started++;
                    plan.apply(level);
                }
            } catch (RuntimeException | LinkageError failure) {
                for (int i=started-1;i>=0;i--) {
                    var plan=plans.get(i);
                    var pos=plan.be().getBlockPos();
                    var saved=history.get(pos).oldBeTag();
                    if (!level.getBlockState(pos).equals(plan.state())) level.setBlock(pos,plan.state(),3);
                    var current=level.getBlockEntity(pos);
                    if (current==plan.be()) QuillPort.loadMachine(current,saved.copy());
                    else QuillPort.restoreContents(level,pos,plan.state(),saved.copy());
                    if (level.getBlockEntity(pos)!=null) notifyWorld(level,level.getBlockEntity(pos));
                }
                if (failure instanceof Mistake mistake) throw mistake;
                throw error("机器拒绝了这一笔，已尝试还原");
            }
        });
        AuthorRollbackManager.recordBatchBlockChanges(level,center,"执笔",history);
        return history.size();
    }
}
