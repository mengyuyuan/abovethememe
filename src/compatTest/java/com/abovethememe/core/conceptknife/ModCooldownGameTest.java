package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ModCooldownGameTest {
    static void activate(GameTestHelper h,ServerPlayer p,ItemStack stack,boolean source) {
        int before=p.getInventory().countItem(Items.SAND);
        stack.use(h.getLevel(),p,MAIN_HAND);
        var shots=h.getLevel().getEntities((Entity)null,p.getBoundingBox().inflate(4),
                e->!e.isRemoved() && BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString().equals("alexsmobs:sand_shot"));
        h.assertTrue(shots.size()==(source ? 1 : 0) && p.getInventory().countItem(Items.SAND)==before-shots.size(),
                "Wrong projectile or sand consumption on "+stack);
        for (var shot:shots) {
            h.assertTrue(ShotOwner.belongs(shot,p.getUUID()) && !KnifeCombatMemory.isReplay(shot),"Wrong sand owner");
            shot.discard();
        }
    }

    @GameTest(template="arena",batch="mod_cooldown",timeoutTicks=120)
    public static void transferPocketSandCooldown(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            p.getInventory().setItem(5,new ItemStack(Items.SAND,4));
            q.getInventory().setItem(5,new ItemStack(Items.SAND,2));
            ModCooldownGameTestCases.transfer(h,p,q,"alexsmobs:pocket_sand","",2);
            System.out.println("MOD_COOLDOWN_SAND alexsmobs:pocket_sand air=2/0/2 shots=1/1/1 ammo=3 wear=3 stick=2/0 book=2/0 host_shots=0");
            h.succeed();
        });
    }
}
