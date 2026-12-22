package com.abovethememe.photo;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.*;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

public final class PhotoSky {
    private static final ResourceLocation RAIN=ResourceLocation.tryParse("minecraft:textures/environment/rain.png");
    private static final ResourceLocation SNOW=ResourceLocation.tryParse("minecraft:textures/environment/snow.png");
    private static final Minecraft mc=Minecraft.getInstance();
    private static PhotoWeather.Sky studio;
    private static int[] cells=new int[0];
    private static WeatherGrid grid;

    // All four edges and both buffers share the same pitch, including when
    // the player changes precipitation distance while a print is paused.
    static final class WeatherGrid {
        final int radius,side;
        final int[] surfaces,lights;
        private int lastX,lastY,lastZ;
        private long lastTick=Long.MIN_VALUE;
        private int[] climate;

        WeatherGrid(int radius) {
            this.radius=radius;
            side=2*radius+1;
            surfaces=new int[side*side];
            lights=new int[surfaces.length];
        }

        int x(int tile,int center) { return center-radius+tile%side; }
        int z(int tile,int center) { return center-radius+tile/side; }

        boolean refresh(long tick,int x,int y,int z,int[] cells) {
            if (lastTick==tick && lastX==x && lastY==y && lastZ==z &&
                    java.util.Arrays.equals(climate,cells)) return false;
            lastTick=tick;lastX=x;lastY=y;lastZ=z;
            climate=cells;
            return true;
        }
    }

    public static boolean active(Level level) {
        return studio!=null && level!=null && level==mc.level && level.dimension()==Photos.STUDIO;
    }
    public static boolean active() { return active(mc.level); }
    public static long day() { return studio.day(); }
    public static float rain() { return studio.rain(); }
    public static float thunder() { return studio.thunder(); }
    public static double clouds() { return studio.phase()%2457600; }
    static void clear() {
        studio=null;
        grid=null;
        cells=new int[0];
        PhotoRain.clear();
    }
    private static PhotoWeather.Sky sample(CompoundTag packet,double frame) {
        if (packet.getBoolean("Lost") || packet.getBoolean("Gap")) return null;
        var keys=packet.getLongArray(PhotoWeather.KEY);
        var sky=PhotoWeather.sample(keys,frame);
        if (sky!=null || !packet.getBoolean("Inside")) return sky;
        // At world creation recording can start a tick before the first weather
        // measurement. Never expose the current overworld time through that gap.
        if (keys.length>=5 && frame<keys[0] && frame>=keys[0]-1)
            return PhotoWeather.sample(keys,keys[0]);
        return packet.contains("StillDay")?new PhotoWeather.Sky(packet.getLong("StillDay"),0,0,0):null;
    }
    static void update(CompoundTag packet,double time,boolean sound) {
        boolean inside=packet.getBoolean("Inside");
        var sky=sample(packet,time);
        studio=inside?sky:null;
        if (studio!=null) cells=packet.getIntArray(PhotoWeather.GRID);
        if (sound) PhotoRain.update(packet,sky);
    }
    static int type(int[] climate,int x,int z) {
        if (climate.length!=11) return 0;
        int dx=(x>>4)-climate[0]+1,dz=(z>>4)-climate[1]+1;
        if (dx<0 || dx>2 || dz<0 || dz>2) return 0;
        return PhotoWeather.type(climate[2+dz*3+dx],x,z);
    }

