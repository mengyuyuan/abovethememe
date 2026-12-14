package com.abovethememe.core.conceptknife;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;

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

    static void riptide(ItemStack s,int lv) { com.abovethememe.port.StackData.enchant(s,Enchantments.RIPTIDE,lv); }
    static int duration(ItemStack s,ServerPlayer p) { return s.getUseDuration(p); }
    static ItemStack reload(ItemStack s) { return com.abovethememe.port.StackData.load(com.abovethememe.port.StackData.serializeNBT(s)); }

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
}
