package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.core.conceptknife.RuleLayer.Focus;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket.TraitEntry;
import com.abovethememe.network.SeverTraitRequestPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;

import java.util.ArrayList;
import java.util.List;

import static com.abovethememe.network.OpenTraitSeverScreenPacket.*;

/** The client transmits only a menu choice. Rebuild its legal choices before touching the source. */
public final class ConceptRules {
    private static final String HINT = "abovethememe:rule_hint";
    private static final List<RuleLayer> LAYERS = List.of(new ActionRoutes(), new SharedActions(), new ActionInheritance(), new ActionLinks(), new PowerLinks(), new WaveCues(), new BatchRules(), new PaperAssembly(), new DirectionRules(), new ArrowRules(), new MiningException(), new ToolRatings(), new ItemLooks(), new FollowRules(), new LivingGate(), new PistonParts(), new Adhesion(), new CircuitParts(), new MachineWait(), new BrewProgress(), new RelationCuts(), new TraitParts(), new TraitReactions(),
            new ProcessCuts(), new PaperCargo(), new BladeRules(), new SkillChannels(), new com.abovethememe.core.impostor.ImpostorRoute(),
            new com.abovethememe.core.dayun.SurfaceSeams(), new com.abovethememe.core.kindness.DevotionRules(),
            new com.abovethememe.core.anomaly.Loan(), new com.abovethememe.core.bitter.GriefRules(),
            new com.abovethememe.photo.PhotoCuts(), new com.abovethememe.core.aimu.AimuCuts(),
            new com.abovethememe.core.egg.EggCord(),
            new com.abovethememe.core.longji.SpineGraft());

    private ConceptRules() {}

    static void hint(ItemStack stack,String text) { write(stack).putString(HINT,text); }

    static CompoundTag data(ItemStack stack) { return StackData.getTag(stack); }
    static CompoundTag write(ItemStack stack) { return StackData.getOrCreateTag(stack); }
    static void clear(ItemStack stack,String key) { StackData.removeTagKey(stack,key); }
    static void replace(ItemStack stack,CompoundTag tag) { StackData.setTag(stack,tag); }
    static CompoundTag snapshot(ItemStack stack) { return PowerComponents.snapshot(stack); }

    static double reach(ServerPlayer player) { return player.blockInteractionRange(); }

    static int stroke(ItemStack stack) {
        if (stack.isEmpty()) return 0;
        CompoundTag tag=StackData.getTag(stack);
        return tag==null ? 0 : tag.getInt(PistonDrive.TAG)&(PistonParts.NO_PUSH|PistonParts.CHANGE_PULL);
    }

    static void stroke(ItemStack stack,int mask) {
        if (mask==0) StackData.removeTagKey(stack,PistonDrive.TAG);
        else StackData.getOrCreateTag(stack).putInt(PistonDrive.TAG,mask);
    }

    public static Focus self(ServerPlayer user) {
        return new Focus(user,MODE_SELF,user,BlockPos.ZERO,ItemStack.EMPTY);
    }

    public static Focus world(ServerPlayer user) {
        return new Focus(user,MODE_WORLD,null,BlockPos.ZERO,ItemStack.EMPTY);
    }

    public static Focus block(ServerPlayer user, BlockPos at) {
        return new Focus(user,MODE_BLOCK,null,at.immutable(),ItemStack.EMPTY);
    }

    public static Focus entity(ServerPlayer user, LivingEntity target) {
        return new Focus(user,MODE_ENTITY,target,BlockPos.ZERO,ItemStack.EMPTY);
    }

    public static Focus item(ServerPlayer user, int mode, ItemStack stack) {
        return new Focus(user,mode,null,BlockPos.ZERO,stack);
    }

    public static ItemStack paper(String key, String title, String hint) {
        var stack = JsonTraitPaperItem.createGenericConceptPaper(0,key,title,"概念刀");
        StackData.getOrCreateTag(stack).putString(HINT,hint);
        return stack;
    }

    public static String key(ItemStack paper) {
        return paper != null && paper.getItem() instanceof JsonTraitPaperItem && StackData.hasTag(paper)
                ? StackData.getTag(paper).getString(JsonTraitPaperItem.TAG_KEY_ID) : "";
    }

