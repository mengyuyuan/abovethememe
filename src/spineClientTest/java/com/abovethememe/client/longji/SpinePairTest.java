package com.abovethememe.client.longji;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.entity.SpineProjection;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.minecraft.MinecraftProfileTexture;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.net.InetAddress;
import java.nio.file.Files;
import java.util.*;

import static com.abovethememe.core.longji.SpineForm.*;

/** Two isolated dev clients, two normal item uses and four real key packets. Never included in production. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class SpinePairTest {
    private static final boolean guest="guest".equals(System.getProperty("oob.spineRole"));
    private static final int port=Integer.parseInt(System.getenv().getOrDefault("OOB_SPINE_PORT","45939"));
    private static final Map<PlayerInfo,Boolean> skins=new WeakHashMap<>();
    private static final Set<String> saved=new HashSet<>();
    private static boolean started,joining,entered,offered;
    private static volatile boolean done;
    private static int clientTicks,wait,first=-1,epoch=-1,part,at,lastShot=-1,verified;
    private static final boolean reel="1".equals(System.getenv("OOB_SPINE_REEL"));
    private static final String WORLD="SpinePairQA";

    @SubscribeEvent public static void tick(TickEvent.ClientTickEvent event) throws Exception {
        var mc=Minecraft.getInstance();
        if(event.phase!=TickEvent.Phase.END || mc.getOverlay()!=null) return;
        if(++clientTicks>2900 || done) {
            if(!done) System.out.println("SPINE-PAIR TIMEOUT");
            mc.stop();
            return;
        }
        if(!started) {
            if(mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if(!(mc.screen instanceof TitleScreen)) return;
            started=true;
            mc.options.pauseOnLostFocus=false;
            if(!guest) {
                var settings=new LevelSettings(WORLD,GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                        new GameRules(),WorldDataConfiguration.DEFAULT);
                mc.createWorldOpenFlows().createFreshLevel(WORLD+"-"+System.currentTimeMillis(),settings,
                        new WorldOptions(4,false,false),
                        r->r.registryOrThrow(Registries.WORLD_PRESET).getOrThrow(WorldPresets.FLAT).createWorldDimensions());
                return;
            }
        }
        if(guest) {
            if(mc.screen instanceof DisconnectedScreen) {
                if(entered) { done=true; return; }
                if(++wait<60) return;
                wait=0;
                joining=false;
                mc.setScreen(new TitleScreen());
            }
            if(!joining && mc.screen instanceof TitleScreen) {
                joining=true;
                var ip="127.0.0.1:"+port;
                ConnectScreen.startConnecting(mc.screen,mc,ServerAddress.parseString(ip),new ServerData(WORLD,ip,true),false);
            }
        }
        if(mc.player==null || mc.level==null || mc.screen!=null) return;
        entered=true;
        mc.options.hideGui=mc.player.isSpectator();
        for(var p:mc.level.players()) {
            PlayerInfo info=mc.getConnection().getPlayerInfo(p.getUUID());
            if(info!=null && !skins.containsKey(info)) preload(mc,info);
        }
        if(!guest) {
            var server=mc.getSingleplayerServer();
            if(server!=null) {
                UUID host=mc.player.getUUID();
                server.execute(()->host(server,host));
            }
        }
        if(!mc.player.isSpectator() && first<0 && mc.player.getMainHandItem().is(ModItems.DRAGON_SPINE.get())) {
            first=clientTicks;
            mc.gameMode.useItem(mc.player,InteractionHand.MAIN_HAND);
            System.out.println("SPINE-PAIR used item");
        }
        if(!guest && first>=0 && clientTicks-first>350 && !offered
                && mc.player.getMainHandItem().is(ModItems.DRAGON_SPINE.get())) {
            for(var friend:mc.level.players()) if(friend!=mc.player && !friend.isSpectator()
                    && friend.distanceTo(mc.player)<3) {
                offered=true;
                mc.gameMode.interact(mc.player,friend,InteractionHand.MAIN_HAND);
                System.out.println("SPINE-PAIR offered second spine via direct interaction");
                break;
            }
        }
        if(guest && first<0 && SpineBody.visible(mc.player)) {
            first=clientTicks;
            System.out.println("SPINE-PAIR received from host, hand empty="+mc.player.getMainHandItem().isEmpty());
        }
        int t=clientTicks-first;
        if(first>=0 && !mc.player.isSpectator() && (t==44 || t==104)) {
            System.out.println("SPINE-PAIR key "+t+" synced="+SpineBody.visible(mc.player));
            KeyMapping.click((t==44?ClientSetup.DRAGON_RUSH:ClientSetup.DRAGON_NINE).getKey());
        }
    }

    /** Optional local skin fixtures, using the ordinary client PlayerInfo cache in a development run. */
    @SuppressWarnings("unchecked")
    private static void preload(Minecraft mc,PlayerInfo info) throws Exception {
        skins.put(info,true);
        boolean slim=info.getProfile().getName().equals("SpineGuest");
        var image=mc.gameDirectory.toPath().toAbsolutePath().resolve("../"+(slim?"slim":"classic")+".png");
        if(!Files.isRegularFile(image)) return;
        try(var input=Files.newInputStream(image)) {
            var id=mc.getTextureManager().register("test/"+info.getProfile().getName().toLowerCase(Locale.ROOT),
                    new DynamicTexture(NativeImage.read(input)));
            var pending=PlayerInfo.class.getDeclaredField("pendingTextures");
            pending.setAccessible(true);
            pending.setBoolean(info,true);
            var textures=PlayerInfo.class.getDeclaredField("textureLocations");
            textures.setAccessible(true);
            ((Map<MinecraftProfileTexture.Type,ResourceLocation>)textures.get(info)).put(MinecraftProfileTexture.Type.SKIN,id);
            var model=PlayerInfo.class.getDeclaredField("skinModel");
            model.setAccessible(true);
            model.set(info,slim?"slim":"default");
            System.out.println("SPINE-PAIR skin "+id+" "+info.getModelName());
        }
    }

    private static void host(MinecraftServer server,UUID id) {
        if(done || !WORLD.equals(server.getWorldData().getLevelName())) return;
        var level=server.overworld();
        int now=server.getTickCount();
        var a=server.getPlayerList().getPlayer(id);
        if(a==null) return;
        if(part==0) {
            try {
                server.setUsesAuthentication(false);
                server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"),port);
            } catch(Exception e) { throw new IllegalStateException(e); }
            System.out.println("SPINE-PAIR listening "+port);
            part=1;
            stage(level);
            return;
        }
        var b=server.getPlayerList().getPlayerByName("SpineGuest");
        if(b==null) return;
        if(part==1 || part==4) {
            var actor=part==1?a:b;
            var viewer=part==1?b:a;
            if(part==4) {
                viewer.setGameMode(GameType.SURVIVAL);
                viewer.connection.teleport(.5,-60,2.5,180,0);
            } else {
                viewer.setGameMode(GameType.SPECTATOR);
                viewer.connection.teleport(.5,-59.65,8.75,180,-14);
            }
            actor.setGameMode(GameType.SURVIVAL);
            actor.connection.teleport(.5,-60,.5,0,0);
            actor.setYHeadRot(0);
            actor.setYBodyRot(0);
            for(int i=0;i<4;i++) {
                var target=EntityType.COW.create(level);
                if(target==null) continue;
                target.setNoAi(true);
                target.moveTo(-2.5+i*2,-60,16+(i%2),180,0);
                level.addFreshEntity(target);
            }
            at=now;
            part++;
        }
        if((part==2 || part==5) && now-at>=55) {
            a.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.DRAGON_SPINE.get()));
            at=now;
            part++;
            System.out.println("SPINE-PAIR armed host for phase "+part);
        } else if(part==3 || part==6) {
            var actor=part==3?a:b;
            if(part==6 && !a.isSpectator() && SpineBody.active(b)) {
                System.out.println("SPINE-PAIR gift accepted empty="+a.getMainHandItem().isEmpty());
                a.setGameMode(GameType.SPECTATOR);
                a.connection.teleport(.5,-59.65,8.75,180,-14);
            }
            if(actor.getVehicle() instanceof SpineProjection seat && seat.age()==GRASP && epoch!=now) {
                epoch=now;
                System.out.println("SPINE-PAIR server "+actor.getScoreboardName()+" mounted max="+actor.getMaxHealth());
            }
            if(now-at>=348) {
                if(SpineBody.charged(actor) && !actor.isPassenger() && actor.getMaxHealth()==48) verified++;
                System.out.println("SPINE-PAIR release "+actor.getScoreboardName()+" active="+SpineBody.charged(actor)
                        +" dismounted="+!actor.isPassenger());
                if(part==6) {
                    done=true;
                    System.out.println(verified==2?"SPINE-PAIR FINISHED":"SPINE-PAIR FAILED");
                } else part++;
            }
        }
    }

    private static void stage(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,level.getServer());
        level.setDayTime(12725);
        for(int x=-22;x<=22;x++) for(int z=-20;z<=31;z++) {
            double r=Math.hypot(x,z);
            var block=(x%6==0 || z%6==0)?Blocks.DEEPSLATE_TILES:Blocks.POLISHED_BLACKSTONE_BRICKS;
            if(Math.abs(r-7.5)<.4 || Math.abs(r-16.5)<.4) block=Blocks.WAXED_OXIDIZED_COPPER;
            if(Math.abs(r-8.5)<.41 && (x%4==0 || z%4==0)) block=Blocks.GILDED_BLACKSTONE;
            if(x%9==0 && z%9==0 && r>4) block=Blocks.OCHRE_FROGLIGHT;
            level.setBlock(new BlockPos(x,-61,z),block.defaultBlockState(),2);
            if(Math.abs(x)==14 && z%7==0 || z==-14 && x%7==0) {
                for(int h=0;h<8;h++) {
                    var column=switch(h) {
                        case 1,5 -> Blocks.CUT_COPPER;
                        case 6 -> Blocks.OCHRE_FROGLIGHT;
                        case 0,7 -> Blocks.CHISELED_POLISHED_BLACKSTONE;
                        default -> Blocks.POLISHED_BASALT;
                    };
                    level.setBlock(new BlockPos(x,-60+h,z),column.defaultBlockState(),2);
                }
            }
        }
    }

    @SubscribeEvent public static void proof(TickEvent.RenderTickEvent event) {
        if(event.phase!=TickEvent.Phase.END || !entered || done) return;
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || mc.screen!=null) return;
        for(var p:mc.level.players()) {
            var cast=SpineLens.find(p);
            if(cast==null || cast.form()==STOMP) continue;
            int age=(int)cast.age();
            String key=(p==mc.player?"self":"other")+"-"+cast.form()+"-";
            int[] frames=cast.form()==FUSE ? new int[]{21,29} : cast.form()==DRAGON ? new int[]{13,23,28}
                    : new int[]{20,49,78,118,137,149,174};
            for(int t:frames) if(age>=t && age<=t+2 && saved.add(key+t)) {
                System.out.println("SPINE-PAIR view "+key+t+" "+p.getGameProfile().getName()+" "
                        +p.getModelName()+" "+p.getSkinTextureLocation()+" max="+p.getMaxHealth());
                Screenshot.grab(mc.gameDirectory,key+t+".png",mc.getMainRenderTarget(),m->{});
            }
        }
        if(reel && !guest && first>=0) {
            int frame=(int)Math.floor((clientTicks-first+event.renderTickTime)*1.5);
            if(frame>lastShot && frame<494) {
                lastShot=frame;
                Screenshot.grab(mc.gameDirectory,String.format(Locale.ROOT,"frame-%04d.png",frame),
                        mc.getMainRenderTarget(),m->{});
            }
        }
    }
}
