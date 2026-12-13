package com.abovethememe.gametest;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.aimu.AimuCuts;
import com.abovethememe.core.aimu.AimuTattoo;
import com.abovethememe.core.conceptknife.ConceptRules;
import com.abovethememe.core.conceptknife.RuleLayer;
import com.abovethememe.registry.ModItems;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.gametest.KnifeRuleGameTest.actor;
import static com.abovethememe.gametest.KnifeRuleGameTest.take;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class AimuCutsGameTest {
    private static final String KEY = "aimu:invert";

    private static RuleLayer.Focus offhand(ServerPlayer player, ItemStack item) {
        player.setItemInHand(InteractionHand.OFF_HAND, item);
        return ConceptRules.item(player, MODE_OFFHAND_ITEM, item);
    }

    private static boolean offered(RuleLayer.Focus focus) {
        return ConceptRules.entries(focus).stream().anyMatch(row -> KEY.equals(row.keyId()));
    }

    @GameTest(template="arena", batch="aimu_cut", timeoutTicks=120)
    public static void handoffKeepsOriginalInkAndCannotReplay(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var original = new ItemStack(ModItems.AIMU_TATTOO.get());
            StackData.getOrCreateTag(original).putString("Maker", "Aimu");
            h.assertTrue(AimuTattoo.wear(p, p, original) && original.isEmpty(), "Could not wear tattoo");
            var self = ConceptRules.self(p);
            var sheet = take(h, self, KEY);
            var copied = sheet.copy();
            h.assertTrue(AimuTattoo.blank(AimuTattoo.worn(p)) && !offered(self), "Second cut on empty tattoo");
            h.assertFalse(ConceptRules.apply(offhand(p,new ItemStack(Items.APPLE,2)),sheet)
                    || sheet.isEmpty(), "Stack spent the paper");
            h.assertTrue(StackData.getTooltipLines(AimuTattoo.worn(p), p, TooltipFlag.Default.NORMAL).stream()
                    .anyMatch(l -> l.toString().contains("tooltip.abovethememe.aimu.hollow")), "Missing hollow mark hint");
            var apple = new ItemStack(Items.APPLE);
            h.assertTrue(ConceptRules.apply(offhand(p,apple),sheet) && sheet.isEmpty() && AimuCuts.grants(p),
                    "Offhand did not carry the graft");
            h.assertFalse(ConceptRules.apply(self,copied) || AimuCuts.grants(actor(h)), "Copied paper replayed");
            var observer = actor(h);
            observer.getInventory().clearContent();
            h.assertTrue(StackData.getTooltipLines(apple, observer, TooltipFlag.Default.NORMAL).stream()
                    .noneMatch(l -> l.toString().contains("tooltip.abovethememe.aimu.borrowed")), "Unarmed viewer saw hidden ability");
            h.assertTrue(StackData.getTooltipLines(apple, p, TooltipFlag.Default.NORMAL).stream()
                    .anyMatch(l -> l.toString().contains("tooltip.abovethememe.aimu.borrowed")), "Knife did not reveal borrowed response");
            var carried = StackData.load(StackData.serializeNBT(apple));
            offhand(p,ItemStack.EMPTY);
            h.assertFalse(AimuCuts.grants(p), "Stowed apple granted inversion");
            observer.setItemInHand(InteractionHand.MAIN_HAND, carried);
            h.assertTrue(AimuCuts.grants(observer), "Main hand failed after NBT round trip");
            var returned = take(h, offhand(p,apple), KEY);
            h.assertFalse(AimuCuts.grants(observer) || AimuCuts.grants(p), "Previous item still held live token");
            h.assertTrue(ConceptRules.apply(self,returned) && !AimuTattoo.blank(AimuTattoo.worn(p))
                    && "Aimu".equals(StackData.getTag(AimuTattoo.worn(p)).getString("Maker")), "Native ink did not return intact");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_cut", timeoutTicks=120)
    public static void willingRecipientGainsOnlyTheSensation(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var p = actor(h);
            var other = actor(h);
            other.moveTo(p.position().add(0,0,2));
            var patch = new ItemStack(ModItems.AIMU_TATTOO.get());
            var paper = take(h, offhand(p,patch), KEY);
            var focus = ConceptRules.entity(p,other);
            h.assertTrue(AimuTattoo.blank(patch) && !ConceptRules.apply(focus,paper) && !paper.isEmpty(),
                    "Nonconsenting player received graft");
            other.setShiftKeyDown(true);
            h.assertTrue(ConceptRules.apply(focus,paper) && AimuCuts.grants(other)
                    && !AimuTattoo.marked(other), "Graft created a real patch");
            other.setShiftKeyDown(false);
            h.assertFalse(offered(focus), "Unauthorised extraction after consent withdrawn");
            var injury = new LivingDamageEvent.Pre(other,new net.neoforged.neoforge.common.damagesource.DamageContainer(other.damageSources().generic(),3));
            AimuTattoo.struck(injury);
            h.assertTrue(!Port.canceledDamage(injury) && injury.getNewDamage()==3 && AimuTattoo.beats(other)==1,
                    "Grafted response failed or changed damage");
            var returned = take(h, ConceptRules.self(other), KEY);
            h.assertTrue(!AimuCuts.grants(other) && AimuTattoo.beats(other)==0, "Stale pulse after removal");
            h.assertTrue(ConceptRules.apply(offhand(p,patch),returned) && !AimuTattoo.blank(patch),
                    "Could not restore offhand tattoo");
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_cut", timeoutTicks=120)
    public static void physicalAndBorrowedHostRespectPetOwnership(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var owner = actor(h);
            var stranger = actor(h);
            var wolf = h.spawnWithNoFreeWill(EntityType.WOLF,5,2,4);
            var cow = h.spawnWithNoFreeWill(EntityType.COW,6,2,4);
            try {
                wolf.setOwnerUUID(owner.getUUID());
                AimuTattoo.replace(wolf, new ItemStack(ModItems.AIMU_TATTOO.get()));
                h.assertFalse(offered(ConceptRules.entity(stranger,wolf)), "Stranger can cut a pet's patch");
                var source = ConceptRules.entity(owner,wolf);
                var paper = take(h,source,KEY);
                h.assertFalse(ConceptRules.apply(ConceptRules.entity(stranger,wolf),paper), "Stranger restored pet patch");
                var target = ConceptRules.entity(owner,cow);
                h.assertTrue(ConceptRules.apply(target,paper) && AimuCuts.grants(cow), "No borrowed response");
                cow.hurt(cow.damageSources().generic(),2);
                h.assertTrue(AimuTattoo.beats(cow)==1, "Actual hit did not trigger inversion");
                h.assertTrue(ConceptRules.apply(source,take(h,target,KEY)) && !AimuCuts.grants(cow)
                        && !AimuTattoo.blank(AimuTattoo.worn(wolf)), "Could not restore pet's patch");
            } finally {
                wolf.discard();
                cow.discard();
            }
            h.succeed();
        });
    }

    @GameTest(template="arena", batch="aimu_cut", timeoutTicks=120)
    public static void floorOnlyGrantsOnContactAndCannotSurviveSilentReplacement(GameTestHelper h) {
        CarrierArena.whenTracking(h, () -> {
            var sl = h.getLevel();
            var p = actor(h);
            var guest = actor(h);
            var pos = h.absolutePos(new BlockPos(6,1,4));
            var old = sl.getBlockState(pos);
            var patch = new ItemStack(ModItems.AIMU_TATTOO.get());
            var area = ConceptRules.block(p,pos);
            try {
                sl.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                var paper = take(h, offhand(p,patch),KEY);
                p.getAbilities().mayBuild=false;
                h.assertFalse(ConceptRules.apply(area,paper), "Bypassed build restriction");
                p.getAbilities().mayBuild=true;
                h.assertTrue(ConceptRules.apply(area,paper), "Floor did not receive inversion");
                guest.moveTo(Vec3.atBottomCenterOf(pos.above()));
                guest.setOnGround(true);
                h.assertTrue(AimuCuts.grants(guest), "No transfer while standing on grafted floor");
                if (!guest.hasPermissions(2)) h.assertFalse(offered(ConceptRules.block(guest,pos)), "Guest could take floor mark");
                AimuTattoo.struck(new LivingDamageEvent.Pre(guest,new net.neoforged.neoforge.common.damagesource.DamageContainer(guest.damageSources().generic(),2f)));
                h.assertTrue(AimuTattoo.beats(guest)==1, "Floor did not grant a beat");
                guest.setOnGround(false);
                AimuTattoo.tick(new net.neoforged.neoforge.event.tick.EntityTickEvent.Pre(guest));
                h.assertFalse(AimuCuts.grants(guest) || AimuTattoo.beats(guest)>0, "Midair step retained response");
                var second = take(h,area,KEY);
                guest.setOnGround(true);
                h.assertTrue(!AimuCuts.grants(guest) && ConceptRules.apply(area,second), "Could not transfer floor mark");
                sl.setBlock(pos,Blocks.AIR.defaultBlockState(),2);
                sl.setBlock(pos,Blocks.STONE.defaultBlockState(),2);
                h.assertFalse(offered(area) || AimuCuts.grants(guest), "Replacement inherited mark");
            } finally { sl.setBlockAndUpdate(pos,old); }
            h.succeed();
        });
    }
}
