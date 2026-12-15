package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.give;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.take;
import static com.abovethememe.item.JsonTraitPaperItem.KIND_EFFECT;
import static com.abovethememe.item.JsonTraitPaperItem.TAG_PAPER_KIND;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_ENTITY;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

/** Follow a single ordinary, live-cut effect across living, held, equipped, block and edible hosts. */
final class DoseBodyGameTestCases {
    private final GameTestHelper h;
    private final ServerPlayer owner,wearer;
    private final LivingEntity witness,attacker;
    private final String id;
    private final MobEffectInstance dose;

    DoseBodyGameTestCases(GameTestHelper h,String id) {
        this.h=h;
        this.id=id;
        var type=BuiltInRegistries.MOB_EFFECT.getOptional(ResourceLocation.tryParse(id)).orElseThrow();
        var flags=new CompoundTag();
        flags.putBoolean("effect_ambient",true);
        flags.putBoolean("effect_visible",false);
        flags.putBoolean("effect_icon",true);
        dose=CarrierEffects.instance(type,173,2,flags);
        var pos=h.absolutePos(new BlockPos(4,4,2));
        owner=player(h,pos);
        wearer=MealDamageGameTestCases.diner(h,pos.east(3));
        witness=h.spawn(EntityType.COW,h.relativePos(pos.south(3)));
        witness.moveTo(owner.getX(),owner.getEyeY()-witness.getEyeHeight(),owner.getZ()+3,180,0);
        attacker=h.spawn(EntityType.COW,h.relativePos(pos.east(5)));
    }

    private void verify(MobEffectInstance value,String stage) {
        h.assertTrue(value!=null && value.getEffect().equals(dose.getEffect()) && value.getDuration()==173
                        && value.getAmplifier()==2 && value.isAmbient() && !value.isVisible() && value.showIcon(),
                stage+" expected "+id+" III x173 ambient/hidden/icon, got "+value);
    }

    private void status(LivingEntity who,boolean expected,String stage) {
        var value=who.getEffect(dose.getEffect());
        if (expected) verify(value,stage);
        else h.assertTrue(value==null,stage+" got unexpected "+value);
        if (value!=null) who.removeEffect(dose.getEffect());
    }

    private ItemStack sever() {
        h.assertTrue(witness.addEffect(dose),"Failed to install test effect "+id);
        ConceptKnifeDispatcher.handleTraitSeverRequest(owner,new SeverTraitRequestPacket(MODE_ENTITY,
                witness.getId(),witness.blockPosition(),SeverTraitRequestPacket.ACTION_ACTIVE_EFFECT,0,id,0));
        status(witness,false,"Donor after cut");
        return collect();
    }

