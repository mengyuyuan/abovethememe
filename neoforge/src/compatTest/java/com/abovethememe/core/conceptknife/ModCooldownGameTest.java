package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ModCooldownGameTest {
    static void activate(GameTestHelper h,ServerPlayer p,ItemStack stack,boolean source) {
        var pos=p.blockPosition();
        var cow=h.spawn(EntityType.COW,h.relativePos(pos.south(3)));
        cow.moveTo(p.getX(),p.getY(),p.getZ()+3,0,0);
        cow.setNoAi(true);
        try {
            if (source) {
                var hit=new BlockHitResult(Vec3.atBottomCenterOf(pos),Direction.UP,pos.below(),false);
                h.assertTrue(stack.useOn(new UseOnContext(p,MAIN_HAND,hit)).consumesAction(),"Hammer did not strike");
            } else stack.use(h.getLevel(),p,MAIN_HAND);
            tickHammer(p);
            h.assertTrue((cow.getHealth()<cow.getMaxHealth())==source,"Wrong wave damage on "+stack);
        } finally { cow.discard(); }
    }

    @GameTest(template="arena",batch="mod_cooldown",timeoutTicks=120)
    public static void transferHammerCooldown(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            for (int z=0;z<=8;z++) for (int x=-1;x<=1;x++)
                h.getLevel().setBlockAndUpdate(pos.offset(x,-1,z),Blocks.STONE.defaultBlockState());
            ModCooldownGameTestCases.transfer(h,player(h,pos),player(h,pos),"mutantmonsters:hulk_hammer","@block",25);
            System.out.println("MOD_COOLDOWN_HAMMER mutantmonsters:hulk_hammer block=25/0/25 strikes=1/1/1 wear=3 stick=25/0 book=25/0 host_strikes=0");
            h.succeed();
        });
    }
}
