package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.RuleLayer.Focus;
import static com.abovethememe.core.conceptknife.TraitParts.Part.TIME;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_BLOCK_SOURCE_ID;

/** The left and right subcycles need not be the same length or come from the same recipe.
 * Store only timing and ancestry. Fuel, inventory, cooking progress and XP never leave the machine. */
public final class CookingTime {
    private static final String SCHEDULE="abovethememe:cooking_schedule";
    private static final String DURATION="abovethememe:cycle_ticks";
    private static final String CLOCK="abovethememe:egg_clock";
    private static final UUID LEGACY=new UUID(0,0);
    private static final String[] NAMES={"旧时间纸","熔炉","高炉","烟熏炉"};

    private record Origin(UUID id,int length,int kind) {
        int ticks(String path) {
            int n=length;
            for (int i=0;i<path.length();i++) {
                if (n<2) return 0;
                n=path.charAt(i)=='1' ? (n+1)/2 : n/2;
            }
            return n;
        }

        String name() { return NAMES[kind]+" "+length+" 刻"; }
    }

    /** Only mixed seams need child records. Two halves of the same original compress to one leaf. */
    private record Piece(String path,int ticks,Origin origin,Piece first,Piece second) {
        static Piece from(String path,Origin source) {
            return new Piece(path,source.ticks(path),source,null,null);
        }

        Piece half(boolean left) {
            if (origin==null) return left ? first : second;
            return from(path+(left ? '1':'2'),origin);
        }

        static Piece join(Piece a,Piece b) {
            if (a.path.isEmpty() || a.path.length()!=b.path.length() || a.path.equals(b.path)) return null;
            String parent=a.path.substring(0,a.path.length()-1);
            if (!b.path.startsWith(parent) || a.ticks+b.ticks>Short.MAX_VALUE) return null;
            if (a.origin!=null && a.origin.equals(b.origin)) return from(parent,a.origin);
            return a.path.endsWith("1") ? new Piece(parent,a.ticks+b.ticks,null,a,b)
                    : new Piece(parent,a.ticks+b.ticks,null,b,a);
        }

        String key() {
            StringBuilder key=new StringBuilder("time");
            for (int i=0;i<path.length();i++) key.append('/').append(path.charAt(i));
            return key.toString();
        }

        int bits() { return path.isEmpty() ? TIME.both : path.charAt(0)=='1' ? TIME.first : TIME.second; }

        String name() {
            String title=path.isEmpty() ? "熔炼时间" : path.charAt(0)=='1' ? "升温时间" : "保温时间";
            if (path.length()>1) {
                int index=0;
                for (int i=1;i<path.length();i++) index=index*2+(path.charAt(i)-'1');
                title+=" "+(index+1)+"/"+(1<<(path.length()-1));
            }
            return title+" · "+ticks+" 刻";
        }

        String summary() {
            if (origin!=null) return origin.name();
            return first.ticks+" 刻（"+first.kind()+"）＋"+second.ticks+" 刻（"+second.kind()+"）";
        }

        String kind() { return origin==null ? "混合" : NAMES[origin.kind]; }

        void flatten(ListTag list) {
            if (origin==null) {
                first.flatten(list);
                second.flatten(list);
                return;
            }
            var entry=new CompoundTag();
            entry.putString("path",path);
            entry.putUUID("source",origin.id);
            entry.putInt("length",origin.length);
            entry.putInt("kind",origin.kind);
            list.add(entry);
        }
    }

    private final UUID home;
    private final int nativeLength;
    private final List<Piece> slots;
    private final int ticks;

    private CookingTime(UUID home,int nativeLength,List<Piece> slots) {
        this.home=home;
        this.nativeLength=nativeLength;
        this.slots=List.copyOf(slots);
        this.ticks=slots.stream().mapToInt(Piece::ticks).sum();
    }

    int ticks() { return Math.max(1,ticks); }

