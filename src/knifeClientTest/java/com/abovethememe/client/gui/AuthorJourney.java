package com.abovethememe.client.gui;

import com.abovethememe.core.authorbrush.AuthorAnnotationManager;
import com.abovethememe.core.authorbrush.BrushImprint;
import com.abovethememe.core.authorbrush.RealityLogLedger;
import com.abovethememe.network.AuthorBrushActionPacket;
import com.abovethememe.network.AuthorBrushNetworkHelper;
import com.abovethememe.network.ModNetwork;
import com.abovethememe.network.WorldCodexNetworkHelper;
import com.abovethememe.registry.ModItems;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.GameType;
import net.minecraftforge.client.event.ScreenEvent;

import static com.abovethememe.client.gui.ThreadJourney.*;

/** Real integrated server, enabled only by the private desktop test task. */
final class AuthorJourney {
    static final boolean active=Boolean.getBoolean("weave.author");
    private static volatile int cow;
    private static volatile BlockPos altar;
    private static int stage=0,time,mx=-1,my=-1;
    private static int entry;
    private static double x0,x1,y;

    static void place(ServerPlayer actor,BlockPos at) {
        var world=actor.serverLevel();
        world.setDayTime(10990);
        actor.setGameMode(GameType.CREATIVE);
        actor.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        actor.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.DIAMOND_SWORD));
        var animal=EntityType.COW.create(world);
        animal.moveTo(at.getX()+.5,at.getY(),at.getZ()+4.3,175,0);
        animal.setNoAi(true);
        animal.setPersistenceRequired();
        animal.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,1200,0));
        world.addFreshEntity(animal);
        altar=at.offset(1,0,3);
        world.setBlockAndUpdate(altar,Blocks.COPPER_BLOCK.defaultBlockState());
        actor.connection.teleport(at.getX()+.5,at.getY(),at.getZ()+.5,0,13);
        RealityLogLedger.catalogEntity(world,animal,actor);
        var pig=EntityType.PIG.create(world);
        pig.setCustomName(net.minecraft.network.chat.Component.literal("小满"));
        pig.moveTo(at.getX()-1.5,at.getY(),at.getZ()+3,159,0);
        world.addFreshEntity(pig);
        pig.hurt(world.damageSources().genericKill(),Float.MAX_VALUE);
        cow=animal.getId();
    }

    static void aim(ScreenEvent.Render.Pre e) {
        if (stage<1) return;
        var view=e.getScreen();
        if (view instanceof AuthorManuscriptScreen || view instanceof AuthorItemAnnotationScreen || view instanceof StoryProofScreen || view instanceof TraceEditor) {
            e.setCanceled(true);
            view.render(e.getGuiGraphics(),mx,my,e.getPartialTick());
        }
    }

    static boolean filming() { return stage>=16; }
    private static void step() {
        System.out.println("FOLIO "+stage+" ok");
        stage++;time=0;
        mx=my=-1;
    }
    private static volatile BlockPos pit;
    private static volatile int blast,missing,kept;
    private static int grabX,grabY;
    private static void grab(InkPage page,String text) throws Exception {
        for(Object spot:(java.util.List<?>)field(page,"hits")) {
            if(!text.equals(field(spot,"word"))) continue;
            grabX=(int)field(spot,"x")+(int)field(spot,"w")/2;
            grabY=(int)field(spot,"y")+(int)field(spot,"h")/2;
            return;
        }
        throw new AssertionError("No word "+text);
    }
    private static boolean drag(InkPage page,String text,int age) throws Exception {
        var screen=Minecraft.getInstance().screen;
        if(age==0) {
            grab(page,text);
            mx=grabX; my=grabY;
            check(screen.mouseClicked(mx,my,0) && page.holding(),"no hold "+text);
        } else {
            float t=Math.min(1,age/12f);
            mx=Math.round(grabX+(page.x()-grabX)*t); my=Math.round(grabY+(page.y()-grabY)*t);
            screen.mouseDragged(mx,my,0,1,1);
        }
        if(age<12) return false;
        check(screen.mouseReleased(mx,my,0),"no transfer "+text);
        return true;
    }
    private static void tap(int x,int y) {
        mx=x;my=y;
        var current=Minecraft.getInstance().screen;
        if (!current.mouseClicked(mx,my,0)) throw new AssertionError("No control "+mx+","+my+" stage="+stage);
        if (Minecraft.getInstance().screen==current) current.mouseReleased(mx,my,0);
    }

    private static int holes(net.minecraft.server.level.ServerLevel level) {
        int total=0;
        for(BlockPos cell:BlockPos.betweenClosed(pit.offset(-5,0,-5),pit.offset(5,0,5)))
            if(level.getBlockState(cell).isAir())total++;
        return total;
    }

    private static void detonate(ServerPlayer user) {
        var level=user.serverLevel();
        pit=altar.offset(11,-1,4);
        var surface=level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,pit);
        pit=new BlockPos(pit.getX(),surface.getY()-1,pit.getZ());
        for(BlockPos cell:BlockPos.betweenClosed(pit.offset(-8,-1,-9),pit.offset(8,9,8))) {
            var block=cell.getY()>pit.getY()?Blocks.AIR:cell.getY()==pit.getY()?Blocks.STONE:Blocks.OBSIDIAN;
            if(!level.getBlockState(cell).is(block)) level.setBlock(cell,block.defaultBlockState(),2);
        }
        double x=pit.getX()+.5,y=pit.getY()+1,z=pit.getZ()+.5;
        user.connection.teleport(x,y+1,z-7,0,16.5f);
        level.setBlockAndUpdate(pit.offset(0,1,-7),Blocks.STONE.defaultBlockState());
        var source=new net.minecraft.world.entity.item.PrimedTnt(level,x,y,z,user);
        source.setDeltaMovement(0,0,0);
        source.setFuse(32);
        level.addFreshEntity(source);
    }

    private static void readBlast(ServerPlayer user) {
        var level=user.serverLevel();
        var event=RealityLogLedger.getEntriesSnapshot().stream()
            .filter(e->e.originPos().equals(pit.above()) && e.category().name().equals("EXPLOSION")).findFirst().orElseThrow();
        missing=holes(level);
        check(missing>2 && event.meta().getInt("blockCount")==missing,"blast mismatch "+missing+" "+event.meta().get("explosionBlocks"));
        System.out.println("FOLIO blast recorded "+missing+" "+event.meta().getString("inkSubject"));
        blast=event.id();
    }

    static boolean run(Minecraft mc,net.minecraft.client.server.IntegratedServer server,java.util.UUID id) throws Exception {
        ++time;
        check(time<165,"timed out on author step "+stage);
        var screen=mc.screen;
        var user=server.getPlayerList().getPlayer(id);
        var book=screen instanceof AuthorManuscriptScreen s?s:null;
        var folio=book==null ? null : (AuthorFolio)field(book,"folio");
        var f=folio==null ? null:folio.page.book;
        switch(stage) {
            case 0 -> {
                if (cow==0 || time<63 || screen!=null || !mc.player.getMainHandItem().is(ModItems.AUTHOR_BRUSH.get())) return false;
                mc.getToasts().clear();
                mc.gui.getChat().clearMessages(false);
                if(Boolean.getBoolean("weave.blastOnly")) {
                    server.execute(()->detonate(user));
                    stage=27;
                    time=0;
                    return false;
                }
                ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.OPEN_CODEX_TERMINAL,0,"",""));
                step();
            }
            case 1 -> {
                if (book==null || time<17) return false;
                check(book.inFolio(),"book hidden");
                tap(f.x(0)+f.width()/2,f.body()+3);
                step();
            }
            case 2 -> {
                if (time<14) return false;
                var l=(InkLayout.Strike)field(folio,"line");
                check(l!=null,"no death");
                capture("author-log");
                entry=l.entry();
                x0=l.x()+3;x1=l.x()+l.w()-3;y=l.y()+10;
                screen.mouseClicked(x0,y,0);
                screen.mouseReleased(x0+6,y,0);
                check((int)field(folio,"waiting")==-1,"short stroke accepted");
                screen.mouseClicked(x0,y,0);
                step();
            }
            case 3 -> {
                mx=(int)(x0+(x1-x0)*Math.min(1,time/10.0));my=(int)y;
                screen.mouseDragged(mx,my,0,2,0);
                if(time==9) capture("author-stroke");
                if(time<11)return false;
                screen.mouseReleased(x1,y,0);
                step();
            }
            case 4 -> {
                if (time<14) return false;
                if (AuthorBrushClientCache.getLogEntries().stream().noneMatch(e->e.id()==entry && e.redacted())) return false;
                capture("author-done");
                tap(f.mid()-f.half()-12,f.top()+63);
                step();
            }
            case 5 -> {
                if(time<11)return false;
                check(folio.section==AuthorFolio.LAW,"law tab");
                mx=f.x(1)+f.width()/6;my=f.footer()-21;
                if(time<22)return false;
                capture("author-law");
                tap(mx,my);
                step();
            }
            case 6 -> {
                if (time<12 || !AuthorBrushClientCache.getWorldLaws().getOrDefault("global_gravity_scale","").equals("0.25")) return false;
                tap(f.x(1)+f.width()/2,f.footer()-21);
                mx=f.x(0)+f.width()-21;
                my=f.top()+22;
                step();
            }
            case 7 -> {
                if(time<8)return false;
                tap(f.x(0)+f.width()-21,f.top()+22);
                step();
            }
            case 8 -> {
                if(time<17)return false;
                check((boolean)field(folio,"causal"),"causality entry");
                capture("author-cause");
                tap(f.x(1)+f.width()/2,f.body()+54);
                step();
            }
            case 9 -> {
                if(time<14 || AuthorBrushClientCache.getCausalityRules().isEmpty())return false;
                capture("author-cause-applied");
                folio.open(AuthorFolio.STORY);
                step();
            }
            case 10 -> {
                if(time<12)return false;
                tap(f.x(1)+20,f.body()+8);
                step();
            }
            case 11 -> {
                if(time<16)return false;
                capture("author-story");
                check(book.draft().contains("这座钟"),"did not insert dawn clause");
                tap(f.x(0)+f.width()/2,f.footer());
                step();
            }
            case 12 -> {
                if(time<16 || !(screen instanceof StoryProofScreen) || field(screen,"review")==null)return false;
                capture("author-proof");
                screen.onClose();
                step();
            }
            case 13 -> {
                if (book==null || time<5) return false;
                check(book.draft().contains("这座钟"),"lost draft");
                folio.open(AuthorFolio.CODEX);
                step();
            }
            case 14 -> {
                if(time<14)return false;
                capture("author-codex");
                tap(f.x(1)+f.width()/2,f.footer());
                check(field(book,"codexBox")!=null,"no inline codex");
                var editor=(AuthorUiStyle.CodexTextArea)field(book,"codexBox");
                editor.setValue(editor.getValue()+"\n# 执笔校样");
                check(book.isChapterDirty(0),"inline edit lost");
                step();
            }
            case 15 -> {
                if(time<14)return false;
                capture("author-edit");
                screen.keyPressed(258,0,0);
                check(!book.inFolio(),"no precision");
                screen.keyPressed(258,0,0);
                check(book.inFolio(),"no return");
                check(book.chapterText(0).endsWith("执笔校样"),"chapter draft lost via Tab");
                screen.onClose();
                server.execute(()->WorldCodexNetworkHelper.openCodex(user,1,(LivingEntity)user.level().getEntity(cow),null));
                step();
            }
            case 16 -> {
                if(book==null || time<16)return false;
                check(folio.section==AuthorFolio.SUBJECT,"subject");
                if(time==16) capture("author-subject");
                if(time==23) capture("author-carry");
                if(!drag(folio.page,"友军",time-16))return false;
                step();
            }
            case 17 -> {
                if(time==6) capture("author-ally");
                if(time<18 || screen!=null || !AuthorBrushClientCache.getInspectedProfile().role().equals("ALLY"))return false;
                server.execute(()->{
                    user.connection.teleport(user.getX(),user.getY(),user.getZ(),-18.43f,19.5f);
                    WorldCodexNetworkHelper.openCodex(user,2,null,altar);
                });
                step();
            }
            case 18 -> {
                if(book==null || time<16)return false;
                check(folio.section==AuthorFolio.BLOCK,"block");
                if(time==16)capture("author-block");
                if(!drag(folio.page,"不可破坏",time-16))return false;
                step();
            }
            case 19 -> {
                if (time<18 || screen!=null || AuthorBrushClientCache.getBlockAnnotations().isEmpty())return false;
                server.execute(()->{
                    user.connection.teleport(user.getX(),user.getY(),user.getZ(),0,13);
                    AuthorBrushNetworkHelper.sendSync(user,2,-1);
                });
                step();
            }
            case 20 -> {
                if(time<13 || !(screen instanceof AuthorItemAnnotationScreen))return false;
                var leaf=(InkPage)field(screen,"leaf");
                grab(leaf,"引雷");
                tap(grabX,grabY);
                step();
            }
            case 21 -> {
                if (time==5)capture("author-ink");
                if (time<14)return false;
                capture("author-note");
                var leaf=(InkPage)field(screen,"leaf");
                tap(leaf.book.x(1)+36,leaf.book.footer());
                step();
            }
            case 22 -> {
                if(time<13 || screen!=null)return false;
                check(AuthorAnnotationManager.getAnnotationText(mc.player.getOffhandItem()).contains("引雷"),"no seal");
                capture("author-seal");
                server.execute(()->BrushImprint.study(user,(LivingEntity)user.level().getEntity(cow)));
                step();
            }
            case 23 -> {
                if(time==11) capture("author-collect");
                if (time<19)return false;
                ModNetwork.sendToServer(new AuthorBrushActionPacket(AuthorBrushActionPacket.Action.OPEN_CODEX_TERMINAL,0,"",""));
                step();
            }
            case 24 -> {
                if (book==null||time<8)return false;
                folio.open(AuthorFolio.STUDY);
                step();
            }
            case 25 -> {
                if(time<17)return false;
                capture("author-study");
                check(!((java.util.List<?>)field(folio,"samples")).isEmpty(),"empty study");
                folio.open(AuthorFolio.SAVES);
                step();
            }
            case 26 -> {
                if(time<17)return false;
                capture("author-saves");
                screen.onClose();
                server.execute(()->detonate(user));
                step();
            }
            case 27 -> {
                if(time==45)server.execute(()->readBlast(user));
                if(time<78 || blast==0 || WorldWriting.sentence(blast)==null) return false;
                String text=WorldWriting.sentence(blast);
                System.out.println("FOLIO before "+text);
                check(text.contains("TNT") && text.contains(mc.player.getName().getString()) && text.contains(missing+" 格石头"),"missing story "+text);
                capture("author-trace");
                check(WorldWriting.act(false),"not looking at trace");
                step();
            }
            case 28 -> {
                if(time<36 || !(screen instanceof TraceEditor))return false;
                capture("author-revise");
                check(screen.keyPressed(257,0,0),"enter failed");
                step();
            }
            case 29 -> {
                String text=WorldWriting.sentence(blast);
                if(time<28 || screen!=null || text==null || !text.contains(" "+(missing/2)+" 格")) return false;
                System.out.println("FOLIO after "+text);
                server.execute(()->kept=holes(user.serverLevel()));
                step();
            }
            case 30 -> {
                if(time<14 || kept!=missing/2)return false;
                capture("author-half");
                check(WorldWriting.act(true),"could not erase");
                step();
            }
            case 31 -> {
                if(time<22 || WorldWriting.sentence(blast)!=null) return false;
                server.execute(()->{
                    check(RealityLogLedger.findById(blast).redacted(),"not redacted");
                    kept=holes(user.serverLevel());
                });
                step();
            }
            case 32 -> {
                if(time<21 || kept!=0) return false;
                capture("author-restored");
                System.out.println("FOLIO TEST PASS · "+missing+" → "+(missing/2)+" → 0");
                return true;
            }
        }
        return false;
    }
}
