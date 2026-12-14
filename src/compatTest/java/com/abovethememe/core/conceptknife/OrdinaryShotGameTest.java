package com.abovethememe.core.conceptknife;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class OrdinaryShotGameTest {
    private static final String SAND="alexsmobs:sand_shot";
    private static final ToolRatings RULE=new ToolRatings();

    private static Entity collect(GameTestHelper h,ServerPlayer owner,int count,boolean borrowed) {
        var list=h.getLevel().getEntities((Entity)null,new AABB(owner.position(),owner.position()).inflate(4),
                e->!e.isRemoved() && SAND.equals(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).toString()));
        h.assertTrue(list.size()==count,"Wrong number of sand shots "+list);
        if (list.isEmpty()) return null;
        var e=list.get(0);
        h.assertTrue(!(e instanceof Projectile) && ShotOwner.plain(e) && ShotOwner.belongs(e,owner.getUUID())
                && KnifeCombatMemory.isReplay(e)==borrowed,"Wrong non-projectile ownership");
        try {
            var field=e.getClass().getDeclaredField("ownerNetworkId");
            field.setAccessible(true);
            h.assertTrue(field.getInt(e)==owner.getId(),"Wrong visual shooter");
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
        e.discard();
        return e;
    }

    private static ItemStack detach(GameTestHelper h,ServerPlayer user,ItemStack stack,boolean granted) {
        var f=held(user,stack);
        String prefix=ToolRatings.PREFIX+(granted ? "take/use_shot/" : "use_shot/item/");
        var rows=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith(prefix)
                && !r.severed() && (granted || r.keyId().endsWith(SAND))).toList();
        h.assertTrue(rows.size()==1,"Wrong number of extraction entries "+rows);
        String key=rows.get(0).keyId().substring(ToolRatings.PREFIX.length());
        var sheet=RULE.cut(f,key);
        h.assertTrue(!sheet.isEmpty() && RULE.cut(f,key).isEmpty(),"Duplicated extraction");
        return sheet;
    }

    private static void use(ServerPlayer user,ItemStack stack) {
        user.setItemInHand(MAIN_HAND,stack);
        user.getCooldowns().removeCooldown(stack.getItem());
        stack.use(user.level(),user,MAIN_HAND);
    }

    @GameTest(template="arena",batch="ordinary_shot",timeoutTicks=160)
    public static void pocketSandMovesWithoutThePocket(GameTestHelper h) {
        ready(h,()->{
            var pos=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,pos);
            var q=player(h,pos.east(2));
            var id=ResourceLocation.tryParse("alexsmobs:pocket_sand");
            var tool=new ItemStack(BuiltInRegistries.ITEM.getOptional(id).orElseThrow());
            p.getInventory().setItem(5,new ItemStack(Items.SAND,3));
            use(p,tool);
            var original=collect(h,p,1,false);
            var velocity=original.getDeltaMovement();
            h.assertTrue(velocity.lengthSqr()>.01 && p.getInventory().countItem(Items.SAND)==2,"No native sand paid");
            var row=ItemMechanicInspector.collectItemEntries(tool).stream().filter(r->r.keyId().equals("item_power:"+id)).toList();
            h.assertTrue(row.size()==1 && row.get(0).detail().contains("声明字段与实测相符"),"Declaration duplicated native entry");
            var sheet=detach(h,p,tool,false);
            use(p,tool);
            collect(h,p,0,false);
            h.assertTrue(p.getInventory().countItem(Items.SAND)==1 && tool.getDamageValue()==2
                    && p.getCooldowns().isOnCooldown(tool.getItem()),"Native cost or cooldown was moved with the sand");
            var stick=new ItemStack(Items.STICK);
            h.assertTrue(ConceptRules.apply(held(p,stick),sheet) && sheet.isEmpty(),"Cannot mount");
            stick=ItemStack.of(stick.save(new CompoundTag()));
            q.setYRot(-90);
            q.setXRot(-30);
            use(q,stick);
            var transferred=collect(h,q,1,true);
            h.assertTrue(!ShotOwner.belongs(transferred,p.getUUID()) && q.getInventory().countItem(Items.SAND)==0
                    && transferred.getDeltaMovement().distanceToSqr(velocity.xRot((float)Math.toRadians(30))
                    .yRot((float)Math.toRadians(90)))<1e-6,"Original owner, ammunition or trajectory leaked");
            h.assertTrue(HitEffects.slots(h.getLevel(),stick,ToolRatings.Part.USE_SHOT).isEmpty(),"Relearned a copy");
            var back=detach(h,q,stick,true);
            h.assertTrue(ConceptRules.apply(held(p,tool),back) && !ToolRatings.altered(tool),"Cannot return");
            use(q,stick);
            collect(h,q,0,false);
            use(p,tool);
            collect(h,p,1,false);
            h.assertTrue(p.getInventory().countItem(Items.SAND)==0 && tool.getDamageValue()==3,"Wrong cost on return");
            System.out.println("LOOSE_SAND plain=alexsmobs:sand_shot donor=1/0/1 stick=1/0 owner=UUID+network aim=yaw+pitch wear=3 ammo=3/2/1/0");
            h.succeed();
        });
    }
}
