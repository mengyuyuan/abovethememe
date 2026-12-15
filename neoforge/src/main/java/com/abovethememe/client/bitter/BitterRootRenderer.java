package com.abovethememe.client.bitter;

import com.abovethememe.port.Meshes;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.capability.bitter.BitterMelancholyCapabilityProvider;
import com.abovethememe.network.BitterRootPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import java.util.ArrayList;
import java.util.Random;

@net.neoforged.fml.common.EventBusSubscriber(modid=AboveTheMemeMod.MOD_ID, value=Dist.CLIENT)
public final class BitterRootRenderer {
    private BitterRootRenderer() {}

    private static final RenderType FIBRE = RenderType.entityTranslucent(
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/misc/white.png"));
    private static final RenderType PEEL = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath(AboveTheMemeMod.MOD_ID, "textures/misc/white.png"));
    private static final RenderType DRY = RenderType.entityCutoutNoCull(
            ResourceLocation.fromNamespaceAndPath("minecraft", "textures/block/farmland.png"));
    private static BitterRootPacket signal;
    private static final ArrayList<LivingEntity> shadows = new ArrayList<>();
    private static long expires;

    static int stage(Player player) {
        if (player == null || !player.isAlive() || player.isSpectator()) return 0;
        if (com.abovethememe.photo.Finger.visualQuiet(player,4)) return 0;
        return BitterMelancholyCapabilityProvider.get(player).map(c -> c.getStage()).orElse(0);
    }

    public static void accept(BitterRootPacket pulse) {
        var level = Minecraft.getInstance().level;
        if (level != null && pulse.menuId() >= 0) {
            MelancholyVision.openChest(level.getGameTime(),pulse.menuId());
            return;
        }
        if (level != null) {
            signal = pulse;
            expires = level.getGameTime() + 51;
        }
    }

