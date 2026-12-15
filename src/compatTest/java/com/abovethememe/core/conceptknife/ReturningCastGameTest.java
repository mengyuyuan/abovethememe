package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.tool;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Arcane Vortex resolves the returning axe's owner through ServerLevel.getPlayerByUUID. */
@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ReturningCastGameTest {
    private static final String AXE="arcanevortex:qiong_qi_battle_axe";
    private static final String THROWN="QiongQiThrown";
    private static final List<String> LEFT=List.of("minecraft:item.trident.throw","minecraft:entity.player.attack.sweep");

    public static final class ReturnProbe implements AutoCloseable {
        private final GameTestHelper h;
        private final ServerLevel level;
        private final ServerPlayer donor,recipient;
        private final ItemStack axe=tool(AXE),spare=tool(AXE);
        private final UUID unrelated=UUID.randomUUID();
        private final ArrayList<String> sounds=new ArrayList<>();
        private EntityType<?> type;

        ReturnProbe(GameTestHelper h) {
            this.h=h;
            level=h.getLevel();
            // Keep each player outside the other's blast radius. A wall turns the light cast back.
            donor=player(h,h.absolutePos(new BlockPos(4,4,2)));
            recipient=player(h,h.absolutePos(new BlockPos(2,17,4)));
            recipient.setYRot(-90);
            recipient.setYHeadRot(-90);
            h.setBlock(4,5,7,Blocks.STONE);
            h.setBlock(7,18,4,Blocks.STONE);
            axe.getOrCreateTag().putUUID("ReturnPrivate",donor.getUUID());
            spare.getOrCreateTag().putUUID(THROWN,unrelated);
            donor.setItemInHand(MAIN_HAND,axe);
            donor.getInventory().setItem(5,spare);
            level.addNewPlayer(donor);
            level.addNewPlayer(recipient);
            MinecraftForge.EVENT_BUS.register(this);
        }

        @Override public void close() {
            MinecraftForge.EVENT_BUS.unregister(this);
            level.removePlayerImmediately(recipient,Entity.RemovalReason.DISCARDED);
            level.removePlayerImmediately(donor,Entity.RemovalReason.DISCARDED);
        }

        @SubscribeEvent(priority=EventPriority.LOWEST)
        public void hearReturningCast(PlayLevelSoundEvent e) {
            if (e.isCanceled() || e.getLevel()!=level || e.getSound()==null) return;
            String id=BuiltInRegistries.SOUND_EVENT.getKey(e.getSound().value()).toString();
            if (LEFT.contains(id)) sounds.add(id);
        }

        private void launch(LivingEntity target,int hold) {
            donor.getCooldowns().removeCooldown(axe.getItem()); // Native heavy catch has a 40 tick cooldown.
            sounds.clear();
            if (hold==0) {
                donor.attack(target);
                h.assertTrue(target.getHealth()==target.getMaxHealth() && sounds.equals(LEFT),
                        "Lost melee veto or changed left-click cues "+sounds);
            } else {
                axe.use(level,donor,MAIN_HAND);
                h.assertTrue(donor.isUsingItem(),"Axe could not start charging after previous cast");
                axe.releaseUsing(level,donor,axe.getUseDuration()-hold);
                donor.stopUsingItem();
            }
        }

        private void clearMarker() {
            h.assertTrue(!axe.getTag().contains(THROWN) && axe.getTag().getUUID("ReturnPrivate").equals(donor.getUUID())
                    && spare.getTag().getUUID(THROWN).equals(unrelated),"Stale flight or unrelated UUID removed");
        }

        private void verify(Entity shot,ServerPlayer user,int hold) {
            boolean heavy=hold>0, borrowed=user==recipient;
            try {
                var c=shot.getClass();
                var field=c.getDeclaredField("OWNER");
                field.setAccessible(true);
                var ownerId=shot.getEntityData().get((EntityDataAccessor<?>)field.get(null));
                h.assertTrue(c.getMethod("getOwner").invoke(shot)==user && ownerId.equals(user.getId())
                        && ShotOwner.belongs(shot,user.getUUID()) && KnifeCombatMemory.isReplay(shot)==borrowed,
                        "Wrong server or visual owner "+ownerId+" expected "+user.getId());
                var display=(ItemStack)c.getMethod("getDisplayStack").invoke(shot);
                h.assertTrue(display.is(axe.getItem()) && display.getCount()==1
                        && (!borrowed || ItemStack.isSameItemSameTags(display,tool(AXE))),
                        "Wrong display or copied donor NBT "+display.getTag());
                float radius=heavy ? 6+4*(hold-6)/14f : 6;
                h.assertTrue(c.getMethod("isHeavy").invoke(shot).equals(heavy)
                        && c.getMethod("getState").invoke(shot).equals(heavy ? 1 : 0)
                        && c.getMethod("radius").invoke(shot).equals(radius),"Mixed charge states at hold "+hold);
            } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
            var dir=user.getLookAngle();
            var start=user.getEyePosition().add(dir.scale(.6)).add(0,heavy ? -.1 : -.2,0);
            var velocity=heavy ? dir.scale(2.4+1.6*(hold-6)/14).add(0,.05,0) : dir.scale(2.3);
            h.assertTrue(shot.position().distanceToSqr(start)<1e-6 && shot.getDeltaMovement().distanceToSqr(velocity)<1e-6,
                    "Wrong launch at hold "+hold+" pos="+shot.position()+" motion="+shot.getDeltaMovement());
        }

        private float cast(ServerPlayer user,int hold,boolean severed) {
            var cow=EntityType.COW.create(level);
            cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1024);
            cow.setHealth(cow.getMaxHealth());
            cow.setPos(user.getEyePosition().add(user.getLookAngle().scale(3)).add(0,-cow.getBbHeight()/2,0));
            h.assertTrue(level.addFreshEntity(cow),"Cannot place target");
            Entity shot=null;
            try {
                if (user==donor) launch(cow,hold);
                else {
                    sounds.clear();
                    user.getMainHandItem().use(level,user,MAIN_HAND);
                    h.assertTrue(sounds.isEmpty(),"Stick copied original cast sounds "+sounds);
                }
                if (user==donor && !severed) {
                    h.assertTrue(axe.getTag().hasUUID(THROWN),"No native flight UUID at hold "+hold);
                    shot=level.getEntity(axe.getTag().getUUID(THROWN));
                    h.assertTrue(shot!=null,"No matching native axe entity");
                    if (type==null) type=shot.getType();
                } else clearMarker(); // Before any inventory tick can repair a stale marker.
                var list=level.getEntities(user,user.getBoundingBox().inflate(6),e->e.getType()==type && !e.isRemoved());
                h.assertTrue(list.size()==(severed ? 0 : 1) && (shot==null || list.contains(shot)),
                        "Unexpected flight count at hold "+hold+" severed="+severed+" "+list);
                if (severed) return 0;
                shot=list.get(0);
                verify(shot,user,hold);
                level.tickNonPassenger(shot);
                float damage=cow.getMaxHealth()-cow.getHealth();
                var source=cow.getLastDamageSource();
                h.assertTrue(damage>0 && source!=null && source.getEntity()==user && source.getDirectEntity()==shot,
                        "Missing native impact or wrong attribution at hold "+hold+" damage="+damage+" source="+source);
                for (int n=0;n<48 && !shot.isRemoved();n++) level.tickNonPassenger(shot);
                h.assertTrue(shot.isRemoved() && shot.position().distanceToSqr(user.getEyePosition().add(0,-.4,0))<1e-6,
                        "Did not return to current user "+shot.position());
                clearMarker();
                h.assertTrue(recipient.getInventory().countItem(axe.getItem())==0,"Return duplicated the axe");
                return damage;
            } finally {
                if (shot!=null && !shot.isRemoved()) shot.discard();
                cow.discard();
            }
        }

        private ItemStack viaChicken(ItemStack cut) {
            var hen=EntityType.CHICKEN.create(level);
            hen.moveTo(recipient.getX(),recipient.getY()+8,recipient.getZ(),0,0);
            hen.setNoAi(true);
            var cow=EntityType.COW.create(level);
            cow.setPos(hen.getEyePosition().add(0,-cow.getBbHeight()/2,3));
            Entity shot=null;
            try {
                h.assertTrue(level.addFreshEntity(hen) && level.addFreshEntity(cow),"Cannot place non-player test");
                var bird=ConceptRules.entity(donor,hen);
                give(h,bird,cut);
                ActionRoutes.natural(hen,false);
                var list=level.getEntities(hen,hen.getBoundingBox().inflate(4),e->e.getType()==type && !e.isRemoved());
                h.assertTrue(list.size()==1 && ShotOwner.owner(list.get(0))==hen,"No cast owned by the hen");
                shot=list.get(0);
                level.tickNonPassenger(shot);
                h.assertTrue(hen.isAlive() && !cow.isAlive(),"Non-player cast missed or hit its own host");
                hen.setPos(hen.position().add(-3,0,0));
                for (int n=0;n<80 && !shot.isRemoved();n++) level.tickNonPassenger(shot);
                h.assertTrue(shot.isRemoved() && shot.distanceToSqr(hen)<1,"Did not follow moving hen on return");
                System.out.println("RETURN_CAST_HEN natural=1 impact=1 self=0 catch=moving_host");
                return reload(take(h,bird,"take/use_shot",""));
            } finally {
                if (shot!=null && !shot.isRemoved()) shot.discard();
                hen.discard();
                cow.discard();
            }
        }

        private void transfer(int hold,float damage) {
            String part=hold==0 ? "use_shot" : "release_shot";
            String slot=BuiltInRegistries.ENTITY_TYPE.getKey(type)+(hold==0 ? "@left"
                    : "@"+hold+ReleaseSamples.mode(UseEmissions.key(axe,true)));
            var stick=new ItemStack(Items.STICK);
            give(h,held(donor,stick),reload(take(h,held(donor,axe),part+"/item",slot)));
            stick=reload(stick);
            recipient.setItemInHand(MAIN_HAND,stick);
            cast(donor,hold,true);
            cast(donor,6,false); // The same entity from a different charge must still work.
            if (hold!=0) cast(donor,0,false);
            h.assertTrue(cast(recipient,hold,false)==damage && stick.getCount()==1,"Transferred damage or count changed");
            var cut=reload(take(h,held(recipient,stick),"take/"+part,""));
            give(h,held(donor,axe),hold==0 ? viaChicken(cut) : cut);
            h.assertTrue(!ToolRatings.altered(axe) && MiningGrants.on(stick)==null,"Incomplete launcher return");
            cast(recipient,hold,true);
            h.assertTrue(cast(donor,hold,false)==damage,"Restored damage changed");
            System.out.println("RETURN_CAST_"+(hold==0 ? "LEFT" : "HEAVY")+" "+slot+" donor=1/0/1 stick=1/0"
                    +" damage="+damage+" rebound=server+visual caught=1 display=clean uuid=cleared");
        }
    }

    @GameTest(template="arena",batch="return_cast",timeoutTicks=140)
    public static void transferReturningAxe(GameTestHelper h) {
        ready(h,()->{
            try (var probe=new ReturnProbe(h)) {
                float light=probe.cast(probe.donor,0,false);
                float heavy=probe.cast(probe.donor,13,false);
                probe.transfer(0,light);
                probe.transfer(13,heavy);
            }
            h.succeed();
        });
    }
}
