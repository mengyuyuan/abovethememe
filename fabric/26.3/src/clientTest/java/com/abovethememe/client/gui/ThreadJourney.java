package com.abovethememe.client.gui;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.conceptknife.ConceptItemGrafting;
import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.KnifeFocus;
import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.world.entity.item.ItemEntity;
import com.abovethememe.core.conceptknife.ConceptBranch;
import net.minecraft.client.KeyMapping;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.registry.ModItems;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.client.CameraType;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.EntityHitResult;

/** Runs only on the opt-in client test's isolated desktop and temporary world. */
public final class ThreadJourney {
    private static volatile int target;
    private static int step;
    private static long since;
    private static volatile int explosion, lost;
    private static BlockPos pit;
    private static int holes(net.minecraft.server.level.ServerLevel level) {
        int total=0;
        for (BlockPos b:BlockPos.betweenClosed(pit.offset(-4,0,-4),pit.offset(4,0,4)))
            if (level.getBlockState(b).isAir()) total++;
        return total;
    }
    private static void blast(net.minecraft.server.level.ServerPlayer player) {
        var level=player.level();
        pit=player.blockPosition().offset(0,2,7);
        for (BlockPos pos:BlockPos.betweenClosed(pit.offset(-4,-1,-8),pit.offset(4,4,4))) {
            var block=pos.getY()>pit.getY()?Blocks.AIR:pos.getY()==pit.getY()?Blocks.DIRT:Blocks.OBSIDIAN;
            level.setBlockAndUpdate(pos,block.defaultBlockState());
        }
        double x=pit.getX()+.5,y=pit.getY()+1,z=pit.getZ()+.5;
        player.connection.teleport(x,y,z-7,0,10);
        // This sandbox suppresses hostile spawns. The creeper is only the direct source of the blast.
        var source=new net.minecraft.world.entity.monster.Creeper(EntityTypes.CREEPER,level);
        source.snapTo(x,y,z,0,0);
        level.explode(source,x,y+.05,z,2.5f,net.minecraft.world.level.Level.ExplosionInteraction.TNT);
        var event=RealityLogLedger.getEntriesSnapshot().stream().filter(e->e.originPos().equals(pit.above())
                && "EXPLOSION".equals(e.category().name())).findFirst().orElseThrow();
        lost=holes(level);
        if(lost<2 || lost!=event.meta().getIntOr("blockCount",0))throw new AssertionError("blast count "+lost);
        explosion=event.id();
    }
    private static int papers;
    private static OpenTraitSeverScreenPacket initial;

