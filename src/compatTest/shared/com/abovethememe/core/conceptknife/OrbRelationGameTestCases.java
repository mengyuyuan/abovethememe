package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.UUID;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.held;
import static com.abovethememe.core.conceptknife.UseMotionGameTest.reload;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class OrbRelationGameTestCases {
    private static final String XP="relation:xp", RECALL="relation:recall:xp:";
    private final GameTestHelper h;
    private final ServerLevel level;
    private final BlockPos origin;
    private final ServerPlayer owner;
    private final Focus self;

    OrbRelationGameTestCases(GameTestHelper h) {
        this.h=h;
        level=h.getLevel();
        origin=h.absolutePos(new BlockPos(4,4,5));
        owner=player("Owner",origin);
        owner.getInventory().setItem(7,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
        self=ConceptRules.self(owner);
    }

    private ServerPlayer player(String name,BlockPos at) {
        var p=OrbRelationGameTest.actor(level,new GameProfile(UUID.randomUUID(),"Orb"+name));
        p.setGameMode(GameType.SURVIVAL);
        p.getAbilities().mayBuild=true;
        p.setPos(Vec3.atBottomCenterOf(at));
        return p;
    }

    private void request(Focus f,String prefix,String suffix) {
        var row=ConceptRules.entries(f).stream().filter(r->!r.severed() && r.keyId().startsWith(prefix))
                .findFirst().orElseThrow(()->new AssertionError("No "+prefix+" on "+f));
        int id=f.target()==null ? -1 : f.target().getId();
        var packet=new SeverTraitRequestPacket(f.mode(),id,f.pos(),row.kind(),row.traitBit(),row.keyId()+suffix,0);
        h.assertTrue(ConceptRules.cut(f,packet) && !ConceptRules.cut(f,packet),"Lost or repeated request "+row.keyId());
    }

    private ItemStack take(Focus f,String prefix) {
        request(f,prefix,"");
        var inv=owner.getInventory();
        h.assertTrue(inv.countItem(ModItems.JSON_TRAIT_PAPER.get())==1,"Expected one returned paper");
        String key=prefix.startsWith("direction:") ? "direction:radial" : XP;
        for (int i=0;i<36;i++) {
            if (ConceptRules.key(inv.getItem(i)).equals(key)) return reload(inv.removeItemNoUpdate(i));
        }
        throw new AssertionError("Missing "+key);
    }

    private void attach(Focus f,ItemStack paper) {
        h.assertTrue(ConceptRules.apply(f,paper) && paper.isEmpty(),"Failed to attach "+ConceptRules.key(paper));
    }

    private void restore(ItemStack paper) {
        owner.setItemInHand(MAIN_HAND,paper);
        paper.use(level,owner,MAIN_HAND);
        h.assertTrue(paper.isEmpty() && RelationBook.get(level).current(owner.getUUID(),RelationBook.MAGNET)==null,
                "Air use did not restore vanilla targeting");
    }

    private ExperienceOrb spawn(Vec3 center) {
        var orb=new ExperienceOrb(level,center.x+3,center.y+.6,center.z,17);
        orb.setNoGravity(true);
        orb.setDeltaMovement(Vec3.ZERO);
        h.assertTrue(level.addFreshEntity(orb),"Could not spawn XP");
        return orb;
    }

    private double step(ExperienceOrb orb,int tick) {
        orb.tickCount=tick;
        var x=orb.getX();
        orb.tick();
        h.assertTrue(orb.isAlive() && orb.getValue()==17,"XP removed or changed");
        return orb.getX()-x;
    }

    // Off the vanilla retarget tick, only the installed relation may move a new orb.
    private void check(Vec3 center,int sign,String stage) {
        var orb=spawn(center);
        try {
            double dx=step(orb,2);
            h.assertTrue(Math.abs(orb.getZ()-center.z)<1e-5,"Wrong target at "+stage);
            h.assertTrue(sign==0 ? Math.abs(dx)<1e-6 : dx*sign>.2,stage+" moved "+dx);
        } finally {
            orb.discard();
        }
    }

    void scan() {
        level.addNewPlayer(owner);
        var orb=spawn(owner.position());
        try {
            var start=orb.position();
            // Vanilla scans at 1 mod 20. Keep the same orb so its target survives into tick 2.
            for (int tick:new int[]{1,2,21,41}) {
                orb.setPos(start);
                orb.setDeltaMovement(Vec3.ZERO);
                double dx=step(orb,tick);
                h.assertTrue(tick==1 || tick==41 ? dx<-.01 : Math.abs(dx)<1e-6,
                        "Vanilla targeting at tick "+tick+" moved "+dx);
                if (tick==1) {
                    var sheet=take(self,XP);
                    owner.setItemInHand(MAIN_HAND,sheet);
                }
                if (tick==21) restore(owner.getMainHandItem());
            }
        } finally {
            orb.discard();
            level.removePlayerImmediately(owner,Entity.RemovalReason.DISCARDED);
        }
        pass("SCAN vanilla=pull cached=off rescan=off restored=pull xp=17");
    }

    void apple() {
        level.addNewPlayer(owner);
        try {
            var paper=take(self,XP);
            var inv=owner.getInventory();
            var stack=new ItemStack(Items.APPLE,5);
            inv.setItem(8,stack);
            h.assertTrue(ConceptRules.attach(paper,new Slot(inv,8,0,0),ClickAction.SECONDARY,owner)
                    && paper.isEmpty() && stack.getCount()==4 && inv.countItem(Items.APPLE)==5,
                    "Did not isolate exactly one apple");
            int slot=0;
            while (slot<36 && !(inv.getItem(slot).is(Items.APPLE) && inv.getItem(slot).getCount()==1)) ++slot;
            h.assertTrue(slot<36,"Missing tagged apple");
            var apple=reload(inv.removeItemNoUpdate(slot));
            var saved=apple.copy();
            var book=RelationBook.get(level);
            owner.setItemInHand(MAIN_HAND,apple);
            owner.getFoodData().setFoodLevel(8);
            apple.use(level,owner,MAIN_HAND);
            owner.stopUsingItem();
            h.assertTrue(RelationCuts.magnet(book,apple)!=null && owner.getFoodData().getFoodLevel()==8,
                    "Cancelled use spent the relation");
            var orb=spawn(owner.position());
            try {
                RelationCuts.attract(owner,apple);
                h.assertTrue(step(orb,2)<-.2,"Held apple stopped attracting XP");
            } finally {
                orb.discard();
            }
            owner.setItemInHand(MAIN_HAND,ItemStack.EMPTY);
            check(owner.position(),0,"Cancelled meal body");
            ActionRouteGameTest.finish(owner,apple);
            h.assertTrue(owner.getMainHandItem().isEmpty() && owner.getFoodData().getFoodLevel()==12
                    && RelationCuts.magnet(book,saved)==null,"Old apple still live or food not consumed");
            check(owner.position(),-1,"Eater");
            restore(take(self,RECALL));
            check(owner.position(),0,"Former eater");
        } finally {
            level.removePlayerImmediately(owner,Entity.RemovalReason.DISCARDED);
        }
        pass("APPLE stack=4+1 cancel=held eat=body stale=off hunger=8->12");
    }

    void relay() {
        var peer=player("Peer",origin.south(2));
        var cow=h.spawnWithNoFreeWill(EntityType.COW,4,4,3);
        var other=ConceptRules.entity(owner,peer);
        var mob=ConceptRules.entity(owner,cow);
        var glass=origin.east(1);
        level.setBlockAndUpdate(glass,Blocks.GLASS.defaultBlockState());
        var target=ConceptRules.block(owner,glass);
        level.addNewPlayer(peer);
        try {
            var stick=new ItemStack(Items.STICK);
            var tool=held(owner,stick);
            attach(tool,take(self,XP));
            var paper=take(tool,RECALL);
            var stale=paper.copy();
            h.assertTrue(!peer.isShiftKeyDown(),"Expected standing player");
            attach(other,paper);
            check(peer.position(),-1,"Peer");
            var fresh=take(other,RECALL);
            check(peer.position(),0,"Former peer");
            h.assertTrue(!ConceptRules.apply(mob,stale) && !stale.isEmpty(),"Old paper captured cow");
            attach(mob,fresh);
            check(cow.position(),-1,"Cow");
            var next=take(mob,RECALL);
            check(cow.position(),0,"Former cow");
            attach(target,next);
            var center=Vec3.atBottomCenterOf(glass);
            check(center,-1,"Glass");
            var back=take(self,RECALL);
            check(center,0,"Recalled glass");
            h.assertTrue(ConceptRules.entries(target).stream().noneMatch(r->r.keyId().startsWith(RECALL)),
                    "Recalled glass still offers a paper");
            restore(back);
        } finally {
            cow.discard();
            level.removePlayerImmediately(peer,Entity.RemovalReason.DISCARDED);
        }
        pass("RELAY stick>player>cow>glass>owner shift=0 stale=off");
    }

    void owners() {
        var second=new OrbRelationGameTestCases(h);
        var cow=h.spawnWithNoFreeWill(EntityType.COW,4,4,3);
        var firstTarget=ConceptRules.entity(owner,cow);
        var secondTarget=ConceptRules.entity(second.owner,cow);
        try {
            attach(firstTarget,take(self,XP));
            second.attach(secondTarget,second.take(second.self,XP));
            check(cow.position(),-1,"Two sources");
            restore(take(self,RECALL));
            h.assertTrue(ConceptRules.entries(firstTarget).stream().noneMatch(r->r.keyId().startsWith(RECALL)),
                    "First owner could still recall someone else's XP");
            check(cow.position(),-1,"Second source");
            second.restore(second.take(secondTarget,RECALL));
            check(cow.position(),0,"Both sources returned");
        } finally {
            cow.discard();
        }
        pass("OWNERS cow=2>1>0 first_recall=isolated");
    }

    void legacyAndRejoin() {
        // 0.17.31 stores the single relation stamp on an item and Live on
        // the world record. Reading the inspection list must not rewrite it.
        var legacy=new net.minecraft.nbt.CompoundTag();
        legacy.putBoolean("Live",true);
        var book=RelationBook.get(level);
        var before=book.issue(owner.getUUID(),"xp",legacy.copy());
        var marker=new net.minecraft.nbt.CompoundTag();
        marker.putUUID("abovethememe:relation",before.id());
        var item=new ItemStack(Items.BOOK);
        ConceptRules.write(item).put("abovethememe:xp_destination",marker);
        item=reload(item);
        var held=held(owner,item);
        var tag=ConceptRules.snapshot(item);
        var read=OrbRelationGameTest.reloadBook(level);
        h.assertTrue(ConceptRules.entries(held).stream().anyMatch(r->r.keyId().startsWith(RECALL))
                && tag.equals(ConceptRules.data(item)) && before.data().equals(legacy)
                && before.equals(RelationCuts.magnet(read,item)),"Legacy item, ledger or read-only inspection changed");
        var peer=player("Guest",origin);
        var profile=peer.getGameProfile();
        level.addNewPlayer(peer);
        try {
            attach(ConceptRules.entity(owner,peer),take(held,RECALL));
            check(peer.position(),-1,"Bound player");
            var copy=OrbRelationGameTest.reloadBook(level);
            h.assertTrue(copy.current(owner.getUUID(),RelationBook.MAGNET)!=null
                    && OrbRelations.attached(ConceptRules.entity(owner,peer),copy)==copy.current(owner.getUUID(),RelationBook.MAGNET),"Missing saved body");
        } finally { level.removePlayerImmediately(peer,Entity.RemovalReason.DISCARDED); }
        check(peer.position(),0,"Departed player");
        var again=OrbRelationGameTest.actor(level,profile);
        again.setPos(Vec3.atBottomCenterOf(origin.south(2)));
        level.addNewPlayer(again);
        try {
            check(again.position(),-1,"Replacement player body");
            h.assertTrue(OrbRelations.attached(ConceptRules.entity(owner,again),book)!=null,"Lost player identity");
        } finally { level.removePlayerImmediately(again,Entity.RemovalReason.DISCARDED); }
        restore(take(self,RECALL));
        var late=OrbRelationGameTest.actor(level,profile);
        late.setPos(again.position());
        level.addNewPlayer(late);
        try { check(late.position(),0,"Rejoined after recall"); }
        finally { level.removePlayerImmediately(late,Entity.RemovalReason.DISCARDED); }
        pass("LEGACY 0.17.31=read-only ledger=roundtrip rejoin=pull offline_recall=off");
    }

    void radial() {
        level.setBlockAndUpdate(origin,Blocks.GLASS.defaultBlockState());
        var glass=ConceptRules.block(owner,origin);
        var center=Vec3.atBottomCenterOf(origin);
        attach(glass,take(self,XP));
        check(center,-1,"Initial pull");
        request(glass,DirectionRules.EDIT+"radial:","/1");
        check(center,1,"Flipped glass");
        var axis=take(glass,"direction:split/radial/");
        check(center,0,"No direction");
        attach(glass,axis);
        check(center,1,"Reinstalled direction");
        var recovered=take(glass,RECALL);
        check(center,0,"Former glass");
        attach(glass,recovered);
        check(center,1,"Reattached glass");
        request(glass,DirectionRules.EDIT+"radial:","/0");
        check(center,-1,"Restored direction");
        restore(take(glass,RECALL));
        pass("RADIAL glass=pull>push>off>push recut=push restored=pull");
    }

    private void pass(String value) {
        System.out.println("ORB_LINK_"+value);
        h.succeed();
    }
}
