package com.abovethememe.core.conceptknife;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.abovethememe.core.conceptknife.ActionRouteGameTest.*;
import static com.abovethememe.core.conceptknife.ConceptDirectory.Group;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder("abovethememe")
@PrefixGameTestTemplate(false)
public final class WaveCuesGameTest {
    private static final String HAMMER="mutantmonsters:hulk_hammer";

    public static final class Listener {
        int count;
        @SubscribeEvent public void strike(PlayLevelSoundEvent.AtPosition event) {
            if (event.getSound()!=null && event.getSound().isBound() &&
                    BuiltInRegistries.SOUND_EVENT.getKey(event.getSound().value()).toString().equals("minecraft:entity.generic.explode"))
                count++;
        }
    }
    private static void hear(GameTestHelper h,int expected,Runnable action) {
        var listener=new Listener();
        MinecraftForge.EVENT_BUS.register(listener);
        try { action.run(); }
        finally { MinecraftForge.EVENT_BUS.unregister(listener); }
        h.assertTrue(listener.count==expected,"Expected "+expected+" strikes, heard "+listener.count);
    }

    private static ItemStack take(GameTestHelper h,Focus f,String prefix) {
        var rows=ConceptRules.entries(f);
        var row=rows.stream().filter(r->r.keyId().startsWith("wave:"+prefix+"/")).findFirst().orElseThrow();
        var index=new ConceptDirectory(rows);
        h.assertTrue(index.includes(row,Group.SOUND)!=prefix.endsWith("/2") && (index.includes(row,Group.FX)!=prefix.endsWith("/1")),
                "Incorrect sound/effect classification "+row);
        var msg=new SeverTraitRequestPacket(f.mode(),0,f.pos(),KIND_RULE,0,row.keyId(),0);
        h.assertTrue(ConceptRules.cut(f,msg) && !ConceptRules.cut(f,msg),"Duplicate or missing cut "+row);
        var inv=f.actor().getInventory();
        for (int i=0;i<inv.getContainerSize();i++)
            if (ConceptRules.key(inv.getItem(i)).startsWith("wave:paper/")) return inv.removeItemNoUpdate(i);
        throw new AssertionError("No sheet for "+prefix);
    }

    private static UseOnContext context(ServerPlayer p,BlockPos at) {
        var hit=new BlockHitResult(Vec3.atBottomCenterOf(at),Direction.UP,at.below(),false);
        return new UseOnContext(p,MAIN_HAND,hit);
    }

