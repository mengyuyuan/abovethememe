package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.RespawnAnchorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RespawnAnchorBlock.class)
public abstract class RespawnAnchorBlockMixin {

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severAnchorExplosion(BlockState state, Level level, BlockPos pos,
                                                   Player player, InteractionHand hand, BlockHitResult hit,
                                                   CallbackInfoReturnable<InteractionResult> cir) {
        if (BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)
                && !RespawnAnchorBlock.canSetSpawn(level)
                && state.hasProperty(RespawnAnchorBlock.CHARGE)) {
            int charge = state.getValue(RespawnAnchorBlock.CHARGE);
            ItemStack held = player.getItemInHand(hand);
            if (held.is(Items.GLOWSTONE) && charge < 4) {
                return;
            }
            if (hand == InteractionHand.MAIN_HAND && charge < 4
                    && player.getItemInHand(InteractionHand.OFF_HAND).is(Items.GLOWSTONE)) {
                return;
            }
            if (charge > 0) {
                if (!level.isClientSide) {
                    level.setBlock(pos, state.setValue(RespawnAnchorBlock.CHARGE, 0), 3);
                    ConceptSight.tell(player, Component.literal("✦ 重生锚的「主世界引爆性」已被切断，能量被无害释放。")
                            .withStyle(ChatFormatting.AQUA), true);
                }
                cir.setReturnValue(InteractionResult.sidedSuccess(level.isClientSide));
            }
        }
    }
}
