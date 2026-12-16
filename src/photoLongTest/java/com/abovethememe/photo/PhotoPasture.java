package com.abovethememe.photo;

import com.abovethememe.entity.ImpostorEntity;
import com.abovethememe.registry.ModEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import java.lang.reflect.Field;
import java.nio.file.Path;

/** Optional moving scene in the isolated duration test. The camera alone writes the photo. */
final class PhotoPasture {
    static final boolean enabled="1".equals(System.getenv("OOB_PHOTO_MOVING"));
    static final PhotoLens tripod=new PhotoLens(new Vec3(8.5,-58.38,2.5),0,8,.7,16./9);
    static volatile boolean posed;
    static volatile byte[] backdrop;
    private static ImpostorEntity pig;
    private static LivingEntity sheep;
    private static net.minecraft.world.entity.animal.Pig walker;
    private static Field deadline;

    static void build(ServerLevel sl,ServerPlayer p) {
        sl.setDayTime(1600);
        p.connection.teleport(8.5,-60,2.5,0,8);
        for (int x=2;x<=14;x++) for (int z=9;z<=14;z++)
            if (x==2 || x==14 || z==9 || z==14)
                sl.setBlockAndUpdate(new BlockPos(x,-60,z),Blocks.OAK_FENCE.defaultBlockState());
        for (int x:new int[]{2,14}) {
            for (int h=0;h<5;h++) sl.setBlockAndUpdate(new BlockPos(x,-60+h,13),Blocks.CHERRY_LOG.defaultBlockState());
            for (int dx=-2;dx<=2;dx++) for (int dz=-2;dz<=2;dz++) for (int y=3;y<=5;y++)
                if (dx*dx+dz*dz+(y-3)*(y-3)<=7 && (dx!=0 || dz!=0 || y==5))
                    sl.setBlockAndUpdate(new BlockPos(x+dx,y-60,13+dz),Blocks.CHERRY_LEAVES.defaultBlockState());
        }
        for (int x=4;x<=12;x++) sl.setBlockAndUpdate(new BlockPos(x,-60,14),Blocks.HAY_BLOCK.defaultBlockState());
        posed=true;
    }

    static void start(ServerLevel sl,ServerPlayer p) {
        sheep=EntityType.SHEEP.create(sl);
        sheep.moveTo(8.5,-60,11.5,180,0);
        sl.addFreshEntity(sheep);
        walker=EntityType.PIG.create(sl);
        walker.setNoAi(true);
        walker.moveTo(11,-60,6,0,0);
        sl.addFreshEntity(walker);
        pig=ModEntities.IMPOSTOR.get().create(sl);
        pig.setNoAi(true);
        pig.setPersistenceRequired();
        pig.setDisguiseKind("minecraft:pig");
        pig.moveTo(7,-60,1,0,0);
        sl.addFreshEntity(pig);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,new ItemStack(Items.WHEAT));
        if ("1".equals(System.getenv("OOB_PHOTO_SPRINT"))) {
            if ("1.20.1".equals(PhotoPort.VERSION)) {
                // Forge 1.20.1 has no /tick sprint. Only omit the wait between full server ticks.
                try {
                    deadline=MinecraftServer.class.getDeclaredField("nextTickTime");
                    deadline.setAccessible(true);
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
            } else {
                var server=sl.getServer();
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"tick sprint 36110t");
            }
        }
    }

    private static void walk(LivingEntity e,double x,double z,double dx,double dz,int t) {
        float yaw=(float)Math.toDegrees(Math.atan2(-dx,dz));
        e.moveTo(x,-60,z,yaw,(float)(10*Math.sin(t*.076)));
        e.yBodyRot=yaw;
        e.setYHeadRot(yaw+(float)(22*Math.sin(t*.043)));
        e.setOnGround(true);
    }

    static void move(ServerLevel sl,ServerPlayer p,int t) {
        if (deadline!=null) try {
            deadline.setLong(sl.getServer(),net.minecraft.Util.getMillis()-50);
        } catch (IllegalAccessException ex) { throw new AssertionError(ex); }
        double u=t*.033, v=t*.027;
        double reach=t>0 && Math.sin(u)<0?9.5:4;
        walk(p,8.5+reach*Math.sin(u),7+.95*Math.cos(u),reach*Math.cos(u),-.95*Math.sin(u),t);
        // After the shutter, the ordinary pig and the photographer open different columns.
        double path=t>0?t*.017:0;
        walk(walker,11+5*(1-Math.cos(path)),6,Math.sin(path),0,t);
        walk(pig,8+3.5*Math.sin(v),3.35-2.1*Math.cos(v),3.5*Math.cos(v),2.1*Math.sin(v),t);
        if (t%63==0) p.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
        if (t==0) sheep.moveTo(8.5,-60,11.5,180,0);
    }

    static void inspect(Photo f,Path path) throws java.io.IOException {
        long people=0,pigs=0;
        for (var rows:f.frames.values()) for (var row:rows) {
            if ("minecraft:pig".equals(row.getString("Mob"))) pigs++;
            else if (row.hasUUID("Skin") && !row.contains("Mob")) people++;
        }
        var animals=f.list("Creatures");
        System.out.println("DURATION-FILE "+path+" bytes="+java.nio.file.Files.size(path)+" samples="+f.frames.size()
                +" player="+people+" pig="+pigs+" residents="+animals.size()+" chunks="+f.terrain.size());
        int grazers=f.data.getList("AnimalTracks",10).stream().mapToInt(raw->
                ((net.minecraft.nbt.CompoundTag)raw).getIntArray("Points").length/5).sum();
        System.out.println("DURATION-ANIMALS points="+grazers);
        if (walker==null) return; // A replay has no live test herd.
        for (var animal:new LivingEntity[]{walker,sheep}) {
            var track=f.data.getList("AnimalTracks",10).stream().map(raw->(net.minecraft.nbt.CompoundTag)raw)
                    .filter(row->animal.getUUID().equals(row.getUUID("Key"))).findFirst().orElseThrow();
            int[] points=track.getIntArray("Points");
            if (animal.isRemoved() || points.length<9000*5 || points[0]>-17996 || points[points.length-5]!=18000)
                throw new AssertionError("incomplete track "+track.getString("Mob"));
        }
        if (!f.terrain.containsKey(net.minecraft.world.level.ChunkPos.asLong(-1,0)) ||
                !f.terrain.containsKey(net.minecraft.world.level.ChunkPos.asLong(1,0)))
            throw new AssertionError("missing new columns");
        if (grazers<18000 || people<17999 || pigs<17999 || animals.stream().anyMatch(r->
                ((net.minecraft.nbt.CompoundTag)r).getBoolean("Captured")))
            throw new AssertionError("pasture take incomplete");
    }
}
