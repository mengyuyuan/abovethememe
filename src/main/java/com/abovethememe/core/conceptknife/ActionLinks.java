package com.abovethememe.core.conceptknife;

import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** A link carries just the event. The block keeps its installation, native tool and expenses. */
final class ActionLinks implements RuleLayer {
    static final String PREFIX="trigger:", EDIT=ActionSettings.EDIT+"link:";
    private static final String SOURCE="abovethememe:trigger_source";
    private static final String TOKEN="abovethememe:trigger_ticket";

    // No link = local block. A link with no owner = a paper in transit.
    record Link(UUID token,ResourceKey<Level> dimension,BlockPos pos,UUID owner,String name,int bits) {
        boolean feet() { return (bits&1)!=0; }
        boolean landing() { return (bits&2)!=0; }
        Link move(LivingEntity target,int options) {
            return new Link(UUID.randomUUID(),dimension,pos,target==null ? null : target.getUUID(),
                    target==null ? "" : target.getName().getString(),options);
        }
        String address() {
            String world=dimension.equals(Level.OVERWORLD) ? "主世界" : dimension.equals(Level.NETHER)
                    ? "下界" : dimension.equals(Level.END) ? "末地" : dimension.location().toString();
            return world+" "+pos.toShortString();
        }
        CompoundTag save() {
            var t=new CompoundTag();
            t.putUUID("ticket",token);
            t.putString("world",dimension.location().toString());
            t.putLong("pos",pos.asLong());
            if (owner!=null) {
                t.putUUID("entity",owner);
                t.putString("name",name);
            }
            t.putInt("options",bits);
            return t;
        }
        static Link read(CompoundTag t) {
            var world=ResourceLocation.tryParse(t.getString("world"));
            if (!t.hasUUID("ticket") || world==null || !t.contains("pos")) return null;
            return new Link(t.getUUID("ticket"),ResourceKey.create(Registries.DIMENSION,world),
                    BlockPos.of(t.getLong("pos")),t.hasUUID("entity") ? t.getUUID("entity") : null,
                    t.getString("name"),t.getInt("options")&3);
        }
    }

    @Override public String prefix() { return PREFIX; }

    private static String cutKey(UUID id,Link link) {
        return "cut/"+id+"/"+(link==null ? "local" : link.token());
    }

    private static UUID source(ItemStack paper) {
        if (!ConceptRules.key(paper).startsWith(PREFIX)) return null;
        var tag=ConceptRules.data(paper);
        return tag!=null && tag.hasUUID(SOURCE) && tag.hasUUID(TOKEN) ? tag.getUUID(SOURCE) : null;
    }

    private static boolean valid(ItemStack paper,UUID id,Link link) {
        return link!=null && link.owner()==null && id.equals(source(paper))
                && link.token().equals(ConceptRules.data(paper).getUUID(TOKEN))
                && ConceptRules.key(paper).equals(PREFIX+link.token());
    }

    private static ItemStack sheet(UUID id,ActionBook.Action action,Link link) {
        var paper=ConceptRules.paper(PREFIX+link.token(),"[触发连接] "+action.title(),
                "原方块 · "+link.address()+"\n起点 · "+(link.feet() ? "触发者脚下" : "原方块")
                        +"  触发 · "+(link.landing() ? "落地" : "鸡下蛋 / 其他生物落地"));
        var tag=ConceptRules.write(paper);
        tag.putUUID(SOURCE,id);
        tag.putUUID(TOKEN,link.token());
        return paper;
    }

    private static String editor(UUID id,Link l) {
        return EDIT+(l.owner()==null ? "wire" : "living")+":"+l.bits()+":"+id+":"+l.token();
    }

    private static String describe(Link l) {
        return "原方块 · "+l.address()+"\n起点 · "+(l.feet() ? "触发者脚下" : "原方块")
                +"\n原方块保管能力。供能接法独立，取回动作会断开触发。";
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (f.block()) {
            var id=SharedActions.end(f);
            if (id==null) return;
            var a=ActionRoutes.book(f.level()).atEnd(id);
            if (a==null) return;
            var l=ActionRoutes.book(f.level()).ends.link(id);
            String from=l==null ? ActionSites.eventName(f,a)
                    : l.owner()==null ? "连接纸在外" : l.name();
            row(rows,cutKey(id,l),(l==null ? "[只切触发] " : "[收回连接] ")+from+" → "+a.title(),
                    l==null ? "动作与余量留在这里。取走后开关仍可用。\n贴给鸡可改由下蛋触发，贴回此处可复原。"
                            : describe(l)+"\n收回后，旧纸或原触发者立即失效。");
            return;
        }
        if (f.item()) {
            var id=source(f.stack());
            if (id!=null) show(f,rows,id);
        } else if (f.target() instanceof LivingEntity living) {
            for (var id:ActionRoutes.book(f.level()).triggeredBy(living.getUUID())) show(f,rows,id);
        }
    }

