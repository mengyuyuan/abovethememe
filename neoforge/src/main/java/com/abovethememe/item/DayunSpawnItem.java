package com.abovethememe.item;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.core.dayun.DayunManager;
import com.abovethememe.entity.DayunFlatEntity;
import com.abovethememe.entity.DayunTruckEntity;
import com.abovethememe.registry.ModEntities;
import com.abovethememe.world.DayunWorldData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Creative/debug summon item for MEME-006 OOB-Dayun:
 * right-click spawns the charging heavy truck aiming at the player (dodge -> Autobot Mech);
 * sneak + right-click places the 2D flat entity directly onto nearby block surface.
 */
public class DayunSpawnItem extends Item {

    public DayunSpawnItem() {
        super(new Properties().rarity(Rarity.RARE));
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (level.isClientSide || !(level instanceof ServerLevel sl) || !(player instanceof ServerPlayer sp)) {
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        DayunWorldData data = DayunWorldData.get(sl.getServer());
        if (hand==InteractionHand.MAIN_HAND && !sp.isShiftKeyDown()
                && sp.getOffhandItem().is(net.minecraft.world.item.Items.PAPER)) {
            if (!com.abovethememe.core.dayun.DayunAmbush.preview(sl,sp,data)) {
                sp.displayClientMessage(Component.translatable("message.abovethememe.dayun_busy"),true);
                return InteractionResultHolder.fail(stack);
            }
            if (!sp.getAbilities().instabuild) stack.shrink(1);
            return InteractionResultHolder.success(stack);
        }
        data.setContained(false);

        if (sp.isShiftKeyDown()) {
            Vec3 ahead = sp.position().add(sp.getLookAngle().normalize().scale(3.0));
            DayunFlatEntity flat = DayunManager.releaseWildFlatFromBox(sl, sp, ahead);
            if (flat != null) {
                sp.displayClientMessage(Component.literal("✦ 已在前方方块表层投放【二维大运本体】（切到二维状态即可看见并骑乘驯服）")
                        .withStyle(ChatFormatting.AQUA), true);
                if (!sp.getAbilities().instabuild) {
                    stack.shrink(1);
                }
            }
            return InteractionResultHolder.success(stack);
        }

        Vec3 look = sp.getLookAngle();
        Vec3 flatLook = new Vec3(look.x, 0.0, look.z);
        if (flatLook.lengthSqr() < 1e-4) {
            flatLook = new Vec3(0.0, 0.0, 1.0);
        } else {
            flatLook = flatLook.normalize();
        }
        // Spawn 11 blocks in front facing the player so the player sees the truck headlights & can dodge -> Mech transform!
        double sx = sp.getX() + flatLook.x * 11.5;
        double sz = sp.getZ() + flatLook.z * 11.5;
        BlockPos probe = BlockPos.containing(sx, sp.getY() + 2.0, sz);
        Vec3 spawnPos = new Vec3(sx, sp.getY(), sz);
        for (int dy = 0; dy >= -6; dy--) {
            BlockPos foot = probe.offset(0, dy, 0);
            if (!sl.getBlockState(foot.below()).isAir() && sl.getBlockState(foot).isAir()) {
                spawnPos = new Vec3(sx, foot.getY(), sz);
                break;
            }
        }

        DayunTruckEntity truck = ModEntities.DAYUN_TRUCK.get().create(sl);
        if (truck == null) {
            return InteractionResultHolder.fail(stack);
        }
        double dx = sp.getX() - spawnPos.x;
        double dz = sp.getZ() - spawnPos.z;
        float aimYaw = (float) (Mth.atan2(dz, dx) * (180.0 / Math.PI)) - 90.0f;
        truck.moveTo(spawnPos.x, spawnPos.y, spawnPos.z, aimYaw, 0.0f);
        truck.beginAmbush(sp, aimYaw);
        if (sl.addFreshEntity(truck)) {
            data.setActiveTruckUuid(truck.getUUID());
            sp.displayClientMessage(Component.literal("✦ 【MEME-006 OOB-大运】前方来车！左右闪避可触发二阶段汽车人变形追击！")
                    .withStyle(ChatFormatting.GOLD), true);
            if (!sp.getAbilities().instabuild) {
                stack.shrink(1);
            }
            return InteractionResultHolder.success(stack);
        }
        return InteractionResultHolder.fail(stack);
    }

    @Override
    public void appendHoverText(ItemStack stack, net.minecraft.world.item.Item.TooltipContext level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + AboveTheMemeMod.MOD_ID + ".dayun_spawn_egg.desc")
                .withStyle(ChatFormatting.GRAY));
    }
}
