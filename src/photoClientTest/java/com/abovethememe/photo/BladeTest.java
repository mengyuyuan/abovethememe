package com.abovethememe.photo;

import com.abovethememe.capability.sever.*;
import com.abovethememe.core.conceptknife.*;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.*;
import com.abovethememe.registry.ModItems;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.*;
import net.minecraft.nbt.*;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static com.abovethememe.network.SeverTraitRequestPacket.*;

/** OOB_QA_BLADE=1 in an isolated creative save. Use the same request and item paths as the GUI. */
final class BladeTest {
    private static volatile int phase=-3;
    private static int previous,wait;
    private static Mob pig,sheep,cow;
    private static Photo film;
    private static UUID player;
    private static final BlockPos LAMP=new BlockPos(12,-60,8),POST=new BlockPos(10,-60,8);
    private static void check(boolean valid,String why) {
        if (!valid) throw new AssertionError("BLADE-FAIL "+phase+" "+why);
    }
    static void tick(Minecraft mc,int tick) {
        if (tick>960 || phase>=18) {
            System.out.println(phase==18?"BLADE-PASS":"BLADE-FAIL stopped in "+phase);
            mc.stop();
            return;
        }
        int step=phase;
        if (step!=previous) { previous=step;wait=0; }
        int time=++wait;
        if (step<8 && mc.screen!=null) mc.setScreen(null);
        if (time==12) mc.getToasts().clear();
        if (time==22 && step>=8 && step!=15) {
            try {
                inspect(step);
                Screenshot.grab(mc.gameDirectory,"blade-"+step+".png",mc.getMainRenderTarget(),msg->{});
            } catch (Throwable ex) { ex.printStackTrace();phase=99;return; }
        }
        if (time!=34) return;
        var server=mc.getSingleplayerServer();
        server.execute(()->{
            if (phase!=step) return;
            try {
                advance(server.getPlayerList().getPlayers().get(0));
                System.out.println("BLADE-STEP "+phase+(film==null?"":" time="+film.time+" marks="+film.bladeMarks.size()));
                phase++;
            } catch (Throwable ex) { ex.printStackTrace();phase=99; }
        });
    }
    private static void inspect(int step) {
        var packet=Viewer.clock();
        int t=packet.getInt("Time");
        var seen=new ArrayList<String>();
        for (var raw:packet.getList(PhotoBlade.KEY,10)) {
            var row=(CompoundTag)raw;
            if (row.getInt("T")>t || t-row.getInt("T")>=PhotoBlade.SPAN) continue;
            check(!row.contains("LocalPaper"),"title in visual packet");
            seen.add(row.getString("Cue"));
        }
        System.out.println("BLADE-CLIENT "+step+" t="+t+" "+seen+" knife="+ConceptSight.canSee(Minecraft.getInstance().player));
        if (step==8) check(seen.containsAll(List.of("Arc","Lift")),"lost cut");
        if (step==9 || step==11 || step==13 || step==16 || step==17) check(seen.contains("Graft"),"lost graft");
        if (step==10) check(seen.isEmpty() && !packet.getString("PrevCueName").contains("贴给"),"no knife");
        if (step==8) check(Viewer.figure(pig.getUUID()).getType()==EntityType.PIG,"early change");
        if (step==16) check(Viewer.figure(pig.getUUID()).getType()==EntityType.COW,"change missing after seek");
        if (step>=9 && step<=14) check(Viewer.figure(pig.getUUID()).getType()==EntityType.COW,"pig did not change");
        if (step>=12 && step<=14) check(Viewer.figure(player).getType()==EntityType.SHEEP,"player did not change");
    }
    private static int cue(String what,int host,int n) {
        for (var group:film.cues.entrySet()) for (var row:group.getValue())
            if (what.equals(row.getString("Cue")) && host==row.getInt("Host") && n--==0) return group.getKey();
        throw new AssertionError("BLADE-FAIL missing "+what+" "+host+" marks="+film.bladeMarks);
    }
    private static Mob make(ServerLevel sl,EntityType<? extends Mob> kind,double x) {
        var mob=kind.create(sl);
        mob.setNoAi(true);
        mob.moveTo(x,-60,11.5,172,0);
        mob.yBodyRot=172; mob.setYHeadRot(172);
        sl.addFreshEntity(mob);
        return mob;
    }
    private static void knife(ServerPlayer p) {
        p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
    }
    private static void cut(ServerPlayer p,Mob target) {
        knife(p);
        ConceptKnifeDispatcher.handleTraitSeverRequest(p,new SeverTraitRequestPacket(target.getId(),
                ACTION_CORE_JSON,ISeveredCapability.TRAIT_MODEL_TEXTURE,"",0));
        check(SeveredCapabilityProvider.get(target).orElseThrow().hasSeveredTrait(ISeveredCapability.TRAIT_MODEL_TEXTURE),"cut");
    }
    private static ItemStack retrieve(ServerPlayer p) {
        for (int i=0;i<36;i++) {
            var inv=p.getInventory();
            var paper=inv.getItem(i);
            if (paper.getItem() instanceof JsonTraitPaperItem) {
                inv.setItem(i,ItemStack.EMPTY);
                p.setItemInHand(MAIN_HAND,paper);
                return paper;
            }
        }
        throw new AssertionError("BLADE-FAIL no receipt");
    }
    private static String model(LivingEntity actor) {
        return SeveredCapabilityProvider.get(actor).orElseThrow().getBorrowedDisguiseEntityId();
    }
    private static void advance(ServerPlayer p) throws Exception {
        var m=Photos.current;
        var sl=m.server.overworld();
        var packet=new CompoundTag();
        if (film!=null) packet.putUUID("Id",film.id);
        switch (phase) {
            case -3 -> {
                player=p.getUUID();
                p.connection.teleport(8.5,-60,2.4,0,6);
                sl.setDayTime(11300);
                for (int x=0;x<16;x++) {
                    for (int z=0;z<16;z++) sl.setBlock(new BlockPos(x,-61,z),Blocks.GRASS_BLOCK.defaultBlockState(),2);
                    sl.setBlock(new BlockPos(x,-60,14),Blocks.DARK_OAK_FENCE.defaultBlockState(),3);
                    if (x%4==1) sl.setBlock(new BlockPos(x,-60,13),Blocks.CORNFLOWER.defaultBlockState(),2);
                }
                sl.setBlock(LAMP,Blocks.GLOWSTONE.defaultBlockState(),3);
                sl.setBlock(POST,Blocks.OAK_LOG.defaultBlockState(),3);
                sheep=make(sl,EntityType.SHEEP,5);
                pig=make(sl,EntityType.PIG,8.5);
                cow=make(sl,EntityType.COW,11.8);
                p.getPersistentData().putInt("OobBefore",1);
                p.getPersistentData().putInt("OobAfter",1);
                p.getInventory().setItem(26,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                knife(p);
            }
            case -2 -> cut(p,cow);
            case -1 -> p.setItemInHand(MAIN_HAND,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            case 0 -> PhotoActions.begin(p,p.getMainHandItem(),false,null);
            case 1 -> {
                film=m.album.active.values().stream().filter(f->f.subjects.contains(pig.getUUID())).findFirst().orElseThrow();
                film.data.putString("Title","借你一张脸");
                check(film.data.getByteArray("Print").length==PhotoCatalog.BYTES*4,"background");
                check(cue("Lift",PhotoBlade.TARGET,0)<0,"pre-roll");
                p.connection.teleport(6.2,-60,6.5,-24,8);
                retrieve(p);
            }
            case 2 -> {
                var sheet=p.getMainHandItem();
                sheet.getItem().interactLivingEntity(sheet,p,pig,MAIN_HAND);
                check(model(pig).equals("minecraft:cow"),"paste on pig");
            }
            case 3 -> {
                p.connection.teleport(6.2,-60,6.5,13,10);
                cut(p,sheep);
            }
            case 4 -> {
                var sheet=retrieve(p);
                sheet.getItem().use(sl,p,MAIN_HAND);
                check(model(p).equals("minecraft:sheep"),"self");
            }
            case 5 -> {
                knife(p);
                p.connection.teleport(8.1,-60,6.4,-65,15);
                ConceptKnifeDispatcher.handleTraitSeverRequest(p,new SeverTraitRequestPacket(
                        OpenTraitSeverScreenPacket.MODE_BLOCK,-1,LAMP,ACTION_BLOCK_TRAIT,BlockMechanicManager.BLOCK_LIGHT,"light",0));
            }
            case 6 -> {
                var sheet=retrieve(p);
                p.setShiftKeyDown(true);
                try {
                    sheet.getItem().useOn(new UseOnContext(p,MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(POST),Direction.UP,POST,false)));
                } finally { p.setShiftKeyDown(false); }
                check(BlockMechanicManager.hasAnyMaskOrGraft(sl,POST),"block");
            }
            case 7 -> {
                check(film.bladeMarks.size()>=6,"missing actions "+film.bladeMarks);
                p.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
                m.seek(film,cue("Lift",PhotoBlade.TARGET,0)+8);
                m.enter(p,film,new Vec3(8.5,-60,2.4),false);
            }
            case 8 -> {
                check(m.inside(p)==film,"entry");
                p.connection.teleport(9.75+film.dx,-60,5.2+film.dz,20,6);
                m.seek(film,cue("Graft",PhotoBlade.TARGET,0)+10);
            }
            case 9 -> p.getInventory().setItem(26,ItemStack.EMPTY);
            case 10 -> p.getInventory().setItem(26,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            case 11 -> m.seek(film,cue("Graft",PhotoBlade.SELF,0)+25);
            case 12 -> {
                p.connection.teleport(10.65+film.dx,-60,3.75+film.dz,14,11);
                m.seek(film,cue("Graft",PhotoBlade.BLOCK,0)+10);
            }
            case 13 -> m.seek(film,cue("Lift",PhotoBlade.BLOCK,0)+11);
            case 14 -> { packet.putInt("Speed",-4); PhotoActions.request(p,"speed",packet); }
            case 15 -> {
                check(film.time<cue("Lift",PhotoBlade.BLOCK,0),"reverse");
                packet.putInt("Time",cue("Graft",PhotoBlade.TARGET,0)+10);
                PhotoActions.request(p,"seek",packet);
            }
            case 16 -> {
                check(model(pig).equals("minecraft:cow") && model(p).equals("minecraft:sheep"),"world changed on replay");
                m.leave(p,film);
                var paper=PhotoCatalog.paper(film.card());
                p.setItemInHand(MAIN_HAND,paper);
                PhotoActions.open(p,paper);
            }
            case 17 -> {
                m.seek(film,0);
                var file=m.album.export(film);
                var data=PhotoPort.read(file);
                var imported=new Photo(data,22);
                check(!data.getList(PhotoCues.KEY,10).toString().contains("LocalPaper") &&
                        imported.bladeMarks.keySet().equals(film.bladeMarks.keySet()),"privacy or markers");
                imported.time=cue("Graft",PhotoBlade.TARGET,0)+10;
                var eye=PhotoLens.from(imported).eye();
                var window=new CompoundTag();
                PhotoBlade.window(imported,eye,window,true);
                var wire=new java.io.ByteArrayOutputStream();
                NbtIo.write(window,new java.io.DataOutputStream(wire));
                check(!window.isEmpty(),"no paper");
                System.out.println("BLADE-FILE "+file+" blade-window-nbt="+wire.size()+" bytes="+java.nio.file.Files.size(file));
            }
        }
    }
}
