package com.abovethememe.core.conceptknife;

import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class HeldPulseGameTest {
    @GameTest(template="arena",batch="held_pulse",timeoutTicks=160)
    public static void isolateModes(GameTestHelper h) {
        ready(h,()->HeldPulseGameTestCases.modes(h));
    }

    static final int FIRST=0, EVERY=1;
    static final String SHOT="mekanism:flame";

    @SuppressWarnings({"rawtypes","unchecked"})
    static void variant(ItemStack s,boolean selected) {
        try {
            var type=(net.minecraft.core.component.DataComponentType)s.getItem().getClass()
                    .getMethod("getModeDataType").invoke(s.getItem());
            var mode=Class.forName("mekanism.common.item.gear.ItemFlamethrower$FlamethrowerMode");
            s.set(type,mode.getField(selected ? "HEAT" : "COMBAT").get(null));
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    static String modeOf(net.minecraft.world.entity.Entity e) {
        var modes=e.saveWithoutId(new net.minecraft.nbt.CompoundTag()).getCompound("neoforge:attachments");
        var data=modes.get("mekanism:flamethrower_mode");
        if (data==null) throw new AssertionError("Missing HEAT mode "+modes);
        return data.getAsString();
    }

    // Use Mekanism's own filled creative-tab variant. No production dependency.
    static ItemStack donor() {
        var empty=tool("mekanism:flamethrower");
        try {
            var list=new java.util.ArrayList<ItemStack>();
            java.util.function.Consumer<ItemStack> add=list::add;
            empty.getItem().getClass().getMethod("addItems",net.minecraft.core.Holder.class,
                    java.util.function.Consumer.class).invoke(empty.getItem(),empty.getItemHolder(),add);
            return list.get(0);
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

    static long resource(ItemStack s) {
        try {
            var storage=Class.forName("mekanism.common.util.StorageUtils");
            var fuel=storage.getMethod("getStoredChemicalFromAttachment",ItemStack.class).invoke(null,s);
            return ((Number)fuel.getClass().getMethod("getAmount").invoke(fuel)).longValue();
        } catch (ReflectiveOperationException ex) { throw new IllegalStateException(ex); }
    }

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
        return new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(),h.getLevel().registryAccess());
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
