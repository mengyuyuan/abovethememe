package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.BorrowedForm;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.entity.slice.SlicedBlockEntity;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.world.Container;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;

final class SplitCargoGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos pos;
    private final ServerPlayer player;
    private final AABB area;
    private final Adhesion adhesion=new Adhesion();

    SplitCargoGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        pos=h.absolutePos(new BlockPos(4,4,4));
        area=new AABB(pos).inflate(1.5);
        player=ActionRouteGameTest.player(h,pos.south(3));
    }

    private String key(Focus focus,String action) {
        return ConceptRules.entries(focus).stream().filter(e->!e.severed()
                && e.keyId().startsWith(Adhesion.PREFIX+action+"/"))
                .map(e->e.keyId().substring(Adhesion.PREFIX.length())).findFirst().orElse("");
    }
    private ItemStack cut(Focus focus,String action) {
        var id=key(focus,action);
        var paper=adhesion.cut(focus,id);
        h.assertTrue(!paper.isEmpty() && adhesion.cut(focus,id).isEmpty(),"Lost or repeated adhesion "+action);
        return reload(paper);
    }
    private String install(Focus focus) {
        var donor=pos.west(3);
        level.setBlockAndUpdate(donor,Blocks.AIR.defaultBlockState());
        level.setBlockAndUpdate(donor,Blocks.SLIME_BLOCK.defaultBlockState());
        var paper=cut(ConceptRules.block(player,donor),"cut");
        var id=ConceptRules.key(paper);
        h.assertTrue(ConceptRules.apply(focus,paper) && paper.isEmpty(),"Cannot install adhesion");
        return id;
    }

    void living() {
        for (var form:new BorrowedForm[]{BorrowedForm.PAPER_WIDE,BorrowedForm.DEFAULT}) {
            var cow=h.spawn(EntityType.COW,new BlockPos(4,4,4));
            var body=ConceptRules.entity(player,cow);
            String id=install(body);
            var protection=JsonTraitPaperItem.createItemEnchantPaper("minecraft:protection",4,"Cow");
            h.assertTrue(LivingEnchantments.give(cow,protection,true)!=null,"Failed to enchant cow");
            var enchantKey=LivingEnchantments.entries(cow).get(0).keyId();
            var state=Blocks.CHEST.defaultBlockState();
            var chest=VirtualMachineScope.create(level,pos,state,null);
            ((Container)chest).setItem(0,new ItemStack(Items.DIAMOND,7));
            var paper=JsonTraitPaperItem.createBlockUiPaper("minecraft:chest","Chest",NbtUtils.writeBlockState(state),
                    true,SplitCargoGameTest.save(chest),"",0L);
            h.assertTrue(PlayerUniversalTraitHandler.applyBlockUiToEntity(level,cow,paper)!=null,"Failed to mount chest");
            var normal=BlockSliceProcessor.computeCutNormal(player,form);
            cow.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(Items.STICK));
            var original=SeveredCapabilityProvider.get(cow).orElseThrow();
            original.setMaxHealthCutFactor(.5);
            ConceptKnifeDispatcher.reapplyHealthBarCut(cow,original);
            float maxHealth=cow.getMaxHealth();
            EntitySliceProcessor.handleLivingPhysicalSplit(level,player,cow,original,form);
            var halves=level.getEntitiesOfClass(Cow.class,area,Cow::isAlive);
            h.assertTrue(halves.size()==2 && halves.contains(cow),"Expected two halves at "+pos+"; found "+halves
                    +" original="+cow+" depth="+original.getSplitDepth()+" hp="+cow.getHealth()
                    +" boss="+com.abovethememe.core.sin.SinScoreTracker.isBossEntity(cow));
            for (var half:halves) {
                var cap=SeveredCapabilityProvider.get(half).orElseThrow();
                var direction=new Vec3(cap.getSliceNormalX(),cap.getSliceNormalY(),cap.getSliceNormalZ());
                h.assertTrue(cap.getSliceHalfSign()==(half==cow ? 1 : -1) && direction.dot(normal)>.9999,
                        "Cow halves lost complementary cut planes");
                h.assertTrue(half.getMaxHealth()==maxHealth && cap.getMaxHealthCutFactor()==.5,"Cow health factor changed");
                h.assertTrue(half==cow ? half.getMainHandItem().is(Items.STICK) : half.getMainHandItem().isEmpty(),
                        "Held item lost or duplicated");
                var data=half.getPersistentData();
                var ui=PlayerUniversalTraitHandler.TAG_PLAYER_GRAFTED_UI;
                if (half!=cow) {
                    h.assertTrue(key(ConceptRules.entity(player,half),"take").isEmpty(),"Duplicated cow paper");
                    h.assertTrue(!data.contains(ui) && LivingEnchantments.entries(half).isEmpty()
                            && LivingEnchantments.take(half,enchantKey).isEmpty(),"Duplicated chest or enchantment");
                } else {
                    var saved=data.getCompound(ui).getCompound(JsonTraitPaperItem.TAG_UI_BE_NBT);
                    var stack=((Container)VirtualMachineScope.create(level,pos,state,saved)).getItem(0);
                    h.assertTrue(stack.is(Items.DIAMOND) && stack.getCount()==7,"Lost original chest");
                    h.assertTrue(!LivingEnchantments.take(half,enchantKey).isEmpty()
                            && LivingEnchantments.take(half,enchantKey).isEmpty(),"Wrong enchantment ownership");
                }
            }
            h.assertTrue(ConceptRules.key(cut(body,"take")).equals(id),"Wrong cow paper");
            halves.forEach(Cow::discard);
        }
        pass("COW planes=flat,diagonal halves=2 papers=1 factor=0.5 held=1 enchant=1 diamonds=7+0");
    }

    private ItemStack split(BlockState state,BorrowedForm form) {
        var normal=BlockSliceProcessor.computeCutNormal(player,form);
        h.assertTrue(BlockHarvest.run(player,pos,()->BlockHarvest.remove(player,pos,
                ()->BlockSliceProcessor.sliceSingleBlock(level,pos,normal,true))),"Slice failed");
        var halves=level.getEntitiesOfClass(SlicedBlockEntity.class,area);
        h.assertTrue(level.isEmptyBlock(pos) && halves.size()==2 && level.getEntitiesOfClass(ItemEntity.class,area).isEmpty(),
                "Source block remained or dropped before shatter");
        var upper=halves.stream().filter(s->s.getHalfSign()==1).findFirst().orElseThrow();
        var lower=halves.stream().filter(s->s.getHalfSign()==-1).findFirst().orElseThrow();
        var saved=upper.saveWithoutId(new CompoundTag());
        upper.discard();
        var restored=new SlicedBlockEntity(ModEntities.SLICED_BLOCK.get(),level);
        restored.load(saved);
        h.assertTrue(restored.getHalfSign()==1,"Lost upper sign after reload");
        for (var half:new SlicedBlockEntity[]{lower,restored}) {
            var plane=new Vec3(half.getNx(),half.getNy(),half.getNz());
            h.assertTrue(half.getBlockState().equals(state) && plane.dot(normal)>.9999 && half.isSculptureMode(),
                    "Slice lost direction, shape or state");
            half.hurt(level.damageSources().playerAttack(player),1);
            half.hurt(level.damageSources().playerAttack(player),1);
        }
        var drops=level.getEntitiesOfClass(ItemEntity.class,area);
        h.assertTrue(drops.size()==1 && drops.get(0).getItem().is(state.getBlock().asItem())
                && drops.get(0).getItem().getCount()==1,"Wrong or repeated shatter drop "+drops);
        var result=reload(drops.get(0).getItem());
        drops.get(0).discard();
        return result;
    }

    void stripped() {
        var state=Blocks.SLIME_BLOCK.defaultBlockState();
        level.setBlockAndUpdate(pos,state);
        var sheet=cut(ConceptRules.block(player,pos),"cut");
        var focus=held(player,split(state,BorrowedForm.PAPER_WIDE));
        h.assertTrue(key(focus,"cut").isEmpty() && ConceptRules.apply(focus,sheet) && sheet.isEmpty()
                && !key(focus,"cut").isEmpty(),"Stripped slime did not keep its cut");
        pass("SLIME dropped=1 stripped=1 restored=1");
    }
    void bedrock() {
        var state=Blocks.BEDROCK.defaultBlockState();
        level.setBlockAndUpdate(pos,state);
        h.assertTrue(severBlockTrait(level,pos,BLOCK_HARDNESS,"hardness",player) && hasFlag(level,pos,BLOCK_HARDNESS),
                "Bedrock hardness not cut");
        var id=install(ConceptRules.block(player,pos));
        var stack=split(state,BorrowedForm.DEFAULT);
        var data=ConceptRules.data(stack);
        h.assertTrue(data!=null && (data.getInt(SEVERED_MASK)&BLOCK_HARDNESS)!=0,"Hardness restored unexpectedly");
        h.assertTrue(ConceptRules.key(cut(held(player,stack),"take")).equals(id),"Bedrock paper lost");
        pass("BEDROCK dropped=1 cut_hardness=1 papers=1");
    }
    void mounted() {
        for (var state:new BlockState[]{Blocks.GLASS.defaultBlockState(),
                Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X)}) {
            for (var form:new BorrowedForm[]{BorrowedForm.PAPER_WIDE,BorrowedForm.DEFAULT}) {
                level.setBlockAndUpdate(pos,state);
                var id=install(ConceptRules.block(player,pos));
                var drop=split(state,form);
                h.assertTrue(ConceptRules.key(cut(held(player,drop),"take")).equals(id),"Mounted paper lost");
            }
        }
        pass("MOUNT glass=flat,diagonal log_x=flat,diagonal dropped=1 papers=1");
    }
    private void pass(String result) {
        System.out.println("SPLIT_CARGO_"+result);
        h.succeed();
    }
}
