package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.PowerLinksGameTest.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SharedActionGameTest {
    private static final String HAMMER="mutantmonsters:hulk_hammer";

    private static ItemStack wire(GameTestHelper h,Focus f,String prefix) {
        var key=ConceptRules.entries(f).stream().map(row->row.keyId()).filter(k->k.startsWith(prefix)).findFirst().orElseThrow();
        var request=new SeverTraitRequestPacket(f.mode(),0,f.pos(),KIND_RULE,0,key,0);
        h.assertTrue(ConceptRules.cut(f,request) && !ConceptRules.cut(f,request),"Missing or repeated "+prefix);
        var inv=f.actor().getInventory();
        for (int i=0;i<inv.getContainerSize();i++)
            if (ConceptRules.key(inv.getItem(i)).startsWith(prefix.split(":")[0]+":")) return inv.removeItemNoUpdate(i);
        throw new AssertionError("No wire "+prefix);
    }

    @GameTest(template="arena",batch="shared_action",timeoutTicks=145)
    public static void oneWaveTwoDoors(GameTestHelper h) {
        if (cube()==null || ItemPowerActivation.resolve(HAMMER)==null) { h.succeed(); return; }
        ready(h,()->{
            var level=h.getLevel();
            var left=h.absolutePos(new BlockPos(2,4,1));
            var right=left.east(7);
            for (var base:new BlockPos[]{left,right}) {
                for (int z=0;z<=9;z++) for (int x=-1;x<=1;x++)
                    level.setBlockAndUpdate(base.offset(x,-1,z),Blocks.STONE.defaultBlockState());
                door(h,base);
            }
            var p=player(h,left.east(3).south());
            var a=ConceptRules.block(p,left.above()).on(Direction.SOUTH);
            var b=ConceptRules.block(p,right).on(Direction.SOUTH);
            var book=ActionRoutes.book(level);
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            attach(h,a,ability(h,p,hammer,0));
            var id=ActionRoutes.ticket(a);
            var cell=device(h,ConceptRules.block(p,left.east(4).south(5)),80);
            attach(h,cell.output(),power(h,a,id));
            var join=wire(h,a,"share:add/");
            var stale=join.copy();
            attach(h,b,join);
            var other=ConceptRules.block(p,left.east(3).below());
            h.assertTrue(!ConceptRules.apply(other,stale) && id.equals(ActionRoutes.ticket(b))
                    && cell.stored()==80 && book.supplyCount(cell.key())==1,"Duplicated share or battery");
            var first=witness(h,left.south());
            var second=witness(h,right.south());
            openClose(h,left);
            openClose(h,right);
            ActionSites.flush(level);
            var paid=book.get(id,ActionBook.BLOCK).source.copy();
            h.assertTrue(cell.stored()==60 && paid.getLong(ItemPowerActivation.READY)>level.getGameTime(),"Not one cooldown");
            var saved=new ActionBook(()->{});
            saved.read(book.write(new CompoundTag()));
            var leftId=SharedActions.end(a);
            var rightId=SharedActions.end(b);
            h.assertTrue(!leftId.equals(rightId) && saved.atEnd(leftId)==saved.atEnd(rightId)
                    && paid.equals(saved.atEnd(leftId).source) && saved.supplyCount(cell.key())==1,"Lost shared state");
            h.runAfterDelay(28,()->{
                h.assertTrue(first.getHealth()<10 && second.getHealth()==10,"Wrong simultaneous waves");
                var trigger=connection(h,a);
                openClose(h,left);
                openClose(h,right);
                ActionSites.flush(level);
                h.assertTrue(cell.stored()==40,"Left trigger silenced right door");
                var moved=wire(h,a,"share:move/");
                h.assertTrue(ActionRoutes.ticket(a)==null && !ConceptRules.apply(a,trigger)
                        && id.equals(ActionRoutes.ticket(b)),"Endpoint did not detach");
                h.runAfterDelay(28,()->{
                    h.assertTrue(second.getHealth()<10,"Second door did not launch its wave");
                    openClose(h,left);
                    ActionSites.flush(level);
                    h.assertTrue(cell.stored()==40,"Detached door kept spending");
                    openClose(h,right);
                    ActionSites.flush(level);
                    h.assertTrue(cell.stored()==20,"Remaining door stopped working");
                    attach(h,a,moved);
                    level.removeBlock(right,false);
                    h.assertTrue(ActionRoutes.ticket(b)==null && id.equals(ActionRoutes.ticket(a)),"Destroyed one lost both");
                    door(h,right);
                    h.assertTrue(ActionRoutes.ticket(b)==null,"Replacement inherited the old door");
                    attach(h,b,wire(h,a,"share:add/"));
                    var loose=wire(h,b,"share:add/");
                    var back=cut(h,b);
                    h.assertTrue(ActionRoutes.ticket(a)==null && ActionRoutes.ticket(b)==null
                            && !ConceptRules.apply(other,loose) && book.find(id)==null,"Whole cut leaked an endpoint");
                    attach(h,held(p,hammer),back);
                    h.assertTrue(ConceptItemGrafting.createGraftedProxyStack(hammer).getDamageValue()==0
                            && book.supplies(cell.key()).isEmpty(),"Residual cost");
                    System.out.println("SHARE_DOORS_OK simultaneous=1 FE=80>60>40>20 cooldown=shared independentTriggers=true detach=one reclaim=all");
                    h.succeed();
                });
            });
        });
    }

    public static final class SaveHost {
        final LivingEntity host;
        SaveHost(LivingEntity host) { this.host=host; }
        @SubscribeEvent public void cancel(LivingDeathEvent event) {
            if (event.getEntity()==host) {
                host.setHealth(5);
                event.setCanceled(true);
            }
        }
    }
    private static int skills(ServerPlayer player) {
        return SeveredCapabilityProvider.get(player).map(c->(int)c.getBorrowedActiveSkills().stream()
                .filter(ActionRoutes::skill).count()).orElse(-1);
    }

    @GameTest(template="arena",batch="shared_action",timeoutTicks=100)
    public static void inheritAfterDeath(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) { h.succeed(); return; }
        ready(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(3,4,3));
            level.setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            var p=player(h,at);
            var heir=player(h,at.east(2));
            var book=ActionRoutes.book(level);
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            var stick=new ItemStack(Items.STICK);
            attach(h,held(p,stick),ability(h,p,hammer,0));
            h.assertTrue(ActionRoutes.use(p,stick),"Hammer not cast");
            var paid=book.find(ActionRoutes.ticket(held(p,stick))).source.copy();
            var host=h.spawn(EntityType.CHICKEN,h.relativePos(at.east()));
            var donor=ConceptRules.entity(p,host);
            attach(h,donor,cut(h,held(p,stick)));
            var old=ActionRoutes.ticket(donor);
            var previous=host.getPersistentData().copy();
            var first=wire(h,donor,"successor:");
            var stale=first.copy();
            attach(h,ConceptRules.self(p),first);
            var choice=wire(h,donor,"successor:");
            choice.interactLivingEntity(p,heir,net.minecraft.world.InteractionHand.MAIN_HAND);
            h.assertTrue(choice.isEmpty() && !ConceptRules.apply(ConceptRules.self(p),stale)
                    && book.find(old).heir.player().equals(heir.getUUID()),"Failed to change heir");
            var rescue=new SaveHost(host);
            MinecraftForge.EVENT_BUS.register(rescue);
            try { host.hurt(level.damageSources().genericKill(),100); }
            finally { MinecraftForge.EVENT_BUS.unregister(rescue); }
            h.assertTrue(host.isAlive() && old.equals(ActionRoutes.ticket(donor))
                    && book.pending(heir.getUUID()).isEmpty(),"Canceled death transferred");
            host.invulnerableTime=0;
            host.hurt(level.damageSources().genericKill(),100);
            h.assertTrue(book.find(old)==null,"Death hook missing");
            ActionInheritance.died(host);
            ActionInheritance.restore(p,previous);
            h.assertTrue(ActionRoutes.ticket(ConceptRules.self(p))==null,"Revived old ticket");
            ActionCustody.collect(book,p);
            h.assertTrue(!host.isAlive() && ActionRoutes.ticket(donor)==null && book.find(old)==null
                    && book.pending(heir.getUUID()).size()==1 && book.pending(p.getUUID()).isEmpty()
                    && !ActionRoutes.use(p,stick),"Stale host or lost inheritance");
            var saved=new ActionBook(()->{});
            saved.read(book.write(new CompoundTag()));
            h.assertTrue(saved.pending(heir.getUUID()).equals(book.pending(heir.getUUID())),"Lost queue on reload");
            ActionCustody.collect(book,heir);
            var inherited=ActionRoutes.ticket(ConceptRules.self(heir));
            ActionCustody.collect(book,heir);
            h.assertTrue(inherited!=null && !inherited.equals(old) && ActionRoutes.ticket(ConceptRules.self(heir)).equals(inherited)
                    && book.pending(heir.getUUID()).isEmpty() && book.find(inherited).source.equals(paid)
                    && book.find(inherited).heir==null && skills(heir)==1,"Missing or repeated grant");
            var claim=cut(h,ConceptRules.self(heir));
            attach(h,held(p,hammer),claim);
            h.assertTrue(skills(heir)==0 && ConceptItemGrafting.createGraftedProxyStack(hammer).getDamageValue()==1,
                    "Wrong wear or skill left behind");
            System.out.println("SHARE_HEIR_OK canceled=kept replacement=1 missing=wait save=kept claims=1 cooldown=kept wear=1 stale=0");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="shared_action",timeoutTicks=90)
    public static void crowdedInheritance(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var book=ActionRoutes.book(level);
            var at=h.absolutePos(new BlockPos(3,4,3));
            var p=player(h,at);
            var heir=player(h,at.east());
            var self=ConceptRules.self(heir);
            var inv=heir.getInventory();
            var refund=PistonParts.Part.PULL.sheet();
            edit(h,held(p,refund),0);
            var carrier=new ItemStack(Items.WOODEN_SHOVEL);
            attach(h,held(heir,carrier),refund);
            var data=ActionCustody.watch(carrier);
            ActionCustody.destroyed(heir,data);
            for (int i=1;i<36;i++) inv.setItem(i,new ItemStack(Items.STONE,64));
            for (int n=0;n<2;n++) {
                var mob=h.spawn(EntityType.CHICKEN,h.relativePos(at.south(n+1)));
                var donor=ConceptRules.entity(p,mob);
                var action=PistonParts.Part.PUSH.sheet();
                edit(h,held(p,action),0);
                attach(h,donor,action);
                attach(h,self,wire(h,donor,"successor:"));
                mob.hurt(level.damageSources().genericKill(),100);
            }
            h.assertTrue(book.pending(heir.getUUID()).size()==3,"Expected one refund and two legacies");
            ActionCustody.collect(book,heir);
            var current=ActionRoutes.ticket(self);
            h.assertTrue(current!=null && skills(heir)==1 && book.pending(heir.getUUID()).size()==2,"Blocked by refund");
            var source=heir.getPersistentData().copy();
            heir.getPersistentData().remove(ActionRoutes.TICKET);
            ActionInheritance.restore(heir,source);
            h.assertTrue(current.equals(ActionRoutes.ticket(self)),"Lost living action on clone");
            inv.setItem(1,ItemStack.EMPTY);
            inv.setItem(2,ItemStack.EMPTY);
            ActionCustody.collect(book,heir);
            ActionCustody.collect(book,heir);
            h.assertTrue(heir.getInventory().items.stream().filter(ActionRoutes::routed).count()==2
                    && book.pending(heir.getUUID()).isEmpty() && current.equals(ActionRoutes.ticket(self))
                    && skills(heir)==1,"Overwrote or repeated grant");
            System.out.println("SHARE_FULL_OK full=equipped occupied=queued refund=1 inheritedPaper=1 retained=1");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="shared_action",timeoutTicks=90)
    public static void olderTriggerSave(GameTestHelper h) {
        var level=h.getLevel();
        var at=h.absolutePos(new BlockPos(3,4,3));
        var book=new ActionBook(()->{});
        var root=book.put(ConceptRules.data(PistonParts.Part.PUSH.sheet()),new ActionSettings(0),ActionBook.BLOCK);
        var owner=java.util.UUID.randomUUID();
        var before=new ActionLinks.Link(java.util.UUID.randomUUID(),level.dimension(),at,owner,"Previous",1);
        var legacy=book.write(new CompoundTag());
        var entry=legacy.getList("actions",10).getCompound(0);
        entry.remove("revision");
        entry.put("connection",before.save());
        var restored=new ActionBook(()->{});
        restored.read(legacy);
        var a=restored.get(root,ActionBook.BLOCK);
        h.assertTrue(a!=null && a==restored.atEnd(root) && before.equals(restored.ends.link(root))
                && restored.triggeredBy(owner).equals(java.util.List.of(root)),"Legacy trigger missing");
        var extra=SharedActions.address(level,at.east());
        restored.ends.add(root,a,extra);
        var other=a.group.sites.get(extra);
        restored.connect(other,new ActionLinks.Link(java.util.UUID.randomUUID(),level.dimension(),at.east(),owner,"Previous",0));
        var updated=new ActionBook(()->{});
        updated.read(restored.write(new CompoundTag()));
        h.assertTrue(updated.atEnd(root)==updated.atEnd(other) && updated.triggeredBy(owner).size()==2
                && before.equals(updated.ends.link(root)) && updated.ends.link(other).pos().equals(at.east()),"Endpoint collision");
        updated.ends.remove(updated.atEnd(root),SharedActions.address(level,at));
        h.assertTrue(updated.atEnd(root)==null && updated.triggeredBy(owner).equals(java.util.List.of(other)),"Leaked trigger");
        updated.transfer(root,ActionBook.BLOCK,ActionBook.PAPER);
        h.assertTrue(updated.triggeredBy(owner).isEmpty() && updated.atEnd(other)==null,"Orphaned trigger");
        System.out.println("SHARE_LEGACY_OK old=1 reloaded=2 detached=1 reclaimed=0");
        h.succeed();
    }
}
