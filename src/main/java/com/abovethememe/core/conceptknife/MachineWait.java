package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.WaitBook.Clock;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;
import net.minecraft.world.level.block.entity.HopperBlockEntity;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.WaitBook.*;

/** A movable interval. The vanilla containers retain their inventories, recipes and input/output checks. */
public final class MachineWait implements RuleLayer {
    private static final String LINK="abovethememe:machine_wait";
    private static final String PREFIX="wait:";
    private static final String START="interval", TAKE_FIRST="before", TAKE_LAST="after", RECALL="recall";

    /** Inspect the loader's data without allocating an empty tag on every untouched machine. */
    public interface Data { CompoundTag above$waitData(); }

    public interface Hopper {
        int above$delay();
        void above$delay(int ticks);
    }

    @Override public String prefix() { return PREFIX; }

    private static String site(ServerLevel level, BlockPos pos) {
        return level.dimension().location()+"/"+pos.asLong();
    }

    static BlockEntity machine(Focus f) {
        if (!f.block() || !f.actor().mayBuild() || !f.level().hasChunkAt(f.pos())
                || f.pos().distToCenterSqr(f.actor().position())>100
                || !f.level().getWorldBorder().isWithinBounds(f.pos())
                || !f.level().mayInteract(f.actor(),f.pos())) return null;
        var be=f.level().getChunkAt(f.pos()).getBlockEntity(f.pos());
        if (be==null || be.isRemoved() || MachineAutomation.disabled(be)) return null;
        return be.getType()==BlockEntityType.HOPPER || be.getType()==BlockEntityType.BREWING_STAND ? be : null;
    }

    private static Clock link(BlockEntity be) {
        if (!(be.getLevel() instanceof ServerLevel level)) return null;
        var tag=((Data)be).above$waitData();
        if (tag==null || !tag.hasUUID(LINK)) return null;
        var clock=WaitLedger.get(level.getServer()).get(tag.getUUID(LINK));
        if (clock==null) return null;
        var here=site(level,be.getBlockPos());
        if (be instanceof HopperBlockEntity && here.equals(clock.source)) return clock;
        return be instanceof BrewingStandBlockEntity && here.equals(clock.brewer) ? clock : null;
    }

    static boolean attached(BlockEntity be) {
        return BrewProgress.attached(be) || (be instanceof HopperBlockEntity || be instanceof BrewingStandBlockEntity) && link(be)!=null;
    }

    private static void mark(BlockEntity be, Clock clock) {
        if (clock==null) be.getPersistentData().remove(LINK);
        else be.getPersistentData().putUUID(LINK,clock.id);
        be.setChanged();
    }

    private record Slip(Clock clock,int mask) {}

    private static Slip read(WaitBook book, ItemStack paper) {
        if (paper.getCount()!=1 || !ConceptRules.special(paper)) return null;
        String key=ConceptRules.key(paper);
        if (!key.startsWith(PREFIX)) return null;
        var parts=key.substring(PREFIX.length()).split("/",-1);
        if (parts.length!=2) return null;
        try {
            var clock=book.get(UUID.fromString(parts[0]));
            if (clock==null) return null;
            int mask=clock.match(UUID.fromString(parts[1]));
            return mask==0 ? null : new Slip(clock,mask);
        } catch (IllegalArgumentException ignored) { return null; }
    }

    private static ItemStack write(Clock c,int mask) {
        String name=switch (mask) {
            case BEFORE -> "启动前等待 · 4 刻";
            case AFTER -> "出料后等待 · 4 刻";
            default -> "两次搬运间的等待 · 8 刻";
        };
        String hint=switch (mask) {
            case BEFORE -> "接回原漏斗，收到货物后先等。副手放同源后段，潜行对空右键拼回。";
            case AFTER -> "贴给酿造台，完成一批后等 4 刻。可接回原漏斗。副手放同源前段，潜行对空右键拼回。";
            default -> c.canSplit() ? "可再切为前后两段。贴回原漏斗恢复原版搬运。"
                    : "切取时仅剩 1 刻，不能再拆。贴回原漏斗恢复原版搬运。";
        };
        UUID ticket=mask==AFTER ? c.after : c.before;
        return ConceptRules.paper(PREFIX+c.id+"/"+ticket,"漏斗 · "+name,hint);
    }

