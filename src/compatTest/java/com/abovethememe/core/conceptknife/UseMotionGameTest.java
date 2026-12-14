package com.abovethememe.core.conceptknife;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.item.Items;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;

import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class UseMotionGameTest {
    static ServerPlayer wet(GameTestHelper h,BlockPos pos) {
        var p=new FakePlayer(h.getLevel(),new GameProfile(java.util.UUID.randomUUID(),"Diver")) {
            @Override public boolean isInWater() { return true; }
        };
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().mayBuild=true;
        p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
        return p;
    }

    static void riptide(ItemStack s,int lv) { s.enchant(Enchantments.RIPTIDE,lv); }
    static int duration(ItemStack s,ServerPlayer p) { return s.getUseDuration(); }
    static ItemStack reload(ItemStack s) { return ItemStack.of(s.save(new net.minecraft.nbt.CompoundTag())); }

    @GameTest(template="arena",batch="use_motion",timeoutTicks=160)
    public static void tideThroughFiveCarriers(GameTestHelper h) {
        ready(h,()->UseMotionGameTestCases.five(h));
    }

    @GameTest(template="arena",batch="use_motion",timeoutTicks=160)
    public static void separateGroundLift(GameTestHelper h) {
        ready(h,()->UseMotionGameTestCases.grounded(h));
    }

    @GameTest(template="arena",batch="use_motion",timeoutTicks=160)
    public static void pressAndReleaseMovement(GameTestHelper h) {
        ready(h,()->UseMotionGameTestCases.phases(h));
    }

    private static double rush(ServerPlayer p,ItemStack shield,int ticks) {
        p.setShiftKeyDown(true);
        p.setOnGround(false);
        p.setYRot(0);
        p.setXRot(0);
        p.setDeltaMovement(Vec3.ZERO);
        p.getCooldowns().removeCooldown(shield.getItem());
        p.setItemInHand(MAIN_HAND,shield);
        shield.releaseUsing(p.level(),p,duration(shield,p)-ticks);
        return p.getDeltaMovement().z;
    }

    @GameTest(template="arena",batch="use_motion",timeoutTicks=160)
    public static void bulwarkShortAndLong(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var shield=tool("cataclysm:bulwark_of_the_flame");
            double one=rush(p,shield,1),four=rush(p,shield,4);
            h.assertTrue(Math.abs(one-.5)<1e-5 && Math.abs(four-2)<1e-5,"Shield rush "+one+" / "+four);
            var src=held(p,shield);
            var part=take(h,src,"release_motion/item","/user/xz@4");
            double shortRush=rush(p,shield,1),longRush=rush(p,shield,4);
            h.assertTrue(shortRush==one && longRush==0 && p.getCooldowns().isOnCooldown(shield.getItem()),
                    "Duration split or cooldown "+shortRush+" / "+longRush);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),part);
            q.setItemInHand(MAIN_HAND,stick);
            q.setDeltaMovement(Vec3.ZERO);
            stick.use(q.level(),q,MAIN_HAND);
            expect(h,q,new Vec3(0,0,four),"Shield to stick");
            give(h,src,take(h,held(p,stick),"take/release_motion",""));
            h.assertTrue(rush(p,shield,4)==four,"Shield did not recover");
            System.out.println("DASH_SHIELD bulwark 1t="+one+" 4t="+four+"/0/"+four+" cooldown=ok stick=ok");
            h.succeed();
        });
    }
}
