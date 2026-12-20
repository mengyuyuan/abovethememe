package com.abovethememe.client.gui;

import com.abovethememe.capability.flat2d.Flat2dCapabilityProvider;
import com.abovethememe.capability.sever.ISeveredCapability;
import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.PlayerBlockCaptivityManager;
import com.abovethememe.registry.ModItems;
import com.abovethememe.yulong.FieldLog;
import com.abovethememe.yulong.FieldProbe;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;

import java.util.UUID;
import static com.abovethememe.client.gui.ThreadJourney.*;

/** Runs in a throwaway world on the private desktop. The only injected states are QA fixtures. */
final class FieldJourney {
    static final boolean active=Boolean.getBoolean("weave.field");
    static volatile boolean placed;
    private static volatile String result="";
    private static int tick;
    private static boolean waved;
    private static volatile boolean embodied;
    private static final class Fragments extends net.minecraft.client.gui.screens.Screen {
        private final com.abovethememe.photo.ThreadGlass glass=new com.abovethememe.photo.ThreadGlass();
        Fragments() { super(net.minecraft.network.chat.Component.literal("glass QA")); }
        @Override public void render(net.minecraft.client.gui.GuiGraphics g,int mx,int my,float dt) {
            glass.refract(width*.4f,height*.4f);
            glass.glimpse(width*.53f,height*.62f);
            glass.before(g,width*.5f,height*.5f,ThreadCanvas.clock());
        }
        @Override public void removed() { glass.close();super.removed(); }
        @Override public boolean isPauseScreen() { return false; }
    }
    private static final String NOTE="我把声音还给了那头牛。第二声是从哪来的？";

    private static final UUID SNAP=UUID.randomUUID();
    private static volatile boolean pinned,unclipped;

    // A test-only card from the private, disposable singleplayer world. The real
    // slot click must send only its UUID to the player's file, never its pixels.
    private static void card(Minecraft mc,MinecraftServer server,UUID uuid) {
        var tag=new net.minecraft.nbt.CompoundTag();
        tag.putUUID("Id",SNAP);
        tag.putString("Title","临时观测点");
        tag.putString("Author",mc.player.getGameProfile().getName());
        var pixels=new byte[128*72*2];
        try(var src=net.minecraft.client.Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            for(int i=0;i<128*72;i++) {
                int color=src.getPixelRGBA((i%128)*src.getWidth()/128,(i/128)*src.getHeight()/72);
                int packed=((color&248)<<8)|((color>>5)&2016)|((color>>19)&31);
                pixels[2*i]=(byte)(packed>>8);
                pixels[2*i+1]=(byte)packed;
            }
        }
        tag.putByteArray("Cover",pixels);
        server.execute(()->com.abovethememe.network.ModNetwork.sendToPlayer(server.getPlayerList().getPlayer(uuid),
                new com.abovethememe.network.PhotoPacket("card",tag)));
    }

