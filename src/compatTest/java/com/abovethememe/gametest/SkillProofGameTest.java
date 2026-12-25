package com.abovethememe.gametest;

import com.abovethememe.core.conceptknife.*;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.UUID;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class SkillProofGameTest {
    private static List<Entity> shots(FakePlayer user) {
        return user.serverLevel().getEntitiesOfClass(Entity.class,user.getBoundingBox().inflate(6),p->"alexsmobs:sand_shot".equals(String.valueOf(ForgeRegistries.ENTITY_TYPES.getKey(p.getType()))));
    }

    @GameTest(template="arena",batch="skill_blind_item",timeoutTicks=100)
    public static void previouslyUnmappedUseChecksTheRealInventory(GameTestHelper h) {
        CarrierArena.whenTracking(h,()->{
            var level=h.getLevel();
            var user=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"PocketQA"));
            var pos=h.absolutePos(new BlockPos(5,4,5));
            user.moveTo(pos.getX()+.5,pos.getY(),pos.getZ()+.5,0,0);
            user.setGameMode(GameType.SURVIVAL);
            user.getAbilities().mayBuild=true;
            var id="alexsmobs:pocket_sand";
            var source=new ItemStack(ForgeRegistries.ITEMS.getValue(ResourceLocation.tryParse(id)));
            h.assertTrue(!source.isEmpty(),"Source not installed");
            user.setItemInHand(MAIN_HAND,source);
            user.getInventory().setItem(5,new ItemStack(Items.SAND,2));
            source.use(level,user,MAIN_HAND);
            var fired=shots(user);
            int ammo=user.getInventory().countItem(Items.SAND);
            h.assertTrue(fired.size()==1 && ammo==1,"Original requires a different gesture or resource");
            var type=fired.get(0).getType();
            fired.forEach(Entity::discard);
            user.getCooldowns().removeCooldown(source.getItem());
            var row=ItemMechanicInspector.collectItemEntries(source).stream().filter(r->r.keyId().equals("item_power:"+id))
                    .findFirst().orElseThrow();
            h.assertTrue(row.detail().contains("声明字段与实测相符")
                    && ItemMechanicInspector.collectItemEntries(source).stream()
                    .filter(e->e.keyId().equals("item_power:"+id)).count()==1,"Declaration missing or doubled "+row.detail());
            System.out.println("DECLARATION_OK "+id+" one native callback");
            h.assertTrue(row.detail().contains("minecraft:sand ×1") && row.detail().contains("alexsmobs:sand_shot"),"Incomplete blind observation "+row.detail());
            var paper=ItemMechanicInspector.severItemTrait(user,source,row.kind(),row.traitBit(),row.keyId());
            source.use(level,user,MAIN_HAND);
            h.assertTrue(!paper.isEmpty() && shots(user).isEmpty() && user.getInventory().countItem(Items.SAND)==1,"Original still fires after cut");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(stick,ItemStack.of(paper.save(new CompoundTag()))),"Cannot graft");
            user.setItemInHand(MAIN_HAND,stick);
            stick.use(level,user,MAIN_HAND);
            var moved=shots(user);
            h.assertTrue(moved.size()==1 && moved.get(0).getType()==type && user.getInventory().countItem(Items.SAND)==0,
                    "Missing original projectile or resource cost "+moved);
            moved.forEach(Entity::discard);
            var checked=ItemMechanicInspector.collectItemEntries(source).stream().filter(e->e.keyId().equals("item_power:"+id))
                    .findFirst().orElseThrow();
            h.assertTrue(checked.title().contains("原生可用") && checked.detail().contains("minecraft:stick"),
                    "No evidence for verified transfer "+checked.title()+" "+checked.detail());
            var back=ItemMechanicInspector.severItemTrait(stick,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"ungraft:0");
            var book=new ItemStack(Items.BOOK);
            h.assertTrue(!back.isEmpty() && ConceptItemGrafting.graftTraitOntoItem(book,back),"Lost recut");
            user.setItemInHand(MAIN_HAND,book);
            user.getCooldowns().removeCooldown(source.getItem());
            h.runAfterDelay(35,()->{
                book.use(level,user,MAIN_HAND);
                h.assertTrue(shots(user).isEmpty(),"Created a shot without ammunition");
                user.getInventory().setItem(5,new ItemStack(Items.SAND,1));
                user.getCooldowns().removeCooldown(source.getItem());
                book.use(level,user,MAIN_HAND);
                var rearmed=shots(user);
                h.assertTrue(rearmed.size()==1 && user.getInventory().countItem(Items.SAND)==0
                        && ConceptItemGrafting.createGraftedProxyStack(book).getDamageValue()==3,"Retry did not pay the real cost");
                rearmed.forEach(Entity::discard);
                System.out.println("SKILL_PROOF blind="+id+" origin=1 cut=0 stick=1 bookNoAmmo=0 resupply=1 wear=3 itemCost=1 type="
                        +ForgeRegistries.ENTITY_TYPES.getKey(type)+" observed="+row.detail().split("\\n")[0]);
                var returned=ItemMechanicInspector.severItemTrait(book,OpenTraitSeverScreenPacket.KIND_ITEM_SPECIAL,0,"ungraft:0");
                h.assertTrue(ConceptItemGrafting.graftTraitOntoItem(source,returned)
                    && !ItemMechanicInspector.isSpecialSevered(source)
                    && ConceptItemGrafting.getGraftedTraitsTag(source).isEmpty(),
                    "Original mechanism must be restored without an extra graft");
                user.setItemInHand(MAIN_HAND,source);
                user.getInventory().setItem(5,new ItemStack(Items.SAND,1));
                // The FakePlayer is not in the server player list. Its vanilla item timers do not tick with the world.
                h.runAfterDelay(8,()->{
                    for (int tick=0;tick<8;tick++) user.getCooldowns().tick();
                    source.use(level,user,MAIN_HAND);
                    var restored=shots(user);
                    h.assertTrue(restored.size()==1 && restored.get(0).getType()==type
                            && user.getInventory().countItem(Items.SAND)==0
                            && source.getDamageValue()==4,"Return shots="+restored.size()+" wear="+source.getDamageValue()+" cooldown="+user.getCooldowns().isOnCooldown(source.getItem()));
                    restored.forEach(Entity::discard);
                    System.out.println("SKILL_RETURN "+id+" origin=1 stick=1 book=1 returned=1 wear=4");
                    h.succeed();
                });
            });
        });
    }
}