    private void show(Focus f,List<TraitEntry> rows,UUID id) {
        var a=ActionRoutes.book(f.level()).atEnd(id);
        var link=ActionRoutes.book(f.level()).ends.link(id);
        if (a==null || link==null) return;
        if (f.item()) {
            if (!valid(f.stack(),id,link)) return;
        } else {
            if (!f.target().getUUID().equals(link.owner())) return;
            var when=f.target() instanceof Chicken && !link.landing() ? "下蛋成功" : "落地";
            row(rows,cutKey(id,link),"[已连接] "+when+" → "+a.title(),describe(link)+"\n切下只取回连接。");
        }
        rows.add(new TraitEntry(KIND_RULE,0,editor(id,link),"[接法] 触发连接 · "+a.title(),describe(link),false));
    }

    @Override public ItemStack cut(Focus f,String key) {
        var book=ActionRoutes.book(f.level());
        if (f.item()) return ItemStack.EMPTY;
        UUID id;
        if (f.block()) id=SharedActions.end(f);
        else if (f.target() instanceof LivingEntity living) {
            id=book.triggeredBy(living.getUUID()).stream().filter(i->key.startsWith("cut/"+i+"/")).findFirst().orElse(null);
        } else return ItemStack.EMPTY;
        var a=book.atEnd(id);
        var link=book.ends.link(id);
        if (a==null || a.busy || !key.equals(cutKey(id,link))) return ItemStack.EMPTY;
        var next=link==null ? new Link(UUID.randomUUID(),f.level().dimension(),
                ActionSites.base(f.level(),f.pos()).immutable(),null,"",0) : link.move(null,link.bits());
        book.connect(id,next);
        if (f.block()) ActionSites.reconfigured(f.level(),f.pos());
        return sheet(id,a,next);
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        var id=source(paper);
        if (id==null || f.item()) return false;
        var book=ActionRoutes.book(f.level());
        var a=book.atEnd(id);
        var link=book.ends.link(id);
        if (a==null || a.busy || !valid(paper,id,link)) return false;
        if (f.block()) {
            if (!id.equals(SharedActions.end(f)) || !f.level().dimension().equals(link.dimension())
                    || !ActionSites.base(f.level(),f.pos()).equals(link.pos())) return false;
            book.connect(id,null);
            ActionSites.reconfigured(f.level(),f.pos());
            return true;
        }
        if (!(f.target() instanceof LivingEntity target)) return false;
        book.connect(id,link.move(target,link.bits()));
        return true;
    }

    static boolean configure(Focus f,String request) {
        String[] parts=request.split("/",2);
        if (parts.length!=2 || parts[1].length()!=1) return false;
        int value=parts[1].charAt(0)-'0';
        if (value<0 || value>3) return false;
        var book=ActionRoutes.book(f.level());
        UUID id;
        if (f.item()) id=source(f.stack());
        else if (f.target() instanceof LivingEntity living)
            id=book.triggeredBy(living.getUUID()).stream().filter(i->parts[0].contains(":"+i+":")).findFirst().orElse(null);
        else return false;
        var action=book.atEnd(id);
        var link=book.ends.link(id);
        if (action==null || action.busy || link==null || !parts[0].equals(editor(id,link))) return false;
        if (f.item() && (f.stack().getCount()!=1 || !valid(f.stack(),id,link))) return false;
        book.connect(id,link.move(f.item() ? null : (LivingEntity)f.target(),value));
        if (f.item()) ConceptRules.replace(f.stack(),ConceptRules.data(sheet(id,action,book.ends.link(id))).copy());
        return true;
    }

    static void natural(LivingEntity entity,boolean land) {
        if (!(entity.level() instanceof ServerLevel level) || !entity.isAlive() || entity.isSpectator()) return;
        var book=ActionRoutes.book(level);
        for (var id:book.triggeredBy(entity.getUUID())) {
            var a=book.atEnd(id);
            var link=book.ends.link(id);
            if (a==null || link==null || a.busy || !entity.getUUID().equals(link.owner())) continue;
            if (land!=(link.landing() || !(entity instanceof Chicken))) continue;
            var from=level.getServer().getLevel(link.dimension());
            if (from!=null) ActionSites.fire(from,link.pos(),id,entity);
        }
    }
}