    @GameTest(template="arena",batch="wave_cues",timeoutTicks=85)
    public static void independentOriginsAndReverseOrder(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) { h.succeed(); return; }
        ready(h,()->{
            var at=h.absolutePos(new BlockPos(5,4,2));
            var p=player(h,at);
            h.getLevel().setBlockAndUpdate(at.below(),Blocks.STONE.defaultBlockState());
            door(h,at);
            var door=ConceptRules.block(p,at);
            var a=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            var b=new ItemStack(a.getItem());
            var first=held(p,a);
            var second=held(p,b);
            attach(h,door,take(h,first,"cut/1"));
            attach(h,door,take(h,second,"cut/2"));
            var mixed=take(h,door,"mount/3");
            h.assertTrue(!ConceptRules.apply(first,mixed) && !ConceptRules.apply(second,mixed),"Mixed origins merged");
            var voice=take(h,held(p,mixed),"split/1");
            h.assertTrue(!ConceptRules.apply(second,voice) && !ConceptRules.apply(first,mixed),"Origin mismatch");
            attach(h,first,voice);
            attach(h,second,mixed);
            var pair=take(h,first,"cut/3");
            var hen=h.spawn(EntityType.CHICKEN,h.relativePos(at.south()));
            hen.setNoAi(true);
            var bird=ConceptRules.entity(p,hen);
            attach(h,bird,pair);
            attach(h,bird,ability(h,p,a,0));
            var source=ActionRoutes.book(h.getLevel()).find(ActionRoutes.ticket(bird)).source;
            source.putLong(ItemPowerActivation.READY,h.getLevel().getGameTime()+20);
            var rows=ConceptRules.entries(bird);
            h.assertTrue(rows.stream().noneMatch(r->r.keyId().startsWith("wave:mount/"))
                    && rows.stream().anyMatch(r->r.keyId().startsWith("wave:cut/3/")),"Cues not rejoined");
            hear(h,0,()->lay(h,hen,at.south()));
            var action=cut(h,bird);
            var sound=take(h,held(p,action),"cut/1");
            attach(h,door,sound);
            attach(h,door,action);
            h.assertTrue(ConceptRules.entries(door).stream().anyMatch(r->r.keyId().startsWith("wave:cut/3/")),
                    "Door did not rejoin sound");
            hear(h,0,()->{openClose(h,at);ActionSites.flush(h.getLevel());});
            System.out.println("WAVE_MIX_OK sound=A ring=B wrong=0 restored=2 cuesFirst=chicken+door onCooldown=quiet");
            h.succeed();
        });
    }

    @GameTest(template="arena",batch="wave_cues",timeoutTicks=145)
    public static void splitMoveRejoin(GameTestHelper h) {
        if (ItemPowerActivation.resolve(HAMMER)==null) {
            System.out.println("WAVE_MOD_MISSING");
            h.succeed();
            return;
        }
        ready(h,()->{
            var level=h.getLevel();
            var at=h.absolutePos(new BlockPos(5,4,2));
            for (int i=0;i<10;i++) for(int x=-1;x<=1;x++)
                level.setBlockAndUpdate(at.offset(x,-1,i),Blocks.STONE.defaultBlockState());
            var p=player(h,at);
            var hammer=new ItemStack(ItemPowerActivation.resolve(HAMMER));
            var first=witness(h,at);
            var pos=at.east();
            door(h,pos);
            var door=ConceptRules.block(p,pos);
            var sounds=take(h,held(p,hammer),"cut/3");
            var copy=sounds.copy();
            attach(h,door,sounds);
            h.assertTrue(!ConceptRules.apply(ConceptRules.entity(p,first),copy),"Paper reused");
            var saved=new CompoundTag();
            ActionSites.get(level).save(saved);
            var sites=new ActionSites();
            sites.load(saved);
            h.assertTrue(sites.cues.at(pos).mask()==3,"Lost mounted cues on save");
            hear(h,1,()->openClose(h,pos));
            h.assertTrue(first.getHealth()==first.getMaxHealth() && hammer.getDamageValue()==0,"Door struck the cow");
            p.setItemInHand(MAIN_HAND,hammer);
            hear(h,0,()->hammer.useOn(context(p,at)));
            tickHammer(p);
            h.assertTrue(first.getHealth()<first.getMaxHealth() && hammer.getDamageValue()==1,"Silencing stopped real wave");
            first.discard();
            System.out.println("WAVE_DOOR_OK strikes=1 hits=0 toolSound=0 toolWear=1 hp="+first.getHealth());
            h.runAfterDelay(28,()->{
                for (int i=0;i<28;i++) p.getCooldowns().tick();
                var target=witness(h,at);
                var paper=ability(h,p,hammer,0);
                var apple=split(h,p,paper);
                var id=ActionRoutes.meal(p,apple);
                p.getInventory().removeItemNoUpdate(p.getInventory().items.indexOf(apple));
                p.setItemInHand(MAIN_HAND,apple);
                p.getFoodData().setFoodLevel(8);
                apple.use(level,p,MAIN_HAND);
                apple.releaseUsing(level,p,22);
                p.stopUsingItem();
                h.assertTrue(id.equals(ActionRoutes.meal(p,apple)) && p.getFoodData().getFoodLevel()==8,"Aborted meal");
                hear(h,0,()->finish(p,apple));
                tickHammer(p);
                h.assertTrue(target.getHealth()<target.getMaxHealth() && apple.isEmpty(),"No silent apple wave");
                var book=ActionRoutes.book(level);
                var self=ConceptRules.self(p);
                var due=book.get(ActionRoutes.ticket(self),ActionBook.LIVING).source.getLong(ItemPowerActivation.READY);
                var hen=h.spawn(EntityType.CHICKEN,h.relativePos(at));
                hen.setNoAi(true);
                var bird=ConceptRules.entity(p,hen);
                attach(h,bird,cut(h,self));
                var pair=take(h,ConceptRules.block(p,pos.above()),"mount/3");
                var stale=pair.copy();
                var voice=take(h,held(p,pair),"split/1");
                h.assertTrue(!ConceptRules.apply(door,stale),"Old combined paper replayed");
                var restored=new ActionBook(()->{});
                restored.read(book.write(new CompoundTag()));
                h.assertTrue(restored.write(new CompoundTag()).getList("wavePapers",10).size()>=2,"Missing loose tracks");
                attach(h,bird,pair);
                attach(h,bird,voice);
                var joined=book.get(ActionRoutes.ticket(bird),ActionBook.LIVING);
                h.assertTrue(due>level.getGameTime() && joined.source.getLong(ItemPowerActivation.READY)==due
                        && ConceptRules.entries(bird).stream().anyMatch(r->r.keyId().startsWith("wave:cut/3/")),
                        "Failed to rejoin during cooldown");
                hear(h,0,()->{ openClose(h,pos); lay(h,hen,at); });
                h.assertTrue(joined.source.getLong(ItemPowerActivation.READY)==due,"Spent again on cooldown");
                target.discard();
                h.runAfterDelay(28,()->{
                    var third=witness(h,at);
                    hear(h,1,()->lay(h,hen,at));
                    long ready=joined.source.getLong(ItemPowerActivation.READY);
                    h.assertTrue(ready>due && ready>level.getGameTime(),"No chicken cooldown");
                    h.runAfterDelay(14,()->{
                        h.assertTrue(third.getHealth()<third.getMaxHealth(),"Missing chicken wave");
                        third.discard();
                        var sound=take(h,bird,"cut/1");
                        h.assertTrue(ConceptRules.entries(bird).stream().anyMatch(r->r.keyId().startsWith("wave:cut/2/")),
                                "Ring lost when taking sound");
                        var back=cut(h,bird);
                        attach(h,held(p,hammer),back);
                        var other=new ItemStack(hammer.getItem());
                        h.assertTrue(!ConceptRules.apply(held(p,other),sound),"Wrong hammer reclaimed the sound");
                        attach(h,held(p,hammer),sound);
                        var actual=ConceptItemGrafting.createGraftedProxyStack(hammer);
                        h.assertTrue(actual.getDamageValue()==3,"Expected three real uses, got "+actual.getDamageValue());
                        for (int i=0;i<28;i++) p.getCooldowns().tick();
                        p.setItemInHand(MAIN_HAND,hammer);
                        h.assertTrue(!ConceptItemGrafting.executeGraftedUseOn(context(p,at),hammer).consumesAction(),
                                "Original tool ignored remaining cooldown");
                        h.runAfterDelay(14,()->{
                            var fourth=witness(h,at);
                            hear(h,1,()->h.assertTrue(ConceptItemGrafting.executeGraftedUseOn(context(p,at),hammer).consumesAction(),
                                    "Reassembled tool did not activate"));
                            tickHammer(p);
                            h.assertTrue(fourth.getHealth()<fourth.getMaxHealth()
                                    && ConceptItemGrafting.createGraftedProxyStack(hammer).getDamageValue()==4,
                                    "Restored strike did not settle correctly");
                            System.out.println("WAVE_RETURN_OK appleSound=0 eggSound=1 restoredSound=1 wear=1/2/3/4 cooldown="
                                    +due+"/"+ready+" eggHP="+third.getHealth()+" restoredHP="+fourth.getHealth());
                            h.succeed();
                        });
                    });
                });
            });
        });
    }
}
