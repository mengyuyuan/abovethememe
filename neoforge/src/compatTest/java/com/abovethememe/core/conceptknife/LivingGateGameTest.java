package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class LivingGateGameTest {
    private static final LivingGate GATE = new LivingGate();

    private static FakePlayer player(GameTestHelper h, BlockPos pos) {
        var p = new FakePlayer(h.getLevel(),new GameProfile(UUID.randomUUID(),"GateTest"));
        p.setGameMode(GameType.SURVIVAL);
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        p.setOnGround(true);
        return p;
    }

    private static BlockPos build(GameTestHelper h) {
        var level = h.getLevel();
        var base = h.absolutePos(new BlockPos(5,4,3));
        for (int x=-3; x<=3; x++) for (int z=-2; z<=9; z++)
            level.setBlock(base.offset(x,-1,z),Blocks.STONE.defaultBlockState(),18);
        for (int x=-1; x<=2; x++) for (int y=-1; y<=3; y++)
            if (x<0 || x>1 || y<0 || y>2)
                level.setBlock(base.offset(x,y,0),Blocks.OBSIDIAN.defaultBlockState(),18);
        for (int x=0; x<2; x++) for (int y=0; y<3; y++)
            level.setBlock(base.offset(x,y,0),Blocks.NETHER_PORTAL.defaultBlockState(),18);
        return base;
    }

    @GameTest(template="arena", batch="gates")
    public static void oneSurfaceOneBearer(GameTestHelper h) {
        var base = build(h);
        var p = player(h,base.south(3));
        var rim = ConceptRules.block(p,base.west());
        h.assertTrue(GATE.cut(rim,"surface").isEmpty(),"Frame yielded a portal");
        p.setYRot(180);
        p.setXRot(0);
        h.assertTrue(base.above().equals(LivingGate.aimed(p)),"Ray missed the portal itself");
        h.getLevel().setBlock(base.south().above(),Blocks.STONE.defaultBlockState(),18);
        h.assertTrue(LivingGate.aimed(p)==null,"Reached a portal through stone");
        h.getLevel().setBlock(base.south().above(),Blocks.AIR.defaultBlockState(),18);
        var src = ConceptRules.block(p,base);
        var layer = ConceptRules.entries(src).stream().filter(e -> e.keyId().equals("gate:surface")).findFirst().orElseThrow();
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        var request = new SeverTraitRequestPacket(MODE_BLOCK,0,base,layer.kind(),layer.traitBit(),layer.keyId(),0);
        h.assertTrue(ConceptRules.cut(src,request) && !ConceptRules.cut(src,request),"Stale cut");
        var paper = p.getInventory().items.stream().filter(ConceptRules::special).findFirst().orElseThrow();
        h.assertTrue(GATE.cut(rim,"recover").isEmpty(),"Intact frame reissued a ticket");
        var old = paper.copy();
        var links = GateLedger.get(h.getLevel().getServer()).links;
        h.assertTrue(BlockMechanicManager.hasFlag(h.getLevel(),base.east().above(2),BlockMechanicManager.BLOCK_PORTAL),"Partial cut");
        var other = player(h,base.south(4));
        h.assertTrue(!ConceptRules.apply(ConceptRules.entity(p,other),paper) && !paper.isEmpty(),"Consent bypass");
        h.assertTrue(ConceptRules.apply(ConceptRules.self(p),paper) && paper.isEmpty(),"Self graft");
        h.assertTrue(!ConceptRules.apply(ConceptRules.self(other),old),"Forked active link");
        var saved = GateLedger.load(links.write(new CompoundTag())).links;
        h.assertTrue(saved.host(p.getUUID()).cells.size()==6 && saved.at(h.getLevel(),base)==saved.host(p.getUUID()),"Lost after save");
        var back = GATE.cut(ConceptRules.self(p),"body");
        h.assertTrue(!ConceptRules.apply(ConceptRules.self(other),old),"Stale paper rebound");
        other.setShiftKeyDown(true);
        h.assertTrue(ConceptRules.apply(ConceptRules.entity(p,other),back),"Consenting player");
        back = GATE.cut(ConceptRules.self(other),"body");
        h.assertTrue(!ConceptRules.apply(ConceptRules.block(other,base.west()),back) && !back.isEmpty(),"Frame consumed the paper");
        other.setYRot(180);
        other.setXRot(0);
        other.setShiftKeyDown(false);
        other.setItemInHand(InteractionHand.MAIN_HAND,back);
        ConceptRules.use(other,InteractionHand.MAIN_HAND);
        h.assertTrue(other.getMainHandItem().isEmpty() && links.host(other.getUUID())==null,"Aimed paper rebound to user");
        h.assertTrue(!BlockMechanicManager.hasFlag(h.getLevel(),base,BlockMechanicManager.BLOCK_PORTAL),"Still blocked");
        h.succeed();
    }

    @GameTest(template="arena", batch="gates")
    public static void walkBothWaysAndClose(GameTestHelper h) {
        var base = build(h);
        var p = player(h,base.south(6));
        var level = h.getLevel();
        var links = GateLedger.get(level.getServer()).links;
        var src = ConceptRules.block(p,base);
        var paper = GATE.cut(src,"surface");
        var replacement = GATE.cut(src,"recover");
        h.assertTrue(!ConceptRules.apply(ConceptRules.self(p),paper) && ConceptRules.apply(ConceptRules.self(p),replacement),"Recovery");
        var link = links.host(p.getUUID());
        var pig = h.spawnWithNoFreeWill(EntityType.PIG,new BlockPos(5,4,9));
        pig.setPos(p.position());
        p.setShiftKeyDown(true);
        GateTransit.update(p,links,link);
        h.assertTrue(pig.distanceTo(p)<1 && link.shown==0,"Crouching gate leaked");
        p.setShiftKeyDown(false);
        GateTransit.update(p,links,link);
        h.assertTrue(pig.position().closerThan(Vec3.atCenterOf(base),2.5) && link.shown>0,"Body to origin");
        pig.setPos(Vec3.atBottomCenterOf(base));
        GateTransit.update(p,links,link);
        h.assertTrue(pig.distanceTo(p)>4,"Instant rebound");
        pig.getPersistentData().remove(WorldConceptHandler.TAG_PORTAL_CD);
        GateTransit.update(p,links,link);
        h.assertTrue(pig.distanceTo(p)<2.5,"Origin to body");
        var item = new ItemEntity(level,p.getX(),p.getY()+.2,p.getZ(),new ItemStack(Items.APPLE,3));
        level.addFreshEntity(item);
        GateTransit.update(p,links,link);
        h.assertTrue(item.distanceTo(p)>3 && item.getItem().getCount()==3,"Item transport");
        level.setBlock(base.above(),Blocks.AIR.defaultBlockState(),18);
        GateTransit.update(p,links,link);
        h.assertTrue(link.shown==0 && ConceptRules.apply(src,GATE.cut(ConceptRules.self(p),"body")),"Broken origin recovery");
        h.succeed();
    }

    @GameTest(template="arena", batch="gates")
    public static void blockedAndSideContact(GameTestHelper h) {
        var base = build(h);
        var p = player(h,base.south(6));
        var level = h.getLevel();
        var links = GateLedger.get(level.getServer()).links;
        var src = ConceptRules.block(p,base);
        var paper = GATE.cut(src,"surface");
        h.assertTrue(ConceptRules.apply(ConceptRules.self(p),paper),"Body setup");
        var link = links.host(p.getUUID());
        var pig = h.spawnWithNoFreeWill(EntityType.PIG,new BlockPos(5,4,9));
        pig.setPos(p.position().add(0,0,.86));
        GateTransit.update(p,links,link);
        h.assertTrue(pig.distanceTo(p)<1,"Pulled from outside plane");
        for (int x=-2; x<=3; x++) for (int z=-2; z<=2; z++)
            if(z!=0) for(int y=0;y<=2;y++) level.setBlock(base.offset(x,y,z),Blocks.STONE.defaultBlockState(),18);
        pig.setPos(p.position());
        GateTransit.update(p,links,link);
        h.assertTrue(pig.distanceTo(p)<1 && pig.isAlive(),"Unsafe landing or teleported through wall");
        h.assertTrue(ConceptRules.apply(src,GATE.cut(ConceptRules.self(p),"body")),"Restore");
        h.succeed();
    }

    @GameTest(template="arena", batch="gates")
    public static void horizontalAndGateway(GameTestHelper h) {
        var level = h.getLevel();
        var base = h.absolutePos(new BlockPos(5,4,4));
        var p = player(h,base.south(5));
        var links = GateLedger.get(level.getServer()).links;
        var src = ConceptRules.block(p,base);
        for (var type : new net.minecraft.world.level.block.Block[]{Blocks.END_PORTAL, Blocks.END_GATEWAY}) {
            int radius = type==Blocks.END_PORTAL ? 1 : 0;
            for(int x=-radius;x<=radius;x++) for(int z=-radius;z<=radius;z++)
                level.setBlock(base.offset(x,0,z),type.defaultBlockState(),18);
            p.setYRot(180);
            p.setXRot(13);
            var aim=LivingGate.aimed(p);
            h.assertTrue(aim!=null && level.getBlockState(aim).is(type),"Missed "+type+" aimed at "+aim);
            var paper = GATE.cut(src,"surface");
            h.assertTrue(ConceptRules.apply(ConceptRules.self(p),paper),"End gate graft");
            h.assertTrue(links.host(p.getUUID()).cells.size()==(radius>0 ? 9 : 1),"Bad horizontal scope");
            h.assertTrue(ConceptRules.apply(src,GATE.cut(ConceptRules.self(p),"body")),"End gate recovery");
            // Remove the entire 3x3 plane before testing the isolated gateway in its centre.
            for(int x=-radius;x<=radius;x++) for(int z=-radius;z<=radius;z++)
                level.setBlock(base.offset(x,0,z),Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }
}
