package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.ActionBook.Action;
import com.abovethememe.core.conceptknife.ActionPower.Supply;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** The same connection is accessible from its carrier and from the supplying machine. */
final class PowerLinks implements RuleLayer {
    static final String PREFIX="supply:", EDIT=ActionSettings.EDIT+"power:";
    private static final String ID="abovethememe:power_receiver";

    @Override public String prefix() { return PREFIX; }

    private static String key(UUID id,Action a) {
        return "cut/"+id+"/"+(a.supply==null ? "new" : a.supply.ticket());
    }

    private static String editor(UUID id,Supply line) {
        return EDIT+(line.loose() ? "wire" : "machine")+":"+line.options().bits()+":"+id+":"+line.ticket();
    }

    private static ItemStack sheet(UUID id,Action a) {
        var wire=ConceptRules.paper(PREFIX+a.supply.ticket(),"[供能连接] "+a.title(),
                "接通后每次"+a.supply.options().summary()+" · 普通耐久改由机器承担");
        ConceptRules.write(wire).putUUID(ID,id);
        return wire;
    }

    private static UUID wireId(ItemStack paper,ActionBook book) {
        var key=ConceptRules.key(paper);
        if (!key.startsWith(PREFIX)) return null;
        var tag=ConceptRules.data(paper);
        if (tag==null || !tag.hasUUID(ID)) return null;
        var id=tag.getUUID(ID);
        var a=book.find(id);
        return a!=null && a.supply!=null && a.supply.loose() && key.equals(PREFIX+a.supply.ticket()) ? id : null;
    }

    private static GlobalPos position(Focus f) {
        return GlobalPos.of(f.level().dimension(),f.pos().immutable());
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (f.item() && ConceptRules.key(f.stack()).startsWith(PREFIX)) {
            var book=ActionRoutes.book(f.level());
            var id=wireId(f.stack(),book);
            if (id!=null) show(f,rows,id,book.find(id),true);
            return;
        }
        var id=ActionRoutes.ticket(f);
        if (id!=null) {
            var a=ActionRoutes.book(f.level()).get(id,ActionRoutes.host(f));
            if (a!=null) show(f,rows,id,a,false);
        }
        if (!f.block() || !f.level().getBlockState(f.pos()).hasBlockEntity()) return;
        var book=ActionRoutes.book(f.level());
        for (var receiver:book.supplies(position(f))) {
            if (!receiver.equals(id)) show(f,rows,receiver,book.find(receiver),false);
        }
    }

    private void show(Focus f,List<TraitEntry> rows,UUID id,Action a,boolean wire) {
        var line=a.supply;
        String detail=wire ? line.location() : ActionPower.summary(f.level(),a);
        if (line!=null && !line.loose() && !line.removed()) {
            int total=ActionRoutes.book(f.level()).supplyCount(line.machine());
            if (total>1) detail="共用电源 · "+total+" 个动作。切走本线后，另 "+(total-1)+" 个继续使用。\n"+detail;
        }
        if (line==null) detail+="\n默认每次 "+new PowerOptions(PowerOptions.DEFAULT).amount()+" FE，解构供能纸可改。";
        detail+="\n只替代普通耐久。工具内部的其他资源仍按原规则消耗。";
        if (!wire) {
            String title=line==null ? "接供能" : line.loose() ? "收回供能纸" : "切下供能";
            row(rows,key(id,a),"["+title+"] "+a.title(),detail+(line==null ? "" : "\n只取此连接，其他动作继续用电。"));
        }
        if (line!=null && (wire || !line.loose()))
            rows.add(new TraitEntry(KIND_RULE,0,editor(id,line),"[接法] 供能 · "+a.title(),detail,false));
    }

    // Match a freshly built row, including the previous settings and one-use credential.
    private UUID selected(Focus f,String expected,boolean edit) {
        var rows=new java.util.ArrayList<TraitEntry>();
        list(f,rows);
        if (rows.stream().noneMatch(row->expected.equals(row.keyId()))) return null;
        String value=edit ? expected.split(":")[4] : expected.split("/")[1];
        return UUID.fromString(value);
    }

    @Override public ItemStack cut(Focus f,String name) {
        var id=selected(f,PREFIX+name,false);
        var book=ActionRoutes.book(f.level());
        var a=book.find(id);
        if (a==null || a.busy) return ItemStack.EMPTY;
        var options=a.supply==null ? new PowerOptions(PowerOptions.DEFAULT) : a.supply.options();
        book.supply(id,Supply.wire(options));
        return sheet(id,a);
    }

    @Override public boolean apply(Focus f,ItemStack paper,String name) {
        var book=ActionRoutes.book(f.level());
        var id=wireId(paper,book);
        if (id==null) return false;
        var a=book.find(id);
        if (a.busy) return false;
        if (f.block()) {
            Direction face=f.face()==null ? Direction.UP : f.face();
            try {
                if (EnergyPort.find(f.level(),f.pos(),face)!=null) {
                    book.supply(id,new Supply(UUID.randomUUID(),position(f),face,a.supply.options(),false));
                    return true;
                }
            } catch (LinkageError | RuntimeException invalid) {
                return false;
            }
        }
        if (!id.equals(ActionRoutes.ticket(f)) || !a.host.equals(ActionRoutes.host(f))) return false;
        book.supply(id,null);
        return true;
    }

    static boolean configure(Focus f,String request) {
        var parts=request.split("/",2);
        if (parts.length!=2) return false;
        int bits;
        try { bits=Integer.parseInt(parts[1]); }
        catch (NumberFormatException bad) { return false; }
        var options=new PowerOptions(bits);
        if (!options.valid() || f.item() && f.stack().getCount()!=1) return false;
        var id=new PowerLinks().selected(f,parts[0],true);
        var book=ActionRoutes.book(f.level());
        var a=book.find(id);
        if (a==null || a.busy) return false;
        book.supply(id,a.supply.edit(options));
        if (a.supply.loose()) ConceptRules.replace(f.stack(),ConceptRules.data(sheet(id,a)).copy());
        return true;
    }
}
