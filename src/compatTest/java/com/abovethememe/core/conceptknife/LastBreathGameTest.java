package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CakeBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;
import java.util.function.Consumer;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LastBreathGameTest {
    static final String GROUP="last_breath", CAKE="process:cake/", REFUND="process:return_cake/";
    static final class Diner extends FakePlayer {
        int deaths;
        Diner(ServerLevel level,BlockPos at) {
            super(level,new GameProfile(UUID.randomUUID(),"CakeQA"));
            setGameMode(GameType.SURVIVAL);
            getAbilities().mayBuild=true;
            moveTo(at.getX()+.5,at.getY(),at.getZ()+2.5,180,0);
            getFoodData().setFoodLevel(4);
        }
        @Override public void die(DamageSource source) {
            deaths++;
            super.die(source);
        }
    }

    public static final class Deny {
        final Diner diner;
        boolean intercepted;
        Deny(Diner diner) { this.diner=diner; }
        @SubscribeEvent public void cancel(PlayerInteractEvent.RightClickBlock e) {
            if (e.getEntity()==diner) {
                intercepted=true;
                e.setCanceled(true);
            }
        }
    }

    private static void run(GameTestHelper h,Consumer<Lab> scenario) {
        if (!h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(5,3,5)))) {
            h.runAfterDelay(1,()->run(h,scenario));
            return;
        }
        scenario.accept(new Lab(h));
        h.succeed();
    }

    private static final class Lab {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos at;
        final Diner p;
        final RuleLayer.Focus cake;
        Lab(GameTestHelper helper) {
            h=helper;
            level=h.getLevel();
            at=h.absolutePos(new BlockPos(4,3,4));
            p=diner();
            p.getInventory().setItem(17,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            level.setBlock(at.below(),Blocks.STONE.defaultBlockState(),3);
            level.setBlock(at,Blocks.CAKE.defaultBlockState(),3);
            cake=ConceptRules.block(p,at);
        }
        Diner diner() { return new Diner(level,at); }
        RuleLayer.Focus item(ItemStack stack) { return ConceptRules.item(p,MODE_OFFHAND_ITEM,stack); }
        InteractionResult bite(Diner d) {
            return d.gameMode.useItemOn(d,level,d.getMainHandItem(),MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false));
        }
        boolean marked() { return BlockMechanicManager.hasGraftFlag(level,at,BlockMechanicManager.GRAFT_LAST_BREATH); }
        boolean sees(RuleLayer.Focus f,String prefix) {
            return ConceptRules.entries(f).stream().anyMatch(r->r.keyId().startsWith(prefix));
        }
        SeverTraitRequestPacket menu(RuleLayer.Focus f,String prefix) {
            var row=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith(prefix)).findFirst()
                    .orElseThrow(()->new IllegalStateException("Missing "+prefix));
            return new SeverTraitRequestPacket(f.mode(),f.target()!=null?f.target().getId():0,f.pos(),row.kind(),0,row.keyId(),0);
        }

        ItemStack grab(String prefix) {
            var inv=p.getInventory();
            for(int i=0;i<inv.getContainerSize();i++) {
                if (ConceptRules.key(inv.getItem(i)).startsWith(prefix)) return inv.removeItemNoUpdate(i);
            }
            throw new AssertionError("Missing paper "+prefix);
        }


        ItemStack take(RuleLayer.Focus f,String prefix) {
            var req=menu(f,prefix);
            h.assertTrue(ConceptRules.cut(f,req) && !ConceptRules.cut(f,req),"Failed or repeated cut "+prefix);
            return grab("process:death");
        }
        ItemStack hold() {
            var pig=h.spawnWithNoFreeWill(EntityType.PIG,5,3,5);
            var paper=take(ConceptRules.entity(p,pig),"process:death");
            h.assertTrue(!ConceptRules.apply(cake,paper) && paper.getCount()==1 && !marked(),"Untriggered transfer");
            pig.hurt(p.damageSources().playerAttack(p),100);
            h.assertTrue(pig.isAlive() && pig.getHealth()==1,"Not held");
            return paper;
        }
        void install() {
            var sheet=hold();
            var stale=sheet.copy();
            h.assertTrue(ConceptRules.apply(cake,sheet) && marked() && sheet.isEmpty() && sees(cake,CAKE),"Install");
            h.assertTrue(!ConceptRules.apply(item(new ItemStack(Items.APPLE)),stale) && !stale.isEmpty(),"Donor replay");
        }
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=100)
    public static void hungryPlacementCancelFullThenSameTickRace(GameTestHelper h) {
        run(h,l->{
            var a=l.diner();
            var b=l.diner();
            l.p.setItemInHand(MAIN_HAND,l.hold());
            l.bite(l.p);
            h.assertTrue(l.marked() && l.p.getMainHandItem().isEmpty() && l.p.getFoodData().getFoodLevel()==4,
                    "Placing the sheet ate the cake");
            var deny=new Deny(a);
            MinecraftForge.EVENT_BUS.register(deny);
            try { l.bite(a); } finally { MinecraftForge.EVENT_BUS.unregister(deny); }
            h.assertTrue(deny.intercepted && l.marked() && a.isAlive() && a.getFoodData().getFoodLevel()==4,"Cancelled bite");
            a.getFoodData().setFoodLevel(20);
            l.bite(a);
            h.assertTrue(l.marked() && a.isAlive(),"Full diner");
            a.getFoodData().setFoodLevel(4);
            long now=l.level.getGameTime();
            l.bite(a);
            l.bite(b);
            h.assertTrue(l.level.getGameTime()==now && a.deaths==1 && !a.isAlive() && a.getFoodData().getFoodLevel()==6
                    && b.deaths==0 && b.isAlive() && b.getFoodData().getFoodLevel()==6
                    && l.level.getBlockState(l.at).getValue(CakeBlock.BITES)==2 && !l.marked(),"Same tick double settlement");
            l.level.destroyBlock(l.at,false);
            h.assertTrue(!l.sees(ConceptRules.self(l.p),REFUND),"Consumed cake refunded");
        });
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=100)
    public static void lastSliceRemovesCakeWithoutRefund(GameTestHelper h) {
        run(h,l->{
            l.level.setBlock(l.at,Blocks.CAKE.defaultBlockState().setValue(CakeBlock.BITES,6),3);
            l.install();
            var d=l.diner();
            l.bite(d);
            h.assertTrue(d.deaths==1 && l.level.isEmptyBlock(l.at) && !l.marked()
                    && !l.sees(ConceptRules.self(l.p),REFUND),"Last slice refunded or inert");
        });
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=100)
    public static void addingCandleAndExchangingBackpackKnife(GameTestHelper h) {
        run(h,l->{
            l.install();
            var d=l.diner();
            var other=ConceptRules.block(d,l.at);
            h.assertTrue(!l.sees(other,CAKE) && l.sees(l.cake,CAKE),"Hidden hint");
            d.getInventory().setItem(28,l.p.getInventory().removeItemNoUpdate(17));
            h.assertTrue(l.sees(other,CAKE) && !l.sees(l.cake,CAKE),"Backpack swap");
            l.level.setBlock(l.at,Blocks.CANDLE_CAKE.defaultBlockState(),3);
            h.assertTrue(l.marked(),"Decoration cashed out death");
            l.bite(d);
            h.assertTrue(d.deaths==1 && !l.marked() && l.level.getBlockState(l.at).getValue(CakeBlock.BITES)==1,
                    "Candle cake failed");
        });
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=100)
    public static void brokenRefundOwnerOnlyAndStaleSheet(GameTestHelper h) {
        run(h,l->{
            l.install();
            var old=l.menu(l.cake,CAKE);
            BlockMechanicManager.clearBlockMask(l.level,l.at);
            h.assertTrue(l.marked(),"Cancelled break cleared the serving");
            l.level.destroyBlock(l.at,false);
            var other=l.diner();
            other.getInventory().setItem(12,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            h.assertTrue(!l.marked() && !l.sees(ConceptRules.self(other),REFUND),"Wrong refund owner");
            var sheet=l.take(ConceptRules.self(l.p),REFUND);
            var stale=sheet.copy();
            l.level.setBlock(l.at,Blocks.CAKE.defaultBlockState(),3);
            h.assertTrue(!l.marked() && ConceptRules.apply(l.cake,sheet) && !ConceptRules.cut(l.cake,old),"Old cake cut");
            var recut=l.take(l.cake,CAKE);
            var apple=new ItemStack(Items.APPLE);
            h.assertTrue(!ConceptRules.apply(l.item(apple),stale) && !stale.isEmpty() && ConceptRules.apply(l.item(apple),recut),
                    "Old sheet replay or recut failure");
            var clone=apple.copy();
            apple.finishUsingItem(l.level,other);
            var safe=l.diner();
            clone.finishUsingItem(l.level,safe);
            h.assertTrue(other.deaths==1 && safe.isAlive() && safe.deaths==0,"Saved meal replay");
        });
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=100)
    public static void onlyAnAcceptedConsumedFeedSettles(GameTestHelper h) {
        run(h,l->{
            var wheat=new ItemStack(Items.WHEAT);
            h.assertTrue(ConceptRules.apply(l.item(wheat),l.hold()),"Wheat rejected");
            var cow=h.spawnWithNoFreeWill(EntityType.COW,5,3,4);
            var wrong=h.spawnWithNoFreeWill(EntityType.PIG,4,3,5);
            l.p.setItemInHand(MAIN_HAND,wheat);
            l.p.interactOn(wrong,MAIN_HAND);
            h.assertTrue(wrong.isAlive() && DeathMeal.has(wheat),"Invalid feed");
            cow.setInLove(l.p);
            l.p.interactOn(cow,MAIN_HAND);
            h.assertTrue(cow.isAlive() && DeathMeal.has(wheat),"Repeated feed");
            cow.resetLove();
            l.p.setGameMode(GameType.CREATIVE);
            l.p.interactOn(cow,MAIN_HAND);
            h.assertTrue(cow.isAlive() && DeathMeal.has(wheat),"Creative feed without consumption");
            cow.resetLove();
            l.p.setGameMode(GameType.SURVIVAL);
            l.p.interactOn(cow,MAIN_HAND);
            h.assertTrue(!cow.isAlive() && l.p.isAlive() && l.p.getMainHandItem().isEmpty(),"Feed settlement");
        });
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=100)
    public static void otherPlayersWolfRefusesMarkedMeat(GameTestHelper h) {
        run(h,l->{
            var wolf=h.spawnWithNoFreeWill(EntityType.WOLF,5,3,4);
            var owner=l.diner();
            wolf.tame(owner);
            wolf.setHealth(2);
            var beef=new ItemStack(Items.BEEF);
            h.assertTrue(ConceptRules.apply(l.item(beef),l.hold()),"Meat refused");
            l.p.setItemInHand(MAIN_HAND,beef);
            l.p.interactOn(wolf,MAIN_HAND);
            h.assertTrue(wolf.isAlive() && wolf.getHealth()==2 && DeathMeal.has(beef) && beef.getCount()==1,"Pet protection");
            l.p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            owner.setItemInHand(MAIN_HAND,beef);
            owner.interactOn(wolf,MAIN_HAND);
            h.assertTrue(!wolf.isAlive() && owner.isAlive() && owner.getMainHandItem().isEmpty(),"Owner acceptance");
        });
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=100)
    public static void savesDistinguishDimensionCarrierAndLegacyReceipts(GameTestHelper h) {
        var book=new BreathBook(()->{});
        UUID owner=UUID.randomUUID(),legacy=UUID.randomUUID();
        var a=new BreathBook.Seat("minecraft:overworld",12);
        var b=new BreathBook.Seat("minecraft:the_nether",12);
        var held=book.detach(legacy);
        var food=book.bind(held,false,null,owner);
        var other=book.bind(UUID.randomUUID(),true,b,owner);
        var issued=book.detach(food);
        h.assertTrue(book.bind(issued,false,b,owner)==null && book.bind(issued,false,a,owner)!=null,"Occupied cake swallowed a paper");
        book.broken(b);
        var loaded=BreathLedger.load(book.write(new CompoundTag())).book;
        var before=loaded.cake(a);
        h.assertTrue(loaded.cake(b)==null && loaded.collect(other,UUID.randomUUID())==null && loaded.collect(other,owner)!=null
                && loaded.collect(other,owner)==null && loaded.take(a,before) && !loaded.take(a,before),"Reload settlement");
        h.assertTrue(!loaded.consume(food) && !loaded.consume(legacy) && loaded.bind(legacy,false,a,owner)==null
                && loaded.bind(held,false,a,owner)==null && loaded.bind(issued,false,b,owner)==null,"Reload replay");
        h.succeed();
    }
}
