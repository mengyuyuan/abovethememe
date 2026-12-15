package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.core.conceptknife.ToolRatings.Part;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.duration;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.core.conceptknife.WearRouteGameTest.wear;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;

/** Controlled callbacks with real survival durability loss. Both platforms
 * have a damageable brush with an onUseTick callback. */
final class WearRouteGameTestCases {
    private final GameTestHelper h;
    private final ServerLevel level;
    private final ServerPlayer owner,user;
    private final ItemStack tool=new ItemStack(Items.BRUSH);
    private final String id=BuiltInRegistries.ITEM.getKey(tool.getItem()).toString();
    private final Focus source;

    WearRouteGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        owner=player(h,h.absolutePos(new BlockPos(3,4,2)));
        user=player(h,h.absolutePos(new BlockPos(3,4,6)));
        ConceptRules.write(tool).putString("mode","wear_route_"+owner.getStringUUID());
        tool.setDamageValue(12);
        owner.setItemInHand(MAIN_HAND,tool);
        owner.setItemInHand(OFF_HAND,tool.copy());
        source=held(owner,tool);
    }

    private void check(ItemStack stack,int expected,String stage) {
        h.assertTrue(!stack.isEmpty() && stack.getDamageValue()==expected,
                stage+" expected damage "+expected+", got "+stack.getDamageValue()+" on "+stack);
    }

    private void press(int expected) {
        var twin=owner.getOffhandItem();
        int before=tool.getDamageValue(),other=twin.getDamageValue();
        try (var ignored=AbilitySource.enter(owner,tool,-1)) {
            UseEmissions.invoke(tool,owner,false,true,()->{
                wear(tool,owner,MAIN_HAND,3);
                wear(twin,owner,OFF_HAND,1);
                return true;
            });
        }
        check(tool,before+expected,"Native press");
        check(twin,other+1,"Unrelated stack in the same callback");
    }

    private void flip(Focus f,boolean reverse) {
        String prefix=DirectionRules.EDIT+"wear:"+(reverse ? 0 : 1)+":direct/";
        var keys=ConceptRules.entries(f).stream().map(row->row.keyId()).filter(k->k.startsWith(prefix)).toList();
        h.assertTrue(keys.size()==1,"Expected one "+prefix+", got "+keys);
        String request=keys.get(0)+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(f,request) && !ActionRoutes.configure(f,request),
                "Rejected direction or accepted stale edit "+request);
    }

    private ItemStack detach(Focus f,String ticket) {
        var paper=take(h,f,"take/use_wear","");
        h.assertTrue(ticket.equals(ConceptRules.key(paper)) && MiningGrants.read(f)==null,"Changed or duplicate wear ticket");
        return reload(paper);
    }

    private String cast() {
        String spec=NativeMobMechanicEngine.collectAllAvailableActiveSkills(user).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        h.assertTrue(NativeMobMechanicEngine.castSkillSpec(level,user,spec),"Missing wear cast");
        return spec;
    }

    // Some tools write Damage themselves and also charge via hurtAndBreak.
    // The internal setter of hurtAndBreak must not count as a third operation.
    private void mixed(int expected) {
        int before=tool.getDamageValue();
        try (var ignored=AbilitySource.enter(owner,tool,-1)) {
            UseEmissions.invoke(tool,owner,false,true,()->{
                tool.setDamageValue(tool.getDamageValue()+2);
                wear(tool,owner,MAIN_HAND,1);
                tool.setDamageValue(tool.getDamageValue()-1);
                return true;
            });
        }
        check(tool,before+expected-1,"Mixed wear with independent repair");
    }

    void directAndBreak() {
        mixed(3);
        var paper=take(h,source,"use_wear/item",id);
        String ticket=ConceptRules.key(paper);
        mixed(0);
        var host=new ItemStack(Items.IRON_PICKAXE);
        var other=new ItemStack(Items.IRON_PICKAXE);
        give(h,held(owner,host),reload(paper));
        user.setItemInHand(MAIN_HAND,host);
        user.setItemInHand(OFF_HAND,other);
        host.use(level,user,MAIN_HAND);
        check(host,3,"Real and direct cost counted once each");
        host.setDamageValue(host.getMaxDamage()-1);
        host.use(level,user,MAIN_HAND);
        h.assertTrue(host.isEmpty(),"Mounted tool did not break");
        check(other,0,"Remaining charges spilled over after break");
        var receipt=user.getInventory().items.stream().filter(s->ticket.equals(ConceptRules.key(s))).toList();
        h.assertTrue(receipt.size()==1 && receipt.get(0).getCount()==1,"Expected one ticket after break");
        var back=receipt.get(0).split(1);
        flip(held(owner,back),true);
        give(h,source,reload(back));
        mixed(-3);
        System.out.println("WEAR_ROUTE_DIRECT setter=2 native=1 repair=kept total=3/0/-3 break=1 refund=1 spill=0");
        h.succeed();
    }

    void carriers() {
        press(3);
        var paper=take(h,source,"use_wear/item",id);
        String ticket=ConceptRules.key(paper);
        press(0);
        var main=new ItemStack(Items.IRON_PICKAXE);
        var off=main.copy();
        give(h,held(owner,off),reload(paper));
        off=reload(off);
        var host=held(owner,off);
        user.setItemInHand(MAIN_HAND,main);
        user.setItemInHand(OFF_HAND,off);
        off.use(level,user,OFF_HAND);
        check(off,3,"Offhand host");
        cast();
        check(off,6,"Offhand selector");
        check(main,0,"Same item in the other hand");
        flip(host,true);
        main.setDamageValue(6);
        off.setDamageValue(1);
        off.use(level,user,OFF_HAND);
        check(off,0,"Repair capped at full durability");
        check(main,6,"Repair leaked to main hand");
        flip(host,false);

        var body=ConceptRules.entity(owner,user);
        give(h,body,detach(host,ticket));
        off.use(level,user,OFF_HAND);
        check(off,0,"Former host");
        String old=cast();
        check(main,9,"Body selects main hand");
        check(off,0,"Body ignored main hand");

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(7,4,2));
        var bird=ConceptRules.entity(owner,hen);
        give(h,bird,detach(body,ticket));
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(level,user,old),"Former player retained wear");
        hen.setNoAi(true);
        var helmet=new ItemStack(Items.IRON_HELMET);
        hen.setItemSlot(EquipmentSlot.HEAD,helmet);
        lay(h,hen,hen.blockPosition());
        check(helmet,3,"Egg selects armor");

        var at=user.blockPosition().below();
        level.setBlockAndUpdate(at,Blocks.BRICKS.defaultBlockState());
        var floor=ConceptRules.block(owner,at);
        give(h,floor,detach(bird,ticket));
        hen.discard();
        user.setItemInHand(MAIN_HAND,new ItemStack(Items.STICK));
        user.setItemSlot(EquipmentSlot.FEET,new ItemStack(Items.IRON_BOOTS));
        user.move(MoverType.SELF,new Vec3(0,-.1,0));
        check(off,3,"Visitor selects offhand");
        ActionSites.stepped(level,at,user);
        check(off,3,"Repeat contact");
        check(user.getItemBySlot(EquipmentSlot.FEET),0,"Offhand must precede armor");

        var apple=new ItemStack(Items.APPLE);
        give(h,held(owner,apple),detach(floor,ticket));
        user.getFoodData().setFoodLevel(8);
        user.setItemInHand(MAIN_HAND,apple);
        apple.use(level,user,MAIN_HAND);
        user.stopUsingItem();
        check(off,3,"Interrupted meal");
        user.setItemInHand(OFF_HAND,ItemStack.EMPTY);
        user.setItemSlot(EquipmentSlot.FEET,ItemStack.EMPTY);
        finish(user,apple);
        var inventory=user.getInventory();
        var receipt=inventory.items.stream().filter(s->ticket.equals(ConceptRules.key(s))).toList();
        h.assertTrue(apple.isEmpty() && user.getFoodData().getFoodLevel()==12 && receipt.size()==1,
                "Meal without equipment must return one paper and keep nutrition");
        var returned=inventory.removeItemNoUpdate(inventory.items.indexOf(receipt.get(0)));
        flip(held(owner,returned),true);
        give(h,source,reload(returned));
        check(tool,15,"Borrowers changed original durability");
        press(-3);
        var back=take(h,source,"use_wear/item",id);
        flip(held(owner,back),false);
        give(h,source,reload(back));
        press(3);
        h.assertTrue(!ToolRatings.altered(tool),"Wear did not return to original");

        // A successful survival meal spends its own ticket.
        var food=new ItemStack(Items.APPLE);
        var finalPaper=take(h,source,"use_wear/item",id);
        String finalTicket=ConceptRules.key(finalPaper);
        give(h,held(owner,food),finalPaper);
        user.setItemInHand(OFF_HAND,off);
        finish(user,food);
        check(off,6,"Completed meal");
        h.assertTrue(food.isEmpty() && inventory.items.stream().noneMatch(s->finalTicket.equals(ConceptRules.key(s))),
                "Successful meal returned a duplicate");
        System.out.println("WEAR_ROUTE_CARRIERS controlled brush=3/0/-3/3 twin=1 off=3+3 repair=1->0 body=3 egg=3 step=3/0 apple=0/3 refund=1");
        h.succeed();
    }

    private void nativeWaves(int middle) {
        owner.startUsingItem(MAIN_HAND);
        h.assertTrue(owner.getUseItem()==tool,"Brush never started");
        try {
            for (int tick:new int[]{1,4,8}) {
                int before=tool.getDamageValue(),left=duration(tool,owner)-tick;
                int amount=tick==1 ? 1 : 3;
                try (var ignored=AbilitySource.enter(owner,tool,left)) {
                    UseEmissions.tick(tool,owner,left,()->wear(tool,owner,MAIN_HAND,amount));
                }
                check(tool,before+(tick==4 ? middle : amount),"Native wear at tick "+tick);
            }
        } finally { owner.stopUsingItem(); }
    }

    void waves() {
        nativeWaves(3);
        String slot=id+HeldPulse.suffix(UseEmissions.key(tool,Part.HOLD_WEAR));
        var middle=take(h,source,"hold_wear/item",slot+"!4");
        nativeWaves(0);
        flip(held(owner,middle),true);
        give(h,source,reload(middle));
        nativeWaves(-3);
        press(3);

        // Identical samples at 4 and 8 must keep distinct signs after reload.
        var stick=new ItemStack(Items.STICK);
        give(h,held(owner,stick),take(h,source,"hold_wear/item",slot));
        stick=reload(stick);
        var pick=new ItemStack(Items.IRON_PICKAXE);
        pick.setDamageValue(9);
        user.setItemInHand(MAIN_HAND,stick);
        user.setItemInHand(OFF_HAND,pick);
        stick.use(level,user,MAIN_HAND);
        try {
            h.assertTrue(user.getUseItem()==stick,"Held grant did not start");
            check(pick,9,"Premature wear");
            for (int tick=1;tick<=8;tick++) {
                stick.onUseTick(level,user,duration(stick,user)-tick+1);
                check(pick,tick>=4 && tick<8 ? 7 : 10,"Held wear at tick "+tick);
            }
        } finally { user.stopUsingItem(); }
        var host=held(owner,stick);
        var wave=take(h,host,"hold_wear","/wave@held!4");
        flip(held(owner,wave),false);
        give(h,host,reload(wave));
        give(h,source,reload(take(h,host,"take/hold_wear","")));
        nativeWaves(3);
        h.assertTrue(!ToolRatings.altered(tool) && MiningGrants.read(host)==null,"Residual wear wave");
        System.out.println("WEAR_ROUTE_WAVES controlled ticks=1,4,8 native=1,3,3 middle=3/0/-3/3 held=1,-3,3 press=3 restored=1");
        h.succeed();
    }
}
