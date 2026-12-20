package com.abovethememe.client.longji;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.core.longji.SpineDuel;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import com.abovethememe.entity.SpineProjection;
import com.abovethememe.registry.ModItems;
import com.abovethememe.registry.ModEffects;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.Items;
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

/** Two isolated dev clients, an implant, a gift, two transformations, melee swings and toggle-off. Never included in production. */
@Mod.EventBusSubscriber(modid="abovethememe",value=Dist.CLIENT)
public final class SpinePairTest {
    private static final boolean guest="guest".equals(System.getProperty("oob.spineRole"));
    private static final int port=Integer.parseInt(System.getenv().getOrDefault("OOB_SPINE_PORT","45939"));
    private static final Map<PlayerInfo,Boolean> skins=new WeakHashMap<>();
    private static final Set<String> saved=new HashSet<>();
    private static boolean started,joining,entered,offered;
    private static volatile boolean done;
    private static int clientTicks,wait,first=-1,epoch=-1,part,at,lastShot=-1,verified;
    private static int battle,observed,startedAt=-1,finishAt=-1,witnessStart=-1,ownStart=-1;
    private static Cow dummy;
    private static final boolean duel="1".equals(System.getenv("OOB_SPINE_DUEL"));
    private static WitherBoss wither;
    private static boolean challenged,hit,playerMarked,wasMarked,moved,retaliated,arrow;
    private static boolean large;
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
        if(InchPairTest.ENABLED) {
            InchPairTest.client(mc,guest);
            return;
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
        if(duel) {
            if(ownStart<0 && mc.level.players().stream().anyMatch(SpineBody::giant)) ownStart=clientTicks;
            if(ownStart>=0) duelInput(mc,clientTicks-ownStart);
            return;
        }
        if(SpineBody.giant(mc.player) && !mc.player.isSpectator()) {
            battle++;
            if(ownStart<0) ownStart=clientTicks;
            if(battle==14) System.out.println("SPINE-PAIR first person height="+mc.player.getBbHeight()
                    +" eye="+mc.player.getEyeHeight()+" effect="+mc.player.hasEffect(ModEffects.MINDLESS.get()));
            if(battle==28 || battle==48) {
                net.minecraftforge.common.ForgeHooks.onEmptyLeftClick(mc.player);
                mc.player.swing(InteractionHand.MAIN_HAND);
            }
            if(battle==82) {
                for(var e:mc.level.entitiesForRendering()) if(e instanceof Cow cow && mc.player.distanceTo(cow)<4) {
                    mc.gameMode.attack(mc.player,cow);
                    mc.player.swing(InteractionHand.MAIN_HAND);
                    System.out.println("SPINE-PAIR melee input");
                    break;
                }
            }
            if(battle==101) bow(mc,"giant");
            if(battle==110) KeyMapping.click(ClientSetup.DRAGON_NINE.getKey());
        } else if(ownStart>=0 && !mc.player.isSpectator()) {
            int time=clientTicks-ownStart;
            if(time==114) {
                System.out.println("SPINE-PAIR back to normal height="+mc.player.getBbHeight()
                        +" effect="+mc.player.hasEffect(ModEffects.MINDLESS.get()));
                bow(mc,"normal");
            }
            if(time==133 && mc.player.isUsingItem()) mc.gameMode.releaseUsingItem(mc.player);
        }
        if(mc.player.isSpectator() && mc.level.players().stream().anyMatch(p->p!=mc.player && SpineBody.giant(p))) {
            observed++;
            if(witnessStart<0) witnessStart=clientTicks;
        }
    }