    static void place(ServerPlayer p,BlockPos origin) {
        p.serverLevel().getGameRules().getRule(GameRules.RULE_ANNOUNCE_ADVANCEMENTS).set(false,p.getServer());
        p.setGameMode(GameType.SURVIVAL);
        p.connection.teleport(origin.getX()+.5,origin.getY(),origin.getZ()+.5,0,6);
        p.getInventory().setItem(0,new ItemStack(ModItems.OOB_ARCHIVE_BOOK.get()));
        p.getInventory().setItem(1,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        p.getInventory().setItem(2,new ItemStack(ModItems.QUANTUM_EGG.get()));
        p.getInventory().setItem(6,new ItemStack(ModItems.MEMORY_CAMERA.get()));
        p.getInventory().setItem(8,new ItemStack(ModItems.AUTHOR_BRUSH.get()));
        FieldLog.seam(p,false);
        FieldLog.seam(p,true);
        placed=true;
    }

    static boolean run(Minecraft mc,MinecraftServer server,UUID uuid) throws Exception {
        if(!placed || tick==0 && mc.screen!=null) return false;
        tick++;
        int w=mc.getWindow().getGuiScaledWidth(),h=mc.getWindow().getGuiScaledHeight();
        int pad=Math.max(4,Math.min(22,Math.min(w,h)/20)), right=w-pad,bottom=h-pad;
        if(tick<36) { mc.getToasts().clear(); mc.gui.getChat().clearMessages(false); }
        if(tick==46) mc.setScreen(new OobArchiveScreen("concept_knife",null));
        if(tick==59) {
            capture("book");
            check(mc.screen.mouseClicked(right-23,pad+88,0),"field tab");
        }
        if(tick==71) {
            capture("record");
            check(mc.screen.mouseClicked(right-44,bottom-9,0) && mc.screen instanceof HandoverScreen,"write");
            ((EditBox)mc.screen.getFocused()).setValue(NOTE);
        }
        if(tick==78) {
            capture("handover");
            check(mc.screen.mouseClicked(w/2+109,h/2+38,0),"send");
        }
        if(tick==95) {
            check(mc.screen instanceof OobArchiveScreen,"return on acknowledgement");
            capture("receipt");
            server.execute(()->result=FieldProbe.read(server.overworld(),NOTE));
            check(mc.screen.mouseClicked(right-174,bottom-9,0) && mc.screen==null,"project from file");
        }
        if(tick==120) {
            capture("exhibit");
            check(result.equals("ok"),"local notes "+result);
            mc.setScreen(new OobArchiveScreen("impostor",null));
        }
        if(tick==130) {
            check(mc.screen.mouseClicked(right-23,pad+88,0),"mimic field");
        }
        if(tick==143) {
            capture("redaction");
            check(mc.screen.mouseClicked(right-174,bottom-9,0) && mc.screen==null,"exhibit subject");
        }
        if(tick==180) {
            capture("shadow");
            mc.setScreen(new Fragments());
        }
        if(tick==218) {
            capture("glass");
            mc.setScreen(null);
        }
        if(tick==224) card(mc,server,uuid);
        if(tick==238) mc.setScreen(new OobArchiveScreen("memory_camera",null));
        if(tick==248) check(mc.screen.mouseClicked(right-23,pad+88,0),"camera field");
        if(tick==258 || tick==280) {
            int side=Math.max(78,Math.min(156,(w-pad*2)/4));
            check(mc.screen.mouseClicked(pad+side+45,pad+205,1),"photo click");
        }
        if(tick==267) server.execute(()->pinned=FieldProbe.pinned(server.getPlayerList().getPlayer(uuid),SNAP));
        if(tick==276) {
            check(pinned,"server stored photo id");
            capture("pinned");
        }
        if(tick==290) server.execute(()->unclipped=FieldProbe.pinned(server.getPlayerList().getPlayer(uuid),null));
        if(tick==300) {
            check(unclipped,"photo removed from file");
            mc.setScreen(null);
        }
        if(tick==305) {
            var cap=SeveredCapabilityProvider.get(mc.player).orElseThrow(AssertionError::new);
            cap.addBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL,400);
            cap.addBorrowedBlockSpecial("fluid_flow_water","minecraft:water");
        }
        if(tick>306 && tick<326) {
            for(int i=0;i<9;i++)
                waved|=AnomalyHud.offset(w/2-90+8*i,true)!=0;
        }
        if(tick==325) {
            capture("liquid");
            check(waved,"liquid hearts");
            var cap=SeveredCapabilityProvider.get(mc.player).orElseThrow(AssertionError::new);
            cap.removeBorrowedBlockSpecial("fluid_flow_water");
            cap.removeBorrowedTrait(ISeveredCapability.TRAIT_BLOCK_SPECIAL);
            cap.setEntityMineProgress(.8f);
        }
        if(tick==341) {
            capture("fracture");
            var cap=SeveredCapabilityProvider.get(mc.player).orElseThrow(AssertionError::new);
            cap.setEntityMineProgress(0);
            cap.addSeveredKey(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID);
        }
        if(tick==356) {
            capture("bucket");
            var cap=SeveredCapabilityProvider.get(mc.player).orElseThrow(AssertionError::new);
            cap.getSeveredKeys().remove(PlayerBlockCaptivityManager.KEY_BUCKETED_LIQUID);
            var flat=Flat2dCapabilityProvider.get(mc.player).orElseThrow(AssertionError::new);
            flat.set2d(true);
            flat.setWetTicks(100);
        }
        if(tick==370) {
            capture("wet");
            Flat2dCapabilityProvider.get(mc.player).orElseThrow(AssertionError::new).set2d(false);
            server.execute(()->{
                var p=server.getPlayerList().getPlayer(uuid);
                var spine=new ItemStack(ModItems.DRAGON_SPINE.get());
                if(com.abovethememe.core.longji.SpineBody.fuse(p,spine))
                    embodied=com.abovethememe.core.longji.DragonSpine.cast(p,
                            com.abovethememe.core.longji.SpineForm.NINE,p.getLookAngle());
            });
        }
        if(tick==410) check(embodied,"nine-body ritual");
        if(tick==454) capture("rings");
        if(tick==513) {
            capture("nine");
            System.out.println("FIELD TEST PASS: submitted, reloaded, scoped, pinned and unclipped, two projections, heart motion, HUD samples, glass and nine dragons");
            return true;
        }
        return false;
    }
}