    // Sort by the source interval. Prefix overlap would put two pieces in one position.
    private static CookingTime build(UUID home,int length,List<Piece> parts) {
        parts.sort(Comparator.comparing(Piece::path));
        List<Piece> ordered=new ArrayList<>();
        int total=0;
        for (var next:parts) {
            if (next.ticks<=0 || (total+=next.ticks)>Short.MAX_VALUE) return null;
            while (!ordered.isEmpty()) {
                var prev=ordered.get(ordered.size()-1);
                if (next.path.startsWith(prev.path)) return null;
                var joint=Piece.join(prev,next);
                if (joint==null) break;
                ordered.remove(ordered.size()-1);
                next=joint;
            }
            ordered.add(next);
        }
        return new CookingTime(home,length,ordered);
    }

    private int missing() {
        int result=TIME.both;
        for (var p:slots) if (p.path.length()<=1) result&=~p.bits();
        return result;
    }

    private boolean restored() {
        if (slots.size()!=1) return false;
        Piece p=slots.get(0);
        return p.path.isEmpty() && p.origin!=null && p.origin.id.equals(home) && p.ticks==nativeLength;
    }

    public static void save(CompoundTag data,CookingTime clock) {
        if (clock==null) {
            data.remove(SCHEDULE);
            return;
        }
        var record=new CompoundTag();
        record.putInt("v",1);
        record.putUUID("home",clock.home);
        record.putInt("native",clock.nativeLength);
        ListTag list=new ListTag();
        for (var p:clock.slots) p.flatten(list);
        record.put("leaves",list);
        data.put(SCHEDULE,record);
    }

    public static CookingTime load(CompoundTag data) {
        if (!data.contains(SCHEDULE,Tag.TAG_COMPOUND)) return null;
        var record=data.getCompound(SCHEDULE);
        int length=record.getInt("native");
        if (record.getInt("v")!=1 || !record.hasUUID("home") || length<1 || length>Short.MAX_VALUE
                || !record.contains("leaves",Tag.TAG_LIST)) return null;
        var list=record.getList("leaves",Tag.TAG_COMPOUND);
        var pieces=new ArrayList<Piece>();
        for (int i=0;i<list.size();i++) {
            var item=list.getCompound(i);
            String path=item.getString("path");
            int total=item.getInt("length"),kind=item.getInt("kind");
            // A native short-length cycle reaches one tick by depth 15. Legacy half sheets
            // can encode a full 32767 ticks and therefore need one additional division.
            if (path.length()>16 || !path.chars().allMatch(c->c=='1' || c=='2') || !item.hasUUID("source")
                    || kind<0 || kind>=NAMES.length || total<1 || total>(kind==0 ? 2 : 1)*Short.MAX_VALUE) return null;
            pieces.add(Piece.from(path,new Origin(item.getUUID("source"),total,kind)));
        }
        return build(record.getUUID("home"),length,pieces);
    }

    private static CookingTime existing(TraitParts.Source machine) {
        return machine.live()==null ? load(machine.saved()) : ((FurnaceCycle.Host)machine.live()).abovethememe$schedule();
    }

    private static int kind(Focus focus,TraitParts.Source machine) {
        if (machine.live()!=null) {
            var type=machine.live().getType();
            return type==BlockEntityType.FURNACE ? 1 : type==BlockEntityType.BLAST_FURNACE ? 2 : 3;
        }
        return switch(ConceptRules.data(focus.stack()).getString(TAG_BLOCK_SOURCE_ID)) {
            case "minecraft:furnace" -> 1;
            case "minecraft:blast_furnace" -> 2;
            default -> 3;
        };
    }

    private static CookingTime current(Focus focus,TraitParts.Source machine,boolean taking) {
        var clock=existing(machine);
        if (clock!=null) return clock;
        int mask=machine.missing()&TIME.both;
        UUID id=taking && mask==0 ? UUID.randomUUID() : LEGACY;
        var source=new Origin(id,machine.duration(),mask==0 ? kind(focus,machine) : 0);
        var slots=mask==TIME.both ? List.<Piece>of() :
                List.of(Piece.from(mask==0 ? "" : mask==TIME.first ? "2" : "1",source));
        return new CookingTime(id,machine.duration(),slots);
    }

