package com.abovethememe.core.conceptknife;

import com.abovethememe.capability.sever.SeveredCapabilityProvider;
import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Chicken;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

import static com.abovethememe.core.conceptknife.CircuitParts.*;
import static com.abovethememe.network.OpenTraitSeverScreenPacket.KIND_RULE;

/** A portable signal belongs to one carrier. Its target only borrows a port. */
public final class SignalGrants {
    private static final String LIST="above$portableSignals", CAST="signal_piece|";
    private SignalGrants() {}

    private static String spec(Sheet sheet) {
        return CAST+sheet.key()+"|"+sheet.part().title(sheet.ticks());
    }
    static boolean skill(String key) { return key!=null && key.startsWith(CAST); }
    private static Sheet parse(String key) {
        if (!skill(key)) return null;
        int end=key.indexOf('|',CAST.length());
        return end<0 ? null : Sheet.read(key.substring(CAST.length(),end));
    }
    private static List<Sheet> body(LivingEntity actor) {
        var cap=SeveredCapabilityProvider.get(actor).orElse(null);
        if (cap==null || cap.getBorrowedActiveSkills().isEmpty()) return List.of();
        var out=new ArrayList<Sheet>();
        for (var key:cap.getBorrowedActiveSkills()) {
            var sheet=parse(key);
            if (sheet!=null) out.add(sheet);
        }
        return out;
    }
    static List<Sheet> on(ItemStack stack) {
        if (stack.isEmpty()) return List.of();
        var data=ConceptRules.data(stack);
        if (data==null || !data.contains(LIST,Tag.TAG_LIST)) return List.of();
        var out=new ArrayList<Sheet>();
        for (var row:data.getList(LIST,Tag.TAG_STRING)) {
            var sheet=Sheet.read(row.getAsString());
            if (sheet!=null) out.add(sheet);
        }
        return out;
    }
    private static boolean change(ItemStack host,Sheet sheet,boolean add) {
        if (host.getCount()!=1 || on(host).contains(sheet)==add) return false;
        var data=ConceptRules.write(host);
        var list=data.getList(LIST,Tag.TAG_STRING);
        var row=StringTag.valueOf(sheet.key());
        if (add) list.add(row);
        else if (!list.remove(row)) return false;
        if (list.isEmpty()) ConceptRules.clear(host,LIST);
        else data.put(LIST,list);
        if (!add) RightClickBinding.prune(host);
        return true;
    }
    private static boolean change(LivingEntity actor,Sheet sheet,boolean add) {
        var cap=SeveredCapabilityProvider.get(actor).orElse(null);
        if (cap==null || cap.getBorrowedActiveSkills().contains(spec(sheet))==add) return false;
        if (add) cap.addBorrowedActiveSkill(spec(sheet));
        else cap.removeBorrowedActiveSkill(spec(sheet));
        SeveredCapabilityProvider.syncToPersistentData(actor,cap);
        ConceptKnifeDispatcher.syncSever(actor);
        return true;
    }
    static boolean edit(Focus f,Sheet sheet,boolean add) {
        boolean ok=f.item() ? change(f.stack(),sheet,add) :
                f.target() instanceof LivingEntity living && change(living,sheet,add);
        if (ok && !add) book(f.level()).withdraw(f.level(),sheet);
        return ok;
    }
    static void list(Focus f,List<TraitEntry> rows) {
        List<Sheet> sheets=f.item() ? on(f.stack()) :
                f.target() instanceof LivingEntity actor ? body(actor) : List.of();
        for (var sheet:sheets) {
            String title=sheet.part().title(sheet.ticks());
            String how=f.item() ? DeathMeal.canEat(f.stack()) ? "吃完发动并继承，停吃保留"
                    : RightClickBinding.hint(f.stack(),PREFIX+sheet.key(),"右键或技能键瞄准，收起撤下持续信号")
                    : f.target() instanceof Player ? "技能键瞄准，再按同面撤下持续信号"
                    : f.target() instanceof Chicken ? "下蛋时从脚下朝前输出" : "落地时从脚下朝前输出";
            rows.add(new TraitEntry(KIND_RULE,0,PREFIX+"take/"+sheet.key(),"[已嫁接] "+title,
                    how+"。"+sheet.part().portable(),false));
        }
    }
    static void appendHeld(Player actor,Set<String> out) {
        for (var hand:InteractionHand.values()) {
            var stack=actor.getItemInHand(hand);
            for (var sheet:on(stack)) if (!DeathMeal.canEat(stack)
                    && !RightClickBinding.bound(stack,PREFIX+sheet.key())) out.add(spec(sheet));
        }
    }
    static boolean owns(LivingEntity actor,Sheet sheet,boolean held) {
        if (!held) return SeveredCapabilityProvider.get(actor)
                .map(c->c.getBorrowedActiveSkills().contains(spec(sheet))).orElse(false);
        for (var hand:InteractionHand.values()) {
            var stack=actor.getItemInHand(hand);
            if (on(stack).contains(sheet) && !DeathMeal.canEat(stack)) return true;
        }
        return false;
    }
    static boolean cast(ServerPlayer player,String key) {
        var sheet=parse(key);
        if (sheet==null || !spec(sheet).equals(key)) return false;
        boolean worn=owns(player,sheet,false);
        return (worn || owns(player,sheet,true)) && fire(player,sheet,!worn,true);
    }
    public static boolean use(Player actor,ItemStack stack,String selected) {
        if (!(actor instanceof ServerPlayer) || (actor.getMainHandItem()!=stack && actor.getOffhandItem()!=stack))
            return false;
        boolean used=false;
        for (var sheet:on(stack)) {
            if (DeathMeal.canEat(stack)) break;
            if (selected==null || selected.equals(PREFIX+sheet.key())) used|=fire(actor,sheet,true,true);
        }
        return used;
    }
    static void natural(LivingEntity actor) {
        for (var sheet:body(actor)) fire(actor,sheet,false,false);
    }
    private static boolean fire(LivingEntity actor,Sheet sheet,boolean held,boolean toggle) {
        if (!(actor.level() instanceof ServerLevel level) || !actor.isAlive() || actor.isSpectator()) return false;
        BlockPos at=actor.blockPosition().below();
        Direction face=actor.getDirection();
        if (actor instanceof ServerPlayer player) {
            var eye=player.getEyePosition();
            var hit=level.clip(new ClipContext(eye,eye.add(player.getLookAngle().scale(ConceptRules.reach(player))),
                    ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,player));
            if (hit.getType()==HitResult.Type.BLOCK) {
                at=hit.getBlockPos();
                face=hit.getDirection();
            }
            if (!level.mayInteract(player,at)) return false;
        }
        return book(level).project(level,at,face,sheet,actor,held,toggle);
    }

