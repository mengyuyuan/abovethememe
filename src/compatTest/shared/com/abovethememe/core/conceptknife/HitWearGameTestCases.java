package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static com.abovethememe.core.conceptknife.UseMotionGameTestCases.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class HitWearGameTestCases {
    private static final String SWORD="iceandfire:hippogryph_sword";
    private static final String HIT=SWORD+"/"+SWORD, MINE=HIT+"@mine";
    private final GameTestHelper h;
    private final ServerPlayer donor,friend;

    HitWearGameTestCases(GameTestHelper h) {
        this.h=h;
        var pos=h.absolutePos(new BlockPos(4,4,2));
        donor=player(h,pos);
        friend=player(h,pos.south(4));
    }

    private Cow cow(ServerPlayer user,double x) {
        var victim=EntityType.COW.create(h.getLevel());
        victim.moveTo(user.getX()+x,user.getY(),user.getZ()+1.8,0,0);
        victim.setHealth(5);
        h.assertTrue(h.getLevel().addFreshEntity(victim),"Missing attack witness");
        return victim;
    }

    private void wear(ServerPlayer user,ItemStack item,int before,int delta,String stage) {
        h.assertTrue(user.getMainHandItem()==item && item.getCount()==1 && item.getDamageValue()==before+delta,
                stage+" expected "+before+" + "+delta+" got "+item+" damage="+item.getDamageValue());
    }

    private float attack(ServerPlayer user,ItemStack item,int cost,boolean sweep) {
        var main=cow(user,0);
        var neighbor=cow(user,1.1);
        try {
            user.setItemInHand(MAIN_HAND,item);
            user.setOnGround(false);
            user.resetAttackStrengthTicker();
            int before=item.getDamageValue();
            // NeoForge charges sword wear in postHurtEnemy, after the mod's sweep.
            user.attack(main);
            float hit=5-main.getHealth();
            h.assertTrue(hit>0 && main.getLastHurtByMob()==user,"Missing primary damage");
            h.assertTrue(neighbor.getHealth()==(sweep ? 4 : 5),"Changed sweep on "+item);
            wear(user,item,before,cost,"attack");
            return hit;
        } finally {
            main.discard();
            neighbor.discard();
        }
    }

    private void mine(ItemStack sword,int cost) {
        var pos=donor.blockPosition().south(2);
        h.getLevel().setBlockAndUpdate(pos,Blocks.STONE.defaultBlockState());
        donor.setItemInHand(MAIN_HAND,sword);
        int before=sword.getDamageValue();
        h.assertTrue(donor.gameMode.destroyBlock(pos) && h.getLevel().isEmptyBlock(pos),"Mining ceased");
        wear(donor,sword,before,cost,"mine");
    }

    private void use(ItemStack item,int cost) {
        friend.setItemInHand(MAIN_HAND,item);
        int before=item.getDamageValue();
        item.use(h.getLevel(),friend,MAIN_HAND);
        wear(friend,item,before,cost,"right click");
    }

    private void flip(Focus f,boolean reverse) {
        String prefix=DirectionRules.EDIT+"wear:"+(reverse ? 0 : 1)+":direct/";
        var edits=ConceptRules.entries(f).stream().filter(row->row.keyId().startsWith(prefix)).toList();
        h.assertTrue(edits.size()==1,"Missing single wear direction "+prefix);
        String request=edits.get(0).keyId()+(reverse ? "/1" : "/0");
        h.assertTrue(ActionRoutes.configure(f,request) && !ActionRoutes.configure(f,request),
                "Failed to flip wear or accepted stale edit");
    }

    // Shears have durability but neither attacking nor right clicking air normally spends it.
    private ItemStack transfer(ItemStack paper,boolean melee) {
        String ticket=ConceptRules.key(paper);
        var shears=new ItemStack(Items.SHEARS);
        shears.setDamageValue(10);
        give(h,held(donor,shears),reload(paper));
        shears=reload(shears);
        float primary=attack(friend,shears,melee ? 1 : 0,false);
        use(shears,melee ? 0 : 2);
        flip(held(donor,shears),true);
        h.assertTrue(attack(friend,shears,melee ? -1 : 0,false)==primary,"Reversed primary damage");
        use(shears,melee ? 0 : -2);
        var back=take(h,held(donor,shears),melee ? "take/hit_wear" : "take/use_wear","");
        h.assertTrue(ticket.equals(ConceptRules.key(back)) && MiningGrants.on(shears)==null,
                "Changed wear ticket or left a copy on shears");
        h.assertTrue(attack(friend,shears,0,false)==primary,"Withdrawal changed primary damage");
        use(shears,0);
        return reload(back);
    }

    void split() {
        var sword=tool(SWORD);
        ConceptRules.write(sword).putString("mode","hit_wear_"+donor.getStringUUID());
        sword.setDamageValue(12);
        var source=held(donor,sword);
        float primary=attack(donor,sword,1,true);
        mine(sword,2);

        var hit=take(h,source,"hit_wear/item",HIT);
        h.assertTrue(attack(donor,sword,0,true)==primary,"Hit cut changed primary damage");
        mine(sword,2);
        var dig=take(h,source,"use_wear/item",MINE);
        h.assertTrue(attack(donor,sword,0,true)==primary,"Mining cut changed primary damage");
        mine(sword,0);

        give(h,source,transfer(hit,true));
        h.assertTrue(attack(donor,sword,-1,true)==primary,"Hit repair changed primary damage");
        mine(sword,0);
        var again=take(h,source,"hit_wear/item",HIT);
        flip(held(donor,again),false);
        give(h,source,reload(again));
        h.assertTrue(attack(donor,sword,1,true)==primary,"Primary damage after hit return");
        mine(sword,0);

        give(h,source,transfer(dig,false));
        mine(sword,-2);
        h.assertTrue(attack(donor,sword,1,true)==primary,"Mining repair changed primary damage");
        var recut=take(h,source,"use_wear/item",MINE);
        flip(held(donor,recut),false);
        give(h,source,reload(recut));
        mine(sword,2);
        h.assertTrue(attack(donor,sword,1,true)==primary && !ToolRatings.altered(sword),"Wear not fully restored");
        System.out.println("WEAR_HIT_SPLIT "+SWORD+" main="+primary+" sweep=kept hit=1/0/0/-1/1/1/1"
                +" mine=2/2/0/0/0/-2/2 shears_hit=1/-1/0 shears_use=2/-2/0 owner=new");
        h.succeed();
    }
}
