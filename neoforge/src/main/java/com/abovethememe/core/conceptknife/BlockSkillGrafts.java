package com.abovethememe.core.conceptknife;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.item.JsonTraitPaperItem;
import com.abovethememe.network.OpenTraitSeverScreenPacket;
import com.abovethememe.registry.ModItems;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.bus.api.Event;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static com.abovethememe.core.conceptknife.BlockMechanicManager.*;
import static com.abovethememe.item.JsonTraitPaperItem.*;

/** The host is a position in one ServerLevel. Neither the block nor its real block entity is replaced. */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class BlockSkillGrafts {
    private static final int MAX_PAPERS = 64;
    private static final int COOLDOWN = 20;
    private static final int RANGE = 16;
    private static final String FALLING_ABILITIES = "abovethememe:falling_abilities";
    private final BlockSeverSavedData data;
    private final Map<Long, Host> hosts = new HashMap<>();

    BlockSkillGrafts(BlockSeverSavedData data) {
        this.data = data;
    }

    private record Paper(UUID id, UUID owner, CompoundTag tag, boolean returnable, @Nullable Direction face, BlockState source,
                         @Nullable Fluid fluid) {
        Paper(UUID id, UUID owner, CompoundTag tag, boolean returnable) {
            this(id,owner,tag,returnable,null);
        }
        Paper(UUID id, UUID owner, CompoundTag tag, boolean returnable, @Nullable Direction face) {
            this(id, owner, tag, returnable, face, BlockEssence.source(tag),
                    FluidBody.paper(tag) ? FluidBody.resolve(tag.getString(TAG_KEY_ID)) : null);
        }

        String key() { return "block_ability:" + id; }

        ItemStack stack() {
            ItemStack paper = new ItemStack(ModItems.JSON_TRAIT_PAPER.get());
            StackData.setTag(paper, tag.copy());
            if (EffectRoutes.isEffect(tag)) RecipientRoutes.set(ConceptRules.write(paper),RecipientRoutes.ORIGINAL);
            if (BlockEssence.isPaper(tag)) StackData.getOrCreateTag(paper).remove("switchData");
            return paper;
        }
    }

    private static final class Host {
        BlockPos pos;
        final String block;
        final List<Paper> papers = new ArrayList<>();
        int cursor;
        int materialCuts; // one per placed unit, also for merged slabs
        boolean powered;
        long ready;
        boolean casting;

        Host(BlockPos pos, String block) {
            this.pos = pos.immutable();
            this.block = block;
        }

        boolean matches(BlockState state) {
            return !state.isAir() && (block.equals(String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())))
                    || FoodBlockEffects.sameCake(block,state));
        }
    }

    public static boolean isAbility(String kind, @Nullable String key) {
        if (KIND_BLOCK_TRAIT.equals(kind) && FluidBody.matches(key)) return true;
        if (KIND_ITEM_SPECIAL.equals(kind) && key!=null
                && (key.startsWith(IngredientPower.KEY) || key.startsWith(ArmorShell.KEY)
                    || key.startsWith(UpgradePart.KEY)
                    || key.startsWith(MountArmor.KEY)
                    || key.startsWith(LoomPattern.KEY) || key.startsWith(NativeMeal.KEY))) return true;
        return EquipmentLoans.kind(kind) || BlockEssence.isPaper(kind, key) || ItemPowerActivation.isPower(kind, key) || KIND_EFFECT.equals(kind) || KIND_NATIVE_SKILL.equals(kind) || KIND_NATIVE_ON_HIT.equals(kind)
                || KIND_MOD_GOAL.equals(kind) && key != null && key.contains("|");
    }

    private static @Nullable MobEffect effect(CompoundTag tag) {
        ResourceLocation id = ResourceLocation.tryParse(tag.getString(TAG_EFFECT_ID));
        return id != null && net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.containsKey(id) ? net.minecraft.core.registries.BuiltInRegistries.MOB_EFFECT.get(id) : null;
    }

    public static boolean supports(@Nullable CompoundTag tag) {
        if (tag == null) return false;
        String kind = tag.getString(TAG_PAPER_KIND);
        String key = tag.getString(TAG_KEY_ID);
        if (SkillAssessment.breath(key)) return KIND_NATIVE_SKILL.equals(kind) && SkillAssessment.ready(key);
        if (!isAbility(kind, key)) return false;
        if (KIND_BLOCK_TRAIT.equals(kind) && FluidBody.matches(key))
            return FluidBody.paper(tag) && FluidBody.resolve(key)!=null;
        if (UpgradePart.paper(tag)) return !UpgradePart.proxy(tag).isEmpty();
        if (MountArmor.paper(tag)) return !MountArmor.proxy(tag).isEmpty();
        if (LoomPattern.paper(tag)) return LoomPattern.supports(tag);
        if (NativeMeal.paper(tag)) return !NativeMeal.proxy(tag).isEmpty();
        if (ArmorShell.paper(tag)) return !ArmorShell.proxy(tag).isEmpty();
        if (IngredientPower.paper(tag)) return !IngredientPower.sanitize(tag).isEmpty();
        if (EquipmentLoans.kind(kind)) return EquipmentLoans.supports(tag);
        if (BlockEssence.isPaper(tag)) return BlockEssence.supports(tag);
        if (ItemPowerActivation.isPower(kind, key)) {
            return ItemPowerActivation.supports(tag) && !ItemPowerActivation.sanitize(tag).isEmpty();
        }
        if (KIND_EFFECT.equals(kind)) return effect(tag) != null;
        if (KIND_NATIVE_ON_HIT.equals(kind)) {
            ResourceLocation id = ResourceLocation.tryParse(key);
            return id != null && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.containsKey(id)
                    && net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getOptional(id).orElse(null) != net.minecraft.world.entity.EntityType.PLAYER;
        }
        int split = key.indexOf('|');
        return split > 0 && (operatorSkill(key) || NativeMobMechanicEngine.canCastSkillFromHost(key));
    }

    /** These need a real, consenting user. A redstone signal never teleports bystanders or opens their menus. */
    private static boolean operatorSkill(String key) {
        int split = key.indexOf('|');
        if (split < 1) return false;
        return switch (key.substring(0, split)) {
            case "vex_phase", "phase_ghost", "enderman_tp", "crafting_table", "open_chest",
                    "open_ender_chest", "open_anvil", "open_stonecutter", "open_enchanting",
                    "open_grindstone", "open_loom", "villager_trade", "use_bed", "enderman_carry",
                    "portal_blink", "play_note", "ring_bell", "eat_self_bite", "fire_dispenser" -> true;
            default -> false;
        };
    }

    /** No class whitelist. Liquids keep a coordinate-bound effect, never a spreading clone. */
    public static boolean canHost(BlockState state, CompoundTag tag) {
        if (SkillAssessment.breath(tag.getString(TAG_KEY_ID))) return !state.isAir() && supports(tag);
        if (FluidBody.paper(tag)) {
            var nativeSource = FluidBody.source(state.getFluidState().getType());
            return !state.isAir() && (nativeSource==null || !FluidBody.key(nativeSource).equals(tag.getString(TAG_KEY_ID)));
        }
        return !state.isAir() && (!(state.getBlock() instanceof net.minecraft.world.level.block.LiquidBlock)
                || KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND)) || BlockEssence.isPaper(tag) || EquipmentLoans.passive(tag));
    }

    private static int duration(CompoundTag tag) {
        int ticks = tag.contains(TAG_EFFECT_DUR) ? tag.getInt(TAG_EFFECT_DUR) : 200;
        return ticks == MobEffectInstance.INFINITE_DURATION ? ticks : Math.max(1, ticks);
    }

    /** Keep ability fields and bounded item state. Never copy inventories or ownership bindings. */
    public static CompoundTag sanitize(@Nullable CompoundTag tag) {
        CompoundTag copy = new CompoundTag();
        if (tag == null) return copy;
        String kind = tag.getString(TAG_PAPER_KIND), key = tag.getString(TAG_KEY_ID);
        if (!isAbility(kind, key)) return copy;
        if (KIND_BLOCK_TRAIT.equals(kind) && FluidBody.matches(key)) return FluidBody.sanitize(tag);
        if (UpgradePart.paper(tag)) return UpgradePart.sanitize(tag);
        if (MountArmor.paper(tag)) return MountArmor.sanitize(tag);
        if (LoomPattern.paper(tag)) return LoomPattern.sanitize(tag);
        if (NativeMeal.paper(tag)) return NativeMeal.sanitize(tag);
        if (ArmorShell.paper(tag)) return ArmorShell.sanitize(tag);
        if (IngredientPower.paper(tag)) return IngredientPower.sanitize(tag);
        if (EquipmentLoans.kind(kind)) return EquipmentLoans.sanitize(tag);
        if (BlockEssence.isPaper(tag)) return BlockEssence.sanitize(tag);
        if (ItemPowerActivation.isPower(kind, key)) return ItemPowerActivation.sanitize(tag);
        if (KIND_EFFECT.equals(kind)) {
            String id = tag.getString(TAG_EFFECT_ID);
            if (id.length() > 256 || ResourceLocation.tryParse(id) == null) return copy;
            copy.putString(TAG_EFFECT_ID, id);
            copy.putInt(TAG_EFFECT_AMP, Math.max(0, Math.min(255, tag.getInt(TAG_EFFECT_AMP))));
            copy.putInt(TAG_EFFECT_DUR, duration(tag));
            CarrierEffects.copyAppearance(tag, copy);
            DirectionRules.copyEffectDirection(tag,copy);
            if (tag.contains(FoodEffectTransfer.CHANCE))
                copy.putFloat(FoodEffectTransfer.CHANCE,FoodEffectTransfer.chance(tag));
            copy.putInt(TAG_TRAIT_BIT, com.abovethememe.capability.sever.ISeveredCapability.TRAIT_IMMUNITIES);
        } else {
            if (key.length() > 512 || (KIND_NATIVE_ON_HIT.equals(kind)
                    ? ResourceLocation.tryParse(key) == null : key.indexOf('|') < 1)) return copy;
            copy.putString(TAG_KEY_ID, key);
        }
        copy.putString(TAG_PAPER_KIND, kind);
        for (String field : List.of(TAG_DISPLAY_LABEL, TAG_SOURCE_NAME)) {
            String value = tag.getString(field);
            if (!value.isEmpty()) copy.putString(field, value.substring(0, Math.min(128, value.length())));
        }
        return copy;
    }

    static boolean sameAbility(CompoundTag a, CompoundTag b) {
        if (UpgradePart.paper(a) && UpgradePart.paper(b)) return a.getString(TAG_KEY_ID).equals(b.getString(TAG_KEY_ID));
        if (MountArmor.paper(a) && MountArmor.paper(b)) return MountArmor.same(a,b);
        if (NativeMeal.paper(a) && NativeMeal.paper(b)) return true;
        if (ArmorShell.item(a)!=null && ArmorShell.item(b)!=null)
            return ArmorShell.item(a).getEquipmentSlot()==ArmorShell.item(b).getEquipmentSlot();
        if (EquipmentLoans.passive(a) || EquipmentLoans.passive(b)) return EquipmentLoans.same(a,b);
        if (BlockEssence.isPaper(a) && BlockEssence.isPaper(b)) {
            if (BlockEssence.family(a) == BlockEssence.SWITCH && BlockEssence.family(b) == BlockEssence.SWITCH) return true;
            return a.getString(TAG_KEY_ID).equals(b.getString(TAG_KEY_ID))
                    && BlockEssence.source(a) == BlockEssence.source(b)
                    && a.getString(BlockJukeboxPower.TRACK).equals(b.getString(BlockJukeboxPower.TRACK));
        }
        if (KIND_EFFECT.equals(a.getString(TAG_PAPER_KIND))) {
            return a.getString(TAG_EFFECT_ID).equals(b.getString(TAG_EFFECT_ID))
                    && a.getInt(TAG_EFFECT_AMP) == b.getInt(TAG_EFFECT_AMP)
                    && a.getInt(TAG_EFFECT_DUR) == b.getInt(TAG_EFFECT_DUR);
        }
        return a.getString(TAG_KEY_ID).equals(b.getString(TAG_KEY_ID));
    }

    public static InteractionResult install(ServerLevel level, @Nullable Player player, BlockPos pos, ItemStack stack,
                                            boolean interactive) {
        return install(level,player,pos,stack,interactive,null);
    }

    public static InteractionResult install(ServerLevel level, @Nullable Player player, BlockPos pos, ItemStack stack,
                                            boolean interactive,@Nullable Direction face) {
        if (player == null || player.isSpectator() || player.level() != level || !level.isLoaded(pos)
                || !(stack.getItem() instanceof JsonTraitPaperItem) || !StackData.hasTag(stack)) return InteractionResult.FAIL;
        BlockState state = level.getBlockState(pos);
        CompoundTag tag = sanitize(StackData.getTag(stack));
        if (!canHost(state, tag) || !SkillAssessment.available(tag) || hasFlag(level, pos, BLOCK_FLOW_CLONE)
                || (FluidBody.paper(tag) || UpgradePart.paper(tag) || MountArmor.paper(tag) || NativeMeal.paper(tag) || LoomPattern.paper(tag)) && ConceptItemGrafting.hasAnyGraft(stack)
                || tag.isEmpty() || (interactive && (!supports(tag) || !player.mayBuild() || !level.mayInteract(player, pos)))) {
            if (interactive) player.displayClientMessage(Component.literal("此方块或能力无法触发，纸张已保留。")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.FAIL;
        }
        BlockSkillGrafts store = BlockSeverSavedData.get(level).abilities;
        Host host = store.hosts.get(pos.asLong());
        if (host == null || !host.matches(state)) {
            host = new Host(pos, String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())));
            host.powered = level.hasNeighborSignal(pos);
            store.hosts.put(pos.asLong(), host);
            store.tickList = List.of();
        }
        if (host.papers.size() >= MAX_PAPERS || (interactive || FluidBody.paper(tag) || UpgradePart.paper(tag) || MountArmor.paper(tag) || ArmorShell.paper(tag) || NativeMeal.paper(tag) || LoomPattern.paper(tag) || BlockEssence.family(tag) == BlockEssence.SWITCH)
                && host.papers.stream().anyMatch(p -> sameAbility(p.tag, tag))) {
            if (interactive) player.displayClientMessage(Component.literal("能力已存在或方块已满，纸张已保留。")
                    .withStyle(ChatFormatting.YELLOW), true);
            return InteractionResult.FAIL;
        }
        boolean returnable = !player.getAbilities().instabuild;
        String kind=tag.getString(TAG_PAPER_KIND);
        Direction outlet=KIND_EFFECT.equals(kind) ? face : null;
        if (KIND_NATIVE_SKILL.equals(kind)) outlet=face!=null ? face : player.getDirection().getOpposite();
        host.papers.add(new Paper(UUID.randomUUID(), player.getUUID(), tag.copy(), returnable,outlet));
        applyBlockGraft(level, pos, GRAFT_ABILITY, 1.5f, 0);
        if (BlockEssence.family(tag) == BlockEssence.SWITCH)
            GraftedRedstone.installed(level,pos,host.papers.get(host.papers.size()-1).tag);
        if (EquipmentLoans.passive(tag)) EquipmentLoans.changed(level,pos);
        if (interactive) {
            if (returnable) stack.shrink(1);
            pulse(level, Vec3.atCenterOf(pos));
            ConceptSight.tell(player, Component.literal("已嫁接 " + host.papers.size() + " 项 · "
                    + (FluidBody.paper(tag) ? "踩上或进入方块时接触" + FluidBody.name(tag.getString(TAG_KEY_ID)) + "，赋予者豁免"
                        : SkillAssessment.breath(tag.getString(TAG_KEY_ID)) ? SkillAssessment.blockHint(state,tag)
                        : LoomPattern.paper(tag) ? "站上方块，织布机图案槽留空即可共享"
                        : UpgradePart.paper(tag) ? "副手概念刀，主手单件物品，潜行右键移植组件"
                        : MountArmor.paper(tag) ? "站上方块借坐骑护甲，离开解除"
                        : NativeMeal.paper(tag) ? "潜行空主手右键享用一份，保留方块"
                        : ArmorShell.paper(tag) ? "站上方块借用原甲，离开解除，共用剩余耐久"
                        : IngredientPower.paper(tag) ? "生存模式挖回同种方块即可作材料，异种掉落退纸"
                        : ItemPowerActivation.lends(tag) ? "站上借用 · " + ItemPowerActivation.loanHint(tag)
                        : EquipmentLoans.passive(tag) ? "站上或进入方块时生效，离开后解除"
                        : KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND)) && edible(level,pos)
                        ? "每次吃到一口时作用于食用者" + FoodEffectTransfer.chanceLabel(tag)
                        : BlockEssence.isPaper(tag) ? BlockEssence.instructions(BlockEssence.family(tag), false) : "潜行空手右键或红石通电触发"))
                    .withStyle(ChatFormatting.AQUA), true);
        }
        return InteractionResult.SUCCESS;
    }

    // Keep the original paper even if the mod is later removed. The knife can still recover it.
    void save(long packed, CompoundTag entry) {
        Host host = hosts.get(packed);
        if (host == null) return;
        CompoundTag tag = new CompoundTag();
        tag.putString("block", host.block);
        if (host.materialCuts>0) tag.putInt("materialCuts",host.materialCuts);
        tag.putInt("index", host.cursor);
        tag.putBoolean("powered", host.powered);
        tag.putLong("ready", host.ready);
        ListTag sheets = new ListTag();
        for (Paper p : host.papers) {
            CompoundTag t = new CompoundTag();
            t.putUUID("id", p.id);
            t.putUUID("owner", p.owner);
            t.putBoolean("returnable", p.returnable);
            if (p.face!=null) t.putString("face",p.face.getName());
            t.put("paper", p.tag.copy());
            sheets.add(t);
        }
        tag.put("papers", sheets);
        entry.put("abilities", tag);
    }

    boolean load(long packed, CompoundTag tag) {
        if (tag.getString("block").isEmpty() || ResourceLocation.tryParse(tag.getString("block")) == null) return false;
        Host host = new Host(BlockPos.of(packed), tag.getString("block"));
        ListTag sheets = tag.getList("papers", Tag.TAG_COMPOUND);
        for (int i = 0; i < Math.min(MAX_PAPERS, sheets.size()); ++i) {
            CompoundTag t = sheets.getCompound(i);
            CompoundTag paper = sanitize(t.getCompound("paper"));
            if (EffectRoutes.isEffect(paper)) RecipientRoutes.set(paper,RecipientRoutes.mode(t.getCompound("paper")));
            if (BlockEssence.family(paper) == BlockEssence.SWITCH
                    && t.getCompound("paper").contains("switchData", Tag.TAG_COMPOUND)) {
                CompoundTag raw = t.getCompound("paper").getCompound("switchData");
                paper.put("switchData",GraftedRedstone.restore(raw,BlockEssence.source(paper)));
            }
            if (t.hasUUID("id") && t.hasUUID("owner")
                    && isAbility(paper.getString(TAG_PAPER_KIND), paper.getString(TAG_KEY_ID))) {
                host.papers.add(new Paper(t.getUUID("id"), t.getUUID("owner"), paper.copy(), t.getBoolean("returnable"),
                        Direction.byName(t.getString("face"))));
            }
        }
        host.materialCuts = Math.min(64,Math.max(0,tag.getInt("materialCuts")));
        if (host.papers.isEmpty() && host.materialCuts==0) return false;
        host.cursor = Math.floorMod(tag.getInt("index"), Math.max(1,host.papers.size()));
        host.powered = tag.getBoolean("powered");
        host.ready = tag.getLong("ready");
        hosts.put(packed, host);
        tickList = List.of();
        return true;
    }

    void remove(BlockPos pos) {
        hosts.remove(pos.asLong());
        tickList = List.of();
    }

    void describe(ServerLevel level, BlockPos pos, List<OpenTraitSeverScreenPacket.TraitEntry> entries) {
        Host host = hosts.get(pos.asLong());
        if (host == null || !host.matches(level.getBlockState(pos))) return;
        for (int i = 0; i < host.papers.size(); ++i) {
            Paper p = host.papers.get(i);
            String title = (i == host.cursor ? "▶ " : "") + (supports(p.tag) ? "[方块能力] " : "[待取回] ")
                    + p.stack().getHoverName().getString();
            String action = p.returnable ? "切下取回原纸。" : "创造模式印记，切下只会清除。";
            String detail = operatorSkill(p.tag.getString(TAG_KEY_ID)) ? "潜行空手右键 · 仅作用于操作者"
                    : "潜行空手右键或红石上升沿轮流触发";
            if (SkillAssessment.breath(p.tag.getString(TAG_KEY_ID)))
                detail = SkillAssessment.blockHint(level.getBlockState(pos),p.tag);
            if (BlockEssence.isPaper(p.tag)) {
                title = (i == host.cursor ? "▶ " : "") + "[已赋予特性] " + p.tag.getString(TAG_DISPLAY_LABEL);
                detail = BlockEssence.instructions(BlockEssence.family(p.tag), false);
            }
            if (FluidBody.paper(p.tag)) {
                title = (p.fluid==null ? "[待取回] " : "[流体接触] ") + FluidBody.name(p.tag.getString(TAG_KEY_ID));
                detail = "踩上或进入方块时触发原流体效果，赋予者豁免。";
            }
            if (UpgradePart.paper(p.tag)) {
                title="[升级组件] "+p.tag.getString(TAG_SOURCE_NAME);
                detail=UpgradePart.hint(p.tag);
            }
            if (MountArmor.paper(p.tag)) {
                title="[坐骑护甲] "+p.tag.getString(TAG_SOURCE_NAME);
                detail=MountArmor.hint(p.tag);
            }
            if (LoomPattern.paper(p.tag)) {
                title="[织布图案] "+p.tag.getString(TAG_SOURCE_NAME);
                detail="站在方块上使用织布机 · 图案槽留空 · 离开即撤销";
            }
            if (NativeMeal.paper(p.tag)) {
                title="[原生食用] "+p.tag.getString(TAG_SOURCE_NAME);
                detail="潜行空主手右键食用一份 · 吃完保留方块";
            }
            if (ArmorShell.paper(p.tag)) {
                title="[原生护甲] "+p.tag.getString(TAG_SOURCE_NAME);
                detail=ArmorShell.hint(p.tag);
            }
            if (IngredientPower.paper(p.tag)) {
                title = "[配方材料] " + p.tag.getString(TAG_SOURCE_NAME);
                detail = "挖回同种方块即可作材料，异种掉落退纸。";
            }
            if (ItemPowerActivation.lends(p.tag)) {
                String name = p.tag.getString(TAG_SOURCE_NAME);
                if (name.isEmpty()) name = p.tag.getString(TAG_DISPLAY_LABEL);
                title = "[物品特性] " + name;
                detail = "站上借用 · " + ItemPowerActivation.loanHint(p.tag);
            }
            if (EquipmentLoans.passive(p.tag)) {
                title = (supports(p.tag) ? "" : "[待取回] ") + EquipmentLoans.label(p.tag);
                detail = "站上或进入时生效，离开后解除。";
            }
            if (KIND_EFFECT.equals(p.tag.getString(TAG_PAPER_KIND))) {
                MobEffectInstance spec = CarrierEffects.read(p.tag, "");
                if (spec != null) {
                    title = (i == host.cursor ? "▶ " : "") + "[方块效果] " + spec.getEffect().value().getDisplayName().getString()
                            + " " + (spec.getAmplifier() + 1) + " 级 · " + CarrierEffects.durationLabel(spec);
                    if (edible(level,pos)) {
                        title = title.replace("[方块效果]","[食用效果]");
                        detail = "吃到一口时作用于食用者" + FoodEffectTransfer.chanceLabel(p.tag);
                    } else if (host.papers.stream().allMatch(s -> automatic(s.tag) || KIND_EFFECT.equals(s.tag.getString(TAG_PAPER_KIND))))
                        detail = "踩上或进入 · 潜行空手右键 · 红石通电";
                }
            }
            entries.add(new OpenTraitSeverScreenPacket.TraitEntry(OpenTraitSeverScreenPacket.KIND_BLOCK_TRAIT,
                    BLOCK_RECOVER_ABILITY, p.key(), ConceptBranch.paperPrefix(p.tag.getString(TAG_KEY_ID), "")+title, detail + "\n" + action, false,
                    (UpgradePart.paper(p.tag) || MountArmor.paper(p.tag) || LoomPattern.paper(p.tag) || NativeMeal.paper(p.tag) || ArmorShell.paper(p.tag) || IngredientPower.paper(p.tag) || ItemPowerActivation.isPower(p.tag)) ? p.tag.getString(TAG_SOURCE_ITEM_ID) : ""));
        }
    }

    private @Nullable Host doseHost(RuleLayer.Focus f) {
        var host=hosts.get(f.pos().asLong());
        return host!=null && !host.casting && f.level().isLoaded(f.pos())
                && host.matches(f.level().getBlockState(f.pos())) ? host : null;
    }

    static void listDoses(RuleLayer.Focus f,List<EffectRoutes.Source> out) {
        if (!f.block()) return;
        var host=BlockSeverSavedData.get(f.level()).abilities.doseHost(f);
        if (host==null) return;
        for (var p:host.papers) {
            if (KIND_EFFECT.equals(p.tag.getString(TAG_PAPER_KIND)))
                out.add(new EffectRoutes.Source("block/"+p.id,p.tag,-2));
        }
    }

    static boolean rerouteDose(RuleLayer.Focus f,String token,CompoundTag tag) {
        if (!f.block()) return false;
        var store=BlockSeverSavedData.get(f.level()).abilities;
        var host=store.doseHost(f);
        if (host==null) return false;
        for (int i=0;i<host.papers.size();i++) {
            var p=host.papers.get(i);
            if (!KIND_EFFECT.equals(p.tag.getString(TAG_PAPER_KIND)) || !("block/"+p.id).equals(token)) continue;
            // Older effect papers have no saved face. Use the face picked in the current edit.
            Direction face=p.face!=null ? p.face : MiningGrants.outlet(f);
            if (TriggerRoutes.mode(tag)==TriggerRoutes.DEFAULT) {
                // Same paper, owner and position in the cycle. Only its recipient changes.
                var edited=p.tag.copy();
                RecipientRoutes.set(edited,RecipientRoutes.mode(tag));
                host.papers.set(i,new Paper(p.id,p.owner,edited,p.returnable,face));
                store.data.setDirty();
                return true;
            }
            if (!EffectRoutes.migrate(f.on(face),tag,p.returnable,p.owner)) return false;
            host.papers.remove(i);
            store.afterRemoval(f.level(),host,i);
            return true;
        }
        return false;
    }

    static boolean restoreDose(RuleLayer.Focus f,CompoundTag tag,UUID owner,boolean returnable,Direction face) {
        var level=f.level();
        var pos=f.pos();
        var state=level.getBlockState(pos);
        if (!canHost(state,tag) || !EffectRoutes.isEffect(tag)) return false;
        var store=BlockSeverSavedData.get(level).abilities;
        var host=store.hosts.get(pos.asLong());
        if (host==null) {
            host=new Host(pos,net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            host.powered=level.hasNeighborSignal(pos);
            store.hosts.put(pos.asLong(),host);
            store.tickList=List.of();
        } else if (!host.matches(state) || host.casting || host.papers.size()>=MAX_PAPERS) return false;
        host.papers.add(new Paper(UUID.randomUUID(),owner,tag.copy(),returnable,face));
        applyBlockGraft(level,pos,GRAFT_ABILITY,1.5f,0);
        store.data.setDirty();
        return true;
    }

    private void afterRemoval(ServerLevel level,Host host,int index) {
        if (host.papers.isEmpty()) {
            exhausted(level,host);
            return;
        }
        if (index<host.cursor) --host.cursor;
        host.cursor%=host.papers.size();
        data.setDirty();
        syncBlockEntryToClients(level,host.pos,data.getMask(host.pos),data.getGraft(host.pos));
    }

    static ItemStack transferPart(ServerPlayer player,BlockPos pos) {
        var level=player.serverLevel();
        if (!hasGraftFlag(level,pos,GRAFT_ABILITY)) return ItemStack.EMPTY;
        var store=BlockSeverSavedData.get(level).abilities;
        var host=store.hosts.get(pos.asLong());
        if (host==null || host.casting || !host.matches(level.getBlockState(pos))) return ItemStack.EMPTY;
        for (int i=0;i<host.papers.size();i++) {
            var sheet=host.papers.get(i);
            if (!sheet.owner.equals(player.getUUID()) && !player.hasPermissions(2)
                    || !sheet.returnable && !player.getAbilities().instabuild) continue;
            var result=UpgradeRelay.prepare(player,sheet.tag);
            if (result.isEmpty()) continue;
            host.papers.remove(i);
            store.afterRemoval(level,host,i);
            return result;
        }
        return ItemStack.EMPTY;
    }

    boolean recover(ServerLevel level, BlockPos pos, String key, @Nullable ServerPlayer receiver) {
        Host host = hosts.get(pos.asLong());
        if (host == null || host.casting || !host.matches(level.getBlockState(pos))) return false;
        for (int i = 0; i < host.papers.size(); ++i) {
            Paper sheet = host.papers.get(i);
            if (!sheet.key().equals(key)) continue;
            host.papers.remove(i);
            CurioInheritance.detach(sheet.tag);
            if (BlockEssence.family(sheet.tag) == BlockEssence.SWITCH) {
                GraftedRedstone.detached(level, pos, sheet.tag);
                sheet.tag.remove("switchData");
            }
            afterRemoval(level,host,i);
            if (EquipmentLoans.passive(sheet.tag)) EquipmentLoans.changed(level,pos);
            if (ItemPowerActivation.spent(sheet.tag)) return false;
            if (sheet.returnable) {
                ItemStack paper = sheet.stack();
                if (receiver == null || !receiver.getInventory().add(paper)) Block.popResource(level, pos, paper);
            }
            level.playSound(null, pos, SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, 0.8f, 1.2f);
            return true;
        }
        return false;
    }

    // Material identity has no active use. Store it alongside the other saved
    // per-position state to share the replacement and falling-block transaction.
    static void markIngredientCut(ServerLevel level, BlockPos pos) {
        var store = BlockSeverSavedData.get(level).abilities;
        var state = level.getBlockState(pos);
        var host = store.hosts.get(pos.asLong());
        if (host==null || !host.matches(state)) {
            host = new Host(pos,String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())));
            host.powered = level.hasNeighborSignal(pos);
            store.hosts.put(pos.asLong(),host);
            store.tickList = List.of();
        }
        host.materialCuts = Math.min(64,host.materialCuts+1);
        applyBlockGraft(level,pos,GRAFT_ABILITY,1.5f,0);
    }

    static boolean ingredientCut(ServerLevel level, BlockPos pos) {
        if (!hasGraftFlag(level,pos,GRAFT_ABILITY)) return false;
        var host=BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        return host!=null && host.materialCuts>0 && host.matches(level.getBlockState(pos));
    }

    static int harvestIngredients(ServerLevel level, BlockPos pos, List<ItemStack> papers) {
        if (!hasGraftFlag(level,pos,GRAFT_ABILITY)) return 0;
        var host = BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        if (host==null || !host.matches(level.getBlockState(pos))) return 0;
        for (var paper : host.papers)
            if (paper.returnable && IngredientPower.paper(paper.tag)) papers.add(paper.stack());
        return host.materialCuts;
    }

    private static void exhausted(ServerLevel level, Host host) {
        if (host.materialCuts==0) clearSpecificGraftFlag(level,host.pos,GRAFT_ABILITY);
        else {
            host.cursor=0;
            var data=BlockSeverSavedData.get(level);
            data.setDirty();
            syncBlockEntryToClients(level,host.pos,data.getMask(host.pos),data.getGraft(host.pos));
        }
    }

    /** Called only after a successful replacement. Do not refund a canceled break or duplicate a harvest. */
    public static void replaced(ServerLevel level, BlockPos pos, BlockState actual) {
        BlockSurfaces.replaced(level,pos,actual);
        CakeBreath.replaced(level,pos,actual);
        com.abovethememe.core.aimu.AimuCuts.replaced(level,pos,actual);
        if (!hasAnyGraftInLevel(level, GRAFT_ABILITY) || !hasGraftFlag(level, pos, GRAFT_ABILITY)) return;
        Host host = BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        if (host != null && host.matches(actual)) return;
        clearSpecificGraftFlag(level, pos, GRAFT_ABILITY);
        if (host == null) return;
        for (Paper paper : host.papers) {
            CurioInheritance.detach(paper.tag);
            if (BlockEssence.family(paper.tag) == BlockEssence.SWITCH) {
                GraftedRedstone.detached(level, pos, paper.tag);
            }
        }
        if (host.papers.stream().anyMatch(p -> EquipmentLoans.passive(p.tag))) EquipmentLoans.changed(level,pos);
        if (BlockHarvest.survival(level, pos)) {
            for (Paper paper : host.papers) {
                if (paper.returnable && !IngredientPower.paper(paper.tag) && !ItemPowerActivation.inUse(paper.tag) && !ItemPowerActivation.spent(paper.tag)) {
                    Block.popResource(level, pos, paper.stack());
                }
            }
        }
    }

    @Nullable
    public static CompoundTag beforeFall(ServerLevel level, BlockPos origin) {
        if (!hasGraftFlag(level, origin, GRAFT_ABILITY)) return null;
        var store = BlockSeverSavedData.get(level).abilities;
        Host host = store.hosts.get(origin.asLong());
        if (host == null || !host.matches(level.getBlockState(origin))) return null;
        CompoundTag snapshot = new CompoundTag();
        for (Paper paper : host.papers) CurioInheritance.detach(paper.tag);
        store.save(origin.asLong(), snapshot);
        return snapshot;
    }

    public static void carry(ServerLevel level, BlockPos origin, FallingBlockEntity falling, CompoundTag snapshot) {
        if (hasGraftFlag(level, origin, GRAFT_ABILITY) || falling == null
                || level.getBlockState(origin).is(falling.getBlockState().getBlock())) return;
        snapshot.putUUID("carrier", falling.getUUID());
        snapshot.putString("dimension", level.dimension().location().toString());
        falling.getPersistentData().put(FALLING_ABILITIES, snapshot);
    }

    static void dropFalling(ServerLevel level, FallingBlockEntity falling, BlockPos pos, ItemStack item) {
        var data = falling.getPersistentData();
        if (!data.contains(FALLING_ABILITIES,Tag.TAG_COMPOUND)) return;
        CompoundTag snapshot = data.getCompound(FALLING_ABILITIES);
        data.remove(FALLING_ABILITIES);
        if (!snapshot.hasUUID("carrier") || !falling.getUUID().equals(snapshot.getUUID("carrier"))
                || !level.dimension().location().toString().equals(snapshot.getString("dimension"))) return;
        boolean own = !item.isEmpty() && item.is(falling.getBlockState().getBlock().asItem());
        if (own && snapshot.getCompound("abilities").getInt("materialCuts")>0)
            StackData.getOrCreateTag(item).putBoolean(IngredientPower.CUT,true);
        ListTag sheets = snapshot.getCompound("abilities").getList("papers",Tag.TAG_COMPOUND);
        for (int i=0; i<Math.min(MAX_PAPERS,sheets.size()); i++) {
            CompoundTag sheet = sheets.getCompound(i);
            if (!sheet.getBoolean("returnable") || !sheet.hasUUID("id") || !sheet.hasUUID("owner")) continue;
            CompoundTag tag = sanitize(sheet.getCompound("paper"));
            if (!tag.isEmpty() && !ItemPowerActivation.spent(tag)) {
                var paper = new Paper(sheet.getUUID("id"),sheet.getUUID("owner"),tag,true).stack();
                if (!own || !IngredientPower.paper(tag) || !ConceptItemGrafting.graftTraitOntoItem(item,paper))
                    Block.popResource(level,pos,paper);
            }
        }
    }

    public static void landed(ServerLevel level, FallingBlockEntity falling, BlockPos pos) {
        CompoundTag pd = falling.getPersistentData();
        if (!pd.contains(FALLING_ABILITIES, Tag.TAG_COMPOUND)) return;
        CompoundTag snapshot = pd.getCompound(FALLING_ABILITIES);
        pd.remove(FALLING_ABILITIES);
        if (!snapshot.hasUUID("carrier") || !falling.getUUID().equals(snapshot.getUUID("carrier"))
                || !level.dimension().location().toString().equals(snapshot.getString("dimension"))
                || hasGraftFlag(level, pos, GRAFT_ABILITY)) return;
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || !state.is(falling.getBlockState().getBlock())) return;
        CompoundTag payload = snapshot.getCompound("abilities");
        payload.putString("block", String.valueOf(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock())));
        payload.putBoolean("powered", level.hasNeighborSignal(pos));
        if (BlockSeverSavedData.get(level).abilities.load(pos.asLong(), payload)) {
            applyBlockGraft(level, pos, GRAFT_ABILITY, 1.5f, 0);
        }
    }

    static List<CompoundTag> foodEffects(ServerLevel level, BlockPos pos) {
        Host host = BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        if (host == null || !host.matches(level.getBlockState(pos))) return List.of();
        return host.papers.stream().filter(p -> KIND_EFFECT.equals(p.tag.getString(TAG_PAPER_KIND)))
                .map(p -> p.tag).toList();
    }

    static boolean edible(Level level, BlockPos pos) {
        if (level instanceof ServerLevel server) {
            Host host=BlockSeverSavedData.get(server).abilities.hosts.get(pos.asLong());
            if (host!=null && host.papers.stream().anyMatch(s->NativeMeal.paper(s.tag))) return true;
        } else if (hasGraftFlag(level,pos,CLIENT_BITE)) return true;
        return hasGraftFlag(level,pos,GRAFT_EDIBLE) || FoodBlockEffects.isFood(level.getBlockState(pos));
    }

    static void lendItems(ServerLevel level, BlockPos pos, BorrowedItemCallbacks.Session session) {
        if (!hasGraftFlag(level,pos,GRAFT_ABILITY)) return;
        var store = BlockSeverSavedData.get(level).abilities;
        Host host = store.hosts.get(pos.asLong());
        // A launched wing may outlive chunk tracking. Only a bound sheet can be
        // consulted remotely and the source chunk must never be force loaded.
        if (host == null || host.casting || (level.isLoaded(pos)
                ? !host.matches(level.getBlockState(pos)) : session.flight==null || !session.flight.bound())) return;
        for (var paper : List.copyOf(host.papers)) {
            if (session.stopped() || store.hosts.get(pos.asLong()) != host) break;
            if ((!ItemPowerActivation.lends(paper.tag) && !ItemPowerActivation.spent(paper.tag))
                    || !host.papers.contains(paper)) continue;
            host.casting = true;
            boolean changed;
            try {
                changed = session.use(paper.tag,host.pos,false);
            } finally {
                host.casting = false;
            }
            if (store.hosts.get(pos.asLong()) != host) return;
            if (changed) store.data.setDirty();
            if (!ItemPowerActivation.spent(paper.tag)) continue;
            int index = host.papers.indexOf(paper);
            if (index < 0) continue;
            host.papers.remove(index);
            if (host.papers.isEmpty()) {
                exhausted(level,host);
                return;
            }
            if (index < host.cursor) --host.cursor;
            host.cursor %= host.papers.size();
            syncBlockEntryToClients(level,pos,store.data.getMask(pos),store.data.getGraft(pos));
        }
    }

    private static boolean automatic(CompoundTag paper) {
        if (FluidBody.paper(paper)) return true;
        return UpgradePart.paper(paper) || MountArmor.paper(paper) || LoomPattern.paper(paper) || NativeMeal.paper(paper) || ArmorShell.paper(paper) || IngredientPower.paper(paper) || EquipmentLoans.passive(paper) || ItemPowerActivation.passiveOnly(paper);
    }

    static void patterns(ServerLevel level,BlockPos pos,
                         java.util.Set<net.minecraft.core.Holder<net.minecraft.world.level.block.entity.BannerPattern>> patterns) {
        if (!hasGraftFlag(level,pos,GRAFT_ABILITY) || !level.isLoaded(pos)) return;
        var host=BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        if (host==null || !host.matches(level.getBlockState(pos))) return;
        for (var paper:host.papers) LoomPattern.add(paper.tag,patterns);
    }

    static void armors(ServerLevel level, BlockPos pos, ArmorInheritance view) {
        if (!hasGraftFlag(level,pos,GRAFT_ABILITY) || !level.isLoaded(pos)) return;
        var store=BlockSeverSavedData.get(level).abilities;
        var host=store.hosts.get(pos.asLong());
        if (host==null || !host.matches(level.getBlockState(pos))) return;
        for (Paper p : host.papers) {
            if (MountArmor.paper(p.tag)) view.offerMount(p.tag);
            if (!ArmorShell.paper(p.tag)) continue;
            view.offer(p.tag,store.data::setDirty,() -> {
                int i=host.papers.indexOf(p);
                if (store.hosts.get(pos.asLong())!=host || i<0) return;
                host.papers.remove(i);
                store.data.setDirty();
                if (host.papers.isEmpty()) exhausted(level,host);
                else {
                    if (i<host.cursor) --host.cursor;
                    host.cursor%=host.papers.size();
                    syncBlockEntryToClients(level,pos,store.data.getMask(pos),store.data.getGraft(pos));
                }
            });
        }
    }

    static void borrow(ServerLevel level, BlockPos pos, EquipmentLoans.View view) {
        if (!hasGraftFlag(level,pos,GRAFT_ABILITY) || !level.isLoaded(pos)) return;
        Host host = BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        if (host == null || !host.matches(level.getBlockState(pos))) return;
        for (Paper p : host.papers) if (EquipmentLoans.passive(p.tag)) view.add(p.id,p.tag);
    }

    private static boolean selectPower(Host host, boolean food) {
        for (int i=0; i<host.papers.size(); i++) {
            CompoundTag tag = host.papers.get(host.cursor).tag;
            if (!automatic(tag) && (!food || !KIND_EFFECT.equals(tag.getString(TAG_PAPER_KIND)))) return true;
            host.cursor = (host.cursor + 1) % host.papers.size();
        }
        return false;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !event.getItemStack().isEmpty()
                || event.getUseBlock() == net.neoforged.neoforge.common.util.TriState.FALSE || event.getEntity().isSpectator()) return;
        BlockPos pos = event.getPos();
        var level = event.getLevel();
        if (!hasGraftFlag(level, pos, GRAFT_ABILITY)) return;
        if (level.isClientSide && hasGraftFlag(level,pos,CLIENT_NO_MANUAL_USE)) return;
        Player actor = event.getEntity();
        if (edible(level,pos) && !actor.isShiftKeyDown()) return;
        // Never displace a chest, lever, mod machine, portable UI or an offhand placement.
        if (actor.getOffhandItem().getItem() instanceof JsonTraitPaperItem
                || actor.getOffhandItem().getItem() instanceof net.minecraft.world.item.BlockItem) return;
        if (!actor.isShiftKeyDown() && (!actor.getOffhandItem().isEmpty()
                || level.getBlockState(pos).getBlock().getClass() != Block.class
                || hasGraftFlag(level, pos, GRAFT_EDIBLE))) return;
        if (level instanceof ServerLevel sl) {
            if (!level.mayInteract(actor, pos)) return;
            BlockSkillGrafts store = BlockSeverSavedData.get(sl).abilities;
            Host host = store.hosts.get(pos.asLong());
            if (host == null || !host.matches(sl.getBlockState(pos))) return;
            if (actor.isShiftKeyDown()) {
                for (int i=0;i<host.papers.size();i++) {
                    if (!NativeMeal.paper(host.papers.get(i).tag)) continue;
                    store.serve(sl,host,i,actor);
                    event.setCanceled(true);
                    event.setCancellationResult(InteractionResult.CONSUME);
                    return;
                }
            }
            if (!selectPower(host,edible(level,pos))) return;
            store.activate(sl, host, actor, event.getFace());
        }
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide));
    }

    private void serve(ServerLevel level,Host host,int index,Player player) {
        if (host.casting) return;
        host.casting=true;
        try {
            var meal=host.papers.get(index);
            var outcome=NativeMealUse.serve(player,meal.tag);
            if (outcome==NativeMealUse.Serving.FAILED) {
                ConceptSight.tell(player, Component.literal("现在无法食用，餐点已保留"),true);
                return;
            }
            if (hosts.get(host.pos.asLong())!=host) return;
            FoodBlockEffects.applyBite(level,host.pos,player);
            data.setDirty();
            if (outcome==NativeMealUse.Serving.RETAINED || !host.papers.remove(meal)) return;
            if (host.papers.isEmpty()) exhausted(level,host);
            else {
                if (index<host.cursor) --host.cursor;
                host.cursor%=host.papers.size();
                data.setDirty();
                syncBlockEntryToClients(level,host.pos,data.getMask(host.pos),data.getGraft(host.pos));
            }
        } finally { host.casting=false; }
    }

    // Probe only the two cells touching the feet. Cost does not grow with the number of placed traps.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void contact(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity visitor = Port.living(event);
        if (!(visitor.level() instanceof ServerLevel level) || !visitor.isAlive() || visitor.isSpectator()
                || !hasAnyGraftInLevel(level,GRAFT_ABILITY)) return;
        BlockPos feet = visitor.blockPosition();
        BlockPos below = BlockPos.containing(visitor.getX(), visitor.getY() - .04, visitor.getZ());
        if (hasGraftFlag(level, feet, GRAFT_ABILITY)) touch(level,feet,visitor,false);
        if (!below.equals(feet) && hasGraftFlag(level, below, GRAFT_ABILITY)) touch(level,below,visitor,false);
        ContactBehavior.slideFaces(visitor,face -> {
            if (!face.equals(feet) && !face.equals(below) && hasGraftFlag(level,face,GRAFT_ABILITY))
                touch(level,face,visitor,true);
        });
    }

    private static void touch(ServerLevel level, BlockPos pos, LivingEntity visitor, boolean side) {
        BlockSkillGrafts store = BlockSeverSavedData.get(level).abilities;
        Host host = store.hosts.get(pos.asLong());
        long now = level.getGameTime();
        if (host == null || host.casting || host.papers.isEmpty() || !level.isLoaded(pos)
                || !host.matches(level.getBlockState(pos))) return;
        // Native callbacks own their cadence. They must continue alongside switches or music.
        for (Paper sheet : host.papers) {
            if (sheet.fluid==null && BlockEssence.family(sheet.tag) != BlockEssence.CONTACT) continue;
            if (sheet.owner.equals(visitor.getUUID())) continue;
            if (side && !(sheet.source.getBlock() instanceof net.minecraft.world.level.block.HoneyBlock)) continue;
            if (sheet.fluid!=null && FluidBody.fluid(visitor)==sheet.fluid) continue;
            if (visitor instanceof Player target) {
                ServerPlayer owner = level.getServer().getPlayerList().getPlayer(sheet.owner);
                if (owner == null || target.isCreative() || !level.getServer().isPvpAllowed()
                        || !owner.canHarmPlayer(target) || owner.isAlliedTo(target)) continue;
            } else if (LivingSkillActivation.protectedByOwner(visitor, visitor, sheet.owner)) continue;
            host.casting = true;
            try {
                if (sheet.fluid!=null) FluidBody.touch(level,pos,sheet.fluid,visitor);
                else ContactBehavior.apply(level, pos, sheet.source, visitor);
            } finally {
                host.casting = false;
            }
            if (store.hosts.get(pos.asLong()) != host || !visitor.isAlive()) return;
        }
        if (side || (visitor.tickCount + visitor.getId()) % 4 != 0 || host.ready > now || edible(level,pos)) return;
        // Mixed hosts retain explicit selection. Never fire a different active skill just by walking past.
        if (host.papers.stream().anyMatch(p -> !automatic(p.tag)
                && !KIND_EFFECT.equals(p.tag.getString(TAG_PAPER_KIND))) || !selectPower(host,false)) return;
        Paper paper = host.papers.get(host.cursor);
        MobEffectInstance dose = CarrierEffects.read(paper.tag, "");
        if (dose == null) return;
        ArmorStand caster = new ArmorStand(level, pos.getX() + .5, pos.getY() + .5, pos.getZ() + .5);
        caster.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, paper.owner);
        boolean redirected=RecipientRoutes.mode(paper.tag)!=RecipientRoutes.ORIGINAL;
        if (!redirected && !dose.getEffect().value().isBeneficial()
                && (paper.owner.equals(visitor.getUUID()) || KnifeCombatMemory.protectedTarget(caster, visitor))) return;
        host.casting = true;
        try {
            boolean success = redirected
                    ? EffectRoutes.blockDose(level,pos,paper.face==null ? Direction.UP : paper.face,visitor,paper.owner,paper.tag)
                    : CarrierEffects.apply(caster, visitor, dose);
            if (store.hosts.get(pos.asLong()) != host) return;
            host.ready = now + (success ? COOLDOWN : 4);
            host.cursor = (host.cursor + 1) % host.papers.size();
            store.data.setDirty();
            if (success) pulse(level, Vec3.atCenterOf(pos));
        } finally {
            host.casting = false;
        }
    }

    // Derived UI hints in the existing client mask only. Never persist these in the world.
    public static final int CLIENT_LOAN = 1 << 27;
    public static final int CLIENT_BITE = 1 << 28;
    public static final int CLIENT_NO_MANUAL_USE = 1 << 29;

    public static int clientHints(ServerLevel level, BlockPos pos) {
        Host host = BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        if (host == null || !level.isLoaded(pos) || !host.matches(level.getBlockState(pos))) return 0;
        int flags = 0;
        boolean active = false;
        for (Paper paper : host.papers) {
            if (EquipmentLoans.passive(paper.tag) || ItemPowerActivation.lends(paper.tag)) flags |= CLIENT_LOAN;
            if (NativeMeal.paper(paper.tag)) {
                flags |= CLIENT_BITE;
                active=true;
            }
            if (automatic(paper.tag)) continue;
            if (KIND_EFFECT.equals(paper.tag.getString(TAG_PAPER_KIND)) && edible(level,pos)) flags |= CLIENT_BITE;
            else active = true;
        }
        return active ? flags : flags | CLIENT_NO_MANUAL_USE;
    }

    public static int[] ambienceAt(ServerLevel level, BlockPos pos) {
        Host host = BlockSeverSavedData.get(level).abilities.hosts.get(pos.asLong());
        if (host == null || !level.isLoaded(pos) || !host.matches(level.getBlockState(pos))) return BlockAmbience.EMPTY;
        return host.papers.stream().filter(p -> BlockEssence.family(p.tag)==BlockEssence.AMBIENT
                && BlockAmbience.supports(p.source)).mapToInt(p -> Block.getId(p.source)).toArray();
    }

    @Nullable CompoundTag switchAt(ServerLevel level, BlockPos pos) {
        Host host = hosts.get(pos.asLong());
        if (host == null || !level.isLoaded(pos) || !host.matches(level.getBlockState(pos))) return null;
        Paper p = control(host);
        return p == null ? null : p.tag;
    }

    @Nullable private static Paper control(Host host) {
        for (Paper p : host.papers) if (BlockEssence.family(p.tag) == BlockEssence.SWITCH
                && GraftedRedstone.supports(p.source)) return p;
        return null;
    }

    void shift(BlockPos from,BlockPos to) {
        var host=PistonTransit.shift(hosts,from,to);
        if (host!=null) {
            host.pos=to;
            tickList=List.of();
        }
    }

    private List<Host> tickList = List.of();

    void tick(ServerLevel level, long now) {
        if (hosts.isEmpty()) return;
        if (tickList.isEmpty()) tickList = List.copyOf(hosts.values());
        for (Host host : tickList) {
            if (hosts.get(host.pos.asLong()) != host || !level.isLoaded(host.pos)) continue;
            BlockState state = level.getBlockState(host.pos);
            if (state.is(net.minecraft.world.level.block.Blocks.MOVING_PISTON)) continue;
            if (!host.matches(state)) {
                replaced(level, host.pos, state);
                continue;
            }
            if (host.papers.isEmpty() || host.papers.stream().allMatch(p -> FluidBody.paper(p.tag) || IngredientPower.paper(p.tag))) continue;
            if (!level.hasChunksAt(host.pos.offset(-1, 0, -1), host.pos.offset(1, 0, 1))) continue;
            Paper control = control(host);
            if (control != null) {
                GraftedRedstone.tick(level, host.pos, control.source, control.tag);
                if (hosts.get(host.pos.asLong()) != host) continue;
            }
            boolean signal = level.hasNeighborSignal(host.pos);
            if (signal == host.powered) continue;
            host.powered = signal;
            data.setDirty();
            if (signal && host.ready <= now && selectPower(host,edible(level,host.pos))
                    && BlockEssence.family(host.papers.get(host.cursor).tag) != BlockEssence.SWITCH)
                activate(level, host, null, null);
        }
    }

    private void activate(ServerLevel level, Host host, @Nullable Player actor, @Nullable Direction face) {
        long now = level.getGameTime();
        if (host.casting || host.papers.isEmpty()) return;
        if (!selectPower(host,edible(level,host.pos))) return;
        if (host.ready > now && host.ready <= now + COOLDOWN) {
            if (actor != null) ConceptSight.tell(actor, Component.literal("方块冷却中 · " + (host.ready - now) + " 刻")
                    .withStyle(ChatFormatting.GRAY), true);
            return;
        }
        BlockState state = level.getBlockState(host.pos);
        Paper p = host.papers.get(host.cursor);
        Direction facing = state.hasProperty(BlockStateProperties.FACING) ? state.getValue(BlockStateProperties.FACING)
                : state.hasProperty(BlockStateProperties.HORIZONTAL_FACING) ? state.getValue(BlockStateProperties.HORIZONTAL_FACING)
                : p.face != null ? p.face : face == null ? Direction.UP : face;
        host.casting = true;
        boolean success;
        try {
            success = HeldItemPower.fromCarrier(host.pos, actor, p.tag,
                    () -> level.isLoaded(host.pos) && hosts.get(host.pos.asLong()) == host && host.papers.contains(p),
                    () -> {
                        data.setDirty();
                        if (!ItemPowerActivation.spent(p.tag)) return;
                        int index = host.papers.indexOf(p);
                        if (index < 0) return;
                        host.papers.remove(index);
                        if (host.papers.isEmpty()) exhausted(level,host);
                        else host.cursor = Math.floorMod(host.cursor - (index < host.cursor ? 1 : 0), host.papers.size());
                    },
                    () -> EffectRoutes.isEffect(p.tag) && RecipientRoutes.mode(p.tag)!=RecipientRoutes.ORIGINAL
                            ? EffectRoutes.blockDose(level,host.pos,p.face==null ? facing : p.face,actor,p.owner,p.tag)
                            : cast(level, Vec3.atCenterOf(host.pos), p.owner, actor, p.tag, Vec3.atLowerCornerOf(facing.getNormal())));
        } finally {
            host.casting = false;
        }
        if (hosts.get(host.pos.asLong()) != host) return;
        // A consumed or broken source leaves no recoverable paper or stale ability marker.
        if (ItemPowerActivation.spent(p.tag)) {
            host.papers.remove(p);
            if (host.papers.isEmpty()) {
                exhausted(level,host);
                if (actor != null) ConceptSight.tell(actor, Component.literal("已耗尽此物品权能"), true);
                return;
            }
            host.cursor %= host.papers.size();
            syncBlockEntryToClients(level,host.pos,data.getMask(host.pos),data.getGraft(host.pos));
        } else {
            // A removed dependency or a missing target must not block the next entry.
            host.cursor = (host.cursor + 1) % host.papers.size();
        }
        host.ready = now + (success ? (BlockEssence.isPaper(p.tag) ? 2 : COOLDOWN) : 3);
        data.setDirty();
        if (actor != null && !(success && BlockEssence.family(p.tag) == BlockEssence.SWITCH)) {
            ConceptSight.tell(actor, Component.literal((success ? "已触发 · " : "未触发，检查目标或模组 · ")
                    + p.stack().getHoverName().getString()).withStyle(success ? ChatFormatting.AQUA : ChatFormatting.GRAY), true);
        }
    }

    private static void pulse(ServerLevel level, Vec3 center) {
        ConceptSight.particles(level, ParticleTypes.ENCHANT, center.x, center.y, center.z, 16, .4, .4, .4, .12);
        ConceptSight.sound(level, BlockPos.containing(center), SoundEvents.BOOK_PAGE_TURN, SoundSource.BLOCKS, .8f, 1.25f);
    }

    /** Both stationary and mobile hosts emit just outside their surface. No helper is added to the world. */
    public static boolean cast(ServerLevel level, Vec3 center, @Nullable UUID owner, @Nullable LivingEntity actor,
                               CompoundTag paperTag, @Nullable Vec3 fallbackAim) {
        if (FluidBody.paper(paperTag) || !supports(paperTag) || !level.isLoaded(BlockPos.containing(center))) return false;
        try {
            String key = paperTag.getString(TAG_KEY_ID);
            // A directed breath must keep the outlet's line even when a closer mob walks behind it.
            boolean directed = SkillAssessment.breath(key);
            if (BlockEssence.isPaper(paperTag)) {
                LivingEntity target = null;
                if (BlockEssence.family(paperTag) == BlockEssence.CONTACT) {
                    var source = new ArmorStand(level, center.x, center.y, center.z);
                    if (owner != null) source.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, owner);
                    target = selectTarget(level, center, source, actor, false);
                }
                return BlockEssence.activate(level, center, actor, paperTag, target);
            }
            if ((KIND_NATIVE_SKILL.equals(paperTag.getString(TAG_PAPER_KIND))
                    || KIND_MOD_GOAL.equals(paperTag.getString(TAG_PAPER_KIND))) && operatorSkill(key)) {
                if (!(actor instanceof ServerPlayer user) || user.level() != level || !user.isAlive()
                        || user.isSpectator() || user.distanceToSqr(center) > 64) return false;
                boolean used = NativeMobMechanicEngine.castSkillSpec(level, user, key);
                if (used) pulse(level, center);
                return used;
            }
            ArmorStand caster = new ArmorStand(level, center.x, center.y, center.z);
            if (owner != null) caster.getPersistentData().putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, owner);
            MobEffect effect = KIND_EFFECT.equals(paperTag.getString(TAG_PAPER_KIND)) ? effect(paperTag) : null;
            boolean boon = effect != null && effect.isBeneficial();
            LivingEntity target = directed ? null : selectTarget(level, center, caster, actor, boon);
            Vec3 dir = target != null ? target.getEyePosition().subtract(center) : fallbackAim;
            if (dir == null || dir.lengthSqr() < 1.0e-6) dir = new Vec3(0, 1, 0);
            dir = dir.normalize();
            Vec3 origin = surface(center, dir);
            float yaw = (float) Math.toDegrees(Math.atan2(-dir.x, dir.z));
            float pitch = (float) -Math.toDegrees(Math.asin(Math.max(-1, Math.min(1, dir.y))));
            caster.moveTo(origin.x, origin.y - caster.getEyeHeight(), origin.z, yaw, pitch);
            caster.setYHeadRot(yaw);
            if (effect != null) {
                if (target == null) return false;
                MobEffectInstance spec = CarrierEffects.read(paperTag, "");
                if (spec == null || !CarrierEffects.apply(caster, target, spec)) return false;
            } else if (ItemPowerActivation.isPower(paperTag)) {
                if (!ItemPowerActivation.castPaper(level, caster, paperTag, dir)) return false;
                com.abovethememe.core.resonance.RuleEcho.cast(level, caster, "item_power_cast",
                        paperTag.getString(TAG_SOURCE_ITEM_ID), dir);
            } else if (KIND_NATIVE_ON_HIT.equals(paperTag.getString(TAG_PAPER_KIND))) {
                if (target == null || !NativeMobMechanicEngine.executeNativeOnHit(level, caster, target,
                        paperTag.getString(TAG_KEY_ID))) return false;
            } else if (!NativeMobMechanicEngine.castSkillFromHost(level, caster, target, paperTag.getString(TAG_KEY_ID))) {
                return false;
            }
            if (!directed) pulse(level, center);
            return true;
        } catch (RuntimeException | LinkageError missingDependency) {
            AboveTheMemeMod.LOGGER.debug("Block ability unavailable at {}", center, missingDependency);
            return false;
        }
    }

    private static Vec3 surface(Vec3 center, Vec3 delta) {
        double longest = Math.max(Math.abs(delta.x), Math.max(Math.abs(delta.y), Math.abs(delta.z)));
        return longest < 1.0e-6 ? center : center.add(delta.scale(.52 / longest));
    }

    @Nullable
    private static LivingEntity selectTarget(ServerLevel level, Vec3 center, ArmorStand caster,
                                             @Nullable LivingEntity actor, boolean boon) {
        if (boon && actor != null && actor.isAlive() && !actor.isSpectator() && actor.level() == level
                && actor.distanceToSqr(center) <= RANGE * RANGE) return actor;
        LivingEntity result = null;
        double best = Double.POSITIVE_INFINITY;
        var candidates = level.getEntitiesOfClass(LivingEntity.class, new AABB(center, center).inflate(RANGE),
                e -> e.isAlive() && !e.isSpectator() && (e instanceof Mob || (boon && e instanceof Player)));
        UUID owner = caster.getPersistentData().hasUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER)
                ? caster.getPersistentData().getUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER) : null;
        ServerPlayer onlineOwner = owner == null ? null : level.getServer().getPlayerList().getPlayer(owner);
        for (LivingEntity candidate : candidates) {
            if (!boon && (candidate == actor || NativeMobMechanicEngine.isAlliedTo(candidate, caster)
                    || (onlineOwner != null && onlineOwner.isAlliedTo(candidate))
                    || (actor != null && actor.isAlliedTo(candidate)))) continue;
            Vec3 end = candidate.getEyePosition();
            double score = center.distanceToSqr(end);
            if (score > RANGE * RANGE) continue;
            if (boon && candidate instanceof Player) score -= RANGE * RANGE;
            if (score >= best) continue;
            Vec3 start = surface(center, end.subtract(center));
            if (level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster))
                    .getType() != HitResult.Type.MISS) continue;
            result = candidate;
            best = score;
        }
        return result;
    }
}
