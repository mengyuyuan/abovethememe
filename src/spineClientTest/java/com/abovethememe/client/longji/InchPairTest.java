package com.abovethememe.client.longji;

import com.abovethememe.client.ClientSetup;
import com.abovethememe.core.longji.SpineBody;
import com.abovethememe.entity.DragonCarriage;
import com.abovethememe.registry.ModItems;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;

import java.util.Locale;

/** OOB_SPINE_INCH=1 with the isolated pair fixture. Local host drives via real key mappings. */
final class InchPairTest {
    static final boolean ENABLED="1".equals(System.getenv("OOB_SPINE_INCH"));
    static final boolean FLIGHT="1".equals(System.getenv("OOB_SPINE_FLIGHT"));
    private static int prepared=-1,begin=-1,clock=-1,frame=-1,mounts;
    private static boolean ridden,jumped,turned,giantDrove,keptForm;
    private static Cow cow;
    private static InchVfx.Burst last;
    private static double moved;
    private static DragonCarriage firstCart;

    static boolean server(ServerLevel level,ServerPlayer driver,ServerPlayer viewer,int now) {
        if(prepared<0) {
            prepared=now;
            if(FLIGHT) level.setDayTime(12820);
            level.getGameRules().getRule(net.minecraft.world.level.GameRules.RULE_DOMOBLOOT).set(false,level.getServer());
            driver.setGameMode(GameType.SURVIVAL);
            driver.connection.teleport(.5,-60,.5,0,17);
            viewer.setGameMode(GameType.SPECTATOR);
            viewer.connection.teleport(-3.47,-60.08,2.67,-104,6);
            cow=EntityType.COW.create(level);
            cow.moveTo(.5,-60,2.76,180,0);
            cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(13.5);
            cow.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
            cow.setHealth(13.5f);
            cow.setNoAi(true);
            level.addFreshEntity(cow);
        }
        if(now-prepared<45) return false;
        if(begin<0) {
            begin=now;
            SpineBody.fuse(driver,new ItemStack(ModItems.DRAGON_SPINE.get()));
        }
        int t=now-begin;
        if(driver.getVehicle() instanceof DragonCarriage cart) {
            if(!ridden) {
                mounts++;
                if(firstCart==null) firstCart=cart;
                if(FLIGHT) viewer.connection.teleport(t>300?13.6:-11,-56.8,t>300?7.8:19.8,t>300?83:-128,9);
                else viewer.connection.teleport(-14.4,-53.1,t>300?10.8:19.8,-124,18);
            }
            giantDrove|=SpineBody.giant(driver) && cart.getDeltaMovement().horizontalDistance()>.25;
            moved=Math.max(moved,cart.getZ()-.5);
            jumped|=cart.getY()>-59.6;
            turned|=Math.abs(cart.getYRot())>16;
            if(!ridden || t%10==0)
                System.out.println("INCH-SERVER driving at "+t+" "+cart.position()+" yaw="+cart.getYRot());
            ridden=true;
        } else ridden=false;
        if(t>=192 && t<200 && driver.getZ()>3) {
            driver.connection.teleport(.5,-60,-8.5,0,0);
            viewer.connection.teleport(-11.5,-55.4,9.4,-135,13);
        }
        if(giantDrove && !ridden && SpineBody.giant(driver)) keptForm=true;
        if(t>=(FLIGHT?611:490)) {
            boolean ok=mounts==2 && moved>10 && jumped && turned && !ridden && firstCart.isRemoved()
                    && !cow.isAlive() && SpineBody.active(driver) && keptForm && !SpineBody.giant(driver);
            System.out.println("INCH-SERVER "+(ok?"FINISHED":"FAILED")+" mounts="+mounts+" travel="+moved+
                    " jump="+jumped+" steer="+turned+" cow="+cow.getHealth()+" mounted="+ridden+
                    " giantDrove="+giantDrove+" keptForm="+keptForm);
            return true;
        }
        return false;
    }

    static void client(Minecraft mc,boolean guest) {
        var actor=mc.level.players().stream().filter(p->!p.isSpectator() && SpineBody.visible(p))
                .findFirst().orElse(null);
        if(actor==null) return;
        ++clock;
        if(clock==10) mc.gui.getChat().clearMessages(false);
        var burst=InchVfx.last(actor);
        if(burst!=null && burst!=last) {
            last=burst;
            var hit=burst.hit();
            System.out.println("INCH-HIT t="+clock+" rank="+hit.rank()+" crit="+hit.critical()+" kill="+hit.lethal());
        }
        if(clock%15==0 && actor.getVehicle() instanceof DragonCarriage cart)
            System.out.println("INCH-CLIENT t="+clock+" "+cart.position()+" pace="+cart.pace(1));
        if(FLIGHT && clock>=104) mc.options.hideGui=true;
        if(guest) return;
        if(FLIGHT && clock>=416) {
            if(clock==417) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if(clock==421 || clock==584) KeyMapping.click(ClientSetup.DRAGON_DRIVE.getKey());
            if(clock==593) KeyMapping.click(ClientSetup.DRAGON_NINE.getKey());
            if(clock==464) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
            if(clock==509) mc.options.setCameraType(CameraType.FIRST_PERSON);
            if(clock==535) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            if(clock==587) mc.options.setCameraType(CameraType.FIRST_PERSON);
            mc.options.keyJump.setDown(clock==451 || clock==495 || clock==548);
            mc.options.keyUp.setDown(clock>=432 && clock<567);
            if(clock>=448 && clock<567) mc.player.setYRot((clock-447)*3.78f);
            return;
        }
        mc.options.keyJump.setDown(clock==54 || clock==131);
        if(clock==43 || clock==62 || clock==82) {
            for(var e:mc.level.entitiesForRendering()) if(e instanceof Cow target && target.distanceTo(mc.player)<3.2) {
                mc.gameMode.attack(mc.player,e);
                mc.player.swing(InteractionHand.MAIN_HAND);
                break;
            }
        }
        if(clock==102) mc.player.setXRot(4);
        if(clock==111 || clock==184 || clock==421 || clock==467)
            KeyMapping.click(ClientSetup.DRAGON_DRIVE.getKey());
        if(clock==201 || clock==477) KeyMapping.click(ClientSetup.DRAGON_NINE.getKey());
        if(clock==417) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if(clock==452) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if(clock==474) mc.options.setCameraType(CameraType.FIRST_PERSON);
        if(clock==131) mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if(clock==153) mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
        if(clock==183) mc.options.setCameraType(CameraType.FIRST_PERSON);
        mc.options.keyUp.setDown(clock>=120 && clock<=158 || clock>=428 && clock<=452);
        mc.options.keyLeft.setDown(clock>=141 && clock<=149);
        mc.options.keyDown.setDown(clock>=160 && clock<=171);
    }

    static void proof(Minecraft mc,float partial,boolean reel) {
        if(clock<(FLIGHT?106:38) || clock>195 && clock<416 || clock>(FLIGHT?588:475) || !reel) return;
        int n=(int)Math.floor((clock+partial)*1.5);
        if(n<=frame) return;
        frame=n;
        Screenshot.grab(mc.gameDirectory,String.format(Locale.ROOT,FLIGHT?"flight-%04d.png":"inch-%04d.png",n),
                mc.getMainRenderTarget(),m->{});
    }
}