    private ItemStack collect() {
        var inv=owner.getInventory();
        for (int i=0;i<inv.getContainerSize();i++) {
            var tag=ConceptRules.data(inv.getItem(i));
            if (tag!=null && KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND))) return inv.removeItemNoUpdate(i);
        }
        throw new AssertionError("No ordinary paper for "+id);
    }

    private String row(Focus f,String axis,int value,String path) {
        String prefix=DirectionRules.EDIT+axis+":"+value+":direct/"+path+"/";
        var rows=ConceptRules.entries(f).stream().filter(e->!e.severed() && e.keyId().startsWith(prefix)).toList();
        h.assertTrue(rows.size()==1,"Missing or duplicate "+prefix);
        return rows.get(0).keyId();
    }

    private void edit(Focus paper,String axis,int value) {
        String request=row(paper,axis,0,"dose")+"/"+value;
        h.assertTrue(ActionRoutes.configure(paper,request) && !ActionRoutes.configure(paper,request),
                "Rejected edit or accepted stale request "+request);
    }

    private void ordinary(ItemStack paper) {
        var tag=ConceptRules.data(paper);
        h.assertTrue(paper.getCount()==1 && !ConceptRules.special(paper) && tag!=null
                && KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND)),"Expected one ordinary effect paper");
        verify(CarrierEffects.read(tag,""),"Recovered paper");
        var f=held(owner,paper);
        row(f,"landing",0,"dose");
        row(f,"recipient",0,"dose");
    }

    private void mount(ItemStack paper,Focus host,int trigger,int recipient) {
        ordinary(paper);
        var f=held(owner,paper);
        edit(f,"landing",trigger);
        edit(f,"recipient",recipient);
        give(h,host,reload(paper));
        row(host,"landing",trigger,"host/use_status");
        row(host,"recipient",recipient,"host/use_status");
    }

    private void strike(boolean hurt,boolean counter) {
        boolean accepted=wearer.hurt(h.getLevel().damageSources().mobAttack(attacker),2);
        h.assertTrue(accepted==hurt,"Wrong incoming damage result");
        status(attacker,counter,"Attacker");
        status(wearer,false,"Hurt player");
        status(witness,false,"Original donor");
        status(owner,false,"Knife owner");
    }

    void transfer() {
        var body=ConceptRules.entity(owner,wearer);
        mount(sever(),body,TriggerRoutes.HURT,RecipientRoutes.OTHER);
        wearer.invulnerableTime=0;
        strike(true,true);
        strike(false,false);

        var hen=h.spawn(EntityType.CHICKEN,new BlockPos(6,4,6));
        var yard=hen.blockPosition();
        var bird=ConceptRules.entity(owner,hen);
        mount(take(h,body,"take/use_status",""),bird,TriggerRoutes.USE,RecipientRoutes.SELF);
        wearer.invulnerableTime=0;
        strike(true,false);
        PistonDrive.landed(hen);
        status(hen,false,"Chicken landing");
        lay(h,hen,yard);
        status(hen,true,"Chicken egg");
        status(attacker,false,"Previous attacker");
        status(owner,false,"Chicken operator");

        var stick=new ItemStack(Items.STICK);
        mount(take(h,bird,"take/use_status",""),held(owner,stick),TriggerRoutes.USE,RecipientRoutes.LOOK);
        lay(h,hen,yard);
        status(hen,false,"Former chicken");
        stick=reload(stick);
        owner.setItemInHand(MAIN_HAND,stick);
        var skill=NativeMobMechanicEngine.collectAllAvailableActiveSkills(owner).stream()
                .filter(UseGrants::skill).findFirst().orElseThrow();
        stick.use(h.getLevel(),owner,MAIN_HAND);
        status(witness,true,"Aimed cow");
        status(owner,false,"Stick user");
        status(attacker,false,"Off-axis cow");
        status(wearer,false,"Former player");

        owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        wearer.setItemInHand(MAIN_HAND,stick);
        h.assertTrue(!NativeMobMechanicEngine.castSkillSpec(h.getLevel(),owner,skill),"Former holder still cast");
        status(witness,false,"Old aim after hand-off");
        attacker.moveTo(wearer.getX(),wearer.getEyeY()-attacker.getEyeHeight(),wearer.getZ()+2,180,0);
        wearer.setYHeadRot(0);
        stick.use(h.getLevel(),wearer,MAIN_HAND);
        status(attacker,true,"New holder's aim");
        status(witness,false,"Former holder's aim");
        status(wearer,false,"New holder");
        var back=take(h,held(owner,stick),"take/use_status","");
        ordinary(back);
        wearer.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
        owner.setItemInHand(MAIN_HAND,stick);
        stick.use(h.getLevel(),owner,MAIN_HAND);
        status(witness,false,"Removed dose");
        System.out.println("DOSE_BODY_TRANSFER effect="+id+" live_cut=1 attacker=1/0/0 egg=1/0 aim=1/0"
                +" stale_cast=0 new_aim=1 ordinary_returns=3 trigger_reset=1 recipient_reset=1 duration=173 amp=2 ambient=1 visible=0 icon=1");
        legacy(equipment(back),hen);
        h.succeed();
    }

    private ItemStack equipment(ItemStack paper) {
        var vest=new ItemStack(Items.IRON_CHESTPLATE);
        mount(paper,held(owner,vest),TriggerRoutes.HURT,RecipientRoutes.OTHER);
        wearer.setItemSlot(EquipmentSlot.CHEST,vest);
        wearer.invulnerableTime=0;
        strike(true,true);
        wearer.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
        wearer.invulnerableTime=0;
        strike(true,false);
        var back=take(h,held(owner,vest),"take/use_status","");
        ordinary(back);
        System.out.println("DOSE_WORN effect="+id+" worn=1 unequipped=0 ordinary=1");
        return back;
    }

    private void serve(ItemStack paper) {
        ordinary(paper);
        var pos=owner.blockPosition().west();
        h.getLevel().setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        var stone=ConceptRules.block(owner,pos);
        edit(held(owner,paper),"recipient",RecipientRoutes.SELF);
        give(h,stone,paper);
        ActionSites.stepped(h.getLevel(),pos,wearer);
        status(wearer,true,"Stone contact");
        status(owner,false,"Stone installer");
        var back=take(h,stone,"take/use_status","");
        ordinary(back);
        ActionSites.stepped(h.getLevel(),pos,owner);
        status(owner,false,"Removed stone dose");
        var apple=new ItemStack(Items.APPLE);
        edit(held(owner,back),"recipient",RecipientRoutes.SELF);
        give(h,held(owner,apple),back);
        finish(wearer,apple);
        status(wearer,true,"Apple");
        status(owner,false,"Food installer");
        h.assertTrue(apple.isEmpty(),"Mounted apple not consumed");
        System.out.println("DOSE_HOSTS effect="+id+" player=1 chicken=1 stick=1 chestplate=1 stone=1 apple=1 ticks=173 consumed=1");
    }

    private void legacy(ItemStack paper,LivingEntity hen) {
        var level=h.getLevel();
        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,wearer,paper)!=null,"Permanent player");
        h.assertTrue(wearer.hasEffect(dose.getEffect()),"Missing passive dose");
        ConceptKnifeDispatcher.severBorrowedTrait(level,owner,wearer,"eff:"+id);
        var restored=collect();
        ordinary(restored);
        status(wearer,false,"Former passive player");

        h.assertTrue(JsonTraitPaperItem.applyPaperPermanentlyToEntity(level,hen,restored)!=null,"Permanent mob");
        var cap=SeveredCapabilityProvider.get(hen).orElse(null);
        h.assertTrue(cap!=null && cap.getBorrowedPermanentEffects().containsKey(id)
                && hen.hasEffect(dose.getEffect()),"Unmodified passive dose missing");
        var bird=ConceptRules.entity(owner,hen);
        edit(bird,"landing",TriggerRoutes.LAND);
        h.assertTrue(!cap.getBorrowedPermanentEffects().containsKey(id),"Old renewal survived migration");
        status(hen,false,"Passive after migration");
        PistonDrive.landed(hen);
        status(hen,true,"Migrated passive");
        serve(take(h,bird,"take/use_status",""));

        // Old save with only an amplifier, plus an unrelated visible potion of the same type.
        cap.putBorrowedPermanentEffect(id,2);
        hen.addEffect(new MobEffectInstance(dose.getEffect(),91,2,false,true,true));
        ConceptKnifeDispatcher.severBorrowedTrait(level,owner,hen,"eff:"+id);
        var fallback=CarrierEffects.read(ConceptRules.data(collect()),"");
        h.assertTrue(fallback!=null && fallback.getEffect().equals(dose.getEffect())
                && fallback.getDuration()==400 && fallback.getAmplifier()==2,"Wrong pre-upgrade dose");
        var potion=hen.getEffect(dose.getEffect());
        h.assertTrue(potion!=null && potion.getDuration()==91 && potion.isVisible(),"Lost temporary potion");
        System.out.println("DOSE_BODY_PASSIVE effect="+id+" player_return=173 hen_passive=1/0 landing=1"
                +" amp_only_return=400 temporary=91");
    }
}
