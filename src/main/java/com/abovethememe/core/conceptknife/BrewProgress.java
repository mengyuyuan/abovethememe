package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RelationBook.Edge;
import com.abovethememe.mixin.BrewingStandProgressMixin;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BrewingStandBlockEntity;

import java.util.List;
import java.util.UUID;

/** Only remaining time moves. Native brewing still validates, charges, consumes and emits the result. */
public final class BrewProgress implements RuleLayer {
    private static final String KIND="brew_cycle", LINK="abovethememe:brew_cycle";
    private static final String AGAIN="recover/";
    private static final java.util.WeakHashMap<BrewingStandBlockEntity,String> menus=new java.util.WeakHashMap<>();
    @Override public String prefix() { return "brew:"; }

    private static BrewingStandProgressMixin timer(BrewingStandBlockEntity stand) {
        return (BrewingStandProgressMixin)stand;
    }

    private static String site(BrewingStandBlockEntity stand) {
        return stand.getLevel().dimension().location()+"/"+stand.getBlockPos().asLong();
    }

    private static Edge ticket(BrewingStandBlockEntity stand) {
        if (!(stand.getLevel() instanceof ServerLevel level)) return null;
        var data=((MachineWait.Data)stand).above$waitData();
        if (data==null || !data.hasUUID(LINK)) return null;
        var edge=RelationBook.get(level).current(data.getUUID(LINK),KIND);
        if (edge==null || !data.hasUUID(LINK+"_id") || !data.getUUID(LINK+"_id").equals(edge.id())) return null;
        String here=site(stand);
        var d=edge.data();
        return here.equals(d.getString("Home")) || here.equals(d.getString("At")) ? edge : null;
    }

    static boolean attached(BlockEntity be) {
        if (!(be instanceof BrewingStandBlockEntity stand)) return false;
        var data=((MachineWait.Data)stand).above$waitData();
        return data!=null && data.hasUUID(LINK);
    }

    private static void mark(BrewingStandBlockEntity stand,Edge edge,int time) {
        var data=stand.getPersistentData();
        if (edge==null) {
            data.remove(LINK);
            data.remove(LINK+"_id");
        } else {
            data.putUUID(LINK,edge.owner());
            data.putUUID(LINK+"_id",edge.id());
        }
        timer(stand).above$time(time);
        stand.setChanged();
    }

    private static BrewingStandBlockEntity stand(Focus f) {
        return MachineWait.machine(f) instanceof BrewingStandBlockEntity be ? be : null;
    }

    private static boolean inProgress(BrewingStandBlockEntity be) {
        var clock=timer(be);
        return !attached(be) && clock.above$time()>0 && clock.above$time()<=400
                && be.getItem(3).is(clock.above$ingredient()) && BrewRecipe.valid(be);
    }

    private static ItemStack slip(Edge edge) {
        var d=edge.data();
        var pass=UUID.randomUUID();
        d.putUUID("Pass",pass);
        d.remove("Live");
        return ConceptRules.paper("brew:"+pass,"酿造 · 剩余 "+d.getInt("Left")+" 刻",
                "潜行右键原台，或已开酿的同配方酿造台。瓶子、材料、燃料各用各的。持刀按 X 补纸。副手留空，潜行对空用纸可放弃进度。");
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (!f.self() && !f.block()) return;
        var book=RelationBook.get(f.level());
        var own=book.current(f.actor().getUUID(),KIND);
        var be=f.block() ? stand(f) : null;
        if (own!=null) {
            if (f.self() || be!=null && ticket(be)==own) {
                var d=own.data();
                String title=own.live() ? "取回" : "补回";
                row(rows,AGAIN+own.id()+"/"+d.getUUID("Revision"),"[过程] "+title+"酿造 · "+d.getInt("Left")+" 刻",
                        "旧纸随即失效。材料变动时可取回这段时间，贴回原台或接续同配方。");
            }
            return;
        }
        if (be!=null && ticket(be)==null && inProgress(be)) {
            String key=menus.computeIfAbsent(be,b -> "take/"+UUID.randomUUID());
            row(rows,key,"[过程] 截住酿造 · 还剩 "+timer(be).above$time()+" 刻",
                    "暂停这一批。另一台须先用相同瓶子和材料开酿。已用燃料不返还。");
        }
    }

