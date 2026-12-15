package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Arcane Vortex stores the flying entity UUID on the sword after addFreshEntity. */
@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ReturningBladeGameTest {
    private static final String ID="arcanevortex:lost_soul_sword";
    private static final String THROWN="LostSoulThrown";

    private static boolean marked(ItemStack stack) {
        return stack.hasTag() && stack.getTag().contains(THROWN);
    }

    private static Entity use(GameTestHelper h,ServerPlayer p,ItemStack stack,boolean expect) {
        var level=h.getLevel();
        p.setItemInHand(MAIN_HAND,stack);
        stack.use(level,p,MAIN_HAND);
        var blades=level.getEntities((Entity)null,p.getBoundingBox().inflate(4),
                e->!e.isRemoved() && ID.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
        h.assertTrue(blades.size()==(expect ? 1 : 0),"Unexpected flying blades "+blades+" for "+stack);
        if (!expect) {
            h.assertTrue(!marked(stack),"Suppressed throw left the item in flight");
            return null;
        }
        var blade=blades.get(0);
        boolean graft=stack.is(Items.STICK);
        h.assertTrue(ShotOwner.belongs(blade,p.getUUID()) && KnifeCombatMemory.isReplay(blade)==graft,
                "Wrong blade owner or replay flag");
        h.assertTrue(graft || marked(stack) && blade.getUUID().equals(stack.getTag().getUUID(THROWN)),
                "Native throw lost its UUID");
        h.assertTrue(blade.getDeltaMovement().dot(p.getLookAngle())>1.4,"Wrong flight direction");
        try {
            var type=blade.getClass();
            var field=type.getDeclaredField("OWNER");
            field.setAccessible(true);
            var ownerId=blade.getEntityData().get((EntityDataAccessor<?>)field.get(null));
            var display=(ItemStack)type.getMethod("getDisplayStack").invoke(blade);
            h.assertTrue(type.getMethod("getOwner").invoke(blade)==p && Integer.valueOf(p.getId()).equals(ownerId),
                    "Blade did not bind both server and client owners");
            h.assertTrue(display.is(tool(ID).getItem()) && display.getCount()==1 && !marked(display),
                    "Wrong synchronized sword "+display);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        return blade;
    }

    private static void nativeThrow(GameTestHelper h,ServerPlayer p,ItemStack sword) {
        use(h,p,sword,true).discard();
        sword.inventoryTick(h.getLevel(),p,p.getInventory().selected,true);
        h.assertTrue(!marked(sword),"Native inventory tick failed to clear a missing blade");
    }

    private static void roundTrip(GameTestHelper h,ServerPlayer q,ItemStack launcher,ItemStack sword,int ticks) {
        var level=h.getLevel();
        var wall=q.blockPosition().east(3);
        for (int y=1;y<=2;y++) level.setBlockAndUpdate(wall.above(y),Blocks.STONE.defaultBlockState());
        var cow=EntityType.COW.create(level);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(512);
        cow.setHealth(512);
        cow.moveTo(q.getX()+2,q.getY(),q.getZ()+1,0,0);
        h.assertTrue(level.addFreshEntity(cow),"No blade target");
        boolean graft=launcher.is(Items.STICK);
        var blade=use(h,q,launcher,true);
        try {
            int strikes=0;
            for (int i=0;i<64 && !blade.isRemoved();i++) {
                h.assertTrue(!q.getCooldowns().isOnCooldown(sword.getItem()),"Blade applied cooldown before catch");
                float before=cow.getHealth();
                level.tickNonPassenger(blade);
                if (cow.getHealth()==before) continue;
                var hit=cow.getLastDamageSource();
                h.assertTrue(before-cow.getHealth()==144 && hit!=null && hit.getDirectEntity()==blade
                        && hit.getEntity()==q,"Wrong blade impact "+hit+" delta="+(before-cow.getHealth()));
                strikes++;
            }
            int actual=ItemPowerActivation.cooldownTicks(q,sword.getItem());
            h.assertTrue(strikes==2 && blade.isRemoved() && actual==ticks,
                    "Blade strikes="+strikes+" catch cooldown="+actual+" expected="+ticks);
            h.assertTrue(!marked(launcher) && q.getInventory().countItem(Items.STICK)==(graft ? 1 : 0)
                    && q.getInventory().countItem(sword.getItem())==(graft ? 0 : 1)
                    && level.getEntitiesOfClass(ItemEntity.class,q.getBoundingBox().inflate(5),
                    e->e.getItem().is(sword.getItem()) || e.getItem().is(Items.STICK)).isEmpty(),
                    "Blade duplicated a stack or left the launcher in flight");
        } finally {
            cow.discard();
            blade.discard();
        }
    }

    @GameTest(template="arena",batch="return_blade",timeoutTicks=110)
    public static void transferReturningBlade(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(3,4,2));
            var p=player(h,pos);
            var q=player(h,pos.south(7));
            q.setYRot(-90);
            q.setYHeadRot(-90);
            level.addNewPlayer(p);
            level.addNewPlayer(q);
            try {
                var sword=tool(ID);
                nativeThrow(h,p,sword);
                var source=held(p,sword);
                var paper=reload(take(h,source,"use_shot/item",ID));
                use(h,p,sword,false);
                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),paper);
                stick=reload(stick);
                roundTrip(h,q,stick,sword,40);
                h.assertTrue(!p.getCooldowns().isOnCooldown(sword.getItem())
                        && p.getInventory().countItem(sword.getItem())==1,"Return reached the original owner");
                give(h,source,reload(take(h,held(p,stick),"take/use_shot","")));
                h.assertTrue(!ToolRatings.altered(sword) && MiningGrants.on(stick)==null,"Incomplete blade return");
                use(h,q,stick,false);
                nativeThrow(h,p,sword);
            } finally {
                level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED);
                level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
            }
            System.out.println("RETURN_BLADE_LOST_SOUL "+ID+" use=1/0/1 stick=1/0 owner=uuid+network display=sword impacts=144x2 catch=new copies=0");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="return_blade",timeoutTicks=110)
    public static void transferReturningBladeCooldown(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(3,4,2));
            var p=player(h,pos);
            var q=player(h,pos.south(7));
            p.setYRot(-90);
            p.setYHeadRot(-90);
            level.addNewPlayer(p);
            level.addNewPlayer(q);
            try {
                // LostSoulSwordEntity.caught clears the thrown UUID before writing the timer.
                var sword=tool(ID);
                roundTrip(h,p,sword,sword,40);
                for (int i=0;i<40;i++) p.getCooldowns().tick();
                var slot=ID+FlightImpact.suffix(sword,ToolRatings.Part.USE_SHOT,ID);
                var paper=reload(take(h,held(p,sword),"shot_cooldown/item",slot));
                sword=reload(sword);
                roundTrip(h,p,sword,sword,0);

                var stick=new ItemStack(Items.STICK);
                give(h,held(p,stick),paper);
                stick=reload(stick);
                use(h,q,stick,false);
                h.assertTrue(ItemPowerActivation.cooldownTicks(q,Items.STICK)==40
                        && !q.getCooldowns().isOnCooldown(sword.getItem())
                        && !p.getCooldowns().isOnCooldown(Items.STICK),"Catch timer applied to wrong item or owner");
                for (int i=0;i<40;i++) q.getCooldowns().tick();
                give(h,held(p,sword),reload(take(h,held(q,stick),"take/shot_cooldown","")));
                use(h,q,stick,false);
                h.assertTrue(!q.getCooldowns().isOnCooldown(Items.STICK) && MiningGrants.on(stick)==null
                        && !ToolRatings.altered(sword),"Stale catch timer after return");
                roundTrip(h,p,sword,sword,40);
            } finally {
                level.removePlayerImmediately(q,Entity.RemovalReason.DISCARDED);
                level.removePlayerImmediately(p,Entity.RemovalReason.DISCARDED);
            }
            System.out.println("MOD_COOLDOWN_BLADE "+ID+" catch=40/0/40 impacts=144x2 copies=0 stick=40/0 throw=0");
            h.succeed();
        });
    }
}
