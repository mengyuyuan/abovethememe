package com.abovethememe.fabric;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.entity.DragonCarriage;
import com.abovethememe.registry.ModItems;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import com.abovethememe.client.gui.TraitSeverScreen;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** A disposable flat world on the project's isolated desktop. No live server or existing save. */
public final class FabricClientTest implements ClientModInitializer {
    // Pair mode runs two separate clients. Only this disposable integrated world
    // listens, only on loopback, and never advertises a LAN game.
    private final int port=Integer.getInteger("above.qa.port",0);
    private final boolean guest=Boolean.getBoolean("above.qa.guest");
    private final Path marker=Path.of(System.getProperty("above.qa.ready","pair.ready"));
    private boolean created,placed,joined,remoteFlight,remoteGiant;
    private int cameraTicks;
    private int ticks,phase,age;
    @Override public void onInitializeClient() {
        if(!"1".equals(System.getenv("OOB_QA_BACKGROUND"))) throw new IllegalStateException("Use tools/photo_desktop.py");
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);
        net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback.EVENT.register((gui,t)->{
            var mc=Minecraft.getInstance();
            if(mc.player==null || phase!=8) return;
            ItemStack[] items={new ItemStack(ModItems.CONCEPT_KNIFE.get()),new ItemStack(ModItems.AUTHOR_BRUSH.get()),
                    new ItemStack(ModItems.QUANTUM_EGG.get()),new ItemStack(ModItems.MEMORY_CAMERA.get()),
                    new ItemStack(ModItems.FILM_ITEM.get()),new ItemStack(ModItems.DAYUN_SPAWN_EGG.get()),
                    new ItemStack(ModItems.AIMU_TATTOO.get()),new ItemStack(ModItems.DRAGON_SPINE.get())};
            for(int i=0;i<items.length;i++) gui.renderItem(items[i],8,8+17*i);
            gui.renderTooltip(mc.font,items[(age/5)%items.length],26,44);
        });
    }
    private void next(String note) {
        System.out.println("FABRIC-QA "+phase+" "+note);
        phase++;
        age=0;
    }
    private void tick(Minecraft mc) {
        if(++ticks>2000 || age>440) {
            System.out.println("FABRIC-QA FAILED phase="+phase+" screen="+mc.screen);
            mc.stop();
            return;
        }
        if(mc.screen instanceof DisconnectedScreen) {
            System.out.println("FABRIC-QA FAILED disconnected");
            mc.stop();
            return;
        }
        if(!created) {
            if(mc.screen instanceof AccessibilityOnboardingScreen) mc.setScreen(new TitleScreen());
            if(!(mc.screen instanceof TitleScreen) || mc.getOverlay()!=null) return;
            mc.options.pauseOnLostFocus=false;
            if(guest) {
                if(port<=0 || !Files.exists(marker)) return;
                created=true;
                var ip="127.0.0.1:"+port;
                ConnectScreen.startConnecting(mc.screen,mc,ServerAddress.parseString(ip),
                        new ServerData("FabricPair",ip,/*kind*/),false/*transfer*/);
                return;
            }
            created=true;
            var settings=new LevelSettings("FabricQA",GameType.CREATIVE,false,Difficulty.PEACEFUL,true,
                    new GameRules(),WorldDataConfiguration.DEFAULT);
            mc.createWorldOpenFlows().createFreshLevel("FabricQA-"+System.currentTimeMillis(),settings,
                    new WorldOptions(4,false,false),r->r.registryOrThrow(Registries.WORLD_PRESET)
                    .getOrThrow(WorldPresets.FLAT).createWorldDimensions()/*screen*/);
            return;
        }
        if(guest) {
            observe(mc);
            return;
        }
        if(phase==10 && mc.screen instanceof TraitSeverScreen) {
            if(++age==10) shoot(mc,"concept");
            if(age>=18) {
                mc.screen.onClose();
                if(mc.screen!=null) throw new AssertionError("did not close the dissection screen");
                next("PASS");
                mc.stop();
            }
            return;
        }
        var server=mc.getSingleplayerServer();
        if(mc.player==null || mc.level==null || mc.screen!=null || server==null || mc.gameMode==null) return;
        if(port>0 && !joined) {
            joined=true;
            server.execute(()->{
                try {
                    server.setUsesAuthentication(false);
                    server.getConnection().startTcpServerListener(InetAddress.getByName("127.0.0.1"),port);
                    Files.writeString(marker,"ready");
                    System.out.println("FABRIC-QA waiting for observer");
                } catch(Exception error) { throw new IllegalStateException(error); }
            });
        }
        // Spectators stop being tracked by the pilot after the initial handshake.
        if(port>0 && !placed && mc.level.players().size()<2) return;
        ++age;
        var player=mc.player;
        if(!placed) {
            placed=true;
            var uuid=player.getUUID();
            server.execute(()->{
                var pilot=server.getPlayerList().getPlayer(uuid);
                if(pilot==null) return;
                for(var watcher:server.getPlayerList().getPlayers()) {
                    if(watcher==pilot) continue;
                    System.out.println("FABRIC-QA observer ready");
                    watcher.setGameMode(GameType.SPECTATOR);
                    watcher.teleportTo(pilot.getX(),pilot.getY()+3,pilot.getZ()+3);
                }
                pilot.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.DRAGON_SPINE.get()));
                pilot.getInventory().setChanged();
                pilot.inventoryMenu.broadcastChanges();
                pilot.serverLevel().setDayTime(1800);
            });
            return;
        }
        switch(phase) {
            case 0 -> {
                if(age>(port==0?8:36) && player.getMainHandItem().is(ModItems.DRAGON_SPINE.get())) {
                    mc.gameMode.useItem(player,InteractionHand.MAIN_HAND);
                    next("used dragon spine");
                }
            }
            case 1 -> {
                if(!SpineBody.visible(player)) return;
                mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
                KeyMapping.click(ClientSetup.DRAGON_DRIVE.getDefaultKey());
                next("synchronized health and pressed drive");
            }
            case 2 -> {
                if(!(player.getVehicle() instanceof DragonCarriage)) return;
                mc.options.keyUp.setDown(true);
                next("mounted carriage");
            }
            case 3 -> {
                player.setXRot(-15);
                if(age>=7 && age<36) player.setYRot(player.getYRot()+1.8f);
                if(age==36) shoot(mc,"flight");
                if(age==51) {
                    mc.options.keyUp.setDown(false);
                    KeyMapping.click(ClientSetup.DRAGON_DRIVE.getDefaultKey());
                    next("turned and dismounted");
                }
            }
            case 4 -> {
                if(player.isPassenger() || age<14) return;
                player.setXRot(-7);
                KeyMapping.click(ClientSetup.DRAGON_NINE.getDefaultKey());
                next("invoked nine");
            }
            case 5 -> {
                if(age==72) shoot(mc,"ritual");
                if(SpineBody.giant(player)) next("giant");
            }
            case 6 -> {
                if(age==15) shoot(mc,"body");
                if(age==27) {
                    KeyMapping.click(ClientSetup.DRAGON_NINE.getDefaultKey());
                    next("cancel");
                }
            }
            case 7 -> {
                if(age>12 && !SpineBody.giant(player)) {
                    next("view items");
                }
            }
            case 8 -> {
                if(age==3) shoot(mc,"items");
                if(age>43) {
                    var uuid=player.getUUID();
                    server.execute(()->{
                        var pilot=server.getPlayerList().getPlayer(uuid);
                        if(pilot!=null) {
                            pilot.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
                            pilot.inventoryMenu.broadcastChanges();
                        }
                    });
                    next("equipped concept knife");
                }
            }
            case 9 -> {
                if(player.getMainHandItem().is(ModItems.CONCEPT_KNIFE.get())) {
                    // X also has a vanilla hotbar binding. Send the real press to
                    // the window handler, not just the last mapping's click counter.
                    long window=mc.getWindow().getWindow();
                    int key=ClientSetup.KEY_OPEN_DISSECT_PANEL.getDefaultKey().getValue();
                    mc.keyboardHandler.keyPress(window,key,0,1,0);
                    mc.keyboardHandler.keyPress(window,key,0,0,0);
                    next("requested dissection");
                }
            }
        }
    }
    private void observe(Minecraft mc) {
        if(mc.player==null || mc.level==null || mc.screen!=null) return;
        var pilot=mc.level.players().stream().filter(p->p!=mc.player).findFirst().orElse(null);
        if(pilot==null || !SpineBody.visible(pilot)) return;
        mc.options.hideGui=true;
        if(mc.player.isSpectator()) {
            // Film as a separate observer, outside the carriage's formation.
            var cart=pilot.getVehicle() instanceof DragonCarriage;
            var focus=pilot.position().add(0,cart?1:1.7,0);
            if(cart) focus=focus.add(net.minecraft.world.phys.Vec3.directionFromRotation(0,pilot.getVehicle().getYRot()).scale(7.9));
            var eye=focus.add(cart?9:4,cart?7:2,cart?16:8);
            var step=eye.subtract(mc.player.getEyePosition());
            if(step.length()>2) eye=mc.player.getEyePosition().add(step.normalize().scale(2));
            var look=focus.subtract(eye);
            mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.player.moveTo(eye.x,eye.y-mc.player.getEyeHeight(),eye.z,
                    (float)Math.toDegrees(Math.atan2(-look.x,look.z)),
                    (float)Math.toDegrees(Math.atan2(-look.y,look.horizontalDistance())));
        }
        if(pilot.getVehicle() instanceof DragonCarriage && ++cameraTicks==32) {
            remoteFlight=true;
            shoot(mc,"remote-flight");
            System.out.println("FABRIC-QA observer mounted pilot");
        }
        if(SpineBody.giant(pilot)) {
            if(!remoteGiant) shoot(mc,"remote-giant");
            remoteGiant=true;
        } else if(remoteGiant) {
            System.out.println("FABRIC-QA observer "+(remoteFlight?"PASS":"FAILED no carriage"));
            mc.stop();
        }
    }
    private static void shoot(Minecraft mc,String name) {
        Screenshot.grab(mc.gameDirectory,"fabric-"+name+".png",mc.getMainRenderTarget(),
                c->System.out.println("FABRIC-QA "+c.getString()));
    }
}