    public static boolean special(ItemStack paper) {
        return paper != null && paper.getItem() instanceof JsonTraitPaperItem
                && StackData.hasTag(paper) && (data(paper).contains(HINT) || EffectRoutes.prepared(paper));
    }

    public static void describe(ItemStack stack, List<Component> tooltip) {
        if (EffectRoutes.prepared(stack)) {
            var tag=data(stack);
            tooltip.add(Component.literal(CarrierEffects.effectLabel(tag)).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal(EffectRoutes.hint(tag)).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("对空贴自己，右键贴目标。贴方块保留对象，时机在方块上选。").withStyle(ChatFormatting.GRAY));
            return;
        }
        String problem=ToolRatings.pending(stack);
        if (!problem.isEmpty()) {
            tooltip.add(Component.literal(problem+"。原纸可保留，补齐后继续使用。").withStyle(ChatFormatting.YELLOW));
            return;
        }
        tooltip.add(Component.literal(StackData.getTag(stack).getString(HINT)).withStyle(ChatFormatting.AQUA));
        if (key(stack).equals("machine:retrieve") || key(stack).equals("process:rain")
                || key(stack).equals("process:growth") || key(stack).equals("process:arrival")) return;
        if (key(stack).startsWith(ToolRatings.PREFIX) || key(stack).startsWith(ItemLooks.PREFIX) || key(stack).startsWith(FollowRules.PREFIX)
                || key(stack).startsWith(Adhesion.PREFIX)) {
            String wear=ItemLooks.hint(stack);
            if (!wear.isEmpty()) tooltip.add(Component.literal(wear).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("对空贴自己，右键贴目标。背包里拿纸右键物品，整叠只取一件。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (key(stack).startsWith(MiningException.PREFIX)) {
            tooltip.add(Component.literal("对空贴自己，或右键玩家、方块。取回时选择「普通采掘豁免」。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (key(stack).startsWith(ArrowRules.PREFIX)) {
            if (key(stack).equals(ArrowRules.PREFIX+"create"))
                tooltip.add(Component.literal("也可贴给自己或玩家，弓无箭时自动补箭。").withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.literal("右键骷髅，或在背包贴给弓、弓的权能纸和已嫁接的物品。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (key(stack).startsWith(WaveCues.PREFIX)) return;
        if (key(stack).startsWith(BatchRules.PREFIX)) {
            if (key(stack).equals(BatchRules.PREFIX+"chance")) {
                var roll=data(stack).getCompound(BatchPlan.ROLL);
                if (BatchPlan.valid(roll.getInt("mode")))
                    tooltip.add(Component.literal(BatchPlan.preview(roll.getInt("mode"))).withStyle(ChatFormatting.GOLD));
                if (roll.hasUUID("batch"))
                    tooltip.add(Component.literal("保留上次未完成的判定。").withStyle(ChatFormatting.GRAY));
            }
            return;
        }
        if (key(stack).startsWith(DirectionRules.PREFIX)) {
            tooltip.add(Component.literal("持刀解构本纸可翻面。贴给玩家可交换不同的方向，原方向退回。").withStyle(ChatFormatting.GRAY));
            if (key(stack).equals(DirectionRules.PREFIX+"vertical"))
                tooltip.add(Component.literal("重力方向相同时学会翻面 · V 选择，G 切换上下。").withStyle(ChatFormatting.GOLD));
            return;
        }
        if (key(stack).startsWith(PowerLinks.PREFIX)) {
            tooltip.add(Component.literal("右键机器供电面。用刀解构本纸，可选电量、充电面和收支方向。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (key(stack).startsWith(SharedActions.PREFIX) || key(stack).startsWith(ActionInheritance.PREFIX)) return;
        if (key(stack).startsWith(ActionLinks.PREFIX)) {
            tooltip.add(Component.literal("右键生物换触发者，右键原方块接回。解构连接纸可改起点。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (ActionRoutes.routed(stack)) {
            tooltip.add(Component.literal("主手持刀解构副手纸可调整接法。食物可整叠点选，只接一份。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (key(stack).startsWith(CircuitParts.PREFIX)) {
            var sheet=CircuitParts.Sheet.read(key(stack).substring(CircuitParts.PREFIX.length()));
            if (sheet!=null && (sheet.part()==CircuitParts.Part.PULSE || sheet.part()==CircuitParts.Part.DELAY))
                tooltip.add(Component.literal(sheet.part().portable()).withStyle(ChatFormatting.AQUA));
            tooltip.add(Component.literal("对空贴自己，右键贴目标，背包右键贴一件。技能键或工具右键瞄准。").withStyle(ChatFormatting.GRAY));
            return;
        }
        if (key(stack).startsWith("piston:") || key(stack).startsWith("gate:") || key(stack).startsWith("wait:") || key(stack).startsWith("brew:")
                || key(stack).equals("process:landing")
                || key(stack).startsWith("relation:") || key(stack).equals("photo:guest")) return;
        tooltip.add(Component.literal("嫁接物品 · 主手持纸，副手放单个目标，潜行对空右键。").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.literal("也可在生存背包或容器中拿起此纸，右键目标。").withStyle(ChatFormatting.GRAY));
    }

    public static List<TraitEntry> entries(Focus focus) {
        List<TraitEntry> rows = new ArrayList<>();
        for (RuleLayer layer : LAYERS) layer.list(focus,rows);
        return rows;
    }

    static List<TraitEntry> extend(Focus focus, List<TraitEntry> base) {
        var rows = entries(focus);
        WavePicker.fold(rows);
        rows.addAll(base);
        TraitOrder.sort(focus.mode(),rows,null);
        return rows;
    }

    static boolean cut(Focus focus, SeverTraitRequestPacket request) {
        var player = focus.actor();
        if (request.actionKind() != KIND_RULE || request.intParam()!=0 || request.targetMode()!=focus.mode()
                || !player.isAlive() || player.isSpectator()) return false;
        var key = request.strParam();
        if (key.startsWith(ActionSettings.EDIT) || key.startsWith(ToolRatings.EDIT) || key.startsWith(ItemLooks.EDIT)) {
            boolean changed=key.startsWith(ItemLooks.EDIT) ? ItemLooks.configure(focus,key)
                    : key.startsWith(ToolRatings.EDIT) ? ToolRatings.configure(focus,key) : ActionRoutes.configure(focus,key);
            if (!changed) return false;
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
            return true;
        }
        for (RuleLayer layer : LAYERS) {
            if (!key.startsWith(layer.prefix())) continue;
            List<TraitEntry> fresh = new ArrayList<>();
            layer.list(focus,fresh);
            if (fresh.stream().noneMatch(row -> !row.severed() && row.keyId().equals(key))) break;
            var result = layer.cut(focus,key.substring(layer.prefix().length()));
            if (result.isEmpty()) {
                if (!(layer instanceof ToolRatings) || !EffectRoutes.clearPrint(focus,key)) return false;
            } else ConceptKnifeDispatcher.giveOrDrop(focus.level(),player,player,result);
            player.getInventory().setChanged();
            player.containerMenu.broadcastChanges();
            ConceptSight.sound(focus.level(), player.blockPosition(),SoundEvents.AMETHYST_CLUSTER_BREAK,
                    SoundSource.PLAYERS,.75f,1.2f);
            return true;
        }
        player.displayClientMessage(Component.literal("联系或状态已改变，请重新解构。").withStyle(ChatFormatting.YELLOW),true);
        return false;
    }

    static final String MOUNT = "abovethememe:mounted_face";

    /** Reconnect a transported part without playing a second hand-to-block transfer. */
    static boolean remount(ServerPlayer player, BlockPos pos, ItemStack paper) {
        var tag=write(paper);
        var face=net.minecraft.core.Direction.byName(tag.getString(MOUNT));
        tag.remove(MOUNT);
        var focus=block(player,pos).on(face);
        if (MagneticBlocks.supports(paper)) return MagneticBlocks.install(focus,paper);
        if (EffectRoutes.prepared(paper)) return EffectRoutes.install(focus,tag,true);
        var key=key(paper);
        for (var layer:LAYERS) {
            if (!key.startsWith(layer.prefix())) continue;
            if (layer instanceof ActionRoutes || layer instanceof WaveCues || layer instanceof MiningException
                    || layer instanceof ToolRatings || layer instanceof PistonParts || layer instanceof CircuitParts
                    || layer instanceof MachineWait)
                return layer.apply(focus,paper,key.substring(layer.prefix().length()));
        }
        return false;
    }

    public static boolean apply(Focus focus, ItemStack paper) {
        ServerPlayer user = focus.actor();
        boolean field = focus.block() && MagneticBlocks.supports(paper);
        if ((!field && !special(paper)) || paper.isEmpty() || user.isSpectator() || !user.isAlive()) return false;
        if (focus.block() && (!user.mayBuild() || !focus.level().hasChunkAt(focus.pos())
                || !focus.level().mayInteract(user,focus.pos()) || focus.pos().distToCenterSqr(user.position())>100)) return false;
        if (focus.target() instanceof LivingEntity living && (living.level()!=focus.level()
                || !living.isAlive() || living.isSpectator())) return false;
        if (focus.item() && (focus.stack().getCount()!=1 || focus.stack()==paper)) return false;
        if (field || EffectRoutes.prepared(paper)) {
            boolean print=!field && focus.block() && user.getAbilities().instabuild;
            boolean installed=field ? MagneticBlocks.install(focus,paper) : EffectRoutes.install(focus,data(paper),!print);
            if (!installed) return false;
            GraftWeave.graft(focus,paper);
            if (!print) paper.shrink(1);
            user.getInventory().setChanged();
            return true;
        }
        String key = key(paper);
        for (RuleLayer layer : LAYERS) {
            if (!key.startsWith(layer.prefix())) continue;
            boolean restore=ItemLooks.restores(focus,focus.stack(),key);
            if (!layer.apply(focus,paper,key.substring(layer.prefix().length()))) return false;
            GraftWeave.graft(focus,paper,restore);
            paper.shrink(1);
            user.getInventory().setChanged();
            ConceptSight.sound(user.serverLevel(), user.blockPosition(),SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS,.8f,1.4f);
            return true;
        }
        return false;
    }

    private static Focus paperTarget(ServerPlayer player, ItemStack paper, BlockPos clicked) {
        if (key(paper).startsWith("gate:")) {
            var portal = LivingGate.aimed(player);
            if (portal != null) return block(player,portal);
        }
        return clicked == null ? self(player) : block(player,clicked);
    }

    public static void missed(Player user, ItemStack sheet) {
        String id=key(sheet);
        // These paths already show a specific reason at the point of failure.
        if (id.equals("machine:retrieve")) return;
        var tag=data(sheet);
        String hint;
        if (tag==null || tag.isEmpty()) hint="这张纸是空白的";
        else if (JsonTraitPaperItem.KIND_BLOCK_UI.equals(tag.getString(JsonTraitPaperItem.TAG_PAPER_KIND)))
            hint="先关闭随身界面，或切回已接上的界面";
        else if (id.startsWith(IngredientPower.KEY)) hint="检查是否已学会这种配方印记，或材料是否已加载";
        else if ("process:rain".equals(id)) hint="检查余雨时间和目标身上已有的雨";
        else if ("process:growth".equals(id)) hint="检查建筑顶部、树苗阶段或已有的生长技能";
        else if (id.startsWith("process:")) hint="检查原目标、接续纸和已有的预切";
        else if (id.startsWith("direction:")) hint="检查当前重力方向和已学会的翻面";
        else if (id.equals(EntityConceptRulesHandler.BIO_SCALE)) hint="检查头顶空间和已有的身高特性";
        else if (id.startsWith("part:") || id.startsWith("wait:") || id.startsWith("brew:"))
            hint="需要匹配的机器或互补的部件";
        else if (id.startsWith("relation:")) hint="检查关系两端是否在场";
        else hint="检查目标是否匹配或已有相同特性";
        ConceptSight.tell(user,Component.literal("纸已保留 · "+hint).withStyle(ChatFormatting.GRAY),true);
    }

    public static InteractionResult place(UseOnContext context) {
        var stack=context.getItemInHand();
        if (context.getPlayer() instanceof ServerPlayer sp) {
            if (!apply(paperTarget(sp,stack,context.getClickedPos()).on(context.getClickedFace()),stack)) {
                missed(sp,stack);
                return InteractionResult.FAIL;
            }
            if (stack.isEmpty() && sp.getItemInHand(context.getHand())==stack)
                sp.setItemInHand(context.getHand(),ItemStack.EMPTY);
        }
        return InteractionResult.sidedSuccess(context.getLevel().isClientSide);
    }

    public static InteractionResult touch(Player player, ItemStack stack, LivingEntity target) {
        if (player instanceof ServerPlayer sp && !apply(entity(sp,target),stack)) {
            missed(sp,stack);
            return InteractionResult.FAIL;
        }
        return InteractionResult.sidedSuccess(player.level().isClientSide);
    }

    public static InteractionResultHolder<ItemStack> use(Player player, InteractionHand hand) {
        var stack = player.getItemInHand(hand);
        if (player instanceof ServerPlayer sp) {
            // Creative inventory clicks are client-side. This path resolves both real stacks on the server.
            // Never fall through to a self graft after a failed attempt on the off hand.
            var offhand = sp.getOffhandItem();
            boolean toItem = hand == InteractionHand.MAIN_HAND && sp.isShiftKeyDown() && !offhand.isEmpty();
            if (toItem && RightClickChoices.preview(sp,null,offhand,stack,false))
                return InteractionResultHolder.sidedSuccess(stack,false);
            int ink=toItem ? GraftWeave.itemInk(stack,offhand) : 0;
            boolean used = toItem ? attachToItem(sp,MODE_OFFHAND_ITEM,offhand,stack) : apply(paperTarget(sp,stack,null),stack);
            if (!used) {
                missed(sp,stack);
                return InteractionResultHolder.fail(stack);
            }
            if (stack.isEmpty() && sp.getItemInHand(hand) == stack) sp.setItemInHand(hand,ItemStack.EMPTY);
            if (used && toItem) {
                GraftWeave.inventory(sp,-1,ink);
                sp.containerMenu.broadcastChanges();
            }
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand),player.level().isClientSide);
    }

    private static boolean attachToItem(ServerPlayer player, int mode, ItemStack target, ItemStack paper) {
        if (target.isEmpty()) return false;
        var unit=target.getCount()>1 ? target.copyWithCount(1) : target;
        if (apply(item(player,mode,unit),paper)) {
            if (unit!=target) {
                target.shrink(1);
                if (!player.getInventory().add(unit)) player.drop(unit,false);
            }
            return true;
        }
        // Relation cuts already report the specific ownership or endpoint error.
        if ("process:death".equals(key(paper))) {
            player.displayClientMessage(Component.literal("请先截住死亡，再在原生物 12 格内用有效的纸嫁接食物、饲料或已放下的蛋糕。纸已保留。")
                    .withStyle(ChatFormatting.YELLOW),true);
        } else if (!key(paper).startsWith("relation:")) {
            player.displayClientMessage(Component.literal("无法嫁接到「" + target.getHoverName().getString()
                    + "」，特性纸已保留。" + (mode==MODE_OFFHAND_ITEM ? "潜行自用时请清空副手。" : "")).withStyle(ChatFormatting.YELLOW),true);
        }
        return false;
    }

    public static boolean attach(ItemStack paper, Slot slot, ClickAction action, Player player) {
        if (action != ClickAction.SECONDARY || !slot.hasItem() || !slot.allowModification(player)) return false;
        if (player instanceof ServerPlayer sp) {
            if (RightClickChoices.preview(sp,slot,slot.getItem(),paper,false)) return true;
            int ink=GraftWeave.itemInk(paper,slot.getItem());
            if (attachToItem(sp,MODE_CONTAINER_SLOT,slot.getItem(),paper)) {
                GraftWeave.inventory(sp,slot.index,ink);
                slot.setChanged();
                sp.containerMenu.broadcastChanges();
            }
        }
        return true;
    }

    public static boolean attachReverse(ItemStack paper,ItemStack held,Slot slot,Player player) {
        if (held.isEmpty() || held.getItem() instanceof JsonTraitPaperItem) return false;
        if (player instanceof ServerPlayer sp) {
            if (RightClickChoices.preview(sp,slot,held,paper,true)) return true;
            int ink=GraftWeave.itemInk(paper,held);
            if (attachToItem(sp,MODE_CONTAINER_SLOT,held,paper)) {
                if (paper.isEmpty()) slot.set(ItemStack.EMPTY);
                GraftWeave.inventory(sp,slot.index,ink);
                slot.setChanged();
                sp.containerMenu.broadcastChanges();
            }
        }
        return true;
    }
}
