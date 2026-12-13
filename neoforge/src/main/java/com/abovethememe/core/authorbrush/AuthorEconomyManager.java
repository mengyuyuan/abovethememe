package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.world.AuthorManuscriptWorldData;
import com.abovethememe.world.AuthorManuscriptWorldData.CustomAuthorRecipe;
import com.abovethememe.world.AuthorManuscriptWorldData.DropOverrideRule;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * System 4 — World Economy & Rules Rewriter:
 * - Dynamic Custom Workbench Recipes (shapeless / shaped)
 * - Global Entity & Block Drop Table Overrides
 * - Real-time Villager Trade Rewrite
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorEconomyManager {

    private static volatile List<CustomAuthorRecipe> clientRecipes = List.of();

    private static final Pattern TRAILING_COUNT_PATTERN = Pattern.compile("^(.+?)\\s*[xX×*]\\s*(\\d+)$");

    private AuthorEconomyManager() {
    }

    public static void setClientRecipes(List<CustomAuthorRecipe> recipes) {
        clientRecipes = recipes == null ? List.of() : List.copyOf(recipes);
    }

    public static List<CustomAuthorRecipe> getActiveRecipes(@Nullable Level level) {
        if (level != null && !level.isClientSide && level.getServer() != null) {
            return AuthorManuscriptWorldData.get(level.getServer()).getCustomRecipes();
        }
        return clientRecipes;
    }

    public static List<CustomAuthorRecipe> getAllKnownRecipesForAssemble() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null && server.isSameThread()) {
            try {
                return List.copyOf(AuthorManuscriptWorldData.get(server).getCustomRecipes());
            } catch (Throwable ignored) {
            }
        }
        return clientRecipes;
    }

    public static CustomAuthorRecipe addCustomRecipe(MinecraftServer server, String name, boolean shapeless,
                                                     List<String> ingredients, ItemStack resultStack) {
        CompoundTag outTag = new CompoundTag();
        StackData.save(resultStack, outTag);
        String id = "rec_" + UUID.randomUUID().toString().substring(0, 6);
        CustomAuthorRecipe recipe = new CustomAuthorRecipe(id, name, shapeless, List.copyOf(ingredients), outTag);
        AuthorManuscriptWorldData.get(server).addCustomRecipe(recipe);
        return recipe;
    }

    public static DropOverrideRule addDropOverride(MinecraftServer server, String targetType, String targetId,
                                                   ItemStack dropStack, float chance, boolean replaceExisting) {
        CompoundTag dropTag = new CompoundTag();
        StackData.save(dropStack, dropTag);
        String id = "drop_" + UUID.randomUUID().toString().substring(0, 6);
        DropOverrideRule rule = new DropOverrideRule(
                id,
                targetType.toUpperCase(Locale.ROOT),
                targetId.trim(),
                dropTag,
                Math.max(0.01f, Math.min(1.0f, chance)),
                replaceExisting
        );
        AuthorManuscriptWorldData.get(server).addDropOverride(rule);
        return rule;
    }

    public static boolean rewriteVillagerTrade(@Nullable ServerPlayer actor, AbstractVillager villager,
                                               ItemStack costA, ItemStack costB, ItemStack result, boolean replaceAll) {
        if (villager == null || costA.isEmpty() || result.isEmpty()) {
            return false;
        }
        MerchantOffers offers = villager.getOffers();
        if (replaceAll) {
            offers.clear();
        }
        offers.add(0, com.abovethememe.port.Port.offer(costA.copy(), costB.copy(), result.copy(), 64, 5, 0.05f));
        if (villager.level() instanceof ServerLevel sl) {
            sl.playSound(null, villager.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.PLAYERS, 0.9f, 1.1f);
        }
        if (actor != null) {
            RealityLogLedger.catalogEntity(actor.serverLevel(), villager, actor);
            actor.displayClientMessage(Component.literal("✦ [经济改写] 已为「" + villager.getName().getString() + "」写入新交易条款！")
                    .withStyle(ChatFormatting.GOLD), true);
        }
        return true;
    }

    @SubscribeEvent(priority = EventPriority.NORMAL)
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl)) {
            return;
        }
        List<DropOverrideRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getDropOverrides();
        if (rules.isEmpty()) {
            return;
        }
        ResourceLocation typeRl = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType());
        String typeId = typeRl != null ? typeRl.toString() : "";
        String ns = typeRl != null ? typeRl.getNamespace() : "";
        String displayName = entity.getName().getString();

        boolean cleared = false;
        List<ItemEntity> extra = new ArrayList<>();
        for (DropOverrideRule rule : rules) {
            if (!"ENTITY".equalsIgnoreCase(rule.targetType())) {
                continue;
            }
            if (!matchesTarget(rule.targetId(), typeId, ns, displayName, true)) {
                continue;
            }
            if (rule.replaceExisting() && !cleared) {
                event.getDrops().clear();
                cleared = true;
            }
            if (sl.random.nextFloat() <= rule.chance()) {
                ItemStack drop = StackData.load(rule.dropStackTag());
                if (!drop.isEmpty()) {
                    extra.add(new ItemEntity(sl, entity.getX(), entity.getY() + 0.3, entity.getZ(), drop));
                }
            }
        }
        if (!extra.isEmpty()) {
            event.getDrops().addAll(extra);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onBlockBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel sl) || event.isCanceled()) {
            return;
        }
        List<DropOverrideRule> rules = AuthorManuscriptWorldData.get(sl.getServer()).getDropOverrides();
        if (rules.isEmpty()) {
            return;
        }
        Block block = event.getState().getBlock();
        ResourceLocation blkRl = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block);
        String blkId = blkRl != null ? blkRl.toString() : "";
        String ns = blkRl != null ? blkRl.getNamespace() : "";
        String displayName = block.getName().getString();

        for (DropOverrideRule rule : rules) {
            if (!"BLOCK".equalsIgnoreCase(rule.targetType())) {
                continue;
            }
            if (!matchesTarget(rule.targetId(), blkId, ns, displayName, false)) {
                continue;
            }
            if (rule.replaceExisting()) {
                // Replace vanilla block drop cleanly by cancelling vanilla drop and breaking with AIR
                event.setCanceled(true);
                sl.setBlock(event.getPos(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
            if (sl.random.nextFloat() <= rule.chance()) {
                ItemStack drop = StackData.load(rule.dropStackTag());
                if (!drop.isEmpty()) {
                    Block.popResource(sl, event.getPos(), drop);
                }
            }
            if (rule.replaceExisting()) {
                break;
            }
        }
    }

    public static boolean matchesTarget(String filter, String fullId, String namespace, String displayName, boolean isEntity) {
        if (filter == null || filter.isBlank() || "*".equals(filter.trim())) {
            return true;
        }
        String f = filter.trim();
        if (fullId.equalsIgnoreCase(f) || namespace.equalsIgnoreCase(f) || displayName.equalsIgnoreCase(f)) {
            return true;
        }
        int colon = fullId.indexOf(':');
        if (colon >= 0 && fullId.substring(colon + 1).equalsIgnoreCase(f)) {
            return true;
        }
        if (isEntity) {
            var resolved = StoryDictionary.resolveEntityType(f);
            if (resolved != null) {
                ResourceLocation rk = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(resolved);
                return rk != null && rk.toString().equalsIgnoreCase(fullId);
            }
        } else {
            Block b = StoryDictionary.resolveBlock(f);
            if (b != null) {
                ResourceLocation rk = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(b);
                return rk != null && rk.toString().equalsIgnoreCase(fullId);
            }
        }
        return false;
    }

    @Nullable
    private static Item resolveDirectItem(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        Item item = StoryDictionary.resolveItem(raw);
        if (item != null) {
            return item;
        }
        ResourceLocation rl = ResourceLocation.tryParse(raw);
        if (rl != null && net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(rl)) {
            return net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(rl).orElse(null);
        }
        return null;
    }

    public static ItemStack resolveStackFromText(String text) {
        if (text == null || text.isBlank()) {
            return ItemStack.EMPTY;
        }
        String t = text.trim();
        Item direct = resolveDirectItem(t);
        if (direct != null) {
            return new ItemStack(direct, 1);
        }
        int count = 1;
        String itemName = t;
        Matcher countMatcher = TRAILING_COUNT_PATTERN.matcher(t);
        if (countMatcher.matches()) {
            itemName = countMatcher.group(1).trim();
            try {
                count = Math.max(1, Math.min(64, Integer.parseInt(countMatcher.group(2))));
            } catch (NumberFormatException ignored) {
            }
        } else {
            int lastColon = itemName.lastIndexOf(':');
            if (lastColon > 0 && lastColon + 1 < itemName.length()) {
                String tail = itemName.substring(lastColon + 1).trim();
                if (tail.matches("\\d+")) {
                    try {
                        count = Math.max(1, Math.min(64, Integer.parseInt(tail)));
                        itemName = itemName.substring(0, lastColon).trim();
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
        }
        Item item = resolveDirectItem(itemName);
        return item != null ? new ItemStack(item, count) : ItemStack.EMPTY;
    }

    @net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID, value = net.neoforged.api.distmarker.Dist.CLIENT)
    public static class ClientCleanup {
        @SubscribeEvent
        public static void onLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
            setClientRecipes(List.of());
        }
    }
}
