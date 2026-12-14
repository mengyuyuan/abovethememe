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
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.Level;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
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
        h.assertTrue(h.getLevel().getBlockState(base.west()).is(Blocks.OBSIDIAN),"Frame disappeared");
        var old = paper.copy();
        var links = GateLedger.get(h.getLevel().getServer()).links;
        h.assertTrue(h.getLevel().isEmptyBlock(base) && h.getLevel().isEmptyBlock(base.east().above(2)),"Partial cut");
        var other = player(h,base.south(4));
        h.assertTrue(ConceptRules.apply(ConceptRules.self(p),paper) && paper.isEmpty(),"Self graft");
        h.assertTrue(!ConceptRules.apply(ConceptRules.self(other),old),"Forked active link");
        var saved = GateLedger.load(links.write(new CompoundTag())).links;
        h.assertTrue(saved.host(p.getUUID()).cells.size()==6 && saved.at(h.getLevel(),base)==saved.host(p.getUUID()),"Lost after save");
        var back = GATE.cut(ConceptRules.self(p),"body");
        h.assertTrue(!ConceptRules.apply(ConceptRules.self(other),old),"Stale paper rebound");
        h.assertTrue(ConceptRules.apply(ConceptRules.entity(p,other),back),"Direct player graft");
        back = GATE.cut(ConceptRules.self(other),"body");
        h.getLevel().setBlock(base,Blocks.STONE.defaultBlockState(),18);
        h.assertTrue(!ConceptRules.apply(ConceptRules.block(other,base.west()),back) && !back.isEmpty(),"Overwrote a replacement block");
        h.getLevel().setBlock(base,Blocks.AIR.defaultBlockState(),18);
        h.assertTrue(ConceptRules.apply(ConceptRules.block(other,base.west()),back) && back.isEmpty()
                && h.getLevel().getBlockState(base.above(2)).is(Blocks.NETHER_PORTAL),"Frame did not restore the surface");
        h.succeed();
    }

    private static ServerPlayer traveller(ServerLevel level) {
        var profile = new GameProfile(UUID.randomUUID(),"Walker");
        var p = new ServerPlayer(level.getServer(),level,profile,net.minecraft.server.level.ClientInformation.createDefault());
        p.connection = new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),
                new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.SERVERBOUND) {
                    private final io.netty.channel.embedded.EmbeddedChannel local = new io.netty.channel.embedded.EmbeddedChannel();
                    @Override public io.netty.channel.Channel channel() { return local; }
                },p,net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false)) {
            @Override public void send(net.minecraft.network.protocol.Packet<?> packet) {}
        };
        return p;
    }

    // The destination's UUID lookup indexes tracked sections only. Capture the
    // crossing itself, then check admission after all event listeners have run.
    public static final class Arrival {
        private final UUID id;
        private ItemEntity stack;
        private int count;

        Arrival(UUID id) { this.id=id; }

        @SubscribeEvent
        public void onJoin(EntityJoinLevelEvent event) {
            if (event.getEntity() instanceof ItemEntity item && id.equals(item.getUUID())) {
                stack=item;
                count++;
            }
        }
    }

    @GameTest(template="arena", batch="gates", timeoutTicks=180)
    public static void movingGateCreatesRealNetherExit(GameTestHelper h) {
        if (!h.getLevel().isPositionEntityTicking(h.absolutePos(new BlockPos(5,4,9)))) {
            if (h.getTick()>=40) h.fail("Gate arena not entity-ticking");
            else h.runAfterDelay(1,()->movingGateCreatesRealNetherExit(h));
            return;
        }
        var base = build(h);
        var p = player(h,base.south(6));
        var level = h.getLevel();
        var nether = level.getServer().getLevel(Level.NETHER);
        h.assertTrue(nether!=null,"Nether unavailable");
        var links = GateLedger.get(level.getServer()).links;
        var src = ConceptRules.block(p,base);
        var old = GATE.cut(src,"surface");
        var replacement = GATE.cut(ConceptRules.block(p,base.west()),"recover");
        h.assertTrue(!ConceptRules.apply(ConceptRules.self(p),old)
                && ConceptRules.apply(ConceptRules.self(p),replacement),"Ticket recovery");
        var link = links.host(p.getUUID());
        level.setBlock(base.west(),Blocks.AIR.defaultBlockState(),18);
        p.setShiftKeyDown(true);
        GateTransit.update(p,links,link);
        h.assertTrue(link.shown==link.kind,"Crouching exposed the gate owner");
        p.setShiftKeyDown(false);
        GateTransit.update(p,links,link);
        h.assertTrue(link.shown>0 && level.isEmptyBlock(base),"Lost body after breaking frame");
        var walker = traveller(level);
        try {
            walker.moveTo(p.getX(),p.getY(),p.getZ()+.86,0,0);
            level.addNewPlayer(walker);
            GateTransit.update(p,links,link);
            h.assertTrue(walker.level()==level,"Pulled from outside plane");
            var scaled = GateTransit.scaled(p,nether);
            h.assertTrue(scaled.equals(BlockPos.containing(p.getX()/8,p.getY(),p.getZ()/8)),"Wrong target");
            walker.setPos(p.position());
            p.setShiftKeyDown(true);
            walker.setPortalCooldown(0);
            GateTransit.update(p,links,link);
            h.assertTrue(walker.level()==level && link.shown==link.kind,"Closed gate allowed travel or lost its surface");
            p.setShiftKeyDown(false);
            walker.setPortalCooldown();
            GateTransit.update(p,links,link);
            h.assertTrue(walker.level()==level,"Bounced back during vanilla return cooldown");
            walker.setPortalCooldown(0);
            GateTransit.update(p,links,link);
            var exit = walker.blockPosition();
            h.assertTrue(walker.level()==nether && nether.getEntity(walker.getUUID())==walker
                    && nether.getBlockState(exit).is(Blocks.NETHER_PORTAL)
                    && nether.getBlockState(exit.below()).is(Blocks.OBSIDIAN)
                    && walker.isOnPortalCooldown(),"Traveller did not emerge in a working portal");
            h.assertTrue(Math.abs(exit.getX()-scaled.getX())<=18 && Math.abs(exit.getZ()-scaled.getZ())<=18,
                    "Exit is not near scaled coordinates");
            h.assertTrue(GateTransit.scaled(walker,level).equals(BlockPos.containing(walker.getX()*8,walker.getY(),walker.getZ()*8)),
                    "Return scale");
            var item = new ItemEntity(level,p.getX(),p.getY()+.2,p.getZ(),new ItemStack(Items.APPLE,3));
            item.setTarget(UUID.randomUUID()); // Keep a previous run's dropped items from merging with this stack.
            h.assertTrue(level.addFreshEntity(item) && level.getEntity(item.getUUID())==item,"Test item not tracked at origin");
            var arrival=new Arrival(item.getUUID());
            NeoForge.EVENT_BUS.register(arrival);
            try {
                GateTransit.update(p,links,link);
            } finally {
                NeoForge.EVENT_BUS.unregister(arrival);
            }
            h.assertTrue(item.isRemoved(),"Item remained in source dimension");
            var moved=arrival.stack;
            h.assertTrue(arrival.count==1 && moved!=null && moved.level()==nether && moved.isAddedToLevel()
                    && !moved.isRemoved() && moved.getItem().is(Items.APPLE) && moved.getItem().getCount()==3
                    && moved.isOnPortalCooldown() && moved.blockPosition().equals(exit),
                    "Expected one arrival of three apples at "+exit+" with return cooldown, got "+moved);
            System.out.println("GATE_ARRIVAL apples=3 joins=1 cooldown="+moved.getPortalCooldown()
                    +" admitted=true tracked="+(nether.getEntity(item.getUUID())==moved));
            moved.discard();
            p.setPos(p.position().add(-512,0,512));
            h.assertTrue(GateTransit.scaled(p,nether).equals(scaled.offset(-64,0,64)),"Exit did not follow host");
            h.succeed();
        } finally {
            walker.serverLevel().removePlayerImmediately(walker,Entity.RemovalReason.DISCARDED);
            links.remove(link);
        }
    }

    @GameTest(template="arena", batch="gates")
    public static void oldSaveRetiresOnlyDisabledSurfaces(GameTestHelper h) {
        var base = build(h);
        var level = h.getLevel();
        var p = player(h,base.south(3));
        var previous = new GateLinks();
        var link = new GateLinks.Link(level.dimension().location().toString(),LivingGate.NETHER_X,
                java.util.List.of(base,base.above()),p.getUUID());
        previous.register(link);
        previous.bind(link,p.getUUID());
        var saved = previous.write(new CompoundTag());
        saved.getList("Gates",10).getCompound(0).remove("Moved");
        BlockMechanicManager.setBlockFlag(level,base,BlockMechanicManager.BLOCK_PORTAL);
        level.setBlock(base.above(),Blocks.STONE.defaultBlockState(),18);
        var loaded = GateLedger.load(saved).links;
        h.assertTrue(loaded.migrate(level.getServer()) && !loaded.migrate(level.getServer())
                && level.isEmptyBlock(base) && level.getBlockState(base.above()).is(Blocks.STONE)
                && loaded.host(p.getUUID())!=null, "Legacy migration changed a replacement or lost its host");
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
            var exit = base.south(8);
            if (level.getBlockEntity(base) instanceof net.minecraft.world.level.block.entity.TheEndGatewayBlockEntity gateway)
                gateway.setExitPosition(exit,true);
            p.setYRot(180);
            p.setXRot(13);
            var aim=LivingGate.aimed(p);
            h.assertTrue(aim!=null && level.getBlockState(aim).is(type),"Missed "+type+" aimed at "+aim);
            var paper = GATE.cut(src,"surface");
            h.assertTrue(ConceptRules.apply(ConceptRules.self(p),paper),"End gate graft");
            h.assertTrue(links.host(p.getUUID()).cells.size()==(radius>0 ? 9 : 1),"Bad horizontal scope");
            if (type==Blocks.END_GATEWAY) {
                var destination = GateTransit.destination(p,links.host(p.getUUID()),p);
                h.assertTrue(destination!=null && destination.level()==level
                        && BlockPos.containing(destination.point()).equals(exit),"Lost exact gateway exit");
            }
            h.assertTrue(ConceptRules.apply(src,GATE.cut(ConceptRules.self(p),"body")),"End gate recovery");
            // Remove the entire 3x3 plane before testing the isolated gateway in its centre.
            for(int x=-radius;x<=radius;x++) for(int z=-radius;z<=radius;z++)
                level.setBlock(base.offset(x,0,z),Blocks.AIR.defaultBlockState(),18);
        }
        h.succeed();
    }
}