    // Both loaders write int counters. Old machine papers may still contain shorts.
    private static void counter(CompoundTag saved,String key,int value) {
        if (saved.getInt(key)==value) return;
        if (saved.contains(key,Tag.TAG_SHORT)) saved.putShort(key,(short)value);
        else saved.putInt(key,value);
    }

    private void install(Focus focus,TraitParts.Source machine) {
        CookingTime next=restored() ? null : this;
        if (machine.live()==null) {
            var saved=machine.saved();
            save(saved,next);
            if (next==null && saved.getInt("CookTimeTotal")>0) {
                counter(saved,"CookTimeTotal",nativeLength);
                if (saved.getInt("CookTime")>=nativeLength) counter(saved,"CookTime",nativeLength-1);
            }
        } else {
            var host=(FurnaceCycle.Host)machine.live();
            host.abovethememe$schedule(next);
            if (next==null) FurnaceCycle.resumeNative(focus.level(),host,nativeLength);
        }
        machine.set(focus,(machine.missing()&~TIME.both)|missing());
    }

    private static void put(CompoundTag tag,Piece piece) {
        tag.putInt(DURATION,piece.ticks);
        save(tag,new CookingTime(LEGACY,piece.ticks,List.of(piece)));
    }

    // Pre-0.17 sheets and chickens carry the exact tick count and first/second mask only.
    private static Piece read(CompoundTag data,int bits) {
        int ticks=data.getInt(DURATION);
        if (ticks<1 || ticks>Short.MAX_VALUE) return null;
        if (data.contains(SCHEDULE)) {
            var clock=load(data);
            if (clock==null || clock.slots.size()!=1 || clock.ticks!=ticks) return null;
            var piece=clock.slots.get(0);
            return piece.bits()==bits ? piece : null;
        }
        if (bits!=TIME.both && bits!=TIME.first && bits!=TIME.second) return null;
        String path=bits==TIME.both ? "" : bits==TIME.first ? "1" : "2";
        return Piece.from(path,new Origin(LEGACY,path.isEmpty() ? ticks : 2*ticks,0));
    }

    private static Piece read(ItemStack paper) {
        if (paper.getCount()!=1 || !ConceptRules.special(paper)) return null;
        String key=ConceptRules.key(paper);
        if (!key.startsWith("part:time")) return null;
        var p=read(ConceptRules.data(paper),key.equals("part:time") ? TIME.both :
                key.startsWith("part:time/1") ? TIME.first : TIME.second);
        return p!=null && key.equals("part:"+p.key()) ? p : null;
    }

    private static Piece chickenClock(Chicken chicken) {
        var timer=chicken.getPersistentData().getCompound(CLOCK);
        return read(timer,timer.getInt("bits"));
    }

    static void afterEgg(Chicken chicken) {
        var clock=chickenClock(chicken);
        if (clock!=null) chicken.eggTime=clock.ticks;
    }

    private static ItemStack sheet(Piece piece) {
        String hint="来源 · "+piece.summary()+"。"+(piece.ticks>1 ? "可再切，" : "已到一刻，")+"可贴给鸡、缺件的炉或互补纸。";
        var stack=ConceptRules.paper("part:"+piece.key(),piece.name(),hint);
        put(ConceptRules.write(stack),piece);
        return stack;
    }

    private static void reshape(ItemStack paper,Piece p) {
        ConceptRules.write(paper).merge(ConceptRules.data(sheet(p)));
    }

