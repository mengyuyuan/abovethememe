package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ActionBook.Action;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionBook.*;

/** An explicit alternate trigger for a native block-use power or a push/pull
 * paper. Untouched papers continue through their original handlers. */
public final class ActionRoutes implements RuleLayer {
    private static final String PREFIX="relay:", SKILL="relay_cast|";
    static final String TICKET="abovethememe:action_route";

    @Override public String prefix() { return PREFIX; }
    static boolean skill(String spec) { return spec!=null && spec.startsWith(SKILL); }
    static boolean routed(ItemStack paper) { return ConceptRules.key(paper).startsWith(PREFIX); }
    static ActionBook book(ServerLevel level) { return ActionLedger.get(level.getServer()); }
    private static UUID ticket(CompoundTag tag) {
        return tag!=null && tag.hasUUID(TICKET) ? tag.getUUID(TICKET) : null;
    }
    static UUID ticket(Focus f) {
        if (f.item()) return ticket(ConceptRules.data(f.stack()));
        if (f.target() instanceof LivingEntity living) return ticket(living.getPersistentData());
        return f.block() ? ActionSites.at(f.level(),f.pos()) : null;
    }
    static String host(Focus f) {
        if (f.item()) return routed(f.stack()) ? PAPER : ITEM;
        return f.block() ? BLOCK : LIVING;
    }

    private static Action raw(Focus f) {
        if (!f.item() || f.stack().getCount()!=1 || !(f.stack().getItem() instanceof JsonTraitPaperItem)) return null;
        var tag=ConceptRules.data(f.stack());
        if (tag==null) return null;
        var key=ConceptRules.key(f.stack());
        if (key.equals("piston:pull") || key.equals("piston:push")) return new Action(tag.copy(),new ActionSettings(0),PAPER);
        if (!key.startsWith("item_power:") || !ItemPowerActivation.blockAction(ItemPowerActivation.source(tag))) return null;
        var clean=ItemPowerActivation.sanitize(tag);
        return clean.isEmpty() ? null : new Action(clean,new ActionSettings(0),PAPER);
    }

    private static String editor(Action a,UUID id) {
        String kind=PaperAssembly.assembled(a) ? "mix" : a.piston() ? a.key().endsWith("pull") ? "pull" : "push" : "tool";
        String identity=id==null ? Integer.toHexString(a.source.hashCode()) : id.toString();
        return ActionSettings.EDIT+kind+":"+(id==null ? "new" : a.host)+":"+a.settings.bits()+":"+identity
                +(ActionCustody.origin(a)!=null ? ":origin" : "");
    }

    static String preview(Action a,long now) {
        var text=new StringBuilder(a.settings.summary());
        if (PaperAssembly.assembled(a)) return ReactionAction.preview(PaperAssembly.parts(a))+"\n"+text;
        if (!a.piston()) {
            var cooldown=Math.max(0,a.source.getLong(ItemPowerActivation.READY)-now);
            text.append("\n触地 · ").append(a.source.getString("source_item_id"));
            if (ItemPowerActivation.source(a.source)==null) text.append(" · 等待模组恢复");
            if (cooldown>0) text.append(" · 冷却 ").append(cooldown).append(" 刻");
        }
        return text.toString();
    }

    @Override public void list(Focus f,List<TraitEntry> rows) {
        if (f.item()) ActionCustody.status(f,rows);
        UUID id=ticket(f);
        var a=id==null ? raw(f) : book(f.level()).get(id,host(f));
        if (a==null) return;
        var detail=preview(a,f.level().getGameTime());
        if (!a.host.equals(PAPER)) {
            String use=f.item() ? DeathMeal.canEat(f.stack()) ? "吃完 · "+ActionSettings.MEALS[a.settings.meal()]
                    : RightClickBinding.hint(f.stack(),"relay","原交互优先 · 对空右键发动") : f.block() ? ActionSites.explain(f,a)
                    : a.settings.landing() ? "落地" : f.target() instanceof Player ? "按技能键"
                    : f.target() instanceof Chicken ? "下蛋成功" : "落地";
            boolean shared=f.block() && a.group.size()>1;
            row(rows,"take/"+id,"[已嫁接] "+a.title()+(shared ? " · 取回全部" : ""),
                    use+(shared ? " · 切下会撤掉全部 "+a.group.size()+" 处连接" : " · 切下可取回")+"\n"+detail);
        }
        rows.add(new TraitEntry(com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE,0,
                editor(a,id),"[接法] "+a.title(),detail,false));
    }

