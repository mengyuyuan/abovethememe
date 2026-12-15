package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.player;
import static com.abovethememe.core.conceptknife.ActionRouteGameTest.ready;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class ModContactGameTest {
    private static final String SYRINGE="spore:vampiric_syringe";

    private static LivingEntity target(GameTestHelper h,ServerPlayer p) {
        var cow=h.spawn(EntityType.COW,h.relativePos(p.blockPosition().south(2)));
        cow.moveTo(p.getX(),p.getEyeY()-cow.getEyeHeight(),p.getZ()+2,180,0);
        cow.getAttribute(Attributes.MAX_HEALTH).setBaseValue(80);
        cow.setHealth(40);
        cow.clearFire();
        cow.setDeltaMovement(Vec3.ZERO);
        return cow;
    }

    private static void regen(GameTestHelper h,LivingEntity who) {
        var effect=who.getEffect(MobEffects.REGENERATION);
        h.assertTrue(effect!=null && effect.getAmplifier()==1 && effect.getDuration()==400,
                "Syringe lost its original regeneration");
    }

    private static void inject(GameTestHelper h,ServerPlayer p,ItemStack syringe,boolean heal) {
        var cow=target(h,p);
        try {
            p.setItemInHand(MAIN_HAND,syringe);
            p.setHealth(8);
            int before=syringe.getCount();
            var result=syringe.interactLivingEntity(p,cow,MAIN_HAND);
            h.assertTrue(result==InteractionResult.PASS && syringe.getCount()==before-1,
                    "Syringe changed callback result or cost: "+result+" "+syringe);
            h.assertTrue(cow.getHealth()==(heal ? 44 : 40) && p.getHealth()==8,
                    "Contact healing: cow="+cow.getHealth()+" player="+p.getHealth());
            regen(h,cow);
        } finally { cow.discard(); }
    }

    private static void stick(GameTestHelper h,ServerPlayer q,ItemStack item,int heal,int poison,int fire) {
        var cow=target(h,q);
        try {
            q.setHealth(16); // Above the Forge's original ignition threshold.
            q.setItemInHand(MAIN_HAND,item);
            item.use(h.getLevel(),q,MAIN_HAND);
            var effect=cow.getEffect(MobEffects.POISON);
            h.assertTrue(cow.getHealth()==40+heal && cow.getRemainingFireTicks()==fire
                            && (poison==0 ? cow.getActiveEffects().isEmpty()
                            : cow.getActiveEffects().size()==1 && effect!=null && effect.getDuration()==poison && effect.getAmplifier()==0),
                    "Contact stick: hp="+cow.getHealth()+" fire="+cow.getRemainingFireTicks()+" effects="+cow.getActiveEffects());
            expect(h,cow,Vec3.ZERO,"Stick copied impact");
            h.assertTrue(q.getHealth()==16 && q.getActiveEffects().isEmpty() && !q.isOnFire()
                    && !q.getCooldowns().isOnCooldown(Items.STICK) && item.getCount()==1,"Stick copied side effects");
        } finally { cow.discard(); }
    }

    @GameTest(template="arena",batch="mod_contact",timeoutTicks=160)
    public static void syringeContact(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(3,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(5));
            var dose=tool(SYRINGE);
            dose.setCount(2);
            inject(h,p,dose,true);
            var from=held(p,dose);
            var stick=new ItemStack(Items.STICK);
            give(h,held(p,stick),reload(take(h,from,"use_heal/item","target/heal@entity")));
            stick(h,q,stick,4,0,0);
            give(h,from,take(h,held(p,stick),"take/use_heal",""));
            stick(h,q,stick,0,0,0);
            h.assertTrue(!ToolRatings.altered(dose),"Contact hole lingered on restored syringe");
            inject(h,p,dose,true);

            // Each callback consumes one dose. Cut fresh syringes for both routes.
            var cut=tool(SYRINGE);
            give(h,held(p,stick),take(h,held(p,cut),"use_heal/item","target/heal@entity"));
            inject(h,p,cut,false);
            stick(h,q,stick,4,0,0);
            var self=tool(SYRINGE);
            take(h,held(p,self),"use_heal/item","target/heal@entity");
            p.setItemInHand(MAIN_HAND,self);
            p.setHealth(8);
            self.use(h.getLevel(),p,MAIN_HAND);
            self.releaseUsing(h.getLevel(),p,self.getUseDuration()-12);
            p.stopUsingItem();
            h.assertTrue(p.getHealth()==12 && self.isEmpty(),"Contact cut also changed release healing or cost");
            regen(h,p);
            System.out.println("MOD_CONTACT_SYRINGE spore:vampiric_syringe contact=4/0/4 pass=kept stick=4/0 release=4 regen=400xII cost=1");
            h.succeed();
        });
    }

    private static void slam(GameTestHelper h,ServerPlayer p,ItemStack tool,boolean fire,boolean cut) {
        var at=p.blockPosition().below();
        h.getLevel().setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var hit=new BlockHitResult(Vec3.atCenterOf(at).add(0,.5,0),Direction.UP,at,false);
        p.setItemInHand(MAIN_HAND,tool);
        p.setHealth(6); // Infernal Forge only ignites targets at low health.
        p.getCooldowns().removeCooldown(tool.getItem());
        var cow=target(h,p);
        try {
            tool.useOn(new UseOnContext(p,MAIN_HAND,hit));
            h.assertTrue(cow.getHealth()<40 && cow.getDeltaMovement().y>0 && p.getCooldowns().isOnCooldown(tool.getItem()),
                    "Lost slam damage, lift or cooldown on "+tool+" hp="+cow.getHealth()+" motion="+cow.getDeltaMovement());
            var effect=cow.getEffect(MobEffects.POISON);
            h.assertTrue(fire || (cut ? effect==null : effect!=null && effect.getDuration()==40 && effect.getAmplifier()==0),
                    "Mossy Hammer poison: "+effect);
            h.assertTrue(!fire || cow.getRemainingFireTicks()==(cut ? 0 : 100),
                    "Infernal Forge fire: "+cow.getRemainingFireTicks());
        } finally { cow.discard(); }
    }

    private static void blockContact(GameTestHelper h,boolean fire) {
        var pos=h.absolutePos(new BlockPos(3,4,2));
        var p=player(h,pos);
        var q=player(h,pos.east(5));
        var item=tool(fire ? "cataclysm:infernal_forge" : "legendary_monsters:mossy_hammer");
        var part=fire ? "use_fire" : "use_status";
        var slot=fire ? "target/fire@block" : "target/minecraft:poison@block";
        var from=held(p,item);
        slam(h,p,item,fire,false);
        var sheet=take(h,from,part+"/item",slot);
        slam(h,p,item,fire,true);
        var stick=new ItemStack(Items.STICK);
        give(h,held(p,stick),reload(sheet));
        stick(h,q,stick,0,fire ? 0 : 40,fire ? 100 : 0);
        give(h,from,take(h,held(p,stick),"take/"+part,""));
        stick(h,q,stick,0,0,0);
        h.assertTrue(!ToolRatings.altered(item),"Contact hole lingered on "+item);
        slam(h,p,item,fire,false);
        System.out.println((fire ? "MOD_CONTACT_FORGE cataclysm:infernal_forge fire=100/0/100 stick=100/0"
                : "MOD_CONTACT_MOSS legendary_monsters:mossy_hammer poison=40/0/40 stick=40/0")+" damage=kept lift=kept cooldown=kept");
        h.succeed();
    }

    @GameTest(template="arena",batch="mod_contact",timeoutTicks=160)
    public static void mossyHammerContact(GameTestHelper h) {
        ready(h,()->blockContact(h,false));
    }

    @GameTest(template="arena",batch="mod_contact",timeoutTicks=160)
    public static void infernalForgeContact(GameTestHelper h) {
        ready(h,()->blockContact(h,true));
    }
}
