package com.abovethememe.client.gui;

import com.abovethememe.core.conceptknife.ConceptBranch;
import com.abovethememe.core.conceptknife.KnifeFocus;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import com.abovethememe.core.conceptknife.ConceptRules;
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
    private static final boolean creative=Boolean.getBoolean("weave.inventory");
    private static final boolean graft=Boolean.getBoolean("weave.graft");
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
        if (FieldJourney.active) { FieldJourney.place(p,origin); return; }
        if (AuthorJourney.active) { AuthorJourney.place(p,origin); return; }
        if (creative) {
            p.setGameMode(GameType.CREATIVE);
            p.getInventory().setItem(18,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            p.getInventory().setItem(12,new ItemStack(Items.BOW));
            p.getInventory().setItem(13,ConceptRules.paper("arrow_rule:create","生成普通箭","试样"));
            p.getInventory().setItem(14,new ItemStack(Items.DIAMOND,3));
            p.getInventory().setItem(15,JsonTraitPaperItem.createItemFoodPaper(4,.3f,null,"苹果"));
            target=p.getId();
            return;
        }
        if (graft) {
            level.getGameRules().getRule(GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false,p.getServer());
            p.setGameMode(GameType.SURVIVAL);
            p.setItemInHand(InteractionHand.MAIN_HAND,JsonTraitPaperItem.createScaleConceptPaper(.56f,"牛"));
            p.getInventory().setItem(12,new ItemStack(Items.DIAMOND_SWORD));
            p.getInventory().setItem(13,JsonTraitPaperItem.createItemUnbreakablePaper("试样"));
            var cow=EntityType.COW.create(level);
            cow.setNoAi(true);
            cow.setPersistenceRequired();
            cow.moveTo(origin.getX()+.5,origin.getY(),origin.getZ()+3.25,171,0);
            cow.setYHeadRot(171); cow.yBodyRot=171;
            level.addFreshEntity(cow);
            target=cow.getId();
            p.connection.teleport(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,13);
            return;
        }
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

    static Object field(Object obj,String name) throws Exception {
        var f=obj.getClass().getDeclaredField(name);
        f.setAccessible(true);
        return f.get(obj);
    }
    static void capture(String name) throws Exception {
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

    static void check(boolean ok,String what) { if (!ok) throw new AssertionError(what); }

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
        if (graft) {
            if (phase==8) {
                var node=l.node(ConceptBranch.GRAFT);
                move(screen,node.x(),node.y(),ms/410);
            } else if ((phase==9 || phase==10) && !swiped && l.wires[0]!=null) {
                var line=l.wires[0];
                if (phase==9) move(screen,line.atX(.82f),line.atY(.82f)-14,ms/260);
                else {
                    move(screen,line.atX(.82f),line.atY(.82f)+12,ms/128);
                    if (ms>=128) swiped=true;
                }
            }
            return;
        }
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
        if (AuthorJourney.active) AuthorJourney.aim(e);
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
    // Only the longer brush tour streams to disk. Bound native buffers and never wait on IO in render().
    private static final java.util.ArrayDeque<java.nio.ByteBuffer> freeFrames=new java.util.ArrayDeque<>();
    private static final java.util.ArrayDeque<java.util.concurrent.CompletableFuture<java.nio.ByteBuffer>> writes=new java.util.ArrayDeque<>();
    private static final java.util.concurrent.ExecutorService writer=java.util.concurrent.Executors.newSingleThreadExecutor(r->{
        var thread=new Thread(r,"brush-qa-recording"); thread.setDaemon(true); return thread;
    });

    @SubscribeEvent public static void record(TickEvent.RenderTickEvent e) throws Exception {
        if (!Boolean.getBoolean("weave.movie") || e.phase!=TickEvent.Phase.END || done ||
                phase==0 || phase==1 && age<45 || phase>(graft?11:8)) return;
        long now=ThreadCanvas.clock();
        if(AuthorJourney.active && !AuthorJourney.filming()) return;
        if(now-previous<(AuthorJourney.active?31:28) || pending.size()>=(graft?435:385)) return;
        while (!writes.isEmpty() && writes.element().isDone()) freeFrames.add(writes.remove().join());
        if (writes.size()>=12) return;
        previous=now;
        var target=mc.getMainRenderTarget();
        if(frames==null) {
            frames=new java.io.FileOutputStream("knife.bgra").getChannel();
            times=new java.io.PrintWriter("knife.frames");
            times.println(target.width+" "+target.height);
        }
        int bytes=target.width*target.height*4;
        var pixels=freeFrames.isEmpty()?org.lwjgl.BufferUtils.createByteBuffer(bytes):freeFrames.remove();
        int old=org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL11.GL_TEXTURE_BINDING_2D);
        target.bindRead();
        org.lwjgl.opengl.GL11.glGetTexImage(org.lwjgl.opengl.GL11.GL_TEXTURE_2D,0,
                org.lwjgl.opengl.GL12.GL_BGRA,org.lwjgl.opengl.GL11.GL_UNSIGNED_BYTE,pixels.clear());
        com.mojang.blaze3d.platform.GlStateManager._bindTexture(old);
        if (AuthorJourney.active) {
            writes.add(java.util.concurrent.CompletableFuture.supplyAsync(()->{
                try {
                    while(pixels.hasRemaining()) frames.write(pixels);
                    return pixels;
                } catch (java.io.IOException ex) { throw new java.io.UncheckedIOException(ex); }
            },writer));
        } else pending.add(pixels);
        times.println(now);
    }

    private static void endRecording() throws Exception {
        if (frames!=null) {
            while (!writes.isEmpty()) writes.remove().join();
            freeFrames.clear();
            writer.shutdown();
            for (var pixels:pending) while(pixels.hasRemaining()) frames.write(pixels);
            pending.clear();
            frames.close();
            times.close();
            frames=null;
        }
    }


    private static int flights() throws Exception {
        var field=PaperThreads.class.getDeclaredField("flights");
        field.setAccessible(true);
        return ((java.util.List<?>)field.get(null)).size();
    }

    private static void clickCreative(int id,int button) throws Exception {
        var view=(CreativeModeInventoryScreen)mc.screen;
        var method=CreativeModeInventoryScreen.class.getDeclaredMethod("slotClicked",net.minecraft.world.inventory.Slot.class,
                int.class,int.class,ClickType.class);
        method.setAccessible(true);
        method.invoke(view,view.getMenu().getSlot(id),id,button,ClickType.PICKUP);
    }

    private static boolean arrowGrafted(ItemStack stack) {
        return stack.is(Items.BOW) && stack.hasTag() && stack.getTag().getInt("MemeArrowRules")==8;
    }

    private static void inventoryJourney(net.minecraft.client.server.IntegratedServer server,java.util.UUID id) throws Exception {
        var p=mc.player;
        switch (phase) {
            case 1 -> {
                if (age<55 || target==0 || mc.screen!=null || !p.isCreative()) return;
                var view=new CreativeModeInventoryScreen(p,p.connection.enabledFeatures(),false);
                mc.setScreen(view);
                var method=CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab",net.minecraft.world.item.CreativeModeTab.class);
                method.setAccessible(true);
                method.invoke(view,net.minecraft.world.item.CreativeModeTabs.allTabs().stream()
                        .filter(t->t.getType()==net.minecraft.world.item.CreativeModeTab.Type.INVENTORY).findFirst().orElseThrow());
                next();
            }
            case 2 -> {
                if (age==12) clickCreative(13,0);
                if (age==22) clickCreative(12,1);
                if (age==30) {
                    var bow=p.getInventory().getItem(12);
                    check(arrowGrafted(bow) && p.containerMenu.getCarried().isEmpty(),"creative bow "+bow+" "+bow.getTag());
                    check(flights()==1,"absent creative receipt");
                    capture("creative-bow");
                }
                if (age==46) clickCreative(15,0);
                if (age==55) clickCreative(14,1);
                if (age<63) return;
                check(p.containerMenu.getCarried().isEmpty() && flights()==1,"creative stack cursor/receipt");
                for (var inv:java.util.List.of(p.getInventory(),server.getPlayerList().getPlayer(id).getInventory())) {
                    check(arrowGrafted(inv.getItem(12)),"server bow");
                    check(inv.getItem(15).getItem() instanceof JsonTraitPaperItem,"lost original paper slot");
                    check(inv.getItem(14).is(Items.DIAMOND) && inv.getItem(14).getCount()==2
                            && !ConceptItemGrafting.hasGraftedFood(inv.getItem(14)),"split failed");
                    check(inv.items.stream().filter(i->i.is(Items.DIAMOND) && i.getCount()==1
                            && ConceptItemGrafting.hasGraftedFood(i)).count()==1,"missing grafted diamond");
                }
                capture("creative-stack");
                mc.screen.onClose();
                server.execute(()->{
                    var user=server.getPlayerList().getPlayer(id);
                    user.setGameMode(GameType.SURVIVAL);
                    user.getInventory().setItem(12,new ItemStack(Items.BOW));
                    user.getInventory().setItem(13,ConceptRules.paper("arrow_rule:create","生成普通箭","试样"));
                });
                next();
            }
            case 3 -> {
                if (age<15 || p.isCreative() || mc.screen!=null) return;
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(p));
                mc.gameMode.handleInventoryMouseClick(0,12,0,ClickType.PICKUP,p);
                next();
            }
            case 4 -> {
                if (age==10) mc.gameMode.handleInventoryMouseClick(0,13,1,ClickType.PICKUP,p);
                if (age<18) return;
                check(arrowGrafted(p.containerMenu.getCarried()) && p.getInventory().getItem(13).isEmpty(),"reverse bow");
                check(arrowGrafted(server.getPlayerList().getPlayer(id).containerMenu.getCarried()),"server reverse bow");
                done=true;
                System.out.println("WEAVE INVENTORY PASS");
                mc.stop();
            }
        }
    }

    private static void grafting(net.minecraft.client.server.IntegratedServer server,java.util.UUID id) throws Exception {
        var p=mc.player;
        if (phase<=1 && age<43) { mc.gui.getChat().clearMessages(false); mc.getToasts().clear(); }
        switch (phase) {
            case 1 -> {
                if (age<50 || target==0 || mc.screen!=null) return;
                check(!ConceptSight.canSee(p) && !PaperThreads.showPage(p.getMainHandItem()),"visible without knife");
                capture("plain");
                server.execute(()->server.getPlayerList().getPlayer(id).getInventory().setItem(18,new ItemStack(ModItems.CONCEPT_KNIFE.get())));
                next();
            }
            case 2 -> {
                if (!ConceptSight.canSee(p) || age<32) return;
                check(PaperThreads.showPage(p.getMainHandItem()),"inventory knife hidden");
                check(mc.hitResult instanceof EntityHitResult hit && hit.getEntity().getId()==target,"missed cow");
                capture("link");
                KeyMapping.click(mc.options.keyUse.getKey());
                next();
            }
            case 3 -> {
                if (age==5) capture("release");
                if (age==10) {
                    capture("join");
                    check(flights()==1 && p.getMainHandItem().isEmpty(),"cow graft failed");
                }
                if (age<36) return;
                server.execute(()->{
                    var user=server.getPlayerList().getPlayer(id);
                    var level=user.serverLevel();
                    var item=new ItemEntity(level,origin.getX()+.5,origin.getY()+.05,origin.getZ()+2.95,new ItemStack(Items.DIAMOND,3));
                    item.setDeltaMovement(0,0,0);
                    item.setNeverPickUp();
                    level.addFreshEntity(item);
                    target=item.getId();
                    user.setItemInHand(InteractionHand.MAIN_HAND,JsonTraitPaperItem.createItemFoodPaper(4,.3f,null,"苹果"));
                    user.connection.teleport(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,31);
                });
                next();
            }
            case 4 -> {
                if (age<31) return;
                var pick=KnifeFocus.pick(p);
                check(pick!=null && pick.mode()==MODE_ITEM_ENTITY && pick.id()==target,"missed floor "+pick);
                capture("floor");
                KeyMapping.click(mc.options.keyUse.getKey());
                next();
            }
            case 5 -> {
                if (age==9) {
                    capture("floor-applied");
                    check(flights()==1 && p.getMainHandItem().isEmpty(),"no floor graft");
                }
                if (age<27) return;
                ItemEntity old=(ItemEntity)mc.level.getEntity(target);
                check(old!=null && old.getItem().getCount()==2 && !ConceptItemGrafting.hasAnyGraft(old.getItem()),"remainder changed");
                var items=mc.level.getEntitiesOfClass(ItemEntity.class,old.getBoundingBox().inflate(1.5));
                check(items.stream().filter(i->i.getItem().is(Items.DIAMOND) && i.getItem().getCount()==1
                        && ConceptItemGrafting.hasGraftedFood(i.getItem())).count()==1,"missing single graft");
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(p) {
                    @Override public void render(net.minecraft.client.gui.GuiGraphics g,int x,int y,float dt) {
                        var slot=getMenu().getSlot(phase==6 && age<15 ? 13 : 12);
                        super.render(g,getGuiLeft()+slot.x+8,getGuiTop()+slot.y+8,dt);
                    }
                });
                next();
            }
            case 6 -> {
                if (age==9) mc.gameMode.handleInventoryMouseClick(0,13,0,ClickType.PICKUP,p);
                if (age==19) mc.gameMode.handleInventoryMouseClick(0,12,1,ClickType.PICKUP,p);
                if (age==24) {
                    capture("bag");
                    check(flights()==1 && p.containerMenu.getCarried().isEmpty(),"missing bag receipt");
                }
                if (age<37) return;
                check(ConceptItemGrafting.hasAnyGraft(p.getInventory().getItem(12)),"missing sword graft");
                check(mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen inv
                        && inv.getSlotUnderMouse()!=null && inv.getSlotUnderMouse().index==12,"cursor off sword");
                ConceptBladeSlotOverlay.onContainerKeyPressed(new ScreenEvent.KeyPressed.Pre(mc.screen,
                        org.lwjgl.glfw.GLFW.GLFW_KEY_X,0,0));
                mx=mc.screen.width/2;
                my=mc.screen.height/2;
                next();
            }
            case 7 -> {
                if (age<24 || !(mc.screen instanceof TraitSeverScreen screen)) return;
                check(screen.weaving(),"precision instead of slot threads");
                var data=(OpenTraitSeverScreenPacket)field(screen,"data");
                check(data.entityId()==100012 && data.previewItem().is(Items.DIAMOND_SWORD),"bad preview");
                var l=layout();
                check(l!=null && l.node(ConceptBranch.GRAFT)!=null,"missing graft in sword");
                capture("inventory");
                next();
            }
            case 8 -> {
                if (age<25) return;
                check(field(field(mc.screen,"threads"),"active")==ConceptBranch.GRAFT,"no graft rows");
                capture("inventory-graft");
                next();
            }
            case 9 -> {
                if (age>=7) next();
            }
            case 10 -> {
                if (age==6) capture("inventory-sever");
                if (age<22) return;
                check(!ConceptItemGrafting.hasAnyGraft(p.getInventory().getItem(12)),"graft not severed");
                check(p.getInventory().items.stream().anyMatch(stack->stack.getItem() instanceof JsonTraitPaperItem),
                        "missing recovered paper");
                mc.screen.onClose();
                check(mc.screen instanceof net.minecraft.client.gui.screens.inventory.InventoryScreen,"lost bag");
                next();
            }
            case 11 -> {
                if (age<10) return;
                capture("inventory-return");
                endRecording();
                done=true;
                System.out.println("WEAVE GRAFT PASS");
                mc.stop();
            }
        }
    }

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        if(event.phase!=TickEvent.Phase.END || done) return;
        mc=Minecraft.getInstance();
        try {
            check(++ticks<3300 && (AuthorJourney.active || age<(FieldJourney.active?670:420)),"timeout in "+phase+" "+mc.screen);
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
            if (FieldJourney.active && phase>0) {
                if (FieldJourney.run(mc,server,id)) { done=true; mc.stop(); }
                return;
            }
            if (AuthorJourney.active && phase>0) {
                if (AuthorJourney.run(mc,server,id)) { endRecording(); done=true; mc.stop(); }
                return;
            }
            if (creative && phase>0) { inventoryJourney(server,id); return; }
            if (graft && phase>0) { grafting(server,id); return; }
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