    private static boolean owns(Focus f, Clock c) {
        return f.actor().getUUID().equals(c.owner) || f.actor().hasPermissions(2);
    }

    @Override public void list(Focus f,List<TraitEntry> entries) {
        if (f.item() && ConceptRules.key(f.stack()).startsWith(PREFIX)) {
            var slip=read(WaitLedger.get(f.level().getServer()),f.stack());
            if (slip!=null && slip.mask==WHOLE && slip.clock.canSplit()) {
                int remaining=slip.clock.paperTime;
                row(entries,TAKE_FIRST,"[再切] 启动前等待 · 4 刻","切取时余量分得 "+(remaining+1)/2+" 刻。后段留在原纸。");
                row(entries,TAKE_LAST,"[再切] 出料后等待 · 4 刻","切取时余量分得 "+remaining/2+" 刻。前段留在原纸。");
            }
            return;
        }
        var be=machine(f);
        if (be==null) return;
        var c=link(be);
        if (be instanceof HopperBlockEntity) {
            if (c==null) {
                row(entries,START,"[漏斗] 两次搬运间的等待 · 8 刻","仅切走等待，库存和朝向不变。每刻最多成功搬运一次。");
                return;
            }
            String suffix="当前还需 "+c.ticksLeft()+" 刻。";
            if ((c.installed() & BEFORE)!=0) row(entries,TAKE_FIRST,"[漏斗] 取回启动前等待",suffix);
            if ((c.installed() & AFTER)!=0) row(entries,TAKE_LAST,"[漏斗] 取回出料后等待",suffix);
            if (owns(f,c)) row(entries,RECALL,"[漏斗] 召回整张等待纸",suffix+"使旧纸和外接等待失效。贴回此处可恢复。");
        } else if (c!=null) {
            row(entries,TAKE_LAST,"[酿造] 取回出料后等待","暂停剩余 "+c.brewPause+" 刻。瓶子、材料与燃料留在原处。");
        }
    }

    @Override public ItemStack cut(Focus f,String key) {
        var book=WaitLedger.get(f.level().getServer());
        int mask=TAKE_FIRST.equals(key) ? BEFORE : TAKE_LAST.equals(key) ? AFTER : 0;
        if (f.item()) {
            var slip=read(book,f.stack());
            if (mask==0 || slip==null || slip.mask!=WHOLE || !slip.clock.canSplit()) return ItemStack.EMPTY;
            Clock c=slip.clock;
            c.issue(BEFORE);
            c.issue(AFTER);
            WaitLedger.reshape(f.stack(),write(c,WHOLE^mask));
            book.dirty.run();
            return write(c,mask);
        }
        var be=machine(f);
        if (be==null) return ItemStack.EMPTY;
        var c=link(be);
        if (be instanceof HopperBlockEntity hopper) {
            if (c==null) {
                if (!START.equals(key)) return ItemStack.EMPTY;
                var timer=(Hopper)hopper;
                c=book.start(site(f.level(),f.pos()),f.actor().getUUID(),timer.above$delay());
                timer.above$delay(0);
                mark(be,c);
                return write(c,WHOLE);
            }
            if (RECALL.equals(key) && owns(f,c)) {
                mask=WHOLE;
                c.paperTime=c.remaining>0 ? c.remaining : INTERVAL;
            } else if (mask==0 || (c.installed() & mask)!=mask) return ItemStack.EMPTY;
        } else {
            if (mask!=AFTER || c==null) return ItemStack.EMPTY;
            mark(be,null);
        }
        c.issue(mask);
        book.dirty.run();
        return write(c,mask);
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var book=WaitLedger.get(f.level().getServer());
        var slip=read(book,paper);
        if (slip==null || !ConceptRules.key(paper).equals(PREFIX+key)) return false;
        Clock c=slip.clock;
        if (f.item()) {
            var other=read(book,f.stack());
            if (other==null || other.clock!=c || (slip.mask^other.mask)!=WHOLE) return false;
            c.issue(WHOLE);
            WaitLedger.reshape(f.stack(),write(c,WHOLE));
        } else {
            var be=machine(f);
            if (be instanceof HopperBlockEntity hopper && link(be)==c) {
                c.install(slip.mask,c.source);
                if (c.installed()==WHOLE) {
                    ((Hopper)hopper).above$delay(c.lastMove==f.level().getGameTime() ? INTERVAL : c.remaining);
                    book.finish(c);
                    mark(be,null);
                }
            } else if (be instanceof BrewingStandBlockEntity && link(be)==null && slip.mask==AFTER) {
                c.install(AFTER,site(f.level(),f.pos()));
                mark(be,c);
            } else return false;
        }
        book.dirty.run();
        return true;
    }