    private static void bow(Minecraft mc,String state) {
        if(mc.player.getOffhandItem().is(Items.BOW)) {
            var result=mc.gameMode.useItem(mc.player,InteractionHand.OFF_HAND);
            System.out.println("SPINE-PAIR bow "+state+" result="+result+" using="+mc.player.isUsingItem());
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
        if(InchPairTest.ENABLED) {
            done=InchPairTest.server(level,a,b,now);
            return;
        }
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
            var viewer=part==3?b:a;
            if(SpineBody.giant(actor) && startedAt<0) {
                startedAt=now;
                large=SpineBody.charged(actor) && actor.getMaxHealth()==48 && !actor.isPassenger()
                        && actor.getBbHeight()>3.2f && actor.hasEffect(ModEffects.MINDLESS.get());
                System.out.println("SPINE-PAIR release "+actor.getScoreboardName()+" giant="+large+" height="+actor.getBbHeight());
                viewer.connection.teleport(.5,-59.64,7.2,180,-1);
            }
            if(duel && startedAt>=0) {
                duelScene(level,actor,viewer,now-startedAt);
                return;
            }
            if(startedAt>=0) {
                if(now-startedAt>=20 && epoch<startedAt) {
                    epoch=now;
                    viewer.connection.teleport(-6.15,-59.58,5.7,-123,0);
                }
                if(now-startedAt>=58 && dummy==null) {
                    dummy=EntityType.COW.create(level);
                    dummy.setNoAi(true);
                    dummy.moveTo(.5,-60,3.65,180,0);
                    level.addFreshEntity(dummy);
                    actor.connection.teleport(.5,-60,.5,0,32);
                }
                if(now-startedAt>=92 && epoch<startedAt+92) {
                    epoch=now;
                    actor.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.BOW));
                    actor.getInventory().add(new ItemStack(Items.ARROW,3));
                    actor.connection.teleport(.5,-60,.5,0,0);
                }
                if(!SpineBody.giant(actor) && finishAt<0) finishAt=now;
            }
            if(finishAt>=0 && now-finishAt>=36 || now-at>=525) {
                boolean normal=large && dummy!=null && !dummy.isAlive() && !SpineBody.charged(actor)
                        && !actor.hasEffect(ModEffects.MINDLESS.get()) && actor.getMaxHealth()==30
                        && Math.abs(actor.getBbHeight()-1.8)<.01;
                if(normal) verified++;
                System.out.println("SPINE-PAIR toggled "+actor.getScoreboardName()+" normal="+normal
                        +" height="+actor.getBbHeight()+" targetDown="+(dummy!=null && !dummy.isAlive()));
                if(dummy!=null) dummy.discard();
                dummy=null;
                finishAt=startedAt=-1;
                large=false;
                if(part==6) {
                    done=true;
                    System.out.println(verified==2?"SPINE-PAIR FINISHED":"SPINE-PAIR FAILED");
                } else part++;
            }
        }
    }

    // Opt-in two-client gaze test. All actions use client controls or ordinary player movement.
    private static void duelInput(Minecraft mc,int t) {
        if(guest) {
            if(!wasMarked && SpineDuel.marked(mc.player)) {
                wasMarked=true;
                System.out.println("SPINE-DUEL client marked");
                bow(mc,"challenged");
                mc.options.keyUp.setDown(true);
            } else if(wasMarked && !SpineDuel.marked(mc.player) && saved.add("restored")) {
                System.out.println("SPINE-DUEL client released");
                mc.options.keyUse.setDown(true);
                bow(mc,"restored");
            }
            if(t>=138) mc.options.keyUp.setDown(false);
            if(t==156) for(var player:mc.level.players()) if(player!=mc.player && SpineBody.giant(player)) {
                mc.gameMode.attack(mc.player,player);
                mc.player.swing(InteractionHand.MAIN_HAND);
                System.out.println("SPINE-DUEL melee response distance="+mc.player.distanceTo(player));
            }
            if(t>=210) mc.options.keyUse.setDown(false);
            return;
        }
        for(var entity:mc.level.entitiesForRendering()) {
            if(!(entity instanceof WitherBoss boss)) continue;
            var delta=boss.getBoundingBox().getCenter().subtract(mc.player.getEyePosition());
            if(delta.horizontalDistanceSqr()>.16) {
                mc.player.setYRot((float)Math.toDegrees(Math.atan2(-delta.x,delta.z)));
                mc.player.setXRot((float)-Math.toDegrees(Math.atan2(delta.y,delta.horizontalDistance())));
            }
            if(t==64 || t==96 || t==119) {
                mc.gameMode.attack(mc.player,boss);
                mc.player.swing(InteractionHand.MAIN_HAND);
                System.out.println("SPINE-DUEL punch "+t+" health="+boss.getHealth()+" mark="+SpineDuel.marked(boss));
            }
        }
        if(t==183) KeyMapping.click(ClientSetup.DRAGON_NINE.getKey());
    }

    @SubscribeEvent public static void shot(net.minecraftforge.event.entity.EntityJoinLevelEvent event) {
        if(duel && !event.getLevel().isClientSide && event.getEntity() instanceof net.minecraft.world.entity.projectile.Arrow e
                && e.getOwner() instanceof ServerPlayer p && "SpineGuest".equals(p.getScoreboardName())) {
            arrow=!SpineDuel.marked(p);
            System.out.println("SPINE-DUEL arrow after release="+arrow);
        }
    }

    @SubscribeEvent public static void melee(net.minecraftforge.event.entity.living.LivingDamageEvent event) {
        if(duel && event.getSource().getDirectEntity() instanceof ServerPlayer p && SpineDuel.marked(p)
                && event.getEntity() instanceof ServerPlayer hero && SpineBody.giant(hero)) {
            retaliated=event.getAmount()>0;
            System.out.println("SPINE-DUEL melee damage="+event.getAmount());
        }
    }

    private static void duelScene(ServerLevel level,ServerPlayer actor,ServerPlayer viewer,int t) {
        if(t>=1 && epoch<startedAt) {
            epoch=startedAt;
            level.getServer().setDifficulty(Difficulty.NORMAL,true);
            level.getGameRules().getRule(GameRules.RULE_MOBGRIEFING).set(false,level.getServer());
            viewer.connection.teleport(-7.9,-58.6,5.6,-95,-10);
        }
        if(t>=13 && wither==null) {
            wither=EntityType.WITHER.create(level);
            wither.moveTo(.5,-54,9.5,180,0);
            actor.connection.teleport(.5,-60,.5,0,-28);
            level.addFreshEntity(wither);
        }
        if(wither!=null && !wither.isRemoved() && SpineDuel.marked(wither)) {
            if(!challenged) System.out.println("SPINE-DUEL selected Wither t="+t);
            challenged=true;
            hit|=wither.swinging && wither.distanceToSqr(actor)<8;
        }
        if(t>=47 && epoch<startedAt+47) {
            epoch=startedAt+47;
            viewer.connection.teleport(-4.7,-59.34,2.6,-104,1);
        }
        if(t>=129 && !wither.isRemoved()) {
            System.out.println("SPINE-DUEL close contact="+hit+" remaining hp="+wither.getHealth());
            wither.discard();
            viewer.setGameMode(GameType.SURVIVAL);
            viewer.connection.teleport(.5,-60,3.75,180,-15);
            viewer.setItemInHand(InteractionHand.OFF_HAND,new ItemStack(Items.BOW));
            viewer.getInventory().add(new ItemStack(Items.ARROW,3));
            actor.connection.teleport(.5,-60,.5,0,24);
        }
        if(SpineDuel.marked(viewer)) {
            playerMarked=true;
            moved|=viewer.getZ()<3.65;
        }
        if(t>=224) {
            boolean ok=challenged && hit && wither.getHealth()<300 && playerMarked && moved && retaliated
                    && !SpineDuel.marked(viewer) && !SpineBody.giant(actor) && arrow;
            System.out.println("SPINE-DUEL "+(ok?"FINISHED":"FAILED")+" player="+playerMarked
                    +" moved="+moved+" hitBack="+retaliated+" restoredBow="+arrow);
            done=true;
        }
    }

    private static void stage(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false,level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DOMOBSPAWNING).set(false,level.getServer());
        level.setDayTime(12725);
        int radius=InchPairTest.FLIGHT?52:22;
        for(int x=-radius;x<=radius;x++) for(int z=-radius+2;z<=radius+9;z++) {
            double r=Math.hypot(x,z);
            var block=(x%6==0 || z%6==0)?Blocks.DEEPSLATE_TILES:Blocks.POLISHED_BLACKSTONE_BRICKS;
            if(Math.abs(r-7.5)<.4 || Math.abs(r-16.5)<.4) block=Blocks.WAXED_OXIDIZED_COPPER;
            if(Math.abs(r-8.5)<.41 && (x%4==0 || z%4==0)) block=Blocks.GILDED_BLACKSTONE;
            if(x%9==0 && z%9==0 && r>4) block=Blocks.OCHRE_FROGLIGHT;
            level.setBlock(new BlockPos(x,-61,z),block.defaultBlockState(),2);
            int edge=InchPairTest.FLIGHT?45:14;
            if(Math.abs(x)==edge && z%7==0 || z==-edge && x%7==0) {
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
        if(InchPairTest.ENABLED) {
            InchPairTest.proof(mc,event.renderTickTime,reel);
            return;
        }
        if(duel && ownStart>=0) {
            int frame=(int)Math.floor((clientTicks-ownStart+event.renderTickTime)*1.5);
            if(reel && frame>lastShot && frame<318) {
                lastShot=frame;
                Screenshot.grab(mc.gameDirectory,String.format(Locale.ROOT,"duel-%04d.png",frame),
                        mc.getMainRenderTarget(),m->{});
            }
            return;
        }
        for(var e:mc.level.entitiesForRendering()) {
            if(!(e instanceof SpineProjection effect) || effect.form()!=PUNCH) continue;
            var who=mc.level.getEntity(effect.bearerId());
            if(who==null || effect.age()<2 || effect.age()>6) continue;
            String key=(who==mc.player?"self":"other")+"-fist-"+effect.getId();
            if(saved.add(key)) {
                System.out.println("SPINE-PAIR fist "+key+" age="+effect.age());
                Screenshot.grab(mc.gameDirectory,key+".png",mc.getMainRenderTarget(),m->{});
            }
        }
        for(var p:mc.level.players()) {
            boolean self=p==mc.player;
            int ageShown=self?battle:observed;
            String view=self?"self":"other";
            if(SpineBody.giant(p) && ageShown>=12 && saved.add(view+"-giant")) {
                System.out.println("SPINE-PAIR giant view "+view+" "+p.getModelName()+" height="+p.getBbHeight());
                Screenshot.grab(mc.gameDirectory,view+"-giant.png",mc.getMainRenderTarget(),m->{});
            }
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
        int start=mc.player.isSpectator()?witnessStart:ownStart;
        if(reel && guest && start>=0 && clientTicks-start<144) {
            int frame=(int)Math.floor((clientTicks-start+event.renderTickTime)*1.5);
            if(!mc.player.isSpectator()) frame+=300;
            if(frame>lastShot) {
                lastShot=frame;
                Screenshot.grab(mc.gameDirectory,String.format(Locale.ROOT,"frame-%04d.png",frame),
                        mc.getMainRenderTarget(),m->{});
            }
        }
    }
}
