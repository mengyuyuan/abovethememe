package com.abovethememe.core.conceptknife;

import com.abovethememe.item.JsonTraitPaperItem;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

import java.util.Set;

import static com.abovethememe.core.conceptknife.ConceptItemGrafting.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** Only an explicit decision changes the legacy menu-first rule. The menu still owns its inventory. */
final class RightClickBinding {
    static final int KEY=1, REPLACE=2, BOTH=3;
    private static final String TAG="abovethememe:click_binding";
    private static final String CAST="held_binding|", MENU="held_menu|";
    private static final String RELAY="relay", PUSH="piston:push", PULL="piston:pull", PEARL="pearl:teleport";
    private static final String TOOL="item_power:";

    private RightClickBinding() {}

    static boolean menu(ItemStack stack) {
        return getGraftedBlockUiPaperTag(stack)!=null || BlockUiGraftManager.menuTrait(stack)!=null;
    }

    static boolean menuPaper(CompoundTag data) {
        String kind=data.getString(TAG_PAPER_KIND);
        return KIND_BLOCK_UI.equals(kind) || KIND_BLOCK_TRAIT.equals(kind)
                && BlockUiGraftManager.isMenuKey(data.getString(TAG_KEY_ID));
    }

    private static String action(CompoundTag data) {
        String key=data.getString(TAG_KEY_ID);
        if (PEARL.equals(key)) return key;
        if (ItemPowerActivation.isPower(data)) {
            var source=ItemPowerActivation.source(data);
            if (source==null || !airUse(source) || !ItemPowerActivation.active(source,true)) return "";
            return ItemPowerActivation.sanitize(data).getString(TAG_KEY_ID);
        }
        String kind=data.getString(TAG_PAPER_KIND);
        if ((KIND_NATIVE_SKILL.equals(kind) || KIND_MOD_GOAL.equals(kind) && key.contains("|"))
                && !key.startsWith(SkillChannels.FORM+"|")) return key;
        return "";
    }

    static String conflict(ItemStack host,ItemStack paper) {
        if (host.getCount()!=1 || paper.isEmpty() || host.getItem() instanceof JsonTraitPaperItem) return "";
        var data=ConceptRules.data(paper);
        if (ItemReturn.matches(host, data)) return "";
        if (data==null) return "";
        if (menuPaper(data)) {
            if (!DeathMeal.canEat(host)) {
                if (hasRelay(host)) return RELAY;
                var signals=SignalGrants.on(host);
                if (!signals.isEmpty()) return CircuitParts.PREFIX+signals.get(0).key();
                int mask=ConceptRules.stroke(host);
                if ((mask&PistonParts.NO_PUSH)!=0) return PUSH;
                if ((mask&PistonParts.CHANGE_PULL)!=0) return PULL;
            }
            var entries=getGraftedTraitsTag(host);
            for (int i=0;i<entries.size();i++) {
                if (MealSkills.onFood(host,entries.getCompound(i))) continue;
                String key=action(entries.getCompound(i).getCompound("paperTag"));
                if (!key.isEmpty()) return key;
            }
            return "";
        }
        if (!menu(host)) return "";
        if (DeathMeal.canEat(host) && MealSkills.compatible(data.getString(TAG_PAPER_KIND),data.getString(TAG_KEY_ID))) return "";
        if (!ConceptRules.special(paper)) return action(data);
        if (DeathMeal.canEat(host)) return "";
        if (ActionRoutes.routed(paper)) return RELAY;
        String key=ConceptRules.key(paper);
        return PUSH.equals(key) || PULL.equals(key) || key.startsWith(CircuitParts.PREFIX) ? key : "";
    }

    private static boolean hasRelay(ItemStack host) {
        var tag=ConceptRules.data(host);
        return tag!=null && tag.hasUUID(ActionRoutes.TICKET);
    }

    private static boolean present(ItemStack host,String key) {
        return switch(key) {
            case RELAY -> hasRelay(host);
            case PUSH -> (ConceptRules.stroke(host)&PistonParts.NO_PUSH)!=0;
            case PULL -> (ConceptRules.stroke(host)&PistonParts.CHANGE_PULL)!=0;
            case "" -> false;
            default -> key.startsWith(CircuitParts.PREFIX)
                    ? SignalGrants.on(host).stream().anyMatch(s->key.equals(CircuitParts.PREFIX+s.key()))
                    : hasGraftedSkill(host,key);
        };
    }

    static String label(String key,ItemStack stack) {
        if (key.startsWith(CircuitParts.PREFIX)) {
            var sheet=CircuitParts.Sheet.read(key.substring(CircuitParts.PREFIX.length()));
            if (sheet!=null) return sheet.part().title(sheet.ticks());
        }
        if (PUSH.equals(key)) return "推出方块";
        if (PULL.equals(key)) return "回拉方块";
        if (PEARL.equals(key)) return "投出末影珍珠";
        if (ConceptRules.data(stack)!=null && stack.getItem() instanceof JsonTraitPaperItem) {
            String name=ConceptRules.data(stack).getString(TAG_DISPLAY_LABEL);
            if (!name.isBlank()) return name;
        }
        if (RELAY.equals(key)) return "嫁接动作";
        return NativeMobMechanicEngine.extractSkillLabel(key);
    }

