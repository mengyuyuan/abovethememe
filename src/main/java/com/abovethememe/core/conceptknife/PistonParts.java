package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockMechanicManager.BlockSeverSavedData;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.piston.PistonBaseBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** Store only deviations from the original block. In a piston event the low
 * three bits remain vanilla's direction. The same event reaches observers. */
public final class PistonParts implements RuleLayer {
    public static final int CHANGE_PULL=8, NO_PUSH=16, CHANGE_SOUND=32, CHANGE_HEAD=64;
    private static final int BITS=CHANGE_PULL|NO_PUSH|CHANGE_SOUND|CHANGE_HEAD;
    private static final int PLAIN=1, STICKY=2, CHEST=3, TRAPPED=4;

    enum Part {
        PULL("pull",CHANGE_PULL,"回拉方块","断电回拉。可贴给普通活塞、石墙、玩家、生物、物品和食物"),
        PUSH("push",NO_PUSH,"推出方块","切走后仍能空伸。可贴给墙面、玩家、生物、物品和食物"),
        HEAD("head",CHANGE_HEAD,"头部动画","切走后活塞头直接到位，仍能推拉。贴给箱子，打开时只演出一次伸缩"),
        SOUND("sound",CHANGE_SOUND,"伸缩声","可贴给箱子。打开时响起伸出声，关上时响起收回声");
        final String key,title,hint;
        final int bit;
        Part(String key,int bit,String title,String hint) {
            this.key=key; this.bit=bit; this.title=title; this.hint=hint;
        }
        static Part find(String key) {
            for (Part part:values()) if (part.key.equals(key)) return part;
            return null;
        }
        boolean portable() { return this==PUSH || this==PULL; }
        boolean supports(int type) {
            return type==PLAIN || type==STICKY || (this==SOUND || this==HEAD) && (type==CHEST || type==TRAPPED);
        }
        boolean nativeTo(int type) {
            return type==STICKY || type==PLAIN && this!=PULL;
        }
        ItemStack sheet() { return ConceptRules.paper("piston:"+key,"[活塞] "+title,hint); }
    }

    static final class Book {
        final ActionSites sites=new ActionSites();
        final CircuitBook circuits=new CircuitBook();
        final PistonSurfaces surfaces=new PistonSurfaces();
        final PistonTransit.Flights flights=new PistonTransit.Flights();
        void shift(ServerLevel level,BlockPos from,BlockPos to) {
            PistonTransit.shift(entries,from,to);
            circuits.shift(from,to);
            surfaces.shift(from,to);
            sites.shift(level,from,to);
        }
        boolean empty() { return flights.empty() && entries.isEmpty() && circuits.empty() && surfaces.empty() && sites.empty(); }
        boolean bound(BlockPos pos) { return entries.containsKey(pos.asLong()) || circuits.bound(pos) || surfaces.bound(pos) || sites.bound(pos); }
        private final Map<Long,Integer> entries=new HashMap<>();
        int changes(BlockPos pos,int type) {
            int value=entries.getOrDefault(pos.asLong(),0);
            return (value&7)==type ? value&BITS : 0;
        }
        void put(BlockPos pos,int type,int flags) {
            if ((flags&BITS)==0) entries.remove(pos.asLong());
            else entries.put(pos.asLong(),type|(flags&BITS));
        }
        void load(CompoundTag tag) {
            flights.load(tag);
            sites.load(tag);
            circuits.load(tag);
            surfaces.load(tag);
            var list=tag.getList("pistonParts",Tag.TAG_COMPOUND);
            for (int i=0;i<list.size();i++) {
                var entry=list.getCompound(i);
                int packed=entry.getInt("parts");
                int type=packed&7;
                if (type>=PLAIN && type<=TRAPPED && entry.contains("pos",Tag.TAG_LONG))
                    put(BlockPos.of(entry.getLong("pos")),type,packed);
            }
        }
        void save(CompoundTag tag) {
            flights.save(tag);
            sites.save(tag);
            circuits.save(tag);
            surfaces.save(tag);
            var list=new ListTag();
            entries.forEach((pos,value)->{
                var item=new CompoundTag();
                item.putLong("pos",pos);
                item.putInt("parts",value);
                list.add(item);
            });
            if (!list.isEmpty()) tag.put("pistonParts",list);
        }
    }

    private static int kind(BlockState state) {
        if (state.is(Blocks.PISTON)) return PLAIN;
        if (state.is(Blocks.STICKY_PISTON)) return STICKY;
        if (state.is(Blocks.CHEST)) return CHEST;
        if (state.is(Blocks.TRAPPED_CHEST)) return TRAPPED;
        return 0;
    }

