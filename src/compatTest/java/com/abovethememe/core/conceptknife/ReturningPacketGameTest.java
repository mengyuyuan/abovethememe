package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ReturningPacketGameTest {
    private static final String AXE="arcanevortex:qiong_qi_battle_axe";
    private static final String THROWN="QiongQiThrown";

    // QiongQiThrowPacket's server callback bypasses ItemStack.use and onLeftClickEntity.
    private static void throwInAir(ServerPlayer p) {
        var stack=p.getMainHandItem();
        var item=stack.getItem();
        try {
            item.getClass().getMethod("throwBoomerang",Player.class,ItemStack.class,Entity.class)
                    .invoke(item,p,stack,null);
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
    }

    private static Entity flight(GameTestHelper h,ServerPlayer p,EntityType<?> type,boolean expected) {
        var shots=h.getLevel().getEntities(p,p.getBoundingBox().inflate(5),e->!e.isRemoved() && e.getType()==type);
        h.assertTrue(shots.size()==(expected ? 1 : 0),"Unexpected air throws "+shots+" for "+p.getMainHandItem());
        if (!expected) return null;
        var shot=shots.get(0);
        h.assertTrue(ShotOwner.belongs(shot,p.getUUID()) && KnifeCombatMemory.isReplay(shot)==p.getMainHandItem().is(Items.STICK)
                && shot.getDeltaMovement().distanceToSqr(p.getLookAngle().scale(2.3))<1e-6,
                "Wrong air throw owner, replay flag or trajectory");
        return shot;
    }

    private static void checkMarker(GameTestHelper h,ServerPlayer p,UUID unrelated) {
        var axe=p.getMainHandItem();
        // FakePlayer has no normal inventory loop. Run Arcane Vortex's own next inventory tick.
        axe.inventoryTick(h.getLevel(),p,p.getInventory().selected,true);
        h.assertTrue(axe.hasTag() && !axe.getTag().contains(THROWN) && axe.getTag().hasUUID("PacketPrivate")
                && unrelated.equals(axe.getTag().getUUID("PacketPrivate")),"Stale air throw or lost unrelated UUID");
    }

    @GameTest(template="arena",batch="return_packet",timeoutTicks=100)
    public static void transferAirThrow(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(3,4,2));
            var donor=player(h,at);
            var recipient=player(h,at.south(7));
            recipient.setYRot(-90);
            recipient.setYHeadRot(-90);
            var axe=tool(AXE);
            var unrelated=UUID.randomUUID();
            axe.getOrCreateTag().putUUID("PacketPrivate",unrelated);
            donor.setItemInHand(MAIN_HAND,axe);
            level.addNewPlayer(donor);
            level.addNewPlayer(recipient);
            Runnable cleanup=()->{
                level.removePlayerImmediately(recipient,Entity.RemovalReason.DISCARDED);
                level.removePlayerImmediately(donor,Entity.RemovalReason.DISCARDED);
            };
            try {
                throwInAir(donor);
                h.assertTrue(axe.getTag().hasUUID(THROWN),"No native air throw UUID");
                var nativeShot=level.getEntity(axe.getTag().getUUID(THROWN));
                h.assertTrue(nativeShot!=null,"Native air throw missing");
                var type=nativeShot.getType();
                flight(h,donor,type,true).discard();
                checkMarker(h,donor,unrelated);
                String slot=BuiltInRegistries.ENTITY_TYPE.getKey(type)+"@throw";
                var stick=new ItemStack(Items.STICK);
                give(h,held(donor,stick),reload(take(h,held(donor,axe),"use_shot/item",slot)));
                recipient.setItemInHand(MAIN_HAND,reload(stick));
                throwInAir(donor);
                flight(h,donor,type,false);
                h.runAfterDelay(1,()->{
                    try {
                        h.assertTrue(!axe.getTag().contains(THROWN),"Suppressed air throw still active before inventory tick");
                        checkMarker(h,donor,unrelated);
                        var borrowed=recipient.getMainHandItem();
                        borrowed.use(level,recipient,MAIN_HAND);
                        flight(h,recipient,type,true).discard();
                        h.assertTrue(borrowed.getCount()==1 && (!borrowed.hasTag() || !borrowed.getTag().contains(THROWN)),
                                "Air throw consumed the stick or copied the flight marker");
                        give(h,held(donor,axe),reload(take(h,held(recipient,borrowed),"take/use_shot","")));
                        borrowed.use(level,recipient,MAIN_HAND);
                        flight(h,recipient,type,false);
                        throwInAir(donor);
                        var restored=flight(h,donor,type,true);
                        h.assertTrue(axe.getTag().hasUUID(THROWN) && restored.getUUID().equals(axe.getTag().getUUID(THROWN)),
                                "Restored air throw not linked to the axe");
                        restored.discard();
                        checkMarker(h,donor,unrelated);
                        System.out.println("RETURN_PACKET_AIR "+slot+" donor=1/0/1 stick=1/0 next_tick=clear private_uuid=kept");
                    } finally { cleanup.run(); }
                    h.succeed();
                });
            } catch (RuntimeException | Error ex) {
                cleanup.run();
                throw ex;
            }
        });
    }
}
