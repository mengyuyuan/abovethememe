package com.abovethememe.core.authorbrush;

import com.abovethememe.item.AuthorBrushItem;
import net.minecraft.core.BlockPos;
import com.abovethememe.core.conceptknife.SkillInk;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.abovethememe.core.authorbrush.InkSentence.*;
import static com.abovethememe.core.authorbrush.SceneWriting.*;

/** Change a stack copy or a batch of real block states. No arbitrary NBT or command execution. */
final class SceneMatter {
    private SceneMatter() {}
    private static final Map<String,String> STATE_NAMES=Map.ofEntries(
            Map.entry("facing","朝向"),Map.entry("axis","轴向"),Map.entry("age","生长阶段"),
            Map.entry("lit","点亮"),Map.entry("waterlogged","含水"),Map.entry("powered","通电"),
            Map.entry("power","信号"),Map.entry("level","液位"),Map.entry("open","打开"),
            Map.entry("half","半部"),Map.entry("rotation","旋转"),Map.entry("moisture","湿度"),
            Map.entry("snowy","积雪"),Map.entry("layers","层数"),Map.entry("delay","延迟"),
            Map.entry("mode","模式"),Map.entry("type","类型"),Map.entry("shape","形状"),
            Map.entry("honey_level","蜂蜜"),Map.entry("extended","伸出"),Map.entry("persistent","常驻"),
            Map.entry("bites","已吃"),Map.entry("charges","充能"),Map.entry("distance","距离"),
            Map.entry("note","音高"),Map.entry("instrument","音色"),Map.entry("stage","阶段"));

    static List<String> itemWords(ItemStack stack) {
        List<String> words=new ArrayList<>();
        words.add("物品="+BuiltInRegistries.ITEM.getKey(stack.getItem()));
        words.add("数量="+stack.getCount());
        words.add("名称="+stack.getHoverName().getString());
        SkillInk.words(stack,words);
        if (stack.isDamageableItem()) words.add("耐久="+(stack.getMaxDamage()-stack.getDamageValue()));
        SceneCompat.stackWords(stack,words);
        QuillPort.enchantmentWords(stack,words);
        if (words.stream().noneMatch(w->w.startsWith("附魔="))) words.add("附魔=锋利 5");
        words.add("附魔=耐久 3");
        words.add("附魔=清除");
        String note=AuthorAnnotationManager.getAnnotationText(stack);
        if (note!=null && !note.isBlank()) words.add("批注="+note.replace('\n',' '));
        for (String v:List.of("引雷","烈焰","吸血","破甲","疾行","不朽","可食用","归位","清除"))
            words.add("批注="+v);
        return words;
    }

    static void nestedWords(List<String> words,String slot,ItemStack stack) {
        if (stack.isEmpty()) return;
        var sub=new ArrayList<String>();
        SkillInk.words(stack,sub);
        SceneCompat.stackWords(stack,sub);
        if (stack.isDamageableItem()) sub.add("耐久="+(stack.getMaxDamage()-stack.getDamageValue()));
        QuillPort.enchantmentWords(stack,sub);
        for (String word:sub) words.add(slot+"."+word);
    }
    static Map<String,String> takeNested(Map<String,String> fields,String slot) {
        var result=new LinkedHashMap<String,String>();
        String prefix=slot+".";
        fields.entrySet().removeIf(e->{
            if (!e.getKey().startsWith(prefix)) return false;
            result.put(e.getKey().substring(prefix.length()),e.getValue());
            return true;
        });
        return result;
    }
    static ItemStack contents(ServerPlayer writer,ItemStack current,String type,Map<String,String> details) {
        if (type!=null && clear(type)) {
            if (!details.isEmpty()) throw error("清空时无法同时修改物品");
            return ItemStack.EMPTY;
        }
        if (type!=null && details.putIfAbsent("物品",type)!=null) throw error("物品写了两遍");
        if (current.isEmpty() && !details.containsKey("物品")) throw error("这个位置没有物品");
        var base=current.isEmpty()?new ItemStack(Items.STICK):type==null?current:current.copyWithCount(1);
        return item(writer,base,details);
    }