    // These hooks run only on the logical server. The vanilla hopper still chooses
    // slots, sides and containers, including Forge and NeoForge item handlers.
    public static void advance(HopperBlockEntity be, long now) {
        Clock c=link(be);
        if (c==null) return;
        var timer=(Hopper)be;
        boolean changed=c.advance(now,be.isEmpty(),timer.above$delay());
        timer.above$delay(0);
        if (changed) dirty(be);
    }

    public static boolean waiting(HopperBlockEntity be, long now) {
        Clock c=link(be);
        if (c==null) return false;
        if (c.lastMove==now || c.ticksLeft()>0) return true;
        if ((c.installed() & BEFORE)!=0 && !c.primed && !be.isEmpty()) {
            c.remaining=INTERVAL;
            c.primed=true;
            dirty(be);
            return true;
        }
        return false;
    }

    public static boolean pushed(HopperBlockEntity be) {
        Clock c=link(be);
        if (c==null) return false;
        c.primed=!be.isEmpty();
        c.remaining=(!c.primed && c.installed()==BEFORE) ? 0 : INTERVAL;
        return true;
    }

    public static void moved(HopperBlockEntity be,long now) {
        Clock c=link(be);
        if (c==null) return;
        c.lastMove=now;
        // Even an unclocked pull needs a full native delay if the paper
        // returns within this same game tick.
        if (c.installed()==0) c.remaining=INTERVAL;
        if ((c.installed() & BEFORE)!=0 && !be.isEmpty()) {
            c.remaining=INTERVAL;
            c.primed=true;
        }
        ((Hopper)be).above$delay(0);
        dirty(be);
    }

    public static boolean brewingPaused(BrewingStandBlockEntity be) {
        Clock c=link(be);
        if (c==null || c.brewPause==0) return false;
        c.brewPause--;
        dirty(be);
        return true;
    }

    public static void brewed(BrewingStandBlockEntity be) {
        Clock c=link(be);
        if (c==null) return;
        c.brewPause=INTERVAL/2;
        dirty(be);
    }

    private static void dirty(BlockEntity be) {
        WaitLedger.get(((ServerLevel)be.getLevel()).getServer()).dirty.run();
    }

    public static void removed(ServerLevel level, BlockPos pos) {
        var be=level.getChunkAt(pos).getBlockEntity(pos);
        if (be==null) return;
        var c=link(be);
        if (c==null) return;
        var book=WaitLedger.get(level.getServer());
        if (be instanceof HopperBlockEntity) book.finish(c);
        else {
            c.issue(AFTER);
            book.dirty.run();
            Block.popResource(level,pos,write(c,AFTER));
        }
    }
}
