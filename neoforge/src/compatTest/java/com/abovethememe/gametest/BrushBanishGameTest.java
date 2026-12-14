package com.abovethememe.gametest;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.authorbrush.AuthorCalligraphyManager;
import com.abovethememe.core.authorbrush.AuthorCalligraphySpell;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BrushBanishGameTest {
    @GameTest(template="arena", batch="brush_banish", timeoutTicks=100)
    public static void oneBodyCannotBeTakenTwice(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var level = h.getLevel();
            var actor = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "RiftA"));
            var second = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "RiftB"));
            var base = Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 2, 5)));
            actor.moveTo(base.add(0,0,4));
            second.moveTo(base.add(4,0,0));
            actor.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            second.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ModItems.AUTHOR_BRUSH.get()));
            var cow = h.spawnWithNoFreeWill(EntityType.COW, 5, 2, 5);
            var sheep = h.spawnWithNoFreeWill(EntityType.SHEEP, 7, 2, 6);
            var spell = AuthorCalligraphySpell.BANISH;
            boolean gravity = cow.isNoGravity();
            sheep.setNoGravity(true);
            double y = cow.getY();
            try {
                h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(actor, InteractionHand.MAIN_HAND, spell, cow),
                        "start banish");
                h.assertTrue(!AuthorCalligraphyManager.startCalligraphyCast(second, InteractionHand.OFF_HAND, spell, cow),
                        "another caster reserved the same body during writing");
                for (int t = 1; t <= 108; t++) {
                    AuthorCalligraphyManager.tickServer(level.getServer());
                    if (t == 20) h.assertTrue(cow.getY() == y, "moved before the opening");
                    if (t == 24) {
                        h.assertTrue(cow.isNoGravity() && cow.getY() > y, "suction did not begin");
                        h.assertTrue(!AuthorCalligraphyManager.startCalligraphyCast(second, InteractionHand.OFF_HAND, spell, cow),
                                "repeated cast during suction");
                        h.assertTrue(AuthorCalligraphyManager.startCalligraphyCast(second, InteractionHand.OFF_HAND, spell, sheep),
                                "a different target should remain available");
                    }
                    if (t == 83) h.assertTrue(!cow.isRemoved(), "early settlement");
                    if (t == 84) h.assertTrue(cow.isRemoved() && cow.isNoGravity() == gravity && !sheep.isRemoved(),
                            "the first closure must only settle the cow");
                }
                h.assertTrue(sheep.isRemoved() && sheep.isNoGravity() && AuthorCalligraphyManager.getActiveCastCount() == 0,
                        "second closure or gravity restoration failed");
            } finally {
                cow.discard();
                sheep.discard();
                actor.getInventory().clearContent();
                second.getInventory().clearContent();
                AuthorCalligraphyManager.clearAll();
            }
            h.succeed();
        });
    }
}
