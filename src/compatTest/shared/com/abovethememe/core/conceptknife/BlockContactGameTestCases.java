package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.BlockContactGameTest.ContactSoundProbe;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.Set;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Enter through the original server callbacks, including wear and consumption. */
final class BlockContactGameTestCases {
    private static final String FLINT="minecraft:item.flintandsteel.use";
    private static final String STRIP="minecraft:item.axe.strip";
    private static final String SCRAPE="minecraft:item.axe.scrape";
    private static final String DYE="minecraft:item.dye.use";
    static final Set<String> TRACKED=Set.of(FLINT,STRIP,SCRAPE,DYE);
    record Cue(String id,Vec3 point,float volume,float pitch) {}

    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,other;
    private final BlockPos pos;

    BlockContactGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        pos=owner.blockPosition().south(2);
        other=player(h,owner.blockPosition().south(5));
        other.setYRot(-90);
        other.setYHeadRot(-90);
    }

    private Cue expect(ContactSoundProbe probe,String id,Vec3 at) {
        h.assertTrue(probe.sounds.size()==1,"Expected one "+id+" got "+probe.sounds);
        var sound=probe.sounds.remove(0);
        h.assertTrue(sound.id().equals(id) && sound.point().distanceToSqr(at)<1e-6
                && sound.volume()>0 && sound.pitch()>0,"Expected "+id+" at "+at+" got "+sound);
        return sound;
    }

    private void quiet(ContactSoundProbe probe) {
        h.assertTrue(probe.sounds.isEmpty(),"Unexpected contact sound "+probe.sounds);
    }

    private ItemStack transfer(ItemStack donor,String slot) {
        var slots=HitEffects.slots(level,donor,Part.USE_SOUND);
        h.assertTrue(slots.contains(slot),"Missing "+slot+" in "+slots);
        var paper=take(h,held(owner,donor),"use_sound/item",slot);
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),reload(paper));
        stick=reload(stick);
        other.setItemInHand(MAIN_HAND,stick);
        return stick;
    }

    private void replay(ContactSoundProbe probe,ItemStack stick,Cue original,Vec3 at) {
        stick.use(level,other,MAIN_HAND);
        var played=expect(probe,original.id(),at);
        h.assertTrue(original.volume()==played.volume() && original.pitch()==played.pitch(),
                "Sound parameters changed "+original+" -> "+played);
        h.assertTrue(HitEffects.slots(level,stick,Part.USE_SOUND).stream().noneMatch(s->s.startsWith(original.id())),
                "Host learned its own replay");
    }

    private void restore(ContactSoundProbe probe,ItemStack donor,ItemStack stick) {
        give(h,held(owner,donor),take(h,held(owner,stick),"take/use_sound",""));
        h.assertTrue(!ToolRatings.altered(donor) && MiningGrants.on(stick)==null,"Incomplete return");
        stick.use(level,other,MAIN_HAND);
        quiet(probe);
    }

    private void click(ItemStack item,InteractionHand hand,BlockState before,BlockState after) {
        level.setBlockAndUpdate(pos,before);
        owner.setItemInHand(hand,item);
        int wear=item.getDamageValue();
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos.above()),Direction.UP,pos,false);
        var result=owner.gameMode.useItemOn(owner,level,item,hand,hit);
        h.assertTrue(result.consumesAction() && level.getBlockState(pos)==after && item.getDamageValue()==wear+1,
                "Expected "+after+" wear="+(wear+1)+" got "+level.getBlockState(pos)+" "+result+" "+item.getDamageValue());
    }

    private void replayAtBlock(ContactSoundProbe probe,ItemStack stick,Cue original,BlockState before) {
        var aim=other.blockPosition().east(2).above();
        level.setBlockAndUpdate(aim,before);
        other.setXRot(11); // Aim below the rim of the short campfire model.
        h.assertTrue(other.pick(32,1,false) instanceof BlockHitResult hit && hit.getBlockPos().equals(aim),"Missed "+aim);
        replay(probe,stick,original,Vec3.atCenterOf(aim));
        h.assertTrue(level.getBlockState(aim)==before && level.isEmptyBlock(aim.above()),"Sound also changed the target");
    }

    void flint() {
        var flint=new ItemStack(Items.FLINT_AND_STEEL);
        var lit=Blocks.CAMPFIRE.defaultBlockState().setValue(BlockStateProperties.LIT,true);
        var dark=lit.setValue(BlockStateProperties.LIT,false);
        level.setBlockAndUpdate(pos.below(),Blocks.STONE.defaultBlockState());
        try (var probe=new ContactSoundProbe(level)) {
            click(flint,MAIN_HAND,dark,lit);
            var original=expect(probe,FLINT,Vec3.atCenterOf(pos));
            var stick=transfer(flint,FLINT+"@block");
            click(flint,MAIN_HAND,dark,lit);
            quiet(probe);
            replayAtBlock(probe,stick,original,dark);
            other.moveTo(other.getX(),level.getMaxBuildHeight()-5,other.getZ(),-90,-90);
            h.assertTrue(other.pick(32,1,false).getType()==HitResult.Type.MISS,"Expected open sky");
            replay(probe,stick,original,other.position());
            restore(probe,flint,stick);
            click(flint,MAIN_HAND,dark,lit);
            expect(probe,FLINT,Vec3.atCenterOf(pos));
        }
        System.out.println("BLOCK_CONTACT_FLINT campfire=lit/lit/lit wear=3 sound=1/0/1 stick=new_block,sky_self pitch=kept");
        h.succeed();
    }

    void axe() {
        var axe=new ItemStack(Items.IRON_AXE);
        var log=Blocks.OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        var stripped=Blocks.STRIPPED_OAK_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,Direction.Axis.X);
        var copper=Blocks.WEATHERED_COPPER.defaultBlockState();
        var scraped=Blocks.EXPOSED_COPPER.defaultBlockState();
        try (var probe=new ContactSoundProbe(level)) {
            click(axe,OFF_HAND,log,stripped);
            var original=expect(probe,STRIP,Vec3.atCenterOf(pos));
            click(axe,OFF_HAND,copper,scraped);
            expect(probe,SCRAPE,Vec3.atCenterOf(pos));
            var stick=transfer(axe,STRIP+"@block");
            click(axe,OFF_HAND,log,stripped);
            quiet(probe);
            click(axe,OFF_HAND,copper,scraped);
            expect(probe,SCRAPE,Vec3.atCenterOf(pos));
            replayAtBlock(probe,stick,original,log);
            restore(probe,axe,stick);
            click(axe,OFF_HAND,log,stripped);
            expect(probe,STRIP,Vec3.atCenterOf(pos));
        }
        System.out.println("BLOCK_CONTACT_AXE hand=off strip=1/0/1 axis=x scrape=1/1 wear=5 stick=sound_only");
        h.succeed();
    }

    private Sheep sheep(Vec3 at) {
        var animal=EntityType.SHEEP.create(level);
        animal.setColor(DyeColor.WHITE);
        animal.moveTo(at.x,at.y,at.z,0,0);
        h.assertTrue(level.addFreshEntity(animal),"Failed to spawn sheep");
        return animal;
    }

    private void color(Sheep sheep,ItemStack dye) {
        sheep.setColor(DyeColor.WHITE);
        owner.setItemInHand(MAIN_HAND,dye);
        var result=dye.interactLivingEntity(owner,sheep,MAIN_HAND);
        h.assertTrue(result.consumesAction() && sheep.getColor()==DyeColor.RED && dye.isEmpty(),
                "Single dye did not color the sheep and run out");
    }

    void dye() {
        var source=sheep(Vec3.atBottomCenterOf(pos));
        var target=sheep(other.getEyePosition().add(3,-.7,0));
        try (var probe=new ContactSoundProbe(level)) {
            color(source,new ItemStack(Items.RED_DYE));
            var original=expect(probe,DYE,source.position());
            var red=new ItemStack(Items.RED_DYE);
            var stick=transfer(red,DYE+"@entity");
            h.assertTrue(ConceptKnifeDispatcher.findAimedLiving(level,other,32)==target,"Missed second sheep");
            replay(probe,stick,original,target.position());
            h.assertTrue(target.getColor()==DyeColor.WHITE,"Replayed sound dyed the other sheep");
            restore(probe,red,stick);
            color(source,red);
            expect(probe,DYE,source.position());
            var last=new ItemStack(Items.RED_DYE);
            var second=transfer(last,DYE+"@entity");
            color(source,last);
            quiet(probe);
            replay(probe,second,original,target.position());
            h.assertTrue(target.getColor()==DyeColor.WHITE,"Consumed donor's replay also dyed target");
        } finally {
            source.discard();
            target.discard();
        }
        System.out.println("BLOCK_CONTACT_DYE red=consumed sound=1/returned/muted stick=new_sheep white=kept");
        h.succeed();
    }

    private void creativeClick(Sheep sheep,ItemStack dye) {
        sheep.setColor(DyeColor.WHITE);
        var result=owner.interactOn(sheep,MAIN_HAND);
        h.assertTrue(result.consumesAction() && sheep.getColor()==DyeColor.BLUE
                && owner.getMainHandItem()==dye && dye.getCount()==1,
                "Creative interaction changed original stack or failed to color");
    }

    void creativeDye() {
        owner.setGameMode(GameType.CREATIVE);
        var blue=new ItemStack(Items.BLUE_DYE);
        owner.setItemInHand(MAIN_HAND,blue);
        var source=sheep(Vec3.atBottomCenterOf(pos));
        try (var probe=new ContactSoundProbe(level)) {
            creativeClick(source,blue);
            expect(probe,DYE,source.position());
            var stick=transfer(blue,DYE+"@entity");
            creativeClick(source,blue);
            quiet(probe);
            restore(probe,blue,stick);
            creativeClick(source,blue);
            expect(probe,DYE,source.position());
        } finally {
            source.discard();
        }
        System.out.println("BLOCK_CONTACT_CREATIVE player=interactOn blue=copy hand=1/1/1 sound=1/0/1");
        h.succeed();
    }
}
