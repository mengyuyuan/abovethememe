package com.abovethememe.core.conceptknife;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.network.SeverTraitRequestPacket;
import com.abovethememe.registry.ModItems;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.MODE_OFFHAND_ITEM;

@GameTestHolder(AboveTheMemeMod.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BladeRecoveryGameTest {
    private static final String GROUP="blade_recovery";

    private static class Lab {
        final GameTestHelper h;
        final ServerLevel level;
        final BlockPos at;
        final FakePlayer p;
        final RuleLayer.Focus self,base;
        final ItemStack blade;
        Lab(GameTestHelper helper) {
            h=helper;
            level=h.getLevel();
            at=h.absolutePos(new BlockPos(4,4,4));
            p=actor();
            self=ConceptRules.self(p);
            base=ConceptRules.block(p,at);
            blade=p.getMainHandItem();
            level.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
        }

        FakePlayer actor() {
            var player=new FakePlayer(level,new GameProfile(UUID.randomUUID(),"BladeQA"));
            player.setGameMode(GameType.SURVIVAL);
            player.getAbilities().mayBuild=true;
            player.moveTo(at.getX()+.5,at.getY(),at.getZ()+2.5,180,0);
            player.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(ModItems.CONCEPT_KNIFE.get()));
            return player;
        }

        RuleLayer.Focus item(ItemStack stack) { return ConceptRules.item(p,MODE_OFFHAND_ITEM,stack); }
        ItemStack rain(int time) {
            var sheet=ConceptRules.paper("process:rain","Rain","Rain");
            com.abovethememe.port.StackData.getOrCreateTag(sheet).putInt("time",time);
            return sheet;
        }

        SeverTraitRequestPacket menu(RuleLayer.Focus f,String prefix) {
            var row=ConceptRules.entries(f).stream().filter(r->r.keyId().startsWith(prefix)).findFirst()
                    .orElseThrow(()->new IllegalStateException("Missing "+prefix));
            return new SeverTraitRequestPacket(f.mode(),f.target()!=null?f.target().getId():0,f.pos(),row.kind(),0,row.keyId(),0);
        }

        ItemStack grab(String prefix) {
            var inv=p.getInventory();
            for(int i=0;i<inv.getContainerSize();i++) {
                if (ConceptRules.key(inv.getItem(i)).startsWith(prefix)) return inv.removeItemNoUpdate(i);
            }
            throw new AssertionError("Missing paper "+prefix);
        }


        ItemStack take(String prefix,String kind) {
            var req=menu(self,prefix);
            ConceptKnifeDispatcher.handleTraitSeverRequest(p,req);
            return grab("blade:"+kind);
        }
        boolean restore(ItemStack sheet) { return ConceptRules.apply(item(blade),sheet); }
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=120)
    public static void expiryWhenOfflineLeavesOneOwnerReceiptAndNoWorldDrop(GameTestHelper h) {
        var l=new Lab(h);
        var rain=l.rain(5);
        var edge=l.take("blade:edge","edge");
        var stale=edge.copy();
        h.assertTrue(ConceptRules.apply(l.item(rain),edge),"Arm");
        var clone=rain.copy();
        h.assertTrue(ConceptRules.apply(l.base,rain),"Place");
        var other=l.at.east();
        l.level.setBlockAndUpdate(other,Blocks.STONE.defaultBlockState());
        h.assertTrue(!ConceptRules.apply(ConceptRules.block(l.p,other),clone) && !clone.isEmpty()
                && ProcessFields.get(l.level).find(other)==null,"Rain duplicate");
        var before=l.menu(l.self,"blade:recall/edge/");
        h.assertTrue(l.level.getServer().getPlayerList().getPlayer(l.p.getUUID())==null,"Owner unexpectedly online");
        var fields=ProcessFields.get(l.level);
        fields.advance(l.level);
        h.assertTrue(fields.find(l.at)==null && !ConceptRules.cut(l.self,before)
                && l.level.getEntitiesOfClass(ItemEntity.class,new AABB(l.at).inflate(2),
                    e->"blade:edge".equals(ConceptRules.key(e.getItem()))).isEmpty(),"Offline drop or stale recall");
        var stranger=l.actor();
        stranger.setItemInHand(InteractionHand.MAIN_HAND,l.blade.copy());
        h.assertTrue(ConceptRules.entries(ConceptRules.self(stranger)).stream()
                .noneMatch(r->r.keyId().startsWith("blade:recall/")),"Stranger took owner's record");
        var found=l.take("blade:recall/edge/","edge");
        var again=found.copy();
        h.assertTrue(!l.restore(stale) && l.restore(found) && !l.restore(again) && !BladeRules.altered(l.blade),
                "Not unique on return");
        System.out.println("BLADE_RETURN offline=true drop=0 old=refused owner=restored");
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=120)
    public static void recallingALiveShowerOrLostRainPaperDisarmsOriginal(GameTestHelper h) {
        var l=new Lab(h);
        var rain=l.rain(200);
        h.assertTrue(ConceptRules.apply(l.item(rain),l.take("blade:edge","edge")),"Rain");
        var fresh=l.take("blade:recall/edge/","edge");
        h.assertTrue(!ConceptRules.apply(l.base,rain) && !rain.isEmpty(),"Lost carrier still works");
        h.assertTrue(ConceptRules.apply(l.item(rain),fresh) && ConceptRules.apply(l.base,rain),"Remount");
        var fields=ProcessFields.get(l.level);
        var original=fields.find(l.at);
        h.assertTrue(BladeRules.armed(l.level,original),"Rain lost edge");
        var old=l.menu(l.base,"blade:drops");
        var back=l.take("blade:recall/edge/","edge");
        h.assertTrue(!ConceptRules.cut(l.base,old) && !BladeRules.armed(l.level,original) && l.restore(back),"Second edge");
        fields.advance(l.level);
        h.assertTrue(original.getInt("time")==195 && !original.getBoolean("blade"),"Recovery cancelled weather");
        fields.remove(original);
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=120)
    public static void lostReadCanReturnToBlindKnifeAndCannotAlsoRemainInEyes(GameTestHelper h) {
        var l=new Lab(h);
        var read=l.take("blade:read","read");
        var duplicate=read.copy();
        h.assertTrue(BladeRules.blind(l.p) && ConceptRules.apply(l.self,read),"Read");
        var recalled=l.take("blade:recall/read/","read");
        h.assertTrue(!ConceptRules.apply(l.self,duplicate) && l.restore(recalled)
                && !BladeRules.blind(l.p) && !l.p.getPersistentData().hasUUID("abovethememe:concept_eyes"),"Eyes duplicated");
        for (var kind:new String[]{"direction","aim","read"}) {
            var lost=l.take("blade:"+kind,kind);
            var old=l.menu(l.self,"blade:recall/"+kind+"/");
            var fresh=l.take("blade:recall/"+kind+"/",kind);
            h.assertTrue(!ConceptRules.cut(l.self,old) && !l.restore(lost) && l.restore(fresh),"Old ticket "+kind);
        }
        var identity=l.take("blade:identity","identity");
        for (int i=0;i<1200;i++) BladeRules.tickIdentity(l.blade,l.level);
        h.assertTrue(!BladeRules.altered(l.blade) && !l.restore(identity),"Identity timeout");
        h.succeed();
    }

    @GameTest(template="arena",batch=GROUP,timeoutTicks=120)
    public static void restartAndReplacementRetireOldTickets(GameTestHelper h) {
        var l=new Lab(h);
        h.assertTrue(ConceptRules.apply(l.base,l.rain(70)) && ConceptRules.apply(l.base,l.take("blade:edge","edge")),"Attach to rain");
        l.level.setBlockAndUpdate(l.at,Blocks.GOLD_BLOCK.defaultBlockState());
        ProcessFields.get(l.level).advance(l.level);
        var receipt=l.menu(l.self,"blade:recall/edge/");
        var book=BladeLedger.get(l.level.getServer());
        var copy=BladeLedger.load(book.write(new CompoundTag())).book;
        var part=copy.active.values().stream().filter(e->e.owner().equals(l.p.getUUID())).findFirst().orElseThrow();
        h.assertTrue(BladeBook.WAITING.equals(part.place()) && receipt.strParam().equals("blade:"+part.recall())
                && l.restore(l.take("blade:recall/edge/","edge")),"Saved route changed");
        var legacy=UUID.randomUUID();
        var tag=new CompoundTag();
        var old=book.match(legacy,"edge",BladeBook.RAIN,tag,l.p.getUUID());
        book.rotate(old,BladeBook.PAPER);
        book.close(legacy);
        var after=BladeLedger.load(book.write(new CompoundTag())).book;
        h.assertTrue(after.match(legacy,"edge",BladeBook.RAIN,tag,l.p.getUUID())==null
                && after.recoverable(part.id(),"edge",l.p.getUUID())==null,"Legacy re-import or stale loose end");
        h.succeed();
    }
}
