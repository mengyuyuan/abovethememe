package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.*;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ToolWorkGameTest {
    private static final ToolRatings LAYER=new ToolRatings();
    private static final BlockState LOG=Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
    private static final BlockState STRIPPED=Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
    private static final BlockState WAXED=Blocks.WAXED_WEATHERED_COPPER.defaultBlockState();
    private static final BlockState RUST=Blocks.WEATHERED_COPPER.defaultBlockState();

    private static ItemStack dragon(String type) {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse("iceandfire:dragonbone_"+type)).orElseThrow());
    }
    private static ItemStack cutPart(GameTestHelper h,Focus f,String name) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+name+"/"))
                .findFirst().orElseThrow(()->new AssertionError("No "+name+" in "+rows.stream().map(r->r.keyId()).toList()));
        String key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(f,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(f,key).isEmpty(),"Duplicate or empty action "+name);
        return paper;
    }
    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Action rejected "+ConceptRules.key(paper));
    }
    private static InteractionResult click(ServerPlayer p,BlockPos pos,InteractionHand hand) {
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
        return p.gameMode.useItemOn(p,p.serverLevel(),p.getItemInHand(hand),hand,hit);
    }
    private static void use(GameTestHelper h,ServerPlayer p,BlockPos pos,InteractionHand hand,BlockState before,BlockState after) {
        var level=h.getLevel();
        level.setBlockAndUpdate(pos,before);
        var result=click(p,pos,hand);
        h.assertTrue(level.getBlockState(pos)==after && (before==after || result.consumesAction()),
                "Wrong "+p.getItemInHand(hand)+" "+before+" -> "+level.getBlockState(pos)+" expected "+after+" "+result);
    }

    public static final class Probe {
        private final BlockPos pos;
        int strips;
        boolean veto;
        Probe(BlockPos pos) { this.pos=pos; }
        @SubscribeEvent public void hear(PlayLevelSoundEvent e) {
            if (e.getSound()!=null && e.getSound().value()==SoundEvents.AXE_STRIP) ++strips;
        }
        @SubscribeEvent public void modify(BlockEvent.BlockToolModificationEvent e) {
            if (!e.getPos().equals(pos) || e.getItemAbility()!=ItemAbilities.AXE_STRIP) return;
            if (veto) e.setCanceled(true);
            else if (e.getState().is(Blocks.OAK_PLANKS)) e.setFinalState(Blocks.CHISELED_BOOKSHELF.defaultBlockState());
        }
    }

    @GameTest(template="arena",batch="tool_work",timeoutTicks=100)
    public static void stripMovesAloneAndKeepsOrientation(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,at);
            var pos=at.south(2);
            var axe=dragon("axe");
            axe.setDamageValue(4);
            p.setItemInHand(MAIN_HAND,axe);
            var probe=new Probe(pos);
            NeoForge.EVENT_BUS.register(probe);
            try {
                use(h,p,pos,MAIN_HAND,LOG,STRIPPED);
                int wear=axe.getDamageValue();
                h.assertTrue(wear==5 && probe.strips==1,"Bad baseline");
                var sheet=cutPart(h,held(p,axe),"axe_strip");
                use(h,p,pos,MAIN_HAND,LOG,LOG);
                h.assertTrue(!axe.canPerformAction(ItemAbilities.AXE_STRIP) && axe.canPerformAction(ItemAbilities.AXE_SCRAPE)
                        && axe.getDamageValue()==wear && probe.strips==1,"Cut affected wrong operation");
                use(h,p,pos,MAIN_HAND,RUST,Blocks.EXPOSED_COPPER.defaultBlockState());
                var food=new ItemStack(Items.APPLE);
                give(h,held(p,food),sheet);
                var apple=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(food));
                p.setItemInHand(OFF_HAND,apple);
                h.assertTrue(apple.canPerformAction(ItemAbilities.AXE_STRIP) && !apple.canPerformAction(ItemAbilities.AXE_SCRAPE),
                        "Public action query disagrees with apple");
                use(h,p,pos,OFF_HAND,RUST,RUST);
                use(h,p,pos,OFF_HAND,WAXED,WAXED);
                probe.veto=true;
                use(h,p,pos,OFF_HAND,LOG,LOG);
                h.assertTrue(probe.strips==1,"Canceled graft emitted sound");
                probe.veto=false;
                use(h,p,pos,OFF_HAND,LOG,STRIPPED);
                h.assertTrue(probe.strips==2 && axe.getDamageValue()==6 && apple.getCount()==1
                        && p.getMainHandItem()==axe && p.getOffhandItem()==apple,"Duplicate sound, wear or hand mutation");
                give(h,held(p,axe),cutPart(h,held(p,apple),"take/axe_strip"));
                use(h,p,pos,OFF_HAND,LOG,LOG);
                use(h,p,pos,MAIN_HAND,LOG,STRIPPED);
                h.assertTrue(probe.strips==3 && axe.getDamageValue()==7 && MiningGrants.on(axe)==null,"Failed native restore");
                System.out.println("WORK_STRIP dragonbone apple offhand axis=X veto=0 strip_sounds=3 wear=4/5/6/7 restored");
                h.succeed();
            } finally { NeoForge.EVENT_BUS.unregister(probe); }
        });
    }

    @GameTest(template="arena",batch="tool_work",timeoutTicks=100)
    public static void waxAndScrapeHaveSeparateOwners(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,at);
            var q=player(h,at.east(1));
            var pos=at.south(2);
            var axe=dragon("axe");
            var wand=new ItemStack(Items.WOODEN_PICKAXE);
            give(h,held(p,wand),cutPart(h,held(p,axe),"axe_wax_off"));
            give(h,ConceptRules.entity(p,q),cutPart(h,held(p,axe),"axe_scrape"));
            p.setItemInHand(MAIN_HAND,axe);
            use(h,p,pos,MAIN_HAND,WAXED,WAXED);
            use(h,p,pos,MAIN_HAND,RUST,RUST);
            use(h,p,pos,MAIN_HAND,LOG,STRIPPED);
            p.setItemInHand(MAIN_HAND,wand);
            use(h,p,pos,MAIN_HAND,WAXED,RUST);
            use(h,p,pos,MAIN_HAND,RUST,RUST);
            h.assertTrue(wand.getDamageValue()==1,"Receiver should pay once");
            q.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            use(h,q,pos,MAIN_HAND,WAXED,WAXED);
            use(h,q,pos,MAIN_HAND,RUST,Blocks.EXPOSED_COPPER.defaultBlockState());
            h.assertTrue(q.getMainHandItem().isEmpty() && !q.isShiftKeyDown(),"Borrowed hand leaked");
            give(h,held(p,axe),cutPart(h,ConceptRules.self(q),"take/axe_scrape"));
            give(h,held(p,axe),cutPart(h,held(p,wand),"take/axe_wax_off"));
            use(h,q,pos,MAIN_HAND,RUST,RUST);
            h.assertTrue(!ToolRatings.altered(axe),"Wrong origin after transfer");
            System.out.println("WORK_COPPER wax_only=1 scrape_only=1 hand_empty=1 recipient_wear=1 restored");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="tool_work",timeoutTicks=100)
    public static void footLoanTillsOnceAndPathsDoNotDouse(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,at);
            var pos=at.south(2);
            var level=h.getLevel();
            level.setBlockAndUpdate(at.below(),Blocks.BRICKS.defaultBlockState());
            level.removeBlock(pos.above(),false);
            var floor=ConceptRules.block(p,at.below());
            var dirt=Blocks.DIRT.defaultBlockState();
            var hoe=dragon("hoe");
            var path=dragon("shovel");
            var till=cutPart(h,held(p,hoe),"till");
            var flatten=cutPart(h,held(p,path),"shovel_flatten");
            p.setItemInHand(MAIN_HAND,hoe);
            use(h,p,pos,MAIN_HAND,dirt,dirt);
            p.setItemInHand(MAIN_HAND,path);
            use(h,p,pos,MAIN_HAND,dirt,dirt);
            give(h,floor,till);
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            use(h,p,pos,MAIN_HAND,dirt,Blocks.FARMLAND.defaultBlockState());
            var other=new ItemStack(Items.WOODEN_PICKAXE);
            p.setItemInHand(MAIN_HAND,other);
            use(h,p,pos,MAIN_HAND,Blocks.ROOTED_DIRT.defaultBlockState(),dirt);
            var roots=level.getEntitiesOfClass(ItemEntity.class,new AABB(pos).inflate(1),
                    e->e.getItem().is(Items.HANGING_ROOTS));
            h.assertTrue(roots.size()==1 && roots.get(0).getItem().getCount()==1 && other.getDamageValue()==0,
                    "Secondary drop or unrelated hand was charged incorrectly");
            p.moveTo(at.getX()+1.5,at.getY(),at.getZ()+.5,0,0);
            use(h,p,pos,MAIN_HAND,dirt,dirt);
            give(h,held(p,hoe),cutPart(h,floor,"take/till"));
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),flatten);
            p.setItemInHand(MAIN_HAND,stick);
            use(h,p,pos,MAIN_HAND,dirt,Blocks.DIRT_PATH.defaultBlockState());
            var camp=Blocks.CAMPFIRE.defaultBlockState();
            level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
            use(h,p,pos,MAIN_HAND,camp,camp);
            give(h,held(p,path),cutPart(h,held(p,stick),"take/shovel_flatten"));
            System.out.println("WORK_SOIL dragonbone hoe shovel farmland=1 roots=1 worn=0 path=1 douse=0 step_off=0");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="tool_work",timeoutTicks=100)
    public static void wholePowerHasOnlyItsUncutActions(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,at);
            var pos=at.south(2);
            var axe=dragon("axe");
            var strip=cutPart(h,held(p,axe),"axe_strip");
            var row=ItemMechanicInspector.collectItemEntries(axe).stream()
                    .filter(r->r.keyId().equals("item_power:iceandfire:dragonbone_axe")).findFirst().orElseThrow();
            var whole=ItemMechanicInspector.severItemTrait(p,axe,row.kind(),row.traitBit(),row.keyId());
            var wax=cutPart(h,held(p,whole),"axe_wax_off");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,whole),"No whole power");
            p.setItemInHand(MAIN_HAND,stick);
            use(h,p,pos,MAIN_HAND,WAXED,WAXED);
            use(h,p,pos,MAIN_HAND,LOG,LOG);
            use(h,p,pos,MAIN_HAND,RUST,Blocks.EXPOSED_COPPER.defaultBlockState());
            give(h,held(p,stick),strip);
            give(h,held(p,stick),wax);
            use(h,p,pos,MAIN_HAND,LOG,STRIPPED);
            use(h,p,pos,MAIN_HAND,WAXED,RUST);
            var again=cutPart(h,held(p,stick),"axe_strip/graft");
            use(h,p,pos,MAIN_HAND,LOG,LOG);
            give(h,held(p,stick),again);
            h.assertTrue(MiningGrants.on(stick)==null,"Reattached to host instead of power");
            System.out.println("WORK_WHOLE dragonbone axe paper stick missing=2 retained=1 restored recut");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="tool_work",timeoutTicks=100)
    public static void placedCarrierAndMountFollowTheBlockHook(GameTestHelper h) {
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,at);
            var rider=com.abovethememe.gametest.PortFixtures.rider(h.getLevel(),
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"WorkRider"));
            rider.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            rider.moveTo(at.getX()+1.5,at.getY(),at.getZ()+.5,0,0);
            var level=h.getLevel();
            var pos=at.south(2);
            var probe=new Probe(pos);
            NeoForge.EVENT_BUS.register(probe);
            try {
                var source=new ItemStack(Items.IRON_AXE);
                var bricks=new ItemStack(Items.BRICKS);
                give(h,held(p,bricks),cutPart(h,held(p,source),"axe_strip"));
                // A listener supplies a transformation not in vanilla's stripping map.
                var original=Blocks.OAK_PLANKS.defaultBlockState();
                var custom=Blocks.CHISELED_BOOKSHELF.defaultBlockState();
                p.setItemInHand(MAIN_HAND,source);
                use(h,p,pos,MAIN_HAND,original,original);
                p.setItemInHand(MAIN_HAND,bricks);
                use(h,p,pos,MAIN_HAND,original,custom);
                h.assertTrue(!bricks.isEmpty() && probe.strips==1,"Block was placed during the tool action");
                level.removeBlock(pos.above(),false);
                level.setBlockAndUpdate(pos,LOG);
                p.setShiftKeyDown(true);
                try {
                    h.assertTrue(click(p,pos,MAIN_HAND).consumesAction() && level.getBlockState(pos.above()).is(Blocks.BRICKS)
                            && level.getBlockState(pos)==LOG && bricks.isEmpty(),"Deliberate placement did not bypass tool action");
                } finally { p.setShiftKeyDown(false); }
                var floor=ConceptRules.block(p,pos.above());
                var horse=net.minecraft.world.entity.EntityType.HORSE.create(level);
                horse.moveTo(at.getX()+1.5,at.getY(),at.getZ()+.5,0,0);
                level.addFreshEntity(horse);
                var mount=ConceptRules.entity(p,horse);
                give(h,mount,cutPart(h,floor,"take/axe_strip"));
                level.removeBlock(pos.above(),false);
                rider.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                use(h,rider,pos,MAIN_HAND,original,original);
                h.assertTrue(rider.startRiding(horse,true),"Cannot mount test horse");
                use(h,rider,pos,MAIN_HAND,original,custom);
                rider.stopRiding();
                use(h,rider,pos,MAIN_HAND,original,original);
                give(h,held(p,source),cutPart(h,mount,"take/axe_strip"));
                p.setItemInHand(MAIN_HAND,source);
                use(h,p,pos,MAIN_HAND,original,custom);
                h.assertTrue(probe.strips==3 && source.getDamageValue()==1,"Block hook owner or count mismatch");
                System.out.println("WORK_MOUNT vanilla_axe event_state=3 bricks_placed=1 mounted=1 dismounted=0 restored");
                h.succeed();
            } finally { NeoForge.EVENT_BUS.unregister(probe); }
        });
    }
}
