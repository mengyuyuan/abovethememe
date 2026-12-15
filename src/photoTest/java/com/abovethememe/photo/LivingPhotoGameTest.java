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
        Scene.load(f,m.studio(),f.key(spot));
        var chest=(ChestBlockEntity)m.studio().getBlockEntity(f.toWorld(spot));
        h.assertTrue(chest!=null && chest.getItem(0).getCount()==3,"Chest data did not survive the move");
        chest.removeItem(0,3);
        m.edit(f.toWorld(spot));
        f.data.putInt("Before",20);
        var row=new CompoundTag();
        row.putUUID("Key",UUID.randomUUID());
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
        h.assertTrue(f.time==0 && !f.playing && f.edited.isEmpty(),"Bad reset cursor");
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
            other.close();
        } catch (Exception e) { throw new RuntimeException(e); }
        m.release(actor,f,actor.position(),true);
        h.assertTrue(f.list("Live").stream().noneMatch(t -> ((CompoundTag)t).getBoolean("Captured")),"Release duplicated captives");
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
