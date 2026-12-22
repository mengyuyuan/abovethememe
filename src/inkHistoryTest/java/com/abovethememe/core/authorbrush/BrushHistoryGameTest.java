package com.abovethememe.core.authorbrush;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.AuthorFeatureActionPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.ai.village.ReputationEventType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.authorbrush.RealityLogEntry.Category.*;

/** Run with gradlew runGameTestServer -PinkHistoryTest. Uses a separate test world. */
@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushHistoryGameTest {
    private static ServerPlayer author(GameTestHelper h) {
        var p=FakePlayerFactory.get(h.getLevel(),new GameProfile(UUID.randomUUID(),"InkQA"));
        p.getAbilities().instabuild=true;
        var at=h.absolutePos(new BlockPos(2,2,2));
        p.moveTo(at.getX()+.5,at.getY(),at.getZ()+.5,0,0);
        return p;
    }

    private static void edit(ServerPlayer p,RealityLogEntry e,String words) {
        SceneHistory.write(p,e.id(),SceneHistory.current(e),words);
    }

    private static int wood(ServerLevel level,BlockPos center) {
        return level.getEntitiesOfClass(ItemEntity.class,new AABB(center).inflate(6),
                drop->drop.isAlive() && drop.getItem().is(Blocks.OAK_PLANKS.asItem()))
                .stream().mapToInt(drop->drop.getItem().getCount()).sum();
    }

    @GameTest(template="arena",batch="brush_blast")
    public static void onlyTheActualBlastDropsGoHome(GameTestHelper h) {
        var level=h.getLevel();
        var p=author(h);
        var at=h.absolutePos(new BlockPos(4,3,4));
        for (int x=-1;x<=1;x++) for (int y=-1;y<=1;y++)
            level.setBlockAndUpdate(at.offset(x,y,1),Blocks.OAK_PLANKS.defaultBlockState());
        level.explode(null,at.getX()+.5,at.getY()+.5,at.getZ()+.5,3.5f,Level.ExplosionInteraction.TNT);
        var blast=RealityLogLedger.getEntriesSnapshot().stream()
                .filter(e->e.category()==EXPLOSION && e.originPos().equals(at))
                .max(Comparator.comparingInt(RealityLogEntry::id)).orElseThrow();
        h.runAfterDelay(2,()->{
            int dropped=wood(level,at);
            h.assertTrue(dropped>0,"The explosion must have produced real planks");
            Block.popResource(level,at,new ItemStack(Blocks.OAK_PLANKS,3));
            h.assertTrue(wood(level,at)==dropped+3,"Missing control stack");
            edit(p,blast,"只补缺口");
            h.assertTrue(wood(level,at)==3,"Reclaimed unrelated wood or duplicated an original plank");
            h.assertTrue(level.getBlockState(at.south()).is(Blocks.OAK_PLANKS),"Wall was left open");
            level.setBlockAndUpdate(at.south(),Blocks.GOLD_BLOCK.defaultBlockState());
            edit(p,blast,"取回这一笔");
            h.assertTrue(level.getBlockState(at.south()).is(Blocks.GOLD_BLOCK),"Undo replaced a later block");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="brush_wound")
    public static void oneWoundCannotBeClaimedTwice(GameTestHelper h) {
        var a=author(h);
        var b=author(h);
        var level=h.getLevel();
        h.setBlock(4,1,4,Blocks.STONE);
        var first=h.spawnWithNoFreeWill(EntityType.COW,4,2,4);
        var other=h.spawnWithNoFreeWill(EntityType.COW,6,2,4);
        first.hurt(level.damageSources().fall(),4);
        var entry=RealityLogLedger.getEntriesSnapshot().stream()
                .filter(e->e.category()==DAMAGE && e.entityUuids().contains(first.getUUID())).findFirst().orElseThrow();
        String readByBoth=SceneHistory.current(entry);
        edit(a,entry,"转给=对象#"+other.getUUID());
        h.assertTrue(first.getHealth()==first.getMaxHealth() && other.getMaxHealth()-other.getHealth()==4,"Transfer");
        boolean rejected=false;
        try { SceneHistory.write(b,entry.id(),readByBoth,"擦过"); }
        catch (InkSentence.Mistake expected) { rejected=true; }
        h.assertTrue(rejected && other.getMaxHealth()-other.getHealth()==4,"An outdated draft changed the new victim");
        edit(a,entry,"取回这一笔");
        h.assertTrue(first.getMaxHealth()-first.getHealth()==4 && other.getHealth()==other.getMaxHealth(),"Undo");
        first.setHealth(first.getMaxHealth()-1);
        edit(a,entry,"井底多了一格水");
        h.assertTrue(first.getHealth()==first.getMaxHealth() && level.getBlockState(entry.originPos()).is(Blocks.WATER),
                "The recorded landing did not catch the original injury");
        h.succeed();
    }

    @GameTest(template="arena",batch="brush_archive")
    public static void turnFromAnOldPageInABusyStreet(GameTestHelper h) {
        var p=author(h);
        var sl=h.getLevel();
        var at=p.blockPosition();
        var dim=sl.dimension().location().toString();
        var old=RealityLogLedger.appendEntry(TERRAIN,"旧门槛",false,dim,at,List.of(),new CompoundTag());
        edit(p,old,"留底");
        var next=RealityLogLedger.appendEntry(TERRAIN,"脚印",false,dim,at,List.of(),new CompoundTag());
        for (int i=0;i<285;i++) RealityLogLedger.appendEntry(TERRAIN,"旧巷 "+i,false,dim,at,List.of(),new CompoundTag());
        h.assertTrue(!RealityLogLedger.getEntriesSnapshot().contains(old),"Test did not overflow the short journal");
        h.assertTrue(InkArchive.pinned(sl,at,8,9).contains(old),"The pinned entry was not visible");
        h.assertTrue(InkArchive.turn(p,old,"之后")==next && InkArchive.turn(p,next,"之前")==old,"Page jump");
        edit(p,old,"松开留底");
        h.assertTrue(!InkArchive.pinned(sl,at,8,9).contains(old),"Pin still visible after release");
        h.succeed();
    }

    @GameTest(template="arena",batch="brush_memory")
    public static void pardonJustOneOffence(GameTestHelper h) {
        var p=author(h);
        var witness=h.spawnWithNoFreeWill(EntityType.VILLAGER,4,2,4);
        var other=h.spawnWithNoFreeWill(EntityType.VILLAGER,5,2,4);
        float life=witness.getHealth();
        witness.onReputationEventFrom(ReputationEventType.VILLAGER_HURT,p);
        var first=InkArchive.history(p,witness.getUUID(),null,"最新");
        int amount=InkGrudge.amount(witness,p.getUUID(),GossipType.MINOR_NEGATIVE);
        witness.onReputationEventFrom(ReputationEventType.VILLAGER_HURT,p);
        other.onReputationEventFrom(ReputationEventType.VILLAGER_HURT,p);
        var last=InkArchive.history(p,witness.getUUID(),null,"最新");
        h.assertTrue(first!=null && last!=first && amount>0,"Missing two independent memories");
        h.assertTrue(InkArchive.history(p,witness.getUUID(),last,"之前")==first,"Wrong actor history");
        edit(p,first,"村民原谅了我");
        h.assertTrue(InkGrudge.amount(witness,p.getUUID(),GossipType.MINOR_NEGATIVE)==amount,"Lost the second incident");
        h.assertTrue(InkGrudge.forgive(h.getLevel(),first,false)==0,"Duplicate pardon");
        edit(p,last,"原谅这一次");
        h.assertTrue(InkGrudge.amount(witness,p.getUUID(),GossipType.MINOR_NEGATIVE)==0,"Newer memory was not independently editable");
        h.assertTrue(InkGrudge.amount(other,p.getUUID(),GossipType.MINOR_NEGATIVE)==amount,"Changed an uninvolved witness");
        h.assertTrue(witness.getHealth()==life,"A memory changed health");
        h.succeed();
    }

    @GameTest(template="arena",batch="brush_street")
    public static void oneNewBlastMendsAnOlderStreet(GameTestHelper h) {
        var p=author(h);
        var sl=h.getLevel();
        var a=h.absolutePos(new BlockPos(3,4,3));
        var b=h.absolutePos(new BlockPos(9,4,4));
        for (int x=-1;x<=1;x++) for (int y=0;y<=1;y++)
            sl.setBlockAndUpdate(a.offset(x,y,1),Blocks.OAK_PLANKS.defaultBlockState());
        sl.explode(null,a.getX()+.5,a.getY()+.5,a.getZ()+.5,3.4f,Level.ExplosionInteraction.TNT);
        h.runAfterDelay(2,()->{
            var old=InkArchive.near(sl,a,1,100).stream().filter(e->e.category()==EXPLOSION).findFirst().orElseThrow();
            h.assertTrue(sl.getBlockState(a.south()).isAir(),"The control wall did not break");
            sl.setBlockAndUpdate(a.south().above(),Blocks.GLASS.defaultBlockState());
            var bell=h.absolutePos(new BlockPos(3,4,8));
            sl.setBlockAndUpdate(bell.below(),Blocks.STONE.defaultBlockState());
            sl.setBlockAndUpdate(bell,Blocks.BELL.defaultBlockState());
            String rule="下次爆炸修街="+InkBells.format(bell);
            var points=new java.util.ArrayList<BlockPos>();
            InkFuture.preview(p,rule,points);
            h.assertTrue(points.contains(a.south()) && !points.contains(a.south().above()),"Wrong street forecast");
            edit(p,old,rule);
            sl.setBlockAndUpdate(b.south(),Blocks.OAK_PLANKS.defaultBlockState());
            sl.explode(null,b.getX()+.5,b.getY()+.5,b.getZ()+.5,3.4f,Level.ExplosionInteraction.TNT);
            h.runAfterDelay(2,()->{
                h.assertTrue(sl.getBlockState(a.south()).is(Blocks.OAK_PLANKS),"Old damage was left open");
                h.assertTrue(sl.getBlockState(a.south().above()).is(Blocks.GLASS),"Replaced a newer window");
                h.assertTrue(sl.getBlockState(b.south()).is(Blocks.OAK_PLANKS),"New damage was left open");
                h.assertTrue(!InkFuture.words(sl,bell).contains("撤回钟律=爆炸修街"),"One-shot rule persisted");
                h.succeed();
            });
        });
    }

    private static RealityLogEntry death(UUID who) {
        return InkArchive.of(who,10).stream().filter(e->e.category()==DEATH).findFirst().orElseThrow();
    }

    @GameTest(template="arena",batch="brush_guard")
    public static void onlyThoseInThisExplosion(GameTestHelper h) {
        var p=author(h);
        var sl=h.getLevel();
        var a=h.spawnWithNoFreeWill(EntityType.VILLAGER,4,3,4);
        var b=h.spawnWithNoFreeWill(EntityType.VILLAGER,5,3,4);
        a.setHealth(1); b.setHealth(1);
        var at=a.position();
        sl.explode(null,at.x,at.y+.5,at.z,4f,Level.ExplosionInteraction.NONE);
        var first=death(a.getUUID());
        var second=death(b.getUUID());
        var bystander=h.spawnWithNoFreeWill(EntityType.VILLAGER,7,3,4);
        bystander.hurt(sl.damageSources().fall(),99);
        var separate=death(bystander.getUUID());
        var guard=h.spawnWithNoFreeWill(EntityType.IRON_GOLEM,10,3,8);
        var start=guard.position();
        h.runAfterDelay(2,()->{
            boolean rejected=false;
            try { edit(p,first,"铁傀儡及时赶到，三人都活了下来"); }
            catch (InkSentence.Mistake wrongCount) { rejected=true; }
            h.assertTrue(rejected && !first.redacted() && !second.redacted(),"Claimed the wrong number of villager deaths");
            edit(p,first,"铁傀儡及时赶到，两人都活了下来");
            h.assertTrue(first.redacted() && second.redacted() && !separate.redacted(),"Rescue leaked into an unrelated death");
            h.assertTrue(guard.isAlive() && guard.position().distanceToSqr(at)<start.distanceToSqr(at),"No real guard arrived");
            h.assertTrue(sl.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class,new AABB(first.originPos()).inflate(5),
                    net.minecraft.world.entity.LivingEntity::isAlive).size()==2,"Did not restore exactly two people");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="brush_flower")
    public static void aMemorialIsNotAResurrection(GameTestHelper h) {
        var p=author(h);
        var sl=h.getLevel();
        h.setBlock(4,1,4,Blocks.GRASS_BLOCK);
        var v=h.spawnWithNoFreeWill(EntityType.COW,4,2,4);
        v.hurt(sl.damageSources().fall(),99);
        var e=death(v.getUUID());
        edit(p,e,"此后每逢天亮，这里就开一朵花");
        var at=BlockPos.of(e.meta().getLong("blossom"));
        h.assertTrue(!e.redacted() && !v.isAlive() && sl.getBlockState(at).isAir(),"A memorial changed the past");
        e.meta().putLong("nextFlower",sl.getDayTime());
        InkFuture.bloom(sl.getServer(),e);
        h.assertTrue(sl.getBlockState(at).is(Blocks.POPPY),"No real flower");
        sl.removeBlock(at,false);
        InkFuture.bloom(sl.getServer(),e);
        h.assertTrue(sl.getBlockState(at).isAir(),"Regrew before next dawn");
        sl.setBlockAndUpdate(at,Blocks.GLASS.defaultBlockState());
        e.meta().putLong("nextFlower",sl.getDayTime());
        InkFuture.bloom(sl.getServer(),e);
        h.assertTrue(sl.getBlockState(at).is(Blocks.GLASS),"Replaced a later build");
        edit(p,e,"让花期结束");
        h.assertTrue(!e.meta().contains("blossom"),"Cannot cancel the memorial");
        h.succeed();
    }

    @GameTest(template="arena",batch="brush_duplicate")
    public static void retryingOneStrokeReturnsItsReceipt(GameTestHelper h) {
        var p=author(h);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        var sl=h.getLevel();
        var cow=h.spawnWithNoFreeWill(EntityType.COW,4,2,4);
        cow.hurt(sl.damageSources().fall(),4);
        var e=InkArchive.of(cow.getUUID(),10).stream().filter(row->row.category()==DAMAGE).findFirst().orElseThrow();
        var request=new AuthorFeatureActionPacket(AuthorFeatureActionPacket.Action.WRITE_SCENE,111,InkSentence.LOG,
                Integer.toString(e.id()),SceneHistory.current(e),e.dimensionId(),"减半");
        var first=SceneWriting.receipt(p,request);
        var retry=SceneWriting.receipt(p,request);
        h.assertTrue(first.accepted() && first.equals(retry),"No receipt for repeated stroke "+first.message());
        h.assertTrue(cow.getMaxHealth()-cow.getHealth()==2,"Applied the same stroke twice");
        h.succeed();
    }
}