    @Override public ItemStack cut(Focus f,String key) {
        var book=RelationBook.get(f.level());
        var who=f.actor().getUUID();
        var edge=book.current(who,KIND);
        var be=f.block() ? stand(f) : null;
        if (edge!=null) {
            if (!key.equals(AGAIN+edge.id()+"/"+edge.data().getUUID("Revision"))
                    || !(f.self() || be!=null && ticket(be)==edge)) return ItemStack.EMPTY;
            edge.data().putUUID("Revision",UUID.randomUUID());
            if (be!=null) mark(be,edge,0);
            book.setDirty();
            return slip(edge);
        }
        if (be==null || !inProgress(be) || !menus.remove(be,key)) return ItemStack.EMPTY;
        var d=new CompoundTag();
        d.putString("Home",site(be));
        d.putString("At",site(be));
        d.putInt("Left",timer(be).above$time());
        d.putUUID("Revision",UUID.randomUUID());
        d.put("Recipe",BrewRecipe.inputs(be));
        edge=book.issue(who,KIND,d);
        mark(be,edge,0);
        return slip(edge);
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var book=RelationBook.get(f.level());
        var edge=book.current(f.actor().getUUID(),KIND);
        if (paper.getCount()!=1 || edge==null || edge.live() || !edge.data().hasUUID("Pass")
                || !key.equals(edge.data().getUUID("Pass").toString())) return false;
        if (f.self() && f.actor().isShiftKeyDown() && f.actor().getOffhandItem().isEmpty()) {
            book.retire(edge);
            return true;
        }
        var be=stand(f);
        if (be==null) return false;
        var present=ticket(be);
        var d=edge.data();
        boolean original=present==edge;
        // A new host must already have paid for a native cycle. Never add
        // two portions together, or replace a more advanced batch.
        if ((!original && (present!=null || !inProgress(be) || timer(be).above$time()<d.getInt("Left")))
                || !BrewRecipe.matches(be,d) || original && !BrewRecipe.valid(be)) {
            ConceptSight.tell(f.actor(),Component.literal("接续失败。换一台已开酿、配方相同且进度更早的酿造台，纸已保留。"),true);
            return false;
        }
        menus.remove(be);
        d.putString("At",site(be));
        d.putBoolean("Live",true);
        d.remove("Pass");
        d.putUUID("Revision",UUID.randomUUID());
        mark(be,edge,d.getInt("Left"));
        timer(be).abovethememe$restoreIngredient(be.getItem(3).getItem());
        book.setDirty();
        return true;
    }

    /** The home stand stays paused while the destination owns the batch.
     * A copied or retired block tag cannot restart the same paid cycle. */
    public static boolean paused(BrewingStandBlockEntity be) {
        var tag=((MachineWait.Data)be).above$waitData();
        if (tag==null || !tag.hasUUID(LINK)) return false;
        var edge=ticket(be);
        if (edge==null) {
            mark(be,null,0);
            return false;
        }
        var d=edge.data();
        if (!edge.live() || !site(be).equals(d.getString("At")) || !BrewRecipe.matches(be,d)) {
            if (timer(be).above$time()!=0) mark(be,edge,0);
            return true;
        }
        timer(be).above$time(d.getInt("Left"));
        timer(be).abovethememe$restoreIngredient(be.getItem(3).getItem());
        return false;
    }

    public static void advanced(BrewingStandBlockEntity be) {
        if (!menus.isEmpty() && timer(be).above$time()==0) menus.remove(be);
        var edge=ticket(be);
        if (edge==null || !edge.live() || !site(be).equals(edge.data().getString("At"))) return;
        var book=RelationBook.get((ServerLevel)be.getLevel());
        int left=timer(be).above$time();
        if (left>0) {
            edge.data().putInt("Left",left);
            book.setDirty();
        } else {
            // Also close a cycle vetoed by a loader hook. Never retry externally
            // supplied outputs or restore spent fuel.
            book.retire(edge);
            mark(be,null,0);
        }
    }
}