    private static int type(Focus focus) {
        return focus.block() && focus.level().hasChunkAt(focus.pos())
                ? kind(focus.level().getBlockState(focus.pos())) : 0;
    }

    @Override public String prefix() { return "piston:"; }

    @Override public void list(Focus focus,List<TraitEntry> rows) {
        int type=type(focus);
        int flags=type==0 ? 0 : BlockSeverSavedData.get(focus.level()).pistons.changes(focus.pos(),type);
        for (Part part:Part.values()) {
            if (!part.supports(type)) {
                if (part.portable()) {
                    String description=PistonDrive.describe(focus,part);
                    if (description!=null) row(rows,part.key,"[已嫁接] "+part.title,description);
                }
                continue;
            }
            boolean changed=(flags&part.bit)!=0;
            if (!changed && !part.nativeTo(type)) continue;
            boolean taken=changed && part.nativeTo(type);
            String title=(changed && !taken ? "[已嫁接] " : "[活塞] ")+part.title;
            rows.add(new TraitEntry(KIND_RULE,0,prefix()+part.key,title,
                    taken ? "贴回对应的特性纸即可恢复" : part.hint,taken));
        }
    }

    private boolean toggle(Focus focus,Part part,boolean installing) {
        int type=type(focus);
        if (part==null) return false;
        if (!part.supports(type)) return part.portable() && PistonDrive.toggle(focus,part,installing);
        var data=BlockSeverSavedData.get(focus.level());
        int flags=data.pistons.changes(focus.pos(),type);
        boolean present=part.nativeTo(type) ^ ((flags&part.bit)!=0);
        if (present==installing) return false;
        data.pistons.put(focus.pos(),type,flags^part.bit);
        data.setDirty();
        return true;
    }

    @Override public ItemStack cut(Focus focus,String key) {
        Part part=Part.find(key);
        return toggle(focus,part,false) ? part.sheet() : ItemStack.EMPTY;
    }

    @Override public boolean apply(Focus focus,ItemStack paper,String key) {
        return toggle(focus,Part.find(key),true);
    }

    public static int eventData(Level world,BlockPos pos,int data) {
        if (!(world instanceof ServerLevel level)) return data;
        int type=kind(level.getBlockState(pos));
        if (type!=PLAIN && type!=STICKY) return data;
        return data|BlockSeverSavedData.get(level).pistons.changes(pos,type);
    }

    public static boolean pull(boolean sticky,int data) {
        return sticky ^ ((data&CHANGE_PULL)!=0);
    }

    public static void lid(Level level,BlockPos pos,BlockState state,int before,int after) {
        if (!(level instanceof ServerLevel server) || (before>0)==(after>0)) return;
        int type=kind(state);
        if (type!=CHEST && type!=TRAPPED) return;
        if (after>0) ActionSites.opened(server,pos);
        int parts=BlockSeverSavedData.get(server).pistons.changes(pos,type);
        if (after>0 && (parts&CHANGE_HEAD)!=0) PistonMotion.open(server,pos,state.getBlock());
        if ((parts&CHANGE_SOUND)!=0)
            level.playSound(null,pos,after>0 ? SoundEvents.PISTON_EXTEND : SoundEvents.PISTON_CONTRACT,
                    SoundSource.BLOCKS,.5f,after>0 ? .72f : .66f);
    }

    public static void removed(ServerLevel level,BlockPos pos,BlockState old,BlockState next) {
        if (level.getServer().isSameThread()) {
            PistonDrive.surfaces(level).removed(level,pos);
            CircuitParts.book(level).removed(level,pos,old,next);
        }
        int type=kind(old);
        if (type==0 && !old.is(Blocks.MOVING_PISTON)) return;
        // While retracting, the base itself becomes a moving block for two ticks.
        if ((type==PLAIN || type==STICKY) && old.getValue(PistonBaseBlock.EXTENDED)
                && next.is(Blocks.MOVING_PISTON)) return;
        var data=BlockSeverSavedData.get(level);
        var stored=data.pistons.entries.get(pos.asLong());
        if (stored==null) return;
        if (old.is(Blocks.MOVING_PISTON) && kind(next)==(stored&7)) return;
        data.pistons.entries.remove(pos.asLong());
        data.setDirty();
        for (Part part:Part.values()) {
            if ((stored&part.bit)!=0 && !part.nativeTo(stored&7))
                BlockHarvest.drop(level,pos,part.sheet());
        }
    }
}