    @SubscribeEvent public static void logout(ClientPlayerNetworkEvent.LoggingOut event) { signal = null; shadows.clear(); }
    @SubscribeEvent public static void unload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) { signal = null; shadows.clear(); }
    }

    @SubscribeEvent
    public static void listen(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
        var mc = Minecraft.getInstance();
        if (mc.isPaused()) return;
        var world = mc.level;
        if (world!=null && mc.player!=null && world.getGameTime()%10==0) {
            shadows.clear();
            for (var e:world.getEntitiesOfClass(LivingEntity.class,mc.player.getBoundingBox().inflate(20))) {
                var cap=BitterMelancholyCapabilityProvider.get(e).orElse(null);
                if (cap!=null && cap.getShadow()>0) shadows.add(e);
            }
        }
        if (signal == null) return;
        BlockPos plant = signal.crop();
        if (world == null || mc.player == null || mc.player.isSpectator() || world.getGameTime() >= expires
                || plant.distToCenterSqr(mc.player.position()) > 32*32 || !world.hasChunkAt(plant)
                || !world.getBlockState(plant).is(Blocks.POTATOES)) {
            signal = null;
            return;
        }
        boolean hears = stage(mc.player) > 0;
        if (!hears && !world.isNight()) return;
        // Ground conduction: keep the azimuth but pull the sound within audible range.
        Vec3 origin = mc.player.getEyePosition();
        Vec3 toRoot = Vec3.atBottomCenterOf(plant).add(0,-.6,0).subtract(origin);
        double distance = toRoot.length();
        int beat = hears ? (distance < 6 ? 40 : distance < 14 ? 80 : 120) : 200;
        long t = world.getGameTime() % beat;
        if (t != 0 && t != 8) return;
        Vec3 at = hears ? origin.add(toRoot.scale(.39)) : origin.add(toRoot);
        world.playLocalSound(at.x,at.y,at.z,t==0 ? SoundEvents.GHAST_AMBIENT : SoundEvents.CAT_AMBIENT,
                SoundSource.AMBIENT, hears ? .43f : .17f, t==0 ? .54f : .69f, false);
    }

    @SubscribeEvent
    public static void bowed(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        var mc=Minecraft.getInstance();
        if (mc.level==null || mc.player==null) return;
        var eye=event.getCamera().getPosition();
        var pose=event.getPoseStack().last();
        var buf=mc.renderBuffers().bufferSource();
        VertexConsumer out=null;
        for (var e:shadows) {
            if (e.isRemoved() || e.level()!=mc.level || e.position().distanceToSqr(eye)>18*18
                    || !e.onGround() || e.isInvisibleTo(mc.player)) continue;
            var cap=BitterMelancholyCapabilityProvider.get(e).orElse(null);
            if (cap==null || cap.getShadow()<=0) continue;
            var floor=e.getOnPos();
            if (!mc.level.getBlockState(floor).isCollisionShapeFullBlock(mc.level,floor)) continue;
            var toe=e.getPosition(event.getPartialTick().getGameTimeDeltaPartialTick(false));
            double angle=mc.level.getSunAngle(event.getPartialTick().getGameTimeDeltaPartialTick(false));
            Vec3 front=new Vec3(Math.sin(angle),0,.32).normalize();
            Vec3 side=new Vec3(-front.z,0,front.x);
            Vec3 p=toe.add(0,.007,0).subtract(eye);
            var far=BlockPos.containing(toe.add(front.scale(.92))).below();
            if (!mc.level.getBlockState(far).isCollisionShapeFullBlock(mc.level,far)) continue;
            if (out==null) out=buf.getBuffer(FIBRE);
            int light=LevelRenderer.getLightColor(mc.level,e.blockPosition());
            // Bent at the waist, with a small bowed head and two hanging arms.
            Vec3 hips=p.add(front.scale(.43));
            Vec3 neck=hips.add(front.scale(.32)).add(side.scale(.14));
            Vec3 head=neck.add(front.scale(.09)).add(side.scale(.14));
            strip(out,pose,hips,neck,side.scale(.114),side.scale(.17),light,0x990b0b12);
            strip(out,pose,head.subtract(front.scale(.10)),head.add(front.scale(.10)),
                    side.scale(.119),side.scale(.097),light,0xb20d0912);
            for (int sign:new int[]{1,-1}) {
                strip(out,pose,p.add(side.scale(sign*.091)),hips.add(side.scale(sign*.062)),
                        side.scale(.055),side.scale(.063),light,0x900b0a10);
                strip(out,pose,neck.add(side.scale(sign*.17)),hips.add(side.scale(sign*.23)),
                        side.scale(.052),side.scale(.033),light,0x910a0910);
            }
        }
        if (out!=null) buf.endBatch(FIBRE);
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || signal == null) return;
        var mc = Minecraft.getInstance();
        var world = mc.level;
        if (world == null || mc.player == null) return;
        boolean afflicted = stage(mc.player) > 0;
        // If nobody healthy is present, even the victim can find the dry bed by irrigation.
        if (afflicted && !(signal.alone() && signal.watered())) return;
        BlockPos root = signal.crop();
        if (!world.hasChunkAt(root) || !world.getBlockState(root).is(Blocks.POTATOES)) return;
        var eye = event.getCamera().getPosition();
        var center = Vec3.atBottomCenterOf(root).add(0,-.059,0).subtract(eye);
        if (center.lengthSqr() > 24*24) return;
        var pose = event.getPoseStack().last();
        var buf = mc.renderBuffers().bufferSource();
        int light = LevelRenderer.getLightColor(world, root);
        if (signal.watered() && world.getBlockState(root.below()).is(Blocks.FARMLAND)) {
            var dirt = buf.getBuffer(DRY);
            for (int i=0; i<4; i++) {
                int u = i<2 ? 0 : 1, v = (i==1 || i==2) ? 1 : 0;
                vertex(dirt,pose,center.add(u-.5,0,v-.5),light,0xffefe1cb,u,v);
            }
            buf.endBatch(DRY);
        }
        if (afflicted || center.lengthSqr() > 15*15) return;
        var ink = buf.getBuffer(FIBRE);
        double age = (world.getGameTime()%120) + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        double pulse = .5+.5*Math.cos(age*Math.PI/60);
        var random = new Random(root.asLong());
        for (int i=0; i<9; i++) {
            double a = (i+random.nextDouble())*Math.PI*2/9;
            double range = .25 + random.nextDouble()*.23;
            double w = (.007+random.nextDouble()*.008)*(signal.watered() ? 1.1 : .8);
            Vec3 base = center.add(.04*Math.cos(2*a),.0015,.031*Math.sin(3*a)), start = base;
            for (int j=1;j<=8;j++) {
                double f = j/8.0;
                double angle = a + .17*Math.sin(j*.75+i) + .035*pulse;
                Vec3 end = base.add(Math.cos(angle)*range*f, .0006*Math.sin(f*Math.PI), Math.sin(angle)*range*f);
                fibre(ink,pose,start,end,w*(1.13-f),light);
                if (j==3 || j==5) {
                    double branch = angle+(random.nextBoolean() ? -.76 : .76);
                    fibre(ink,pose,end,end.add(.105*Math.cos(branch),-.0006,.105*Math.sin(branch)),.003,light);
                }
                start = end;
            }
        }
        buf.endBatch(FIBRE);
        if (center.lengthSqr()>8*8) return;
        var peel = buf.getBuffer(PEEL);
        int seed = (int)(root.asLong() ^ (root.asLong() >>> 24));
        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
            int index = side.get2DDataValue();
            BlockPos beside = root.relative(side);
            if (!world.hasChunkAt(beside) || !world.getBlockState(beside).is(Blocks.POTATOES)) continue;
            double x = -side.getStepX(), z = -side.getStepZ();
            int choice = (seed + index)&3;
            double swing = .08*Math.cos(choice*1.79);
            Vec3 bulb = center.add(-.78*x-z*swing,-.013-.008*choice,-.78*z+x*swing);
            for (Skin point : Tubers.shapes[choice]) {
                Meshes.vertex(peel, pose.pose(), (float)(bulb.x+point.front*x-point.side*z), (float)(bulb.y+point.h),
                                (float)(bulb.z+point.front*z+point.side*x))
                        .setColor(point.argb).setUv(.5f,.5f).setOverlay(OverlayTexture.NO_OVERLAY)
                        .setLight(light).setNormal(pose,0,1,0);
            }
        }
        buf.endBatch(PEEL);
    }

    private record Skin(double side,double h,double front,int argb) {}

    // Only build the near-field mesh the first time an actual tuber comes into view.
    // A pair of shallow sloping scars and a low crease catch light in the irregular skin.
    private static final class Tubers {
        private static final int N=26, R=10;
        static final Skin[][] shapes={bake(1),bake(2),bake(3),bake(4)};

        private static double gaussian(double d) {return Math.exp(-d*d);}

        private static Skin[] bake(int variant) {
            var random=new Random(variant*6479L);
            var grid=new Skin[R+1][N];
            double width=.134+.014*variant;
            for (int j=0;j<=R;j++) for (int i=0;i<N;i++) {
                double a=2*Math.PI*(i/(double)N-.5), b=(j/(double)R*(Math.PI*.5+.15))-.15;
                double u=Math.sin(a)*Math.cos(b), h=Math.sin(b), v=Math.cos(a)*Math.cos(b);
                double lobes=1+.105*Math.sin(variant+3*u+1.9*v)+.062*Math.cos(variant*2+5*v-2*h);
                double dimple=random.nextDouble()<.056 ? .18+random.nextDouble()*.14 : 0;
                double tilt=(variant-2.3)*.045*u;
                double eye=gaussian((Math.abs(u)-.41)/.235)*gaussian((h-.79+.32*Math.abs(u)+tilt)/.088);
                double lip=gaussian(u/.36)*gaussian((h-.44+.51*u*u+tilt)/.068);
                double wrinkles=Math.sin(27*h+9*u+variant)*.033+Math.cos(22*v+11*u)*.019;
                double scar=v>0 ? eye*.91+lip*.89 : 0;
                double size=j==R ? lobes : lobes+wrinkles*.36-dimple*.28-scar*.092;
                double shade=Math.max(.20,(.53+.58*h+.13*u+.08*v+wrinkles-.32*scar-dimple
                        +random.nextDouble()*.124)*(.95-.036*variant));
                int argb=0xff000000 | ((int)(173*shade)<<16) | ((int)(132*shade)<<8) | (int)(90*shade);
                grid[j][i]=new Skin(u*width*size+.014*h, h*(.146+.018*Math.sin(variant))*size
                        +u*.021*Math.sin(variant*2),v*.127*size,argb);
            }
            var mesh=new Skin[N*R*4];
            int k=0;
            for(int j=0;j<R;j++) for(int i=0;i<N;i++) {
                int next=(i+1)%N;
                mesh[k++]=grid[j][i];
                mesh[k++]=grid[j][next];
                mesh[k++]=grid[j+1][next];
                mesh[k++]=grid[j+1][i];
            }
            return mesh;
        }
    }

    private static void fibre(VertexConsumer out, PoseStack.Pose pose, Vec3 from, Vec3 to, double width, int light) {
        Vec3 d = to.subtract(from).normalize();
        Vec3 side = new Vec3(-d.z,0,d.x).scale(width);
        int color=width>.008 ? 0xc6b7976e : width>.004 ? 0xadbca27e : 0x9ac9b48e;
        strip(out,pose,from,to,side,side.scale(.68),light,color);
    }

    private static void strip(VertexConsumer out, PoseStack.Pose pose, Vec3 a, Vec3 b, Vec3 wa, Vec3 wb,
                              int light, int color) {
        vertex(out,pose,a.subtract(wa),light,color,0,0);
        vertex(out,pose,a.add(wa),light,color,1,0);
        vertex(out,pose,b.add(wb),light,color,1,1);
        vertex(out,pose,b.subtract(wb),light,color,0,1);
    }

    private static void vertex(VertexConsumer out, PoseStack.Pose pose, Vec3 p, int light, int color, float u, float v) {
        Meshes.vertex(out, pose.pose(),(float)p.x,(float)p.y,(float)p.z).setColor(color)
                .setUv(u,v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light)
                .setNormal(pose,0,1,0);
    }
}
