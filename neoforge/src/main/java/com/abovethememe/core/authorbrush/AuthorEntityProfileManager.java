package com.abovethememe.core.authorbrush;

import com.abovethememe.port.*;

import com.abovethememe.AboveTheMemeMod;
import com.abovethememe.config.ServerConfig;
import com.abovethememe.core.conceptknife.NativeMobMechanicEngine;
import com.abovethememe.item.ManuscriptPageItem;
import com.abovethememe.util.EntityUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * System 3 (Entities):
 * - Captures any non-player LivingEntity (preserving NBT/stage/equipment) into a ManuscriptPageItem
 * - Rewrites entity narrative profile: role (DEFAULT / ALLY / BACKGROUND), custom_drops,
 *   projectile_override, death_outcome, and custom_title.
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = AboveTheMemeMod.MOD_ID)
public final class AuthorEntityProfileManager {

    public static final String TAG_PROFILE = "abovethememe:author_profile";

    public record ProfileView(
            String role,
            String customDrops,
            String projectileOverride,
            String deathOutcome,
            String customTitle
    ) {}

    private AuthorEntityProfileManager() {
    }

    @Nullable
    public static ItemStack captureEntityToPage(ServerLevel level, LivingEntity rawTarget, @Nullable ServerPlayer actor) {
        LivingEntity target = EntityUtils.unwrapLiving(rawTarget);
        if (target == null || !target.isAlive()) {
            return null;
        }
        if (target instanceof Player) {
            if (actor != null) {
                actor.displayClientMessage(Component.literal("✦ 无法将在线玩家直接抹除收入草稿页，请改用属性/档案改写！")
                        .withStyle(ChatFormatting.YELLOW), true);
            }
            return null;
        }
        if (RealityLogRewriter.isLockedAnomalyTarget(target) && !ServerConfig.AUTHOR_BRUSH_CAN_REWRITE_FINALIZED.get()) {
            if (actor != null) {
                actor.displayClientMessage(Component.translatable("message." + AboveTheMemeMod.MOD_ID + ".author_brush.locked_anomaly")
                        .withStyle(ChatFormatting.RED), true);
            }
            return null;
        }
        if (actor != null && !RealityLogRewriter.consumeTension(actor, 20)) {
            return null;
        }

        ItemStack page = ManuscriptPageItem.createEntityDraft(target);
        ItemStack resultCopy = page.copy();
        level.sendParticles(ParticleTypes.SQUID_INK, target.getX(), target.getY() + target.getBbHeight() * 0.5, target.getZ(),
                26, 0.45, 0.55, 0.45, 0.06);
        level.playSound(null, target.blockPosition(), SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1.0f, 0.85f);
        String name = target.getName().getString();
        target.discard();

        if (actor != null) {
            AuthorInk.mark(actor, AuthorInk.Kind.CAPTURE, target.getId(), 1, target.blockPosition());
            if (!actor.getInventory().add(page)) {
                actor.drop(page, false);
            }
            RealityLogLedger.appendEntry(RealityLogEntry.Category.STORY,
                    "收录人物草稿页: " + name, false,
                    level.dimension().location().toString(), target.blockPosition(), List.of(), new CompoundTag());
            actor.displayClientMessage(Component.literal("✦ [人物收录] 已将「" + name + "」完整封存入作者手稿页！")
                    .withStyle(ChatFormatting.GOLD), true);
        }
        return resultCopy;
    }

    public static void applyProfile(LivingEntity entity, String role, String customDrops,
                                    String projectileOverride, String deathOutcome, String customTitle,
                                    @Nullable UUID ownerUuid) {
        if (entity == null) {
            return;
        }
        String normRole = role == null || role.isBlank() ? "DEFAULT" : role.trim().toUpperCase(Locale.ROOT);
        CompoundTag pdata = entity.getPersistentData();
        CompoundTag prof = new CompoundTag();
        prof.putString("role", normRole);
        prof.putString("custom_drops", customDrops == null ? "" : customDrops.trim());
        prof.putString("projectile_override", projectileOverride == null ? "" : projectileOverride.trim());
        prof.putString("death_outcome", deathOutcome == null ? "" : deathOutcome.trim());
        String safeTitle = customTitle == null ? "" : customTitle.trim();
        prof.putString("custom_title", safeTitle);
        if (ownerUuid != null) {
            prof.putUUID("owner", ownerUuid);
        }
        pdata.put(TAG_PROFILE, prof);

        if (!safeTitle.isEmpty()) {
            if (entity instanceof ServerPlayer tp) {
                if (com.abovethememe.core.conceptknife.ConceptKnifeDispatcher.hasConceptKnifeOrBrush(tp)) {
                    tp.displayClientMessage(Component.literal("✦ 作者之笔已为你加冕称号：「" + safeTitle + "」")
                            .withStyle(ChatFormatting.GOLD), true);
                }
            } else if (!(entity instanceof Player)) {
                entity.setCustomName(Component.literal(safeTitle));
                entity.setCustomNameVisible(true);
            }
        }
        if ("ALLY".equals(normRole)) {
            if (ownerUuid != null) {
                pdata.putUUID(NativeMobMechanicEngine.TAG_ALLIED_OWNER, ownerUuid);
            }
            if (entity instanceof Mob mob) {
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
                mob.setPersistenceRequired();
            }
        } else if ("BACKGROUND".equals(normRole)) {
            pdata.remove(NativeMobMechanicEngine.TAG_ALLIED_OWNER);
            if (entity instanceof Mob mob) {
                mob.setTarget(null);
                mob.setLastHurtByMob(null);
                mob.setPersistenceRequired();
            }
        } else {
            pdata.remove(NativeMobMechanicEngine.TAG_ALLIED_OWNER);
        }
    }

