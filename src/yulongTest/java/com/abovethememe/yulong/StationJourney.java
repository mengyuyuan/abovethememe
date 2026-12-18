package com.abovethememe.yulong;

import com.abovethememe.capability.madubiao.MadubiaoCapabilityProvider;
import com.abovethememe.client.ClientSetup;
import com.abovethememe.client.yulong.DispatchScreen;
import com.abovethememe.item.ContainmentBoxItem;
import com.abovethememe.registry.ModBlocks;
import com.abovethememe.registry.ModItems;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.nio.file.Path;
import java.util.UUID;
import java.util.function.Consumer;

/** Opt-in, disposable single-player test. Never included in normal builds. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class StationJourney {
    private static final String NAME="Yulong-"+System.currentTimeMillis();
    private static volatile boolean failed,busy;
    private static boolean started,ended;
    private static int time,wait,search;
    private static BlockPos mark,origin;
    private static Direction out;
    private static StationWitness witness;
    private static Minecraft mc;
    private static void note(String s) { System.out.println("[YULONG] "+s); }
    private static void require(boolean ok,String what) {
        if(!ok) throw new IllegalStateException(what);
        note(what+" OK");
    }
    private static BlockPos at(int x,int y,int z) {
        return origin.above(y).relative(out,z).relative(out.getCounterClockWise(),x);
    }
    private static void move(ServerPlayer p,double x,double y,double z,double angle,double pitch) {
        var base=Vec3.atBottomCenterOf(origin);
        var side=Vec3.atLowerCornerOf(out.getCounterClockWise().getNormal());
        var pos=base.add(side.scale(x)).add(0,y,0).add(Vec3.atLowerCornerOf(out.getNormal()).scale(z));
        p.getAbilities().flying=true;
        p.onUpdateAbilities();
        p.setDeltaMovement(Vec3.ZERO);
        p.connection.teleport(pos.x,pos.y,pos.z,out.toYRot()+180+(float)angle,(float)pitch);
    }
    private static void action(ServerPlayer p,ModuleType type,BlockPos pos) {
        var l=p.serverLevel();
        var s=l.getBlockState(pos);
        require(s.is(ModBlocks.station(type)),"found "+type+" "+pos.toShortString());
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),out,pos,false);
        s.use(l,p,InteractionHand.MAIN_HAND,hit);
    }
    private static void stage(ServerPlayer p,int want) {
        var data=Xiaoshi.data(p);
        require(data!=null && data.getInt("Stage")==want,"stage "+want);
    }
    private static void start(ServerPlayer p) {
        var level=p.serverLevel();
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,p.server);
        level.setDayTime(2500);
        p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.XIAOSHI_CHIP.get()));
        p.getMainHandItem().use(level,p,InteractionHand.MAIN_HAND);
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        require(Xiaoshi.data(p)!=null,"chip installed");
        long then=System.nanoTime();
        Xiaoshi.call(p,Briefing.GUIDE);
        var j=Xiaoshi.data(p);
        require(j.contains("Target"),"located street hatch in "+(System.nanoTime()-then)/1_000_000+"ms");
        mark=BlockPos.of(j.getLong("Target"));
        note("locate "+mark.toShortString());
        p.getAbilities().flying=true;
        p.onUpdateAbilities();
        p.connection.teleport(mark.getX()+.5,119,mark.getZ()+.5,0,30);
    }
    private static BlockPos hatch,film;
    private static void find(ServerPlayer p) {
        var l=p.serverLevel();
        if(!l.hasChunkAt(mark))return;
        for(var q:BlockPos.betweenClosed(new BlockPos(mark.getX()-4,-64,mark.getZ()-4),
                new BlockPos(mark.getX()+4,315,mark.getZ()+4))){
            if(l.getBlockState(q).is(ModBlocks.station(ModuleType.HATCH))) {
                hatch=q.immutable();break;
            }
        }
        if(hatch==null)return;
        note("hatch at "+hatch.toShortString());
        out=Direction.SOUTH;
        origin=hatch;
        require(!l.getBlockState(hatch.above()).isSolid(),"lid on surface");
        move(p,.15,1.8,1.15,-6,71);
    }
    private static void enter(ServerPlayer p) {
        action(p,ModuleType.HATCH,hatch);
        require(p.level().getBlockState(hatch).getValue(BlockStateProperties.OPEN),"hatch unlocked");
        var piece=new net.minecraft.world.entity.item.ItemEntity(p.level(),hatch.getX()+.5,hatch.getY()+.8,
                hatch.getZ()+.5,new ItemStack(net.minecraft.world.item.Items.FLINT));
        piece.setNoPickUpDelay();
        p.level().addFreshEntity(piece);
    }
    private static void step(Level world,BlockPos pos,ModuleType kind,Direction front,boolean top) {
        var state=world.getBlockState(pos);
        require(state.is(ModBlocks.station(kind)) && state.getValue(BlockStateProperties.HORIZONTAL_FACING)==front,
                "placed "+kind+" facing "+front);
        var boxes=state.getCollisionShape(world,pos).toAabbs();
        double x=.5+.25*front.getStepX(),z=.5+.25*front.getStepZ();
        double y=top?.75:.25;
        require(boxes.stream().anyMatch(b->b.contains(x,y,z)) &&
                boxes.stream().noneMatch(b->b.contains(x,1-y,z)) &&
                boxes.stream().anyMatch(b->b.contains(1-x,1-y,1-z)),"solid tread, open half "+kind);
    }

    private static void visit(ServerPlayer p) {
        var l=p.serverLevel();
        require(l.dimension()==Transit.YULONG,"portal to independent dimension");
        origin=new BlockPos(0,64,0);
        out=Direction.SOUTH;
        require(l.getBlockState(at(0,1,0)).is(ModBlocks.station(ModuleType.CORE)),"generated atrium");
        step(l,at(0,1,4),ModuleType.TITANIUM_STAIR,Direction.SOUTH,false);
        step(l,at(0,15,5),ModuleType.STAIR,Direction.NORTH,true);
        require(l.getBlockState(at(0,0,12)).is(ModBlocks.station(ModuleType.INLAY)),"inlaid path");
        require(l.getBlockState(at(9,1,14)).is(ModBlocks.station(ModuleType.PLANTER)),"planter");
        for(int h=2;h<=14;h++)require(l.isEmptyBlock(at(0,h,0)),"free optical axis "+h);
        var area=new AABB(YulongCity.BED).inflate(10);
        var patients=l.getEntitiesOfClass(StationWitness.class,area,StationWitness::patient);
        require(patients.size()==1,"one D-017");
        witness=patients.get(0);
        require(!l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                new AABB(at(0,1,15)).inflate(5),e->e.getItem().is(net.minecraft.world.item.Items.FLINT)).isEmpty()
                || p.getInventory().contains(new ItemStack(net.minecraft.world.item.Items.FLINT)), "flint reached arrival deck");
        move(p,0,2,18,0,-17);
    }
    private static void proof(ServerPlayer p) {
        var q=Xiaoshi.data(p);
        require(q.contains("SHIFT"),"receipt");
        var cap=MadubiaoCapabilityProvider.get(witness).orElseThrow();
        require(!cap.hasBadge() && cap.getProgress()==0,"actual recovery");
        var snapshot=new net.minecraft.nbt.CompoundTag();
        witness.saveWithoutId(snapshot);
        var copy=(StationWitness)witness.getType().create(p.serverLevel());
        copy.load(snapshot);
        copy.tick();
        require(MadubiaoCapabilityProvider.get(copy).orElseThrow().getProgress()==0,"no reinfection on load");
        for(var job:new Briefing[]{Briefing.ECHO,Briefing.PHOTO,Briefing.BOX}) {
            var item=new ItemStack(switch(job) {
                case ECHO -> ModItems.CONCEPT_KNIFE.get();
                case PHOTO -> ModItems.LIVING_PHOTO.get();
                default -> ModItems.CONTAINMENT_BOX.get();
            });
            p.setItemInHand(InteractionHand.MAIN_HAND,item);
            Xiaoshi.call(p,Briefing.SELECT+job.ordinal());
            if(job!=Briefing.ECHO) {
                require(!q.contains(job.name()),job+" rejects blank");
                if(job==Briefing.PHOTO) item.getOrCreateTag().putUUID("Photo",UUID.randomUUID());
                else item.getOrCreateTag().putString(ContainmentBoxItem.TAG_SEALED_ANOMALY,ContainmentBoxItem.SEALED_MADUBIAO);
                Xiaoshi.call(p,Briefing.SELECT+job.ordinal());
            }
            require(q.contains(job.name()) && item.getCount()==1,job+" proof kept");
        }
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        Xiaoshi.call(p,Briefing.SELECT);
        note("ALL PASS "+q.getString("SHIFT"));
    }

    private static void onServer(Consumer<ServerPlayer> fn) {
        var server=mc.getSingleplayerServer();
        var id=mc.player.getUUID();
        busy=true;
        server.execute(()->{
            try {
                var player=server.getPlayerList().getPlayer(id);
                if(!server.getWorldData().getLevelName().equals(NAME)) throw new IllegalStateException("Not the test world");
                fn.accept(player);
            } catch(Throwable e) {
                e.printStackTrace();failed=true;
            } finally {busy=false;}
        });
    }
    private static void capture(String name) throws Exception {
        try(var img=Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            img.writeToFile(Path.of(name+".png"));
            note("saved "+name);
        }
    }
    private static void finish() {
        ended=true;
        mc.stop();
    }
    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent tick) {
        if (tick.phase!=TickEvent.Phase.END || ended) return;
        mc=Minecraft.getInstance();
        if (failed || ++wait>5200) {note("FAILED at "+time);finish();return;}
        try {
            if(mc.getOverlay()!=null)return;
            if(!started) {
                if(mc.screen instanceof AccessibilityOnboardingScreen)mc.setScreen(new TitleScreen());
                if(!(mc.screen instanceof TitleScreen))return;
                require("1".equals(System.getenv("OOB_QA_BACKGROUND")),"private desktop");
                started=true;
                mc.options.pauseOnLostFocus=false;
                var s=new LevelSettings(NAME,GameType.CREATIVE,false,Difficulty.NORMAL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(NAME,s,new WorldOptions(425,true,false),
                        r->r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.NORMAL).createWorldDimensions());
                return;
            }
            if(busy||mc.getSingleplayerServer()==null||mc.player==null||mc.level==null)return;
            if(mc.screen!=null&&!(mc.screen instanceof DispatchScreen))return;
            mc.getToasts().clear();
            int t=++time;
            if(t==10)onServer(StationJourney::start);
            if(t==46 && hatch==null) {
                if(++search>20)throw new IllegalStateException("No hatch around "+mark);
                time=36;
                onServer(StationJourney::find);
                return;
            }
            if(t==50){mc.options.hideGui=true;mc.gui.getChat().clearMessages(true);}
            if(t==70)capture("manhole");
            if(t==72)onServer(StationJourney::enter);
            if(t==91)capture("membrane");
            if(t==93)onServer(p->move(p,0,.35,0,0,40));
            if(t==140)onServer(StationJourney::visit);
            if(t==213){
                capture("atrium");
                onServer(p->{
                    var crew=p.serverLevel().getEntitiesOfClass(StationWitness.class,new AABB(new BlockPos(0,65,0)).inflate(40),w->!w.patient());
                    require(!crew.isEmpty(),"staff on duty");
                    p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                });
            }
            if(t==215)onServer(p->move(p,10,6,14,-37,-7));
            if(t==236)capture("gimbal");
            if(t==237)onServer(p->move(p,2,1,9,-10,-62));
            if(t==248)capture("vault");
            if(t==249)onServer(p->move(p,-8,1,0,-90,-9));
            if(t==258){mc.options.hideGui=false;}
            if(t==262)capture("bays");
            if(t==263)onServer(p->move(p,0,1,10,0,4));
            if(t==270)onServer(p->{
                action(p,ModuleType.RECEIVER,at(0,1,6));stage(p,1);
            });
            if(t==296)capture("link");
            if(t==300)onServer(p->move(p,0,1,-20,0,0));
            if(t==329)capture("clinic");
            if(t==331)onServer(p->{
                move(p,-3,1,-23,-18,9);
                action(p,ModuleType.RECORDER,at(-4,1,-26));stage(p,2);
            });
            if(t==355)capture("reader");
            if(t==357)onServer(p->{
                move(p,3,1,-23,18,9);
                action(p,ModuleType.SCANNER,at(4,1,-26));stage(p,3);
                require(Xiaoshi.data(p).getInt("Reading")==58,"residual 58");
            });
            if(t==386)capture("scan");
            if(t==388)KeyMapping.click(ClientSetup.XIAOSHI.getKey());
            if(t==401){
                require(mc.screen instanceof DispatchScreen,"key -> server -> panel");
                capture("dispatch");
                mc.setScreen(null);
            }
            if(t==402)onServer(p->{
                move(p,0,1,-26,0,0);
                p.getAbilities().flying=false;
                p.onUpdateAbilities();
            });
            if(t==423)onServer(p->{
                require(p.level().getBlockState(at(0,1,-27)).getValue(BlockStateProperties.OPEN)
                        && p.level().getBlockState(at(1,3,-27)).getValue(BlockStateProperties.OPEN),"automatic airlock");
                move(p,0,1,-28,32,3);
            });
            if(t==447)capture("ward");
            if(t==448)onServer(p->{
                move(p,1,1,-33,108,9);
                action(p,ModuleType.MEDIC,at(4,1,-32));stage(p,4);
            });
            if(t==475)capture("recovery");
            if(t==478)onServer(p->move(p,0,1,50,180,-15));
            if(t==566){mc.options.hideGui=true;}
            if(t==574)capture("cityground");
            if(t==575)onServer(p->move(p,-11,23,45,193,1));
            if(t==599)capture("city");
            if(t==600)onServer(p->move(p,-12,44,38,168,16));
            if(t==614)capture("panorama");
            if(t==615)onServer(p->move(p,6,4,59,-16,-12));
            if(t==627)capture("ridge");
            if(t==629)onServer(p->move(p,4,2,78,193,-19));
            if(t==657)capture("plaza");
            if(t==658)onServer(p->{
                move(p,8,1,62,0,0);
                action(p,ModuleType.LIFT,at(8,0,62));
            });
            if(t==676)onServer(p->{
                require(p.getBlockY()==81,"skywalk lift");
                move(p,19,1,-7,90,0);
            });
            if(t==684)onServer(p->{
                require(Math.abs(p.getZ()+20.5)<2,"ward portal");
                move(p,19,1,7,90,0);
            });
            if(t==692)onServer(p->{
                require(Math.abs(p.getZ()-50.5)<2,"city portal");
                move(p,0,1,106,0,0);
            });
            if(t==700)onServer(p->{
                require(Math.abs(p.getZ()-16.5)<2,"atrium portal");
                move(p,-19,1,-7,-90,0);
            });
            if(t==708)onServer(p->{
                require(p.getBlockY()==81,"skywalk portal");
                move(p,-19,1,7,-90,0);
            });
            if(t==747)onServer(p->{
                require(p.level().dimension()==Level.OVERWORLD && p.position().distanceTo(Vec3.atCenterOf(hatch))<6,"individual return");
                Xiaoshi.call(p,Briefing.TRANSIT);
                var feet=p.blockPosition();
                for(var at:BlockPos.betweenClosed(feet.offset(-4,-1,-4),feet.offset(4,1,4)))
                    if(p.level().getBlockState(at).is(ModBlocks.station(ModuleType.FILM)))film=at.immutable();
                require(film!=null,"deploy temporary portal");
                p.connection.teleport(film.getX()+.5,film.getY()+.03,film.getZ()+.5,180,0);
            });
            if(t==808){mc.options.hideGui=false;onServer(p->{
                require(p.level().dimension()==Transit.YULONG,"temporary access");
                var patients=p.serverLevel().getEntitiesOfClass(StationWitness.class,new AABB(YulongCity.BED).inflate(10),StationWitness::patient);
                require(patients.size()==1,"one patient after second entry");
                witness=patients.get(0);
                proof(p);
            });}
            if(t==827){
                capture("receipts");mc.setScreen(null);
                onServer(p->Xiaoshi.call(p,Briefing.TRANSIT));
            }
            if(t==856)onServer(p->{
                require(p.level().dimension()==Level.OVERWORLD && p.position().distanceTo(Vec3.atCenterOf(film))<6,"return from panel");
                note("JOURNEY COMPLETE");
            });
            if(t==861)finish();
        } catch(Throwable err){err.printStackTrace();failed=true;}
    }
}
