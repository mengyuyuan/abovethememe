package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HeldPulseGameTest {
    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void isolateModes(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.modes(h));
    }

    static final int FIRST=1, EVERY=2;
    static final String SHOT="alexsmobs:mosquito_spit";
    static void variant(ItemStack s,boolean selected) {
        ConceptRules.write(s).putString("mode",selected ? "first" : "second");
    }
    static String modeOf(net.minecraft.world.entity.Entity e) { return "controlled_item_tag"; }

    static ItemStack donor() { return tool("alexsmobs:blood_sprayer"); }
    static long resource(ItemStack s) { return s.getMaxDamage()-s.getDamageValue(); }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void actualContinuousItem(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.stream(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void streamOnOtherHosts(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.hosts(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void splitHeldEffects(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.split(h));
    }

    static net.minecraft.network.FriendlyByteBuf wire(GameTestHelper h) {
        return new net.minecraft.network.FriendlyByteBuf(io.netty.buffer.Unpooled.buffer());
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void cutMiddleWave(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.oneWave(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void rhythmicMovement(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.rhythm(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void changingVolley(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.volleys(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void heldWaveOnPaperAndHost(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.recut(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void burstRelay(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.relay(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void burstLatch(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.latch(h));
    }

    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void burstInstallation(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.installation(h));
    }

    @GameTest(template="arena",batch="split_remainder",timeoutTicks=160)
    public static void splitRunningBurst(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.splitLive(h));
    }

    @GameTest(template="arena",batch="split_remainder",timeoutTicks=160)
    public static void splitPausedBurst(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.splitHeld(h));
    }

    @GameTest(template="arena",batch="split_remainder",timeoutTicks=160)
    public static void splitBlockBurst(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.splitBlock(h));
    }

    @GameTest(template="arena",batch="burst_clock",timeoutTicks=160)
    public static void burstClock(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.clock(h));
    }
}