    /** Server rebuilds the eligible row and compares the prior settings and the ticket. */
    static boolean configure(Focus f,String request) {
        if (request.startsWith(BatchRules.EDIT)) return BatchRules.configure(f,request);
        if (request.startsWith(DirectionRules.EDIT)) return DirectionRules.configure(f,request);
        if (request.startsWith(PowerLinks.EDIT)) return PowerLinks.configure(f,request);
        if (request.startsWith(ActionLinks.EDIT)) return ActionLinks.configure(f,request);
        var id=ticket(f);
        var book=book(f.level());
        var a=id==null ? raw(f) : book.get(id,host(f));
        if (a==null || a.busy || f.item() && f.stack().getCount()!=1) return false;
        String prefix=editor(a,id)+"/";
        if (!request.startsWith(prefix)) return false;
        int value;
        try { value=Integer.parseInt(request.substring(prefix.length())); }
        catch (NumberFormatException bad) { return false; }
        if (value==ActionSettings.RESTORE) {
            if (id==null || !a.host.equals(PAPER)) return false;
            if (PaperAssembly.assembled(a)) PaperAssembly.unpack(f,a);
            else ConceptRules.replace(f.stack(),a.source.copy());
            book.remove(id);
            return true;
        }
        var settings=new ActionSettings(value);
        if (!settings.valid(a.piston()) || settings.custody()==ActionSettings.BOUND && ActionCustody.origin(a)==null)
            return false;
        if (id==null) {
            var origin=ActionCustody.origin(a);
            if (origin!=null && (book.fromOrigin(origin)!=null || book.spent(origin))) return false;
            id=book.put(a.source,settings,PAPER);
            a=book.get(id,PAPER);
        } else {
            a.settings=settings;
            book.dirty();
        }
        if (a.host.equals(PAPER)) ConceptRules.replace(f.stack(),ConceptRules.data(sheet(book,id)).copy());
        if (a.host.equals(LIVING)) sync((LivingEntity)f.target(),id,a);
        if (a.host.equals(BLOCK)) ActionSites.refresh(f,id,a,false);
        return true;
    }

    static ItemStack sheet(ActionBook book,UUID id) {
        var a=book.get(id,PAPER);
        if (a==null) return ItemStack.EMPTY;
        var paper=ConceptRules.paper(PREFIX+id,(PaperAssembly.assembled(a) ? "[组合] " : "[接法] ")+a.title(),
                PaperAssembly.assembled(a) ? ReactionAction.preview(PaperAssembly.parts(a)) : a.settings.summary());
        PaperAssembly.mark(ConceptRules.write(paper),a);
        ConceptRules.write(paper).putUUID(TICKET,id);
        return paper;
    }

    @Override public ItemStack cut(Focus f,String key) {
        UUID id=ticket(f);
        if (id==null || !key.equals("take/"+id) || host(f).equals(PAPER)) return ItemStack.EMPTY;
        var book=book(f.level());
        var old=book.get(id,host(f));
        var next=book.transfer(id,host(f),PAPER);
        if (next==null) return ItemStack.EMPTY;
        if (f.item()) {
            ConceptRules.clear(f.stack(),TICKET);
            RightClickBinding.prune(f.stack());
        }
        else if (f.block()) ActionSites.refresh(f,id,old,true);
        else unbind((LivingEntity)f.target(),id);
        return sheet(book,next);
    }

    @Override public boolean apply(Focus f,ItemStack paper,String key) {
        UUID id=ticket(ConceptRules.data(paper));
        if (id==null || !id.toString().equals(key) || ticket(f)!=null) return false;
        var book=book(f.level());
        var a=book.get(id,PAPER);
        if (a==null || a.busy) return false;
        if (f.item()) {
            if (f.stack().getItem() instanceof JsonTraitPaperItem) return false;
            // Rejoining the source uses its real restore path, including spent wear and cooldown.
            if (!a.piston() && f.stack().getItem()==ItemPowerActivation.source(a.source)
                    && (a.settings.custody()!=ActionSettings.BOUND || ActionCustody.matches(a,f.stack()))) {
                var original=paper.copy();
                ConceptRules.replace(original,a.source.copy());
                if (!ConceptItemGrafting.graftTraitOntoItem(f.stack(),original)) return false;
                book.remove(id);
                return true;
            }
            a.recipient=f.actor().getUUID();
            ConceptRules.write(f.stack()).putUUID(TICKET,book.transfer(id,PAPER,ITEM));
            return true;
        }
        if (f.block()) {
            var state=f.level().getBlockState(f.pos());
            if (state.isAir()) return false;
            if (a.piston() && state.getBlock() instanceof net.minecraft.world.level.block.piston.PistonBaseBlock) {
                if (a.settings.reverse() || !new PistonParts().apply(f,paper,a.key().substring(7))) return false;
                book.remove(id);
                return true;
            }
            ActionSites.attach(f,book.transfer(id,PAPER,BLOCK));
            return true;
        }
        if (!(f.target() instanceof LivingEntity living)) return false;
        return bind(book,id,PAPER,living);
    }

    static boolean bind(ActionBook book,UUID id,String from,LivingEntity target) {
        if (!target.isAlive() || ticket(target.getPersistentData())!=null) return false;
        var next=book.transfer(id,from,LIVING);
        if (next==null) return false;
        target.getPersistentData().putUUID(TICKET,next);
        WaveCues.rejoin(book.get(next,LIVING),target);
        sync(target,next,book.get(next,LIVING));
        return true;
    }
    static void sync(LivingEntity owner,UUID id,Action action) {
        if (!(owner instanceof Player)) return;
        SeveredCapabilityProvider.get(owner).ifPresent(cap->{
            cap.getBorrowedActiveSkills().removeIf(ActionRoutes::skill);
            if (action!=null && !action.settings.landing()) cap.addBorrowedActiveSkill(SKILL+id+"|"+action.title());
            SeveredCapabilityProvider.syncToPersistentData(owner,cap);
            ConceptKnifeDispatcher.syncSever(owner);
        });
    }
    static void unbind(LivingEntity owner,UUID id) {
        if (!id.equals(ticket(owner.getPersistentData()))) return;
        owner.getPersistentData().remove(TICKET);
        sync(owner,id,null);
    }