    public static boolean hasProfile(LivingEntity entity) {
        return entity != null && entity.getPersistentData().contains(TAG_PROFILE, Tag.TAG_COMPOUND);
    }

    public static ProfileView readProfile(@Nullable LivingEntity entity) {
        if (entity == null || !hasProfile(entity)) {
            return new ProfileView("DEFAULT", "", "", "", "");
        }
        CompoundTag prof = entity.getPersistentData().getCompound(TAG_PROFILE);
        return new ProfileView(
                prof.getString("role").isEmpty() ? "DEFAULT" : prof.getString("role"),
                prof.getString("custom_drops"),
                prof.getString("projectile_override"),
                prof.getString("death_outcome"),
                prof.getString("custom_title")
        );
    }

    @SubscribeEvent
    public static void onLivingTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Pre event) {
        if (!(event.getEntity() instanceof net.minecraft.world.entity.LivingEntity)) return;
        LivingEntity entity = Port.living(event);
        if (entity.level().isClientSide || !hasProfile(entity) || (entity.tickCount % 12 != 0)) {
            return;
        }
        CompoundTag prof = entity.getPersistentData().getCompound(TAG_PROFILE);
        String role = prof.getString("role");
        if (entity instanceof Mob mob) {
            if ("BACKGROUND".equals(role)) {
                if (mob.getTarget() != null) {
                    mob.setTarget(null);
                }
            } else if ("ALLY".equals(role)) {
                LivingEntity cur = mob.getTarget();
                if (cur instanceof Player) {
                    mob.setTarget(null);
                    cur = null;
                }
                if (cur == null || !cur.isAlive()) {
                    AABB box = mob.getBoundingBox().inflate(18.0);
                    List<Mob> enemies = mob.level().getEntitiesOfClass(Mob.class, box, m ->
                            m != mob && m.isAlive() && m instanceof Enemy && !isAlly(m));
                    if (!enemies.isEmpty()) {
                        mob.setTarget(enemies.get(0));
                    }
                }
            }
        }
    }

    private static boolean isAlly(LivingEntity entity) {
        return hasProfile(entity) && "ALLY".equals(entity.getPersistentData().getCompound(TAG_PROFILE).getString("role"));
    }

    public static boolean isPacifiedOrAlly(@Nullable LivingEntity entity) {
        if (entity == null || !hasProfile(entity)) return false;
        String role = entity.getPersistentData().getCompound(TAG_PROFILE).getString("role");
        return "ALLY".equals(role) || "BACKGROUND".equals(role);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onLivingChangeTarget(LivingChangeTargetEvent event) {
        LivingEntity entity = event.getEntity();
        if (!hasProfile(entity)) {
            return;
        }
        String role = entity.getPersistentData().getCompound(TAG_PROFILE).getString("role");
        if ("BACKGROUND".equals(role)) {
            event.setNewAboutToBeSetTarget(null);
            event.setCanceled(true);
        } else if ("ALLY".equals(role) && event.getNewAboutToBeSetTarget() != null) {
            LivingEntity nt = event.getNewAboutToBeSetTarget();
            if (nt instanceof Player || isAlly(nt)) {
                event.setNewAboutToBeSetTarget(null);
                event.setCanceled(true);
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingHurt(LivingIncomingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        Entity attacker = event.getSource().getEntity();
        if (attacker instanceof LivingEntity att && hasProfile(att)) {
            String role = att.getPersistentData().getCompound(TAG_PROFILE).getString("role");
            if ("BACKGROUND".equals(role) || ("ALLY".equals(role) && victim instanceof Player)) {
                event.setCanceled(true);
                return;
            }
        }
        if (hasProfile(victim) && "ALLY".equals(victim.getPersistentData().getCompound(TAG_PROFILE).getString("role"))
                && attacker instanceof Player) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onProjectileJoin(EntityJoinLevelEvent event) {
        if (event.isCanceled() || event.getLevel().isClientSide || !(event.getLevel() instanceof ServerLevel sl)) {
            return;
        }
        if (!(event.getEntity() instanceof Projectile proj) || !(proj.getOwner() instanceof LivingEntity owner)) {
            return;
        }
        if (!hasProfile(owner)) {
            return;
        }
        String override = owner.getPersistentData().getCompound(TAG_PROFILE).getString("projectile_override");
        if (override.isBlank()) {
            return;
        }
        EntityType<?> replType = StoryDictionary.resolveEntityType(override);
        if (replType == null) {
            return;
        }
        ResourceLocation curKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(proj.getType());
        ResourceLocation targetKey = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(replType);
        if (targetKey == null || targetKey.equals(curKey)) {
            return;
        }
        event.setCanceled(true);
        Entity repl = replType.create(sl);
        if (repl != null) {
            repl.moveTo(proj.getX(), proj.getY(), proj.getZ(), proj.getYRot(), proj.getXRot());
            repl.setDeltaMovement(proj.getDeltaMovement());
            if (repl instanceof Projectile rp) {
                rp.setOwner(owner);
            }
            sl.addFreshEntity(repl);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onLivingDrops(LivingDropsEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl) || !hasProfile(entity)) {
            return;
        }
        String customDrops = entity.getPersistentData().getCompound(TAG_PROFILE).getString("custom_drops");
        if (customDrops.isBlank()) {
            return;
        }
        event.getDrops().clear();
        for (String token : customDrops.split("[,，;；]+")) {
            ItemStack st = AuthorEconomyManager.resolveStackFromText(token);
            if (!st.isEmpty()) {
                event.getDrops().add(new ItemEntity(sl, entity.getX(), entity.getY() + 0.3, entity.getZ(), st));
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onLivingDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide || !(entity.level() instanceof ServerLevel sl) || !hasProfile(entity)) {
            return;
        }
        CompoundTag prof = entity.getPersistentData().getCompound(TAG_PROFILE);
        String outcome = prof.getString("death_outcome");
        if (outcome.isBlank()) {
            return;
        }
        String low = outcome.toLowerCase(Locale.ROOT).trim();
        if ("auto_revive".equals(low) || "不死重生".equals(outcome)) {
            int revivesLeft = prof.contains("revives_left") ? prof.getInt("revives_left") : 3;
            if (revivesLeft > 0) {
                prof.putInt("revives_left", revivesLeft - 1);
                event.setCanceled(true);
                entity.setHealth(entity.getMaxHealth());
                sl.sendParticles(ParticleTypes.SQUID_INK, entity.getX(), entity.getY() + 0.8, entity.getZ(),
                        18, 0.35, 0.5, 0.35, 0.04);
            }
            return;
        }
        if ("spawn_chest".equals(low) || "宝箱".equals(outcome)) {
            sl.setBlock(entity.blockPosition(), Blocks.CHEST.defaultBlockState(), 3);
            if (sl.getBlockEntity(entity.blockPosition()) instanceof ChestBlockEntity chest) {
                chest.setItem(13, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 3));
            }
            return;
        }
        String morphTarget = low.startsWith("morph:") ? outcome.substring("morph:".length()).trim() : outcome;
        EntityType<?> targetType = StoryDictionary.resolveEntityType(morphTarget);
        if (targetType != null) {
            AuthorWorldLawManager.withAuthorSpawning(() -> {
                Entity next = targetType.create(sl);
                if (next != null) {
                    next.moveTo(entity.getX(), entity.getY(), entity.getZ(), entity.getYRot(), 0.0f);
                    sl.addFreshEntity(next);
                }
            });
        }
    }

    @SubscribeEvent
    public static void onPlayerClone(PlayerEvent.Clone event) {
        if (event.getEntity() instanceof ServerPlayer newSp && !newSp.level().isClientSide
                && event.getOriginal().getPersistentData().contains(TAG_PROFILE, Tag.TAG_COMPOUND)) {
            newSp.getPersistentData().put(TAG_PROFILE,
                    event.getOriginal().getPersistentData().getCompound(TAG_PROFILE).copy());
        }
    }
}
