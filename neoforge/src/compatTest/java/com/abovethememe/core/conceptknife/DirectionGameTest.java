package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.LinkedHashSet;

import static net.minecraft.world.InteractionHand.OFF_HAND;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class DirectionGameTest {
    private static void flip(GameTestHelper h,Focus f,String kind,int value) {
        var row=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith("wiring:axis:"+kind+":")).findFirst().orElseThrow();
        var req=new SeverTraitRequestPacket(f.mode(),0,f.pos(),KIND_RULE,0,row.keyId()+"/"+value,0);
        h.assertTrue(ConceptRules.cut(f,req) && !ConceptRules.cut(f,req),"Edit failed or stale request accepted "+row);
    }

    private static ItemStack take(GameTestHelper h,Focus f,String start) {
        var dir=new DirectionRules();
        String key=ConceptRules.entries(f).stream().map(r->r.keyId()).filter(s->s.startsWith("direction:"+start))
                .findFirst().orElseThrow().substring(DirectionRules.PREFIX.length());
        var sheet=dir.cut(f,key);
        h.assertTrue(!sheet.isEmpty() && dir.cut(f,key).isEmpty(),"Repeat cut "+key);
        return sheet;
    }

    @GameTest(template="arena",batch="directions",timeoutTicks=90)
    public static void tradeDirectionsBetweenXpAndStone(GameTestHelper h) {
        ready(h,()->{
            var level=h.getLevel();
            var pos=h.absolutePos(new BlockPos(5,4,4));
            level.setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
            var p=player(h,pos.north(2));
            var stone=ConceptRules.block(p,pos);
            var apple=held(p,new ItemStack(Items.APPLE));
            attach(h,apple,new RelationCuts().cut(ConceptRules.self(p),"xp"));
            var orb=new ExperienceOrb(level,p.getX()+3,p.getY()+.8,p.getZ(),7);
            level.addFreshEntity(orb);
            RelationCuts.attract(p,apple.stack());
            double pull=orb.getDeltaMovement().x;
            var xp=take(h,apple,"split/radial/");
            orb.setDeltaMovement(Vec3.ZERO);
            RelationCuts.attract(p,apple.stack());
            h.assertTrue(pull<0 && orb.getDeltaMovement().lengthSqr()==0,"XP pull did not stop");

            var original=JsonTraitPaperItem.createItemSpecialPaper("item_prop:max_stack:64","高堆叠","石头");
            var saved=ConceptRules.snapshot(original);
            attach(h,stone,original);
            var drop=new ItemEntity(level,pos.getX()+3.5,pos.getY()+.5,pos.getZ()+.5,new ItemStack(Items.DIAMOND));
            drop.setNoGravity(true);
            drop.setDeltaMovement(Vec3.ZERO);
            level.addFreshEntity(drop);
            h.runAfterDelay(6,()->{
                h.assertTrue(drop.getDeltaMovement().x<0,"Stone did not attract");
                var radial=take(h,stone,"split/radial/");
                drop.setDeltaMovement(Vec3.ZERO);
                flip(h,held(p,radial),"radial",1);
                attach(h,apple,radial);
                RelationCuts.attract(p,apple.stack());
                h.assertTrue(orb.getDeltaMovement().x>0,"Transferred direction did not repel XP");
                flip(h,apple,"radial",0);
                RelationCuts.attract(p,apple.stack());
                h.assertTrue(orb.getDeltaMovement().x<0,"XP failed to restore");
                h.runAfterDelay(6,()->{
                    h.assertTrue(drop.getDeltaMovement().lengthSqr()==0,"Field kept applying while detached");
                    flip(h,held(p,xp),"radial",1);
                    attach(h,stone,xp);
                    var tag=new CompoundTag();
                    ActionSites.get(level).save(tag);
                    var copy=new ActionSites();
                    copy.load(tag);
                    h.assertTrue(DirectionRules.sign(copy.magnets.at(pos).original())==-1,"Lost sign on reload");
                    h.runAfterDelay(6,()->{
                        h.assertTrue(drop.getDeltaMovement().x>0,"Stone did not repel");
                        flip(h,stone,"radial",0);
                        var back=take(h,stone,"field/");
                        h.assertTrue(saved.equals(ConceptRules.data(back)),"Changed original paper");
                        System.out.println("DIRECTION_RADIAL_OK XP and stone: pull, no force, swap, repel, restore, saved");
                        h.succeed();
                    });
                });
            });
        });
    }

    @GameTest(template="arena",batch="directions",timeoutTicks=90)
    public static void gravityWithoutChangingStrength(GameTestHelper h) {
        ready(h,()->{
            var p=player(h,h.absolutePos(new BlockPos(5,6,4)));
            var self=ConceptRules.self(p);
            var attr=GravityAxis.attribute(p);
            double base=attr.getValue();
            var axis=take(h,self,"split/vertical/");
            h.assertTrue(base>0 && attr.getValue()==0,"Missing direction still accelerates");
            flip(h,held(p,axis),"vertical",1);
            attach(h,self,axis);
            p.setDeltaMovement(Vec3.ZERO);
            p.travel(Vec3.ZERO);
            double up=p.getDeltaMovement().y;
            h.assertTrue(attr.getValue()==-base && up>0,"No upward gravity "+attr.getValue()+" velocity "+up);
            flip(h,self,"vertical",0);
            p.setDeltaMovement(Vec3.ZERO);
            p.travel(Vec3.ZERO);
            h.assertTrue(attr.getValue()==base && GravityAxis.state(p)==0 && p.getDeltaMovement().y<0,"Original gravity missing");
            System.out.println("DIRECTION_GRAVITY_OK "+base+" -> 0 -> "+(-base)+" -> "+base+" velocities "+up+" / "+p.getDeltaMovement().y);
            h.succeed();
        });
    }

    private static ItemStack effect(String id) {
        return JsonTraitPaperItem.createEffectTraitPaper(ResourceLocation.tryParse("minecraft:instant_"+id),0,1,"反转");
    }
    private static void cast(GameTestHelper h,ServerPlayer p) {
        var skills=new LinkedHashSet<String>();
        CarrierEffects.appendEquipped(p,skills);
        String address=skills.iterator().next().split("\\|")[1];
        h.assertTrue(CarrierEffects.cast(p.serverLevel(),p,address),"Cast failed "+address);
    }

    // Only skip the initial grace period on this test player, never in the gameplay callback.
    private static void clearSpawnProtection(ServerPlayer p) {
        for (String name:new String[]{"spawnInvulnerableTime","f_8920_"}) {
            try {
                var field=ServerPlayer.class.getDeclaredField(name);
                field.setAccessible(true);
                field.setInt(p,0);
                return;
            } catch (ReflectiveOperationException ignored) {}
        }
        throw new AssertionError("Spawn protection field not found");
    }

    @GameTest(template="arena",batch="directions",timeoutTicks=90)
    public static void sameTargetThroughInstantEffectFlips(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,3));
            var stub=player(h,pos);
            var level=h.getLevel();
            // FakePlayer rejects every damage source. Keep it as the invulnerability control.
            var p=new ServerPlayer(level.getServer(),level,stub.getGameProfile(),net.minecraft.server.level.ClientInformation.createDefault());
            p.connection=stub.connection;
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            p.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,12);
            p.setYHeadRot(0);
            clearSpawnProtection(p);
            var cow=witness(h,pos);
            p.setXRot(12);
            p.setHealth(12);
            cow.setHealth(5);
            var heal=effect("health");
            flip(h,held(p,heal),"heal",1);
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,heal),"Effect graft failed");
            stub.setHealth(12);
            stub.setItemInHand(OFF_HAND,stick.copy());
            cast(h,stub);
            h.assertTrue(stub.getHealth()==12,"Bypassed immunity");
            p.setItemInHand(OFF_HAND,stick);
            p.invulnerableTime=0;
            var server=level.getServer();
            boolean pvp=server.isPvpAllowed();
            try {
                // An instant potion is attributed to its caster. Check both vanilla server policies.
                server.setPvpAllowed(false);
                cast(h,p);
                h.assertTrue(p.getHealth()==12,"Ignored PvP protection");
                server.setPvpAllowed(true);
                cast(h,p);
            } finally {
                server.setPvpAllowed(pvp);
            }
            h.assertTrue(p.getHealth()==6 && cow.getHealth()==5,"Self target changed "+p.getHealth()+" cow "+cow.getHealth());
            flip(h,held(p,stick),"heal",0);
            cast(h,p);
            h.assertTrue(p.getHealth()==10 && cow.getHealth()==5,"Original heal not restored");

            var rod=new ItemStack(Items.BLAZE_ROD);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(rod,effect("damage")),"Harm graft failed");
            p.setItemInHand(OFF_HAND,rod);
            var saved=ConceptRules.snapshot(rod);
            flip(h,held(p,rod),"harm",1);
            cast(h,p);
            h.assertTrue(cow.getHealth()==9 && p.getHealth()==10,"Aim target changed");
            flip(h,held(p,rod),"harm",0);
            cow.invulnerableTime=0;
            cast(h,p);
            h.assertTrue(cow.getHealth()==3 && p.getHealth()==10 && saved.equals(ConceptRules.data(rod)),
                    "Harm not restored "+cow.getHealth()+" "+ConceptRules.data(rod));
            System.out.println("DIRECTION_EFFECT_OK pvpOff 12->12 immune 12->12 self 12->6->10 aimed cow 5->9->3 restored item");
            h.succeed();
        });
    }
}
