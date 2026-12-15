package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.nbt.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.*;
import java.util.*;
import java.nio.file.*;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class LivingPhotoGameTest {
    @GameTest(template="arena",timeoutTicks=200)
    public static void cutScene(GameTestHelper h) {
        var sl=h.getLevel();
        var m=Photos.current;
        h.assertTrue(m!=null && m.studio()!=null,"Missing studio or recorder");
        var base=h.absolutePos(new BlockPos(5,2,5));
        var spot=base.offset((base.getX()&15)==15?-1:1,0,0);
        sl.setBlockAndUpdate(spot,Blocks.CHEST.defaultBlockState());
        var original=(ChestBlockEntity)sl.getBlockEntity(spot);
        original.setItem(0,new ItemStack(Items.DIAMOND,3));
        var actor=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"photographer"));
        actor.moveTo(base.getX()+.5,base.getY(),base.getZ()-2.5,0,0);
        var sheep=EntityType.SHEEP.create(sl);
        sheep.moveTo(base.getX()+.5,base.getY(),base.getZ()+.5,0,0);
        sheep.setNoAi(true);
        sl.addFreshEntity(sheep);
        var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
        actor.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,camera);
        m.shoot(actor,camera,false,null);
        var f=m.album.active.values().stream().filter(p->p.subjects.contains(sheep.getUUID())).findFirst().orElseThrow();
        h.assertTrue(sheep.isRemoved() && f.terrain.size()==1,"Shutter did not take exactly the visible sheep's chunk");
        h.assertTrue(new PhotoPortrait(f,m.studio()).capture(true).size()==1 && f.loaded.isEmpty(),
                "Dormant sheep missing in preview or viewing forced a chunk load");
        Scene.load(f,m.studio(),f.key(spot));
        var screen=f.toWorld(base.north());
        for (int i=0;i<3;i++) m.studio().setBlockAndUpdate(screen.above(i),Blocks.STONE.defaultBlockState());
        h.assertTrue(new PhotoPortrait(f,m.studio()).capture(true).isEmpty(),"Saw the sheep through a wall");
        for (int i=0;i<3;i++) m.studio().setBlockAndUpdate(screen.above(i),Blocks.AIR.defaultBlockState());
        h.assertTrue(new PhotoPortrait(f,m.studio()).capture(true).size()==1,"Removing the wall did not reveal the sheep");
        PhotoPortrait.print(f,m.studio());
        h.assertTrue(PhotoPortrait.display(f,m.studio()).size()==1,"Could not seal a portrait");
        var chest=(ChestBlockEntity)m.studio().getBlockEntity(f.toWorld(spot));
        h.assertTrue(chest!=null && chest.getItem(0).getCount()==3,"Chest data did not survive the move");
        chest.removeItem(0,3);
        m.edit(f.toWorld(spot));
        f.data.putInt("Before",20);
        var row=new CompoundTag();
        row.putUUID("Key",actor.getUUID());
        row.putUUID("Skin",actor.getUUID());
        row.putString("Name","photographer");
        row.putDouble("Y",base.getY());
        row.putDouble("X",base.getX());
        f.append(true,-10,row);
        var change=new CompoundTag();
        change.putLong("Pos",spot.asLong());
        change.put("From",NbtUtils.writeBlockState(Blocks.AIR.defaultBlockState()));
        change.put("To",NbtUtils.writeBlockState(Blocks.CHEST.defaultBlockState()));
        f.append(false,-5,change);
        m.seek(f,-10);
        h.assertTrue(FrameHistory.poses(f).size()==1 && chest.isEmpty(),"Scrub rewrote edits or lost the actor");
        m.reset(f);
        chest=(ChestBlockEntity)m.studio().getBlockEntity(f.toWorld(spot));
        h.assertTrue(chest.getItem(0).getCount()==3 && original.getItem(0).getCount()==3,"Reset damaged the source");
        h.assertTrue(!f.data.contains("Portrait"),"Reset kept a sealed portrait");
        h.assertTrue(f.time==0 && !f.playing && f.edited.isEmpty(),"Bad reset cursor");
        var scheduled=f.toWorld(spot).above();
        m.studio().scheduleTick(scheduled,Blocks.STONE,50);
        m.studio().scheduleTick(scheduled,net.minecraft.world.level.material.Fluids.WATER,60);
        Scene.retire(f,m.studio(),Set.of());
        h.assertTrue(f.loaded.isEmpty() && f.list("Live").stream().filter(t -> ((CompoundTag)t).getBoolean("Captured")).count()==1,
                "Bad sleep. Live="+f.list("Live").size()+" Captured="+f.list("Creatures").size()+" Loaded="+f.loaded.size()+" Residents="+f.residents.size());
        Scene.load(f,m.studio(),f.key(spot));
        h.assertTrue(m.studio().getBlockTicks().hasScheduledTick(scheduled,Blocks.STONE) &&
                m.studio().getFluidTicks().hasScheduledTick(scheduled,net.minecraft.world.level.material.Fluids.WATER),
                "Sleeping lost scheduled ticks");
        m.seek(f,-10);
        Scene.store(f,m.studio());
        try {
            var file=m.album.export(f);
            var root=Files.createTempDirectory(file.getParent(),"other-instance");
            var other=new Album(root);
            var imported=PhotoPort.read(file);
            Scene.validate(new Photo(imported,1));
            Files.copy(file,root.resolve(file.getFileName()));
            other.open();
            Photo x=other.get(imported.getUUID("Id"));
            h.assertTrue(x!=null && !x.id.equals(f.id) && x.frames.containsKey(-10),"Independent import failed");
            h.assertTrue(x.time==0 && x.terrain.get(x.key(spot)).getInt("BaseTime")==-10,"Lost source cursor in transit");
            x=new Photo(x.data,17);
            Scene.load(x,m.studio(),x.key(spot));
            h.assertTrue(m.studio().getBlockState(x.toWorld(spot)).is(Blocks.CHEST),"Copy started at wrong point of recording");
            other.close();
        } catch (Exception e) { throw new RuntimeException(e); }
        m.seek(f,0);
        int oldCount=f.subjects.size();
        m.release(actor,f,actor.position(),true);
        h.assertTrue(f.subjects.size()==oldCount+1,"Released animal no longer contributes to its own developing photo");
        h.assertTrue(f.list("Live").stream().noneMatch(t -> ((CompoundTag)t).getBoolean("Captured")),"Release duplicated captives");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=80)
    public static void exposureWindow(GameTestHelper h) {
        var sl=h.getLevel();
        var tag=new CompoundTag();
        tag.putUUID("Id",UUID.randomUUID());
        var spot=h.absolutePos(new BlockPos(3,1,3));
        tag.putLong("Center",spot.asLong());
        tag.putInt("Before",18000);
        Photo f=new Photo(tag,22);
        var past=new FrameHistory();
        past.now=24000;
        var who=UUID.randomUUID();
        f.subject(who);
        long key=f.key(spot);
        past.footstep(who,6000,key);
        past.footstep(who,5999,key+1);
        past.footstep(UUID.randomUUID(),20000,key+2);
        for (int t:new int[]{5999,6000,23999,24001}) past.history.add(new FrameHistory.Record(t,key,false,new CompoundTag()));
        past.age=18000;
        var resumed=new FrameHistory();
        PhotoMemory.restore(resumed,past.now,18000,PhotoMemory.snapshot(past));
        h.assertTrue(resumed.age==18000 && resumed.history.size()==2,"Restart changed the history window");
        resumed.collect(f,sl);
        h.assertTrue(f.terrain.size()==1 && f.terrain.containsKey(key),"The past leaked an expired or unrelated trail");
        h.assertTrue(f.changes.keySet().equals(Set.of(-18000,-1)),"Wrong capture interval");
        var empty=tag.copy();
        empty.remove("Chunks");
        empty.remove("Changes");
        empty.putInt("Before",0);
        var still=new Photo(empty,23);
        past.footstep(who,24000,key+3);
        past.collect(still,sl);
        h.assertTrue(still.terrain.isEmpty(),"An instant photo acquired a neighbouring footprint");
        h.succeed();
    }

    @GameTest(template="arena",timeoutTicks=80)
    public static void pressureDoesNotRewrite(GameTestHelper h) {
        var sl=h.getLevel();
        var p=new FakePlayer(sl,new GameProfile(UUID.randomUUID(),"nietzsche"));
        var item=new ItemStack(ModItems.NIETZSCHE_FINGER.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,item);
        item.use(sl,p,net.minecraft.world.InteractionHand.MAIN_HAND);
        h.assertTrue(Finger.attached(p) && item.isEmpty(),"Finger did not attach");
        var camera=new ItemStack(ModItems.MEMORY_CAMERA.get());
        p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND,camera);
        Finger.touch(p,-1);
        h.assertTrue(PhotoPort.tag(camera).getLong("QuietUntil")>sl.getGameTime(),"Camera was not suppressed");
        var box=new ItemStack(ModItems.CONTAINMENT_BOX.get());
        h.assertTrue(Finger.box(p,box,"") && !Finger.attached(p),"Finger was not contained");
        h.succeed();
    }
}
