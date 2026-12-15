package com.abovethememe.photo;

import com.abovethememe.registry.ModItems;
import java.net.InetAddress;
import java.util.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.*;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Two dev clients. Only compiled by -PphotoPairTest. Only ever binds the QA world to loopback. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class PhotoPairGameTest {
    private static final boolean guest="guest".equals(System.getProperty("oob.photoRole"));
    private static final int port=Integer.parseInt(System.getenv().getOrDefault("OOB_PAIR_PORT","45932"));
    private static boolean started,joining,seenInside,seenOutside;
    private static int age,delay;
    private static volatile boolean finish;
    private static volatile int phase;
    private static Photo film;
    private static UUID friend;
    private static int until;

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) {
        var mc=Minecraft.getInstance();
        if (event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        if (++age>2400 || finish) { mc.stop(); return; }
        if (!started) {
            if (mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if (!(mc.screen instanceof TitleScreen)) return;
            started=true;
            mc.options.pauseOnLostFocus=false;
            if (!guest) {
                var settings=new LevelSettings("PhotoPairQA",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,new GameRules(),WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel("PhotoPairQA-"+System.currentTimeMillis(),settings,new WorldOptions(4,false,false),
                        r -> r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
                return;
            }
        }
        if (guest) {
            if (mc.screen instanceof DisconnectedScreen) {
                if (++delay<64) return;
                delay=0;
                joining=false;
                mc.setScreen(new TitleScreen());
            }
            if (!joining && mc.screen instanceof TitleScreen) {
                joining=true;
                var ip="127.0.0.1:"+port;
                ConnectScreen.startConnecting(mc.screen,mc,ServerAddress.parseString(ip),new ServerData("PhotoQA",ip,true),false);
            }
            if (mc.level!=null && mc.player!=null && mc.screen==null) {
                if (mc.level.dimension()==Photos.STUDIO && !seenInside) {
                    seenInside=true;
                    System.out.println("PAIR-GUEST entered");
                }
                if (seenInside && mc.level.dimension()==Level.OVERWORLD && !seenOutside) {
                    System.out.println("PAIR-GUEST returned items="+mc.player.getInventory().countItem(Items.DIAMOND));
                    seenOutside=true;
                    age=2370;
                }
            }
            return;
        }
        var server=mc.getSingleplayerServer();
        if (mc.player==null || mc.screen!=null || server==null) return;
        var host=mc.player.getUUID();
        if (phase==2 && ++delay==28) Screenshot.grab(mc.gameDirectory,"pair.png",mc.getMainRenderTarget(),m->{});
        server.execute(()->host(server,host));
    }
    private static void host(MinecraftServer server,UUID host) {
        if (finish || !server.getWorldData().getLevelName().equals("PhotoPairQA")) return;
        var m=Photos.current;
        var a=server.getPlayerList().getPlayer(host);
        if (m==null || a==null) return;
        var level=server.overworld();
        int t=server.getTickCount();
        if (phase==0) {
            try {
                server.setUsesAuthentication(false);
                server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"),port);
            } catch (Exception e) { throw new IllegalStateException(e); }
            System.out.println("PAIR-READY "+port);
            phase=1;
        }
        var b=server.getPlayerList().getPlayers().stream().filter(p->!p.getUUID().equals(host)).findFirst().orElse(null);
        if (phase==1 && b!=null) {
            friend=b.getUUID();
            a.connection.teleport(10.5,-60,4.5,0,0);
            b.connection.teleport(9.5,-60,10.5,180,0);
            b.getInventory().add(new ItemStack(Items.DIAMOND,3));
            var sheep=EntityType.SHEEP.create(level);
            sheep.moveTo(12.5,-60,10.5,0,0);
            sheep.setNoAi(true);
            level.addFreshEntity(sheep);
            a.getInventory().setItem(0,new ItemStack(ModItems.MEMORY_CAMERA.get()));
            a.getInventory().selected=0;
            until=t+45;
            phase=10;
        }
        if (t<until) return;
        if (phase==10 && b!=null) {
            m.shoot(a,a.getMainHandItem(),false,null);
            film=m.inside(b);
            if (film==null) { System.out.println("PAIR-FAIL shutter"); finish=true; return; }
            System.out.println("PAIR-SHOT subjects="+film.subjects.size()+" chunks="+film.terrain.size());
            m.enter(a,film,new Vec3(10.5,-60,4.5),false);
            phase=2;
            until=t+62;
        } else if (phase==2 && b!=null) {
            System.out.println("PAIR-SHARED "+(m.inside(a)==film && m.inside(b)==film));
            var pos=film.toWorld(new BlockPos(10,-60,8));
            m.studio().setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            b.connection.teleport(pos.getX()+16.5,pos.getY(),pos.getZ()+.5,0,0);
            until=t+24;
            phase=3;
        } else if (phase==3 && b!=null) {
            boolean lost=b.getPersistentData().getBoolean(Photos.LOST);
            PhotoActions.command(a,"reset");
            boolean recovered=!b.getPersistentData().getBoolean(Photos.LOST) && m.inside(b)==film;
            boolean cleared=m.studio().getBlockState(film.toWorld(new BlockPos(10,-60,8))).isAir();
            System.out.println("PAIR-RESET lost="+lost+" found="+recovered+" clear="+cleared);
            b.connection.disconnect(Component.literal("Photo QA reconnect"));
            until=t+10;
            phase=4;
        } else if (phase==4 && b==null) {
            m.leave(a,film);
            m.release(a,film,a.position(),false);
            System.out.println("PAIR-RELEASE offline="+(server.getPlayerList().getPlayer(friend)==null));
            phase=5;
        } else if (phase==5 && b!=null) {
            until=t+15;
            phase=6;
        } else if (phase==6 && b!=null) {
            System.out.println("PAIR-FINAL same="+friend.equals(b.getUUID())+" outside="+(a.level()==level && b.level()==level)
                    +" diamonds="+b.getInventory().countItem(Items.DIAMOND)+" saved="+(m.album.get(film.id)==film));
            until=t+56;
            phase=7;
        } else if (phase==7) finish=true;
    }
}