    // Only called after successful placement, with the pre-use stack.
    static void placed(ServerPlayer player,BlockPos at,Direction face,ItemStack source,ItemStack held,boolean creative) {
        var sheets=on(source);
        if (sheets.isEmpty()) return;
        var level=player.serverLevel();
        if (creative && held!=ItemStack.EMPTY) {
            int count=held.getCount();
            if (count==0) held.setCount(1);
            try {
                ConceptRules.clear(held,LIST);
                RightClickBinding.prune(held);
            } finally { held.setCount(count); }
        }
        for (var sheet:sheets) {
            book(level).withdraw(level,sheet);
            if (!book(level).give(level,at,face,sheet))
                ConceptKnifeDispatcher.giveOrDrop(level,player,player,sheet.paper());
        }
    }

    public static ItemStack finish(ItemStack food,LivingEntity eater,Supplier<ItemStack> meal) {
        var sheets=on(food);
        if (sheets.isEmpty() || !DeathMeal.canEat(food) || !(eater.level() instanceof ServerLevel level))
            return meal.get();
        int count=food.getCount();
        var result=meal.get();
        if (food.getCount()>=count && result==food && !(eater instanceof Player p && p.getAbilities().instabuild))
            return result;
        if (!food.isEmpty()) ConceptRules.clear(food,LIST);
        if (result!=food && !result.isEmpty() && !on(result).isEmpty()) ConceptRules.clear(result,LIST);
        for (var sheet:sheets) {
            if (eater.isAlive() && change(eater,sheet,true)) fire(eater,sheet,false,false);
            else ConceptKnifeDispatcher.returnFromMeal(level,eater,sheet.paper());
        }
        return result;
    }
}