    static void list(TraitParts rule,Focus focus,List<TraitEntry> rows,TraitParts.Source machine) {
        if (focus.target() instanceof Chicken hen) {
            var p=chickenClock(hen);
            if (p!=null) rule.row(rows,p.key(),"[产蛋] 取回"+p.name(),"来源 · "+p.summary()+"\n还剩 "+hen.eggTime+" 刻。取回后恢复原倒计时。");
        } else if (machine!=null) {
            var schedule=current(focus,machine,false);
            for (var p:schedule.slots) {
                String detail="全炉每份 "+schedule.ticks()+" 刻。取下后每份 "+Math.max(1,schedule.ticks-p.ticks)+" 刻。";
                rule.row(rows,p.key(),"[熔炼] "+p.name(),detail+"\n来源 · "+p.summary()+"。时间纸可接给鸡。");
                if (p.origin==null) listHalves(rule,rows,p,true);
            }
        } else {
            var p=read(focus.stack());
            if (p!=null && p.ticks>1) listHalves(rule,rows,p,false);
        }
    }

    private static void listHalves(TraitParts rule,List<TraitEntry> rows,Piece p,boolean installed) {
        for (int i=0;i<2;i++) {
            Piece take=p.half(i==0),keep=p.half(i!=0);
            rule.row(rows,take.key(),"[再切] "+take.name(),"来源 · "+take.summary()
                    +"\n"+(installed ? "炉中" : "纸上")+"保留 "+keep.name()+"。"+(take.ticks>1 ? "取下后还能继续拆。" : "已到一刻。"));
        }
    }

    static ItemStack cut(Focus focus,String key,TraitParts.Source machine) {
        if (focus.target() instanceof Chicken hen) {
            var p=chickenClock(hen);
            if (p==null || !p.key().equals(key)) return ItemStack.EMPTY;
            var data=hen.getPersistentData();
            hen.eggTime=Math.max(1,data.getCompound(CLOCK).getInt("prior"));
            data.remove(CLOCK);
            return sheet(p);
        }
        if (machine!=null) {
            var clock=current(focus,machine,true);
            for (var part:clock.slots) {
                Piece take=part,leave=null;
                if (!part.key().equals(key)) {
                    if (part.origin!=null) continue;
                    if (part.first.key().equals(key)) { take=part.first; leave=part.second; }
                    else if (part.second.key().equals(key)) { take=part.second; leave=part.first; }
                    else continue;
                }
                var slots=new ArrayList<>(clock.slots);
                slots.remove(part);
                if (leave!=null) slots.add(leave);
                build(clock.home,clock.nativeLength,slots).install(focus,machine);
                return sheet(take);
            }
        }
        var p=read(focus.stack());
        if (p!=null && p.ticks>1) {
            for (int i=0;i<2;i++) {
                Piece take=p.half(i==0);
                if (!take.key().equals(key)) continue;
                reshape(focus.stack(),p.half(i!=0));
                return sheet(take);
            }
        }
        return ItemStack.EMPTY;
    }

    static boolean apply(Focus focus,ItemStack paper,String key,TraitParts.Source machine) {
        Piece p=read(paper);
        if (p==null || !p.key().equals(key)) return false;
        if (focus.target() instanceof Chicken hen) {
            if (hen.getPersistentData().contains(CLOCK)
                    || NativeMobMechanicEngine.hasSeveredBio(hen,NativeMobMechanicEngine.BIO_CHICKEN_EGG)) return false;
            var timer=new CompoundTag();
            timer.putInt("bits",p.bits());
            timer.putInt("prior",hen.eggTime);
            put(timer,p);
            hen.getPersistentData().put(CLOCK,timer);
            hen.eggTime=p.ticks;
            ConceptSight.tell(focus.actor(), Component.literal("熔炼产蛋 · 每 "+p.ticks+" 刻一枚"),true);
            return true;
        }
        var sibling=read(focus.stack());
        if (sibling!=null) {
            var joint=Piece.join(p,sibling);
            if (joint==null) return false;
            reshape(focus.stack(),joint);
            return true;
        }
        if (machine==null) return false;
        var clock=current(focus,machine,false);
        var parts=new ArrayList<>(clock.slots);
        parts.add(p);
        var changed=build(clock.home,clock.nativeLength,parts);
        if (changed==null) return false;
        changed.install(focus,machine);
        return true;
    }
}