    // Evaluate vertical sheets at a fixed world position. Stopping or reversing the dial
    // freezes or reverses the UVs, even if the visitor keeps walking under the rain.
    static void world(PoseStack pose,Vec3 eye,MultiBufferSource out) {
        if (!active() || rain()<=0 || cells.length!=11) return;
        int centerX=Mth.floor(eye.x),centerZ=Mth.floor(eye.z);
        int radius=Minecraft.useFancyGraphics()?9:5;
        if (radius<=0) return;
        if (grid==null || grid.radius!=radius) grid=new WeatherGrid(radius);
        int head=Mth.floor(eye.y);
        boolean refresh=grid.refresh(mc.level.getGameTime(),centerX,head,centerZ,cells);
        var pos=refresh?new BlockPos.MutableBlockPos():null;
        for (int tile=0;tile<grid.surfaces.length;tile++) {
            int x=grid.x(tile,centerX),z=grid.z(tile,centerZ);
            int type=type(cells,x,z);
            if (type==0) continue;
            // The eye can cross the circular draw boundary inside the same block.
            // Cache the whole square before culling by sub-block distance.
            if (refresh) {
                grid.surfaces[tile]=mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING,x,z);
                grid.lights[tile]=LevelRenderer.getLightColor(mc.level,pos.set(x,Math.max(head,grid.surfaces[tile]),z));
            }
            double dx=x+.5-eye.x,dz=z+.5-eye.z;
            double d2=dx*dx+dz*dz;
            if (d2<.12 || d2>=radius*radius) continue;
            double floor=grid.surfaces[tile];
            double low=Math.max(floor,eye.y-radius),high=eye.y+radius;
            if (low>=high) continue;
            boolean snow=type==2;
            double length=Math.sqrt(d2);
            float halfX=(float)(-.54*dz/length),halfZ=(float)(.54*dx/length);
            int seed=x*3129871^z*116129781;
            double phase=studio.phase();
            double fall=phase*(snow?.008+.00004*(seed&63):.042+.0002*(seed&63));
            double lean=snow?.16*Math.sin(phase*.026+(seed&255)):.02;
            float shift=(float)((seed&1023)/1024.0-fall%1);
            float u=snow?(float)(.18*Math.cos(phase*.03+seed)):0;
            float bottom=shift-(float)(low*.25),top=shift-(float)(high*.25);
            float alpha=(float)(rain()*(snow?.86:.67)*(1-.86*d2/(radius*radius)));
            int argb=((int)(alpha*255)<<24)|(snow?0xf1f6ff:0xc4d7ef);
            int light=grid.lights[tile];
            var v=out.getBuffer(RenderType.entityTranslucent(snow?SNOW:RAIN));
            float y0=(float)(low-eye.y),y1=(float)(high-eye.y);
            float x0=(float)(dx-lean),x1=(float)(dx+lean),cz=(float)dz;
            PhotoClient.weather(v,pose,x0-halfX,y0,cz-halfZ,u,bottom,argb,light);
            PhotoClient.weather(v,pose,x0+halfX,y0,cz+halfZ,u+1,bottom,argb,light);
            PhotoClient.weather(v,pose,x1+halfX,y1,cz+halfZ,u+1,top,argb,light);
            PhotoClient.weather(v,pose,x1-halfX,y1,cz-halfZ,u,top,argb,light);
        }
    }
    private static float sun(long day) {
        return Mth.clamp(.52f+1.6f*(float)Math.sin(Math.floorMod(day,24000)*Math.PI/12000),0,1);
    }
    static float horizonLight() {
        return active()?.5f+.5f*sun(day())-.12f*rain()-.04f*thunder():1;
    }
    // The print already contains the light of the shutter. Apply only the difference.
    private static float dim(CompoundTag packet,PhotoWeather.Sky sky) {
        if (sky==null) return 0;
        float original=(packet.getInt("PrintRain")&1023)/1000f;
        float storm=((packet.getInt("PrintRain")>>10)&1023)/1000f;
        return Mth.clamp(.41f*(sun(packet.getLong("PrintDay"))-sun(sky.day()))
                +.12f*(sky.rain()-original)+.06f*(sky.thunder()-storm),-.34f,.59f);
    }
    static void preview(CompoundTag packet,double time,GuiGraphics g,int x,int y) {
        var sky=sample(packet,time);
        if (sky==null) return;
        float dim=dim(packet,sky);
        int kind=packet.getInt(PhotoWeather.GRID);
        if (dim==0 && (kind==0 || sky.rain()==0)) return;
        g.pose().pushPose();
        try {
            g.pose().translate(x,y,350);
            if (dim!=0) g.fill(-117,-66,117,66,((int)(255*Math.abs(dim))<<24)|(dim>0?0x07142f:0xffe7b9));
            if (kind==0 || sky.rain()==0) return;
            boolean snow=kind==2;
            RenderSystem.enableBlend();
            g.setColor(.82f,.91f,1,.5f*sky.rain());
            double movement=sky.phase()*(snow?.011:.054);
            g.pose().translate(0,(movement%1)*64,0);
            g.pose().scale(64,64,1);
            g.blit(snow?SNOW:RAIN,-2,-3,4,5,0,0,4,5,1,1);
            g.setColor(1,1,1,1);
            RenderSystem.disableBlend();
        } finally { g.pose().popPose(); }
    }
    static int tint(CompoundTag packet,double time) {
        float d=Math.max(0,dim(packet,sample(packet,time)));
        return 0xff000000|((int)(255-245*d)<<16)|((int)(255-229*d)<<8)|(int)(255-190*d);
    }
    static void wall(CompoundTag packet,double time,PoseStack pose,MultiBufferSource out,int light) {
        int kind=packet.getInt(PhotoWeather.GRID);
        if (kind==0) return;
        var sky=sample(packet,time);
        if (sky==null || sky.rain()<=0) return;
        boolean snow=kind==2;
        float offset=(float)(-sky.phase()*(snow?.011:.054)%1);
        int argb=(int)(sky.rain()*140)<<24|0xd7eaff;
        var v=out.getBuffer(RenderType.entityTranslucent(snow?SNOW:RAIN));
        PhotoClient.weather(v,pose,.45f,-.253125f,-.06f,0,offset+2,argb,light);
        PhotoClient.weather(v,pose,-.45f,-.253125f,-.06f,4,offset+2,argb,light);
        PhotoClient.weather(v,pose,-.45f,.253125f,-.06f,4,offset,argb,light);
        PhotoClient.weather(v,pose,.45f,.253125f,-.06f,0,offset,argb,light);
    }
}
