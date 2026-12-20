package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptBranch;
import com.abovethememe.core.conceptknife.KnifeFocus;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Path;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** Opt-in, isolated desktop only. Drive actual right-click, hover, cut and refresh. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class ThreadJourney {
    private static final boolean self=Boolean.getBoolean("weave.self");
    private static final String voice=self ? "bio:silent_footsteps" : "bio:voice";
    private static boolean started, done;
    private static int ticks, phase, age, mx, my;
    private static volatile int target;
    private static volatile BlockPos origin;
    private static Minecraft mc;
    private static OpenTraitSeverScreenPacket initial;

    private static void place(ServerPlayer p) {
        var level=p.serverLevel();
        var pos=p.blockPosition();
        var ground=level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pos);
        origin=ground.above(1);
        for (var spot:BlockPos.betweenClosed(origin.offset(-4,-1,-2),origin.offset(4,4,7))) {
            if(spot.getY()<origin.getY()) level.setBlockAndUpdate(spot,Blocks.GRASS_BLOCK.defaultBlockState());
            else level.setBlockAndUpdate(spot,Blocks.AIR.defaultBlockState());
        }
        level.setDayTime(10200);
        level.setWeatherParameters(6000,0,false,false);
        if (self) {
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            p.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.AMETHYST_SHARD));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
            p.setItemSlot(net.minecraft.world.entity.EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));
            p.connection.teleport(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,6);
            target=p.getId();
            return;
        }
        var subject=EntityType.CREEPER.create(level);
        subject.setNoAi(true);
        subject.setPersistenceRequired();
        subject.moveTo(pos.getX()+.5,origin.getY(),pos.getZ()+4.5,169,0);
        subject.setYHeadRot(169);
        subject.yBodyRot=169;
        level.addFreshEntity(subject);
        target=subject.getId();
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        p.connection.teleport(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,10);
    }

    private static void drop(ServerPlayer p) {
        var level=p.serverLevel();
        var mob=level.getEntity(target);
        if (mob!=null) mob.discard();
        var item=new ItemEntity(level,origin.getX()+.5,origin.getY()+.1,origin.getZ()+3.5,new ItemStack(Items.DIAMOND_SWORD));
        item.setDeltaMovement(0,0,0);
        item.setNeverPickUp();
        level.addFreshEntity(item);
        target=item.getId();
        p.connection.teleport(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,25);
    }

    private static Object field(Object obj,String name) throws Exception {
        var f=obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(obj);
    }
    private static void capture(String name) throws Exception {
        try(var img=Screenshot.takeScreenshot(mc.getMainRenderTarget())) { img.writeToFile(Path.of("weave-"+name+".png")); }
        System.out.println("WEAVE "+name);
    }

    private static double startX,startY;
    private static long phaseStart;
    private static void next() {
        phase++; age=0;
        phaseStart=ThreadCanvas.clock();
        startX=mx;
        startY=my;
    }

    private static void check(boolean ok,String what) { if (!ok) throw new AssertionError(what); }

    private static ConceptThreads.Layout layout() throws Exception {
        return (ConceptThreads.Layout)field(field(mc.screen,"threads"),"layout");
    }

    private static void move(TraitSeverScreen screen,double x,double y,float frac) {
        double t=Math.max(0,Math.min(1,frac));
        t=t*t*(3-2*t);
        double a=startX+(x-startX)*t,b=startY+(y-startY)*t;
        mx=(int)Math.round(a);
        my=(int)Math.round(b);
        screen.mouseMoved(a,b);
    }

    private static void steer(TraitSeverScreen screen) throws Exception {
        var l=layout();
        if(l==null) return;
        float ms=(float)(ThreadCanvas.clock()-phaseStart);
        switch(phase) {
            case 3,4,5,12 -> {
                var kind=phase==3 ? (self ? ConceptBranch.FORM : ConceptBranch.SKILL)
                        : phase==5 ? ConceptBranch.SOUND : ConceptBranch.TRAIT;
                var n=l.node(kind);
                check(n!=null,"missing "+kind);
                move(screen,n.x(),n.y(),ms/470);
            }
            case 6 -> {
                var wire=l.wires[0];
                move(screen,wire.u()+13,wire.v(),ms/450);
            }
            case 7,8 -> {
                var wire=l.wires[0];
                if(phase==7) {
                    // Reach the upper side of the strand via the label, then swipe across without clicking.
                    double x=wire.atX(.82f), y=wire.atY(.82f);
                    if(ms<200) move(screen,startX,startY-24,ms/200);
                    else move(screen,x,y-16,(ms-100)/315);
                } else if(!swiped) {
                    move(screen,wire.atX(.83f),wire.atY(.83f)+9,ms/143);
                    if (ms>=143) swiped=true;
                }
            }
        }
    }

    @SubscribeEvent public static void render(ScreenEvent.Render.Pre e) {
        if(e.getScreen() instanceof TraitSeverScreen screen) {
            try {
                e.setCanceled(true);
                steer(screen);
                screen.render(e.getGuiGraphics(),mx,my,e.getPartialTick());
            } catch(Exception ex) { throw new AssertionError(ex); }
        }
    }

    private static java.nio.channels.FileChannel frames;
    private static java.io.PrintWriter times;
    private static final java.util.List<java.nio.ByteBuffer> pending=new java.util.ArrayList<>();
    private static boolean swiped;
    private static long previous;

    @SubscribeEvent public static void record(TickEvent.RenderTickEvent e) throws Exception {
        if (!Boolean.getBoolean("weave.movie") || e.phase!=TickEvent.Phase.END || done ||
                phase==0 || phase==1 && age<45 || phase>8) return;
        long now=ThreadCanvas.clock();
        if(now-previous<28 || pending.size()>=385) return;
        previous=now;
        var target=mc.getMainRenderTarget();
        if(frames==null) {
            frames=new java.io.FileOutputStream("knife.bgra").getChannel();
            times=new java.io.PrintWriter("knife.frames");
            times.println(target.width+" "+target.height);
        }
        var pixels=org.lwjgl.BufferUtils.createByteBuffer(target.width*target.height*4);
        int old=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
        target.bindRead();
        org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,0,
                org.lwjgl.opengl.GL12.GL_BGRA,org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE,pixels.clear());
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(old);
        pending.add(pixels);
        times.println(now);
    }

    private static void endRecording() throws Exception {
        if (frames!=null) {
            for (var pixels:pending) while(pixels.hasRemaining()) frames.write(pixels);
            pending.clear();
            frames.close();
            times.close();
            frames=null;
        }
    }


    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END || done) return;
        mc=Minecraft.getInstance();
        try {
            check(++ticks<3300 && age<420,"timeout in "+phase+" "+mc.screen);
            if(mc.getOverlay()!=null) return;
            if(!started) {
                if(mc.screen instanceof AccessibilityOnboardingScreen)mc.setScreen(new TitleScreen());
                if(!(mc.screen instanceof TitleScreen))return;
                check("1".equals(System.getenv("OOB_QA_BACKGROUND")),"private desktop");
                started=true;
                mc.options.pauseOnLostFocus=false;
                String name="Threads-"+System.currentTimeMillis();
                var settings=new LevelSettings(name,GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(name,settings,new WorldOptions(425,true,false),
                        r->r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).createWorldDimensions());
                return;
            }
            var server=mc.getSingleplayerServer();
            if(mc.player==null || mc.level==null || server==null) return;
            var id=mc.player.getUUID();
            ++age;
            switch(phase) {
                case 0 -> {
                    if(mc.screen!=null) return;
                    server.execute(()->place(server.getPlayerList().getPlayer(id)));
                    next();
                }
                case 1 -> {
                    if(self && age<44) { mc.getToasts().clear(); mc.gui.getChat().clearMessages(false); }
                    if(age<64 || target==0 || mc.screen!=null) return;
                    if(self) {
                        mx=mc.getWindow().getGuiScaledWidth()/2;
                        my=mc.getWindow().getGuiScaledHeight()/2;
                        net.minecraft.client.KeyMapping.click(com.abovethememe.client.ClientSetup.KEY_OPEN_DISSECT_PANEL.getKey());
                        next();
                        return;
                    }
                    var focus=KnifeFocus.pick(mc.player);
                    check(focus!=null && focus.id()==target,"aim "+focus);
                    capture("aim");
                    var entity=mc.level.getEntity(target);
                    mc.gameMode.interactAt(mc.player,entity,new EntityHitResult(entity),InteractionHand.MAIN_HAND);
                    mx=mc.getWindow().getGuiScaledWidth()/2;
                    my=mc.getWindow().getGuiScaledHeight()/2;
                    next();
                }
                case 2 -> {
                    if(age<26 || !(mc.screen instanceof TraitSeverScreen)) return;
                    initial=(OpenTraitSeverScreenPacket)field(mc.screen,"data");
                    check(initial.entityId()==target && initial.targetMode()==(self?MODE_SELF:MODE_ENTITY),"wrong target");
                    if(self) {
                        check(layout().node(ConceptBranch.SOUND)!=null,"no footstep branch");
                        check(Math.abs(mc.player.getYRot())<.1f && Math.abs(mc.player.getXRot()-6)<.1f,"preview moved camera");
                    }
                    check(layout().anchor.span()>19, "expected a projected body, not the fallback centre");
                    capture("roots");
                    next();
                }
                case 3,4,5 -> {
                    if(age<29) return;
                    capture(phase==3?(self?"form":"skills"):phase==4?"traits":"sounds");
                    next();
                }
                case 6 -> {
                    if(age<21) return;
                    capture("hover");
                    var hovered=(TraitEntry)field(field(mc.screen,"threads"),"hovered");
                    check(hovered!=null && voice.equals(hovered.keyId()),"voice not reached");
                    next();
                }
                case 7 -> {
                    if(age<11 || ThreadCanvas.clock()-phaseStart<525) return;
                    check(field(mc.screen,"data")==initial,"cut triggered while browsing");
                    next();
                }
                case 8 -> {
                    if(age==5) capture("cut");
                    if(age==10) capture("paper");
                    if(age<32 || !swiped) return;
                    endRecording();
                    check(field(mc.screen,"data")!=initial,"no server response");
                    var response=(OpenTraitSeverScreenPacket)field(mc.screen,"data");
                    check(response.entries().stream().anyMatch(e -> voice.equals(e.keyId()) && e.severed()),"no severed voice");
                    check(mc.player.getInventory().items.stream().anyMatch(s->s.is(ModItems.JSON_TRAIT_PAPER.get())),"no paper");
                    capture("after");
                    mc.screen.keyPressed(258,0,0);
                    check(!(boolean)field(mc.screen,"weaving"),"precision");
                    next();
                }
                case 9 -> {
                    if(age<5) return;
                    mc.screen.keyPressed(258,0,0);
                    check((boolean)field(mc.screen,"weaving"),"return");
                    mc.screen.keyPressed(70,0,0);
                    mc.screen.charTyped('f',0);
                    check(!((boolean)field(mc.screen,"weaving")) &&
                            ((net.minecraft.client.gui.components.EditBox)field(mc.screen,"searchBox")).getValue().isEmpty(),"F typed into search");
                    mc.screen.onClose();
                    if(self) {
                        System.out.println("WEAVE SELF PASS");
                        done=true;
                        mc.stop();
                        return;
                    }
                    server.execute(()->drop(server.getPlayerList().getPlayer(id)));
                    next();
                }
                case 10 -> {
                    if(age<25 || mc.screen!=null) return;
                    var focus=KnifeFocus.pick(mc.player);
                    check(focus!=null && focus.mode()==MODE_ITEM_ENTITY,"item aim "+focus);
                    capture("item-aim");
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)mc.hitResult);
                    next();
                }
                case 11 -> {
                    if(age<11 || !(mc.screen instanceof TraitSeverScreen)) return;
                    var packet=(OpenTraitSeverScreenPacket)field(mc.screen,"data");
                    check(packet.targetMode()==MODE_ITEM_ENTITY && packet.entityId()==target,"ground occluded item");
                    next();
                }
                case 12 -> {
                    if(age<24) return;
                    capture("item");
                    mc.screen.onClose();
                    server.execute(()->{
                        var p=server.getPlayerList().getPlayer(id);
                        var item=p.serverLevel().getEntity(target);
                        if (item!=null) item.discard();
                        p.serverLevel().setBlockAndUpdate(origin.offset(0,-1,3),Blocks.FURNACE.defaultBlockState());
                    });
                    next();
                }
                case 13 -> {
                    if(age<15 || mc.screen!=null) return;
                    check(mc.hitResult instanceof BlockHitResult,"block aim");
                    mc.gameMode.useItemOn(mc.player,InteractionHand.MAIN_HAND,(BlockHitResult)mc.hitResult);
                    next();
                }
                case 14 -> {
                    if(age<16 || !(mc.screen instanceof TraitSeverScreen)) return;
                    var packet=(OpenTraitSeverScreenPacket)field(mc.screen,"data");
                    check(packet.targetMode()==MODE_BLOCK && (boolean)field(mc.screen,"weaving"),"block view");
                    var lid=ThreadMesh.project(Vec3.atCenterOf(packet.targetPos()).add(0,.5,0),layout().w,layout().h);
                    check(lid!=null && Math.abs(layout().anchor.y()-lid.y)<1, "anchor must stay on the exposed furnace lid");
                    check(layout().anchor.span()<layout().anchor.radius(), "shallow view should compress the roots");
                    capture("block");
                    System.out.println("WEAVE PASS");
                    done=true;
                    mc.stop();
                }
            }
        } catch(Throwable e) {
            try { endRecording(); } catch (Exception ignored) {}
            System.out.println("WEAVE FAIL phase="+phase);
            e.printStackTrace();
            done=true;
            mc.stop();
        }
    }
}