    static ItemStack item(ServerPlayer author,ItemStack source,Map<String,String> fields) {
        if (source.getItem() instanceof AuthorBrushItem) throw error("请把要改写的物品放在另一只手");
        var remaining=new LinkedHashMap<>(fields);
        ItemStack next=source.copy();
        String type=remaining.remove("物品");
        int n=source.getCount();
        if (type!=null) {
            Amount amount=amount(type,n,Integer.MAX_VALUE);
            var key=ResourceLocation.tryParse(StoryDictionary.exactId("物品",amount.name()));
            var item=key==null?null:BuiltInRegistries.ITEM.getOptional(key).orElse(null);
            if (item==null || item==Items.AIR) throw error("找不到物品「"+amount.name()+"」，可以写模组ID");
            if (item!=source.getItem()) next=item.getDefaultInstance();
            n=amount.count();
        }
        if (remaining.containsKey("数量")) n=integer(remaining.remove("数量"),1,next.getMaxStackSize());
        if (n>next.getMaxStackSize()) throw error("这件物品最多堆叠 "+next.getMaxStackSize()+"，请同时写数量");
        next.setCount(n);
        next=SceneCompat.revise(next,remaining);
        SkillInk.revise(next,remaining);
        for (var pair:remaining.entrySet()) {
            String value=pair.getValue();
            switch (pair.getKey()) {
                case "名称","名字","命名" -> QuillPort.name(next,value);
                case "耐久","剩余耐久" -> {
                    if (!next.isDamageableItem()) throw error("这件物品没有耐久");
                    next.setDamageValue(next.getMaxDamage()-("满".equals(value)?next.getMaxDamage():integer(value,1,next.getMaxDamage())));
                }
                case "附魔" -> QuillPort.enchant(next,value);
                case "批注","朱批" -> AuthorAnnotationManager.applyExtendedAnnotation(next,clear(value)?"":value,
                        AuthorAnnotationManager.getBoundScript(next),author.getUUID());
                default -> throw error("物品没有「"+pair.getKey()+"」，可写名称、数量、耐久或批注");
            }
        }
        return next;
    }

    static List<String> blockWords(ServerLevel level,BlockPos site,BlockState state) {
        List<String> words=new ArrayList<>();
        words.add("方块="+BuiltInRegistries.BLOCK.getKey(state.getBlock()));
        for (var prop:state.getProperties()) addProperty(words,state,prop);
        SceneMachine.words(level.getBlockEntity(site),words);
        words.add("范围=2");
        words.add("填充=玻璃");
        words.add("高度=1");
        words.add("轮廓=圆盘");
        words.add("方块=空气");
        words.add("方块=钻石块");
        return words;
    }
    private static <T extends Comparable<T>> void addProperty(List<String> words,BlockState state,Property<T> prop) {
        String label=STATE_NAMES.getOrDefault(prop.getName(),prop.getName());
        String value=prop.getName(state.getValue(prop));
        String choices=prop.getValueClass()==Boolean.class || prop.getPossibleValues().size()>32?"":
                "\t"+String.join("|",prop.getPossibleValues().stream().map(prop::getName).toList());
        words.add(label+"="+switch(value){case "true" -> "开";case "false" -> "关";default -> value;}+choices);
    }
    static Block block(String text) {
        var key=ResourceLocation.tryParse(StoryDictionary.exactId("方块",text));
        var block=key==null?null:BuiltInRegistries.BLOCK.getOptional(key).orElse(null);
        if (block==null) throw error("找不到方块「"+text+"」，可直接写模组ID");
        return block;
    }

    private static Property<?> property(BlockState state,String name) {
        String key=switch(name) {
            case "生长","年龄","成熟度" -> "age";
            case "开合","开启" -> "open";
            case "方向" -> "facing";
            case "红石","强度" -> "power";
            case "亮起","点燃" -> "lit";
            default -> name.toLowerCase(Locale.ROOT);
        };
        for (var prop:state.getProperties())
            if (prop.getName().equals(key) || name.equals(STATE_NAMES.get(prop.getName()))) return prop;
        throw error("这种方块没有「"+name+"」");
    }
    private static <T extends Comparable<T>> BlockState set(BlockState state,Property<T> prop,String raw) {
        String name=prop.getName();
        String value=switch(raw.toLowerCase(Locale.ROOT)) {
            case "东" -> "east"; case "南" -> "south"; case "西" -> "west"; case "北" -> "north";
            case "上" -> "up"; case "下" -> "down"; case "上半" -> "top"; case "下半" -> "bottom";
            default -> raw.toLowerCase(Locale.ROOT);
        };
        if (prop.getValueClass()==Boolean.class) value=Boolean.toString(flag(raw));
        if (value.equals("成熟") || value.equals("最大"))
            value=prop.getName(java.util.Collections.max(prop.getPossibleValues()));
        T typed=prop.getValue(value).orElseThrow(()->error(STATE_NAMES.getOrDefault(name,name)+" 可写 "
                +String.join(" / ",prop.getPossibleValues().stream().map(prop::getName).limit(32).toList())));
        return state.setValue(prop,typed);
    }

