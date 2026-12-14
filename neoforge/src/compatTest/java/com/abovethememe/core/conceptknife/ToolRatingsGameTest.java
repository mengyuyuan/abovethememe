package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ToolRatingsGameTest {
    private static final String PICK="iceandfire:dragonbone_pickaxe";
    private static final ToolRatings LAYER=new ToolRatings();

    private static ItemStack take(GameTestHelper h,Focus focus,String part) {
        var options=ConceptRules.entries(focus);
        var row=options.stream().filter(r->!r.severed() && r.keyId().startsWith(ToolRatings.PREFIX+part))
                .findFirst().orElseThrow(()->new AssertionError("No rating "+part+" on "+focus.stack()+" "+
                        options.stream().map(r->r.keyId()).toList()));
        String key=row.keyId().substring(ToolRatings.PREFIX.length());
        var paper=LAYER.cut(focus,key);
        h.assertTrue(!paper.isEmpty() && LAYER.cut(focus,key).isEmpty(),"Empty or repeated rating "+key);
        return paper;
    }

    private static void give(GameTestHelper h,Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Grant failed "+ConceptRules.key(paper)+" on "+f.stack());
    }

    private static void mine(GameTestHelper h,ServerPlayer p,BlockPos target,boolean expected) {
        var level=h.getLevel();
        level.setBlockAndUpdate(target,Blocks.DIAMOND_ORE.defaultBlockState());
        h.assertTrue(p.gameMode.destroyBlock(target) && level.isEmptyBlock(target),"Ore not mined");
        var drops=level.getEntitiesOfClass(ItemEntity.class,new AABB(target).inflate(.5));
        h.assertTrue(expected ? drops.size()==1 && drops.get(0).getItem().is(Items.DIAMOND)
                && drops.get(0).getItem().getCount()==1 : drops.isEmpty(),"expected diamond="+expected+" got "+drops);
        drops.forEach(ItemEntity::discard);
    }

    private static ItemStack dragon() {
        return new ItemStack(BuiltInRegistries.ITEM.getOptional(ResourceLocation.tryParse(PICK)).orElseThrow());
    }

    @GameTest(template="arena",batch="tool_ratings",timeoutTicks=100)
    public static void speedAndHarvestMoveIndependently(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var ore=Blocks.DIAMOND_ORE.defaultBlockState();
            var pick=dragon();
            pick.setDamageValue(7);
            float speed=pick.getDestroySpeed(ore);
            h.assertTrue(speed>1 && pick.isCorrectToolForDrops(ore),"Bad dragonbone baseline");
            var apple=new ItemStack(Items.APPLE);
            give(h,held(p,apple),take(h,held(p,pick),"speed/item/"));
            h.assertTrue(pick.getDestroySpeed(ore)==1 && pick.isCorrectToolForDrops(ore),"Source lost wrong part");
            h.assertTrue(apple.getDestroySpeed(ore)==speed && !apple.isCorrectToolForDrops(ore)
                    && apple.getDestroySpeed(Blocks.DIRT.defaultBlockState())==1,"Flat or overbroad speed");
            p.setItemInHand(MAIN_HAND,apple);
            mine(h,p,pos.south(2),false);
            give(h,held(p,apple),take(h,held(p,pick),"drops/item/"));
            h.assertTrue(!pick.isCorrectToolForDrops(ore) && pick.getDamageValue()==7,"Source harvest or wear leaked");
            var saved=com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(apple));
            p.setItemInHand(MAIN_HAND,saved);
            mine(h,p,pos.south(2),true);
            give(h,held(p,pick),take(h,held(p,saved),"take/speed/"));
            h.assertTrue(saved.getDestroySpeed(ore)==1 && saved.isCorrectToolForDrops(ore),"Harvest only failed");
            give(h,held(p,pick),take(h,held(p,saved),"take/drops/"));
            h.assertTrue(!saved.isCorrectToolForDrops(ore) && pick.getDestroySpeed(ore)==speed
                    && pick.isCorrectToolForDrops(ore) && pick.getDamageValue()==7 && !ToolRatings.missing(pick,true)
                    && !ToolRatings.missing(pick,false),"Source did not recover");
            System.out.println("RATING_SPLIT dragonbone speed="+speed+" dirt=1 diamond=0/1 restored wear=7");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="tool_ratings",timeoutTicks=100)
    public static void emptyHandSupportPassengerAndRemoval(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var other=com.abovethememe.gametest.PortFixtures.rider(h.getLevel(),
                    new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(),"MiningRider"));
            other.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            other.moveTo(pos.getX()+2.5,pos.getY(),pos.getZ()+.5,0,0);
            var ore=Blocks.DIAMOND_ORE.defaultBlockState();
            var pick=new ItemStack(Items.DIAMOND_PICKAXE);
            var support=ConceptRules.block(p,pos.below());
            h.getLevel().setBlockAndUpdate(pos.below(),Blocks.BRICKS.defaultBlockState());
            give(h,ConceptRules.self(p),take(h,held(p,pick),"speed/"));
            give(h,support,take(h,held(p,pick),"drops/"));
            p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            other.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            h.assertTrue(p.getDigSpeed(ore,pos)>other.getDigSpeed(ore,pos) && p.hasCorrectToolForDrops(ore)
                    && !other.hasCorrectToolForDrops(ore),"Personal grant or support leaked");
            mine(h,p,pos.south(2),true);
            var tag=new CompoundTag();
            ActionSites.get(h.getLevel()).ratings.save(tag);
            var read=new MiningGrants();
            read.load(tag);
            h.assertTrue(read.bound(pos.below()),"Saved support lost");
            var horse=EntityType.HORSE.create(h.getLevel());
            horse.moveTo(pos.getX()+2.5,pos.getY(),pos.getZ()+.5,0,0);
            h.getLevel().addFreshEntity(horse);
            var mount=ConceptRules.entity(p,horse);
            give(h,mount,take(h,support,"take/drops/"));
            h.assertTrue(!p.hasCorrectToolForDrops(ore),"Support still grants harvest");
            h.assertTrue(other.startRiding(horse,true),"Cannot mount test horse");
            h.assertTrue(other.hasCorrectToolForDrops(ore),"Passenger did not inherit");
            other.stopRiding();
            h.assertTrue(!other.hasCorrectToolForDrops(ore),"Harvest persisted after dismount");
            give(h,support,take(h,mount,"take/drops/"));
            h.getLevel().removeBlock(pos.below(),false);
            var sheets=h.getLevel().getEntitiesOfClass(ItemEntity.class,new AABB(pos.below()).inflate(.5),
                    e->ConceptRules.key(e.getItem()).startsWith(ToolRatings.PREFIX+"drops/"));
            h.assertTrue(sheets.size()==1 && !p.hasCorrectToolForDrops(ore),"Block must release one sheet");
            give(h,held(p,pick),sheets.get(0).getItem().copy());
            sheets.get(0).discard();
            give(h,held(p,pick),take(h,ConceptRules.self(p),"take/speed/"));
            h.assertTrue(pick.isCorrectToolForDrops(ore) && p.getMainHandItem().isEmpty(),"Real hand mutated");
            System.out.println("RATING_CARRIERS empty_hand_diamond=1 support passenger dismount save remove=1");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="tool_ratings",timeoutTicks=100)
    public static void oneBrickCarriesOnlyTheChosenRating(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var stack=new ItemStack(Items.BRICKS,4);
            var source=new ItemStack(Items.GOLDEN_PICKAXE);
            var speed=take(h,held(p,source),"speed/");
            p.setItemInHand(MAIN_HAND,speed);
            p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,stack);
            p.setShiftKeyDown(true);
            ConceptRules.use(p,MAIN_HAND);
            p.setShiftKeyDown(false);
            var block=p.getInventory().items.stream().filter(s->s.is(Items.BRICKS) && MiningGrants.on(s)!=null)
                    .findFirst().orElseThrow();
            h.assertTrue(speed.isEmpty() && block.getCount()==1 && stack.getCount()==3
                    && MiningGrants.on(stack)==null,"Stack was not split once");
            int index=p.getInventory().items.indexOf(block);
            p.getInventory().removeItemNoUpdate(index);
            p.setItemInHand(MAIN_HAND,block);
            var target=pos.south(2);
            h.getLevel().removeBlock(target,false);
            h.getLevel().setBlockAndUpdate(target.below(),Blocks.STONE.defaultBlockState());
            var hit=new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atBottomCenterOf(target),
                    net.minecraft.core.Direction.UP,target.below(),false);
            var result=block.useOn(new net.minecraft.world.item.context.UseOnContext(p,MAIN_HAND,hit));
            h.assertTrue(result.consumesAction() && block.isEmpty() && h.getLevel().getBlockState(target).is(Blocks.BRICKS),"Placement failed");
            var placed=ConceptRules.block(p,target);
            give(h,held(p,source),take(h,placed,"take/speed/"));
            h.assertTrue(source.getDestroySpeed(Blocks.STONE.defaultBlockState())>1 && MiningGrants.read(placed)==null,
                    "Placed grant did not come back");
            System.out.println("RATING_PLACE bricks=3+1 survival_placement=1 recovered");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="tool_ratings",timeoutTicks=100)
    public static void wholePowerPreservesHoles(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var pick=dragon();
            var ore=Blocks.DIAMOND_ORE.defaultBlockState();
            float speed=pick.getDestroySpeed(ore);
            var fast=take(h,held(p,pick),"speed/");
            var row=ItemMechanicInspector.collectItemEntries(pick).stream()
                    .filter(r->r.keyId().equals("item_power:"+PICK)).findFirst().orElseThrow();
            var whole=ItemMechanicInspector.severItemTrait(p,pick,row.kind(),row.traitBit(),row.keyId());
            h.assertTrue(!whole.isEmpty() && !pick.isCorrectToolForDrops(ore),"Whole power transfer failed");
            var access=take(h,held(p,whole),"drops/paper/");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,whole),"Whole power mount failed");
            h.assertTrue(stick.getDestroySpeed(ore)==1 && !stick.isCorrectToolForDrops(ore),"Whole power regrew cut ratings");
            give(h,held(p,stick),access);
            give(h,held(p,stick),fast);
            h.assertTrue(stick.getDestroySpeed(ore)==speed && stick.isCorrectToolForDrops(ore)
                    && MiningGrants.on(stick)==null,"Did not restore to embedded native tool");
            var recut=take(h,held(p,stick),"speed/graft/");
            h.assertTrue(stick.getDestroySpeed(ore)==1 && stick.isCorrectToolForDrops(ore),"Graft cut failed");
            give(h,held(p,stick),recut);
            System.out.println("RATING_WHOLE dragonbone to paper to stick holes=2 restored recut");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="tool_ratings",timeoutTicks=100)
    public static void miningComponentBelongsToThisStack(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,4,2)));
            var custom=new ItemStack(Items.STICK);
            custom.set(net.minecraft.core.component.DataComponents.TOOL,
                    new net.minecraft.world.item.component.Tool(java.util.List.of(),13,1));
            var block=Blocks.CLAY.defaultBlockState();
            var target=new ItemStack(Items.CARROT);
            give(h,held(p,target),take(h,held(p,custom),"speed/"));
            h.assertTrue(custom.getDestroySpeed(block)==1 && target.getDestroySpeed(block)==13
                    && new ItemStack(Items.STICK).getDestroySpeed(block)==1,"Tool component lost or leaked");
            give(h,held(p,custom),take(h,held(p,target),"take/"));
            h.assertTrue(custom.getDestroySpeed(block)==13 && target.getDestroySpeed(block)==1,"Component return failed");
            System.out.println("RATING_COMPONENT custom_stick_to_carrot=13 regular_stick=1 restored");
            h.succeed();
        });
    }
}