    static boolean cast(ServerPlayer player,String skill) {
        UUID id=ticket(player.getPersistentData());
        if (id==null || !skill.startsWith(SKILL+id+"|")) return false;
        var a=book(player.serverLevel()).get(id,LIVING);
        return a!=null && !a.settings.landing() && living(player,id);
    }
    static void natural(LivingEntity owner,boolean land) {
        SkillAssessment.natural(owner,land);
        WaveCues.natural(owner,land);
        UseGrants.natural(owner,land);
        ActionLinks.natural(owner,land);
        UUID id=ticket(owner.getPersistentData());
        if (id==null || !(owner.level() instanceof ServerLevel level)) return;
        var a=book(level).get(id,LIVING);
        if (a==null) return;
        boolean onLanding=a.settings.landing() || !(owner instanceof Player || owner instanceof Chicken);
        if (land==onLanding) living(owner,id);
    }
    private static boolean living(LivingEntity owner,UUID id) {
        var level=(ServerLevel)owner.level();
        var book=book(level);
        boolean used=fire(level,book.get(id,LIVING),owner,owner.blockPosition(),owner.getDirection());
        var action=book.get(id,LIVING);
        if (action!=null && ItemPowerActivation.spent(action.source)) {
            book.consume(id);
            unbind(owner,id);
        }
        return used;
    }

    public static boolean use(Player player,ItemStack stack) {
        if (!(player instanceof ServerPlayer who)) return false;
        var id=ticket(ConceptRules.data(stack));
        if (id==null || DeathMeal.canEat(stack)) return false;
        var level=who.serverLevel();
        var action=book(level).get(id,ITEM);
        if (action==null) return false;
        boolean used=fire(level,action,who,who.blockPosition(),who.getDirection());
        if (ItemPowerActivation.spent(action.source)) {
            book(level).consume(id);
            ConceptRules.clear(stack,TICKET);
            RightClickBinding.prune(stack);
        }
        return used;
    }

    public static UUID meal(LivingEntity owner,ItemStack serving) {
        var id=ticket(ConceptRules.data(serving));
        if (id==null || !(owner.level() instanceof ServerLevel level) || !DeathMeal.canEat(serving)) return null;
        return book(level).get(id,ITEM)==null ? null : id;
    }

    public static void eaten(LivingEntity owner,ItemStack serving,ItemStack result,UUID id) {
        if (!(owner.level() instanceof ServerLevel level)) return;
        var book=book(level);
        var action=book.get(id,ITEM);
        if (action==null || action.busy) return;
        if (!serving.isEmpty() && id.equals(ticket(ConceptRules.data(serving)))) ConceptRules.clear(serving,TICKET);
        if (result!=serving && id.equals(ticket(ConceptRules.data(result)))) ConceptRules.clear(result,TICKET);
        var mode=action.settings.meal();
        boolean used=mode!=ActionSettings.INHERIT && owner.isAlive()
                && fire(level,action,owner,owner.blockPosition(),owner.getDirection());
        if (ItemPowerActivation.spent(action.source) || mode==ActionSettings.ONCE && used) {
            book.consume(id);
            return;
        }
        if (mode!=ActionSettings.ONCE && bind(book,id,ITEM,owner)) return;
        var back=book.transfer(id,ITEM,PAPER);
        if (back!=null) ConceptKnifeDispatcher.returnFromMeal(level,owner,sheet(book,back));
    }

    static boolean fire(ServerLevel level,Action action,LivingEntity who,BlockPos at,Direction dir) {
        if (action==null || action.busy) return false;
        action.busy=true;
        try {
            return ActionPower.run(level,action,()->perform(level,action,who,at,dir));
        } finally {
            action.busy=false;
            if (action.death!=null) {
                var owner=action.death;
                action.death=null;
                ActionInheritance.died(owner);
            }
            book(level).dirty();
        }
    }

    private static boolean perform(ServerLevel level,Action action,LivingEntity who,BlockPos at,Direction dir) {
        if (PaperAssembly.assembled(action)) return ReactionAction.perform(level,action,who,at,dir);
        if (action.piston()) {
            boolean pull=action.pulls();
            if (who instanceof ServerPlayer player)
                return PistonDrive.aim(player,pull ? PistonParts.CHANGE_PULL : PistonParts.NO_PUSH);
            return PistonDrive.move(level,at.relative(dir,pull ? 2 : 1),pull ? dir.getOpposite() : dir,null,pull);
        }
        return GroundAction.fire(level,action.source,who,at,dir,action.supply!=null && !action.supply.loose());
    }
}
