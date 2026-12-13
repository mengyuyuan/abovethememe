package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.SubscribeEvent;
import com.abovethememe.port.StackData;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.Consumer;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PairRelationGameTest {
    private static final String BATCH="pair_relations";

    private static void ready(GameTestHelper h,Runnable test) {
        var pos=h.absolutePos(new BlockPos(5,4,5));
        if (h.getLevel().isPositionEntityTicking(pos) && h.getLevel().isPositionEntityTicking(pos.east(4))) test.run();
        else if (h.getTick()<38) h.runAfterDelay(1,()->ready(h,test));
        else h.fail("Arena not ticking");
    }

    private static void run(GameTestHelper h,Consumer<Scene> action) {
        ready(h,()->{
            try (var scene=new Scene(h)) { action.accept(scene); }
            h.succeed();
        });
    }

    private static final class Scene implements AutoCloseable {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos center;
        final ServerPlayer a,b;
        final RelationBook book;

        Scene(GameTestHelper h) { this(h,false); }
        final boolean seat;
        Scene(GameTestHelper h,boolean seat) {
            this.seat=seat;
            this.h=h;
            level=h.getLevel();
            center=h.absolutePos(new BlockPos(5,4,5));
            for (int i=-4;i<=5;i++) for (int j=-4;j<=5;j++)
                level.setBlock(center.offset(i,-1,j),Blocks.STONE.defaultBlockState(),18);
            book=RelationBook.get(level);
            a=player(0);
            b=player(1);
        }

        ServerPlayer player(int offset) {
            var profile=new GameProfile(UUID.randomUUID(),"Pair"+offset);
            var stub=new FakePlayer(level,profile) {
                @Override public boolean canHarmPlayer(Player other) { return true; }
            };
            // NeoForge FakePlayer always refuses startRiding. Use the real
            // server player mount path with a transport stub for this scenario.
            ServerPlayer p=seat ? new ServerPlayer(level.getServer(),level,profile,net.minecraft.server.level.ClientInformation.createDefault()) : stub;
            p.connection=stub.connection;
            p.setGameMode(GameType.SURVIVAL);
            p.getAbilities().mayBuild=true;
            p.setPos(Vec3.atBottomCenterOf(center.south(offset)));
            level.addNewPlayer(p);
            h.assertTrue(level.getEntity(p.getUUID())==p,"Untracked test player");
            return p;
        }

        @Override public void close() {
            for (var p : new ServerPlayer[]{a,b}) {
                PairRelations.leave(p);
                p.stopRiding();
                level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
            }
        }

        <T extends Entity> T spawn(EntityType<T> type,int x,int z) {
            T entity=type.create(level);
            entity.setPos(Vec3.atBottomCenterOf(center.offset(x,0,z)));
            h.assertTrue(level.addFreshEntity(entity) && level.getEntity(entity.getUUID())==entity,"Spawn failed "+type);
            return entity;
        }

        RuleLayer.Focus focus(LivingEntity target) {
            return target==a ? ConceptRules.self(a) : ConceptRules.entity(a,target);
        }

        ItemStack cut(LivingEntity target,String prefix) {
            a.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            var f=focus(target);
            var row=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith("relation:"+prefix+":"))
                    .findFirst().orElseThrow(()->new IllegalStateException("No row "+prefix));
            var msg=new SeverTraitRequestPacket(f.mode(),target.getId(),f.pos(),row.kind(),row.traitBit(),row.keyId(),0);
            ConceptKnifeDispatcher.handleTraitSeverRequest(a,msg);
            ConceptKnifeDispatcher.handleTraitSeverRequest(a,msg);
            a.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            var inv=a.getInventory();
            h.assertTrue(inv.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Stale request or missing paper "+prefix);
            for (int i=0;i<36;i++)
                if (ConceptRules.key(inv.getItem(i)).startsWith("relation:"))
                    return StackData.load(StackData.serializeNBT(inv.removeItemNoUpdate(i)));
            throw new IllegalStateException("No paper");
        }

        void use(ItemStack paper,Entity target,boolean expected) {
            a.setItemInHand(MAIN_HAND,paper);
            var ev=new PlayerInteractEvent.EntityInteractSpecific(a,MAIN_HAND,target,Vec3.ZERO);
            NeoForge.EVENT_BUS.post(ev);
            h.assertTrue(ev.isCanceled() && ev.getCancellationResult().consumesAction()
                    && paper.isEmpty()==expected,"Wrong interaction result for "+target.getType()+" expected="+expected);
            a.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        }

        Villager merchant(int x,int z) {
            var v=spawn(EntityType.VILLAGER,x,z);
            v.setVillagerData(v.getVillagerData().setProfession(VillagerProfession.FARMER));
            v.getOffers().clear();
            v.getOffers().add(new MerchantOffer(new net.minecraft.world.item.trading.ItemCost(Items.WHEAT,20),new ItemStack(Items.EMERALD),8,1,.05f));
            return v;
        }

        int price(Villager v,ServerPlayer p) {
            p.setShiftKeyDown(false);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            v.mobInteract(p,MAIN_HAND);
            h.assertTrue(v.getTradingPlayer()==p,"Did not enter vanilla trade");
            int n=v.getOffers().get(0).getCostA().getCount();
            p.closeContainer();
            v.setTradingPlayer(null);
            return n;
        }

        void tick() { PairRelations.tick(level.getServer()); }
    }

    @GameTest(template="arena",batch=BATCH)
    public static void onlyOnePursuit(GameTestHelper h) {
        run(h,s->{
            var first=s.spawn(EntityType.ZOMBIE,-2,0);
            var second=s.spawn(EntityType.ZOMBIE,2,0);
            var stand=s.spawn(EntityType.ARMOR_STAND,-2,3);
            first.setTarget(s.a);
            second.setTarget(s.a);
            var paper=s.cut(first,"pursuit");
            var copy=paper.copy();
            first.setTarget(s.a);
            h.assertTrue(first.getTarget()==null && second.getTarget()==s.a,"Cached goal or blanket aggro");
            s.use(paper,stand,true);
            h.assertTrue(first.getTarget()==stand && second.getTarget()==s.a && !first.isNoAi(),"Wrong target");
            var villager=s.spawn(EntityType.VILLAGER,1,1);
            first.setTarget(villager);
            h.assertTrue(first.getTarget()==stand,"Passive villager scan broke the decoy");
            s.use(copy,stand,false);
            s.tick();
            stand.discard();
            s.tick();
            h.assertTrue(first.getTarget()==null && second.getTarget()==s.a,"Broken decoy still targeted");
            first.setTarget(s.a);
            h.assertTrue(first.getTarget()==s.a && s.book.current(s.a.getUUID(),"pursuit")==null,"Did not return AI");
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void newProvocationWins(GameTestHelper h) {
        run(h,s->{
            var first=s.spawn(EntityType.ZOMBIE,-2,0);
            var other=s.spawn(EntityType.ZOMBIE,2,0);
            var stand=s.spawn(EntityType.ARMOR_STAND,-2,2);
            first.setTarget(s.a);
            other.setTarget(s.b);
            var paper=s.cut(first,"pursuit");
            s.use(paper,stand,true);
            first.tickCount++;
            first.setLastHurtByMob(s.a);
            first.setTarget(s.a);
            s.tick();
            h.assertTrue(first.getTarget()==s.a && other.getTarget()==s.b
                    && s.book.current(s.a.getUUID(),"pursuit")==null,"Retaliation blocked or unrelated target lost");
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void oneMerchantOneRemainingDiscount(GameTestHelper h) {
        run(h,s->{
            var seller=s.merchant(2,0);
            var neighbor=s.merchant(-2,0);
            s.a.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE,151,0));
            h.assertTrue(s.price(seller,s.a)==14 && s.price(seller,s.b)==20,"Hero baseline");
            var paper=s.cut(seller,"discount");
            var copy=paper.copy();
            var e=s.book.current(s.a.getUUID(),"discount");
            h.assertTrue(e.data().getLong("Until")==s.level.getGameTime()+151,"Invented expiry");
            h.assertTrue(s.price(seller,s.a)==20 && s.price(neighbor,s.a)==14,"Wrong merchant lost discount");
            s.use(paper,s.b,false);
            s.b.setShiftKeyDown(true);
            h.assertTrue(!ConceptRules.apply(ConceptRules.entity(s.b,s.a),copy),"Other player stole the paper");
            s.use(paper,s.b,true);
            s.use(copy,s.b,false);
            var offer=seller.getOffers().get(0);
            h.assertTrue(s.price(seller,s.b)==14 && s.price(seller,s.a)==20 && s.price(neighbor,s.b)==20,"Price leakage");
            offer.increaseUses();
            h.assertTrue(s.price(seller,s.a)==20 && seller.getOffers().get(0)==offer && offer.getUses()==1,"Replaced stock");
            var returned=s.cut(s.a,"recover:discount");
            h.assertTrue(s.price(seller,s.b)==20 && !ConceptRules.apply(ConceptRules.self(s.a),copy),"Recall leaked price");
            h.assertTrue(ConceptRules.apply(ConceptRules.self(s.a),returned) && s.price(seller,s.a)==14,"Owner did not recover");
            System.out.println("PAIR_QA trade A/B=14/20 cut=20/20 lend=20/14 recall=14/20 neighbor=14/20 stockUses=1");
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void logoutDimensionAndMerchantDeath(GameTestHelper h) {
        run(h,s->{
            var seller=s.merchant(2,0);
            s.a.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE,200,0));
            var mob=s.spawn(EntityType.ZOMBIE,-2,0);
            mob.setTarget(s.a);
            for (int i=0;i<3;i++) {
                var paper=s.cut(seller,"discount");
                s.b.setShiftKeyDown(true);
                s.use(paper,s.b,true);
                h.assertTrue(s.price(seller,s.b)==14,"Price not transferred");
                if (i==0) NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerLoggedOutEvent(s.b));
                if (i==1) NeoForge.EVENT_BUS.post(new PlayerEvent.PlayerChangedDimensionEvent(s.a,Level.OVERWORLD,Level.NETHER));
                if (i==2) { seller.discard(); s.tick(); }
                h.assertTrue(s.book.current(s.a.getUUID(),"discount")==null && mob.getTarget()==s.a,"Stale or unrelated state "+i);
                if (i<2) h.assertTrue(s.price(seller,s.a)==14 && s.price(seller,s.b)==20,"Disconnect orphaned prices "+i);
            }
        });
    }

    public static final class Veto {
        Entity rider;
        @SubscribeEvent public void reject(EntityMountEvent event) {
            if (event.getEntityMounting()==rider && !event.isMounting()) event.setCanceled(true);
        }
    }

    @GameTest(template="arena",batch=BATCH)
    public static void seatChecksBeforeMoving(GameTestHelper h) {
        run(h,s->{
            var old=s.spawn(EntityType.BOAT,0,0);
            var next=s.spawn(EntityType.MINECART,3,0);
            var full=s.spawn(EntityType.MINECART,-2,1);
            var other=s.spawn(EntityType.COW,0,1);
            var rider=s.spawn(EntityType.PIG,0,0);
            h.assertTrue(rider.startRiding(old) && other.startRiding(full),"Could not seat passengers");
            rider.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,new ItemStack(Items.APPLE,13));
            var paper=s.cut(rider,"seat");
            var clone=paper.copy();
            s.use(paper,full,false);
            s.level.setBlockAndUpdate(next.blockPosition().above(),Blocks.STONE.defaultBlockState());
            s.use(paper,next,false);
            s.level.setBlockAndUpdate(next.blockPosition().above(),Blocks.AIR.defaultBlockState());
            var veto=new Veto();
            veto.rider=rider;
            NeoForge.EVENT_BUS.register(veto);
            try { s.use(paper,next,false); }
            finally { NeoForge.EVENT_BUS.unregister(veto); }
            h.assertTrue(rider.getVehicle()==old && old.hasPassenger(rider) && !next.isVehicle(),"Veto duplicated or ejected rider");
            s.use(paper,next,true);
            h.assertTrue(rider.getVehicle()==next && !old.hasPassenger(rider) && next.hasPassenger(rider)
                    && other.getVehicle()==full && rider.getMainHandItem().getCount()==13,"Lost passenger or inventory");
            s.use(clone,old,false);
            System.out.println("PAIR_QA seat full=refused ceiling=refused veto=old moved=once unrelated=unchanged inventory=13");
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void ownSeatOnly(GameTestHelper h) {
        ready(h,()->{
          try (var s=new Scene(h,true)) {
            var old=s.spawn(EntityType.BOAT,0,0);
            var next=s.spawn(EntityType.MINECART,2,-1);
            h.assertTrue(s.a.startRiding(old) && s.b.startRiding(old),"Players could not share boat");
            s.a.getInventory().setItem(14,new ItemStack(Items.EMERALD,23));
            h.assertTrue(ConceptRules.entries(s.focus(s.b)).stream().noneMatch(r -> r.keyId().startsWith("relation:seat:")),
                    "May select another player's seat");
            var paper=s.cut(s.a,"seat");
            s.use(paper,next,true);
            h.assertTrue(s.a.getVehicle()==next && s.b.getVehicle()==old && s.a.getInventory().getItem(14).getCount()==23,
                    "Passenger or items moved to wrong seat");
          }
          h.succeed();
        });
    }

    @GameTest(template="arena",batch="pair_workday",timeoutTicks=130)
    public static void transferSingleWorkstation(GameTestHelper h) {
        ready(h,()->{
            var s=new Scene(h);
            var level=s.level;
            long start=level.getDayTime();
            level.setDayTime(3200);
            var v=s.merchant(0,-1);
            v.setVillagerData(v.getVillagerData().setLevel(2));
            v.refreshBrain(level);
            var old=s.center.west(2);
            var next=s.center.east(4);
            var used=s.center.south(3);
            var sealed=s.center.north(4);
            for (BlockPos p : new BlockPos[]{old,next,used,sealed})
                s.level.setBlockAndUpdate(p,Blocks.COMPOSTER.defaultBlockState());
            // The farmer already works here. Do not let idle AI claim a second site during fixture setup.
            v.getBrain().setMemory(MemoryModuleType.JOB_SITE,GlobalPos.of(s.level.dimension(),old));
            for (var direction : net.minecraft.core.Direction.Plane.HORIZONTAL)
                for (int y=0;y<=2;y++) s.level.setBlockAndUpdate(sealed.relative(direction).above(y),Blocks.STONE.defaultBlockState());
            h.runAfterDelay(3,()->{
                try {
                    var manager=s.level.getPoiManager();
                    for (var p : new BlockPos[]{old,used}) h.assertTrue(manager.take(type->true,(type,x)->p.equals(x),p,0).isPresent(),"Could not reserve "+p);
                    var paper=s.cut(v,"job");
                    var clone=paper.copy();
                    for (var dest : new BlockPos[]{used,sealed,s.center.east(9000),s.center.below()}) {
                        h.assertTrue(!ConceptRules.apply(ConceptRules.block(s.a,dest),paper) && !paper.isEmpty()
                                && v.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElseThrow().pos().equals(old)
                                && manager.getFreeTickets(old)==0 && manager.getFreeTickets(used)==0 && manager.getFreeTickets(sealed)==1,
                                "Invalid site changed a claim "+dest);
                    }
                    h.assertTrue(ConceptRules.apply(ConceptRules.block(s.a,next),paper),"Valid job refused");
                    h.assertTrue(v.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElseThrow().pos().equals(next)
                            && manager.getFreeTickets(old)==1 && manager.getFreeTickets(next)==0 && manager.getFreeTickets(used)==0
                            && !ConceptRules.apply(ConceptRules.block(s.a,old),clone),"Multiple job sites");
                    h.assertTrue(v.getBrain().hasMemoryValue(MemoryModuleType.WALK_TARGET),"No work trip");
                    System.out.println("PAIR_QA job occupied=refused sealed=refused far=refused oldFree=1 newFree=0 otherFree=0");
                } finally { s.close(); }
                watchJob(h,v,next,0,start);
            });
        });
    }

    private static void watchJob(GameTestHelper h,Villager worker,BlockPos next,int elapsed,long start) {
        if (elapsed%12==0) System.out.println("TRIP "+elapsed+" pos="+worker.position()+" route="+worker.getNavigation().getTargetPos()+" activity="+worker.getBrain().getActiveNonCoreActivity());
        if (worker.distanceToSqr(Vec3.atBottomCenterOf(next))<=2.6) {
            h.assertTrue(worker.getBrain().getMemory(MemoryModuleType.JOB_SITE).orElseThrow().pos().equals(next),
                    "Forgot the new job");
            h.getLevel().setDayTime(start);
            System.out.println("PAIR_QA arrived at new job in "+elapsed+" ticks");
            h.succeed();
        } else if (elapsed>=88) { h.getLevel().setDayTime(start); h.fail("Worker could not walk to next site "+worker.position()+" "+next); }
        else h.runAfterDelay(2,()->watchJob(h,worker,next,elapsed+2,start));
    }

    @GameTest(template="arena",batch=BATCH,timeoutTicks=100)
    public static void expireDuringTrade(GameTestHelper h) {
        ready(h,()->{
            var s=new Scene(h);
            var v=s.merchant(1,0);
            v.setNoAi(true);
            s.a.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE,24,0));
            var paper=s.cut(v,"discount");
            var clone=paper.copy();
            var deadline=s.book.current(s.a.getUUID(),"discount").data().getLong("Until");
            h.runAfterDelay(11,()->{
                s.b.setShiftKeyDown(true);
                s.use(paper,s.b,true);
                var e=s.book.current(s.a.getUUID(),"discount");
                h.assertTrue(e.data().getLong("Until")==deadline && deadline-s.level.getGameTime()<=14,"Recipient got full duration");
                s.b.setShiftKeyDown(false);
                v.mobInteract(s.b,MAIN_HAND);
                h.assertTrue(v.getTradingPlayer()==s.b && v.getOffers().get(0).getCostA().getCount()==14,"No open discount");
            });
            h.runAfterDelay(27,()->{
                try {
                    h.assertTrue(s.book.current(s.a.getUUID(),"discount")==null && v.getTradingPlayer()==null,
                            "Left discounted menu open");
                    h.assertTrue(s.price(v,s.b)==20 && !ConceptRules.apply(s.focus(s.b),clone),"Expired discount still works");
                    System.out.println("PAIR_QA expiry=24 delayedBind=11 openMenuClosed=true originalCost=20");
                } finally { s.close(); }
                h.succeed();
            });
        });
    }

    @GameTest(template="arena",batch=BATCH)
    public static void reissueAndLeaveKeepOtherEndpoints(GameTestHelper h) {
        run(h,s->{
            var mob=s.spawn(EntityType.ZOMBIE,2,2);
            var unrelated=s.spawn(EntityType.ZOMBIE,-2,1);
            var decoy=s.spawn(EntityType.ARMOR_STAND,1,3);
            var boat=s.spawn(EntityType.BOAT,1,-2);
            var rider=s.spawn(EntityType.PIG,1,-2);
            h.assertTrue(rider.startRiding(boat),"Missing rider");
            mob.setTarget(s.a);
            unrelated.setTarget(s.b);
            var old=s.cut(mob,"pursuit");
            var fresh=s.cut(s.a,"recover:pursuit");
            s.use(old,decoy,false);
            s.use(fresh,decoy,true);
            var pending=s.cut(rider,"seat");
            PairRelations.leave(s.b);
            h.assertTrue(mob.getTarget()==decoy && rider.getVehicle()==boat,"Unrelated leave released other pairs");
            PairRelations.leave(s.a);
            h.assertTrue(mob.getTarget()==null && unrelated.getTarget()==s.b && rider.getVehicle()==boat,"Leave touched other pair");
            h.assertTrue(!ConceptRules.apply(ConceptRules.self(s.a),pending) && !pending.isEmpty(),"Old seat revived");
        });
    }
}
