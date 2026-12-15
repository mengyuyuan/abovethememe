package com.abovethememe.core.conceptknife;

import com.mojang.authlib.GameProfile;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ToolRecoveryGameTest {
    static ServerPlayer player(GameTestHelper h) {
        return player(h,java.util.UUID.randomUUID());
    }

    static ServerPlayer player(GameTestHelper h,java.util.UUID id) {
        return new FakePlayer(h.getLevel(),new GameProfile(id,"Recheck"));
    }

    static CompoundTag save(ItemStack item) { return com.abovethememe.port.StackData.serializeNBT(item); }
    static ItemStack load(CompoundTag tag) { return com.abovethememe.port.StackData.load(tag.copy()); }

    @GameTest(template="arena",batch="tool_recovery",timeoutTicks=160)
    public static void keepDetachedPapersThroughModRemoval(GameTestHelper h) {
        RecoveryStages.run(h);
    }
}