    static BlockState state(BlockState base,Map<String,String> props) {
        for (var pair:props.entrySet()) base=set(base,property(base,pair.getKey()),pair.getValue());
        return base;
    }

    static int blocks(ServerPlayer author,ServerLevel level,BlockPos center,BlockState source,Map<String,String> fields) {
        var remaining=new LinkedHashMap<>(fields);
        String type=remaining.remove("方块"), fill=remaining.remove("填充");
        if (type!=null && fill!=null) throw error("「方块」替换同材质，「填充」覆盖整片，请选一种");
        var specific=SceneMachine.take(remaining);
        Area area=Area.take(remaining);
        int r=area.radius(),h=area.height();
        Block target=type!=null?block(type):fill!=null?block(fill):source.getBlock();
        BlockState base=target.defaultBlockState();
        Map<Property<?>,String> props=new LinkedHashMap<>();
        for (var pair:remaining.entrySet()) {
            var prop=property(base,pair.getKey());
            if (props.putIfAbsent(prop,pair.getValue())!=null) throw error("「"+pair.getKey()+"」写了两遍");
            base=set(base,prop,pair.getValue());
        }
        boolean retain=target==source.getBlock() && fill==null;
        Map<BlockPos,BlockState> next=new LinkedHashMap<>();
        for (int y=0;y<Math.abs(h);y++) for (int z=-r;z<=r;z++) for (int x=-r;x<=r;x++) {
            if (!area.contains(x,z)) continue;
            BlockPos pos=center.offset(x,y*Integer.signum(h),z);
            if (!editable(level,pos)) throw error("这片地形超出了已加载的范围");
            var original=level.getBlockState(pos);
            if (fill==null && original.getBlock()!=source.getBlock()) continue;
            BlockState result=base;
            if (retain) {
                result=original;
                for (var pair:props.entrySet()) result=set(result,pair.getKey(),pair.getValue());
            }
            if (!result.equals(original) || !specific.isEmpty()) next.put(pos,result);
        }
        if (next.isEmpty()) throw error("这一笔没有改变任何方块，请换一个值");
        if (!specific.isEmpty()) return SceneMachine.apply(author,level,center,next,specific);
        return replace(author,level,center,next);
    }

    /** Snapshot before neighbour updates can disturb the next cell (doors, plants, containers). */
    static int replace(ServerPlayer author,ServerLevel level,BlockPos center,Map<BlockPos,BlockState> next) {
        Map<BlockPos,AuthorRollbackManager.BlockChangeRecord> previous=new LinkedHashMap<>();
        Map<BlockPos,BlockState> original=new LinkedHashMap<>();
        next.forEach((pos,state)->{
            var before=level.getBlockState(pos);
            original.put(pos,before);
            if (!AuthorRollbackManager.rememberBeforeChange(previous,level,pos,before,"执笔"))
                throw error("无法保存原方块，这一笔未写入");
        });
        AuthorRollbackManager.withSuppressedHistory(()->next.forEach((pos,state)->{
            if (!level.setBlock(pos,state,3) || author==null || original.get(pos).is(state.getBlock()) || !state.hasBlockEntity()) return;
            // A bare setBlock leaves some modded machines without their default side configuration.
            // Only initialize a newly placed machine. Never replace an existing player's settings.
            var block=state.getBlock();
            if (!SceneCompat.external(BuiltInRegistries.BLOCK.getKey(block).getNamespace())) return;
            var be=level.getBlockEntity(pos);
            if (be==null || !be.getBlockState().is(block)) return;
            if (block.asItem() instanceof net.minecraft.world.item.BlockItem item && item.getBlock()==block)
                QuillPort.placed(level,be,author,item.getDefaultInstance());
        }));
        previous.entrySet().removeIf(e->level.getBlockState(e.getKey()).equals(original.get(e.getKey())));
        if (previous.isEmpty()) throw error("没有方块能保持这个状态，请检查支撑和红石信号");
        AuthorRollbackManager.recordBatchBlockChanges(level,center,"执笔",previous);
        return previous.size();
    }
}