    private static Object field(Object obj,String name) {
        try {
            var f=obj.getClass().getDeclaredField(name);
            f.setAccessible(true);
            return f.get(obj);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static Object fieldStaticEcho() {
        try {
            var stroke=InkEcho.class.getDeclaredField("stroke");
            stroke.setAccessible(true);
            return stroke.get(null);
        } catch(ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    private static void move(Minecraft mc,double x,double y) {
        var w=mc.getWindow();
        mc.mouseHandler.onMove(w.handle(),x*w.getScreenWidth()/w.getGuiScaledWidth(),
                y*w.getScreenHeight()/w.getGuiScaledHeight(),0,0);
        mc.gui.screen().mouseMoved(x,y);
    }

    private static void advance(String label) {
        System.out.println("THREAD-QA "+step+++" "+label);
        since=ThreadCanvas.clock();
    }

    private static int count(Minecraft mc) {
        int total=0;
        for (int i=0;i<36;i++) {
            var stack=mc.player.getInventory().getItem(i);
            if (!stack.isEmpty()) total+=stack.getCount();
        }
        return total;
    }

    private static void creativeClick(Minecraft mc, int index, int button) {
        var screen=(CreativeModeInventoryScreen)mc.gui.screen();
        var bag=mc.player.getInventory();
        Slot slot=screen.getMenu().slots.stream().filter(s->s.container==bag && s.getItem()==bag.getItem(index))
                .findFirst().orElseThrow();
        try {
            var method=CreativeModeInventoryScreen.class.getDeclaredMethod("slotClicked",Slot.class,int.class,int.class,ContainerInput.class);
            method.setAccessible(true);
            method.invoke(screen,slot,slot.index,button,ContainerInput.PICKUP);
        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
    }

    public static boolean tick(Minecraft mc,java.util.function.Consumer<String> screenshot) {
        var p=mc.player;
        if (step==0) {
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            p.setXRot(9);
            var id=p.getUUID();
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var pilot=server.getPlayerList().getPlayer(id);
                pilot.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Items.DIAMOND_CHESTPLATE));
                pilot.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));
                pilot.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.AMETHYST_SHARD));
                var animal=EntityTypes.COW.create(pilot.level(),EntitySpawnReason.COMMAND);
                var pos=pilot.position().add(pilot.getLookAngle().multiply(1,0,1).normalize().scale(3.4));
                animal.setNoAi(true);
                animal.setNoGravity(true);
                animal.snapTo(pos.x,pos.y,pos.z,pilot.getYRot()+180,0);
                pilot.level().addFreshEntity(animal);
                target=animal.getId();
            });
            advance("placed subject");
            return false;
        }
        long elapsed=ThreadCanvas.clock()-since;
        if (elapsed>8800) throw new AssertionError("thread step "+step+" screen "+mc.gui.screen());
        if (step==1) {
            var cow=mc.level.getEntity(target);
            if (elapsed<600 || cow==null) return false;
            papers=count(mc);
            mc.gameMode.interact(p,cow,new EntityHitResult(cow),InteractionHand.MAIN_HAND);
            advance("right click");
            return false;
        }
        if (step>=9) {
            mc.gui.toastManager().clear();
            if (step==9 && elapsed>950) {
                var focus=KnifeFocus.pick(p);
                if (!ConceptSight.canSee(p) || !PaperThreads.showPage(p.getMainHandItem())
                        || focus==null || focus.id()!=target)
                    throw new AssertionError("no paper aim "+focus+" "+target+" "+p.getMainHandItem());
                screenshot.accept("paper");
                KeyMapping.click(mc.options.keyUse.key);
                advance("aimed loose paper at diamond");
            } else if (step==10 && elapsed>400 && mc.level.getEntity(target) instanceof ItemEntity item
                    && ConceptItemGrafting.hasGraftedFood(item.getItem())) {
                screenshot.accept("graft");
                try {
                    var experiences=PaperThreads.class.getDeclaredField("flights");
                    experiences.setAccessible(true);
                    if (((java.util.List<?>)experiences.get(null)).size()!=1)
                        throw new AssertionError("missing floor response");
                } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                advance("food attached");
            } else if (step==11 && elapsed>620) {
                ConceptThreads.liftFromSlot(100012,.42f,.60f);
                ModNetwork.sendToServer(new SeverTraitRequestPacket(OpenTraitSeverScreenPacket.MODE_CONTAINER_SLOT,
                        12,net.minecraft.core.BlockPos.ZERO,SeverTraitRequestPacket.ACTION_OPEN_CONTAINER_SLOT,1,"",0));
                advance("inventory sword");
            } else if (step==12 && elapsed>930 && mc.gui.screen() instanceof TraitSeverScreen view) {
                var packet=(OpenTraitSeverScreenPacket)field(view,"data");
                if (!view.weaving() || !packet.previewItem().is(Items.DIAMOND_SWORD) || packet.entries().isEmpty())
                    throw new AssertionError("missing slot preview");
                screenshot.accept("inventory-threads");
                view.onClose();
                var server=mc.getSingleplayerServer();
                var id=p.getUUID();
                server.execute(()->{
                    var pilot=server.getPlayerList().getPlayer(id);
                    pilot.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                    pilot.getInventory().setItem(6,JsonTraitPaperItem.createItemFoodPaper(4,.3f,null,"苹果"));
                    pilot.getInventory().setItem(7,new ItemStack(Items.DIAMOND,3));
                });
                advance("ready creative hotbar");
            } else if (step==13 && elapsed>500 && p.isCreative() && p.getInventory().getItem(7).getCount()==3) {
                mc.gui.setScreen(new CreativeModeInventoryScreen(p,p.connection.enabledFeatures(),false));
                advance("open creative hotbar");
            } else if (step==14 && elapsed>350) {
                creativeClick(mc,6,0);
                advance("pick paper");
            } else if (step==15 && elapsed>350) {
                creativeClick(mc,7,1);
                advance("place on stack");
            } else if (step==16 && elapsed>395) {
                for (var inv:java.util.List.of(p.getInventory(),
                        mc.getSingleplayerServer().getPlayerList().getPlayer(p.getUUID()).getInventory())) {
                    if (!inv.getItem(7).is(Items.DIAMOND) || inv.getItem(7).getCount()!=2
                            || ConceptItemGrafting.hasGraftedFood(inv.getItem(7))
                            || !(inv.getItem(6).getItem() instanceof JsonTraitPaperItem))
                        throw new AssertionError("invalid hotbar stacks "+inv.getItem(6)+" "+inv.getItem(7));
                    int changed=0;
                    for (int i=0;i<36;i++) {
                        var item=inv.getItem(i);
                        if (item.is(Items.DIAMOND) && ConceptItemGrafting.hasGraftedFood(item)) changed+=item.getCount();
                    }
                    if (changed!=1) throw new AssertionError("bad result count "+changed);
                }
                if (!p.containerMenu.getCarried().isEmpty()) throw new AssertionError("leftover cursor");
                screenshot.accept("creative-stack");
                advance("creative stack split");
            } else if (step==17 && elapsed>320) {
                mc.gui.screen().onClose();
                var id=p.getUUID();
                var server=mc.getSingleplayerServer();
                server.execute(()->{
                    var writer=server.getPlayerList().getPlayer(id);
                    writer.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
                    writer.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.DIAMOND_SWORD));
                    var pig=EntityTypes.PIG.create(writer.level(),EntitySpawnReason.COMMAND);
                    pig.snapTo(writer.getX()+4,writer.getY(),writer.getZ()+3,0,0);
                    writer.level().addFreshEntity(pig);
                    pig.hurtServer(writer.level(),writer.damageSources().playerAttack(writer),40f);
                });
                advance("brush equipped");
            } else if (step==18 && elapsed>350 && p.getMainHandItem().is(ModItems.AUTHOR_BRUSH.get())) {
                screenshot.accept("author-grip");
                ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.OPEN_CODEX_TERMINAL,0,"",""));
                advance("request codex");
            } else if (step==19 && elapsed>720 && mc.gui.screen() instanceof AuthorManuscriptScreen view) {
                if(!view.inFolio()) throw new AssertionError("missing brush folio");
                var folio=(AuthorFolio)field(view,"folio");
                InkLayout book=folio.page.book;
                var death=AuthorBrushClientCache.getLogEntries().stream().filter(e->"DEATH".equals(e.categoryName())
                        && "entity.minecraft.pig".equals(e.object())).findFirst().orElseThrow();
                if(!TraceStory.tell(death).contains(p.getName().getString()) || !TraceStory.tell(death).contains("猪"))
                    throw new AssertionError("incorrect cause "+TraceStory.tell(death));
                if(elapsed<1300) {
                    if((int)field(folio,"filter")!=2) folio.page.press(book.filterX(2),book.body()-5);
                    return false;
                }
                screenshot.accept("author-log");
                if (!folio.page.press(book.nav(1,4),book.navY()) || folio.section!=AuthorFolio.LAW)
                    throw new AssertionError("unresponsive law ribbon");
                advance("opened laws");
            } else if (step==20 && elapsed>550 && mc.gui.screen() instanceof AuthorManuscriptScreen view) {
                var folio=(AuthorFolio)field(view,"folio");
                InkLayout book=folio.page.book;
                move(mc,book.columnX()+book.columnWidth()/2-Math.min(62,book.columnWidth()/3),book.footer()-18);
                advance("preview gravity");
            } else if (step==21 && elapsed>480 && mc.gui.screen() instanceof AuthorManuscriptScreen view) {
                screenshot.accept("author-law");
                var folio=(AuthorFolio)field(view,"folio");
                InkLayout book=folio.page.book;
                if(!folio.page.press(book.columnX()+book.columnWidth()/2-Math.min(62,book.columnWidth()/3),book.footer()-18))
                    throw new AssertionError("no gravity control");
                advance("change gravity");
            } else if (step==22 && elapsed>600 && mc.gui.screen() instanceof AuthorManuscriptScreen view
                    && "0.25".equals(AuthorBrushClientCache.getWorldLaws().get("global_gravity_scale"))) {
                var folio=(AuthorFolio)field(view,"folio");
                InkLayout book=folio.page.book;
                folio.page.press(book.columnX()+book.columnWidth()/2,book.footer()-18);
                folio.open(AuthorFolio.STORY);
                advance("draft");
            } else if (step==23 && elapsed>600 && mc.gui.screen() instanceof AuthorManuscriptScreen view) {
                var folio=(AuthorFolio)field(view,"folio");
                InkLayout book=folio.page.book;
                if(!(boolean)field(folio,"choosing")) {
                    if(!folio.page.press(book.mid()-54,book.footer())) throw new AssertionError("no template chooser");
                    return false;
                }
                if(elapsed<1100)return false;
                if(!folio.page.press(book.mid(),book.body()+8) || view.draft().isBlank())
                    throw new AssertionError("failed to insert a sentence");
                advance("story sample");
            } else if (step==24 && elapsed>600) {
                screenshot.accept("author-story");
                advance("story shown");
            } else if (step==25 && elapsed>280) {
                mc.gui.screen().onClose();
                ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.OPEN_TERMINAL,0,"",""));
                advance("reopen folio");
            } else if (step==26 && elapsed>500 && mc.gui.screen() instanceof AuthorManuscriptScreen view) {
                view.onClose();
                var server=mc.getSingleplayerServer();
                var id=p.getUUID();
                server.execute(()->com.abovethememe.network.AuthorBrushNetworkHelper.sendSync(
                        server.getPlayerList().getPlayer(id),2,-1));
                advance("item page");
            } else if (step==27 && elapsed>530 && mc.gui.screen() instanceof AuthorItemAnnotationScreen view) {
                var leaf=(InkPage)field(view,"leaf");
                Object spot=((java.util.List<?>)field(leaf,"hits")).stream().filter(o->"引雷".equals(field(o,"word"))).findFirst().orElseThrow();
            int x=(int)field(spot,"x")+(int)field(spot,"w")/2;
            int y=(int)field(spot,"y")+(int)field(spot,"h")/2;
            if(!leaf.press(x,y) || !leaf.release(x,y)) throw new AssertionError("no keyword");
                advance("apply keyword");
            } else if (step==28 && elapsed>500 && mc.gui.screen() instanceof AuthorItemAnnotationScreen view) {
                screenshot.accept("author-note");
                var leaf=(InkPage)field(view,"leaf");
                if(!leaf.press(leaf.book.x(1)+36,leaf.book.footer())) throw new AssertionError("no seal");
                advance("seal");
            } else if (step==29 && elapsed>460 && mc.gui.screen()==null &&
                    com.abovethememe.core.authorbrush.AuthorAnnotationManager.getAnnotationText(p.getOffhandItem()).contains("引雷")) {
                if(fieldStaticEcho()==null) throw new AssertionError("missing server ink receipt");
                var server=mc.getSingleplayerServer();
                var id=p.getUUID();
                server.execute(()->blast(server.getPlayerList().getPlayer(id)));
                advance("record blast");
            } else if (step==30 && elapsed>1600 && explosion>0 && WorldWriting.sentence(explosion)!=null) {
                var text=WorldWriting.sentence(explosion);
                if(!text.contains("苦力怕") || !text.contains(lost+" 格"))throw new AssertionError(text);
                screenshot.accept("author-trace");
                if (!WorldWriting.act(false)) throw new AssertionError("aimed at blast");
                advance("focused creeper sentence");
            } else if (step==31 && elapsed>670 && mc.gui.screen() instanceof TraceEditor editor) {
                screenshot.accept("author-revise");
                if (!editor.keyPressed(new net.minecraft.client.input.KeyEvent(
                        com.mojang.blaze3d.platform.InputConstants.KEY_RETURN,0,0)))
                    throw new AssertionError("Enter ignored");
                advance("revise blast");
            } else if (step==32 && elapsed>1500 && mc.gui.screen()==null) {
                var server=mc.getSingleplayerServer();
                int remaining=server.submit(()->holes(server.overworld())).join();
                var rewritten=WorldWriting.sentence(explosion);
                System.out.println("Creeper blast "+lost+" -> "+remaining+" "+rewritten);
                if(remaining!=lost/2 || rewritten==null || !rewritten.contains(remaining+" 格"))
                    throw new AssertionError("result disagrees with terrain");
                screenshot.accept("author-half");
                if(!WorldWriting.act(true))throw new AssertionError("erase blast");
                advance("erase rest");
            } else if (step==33 && elapsed>1340 && WorldWriting.sentence(explosion)==null) {
                var server=mc.getSingleplayerServer();
                if(server.submit(()->holes(server.overworld())).join()!=0)throw new AssertionError("incomplete repair");
                screenshot.accept("author-restored");
                advance("PASS");
                return true;
            }
            return false;
        }
        if (!(mc.gui.screen() instanceof TraitSeverScreen screen)) return false;
        mc.gui.toastManager().clear();
        var threads=(ConceptThreads)field(screen,"threads");
        if (threads==null) throw new AssertionError("no immersive view");
        var layout=(ConceptThreads.Layout)field(threads,"layout");
        if (layout==null) return false;
        var data=(OpenTraitSeverScreenPacket)field(screen,"data");
        if (step<6 ? data.entityId()!=target :
                data.targetMode()!=OpenTraitSeverScreenPacket.MODE_SELF || data.entityId()!=p.getId())
            throw new AssertionError("wrong subject");
        if (step==2 && elapsed>980) {
            screenshot.accept("threads");
            var node=layout.node(ConceptBranch.SOUND);
            move(mc,node.x(),node.y());
            initial=data;
            advance("expanded sound");
        } else if (step==3 && elapsed>675 && field(threads,"active")==ConceptBranch.SOUND) {
            screenshot.accept("sound");
            if (data!=initial) throw new AssertionError("passive hover cut");
            var strand=layout.wires[0];
            float x=strand.atX(.84f),y=strand.atY(.84f);
            move(mc,strand.u()+16,strand.v());
            move(mc,strand.u()+16,strand.v()-15);
            move(mc,x,y-12);
            move(mc,x,y+8);
            advance("swiped without clicking");
        } else if (step==4 && elapsed>=460 && data!=initial && count(mc)>papers) {
            if (data.entries().stream().noneMatch(e->e.severed() && "bio:voice".equals(e.keyId())))
                throw new AssertionError("wrong strand");
            screenshot.accept("severed");
            advance("received cut and paper");
        } else if (step==5 && elapsed>=750) {
            screen.onClose();
            var server=mc.getSingleplayerServer();
            server.execute(()->{
                var animal=server.overworld().getEntity(target);
                if (animal!=null) animal.discard();
            });
            papers=count(mc);
            KeyMapping.click(ClientSetup.KEY_OPEN_DISSECT_PANEL.key);
            advance("X self portrait");
        } else if (step==6 && elapsed>900) {
            screenshot.accept("self");
            if (!p.getItemBySlot(EquipmentSlot.CHEST).is(Items.DIAMOND_CHESTPLATE))
                throw new AssertionError("missing equipment");
            var node=layout.node(ConceptBranch.SOUND);
            if (node==null) throw new AssertionError("no footsteps");
            initial=data;
            move(mc,node.x(),node.y());
            advance("self sound");
        } else if (step==7 && elapsed>680 && field(threads,"active")==ConceptBranch.SOUND) {
            screenshot.accept("self-sound");
            if (data!=initial) throw new AssertionError("passive self cut");
            var strand=layout.wires[0];
            float x=strand.atX(.84f),y=strand.atY(.84f);
            move(mc,strand.u()+16,strand.v());
            move(mc,strand.u()+16,strand.v()-15);
            move(mc,x,y-12);
            move(mc,x,y+8);
            advance("cut footsteps");
        } else if (step==8 && elapsed>650 && data!=initial && count(mc)>papers) {
            if (data.entries().stream().noneMatch(e->e.severed() && "bio:silent_footsteps".equals(e.keyId())))
                throw new AssertionError("wrong self strand");
            screenshot.accept("self-cut");
            screen.onClose();
            var server=mc.getSingleplayerServer();
            var id=p.getUUID();
            server.execute(()->{
                var pilot=server.getPlayerList().getPlayer(id);
                pilot.getInventory().setItem(20,pilot.getMainHandItem().copy());
                pilot.getInventory().setItem(12,new ItemStack(Items.DIAMOND_SWORD));
                pilot.setItemInHand(InteractionHand.MAIN_HAND,JsonTraitPaperItem.createItemFoodPaper(4,.3f,null,"苹果"));
                pilot.setItemInHand(InteractionHand.OFF_HAND,ItemStack.EMPTY);
                var pos=pilot.getEyePosition().add(pilot.getLookAngle().scale(2.7)).add(0,-.19,0);
                var item=new ItemEntity(pilot.level(),pos.x,pos.y,pos.z,new ItemStack(Items.DIAMOND));
                item.setDeltaMovement(0,0,0);
                item.setNeverPickUp();
                item.setNoGravity(true);
                pilot.level().addFreshEntity(item);
                target=item.getId();
            });
            advance("equipped food paper");
        }
        return false;
    }
}