    static void bind(ItemStack host,String key,int mode,String label) {
        if (!present(host,key) || !menu(host)) return;
        var data=new CompoundTag();
        data.putInt("mode",mode);
        data.putString("key",key);
        data.putString("label",label.replace('|',' '));
        ConceptRules.write(host).put(TAG,data);
    }

    private static CompoundTag binding(ItemStack host) {
        var tag=ConceptRules.data(host);
        return tag!=null && tag.contains(TAG) ? tag.getCompound(TAG) : null;
    }

    static boolean bound(ItemStack host,String key) {
        var data=binding(host);
        return data!=null && key.equals(data.getString("key")) && menu(host);
    }

    static void prune(ItemStack host) {
        var data=binding(host);
        if (data!=null && (!menu(host) || !present(host,data.getString("key")))) ConceptRules.clear(host,TAG);
    }

    static String hint(ItemStack host,String key,String fallback) {
        var data=binding(host);
        if (data==null || !key.equals(data.getString("key"))) return fallback;
        return switch(data.getInt("mode")) {
            case KEY -> "右键打开界面 · 技能键发动";
            case REPLACE -> "右键发动 · 技能键打开界面";
            case BOTH -> "右键同时打开界面并发动";
            default -> fallback;
        };
    }

    static void append(Player owner,Set<String> skills) {
        for (var hand:InteractionHand.values()) {
            var stack=owner.getItemInHand(hand);
            var data=binding(stack);
            if (data==null || stack.getCount()!=1 || !menu(stack)) continue;
            String key=data.getString("key");
            if (!present(stack,key)) continue;
            if (data.getInt("mode")==KEY && !key.startsWith(TOOL) && !getGraftedActiveSkills(stack).contains(key))
                skills.add(CAST+hand+"|"+data.getString("label"));
            if (data.getInt("mode")==REPLACE && getGraftedBlockUiPaperTag(stack)==null)
                skills.add(MENU+hand+"|打开·随身界面");
        }
    }

    static boolean skill(String spec) {
        return spec!=null && (spec.startsWith(CAST) || spec.startsWith(MENU));
    }

    static boolean cast(ServerPlayer player,String spec) {
        var available=new java.util.HashSet<String>();
        append(player,available);
        if (!available.contains(spec) || !player.isAlive() || player.isSpectator()) return false;
        var hand=spec.startsWith(CAST+InteractionHand.MAIN_HAND+"|") || spec.startsWith(MENU+InteractionHand.MAIN_HAND+"|")
                ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        var stack=player.getItemInHand(hand);
        if (spec.startsWith(MENU)) {
            var open=BlockUiGraftManager.menuTrait(stack);
            if (open==null) return false;
            open.accept(player);
            return true;
        }
        return execute(player,hand,stack,binding(stack).getString("key"));
    }

    // The event owner consumes the click on both sides. Never invoke ItemStack.use again on the host.
    static void click(ServerPlayer player,InteractionHand hand,ItemStack stack,CompoundTag ui,
                      java.util.function.Consumer<ServerPlayer> trait) {
        var data=binding(stack);
        String key=data==null ? "" : data.getString("key");
        int mode=data!=null && stack.getCount()==1 && present(stack,key) ? data.getInt("mode") : 0;
        if (mode==REPLACE) {
            execute(player,hand,stack,key);
            return;
        }
        var before=player.containerMenu;
        if (ui!=null) {
            if (!BlockUiGraftManager.openPortableItemUi(player.serverLevel(),player,stack,ui)) return;
        } else trait.accept(player);
        if (mode==BOTH && player.containerMenu!=before && player.getItemInHand(hand)==stack)
            execute(player,hand,stack,key);
    }

    private static boolean execute(ServerPlayer who,InteractionHand hand,ItemStack stack,String key) {
        return switch(key) {
            case RELAY -> ActionRoutes.use(who,stack);
            case PUSH,PULL -> !DeathMeal.canEat(stack) && PistonDrive.aim(who,
                    PUSH.equals(key) ? PistonParts.NO_PUSH : PistonParts.CHANGE_PULL);
            case PEARL -> throwGraftedPearl(who,stack);
            default -> key.startsWith(CircuitParts.PREFIX) ? SignalGrants.use(who,stack,key)
                    : key.startsWith(TOOL)
                    ? executeGraftedUse(who.level(),who,hand,stack,key).getResult().consumesAction()
                    : getGraftedActiveSkills(stack).contains(key)
                    && NativeMobMechanicEngine.castSkillSpec(who.serverLevel(),who,key);
        };
    }
}
