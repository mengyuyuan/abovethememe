package com.abovethememe.core.authorbrush;

import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static com.abovethememe.core.authorbrush.InkSentence.*;

/** Fluids use the machine's real transfer API. Volume is expressed in millibuckets. */
final class SceneTanks {
    private SceneTanks() {}
    private record Content(Fluid fluid,int amount) {}

    static List<String> words(BlockEntity be) {
        var words=new ArrayList<String>();
        for (Direction side:SceneCompat.SIDES) {
            var handler=QuillPort.tanks(be,side);
            if (handler==null || handler.getTanks()==0) continue;
            for (int i=0;i<Math.min(32,handler.getTanks());i++) {
                var stack=handler.getFluidInTank(i);
                words.add("储罐"+(i+1)+"="+(stack.isEmpty()?"无":
                        BuiltInRegistries.FLUID.getKey(stack.getFluid())+" ×"+stack.getAmount()));
            }
            break;
        }
        return words;
    }

    private static Content desired(String value,Fluid current,int capacity) {
        if (SceneWriting.clear(value) || "放空".equals(value)) return new Content(Fluids.EMPTY,0);
        if (value.equals("满") || value.endsWith("%") || value.matches("[0-9]+")) {
            int n=value.equals("满")?capacity:value.endsWith("%")
                    ?(int)Math.round(capacity*(number(value.substring(0,value.length()-1),0,100)/100.0))
                    :integer(value,0,capacity);
            if (n>0 && current==Fluids.EMPTY) throw error("空罐需要指定流体，例如「储罐1=水 ×1000」");
            return new Content(current,n);
        }
        var part=amount(value,capacity,capacity);
        String id=switch(part.name()) {
            case "水" -> "minecraft:water";
            case "熔岩","岩浆" -> "minecraft:lava";
            default -> part.name();
        };
        var key=ResourceLocation.tryParse(id);
        var fluid=key==null?null:BuiltInRegistries.FLUID.getOptional(key).orElse(null);
        if (fluid==null || fluid==Fluids.EMPTY) throw error("没有这种流体，请用寻词选取");
        return new Content(fluid,part.count());
    }

    static Map<String,String> take(Map<String,String> fields) {
        var result=new java.util.LinkedHashMap<String,String>();
        fields.entrySet().removeIf(e->{
            if (!e.getKey().startsWith("储罐")) return false;
            result.put(e.getKey(),e.getValue());
            return true;
        });
        return result;
    }

    static void apply(BlockEntity be,String name,String value) {
        for (Direction side:SceneCompat.SIDES) {
            var handler=QuillPort.tanks(be,side);
            if (handler==null || handler.getTanks()==0) continue;
            int count=handler.getTanks();
            int index=integer(name.substring(2),1,count)-1;
            var before=IntStream.range(0,count).mapToObj(i->handler.getFluidInTank(i).copy()).toList();
            var stored=before.get(index);
            var liquid=stored.isEmpty()?Fluids.EMPTY:stored.getFluid();
            int capacity=handler.getTankCapacity(index);
            if (capacity<=0) throw error("这只储罐没有可用容量");
            var target=desired(value,liquid,capacity);
            boolean same=target.fluid()==liquid;
            int drain=stored.getAmount()-(same?target.amount():0);
            int fill=target.amount()-(same?stored.getAmount():0);
            if (drain>0 && !QuillPort.transfer(be,count,QuillPort.portion(stored,liquid,drain),false))
                throw error("机器无法排出指定的流体");
            if (fill>0 && !QuillPort.transfer(be,count,QuillPort.portion(stored,target.fluid(),fill),true))
                throw error("机器没有接收这种流体或数量");
            // Handler.fill chooses its own destination. Reject a redirect to any other tank.
            var check=QuillPort.tanks(be,side);
            if (check==null || check.getTanks()!=count) throw error("储罐结构发生变化");
            for (int i=0;i<count;i++) {
                var now=check.getFluidInTank(i);
                if (i==index && target.amount()==0) {
                    if (!now.isEmpty()) throw error("机器没有排空指定储罐");
                    continue;
                }
                var expected=i==index?QuillPort.portion(stored,target.fluid(),target.amount()):before.get(i);
                if (expected.isEmpty()? !now.isEmpty():!QuillPort.sameFluid(expected,now))
                    throw error("机器没有将流体留在指定的储罐");
            }
            return;
        }
        throw error("这里没有可用的流体储罐");
    }
}
