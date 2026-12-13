package com.abovethememe.mixin;

import com.abovethememe.core.conceptknife.ConceptSight;
import com.abovethememe.core.conceptknife.BlockMechanicManager;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BedBlock.class)
public abstract class BedBlockMixin {

    @Inject(method = "use", at = @At("HEAD"), cancellable = true)
    private void abovethememe$severBedDimensionExplosion(BlockState state, Level level, BlockPos pos,
                                                         Player player, InteractionHand hand, BlockHitResult hit,
                                                         CallbackInfoReturnable<InteractionResult> cir) {
        BlockPos partner = BlockMechanicManager.getBedPartnerPos(state, pos);
        if ((BlockMechanicManager.hasFlag(level, pos, BlockMechanicManager.BLOCK_EXPLOSIVE)
                || (partner != null && BlockMechanicManager.hasFlag(level, partner, BlockMechanicManager.BLOCK_EXPLOSIVE)))
                && !BedBlock.canSetSpawn(level)) {
            if (!level.isClientSide) {
                if (player instanceof ServerPlayer sp) {
                    sp.setRespawnPosition(level.dimension(), pos, player.getYRot(), false, true);
                }
                ConceptSight.tell(player, Component.literal("✦ 床的「跨维度爆炸性」已被切断，已在此安全设置重生点！")
                        .withStyle(ChatFormatting.AQUA), true);
            }
            cir.setReturnValue(InteractionResult.sidedSuccess(level.isClientSide));
        }
    }
}
